package com.webtoapp.core.engine

import com.webtoapp.ui.design.applyDialogCheck
import com.webtoapp.ui.design.applyDialogField
import com.webtoapp.ui.design.WtaNativeDialog
import android.app.AlertDialog
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.webtoapp.core.i18n.Strings
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val loginDialogs = WeakHashMap<ComponentActivity, WeakReference<AlertDialog>>()

internal fun ComponentActivity.hasLoginDialog(): Boolean = loginDialogs[this]?.get()?.isShowing == true

internal fun AlertDialog.showPrivate(activity: ComponentActivity) {
    loginDialogs[activity]?.get()?.takeIf { it.isShowing }?.cancel()
    loginDialogs[activity] = WeakReference(this)
    window?.apply {
        if (Build.VERSION.SDK_INT >= 26) {
            decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
    }
    val observer = object : DefaultLifecycleObserver {
        override fun onStop(owner: LifecycleOwner) {
            cancel()
        }
    }
    activity.lifecycle.addObserver(observer)
    setOnDismissListener {
        activity.lifecycle.removeObserver(observer)
        if (loginDialogs[activity]?.get() === this) loginDialogs.remove(activity)
    }
    show()
}

internal fun ComponentActivity.canShowLogins(): Boolean =
    !isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

internal class GeckoLoginDialogs private constructor(
    private val activity: ComponentActivity,
    private val vault: GeckoLoginVault
) {
    companion object {
        fun manage(context: Context, owner: LoginOwner) {
            val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<ComponentActivity>().firstOrNull() ?: return
            activity.lifecycleScope.launch {
                if (activity.verifyLogin(Strings.manageGeckoLogins)) {
                    GeckoLoginDialogs(activity, GeckoLoginVault(activity, owner)).refresh()
                }
            }
        }
    }

    private fun refresh(change: () -> Unit = {}) {
        activity.lifecycleScope.launch {
            val book = try {
                withContext(Dispatchers.IO) {
                    change()
                    vault.read()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (!activity.canShowLogins()) return@launch
            val dialog = WtaNativeDialog(activity)
                .setTitle(Strings.manageGeckoLogins)
                .setNegativeButton(Strings.close, null)
            val accounts = book?.accounts.orEmpty()
            val excluded = book?.excluded.orEmpty().toList()
            if (book == null) {
                dialog.setMessage(Strings.loginVaultError)
            } else if (accounts.isEmpty() && excluded.isEmpty()) {
                dialog.setMessage(Strings.noGeckoLogins)
            } else {
                val rows = accounts.map { label(it) } + excluded.map {
                    Strings.neverSaveLogin + "\n" + address(it.siteId, it.origin)
                }
                dialog.setItems(rows.toTypedArray()) { _, index ->
                    if (index < accounts.size) edit(accounts[index])
                    else {
                        val site = excluded[index - accounts.size]
                        confirm(Strings.askToSaveAgain, address(site.siteId, site.origin)) { vault.exclude(site, false) }
                    }
                }
            }
            if (book == null || accounts.isNotEmpty() || excluded.isNotEmpty()) {
                dialog.setNeutralButton(Strings.clearAll) { _, _ ->
                    confirm(Strings.clearGeckoLogins, null) { vault.clear() }
                }
            }
            dialog.create().showPrivate(activity)
        }
    }

    private fun address(siteId: String, origin: String) =
        if (siteId.isEmpty()) origin else "$origin · $siteId"

    private fun label(login: SavedLogin) = address(login.siteId, login.origin) + "\n" + login.username

    private fun confirm(title: String, detail: String?, change: () -> Unit) {
        WtaNativeDialog(activity)
            .setTitle(title)
            .setMessage(detail)
            .setPositiveButton(Strings.confirm) { _, _ -> refresh(change) }
            .setNegativeButton(Strings.cancel) { _, _ -> refresh() }
            .create().showPrivate(activity)
    }

    private fun edit(login: SavedLogin) {
        val inputs = LoginFields(activity, login)
        val dialog = WtaNativeDialog(activity)
            .setTitle(address(login.siteId, login.origin))
            .setView(inputs.fields)
            .setNegativeButton(Strings.cancel) { _, _ -> refresh() }
            .setNeutralButton(Strings.delete) { _, _ ->
                confirm(Strings.deleteGeckoLogin, label(login)) { vault.delete(login.id) }
            }
            .setPositiveButton(Strings.save, null)
            .create()
        dialog.showPrivate(activity)
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = inputs.username.text.toString()
            val secret = inputs.password.text.toString()
            if (name.isBlank() || secret.isEmpty()) {
                Toast.makeText(activity, Strings.loginVaultError, Toast.LENGTH_SHORT).show()
            } else {
                dialog.dismiss()
                refresh { vault.save(SavedLogin(login.siteId, login.origin, name, secret), login) }
            }
        }
    }
}

internal class LoginFields(private val activity: ComponentActivity, login: SavedLogin? = null) {
    private fun field(title: String, value: String, variation: Int) = EditText(activity).apply {
        isSaveEnabled = false
        hint = title
        applyDialogField()
        inputType = InputType.TYPE_CLASS_TEXT or variation or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        if (Build.VERSION.SDK_INT >= 26) {
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            imeOptions = imeOptions or android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        setText(value)
    }
    val username = field(Strings.httpAuthUsername, login?.username.orEmpty(), InputType.TYPE_TEXT_VARIATION_NORMAL)
    val password = field(Strings.httpAuthPassword, login?.password.orEmpty(), InputType.TYPE_TEXT_VARIATION_PASSWORD)
    val fields = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val inset = (24 * resources.displayMetrics.density).toInt()
        setPadding(inset, 0, inset, 0)
        addView(username)
        addView(password, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = (10 * resources.displayMetrics.density).toInt() })
        addView(android.widget.CheckBox(activity).apply {
            applyDialogCheck()
            text = Strings.httpAuthShowPassword
            isSaveEnabled = false
            setOnCheckedChangeListener { _, checked ->
                password.transformationMethod = if (checked) null
                else android.text.method.PasswordTransformationMethod.getInstance()
                password.setSelection(password.length())
            }
        })
    }
}
