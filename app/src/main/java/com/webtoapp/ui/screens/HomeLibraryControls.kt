package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.home.AppListSort
import com.webtoapp.data.model.AppCategory
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.util.SvgIconMapper

@Composable
internal fun HomeLibraryBar(
    sort: AppListSort,
    filtered: Boolean,
    scrolled: Boolean,
    enabled: Boolean,
    onTop: () -> Unit,
    onSort: () -> Unit,
    onFilter: () -> Unit,
    onSelect: () -> Unit,
    onCreate: () -> Unit
) {
    val motion = MaterialTheme.motionScheme
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = WtaAlpha.Divider))
        BoxWithConstraints(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = WtaSpacing.Medium, vertical = WtaSpacing.Small)
        ) {
            val homeWidth = maxWidth
            val compact = homeWidth < 346.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val narrow = homeWidth < 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val sortLabel = "${Strings.appListSort} · ${sort.homeMenuLabel()}"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
            ) {
                AnimatedVisibility(
                    visible = scrolled && homeWidth >= 276.dp,
                    enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
                ) {
                    WtaIconButton(onTop, Icons.Outlined.ArrowUpward, Strings.homeScrollTop, enabled = enabled, tonal = true)
                }
                Box(Modifier.animateContentSize(motion.fastSpatialSpec())) {
                    if (compact || scrolled) {
                        WtaIconButton(onSort, Icons.AutoMirrored.Outlined.Sort, sortLabel, enabled = enabled)
                    } else {
                        WtaButton(
                            onSort, sort.homeMenuLabel(),
                            modifier = Modifier.widthIn(max = homeWidth * 0.36f).semantics { contentDescription = sortLabel },
                            leadingIcon = Icons.AutoMirrored.Outlined.Sort,
                            variant = WtaButtonVariant.Text,
                            enabled = enabled,
                            contentPadding = PaddingValues(horizontal = WtaSpacing.Small)
                        )
                    }
                }
                WtaIconButton(
                    onFilter, Icons.Outlined.FilterList, Strings.projectFilters,
                    enabled = enabled, tonal = filtered
                )
                WtaIconButton(onSelect, Icons.Outlined.Checklist, Strings.selectProjects, enabled = enabled)
                Spacer(Modifier.weight(1f))
                if (narrow) {
                    FilledIconButton(onClick = rememberHapticClick(onCreate), enabled = enabled, modifier = Modifier.size(WtaSize.TouchTarget)) {
                        Icon(Icons.Outlined.Add, Strings.createApp)
                    }
                } else {
                    WtaButton(
                        onCreate, Strings.createApp,
                        modifier = Modifier.widthIn(max = homeWidth * 0.36f).heightIn(min = WtaSize.TouchTarget),
                        leadingIcon = Icons.Outlined.Add,
                        enabled = enabled,
                        contentPadding = PaddingValues(horizontal = WtaSpacing.Medium)
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeSortSheet(
    sort: AppListSort,
    canReorder: Boolean,
    onSelect: (AppListSort) -> Unit,
    onDismiss: () -> Unit
) {
    HomeActionSheet(Strings.appListSort, onDismiss) { _, runAction ->
        WtaSettingCard {
            AppListSort.entries.forEachIndexed { index, mode ->
                if (index > 0) WtaSectionDivider()
                val icon = when (mode) {
                    AppListSort.UPDATED_DESC -> Icons.Outlined.Update
                    AppListSort.CREATED_DESC -> Icons.Outlined.CalendarToday
                    AppListSort.NAME_ASC -> Icons.Outlined.SortByAlpha
                    AppListSort.CUSTOM -> Icons.Outlined.DragIndicator
                }
                WtaSelectableRow(
                    title = mode.homeMenuLabel(),
                    selected = sort == mode,
                    subtitle = Strings.homeDragHint.takeIf { canReorder && mode == AppListSort.CUSTOM && LocalShowDescriptions.current },
                    leading = { Icon(icon, null) },
                    onClick = { runAction { onSelect(mode) } }
                )
            }
        }
    }
}

@Composable
internal fun HomeCategorySheet(
    categories: List<AppCategory>,
    selectedId: Long?,
    counts: Map<Long, Int>,
    onSelect: (Long?) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(categories, query) { categories.filter { it.name.contains(query.trim(), ignoreCase = true) } }
    HostModalSheet(onDismiss) { closeWith ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Strings.selectCategory, style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.weight(1f).semantics { heading() }
                )
                WtaIconButton({ closeWith(onDismiss) }, Icons.Outlined.Close, Strings.close)
            }
            if (categories.size > 6 || query.isNotEmpty()) {
                WtaTextField(
                    value = query, onValueChange = { query = it }, placeholder = Strings.search,
                    leadingIcon = Icons.Outlined.Search, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = if (query.isEmpty()) null else {
                        { WtaIconButton({ query = "" }, Icons.Outlined.Close, Strings.clearText) }
                    }
                )
            }
            @Composable
            fun Option(id: Long?, name: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
                WtaSelectableRow(
                    title = "$name  ${counts[id ?: 0L] ?: 0}",
                    selected = id == selectedId,
                    leading = { Icon(icon, null) },
                    onClick = { closeWith { onDismiss(); onSelect(id) } }
                )
            }
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                if (query.isBlank()) {
                    item { Option(null, Strings.allApps, Icons.Outlined.Apps) }
                    item { Option(-1L, Strings.uncategorized, Icons.Outlined.FolderOpen) }
                } else if (visible.isEmpty()) {
                    item { WtaFullEmptyState(title = Strings.noSearchResults, icon = Icons.Outlined.SearchOff, fillMaxSize = false) }
                }
                items(visible, key = { it.id }) { category ->
                    Option(category.id, category.name, SvgIconMapper.getIcon(category.icon))
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = WtaSpacing.Medium),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                WtaButton(
                    { closeWith { onDismiss(); onManage() } }, Strings.manageCategories, Modifier.weight(1f),
                    variant = WtaButtonVariant.Tonal, leadingIcon = Icons.Outlined.Tune,
                    contentPadding = PaddingValues(horizontal = WtaSpacing.Small)
                )
                WtaButton(
                    { closeWith { onDismiss(); onAdd() } }, Strings.addCategory, Modifier.weight(1f),
                    leadingIcon = Icons.Outlined.Add, contentPadding = PaddingValues(horizontal = WtaSpacing.Small)
                )
            }
        }
    }
}
