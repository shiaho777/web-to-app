package com.webtoapp.core.adblock

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

class AdBlocker {

    enum class ResourceType {
        DOCUMENT, SUBDOCUMENT, SCRIPT, STYLESHEET, IMAGE, FONT,
        XMLHTTPREQUEST, MEDIA, WEBSOCKET, OBJECT, PING, OTHER;

        companion object {
            fun fromWebViewType(type: String): ResourceType = when (type) {
                "main_frame" -> DOCUMENT
                "sub_frame" -> SUBDOCUMENT
                "script" -> SCRIPT
                "stylesheet" -> STYLESHEET
                "image" -> IMAGE
                "font" -> FONT
                "xmlhttprequest" -> XMLHTTPREQUEST
                "media" -> MEDIA
                "websocket" -> WEBSOCKET
                "object" -> OBJECT
                "ping" -> PING
                else -> OTHER
            }
        }
    }

    private data class NetworkFilter(
        val pattern: String,
        val regexSource: String?,
        val isException: Boolean,
        val matchCase: Boolean,

        val domains: Set<String>,
        val excludedDomains: Set<String>,

        val allowedTypes: Set<ResourceType>?,
        val excludedTypes: Set<ResourceType>,

        val thirdPartyOnly: Boolean,
        val firstPartyOnly: Boolean,

        val anchorDomain: String?,

        val rawRule: String = ""
    ) {
        // Compiled on first MATCH, not at import: a 100k-rule list (AdGuard Base
        // is 6.4MB) would otherwise pin ~100MB+ of Pattern objects and OOM
        // 256MB-heap devices on import — and twice that at export, which builds
        // a second engine. Most rules never match a given device's traffic.
        // Body property: excluded from equals/hashCode/copy.
        @Volatile
        private var compiledRegex: Regex? = null
        @Volatile
        private var compileAttempted: Boolean = false

        fun regex(): Regex? {
            if (compileAttempted) return compiledRegex
            synchronized(this) {
                if (!compileAttempted) {
                    compiledRegex = regexSource?.let { compileTranslatedRegex(it, matchCase) }
                    compileAttempted = true
                }
                return compiledRegex
            }
        }
    }

    data class CosmeticFilter(
        val selector: String,
        val isException: Boolean,
        val domains: Set<String>,
        val excludedDomains: Set<String>,

        val rawRule: String = "",
        /** Body of a uBO `:style(...)` pseudo: restyle matches instead of hiding them. */
        val styleOverride: String? = null,
        /** AdGuard `#$#` payload: a complete CSS rule injected for the anchor domains. */
        val injectedCss: String? = null,
        /** Procedural pseudo-class chain (`t:text`, `u:arg`, `r`) evaluated in page JS;
         *  [selector] then holds only the plain-CSS base part. */
        val proceduralOps: List<String>? = null,
        /** Full selector text including procedural pseudos, for exception matching. */
        val proceduralRaw: String? = null
    )

