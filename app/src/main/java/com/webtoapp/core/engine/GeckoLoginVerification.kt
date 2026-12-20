package com.webtoapp.core.engine

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.lifecycle.withResumed
import com.webtoapp.core.i18n.Strings
import java.util.UUID
import java.util.WeakHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine

private val verifyingActivities = WeakHashMap<ComponentActivity, Boolean>()

internal fun ComponentActivity.verifyingLogin() = this in verifyingActivities

internal suspend fun ComponentActivity.verifyLogin(detail: String): Boolean {
    if (!canShowLogins() || verifyingLogin()) return false
    val manager = getSystemService(KeyguardManager::class.java)
    if (manager?.isDeviceSecure != true) {
        Toast.makeText(this, Strings.loginScreenLockRequired, Toast.LENGTH_LONG).show()
        return false
    }
    verifyingActivities[this] = true
    try {
        val verified = if (Build.VERSION.SDK_INT >= 30 &&
            checkSelfPermission(Manifest.permission.USE_BIOMETRIC) == PackageManager.PERMISSION_GRANTED
        ) {
            confirmBiometric(detail)
        } else {
            confirmScreenLock(manager, detail)
        }
        return verified && lifecycle.withResumed { canShowLogins() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        Toast.makeText(this, Strings.loginVaultError, Toast.LENGTH_SHORT).show()
        return false
    } finally {
        verifyingActivities.remove(this)
    }
}

@RequiresApi(30)
private suspend fun ComponentActivity.confirmBiometric(detail: String): Boolean {
    val prompt = BiometricPrompt.Builder(this)
        .setTitle(Strings.savedLoginsTitle)
        .setSubtitle(detail)
        .setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        .build()
    return suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        prompt.authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (continuation.isActive) continuation.resume(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (continuation.isActive) continuation.resume(false)
            }
        })
    }
}

@Suppress("DEPRECATION")
private suspend fun ComponentActivity.confirmScreenLock(manager: KeyguardManager, detail: String): Boolean {
    val intent = manager.createConfirmDeviceCredentialIntent(Strings.savedLoginsTitle, detail) ?: return false
    var launcher: androidx.activity.result.ActivityResultLauncher<android.content.Intent>? = null
    return try {
        suspendCancellableCoroutine { continuation ->
            val registration = activityResultRegistry.register(
                UUID.randomUUID().toString(),
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (continuation.isActive) continuation.resume(result.resultCode == Activity.RESULT_OK)
            }
            launcher = registration
            registration.launch(intent)
        }
    } finally {
        launcher?.unregister()
    }
}

internal suspend fun verifiedGeckoLogin(
    site: LoginSite,
    id: String,
    valid: () -> Boolean,
    verify: suspend () -> Boolean,
    read: suspend () -> LoginBook
): SavedLogin? {
    if (!valid() || !verify() || !valid()) return null
    val login = read().matching(site).singleOrNull { it.id == id }
    return login?.takeIf { valid() }
}
