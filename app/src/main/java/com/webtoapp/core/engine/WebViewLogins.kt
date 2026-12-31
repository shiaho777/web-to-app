package com.webtoapp.core.engine

import com.webtoapp.ui.design.WtaNativeDialog
import android.app.AlertDialog
import android.content.ContextWrapper
import android.os.SystemClock
import android.webkit.WebSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.ScriptHandler
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.webview.WtaWebView
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class WebLoginPage {
    private var loading: String? = null
    private var origin: String? = null
    private var touchTime: Long? = null

    fun start(url: String?) {
        loading = loginOrigin(url)
        origin = null
        touchTime = null
    }

    fun commit(url: String?) {
        origin = loading?.takeIf { it == loginOrigin(url) }
    }

    fun touch(time: Long?) {
        touchTime = time.takeIf { origin != null }
    }

    fun accept(url: String?, source: String, mainFrame: Boolean, now: Long): String? {
        val time = touchTime ?: return null
        if (!mainFrame || now - time !in 0L..2000L) return null
        val match = origin?.takeIf { it == loginOrigin(source) && it == loginOrigin(url) } ?: return null
        touchTime = null
        return match
    }

    fun matches(url: String?, expected: String) = expected == origin && expected == loginOrigin(url)
}

internal class WebViewLogins private constructor(
    private val view: WtaWebView,
    private val activity: ComponentActivity,
    private val scope: LoginScope
) {
    private val vault = GeckoLoginVault(activity, scope.owner)
    private val page = WebLoginPage()
    private val token = UUID.randomUUID().toString()
    private val channel = "WtaLogin" + UUID.randomUUID().toString().replace("-", "")
    private lateinit var handler: ScriptHandler
    private var active: Request? = null

    companion object {
        fun install(view: WtaWebView, scope: LoginScope): WebViewLogins? {
            if (!view.settings.javaScriptEnabled ||
                view.settings.mixedContentMode != WebSettings.MIXED_CONTENT_NEVER_ALLOW ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) return null
            val activity = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<ComponentActivity>().firstOrNull() ?: return null
            return WebViewLogins(view, activity, scope).apply { attach() }
        }
    }

    private fun attach() {
        val script = view.context.assets.open("webview_login.js").bufferedReader().use { it.readText() }
        val origins = setOf("*")
        WebViewCompat.addWebMessageListener(view, channel, origins) { _, message, source, mainFrame, reply ->
            if (message.type == WebMessageCompat.TYPE_STRING) {
                receive(message.data.orEmpty(), source.toString(), mainFrame, reply)
            }
        }
        handler = WebViewCompat.addDocumentStartJavaScript(
            view,
            "(()=>{const b=window.$channel;delete window.$channel;\n$script(b,'$token')})()",
            origins
        )
    }

    fun started(url: String?) {
        cancel()
        page.start(url)
    }

    fun committed(url: String?) = page.commit(url)

    fun history(url: String?) {
        if (active?.url != url) cancel()
    }

    fun failed() = started(null)

    fun touch(real: Boolean) {
        cancel()
        page.touch(if (real) SystemClock.elapsedRealtime() else null)
    }

    fun cancel() {
        page.touch(null)
        active?.cancel()
    }

    fun close() {
        failed()
        handler.remove()
        WebViewCompat.removeWebMessageListener(view, channel)
    }

    private fun visible() = view.logins === this && view.isAttachedToWindow && view.isShown &&
        scope.selected() && activity.canShowLogins() && view.certificate != null &&
        view.settings.mixedContentMode == WebSettings.MIXED_CONTENT_NEVER_ALLOW

    private fun receive(data: String, source: String, mainFrame: Boolean, reply: JavaScriptReplyProxy) {
        if (data.length > 64 || !data.startsWith("$token:") || !visible()) return
        val id = data.substringAfter(':')
        active?.let {
            if (mainFrame && reply === it.reply && id == it.id + ":ready" && loginOrigin(source) == it.site.origin) it.fill()
            return
        }
        if (activity.hasLoginDialog() || activity.verifyingLogin() || id.toLongOrNull() == null) return
        val url = view.url ?: return
        val origin = page.accept(url, source, mainFrame, SystemClock.elapsedRealtime()) ?: return
        val request = Request(url, LoginSite(scope.siteId, origin), id, reply)
        active = request
        request.open()
    }

    private inner class Request(
        val url: String,
        val site: LoginSite,
        val id: String,
        val reply: JavaScriptReplyProxy
    ) {
        private var dialog: AlertDialog? = null
        private var selectedId: String? = null
        private var draft: SavedLogin? = null
        private var previous: SavedLogin? = null

        private fun valid() = active === this && visible() && view.url == url && page.matches(view.url, site.origin)

        fun cancel() {
            if (active !== this) return
            active = null
            dialog?.dismiss()
            dialog = null
            draft = null
            previous = null
            selectedId = null
        }

        private fun access(block: suspend () -> Unit) {
            activity.lifecycleScope.launch {
                try {
                    if (valid()) block() else cancel()
                } catch (cancelled: CancellationException) {
                    cancel()
                    throw cancelled
                } catch (_: Exception) {
                    cancel()
                    if (activity.canShowLogins()) {
                        Toast.makeText(activity, Strings.loginVaultError, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        private fun show(builder: AlertDialog.Builder): AlertDialog {
            val current = builder.setNegativeButton(Strings.cancel) { _, _ -> cancel() }
                .setOnCancelListener { cancel() }.create()
            dialog?.dismiss()
            dialog = current
            current.showPrivate(activity)
            return current
        }

        fun open() = access {
            val book = withContext(Dispatchers.IO) { vault.read() }
            if (!valid() || activity.hasLoginDialog() || activity.verifyingLogin()) {
                cancel()
                return@access
            }
            val rows = book.matching(site)
            if (rows.isEmpty()) {
                if (site in book.excluded) cancel() else add(rows)
                return@access
            }
            val names = rows.map { it.username } + Strings.add
            show(WtaNativeDialog(activity)
                .setTitle(Strings.chooseGeckoLogin + "\n" + site.origin)
                .setItems(names.toTypedArray()) { _, index ->
                    if (!valid()) cancel()
                    else if (index == rows.size) add(rows)
                    else verify(rows[index].id)
                }
                .setNeutralButton(Strings.manageGeckoLogins) { _, _ ->
                    cancel()
                    GeckoLoginDialogs.manage(activity, scope.owner)
                })
        }

        private fun add(rows: List<SavedLogin>) {
            val fields = LoginFields(activity)
            val builder = WtaNativeDialog(activity)
                .setTitle(Strings.saveGeckoLogin + "\n" + site.origin)
                .setView(fields.fields)
                .setPositiveButton(Strings.saveAndFillLogin, null)
            if (rows.isEmpty()) {
                builder.setNeutralButton(Strings.neverSaveLogin) { _, _ ->
                    access {
                        withContext(Dispatchers.IO) { vault.exclude(site, true) }
                        cancel()
                    }
                }
            }
            val editor = show(builder)
            editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = fields.username.text.toString()
                val password = fields.password.text.toString()
                if (name.isBlank() || password.isEmpty()) {
                    Toast.makeText(activity, Strings.loginVaultError, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                editor.dismiss()
                if (!valid()) {
                    cancel()
                    return@setOnClickListener
                }
                val login = SavedLogin(site.siteId, site.origin, name, password)
                val old = rows.firstOrNull { it.username == name }
                if (old == null) verify(login.id, login)
                else show(WtaNativeDialog(activity)
                    .setTitle(Strings.updateGeckoLogin)
                    .setMessage(site.origin + "\n" + name)
                    .setPositiveButton(Strings.saveAndFillLogin) { _, _ -> verify(login.id, login, old) })
            }
        }

        private fun verify(account: String, login: SavedLogin? = null, old: SavedLogin? = null) = access {
            if (!activity.verifyLogin(site.origin) || !valid()) {
                cancel()
                return@access
            }
            selectedId = account
            draft = login
            previous = old
            reply.postMessage(JSONObject().put("id", id).put("check", true).toString())
            delay(5000)
            if (selectedId != null) cancel()
        }

        fun fill() {
            val account = selectedId ?: return
            selectedId = null
            val login = draft
            val old = previous
            access {
                val current = withContext(Dispatchers.IO) {
                    if (login != null) vault.save(login, old)
                    vault.read().matching(site).singleOrNull { it.id == account }
                }
                if (current != null && valid()) {
                    reply.postMessage(JSONObject().put("id", id)
                        .put("username", current.username).put("password", current.password).toString())
                }
                cancel()
            }
        }
    }
}
