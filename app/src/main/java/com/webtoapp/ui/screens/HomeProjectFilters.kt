package com.webtoapp.ui.screens

import ui.feice.mochi.effect.content.mochiShift
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.home.*
import com.webtoapp.data.model.AppCategory
import com.webtoapp.data.model.AppType
import com.webtoapp.ui.design.*

internal fun ProjectFeature.presentation() = when (this) {
    ProjectFeature.ACTIVATION -> Icons.Outlined.Key to Strings.activationCodeVerify
    ProjectFeature.AD_BLOCK -> Icons.Outlined.Block to Strings.adBlocking
    ProjectFeature.ANNOUNCEMENT -> Icons.Outlined.Info to Strings.popupAnnouncement
}

@Composable
internal fun rememberProjectIndex(
    apps: List<WebAppSummary>,
    categories: List<AppCategory>,
    pinyin: SearchPinyin? = null
): HomeProjectIndex =
    remember(apps, categories, Strings.lang, pinyin) {
        HomeProjectIndex(
            apps,
            buildMap {
                put(null, Strings.uncategorized)
                for (category in categories) put(category.id, category.name)
            },
            AppType.entries.associateWith { it.homeTypePresentation().second },
            ProjectFeature.entries.associateWith { it.presentation().second },
            pinyin?.let { it::spell }
        )
    }

