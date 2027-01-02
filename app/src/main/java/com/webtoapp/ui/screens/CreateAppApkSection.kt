package com.webtoapp.ui.screens

import com.webtoapp.core.shell.GodotAndroidRuntime
import com.webtoapp.core.apkbuilder.JarSigner
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.webtoapp.core.apkbuilder.GeneratedSdkLevels
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.util.AppConstants
import com.webtoapp.util.ConfigPresetStorage
import com.webtoapp.util.SavedNetworkTrustPreset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private val PACKAGE_NAME_REGEX = AppConstants.PACKAGE_NAME_REGEX

@Composable
internal fun ApkSaepPolicyRow(checked: Boolean, change: (Boolean) -> Unit) {
    WtaToggleRow(
        title = Strings.saepPolicyTitle,
        icon = Icons.Outlined.VerifiedUser,
        checked = checked,
        subtitle = Strings.saepPolicyHint.ifDescriptionsShown(),
        onCheckedChange = change
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppBuildSettings(
    config: ApkExportConfig,
    onConfigChange: (ApkExportConfig) -> Unit,
    appType: AppType,
    externalBrowser: Boolean = false
) {
    val coroutineScope = rememberCoroutineScope()
    val packageNameBringIntoViewRequester = remember { BringIntoViewRequester() }
    val versionNameBringIntoViewRequester = remember { BringIntoViewRequester() }
    val versionCodeBringIntoViewRequester = remember { BringIntoViewRequester() }

    val packageName = config.customPackageName ?: ""
    val isPackageNameInvalid = packageName.isNotBlank() &&
        !packageName.matches(PACKAGE_NAME_REGEX)

    EditorDisclosureCard(Strings.editorAppBuild, EditorConfigCard.APP_BUILD) {
        WtaSection(
            title = Strings.apkIdentityBuildSection,
            icon = Icons.Outlined.Badge,
            summary = listOfNotNull(config.customVersionName, config.architecture.displayName).joinToString(" · "),
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            WtaEditorPanels(
                listOf(Strings.editorPackage, Strings.editorCompatibility, Strings.editorDeepLinks).take(if (externalBrowser) 2 else 3),
                listOf(
                    listOf(Strings.customPackageName, Strings.versionName, Strings.versionCode, Strings.autoVersionBump),
                    listOf(Strings.apkArchitecture, Strings.minSdkOverrideTitle, Strings.targetSdkOverrideTitle),
                    listOf(Strings.deepLinkSetting)
                ).take(if (externalBrowser) 2 else 3)
            ) { panel ->
                when (panel) {
                    0 -> Column(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                ),
                            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                        ) {
                            WtaTextField(
                                value = packageName,
                                onValueChange = {
                                    onConfigChange(config.copy(customPackageName = it.ifBlank { null }))
                                },
                                label = { Text(Strings.customPackageName, modifier = Modifier.wtaSettingAnchor(Strings.customPackageName)) },
                                placeholder = { Text(Strings.apkPackageNamePlaceholder) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(packageNameBringIntoViewRequester)
                                    .onFocusEvent { focusState ->
                                        if (focusState.isFocused) {
                                            coroutineScope.launch {
                                                packageNameBringIntoViewRequester.bringIntoView()
                                            }
                                        }
                                    },
                                isError = isPackageNameInvalid,
                                supportingText = {
                                    if (isPackageNameInvalid) {
                                        Text(
                                            Strings.packageNameInvalidFormat,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else if (LocalShowDescriptions.current) {
                                        Text(Strings.packageNameHint)
                                    }
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                            ) {
                                WtaTextField(
                                    value = config.customVersionName ?: "",
                                    onValueChange = {
                                        onConfigChange(config.copy(customVersionName = it.ifBlank { null }))
                                    },
                                    label = { Text(Strings.versionName, modifier = Modifier.wtaSettingAnchor(Strings.versionName)) },
                                    placeholder = { Text(Strings.apkVersionNamePlaceholder) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewRequester(versionNameBringIntoViewRequester)
                                        .onFocusEvent { focusState ->
                                            if (focusState.isFocused) {
                                                coroutineScope.launch {
                                                    versionNameBringIntoViewRequester.bringIntoView()
                                                }
                                            }
                                        }
                                )

                                WtaTextField(
                                    value = config.customVersionCode?.toString() ?: "",
                                    onValueChange = { input ->
                                        val code = input.filter { it.isDigit() }.toIntOrNull()
                                        onConfigChange(config.copy(customVersionCode = code))
                                    },
                                    label = { Text(Strings.versionCode, modifier = Modifier.wtaSettingAnchor(Strings.versionCode)) },
                                    placeholder = { Text(Strings.apkVersionCodePlaceholder) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewRequester(versionCodeBringIntoViewRequester)
                                        .onFocusEvent { focusState ->
                                            if (focusState.isFocused) {
                                                coroutineScope.launch {
                                                    versionCodeBringIntoViewRequester.bringIntoView()
                                                }
                                            }
                                        },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                        }
                        WtaToggleRow(
                            title = Strings.autoVersionBump,
                            subtitle = Strings.autoVersionBumpHint.ifDescriptionsShown(),
                            checked = config.autoVersionBump,
                            onCheckedChange = { onConfigChange(config.copy(autoVersionBump = it)) }
                        )
                    }
                    1 -> Column(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                ),
                            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                        ) {
                            Text(
                                text = Strings.apkArchitecture,
                                modifier = Modifier.wtaSettingAnchor(Strings.apkArchitecture),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            WtaAdaptiveChoices(
                                options = ApkArchitecture.entries.map { it.displayName },
                                selectedIndex = config.architecture.ordinal,
                                enabled = true,
                                onSelect = { onConfigChange(config.copy(architecture = ApkArchitecture.entries[it])) }
                            )
                            if (LocalShowDescriptions.current) {
                                Text(
                                    text = config.architecture.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        WtaSectionDivider()
                        val effectiveTargetSdk = if (!appType.requiresProcessExec) {
                            config.targetSdk ?: GeneratedSdkLevels.TEMPLATE_TARGET_SDK
                        } else {
                            GeneratedSdkLevels.PROCESS_EXEC_TARGET_SDK
                        }
                        MinSdkOverrideRows(
                            config = config,
                            effectiveTargetSdk = effectiveTargetSdk,
                            onConfigChange = onConfigChange
                        )
                        if (!appType.requiresProcessExec) {
                            WtaSectionDivider()
                            TargetSdkOverrideRows(
                                config = config,
                                onConfigChange = onConfigChange
                            )
                        }
                    }
                    2 -> Column(Modifier.fillMaxWidth()) {
                        WtaToggleRow(
                            title = Strings.deepLinkSetting,
                            subtitle = Strings.deepLinkSettingHint.ifDescriptionsShown(),
                            icon = Icons.Outlined.Link,
                            checked = config.deepLinkEnabled,
                            onCheckedChange = { onConfigChange(config.copy(deepLinkEnabled = it)) }
                        )
                        AnimatedVisibility(
                            visible = wtaSettingChildrenVisible(Strings.deepLinkSetting, config.deepLinkEnabled),
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            var customHostsText by androidx.compose.runtime.saveable.rememberSaveable {
                                mutableStateOf(config.customDeepLinkHosts.joinToString("\n"))
                            }
                            LaunchedEffect(config.customDeepLinkHosts) {
                                val parsed = customHostsText.split("\n", ",", " ").map { it.trim() }.filter { it.isNotBlank() }
                                if (parsed != config.customDeepLinkHosts) {
                                    customHostsText = config.customDeepLinkHosts.joinToString("\n")
                                }
                            }
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                )
                            ) {
                                Text(
                                    text = Strings.deepLinkCustomHostsLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 4.dp).wtaSettingAnchor(Strings.deepLinkCustomHostsLabel)
                                )
                                if (LocalShowDescriptions.current) {
                                    Text(
                                        text = Strings.deepLinkCustomHostsHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                                WtaTextField(
                                    label = null,
                                    value = customHostsText,
                                    enabled = config.deepLinkEnabled,
                                    onValueChange = { newText ->
                                        customHostsText = newText
                                        val hosts = newText.split("\n", ",", " ")
                                            .map { it.trim() }
                                            .filter { it.isNotBlank() }
                                        onConfigChange(config.copy(customDeepLinkHosts = hosts))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("api.example.com\ncdn.example.com") },
                                    minLines = 2,
                                    maxLines = 4,
                                    textStyle = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        WtaSection(
            title = Strings.apkBuildOptionsSection,
            icon = Icons.Outlined.Tune,
            summary = if (config.saepEnabled || !config.nativeLaunchSceneJson.isNullOrBlank()) Strings.editorOn else Strings.defaultLabel,
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            ApkSaepPolicyRow(config.saepEnabled) { onConfigChange(config.copy(saepEnabled = it)) }
            if (appType == AppType.WEB || appType == AppType.MULTI_WEB) {
                NativeLaunchScenePicker(config.nativeLaunchSceneJson) {
                    onConfigChange(config.copy(nativeLaunchSceneJson = it))
                }
            }
        }

        ApkSigningSettings()
    }
}

@Composable
internal fun RuntimeFileAndNetworkSettings(
    config: ApkExportConfig,
    antiCapture: Boolean,
    onConfigChange: (ApkExportConfig) -> Unit,
    clientCertificateAuthEnabled: Boolean,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit,
    appType: AppType,
    externalBrowser: Boolean
) {
    val documentsSupported = appType != AppType.FRONTEND || config.engineType != GodotAndroidRuntime.engineType
    val documents = documentsSupported && config.appDocuments.enabled
    val logging = config.diagnosticLogMode.record
    WtaSection(
        title = Strings.editorFilesLogs,
        icon = Icons.Outlined.FolderOpen,
        summary = when {
            documents && logging -> Strings.editorOn
            documents -> Strings.documentsProvider
            logging -> Strings.apkLoggingTitle
            else -> Strings.editorOff
        },
        headerStyle = WtaSectionHeaderStyle.Quiet,
        collapsible = true,
        initiallyExpanded = false
    ) {
        AppDocumentsSettings(config, appType, change = onConfigChange)
    }

    if (!externalBrowser) NetworkTrustConfigPanel(
        config = config.networkTrustConfig,
        clientCertificateAuthEnabled = clientCertificateAuthEnabled,
        antiCapture = antiCapture,
        onConfigChange = { onConfigChange(config.copy(networkTrustConfig = it)) },
        onClientCertificateAuthEnabledChange = onClientCertificateAuthEnabledChange
    )
}

@Composable
private fun ApkSigningSettings() {
    val context = LocalContext.current.applicationContext
    var options by remember(context) { mutableStateOf<JarSigner.SigningSchemeOptions?>(null) }
    LaunchedEffect(context) {
        options = withContext(Dispatchers.IO) { JarSigner.readSigningSchemeOptions(context) }
    }
    val signingKey = remember(context) { lazy { JarSigner(context) } }
    val schemes = options
    WtaSection(
        title = Strings.signingSectionTitle,
        icon = Icons.Outlined.Draw,
        summary = schemes?.let {
            buildList {
                if (it.v1Enabled) add("V1")
                if (it.v2Enabled) add("V2")
                if (it.v3Enabled) add("V3")
            }.joinToString(" · ")
        },
        headerStyle = WtaSectionHeaderStyle.Quiet,
        collapsible = true,
        initiallyExpanded = false
    ) {
        val signer by produceState<JarSigner?>(null, signingKey) {
            value = withContext(Dispatchers.IO) { signingKey.value }
        }
        WtaEditorPanels(
            listOf(Strings.editorKeys, Strings.editorSignMethods),
            listOf(
                listOf(Strings.createKeystore, Strings.importKeystore, Strings.exportKeystore, Strings.viewFingerprints, Strings.removeCustomKeystore),
                listOf(Strings.signingSchemeV1Title, Strings.signingSchemeV2Title, Strings.signingSchemeV3Title, Strings.signingSchemeAutoFallbackTitle)
            )
        ) { panel ->
            val ready = signer
            when {
                ready == null || schemes == null -> WtaLoadingState(Modifier.padding(16.dp), fillMaxSize = false)
                panel == 0 -> CustomSigningSection(ready)
                else -> SigningSchemeSection(ready, schemes) { options = it }
            }
        }
    }
}

@Composable
internal fun NetworkTrustConfigPanel(
    config: NetworkTrustConfig,
    clientCertificateAuthEnabled: Boolean,
    antiCapture: Boolean,
    onConfigChange: (NetworkTrustConfig) -> Unit,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var presets by remember { mutableStateOf<List<SavedNetworkTrustPreset>>(emptyList()) }
    LaunchedEffect(Unit) {
        presets = withContext(Dispatchers.IO) { ConfigPresetStorage.loadNetworkTrust(context) }
    }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    WtaSection(
        title = Strings.networkTrustTitle,
        icon = Icons.Outlined.VerifiedUser,
        summary = when {
            clientCertificateAuthEnabled -> "mTLS"
            config.customCaCertificates.isNotEmpty() -> "CA · " + config.customCaCertificates.size
            config.trustUserCa && !antiCapture -> Strings.trustUserCa
            config.trustSystemCa -> Strings.trustSystemCa
            else -> Strings.editorOff
        },
        headerStyle = WtaSectionHeaderStyle.Quiet,
        collapsible = true,
        initiallyExpanded = false
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ProjectTrustRows(
                config = config,
                desktop = false,
                antiCapture = antiCapture,
                clientCertificateAuthEnabled = clientCertificateAuthEnabled,
                onClientCertificateAuthEnabledChange = onClientCertificateAuthEnabledChange,
                change = onConfigChange
            )
            WtaSectionDivider()
            WtaSettingRow(
                title = Strings.saveNetworkPreset,
                subtitle = Strings.saveNetworkPresetHint.ifDescriptionsShown(),
                icon = Icons.Outlined.BookmarkAdd,
                onClick = {
                    presetName = ""
                    showSavePresetDialog = true
                }
            ) {
                Text(
                    text = Strings.save,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (presets.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                WtaPagedItems(presets, 4, { it.name }) { index, preset ->
                    WtaSettingRow(
                        title = preset.name,
                        subtitle = Strings.applySavedNetworkPreset.ifDescriptionsShown(),
                        icon = Icons.Outlined.Inventory2,
                        onClick = { onConfigChange(preset.config) }
                    ) {
                        TextButton(
                            onClick = {
                                presets = ConfigPresetStorage.deleteNetworkTrust(context, preset.id)
                            }
                        ) {
                            Text(Strings.btnDelete)
                        }
                    }
                    if (index != presets.lastIndex) {
                        WtaSectionDivider()
                    }
                }
            }
        }
    }

    if (showSavePresetDialog) {
        WtaAlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = Strings.saveNetworkPresetTitle,
            content = {
                WtaTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text(Strings.presetName) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        presets = ConfigPresetStorage.saveNetworkTrust(context, presetName, config)
                        showSavePresetDialog = false
                    },
                    enabled = presetName.isNotBlank()
                ) {
                    Text(Strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text(Strings.btnCancel)
                }
            }
        )
    }
}

@Composable
private fun CustomSigningSection(signer: JarSigner) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var signerType by remember { mutableStateOf(signer.getSignerType()) }
    var certInfo by remember { mutableStateOf(signer.getCertificateInfo()) }

    var showImportPasswordDialog by remember { mutableStateOf(false) }
    var showExportPasswordDialog by remember { mutableStateOf(false) }
    var showRemoveConfirmDialog by remember { mutableStateOf(false) }
    var showCreateKeystoreDialog by remember { mutableStateOf(false) }
    var showFingerprintDialog by remember { mutableStateOf(false) }
    var pendingKeystoreUri by remember { mutableStateOf<Uri?>(null) }
    var passwordInput by remember { mutableStateOf("") }

    var keyPasswordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }

    val keystorePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            pendingKeystoreUri = it
            passwordInput = ""
            importError = null
            showImportPasswordDialog = true
        }
    }

    val keystoreExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-pkcs12")
    ) { uri: Uri? ->
        uri?.let {
            pendingKeystoreUri = it
            passwordInput = ""
            showExportPasswordDialog = true
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
    ) {

        Column(modifier = Modifier.fillMaxWidth()) {
            WtaSettingRow(
                title = when (signerType) {
                    com.webtoapp.core.apkbuilder.JarSigner.SignerType.PKCS12_CUSTOM -> Strings.signingTypeCustom
                    com.webtoapp.core.apkbuilder.JarSigner.SignerType.PKCS12_AUTO -> Strings.signingTypeAutoGenerated
                    com.webtoapp.core.apkbuilder.JarSigner.SignerType.ANDROID_KEYSTORE -> Strings.signingTypeAndroidKeyStore
                },
                subtitle = certInfo,
                icon = if (signerType == com.webtoapp.core.apkbuilder.JarSigner.SignerType.PKCS12_CUSTOM)
                    Icons.Outlined.VerifiedUser else Icons.Outlined.Shield,
                subtitleMaxLines = 5
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            WtaSettingRow(
                title = Strings.createKeystore,
                subtitle = Strings.createKeystoreNote.ifDescriptionsShown(),
                icon = Icons.Outlined.AddModerator,
                onClick = { showCreateKeystoreDialog = true }
            )
            WtaSectionDivider()
            WtaSettingRow(
                title = Strings.importKeystore,
                subtitle = null,
                icon = Icons.Outlined.FileUpload,
                onClick = { keystorePickerLauncher.launch(arrayOf("*/*")) }
            )
            WtaSectionDivider()
            WtaSettingRow(
                title = Strings.exportKeystore,
                subtitle = null,
                icon = Icons.Outlined.FileDownload,
                onClick = { keystoreExportLauncher.launch("webtoapp_signing.p12") }
            )
            if (certInfo != null) {
                WtaSectionDivider()
                WtaSettingRow(
                    title = Strings.viewFingerprints,
                    subtitle = null,
                    icon = Icons.Outlined.Fingerprint,
                    onClick = { showFingerprintDialog = true }
                )
            }
            if (signerType == com.webtoapp.core.apkbuilder.JarSigner.SignerType.PKCS12_CUSTOM) {
                WtaSectionDivider()
                WtaSettingRow(
                    title = Strings.removeCustomKeystore,
                    subtitle = null,
                    icon = Icons.Outlined.Delete,
                    onClick = { showRemoveConfirmDialog = true },
                    tone = WtaRowTone.Danger
                )
            }
        }

        snackbarMessage?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall)
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(3000)
                snackbarMessage = null
            }
        }
    }

    if (showCreateKeystoreDialog) {
        CreateKeystoreDialog(
            onDismiss = { showCreateKeystoreDialog = false },
            onCreate = { spec ->
                coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val success = signer.createCustomKeystore(spec)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        if (success) {
                            signerType = signer.getSignerType()
                            certInfo = signer.getCertificateInfo()
                            showCreateKeystoreDialog = false
                            snackbarMessage = Strings.certCreateSuccess
                        } else {
                            snackbarMessage = Strings.certCreateFailed
                        }
                    }
                }
            }
        )
    }

    if (showFingerprintDialog) {
        FingerprintDialog(
            fingerprints = remember { signer.getCertificateFingerprints() },
            onDismiss = { showFingerprintDialog = false },
            onCopied = { snackbarMessage = Strings.fingerprintCopied }
        )
    }

    if (showImportPasswordDialog) {
        WtaAlertDialog(
            onDismissRequest = {
                showImportPasswordDialog = false
                pendingKeystoreUri = null
                passwordInput = ""
                keyPasswordInput = ""
                importError = null
            },
            icon = Icons.Outlined.Key,
            title = Strings.importKeystore,
            content = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = Strings.keystorePasswordHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    WtaTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            importError = null
                        },
                        label = { Text(Strings.keystorePassword) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible)
                            androidx.compose.ui.text.input.VisualTransformation.None
                        else
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        isError = importError != null,
                        supportingText = importError?.let { error ->
                            { Text(error, color = MaterialTheme.colorScheme.error) }
                        }
                    )

                    WtaTextField(
                        value = keyPasswordInput,
                        onValueChange = {
                            keyPasswordInput = it
                            importError = null
                        },
                        label = { Text(Strings.keyPasswordOptional) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible)
                            androidx.compose.ui.text.input.VisualTransformation.None
                        else
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        supportingText = {
                            Text(
                                text = Strings.keyPasswordHint,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uri = pendingKeystoreUri ?: return@TextButton
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            try {
                                val tempFile = java.io.File(context.cacheDir, "import_keystore_temp")
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    tempFile.outputStream().use { output ->
                                        input.copyTo(output)
                                    }
                                }

                                val keyPassParam = keyPasswordInput.takeIf { it.isNotEmpty() }
                                val result = signer.importKeystore(tempFile, passwordInput, keyPassParam)
                                tempFile.delete()

                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    when (result) {
                                        is com.webtoapp.core.apkbuilder.JarSigner.KeystoreImportResult.Success -> {
                                            signerType = signer.getSignerType()
                                            certInfo = signer.getCertificateInfo()
                                            showImportPasswordDialog = false
                                            pendingKeystoreUri = null
                                            passwordInput = ""
                                            keyPasswordInput = ""
                                            importError = null
                                            snackbarMessage = Strings.keystoreImportSuccess
                                        }

                                        com.webtoapp.core.apkbuilder.JarSigner.KeystoreImportResult.StorePasswordRejected ->
                                            importError = Strings.keystoreStorePasswordRejected

                                        is com.webtoapp.core.apkbuilder.JarSigner.KeystoreImportResult.KeyPasswordRejected ->
                                            importError = Strings.keystoreKeyPasswordRejected

                                        com.webtoapp.core.apkbuilder.JarSigner.KeystoreImportResult.NoKeyEntry ->
                                            importError = Strings.keystoreNoKeyEntry

                                        com.webtoapp.core.apkbuilder.JarSigner.KeystoreImportResult.UnsupportedFormat ->
                                            importError = Strings.keystoreUnsupportedFormat
                                    }
                                }
                            } catch (e: Exception) {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    importError = Strings.keystoreImportFailed
                                }
                            }
                        }
                    },
                    enabled = passwordInput.isNotEmpty()
                ) {
                    Text(Strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showImportPasswordDialog = false
                    pendingKeystoreUri = null
                    passwordInput = ""
                    keyPasswordInput = ""
                    importError = null
                }) {
                    Text(Strings.cancel)
                }
            }
        )
    }

    if (showExportPasswordDialog) {
        WtaAlertDialog(
            onDismissRequest = {
                showExportPasswordDialog = false
                pendingKeystoreUri = null
                passwordInput = ""
            },
            icon = Icons.Outlined.FileDownload,
            title = Strings.exportKeystore,
            content = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = Strings.exportPasswordHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    WtaTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(Strings.exportPassword) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible)
                            androidx.compose.ui.text.input.VisualTransformation.None
                        else
                            androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uri = pendingKeystoreUri ?: return@TextButton
                        coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            try {
                                val tempFile = java.io.File(context.cacheDir, "export_keystore_temp.p12")
                                val success = signer.exportPkcs12(tempFile, passwordInput)

                                if (success) {
                                    context.contentResolver.openOutputStream(uri)?.use { output ->
                                        tempFile.inputStream().use { input ->
                                            input.copyTo(output)
                                        }
                                    }
                                    tempFile.delete()
                                }

                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    showExportPasswordDialog = false
                                    pendingKeystoreUri = null
                                    passwordInput = ""
                                    snackbarMessage = if (success) Strings.keystoreExportSuccess else Strings.keystoreExportFailed
                                }
                            } catch (e: Exception) {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                    showExportPasswordDialog = false
                                    snackbarMessage = Strings.keystoreExportFailed
                                }
                            }
                        }
                    },
                    enabled = passwordInput.isNotEmpty()
                ) {
                    Text(Strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showExportPasswordDialog = false
                    pendingKeystoreUri = null
                    passwordInput = ""
                }) {
                    Text(Strings.cancel)
                }
            }
        )
    }

    if (showRemoveConfirmDialog) {
        WtaAlertDialog(
            onDismissRequest = { showRemoveConfirmDialog = false },
            title = Strings.removeCustomKeystore,
            text = Strings.keystoreRemoveConfirm,
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemoveConfirmDialog = false
                        coroutineScope.launch {
                            if (withContext(Dispatchers.IO) { signer.removeCustomPkcs12() }) {
                                signerType = signer.getSignerType()
                                certInfo = signer.getCertificateInfo()
                                snackbarMessage = Strings.keystoreRemoveSuccess
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(Strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirmDialog = false }) {
                    Text(Strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun SigningSchemeSection(
    signer: JarSigner,
    options: JarSigner.SigningSchemeOptions,
    onChange: (JarSigner.SigningSchemeOptions) -> Unit
) {
    var v1NameInput by remember { mutableStateOf(options.v1SignerName) }
    var schemeError by remember { mutableStateOf<String?>(null) }
    var savedHint by remember { mutableStateOf<String?>(null) }

    val effectiveName = remember(v1NameInput, options) {
        signer.resolveV1SignerName(v1NameInput)
    }

    fun persist(next: com.webtoapp.core.apkbuilder.JarSigner.SigningSchemeOptions) {
        onChange(signer.setSigningSchemeOptions(next))
        savedHint = Strings.signingSchemeSaved
    }

    fun toggleScheme(
        v1: Boolean = options.v1Enabled,
        v2: Boolean = options.v2Enabled,
        v3: Boolean = options.v3Enabled
    ) {
        if (!(v1 || v2 || v3)) {
            schemeError = Strings.signingSchemeAtLeastOne
            return
        }
        schemeError = null
        persist(options.copy(v1Enabled = v1, v2Enabled = v2, v3Enabled = v3))
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
    ) {
        Text(
            text = Strings.signingSchemeTitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal)
        )

        Column(
            Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            WtaOptionGrid(
                listOf(
                    WtaOption(Strings.signingSchemeV1Title, options.v1Enabled, label = "V1") { toggleScheme(v1 = it) },
                    WtaOption(Strings.signingSchemeV2Title, options.v2Enabled, label = "V2") { toggleScheme(v2 = it) },
                    WtaOption(Strings.signingSchemeV3Title, options.v3Enabled, label = "V3") { toggleScheme(v3 = it) }
                ), 3
            )
            if (LocalShowDescriptions.current) {
                Text(Strings.signingOptionsHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            schemeError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            WtaToggleRow(
                title = Strings.signingSchemeAutoFallbackTitle,
                subtitle = Strings.signingSchemeAutoFallbackDesc.ifDescriptionsShown(),
                icon = Icons.Outlined.Restore,
                checked = options.autoFallback,
                onCheckedChange = { persist(options.copy(autoFallback = it)) }
            )
        }

        AnimatedVisibility(visible = options.v1Enabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                    Text(
                        text = Strings.v1SignerNameTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    WtaTextField(
                        value = v1NameInput,
                        onValueChange = { input ->

                            v1NameInput = input.take(32)
                        },
                        label = { Text(Strings.v1SignerNameLabel, modifier = Modifier.wtaSettingAnchor(Strings.v1SignerNameLabel)) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Badge, null) },
                        trailingIcon = {
                            if (v1NameInput.isNotEmpty()) {
                                IconButton(onClick = {
                                    v1NameInput = ""
                                    persist(options.copy(v1SignerName = ""))
                                }) {
                                    Icon(Icons.Outlined.Clear, null)
                                }
                            }
                        },
                        supportingText = {
                            Text(
                                text = Strings.v1SignerNameHint,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusEvent { focusState ->

                                if (!focusState.isFocused && v1NameInput != options.v1SignerName) {
                                    persist(options.copy(v1SignerName = v1NameInput))
                                }
                            }
                    )

                    Text(
                        text = "${Strings.v1SignerNameAutoPreview}: META-INF/$effectiveName.SF · $effectiveName.RSA",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
        }

        savedHint?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall)
            LaunchedEffect(msg, options, v1NameInput) {
                kotlinx.coroutines.delay(2000)
                savedHint = null
            }
        }
    }
}

@Composable
private fun CreateKeystoreDialog(
    onDismiss: () -> Unit,
    onCreate: (com.webtoapp.core.apkbuilder.JarSigner.CertificateSpec) -> Unit
) {
    var alias by remember { mutableStateOf("key0") }
    var password by remember { mutableStateOf("") }
    var commonName by remember { mutableStateOf("") }
    var organization by remember { mutableStateOf("") }
    var organizationUnit by remember { mutableStateOf("") }
    var locality by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var validityYears by remember { mutableStateOf("30") }
    var keySize by remember { mutableStateOf(2048) }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.AddModerator,
        title = Strings.createKeystore,
        content = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = Strings.createKeystoreNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WtaTextField(
                    value = alias,
                    onValueChange = { alias = it; error = null },
                    label = { Text(Strings.certAlias) },
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )
                WtaTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text(Strings.keystorePassword) },
                    singleLine = true,
                    isError = error != null,
                    visualTransformation = if (passwordVisible)
                        androidx.compose.ui.text.input.VisualTransformation.None
                    else
                        androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                WtaTextField(
                    value = commonName,
                    onValueChange = { commonName = it },
                    label = { Text(Strings.certCommonName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                WtaTextField(
                    value = organization,
                    onValueChange = { organization = it },
                    label = { Text(Strings.certOrganization) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                WtaTextField(
                    value = organizationUnit,
                    onValueChange = { organizationUnit = it },
                    label = { Text(Strings.certOrganizationUnit) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WtaTextField(
                        value = locality,
                        onValueChange = { locality = it },
                        label = { Text(Strings.certLocality) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    WtaTextField(
                        value = state,
                        onValueChange = { state = it },
                        label = { Text(Strings.certState) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WtaTextField(
                        value = country,
                        onValueChange = { country = it.take(2).uppercase() },
                        label = { Text(Strings.certCountry) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    WtaTextField(
                        value = validityYears,
                        onValueChange = { input -> validityYears = input.filter { it.isDigit() }.take(3) },
                        label = { Text(Strings.certValidityYears) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = Strings.certKeySize,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                    listOf(2048, 4096).forEach { size ->
                        WtaChip(
                            selected = keySize == size,
                            onClick = { keySize = size },
                            label = "$size",
                            showSelectedCheck = false
                        )
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (alias.isBlank() || password.isBlank()) {
                        error = Strings.certAliasPasswordRequired
                        return@TextButton
                    }
                    onCreate(
                        com.webtoapp.core.apkbuilder.JarSigner.CertificateSpec(
                            alias = alias.trim(),
                            password = password,
                            commonName = commonName,
                            organization = organization,
                            organizationUnit = organizationUnit,
                            locality = locality,
                            state = state,
                            country = country,
                            validityYears = validityYears.toIntOrNull() ?: 30,
                            keySize = keySize
                        )
                    )
                }
            ) {
                Text(Strings.confirm)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

@Composable
private fun FingerprintDialog(
    fingerprints: com.webtoapp.core.apkbuilder.JarSigner.CertificateFingerprints?,
    onDismiss: () -> Unit,
    onCopied: () -> Unit
) {
    val context = LocalContext.current
    WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Fingerprint,
        title = Strings.viewFingerprints,
        content = {
            if (fingerprints == null) {
                Text(Strings.signingTypeAutoGenerated)
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FingerprintRow("MD5", fingerprints.md5) { copyToClipboard(context, "MD5", it); onCopied() }
                    FingerprintRow("SHA-1", fingerprints.sha1) { copyToClipboard(context, "SHA-1", it); onCopied() }
                    FingerprintRow("SHA-256", fingerprints.sha256) { copyToClipboard(context, "SHA-256", it); onCopied() }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(Strings.confirm) }
        }
    )
}

@Composable
private fun FingerprintRow(label: String, value: String, onCopy: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCopy(value) }
    ) {
        Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Icon(
                Icons.Outlined.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun copyToClipboard(context: android.content.Context, label: String, text: String) {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
        as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
}

private fun sdkName(api: Int): String {
    val version = when (api) {
        23 -> "6.0"
        24 -> "7.0"
        26 -> "8.0"
        28 -> "9"
        31 -> "12"
        33 -> "13"
        34 -> "14"
        35 -> "15"
        36 -> "16"
        else -> return "API $api"
    }
    return "Android $version · API $api"
}

@Composable
private fun SdkLevelField(title: String, selected: Int?, default: Int, options: List<Int>,
                          icon: androidx.compose.ui.graphics.vector.ImageVector,
                          hint: String, change: (Int?) -> Unit) {
    val levels = listOf<Int?>(null) + options
    val names = levels.map { if (it == null) WtaPreset(Strings.defaultLabel, sdkName(default)) else WtaPreset(sdkName(it)) }
    WtaPresetField(
        title, WtaPreset(title, (if (selected == null) Strings.defaultLabel + " · " else "") + sdkName(selected ?: default)),
        icon, names, levels.indexOf(selected)
    ) { change(levels[it]) }
    if (LocalShowDescriptions.current) {
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MinSdkOverrideRows(config: ApkExportConfig, effectiveTargetSdk: Int, onConfigChange: (ApkExportConfig) -> Unit) {
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        SdkLevelField(
            Strings.minSdkOverrideTitle, config.minSdk, GeneratedSdkLevels.TEMPLATE_MIN_SDK,
            GeneratedSdkLevels.MIN_SDK_CHOICES.filter { it <= effectiveTargetSdk }, Icons.Outlined.Devices,
            Strings.editorMinApiHint
        ) { onConfigChange(config.copy(minSdk = it)) }
    }
}

@Composable
private fun TargetSdkOverrideRows(config: ApkExportConfig, onConfigChange: (ApkExportConfig) -> Unit) {
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        SdkLevelField(
            Strings.targetSdkOverrideTitle, config.targetSdk, GeneratedSdkLevels.TEMPLATE_TARGET_SDK,
            GeneratedSdkLevels.TARGET_SDK_CHOICES, Icons.Outlined.SystemUpdate,
            Strings.editorTargetApiHint
        ) { value ->
            onConfigChange(config.copy(
                targetSdk = value,
                minSdk = GeneratedSdkLevels.clampMinSdk(config.minSdk, value ?: GeneratedSdkLevels.TEMPLATE_TARGET_SDK)
            ))
        }
    }
}
