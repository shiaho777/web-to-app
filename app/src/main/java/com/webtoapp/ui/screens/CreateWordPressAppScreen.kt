package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaChangingIcon
import com.webtoapp.ui.design.WtaSettingRow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.webtoapp.ui.screens.create.CreateDisclosure
import com.webtoapp.ui.screens.create.ProjectImportFeedback
import com.webtoapp.ui.screens.create.CreateAction
import com.webtoapp.core.download.RuntimeDownloadConsent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaSelectableRow
import com.webtoapp.ui.design.WtaSettingCard
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.core.network.DownloadMirrorPreference
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.core.wordpress.WordPressManager
import com.webtoapp.core.wordpress.WordPressSampleManager
import com.webtoapp.data.model.WordPressConfig
import com.webtoapp.ui.components.*
import com.webtoapp.ui.components.PhpExtensionsCard
import com.webtoapp.data.model.CustomPhpExtension
import com.webtoapp.ui.components.TypedSampleProjectsCard
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.screens.create.WtaCreateFlowSection
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateWordPressAppScreen(
    onBack: () -> Unit,
    onCreated: (
        name: String,
        wordpressConfig: WordPressConfig,
        iconUri: Uri?,
        themeType: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val accentColor = MaterialTheme.colorScheme.onSurface

    var appName by remember { mutableStateOf("") }
    var appIcon by remember { mutableStateOf<Uri?>(null) }

    var siteTitle by remember { mutableStateOf(Strings.wpDefaultSiteTitle) }
    var adminUser by remember { mutableStateOf("admin") }
    var adminEmail by remember { mutableStateOf("") }
    var adminPassword by remember { mutableStateOf("admin") }
    var sourceType by remember { mutableStateOf("BLANK") }

    var permalink by remember { mutableStateOf("postname") }

    var phpPort by remember { mutableStateOf(0) }
    var portConflictMode by remember { mutableStateOf(com.webtoapp.data.model.PortConflictMode.AUTO_KILL) }

    var siteLanguage by remember { mutableStateOf(Strings.wpDefaultSiteLanguageCode) }

    var detectedThemes by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeTheme by remember { mutableStateOf<String?>(null) }
    var detectedPlugins by remember { mutableStateOf<List<String>>(emptyList()) }
    var activePlugins by remember { mutableStateOf<Set<String>>(emptySet()) }
    var customPhpExtensions by remember { mutableStateOf<List<CustomPhpExtension>>(emptyList()) }
    var wpVersion by remember { mutableStateOf<String?>(null) }
    var isImportMode by remember { mutableStateOf(false) }

    var isCreating by remember { mutableStateOf(false) }
    var creationPhase by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorThrowable by remember { mutableStateOf<Throwable?>(null) }

    val downloadState by WordPressDependencyManager.downloadState.collectAsStateWithLifecycle()
    var showDownloadDialog by remember { mutableStateOf(false) }
    var downloadCancelled by remember { mutableStateOf(false) }

    suspend fun downloadRuntime() = RuntimeDownloadConsent.runDownload(
        onDeclined = {
            downloadCancelled = true
            errorMessage = null
        }
    ) { WordPressDependencyManager.downloadAllDependencies(context) }


    val zipPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { zipUri ->
            scope.launch {
                isCreating = true
                creationPhase = Strings.wpCheckingDeps
                errorMessage = null
                isImportMode = true

                try {

                    if (!WordPressDependencyManager.isAllReady(context)) {
                        showDownloadDialog = true
                        val success = downloadRuntime()
                        showDownloadDialog = false
                        if (!success) {
                            if (!downloadCancelled) errorMessage = Strings.wpDownloadFailed
                            downloadCancelled = false
                            isCreating = false
                            return@launch
                        }
                    }

                    creationPhase = Strings.wpCreatingProject
                    val newProjectId = WordPressManager.createProject(context, siteTitle, adminUser, adminEmail)

                    if (newProjectId != null) {

                        val importSuccess = WordPressManager.importFullProject(context, newProjectId, zipUri, siteTitle)
                        if (importSuccess) {
                            projectId = newProjectId
                            sourceType = "ZIP"
                            creationPhase = Strings.wpProjectReady

                            val metadata = withContext(Dispatchers.IO) { WordPressManager.inspectProject(context, newProjectId) }
                            detectedThemes = metadata.themes
                            detectedPlugins = metadata.plugins
                            activePlugins = metadata.plugins.toSet()
                            activeTheme = metadata.themes.firstOrNull()
                            wpVersion = metadata.version
                        } else {
                            errorMessage = Strings.wpProjectCreateFailed
                        }
                    } else {
                        errorMessage = Strings.wpProjectCreateFailed
                    }
                } catch (e: Exception) {
                    errorMessage = e.message ?: Strings.wpProjectCreateFailed
                    errorThrowable = e
                } finally {
                    isCreating = false
                }
            }
        }
    }

    fun createNewSite() {
        scope.launch {
            isCreating = true
            creationPhase = Strings.wpCheckingDeps
            errorMessage = null
            isImportMode = false

            try {

                if (!WordPressDependencyManager.isAllReady(context)) {
                    showDownloadDialog = true
                    val success = downloadRuntime()
                    showDownloadDialog = false
                    if (!success) {
                        if (!downloadCancelled) errorMessage = Strings.wpDownloadFailed
                        downloadCancelled = false
                        isCreating = false
                        return@launch
                    }
                }

                creationPhase = Strings.wpCreatingProject
                val newProjectId = WordPressManager.createProject(context, siteTitle, adminUser, adminEmail)

                if (newProjectId != null) {
                    projectId = newProjectId
                    sourceType = "BLANK"
                    creationPhase = Strings.wpProjectReady
                    val metadata = withContext(Dispatchers.IO) { WordPressManager.inspectProject(context, newProjectId) }
                    detectedThemes = metadata.themes
                    detectedPlugins = metadata.plugins
                    activePlugins = metadata.plugins.toSet()
                    activeTheme = metadata.themes.firstOrNull()
                    wpVersion = metadata.version
                } else {
                    errorMessage = Strings.wpProjectCreateFailed
                }
            } catch (e: Exception) {
                errorMessage = e.message ?: Strings.wpProjectCreateFailed
                errorThrowable = e
            } finally {
                isCreating = false
            }
        }
    }

    val canCreate = projectId != null && !isCreating

    WtaCreateFlowScaffold(
        title = Strings.wpCreateTitle,
        onBack = onBack,
        actions = {
            CreateAction(
                label = Strings.btnCreate,
                small = true,
                onClick = {
                    projectId?.let { pid ->
                        onCreated(
                            appName.ifBlank { siteTitle },
                            WordPressConfig(
                                projectId = pid,
                                projectName = appName.ifBlank { siteTitle },
                                siteTitle = siteTitle,
                                adminUser = adminUser,
                                adminEmail = adminEmail,
                                adminPassword = adminPassword,
                                themeName = activeTheme ?: "",
                                plugins = detectedPlugins,
                                activePlugins = activePlugins.toList(),
                                permalinkStructure = permalink,
                                siteLanguage = siteLanguage,
                                autoInstall = true,
                                sourceType = sourceType,
                                phpPort = phpPort,
                                portConflictMode = portConflictMode,
                                customPhpExtensions = customPhpExtensions
                            ),
                            appIcon,
                            "AURORA"
                        )
                    }
                },
                enabled = canCreate
            )
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WpHeroSection(
                        accentColor = accentColor,
                        wpVersion = wpVersion
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        CreateAction(Strings.wpCreateNewSite, !isCreating, { createNewSite() }, Modifier.weight(1f),
                            icon = Icons.Outlined.Add)
                        ToolSecondary({ zipPickerLauncher.launch("application/zip") }, Strings.phpImportZip,
                            Modifier.weight(1f), enabled = !isCreating, leadingIcon = Icons.Outlined.FolderZip)
                    }
                    if (LocalShowDescriptions.current) {
                        Text(Strings.wpCreateNewSiteDesc, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Strings.wpImportProjectDesc, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            ProjectImportFeedback(isCreating, creationPhase, errorMessage, errorThrowable, "WordPress app create") {
                errorMessage = null
                errorThrowable = null
            }
            if (projectId != null && !isCreating) {
                RuntimeSuccessCard(
                    title = Strings.wpProjectReady,
                    subtitle = "ID: $projectId",
                    brandColor = accentColor
                )
            }
            if (projectId == null && !isCreating) {
                TypedSampleProjectsCard(
                    title = Strings.sampleProjects,
                    subtitle = Strings.sampleWpSubtitle.ifDescriptionsShown(),
                    samples = remember { WordPressSampleManager.getSampleProjects() },
                    onSelectSample = { sample ->
                        isCreating = true
                        creationPhase = Strings.importing
                        errorMessage = null
                        errorThrowable = null
                        scope.launch {
                            val result = WordPressSampleManager.extractSampleProject(context, sample.id)
                            result.onFailure {
                                errorMessage = it.message ?: Strings.projectImportFailed
                                errorThrowable = it
                                isCreating = false
                            }
                            result.onSuccess { path ->
                                creationPhase = Strings.wpCheckingDeps
                                errorMessage = null
                                isImportMode = false
                                try {

                                    if (!WordPressDependencyManager.isAllReady(context)) {
                                        showDownloadDialog = true
                                        val success = downloadRuntime()
                                        showDownloadDialog = false
                                        if (!success) {
                                            if (!downloadCancelled) errorMessage = Strings.wpDownloadFailed
                                            downloadCancelled = false
                                            isCreating = false
                                            return@onSuccess
                                        }
                                    }

                                    creationPhase = Strings.wpCreatingProject
                                    val newProjectId = WordPressManager.importProjectDirectory(context, java.io.File(path), sample.name)
                                    if (newProjectId != null) {
                                        projectId = newProjectId
                                        appName = sample.name
                                        siteTitle = sample.name
                                        sourceType = "SAMPLE"

                                        withContext(Dispatchers.IO) {
                                            try {
                                                val metadata = WordPressManager.inspectProject(context, newProjectId)
                                                detectedThemes = metadata.themes
                                                detectedPlugins = metadata.plugins
                                                activePlugins = metadata.plugins.toSet()
                                                activeTheme = metadata.themes.firstOrNull()
                                                wpVersion = metadata.version
                                                Unit
                                            } catch (e: Exception) { android.util.Log.w("CreateWPApp", "Failed to detect themes", e) }
                                        }

                                        creationPhase = Strings.wpProjectReady
                                    } else {
                                        errorMessage = Strings.wpProjectCreateFailed
                                    }
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: Strings.wpProjectCreateFailed
                                    errorThrowable = e
                                } finally {
                                    isCreating = false
                                }
                            }
                        }
                    }
                )
            }
            RuntimeIconPickerCard(
                appName = appName,
                onNameChange = { appName = it },
                appIcon = appIcon,
                onIconSelected = { appIcon = it }
            ) {
                WtaTextField(
                    value = siteTitle,
                    onValueChange = { siteTitle = it },
                    label = { Text(Strings.wpSiteTitle) },
                    placeholder = { Text(Strings.wpSiteTitleHint) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }

            if (projectId != null && !isCreating) {
                WtaCreateFlowSection(title = Strings.appConfig) {

                    WpAdminConfigCard(
                        adminUser = adminUser,
                        onAdminUserChange = { adminUser = it },
                        adminEmail = adminEmail,
                        onAdminEmailChange = { adminEmail = it },
                        adminPassword = adminPassword,
                        onAdminPasswordChange = { adminPassword = it },
                        accentColor = accentColor
                    )

                    WpThemeCard(
                        themes = detectedThemes,
                        activeTheme = activeTheme,
                        onActiveThemeChange = { activeTheme = it },
                        accentColor = accentColor
                    )

                    WpPluginCard(
                        plugins = detectedPlugins,
                        activePlugins = activePlugins,
                        onPluginToggled = { plugin ->
                            activePlugins = if (plugin in activePlugins) {
                                activePlugins - plugin
                            } else {
                                activePlugins + plugin
                            }
                        },
                        accentColor = accentColor
                    )

                    PhpExtensionsCard(
                        extensions = emptyMap(),
                        onToggle = { _, _ -> },
                        customExtensions = customPhpExtensions,
                        onCustomExtensionsChange = { customPhpExtensions = it }
                    )

                    WpPermalinkCard(
                        selected = permalink,
                        onSelect = { permalink = it },
                        accentColor = accentColor
                    )

                    WpLanguageCard(
                        selected = siteLanguage,
                        onSelect = { siteLanguage = it },
                        accentColor = accentColor
                    )

                    WpDbInfoCard(accentColor = accentColor)

                    com.webtoapp.ui.components.RuntimePortConfigSection(
                        port = phpPort,
                        portConflictMode = portConflictMode,
                        onPortChange = { phpPort = it },
                        onPortConflictModeChange = { portConflictMode = it }
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (showDownloadDialog) {
        WtaAlertDialog(
            onDismissRequest = {},
            title = Strings.wpDownloadDeps,
            content = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    when (val state = downloadState) {
                        is WordPressDependencyManager.DownloadState.Downloading -> {
                            Text("${Strings.wpDownloading}: ${state.currentFile}")
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = accentColor,
                                gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize
                            )
                            Text(
                                text = "${(state.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        is WordPressDependencyManager.DownloadState.Extracting -> {
                            Text("${Strings.wpExtracting}: ${state.fileName}")
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor, gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize)
                        }
                        is WordPressDependencyManager.DownloadState.Verifying -> {
                            Text(Strings.verifyingFile.replaceFirst("%s", state.fileName))
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor, gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize)
                        }
                        else -> {
                            Text(Strings.wpCheckingDeps)
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accentColor, gapSize = ProgressIndicatorDefaults.LinearIndicatorTrackGapSize)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "${Strings.wpMirrorSource}: ${
                            if (DownloadMirrorPreference.prefersChina(context))
                                Strings.wpMirrorCN
                            else
                                Strings.wpMirrorGlobal
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        downloadCancelled = true
                        WordPressDependencyManager.cancelDownload()
                        showDownloadDialog = false
                        isCreating = false
                    }
                ) { Text(Strings.btnCancel) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WpHeroSection(
    accentColor: Color,
    wpVersion: String?
) {
    val tags = buildList {
        wpVersion?.let { add("WP $it" to accentColor) }
        add("PHP" to accentColor)
        add("SQLite" to accentColor)
    }

    RuntimeHeroSection(
        icon = Icons.Outlined.Language,
        title = Strings.wpHeroTitle,
        subtitle = Strings.wpHeroDesc.ifDescriptionsShown(),
        brandColor = accentColor,
        tags = tags
    )
}

@Composable
private fun WpAdminConfigCard(
    adminUser: String,
    onAdminUserChange: (String) -> Unit,
    adminEmail: String,
    onAdminEmailChange: (String) -> Unit,
    adminPassword: String,
    onAdminPasswordChange: (String) -> Unit,
    accentColor: Color
) {
    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.AdminPanelSettings,
                title = Strings.wpAdminConfig,
                brandColor = accentColor
            )
            Spacer(modifier = Modifier.height(12.dp))

            WtaTextField(
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                value = adminUser,
                onValueChange = onAdminUserChange,
                label = { Text(Strings.wpAdminUser) },
                placeholder = { Text(Strings.wpAdminUserHint) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Person, null, modifier = Modifier.size(20.dp)) }
            )
            Spacer(modifier = Modifier.height(10.dp))

            WtaTextField(
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                value = adminEmail,
                onValueChange = onAdminEmailChange,
                label = { Text(Strings.wpAdminEmail) },
                placeholder = { Text(Strings.wpAdminEmailHint) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Email, null, modifier = Modifier.size(20.dp)) }
            )
            Spacer(modifier = Modifier.height(10.dp))

            var reveal by remember { mutableStateOf(false) }
            WtaTextField(
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconToggleButton(checked = reveal, onCheckedChange = { reveal = it }) {
                        WtaChangingIcon(if (reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, Strings.httpAuthShowPassword)
                    }
                },
                value = adminPassword,
                onValueChange = onAdminPasswordChange,
                label = { Text(Strings.wpAdminPassword) },
                placeholder = { Text(Strings.wpAdminPasswordHint) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Lock, null, modifier = Modifier.size(20.dp)) }
            )
        }
    }
}

@Composable
private fun WpThemeCard(
    themes: List<String>,
    activeTheme: String?,
    onActiveThemeChange: (String) -> Unit,
    accentColor: Color
) {
    if (themes.isEmpty()) {
        WtaSettingCard { WtaSettingRow(title = Strings.wpThemePanel, icon = Icons.Outlined.Palette, subtitle = Strings.wpNoThemes) }
    } else {
        CreateDisclosure(Strings.wpThemePanel, Icons.Outlined.Palette, activeTheme ?: Strings.wpInstalledThemes) {
            themes.forEach { theme ->
                WtaSelectableRow(title = theme, selected = theme == activeTheme,
                    onClick = { onActiveThemeChange(theme) }, accent = accentColor)
            }
        }
    }
}

@Composable
private fun WpPluginCard(
    plugins: List<String>,
    activePlugins: Set<String>,
    onPluginToggled: (String) -> Unit,
    accentColor: Color
) {
    if (plugins.isEmpty()) {
        WtaSettingCard { WtaSettingRow(title = Strings.wpPluginPanel, icon = Icons.Outlined.Extension, subtitle = Strings.wpNoPlugins) }
    } else {
        val count = plugins.count { it in activePlugins }
        CreateDisclosure(Strings.wpPluginPanel, Icons.Outlined.Extension, "${Strings.wpPluginActive} · $count / ${plugins.size}") {
            plugins.forEach { plugin ->
                WtaSelectableRow(
                    title = plugin.replace("-", " ").replaceFirstChar { it.uppercase() },
                    selected = plugin in activePlugins, multiple = true, accent = accentColor,
                    onClick = { onPluginToggled(plugin) }
                )
            }
        }
    }
}

@Composable
private fun WpPermalinkCard(
    selected: String,
    onSelect: (String) -> Unit,
    accentColor: Color
) {
    val options = listOf(
        Triple("plain", Strings.wpPermalinkPlain, Icons.Outlined.Tag),
        Triple("postname", Strings.wpPermalinkPostName, Icons.Outlined.Link),
        Triple("numeric", Strings.wpPermalinkNumeric, Icons.Outlined.Numbers)
    )

    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.Link,
                title = Strings.wpPermalink,
                brandColor = accentColor
            )
            Spacer(modifier = Modifier.height(12.dp))

            options.forEach { (value, label, icon) ->
                val isSelected = selected == value
                WtaSelectableRow(
                    title = label,
                    selected = isSelected,
                    onClick = { onSelect(value) },
                    accent = accentColor,
                    leading = {
                        Icon(
                            icon,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WpLanguageCard(
    selected: String,
    onSelect: (String) -> Unit,
    accentColor: Color
) {
    val languages = listOf(
        "zh_CN" to Strings.langChineseSimplified,
        "en_US" to Strings.langEnglish,
        "zh_TW" to Strings.langChineseTraditional,
        "ja" to Strings.langJapanese,
        "ko_KR" to Strings.langKorean,
        "ar" to Strings.langArabic,
        "es_ES" to Strings.langSpanish,
        "fr_FR" to Strings.langFrench,
        "de_DE" to Strings.langGerman,
        "pt_BR" to Strings.langPortugueseBrazil
    )

    CreateDisclosure(Strings.wpSiteLanguage, Icons.Outlined.Translate, languages.find { it.first == selected }?.second ?: selected) {
        languages.forEach { (code, label) ->
            WtaSelectableRow(label, selected == code, { onSelect(code) }, accent = accentColor)
        }
    }
}

@Composable
private fun WpDbInfoCard(accentColor: Color) {
    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.Storage,
                title = Strings.wpDbInfo,
                brandColor = accentColor
            )
            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WtaRadius.Button))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.CheckCircle, null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            Strings.wpDbType,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(WtaRadius.Button))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    Strings.wpDbEngine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "SQLite 3",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    Strings.wpDbMode,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    Strings.wpDbOfflineMode,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    Strings.wpDbPlugin,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "wp-sqlite-db",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
