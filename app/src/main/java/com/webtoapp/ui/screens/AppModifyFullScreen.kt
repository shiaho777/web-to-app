package com.webtoapp.ui.screens

import com.webtoapp.data.model.SplashType

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.apkbuilder.ApkInstaller
import com.webtoapp.core.appmodifier.*
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.components.ActivationCodeCard
import com.webtoapp.ui.components.AppIconImage
import com.webtoapp.ui.components.AppNameTextFieldSimple
import com.webtoapp.ui.components.IconLibraryDialog
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.screens.create.WtaCreateFlowSection
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun AppModifyFullScreen(packageName: String, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val model = viewModel(key = packageName) { AppModifierModel(context, packageName) }
    val app = model.app
    if (app == null) {
        WtaScreen(title = Strings.modifyApp, onBack = onBack) {
            if (model.loading) WtaLoadingState()
            else WtaFullEmptyState(title = Strings.appNotFound, message = packageName, icon = Icons.Outlined.SearchOff,
                action = { WtaButton(model::load, Strings.retry, variant = WtaButtonVariant.Tonal) })
        }
        return
    }
    val draft = model.draft
    val clone = model.clone
    val focus = LocalFocusManager.current
    var requested by remember { mutableStateOf(false) }
    LaunchedEffect(model.result) {
        if (model.result == AppModifyResult.ShortcutSuccess) {
            model.result = null
            requested = true
        }
    }
    LaunchedEffect(requested) {
        if (requested) {
            delay(3000)
            requested = false
        }
    }
    var info by rememberSaveable { mutableStateOf(false) }
    var leave by rememberSaveable { mutableStateOf(false) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var icons by rememberSaveable { mutableStateOf(false) }
    val packageNameInput = draft.newPackageName.trim()
    val valid = ClonePackageNames.isValid(packageNameInput)
    var inUse by remember(packageNameInput, clone, model.result) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(packageNameInput, clone, model.result) {
        if (clone && valid && model.result == null && model.cloneBlocked == null) {
            delay(180)
            inUse = model.inUse(packageNameInput)
        }
    }
    val packageIssue = when {
        !valid -> Strings.packageNameInvalidFormat
        inUse == true -> Strings.appModifierPackageInUse
        else -> null
    }
    val modeIssue = when {
        clone -> model.cloneBlocked
        !app.hasLauncher -> Strings.modifierNoEntry
        !model.pinSupported -> Strings.modifierNoPin
        else -> null
    }
    val issue = when {
        modeIssue != null -> modeIssue
        draft.newAppName.isBlank() -> Strings.pleaseEnterAppName
        clone -> packageIssue
        else -> draft.shortcutProblem()
    }
    val checking = clone && modeIssue == null && valid && inUse == null
    val bitmap = remember(app) { app.icon?.toBitmap(168, 168)?.asImageBitmap() }
    val originalIcon: @Composable () -> Unit = { ModifierBitmap(bitmap, 60.dp) }
    fun goBack() {
        if (model.progress != null) return
        if (model.changed) leave = true else onBack()
    }
    BackHandler(enabled = model.changed || model.progress != null) { goBack() }
    WtaCreateFlowScaffold(
        title = Strings.modifyApp, onBack = ::goBack,
        actions = {
            WtaIconButton({ info = true }, Icons.Outlined.Info, Strings.labelAppInfo)
            WtaIconButton({ reset = true }, Icons.Outlined.RestartAlt, Strings.btnReset, enabled = model.changed || clone)
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()
                    .padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small)) {
                    AnimatedVisibility(requested && !clone && issue == null, enter = WtaExpandIn, exit = WtaShrinkOut) {
                        Text(Strings.modifierRequested, Modifier.fillMaxWidth().padding(bottom = WtaSpacing.Small),
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                    val problem = issue?.takeUnless { it == modeIssue || (clone && it == packageIssue) }
                    AnimatedVisibility(problem != null, enter = WtaExpandIn, exit = WtaShrinkOut) {
                        Text(problem.orEmpty(), Modifier.padding(bottom = WtaSpacing.Small),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    WtaButton(
                        { requested = false; focus.clearFocus(); model.submit() },
                        if (clone) Strings.cloneInstall else Strings.btnShortcut,
                        Modifier.fillMaxWidth(),
                        enabled = issue == null && !checking && model.progress == null && model.result == null,
                        leadingIcon = if (clone) Icons.Outlined.ContentCopy else Icons.AutoMirrored.Outlined.AddToHomeScreen
                    )
                }
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)) {
            WtaCard(Modifier.fillMaxWidth()) {
                WtaSegmentedRow(
                    listOf(Strings.modifierShortcut, Strings.cloneInstall),
                    if (clone) 1 else 0, { focus.clearFocus(); model.clone = it == 1 },
                    preview = { index, _ ->
                        Icon(if (index == 0) Icons.AutoMirrored.Outlined.AddToHomeScreen else Icons.Outlined.ContentCopy, null)
                        Spacer(Modifier.height(WtaSpacing.Tiny))
                    }
                )
                Spacer(Modifier.height(WtaSpacing.Large))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IdentityPreview(Strings.originalApp, app.appName, app.packageName, originalIcon)
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, tint = MaterialTheme.colorScheme.primary)
                    IdentityPreview(
                        Strings.preview,
                        draft.newAppName.trim().ifEmpty { "—" },
                        if (clone) packageNameInput.ifBlank { "—" } else app.packageName
                    ) {
                        Crossfade(if (clone) null else draft.newIconPath,
                            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "appIcon") { path ->
                            if (path == null) originalIcon()
                            else AppIconImage(File(path), null, Modifier.size(60.dp).clip(MaterialTheme.shapes.medium))
                        }
                    }
                }
                val hint = when {
                    modeIssue != null -> modeIssue
                    clone && draft.hasShortcutOptions -> Strings.modifierShortcutOnly
                    !LocalShowDescriptions.current -> null
                    clone -> Strings.modifierCopyHint
                    else -> Strings.modifierShortcutHint
                }
                if (hint != null) {
                    Spacer(Modifier.height(WtaSpacing.Large))
                    HorizontalDivider()
                    Text(hint, Modifier.padding(top = WtaSpacing.Medium), style = MaterialTheme.typography.bodySmall,
                        color = if (modeIssue != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            WtaCard(Modifier.fillMaxWidth()) {
                AppNameTextFieldSimple(draft.newAppName, { name -> model.update { copy(newAppName = name) } })
                AnimatedVisibility(!clone, enter = WtaExpandIn, exit = WtaShrinkOut) {
                    Row(Modifier.fillMaxWidth().padding(top = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
                        if (draft.newIconPath == null) {
                            Text(Strings.labelIcon, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        } else {
                            TextButton({ model.update { copy(newIconPath = null) } }, Modifier.weight(1f)) {
                                Text(Strings.useOriginalIcon)
                            }
                        }
                        WtaButton({ focus.clearFocus(); icons = true }, Strings.iconLibrary, variant = WtaButtonVariant.Tonal,
                            leadingIcon = Icons.Outlined.Image)
                    }
                }
                AnimatedVisibility(clone && modeIssue == null, enter = WtaExpandIn, exit = WtaShrinkOut) {
                    WtaTextField(
                        value = draft.newPackageName,
                        onValueChange = { name -> model.update { copy(newPackageName = name) } },
                        modifier = Modifier.fillMaxWidth().padding(top = WtaSpacing.Medium),
                        label = Strings.customPackageName,
                        supportingText = packageIssue ?: Strings.modifierCheckPackage.takeIf { checking },
                        isError = packageIssue != null, singleLine = true,
                        leadingIcon = Icons.Outlined.Code,
                        trailingIcon = {
                            WtaIconButton({
                                model.update { copy(newPackageName = ClonePackageNames.generate(app.packageName)) }
                            }, Icons.Outlined.Refresh, Strings.modifierGenerated)
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false)
                    )
                }
            }
        }
        AnimatedVisibility(!clone, enter = WtaExpandIn, exit = WtaShrinkOut) {
            ShortcutOptions(model)
        }
    }
    if (icons) IconLibraryDialog(onDismiss = { icons = false }, onSelectIcon = { path ->
        model.update { copy(newIconPath = path) }
        icons = false
    })
    if (info) ModifierAppDetails(app, originalIcon, { info = false })
    if (leave || reset) WtaAlertDialog(
        onDismissRequest = { leave = false; reset = false },
        title = if (reset) Strings.modifierReset else Strings.unsavedChangesTitle,
        text = if (reset) null else Strings.unsavedChangesMessage,
        icon = if (reset) Icons.Outlined.RestartAlt else Icons.Outlined.Warning,
        confirmButton = {
            TextButton({
                if (reset) {
                    model.reset()
                    reset = false
                } else {
                    leave = false
                    onBack()
                }
            }) { Text(if (reset) Strings.btnReset else Strings.discardChanges, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton({ leave = false; reset = false }) { Text(Strings.keepEditing) } }
    )
    ModifierResult(model, onBack)
}

@Composable
private fun RowScope.IdentityPreview(label: String, name: String, packageName: String, icon: @Composable () -> Unit) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(WtaSpacing.Tiny))
        icon()
        Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        Text(packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ModifierResult(model: AppModifierModel, onBack: () -> Unit) {
    val context = LocalContext.current
    model.progress?.let { state ->
        WtaAlertDialog(onDismissRequest = {}, title = state.message, confirmButton = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            content = {
                if (state.percent == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator({ state.percent / 100f }, Modifier.fillMaxWidth())
            })
    }
    when (val result = model.result) {
        null, AppModifyResult.ShortcutSuccess -> Unit
        is AppModifyResult.Error -> WtaAlertDialog(
            onDismissRequest = { model.result = null }, icon = Icons.Outlined.Warning,
            title = Strings.failed, text = result.message,
            confirmButton = { TextButton({ model.result = null }) { Text(Strings.keepEditing) } }
        )
        is AppModifyResult.CloneSuccess -> {
            val pending = !result.installerLaunched
            WtaAlertDialog(
                onDismissRequest = { model.result = null },
                icon = Icons.Outlined.Android,
                title = Strings.cloneInstall,
                text = if (pending) Strings.appModifierInstallerUnavailable else Strings.cloneSuccess,
                confirmButton = {
                    TextButton({
                        if (pending) {
                            val file = File(result.apkPath)
                            if (!file.isFile) model.result = AppModifyResult.Error(Strings.fileManagerInstallFailed)
                            else if (ApkInstaller.install(context, file)) model.result = result.copy(installerLaunched = true)
                        } else {
                            model.result = null
                            onBack()
                        }
                    }) { Text(if (pending) Strings.retry else Strings.done) }
                },
                dismissButton = { TextButton({ model.result = null }) { Text(Strings.keepEditing) } }
            )
        }
    }
}

@Composable
private fun ShortcutOptions(model: AppModifierModel) {
    val editState = model.draft
    fun update(transform: AppModifierEditState.() -> AppModifierEditState) = model.update(transform)
    val splashImagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.selectMedia(uri, SplashType.IMAGE)
    }
    val splashVideoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) model.selectMedia(uri, SplashType.VIDEO)
    }
    WtaCreateFlowSection(title = Strings.appConfig) {
        ActivationCodeCard(
            enabled = editState.activationEnabled,
            activationCodes = editState.activationCodes,
            requireEveryTime = editState.activationRequireEveryTime,
            dialogConfig = editState.activationDialogConfig,
            remoteConfig = editState.activationRemoteConfig,
            onEnabledChange = { update { copy(activationEnabled = it) } },
            onCodesChange = { update { copy(activationCodes = it) } },
            onRequireEveryTimeChange = { update { copy(activationRequireEveryTime = it) } },
            onDialogConfigChange = { update { copy(activationDialogConfig = it) } },
            onRemoteConfigChange = { update { copy(activationRemoteConfig = it) } }
        )

        AnnouncementCard(
            enabled = editState.announcementEnabled,
            announcement = editState.announcement,
            onEnabledChange = { update { copy(announcementEnabled = it) } },
            onAnnouncementChange = { update { copy(announcement = it) } }
        )

        SplashScreenCard(
            enabled = editState.splashEnabled,
            splashConfig = editState.splashConfig,
            splashMediaUri = editState.splashMediaUri,
            savedSplashPath = editState.splashConfig.mediaPath,
            onEnabledChange = { update { copy(splashEnabled = it) } },
            onSelectImage = { splashImagePickerLauncher.launch("image/*") },
            onSelectVideo = { splashVideoPickerLauncher.launch("video/*") },
            onSelectLottie = { model.selectMedia(it, SplashType.LOTTIE) },
            onLottieChange = { options -> update { copy(splashConfig = splashConfig.copy(lottie = options)) } },
            onDurationChange = { duration ->
                update { copy(splashConfig = splashConfig.copy(duration = duration)) }
            },
            onClickToSkipChange = { skip ->
                update { copy(splashConfig = splashConfig.copy(clickToSkip = skip)) }
            },
            onShowCountdownChange = { show ->
                update { copy(splashConfig = splashConfig.copy(showCountdown = show)) }
            },
            onOrientationChange = { orientation ->
                update { copy(splashConfig = splashConfig.copy(orientation = orientation)) }
            },
            onFillScreenChange = { fill ->
                update { copy(splashConfig = splashConfig.copy(fillScreen = fill)) }
            },
            onEnableAudioChange = { audio ->
                update { copy(splashConfig = splashConfig.copy(enableAudio = audio)) }
            },
            onVideoTrimChange = { start, end, total ->
                update {
                    copy(
                        splashConfig = splashConfig.copy(
                            videoStartMs = start,
                            videoEndMs = end,
                            videoDurationMs = total
                        )
                    )
                }
            },
            onClearMedia = {
                update {
                    copy(
                        splashEnabled = false,
                        splashConfig = splashConfig.copy(
                            type = SplashType.IMAGE,
                            mediaPath = null,
                            videoStartMs = 0L,
                            videoEndMs = 5000L,
                            videoDurationMs = 0L
                        ),
                        splashMediaUri = null
                    )
                }
            }
        )
    }
}