    companion object {
        private val IP_ADDRESS_REGEX = Regex("^\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$")
        private val HOST_EXTRACT_REGEX = Regex("^(?:https?://)?([^/:]+)")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val ABP_SEPARATOR_REGEX = Regex("[^\\w%.\\-]")

        private const val STYLE_PSEUDO = ":style("

        /** uBO-only procedural pseudo-classes. They are not valid CSS and have no
         *  DOM-equivalent here, so rules using them are dropped at parse time instead
         *  of reaching the injected stylesheet, where one invalid selector would
         *  invalidate the whole comma-joined batch it lands in (#823). */
        private val PROCEDURAL_PSEUDO_CLASSES = listOf(
            ":has-text(", ":not-text(", ":matches-css(", ":matches-css-before(", ":matches-css-after(",
            ":matches-attr(", ":matches-media(", ":matches-path(", ":matches-prop(",
            ":xpath(", ":remove(", ":remove-attr(", ":watch-attr(", ":watch-attrs(",
            ":upward(", ":downward(", ":nth-ancestor(", ":min-text-length(",
            ":others(", ":lcs(", ":lcss(", ":pattern("
        )

        private val LIST_TITLE_REGEX = Regex("(?i)^!\\s*Title\\s*:\\s*(.+)$")

        private val EXPIRES_REGEX = Regex("(?i)^!\\s*Expires\\s*:\\s*(\\d+)\\s*(days?|hours?|d|h)\\b")

        const val MIN_REFRESH_INTERVAL_MS = 6 * 60 * 60 * 1000L
        const val MAX_REFRESH_INTERVAL_MS = 14 * 24 * 60 * 60 * 1000L
        const val DEFAULT_REFRESH_INTERVAL_MS = 24 * 60 * 60 * 1000L
        private const val REFRESH_FAILURE_BACKOFF_MS = 60 * 60 * 1000L

        /** Refresh interval from an ABP `! Expires: N days|hours` header, clamped so a
         *  hostile or typo'd header cannot hot-loop or pin a subscription. */
        fun expiresIntervalMs(content: String): Long =
            content.lineSequence().take(25)
                .firstNotNullOfOrNull { line ->
                    EXPIRES_REGEX.matchEntire(line.trim())?.let { m ->
                        val n = m.groupValues[1].toLongOrNull() ?: return@let null
                        val hours = if (m.groupValues[2].lowercase().startsWith("d")) n * 24 else n
                        hours * 60 * 60 * 1000L
                    }
                }
                ?.coerceIn(MIN_REFRESH_INTERVAL_MS, MAX_REFRESH_INTERVAL_MS)
                ?: DEFAULT_REFRESH_INTERVAL_MS

        /** Display title from an ABP/uBO list header (`! Title: ...`), if present. */
        private fun extractListTitle(content: String): String? =
            content.lineSequence().take(25)
                .firstNotNullOfOrNull { LIST_TITLE_REGEX.matchEntire(it.trim())?.groupValues?.get(1)?.trim() }
                ?.takeIf { it.isNotEmpty() }
                ?.take(120)

        private val SAFELIST_HOSTS = setOf(

            "translate.googleapis.com", "translate.google.com", "translation.googleapis.com",

            "cdn.jsdelivr.net", "cdnjs.cloudflare.com", "unpkg.com",
            "ajax.googleapis.com", "fonts.googleapis.com", "fonts.gstatic.com",
            "code.jquery.com", "cdn.bootcdn.net", "cdn.bootcss.com",
            "cdn.staticfile.org", "lib.baomitu.com",
            "cdn.npmmirror.com", "registry.npmmirror.com",
            "stackpath.bootstrapcdn.com", "maxcdn.bootstrapcdn.com",
            "cdn.tailwindcss.com",

            "firebaseapp.com", "firebaseio.com", "firebase.googleapis.com",
            "cloudfunctions.net", "cloudflare.com", "workers.dev",
            "vercel.app", "netlify.app", "pages.dev",
            "amazonaws.com", "cloudfront.net",
            "azureedge.net", "azurewebsites.net",

            "accounts.google.com", "accounts.youtube.com", "myaccount.google.com",
            "login.microsoftonline.com", "login.live.com", "login.windows.net", "login.microsoft.com",
            "appleid.apple.com",
            "www.facebook.com", "m.facebook.com", "web.facebook.com",
            "api.twitter.com", "twitter.com", "api.x.com", "x.com",
            "github.com", "api.github.com",
            "discord.com", "discordapp.com",
            "access.line.me", "liff.line.me",
            "accounts.kakao.com", "kauth.kakao.com",
            "login.yahoo.com", "api.login.yahoo.com",
            "www.linkedin.com", "linkedin.com",
            "accounts.spotify.com",
            "id.twitch.tv",

            "js.stripe.com", "checkout.stripe.com", "www.paypal.com",
            "pay.google.com", "applepay.cdn-apple.com",
            "alipay.com", "mapi.alipay.com",

            "www.google.com", "www.gstatic.com",
            "hcaptcha.com", "js.hcaptcha.com",
            "challenges.cloudflare.com",
            "recaptcha.net", "www.recaptcha.net",

            "maps.googleapis.com", "maps.gstatic.com",
            "api.mapbox.com", "tiles.mapbox.com",
            "tile.openstreetmap.org", "api.amap.com", "webapi.amap.com",
            "api.map.baidu.com", "maponline0.bdimg.com",

            "i.ytimg.com", "www.youtube.com", "youtube.com",
            "player.vimeo.com",

            "sentry.io", "browser.sentry-cdn.com",
            "bugsnag.com", "sessions.bugsnag.com",

            "onesignal.com", "cdn.onesignal.com",
            "fcm.googleapis.com", "mtalk.google.com",

            "www.taobao.com", "www.tmall.com", "www.jd.com",
            "www.amazon.com", "www.ebay.com",

            "aliexpress.com", "aliexpress.ru", "aliexpress-media.com",
            "alicdn.com",

            "wss.pusher.com", "realtime-cloud.ably.io",
            "sockjs.pusher.com"
        )

        fun getPopularHostsSources() = listOf(

            HostsSource(
                name = "EasyList",
                url = "https://easylist.to/easylist/easylist.txt",
                description = "Primary international ad-blocking filter list, maintained by the AdBlock community"
            ),
            HostsSource(
                name = "EasyPrivacy",
                url = "https://easylist.to/easylist/easyprivacy.txt",
                description = "Comprehensive tracker and analytics blocking for privacy protection"
            ),
            HostsSource(
                name = "uBlock Filters",
                url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
                description = "uBlock Origin default filters — advanced rules for modern ad tech"
            ),
            HostsSource(
                name = "uBlock Privacy",
                url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt",
                description = "uBlock Origin privacy-specific filters"
            ),
            HostsSource(
                name = "AdGuard Base",
                url = "https://filters.adtidy.org/extension/ublock/filters/2.txt",
                description = "AdGuard Base filter — broad international ad blocking"
            ),
            HostsSource(
                name = "AdGuard Tracking Protection",
                url = "https://filters.adtidy.org/extension/ublock/filters/3.txt",
                description = "AdGuard Tracking Protection filter — analytics & telemetry"
            ),
            HostsSource(
                name = "AdGuard Annoyances",
                url = "https://filters.adtidy.org/extension/ublock/filters/14.txt",
                description = "Blocks cookie notices, newsletter popups, and other annoyances"
            ),

            HostsSource(
                name = "StevenBlack Hosts",
                url = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
                description = com.webtoapp.core.i18n.Strings.hostsStevenBlackDesc
            ),
            HostsSource(
                name = "AdAway Default",
                url = "https://adaway.org/hosts.txt",
                description = com.webtoapp.core.i18n.Strings.hostsAdAwayDesc
            ),
            HostsSource(
                name = "Peter Lowe's List",
                url = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0",
                description = "Curated ad & tracking server blocklist by Peter Lowe"
            ),
            HostsSource(
                name = "1Hosts Lite",
                url = "https://o0.pages.dev/Lite/hosts.txt",
                description = com.webtoapp.core.i18n.Strings.hosts1HostsLiteDesc
            ),

            HostsSource(
                name = "EasyList Germany",
                url = "https://easylist.to/easylistgermany/easylistgermany.txt",
                description = "German websites — blocks ads on DE/AT/CH domains"
            ),
            HostsSource(
                name = "Liste FR (France)",
                url = "https://easylist-downloads.adblockplus.org/liste_fr.txt",
                description = "French websites — comprehensive ad blocking for FR domains"
            ),
            HostsSource(
                name = "EasyList Dutch",
                url = "https://easylist-downloads.adblockplus.org/easylistdutch.txt",
                description = "Dutch websites — blocks ads on NL/BE domains"
            ),
            HostsSource(
                name = "EasyList Italy",
                url = "https://easylist-downloads.adblockplus.org/easylistitaly.txt",
                description = "Italian websites — blocks ads on IT domains"
            ),
            HostsSource(
                name = "EasyList Spanish",
                url = "https://easylist-downloads.adblockplus.org/easylistspanish.txt",
                description = "Spanish websites — blocks ads on ES/LATAM domains"
            ),
            HostsSource(
                name = "EasyList Portuguese",
                url = "https://easylist-downloads.adblockplus.org/easylistportuguese.txt",
                description = "Portuguese/Brazilian websites — blocks ads on PT/BR domains"
            ),

            HostsSource(
                name = "AdGuard Japanese",
                url = "https://filters.adtidy.org/extension/ublock/filters/7.txt",
                description = "Japanese websites — blocks ads on JP domains & Japanese ad networks"
            ),
            HostsSource(
                name = "EasyList China",
                url = "https://easylist-downloads.adblockplus.org/easylistchina.txt",
                description = "Chinese websites — blocks ads on CN domains"
            ),
            HostsSource(
                name = "AdGuard DNS Filter",
                url = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
                description = com.webtoapp.core.i18n.Strings.hostsAdGuardDesc
            ),
        )

        private val DEFAULT_AD_HOSTS = setOf(

            "googleadservices.com", "googlesyndication.com", "doubleclick.net",
            "googletagmanager.com", "googletagservices.com",
            "pagead2.googlesyndication.com", "adservice.google.com",
            "afs.googlesyndication.com", "partner.googleadservices.com",

            "an.facebook.com", "pixel.facebook.com",

            "adnxs.com", "advertising.com", "taboola.com", "outbrain.com",
            "criteo.com", "criteo.net", "pubmatic.com", "rubiconproject.com",
            "casalemedia.com", "openx.net", "bidswitch.net", "adsrvr.org",
            "sharethrough.com", "33across.com", "media.net",
            "amazon-adsystem.com", "serving-sys.com", "smartadserver.com",
            "contextweb.com", "yieldmo.com", "sovrn.com",
            "liadm.com", "lijit.com", "revcontent.com",
            "zedo.com", "undertone.com", "conversantmedia.com",
            "indexexchange.com", "spotxchange.com", "districtm.io",
            "triplelift.com", "gumgum.com", "nativo.com",

            "prebid.org", "id5-sync.com", "liveintent.com",
            "intentiq.com", "33across.com",
            "kargo.com", "brightcom.com", "nextmillennium.io",
            "emxdgt.com", "rhythmone.com", "improvedigital.com",

            "springserve.com", "spotx.tv", "teads.tv",
            "viralize.com", "unruly.co", "connatix.com",
            "vidoomy.com", "primis.tech",

            "moatads.com", "doubleverify.com", "adsafeprotected.com",
            "scorecardresearch.com", "imrworldwide.com", "quantserve.com",
            "demdex.net", "krxd.net", "exelator.com", "bluekai.com",
            "eyeota.net", "rlcdn.com", "pippio.com",
            "addthis.com", "sharethis.com",

            "popads.net", "popcash.net", "propellerads.com",
            "clickadu.com", "trafficjunky.com", "exoclick.com",
            "juicyads.com", "plugrush.com", "hilltopads.com",
            "a-ads.com", "admaven.com", "evadav.com",
            "richpush.com", "pushground.com", "megapush.com",

            "cpro.baidu.com", "pos.baidu.com", "cbjs.baidu.com",
            "eclick.baidu.com", "hm.baidu.com",
            "tanx.com", "alimama.com", "mmstat.com",
            "cnzz.com", "51.la",
            "union.sogou.com", "js.sogou.com",
            "c.360.cn", "g.360.cn",
            "s.360.cn", "stat.360.cn",
            "miaozhen.com", "admaster.com.cn",
            "gridsumdissector.com",
            "mediav.com", "ipinyou.com",
            "yigao.com", "adview.cn",
            "admon.cn", "allyes.com",
            "admaimai.com", "adsame.com",
            "aduu.cn", "baidustatic.com",
            "e.qq.com", "gdt.qq.com", "mi.gdt.qq.com",
            "biddingx.com", "dsp.baidu.com",

            "i-mobile.co.jp", "microad.net", "adlantis.jp",
            "adjust.com", "ad-stir.com", "impact-ad.jp",
            "fluct.jp", "geniee.co.jp", "logly.co.jp",

            "adcreative.naver.com", "dn.adpnut.com",
            "ad.daum.net", "adfurikun.jp",
            "cauly.co.kr", "mobon.net",

            "vserv.com", "inmobi.com", "madgicx.com",
            "adcolony.com", "vungle.com", "ironsource.com",
            "applovin.com", "unity3d.com",

            "adform.net", "adform.com", "serving.adform.net",
            "smartadserver.com", "www6.smartadserver.com", "ww392.smartadserver.com",
            "teads.tv", "a.teads.tv", "cdn.teads.tv",
            "adtrue.com", "strossle.com", "plista.com",
            "meetrics.net", "adition.com", "yieldlab.net",
            "ligatus.com", "audience.network",

            "reklamstore.com", "hurriyet.com.tr/reklam",
            "ilanjet.com", "adnow.com",

            "yandex-adv.com", "an.yandex.ru", "awaps.yandex.ru",
            "adfox.yandex.ru", "bs.yandex.ru",
            "mc.yandex.ru", "adfox.ru",

            "publicidade.uol.com.br", "bol.uol.com.br",
            "publitas.com", "adsmovil.com",

            "adtima.vn", "admicro.vn",
            "accesstrade.vn", "eclick.vn",

            "ads.mopub.com", "mopub.com",
            "fyber.com", "inner-active.mobi",
            "startapp.com", "is.com",
            "ads.inmobi.com", "config.inmobi.com",
            "tapjoy.com", "ads.tapjoy.com",
            "chartboost.com", "live.chartboost.com",
            "ads.unity3d.com", "unityads.unity3d.com",
            "pangle.io", "pangleglobal.biz",
            "liftoff.io", "smaato.net",
            "mobilefuse.com", "verve.com",

            "revive-adserver.com", "adzerk.net", "buysellads.com"
        )

        private val DEFAULT_NETWORK_RULES = listOf(

            "||pagead2.googlesyndication.com^",
            "||adservice.google.com^",
            "||www.googleadservices.com/pagead/conversion*",
            "||googleads.g.doubleclick.net^",
            "||securepubads.g.doubleclick.net^",
            "||stats.g.doubleclick.net^",
            "||cm.g.doubleclick.net^",
            "||ad.doubleclick.net^",
            "||static.doubleclick.net/instream/ad_status.js",
            "||fundingchoicesmessages.google.com^",

            "||an.facebook.com^",
            "||pixel.facebook.com^",
            "||tr.facebook.com^",
            "||ad.atdmt.com^",
            "||connect.facebook.net/*/fbevents.js\$script",

            "||s.amazon-adsystem.com^",
            "||aax.amazon-adsystem.com^",
            "||fls-na.amazon.com^",
            "||unagi.amazon.com/1/events^",

            "||ib.adnxs.com^",
            "||prebid.adnxs.com^",
            "||ads.pubmatic.com^",
            "||hbopenbid.pubmatic.com^",
            "||fastlane.rubiconproject.com^",
            "||optimized-by.rubiconproject.com^",
            "||u.openx.net^",
            "||rtb.openx.net^",
            "||htlb.casalemedia.com^",
            "||eb2.3lift.com^",
            "||tlx.3lift.com^",
            "||static.criteo.net/js^",
            "||bidder.criteo.com^",
            "||dis.criteo.com^",
            "||gum.criteo.com^",
            "||ssp.yahoo.com^",
            "||ads.yahoo.com^",

            "||cdn.taboola.com/libtrc^",
            "||trc.taboola.com^",
            "||widgets.outbrain.com/outbrain.js",
            "||log.outbrain.com^",
            "||cdn.revcontent.com^",
            "||a.sharethrough.com^",
            "||nativo.com/ad^",
            "||assets.nativo.com^",
            "||ads.yieldmo.com^",

            "||propellerads.com^",
            "||cdn.propellerads.com^",
            "||popads.net^",
            "||c.popads.net^",
            "||serve.popads.net^",
            "||popcash.net^",
            "||clickadu.com^",
            "||s.clickadu.com^",
            "||exoclick.com^",
            "||syndication.exoclick.com^",
            "||juicyads.com^",
            "||ads.exosrv.com^",
            "||hilltopads.com^",
            "||a-ads.com^",
            "||ad.admaven.com^",
            "||richpush.com^",
            "||evadav.com^",

            "||imasdk.googleapis.com/js/sdkloader/ima3.js",
            "||vid.springserve.com^",
            "||ads.stickyadstv.com^",
            "||delivery.vidible.tv^",
            "||a.teads.tv^",
            "||cdn.teads.tv^",
            "||s.innovid.com^",

            "||pixel.moatads.com^",
            "||z.moatads.com^",
            "||cdn.doubleverify.com/dvbs_src.js",
            "||tps.doubleverify.com^",
            "||static.adsafeprotected.com^",
            "||pixel.adsafeprotected.com^",
            "||sb.scorecardresearch.com^",
            "||b.scorecardresearch.com^",
            "||pixel.quantserve.com^",
            "||imrworldwide.com/cgi-bin/m^",

            "||dpm.demdex.net^",
            "||tags.bluekai.com^",
            "||stags.bluekai.com^",
            "||cdn.krxd.net^",
            "||beacon.krxd.net^",
            "||match.adsrvr.org^",
            "||id5-sync.com^",
            "||rlcdn.com^",
            "||pippio.com^",
            "||hb.yahoo.net^",

            "||cdn.cookielaw.org^\$third-party",
            "||consent.cookiebot.com^\$third-party",
            "||consent.cookiefirst.com^\$third-party",
            "||cdn.consentmanager.net^\$third-party",

            "||cdn.optinmonster.com^",
            "||api.convertkit.com/forms^\$third-party",
            "||js.hsforms.net^\$third-party",
            "||js.hscollectedforms.net^\$third-party",
            "||sumo.com/sumo.min.js\$third-party",

            "||btloader.com^",
            "||fundingchoicesmessages.google.com^",
            "||pagead2.googlesyndication.com/pagead/managed/js/ump/",

            "||sdk.iad-01.braze.com^",
            "||sdk.iad-03.braze.com^",
            "||logs.applovin.com^",
            "||ms.applovin.com^",
            "||ads.inmobi.com^",
            "||config.uca.cloud.unity3d.com^\$third-party",
            "||ads.mopub.com^",
            "||art.mopub.com^",

            "@@||sentry.io^",
            "@@||browser.sentry-cdn.com^",
            "@@||challenges.cloudflare.com^",
            "@@||js.stripe.com^",
            "@@||checkout.stripe.com^",
            "@@||www.paypal.com^",
            "@@||pay.google.com^",
            "@@||js.hcaptcha.com^",
            "@@||www.recaptcha.net^",
            "@@||cdn.jsdelivr.net^",
            "@@||cdnjs.cloudflare.com^",
            "@@||unpkg.com^",
            "@@||fonts.googleapis.com^",
            "@@||fonts.gstatic.com^",
            "@@||accounts.google.com^",
            "@@||firebaseapp.com^",
            "@@||firebase.googleapis.com^"
        )

        private val DEFAULT_COSMETIC_RULES = listOf(

            "###ad-banner",
            "###ad-container",
            "###ad-wrapper",
            "###ad_top",
            "###ad_bottom",
            "###ad_sidebar",
            "###top-ad",
            "###bottom-ad",
            "###sidebar-ad",
            "###header-ad",
            "###footer-ad",
            "###adsense",
            "###google_ads",
            "###dfp-ad-top",
            "###dfp-ad-right",

            "##.ad-banner",
            "##.ad-container",
            "##.ad-wrapper",
            "##.ad-slot",
            "##.ad-unit",
            "##.ad-zone",
            "##.ad-placement",
            "##.ad-holder",
            "##.ad-block",
            "##.ad-box",
            "##.ads-container",
            "##.ads-wrapper",
            "##.adsbygoogle",
            "##.dfp-ad",
            "##.google-ad",
            "##.advertisement",
            "##.sponsored-content",
            "##.sponsored-post",
            "##.native-ad",
            "##.promoted-content",

            "##.taboola-widget",
            "##.trc_rbox",
            "##.trc_related_container",
            "##div[id^=\"taboola-\"]",
            "##.OUTBRAIN",
            "##div[data-widget-id*=\"outbrain\"]",
            "##.ob-widget",
            "##.ob-smartfeed-wrapper",
            "##.revcontent-widget",

            "##.cookie-banner",
            "##.cookie-consent",
            "##.cookie-notice",
            "##.cookie-popup",
            "##.cookie-bar",
            "##.consent-banner",
            "##.consent-popup",
            "##.gdpr-banner",
            "##.gdpr-popup",
            "##.cc-banner",
            "##.cc-window",
            "###cookie-banner",
            "###cookie-consent",
            "###cookie-notice",
            "###gdpr-banner",
            "###CybotCookiebotDialog",
            "###onetrust-consent-sdk",
            "###onetrust-banner-sdk",
            "##div[class*=\"cookie-consent\"]",
            "##div[class*=\"cookie-notice\"]",
            "##div[id*=\"cookie-law\"]",
            "##div[aria-label=\"Cookie consent\"]",

            "##.newsletter-popup",
            "##.newsletter-modal",
            "##.subscribe-popup",
            "##.email-popup",
            "##.signup-popup",
            "##.exit-intent-popup",
            "##div[class*=\"newsletter-popup\"]",
            "##div[class*=\"email-signup\"]",

            "##.modal-backdrop[style*=\"z-index\"]",
            "##.interstitial-ad",
            "##.overlay-ad",
            "##.lightbox-ad",
            "##div[class*=\"interstitial\"]",

            "##div[data-ad]",
            "##div[data-ad-slot]",
            "##div[data-ad-unit]",
            "##div[data-google-query-id]",
            "##div[data-dfp-ad]",
            "##ins.adsbygoogle",
            "##div[data-native-ad]",
            "##div[data-sponsored]",

            "##img[src*=\"/pixel.gif?\"]",
            "##img[src*=\"/beacon?\"]",
            "##img[src*=\"/track?\"]",
            "##img[width=\"1\"][height=\"1\"]",
            "##img[src*=\"facebook.com/tr?\"]"
        )

        private val TYPE_MODIFIERS = mapOf(
            "script" to ResourceType.SCRIPT,
            "stylesheet" to ResourceType.STYLESHEET,
            "css" to ResourceType.STYLESHEET,
            "image" to ResourceType.IMAGE,
            "font" to ResourceType.FONT,
            "xmlhttprequest" to ResourceType.XMLHTTPREQUEST,
            "xhr" to ResourceType.XMLHTTPREQUEST,
            "media" to ResourceType.MEDIA,
            "websocket" to ResourceType.WEBSOCKET,
            "object" to ResourceType.OBJECT,
            "subdocument" to ResourceType.SUBDOCUMENT,
            "sub_frame" to ResourceType.SUBDOCUMENT,
            "document" to ResourceType.DOCUMENT,
            "ping" to ResourceType.PING,
            "other" to ResourceType.OTHER
        )

        private val FIRST_PARTY_AD_PATH_PATTERNS = listOf(
            "/ads/", "/ad/", "/adserver/", "/adservice/",
            "/adsense/", "/admanager/", "/adx/",
            "/banner/", "/banners/",
            "/pop-up/", "/popup/", "/popunder/",
            "/sponsor/", "/sponsored/",
            "/doubleclick/", "/dfp/",
            "/prebid/", "/header-bidding/",
            "/native-ad/", "/native_ad/",
            "/interstitial/", "/overlay-ad/",
            "/ad-slot/", "/adslot/",
            "/ad_unit/", "/adunit/"
        )

        private val FIRST_PARTY_AD_PATH_REGEX: Regex by lazy {
            val escaped = FIRST_PARTY_AD_PATH_PATTERNS.joinToString("|") { Regex.escape(it) }
            Regex(escaped, RegexOption.IGNORE_CASE)
        }

        private val ESSENTIAL_RESOURCE_PATTERNS = listOf(

            "/jquery", "/react", "/vue", "/angular",
            "/bootstrap", "/tailwind",
            "/lodash", "/underscore", "/axios",
            "/moment", "/dayjs",

            "/element-ui/", "/element-plus/", "/ant-design/", "/antd/",
            "/material-ui/", "/mui/",
            "/swiper/", "/slick/", "/owl.carousel/",

            "/api/", "/graphql", "/rest/",
            "/auth/", "/login", "/oauth",
            "/checkout/", "/payment/", "/pay/",
            "/cart/", "/order/",

            "/sw.js", "/service-worker", "/manifest.json", "/manifest.webmanifest"
        )

        private val ESSENTIAL_RESOURCE_REGEX: Regex by lazy {
            val escaped = ESSENTIAL_RESOURCE_PATTERNS.joinToString("|") { Regex.escape(it) }
            Regex(escaped, RegexOption.IGNORE_CASE)
        }

        val EMPTY_BYTES = ByteArray(0)
        val BLOCKED_JS_BYTES = "/* blocked */".toByteArray()
        val BLOCKED_CSS_BYTES = "/* blocked */".toByteArray()
        val BLOCKED_JSON_BYTES = "{}".toByteArray()
    }

