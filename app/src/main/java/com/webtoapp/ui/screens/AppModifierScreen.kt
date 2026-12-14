package com.webtoapp.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.webtoapp.core.appmodifier.AppListProvider
import com.webtoapp.core.appmodifier.InstalledAppInfo
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Collator
import java.text.DateFormat
import java.util.Date

private enum class AppSortMode { NAME, SIZE, RECENT }

private class AppLibraryModel(context: Context) : ViewModel() {
    private val provider = AppListProvider(context)
    private val packages = context.packageManager
    private val icons = LruCache<Pair<String, Long>, ImageBitmap>(64)
    var apps by mutableStateOf<List<InstalledAppInfo>?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    fun refresh() {
        if (refreshing) return
        refreshing = true
        failed = false
        viewModelScope.launch {
            try {
                apps = provider.library()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                com.webtoapp.core.logging.AppLogger.e("AppLibrary", "Cannot query packages", failure)
                failed = true
            } finally {
                refreshing = false
            }
        }
    }

    suspend fun icon(app: InstalledAppInfo): ImageBitmap? {
        val key = app.packageName to app.updatedTime
        icons.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                packages.getApplicationIcon(app.packageName).toBitmap(144, 144).asImageBitmap()
                    .also { icons.put(key, it) }
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (failure: RuntimeException) {
                com.webtoapp.core.logging.AppLogger.w("AppLibrary", "Cannot draw icon for ${app.packageName}", failure)
                null
            }
        }
    }
}

