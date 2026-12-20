package com.webtoapp.core.engine

import android.app.AlertDialog
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.webtoapp.core.i18n.Strings
import java.util.UUID
import java.util.WeakHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AutocompleteRequest
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BasePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptInstanceDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse

internal object GeckoLoginStorage : Autocomplete.StorageDelegate {
    private val origins = WeakHashMap<GeckoSession, String>()
    private val pickerId = UUID.randomUUID().toString()

    fun navigate(session: GeckoSession, origin: String?) {
        if (origin == null) origins.remove(session) else origins[session] = origin
    }

    override fun onLoginFetch() = GeckoResult.fromValue(emptyArray<Autocomplete.LoginEntry>())

    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
        val entries = origins.values.distinct().filter { loginMatchesDomain(it, domain) }.map { origin ->
            Autocomplete.LoginEntry.Builder().origin(origin).formActionOrigin(origin)
                .username(pickerId).password("").build()
        }
        return GeckoResult.fromValue(entries.toTypedArray())
    }
}

internal class GeckoLogins(
    private val activity: ComponentActivity,
    private val scope: LoginScope,
    private val session: GeckoSession,
    private val visible: () -> Boolean
) {
    private val vault = GeckoLoginVault(activity, scope.owner)
    private var location: String? = null
    private var secureOrigin: String? = null
    private var active: Request? = null

    fun navigate(url: String?) {
        val next = loginOrigin(url)
        if (location != next) {
            active?.cancel()
            if (secureOrigin != next) secureOrigin = null
        }
        location = next
        GeckoLoginStorage.navigate(session, next)
    }

    fun security(info: GeckoSession.ProgressDelegate.SecurityInformation) {
        secureOrigin = loginOrigin(info.origin)?.takeIf {
            info.isSecure && !info.isException &&
                info.mixedModeActive != GeckoSession.ProgressDelegate.SecurityInformation.CONTENT_LOADED
        }
        if (secureOrigin != location) active?.cancel()
    }

    fun loading(url: String) {
        val changed = loginOrigin(url) != location
        if (active?.selecting == true || changed) cancelPrompt()
        if (changed) secureOrigin = null
    }

    fun cancelPrompt() {
        active?.cancel()
    }

    fun close() {
        cancelPrompt()
        GeckoLoginStorage.navigate(session, null)
        location = null
        secureOrigin = null
    }

    private fun accepts(entry: Autocomplete.LoginEntry): Boolean {
        val origin = location ?: return false
        return origin == secureOrigin && acceptsLogin(origin, entry.origin, entry.formActionOrigin, entry.httpRealm)
    }

    fun save(prompt: AutocompleteRequest<Autocomplete.LoginSaveOption>): GeckoResult<PromptResponse>? {
        val option = prompt.options.singleOrNull() ?: return null
        val entry = option.value
        if (!accepts(entry) || entry.username.isBlank() || entry.password.isEmpty()) return null
        val site = LoginSite(scope.siteId, location ?: return null)
        return ask(prompt, site, false) { request, book ->
            val old = book.matching(site).firstOrNull { it.username == entry.username }
            if (site in book.excluded || old?.password == entry.password) {
                request.cancel()
                return@ask
            }
            val login = SavedLogin(site.siteId, site.origin, entry.username, entry.password)
            val builder = AlertDialog.Builder(activity)
                .setTitle(if (old == null) Strings.saveGeckoLogin else Strings.updateGeckoLogin)
                .setMessage(site.origin + "\n" + login.username)
                .setPositiveButton(Strings.save) { _, _ ->
                    request.commit({ vault.save(login, old) }) { prompt.confirm(option) }
                }
                .setNeutralButton(Strings.neverSaveLogin) { _, _ ->
                    request.commit({ vault.exclude(site, true) }) { prompt.dismiss() }
                }
            request.show(builder)
        }
    }

    fun select(prompt: AutocompleteRequest<Autocomplete.LoginSelectOption>): GeckoResult<PromptResponse>? {
        val hints = Autocomplete.SelectOption.Hint.INSECURE_FORM or Autocomplete.SelectOption.Hint.GENERATED
        val option = prompt.options.firstOrNull {
            it.hint and hints == 0 &&
                it.hint and Autocomplete.SelectOption.Hint.MATCHING_ORIGIN != 0 && accepts(it.value)
        } ?: return null
        val site = LoginSite(scope.siteId, location ?: return null)
        return ask(prompt, site, true) { request, book ->
            val rows = book.matching(site)
            if (rows.isEmpty()) {
                request.cancel()
                return@ask
            }
            val builder = AlertDialog.Builder(activity)
                .setTitle(Strings.chooseGeckoLogin + "\n" + site.origin)
                .setItems(rows.map { it.username }.toTypedArray()) { _, index ->
                    val id = rows[index].id
                    request.access {
                        val current = withContext(Dispatchers.IO) {
                            vault.read().matching(site).firstOrNull { it.id == id }
                        }
                        if (current == null || !request.valid()) request.cancel()
                        else {
                            val entry = Autocomplete.LoginEntry.Builder()
                                .guid(current.id).origin(site.origin).formActionOrigin(site.origin)
                                .username(current.username).password(current.password).build()
                            request.finish { prompt.confirm(Autocomplete.LoginSelectOption(entry, option.hint)) }
                        }
                    }
                }
                .setNeutralButton(Strings.manageGeckoLogins) { _, _ ->
                    request.cancel()
                    GeckoLoginDialogs.manage(activity, scope.owner)
                }
            request.show(builder)
        }
    }

    private fun ask(
        prompt: BasePrompt,
        site: LoginSite,
        selecting: Boolean,
        present: (Request, LoginBook) -> Unit
    ): GeckoResult<PromptResponse>? {
        if (active != null || activity.hasLoginDialog() || !activity.canShowLogins() || !visible()) return null
        val request = Request(prompt, site, selecting)
        active = request
        prompt.delegate = request
        request.access {
            val book = withContext(Dispatchers.IO) { vault.read() }
            if (request.valid() && !activity.hasLoginDialog()) present(request, book) else request.cancel()
        }
        return request.result
    }

    private inner class Request(
        val prompt: BasePrompt,
        val site: LoginSite,
        val selecting: Boolean
    ) : PromptInstanceDelegate {
        val result = GeckoResult<PromptResponse>()
        var dialog: AlertDialog? = null

        fun valid() = active === this && !prompt.isComplete && activity.canShowLogins() &&
            visible() && location == site.origin && secureOrigin == site.origin

        fun show(builder: AlertDialog.Builder) {
            dialog = builder.setNegativeButton(Strings.cancel) { _, _ -> cancel() }
                .setOnCancelListener { cancel() }
                .create().also { it.showPrivate(activity) }
        }

        fun access(block: suspend () -> Unit) {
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

        fun commit(write: () -> Unit, respond: () -> PromptResponse) {
            access {
                withContext(Dispatchers.IO) { write() }
                if (valid()) finish(respond) else cancel()
            }
        }

        fun finish(response: () -> PromptResponse) {
            if (active !== this) return
            active = null
            dialog?.dismiss()
            dialog = null
            if (!prompt.isComplete) result.complete(response())
        }

        fun cancel() = finish { prompt.dismiss() }

        override fun onPromptDismiss(prompt: BasePrompt) = cancel()
        override fun onPromptUpdate(prompt: BasePrompt) = cancel()
    }
}