    private val exactHosts = mutableSetOf<String>()
    private val imageLiterals = java.util.TreeSet<String>()
    private val hostsFileHosts = mutableSetOf<String>()
    private val enabledHostsSources = mutableSetOf<String>()
    private val disabledHostsSources = mutableSetOf<String>()

    private val sourceRuleCounts = mutableMapOf<String, Int>()

    /** Display names for user-imported (custom) sources, keyed by source key. Preset
     *  sources resolve their names from [getPopularHostsSources] instead. */
    private val customSourceNames = mutableMapOf<String, String>()

    /** Subscription freshness metadata (registry v3 columns): epoch ms of the last
     *  successful download and the per-list refresh interval derived from `! Expires:`. */
    private val sourceLastRefresh = mutableMapOf<String, Long>()
    private val sourceIntervals = mutableMapOf<String, Long>()

    /** In-memory failure backoff so a dead list URL is not re-fetched on every page load. */
    private val sourceRefreshFailures = mutableMapOf<String, Long>()

    private val engineMutex = Mutex()
    private val refreshRunning = AtomicBoolean(false)

    /**
     * Cold start holds the first page load until [releaseRuleInstall].
     * Parsing a downloaded list takes long enough to trip an ANR if it runs
     * on the main thread, and the page must not start against a half-built
     * engine either.
     */
    private val ruleInstallWaiters = ArrayList<() -> Unit>()
    private var ruleInstallHeld = false
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Parameters of the last [prepareRuntimeFilters] call, so a background refresh can
     *  rebuild the exact same rule universe after re-downloading due sources. */
    private var lastPrepSelected: List<String> = emptyList()
    private var lastPrepCustomRules: List<String> = emptyList()

    private val networkBlockFilters = mutableListOf<NetworkFilter>()
    private val networkExceptionFilters = mutableListOf<NetworkFilter>()

    private val anchorDomainIndex = HashMap<String, MutableList<Int>>()

    private val exceptionAnchorDomainIndex = HashMap<String, MutableList<Int>>()

    /**
     * Indices of filters without an [NetworkFilter.anchorDomain] per filter list, so
     * [matchesAnyNetworkFilter] walks only the un-indexed remainder instead of scanning
     * the whole list (including anchored rules) on every request.
     */
    private val unanchoredFilterIndex = java.util.IdentityHashMap<List<NetworkFilter>, MutableList<Int>>()

    private fun rebuildUnanchoredIndex() {
        unanchoredFilterIndex[networkBlockFilters] = networkBlockFilters
            .mapIndexedNotNullTo(ArrayList()) { index, filter ->
                if (filter.anchorDomain == null) index else null
            }
        unanchoredFilterIndex[networkExceptionFilters] = networkExceptionFilters
            .mapIndexedNotNullTo(ArrayList()) { index, filter ->
                if (filter.anchorDomain == null) index else null
            }
    }

    /**
     * Append one index. The previous `list + idx` copied the whole list on every
     * unanchored rule, so a uBlock + AdGuard import (tens of thousands of those
     * rules) allocated hundreds of megabytes and stalled the build at 70%.
     */
    private fun trackUnanchored(filters: MutableList<NetworkFilter>, idx: Int) {
        val existing = unanchoredFilterIndex[filters]
        if (existing == null) {
            unanchoredFilterIndex[filters] = mutableListOf(idx)
        } else {
            existing.add(idx)
        }
    }

