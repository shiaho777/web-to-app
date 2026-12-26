package com.webtoapp.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.webtoapp.util.NetworkTrustStorage
import com.webtoapp.util.SavedNetworkTrustPreset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private val PACKAGE_NAME_REGEX = AppConstants.PACKAGE_NAME_REGEX

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ApkExportSection(
    config: ApkExportConfig,
    onConfigChange: (ApkExportConfig) -> Unit,
    clientCertificateAuthEnabled: Boolean,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit,
    onOpenPermissionConfig: (() -> Unit)? = null,
    appType: AppType,
    externalBrowser: Boolean = false
) {
    val coroutineScope = rememberCoroutineScope()
    val packageNameBringIntoViewRequester = remember { BringIntoViewRequester() }
    val versionNameBringIntoViewRequester = remember { BringIntoViewRequester() }
    val versionCodeBringIntoViewRequester = remember { BringIntoViewRequester() }

    val context = LocalContext.current
    var caImportError by remember { mutableStateOf<String?>(null) }
    val caPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            NetworkTrustStorage.importCertificates(context, uri)
        }.onSuccess { certs ->
            if (certs.isEmpty()) {
                caImportError = Strings.invalidCertificate
            } else {
                val next = config.networkTrustConfig.copy(
                    customCaCertificates = config.networkTrustConfig.customCaCertificates + certs
                )
                caImportError = null
                onConfigChange(config.copy(networkTrustConfig = next))
            }
        }.onFailure { error ->
            val reason = (error as? NetworkTrustStorage.InvalidCertificateException)?.reason
            caImportError = when (reason) {
                NetworkTrustStorage.InvalidReason.PRIVATE_KEY -> Strings.invalidCertificatePrivateKey
                NetworkTrustStorage.InvalidReason.UNRECOGNIZED -> Strings.invalidCertificateUnrecognized
                null -> error.message ?: Strings.invalidCertificate
            }
        }
    }

    val packageName = config.customPackageName ?: ""
    val isPackageNameInvalid = packageName.isNotBlank() &&
        !packageName.matches(PACKAGE_NAME_REGEX)

    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)) {

        WtaSection(
            title = Strings.apkIdentityBuildSection,
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = WtaSpacing.RowHorizontal,
                            vertical = WtaSpacing.ContentGap
                        ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                ) {
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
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
                            } else {
                                Text(Strings.packageNameHint)
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        OutlinedTextField(
                            colors = WtaDefaults.outlinedTextFieldColors(),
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

                        OutlinedTextField(
                            colors = WtaDefaults.outlinedTextFieldColors(),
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
                WtaSectionDivider()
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        ApkArchitecture.entries.forEach { arch ->
                            val isSelected = config.architecture == arch
                            WtaChip(
                                selected = isSelected,
                                onClick = { onConfigChange(config.copy(architecture = arch)) },
                                label = arch.displayName,
                                modifier = Modifier.weight(1f),
                                showSelectedCheck = false
                            )
                        }
                    }
                    Text(
                        text = config.architecture.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!externalBrowser) {
                    WtaSectionDivider()
                    WtaToggleRow(
                        title = Strings.deepLinkSetting,
                        subtitle = Strings.deepLinkSettingHint.ifDescriptionsShown(),
                        icon = Icons.Outlined.Link,
                        checked = config.deepLinkEnabled,
                        onCheckedChange = { onConfigChange(config.copy(deepLinkEnabled = it)) }
                    )
                    AnimatedVisibility(
                        visible = config.deepLinkEnabled,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        var customHostsText by remember(config.customDeepLinkHosts) {
                            mutableStateOf(config.customDeepLinkHosts.joinToString("\n"))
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
        }

        WtaSection(
            title = Strings.apkBuildOptionsSection,
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                WtaToggleRow(
                    title = Strings.apkLoggingTitle,
                    subtitle = Strings.apkLoggingHint.ifDescriptionsShown(),
                    icon = Icons.Outlined.Description,
                    checked = config.loggingEnabled,
                    onCheckedChange = { onConfigChange(config.copy(loggingEnabled = it)) }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.saepPolicyTitle,
                    subtitle = Strings.saepPolicyHint.ifDescriptionsShown(),
                    checked = config.saepEnabled,
                    onCheckedChange = { onConfigChange(config.copy(saepEnabled = it)) }
                )
            }
            if (appType == AppType.WEB || appType == AppType.MULTI_WEB) {
                NativeLaunchScenePicker(config.nativeLaunchSceneJson) {
                    onConfigChange(config.copy(nativeLaunchSceneJson = it))
                }
            }
            if (!externalBrowser) PerformanceOptimizationSection(
                config = config,
                onConfigChange = onConfigChange
            )
        }

        WtaSettingCard {
            AppDocumentsSettings(config, appType) { onConfigChange(config.copy(appDocuments = it)) }
        }

        if (onOpenPermissionConfig != null) {
            PermissionSummaryCard(
                permissions = config.runtimePermissions,
                onClick = onOpenPermissionConfig
            )
        }

        if (!externalBrowser) NetworkTrustConfigPanel(
            config = config.networkTrustConfig,
            clientCertificateAuthEnabled = clientCertificateAuthEnabled,
            importError = caImportError,
            onConfigChange = { networkTrustConfig ->
                onConfigChange(config.copy(networkTrustConfig = networkTrustConfig))
            },
            onClientCertificateAuthEnabledChange = onClientCertificateAuthEnabledChange,
            onImportCertificate = {
                caPickerLauncher.launch(
                    arrayOf(
                        "application/x-x509-ca-cert",
                        "application/x-pem-file",
                        "application/octet-stream",
                        "text/plain",
                        "*/*"
                    )
                )
            }
        )

        WtaSection(
            title = Strings.signingSectionTitle,
            headerStyle = WtaSectionHeaderStyle.Quiet,
            collapsible = true,
            initiallyExpanded = false
        ) {
            CustomSigningSection()

            SigningSchemeSection()
        }
    }
}

@Composable
private fun PerformanceOptimizationSection(
    config: ApkExportConfig,
    onConfigChange: (ApkExportConfig) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        WtaSectionDivider()
        WtaToggleRow(
            title = Strings.performanceOptimization,
            subtitle = if (config.performanceOptimization) Strings.perfEnabled else Strings.perfDisabled,
            icon = Icons.Outlined.Speed,
            checked = config.performanceOptimization,
            onCheckedChange = { onConfigChange(config.copy(performanceOptimization = it)) }
        )
    }

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.performanceOptimization, config.performanceOptimization),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = Strings.perfResourceOptimize,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            horizontal = WtaSpacing.RowHorizontal,
                            vertical = WtaSpacing.ContentGap
                        )
                    )
                        WtaToggleRow(
                            title = Strings.perfCompressImages,
                            subtitle = Strings.perfCompressImagesHint.ifDescriptionsShown(),
                            checked = config.performanceConfig.compressImages,
                            onCheckedChange = {
                                onConfigChange(config.copy(performanceConfig = config.performanceConfig.copy(compressImages = it)))
                            }
                        )
                        WtaSectionDivider()
                        WtaToggleRow(
                            title = Strings.perfConvertWebP,
                            subtitle = Strings.perfConvertWebPHint.ifDescriptionsShown(),
                            checked = config.performanceConfig.convertToWebP,
                            onCheckedChange = {
                                onConfigChange(config.copy(performanceConfig = config.performanceConfig.copy(convertToWebP = it)))
                            }
                        )
                        WtaSectionDivider()
                        WtaToggleRow(
                            title = Strings.perfMinifyCode,
                            subtitle = Strings.perfMinifyCodeHint.ifDescriptionsShown(),
                            checked = config.performanceConfig.minifyCode,
                            onCheckedChange = {
                                onConfigChange(config.copy(performanceConfig = config.performanceConfig.copy(minifyCode = it)))
                            }
                        )
                        WtaSectionDivider()
                        WtaToggleRow(
                            title = Strings.perfRemoveUnused,
                            subtitle = Strings.perfRemoveUnusedHint.ifDescriptionsShown(),
                            checked = config.performanceConfig.removeUnusedResources,
                            onCheckedChange = {
                                onConfigChange(config.copy(performanceConfig = config.performanceConfig.copy(removeUnusedResources = it)))
                            }
                        )
                }

            }
        }
    }

