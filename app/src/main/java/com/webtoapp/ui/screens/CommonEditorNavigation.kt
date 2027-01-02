package com.webtoapp.ui.screens

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.host.HostRuntimePrefs
import com.webtoapp.data.model.HtmlConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.design.*

internal val LocalEditorNavigation = staticCompositionLocalOf<EditorSectionNavigation?> { null }

internal class EditorSectionNavigation(val list: LazyListState) {
    var requested by mutableStateOf<EditorConfigSection?>(null)
    var scrollTarget by mutableStateOf<Int?>(null)

    fun revealExpanded(card: EditorConfigCard) {
        if (requested != card.section || list.isScrollInProgress) return
        val layout = list.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.key == card } ?: return
        if (item.offset > 0 && item.offset + item.size > layout.viewportEndOffset - layout.afterContentPadding) {
            scrollTarget = item.index
        }
    }
}

@Composable
internal fun CommonSectionBar(
    navigation: EditorSectionNavigation,
    cards: List<EditorConfigCard>,
    onJump: (EditorConfigSection) -> Unit
) {
    val list = navigation.list
    val sections = remember(cards) { cards.map { it.section }.distinct() }
    val dragging by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragging) { if (dragging) navigation.requested = null }
    val active by remember(navigation, cards) {
        derivedStateOf {
            val layout = list.layoutInfo
            val visible = layout.visibleItemsInfo
            val bottom = layout.viewportEndOffset - layout.afterContentPadding
            val anchor = bottom * 2 / 5
            val current = visible.lastOrNull { it.offset <= anchor && it.key is EditorConfigCard }
            val target = navigation.requested
            when {
                target != null && visible.any {
                    (it.key as? EditorConfigCard)?.section == target && it.offset < bottom && it.offset + it.size > 0
                } -> target
                !list.canScrollBackward -> sections.first()
                !list.canScrollForward -> sections.last()
                else -> (current?.key as? EditorConfigCard)?.section ?: sections.first()
            }
        }
    }
    WtaCategoryTabs(sections.map { it.title }, sections.indexOf(active)) {
        navigation.requested = sections[it]
        onJump(sections[it])
    }
}

@Composable
internal fun commonPreviewIssue(app: WebApp): String? {
    val context = LocalContext.current
    if (AdvancedAppTypes.isAdvanced(app.appType)) {
        val advanced by HostRuntimePrefs.getInstance(context).advancedFeaturesFlow.collectAsStateWithLifecycle()
        if (!advanced) return Strings.advancedFeaturesOff
    }
    return when (app.appType) {
        AppType.HTML, AppType.FRONTEND -> {
            val config = app.htmlConfig ?: return Strings.previewEntryNotFound
            if (app.appType == AppType.HTML && config.files.isEmpty()) return Strings.pleaseSelectHtmlFile
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val exists by produceState<Boolean?>(null, lifecycle, config) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    value = withContext(Dispatchers.IO) { config.previewEntryExists(context.filesDir) }
                }
            }
            when (exists) {
                true -> null
                false -> Strings.previewEntryNotFound
                null -> Strings.loading
            }
        }
        AppType.GALLERY -> Strings.galleryEmpty.takeUnless { app.galleryConfig?.hasContent == true }
        AppType.IMAGE, AppType.VIDEO -> Strings.mediaFilePathEmpty.takeIf { app.url.isBlank() }
        else -> null
    }
}

internal fun HtmlConfig.previewEntryExists(filesDir: File): Boolean {
    if (projectId.isBlank()) return false
    val root = File(filesDir, "html_projects")
    val project = File(root, projectId)
    val entry = File(project, getValidEntryFile().removePrefix("/"))
    return projectId != "." && projectId != ".." && project.parentFile == root &&
        ".." !in entry.path.split('/') && entry.isFile
}

@Composable
internal fun CommonProjectHeading(app: WebApp, previewIssue: String?) {
    val type = app.appType
    val (icon, label) = type.homeTypePresentation()
    val detail = when (type) {
        AppType.HTML, AppType.FRONTEND -> app.htmlConfig?.let { html ->
            listOfNotNull(
                html.entryFile.takeIf { it.isNotBlank() },
                html.files.size.takeIf { it > 0 }?.let { Strings.totalFilesCount.format(it) }
            ).joinToString(" · ")
        }
        AppType.GALLERY -> app.galleryConfig?.let {
            if (it.useDeviceFolder) Strings.galleryDeviceFolder else "${it.totalCount} ${Strings.galleryItemCount}"
        }
        AppType.MULTI_WEB -> app.multiWebConfig?.let { Strings.multiWebSiteCount.format(it.sites.size) }
        AppType.IMAGE, AppType.VIDEO -> app.url.substringAfterLast('/')
        AppType.NODEJS_APP -> app.nodejsConfig?.entryFile
        AppType.WORDPRESS -> app.wordpressConfig?.siteTitle
        AppType.PHP_APP -> app.phpAppConfig?.entryFile
        AppType.PYTHON_APP -> app.pythonAppConfig?.let { it.entryModule.ifBlank { it.entryFile } }
        AppType.GO_APP -> app.goAppConfig?.let { it.binaryName.ifBlank { it.projectName } }
        AppType.WEB -> null
    }
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        WtaBadge(label, icon = icon, containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
        val status = previewIssue ?: detail
        if (!status.isNullOrBlank()) {
            Text(
                status, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (previewIssue == null) 1 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun CommonSearchField(query: String, update: (String) -> Unit, submit: () -> Unit) {
    val request = remember { FocusRequester() }
    WtaSearchField(query, update, Modifier.padding(end = WtaSpacing.Medium).focusRequester(request),
        placeholder = Strings.editorSearchPlaceholder, onSearch = submit)
    LaunchedEffect(request) { request.requestFocus() }
}
