package com.webtoapp.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.stats.HealthStatus
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.ProjectFeature
import com.webtoapp.data.model.AppType
import com.webtoapp.ui.animation.projectCardBounds
import com.webtoapp.ui.animation.projectIconBounds
import com.webtoapp.ui.animation.projectLayoutIcon
import com.webtoapp.ui.components.AppIconImage
import com.webtoapp.ui.design.*
import com.webtoapp.ui.icons.WtaAppTypeIcon
import com.webtoapp.ui.icons.WtaOfflinePackTypeIcon
import com.webtoapp.util.toast

internal fun isExternalBrowserUrl(url: String): Boolean {
    val trimmed = url.trim()
    return trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
}

internal class HomeAppActions(
    val onPreview: () -> Unit,
    val onEdit: () -> Unit,
    val onEditCore: () -> Unit,
    val onDuplicate: () -> Unit,
    val onRename: () -> Unit,
    val onDelete: () -> Unit,
    val onCreateShortcut: () -> Unit,
    val onExport: () -> Unit,
    val onBuildApk: () -> Unit,
    val onShareApk: () -> Unit,
    val onMoveToCategory: () -> Unit,
    val onClearCache: () -> Unit,
    val onOpenInBrowser: () -> Unit
)

private val WebAppSummary.webLink: String?
    get() = url.trim().takeIf {
        (appType == AppType.WEB || appType == AppType.MULTI_WEB) && isExternalBrowserUrl(it)
    }

private val HealthStatus.label: String
    get() = when (this) {
        HealthStatus.ONLINE -> Strings.healthOnline
        HealthStatus.SLOW -> Strings.healthSlow
        HealthStatus.PARTIAL -> Strings.healthPartial
        HealthStatus.OFFLINE -> Strings.healthOffline
        HealthStatus.UNKNOWN -> ""
    }

@Composable
internal fun HomeTypeIcon(type: AppType?, modifier: Modifier, glyph: Modifier) {
    val colors = MaterialTheme.colorScheme
    val palette = WtaColors.semantic
    val accent = when (type) {
        AppType.WEB, AppType.MULTI_WEB, AppType.FRONTEND, AppType.WORDPRESS -> palette.info
        AppType.IMAGE, AppType.VIDEO, AppType.GALLERY -> colors.tertiary
        AppType.NODEJS_APP, AppType.GO_APP, AppType.PHP_APP, null -> palette.success
        AppType.PYTHON_APP, AppType.HTML -> palette.warning
    }
    val foreground = lerp(colors.onSurface, accent, 0.82f)
    val background = lerp(colors.surface, accent, WtaAlpha.MutedContainer)
    WtaIconPlate(containerColor = background, modifier = modifier) {
        if (type == null) WtaOfflinePackTypeIcon(glyph, foreground)
        else WtaAppTypeIcon(type, glyph, foreground)
    }
}

@Composable
internal fun ProjectIcon(app: WebAppSummary, health: HealthStatus?, iconModifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.projectLayoutIcon(app.id, app.iconPath)) {
        val icon = iconModifier.size(WtaSize.IconPlateLarge)
        if (app.iconPath != null) {
            AppIconImage(model = app.iconPath, contentDescription = null, modifier = icon)
        } else {
            HomeTypeIcon(app.appType, icon, Modifier.size(WtaSize.IconLarge))
        }
        if (health != null && health != HealthStatus.UNKNOWN) {
            val semantic = WtaColors.semantic
            val dot = when (health) {
                HealthStatus.ONLINE -> semantic.success
                HealthStatus.SLOW, HealthStatus.PARTIAL -> semantic.warning
                HealthStatus.OFFLINE -> semantic.error
                HealthStatus.UNKNOWN -> semantic.neutral
            }
            val label = health.label
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(14.dp)
                    .background(colors.surface, CircleShape)
                    .padding(2.dp)
                    .background(dot, CircleShape)
                    .semantics { contentDescription = label }
            )
        }
    }
}