private val CleartextMode.title: String
    get() = when (this) {
        CleartextMode.AUTO -> Strings.cleartextAuto
        CleartextMode.BLOCK -> Strings.cleartextNone
        CleartextMode.CUSTOM -> Strings.cleartextCustom
        CleartextMode.ALLOW_ALL -> Strings.cleartextAll
    }

@Composable
private fun CleartextPolicyRow(config: NetworkTrustConfig, onChange: (NetworkTrustConfig) -> Unit) {
    val mode = config.trafficMode
    val hosts = config.trafficHosts
    var expanded by rememberWtaSettingExpansion(Strings.cleartextPolicyTitle)
    WtaChoiceRow(
        title = Strings.cleartextPolicyTitle,
        icon = Icons.Outlined.Http,
        value = "",
        subtitle = mode.title,
        isExpanded = expanded,
        onClick = { expanded = !expanded }
    )
    AnimatedVisibility(expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            CleartextMode.entries.forEach { option ->
                WtaSelectableRow(
                    title = option.title,
                    selected = mode == option,
                    onClick = {
                        onChange(config.copy(cleartextMode = option, cleartextTrafficPermitted = null, cleartextHosts = hosts))
                    }
                )
            }
            if (LocalShowDescriptions.current) {
                Text(
                    text = when (mode) {
                        CleartextMode.AUTO -> Strings.cleartextAutoHint
                        CleartextMode.BLOCK -> Strings.cleartextNoneHint
                        CleartextMode.CUSTOM -> Strings.cleartextHostsHint
                        CleartextMode.ALLOW_ALL -> Strings.cleartextRisk
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = WtaSpacing.ContentGap)
                )
            }
            val custom = mode == CleartextMode.CUSTOM
            AnimatedVisibility(custom || wtaSettingRequested(Strings.cleartextHostsLabel),
                enter = CardExpandTransition, exit = CardCollapseTransition) {
                val invalid = custom && CleartextPolicy.parseHosts(hosts) == null
                WtaTextField(
                    modifier = Modifier.fillMaxWidth(),
                    label = Strings.cleartextHostsLabel,
                    value = hosts,
                    enabled = custom,
                    isError = invalid,
                    minLines = 2,
                    maxLines = 6,
                    supportingText = when {
                        invalid -> Strings.cleartextInvalid
                        !custom -> Strings.cleartextCustom
                        else -> null
                    },
                    onValueChange = {
                        onChange(config.copy(cleartextMode = CleartextMode.CUSTOM, cleartextTrafficPermitted = null, cleartextHosts = it))
                    }
                )
            }
        }
    }
}