@Composable
internal fun HomeActiveFilters(filter: ProjectFilter, onChange: (ProjectFilter) -> Unit) {
    val enter = WtaExpandIn
    val exit = WtaShrinkOut
    val scheme = MaterialTheme.motionScheme
    val fade = scheme.fastEffectsSpec<Float>()
    val placement = scheme.fastSpatialSpec<IntOffset>()
    AnimatedContent(
        targetState = filter,
        contentKey = { it.active },
        transitionSpec = {
            if (targetState.active) (enter togetherWith ExitTransition.None).using(null)
            else (EnterTransition.None togetherWith exit).using(null)
        },
        label = "homeFilters"
    ) { shown ->
        if (!shown.active) return@AnimatedContent
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Tiny),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            @Composable
            fun LazyItemScope.Tag(label: String, remove: () -> Unit) {
                WtaChip(
                    selected = true,
                    enabled = filter.active,
                    modifier = Modifier.animateItem(fade, placement, fade),
                    onClick = remove,
                    label = label,
                    showSelectedCheck = false,
                    trailingContent = { Icon(Icons.Outlined.Close, Strings.clearText, Modifier.size(WtaSize.IconSmall)) }
                )
            }
            if (shown.types.size + shown.features.size > 1) {
                item(key = "reset") {
                    WtaChip(
                        selected = false,
                        onClick = { onChange(ProjectFilter()) },
                        label = Strings.btnReset,
                        leadingIcon = Icons.Outlined.RestartAlt
                    )
                }
            }
            for (type in shown.types) item(key = type) {
                Tag(type.homeTypePresentation().second) { onChange(shown.toggle(type)) }
            }
            for (feature in shown.features) item(key = feature) {
                Tag(feature.presentation().second) { onChange(shown.toggle(feature)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeReviewSheet(
    title: String,
    onDismiss: () -> Unit,
    action: String,
    onApply: () -> Unit,
    secondary: String,
    onSecondary: (() -> Unit)? = null,
    destructive: Boolean = false,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    HostModalSheet(onDismiss) { closeWith ->
        Column(Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                WtaIconButton({ closeWith(onDismiss) }, Icons.Outlined.Close, Strings.btnCancel)
            }
            content()
            Row(
                Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Medium),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WtaButton(
                    onSecondary ?: { closeWith(onDismiss) },
                    secondary,
                    variant = WtaButtonVariant.Text,
                    contentPadding = PaddingValues(horizontal = WtaSpacing.Small),
                    modifier = Modifier.weight(1f)
                )
                WtaButton(
                    { closeWith(onApply) },
                    action,
                    enabled = enabled,
                    variant = if (destructive) WtaButtonVariant.Destructive else WtaButtonVariant.Primary,
                    modifier = Modifier.weight(2f),
                    contentPadding = PaddingValues(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeFilterSheet(
    apps: List<WebAppSummary>,
    candidates: List<WebAppSummary>,
    filter: ProjectFilter,
    onDismiss: () -> Unit,
    onApply: (ProjectFilter) -> Unit
) {
    var draft by rememberSaveable { mutableStateOf(filter) }
    val counts = remember(candidates, draft) { HomeFilterCounts(candidates, draft) }
    val available = remember(apps, filter) { apps.mapTo(mutableSetOf()) { it.appType } + filter.types }
    val features = remember(apps, filter.features) {
        ProjectFeature.entries.filter { feature -> feature in filter.features || apps.any(feature::enabled) }
    }
    HomeReviewSheet(
        title = Strings.projectFilters,
        onDismiss = onDismiss,
        action = Strings.projectFilterResults.format(counts.total),
        onApply = { onApply(draft) },
        secondary = Strings.btnReset,
        onSecondary = { draft = ProjectFilter() }
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(vertical = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            FilterGroup(Strings.projectFilterTypes) {
                for (type in AppType.entries) {
                    if (type !in available) continue
                    val (icon, label) = type.homeTypePresentation()
                    val checked = type in draft.types
                    val count = counts.types[type] ?: 0
                    WtaChip(
                        selected = checked,
                        enabled = checked || count > 0,
                        modifier = Modifier.mochiShift().semantics { selected = checked },
                        label = "$label  $count",
                        leadingIcon = icon,
                        onClick = { draft = draft.toggle(type) }
                    )
                }
            }
            if (features.isNotEmpty()) {
                Spacer(Modifier.height(WtaSpacing.Small))
                FilterGroup(Strings.projectFilterFeatures) {
                    for (feature in features) {
                        val (icon, label) = feature.presentation()
                        val checked = feature in draft.features
                        val count = counts.features[feature] ?: 0
                        WtaChip(
                            selected = checked,
                            enabled = checked || count > 0,
                            modifier = Modifier.mochiShift().semantics { selected = checked },
                            label = "$label  $count",
                            leadingIcon = icon,
                            onClick = { draft = draft.toggle(feature) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(title: String, content: @Composable FlowRowScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
        content = content
    )
}

@Composable
internal fun HomeSelectionSheet(
    selection: HomeSelection,
    categories: List<AppCategory>,
    onDismiss: () -> Unit,
    deleting: Boolean = false,
    onApply: (LongArray) -> Unit
) {
    var excluded by rememberSaveable {
        mutableStateOf(if (deleting) selection.outside.map { it.id }.toLongArray() else longArrayOf())
    }
    val removed = remember(excluded) { excluded.toSet() }
    val keep = remember(selection, removed) { selection.retained(removed) }
    val names = remember(categories) { categories.associate { it.id to it.name } }
    HomeReviewSheet(
        title = if (deleting) Strings.deleteConfirmTitle else Strings.projectReviewSelection,
        onDismiss = onDismiss,
        action = "${if (deleting) Strings.btnDelete else Strings.done} (${keep.size})",
        destructive = deleting,
        enabled = !deleting || keep.isNotEmpty(),
        onApply = { onApply(keep) },
        secondary = if (deleting) Strings.btnCancel else if (keep.isEmpty()) Strings.selectAll else Strings.deselectAll,
        onSecondary = if (deleting) null else {
            { excluded = if (keep.isEmpty()) longArrayOf() else selection.apps.map { it.id }.toLongArray() }
        }
    ) {
        LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
            for ((label, apps) in listOf(
                Strings.projectOtherResults to selection.outside,
                Strings.projectCurrentResults to selection.inside
            )) {
                if (apps.isEmpty()) continue
                item {
                    val all = apps.none { it.id in removed }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = WtaSize.TouchTarget),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$label (${apps.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1.6f).semantics { heading() }
                        )
                        if (deleting || selection.outside.isNotEmpty() && selection.inside.isNotEmpty()) {
                            WtaButton(
                                modifier = Modifier.weight(1f, fill = false),
                                contentPadding = PaddingValues(horizontal = WtaSpacing.Small, vertical = WtaSpacing.Tiny),
                                onClick = {
                                    val ids = apps.map { it.id }.toSet()
                                    excluded = (if (all) removed + ids else removed - ids).toLongArray()
                                },
                                text = if (all) Strings.projectDeselectGroup else Strings.projectSelectGroup,
                                variant = WtaButtonVariant.Outlined,
                                size = WtaButtonSize.Small
                            )
                        }
                    }
                }
                items(apps, key = { it.id }) { app ->
                    val checked = app.id !in removed
                    val category = names[app.categoryId] ?: Strings.uncategorized
                    WtaSelectableRow(
                        title = app.name,
                        selected = checked,
                        accent = if (deleting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        subtitle = "$category · ${app.appType.homeTypePresentation().second}" +
                            if (app.url.isBlank()) "" else " · ${app.url}",
                        multiple = true,
                        leading = { ProjectIcon(app, null) },
                        onClick = { excluded = removed.toggleVisible(listOf(app)).toLongArray() }
                    )
                }
            }
        }
    }
}
