package com.webtoapp.core.webview

import android.webkit.WebView
import com.webtoapp.core.logging.AppLogger

object PwaOfflineSupport {

    private const val TAG = "PwaOfflineSupport"

    enum class CacheStrategy {

        CACHE_FIRST,

        NETWORK_FIRST,

        STALE_WHILE_REVALIDATE
    }

    data class OfflineConfig(
        val enabled: Boolean = false,
        val strategy: CacheStrategy = CacheStrategy.NETWORK_FIRST,
        val maxCacheSizeMb: Int = 50,
        val maxAgeHours: Int = 24 * 7,
        val cacheableExtensions: List<String> = DEFAULT_CACHEABLE_EXTENSIONS,
        val excludePatterns: List<String> = emptyList(),
        val owner: String = "default"
    )

    private val DEFAULT_CACHEABLE_EXTENSIONS = listOf(
        "html", "htm", "css", "js", "json",
        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico",
        "woff", "woff2", "ttf", "eot",
        "mp3", "mp4", "webm"
    )

    private const val SW_SCRIPT_PATH = "/__wta_offline_sw__.js"

    private const val SW_SCRIPT_MARKER = "__wta_offline_sw__"

    private val workers = android.util.LruCache<String, String>(32)
    private val owners = java.util.WeakHashMap<WebView, String>()

    internal fun bind(view: WebView, owner: String) {
        owners[view] = owner
    }

    @Volatile
    private var serviceWorkerControllerInstalled = false