@Composable
private fun ProjectDetails(
    app: WebAppSummary,
    category: String?,
    showFeatures: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
        Text(
            text = app.name,
            style = MaterialTheme.typography.titleMediumEmphasized,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (app.url.isNotBlank()) {
            Text(
                text = app.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            Text(
                app.appType.homeTypePresentation().second,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (category != null) {
                Text(
                    "·  $category",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (ProjectFeature.entries.any { it.enabled(app) }) FlowRow(
            modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
        ) {
            for (feature in ProjectFeature.entries) {
                if (!feature.enabled(app)) continue
                val (icon, label) = feature.presentation()
                FeatureChip(icon, label)
                if (!showFeatures) break
            }
        }
    }
}

@Composable
internal fun AppCard(
    app: WebAppSummary,
    onClick: () -> Unit,
    onMore: () -> Unit,
    onEdit: () -> Unit,
    healthStatus: HealthStatus?,
    checked: Boolean?,
    category: String?,
    showFeatures: Boolean,
    previewImageLoader: ImageLoader,
    screenshotPath: String?,
    screenshotVersion: Int,
    isScreenshotLoading: Boolean,
    screenshotFailed: Boolean,
    onCaptureScreenshot: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    WtaCard(
        onClick = onClick,
        modifier = modifier
            .projectCardBounds(app.id, app.iconPath)
            .fillMaxWidth()
            .semantics { if (checked != null) selected = checked },
        border = if (checked == true) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        pressScale = 0.97f,
        contentPadding = PaddingValues(
            start = WtaSpacing.RowHorizontal,
            end = WtaSpacing.Tiny,
            top = WtaSpacing.Small,
            bottom = WtaSpacing.Small
        )
    ) {
        Row(Modifier.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            ProjectIcon(app, healthStatus, Modifier.projectIconBounds(app.id, app.iconPath))
            Spacer(Modifier.width(WtaSpacing.IconTextGap))
            ProjectDetails(app, category, showFeatures, Modifier.weight(1f))
            val hasThumbnail = screenshotPath != null || onCaptureScreenshot != null || isScreenshotLoading
            if (checked == null && hasThumbnail) {
                Spacer(Modifier.width(WtaSpacing.Small))
                HomeThumbnail(
                    app = app,
                    imageLoader = previewImageLoader,
                    path = screenshotPath,
                    version = screenshotVersion,
                    loading = isScreenshotLoading,
                    failed = screenshotFailed,
                    onRefresh = onCaptureScreenshot,
                    onLaunch = onClick
                )
            }
            if (checked == null && (!hasThumbnail || LocalConfiguration.current.screenWidthDp >= 400)) {
                WtaIconButton(
                    onClick = onEdit,
                    icon = Icons.Outlined.Edit,
                    contentDescription = "${Strings.btnEdit} · ${app.name}",
                    colors = IconButtonDefaults.iconButtonColors(contentColor = colors.onSurfaceVariant)
                )
            }
            ProjectMenuButton(app.name, checked, onMore)
        }
    }
}

@Composable
internal fun AppGridTile(
    app: WebAppSummary,
    onClick: () -> Unit,
    onMore: () -> Unit,
    healthStatus: HealthStatus?,
    checked: Boolean?,
    category: String?,
    showFeatures: Boolean,
    modifier: Modifier = Modifier
) {
    WtaCard(
        onClick = onClick,
        modifier = modifier
            .projectCardBounds(app.id, app.iconPath)
            .fillMaxWidth()
            .semantics { if (checked != null) selected = checked },
        border = if (checked == true) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        pressScale = 0.97f,
        contentPadding = PaddingValues(WtaSpacing.Medium)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ProjectIcon(app, healthStatus, Modifier.projectIconBounds(app.id, app.iconPath))
            ProjectMenuButton(app.name, checked, onMore)
        }
        Spacer(Modifier.height(WtaSpacing.Small))
        ProjectDetails(app, category, showFeatures)
    }
}

@Composable
private fun ProjectMenuButton(name: String, checked: Boolean?, onMore: () -> Unit) {
    Crossfade(
        targetState = checked,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "projectSelection"
    ) { selection ->
        if (selection == null) {
            WtaIconButton(
                onClick = onMore,
                enabled = checked == null,
                icon = Icons.Default.MoreVert,
                contentDescription = "${Strings.more} · $name"
            )
        } else {
            Box(Modifier.size(WtaSize.TouchTarget), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (selection) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (selection) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun ProjectIdentity(
    app: WebAppSummary,
    health: HealthStatus? = null,
    compact: Boolean = false,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = WtaSpacing.Small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.IconTextGap)
    ) {
        ProjectIcon(app, null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
            Text(
                text = app.name,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            if (app.url.isNotBlank()) {
                Text(
                    text = app.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!compact) ProjectDates(app)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                AppTypeChip(app.appType)
                if (health != null && health != HealthStatus.UNKNOWN) WtaBadge(text = health.label)
            }
        }
        trailing()
    }
}

@Composable
internal fun HomeProjectConfirmation(
    app: WebAppSummary,
    title: String,
    message: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    WtaAlertDialog(
        title = title,
        onDismissRequest = onDismiss,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ProjectIdentity(app, compact = true)
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            WtaButton(
                text = confirm,
                variant = WtaButtonVariant.Destructive,
                onClick = {
                    onConfirm()
                    onDismiss()
                }
            )
        },
        dismissButton = {
            WtaButton(text = Strings.btnCancel, variant = WtaButtonVariant.Text, onClick = onDismiss)
        }
    )
}

@Composable
internal fun HomeProjectSheet(
    app: WebAppSummary,
    health: HealthStatus?,
    actions: HomeAppActions,
    details: List<Pair<String, String>>,
    onDismiss: () -> Unit
) {
    val link = app.webLink
    val web = app.appType == AppType.WEB
    HomeActionSheet(
        title = app.name,
        onDismiss = onDismiss,
        header = {
            ProjectIdentity(app, health) {
                if (link != null) {
                    val context = LocalContext.current
                    WtaIconButton(
                        onClick = {
                            val clipboard = context.getSystemService(ClipboardManager::class.java)
                            clipboard.setPrimaryClip(ClipData.newPlainText(app.name, link))
                            if (android.os.Build.VERSION.SDK_INT < 33) context.toast(Strings.msgCopied)
                        },
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = Strings.longPressMenuCopyLinkAddress
                    )
                }
            }
        }
    ) { columns, runAction ->
        val first = if (web) {
            HomeTool(Strings.btnEdit, Icons.Outlined.Edit, actions.onEdit)
        } else {
            HomeTool(Strings.btnPreview, Icons.Outlined.PlayArrow, actions.onPreview)
        }
        val build = HomeTool(Strings.buildDialogTitle, Icons.Outlined.Build, actions.onBuildApk)
        listOf(first, build).chunked(columns).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                row.forEach { tool ->
                    WtaButton(
                        onClick = { runAction(tool.onClick) },
                        text = tool.label,
                        leadingIcon = tool.icon,
                        variant = if (tool == build) WtaButtonVariant.Primary else WtaButtonVariant.Outlined,
                        contentPadding = PaddingValues(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Medium),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
        if (details.isNotEmpty()) {
            WtaCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.Small)
            ) {
                details.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Tiny),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, Modifier.weight(1.4f), style = MaterialTheme.typography.titleSmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
            }
        }
        HomeToolGroup(
            columns = columns,
            runAction = runAction,
            tools = buildList {
                if (!web) {
                    add(HomeTool(Strings.editCoreConfig, Icons.Outlined.Tune, actions.onEditCore))
                    add(HomeTool(Strings.editCommonConfig, Icons.Outlined.Settings, actions.onEdit))
                }
                add(HomeTool(Strings.duplicateProject, Icons.Outlined.FileCopy, actions.onDuplicate))
                add(HomeTool(Strings.renameProject, Icons.Outlined.DriveFileRenameOutline, actions.onRename))
                add(HomeTool(Strings.shareApk, Icons.Outlined.Share, actions.onShareApk))
                add(HomeTool(Strings.exportAppSource, Icons.Outlined.Code, actions.onExport))
                add(HomeTool(Strings.btnShortcut, Icons.Outlined.AppShortcut, actions.onCreateShortcut))
                add(HomeTool(Strings.moveToCategory, Icons.Outlined.Folder, actions.onMoveToCategory))
                if (web) add(HomeTool(Strings.btnPreview, Icons.Outlined.PlayArrow, actions.onPreview))
                if (link != null) add(HomeTool(Strings.openInBrowser, Icons.Outlined.OpenInBrowser, actions.onOpenInBrowser))
            }
        )
        HomeToolGroup(
            columns = columns,
            runAction = runAction,
            tools = listOf(
                HomeTool(Strings.clearAppCacheMenu, Icons.Outlined.CleaningServices, actions.onClearCache),
                HomeTool(Strings.btnDelete, Icons.Outlined.Delete, actions.onDelete, destructive = true)
            )
        )
    }
}

@Composable
private fun FeatureChip(
    icon: ImageVector,
    label: String
) {
    WtaBadge(
        text = label,
        icon = icon,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    )
}

internal fun AppType.homeTypePresentation(): Pair<ImageVector, String> =
    when (this) {
        AppType.WEB -> Pair(
            Icons.Outlined.Public,
            Strings.appTypeWeb
        )
        AppType.IMAGE -> Pair(
            Icons.Outlined.Image,
            Strings.appTypeImage
        )
        AppType.VIDEO -> Pair(
            Icons.Outlined.VideoLibrary,
            Strings.appTypeVideo
        )
        AppType.HTML -> Pair(
            Icons.Outlined.Html,
            Strings.appTypeHtml
        )
        AppType.GALLERY -> Pair(
            Icons.Outlined.PhotoLibrary,
            Strings.appTypeGallery
        )
        AppType.FRONTEND -> Pair(
            Icons.Outlined.Rocket,
            Strings.appTypeFrontend
        )
        AppType.WORDPRESS -> Pair(
            Icons.Outlined.Newspaper,
            Strings.appTypeWordPress
        )
        AppType.NODEJS_APP -> Pair(
            Icons.Outlined.Terminal,
            Strings.appTypeNodeJs
        )
        AppType.PHP_APP -> Pair(
            Icons.Outlined.DataObject,
            Strings.appTypePhp
        )
        AppType.PYTHON_APP -> Pair(
            Icons.Outlined.Psychology,
            Strings.appTypePython
        )
        AppType.GO_APP -> Pair(
            Icons.Outlined.Speed,
            Strings.appTypeGo
        )
        AppType.MULTI_WEB -> Pair(
            Icons.Outlined.Language,
            Strings.appTypeMultiWeb
        )
    }

@Composable
private fun AppTypeChip(appType: AppType) {
    val (icon, label) = appType.homeTypePresentation()
    WtaBadge(
        text = label,
        icon = icon,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