    @Suppress("serial")
    private val blockResultCache = object : LinkedHashMap<String, Boolean>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean = size > 2048
    }

    // Memoized per-host CSS/scriptlets. Building them scans every cosmetic rule
    // on every page load; rules only change via initialize()/setEnabled()/
    // subscription edits (all funnel through invalidateCache()), so a version
    // counter keeps this correct without per-navigation rebuilds.
    @Volatile
    private var cosmeticVersion = 0
    private data class CosmeticEntry(
        val version: Int,
        val css: String,
        val script: String,
        val hideBatches: List<String>,
        val proceduralJs: String
    )
    private val cosmeticCache = object : LinkedHashMap<String, CosmeticEntry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CosmeticEntry>?): Boolean = size > 128
    }

    private fun bumpCosmeticVersion() {
        cosmeticVersion++
        synchronized(cosmeticCache) { cosmeticCache.clear() }
    }

    private val cosmeticBlockFilters = mutableListOf<CosmeticFilter>()
    private val cosmeticExceptionFilters = mutableListOf<CosmeticFilter>()

    private val scriptletRules = mutableListOf<Pair<Set<String>, String>>()

    @Volatile
    private var enabled = false

    @Volatile
    private var blockedCount: Long = 0L

    fun setEnabled(enable: Boolean) {
        enabled = enable
        if (!enable) blockedCount = 0L
        synchronized(blockResultCache) { blockResultCache.clear() }
        bumpCosmeticVersion()
    }
    fun isEnabled(): Boolean = enabled

    /** Call on the main thread, before the first page load is composed. */
    fun holdRuleInstall() {
        synchronized(ruleInstallWaiters) { ruleInstallHeld = true }
    }

    fun runWhenRulesInstalled(block: () -> Unit) {
        val runNow = synchronized(ruleInstallWaiters) {
            if (!ruleInstallHeld) {
                true
            } else {
                ruleInstallWaiters.add(block)
                false
            }
        }
        if (runNow) block()
    }

    /** Call on the main thread after the engine has been installed. */
    fun releaseRuleInstall() {
        val waiters = synchronized(ruleInstallWaiters) {
            ruleInstallHeld = false
            val copy = ruleInstallWaiters.toList()
            ruleInstallWaiters.clear()
            copy
        }
        waiters.forEach { waiter ->
            try {
                waiter()
            } catch (t: Throwable) {
                com.webtoapp.core.logging.AppLogger.w("AdBlocker", "Deferred page load failed", t)
            }
        }
    }

    fun getBlockedCount(): Long = blockedCount
    fun resetBlockedCount() { blockedCount = 0L }

    fun invalidateCache() {
        synchronized(blockResultCache) { blockResultCache.clear() }
        bumpCosmeticVersion()
    }

    fun initialize(customRules: List<String> = emptyList(), useDefaultRules: Boolean = false) {
        exactHosts.clear()
        imageLiterals.clear()
        networkBlockFilters.clear()
        networkExceptionFilters.clear()
        anchorDomainIndex.clear()
        exceptionAnchorDomainIndex.clear()
        cosmeticBlockFilters.clear()
        cosmeticExceptionFilters.clear()
        scriptletRules.clear()
        unanchoredFilterIndex.clear()
        blockResultCache.clear()

        if (useDefaultRules) {
            exactHosts.addAll(DEFAULT_AD_HOSTS)

            DEFAULT_NETWORK_RULES.forEach { parseAndAddRule(it) }

            DEFAULT_COSMETIC_RULES.forEach { parseAndAddRule(it) }
        }

        customRules.forEach { parseAndAddRule(it) }
        rebuildUnanchoredIndex()
        bumpCosmeticVersion()
    }

    fun shouldBlock(
        url: String,
        pageHost: String? = null,
        resourceType: String? = null,
        isThirdParty: Boolean = true
    ): Boolean {
        if (!enabled) return false

        val lowerUrl = url.lowercase()
        val urlHost = extractHost(lowerUrl)

        if (urlHost != null && matchesHostSet(urlHost, SAFELIST_HOSTS)) return false

        val resType = resourceType?.let { ResourceType.fromWebViewType(it) } ?: ResourceType.OTHER

        if (resType == ResourceType.DOCUMENT) return false

        if (resType == ResourceType.FONT) return false
        if (resType == ResourceType.STYLESHEET && !isThirdParty) return false

        if (ESSENTIAL_RESOURCE_REGEX.containsMatchIn(lowerUrl)) return false

        val cacheKey = "$lowerUrl|${pageHost?.lowercase()}|${resType.ordinal}|${if (isThirdParty) 1 else 0}"
        synchronized(blockResultCache) {
            val cached = blockResultCache[cacheKey]
            if (cached != null) {
                if (cached) blockedCount++
                return cached
            }
        }

        val result = shouldBlockInternal(lowerUrl, urlHost, pageHost, resType, isThirdParty)
        synchronized(blockResultCache) {
            blockResultCache[cacheKey] = result
            if (result) blockedCount++
        }
        return result
    }

    private fun shouldBlockInternal(
        lowerUrl: String,
        urlHost: String?,
        pageHost: String?,
        resType: ResourceType,
        isThirdParty: Boolean
    ): Boolean {

        val hostMatched = urlHost != null && (matchesHostSet(urlHost, exactHosts) || matchesHostSet(urlHost, hostsFileHosts))

        if (hostMatched) {
            if (matchesAnyNetworkFilter(lowerUrl, urlHost, pageHost, resType, isThirdParty, networkExceptionFilters)) {
                return false
            }
            return true
        }

        if (matchesAnyNetworkFilter(lowerUrl, urlHost, pageHost, resType, isThirdParty, networkExceptionFilters)) {
            return false
        }

        if (resType == ResourceType.IMAGE && matchesImageLiteral(lowerUrl)) return true

        if (matchesAnyNetworkFilter(lowerUrl, urlHost, pageHost, resType, isThirdParty, networkBlockFilters)) {
            return true
        }

        if (!isThirdParty && FIRST_PARTY_AD_PATH_REGEX.containsMatchIn(lowerUrl)) {
            if (resType == ResourceType.SCRIPT || resType == ResourceType.XMLHTTPREQUEST ||
                resType == ResourceType.SUBDOCUMENT) {
                if (!matchesAnyNetworkFilter(lowerUrl, urlHost, pageHost, resType, isThirdParty, networkExceptionFilters)) {
                    return true
                }
            }
        }

        return false
    }

    fun shouldBlock(request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        val resType = inferResourceTypeFromRequest(request)
        return shouldBlock(url, resourceType = resType)
    }

    private fun inferResourceTypeFromRequest(request: WebResourceRequest): String {
        val accept = request.requestHeaders?.get("Accept") ?: ""
        return when {
            accept.contains("text/html") -> "main_frame"
            accept.contains("text/css") -> "stylesheet"
            accept.contains("image/") -> "image"
            accept.contains("font/") || accept.contains("application/font") -> "font"
            accept.contains("application/javascript") || accept.contains("text/javascript") -> "script"
            accept.contains("application/json") -> "xmlhttprequest"
            else -> {

                val path = request.url.path?.lowercase() ?: ""
                when {
                    path.endsWith(".js") -> "script"
                    path.endsWith(".css") -> "stylesheet"
                    path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") ||
                        path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                        path.endsWith(".ico") -> "image"
                    path.endsWith(".woff") || path.endsWith(".woff2") || path.endsWith(".ttf") ||
                        path.endsWith(".otf") || path.endsWith(".eot") -> "font"
                    path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".mp3") ||
                        path.endsWith(".ogg") -> "media"
                    else -> "other"
                }
            }
        }
    }

    fun getCosmeticFilterCss(pageHost: String): String {
        if (!enabled) return ""
        return cosmeticEntry(pageHost).css
    }

    /**
     * One-shot JSON payload consumed by the document-start cosmetic script (#998):
     * `{"css":"…","batches":["…"],"proc":[…]}`. Empty string when the blocker is
     * off or nothing applies to [pageHost] — the page-side script treats that as
     * "no work". Rides on the memoized [cosmeticEntry], so a navigation costs one
     * cache read instead of three separate rule scans.
     */
    fun getCosmeticPayloadJson(pageHost: String): String {
        if (!enabled) return ""
        val entry = cosmeticEntry(pageHost)
        val proc = entry.proceduralJs.ifEmpty { "[]" }
        if (entry.css.isEmpty() && entry.hideBatches.isEmpty() && proc == "[]") return ""
        return buildString {
            append("{\"css\":").append(jsonString(entry.css))
            append(",\"batches\":[")
            entry.hideBatches.forEachIndexed { index, batch ->
                if (index > 0) append(',')
                append(jsonString(batch))
            }
            append("],\"proc\":").append(proc).append('}')
        }
    }

    private fun cosmeticEntry(pageHost: String): CosmeticEntry {
        val v = cosmeticVersion
        synchronized(cosmeticCache) {
            val hit = cosmeticCache[pageHost]
            if (hit != null && hit.version == v) return hit
        }
        val (css, hideBatches) = buildCosmeticRules(pageHost)
        val entry = CosmeticEntry(v, css, buildAntiAdblockScript(pageHost), hideBatches, buildProceduralJs(pageHost))
        synchronized(cosmeticCache) { cosmeticCache[pageHost] = entry }
        return entry
    }

    /**
     * Page-side JS literal for procedural cosmetic rules (`:has-text()`, `:upward()`,
     * `:remove()`): `[{"b":baseSelector,"o":["t:text","u:2","r"],"a":removeFlag}]`,
     * evaluated by the observer script injected in WebViewManager.
     */
    fun getCosmeticProceduralRulesJs(pageHost: String): String {
        if (!enabled) return "[]"
        return cosmeticEntry(pageHost).proceduralJs
    }

    private fun buildProceduralJs(pageHost: String): String {
        val exceptionRaws = cosmeticExceptionFilters
            .filter { matchesCosmeticDomain(it, pageHost) }
            .mapNotNull { it.proceduralRaw }
            .toSet()
        val rules = cosmeticBlockFilters.filter {
            it.proceduralOps != null && matchesCosmeticDomain(it, pageHost) && it.proceduralRaw !in exceptionRaws
        }
        if (rules.isEmpty()) return "[]"
        return rules.joinToString(",", "[", "]") { f ->
            val ops = f.proceduralOps.orEmpty()
            val remove = if (ops.any { it == "r" }) 1 else 0
            """{"b":${jsonString(f.selector)},"o":[${ops.joinToString(",") { jsonString(it) }}],"a":$remove}"""
        }
    }

    private fun jsonString(value: String): String =
        '"' + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t") + '"'

    /**
     * Comma-joined selector batches backing the hide rules of [getCosmeticFilterCss],
     * one entry per generated CSS rule. The DOM observer queries per batch so a single
     * invalid selector list cannot skip hiding for the remaining batches (#823).
     */
    fun getCosmeticHideBatches(pageHost: String): List<String> {
        if (!enabled) return emptyList()
        return cosmeticEntry(pageHost).hideBatches
    }

    private fun buildCosmeticRules(pageHost: String): Pair<String, List<String>> {

        // Procedural exceptions cancel by full raw selector (see buildProceduralJs),
        // not by base selector, so they must not leak into the plain-hide exception set.
        val exceptionSelectors = cosmeticExceptionFilters
            .filter { it.proceduralOps == null && matchesCosmeticDomain(it, pageHost) }
            .map { it.selector }
            .toSet()

        val selectors = cosmeticBlockFilters
            .filter {
                it.styleOverride == null && it.proceduralOps == null &&
                    matchesCosmeticDomain(it, pageHost) && it.selector !in exceptionSelectors
            }
            .map { it.selector }
            .distinct()
            .toMutableList()

        val builtInSelectors = listOf(

            "ins.adsbygoogle",
            "[id^=\"google_ads_\"]",
            "[id^=\"div-gpt-ad\"]",
            "[data-ad-slot]",
            "[data-ad-client]",
            "[data-google-query-id]",

            "[class*=\"ad-banner\"]",
            "[class*=\"ad-container\"]",
            "[class*=\"ad-wrapper\"]",
            "[id*=\"ad-banner\"]",
            "[class*=\"advertisement\"]",
            "[class*=\"sponsored-content\"]",
            "[data-ad]",
            "[data-adunit]",
            "[data-ad-unit]",

            "iframe[src*=\"doubleclick\"]",
            "iframe[src*=\"googlesyndication\"]",
            "iframe[src*=\"adservice\"]",
            "iframe[src*=\"ad.php\"]",
            "iframe[id*=\"google_ads\"]",

            "[id^=\"taboola-\"]",
            "[class*=\"taboola\"]",
            "[class*=\"outbrain\"]",
            "[data-widget-type=\"taboola\"]",

            "[class*=\"ad-box\"]",
            "[class*=\"ad-slot\"]",
            "[id*=\"J_ad\"]",
            "[class*=\"guanggao\"]",
            "[id*=\"guanggao\"]"
        )

        builtInSelectors.forEach { sel ->
            if (sel !in exceptionSelectors && sel !in selectors) {
                selectors.add(sel)
            }
        }

        // Style overrides ship as standalone rules: they restyle elements, and mixing
        // them into a hide batch would hide what the list only wants recolored.
        val styleRules = cosmeticBlockFilters
            .filter { it.styleOverride != null && matchesCosmeticDomain(it, pageHost) && it.selector !in exceptionSelectors }
            .map { "${it.selector} { ${it.styleOverride} }" }

        // AdGuard `#$#` payloads are complete CSS rules of their own.
        val exceptionCss = cosmeticExceptionFilters
            .filter { matchesCosmeticDomain(it, pageHost) }
            .mapNotNull { it.injectedCss }
            .toSet()
        val injectedRules = cosmeticBlockFilters
            .filter { it.injectedCss != null && matchesCosmeticDomain(it, pageHost) && it.injectedCss !in exceptionCss }
            .map { it.injectedCss!! }

        val batchSize = 50
        val hideBatches = selectors.chunked(batchSize).map { it.joinToString(",\n") }
        val css = buildString {
            hideBatches.forEach { batch ->
                append(batch)
                append(" { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; overflow: hidden !important; }\n")
            }
            styleRules.forEach { append(it).append('\n') }
            injectedRules.forEach { append(it).append('\n') }
        }.trimEnd()
        return css to hideBatches
    }

    fun getAntiAdblockScript(pageHost: String): String {
        if (!enabled) return ""
        return cosmeticEntry(pageHost).script
    }

    private fun buildAntiAdblockScript(pageHost: String): String {

        val applicableScriptlets = scriptletRules.filter { (domains, _) ->
            domains.isEmpty() || domains.any { d ->
                pageHost == d || pageHost.endsWith(".$d")
            }
        }

        val sb = StringBuilder()
        sb.appendLine("(function(){")
        sb.appendLine("'use strict';")
        sb.appendLine("if(window.__wta_aab_injected__)return;window.__wta_aab_injected__=true;")

        applicableScriptlets.forEach { (_, scriptlet) ->
            sb.appendLine(scriptlet)
        }

        sb.appendLine(UNIVERSAL_ANTI_ADBLOCK_SCRIPT)

        sb.appendLine("})();")
        return sb.toString()
    }

    fun createEmptyResponse(): WebResourceResponse {
        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(EMPTY_BYTES))
    }

    fun createEmptyResponse(resourceType: String): WebResourceResponse {
        return when (resourceType) {
            "script" -> WebResourceResponse("application/javascript", "UTF-8",
                ByteArrayInputStream(BLOCKED_JS_BYTES))
            "stylesheet" -> WebResourceResponse("text/css", "UTF-8",
                ByteArrayInputStream(BLOCKED_CSS_BYTES))
            "image" -> WebResourceResponse("image/gif", null,
                ByteArrayInputStream(TRANSPARENT_GIF))
            "xmlhttprequest" -> WebResourceResponse("application/json", "UTF-8",
                ByteArrayInputStream(BLOCKED_JSON_BYTES))
            else -> WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(EMPTY_BYTES))
        }
    }

    fun getRuleCount(): Int = exactHosts.size + hostsFileHosts.size +
        getNetworkFilterCount() +
        cosmeticBlockFilters.size + cosmeticExceptionFilters.size
    fun getHostsFileRuleCount(): Int = hostsFileHosts.size

    fun getImportedHostsRuleCount(): Int = sourceRuleCounts.values.sum()
    fun getNetworkFilterCount(): Int = imageLiterals.size + networkBlockFilters.size + networkExceptionFilters.size
    fun getCosmeticFilterCount(): Int = cosmeticBlockFilters.size + cosmeticExceptionFilters.size

    suspend fun setHostsSourceEnabled(context: Context, sourceKey: String, enable: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (enable) {
                if (!enabledHostsSources.add(sourceKey)) {
                    if (!disabledHostsSources.remove(sourceKey)) return@withContext Result.success(Unit)
                } else {
                    disabledHostsSources.remove(sourceKey)
                }
            } else {
                if (!disabledHostsSources.add(sourceKey)) return@withContext Result.success(Unit)
                enabledHostsSources.remove(sourceKey)
            }
            rebuildHostsFromSourceContents(context)
            saveSourcesRegistry(context)
            invalidateCache()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeHostsSource(context: Context, sourceKey: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            enabledHostsSources.remove(sourceKey)
            disabledHostsSources.remove(sourceKey)
            sourceRuleCounts.remove(sourceKey)
            customSourceNames.remove(sourceKey)
            AdBlockFilterCache.removeSourceContent(context, sourceKey)
            if (sourceKey.startsWith("http://") || sourceKey.startsWith("https://")) {
                // Issue #1076: the 24h URL cache outlives the source registry —
                // evict it so a re-added link downloads fresh instead of
                // restoring the deleted snapshot.
                AdBlockFilterCache.removeUrlContent(context, sourceKey)
            }
            rebuildHostsFromSourceContents(context)
            saveSourcesRegistry(context)
            invalidateCache()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun rebuildHostsFromSourceContents(context: Context) {
        hostsFileHosts.clear()
        exactHosts.clear()
        imageLiterals.clear()
        networkBlockFilters.clear()
        networkExceptionFilters.clear()
        anchorDomainIndex.clear()
        exceptionAnchorDomainIndex.clear()
        cosmeticBlockFilters.clear()
        cosmeticExceptionFilters.clear()
        scriptletRules.clear()

        val activeSources = enabledHostsSources.toList()
        for (sourceKey in activeSources) {
            val content = AdBlockFilterCache.getSourceContent(context, sourceKey) ?: continue
            val count = parseFilterContent(content)
            sourceRuleCounts[sourceKey] = count
        }
        rebuildUnanchoredIndex()
    }

    fun getStats(): Map<String, Int> = mapOf(
        "exactHosts" to exactHosts.size,
        "hostsFile" to hostsFileHosts.size,
        "networkBlock" to networkBlockFilters.size + imageLiterals.size,
        "networkException" to networkExceptionFilters.size,
        "cosmeticBlock" to cosmeticBlockFilters.size,
        "cosmeticException" to cosmeticExceptionFilters.size,
        "scriptlets" to scriptletRules.size
    )

    private fun resetEngineRules() {
        exactHosts.clear()
        imageLiterals.clear()
        hostsFileHosts.clear()
        networkBlockFilters.clear()
        networkExceptionFilters.clear()
        anchorDomainIndex.clear()
        exceptionAnchorDomainIndex.clear()
        cosmeticBlockFilters.clear()
        cosmeticExceptionFilters.clear()
        scriptletRules.clear()
        unanchoredFilterIndex.clear()
        synchronized(blockResultCache) { blockResultCache.clear() }
        bumpCosmeticVersion()
    }

    private fun ingestFilterContent(sourceKey: String, content: String): Int {
        val count = parseFilterContent(content)
        enabledHostsSources.add(sourceKey)
        disabledHostsSources.remove(sourceKey)
        sourceRuleCounts[sourceKey] = count
        return count
    }

    private suspend fun loadSourceContent(context: Context, sourceKey: String): String? {
        AdBlockFilterCache.getSourceContent(context, sourceKey)?.let { return it }
        if (sourceKey.startsWith("http://") || sourceKey.startsWith("https://")) {
            return AdBlockFilterCache.getCachedUrlContent(context, sourceKey)
        }
        return null
    }

    suspend fun prepareRuntimeFilters(
        context: Context,
        enabled: Boolean,
        customRules: List<String> = emptyList(),
        subscriptionUrls: List<String> = emptyList(),
        refreshSources: Boolean = true
    ) = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            if (!enabled) {
                setEnabled(false)
                return@withLock
            }
            // Drop matches before the lists are cleared so a WebView thread
            // cannot walk a half-reset engine.
            setEnabled(false)
            val selected = subscriptionUrls.map { it.trim() }.filter { it.isNotEmpty() }
            lastPrepSelected = selected
            lastPrepCustomRules = customRules
            if (selected.isEmpty()) {
                loadHostsRules(context)
                customRules.forEach { parseAndAddRule(it) }
                setEnabled(true)
                if (refreshSources) kickSourceRefresh(context, refreshableKeys(selected))
                return@withLock
            }
            reingestSelected(context, selected, customRules)
            setEnabled(true)
            if (refreshSources) kickSourceRefresh(context, refreshableKeys(selected))
        }
    }

    suspend fun installCompiledRules(readRules: ((String) -> Unit) -> Unit) = withContext(Dispatchers.IO) {
        engineMutex.withLock {
            setEnabled(false)
            initialize()
            readRules(::parseAndAddRule)
            setEnabled(true)
        }
    }

    /** http(s) sources eligible for background refresh: this app's subscriptions plus
     *  whatever Hosts Blocking has enabled, since both feed the compiled rule set. */
    private fun refreshableKeys(selected: List<String>): List<String> =
        (selected + enabledHostsSources)
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()

    private fun kickSourceRefresh(context: Context, keys: List<String>) {
        if (keys.isEmpty() || !refreshRunning.compareAndSet(false, true)) return
        refreshScope.launch {
            try {
                refreshDueSources(context, keys)
            } catch (e: Exception) {
                com.webtoapp.core.logging.AppLogger.e("AdBlocker", "Background subscription refresh failed", e)
            } finally {
                refreshRunning.set(false)
            }
        }
    }

    /**
     * Re-downloads every source whose `! Expires:` interval has elapsed and rebuilds the
     * engine from the fresh on-disk content. Fail-soft per source: a failed download
     * backs off for an hour and keeps the previously ingested content. Safe to call from
     * the background [kickSourceRefresh] coroutine — the rebuild phase takes the engine
     * mutex so it never races a concurrent [prepareRuntimeFilters].
     *
     * @param forceNetwork bypass the 24h URL cache; tests pass false to serve updates
     *   from the cache instead of the network.
     * @return true when at least one source's content changed and the engine was rebuilt.
     */
    suspend fun refreshDueSources(
        context: Context,
        keys: List<String>,
        forceNetwork: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var changed = false
        for (key in keys) {
            val interval = sourceIntervals[key] ?: DEFAULT_REFRESH_INTERVAL_MS
            val last = sourceLastRefresh[key] ?: 0L
            if (now - last < interval) continue
            val failedAt = sourceRefreshFailures[key]
            if (failedAt != null && now - failedAt < REFRESH_FAILURE_BACKOFF_MS) continue

            val before = loadSourceContent(context, key)
            val result = importHostsFromUrl(key, context, forceNetwork = forceNetwork)
            if (result.isSuccess) {
                if (loadSourceContent(context, key) != before) changed = true
            } else {
                sourceRefreshFailures[key] = now
                com.webtoapp.core.logging.AppLogger.w(
                    "AdBlocker",
                    "Subscription refresh failed for $key: ${result.exceptionOrNull()?.message}"
                )
            }
        }
        if (changed) {
            engineMutex.withLock {
                rebuildEngine(context)
            }
        }
        changed
    }

    private suspend fun reingestSelected(context: Context, selected: List<String>, customRules: List<String>) {
        resetEngineRules()
        for (sourceKey in selected) {
            ingestSourceKey(context, sourceKey)
        }
        customRules.forEach { parseAndAddRule(it) }
        rebuildUnanchoredIndex()
    }

    /** Rebuild after a refresh: same rule universe as the last [prepareRuntimeFilters]. */
    private suspend fun rebuildEngine(context: Context) {
        resetEngineRules()
        if (lastPrepSelected.isEmpty()) {
            val legacy = File(context.filesDir, "adblock_hosts.txt")
            if (legacy.exists()) hostsFileHosts.addAll(legacy.readLines().filter { it.isNotBlank() })
            for (key in enabledHostsSources.toList()) {
                ingestSourceKey(context, key)
            }
        } else {
            for (key in lastPrepSelected) {
                ingestSourceKey(context, key)
            }
        }
        lastPrepCustomRules.forEach { parseAndAddRule(it) }
        rebuildUnanchoredIndex()
        saveCompiledStateToCache(context)
    }

    private suspend fun ingestSourceKey(context: Context, sourceKey: String) {
        val content = loadSourceContent(context, sourceKey)
        if (content != null) {
            ingestFilterContent(sourceKey, content)
        } else if (sourceKey.startsWith("http://") || sourceKey.startsWith("https://")) {
            importHostsFromUrl(sourceKey, context)
        }
    }

    /**
     * Text bundled into the generated APK as `assets/wta_adblock_compiled.txt`.
     *
     * This must not build a matching engine. uBlock + AdGuard Base + AdGuard DNS
     * is tens of megabytes; parsing every rule into filter objects (and the old
     * unanchored-index copy) ran after the template repack had already reported
     * 70%, so the build looked frozen on "Repacking base template...". The shell
     * parses the bundled text itself at launch, on a background thread, so
     * export only has to keep the rule lines.
     */
    suspend fun compileRulesText(
        context: Context,
        subscriptionUrls: List<String> = emptyList(),
        customRules: List<String> = emptyList()
    ): String {
        val selected = subscriptionUrls.map { it.trim() }.filter { it.isNotEmpty() }
        if (selected.isEmpty()) {
            // No per-app subscriptions: ship whatever the hosts cache already compiled.
            val compiler = AdBlocker()
            compiler.loadHostsRules(context)
            customRules.forEach { compiler.parseAndAddRule(it) }
            return compiler.getCompiledRulesText()
        }
        val out = StringBuilder()
        for (sourceKey in selected) {
            coroutineContext.ensureActive()
            val content = loadOrFetchFilterText(context, sourceKey) ?: continue
            appendExportableRules(out, content)
        }
        customRules.forEach { rule ->
            val trimmed = rule.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("!") && !trimmed.startsWith("[")) {
                if (out.isNotEmpty()) out.append('\n')
                out.append(trimmed)
            }
        }
        return out.toString()
    }

    /** Cached subscription body, or a download that is stored without parsing it. */
    private suspend fun loadOrFetchFilterText(context: Context, sourceKey: String): String? {
        loadSourceContent(context, sourceKey)?.let { return it }
        if (!sourceKey.startsWith("http://") && !sourceKey.startsWith("https://")) return null
        val downloaded = downloadFilterText(sourceKey) ?: return null
        AdBlockFilterCache.cacheUrlContent(context, sourceKey, downloaded)
        AdBlockFilterCache.saveSourceContent(context, sourceKey, downloaded)
        return downloaded
    }

    private suspend fun downloadFilterText(url: String): String? = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.setRequestProperty("User-Agent", "WebToApp/1.0")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun appendExportableRules(out: StringBuilder, content: String) {
        val isAbpFormat = content.lineSequence().take(20).any { line ->
            val t = line.trim()
            t.startsWith("[Adblock") || t.startsWith("!") || t.startsWith("||") ||
                t.startsWith("@@") || t.contains("##") || t.contains("#@#")
        }
        var seen = 0
        for (line in content.lineSequence()) {
            if (seen++ % 4096 == 0) coroutineContext.ensureActive()
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("!")) continue
            if (trimmed.startsWith("[") ||
                (trimmed.startsWith("#") && !trimmed.startsWith("##") &&
                    !trimmed.startsWith("#@#") && !trimmed.startsWith("#%#") &&
                    !trimmed.startsWith("##+"))
            ) {
                continue
            }
            val exported = if (isAbpFormat) {
                trimmed
            } else {
                val host = parseHostLine(trimmed)
                if (host != null && isValidHost(host)) "||${host.lowercase()}^" else null
            } ?: continue
            if (out.isNotEmpty()) out.append('\n')
            out.append(exported)
        }
    }

    fun getCompiledRulesText(): String = buildString {
        imageLiterals.forEach { append(it).append("\$image\n") }
        exactHosts.forEach { append("||").append(it).append("^\n") }
        hostsFileHosts.forEach { append("||").append(it).append("^\n") }
        networkBlockFilters.forEach { if (it.rawRule.isNotEmpty()) append(it.rawRule).append("\n") }
        networkExceptionFilters.forEach { if (it.rawRule.isNotEmpty()) append(it.rawRule).append("\n") }
        cosmeticBlockFilters.forEach { if (it.rawRule.isNotEmpty()) append(it.rawRule).append("\n") }
        cosmeticExceptionFilters.forEach { if (it.rawRule.isNotEmpty()) append(it.rawRule).append("\n") }
    }.trimEnd()

    fun addRule(rule: String) {
        parseAndAddRule(rule)
        rebuildUnanchoredIndex()
        synchronized(blockResultCache) { blockResultCache.clear() }
        bumpCosmeticVersion()
    }

    fun removeRule(rule: String) {
        if (rule.endsWith("\$image")) imageLiterals.remove(rule.removeSuffix("\$image"))
        exactHosts.remove(rule)
        networkBlockFilters.removeAll { it.rawRule == rule }
        networkExceptionFilters.removeAll { it.rawRule == rule }
        cosmeticBlockFilters.removeAll { it.rawRule == rule }
        cosmeticExceptionFilters.removeAll { it.rawRule == rule }
        rebuildUnanchoredIndex()
        synchronized(blockResultCache) { blockResultCache.clear() }
        bumpCosmeticVersion()
    }

    fun clearRules() {
        exactHosts.clear()
        imageLiterals.clear()
        unanchoredFilterIndex.clear()
        networkBlockFilters.clear()
        networkExceptionFilters.clear()
        anchorDomainIndex.clear()
        exceptionAnchorDomainIndex.clear()
        cosmeticBlockFilters.clear()
        cosmeticExceptionFilters.clear()
        scriptletRules.clear()
        blockResultCache.clear()
        bumpCosmeticVersion()
    }

    suspend fun clearHostsFileRules(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val sourceKeys = (enabledHostsSources + disabledHostsSources).toList()
            hostsFileHosts.clear()
            exactHosts.clear()
            imageLiterals.clear()
            enabledHostsSources.clear()
            disabledHostsSources.clear()
            sourceRuleCounts.clear()
            customSourceNames.clear()
            sourceLastRefresh.clear()
            sourceIntervals.clear()
            sourceRefreshFailures.clear()
            networkBlockFilters.clear()
            networkExceptionFilters.clear()
            anchorDomainIndex.clear()
            exceptionAnchorDomainIndex.clear()
            cosmeticBlockFilters.clear()
            cosmeticExceptionFilters.clear()
            scriptletRules.clear()
            for (key in sourceKeys) {
                AdBlockFilterCache.removeSourceContent(context, key)
                if (key.startsWith("http://") || key.startsWith("https://")) {
                    AdBlockFilterCache.removeUrlContent(context, key)
                }
            }
            synchronized(blockResultCache) { blockResultCache.clear() }
            rebuildUnanchoredIndex()
            bumpCosmeticVersion()
            saveHostsRules(context)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getEnabledHostsSources(): Set<String> = enabledHostsSources.toSet()
    fun isHostsSourceEnabled(url: String): Boolean = enabledHostsSources.contains(url)
    fun getDisabledHostsSources(): Set<String> = disabledHostsSources.toSet()
    fun isHostsSourceDisabled(url: String): Boolean = disabledHostsSources.contains(url)
    fun getSourceRuleCount(sourceKey: String): Int = sourceRuleCounts[sourceKey] ?: 0
    fun getAllDownloadedSourceKeys(): Set<String> = enabledHostsSources + disabledHostsSources
    fun isHostsSourceDownloaded(url: String): Boolean =
        enabledHostsSources.contains(url) || disabledHostsSources.contains(url)

    /**
     * User-imported sources (file picks / custom URLs) as listable entries, i.e. registry
     * keys that are not one of the preset [getPopularHostsSources] URLs. Preset sources
     * keep their hardcoded [HostsSource] metadata; custom ones resolve their display name
     * from the import-time metadata (registry v2) with structural fallbacks.
     */
    fun getCustomHostsSources(): List<HostsSource> {
        val presetUrls = getPopularHostsSources().map { it.url }.toSet()
        return (enabledHostsSources + disabledHostsSources)
            .filter { it !in presetUrls }
            .map { key ->
                HostsSource(
                    name = customSourceNames[key] ?: fallbackSourceName(key),
                    url = key,
                    description = key
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    private fun fallbackSourceName(key: String): String {
        if (key.startsWith("file:")) {
            return extractSourceDisplayName(key)
                ?: java.util.Locale.ROOT.let { key.removePrefix("file:").takeLast(48) }
        }
        return runCatching { java.net.URI(key).host }.getOrNull()
            ?: key.takeLast(48)
    }

    private fun extractSourceDisplayName(rawUri: String): String? {
        val raw = rawUri.substringAfterLast('/')
            .substringBefore('?')
            .substringBefore('#')
        val decoded = android.net.Uri.decode(raw).trim()
        return decoded.ifBlank { null }
    }

    /** Cosmetic / injection delimiters, longest first so `#@?#` wins over `#@`-prefixed
     *  shorter matches when scanning. */
    private val RULE_DELIMITERS = listOf("#@$#", "#$#", "#@?#", "#?#", "#@#", "##")

    private fun parseAndAddRule(rawRule: String) {
        val rule = rawRule.trim()
        if (rule.isEmpty() || rule.startsWith("!") || rule.startsWith("[")) return

        if (rule.endsWith("\$image")) {
            val literal = rule.removeSuffix("\$image")
            if (literal.length in 1..MAX_ABP_PATTERN_LEN && literal.all(::isImageLiteralChar)) {
                imageLiterals.add(literal)
                return
            }
        }

        // Scriptlets first: `##+js(...)` and `#%#//scriptlet(...)` also contain cosmetic
        // delimiters, and parsing them as selectors yielded invalid CSS that poisoned
        // hide batches while the scriptlet parsers below were unreachable dead code.
        if (rule.contains("##+js(") || rule.contains("#%#//scriptlet(")) {
            parseScriptletRule(rule)
            return
        }
        // Scriptlet exceptions are unsupported; drop them instead of letting the
        // `+js(...)` payload reach the stylesheet as an invalid selector.
        if (rule.contains("#@#+js(") || rule.contains("#@#//scriptlet(")) return

        if (rule.startsWith("||")) {
            parseNetworkFilter(rule)
            return
        }

        val (idx, delim) = RULE_DELIMITERS
            .map { d -> rule.indexOf(d) to d }
            .filter { it.first >= 0 }
            .minByOrNull { it.first }
            ?: run {
                parseNetworkFilter(rule)
                return
            }

        when (delim) {
            "#$#", "#@$#" -> parseCssInjection(rule, idx, delim, isException = delim == "#@$#")
            else -> parseCosmeticFilter(rule, idx, delim, isException = delim.startsWith("#@"))
        }
    }

    private fun parseCosmeticFilter(rule: String, idx: Int, delimiter: String, isException: Boolean) {
        val domainPart = rule.substring(0, idx)
        var selector = rule.substring(idx + delimiter.length).trim()
        if (selector.isEmpty()) return

        // uBO style override (`##sel:style(decl)`): restyle matches instead of hiding
        // them. The pseudo is not valid CSS, so it must never reach the stylesheet raw.
        var styleOverride: String? = null
        val styleIdx = selector.lastIndexOf(STYLE_PSEUDO)
        if (styleIdx >= 0 && selector.endsWith(")")) {
            val body = selector.substring(styleIdx + STYLE_PSEUDO.length, selector.length - 1)
            selector = selector.substring(0, styleIdx).trim()
            // Braces in the body would terminate the generated CSS rule early.
            val normalizedBody = body.replace("{", "").replace("}", "").trim()
            styleOverride = if (normalizedBody.endsWith(";")) normalizedBody else "$normalizedBody;"
            if (selector.isEmpty() || styleOverride.isEmpty()) return
        }

        var proceduralOps: List<String>? = null
        var proceduralRaw: String? = null
        val proc = parseProceduralSelector(selector)
        if (proc != null) {
            proceduralOps = proc.ops
            proceduralRaw = selector
            selector = proc.base
        } else if (PROCEDURAL_PSEUDO_CLASSES.any { selector.contains(it) } ||
            SUPPORTED_PROCEDURAL_PSEUDOS.any { selector.contains(it) }
        ) {
            // Unsupported or nested procedural syntax is not valid CSS; ingesting it
            // raw would invalidate the whole comma-joined batch it lands in (#823).
            return
        }

        val (domains, excludedDomains) = parseDomainList(domainPart)

        val filter = CosmeticFilter(
            selector = selector,
            isException = isException,
            domains = domains,
            excludedDomains = excludedDomains,
            rawRule = rule,
            styleOverride = styleOverride,
            proceduralOps = proceduralOps,
            proceduralRaw = proceduralRaw
        )

        if (isException) cosmeticExceptionFilters.add(filter)
        else cosmeticBlockFilters.add(filter)
    }

    /** Procedural pseudo-classes implemented by the page-side observer script. */
    private val SUPPORTED_PROCEDURAL_PSEUDOS = listOf(":has-text(", ":upward(", ":remove(")

    private data class ProceduralParse(val base: String, val ops: List<String>)

    /**
     * Splits a selector into its plain-CSS base and a chain of top-level procedural
     * pseudo-classes (`:has-text()`, `:upward()`, `:remove()`), encoded as `t:text`,
     * `u:arg` and `r` ops. Returns null — i.e. "drop the rule" — when the syntax is
     * unsupported: pseudos nested inside another pseudo (e.g. `:has(span:has-text(x))`),
     * text between pseudos, unbalanced parens, or an empty base selector.
     */
    private fun parseProceduralSelector(selector: String): ProceduralParse? {
        var depth = 0
        var nested = false
        val tops = mutableListOf<Pair<Int, String>>()
        for (i in selector.indices) {
            when {
                selector[i] == '(' -> depth++
                selector[i] == ')' -> depth--
                else -> SUPPORTED_PROCEDURAL_PSEUDOS.firstOrNull { selector.startsWith(it, i) }?.let { name ->
                    if (depth == 0) tops.add(i to name) else nested = true
                }
            }
        }
        if (nested || tops.isEmpty()) return null

        val base = selector.substring(0, tops.first().first).trim()
        if (base.isEmpty()) return null

        val ops = mutableListOf<String>()
        var cursor = tops.first().first
        for ((idx, name) in tops) {
            if (idx != cursor) return null
            val open = idx + name.length - 1
            var d = 0
            var j = open
            while (j < selector.length) {
                if (selector[j] == '(') d++
                else if (selector[j] == ')') {
                    d--
                    if (d == 0) break
                }
                j++
            }
            if (j >= selector.length) return null
            val arg = selector.substring(open + 1, j).trim()
            ops.add(
                when (name) {
                    ":has-text(" -> "t:$arg"
                    ":upward(" -> "u:$arg"
                    else -> "r"
                }
            )
            cursor = j + 1
        }
        if (cursor != selector.length) return null
        return ProceduralParse(base, ops)
    }

    /** AdGuard CSS-injection rule (`domain#$#rule`, cancelled by `domain#@$#rule`). */
    private fun parseCssInjection(rule: String, idx: Int, delimiter: String, isException: Boolean) {
        val domainPart = rule.substring(0, idx)
        val css = rule.substring(idx + delimiter.length).trim()
        if (css.isEmpty() || !css.contains("{") || !css.contains("}")) return

        val (domains, excludedDomains) = parseDomainList(domainPart)

        val filter = CosmeticFilter(
            selector = "",
            isException = isException,
            domains = domains,
            excludedDomains = excludedDomains,
            rawRule = rule,
            injectedCss = css
        )

        if (isException) cosmeticExceptionFilters.add(filter)
        else cosmeticBlockFilters.add(filter)
    }

    private fun parseScriptletRule(rule: String) {
        val domainEnd = rule.indexOfFirst { it == '#' }
        val domainPart = if (domainEnd > 0) rule.substring(0, domainEnd) else ""
        val (domains, _) = parseDomainList(domainPart)

        val scriptletMatch = Regex("(?:scriptlet|js)\\((.+)\\)").find(rule) ?: return
        val args = scriptletMatch.groupValues[1].split(",").map { it.trim().removeSurrounding("'").removeSurrounding("\"") }
        if (args.isEmpty()) return

        val js = generateScriptlet(args[0], args.drop(1))
        if (js.isNotEmpty()) {
            scriptletRules.add(domains to js)
        }
    }

    private fun parseNetworkFilter(rule: String) {
        var raw = rule
        val isException = raw.startsWith("@@")
        if (isException) raw = raw.removePrefix("@@")

        val dollarIdx = raw.lastIndexOf('$')
        var patternPart = raw
        var modifierPart = ""
        if (dollarIdx > 0) {

            val beforeDollar = raw.substring(0, dollarIdx)
            if (isValidModifierPart(raw.substring(dollarIdx + 1))) {
                patternPart = beforeDollar
                modifierPart = raw.substring(dollarIdx + 1)
            }
        }

        var thirdPartyOnly = false
        var firstPartyOnly = false
        var matchCase = false
        val domainConstraints = mutableSetOf<String>()
        val excludedDomainConstraints = mutableSetOf<String>()
        val allowedTypes = mutableSetOf<ResourceType>()
        val excludedTypes = mutableSetOf<ResourceType>()

        if (modifierPart.isNotEmpty()) {
            modifierPart.split(",").forEach { mod ->
                val m = mod.trim().lowercase()
                when {
                    m == "third-party" || m == "3p" -> thirdPartyOnly = true
                    m == "~third-party" || m == "first-party" || m == "1p" -> firstPartyOnly = true
                    m == "match-case" -> matchCase = true
                    m == "important" -> {  }
                    m.startsWith("domain=") -> {
                        m.removePrefix("domain=").split("|").forEach { d ->
                            if (d.startsWith("~")) excludedDomainConstraints.add(d.removePrefix("~"))
                            else domainConstraints.add(d)
                        }
                    }
                    m.startsWith("~") -> {
                        TYPE_MODIFIERS[m.removePrefix("~")]?.let { excludedTypes.add(it) }
                    }
                    else -> {
                        TYPE_MODIFIERS[m]?.let { allowedTypes.add(it) }
                    }
                }
            }
        }

        var anchorDomain: String? = null
        if (patternPart.startsWith("||")) {
            val domainEnd = patternPart.indexOfFirst { it == '^' || it == '/' || it == '*' || it == '$' }
            anchorDomain = if (domainEnd > 2) patternPart.substring(2, domainEnd).lowercase()
            else patternPart.removePrefix("||").removeSuffix("^").removeSuffix("$").lowercase()
        }

        if (anchorDomain != null && !anchorDomain.contains('*') &&
            (patternPart == "||$anchorDomain^" || patternPart == "||$anchorDomain" ||
             patternPart == "||$anchorDomain^|") &&
            modifierPart.isEmpty() && !isException) {
            exactHosts.add(anchorDomain)
            return
        }

        val regexSource = translateAbpPattern(patternPart)

        val filter = NetworkFilter(
            pattern = patternPart,
            regexSource = regexSource,
            isException = isException,
            matchCase = matchCase,
            domains = domainConstraints.toSet(),
            excludedDomains = excludedDomainConstraints.toSet(),
            allowedTypes = allowedTypes.toSet().ifEmpty { null },
            excludedTypes = excludedTypes.toSet(),
            thirdPartyOnly = thirdPartyOnly,
            firstPartyOnly = firstPartyOnly,
            anchorDomain = anchorDomain,
            rawRule = rule
        )

        if (anchorDomain != null && !anchorDomain.contains('*')) {
            if (isException) {
                val idx = networkExceptionFilters.size
                networkExceptionFilters.add(filter)
                exceptionAnchorDomainIndex.getOrPut(anchorDomain) { mutableListOf() }.add(idx)
            } else {
                val idx = networkBlockFilters.size
                networkBlockFilters.add(filter)
                anchorDomainIndex.getOrPut(anchorDomain) { mutableListOf() }.add(idx)
            }
            return
        }

        if (isException) {
            val idx = networkExceptionFilters.size
            networkExceptionFilters.add(filter)
            trackUnanchored(networkExceptionFilters, idx)
        } else {
            val idx = networkBlockFilters.size
            networkBlockFilters.add(filter)
            trackUnanchored(networkBlockFilters, idx)
        }
    }

    /**
     * Decides whether the text after the last '$' is an option list ($script,
     * $third-party, $domain=…) rather than part of the pattern. The old heuristic
     * ("don't split when the pattern has an odd number of slashes", meant to protect
     * /regex/ rules) misfired on ordinary one-slash paths — ||host/path$script kept
     * the $ in the pattern, where it compiled to a dead end-anchor regex.
     * A modifier part must be a comma list of known options; anything else
     * (empty option, /regex/ leftovers like ^w+$) stays in the pattern.
     */
    private fun isValidModifierPart(part: String): Boolean {
        if (part.isBlank()) return false
        return part.split(",").all { option ->
            val o = option.trim().lowercase()
            o == "third-party" || o == "3p" || o == "~third-party" || o == "first-party" ||
                o == "1p" || o == "match-case" || o == "important" ||
                o.startsWith("domain=") ||
                (o.startsWith("~") && TYPE_MODIFIERS.containsKey(o.removePrefix("~"))) ||
                TYPE_MODIFIERS.containsKey(o)
        }
    }

    private fun parseDomainList(domainStr: String): Pair<Set<String>, Set<String>> {
        if (domainStr.isBlank()) return emptySet<String>() to emptySet()
        val include = mutableSetOf<String>()
        val exclude = mutableSetOf<String>()
        domainStr.split(",").forEach { d ->
            val trimmed = d.trim().lowercase()
            if (trimmed.startsWith("~")) exclude.add(trimmed.removePrefix("~"))
            else if (trimmed.isNotEmpty()) include.add(trimmed)
        }
        return include.toSet() to exclude.toSet()
    }

    private fun isImageLiteralChar(c: Char): Boolean = c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '-'

    private fun matchesImageLiteral(url: String): Boolean {
        if (imageLiterals.isEmpty()) return false
        if (url.any { it.code > 127 }) return imageLiterals.any { url.contains(it, ignoreCase = true) }
        var runEnd = 0
        for (start in url.indices) {
            if (!isImageLiteralChar(url[start])) continue
            if (start >= runEnd) {
                runEnd = start + 1
                while (runEnd < url.length && isImageLiteralChar(url[runEnd])) runEnd++
            }
            var end = minOf(runEnd, start + MAX_ABP_PATTERN_LEN)
            while (end > start) {
                val candidate = imageLiterals.floor(url.substring(start, end)) ?: break
                var common = 0
                while (common < candidate.length && start + common < end && url[start + common] == candidate[common]) common++
                if (common == candidate.length) return true
                end = start + common
            }
        }
        return false
    }

    private fun matchesAnyNetworkFilter(
        url: String,
        urlHost: String?,
        pageHost: String?,
        resType: ResourceType,
        isThirdParty: Boolean,
        filters: List<NetworkFilter>
    ): Boolean {

        val domainIndex = when {
            filters === networkBlockFilters -> anchorDomainIndex
            filters === networkExceptionFilters -> exceptionAnchorDomainIndex
            else -> null
        }

        if (urlHost != null && domainIndex != null) {
            var domain: String = urlHost
            while (domain.contains('.')) {
                domainIndex[domain]?.forEach { idx ->
                    val filter = filters[idx]
                    if (matchesNetworkFilter(filter, url, urlHost, pageHost, resType, isThirdParty)) {
                        return true
                    }
                }
                domain = domain.substringAfter('.')
            }
            domainIndex[domain]?.forEach { idx ->
                val filter = filters[idx]
                if (matchesNetworkFilter(filter, url, urlHost, pageHost, resType, isThirdParty)) {
                    return true
                }
            }
        }

        if (domainIndex != null) {
            // With an anchor index in place, every rule carrying an anchorDomain was
            // already consulted above; walk only the un-indexed remainder instead of
            // re-scanning the full list and skipping them one by one.
            val fallback = unanchoredFilterIndex[filters]
            if (fallback != null) {
                for (idx in fallback) {
                    val filter = filters[idx]
                    if (matchesNetworkFilter(filter, url, urlHost, pageHost, resType, isThirdParty)) {
                        return true
                    }
                }
            }
        } else {
            for (filter in filters) {
                if (matchesNetworkFilter(filter, url, urlHost, pageHost, resType, isThirdParty)) {
                    return true
                }
            }
        }
        return false
    }

    private fun matchesNetworkFilter(
        filter: NetworkFilter,
        url: String,
        urlHost: String?,
        pageHost: String?,
        resType: ResourceType,
        isThirdParty: Boolean
    ): Boolean {

        if (filter.allowedTypes != null && resType !in filter.allowedTypes) return false
        if (resType in filter.excludedTypes) return false

        if (filter.thirdPartyOnly && !isThirdParty) return false
        if (filter.firstPartyOnly && isThirdParty) return false

        if (filter.domains.isNotEmpty() && pageHost != null) {
            if (!filter.domains.any { pageHost == it || pageHost.endsWith(".$it") }) return false
        }
        if (filter.excludedDomains.isNotEmpty() && pageHost != null) {
            if (filter.excludedDomains.any { pageHost == it || pageHost.endsWith(".$it") }) return false
        }

        val regex = filter.regex() ?: return false
        return regex.containsMatchIn(url)
    }

    private fun matchesCosmeticDomain(filter: CosmeticFilter, pageHost: String): Boolean {
        if (filter.excludedDomains.any { pageHost == it || pageHost.endsWith(".$it") }) return false
        if (filter.domains.isEmpty()) return true
        return filter.domains.any { pageHost == it || pageHost.endsWith(".$it") }
    }

    private fun matchesHostSet(host: String, hostSet: Set<String>): Boolean {
        var domain = host
        while (domain.contains('.')) {
            if (hostSet.contains(domain)) return true
            domain = domain.substringAfter('.')
        }
        return hostSet.contains(domain)
    }

    private fun extractHost(url: String): String? {

        val host = com.webtoapp.core.perf.NativePerfEngine.extractHost(url)
        if (host != null) return host.lowercase()
        return try {
            Uri.parse(url).host?.lowercase()
        } catch (e: Exception) {
            HOST_EXTRACT_REGEX.find(url)?.groupValues?.getOrNull(1)?.lowercase()
        }
    }

    private fun generateScriptlet(name: String, args: List<String>): String {
        return when (name) {
            "abort-on-property-read", "aopr" -> {
                val prop = args.getOrNull(0) ?: return ""
                """
                (function(){
                    var chain = '${prop}'.split('.');
                    var owner = window;
                    for(var i=0;i<chain.length-1;i++){
                        if(!owner[chain[i]])owner[chain[i]]={};
                        owner=owner[chain[i]];
                    }
                    var last=chain[chain.length-1];
                    Object.defineProperty(owner,last,{get:function(){throw new ReferenceError()},set:function(){}});
                })();
                """.trimIndent()
            }
            "abort-on-property-write", "aopw" -> {
                val prop = args.getOrNull(0) ?: return ""
                """
                (function(){
                    var chain='${prop}'.split('.');
                    var owner=window;
                    for(var i=0;i<chain.length-1;i++){
                        if(!owner[chain[i]])owner[chain[i]]={};
                        owner=owner[chain[i]];
                    }
                    var last=chain[chain.length-1];
                    Object.defineProperty(owner,last,{get:function(){return undefined;},set:function(){throw new Error();}});
                })();
                """.trimIndent()
            }
            "abort-current-inline-script", "acis" -> {
                val prop = args.getOrNull(0) ?: return ""
                val search = args.getOrNull(1) ?: ""
                """
                (function(){
                    var target='$prop';var needle='$search';
                    var chain=target.split('.');var owner=window;
                    for(var i=0;i<chain.length-1;i++){if(owner[chain[i]])owner=owner[chain[i]];else return;}
                    var last=chain[chain.length-1];var orig=owner[last];
                    Object.defineProperty(owner,last,{get:function(){
                        if(needle){
                            var e=new Error();if(e.stack&&e.stack.indexOf(needle)!==-1)throw new ReferenceError();
                        }else{
                            var e=new Error();var s=document.currentScript;
                            if(s&&s.textContent&&s.textContent.indexOf(target)!==-1)throw new ReferenceError();
                        }
                        return typeof orig==='function'?orig.bind(this):orig;
                    },set:function(v){orig=v;}});
                })();
                """.trimIndent()
            }
            "set-constant", "set" -> {
                val prop = args.getOrNull(0) ?: return ""
                val value = args.getOrNull(1) ?: "undefined"
                val jsValue = when(value) {
                    "true" -> "true"; "false" -> "false"
                    "null" -> "null"; "undefined" -> "undefined"
                    "noopFunc" -> "function(){}"
                    "trueFunc" -> "function(){return true;}"
                    "falseFunc" -> "function(){return false;}"
                    "emptyStr" -> "''"
                    "emptyArr" -> "[]"
                    "emptyObj" -> "{}"
                    "" -> "undefined"
                    else -> if (value.toDoubleOrNull() != null) value else "'$value'"
                }
                """
                (function(){
                    var chain='$prop'.split('.');var owner=window;
                    for(var i=0;i<chain.length-1;i++){
                        if(!owner[chain[i]])owner[chain[i]]={};
                        owner=owner[chain[i]];
                    }
                    var last=chain[chain.length-1];
                    try{Object.defineProperty(owner,last,{value:$jsValue,writable:false,configurable:true});}catch(e){/* expected */}
                })();
                """.trimIndent()
            }
            "remove-attr", "ra" -> {
                val attrs = args.getOrNull(0) ?: return ""
                val selector = args.getOrNull(1) ?: "*"
                """
                (function(){
                    var attrs='$attrs'.split('|');var sel='$selector';
                    function clean(){
                        document.querySelectorAll(sel).forEach(function(el){
                            attrs.forEach(function(a){el.removeAttribute(a);});
                        });
                    }
                    clean();
                    var target=document.documentElement||document.body;
                    if(target instanceof Node)new MutationObserver(function(){clean();}).observe(target,{childList:true,subtree:true,attributes:true});
                })();
                """.trimIndent()
            }
            "remove-class", "rc" -> {
                val classes = args.getOrNull(0) ?: return ""
                val selector = args.getOrNull(1) ?: "*"
                """
                (function(){
                    var cls='$classes'.split('|');var sel='$selector';
                    function clean(){
                        document.querySelectorAll(sel).forEach(function(el){
                            cls.forEach(function(c){el.classList.remove(c);});
                        });
                    }
                    clean();
                    var target=document.documentElement||document.body;
                    if(target instanceof Node)new MutationObserver(function(){clean();}).observe(target,{childList:true,subtree:true,attributes:true});
                })();
                """.trimIndent()
            }
            "nano-setInterval-booster", "nano-sib" -> {
                val needle = args.getOrNull(0) ?: ""
                val delay = args.getOrNull(1) ?: "1000"
                val boost = args.getOrNull(2) ?: "0.05"
                """
                (function(){
                    var needle='$needle';var delay=$delay;var boost=$boost;
                    var orig=window.setInterval;
                    window.setInterval=function(fn,ms){
                        var s=typeof fn==='function'?fn.toString():''+fn;
                        if((!needle||s.indexOf(needle)!==-1)&&ms==delay)ms=ms*boost;
                        return orig.call(this,fn,ms);
                    };
                })();
                """.trimIndent()
            }
            "nano-setTimeout-booster", "nano-stb" -> {
                val needle = args.getOrNull(0) ?: ""
                val delay = args.getOrNull(1) ?: "1000"
                val boost = args.getOrNull(2) ?: "0.05"
                """
                (function(){
                    var needle='$needle';var delay=$delay;var boost=$boost;
                    var orig=window.setTimeout;
                    window.setTimeout=function(fn,ms){
                        var s=typeof fn==='function'?fn.toString():''+fn;
                        if((!needle||s.indexOf(needle)!==-1)&&ms==delay)ms=ms*boost;
                        return orig.call(this,fn,ms);
                    };
                })();
                """.trimIndent()
            }
            "prevent-addEventListener", "aell" -> {
                val type = args.getOrNull(0) ?: ""
                val needle = args.getOrNull(1) ?: ""
                """
                (function(){
                    var type='$type';var needle='$needle';
                    var orig=EventTarget.prototype.addEventListener;
                    EventTarget.prototype.addEventListener=function(t,fn,o){
                        if(type&&t!==type)return orig.call(this,t,fn,o);
                        if(needle){var s=typeof fn==='function'?fn.toString():'';if(s.indexOf(needle)===-1)return orig.call(this,t,fn,o);}
                        return undefined;
                    };
                })();
                """.trimIndent()
            }
            "prevent-fetch", "no-fetch-if" -> {
                val needle = args.getOrNull(0) ?: ""
                """
                (function(){
                    var needle='$needle';var orig=window.fetch;
                    window.fetch=function(){
                        var url=typeof arguments[0]==='string'?arguments[0]:(arguments[0]&&arguments[0].url)||'';
                        if(!needle||url.indexOf(needle)!==-1)return Promise.resolve(new Response('',{status:200}));
                        return orig.apply(this,arguments);
                    };
                })();
                """.trimIndent()
            }
            "prevent-xhr", "no-xhr-if" -> {
                val needle = args.getOrNull(0) ?: ""
                """
                (function(){
                    var needle='$needle';var origOpen=XMLHttpRequest.prototype.open;
                    XMLHttpRequest.prototype.open=function(m,u){
                        this.__wta_url=u;return origOpen.apply(this,arguments);
                    };
                    var origSend=XMLHttpRequest.prototype.send;
                    XMLHttpRequest.prototype.send=function(){
                        if(needle&&this.__wta_url&&this.__wta_url.indexOf(needle)!==-1){
                            Object.defineProperty(this,'readyState',{value:4});
                            Object.defineProperty(this,'status',{value:200});
                            Object.defineProperty(this,'responseText',{value:''});
                            Object.defineProperty(this,'response',{value:''});
                            this.dispatchEvent(new Event('load'));return;
                        }
                        return origSend.apply(this,arguments);
                    };
                })();
                """.trimIndent()
            }
            else -> ""
        }
    }

    suspend fun importHostsFromFile(context: Context, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(Exception("Cannot open file"))
            val content = inputStream.use { stream -> stream.bufferedReader().readText() }
            val count = parseFilterContent(content)
            val sourceKey = "file:${uri}"
            enabledHostsSources.add(sourceKey)
            disabledHostsSources.remove(sourceKey)
            sourceRuleCounts[sourceKey] = count
            val resolverDisplayName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx)?.trim() else null
            }
            customSourceNames[sourceKey] = resolverDisplayName
                ?: extractSourceDisplayName(uri.toString())
                ?: "custom-filters"
            AdBlockFilterCache.saveSourceContent(context, sourceKey, content)
            saveSourcesRegistry(context)
            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importHostsFromUrl(url: String, context: Context? = null): Result<Int> =
        importHostsFromUrl(url, context, null)

    suspend fun importHostsFromUrl(
        url: String,
        context: Context? = null,
        displayName: String? = null,
        forceNetwork: Boolean = false,
        onProgress: ((DownloadProgress) -> Unit)? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {

            var content: String? = null
            if (context != null && !forceNetwork) {
                content = AdBlockFilterCache.getCachedUrlContent(context, url)
            }

            if (content == null) {

                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.setRequestProperty("User-Agent", "WebToApp/1.0")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    connection.disconnect()
                    return@withContext Result.failure(
                        Exception("HTTP ${connection.responseCode}: ${connection.responseMessage}")
                    )
                }

                val totalBytes = connection.contentLengthLong
                val startTime = System.currentTimeMillis()
                content = connection.inputStream.use { stream ->
                    val buffer = ByteArray(8192)
                    val builder = StringBuilder()
                    var downloaded = 0L
                    // Progress fires per 8KB chunk (~800 callbacks for AdGuard Base);
                    // throttle UI updates to 6/sec, always emit the final one below.
                    var lastProgressAt = 0L
                    while (true) {
                        ensureActive()
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        downloaded += read
                        builder.append(String(buffer, 0, read, Charsets.UTF_8))
                        if (onProgress != null) {
                            val now = System.currentTimeMillis()
                            if (now - lastProgressAt >= 150) {
                                lastProgressAt = now
                                onProgress(
                                    DownloadProgress(
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        elapsedMillis = now - startTime
                                    )
                                )
                            }
                        }
                    }
                    builder.toString()
                }
                connection.disconnect()

                if (context != null) {
                    AdBlockFilterCache.cacheUrlContent(context, url, content)
                }
            }

            onProgress?.invoke(
                DownloadProgress(
                    downloadedBytes = content.length.toLong(),
                    totalBytes = content.length.toLong(),
                    elapsedMillis = 0
                )
            )

            if (context != null) {
                AdBlockFilterCache.saveSourceContent(context, url, content)
            }
            enabledHostsSources.add(url)
            disabledHostsSources.remove(url)
            sourceRuleCounts[url] = 0
            if (!displayName.isNullOrBlank()) {
                customSourceNames[url] = displayName
            } else {
                // ABP metadata header beats the URL-derived fallback so custom
                // subscriptions list under their real name (#823).
                extractListTitle(content)?.let { customSourceNames[url] = it }
            }
            sourceLastRefresh[url] = System.currentTimeMillis()
            sourceIntervals[url] = expiresIntervalMs(content)
            sourceRefreshFailures.remove(url)
            if (context != null) {
                saveSourcesRegistry(context)
            }

            val count = parseFilterContent(content)
            sourceRuleCounts[url] = count
            if (context != null) {
                saveSourcesRegistry(context)
            }
            Result.success(count)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private fun parseFilterContent(content: String): Int {
        var count = 0
        val isAbpFormat = content.lineSequence().take(20).any { line ->
            val t = line.trim()
            t.startsWith("[Adblock") || t.startsWith("!") || t.startsWith("||") ||
                t.startsWith("@@") || t.contains("##") || t.contains("#@#")
        }

        val lines = content.lineSequence().iterator()
        while (lines.hasNext()) {
            val trimmed = lines.next().trim()
            if (trimmed.isEmpty() || trimmed.startsWith("!") || trimmed.startsWith("[") || trimmed.startsWith("#")) {

                if (!trimmed.startsWith("##") && !trimmed.startsWith("#@#") && !trimmed.startsWith("#%#") && !trimmed.startsWith("##+")) {
                    continue
                }
            }

            try {
                if (isAbpFormat) {
                    parseAndAddRule(trimmed)
                    count++
                } else {
                    val host = parseHostLine(trimmed)
                    if (host != null && isValidHost(host)) {
                        hostsFileHosts.add(host.lowercase())
                        count++
                    }
                }
            } catch (oom: OutOfMemoryError) {
                runCatching { System.gc() }
                com.webtoapp.core.logging.AppLogger.w(
                    "AdBlocker",
                    "Stopped ingesting rules at #$count due to memory pressure; keeping partial rule set"
                )
                break
            }
        }
        return count
    }

    private fun parseHostLine(line: String): String? {
        if (line.startsWith("||")) {
            return line.removePrefix("||").removeSuffix("^").removeSuffix("$").trim()
        }
        val parts = line.split(WHITESPACE_REGEX)
        if (parts.size >= 2) {
            val firstPart = parts[0]
            if (firstPart == "0.0.0.0" || firstPart == "127.0.0.1" ||
                firstPart.startsWith("0.") || firstPart.startsWith("127.") ||
                firstPart == "::" || firstPart == "::1") {
                val domain = parts[1].split("#")[0].trim()
                if (domain.isNotEmpty() && domain != "localhost" && domain != "localhost.localdomain") {
                    return domain
                }
            }
        }
        if (parts.size == 1 && parts[0].contains(".") && !parts[0].contains("/")) {
            return parts[0]
        }
        return null
    }

    private fun isValidHost(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        if (host.startsWith(".") || host.endsWith(".")) return false
        if (host.contains("..")) return false
        if (host.matches(IP_ADDRESS_REGEX)) return false
        if (host == "localhost" || host == "broadcasthost" || host == "local") return false
        return true
    }

    suspend fun saveHostsRules(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        try {

            val file = File(context.filesDir, "adblock_hosts.txt")
            file.writeText(hostsFileHosts.joinToString("\n"))

            saveSourcesRegistry(context)

            saveCompiledStateToCache(context)

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun registryLine(url: String, enabled: Boolean): String {
        val count = sourceRuleCounts[url] ?: 0
        val flag = if (enabled) 1 else 0
        val name = customSourceNames[url] ?: ""
        val lastRefresh = sourceLastRefresh[url] ?: 0
        val interval = sourceIntervals[url] ?: 0
        return "$url\t$count\t$flag\t$name\t$lastRefresh\t$interval"
    }

    private fun saveSourcesRegistry(context: Context) {
        val sourcesFile = File(context.filesDir, "adblock_hosts_sources.txt")
        sourcesFile.writeText(
            buildString {
                enabledHostsSources.forEach { url -> appendLine(registryLine(url, enabled = true)) }
                disabledHostsSources.forEach { url -> appendLine(registryLine(url, enabled = false)) }
            }.trimEnd()
        )
    }

    suspend fun loadHostsRules(context: Context): Result<Int> = withContext(Dispatchers.IO) {
        try {

            val cachedState = AdBlockFilterCache.loadCompiledState(context)
            if (cachedState != null) {
                restoreFromCompiledState(cachedState)

                hydrateSourceRuleCountsFromDisk(context)
                com.webtoapp.core.logging.AppLogger.i("AdBlocker",
                    "Restored from compiled cache: ${getRuleCount()} rules")
                return@withContext Result.success(hostsFileHosts.size)
            }

            val file = File(context.filesDir, "adblock_hosts.txt")
            if (file.exists()) {
                hostsFileHosts.addAll(file.readLines().filter { it.isNotBlank() })
            }
            hydrateSourceRuleCountsFromDisk(context)
            Result.success(hostsFileHosts.size)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /**
     * Lightweight metadata-only hydration: populates [enabledHostsSources]/[disabledHostsSources]/
     * [sourceRuleCounts] from the small on-disk sources registry WITHOUT loading the full compiled
     * filter database into memory. Intended for config UI (e.g. AdBlockCard) that only needs to
     * know which hosts sources are downloaded, avoiding the heavy [loadHostsRules] path that can
     * exhaust the heap on devices with many large filter lists.
     */
    suspend fun hydrateSourcesMetadata(context: Context) = withContext(Dispatchers.IO) {
        hydrateSourceRuleCountsFromDisk(context)
    }

    private fun hydrateSourceRuleCountsFromDisk(context: Context) {
        val sourcesFile = File(context.filesDir, "adblock_hosts_sources.txt")
        if (!sourcesFile.exists()) return
        sourcesFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                val parts = line.split("\t")
                val url = parts.getOrNull(0) ?: return@forEach
                val count = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val enabledFlag = parts.getOrNull(2)
                if (enabledFlag == "0") {
                    disabledHostsSources.add(url)
                } else {
                    enabledHostsSources.add(url)
                }
                sourceRuleCounts[url] = count
                // Optional 4th column (registry v2): display name for custom sources.
                parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { customSourceNames[url] = it }
                // Optional 5th/6th columns (registry v3): refresh timestamp and interval.
                parts.getOrNull(4)?.toLongOrNull()?.let { sourceLastRefresh[url] = it }
                parts.getOrNull(5)?.toLongOrNull()?.takeIf { it > 0 }?.let { sourceIntervals[url] = it }
            }
    }

    private suspend fun saveCompiledStateToCache(context: Context) {
        val blockPatterns = networkBlockFilters.map { it.toSerializable() }
        val exceptionPatterns = networkExceptionFilters.map { it.toSerializable() }

        AdBlockFilterCache.saveCompiledState(
            context = context,
            exactHosts = exactHosts.toSet(),
            hostsFileHosts = hostsFileHosts.toSet(),
            enabledSources = enabledHostsSources.toSet(),
            disabledSources = disabledHostsSources.toSet(),
            imageLiterals = imageLiterals,
            networkBlockPatterns = blockPatterns,
            networkExceptionPatterns = exceptionPatterns,
            cosmeticBlockFilters = cosmeticBlockFilters.toList(),
            cosmeticExceptionFilters = cosmeticExceptionFilters.toList(),
            scriptletRules = scriptletRules.toList()
        )
    }

    private fun restoreFromCompiledState(state: AdBlockFilterCache.CompiledState) {
        exactHosts.clear()
        hostsFileHosts.clear()
        enabledHostsSources.clear()
        disabledHostsSources.clear()
        sourceRuleCounts.clear()
        networkBlockFilters.clear()
        networkExceptionFilters.clear()
        anchorDomainIndex.clear()
        exceptionAnchorDomainIndex.clear()
        cosmeticBlockFilters.clear()
        cosmeticExceptionFilters.clear()
        scriptletRules.clear()
        blockResultCache.clear()
        bumpCosmeticVersion()

        exactHosts.addAll(state.exactHosts)
        imageLiterals.clear()
        imageLiterals.addAll(state.imageLiterals)
        hostsFileHosts.addAll(state.hostsFileHosts)
        enabledHostsSources.addAll(state.enabledSources)
        disabledHostsSources.addAll(state.disabledSources)

        state.networkBlockFilters.forEachIndexed { idx, sf ->
            val filter = sf.toNetworkFilter()
            networkBlockFilters.add(filter)
            if (filter.anchorDomain != null && !filter.anchorDomain.contains('*')) {
                anchorDomainIndex.getOrPut(filter.anchorDomain) { mutableListOf() }.add(idx)
            }
        }

        state.networkExceptionFilters.forEachIndexed { idx, sf ->
            val filter = sf.toNetworkFilter()
            networkExceptionFilters.add(filter)
            if (filter.anchorDomain != null && !filter.anchorDomain.contains('*')) {
                exceptionAnchorDomainIndex.getOrPut(filter.anchorDomain) { mutableListOf() }.add(idx)
            }
        }

        cosmeticBlockFilters.addAll(state.cosmeticBlockFilters)
        cosmeticExceptionFilters.addAll(state.cosmeticExceptionFilters)
        scriptletRules.addAll(state.scriptletRules)
        rebuildUnanchoredIndex()
    }

    private fun NetworkFilter.toSerializable() = AdBlockFilterCache.SerializableNetworkFilter(
        pattern = pattern,
        isException = isException,
        matchCase = matchCase,
        domains = domains,
        excludedDomains = excludedDomains,
        allowedTypeNames = allowedTypes?.map { it.name }?.toSet(),
        excludedTypeNames = excludedTypes.map { it.name }.toSet(),
        thirdPartyOnly = thirdPartyOnly,
        firstPartyOnly = firstPartyOnly,
        anchorDomain = anchorDomain
    )

    private fun AdBlockFilterCache.SerializableNetworkFilter.toNetworkFilter() = NetworkFilter(
        pattern = pattern,
        regexSource = translateAbpPattern(pattern),
        isException = isException,
        matchCase = matchCase,
        domains = domains,
        excludedDomains = excludedDomains,
        allowedTypes = allowedTypeNames?.mapNotNull { name ->
            try { ResourceType.valueOf(name) } catch (_: Exception) { null }
        }?.toSet(),
        excludedTypes = excludedTypeNames.mapNotNull { name ->
            try { ResourceType.valueOf(name) } catch (_: Exception) { null }
        }.toSet(),
        thirdPartyOnly = thirdPartyOnly,
        firstPartyOnly = firstPartyOnly,
        anchorDomain = anchorDomain
    )
}

private const val MAX_ABP_PATTERN_LEN = 1024
private val MAX_CONSECUTIVE_STARS_REGEX = Regex("\\*{2,}(?:\\^\\*{2,})?")

/**
 * Cheap half of rule compilation: ABP syntax -> regex source string.
 * Runs at import for every rule; the expensive [compileTranslatedRegex] step
 * is deferred to first match (see NetworkFilter.regex).
 */
private fun translateAbpPattern(pattern: String): String? {
    if (pattern.isEmpty()) return null
    if (pattern.length > MAX_ABP_PATTERN_LEN) return null
    if (MAX_CONSECUTIVE_STARS_REGEX.containsMatchIn(pattern)) return null

    var p = pattern

    if (p.startsWith("/") && p.endsWith("/") && p.length > 2) {
        return p.substring(1, p.length - 1)
    }

    p = p.replace("\\", "\\\\")
        .replace(".", "\\.")
        .replace("+", "\\+")
        .replace("?", "\\?")
        .replace("{", "\\{")
        .replace("}", "\\}")
        .replace("(", "\\(")
        .replace(")", "\\)")
        .replace("[", "\\[")
        .replace("]", "\\]")

    // Order matters: the '^' separator must be converted to its character class
    // BEFORE the '||'/'|' anchors insert their own regex (which contain '^' inside
    // [^/]). Doing it afterwards corrupts the inserted [^/] class, so every
    // '||host/path' regex rule failed to match.
    p = p.replace("^", "[^\\w%.\\-]")

    p = p.replace("||", "^(?:https?|wss?)://(?:[^/]*\\.)?")

    if (p.startsWith("|")) p = "^" + p.removePrefix("|")

    if (p.endsWith("|")) p = p.removeSuffix("|") + "$"

    p = p.replace("*", ".*")
    return p
}

/** Expensive half: regex source -> compiled Pattern. Runs at most once per rule. */
private fun compileTranslatedRegex(translated: String, matchCase: Boolean): Regex? {
    return try {
        val options = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
        Regex(translated, options)
    } catch (e: Throwable) {
        null
    }
}

private val TRANSPARENT_GIF = byteArrayOf(
    0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00,
    0x00, 0x00, 0x00, 0x21, 0xF9.toByte(), 0x04, 0x01, 0x00, 0x00, 0x00,
    0x00, 0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00,
    0x00, 0x02, 0x01, 0x00, 0x00
)

private const val UNIVERSAL_ANTI_ADBLOCK_SCRIPT = """
// 1. Fake ad element — many detectors create a div with ad classes and check visibility
(function(){
    var baitClasses=['ad-banner','ad_banner','ad-placeholder','adsbox','ad-container',
        'adbadge','BannerAd','ad-large','ad-top','GoogleAd','adsense',
        'ad-unit','ad-zone','ad-wrapper','ad-slot','textAd','text-ad',
        'banner-ad','sponsor-ad','ad-area','ad-display'];
    function createBait(){
        baitClasses.forEach(function(cls){
            var existing=document.querySelector('.'+cls);
            if(!existing){
                var d=document.createElement('div');
                d.className=cls;
                d.style.cssText='position:absolute!important;width:1px!important;height:1px!important;opacity:0.01!important;pointer-events:none!important;left:-9999px!important;';
                d.innerHTML='&nbsp;';
                (document.body||document.documentElement).appendChild(d);
            }
        });
    }
    if(document.readyState!=='loading')createBait();
    else document.addEventListener('DOMContentLoaded',createBait);
})();

// 2. Neutralize common adblock detection variables
(function(){
    try{
        // FuckAdBlock / BlockAdBlock
        window.fuckAdBlock=window.blockAdBlock={
            onDetected:function(){return this;},onNotDetected:function(fn){try{fn();}catch(e){/* expected */}return this;},
            on:function(_,fn){try{if(_===false||_==='notDetected')fn();}catch(e){/* expected */}return this;},
            check:function(){return false;},emitEvent:function(){return this;}
        };
        window.sniffAdBlock=window.canRunAds=true;
        window.isAdBlockActive=false;
        // AdBlock Detect 2.x
        if(typeof window.google_ad_status==='undefined')window.google_ad_status=1;
        // Additional common detection flags
        window.adBlockEnabled=false;
        window.adBlockDetected=false;
        window.adblockEnabled=false;
        window.abd=false;
        window.AdBlockDetected=false;
        // Adsense status spoofing
        if(typeof window.google_ad_status==='undefined')window.google_ad_status=1;
        if(typeof window.adsbygoogle==='undefined'){
            window.adsbygoogle={loaded:true,push:function(){}};
        }
    }catch(e){/* anti-adblock defuse failed */}
})();

// 3. Prevent overlay/modal adblock walls — remove fixed/sticky overlays that appear after ads fail
(function(){
    function removeWalls(){
        var selectors=[
            '[class*="adblock"]','[class*="ad-block"]','[id*="adblock"]','[id*="ad-block"]',
            '[class*="adb-overlay"]','[class*="blocker-overlay"]',
            '[class*="adblock-modal"]','[class*="anti-ad"]',
            '[class*="adblocker"]','[id*="adblocker"]',
            '[class*="disable-adblock"]','[class*="adblock-notice"]',
            '[class*="adblock-wall"]','[class*="paywall-adblock"]'
        ];
        var overlays=document.querySelectorAll(selectors.join(','));
        overlays.forEach(function(el){
            var style=window.getComputedStyle(el);
            if(style.position==='fixed'||style.position==='absolute'||style.position==='sticky'){
                el.style.setProperty('display','none','important');
                el.style.setProperty('visibility','hidden','important');
                el.style.setProperty('opacity','0','important');
                el.style.setProperty('pointer-events','none','important');
            }
        });
        // Restore scroll if locked
        if(document.body){
            var bs=window.getComputedStyle(document.body);
            if(bs.overflow==='hidden'||bs.overflowY==='hidden'){
                document.body.style.setProperty('overflow','auto','important');
                document.body.style.setProperty('overflow-y','auto','important');
            }
        }
        // Also fix html element overflow lock
        var html=document.documentElement;
        if(html){
            var hs=window.getComputedStyle(html);
            if(hs.overflow==='hidden'||hs.overflowY==='hidden'){
                html.style.setProperty('overflow','auto','important');
            }
        }
    }
    var obs=new MutationObserver(function(){removeWalls();});
    var obsTarget=document.documentElement||document.body;
    if(obsTarget instanceof Node)obs.observe(obsTarget,{childList:true,subtree:true});
    setTimeout(function(){obs.disconnect();},15000);
})();

// 4. Spoof getComputedStyle for ad bait elements
// Many detectors check if bait elements are hidden (height=0, display=none, visibility=hidden)
(function(){
    try{
        var origGetCS=window.getComputedStyle;
        window.getComputedStyle=function(el,pseudo){
            var result=origGetCS.call(window,el,pseudo);
            if(el&&el.className&&typeof el.className==='string'){
                var cls=el.className.toLowerCase();
                var adKeywords=['ad-banner','adsbox','ad_banner','ad-placeholder',
                    'ad-container','ad-unit','textad','banner-ad','ad-wrapper'];
                var isAdBait=adKeywords.some(function(k){return cls.indexOf(k)>=0;});
                if(isAdBait){
                    // Return a proxy that reports the element as visible
                    return new Proxy(result,{
                        get:function(target,prop){
                            if(prop==='display')return 'block';
                            if(prop==='visibility')return 'visible';
                            if(prop==='opacity')return '1';
                            if(prop==='height')return '250px';
                            if(prop==='width')return '300px';
                            var val=target[prop];
                            return typeof val==='function'?val.bind(target):val;
                        }
                    });
                }
            }
            return result;
        };
    }catch(e){/* Proxy not supported — skip */}
})();

// 5. Intercept fetch/XHR requests to ad-detection beacon URLs
// Prevent sites from reporting adblock status to their servers
(function(){
    try{
        var adDetectPatterns=['/adblock','ad-detect','adblock-detect',
            'blockadblock','detect-ad','adblocker-detect','pagead/ads'];
        // Intercept fetch
        var origFetch=window.fetch;
        window.fetch=function(url){
            if(typeof url==='string'){
                var lower=url.toLowerCase();
                if(adDetectPatterns.some(function(p){return lower.indexOf(p)>=0;})){
                    return Promise.resolve(new Response('',{status:200}));
                }
            }
            return origFetch.apply(window,arguments);
        };
        // Intercept XHR
        var origOpen=XMLHttpRequest.prototype.open;
        XMLHttpRequest.prototype.open=function(method,url){
            if(typeof url==='string'){
                var lower=url.toLowerCase();
                if(adDetectPatterns.some(function(p){return lower.indexOf(p)>=0;})){
                    this.__wta_blocked_adb=true;
                }
            }
            return origOpen.apply(this,arguments);
        };
        var origSend=XMLHttpRequest.prototype.send;
        XMLHttpRequest.prototype.send=function(){
            if(this.__wta_blocked_adb){
                Object.defineProperty(this,'status',{get:function(){return 200;}});
                Object.defineProperty(this,'readyState',{get:function(){return 4;}});
                Object.defineProperty(this,'responseText',{get:function(){return '';}});
                var self=this;
                setTimeout(function(){
                    if(typeof self.onload==='function')self.onload();
                    if(typeof self.onreadystatechange==='function')self.onreadystatechange();
                },10);
                return;
            }
            return origSend.apply(this,arguments);
        };
    }catch(e){/* XHR/fetch interception failed */}
})();
"""

data class HostsSource(
    val name: String,
    val url: String,
    val description: String
)

data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val elapsedMillis: Long
) {
    val isIndeterminate: Boolean get() = totalBytes <= 0
    val fraction: Float get() = if (isIndeterminate) 0f else (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    val speedBytesPerSec: Long get() = if (elapsedMillis > 0) (downloadedBytes * 1000 / elapsedMillis) else 0
    val etaSeconds: Long get() {
        val speed = speedBytesPerSec
        if (speed <= 0 || isIndeterminate) return -1
        val remaining = totalBytes - downloadedBytes
        return if (remaining <= 0) 0 else remaining / speed
    }
}