    fun generateSwScriptBody(config: OfflineConfig): String {
        val strategyName = when (config.strategy) {
            CacheStrategy.CACHE_FIRST -> "cache-first"
            CacheStrategy.NETWORK_FIRST -> "network-first"
            CacheStrategy.STALE_WHILE_REVALIDATE -> "stale-while-revalidate"
        }

        val extensionsArray = org.json.JSONArray(config.cacheableExtensions)
        val excludeArray = org.json.JSONArray(config.excludePatterns)
        val owner = java.util.UUID.nameUUIDFromBytes(config.owner.toByteArray())
        val maxAgeMs = config.maxAgeHours.toLong() * 3600 * 1000
        val maxCacheBytes = config.maxCacheSizeMb.toLong() * 1024 * 1024
        val cacheVersion = Integer.toHexString(
            "$strategyName|$maxAgeMs|$maxCacheBytes|$extensionsArray|$excludeArray".hashCode()
        )

        return """
const CACHE_PREFIX = 'wta-offline-$owner-';
const CACHE_NAME = CACHE_PREFIX + '$cacheVersion';
const STRATEGY = '${strategyName}';
const MAX_AGE_MS = ${maxAgeMs};
const MAX_CACHE_BYTES = ${maxCacheBytes};
const CACHEABLE_EXTENSIONS = $extensionsArray;
const EXCLUDE_PATTERNS = $excludeArray;

function isNavigation(request) {
    return request.mode === 'navigate' || request.destination === 'document';
}

function hasExcludedPattern(url) {
    return EXCLUDE_PATTERNS.some(function(pattern) {
        return url.indexOf(pattern) !== -1;
    });
}

function mayBeCacheable(request) {
    const destination = request.destination;
    if (destination === 'document' || destination === 'script' || destination === 'style' || destination === 'image' || destination === 'font') return true;
    try {
        const ext = new URL(request.url).pathname.split('.').pop().toLowerCase();
        return CACHEABLE_EXTENSIONS.indexOf(ext) !== -1;
    } catch (e) { return false; }
}

function shouldCache(request) {
    if (hasExcludedPattern(request.url)) return false;
    if (isNavigation(request)) return true;
    if (!mayBeCacheable(request)) return false;
    try {
        const u = new URL(request.url);
        return u.protocol === 'https:' || u.protocol === 'http:';
    } catch (e) { return false; }
}

function expiry(response, now) {
    const control = response.headers.get('cache-control') || '';
    const age = Math.max(0, Number(response.headers.get('age')) || 0) * 1000;
    const date = Date.parse(response.headers.get('date') || '');
    const start = Math.min(now - age, Number.isFinite(date) ? date : now);
    const maxAge = /(?:^|,)\s*max-age\s*=\s*"?(\d+)/i.exec(control);
    const expires = Date.parse(response.headers.get('expires') || '');
    const server = maxAge ? start + Number(maxAge[1]) * 1000 :
        Number.isFinite(expires) ? expires : Number.MAX_SAFE_INTEGER;
    return MAX_AGE_MS ? Math.min(server, now + MAX_AGE_MS) : server;
}

function fresh(response) {
    return Number(response.headers.get('x-wta-expires')) > Date.now();
}

let writes = Promise.resolve();
async function store(request, response) {
    const cache = await caches.open(CACHE_NAME);
    if (response.status !== 200 || response.type !== 'basic' || response.redirected ||
        response.headers.get('vary') === '*' ||
        /(?:no-store|private|no-cache)/i.test(response.headers.get('cache-control') || '')) {
        if (response.status < 500) await cache.delete(request);
        return;
    }
    const now = Date.now();
    const expires = expiry(response, now);
    if (expires <= now || Number(response.headers.get('content-length')) > MAX_CACHE_BYTES) {
        await cache.delete(request);
        return;
    }
    const blob = await response.blob();
    if (!blob.size || blob.size > MAX_CACHE_BYTES) {
        await cache.delete(request);
        return;
    }
    const entries = [];
    let bytes = blob.size;
    for (const key of await cache.keys()) {
        if (key.url === request.url) continue;
        const saved = await cache.match(key);
        if (!saved) continue;
        const size = Number(saved.headers.get('x-wta-size'));
        const time = Number(saved.headers.get('x-wta-cached-at'));
        if (!time || !size || !fresh(saved)) {
            await cache.delete(key);
        } else {
            bytes += size;
            entries.push({key, size, time});
        }
    }
    for (const entry of entries.sort((a,b) => a.time-b.time)) {
        if (bytes <= MAX_CACHE_BYTES) break;
        if (await cache.delete(entry.key)) bytes -= entry.size;
    }
    const headers = new Headers(response.headers);
    headers.set('x-wta-cached-at', String(now));
    headers.set('x-wta-expires', String(expires));
    headers.set('x-wta-size', String(blob.size));
    await cache.put(request, new Response(blob, {headers}));
}

async function freshCached(request) {
    try {
        const cache = await caches.open(CACHE_NAME);
        const cached = await cache.match(request);
        if (!cached) return null;
        if (fresh(cached)) return cached;
        await cache.delete(request);
    } catch (error) {
        console.warn('CacheStorage',error.name);
    }
    return null;
}

async function network(request) {
    const response = await fetch(request);
    const copy = response.clone();
    writes = writes.then(() => store(request, copy)).catch(error => console.warn('CacheStorage',error.name));
    await writes;
    return response;
}

async function networkFirst(request) {
    try {
        const result = await network(request);
        return result.status < 500 ? result : await freshCached(request) || result;
    } catch (error) {
        if (request.signal.aborted) throw error;
        return await freshCached(request) || new Response('Offline', {status:503});
    }
}

self.addEventListener('install', event => event.waitUntil(self.skipWaiting()));
self.addEventListener('activate', event => {
    event.waitUntil(caches.keys().then(names => Promise.all(names
        .filter(name => name.startsWith(CACHE_PREFIX) && name !== CACHE_NAME)
        .map(name => caches.delete(name)))).then(() => self.clients.claim()));
});

self.addEventListener('fetch', event => {
    const request = event.request;
    if (request.method !== 'GET' || request.headers.has('authorization') || request.headers.has('range') ||
        request.cache !== 'default' || request.headers.has('cache-control') || request.headers.has('if-none-match') ||
        request.headers.has('if-modified-since') || new URL(request.url).origin !== self.location.origin ||
        !shouldCache(request)) return;
    if (STRATEGY === 'network-first') return event.respondWith(networkFirst(request));
    const cached = freshCached(request);
    if (STRATEGY === 'stale-while-revalidate') {
        const update = networkFirst(request);
        event.waitUntil(update.then(() => undefined));
        event.respondWith(cached.then(hit => hit || update));
    } else {
        event.respondWith(cached.then(hit => hit || networkFirst(request)));
    }
});
        """.trimIndent()
    }

    private val packagedOrigins = java.util.WeakHashMap<WebView, String>()

    internal fun markPackagedSite(view: WebView, url: String) {
        val origin = android.net.Uri.parse(url)
        if (origin.scheme == "http" && origin.host == "127.0.0.1" && origin.port > 0) {
            packagedOrigins[view] = LocalHttpServer.buildLoopbackBaseUrl(origin.port) + "/"
        }
    }

