package com.webtoapp.ui.screens

import com.webtoapp.ui.screens.create.ProjectImportFeedback
import com.webtoapp.ui.screens.create.CreateAction
import com.webtoapp.ui.screens.create.ProjectSourceActions
import com.webtoapp.core.download.RuntimeDownloadConsent
import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.data.model.WebApp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.core.php.PhpAppRuntime
import com.webtoapp.core.php.PhpSampleManager
import com.webtoapp.core.wordpress.WordPressDependencyManager
import com.webtoapp.ui.components.TypedSampleProjectsCard
import com.webtoapp.data.model.PhpAppConfig
import com.webtoapp.ui.components.*
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaChip
import com.webtoapp.data.model.CustomPhpExtension
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.screens.create.WtaCreateFlowScaffold
import com.webtoapp.ui.screens.create.WtaCreateFlowSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

private const val MAX_ZIP_ENTRY_COUNT = 10_000
private const val MAX_ZIP_TOTAL_BYTES = 1024L * 1024 * 1024

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreatePhpAppScreen(
    existingApp: WebApp? = null,
    onBack: () -> Unit,
    onCreated: (
        name: String,
        phpAppConfig: PhpAppConfig,
        iconUri: Uri?,
        themeType: String
    ) -> Unit,
    onOpenLinuxEnv: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = existingApp != null

    var appName by remember { mutableStateOf(existingApp?.name.orEmpty()) }
    var appIcon by remember { mutableStateOf(existingApp?.iconPath?.let(Uri::parse)) }

    var documentRoot by remember { mutableStateOf("") }
    var entryFile by remember { mutableStateOf("index.php") }
    var phpPort by remember { mutableStateOf(0) }
    var portConflictMode by remember { mutableStateOf(com.webtoapp.data.model.PortConflictMode.AUTO_KILL) }
    var envVars by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    var selectedProjectDir by remember { mutableStateOf<String?>(null) }
    var localProjectDir by remember { mutableStateOf<String?>(null) }
    var detectedFramework by remember { mutableStateOf(existingApp?.phpAppConfig?.framework) }
    var projectId by remember { mutableStateOf<String?>(null) }
    val iconDiscovery = rememberProjectIconDiscovery(
        localProjectDir, appIcon, isEdit, documentRoot
    ) { appIcon = it }


    var composerDeps by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var composerDevDeps by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    var detectedWebDirs by remember { mutableStateOf<List<String>>(emptyList()) }
    var useCustomDocRoot by remember { mutableStateOf(false) }

    var phpExtensions by remember { mutableStateOf<Map<String, Boolean>>(mapOf(
        "pdo_sqlite" to true,
        "json" to true,
        "mbstring" to true,
        "openssl" to true,
        "curl" to false,
        "gd" to false,
        "zip" to false,
        "xml" to false
    )) }

    var customPhpExtensions by remember { mutableStateOf<List<CustomPhpExtension>>(emptyList()) }

    var detectedDbFiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var sqlitePath by remember { mutableStateOf("") }

    var frameworkVersion by remember { mutableStateOf<String?>(null) }

    var isCreating by remember { mutableStateOf(false) }
    var creationPhase by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorThrowable by remember { mutableStateOf<Throwable?>(null) }

    LaunchedEffect(existingApp) {
        existingApp?.phpAppConfig?.let { config ->
            documentRoot = config.documentRoot
            entryFile = config.entryFile
            phpPort = config.phpPort
            portConflictMode = config.portConflictMode
            envVars = config.envVars.toMutableMap()
            projectId = config.projectId
            selectedProjectDir = config.projectName
            localProjectDir = PhpAppRuntime(context).getProjectDir(config.projectId).absolutePath
            phpExtensions = mapOf(
                "pdo_sqlite" to true,
                "json" to true,
                "mbstring" to true,
                "openssl" to true,
                "curl" to false,
                "gd" to false,
                "zip" to false,
                "xml" to false
            ).toMutableMap().apply { putAll(config.phpExtensions) }
            customPhpExtensions = config.customPhpExtensions
        }
    }

    val downloadState by WordPressDependencyManager.downloadState.collectAsStateWithLifecycle()
    var showDownloadDialog by remember { mutableStateOf(false) }
    var downloadCancelled by remember { mutableStateOf(false) }

    suspend fun downloadRuntime() = RuntimeDownloadConsent.runDownload(
        onDeclined = {
            downloadCancelled = true
            errorMessage = null
            if (projectId == null) selectedProjectDir = null
        }
    ) { WordPressDependencyManager.downloadAllDependencies(context) }


    val processProjectDir: suspend (File) -> Unit = processProject@{ inputDir ->

        val projectDir = resolvePhpProjectRoot(inputDir)
        selectedProjectDir = projectDir.absolutePath

        val runtime = PhpAppRuntime(context)
        val framework = runtime.detectFramework(projectDir)
        detectedFramework = framework

        val detectedDocRoot = runtime.detectDocumentRoot(projectDir, framework)
        if (detectedDocRoot.isNotEmpty()) {
            documentRoot = detectedDocRoot
        }

        val detected = runtime.detectEntryFile(projectDir, detectedDocRoot)
        entryFile = detected

        val possibleDirs = listOf("public", "www", "htdocs", "web", "webroot", "html")
        detectedWebDirs = possibleDirs.filter { File(projectDir, it).isDirectory }

        val dbExtensions = listOf(".db", ".sqlite", ".sqlite3")
        detectedDbFiles = projectDir.walk().maxDepth(3)
            .filter { f -> dbExtensions.any { f.name.endsWith(it) } }
            .map { it.relativeTo(projectDir).path }
            .toList()
        if (detectedDbFiles.isNotEmpty()) {
            sqlitePath = detectedDbFiles.first()
        }

        val composerJson = File(projectDir, "composer.json")
        if (composerJson.exists()) {
            try {
                val content = composerJson.readText()
                val gson = com.google.gson.Gson()
                val json = gson.fromJson(content, com.google.gson.JsonObject::class.java)
                json.get("name")?.asString?.let { name ->
                    if (appName.isBlank()) appName = name.substringAfterLast("/")
                }

                json.getAsJsonObject("require")?.let { req ->
                    composerDeps = req.entrySet()
                        .filter { it.key != "php" }
                        .associate { it.key to it.value.asString }
                }
                json.getAsJsonObject("require-dev")?.let { dev ->
                    composerDevDeps = dev.entrySet()
                        .associate { it.key to it.value.asString }
                }

                json.getAsJsonObject("require")?.get("php")?.asString?.let {
                    frameworkVersion = it
                }

                val allDepKeys = (composerDeps.keys + composerDevDeps.keys).toSet()
                if (allDepKeys.any { it.contains("gd") || it.contains("image") || it.contains("intervention") }) {
                    phpExtensions = phpExtensions.toMutableMap().apply { put("gd", true) }
                }
                if (allDepKeys.any { it.contains("zip") || it.contains("archive") }) {
                    phpExtensions = phpExtensions.toMutableMap().apply { put("zip", true) }
                }
                if (allDepKeys.any { it.contains("xml") || it.contains("soap") }) {
                    phpExtensions = phpExtensions.toMutableMap().apply { put("xml", true) }
                }
                if (allDepKeys.any { it.contains("curl") || it.contains("guzzle") || it.contains("http") }) {
                    phpExtensions = phpExtensions.toMutableMap().apply { put("curl", true) }
                }
            } catch (e: Exception) { android.util.Log.w("CreatePhpApp", "Failed to parse composer.json dependencies", e) }
        }

        if (!WordPressDependencyManager.isPhpReady(context)) {
            showDownloadDialog = true
            val success = downloadRuntime()
            showDownloadDialog = false
            if (!success) {
                if (!downloadCancelled) errorMessage = Strings.wpDownloadFailed
                downloadCancelled = false
                isCreating = false
                return@processProject
            }
        }

        creationPhase = Strings.copyingProjectFiles
        val newProjectId = java.util.UUID.randomUUID().toString()
        val importedDir = runtime.createProject(newProjectId, projectDir)
        projectId = newProjectId
        localProjectDir = importedDir.absolutePath
        creationPhase = Strings.phpProjectReady
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { treeUri ->
            scope.launch {
                isCreating = true
                creationPhase = Strings.copyingProjectFiles
                errorMessage = null

                try {
                    withContext(Dispatchers.IO) {

                        val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
                        if (treeDoc == null || !treeDoc.exists()) {
                            errorMessage = Strings.dirNotExists
                            isCreating = false
                            return@withContext
                        }

                        val tempDir = File(context.cacheDir, "php_saf_import_${System.currentTimeMillis()}")
                        tempDir.mkdirs()
                        copyDocumentTreeToLocal(context, treeDoc, tempDir)

                        if (tempDir.listFiles().isNullOrEmpty()) {
                            errorMessage = Strings.dirNotExists
                            tempDir.deleteRecursively()
                            isCreating = false
                            return@withContext
                        }

                        creationPhase = Strings.phpFrameworkDetected
                        processProjectDir(tempDir)

                        tempDir.deleteRecursively()
                    }
                } catch (e: Exception) {
                    errorMessage = e.message ?: Strings.projectImportFailed
                    errorThrowable = e
                } finally {
                    isCreating = false
                }
            }
        }
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { zipUri ->
            scope.launch {
                isCreating = true
                creationPhase = Strings.phpExtractingZip
                errorMessage = null

                try {
                    withContext(Dispatchers.IO) {

                        val extractDir = File(context.cacheDir, "php_zip_extract_${System.currentTimeMillis()}")
                        extractDir.mkdirs()

                        context.contentResolver.openInputStream(zipUri)?.use { inputStream ->
                            ZipInputStream(inputStream).use { zis ->
                                com.webtoapp.util.SafeZip.extractAll(
                                    zis,
                                    extractDir,
                                    maxEntries = MAX_ZIP_ENTRY_COUNT,
                                    maxTotalBytes = MAX_ZIP_TOTAL_BYTES,
                                    filter = { name ->
                                        !name.startsWith("__MACOSX/") &&
                                            !name.substringAfterLast("/").startsWith("._")
                                    }
                                )
                            }
                        } ?: run {
                            errorMessage = Strings.phpZipExtractFailed
                            isCreating = false
                            return@withContext
                        }

                        val children = extractDir.listFiles()
                        val projectDir = if (children != null && children.size == 1 && children[0].isDirectory) {
                            children[0]
                        } else {
                            extractDir
                        }

                        val hasPhpFiles = projectDir.walk().maxDepth(3).any { it.extension == "php" }
                        if (!hasPhpFiles) {
                            errorMessage = Strings.phpZipNoPhpFiles
                            extractDir.deleteRecursively()
                            isCreating = false
                            return@withContext
                        }

                        creationPhase = Strings.phpFrameworkDetected
                        processProjectDir(projectDir)

                        extractDir.deleteRecursively()
                    }
                } catch (e: com.webtoapp.util.SafeZip.ZipBombException) {
                    errorMessage = when (e.kind) {
                        com.webtoapp.util.SafeZip.ZipBombException.Kind.ENTRY_COUNT ->
                            Strings.zipTooManyEntries.format(MAX_ZIP_ENTRY_COUNT)
                        com.webtoapp.util.SafeZip.ZipBombException.Kind.TOTAL_SIZE ->
                            Strings.zipSizeExceeded.format((MAX_ZIP_TOTAL_BYTES / 1024 / 1024).toInt())
                    }
                    errorThrowable = e
                } catch (e: Exception) {
                    errorMessage = e.message ?: Strings.phpZipExtractFailed
                    errorThrowable = e
                } finally {
                    isCreating = false
                }
            }
        }
    }

    val canCreate = projectId != null && !isCreating

    val accentColor = MaterialTheme.colorScheme.primary

    WtaCreateFlowScaffold(
        title = Strings.createPhpApp,
        onBack = onBack,
        actions = {
            CreateAction(
                label = if (isEdit) Strings.btnSave else Strings.btnCreate,
                small = true,
                onClick = {
                    projectId?.let { pid ->
                        onCreated(
                            appName.ifBlank { Strings.createPhpApp },
                            PhpAppConfig(
                                projectId = pid,
                                projectName = appName.ifBlank { Strings.createPhpApp },
                                framework = detectedFramework ?: "raw",
                                documentRoot = documentRoot,
                                entryFile = entryFile,
                                phpPort = phpPort,
                                portConflictMode = portConflictMode,
                                envVars = envVars,
                                hasComposerJson = localProjectDir?.let { File(it, "composer.json").exists() } ?: false,
                                phpExtensions = phpExtensions,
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
                    PhpHeroSection(
                        modifier = Modifier.projectCardBounds(existingApp),
                        detectedFramework = detectedFramework,
                        accentColor = accentColor,
                        frameworkVersion = frameworkVersion
                    )
                    if (selectedProjectDir != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = accentColor.copy(alpha = 0.08f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = accentColor, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(Strings.phpProjectReady, style = MaterialTheme.typography.bodyMedium, color = accentColor)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(selectedProjectDir!!.substringAfterLast("/"), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                if (detectedFramework != null && detectedFramework != "raw") {
                                    Text("${Strings.phpFrameworkDetected}: $detectedFramework", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${Strings.phpDocumentRoot}: ${documentRoot.ifBlank { "/" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${Strings.phpEntryFile}: $entryFile", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (frameworkVersion != null) {
                                    Text("${Strings.phpVersion}: $frameworkVersion", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    ProjectSourceActions(
                        label = Strings.selectProjectFolder,
                        busy = isCreating,
                        onFolder = { folderPickerLauncher.launch(null) },
                        hint = Strings.phpSupportedFrameworks,
                        onZip = { zipPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
                    )
                }
            }
            ProjectImportFeedback(isCreating, creationPhase, errorMessage, errorThrowable, "PHP app create") {
                errorMessage = null
                errorThrowable = null
            }
            if (selectedProjectDir == null && !isCreating) {
                TypedSampleProjectsCard(
                    title = Strings.sampleProjects,
                    subtitle = Strings.samplePhpSubtitle.ifDescriptionsShown(),
                    samples = remember { PhpSampleManager.getSampleProjects() },
                    onSelectSample = { sample ->
                        isCreating = true
                        creationPhase = Strings.importing
                        errorMessage = null
                        errorThrowable = null
                        scope.launch {
                            val result = PhpSampleManager.extractSampleProject(context, sample.id)
                            result.onFailure {
                                errorMessage = it.message ?: Strings.projectImportFailed
                                errorThrowable = it
                                isCreating = false
                            }
                            result.onSuccess { path ->
                                selectedProjectDir = path
                                localProjectDir = null
                                creationPhase = Strings.phpFrameworkDetected
                                try {
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        val projectDir = java.io.File(path)
                                        val runtime = PhpAppRuntime(context)
                                        val framework = runtime.detectFramework(projectDir)
                                        detectedFramework = framework
                                        val detectedDocRoot = runtime.detectDocumentRoot(projectDir, framework)
                                        if (detectedDocRoot.isNotEmpty()) documentRoot = detectedDocRoot
                                        entryFile = runtime.detectEntryFile(projectDir, detectedDocRoot)
                                        appName = sample.name
                                        creationPhase = Strings.copyingProjectFiles
                                        val newProjectId = java.util.UUID.randomUUID().toString()
                                        val importedDir = runtime.createProject(newProjectId, projectDir)
                                        projectId = newProjectId
                                        localProjectDir = importedDir.absolutePath
                                        creationPhase = Strings.phpProjectReady
                                    }
                                } catch (e: Exception) {
                                    errorMessage = e.message ?: Strings.projectImportFailed
                                    errorThrowable = e
                                } finally {
                                    isCreating = false
                                }
                            }
                        }
                    }
                )
            }
            if (!isEdit) {
                RuntimeIconPickerCard(
                    iconDiscovery = iconDiscovery,
                    appName = appName,
                    onNameChange = { appName = it },
                    iconBackgroundColor = existingApp?.apkExportConfig?.iconBackgroundColor,
                    appIcon = appIcon,
                    onIconSelected = { appIcon = it }
                )
            }
            if (projectId != null) {
                WtaCreateFlowSection(title = Strings.appConfig) {

                    if (composerDeps.isNotEmpty() || composerDevDeps.isNotEmpty()) {
                        ProjectDependencies(
                            Strings.phpComposerDeps,
                            DependencyGroup(Strings.phpRequireDeps, composerDeps.toList()),
                            DependencyGroup(Strings.phpRequireDevDeps, composerDevDeps.toList())
                        )
                    }

                    if (localProjectDir != null && File(localProjectDir!!, "composer.json").exists()) {
                        InstallProjectDepsCard(
                            kind = DepsKind.PHP,
                            projectDir = localProjectDir,
                            onOpenBuildEnvScreen = onOpenLinuxEnv,
                        )
                    }

                    PhpDocRootCard(
                        detectedWebDirs = detectedWebDirs,
                        currentDocRoot = documentRoot,
                        useCustom = useCustomDocRoot,
                        onSelectDir = { dir ->
                            documentRoot = dir
                            useCustomDocRoot = false
                        },
                        onToggleCustom = { useCustomDocRoot = it },
                        onCustomPathChange = { documentRoot = it },
                        entryFile = entryFile,
                        onEntryFileChange = { entryFile = it }
                    )

                    PhpExtensionsCard(
                        extensions = phpExtensions,
                        onToggle = { ext, enabled ->
                            phpExtensions = phpExtensions.toMutableMap().apply { put(ext, enabled) }
                        },
                        customExtensions = customPhpExtensions,
                        onCustomExtensionsChange = { customPhpExtensions = it }
                    )

                    if (detectedDbFiles.isNotEmpty()) {
                        PhpDatabaseCard(
                            detectedDbFiles = detectedDbFiles,
                            sqlitePath = sqlitePath,
                            onPathChange = { sqlitePath = it }
                        )
                    }

                    RuntimeEnvVarsCard(envVars) { envVars = it }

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
                            Text(Strings.wpDownloading)
                            Spacer(modifier = Modifier.height(12.dp))
                            TaskProgressBar(state.progress)
                        }
                        is WordPressDependencyManager.DownloadState.Extracting -> {
                            Text("${Strings.wpExtracting} ${state.fileName}...")
                            Spacer(modifier = Modifier.height(12.dp))
                            TaskProgressBar(null)
                        }
                        is WordPressDependencyManager.DownloadState.Complete -> {
                            Text(Strings.wpDepsReady)
                        }
                        is WordPressDependencyManager.DownloadState.Error -> {
                            Text(state.message, color = MaterialTheme.colorScheme.error)
                        }
                        else -> {
                            Text(Strings.wpDownloading)
                            Spacer(modifier = Modifier.height(12.dp))
                            TaskProgressBar(null)
                        }
                    }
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

@Composable
private fun PhpHeroSection(
    modifier: Modifier,
    detectedFramework: String?,
    accentColor: Color,
    frameworkVersion: String?
) {
    val title = if (detectedFramework != null && detectedFramework != "raw")
        "$detectedFramework ${Strings.phpHeroTitle}"
    else Strings.phpHeroTitle

    val tags = buildList {
        frameworkVersion?.let { add("PHP $it" to accentColor) }
    }

    RuntimeHeroSection(
        modifier = modifier,
        icon = Icons.Outlined.Code,
        title = title,
        subtitle = Strings.phpHeroDesc.ifDescriptionsShown(),
        brandColor = accentColor,
        tags = tags
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun PhpDocRootCard(
    detectedWebDirs: List<String>,
    currentDocRoot: String,
    useCustom: Boolean,
    onSelectDir: (String) -> Unit,
    onToggleCustom: (Boolean) -> Unit,
    onCustomPathChange: (String) -> Unit,
    entryFile: String,
    onEntryFileChange: (String) -> Unit
) {
    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.FolderOpen,
                title = Strings.phpDocRootSelect
            )
            if (LocalShowDescriptions.current) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(Strings.phpDocRootHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (detectedWebDirs.isNotEmpty()) {
                Text(Strings.phpDetectedDirs, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(WtaSpacing.Small))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) {
                    WtaChip(
                        selected = currentDocRoot.isBlank() && !useCustom,
                        onClick = { onSelectDir("") },
                        label = "/ (${Strings.phpProjectRoot})"
                    )
                    detectedWebDirs.forEach { dir ->
                        WtaChip(
                            selected = currentDocRoot == dir && !useCustom,
                            onClick = { onSelectDir(dir) },
                            label = "$dir/"
                        )
                    }
                    WtaChip(
                        selected = useCustom,
                        onClick = { onToggleCustom(true) },
                        label = Strings.phpCustomPath,
                        leadingIcon = Icons.Default.Edit,
                        showSelectedCheck = false
                    )
                }
            }

            AnimatedVisibility(
                visible = useCustom || detectedWebDirs.isEmpty(),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    WtaTextField(
                        value = currentDocRoot,
                        onValueChange = onCustomPathChange,
                        label = { Text(Strings.phpDocumentRoot) },
                        placeholder = { Text(Strings.phpDocRootExample) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            WtaTextField(
                value = entryFile,
                onValueChange = onEntryFileChange,
                label = { Text(Strings.phpEntryFile) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

@Composable
private fun PhpDatabaseCard(
    detectedDbFiles: List<String>,
    sqlitePath: String,
    onPathChange: (String) -> Unit
) {
    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            RuntimeSectionHeader(
                icon = Icons.Outlined.Storage,
                title = Strings.phpDatabaseConfig,
                brandColor = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("${Strings.phpDbDetected} (${detectedDbFiles.size})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        detectedDbFiles.take(3).forEach { path ->
                            Text(path, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            WtaTextField(
                value = sqlitePath,
                onValueChange = onPathChange,
                label = { Text(Strings.phpSqlitePath) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
    }
}

private fun copyDocumentTreeToLocal(context: Context, docDir: DocumentFile, destDir: File) {
    docDir.listFiles().forEach { child ->
        val name = child.name ?: return@forEach

        if (name == "__MACOSX" || name.startsWith("._")) return@forEach

        if (child.isDirectory) {
            val subDir = File(destDir, name)
            subDir.mkdirs()
            copyDocumentTreeToLocal(context, child, subDir)
        } else if (child.isFile) {
            val destFile = File(destDir, name)
            try {
                context.contentResolver.openInputStream(child.uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            } catch (e: Exception) { android.util.Log.w("CreatePhpApp", "Failed to copy file: $name", e) }
        }
    }
}

private fun resolvePhpProjectRoot(dir: File): File {

    if (dir.listFiles()?.any { it.isFile && it.extension == "php" } == true) return dir

    val phpSubDir = dir.listFiles()
        ?.filter { it.isDirectory && it.name != "__MACOSX" && !it.name.startsWith("._") }
        ?.firstOrNull { sub -> sub.listFiles()?.any { it.isFile && it.extension == "php" } == true }

    return phpSubDir ?: dir
}
