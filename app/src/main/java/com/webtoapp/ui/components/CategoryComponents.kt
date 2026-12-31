package com.webtoapp.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import com.webtoapp.ui.design.WtaReading
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import com.webtoapp.ui.design.rememberHapticClick
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.webtoapp.ui.design.WtaDropdownMenu
import com.webtoapp.ui.design.WtaDropdownMenuItem
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.AppCategory
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.WtaTextField
import com.webtoapp.ui.theme.ifDescriptionsShown

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryCategory(
    name: String,
    count: Int,
    current: Boolean,
    icon: ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val ink by animateColorAsState(if (current) colors.onPrimary else colors.onSurfaceVariant,
        motion.fastEffectsSpec(), label = "categoryText")
    Row(
        Modifier.heightIn(min = 48.dp).clip(CircleShape)
            .semantics { selected = current }
            .combinedClickable(role = Role.Tab, onClick = rememberHapticClick(onClick), onLongClick = onLongClick)
            .padding(vertical = 4.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(17.dp), tint = ink)
        Text(name, Modifier.widthIn(max = 160.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge, color = ink)
        WtaReading(count.toString(), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = ink.copy(alpha = .85f))
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CategoryTabRow(
    categories: List<AppCategory>,
    selectedCategoryId: Long?,
    onCategorySelected: (Long?) -> Unit,
    onAddCategory: () -> Unit,
    onEditCategory: (AppCategory) -> Unit,
    onDeleteCategory: (AppCategory) -> Unit,
    onMoveCategory: (AppCategory, Int) -> Unit,
    counts: Map<Long, Int>,
    modifier: Modifier = Modifier,
    trailingContent: @Composable RowScope.() -> Unit
) {
    var showCategoryMenu by remember { mutableStateOf<AppCategory?>(null) }
    var showDeleteConfirm by remember { mutableStateOf<AppCategory?>(null) }

    val state = rememberLazyListState()
    val selectedIndex = when (selectedCategoryId) {
        null -> 0
        -1L -> 1
        else -> categories.indexOfFirst { it.id == selectedCategoryId }.let { if (it < 0) -1 else it + 2 }
    }
    val motion = MaterialTheme.motionScheme
    val animate = progressMotionEnabled()
    val fade = motion.fastEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val indicator = animateFloatAsState(selectedIndex.toFloat(), motion.fastSpatialSpec(), label = "category")
    val fill = MaterialTheme.colorScheme.primary
    LaunchedEffect(selectedIndex, animate) {
        if (selectedIndex < 0) return@LaunchedEffect
        val layout = state.layoutInfo
        val item = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        if (item == null) {
            if (animate) state.animateScrollToItem(selectedIndex) else state.scrollToItem(selectedIndex)
            return@LaunchedEffect
        }
        val end = layout.viewportEndOffset - layout.afterContentPadding
        val delta = when {
            item.offset < 0 || item.size > end -> item.offset
            item.offset + item.size > end -> item.offset + item.size - end
            else -> 0
        }
        if (delta != 0) {
            if (animate) state.animateScrollBy(delta.toFloat(), motion.fastSpatialSpec())
            else state.scrollToItem(selectedIndex)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            state = state,
            modifier = Modifier.weight(1f).drawBehind {
                val layout = state.layoutInfo
                val items = layout.visibleItemsInfo
                if (items.isEmpty() || selectedIndex < 0) return@drawBehind
                val progress = if (animate) indicator.value else selectedIndex.toFloat()
                val page = progress.coerceIn(items.first().index.toFloat(), items.last().index.toFloat())
                val first = items.firstOrNull { it.index == page.toInt() } ?: return@drawBehind
                val next = items.firstOrNull { it.index == first.index + 1 } ?: first
                val fraction = page - first.index
                val width = first.size + (next.size - first.size) * fraction
                val left = layout.beforeContentPadding + first.offset + (next.offset - first.offset) * fraction
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - left - width else left
                val inset = 8.dp.toPx()
                val height = (size.height - inset * 2).coerceAtLeast(0f)
                if (progress in items.first().index - .5f..items.last().index + .5f) {
                    drawRoundRect(fill, Offset(x, inset), Size(width, height), CornerRadius(height / 2))
                }
            },
            contentPadding = PaddingValues(start = WtaSpacing.ScreenHorizontal, end = WtaSpacing.Small, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                LibraryCategory(Strings.allApps, counts[0L] ?: 0, selectedCategoryId == null) { onCategorySelected(null) }
            }
            item {
                LibraryCategory(Strings.uncategorized, counts[-1L] ?: 0, selectedCategoryId == -1L) {
                    onCategorySelected(-1L)
                }
            }
            itemsIndexed(categories, key = { _, it -> it.id }) { index, category ->
                Box(Modifier.animateItem(fade, placement, fade)) {
                    LibraryCategory(
                        name = category.name,
                        count = counts[category.id] ?: 0,
                        current = selectedCategoryId == category.id,
                        icon = com.webtoapp.util.SvgIconMapper.getIcon(category.icon),
                        onLongClick = { showCategoryMenu = category }
                    ) { onCategorySelected(category.id) }

                    WtaDropdownMenu(
                        expanded = showCategoryMenu?.id == category.id,
                        onDismissRequest = { showCategoryMenu = null }
                    ) {
                        WtaDropdownMenuItem(
                            text = Strings.moveUp,
                            leadingIcon = Icons.Outlined.KeyboardArrowUp,
                            enabled = index > 0,
                            onClick = {
                                showCategoryMenu = null
                                onMoveCategory(category, -1)
                            }
                        )
                        WtaDropdownMenuItem(
                            text = Strings.moveDown,
                            leadingIcon = Icons.Outlined.KeyboardArrowDown,
                            enabled = index < categories.lastIndex,
                            onClick = {
                                showCategoryMenu = null
                                onMoveCategory(category, 1)
                            }
                        )
                        WtaDropdownMenuItem(
                            text = Strings.editCategory,
                            leadingIcon = Icons.Outlined.Edit,
                            onClick = {
                                showCategoryMenu = null
                                onEditCategory(category)
                            }
                        )
                        WtaDropdownMenuItem(
                            text = Strings.deleteCategory,
                            leadingIcon = Icons.Outlined.Delete,
                            destructive = true,
                            onClick = {
                                showCategoryMenu = null
                                showDeleteConfirm = category
                            }
                        )
                    }
                }
            }

            if (categories.isEmpty()) {
                item {
                    TextButton(onClick = onAddCategory, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Default.Add, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(Strings.addCategory)
                    }
                }
            }
        }
        trailingContent()
    }

    showDeleteConfirm?.let { category ->
        com.webtoapp.ui.design.WtaAlertDialog(
            onDismissRequest = { showDeleteConfirm = null },
            icon = Icons.Outlined.Delete,
            iconTint = MaterialTheme.colorScheme.error,
            title = Strings.deleteCategory,
            text = Strings.deleteCategoryConfirm,
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCategory(category)
                        showDeleteConfirm = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(Strings.btnDelete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = null }) {
                    Text(Strings.btnCancel)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorDialog(
    category: AppCategory?,
    onDismiss: () -> Unit,
    confirmLabel: String = Strings.btnSave,
    onSave: (name: String, icon: String) -> Unit
) {
    var name by rememberSaveable(category?.id) { mutableStateOf(category?.name ?: "") }
    var icon by rememberSaveable(category?.id) { mutableStateOf(category?.icon ?: "folder") }

    val iconGroups = listOf(
        Strings.iconGroupCommon to listOf("folder", "star", "heart", "fire", "lightbulb", "auto_awesome"),
        Strings.iconGroupMedia to listOf("music", "movie", "tv", "camera", "image", "newspaper"),
        Strings.iconGroupWorkStudy to listOf("menu_book", "work", "computer", "phone_android", "edit_note", "analytics"),
        Strings.iconGroupLifeTravel to listOf("home", "directions_car", "flight", "directions_boat", "public", "explore"),
        Strings.iconGroupTools to listOf("settings", "wrench", "code", "robot", "extension", "shield"),
        Strings.iconGroupFun to listOf("gaming", "gift", "celebration", "science", "cocktail", "cat")
    )

    com.webtoapp.ui.design.WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = when {
            LocalConfiguration.current.screenHeightDp < 500 -> null
            category == null -> Icons.Default.Add
            else -> Icons.Outlined.Edit
        },
        title = if (category == null) Strings.addCategory else Strings.editCategory,
        content = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
            ) {
                WtaTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(Strings.categoryName) },
                    placeholder = { Text(Strings.categoryNamePlaceholder) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    Strings.categoryIcon,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                iconGroups.forEach { (groupLabel, groupIcons) ->
                    Text(
                        groupLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupIcons.forEach { presetIcon ->
                            val isSelected = icon == presetIcon
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(com.webtoapp.ui.design.WtaRadius.IconPlate))
                                    .background(
                                        if (isSelected)
                                            MaterialTheme.colorScheme.primary.copy(alpha = com.webtoapp.ui.design.WtaAlpha.MutedContainer)
                                        else
                                            MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .clickable { icon = presetIcon },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (isSelected)
                                        com.webtoapp.util.SvgIconMapper.getFilledIcon(presetIcon)
                                    else
                                        com.webtoapp.util.SvgIconMapper.getIcon(presetIcon),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = if (isSelected)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            com.webtoapp.ui.design.WtaButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name.trim(), icon)
                    }
                },
                text = confirmLabel,
                enabled = name.isNotBlank(),
                variant = com.webtoapp.ui.design.WtaButtonVariant.Primary,
                size = com.webtoapp.ui.design.WtaButtonSize.Small
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.btnCancel)
            }
        }
    )
}

@Composable
fun MoveToCategoryDialog(
    apps: List<WebAppSummary>,
    categories: List<AppCategory>,
    onDismiss: () -> Unit,
    onMoveToCategory: (AppCategory?) -> Unit
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        CategoryEditorDialog(
            category = null,
            onDismiss = { creating = false },
            confirmLabel = Strings.moveToCategory,
            onSave = { name, icon -> onMoveToCategory(AppCategory(name = name, icon = icon)) }
        )
        return
    }
    val sources = remember(apps) { apps.mapTo(mutableSetOf()) { it.categoryId } }
    var expanded by rememberSaveable { mutableStateOf(false) }
    com.webtoapp.ui.design.WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = if (LocalConfiguration.current.screenHeightDp < 500) null else Icons.Outlined.FolderOpen,
        title = Strings.moveToCategory,
        content = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 456.dp)) {
                if (apps.size > 1) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .then(if (apps.size > 3) Modifier.clickable { expanded = !expanded } else Modifier)
                                .padding(vertical = WtaSpacing.Small),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                Strings.selectedCount2.format(apps.size),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f)
                            )
                            if (apps.size > 3) {
                                Icon(
                                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    if (expanded) Strings.collapse else Strings.expand
                                )
                            }
                        }
                    }
                }
                itemsIndexed(if (expanded) apps else apps.take(3), key = { _, app -> app.id }) { index, app ->
                    Text(
                        if (!expanded && index == 2 && apps.size > 3) "${app.name} …" else app.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                item {
                    Spacer(Modifier.height(WtaSpacing.ContentGap))
                    com.webtoapp.ui.design.WtaSettingCard {
                        CategoryOptionRow(
                            icon = Icons.Outlined.CreateNewFolder,
                            name = Strings.addCategory,
                            selected = false,
                            onClick = { creating = true }
                        )
                        CategoryOptionRow(
                            icon = Icons.Outlined.FolderOpen,
                            name = Strings.uncategorized,
                            selected = sources.size == 1 && null in sources,
                            onClick = { onMoveToCategory(null) }
                        )
                        categories.forEach { category ->
                            CategoryOptionRow(
                                icon = com.webtoapp.util.SvgIconMapper.getIcon(category.icon),
                                name = category.name,
                                selected = sources.size == 1 && category.id in sources,
                                onClick = { onMoveToCategory(category) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.btnCancel)
            }
        }
    )
}

@Composable
private fun CategoryOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    name: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    com.webtoapp.ui.design.WtaSettingRow(
        title = name,
        icon = icon,
        onClick = if (selected) null else onClick
    ) {
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun CategoryManageDialog(
    categories: List<AppCategory>,
    onDismiss: () -> Unit,
    onMoveCategory: (AppCategory, Int) -> Unit,
    onEditCategory: (AppCategory) -> Unit,
    onDeleteCategory: (AppCategory) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<AppCategory?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val categoryFilterStore = remember { com.webtoapp.core.category.CategoryFilterStore(context) }
    var rememberCategory by remember { mutableStateOf(categoryFilterStore.rememberEnabled) }

    com.webtoapp.ui.design.WtaAlertDialog(
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.Tune,
        title = Strings.manageCategories,
        content = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(com.webtoapp.ui.design.WtaSpacing.SectionGap)
            ) {
                if (categories.isEmpty()) {
                    Text(
                        Strings.categoriesEmptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    com.webtoapp.ui.design.WtaSettingCard {
                        categories.forEachIndexed { index, category ->
                            com.webtoapp.ui.design.WtaSettingRow(
                                title = category.name,
                                icon = com.webtoapp.util.SvgIconMapper.getIcon(category.icon),
                                onClick = { onEditCategory(category) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onMoveCategory(category, -1) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.KeyboardArrowUp,
                                            contentDescription = Strings.moveUp,
                                            modifier = Modifier.size(20.dp),
                                            tint = if (index > 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onMoveCategory(category, 1) },
                                        enabled = index < categories.lastIndex,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.KeyboardArrowDown,
                                            contentDescription = Strings.moveDown,
                                            modifier = Modifier.size(20.dp),
                                            tint = if (index < categories.lastIndex) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onEditCategory(category) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Edit,
                                            contentDescription = Strings.editCategory,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = category },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Delete,
                                            contentDescription = Strings.deleteCategory,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                com.webtoapp.ui.design.WtaSettingCard {
                    com.webtoapp.ui.design.WtaToggleRow(
                        title = Strings.rememberCategoryFilter,
                        subtitle = Strings.rememberCategoryFilterDesc.ifDescriptionsShown(),
                        checked = rememberCategory,
                        onCheckedChange = {
                            rememberCategory = it
                            categoryFilterStore.rememberEnabled = it
                        }
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.done)
            }
        }
    )

    pendingDelete?.let { category ->
        com.webtoapp.ui.design.WtaAlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = Icons.Outlined.Delete,
            iconTint = MaterialTheme.colorScheme.error,
            title = Strings.deleteCategory,
            text = Strings.deleteCategoryConfirm,
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCategory(category)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text(Strings.btnDelete)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(Strings.btnCancel)
                }
            }
        )
    }
}