@Composable
internal fun NetworkTrustConfigPanel(
    config: NetworkTrustConfig,
    clientCertificateAuthEnabled: Boolean,
    importError: String?,
    onConfigChange: (NetworkTrustConfig) -> Unit,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit,
    onImportCertificate: () -> Unit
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
        headerStyle = WtaSectionHeaderStyle.Quiet,
        collapsible = true,
        initiallyExpanded = false
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            WtaToggleRow(
                title = Strings.trustSystemCa,
                subtitle = Strings.trustSystemCaHint.ifDescriptionsShown(),
                icon = Icons.Outlined.Security,
                checked = config.trustSystemCa,
                onCheckedChange = { onConfigChange(config.copy(trustSystemCa = it)) }
            )
            WtaSectionDivider()
            WtaToggleRow(
                title = Strings.trustUserCa,
                subtitle = Strings.trustUserCaHint.ifDescriptionsShown(),
                icon = Icons.Outlined.AdminPanelSettings,
                checked = config.trustUserCa,
                onCheckedChange = { onConfigChange(config.copy(trustUserCa = it)) }
            )
            WtaSectionDivider()
            WtaToggleRow(
                title = Strings.clientCertificateAuthTitle,
                subtitle = Strings.clientCertificateAuthDescription.ifDescriptionsShown(),
                icon = Icons.Outlined.Badge,
                checked = clientCertificateAuthEnabled,
                onCheckedChange = onClientCertificateAuthEnabledChange
            )
            WtaSectionDivider()
            CleartextPolicyRow(config, onConfigChange)
            WtaSectionDivider()
            WtaSettingRow(
                title = Strings.importCustomCa,
                subtitle = if (config.customCaCertificates.isEmpty()) {
                    Strings.importCustomCaHint
                } else {
                    Strings.importedCertificatesCount.replace("%d", config.customCaCertificates.size.toString())
                },
                icon = Icons.Outlined.UploadFile,
                onClick = onImportCertificate
            ) {
                Text(
                    text = Strings.btnImport,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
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

        if (!importError.isNullOrBlank()) {
            Text(importError, color = MaterialTheme.colorScheme.error)
        }

        config.customCaCertificates.forEach { cert ->
            Column(modifier = Modifier.fillMaxWidth()) {
                WtaSettingRow(
                    title = cert.displayName,
                    subtitle = "${Strings.sha256Prefix} ${cert.sha256.chunked(2).take(8).joinToString(":").uppercase()}...",
                    icon = Icons.Outlined.Badge
                ) {
                    TextButton(
                        onClick = {
                            onConfigChange(
                                config.copy(
                                    customCaCertificates = config.customCaCertificates.filterNot { it.id == cert.id }
                                )
                            )
                        }
                    ) {
                        Text(Strings.btnDelete)
                    }
                }
            }
        }

        if (presets.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                presets.forEachIndexed { index, preset ->
                    WtaSettingRow(
                        title = preset.name,
                        subtitle = Strings.applySavedNetworkPreset,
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
                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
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
fun CustomSigningSection() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val signer = remember { com.webtoapp.core.apkbuilder.JarSigner(context) }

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
                subtitle = Strings.createKeystoreNote,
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
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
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

                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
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
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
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
                        val success = signer.removeCustomPkcs12()
                        if (success) {
                            signerType = signer.getSignerType()
                            certInfo = signer.getCertificateInfo()
                            snackbarMessage = Strings.keystoreRemoveSuccess
                        }
                        showRemoveConfirmDialog = false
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
fun SigningSchemeSection() {
    val context = LocalContext.current
    val signer = remember { com.webtoapp.core.apkbuilder.JarSigner(context) }

    var options by remember { mutableStateOf(signer.getSigningSchemeOptions()) }

    var v1NameInput by remember { mutableStateOf(options.v1SignerName) }
    var schemeError by remember { mutableStateOf<String?>(null) }
    var savedHint by remember { mutableStateOf<String?>(null) }

    val effectiveName = remember(v1NameInput, options) {
        signer.resolveV1SignerName(v1NameInput)
    }

    fun persist(next: com.webtoapp.core.apkbuilder.JarSigner.SigningSchemeOptions) {
        options = signer.setSigningSchemeOptions(next)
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

        Column(modifier = Modifier.fillMaxWidth()) {
            WtaToggleRow(
                title = Strings.signingSchemeV1Title,
                subtitle = Strings.signingSchemeV1Desc.ifDescriptionsShown(),
                icon = Icons.Outlined.Layers,
                checked = options.v1Enabled,
                onCheckedChange = { toggleScheme(v1 = it) }
            )
            WtaSectionDivider()
            WtaToggleRow(
                title = Strings.signingSchemeV2Title,
                subtitle = Strings.signingSchemeV2Desc.ifDescriptionsShown(),
                icon = Icons.Outlined.Layers,
                checked = options.v2Enabled,
                onCheckedChange = { toggleScheme(v2 = it) }
            )
            WtaSectionDivider()
            WtaToggleRow(
                title = Strings.signingSchemeV3Title,
                subtitle = Strings.signingSchemeV3Desc.ifDescriptionsShown(),
                icon = Icons.Outlined.Layers,
                checked = options.v3Enabled,
                onCheckedChange = { toggleScheme(v3 = it) }
            )
        }

        schemeError?.let { err ->
            Text(err, color = MaterialTheme.colorScheme.error)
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
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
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
                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
                    value = alias,
                    onValueChange = { alias = it; error = null },
                    label = { Text(Strings.certAlias) },
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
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
                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
                    value = commonName,
                    onValueChange = { commonName = it },
                    label = { Text(Strings.certCommonName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
                    value = organization,
                    onValueChange = { organization = it },
                    label = { Text(Strings.certOrganization) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    colors = WtaDefaults.outlinedTextFieldColors(),
                    value = organizationUnit,
                    onValueChange = { organizationUnit = it },
                    label = { Text(Strings.certOrganizationUnit) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
                        value = locality,
                        onValueChange = { locality = it },
                        label = { Text(Strings.certLocality) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
                        value = state,
                        onValueChange = { state = it },
                        label = { Text(Strings.certState) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
                        value = country,
                        onValueChange = { country = it.take(2).uppercase() },
                        label = { Text(Strings.certCountry) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        colors = WtaDefaults.outlinedTextFieldColors(),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MinSdkOverrideRows(
    config: ApkExportConfig,
    effectiveTargetSdk: Int,
    onConfigChange: (ApkExportConfig) -> Unit
) {
    val enabled = config.minSdk != null
    val choices = GeneratedSdkLevels.MIN_SDK_CHOICES.filter { it <= effectiveTargetSdk }

    Column(modifier = Modifier.fillMaxWidth()) {
        WtaToggleRow(
            title = Strings.minSdkOverrideTitle,
            subtitle = (if (enabled) Strings.minSdkOverrideOnHint else Strings.minSdkOverrideOffHint)
                .ifDescriptionsShown(),
            icon = Icons.Outlined.Devices,
            checked = enabled,
            onCheckedChange = { on ->
                onConfigChange(
                    config.copy(
                        minSdk = if (on) {
                            GeneratedSdkLevels.defaultRaisedMinSdk(effectiveTargetSdk)
                        } else {
                            null
                        }
                    )
                )
            }
        )

        AnimatedVisibility(
            visible = enabled,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            SdkChoiceChips(
                choices = choices,
                selected = config.minSdk,
                onSelect = { value ->
                    onConfigChange(config.copy(minSdk = value))
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TargetSdkOverrideRows(
    config: ApkExportConfig,
    onConfigChange: (ApkExportConfig) -> Unit
) {
    val enabled = config.targetSdk != null

    Column(modifier = Modifier.fillMaxWidth()) {
        WtaToggleRow(
            title = Strings.targetSdkOverrideTitle,
            subtitle = (if (enabled) Strings.targetSdkOverrideOnHint else Strings.targetSdkOverrideOffHint)
                .ifDescriptionsShown(),
            icon = Icons.Outlined.SystemUpdate,
            checked = enabled,
            onCheckedChange = { on ->
                val newTarget = if (on) {
                    GeneratedSdkLevels.TEMPLATE_TARGET_SDK
                } else {
                    null
                }
                val cap = newTarget ?: GeneratedSdkLevels.TEMPLATE_TARGET_SDK
                onConfigChange(
                    config.copy(
                        targetSdk = newTarget,
                        minSdk = GeneratedSdkLevels.clampMinSdk(config.minSdk, cap)
                    )
                )
            }
        )

        AnimatedVisibility(
            visible = enabled,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            SdkChoiceChips(
                choices = GeneratedSdkLevels.TARGET_SDK_CHOICES,
                selected = config.targetSdk,
                onSelect = { value ->
                    onConfigChange(
                        config.copy(
                            targetSdk = value,
                            minSdk = GeneratedSdkLevels.clampMinSdk(config.minSdk, value)
                        )
                    )
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SdkChoiceChips(
    choices: List<Int>,
    selected: Int?,
    onSelect: (Int) -> Unit
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = WtaSpacing.RowHorizontal,
                vertical = WtaSpacing.ContentGap
            ),
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        choices.forEach { value ->
            WtaChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = value.toString(),
                showSelectedCheck = false
            )
        }
    }
}
