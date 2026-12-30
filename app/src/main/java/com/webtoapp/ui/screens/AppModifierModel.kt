package com.webtoapp.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.appmodifier.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.data.model.SplashType
import com.webtoapp.util.SplashStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class ModifierProgress(val message: String, val percent: Int? = null)

internal class AppModifierModel(private val context: Context, private val packageName: String) : ViewModel() {
    private val provider = AppListProvider(context)
    private val initialPackage = ClonePackageNames.generate(packageName)
    private var initial = AppModifierEditState()
    var app by mutableStateOf<InstalledAppInfo?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var pinSupported by mutableStateOf(false)
        private set
    var cloneBlocked by mutableStateOf<String?>(null)
        private set
    var draft by mutableStateOf(initial)
        private set
    var clone by mutableStateOf(false)
    var progress by mutableStateOf<ModifierProgress?>(null)
        private set
    var result by mutableStateOf<AppModifyResult?>(null)

    val changed get() = draft != initial

    init {
        load()
    }

    fun load() {
        loading = true
        viewModelScope.launch {
            try {
                val info = provider.getAppInfo(packageName) ?: return@launch
                pinSupported = withContext(Dispatchers.IO) { ShortcutManagerCompat.isRequestPinShortcutSupported(context) }
                cloneBlocked = when {
                    info.hasSplitApks -> Strings.appModifierSplitApkUnsupported
                    withContext(Dispatchers.IO) { apkUsesSignatureBoundEncryption(File(info.apkPath)) } ->
                        Strings.appModifierCloneEncryptedUnsupported
                    else -> null
                }
                app = info
                initial = AppModifierEditState(newAppName = info.appName, newPackageName = initialPackage)
                reset()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogger.e("AppModifier", "Failed to read app", failure)
            } finally {
                loading = false
            }
        }
    }

    fun reset() {
        draft = initial
        clone = false
    }

    fun update(transform: AppModifierEditState.() -> AppModifierEditState) {
        if (progress == null) draft = draft.transform()
    }

    suspend fun inUse(name: String): Boolean = withContext(Dispatchers.IO) {
        name == packageName || provider.isAppInstalled(name)
    }

    fun selectMedia(uri: Uri, type: SplashType) {
        if (progress != null) return
        progress = ModifierProgress(Strings.appModifierWorking)
        viewModelScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    SplashStorage.saveMediaFromUri(context, uri, type)?.takeIf { File(it).length() > 0 }
                }
                if (path == null) {
                    result = AppModifyResult.Error(Strings.failedSaveSplash)
                } else {
                    draft = draft.copy(
                        splashEnabled = true,
                        splashConfig = draft.splashConfig.copy(
                            type = type,
                            mediaPath = path, videoStartMs = 0L, videoEndMs = 5000L, videoDurationMs = 0L
                        ),
                        splashMediaUri = Uri.fromFile(File(path))
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                result = AppModifyResult.Error(e.message ?: Strings.failedSaveSplash)
            } finally {
                progress = null
            }
        }
    }

    fun submit() {
        val original = app ?: return
        if (progress != null || result != null || draft.newAppName.isBlank()) return
        val makeClone = clone
        if (makeClone && (cloneBlocked != null || !ClonePackageNames.isValid(draft.newPackageName))) return
        if (!makeClone && (!original.hasLauncher || !pinSupported || draft.shortcutProblem() != null)) return
        val config = draft.toConfig(original, makeClone)
        progress = ModifierProgress(Strings.appModifierWorking)
        viewModelScope.launch {
            try {
                val cloner = withContext(Dispatchers.IO) { AppCloner(context) }
                val report: (Int, String) -> Unit = { value, text -> progress = ModifierProgress(text, value) }
                result = if (makeClone) cloner.cloneAndInstall(config, report)
                    else cloner.createModifiedShortcut(config, report)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                AppLogger.e("AppModifier", "Action failed", failure)
                result = AppModifyResult.Error(failure.message ?: Strings.failed)
            } finally {
                progress = null
            }
        }
    }
}