@Composable
fun AppModifierScreen(onBack: () -> Unit, onSelectApp: (String) -> Unit) {
    val context = LocalContext.current.applicationContext
    val model = viewModel { AppLibraryModel(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var onlyLaunchers by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(AppSortMode.NAME) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var help by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val apps = model.apps
    val matching = remember(apps, query, onlyLaunchers, sort, Strings.lang) {
        val term = query.trim()
        val order = Collator.getInstance(Strings.lang.locale)
        val names = compareBy<InstalledAppInfo, String>(order) { it.appName }.thenBy { it.packageName }
        val comparator = when (sort) {
            AppSortMode.NAME -> names
            AppSortMode.SIZE -> compareByDescending<InstalledAppInfo> { it.apkSize }.then(names)
            AppSortMode.RECENT -> compareByDescending<InstalledAppInfo> { it.updatedTime }.then(names)
        }
        apps.orEmpty().filter {
            (!onlyLaunchers || it.hasLauncher) &&
                (it.appName.contains(term, true) || it.packageName.contains(term, true))
        }.sortedWith(comparator)
    }
    val groups = remember(matching) {
        val (system, user) = matching.partition { it.isSystemApp }
        listOf(user, system, matching)
    }
    val visible = groups[tab]
    val date = remember(Strings.lang) { DateFormat.getDateInstance(DateFormat.MEDIUM, Strings.lang.locale) }
    val motion = MaterialTheme.motionScheme
    val fade = motion.fastEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<androidx.compose.ui.unit.IntOffset>()
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
    WtaScreen(title = Strings.appIconModifier, onBack = onBack, actions = {
        WtaIconButton({ help = true }, Icons.Outlined.Info, Strings.appModifierOutputMode)
        WtaIconButton(model::refresh, Icons.Outlined.Refresh, Strings.refresh, enabled = !model.refreshing)
    }) {
        if (apps == null && !model.failed) {
            WtaLoadingState(message = Strings.appModifierLoading)
            return@WtaScreen
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.CardGap)
        ) {
            item("filters") {
                WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal).padding(top = WtaSpacing.Medium),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
                        WtaTextField(
                            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                            placeholder = Strings.modifierSearch, leadingIcon = Icons.Outlined.Search, singleLine = true,
                            trailingIcon = if (query.isEmpty()) null else {
                                { WtaIconButton({ query = "" }, Icons.Outlined.Clear, Strings.clear) }
                            }
                        )
                        WtaTabRow(
                            listOf(WtaTab(Strings.appModifierBadgeUser, groups[0].size),
                                WtaTab(Strings.appModifierBadgeSystem, groups[1].size), WtaTab(Strings.all, groups[2].size)),
                            tab, { tab = it; focus.clearFocus() }
                        )
                    }
                    WtaToggleRow(Strings.modifierLaunchers, onlyLaunchers, { onlyLaunchers = it })
                    if (model.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            if (model.failed) item("failure") {
                WtaCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                    WtaSettingRow(Strings.appModifierLoadFailed, icon = Icons.Outlined.Warning) {
                        TextButton(model::refresh) { Text(Strings.retry) }
                    }
                }
            }
            if (visible.isNotEmpty()) {
                item("sort") {
                    Row(Modifier.fillMaxWidth().padding(start = WtaSpacing.Small), verticalAlignment = Alignment.CenterVertically) {
                        Text(Strings.appModifierResultCount(visible.size), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        var expanded by remember { mutableStateOf(false) }
                        val labels = listOf(Strings.appModifierSortName, Strings.appModifierSortSize, Strings.appModifierSortRecent)
                        Box {
                            TextButton({ expanded = true }) {
                                Icon(Icons.AutoMirrored.Outlined.Sort, null, Modifier.size(WtaSize.IconSmall))
                                Spacer(Modifier.width(WtaSpacing.Small))
                                Text(labels[sort.ordinal])
                                Icon(Icons.Outlined.ArrowDropDown, null)
                            }
                            WtaDropdownMenu(expanded, { expanded = false }) {
                                AppSortMode.entries.forEach { item ->
                                    WtaDropdownMenuItem(labels[item.ordinal], { sort = item; expanded = false },
                                        leadingIcon = if (sort == item) Icons.Outlined.Check else null)
                                }
                            }
                        }
                    }
                }
                items(visible, key = { it.packageName }) { app ->
                    WtaCard({ focus.clearFocus(); onSelectApp(app.packageName) },
                        modifier = Modifier.fillMaxWidth().animateItem(fade, placement, fade),
                        contentPadding = PaddingValues(start = WtaSpacing.RowHorizontal, end = WtaSpacing.Tiny,
                            top = WtaSpacing.Medium, bottom = WtaSpacing.Medium)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LibraryIcon(app, model)
                            Spacer(Modifier.width(WtaSpacing.IconTextGap))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    Text(app.appName, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!app.hasLauncher) WtaBadge(Strings.modifierNoLauncher, compact = true)
                                    else if (app.hasSplitApks) WtaBadge(Strings.modifierSplit, compact = true)
                                }
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val meta = if (sort == AppSortMode.RECENT) date.format(Date(app.updatedTime))
                                    else app.versionName.ifBlank { app.versionCode.toString() }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(meta, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("  ·  ${app.formattedSize}", style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            WtaIconButton({ focus.clearFocus(); detail = app.packageName }, Icons.Outlined.Info, Strings.labelAppInfo)
                        }
                    }
                }
            } else if (!model.failed) item("empty") {
                WtaFullEmptyState(
                    title = if (query.isBlank()) Strings.msgNoApps else Strings.appNotFound,
                    message = Strings.appModifierEmptyMessage.takeIf { LocalShowDescriptions.current },
                    icon = Icons.Outlined.SearchOff, fillMaxSize = false,
                    action = {
                        if (matching.isNotEmpty()) {
                            WtaButton({ tab = 2 }, Strings.all, variant = WtaButtonVariant.Tonal)
                        } else if (query.isNotEmpty() || onlyLaunchers) {
                            WtaButton({ query = ""; onlyLaunchers = false; tab = 2 }, Strings.btnReset, variant = WtaButtonVariant.Tonal)
                        } else WtaButton(model::refresh, Strings.retry, variant = WtaButtonVariant.Tonal)
                    }
                )
            }
        }
    }
    if (help) WtaAlertDialog(
        onDismissRequest = { help = false }, title = Strings.appModifierOutputMode,
        content = {
            Text(Strings.modifierShortcut, style = MaterialTheme.typography.titleSmall)
            Text(Strings.modifierShortcutHint)
            Spacer(Modifier.height(WtaSpacing.Large))
            Text(Strings.cloneInstall, style = MaterialTheme.typography.titleSmall)
            Text(Strings.modifierCopyHint)
        },
        confirmButton = { TextButton({ help = false }) { Text(Strings.close) } }
    )
    apps?.firstOrNull { it.packageName == detail }?.let { app ->
        ModifierAppDetails(app, { LibraryIcon(app, model) }, { detail = null }) {
            detail = null
            onSelectApp(app.packageName)
        }
    }
}

@Composable
private fun LibraryIcon(app: InstalledAppInfo, model: AppLibraryModel) {
    val bitmap by produceState<ImageBitmap?>(null, app.packageName, app.updatedTime) { value = model.icon(app) }
    ModifierBitmap(bitmap)
}

@Composable
internal fun ModifierBitmap(bitmap: ImageBitmap?, size: Dp = 48.dp) {
    val modifier = Modifier.size(size).clip(MaterialTheme.shapes.medium)
    if (bitmap == null) WtaIconPlate(modifier) { Icon(Icons.Outlined.Android, null) }
    else Image(bitmap, null, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModifierAppDetails(
    app: InstalledAppInfo, icon: @Composable () -> Unit, dismiss: () -> Unit, edit: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val date = remember(Strings.lang) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Strings.lang.locale) }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = WtaSpacing.Large)
            .padding(bottom = WtaSpacing.Large), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)) {
            WtaSettingRow(app.appName, subtitle = app.packageName, iconContent = icon, showIconPlate = false,
                contentPadding = PaddingValues(0.dp)) {
                var copied by remember { mutableStateOf(false) }
                WtaIconButton({
                    context.copyToClipboard(Strings.agentApkPackage, app.packageName)
                    copied = true
                }, if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy, if (copied) Strings.copied else Strings.copy)
            }
            HorizontalDivider()
            fun timestamp(time: Long) = if (time > 0) date.format(Date(time)) else "—"
            val values = listOf(
                Strings.versionLabel to listOf(app.versionName, app.versionCode.toString()).filter { it.isNotBlank() }.joinToString(" · "),
                (if (app.hasSplitApks) Strings.modifierSplit else Strings.modifierSingle) to app.formattedSize,
                Strings.modifierInstalledAt to timestamp(app.installedTime),
                Strings.modifierUpdatedAt to timestamp(app.updatedTime)
            )
            for ((label, value) in values) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, Modifier.widthIn(max = 190.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
            if (!app.hasLauncher) Text(Strings.modifierNoLauncher, color = WtaColors.semantic.warning)
            if (app.hasSplitApks) Text(Strings.appModifierSplitApkUnsupported, style = MaterialTheme.typography.bodySmall)
            if (edit != null) WtaButton(edit, Strings.modifyApp, Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Edit)
        }
    }
}
