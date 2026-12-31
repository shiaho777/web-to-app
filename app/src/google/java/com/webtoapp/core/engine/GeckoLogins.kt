package com.webtoapp.core.engine

import com.webtoapp.ui.design.WtaNativeDialog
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
    private val pickers = WeakHashMap<GeckoSession, Autocomplete.LoginEntry>()

    fun navigate(session: GeckoSession, origin: String?) {
        if (origin == null || origin != loginOrigin(origin)) {
            pickers.remove(session)
        } else if (pickers[session]?.origin != origin) {
            pickers[session] = Autocomplete.LoginEntry.Builder().origin(origin).formActionOrigin(origin)
                .username(UUID.randomUUID().toString()).password("").build()
        }
    }

    fun owns(session: GeckoSession, entry: Autocomplete.LoginEntry): Boolean {
        val picker = pickers[session] ?: return false
        return entry.username == picker.username && entry.password.isEmpty() &&
            acceptsLogin(picker.origin, entry.origin, entry.formActionOrigin, entry.httpRealm)
    }

    override fun onLoginFetch() = GeckoResult.fromValue(emptyArray<Autocomplete.LoginEntry>())

    override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
        val entries = pickers.values.filter { loginMatchesDomain(it.origin, domain) }
        return GeckoResult.fromValue(entries.toTypedArray())
    }
}

internal class GeckoLoginPage {
    private var location: String? = null
    private var verified: String? = null
    private var submitting: String? = null

    val fillOrigin: String? get() = location?.takeIf { it == verified }
    val saveOrigin: String? get() = fillOrigin ?: submitting

    fun loading(url: String) {
        submitting = fillOrigin?.takeIf { it == loginOrigin(url) }
        verified = null
    }

    fun navigate(url: String?) {
        location = loginOrigin(url)
        if (verified != location) verified = null
        if (submitting != location) submitting = null
    }

    fun security(origin: String?) {
        submitting = null
        verified = origin
    }
}

internal class GeckoLogins(
    private val activity: ComponentActivity,
    private val scope: LoginScope,
    private val session: GeckoSession,
    private val visible: () -> Boolean
) {
    private val vault = GeckoLoginVault(activity, scope.owner)
    private val page = GeckoLoginPage()
    private var active: Request? = null
    private var pageUrl: String? = null

    val verifying: Boolean get() = active?.selecting == true && activity.verifyingLogin()

    private fun updatePicker() {
        GeckoLoginStorage.navigate(session, page.fillOrigin)
        active?.let { if (!it.matchesPage()) it.cancel() }
    }

    fun navigate(url: String?) {
        if (pageUrl != url && active?.selecting == true) cancelPrompt()
        pageUrl = url
        page.navigate(url)
        updatePicker()
    }

    fun security(info: GeckoSession.ProgressDelegate.SecurityInformation) {
        page.security(loginOrigin(info.origin)?.takeIf {
            info.isSecure && !info.isException &&
                info.mixedModeActive != GeckoSession.ProgressDelegate.SecurityInformation.CONTENT_LOADED
        })
        updatePicker()
    }

    fun loading(url: String) {
        page.loading(url)
        updatePicker()
    }

    fun cancelPrompt() {
        active?.cancel()
    }

    fun close() {
        cancelPrompt()
        GeckoLoginStorage.navigate(session, null)
        pageUrl = null
        page.navigate(null)
    }

    fun save(prompt: AutocompleteRequest<Autocomplete.LoginSaveOption>): GeckoResult<PromptResponse>? {
        val option = prompt.options.singleOrNull() ?: return null
        val entry = option.value
        val site = LoginSite(scope.siteId, page.saveOrigin ?: return null)
        if (!acceptsLogin(site.origin, entry.origin, entry.formActionOrigin, entry.httpRealm) ||
            entry.username.isBlank() || entry.password.isEmpty()
        ) return null
        return ask(prompt, site, false) { request, book ->
            val old = book.matching(site).firstOrNull { it.username == entry.username }
            if (site in book.excluded || old?.password == entry.password) {
                request.cancel()
                return@ask
            }
            val login = SavedLogin(site.siteId, site.origin, entry.username, entry.password)
            val builder = WtaNativeDialog(activity)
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
            it.hint and hints == 0 && GeckoLoginStorage.owns(session, it.value) &&
                it.hint and Autocomplete.SelectOption.Hint.MATCHING_ORIGIN != 0
        } ?: return null
        val site = LoginSite(scope.siteId, page.fillOrigin ?: return null)
        return ask(prompt, site, true) { request, book ->
            val rows = book.matching(site)
            if (rows.isEmpty()) {
                request.cancel()
                return@ask
            }
            val builder = WtaNativeDialog(activity)
                .setTitle(Strings.chooseGeckoLogin + "\n" + site.origin)
                .setItems(rows.map { it.username }.toTypedArray()) { _, index ->
                    val id = rows[index].id
                    request.access {
                        val current = verifiedGeckoLogin(
                            site, id,
                            valid = { request.valid() && GeckoLoginStorage.owns(session, option.value) },
                            verify = { activity.verifyLogin(site.origin) },
                            read = { withContext(Dispatchers.IO) { vault.read() } }
                        )
                        if (current == null) request.cancel()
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
        if (active != null || activity.hasLoginDialog() || activity.verifyingLogin() ||
            !activity.canShowLogins() || !visible() || !scope.selected()
        ) return null
        val request = Request(prompt, site, selecting)
        active = request
        prompt.delegate = request
        request.access {
            val book = withContext(Dispatchers.IO) { vault.read() }
            if (request.valid() && !activity.hasLoginDialog() && !activity.verifyingLogin()) {
                present(request, book)
            } else request.cancel()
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

        fun matchesPage() = site.origin == (if (selecting) page.fillOrigin else page.saveOrigin)

        fun valid() = active === this && !prompt.isComplete && activity.canShowLogins() &&
            scope.selected() && visible() && matchesPage()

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