    internal fun generateRegistrationScript(packaged: Boolean = false, key: String = "default"): String = """
        (function() {
            if (window.__WTA_SW_INJECTED__) return;
            window.__WTA_SW_INJECTED__ = true;
            if (!('serviceWorker' in navigator)) return;
            navigator.serviceWorker.getRegistrations().then(function(regs) {
                var siteWorker = regs.some(function(r) {
                    var worker = r.active || r.installing || r.waiting;
                    var script = worker ? worker.scriptURL : '';
                    return script !== '' && script.indexOf('$SW_SCRIPT_MARKER') === -1;
                });
                if (siteWorker) {
                    console.log('[WTA] Site service worker detected, skipping injected offline worker');
                    return;
                }
                var scriptUrl = new URL('$SW_SCRIPT_PATH?policy=$key', location.href).href;
                var existing = regs.some(function(r) {
                    return r.active && r.active.scriptURL === scriptUrl;
                });
                if (existing) return;
                var controller = navigator.serviceWorker.controller;
                if ($packaged && controller && controller.scriptURL.indexOf('$SW_SCRIPT_MARKER') !== -1 &&
                    controller.scriptURL !== scriptUrl) {
                    navigator.serviceWorker.addEventListener('controllerchange', function() {
                        if (navigator.serviceWorker.controller && navigator.serviceWorker.controller.scriptURL === scriptUrl) {
                            location.reload();
                        }
                    }, { once: true });
                }
                var scope = new URL('./', location.href).pathname;
                navigator.serviceWorker.register(scriptUrl, { scope: scope })
                    .then(function() { console.log('[WTA] Offline service worker registered at ' + scope); })
                    .catch(function(err) {
                        console.warn('[WTA] Offline service worker registration failed:', err.message);
                    });
            });
        })();
    """.trimIndent()

    @Synchronized
    private fun installServiceWorkerController() {
        if (serviceWorkerControllerInstalled) return
        serviceWorkerControllerInstalled = true
        ServiceWorkerRequestRouter.addHandler { request -> intercept(request) }
    }

    internal fun intercept(request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
        val url = request.url ?: return null
        if (url.path != SW_SCRIPT_PATH || request.method != "GET") return null
        val script = workers.get(url.toString()) ?: return null
        return android.webkit.WebResourceResponse(
            "application/javascript", "UTF-8", java.io.ByteArrayInputStream(script.toByteArray(Charsets.UTF_8))
        ).apply { responseHeaders = mapOf("Cache-Control" to "no-store") }
    }

    internal fun removeRegistration(view: WebView) {
        val owner = owners[view] ?: view.context.packageName
        val prefix = "wta-offline-${java.util.UUID.nameUUIDFromBytes(owner.toByteArray())}-"
        view.evaluateJavascript("""
            (async function(){
                if (!navigator.serviceWorker) return;
                const registration = await navigator.serviceWorker.getRegistration();
                const worker = registration?.active || registration?.waiting || registration?.installing;
                if (!worker || new URL(worker.scriptURL).pathname !== '$SW_SCRIPT_PATH') return;
                await registration.unregister();
                for (const name of await caches.keys()) if (name.startsWith('$prefix')) await caches.delete(name);
            })().catch(error => console.warn('Offline',error.name));
        """.trimIndent(), null)
    }

    fun injectServiceWorker(webView: WebView, config: OfflineConfig) {
        if (!config.enabled) return

        installServiceWorkerController()
        val origin = packagedOrigins[webView]?.takeIf { webView.url?.startsWith(it) == true }
        val effective = config.copy(
            owner = owners[webView] ?: webView.context.packageName,
            excludePatterns = config.excludePatterns + listOfNotNull(origin)
        )
        val script = generateSwScriptBody(effective)
        val key = java.util.UUID.nameUUIDFromBytes(script.toByteArray()).toString()
        val page = webView.url?.let(android.net.Uri::parse) ?: return
        if (page.scheme !in setOf("http", "https") || page.host.isNullOrEmpty()) return
        workers.put("${page.scheme}://${page.encodedAuthority}$SW_SCRIPT_PATH?policy=$key", script)
        webView.evaluateJavascript(generateRegistrationScript(origin != null, key)) { result ->
            AppLogger.d(TAG, "Service Worker registration script result: $result")
        }
        AppLogger.i(TAG, "PWA offline support injected (strategy: ${config.strategy})")
    }
}
