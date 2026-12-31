package com.webtoapp.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.disabled
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeHint(label: String, enabled: Boolean = true, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(
                shape = MaterialTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface
            ) { Text(label, Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) }
        },
        state = rememberTooltipState(),
        focusable = false,
        enableUserInput = enabled,
        content = content
    )
}

@Composable
internal fun HomeActionIcon(
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emphasis: Boolean = false,
    description: String = label
) {
    val colors = MaterialTheme.colorScheme
    HomeHint(label, enabled) {
        WtaIconButton(
            onClick, icon, description,
            modifier = modifier,
            enabled = enabled,
            colors = if (emphasis) IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = lerp(colors.surfaceContainer, colors.primary, .115f),
                contentColor = colors.primary
            ) else IconButtonDefaults.iconButtonColors(contentColor = colors.onSurfaceVariant)
        )
    }
}

@Composable
private fun RowScope.LibraryAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean,
    labeled: Boolean,
    active: Boolean = false,
    description: String = label
) {
    if (!labeled) {
        HomeActionIcon(onClick, icon, description, enabled = enabled, emphasis = active)
        return
    }
    val colors = MaterialTheme.colorScheme
    val click = rememberHapticClick(onClick)
    Surface(
        onClick = click,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.weight(1f).heightIn(min = WtaSize.TouchTarget)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (!enabled) disabled()
                onClick {
                    if (enabled) click()
                    enabled
                }
            },
        color = if (active) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurface
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, Modifier.size(WtaSize.Icon))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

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
    Surface(
        modifier = Modifier.padding(horizontal = 14.dp).widthIn(max = 560.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = WtaDefaults.floatingContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            val homeWidth = maxWidth
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.labelSmall
            val sortName = sort.homeMenuLabel()
            val sortLabel = "${Strings.appListSort} · $sortName"
            val available = homeWidth - if (scrolled && homeWidth >= 276.dp) 52.dp else 0.dp
            val createStyle = MaterialTheme.typography.labelLarge
            val createText = Strings.createApp
            val createWidth = with(density) {
                measurer.measure(createText, createStyle, softWrap = false).size.width.toDp() + 64.dp
            }
            val narrow = available < createWidth + 168.dp || density.fontScale > 1.4f
            val itemWidth = (available - (if (narrow) 48.dp else createWidth) - 16.dp) / 3
            val labeled = itemWidth >= WtaSize.TouchTarget && density.fontScale <= 1.3f && listOf(sortName, Strings.projectFilters, Strings.selectProjects).all {
                with(density) { measurer.measure(it, labelStyle, softWrap = false).size.width.toDp() + 6.dp <= itemWidth }
            }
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
                    HomeActionIcon(onTop, Icons.Outlined.ArrowUpward, Strings.homeScrollTop, enabled = enabled, emphasis = true)
                }
                LibraryAction(sortName, Icons.AutoMirrored.Outlined.Sort, onSort, enabled, labeled, description = sortLabel)
                LibraryAction(Strings.projectFilters, Icons.Outlined.Tune, onFilter, enabled, labeled, active = filtered)
                LibraryAction(Strings.selectProjects, Icons.Outlined.LibraryAddCheck, onSelect, enabled, labeled)
                if (!labeled) Spacer(Modifier.weight(1f))
                if (narrow) {
                    HomeActionIcon(onCreate, Icons.Outlined.Add, createText, enabled = enabled, emphasis = true)
                } else {
                    WtaButton(
                        onCreate, Strings.createApp,
                        modifier = Modifier.heightIn(min = WtaSize.TouchTarget),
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
            AppListSort.entries.forEach { mode ->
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
