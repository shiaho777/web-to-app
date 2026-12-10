package com.webtoapp.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.webtoapp.BuildConfig
import com.webtoapp.R
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.util.MediaStorage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LongPressMenuCard(
    style: LongPressMenuStyle,
    hapticOnActionOnly: Boolean,
    onStyleChange: (LongPressMenuStyle) -> Unit,
    onHapticOnActionOnlyChange: (Boolean) -> Unit
) {
    val enabled = style != LongPressMenuStyle.DISABLED

    data class StyleOption(
        val style: LongPressMenuStyle,
        val name: String,
        val desc: String,
        val icon: ImageVector,
        val accentColor: Color
    )

    val styleOptions = listOf(
        StyleOption(LongPressMenuStyle.FULL, Strings.longPressMenuStyleFull, Strings.longPressMenuStyleFullDesc, Icons.AutoMirrored.Outlined.ViewList, com.webtoapp.ui.theme.AppColors.NeutralAccent),
        StyleOption(LongPressMenuStyle.SIMPLE, Strings.longPressMenuStyleSimple, Strings.longPressMenuStyleSimpleDesc, Icons.Outlined.ViewAgenda, com.webtoapp.ui.theme.AppColors.NeutralAccent),
        StyleOption(LongPressMenuStyle.IOS, Strings.longPressMenuStyleIos, Strings.longPressMenuStyleIosDesc, Icons.Outlined.PhoneIphone, com.webtoapp.ui.theme.AppColors.NeutralAccent),
        StyleOption(LongPressMenuStyle.FLOATING, Strings.longPressMenuStyleFloating, Strings.longPressMenuStyleFloatingDesc, Icons.Outlined.BubbleChart, com.webtoapp.ui.theme.AppColors.NeutralAccent),
        StyleOption(LongPressMenuStyle.CONTEXT, Strings.longPressMenuStyleContext, Strings.longPressMenuStyleContextDesc, Icons.Outlined.Mouse, com.webtoapp.ui.theme.AppColors.NeutralAccent)
    )

    val selectedOption = styleOptions.find { it.style == style } ?: styleOptions[0]

    WtaSettingCard {
            WtaToggleRow(
                icon = Icons.AutoMirrored.Outlined.ListAlt,
                title = Strings.longPressMenuSettings,
                checked = enabled,
                onCheckedChange = { checked ->
                    onStyleChange(
                        if (checked) LongPressMenuStyle.FULL
                        else LongPressMenuStyle.DISABLED
                    )
                }
            )

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.longPressMenuSettings, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column {
                    WtaSectionDivider()

                    Column(
                        modifier = Modifier.padding(
                            horizontal = WtaSpacing.RowHorizontal,
                            vertical = WtaSpacing.ContentGap
                        ),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            styleOptions.forEach { option ->
                                val isSelected = option.style == style
                                WtaChip(
                                    selected = isSelected,
                                    onClick = { onStyleChange(option.style) },
                                    label = option.name,
                                    modifier = Modifier.wtaSettingAnchor(option.name),
                                    leadingIcon = option.icon,
                                    showSelectedCheck = false
                                )
                            }
                        }

                        Crossfade(
                            targetState = selectedOption,
                            animationSpec = tween(
                                durationMillis = 300,
                                easing = FastOutSlowInEasing
                            ),
                            label = "styleDetailCrossfade"
                        ) { currentOption ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (com.webtoapp.ui.theme.LocalIsDarkTheme.current)
                                    Color.White.copy(alpha = 0.06f)
                                else
                                    currentOption.accentColor.copy(alpha = 0.04f),
                                border = BorderStroke(
                                    1.dp,
                                    currentOption.accentColor.copy(alpha = 0.15f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(
                                                    color = currentOption.accentColor.copy(alpha = 0.12f),
                                                    shape = RoundedCornerShape(8.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                currentOption.icon,
                                                contentDescription = null,
                                                tint = currentOption.accentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column(modifier = Modifier.weight(weight = 1f, fill = true)) {
                                            Text(
                                                text = currentOption.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = currentOption.accentColor
                                            )
                                        }
                                    }

                                    if (currentOption.style != LongPressMenuStyle.DISABLED) {
                                        LongPressMenuStylePreview(
                                            style = currentOption.style,
                                            accentColor = currentOption.accentColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    WtaSectionDivider()
                    WtaToggleRow(
                        title = Strings.longPressHapticOnActionOnly,
                        subtitle = Strings.longPressHapticOnActionOnlyDesc.ifDescriptionsShown(),
                        checked = hapticOnActionOnly,
                        onCheckedChange = onHapticOnActionOnlyChange
                    )
                }
            }
    }
}

@Composable
private fun LongPressMenuStylePreview(
    style: LongPressMenuStyle,
    accentColor: Color
) {
    val onSurfaceColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .background(
                color = if (com.webtoapp.ui.theme.LocalIsDarkTheme.current)
                    Color.White.copy(alpha = 0.05f)
                else
                    Color.White.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp)
            )
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        when (style) {
            LongPressMenuStyle.FULL, LongPressMenuStyle.SIMPLE -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(3.dp)
                                    .background(
                                        color = onSurfaceColor.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(2.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            repeat(if (style == LongPressMenuStyle.FULL) 3 else 2) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .background(accentColor.copy(alpha = 0.2f), CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .weight(weight = 1f, fill = true)
                                            .height(10.dp)
                                            .background(
                                                onSurfaceColor.copy(alpha = 0.12f),
                                                RoundedCornerShape(4.dp)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LongPressMenuStyle.IOS -> {
                Surface(
                    modifier = Modifier.width(160.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    tonalElevation = 6.dp
                ) {
                    Column {
                        repeat(3) { index ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(60.dp)
                                        .height(10.dp)
                                        .background(
                                            onSurfaceColor.copy(alpha = 0.15f),
                                            RoundedCornerShape(3.dp)
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .background(
                                            accentColor.copy(alpha = 0.25f),
                                            CircleShape
                                        )
                                )
                            }
                            if (index < 2) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 14.dp),
                                    color = onSurfaceColor.copy(alpha = 0.08f)
                                )
                            }
                        }
                    }
                }
            }

            LongPressMenuStyle.FLOATING -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        modifier = Modifier.align(Alignment.Center),
                        shape = CircleShape,
                        color = accentColor,
                        tonalElevation = 6.dp
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    val positions = listOf(
                        Alignment.TopCenter, Alignment.CenterStart,
                        Alignment.CenterEnd, Alignment.BottomCenter
                    )
                    val icons = listOf(
                        Icons.Default.Download, Icons.Default.ContentCopy,
                        Icons.Default.Share, Icons.Default.OpenInBrowser
                    )
                    positions.forEachIndexed { idx, align ->
                        Surface(
                            modifier = Modifier
                                .align(align)
                                .padding(
                                    when (align) {
                                        Alignment.TopCenter -> PaddingValues(top = 4.dp)
                                        Alignment.BottomCenter -> PaddingValues(bottom = 4.dp)
                                        Alignment.CenterStart -> PaddingValues(start = 16.dp)
                                        Alignment.CenterEnd -> PaddingValues(end = 16.dp)
                                        else -> PaddingValues(0.dp)
                                    }
                                ),
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.65f - idx * 0.08f),
                            tonalElevation = 3.dp
                        ) {
                            Box(
                                modifier = Modifier.size(30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icons[idx], null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            LongPressMenuStyle.CONTEXT -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopStart
                ) {
                    Surface(
                        modifier = Modifier
                            .padding(start = 16.dp, top = 12.dp)
                            .width(120.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 6.dp
                    ) {
                        Column(modifier = Modifier.padding(vertical = 3.dp)) {
                            repeat(4) { index ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            if (index == 0) accentColor.copy(alpha = 0.08f)
                                            else Color.Transparent
                                        )
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .background(
                                                if (index == 0) accentColor
                                                else onSurfaceColor.copy(alpha = 0.25f),
                                                RoundedCornerShape(3.dp)
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .weight(weight = 1f, fill = true)
                                            .height(8.dp)
                                            .background(
                                                onSurfaceColor.copy(alpha = 0.15f),
                                                RoundedCornerShape(3.dp)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LongPressMenuStyle.DISABLED -> {}
        }
    }
}

@Composable
fun AdBlockCard(
    editState: EditState,
    onEnabledChange: (Boolean) -> Unit,
    onRulesChange: (List<String>) -> Unit,
    onSubscriptionsChange: (List<String>) -> Unit
) {
    var newRule by remember { mutableStateOf("") }
    var showSubscriptionDialog by remember { mutableStateOf(false) }
    val enabled = editState.adBlockEnabled
    val rules = editState.adBlockRules
    val subscriptions = editState.adBlockSubscriptions
    val context = LocalContext.current
    val adBlocker = remember { com.webtoapp.WebToAppApplication.adBlock }
    var hostsEpoch by remember { mutableStateOf(0) }
    val allSources = remember(hostsEpoch) {
        com.webtoapp.core.adblock.AdBlocker.getPopularHostsSources() + adBlocker.getCustomHostsSources()
    }
    LaunchedEffect(Unit) {
        adBlocker.hydrateSourcesMetadata(context)
        hostsEpoch += 1
    }
    val downloadedSources = remember(allSources) {
        allSources.filter { adBlocker.isHostsSourceDownloaded(it.url) }
    }
    val validSubscriptions = subscriptions.filter { url -> downloadedSources.any { it.url == url } }

    EnhancedElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(com.webtoapp.ui.design.WtaRadius.Control))
                            .background(
                                if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (enabled) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = Strings.adBlocking,
                            modifier = Modifier.wtaSettingAnchor(Strings.adBlocking),
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (enabled && validSubscriptions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = Strings.adBlockSubscriptionsCount.format(validSubscriptions.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
                com.webtoapp.ui.design.WtaSwitch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange
                )
            }

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.adBlocking, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Spacer(Modifier.height(14.dp))
                    if (validSubscriptions.isEmpty()) {
                        com.webtoapp.ui.design.WtaCard(
                            tone = com.webtoapp.ui.design.WtaCardTone.Surface,
                            shape = RoundedCornerShape(com.webtoapp.ui.design.WtaRadius.Chip),
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.FilterList,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    if (downloadedSources.isEmpty()) Strings.adBlockNoDownloadedSourcesShort
                                    else Strings.adBlockNoSubscriptionSelected,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                if (downloadedSources.isNotEmpty()) {
                                    IconButton(onClick = { showSubscriptionDialog = true }) {
                                        Icon(
                                            Icons.Outlined.Add,
                                            contentDescription = Strings.add,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Strings.adBlockEnabledSourcesLabel,
                                modifier = Modifier.wtaSettingAnchor(Strings.adBlockEnabledSourcesLabel),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = {
                                    onSubscriptionsChange(emptyList())
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteSweep,
                                    contentDescription = Strings.clearAll,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        validSubscriptions.forEach { url ->
                            val source = downloadedSources.firstOrNull { it.url == url }
                            com.webtoapp.ui.design.WtaCard(
                                tone = com.webtoapp.ui.design.WtaCardTone.Elevated,
                                shape = RoundedCornerShape(com.webtoapp.ui.design.WtaRadius.Chip),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Outlined.Shield,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        source?.name ?: url,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        onSubscriptionsChange(subscriptions.filter { it != url })
                                    }) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = Strings.delete,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (downloadedSources.isNotEmpty()) {
                        WtaButton(
                            onClick = { showSubscriptionDialog = true },
                            leadingIcon = Icons.Outlined.Add,
                            text = if (validSubscriptions.isEmpty()) Strings.adBlockSelectSubscriptions
                                else Strings.adBlockAddMoreSources,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    com.webtoapp.ui.design.WtaDivider()

                    CustomRulesSection(
                        rules = rules,
                        rulesCount = rules.size,
                        newRule = newRule,
                        onNewRuleChange = { newRule = it },
                        onRulesChange = onRulesChange
                    )
                }
            }
        }
    }

    if (showSubscriptionDialog) {
        AdBlockSubscriptionSelectorDialog(
            allSources = downloadedSources,
            selectedUrls = subscriptions.toSet(),
            onSelectionChange = { newSelection ->
                onSubscriptionsChange(newSelection.toList())
            },
            onDismiss = { showSubscriptionDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdBlockSubscriptionSelectorDialog(
    allSources: List<com.webtoapp.core.adblock.HostsSource>,
    selectedUrls: Set<String>,
    onSelectionChange: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredSources = allSources.filter { source ->
        searchQuery.isBlank() ||
            source.name.contains(searchQuery, ignoreCase = true) ||
            source.description.contains(searchQuery, ignoreCase = true)
    }

    val allFilteredSelected = filteredSources.isNotEmpty() &&
        filteredSources.all { it.url in selectedUrls }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        WtaCard(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.85f),
            tone = WtaCardTone.Surface,
            contentPadding = PaddingValues(0.dp),
            shape = RoundedCornerShape(WtaRadius.Card)
        ) {
            Column {
                TopAppBar(
                    title = { Text(Strings.adBlockSelectSubscriptions, modifier = Modifier.wtaSettingAnchor(Strings.adBlockSelectSubscriptions)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, Strings.btnCancel)
                        }
                    },
                    actions = {
                        TextButton(onClick = onDismiss) {
                            Text(Strings.doneWithCount.format(selectedUrls.size))
                        }
                    }
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    PremiumTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(Strings.searchModulesHint) },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, Strings.clear)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(WtaRadius.Control)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                if (allFilteredSelected) {
                                    onSelectionChange(selectedUrls - filteredSources.map { it.url }.toSet())
                                } else {
                                    onSelectionChange(selectedUrls + filteredSources.map { it.url })
                                }
                            }
                        ) {
                            Text(
                                if (allFilteredSelected) Strings.clearAll else Strings.selectAll
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(weight = 1f, fill = true),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredSources, key = { it.url }) { source ->
                            val isSelected = source.url in selectedUrls
                            WtaCard(
                                onClick = {
                                    onSelectionChange(
                                        if (isSelected) selectedUrls - source.url
                                        else selectedUrls + source.url
                                    )
                                },
                                tone = if (isSelected) WtaCardTone.Highlighted else WtaCardTone.Surface,
                                shape = RoundedCornerShape(WtaRadius.Control),
                                contentPadding = PaddingValues(0.dp),
                                border = if (isSelected) {
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                } else null
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = null
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            source.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (source.description.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                source.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (filteredSources.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Outlined.SearchOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(48.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            Strings.noMatchingModules,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomRulesSection(
    rules: List<String>,
    rulesCount: Int,
    newRule: String,
    onNewRuleChange: (String) -> Unit,
    onRulesChange: (List<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Strings.customBlockRules,
                modifier = Modifier.wtaSettingAnchor(Strings.customBlockRules),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            if (rulesCount > 0) {
                WtaBadge(
                    text = Strings.rulesCount.format(rulesCount),
                    compact = true
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            WtaTextField(
                value = newRule,
                onValueChange = onNewRuleChange,
                placeholder = Strings.adBlockRuleHint,
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            WtaButton(
                onClick = {
                    if (newRule.isNotBlank()) {
                        onRulesChange(rules + newRule.trim())
                        onNewRuleChange("")
                    }
                },
                text = Strings.add,
                leadingIcon = Icons.Default.Add,
                variant = WtaButtonVariant.Tonal,
                size = WtaButtonSize.Medium,
                enabled = newRule.isNotBlank()
            )
        }

        rules.forEachIndexed { index, rule ->
            WtaSettingRow(
                title = rule,
                icon = Icons.Outlined.Block
            ) {
                IconButton(
                    onClick = {
                        onRulesChange(rules.filterIndexed { i, _ -> i != index })
                    }
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = Strings.delete,
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            if (index != rules.lastIndex) {
                WtaSectionDivider()
            }
        }

        if (rulesCount > 0) {
            WtaButton(
                onClick = { onRulesChange(emptyList()) },
                text = Strings.clearAll,
                leadingIcon = Icons.Outlined.DeleteSweep,
                variant = WtaButtonVariant.Text,
                size = WtaButtonSize.Small,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}


@Composable
@OptIn(ExperimentalLayoutApi::class)
fun BrowserAdvancedConfigCard(
    config: WebViewConfig,
    onConfigChange: (WebViewConfig) -> Unit
) {
    var expanded by rememberWtaSettingExpansion(Strings.advancedSettings)

    WtaSettingCard {
        Column {
            WtaChoiceRow(
                title = Strings.advancedSettings,
                subtitle = null,
                icon = Icons.Outlined.SettingsApplications,
                value = "",
                isExpanded = expanded,
                onClick = { expanded = !expanded }
            )

            AnimatedVisibility(
                visible = expanded,
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
                ) {
                    WtaSection(
                        title = Strings.sectionBrowserIdentity,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        UserAgentControls(config = config, onConfigChange = onConfigChange)
                    }

                    WtaSection(
                        title = Strings.sectionWebEngine,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = "JavaScript",
                                subtitle = Strings.enableJavaScript,
                                checked = config.javaScriptEnabled,
                                onCheckedChange = { onConfigChange(config.copy(javaScriptEnabled = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.domStorageSetting,
                                subtitle = Strings.domStorageSettingHint.ifDescriptionsShown(),
                                checked = config.domStorageEnabled,
                                onCheckedChange = { onConfigChange(config.copy(domStorageEnabled = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.crossOriginIsolationSetting,
                                subtitle = Strings.crossOriginIsolationSettingHint.ifDescriptionsShown(),
                                checked = config.enableCrossOriginIsolation,
                                onCheckedChange = { onConfigChange(config.copy(enableCrossOriginIsolation = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.zoomSetting,
                                checked = config.zoomEnabled,
                                onCheckedChange = { onConfigChange(config.copy(zoomEnabled = it)) }
                            )
                            WtaSectionDivider()
                            var pageZoomDialogOpen by remember { mutableStateOf(false) }
                            WtaChoiceRow(
                                title = Strings.pageZoomSettingLabel,
                                subtitle = Strings.pageZoomSettingHint.ifDescriptionsShown(),
                                value = "${if (config.pageZoomPercent <= 0) 100 else config.pageZoomPercent}%",
                                onClick = { pageZoomDialogOpen = true }
                            )
                            if (pageZoomDialogOpen) {
                                com.webtoapp.ui.components.ZoomPresetsDialog(
                                    currentZoom = config.pageZoomPercent.takeIf { it > 0 } ?: 100,
                                    onSelect = { percent ->
                                        onConfigChange(config.copy(
                                            pageZoomPercent = percent ?: 100
                                        ))
                                    },
                                    onDismiss = { pageZoomDialogOpen = false }
                                )
                            }
                            WtaSectionDivider()
                            val textZoom = com.webtoapp.core.webview.supportedTextZoom(config.textZoomPercent)
                            var textZoomDialogOpen by remember { mutableStateOf(false) }
                            WtaChoiceRow(
                                title = Strings.webTextSize,
                                subtitle = Strings.webTextSizeHint.ifDescriptionsShown(),
                                value = textZoom?.let { "$it%" } ?: Strings.previewValueDefault,
                                onClick = { textZoomDialogOpen = true }
                            )
                            if (textZoomDialogOpen) {
                                com.webtoapp.ui.components.ZoomPresetsDialog(
                                    currentZoom = textZoom,
                                    onSelect = { onConfigChange(config.copy(textZoomPercent = it)) },
                                    onDismiss = { textZoomDialogOpen = false },
                                    title = Strings.webTextSize,
                                    presets = listOf(85, 100, 115, 130, 150, 200)
                                )
                            }
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.fullscreenVideoSetting,
                                checked = config.fullscreenEnabled,
                                onCheckedChange = { onConfigChange(config.copy(fullscreenEnabled = it)) }
                            )
                        }
                        ViewportModeSelector(config = config, onConfigChange = onConfigChange)
                    }

                    WtaSection(
                        title = Strings.sectionNavigation,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.swipeRefreshSetting,
                                checked = config.swipeRefreshEnabled,
                                onCheckedChange = { onConfigChange(config.copy(swipeRefreshEnabled = it)) }
                            )

                            androidx.compose.animation.AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.swipeRefreshSetting, config.swipeRefreshEnabled),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    )
                                ) {
                                    Text(
                                        text = Strings.swipeRefreshZoneLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 4.dp).wtaSettingAnchor(Strings.swipeRefreshZoneLabel)
                                    )
                                    WtaSegmentedRow(
                                        options = listOf(
                                            Strings.swipeRefreshZoneTopEdge,
                                            Strings.swipeRefreshZoneAnywhere
                                        ),
                                        selectedIndex = if (config.swipeRefreshZone == com.webtoapp.data.model.SwipeRefreshZone.TOP_EDGE) 0 else 1,
                                        onSelect = { index ->
                                            onConfigChange(
                                                config.copy(
                                                    swipeRefreshZone = if (index == 0) {
                                                        com.webtoapp.data.model.SwipeRefreshZone.TOP_EDGE
                                                    } else {
                                                        com.webtoapp.data.model.SwipeRefreshZone.ANYWHERE
                                                    }
                                                )
                                            )
                                        }
                                    )
                                }
                            }

                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.overscrollEffectSetting,
                                subtitle = Strings.overscrollEffectSettingHint.ifDescriptionsShown(),
                                checked = config.overscrollEffectEnabled,
                                onCheckedChange = { onConfigChange(config.copy(overscrollEffectEnabled = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.externalLinksSetting,
                                subtitle = Strings.externalLinksSettingHint.ifDescriptionsShown(),
                                checked = config.openExternalLinks && !config.openTappedLinksInBrowser,
                                onCheckedChange = {
                                    onConfigChange(config.copy(openExternalLinks = it, openTappedLinksInBrowser = false))
                                }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.openTappedLinksInBrowser,
                                subtitle = Strings.openTappedLinksInBrowserHint.ifDescriptionsShown(),
                                checked = config.openTappedLinksInBrowser,
                                onCheckedChange = {
                                    onConfigChange(config.copy(openTappedLinksInBrowser = it, openExternalLinks = false))
                                }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.popupBlockerSetting,
                                subtitle = Strings.popupBlockerSettingHint.ifDescriptionsShown(),
                                checked = config.popupBlockerEnabled,
                                onCheckedChange = { onConfigChange(config.copy(popupBlockerEnabled = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.showFloatingBackButtonLabel,
                                subtitle = Strings.showFloatingBackButtonHint.ifDescriptionsShown(),
                                checked = config.showFloatingBackButton,
                                onCheckedChange = { onConfigChange(config.copy(showFloatingBackButton = it)) }
                            )
                            WtaSectionDivider()
                            Text(
                                text = Strings.backButtonBehaviorLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                ).wtaSettingAnchor(Strings.backButtonBehaviorLabel)
                            )
                            AnimatedVisibility(
                                visible = LocalShowDescriptions.current,
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Text(
                                    text = Strings.backButtonBehaviorHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                WtaChip(
                                    selected = config.backButtonBehavior == com.webtoapp.data.model.WebViewConfig.BACK_GO_BACK,
                                    onClick = { onConfigChange(config.copy(backButtonBehavior = com.webtoapp.data.model.WebViewConfig.BACK_GO_BACK)) },
                                    label = Strings.backButtonGoBack,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = config.backButtonBehavior == com.webtoapp.data.model.WebViewConfig.BACK_GO_BACK_EXIT,
                                    onClick = { onConfigChange(config.copy(backButtonBehavior = com.webtoapp.data.model.WebViewConfig.BACK_GO_BACK_EXIT)) },
                                    label = Strings.backButtonExitAtRoot,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = config.backButtonBehavior == com.webtoapp.data.model.WebViewConfig.BACK_EXIT,
                                    onClick = { onConfigChange(config.copy(backButtonBehavior = com.webtoapp.data.model.WebViewConfig.BACK_EXIT)) },
                                    label = Strings.backButtonExitApp,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = config.backButtonBehavior == com.webtoapp.data.model.WebViewConfig.BACK_JS,
                                    onClick = { onConfigChange(config.copy(backButtonBehavior = com.webtoapp.data.model.WebViewConfig.BACK_JS)) },
                                    label = Strings.backButtonRunJs,
                                    showSelectedCheck = false
                                )
                            }
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.forwardVolumeKeysLabel,
                                subtitle = Strings.forwardVolumeKeysHint.ifDescriptionsShown(),
                                checked = config.forwardVolumeKeys,
                                onCheckedChange = { onConfigChange(config.copy(forwardVolumeKeys = it)) }
                            )
                            AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.forwardVolumeKeysLabel, config.forwardVolumeKeys),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column {
                                    WtaSectionDivider()
                                    WtaToggleRow(
                                        title = Strings.consumeVolumeKeysLabel,
                                        subtitle = Strings.consumeVolumeKeysHint.ifDescriptionsShown(),
                                        checked = config.consumeVolumeKeys,
                                        onCheckedChange = { onConfigChange(config.copy(consumeVolumeKeys = it)) }
                                    )
                                }
                            }
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.autoRefreshSettingLabel,
                                checked = config.autoRefreshEnabled,
                                onCheckedChange = { onConfigChange(config.copy(autoRefreshEnabled = it)) }
                            )

                            AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.autoRefreshSettingLabel, config.autoRefreshEnabled),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column {
                                    WtaSectionDivider()
                                    WtaSliderRow(
                                        title = Strings.autoRefreshIntervalLabel,
                                        value = config.autoRefreshIntervalSec.toFloat(),
                                        onValueChange = { onConfigChange(config.copy(autoRefreshIntervalSec = it.toInt())) },
                                        valueLabel = Strings.autoRefreshIntervalValue(config.autoRefreshIntervalSec),
                                        valueRange = 5f..600f
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = WtaSpacing.RowHorizontal),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf(30, 60, 120, 300).forEach { sec ->
                                            WtaChip(
                                                selected = config.autoRefreshIntervalSec == sec,
                                                onClick = { onConfigChange(config.copy(autoRefreshIntervalSec = sec)) },
                                                label = Strings.autoRefreshIntervalValue(sec),
                                                showSelectedCheck = false
                                            )
                                        }
                                    }
                                    WtaSectionDivider()
                                    WtaToggleRow(
                                        title = Strings.autoRefreshShowCountdownLabel,
                                        subtitle = Strings.autoRefreshShowCountdownDesc.ifDescriptionsShown(),
                                        checked = config.autoRefreshShowCountdown,
                                        onCheckedChange = { onConfigChange(config.copy(autoRefreshShowCountdown = it)) }
                                    )
                                }
                            }
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.openDownloadedApks,
                                icon = Icons.Outlined.InstallMobile,
                                checked = config.openDownloadedApks,
                                onCheckedChange = { onConfigChange(config.copy(openDownloadedApks = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.downloadLocationAsk,
                                subtitle = Strings.downloadLocationAskHint.ifDescriptionsShown(),
                                icon = Icons.Outlined.FolderOpen,
                                checked = config.downloadLocationMode == com.webtoapp.data.model.DownloadLocationMode.ASK,
                                onCheckedChange = { enabled ->
                                    onConfigChange(
                                        config.copy(
                                            downloadLocationMode = if (enabled) {
                                                com.webtoapp.data.model.DownloadLocationMode.ASK
                                            } else if (config.downloadLocationMode == com.webtoapp.data.model.DownloadLocationMode.ASK) {
                                                com.webtoapp.data.model.DownloadLocationMode.SYSTEM_DOWNLOAD
                                            } else {
                                                config.downloadLocationMode
                                            }
                                        )
                                    )
                                }
                            )
                        }
                    }

                    WtaSection(
                        title = Strings.sectionOfflineCache,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.freshSessionModeTitle,
                                subtitle = Strings.freshSessionModeDesc.ifDescriptionsShown(),
                                checked = config.clearBrowsingDataOnLaunch,
                                onCheckedChange = {
                                    onConfigChange(
                                        config.copy(
                                            clearBrowsingDataOnLaunch = it,
                                            resumeLastPageOnLaunch = !it && config.resumeLastPageOnLaunch,
                                            pwaOfflineEnabled = if (it) false else config.pwaOfflineEnabled
                                        )
                                    )
                                }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.pwaOfflineTitle,
                                subtitle = Strings.pwaOfflineSubtitle.ifDescriptionsShown(),
                                checked = config.pwaOfflineEnabled,
                                onCheckedChange = {
                                    onConfigChange(
                                        config.copy(
                                            pwaOfflineEnabled = it,
                                            clearBrowsingDataOnLaunch = if (it) false else config.clearBrowsingDataOnLaunch
                                        )
                                    )
                                }
                            )

                            AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.pwaOfflineTitle, config.pwaOfflineEnabled),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    )
                                ) {
                                    Text(
                                        text = Strings.pwaOfflineStrategyLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 4.dp).wtaSettingAnchor(Strings.pwaOfflineStrategyLabel)
                                    )

                                    val strategies = listOf(
                                        "NETWORK_FIRST" to Strings.pwaStrategyNetworkFirst,
                                        "CACHE_FIRST" to Strings.pwaStrategyCacheFirst,
                                        "STALE_WHILE_REVALIDATE" to Strings.pwaStrategyStaleWhileRevalidate
                                    )

                                    strategies.forEach { (value, label) ->
                                        WtaSelectableRow(
                                            title = label,
                                            selected = config.pwaOfflineStrategy == value,
                                            onClick = { onConfigChange(config.copy(pwaOfflineStrategy = value)) }
                                        )
                                    }
                                }
                            }

                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.staticAssetPackTitle,
                                subtitle = Strings.staticAssetPackSubtitle.ifDescriptionsShown(),
                                checked = config.staticAssetPackEnabled,
                                onCheckedChange = { onConfigChange(config.copy(staticAssetPackEnabled = it)) }
                            )

                            AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.staticAssetPackTitle, config.staticAssetPackEnabled),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    )
                                ) {
                                    Text(
                                        text = "${Strings.staticAssetPackMaxAgeLabel}: ${config.staticAssetPackMaxAgeDays}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                    Slider(
                                        value = config.staticAssetPackMaxAgeDays.toFloat(),
                                        onValueChange = {
                                            onConfigChange(config.copy(staticAssetPackMaxAgeDays = it.toInt()))
                                        },
                                        valueRange = 0f..90f,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    WtaToggleRow(
                                        title = Strings.staticAssetPackIncludeImagesTitle,
                                        checked = config.staticAssetPackIncludeImages,
                                        onCheckedChange = {
                                            onConfigChange(config.copy(staticAssetPackIncludeImages = it))
                                        }
                                    )
                                    WtaToggleRow(
                                        title = Strings.staticAssetPackIncludeCdnTitle,
                                        checked = config.staticAssetPackIncludeCdn,
                                        onCheckedChange = {
                                            onConfigChange(config.copy(staticAssetPackIncludeCdn = it))
                                        }
                                    )
                                }
                            }
                        }

                        ErrorPageConfigCard(
                            config = config.errorPageConfig,
                            onConfigChange = { onConfigChange(config.copy(errorPageConfig = it)) }
                        )
                    }

                    WtaSection(
                        title = Strings.sectionNetworkAccess,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                )
                        ) {
                                Text(
                                    text = Strings.proxyModeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 4.dp).wtaSettingAnchor(Strings.proxyModeLabel)
                                )

                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val proxyModes = listOf(
                                        "NONE" to Strings.proxyModeNone,
                                        "STATIC" to Strings.proxyModeStatic,
                                        "PAC" to Strings.proxyModePac
                                    )
                                    proxyModes.forEach { (mode, label) ->
                                        WtaChip(
                                            selected = config.proxyMode == mode,
                                            onClick = { onConfigChange(config.copy(proxyMode = mode)) },
                                            label = label,
                                            showSelectedCheck = false
                                        )
                                    }
                                }
                            }

                        AnimatedVisibility(
                            visible = config.proxyMode == "STATIC" || wtaSettingRequested(Strings.proxyTypeLabel) ||
                                (config.proxyMode == "NONE" && wtaSettingRequested(Strings.proxyBypassLabel)),
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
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
                                        text = Strings.proxyTypeLabel,
                                        modifier = Modifier.wtaSettingAnchor(Strings.proxyTypeLabel),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    @OptIn(ExperimentalLayoutApi::class)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("HTTP", "HTTPS", "SOCKS5").forEach { type ->
                                            WtaChip(
                                                selected = config.proxyType == type,
                                                onClick = { onConfigChange(config.copy(proxyType = type)) },
                                                label = type,
                                                showSelectedCheck = false
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PremiumTextField(
                                            value = config.proxyHost,
                                            onValueChange = { onConfigChange(config.copy(proxyHost = it.trim())) },
                                            modifier = Modifier.weight(1f),
                                            label = { Text(Strings.proxyHostLabel, modifier = Modifier.wtaSettingAnchor(Strings.proxyHostLabel)) },
                                            placeholder = { Text(Strings.proxyHostHint) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall
                                        )
                                        PremiumTextField(
                                            value = if (config.proxyPort > 0) config.proxyPort.toString() else "",
                                            onValueChange = { input ->
                                                val port = input.filter { it.isDigit() }.take(5).toIntOrNull() ?: 0
                                                onConfigChange(config.copy(proxyPort = port))
                                            },
                                            modifier = Modifier.width(100.dp),
                                            label = { Text(Strings.proxyPortLabel, modifier = Modifier.wtaSettingAnchor(Strings.proxyPortLabel)) },
                                            placeholder = { Text(Strings.proxyPortHint) },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = config.proxyType == "SOCKS5" || config.proxyType == "HTTPS" ||
                                            wtaSettingRequested(Strings.proxyAuthLabel),
                                        enter = CardExpandTransition,
                                        exit = CardCollapseTransition
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                                            Text(
                                                text = Strings.proxyAuthLabel,
                                                modifier = Modifier.wtaSettingAnchor(Strings.proxyAuthLabel),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                PremiumTextField(
                                                    value = config.proxyUsername,
                                                    onValueChange = { onConfigChange(config.copy(proxyUsername = it.trim())) },
                                                    modifier = Modifier.weight(1f),
                                                    label = { Text(Strings.proxyUsernameLabel, modifier = Modifier.wtaSettingAnchor(Strings.proxyUsernameLabel)) },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodySmall
                                                )
                                                PremiumTextField(
                                                    value = config.proxyPassword,
                                                    onValueChange = { onConfigChange(config.copy(proxyPassword = it)) },
                                                    modifier = Modifier.weight(1f),
                                                    label = { Text(Strings.proxyPasswordLabel, modifier = Modifier.wtaSettingAnchor(Strings.proxyPasswordLabel)) },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }

                                    var bypassText by remember(config.proxyBypassRules) {
                                        mutableStateOf(config.proxyBypassRules.joinToString("\n"))
                                    }
                                    Text(
                                        text = Strings.proxyBypassLabel,
                                        modifier = Modifier.wtaSettingAnchor(Strings.proxyBypassLabel),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = Strings.proxyBypassHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PremiumTextField(
                                        value = bypassText,
                                        onValueChange = { newText ->
                                            bypassText = newText
                                            val rules = newText.split("\n")
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                            onConfigChange(config.copy(proxyBypassRules = rules))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("*.local\n192.168.0.0/16") },
                                        minLines = 2,
                                        maxLines = 4,
                                        textStyle = MaterialTheme.typography.bodySmall
                                    )
                                }
                        }

                        AnimatedVisibility(
                            visible = config.proxyMode == "PAC" || wtaSettingRequested(Strings.pacUrlLabel),
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    ),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                            ) {
                                    PremiumTextField(
                                        value = config.pacUrl,
                                        onValueChange = { onConfigChange(config.copy(pacUrl = it.trim())) },
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text(Strings.pacUrlLabel, modifier = Modifier.wtaSettingAnchor(Strings.pacUrlLabel)) },
                                        placeholder = { Text(Strings.pacUrlHint) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall
                                    )

                                    var pacBypassText by remember(config.proxyBypassRules) {
                                        mutableStateOf(config.proxyBypassRules.joinToString("\n"))
                                    }
                                    Text(
                                        text = Strings.proxyBypassLabel,
                                        modifier = Modifier.wtaSettingAnchor(Strings.proxyBypassLabel),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = Strings.proxyBypassHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PremiumTextField(
                                        value = pacBypassText,
                                        onValueChange = { newText ->
                                            pacBypassText = newText
                                            val rules = newText.split("\n")
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                            onConfigChange(config.copy(proxyBypassRules = rules))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("*.local\n192.168.0.0/16") },
                                        minLines = 2,
                                        maxLines = 4,
                                        textStyle = MaterialTheme.typography.bodySmall
                                    )
                                }
                        }

                        var hostsMappingsText by remember(config.hostsMappings) {
                            mutableStateOf(
                                config.hostsMappings.joinToString("\n") { "${it.ip} ${it.host}" }
                            )
                        }
                        val parsedHostsMappings = remember(hostsMappingsText) {
                            parseHostsMappingsInput(hostsMappingsText)
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.hostsMappingTitle,
                                subtitle = when {
                                    config.proxyMode != "NONE" -> Strings.hostsMappingProxyConflict
                                    parsedHostsMappings.isNotEmpty() -> Strings.hostsMappingParsedCount(parsedHostsMappings.size)
                                    else -> Strings.hostsMappingSubtitle
                                },
                                icon = Icons.Outlined.Route,
                                checked = config.hostsMappingEnabled,
                                enabled = config.proxyMode == "NONE",
                                onCheckedChange = { enabled ->
                                    onConfigChange(config.copy(hostsMappingEnabled = enabled))
                                }
                            )

                            AnimatedVisibility(
                                visible = config.hostsMappingEnabled || hostsMappingsText.isNotBlank(),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                                ) {
                                    Text(
                                        text = Strings.hostsMappingDescription,
                                        modifier = Modifier.wtaSettingAnchor(Strings.hostsMappingDescription),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = Strings.hostsMappingHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    PremiumTextField(
                                        value = hostsMappingsText,
                                        onValueChange = { newText ->
                                            hostsMappingsText = newText
                                            onConfigChange(config.copy(hostsMappings = parseHostsMappingsInput(newText)))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("1.2.3.4 example.com\n203.0.113.10 api.example.com") },
                                        minLines = 4,
                                        maxLines = 8,
                                        textStyle = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = Strings.hostsMappingWarning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.tlsFingerprintTitle,
                                subtitle = Strings.tlsFingerprintDescription.ifDescriptionsShown(),
                                icon = Icons.Outlined.Security,
                                checked = config.tlsFingerprintEnabled,
                                onCheckedChange = { onConfigChange(config.copy(tlsFingerprintEnabled = it)) }
                            )

                            AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.tlsFingerprintTitle, config.tlsFingerprintEnabled),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                                ) {
                                    WtaSectionDivider()

                                    Text(
                                        text = Strings.tlsFingerprintTemplateLabel,
                                        modifier = Modifier.wtaSettingAnchor(Strings.tlsFingerprintTemplateLabel),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val templates = listOf(
                                            "CHROME_131" to "Chrome 131",
                                            "FIREFOX_133" to "Firefox 133",
                                            "SAFARI_18" to "Safari 18",
                                            "CUSTOM" to "Custom"
                                        )
                                        templates.forEach { (id, label) ->
                                            WtaChip(
                                                selected = config.tlsFingerprintTemplate == id,
                                                onClick = { onConfigChange(config.copy(tlsFingerprintTemplate = id)) },
                                                label = label,
                                                showSelectedCheck = false
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = config.tlsFingerprintTemplate == "CUSTOM" ||
                                            wtaSettingRequested(Strings.tlsFingerprintCustomCiphersLabel),
                                        enter = CardExpandTransition,
                                        exit = CardCollapseTransition
                                    ) {
                                        var customCiphersText by remember(config.tlsFingerprintCustomCiphers) {
                                            mutableStateOf(config.tlsFingerprintCustomCiphers.joinToString("\n"))
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                                            Text(
                                                text = Strings.tlsFingerprintCustomCiphersLabel,
                                                modifier = Modifier.wtaSettingAnchor(Strings.tlsFingerprintCustomCiphersLabel),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            PremiumTextField(
                                                value = customCiphersText,
                                                onValueChange = { newText ->
                                                    customCiphersText = newText
                                                    val parsed = newText.lineSequence()
                                                        .map { it.trim() }
                                                        .filter { it.isNotBlank() }
                                                        .toList()
                                                    onConfigChange(config.copy(tlsFingerprintCustomCiphers = parsed))
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                placeholder = { Text(Strings.tlsFingerprintCustomCiphersHint) },
                                                textStyle = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }

                                    Text(
                                        text = Strings.tlsFingerprintGeckoWarning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )

                                    WtaToggleRow(
                                        title = Strings.forceHttp3Title,
                                        subtitle = Strings.forceHttp3Description.ifDescriptionsShown(),
                                        icon = Icons.Outlined.Bolt,
                                        checked = config.forceHttp3,
                                        onCheckedChange = { onConfigChange(config.copy(forceHttp3 = it)) }
                                    )

                                    AnimatedVisibility(
                                        visible = config.forceHttp3,
                                        enter = CardExpandTransition,
                                        exit = CardCollapseTransition
                                    ) {
                                        Text(
                                            text = Strings.forceHttp3Note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (config.proxyMode == "STATIC" &&
                                        (config.proxyType == "SOCKS5" || config.proxyType == "SOCKS")) {
                                        Text(
                                            text = Strings.tlsFingerprintProxyIntegration,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    WtaSection(
                        title = Strings.sectionDeveloper,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        KeyboardAdjustModeCard(
                            mode = config.keyboardAdjustMode,
                            onModeChange = { onConfigChange(config.copy(keyboardAdjustMode = it)) }
                        )

                        UserScriptsSection(
                            scripts = config.injectScripts,
                            onScriptsChange = { onConfigChange(config.copy(injectScripts = it)) },
                            useCard = false
                        )
                    }
                }
            }
        }
    }
}

private fun parseHostsMappingsInput(text: String): List<HostMappingEntry> {
    val mappings = linkedMapOf<String, String>()
    text.lineSequence().forEach { rawLine ->
        val line = rawLine.substringBefore('#').trim()
        if (line.isBlank()) return@forEach
        val parts = line.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (parts.size < 2) return@forEach

        val first = normalizeIpv4(parts.first())
        val last = normalizeIpv4(parts.last())
        val pair = when {
            first != null -> parts.drop(1).firstOrNull()?.let { host -> host to first }
            last != null -> parts.firstOrNull()?.let { host -> host to last }
            else -> null
        } ?: return@forEach

        val host = normalizeHostMappingHost(pair.first) ?: return@forEach
        mappings[host] = pair.second
    }
    return mappings.map { HostMappingEntry(host = it.key, ip = it.value) }
}

private fun normalizeHostMappingHost(raw: String): String? {
    val host = raw.trim().trim('.').lowercase()
    if (host.isBlank()) return null
    if (!host.contains('.')) return null
    if (host.any { it.isWhitespace() || it == ':' || it == '/' }) return null
    return host
}

private fun normalizeIpv4(raw: String): String? {
    val parts = raw.trim().split('.')
    if (parts.size != 4) return null
    val normalized = parts.map { it.toIntOrNull() ?: return null }
    if (normalized.any { it !in 0..255 }) return null
    return normalized.joinToString(".")
}

@Composable
fun ApkExportSettingsCard(
    config: ApkExportConfig,
    onConfigChange: (ApkExportConfig) -> Unit,
    clientCertificateAuthEnabled: Boolean,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit,
    onOpenPermissionConfig: (() -> Unit)? = null,
    canOverrideTargetSdk: Boolean = false,
    supportsNativeLaunchScene: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)) {

        ApkExportSection(
            config = config,
            onConfigChange = onConfigChange,
            clientCertificateAuthEnabled = clientCertificateAuthEnabled,
            onClientCertificateAuthEnabledChange = onClientCertificateAuthEnabledChange,
            onOpenPermissionConfig = onOpenPermissionConfig,
            canOverrideTargetSdk = canOverrideTargetSdk,
            supportsNativeLaunchScene = supportsNativeLaunchScene
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ViewportModeSelector(
    config: WebViewConfig,
    onConfigChange: (WebViewConfig) -> Unit
) {
    Column(
        modifier = Modifier.padding(
            horizontal = WtaSpacing.RowHorizontal,
            vertical = WtaSpacing.ContentGap
        ),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
    ) {
        Text(
            text = Strings.viewportModeTitle,
            modifier = Modifier.wtaSettingAnchor(Strings.viewportModeTitle),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        AnimatedVisibility(
            visible = LocalShowDescriptions.current,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Text(
                text = Strings.viewportModeDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

            val viewportOptions = listOf(
                ViewportMode.DEFAULT to Pair(Strings.viewportModeDefault, Icons.Outlined.Web),
                ViewportMode.FIT_SCREEN to Pair(Strings.viewportModeFitScreen, Icons.Outlined.Fullscreen),
                ViewportMode.DESKTOP to Pair(Strings.viewportModeDesktop, Icons.Outlined.DesktopWindows),
                ViewportMode.CUSTOM to Pair(Strings.viewportModeCustom, Icons.Outlined.Tune)
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                viewportOptions.forEach { (mode, pair) ->
                    val (label, icon) = pair
                    val selected = config.viewportMode == mode
                    WtaChip(
                        selected = selected,
                        onClick = { onConfigChange(config.copy(viewportMode = mode)) },
                        label = label,
                        leadingIcon = if (selected) icon else null,
                        showSelectedCheck = false
                    )
                }
            }

            AnimatedVisibility(
                visible = config.viewportMode == ViewportMode.CUSTOM || wtaSettingRequested(Strings.viewportCustomWidth),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                    Text(
                        text = Strings.viewportCustomWidthPresets,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val presets = listOf(
                        320 to "Mobile S",
                        375 to "Mobile",
                        414 to "Mobile L",
                        768 to "Tablet",
                        1024 to "iPad Pro",
                        1280 to "Laptop",
                        1920 to "Desktop"
                    )
                    val currentWidth = config.customViewportWidth.coerceIn(0, 3840)
                    val displayWidth = if (currentWidth == 0) 0 else currentWidth

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
                    ) {
                        presets.forEach { (px, label) ->
                            val isSelected = displayWidth == px
                            WtaChip(
                                selected = isSelected,
                                onClick = {
                                    onConfigChange(config.copy(customViewportWidth = px))
                                },
                                label = "$label ($px)",
                                showSelectedCheck = false
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                    OutlinedTextField(
                        value = if (displayWidth == 0) "" else displayWidth.toString(),
                        onValueChange = { input ->
                            val width = input.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
                            val clamped = width.coerceIn(0, 3840)
                            onConfigChange(config.copy(customViewportWidth = clamped))
                        },
                        label = { Text(Strings.viewportCustomWidth, modifier = Modifier.wtaSettingAnchor(Strings.viewportCustomWidth)) },
                        placeholder = { Text("320-3840") },
                        suffix = { Text("px") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                        ),
                        supportingText = {
                            Text(
                                if (displayWidth in 1..3840) "${Strings.viewportCustomWidth}: ${displayWidth}px"
                                else Strings.viewportCustomWidthHint
                            )
                        },
                        isError = displayWidth > 0 && (displayWidth < 320 || displayWidth > 3840),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun UserAgentControls(
    config: WebViewConfig,
    onConfigChange: (WebViewConfig) -> Unit
) {
    val isCustom = config.userAgentMode == UserAgentMode.CUSTOM
    val flavor = config.kernelFlavor
    val isEnabled = isCustom || flavor != com.webtoapp.core.kernel.KernelFlavor.SYSTEM_DEFAULT

    val currentUa = when {
        isCustom -> config.customUserAgent
        flavor != com.webtoapp.core.kernel.KernelFlavor.SYSTEM_DEFAULT -> flavor.profile.userAgent
        else -> null
    }

    fun selectFlavor(choice: com.webtoapp.core.kernel.KernelFlavor) {
        onConfigChange(
            config.copy(
                kernelFlavor = choice,
                userAgentMode = UserAgentMode.DEFAULT,
                desktopMode = choice.isDesktop,
                enableKernelDisguise = if (choice == com.webtoapp.core.kernel.KernelFlavor.SYSTEM_DEFAULT) {
                    config.enableKernelDisguise
                } else {
                    true
                }
            )
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)) {
        Text(
            text = Strings.userAgentMode,
            modifier = Modifier.wtaSettingAnchor(Strings.userAgentMode),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )

        AnimatedVisibility(
            visible = LocalShowDescriptions.current,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            WtaStatusBanner(
                message = Strings.bypassWebViewDetection,
                tone = WtaStatusTone.Info
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Text(
                text = Strings.mobileVersion,
                modifier = Modifier.wtaSettingAnchor(Strings.mobileVersion),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                listOf(
                    com.webtoapp.core.kernel.KernelFlavor.SYSTEM_DEFAULT to Strings.userAgentDefault,
                    com.webtoapp.core.kernel.KernelFlavor.BLINK_CHROME to "Chrome",
                    com.webtoapp.core.kernel.KernelFlavor.BLINK_EDGE to "Edge",
                    com.webtoapp.core.kernel.KernelFlavor.BLINK_SAMSUNG to "Samsung",
                    com.webtoapp.core.kernel.KernelFlavor.GECKO_FIREFOX to "Firefox",
                    com.webtoapp.core.kernel.KernelFlavor.WEBKIT_SAFARI to "Safari"
                ).forEach { (candidate, name) ->
                    WtaChip(
                        selected = !isCustom && flavor == candidate,
                        onClick = { selectFlavor(candidate) },
                        label = name,
                        showSelectedCheck = false
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
            Text(
                text = Strings.desktopVersion,
                modifier = Modifier.wtaSettingAnchor(Strings.desktopVersion),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                listOf(
                    com.webtoapp.core.kernel.KernelFlavor.BLINK_CHROME_DESKTOP to "Chrome",
                    com.webtoapp.core.kernel.KernelFlavor.BLINK_EDGE_DESKTOP to "Edge",
                    com.webtoapp.core.kernel.KernelFlavor.GECKO_FIREFOX_DESKTOP to "Firefox",
                    com.webtoapp.core.kernel.KernelFlavor.WEBKIT_SAFARI_DESKTOP to "Safari"
                ).forEach { (candidate, name) ->
                    WtaChip(
                        selected = !isCustom && flavor == candidate,
                        onClick = { selectFlavor(candidate) },
                        label = name,
                        showSelectedCheck = false
                    )
                }
            }
        }

        WtaChip(
            selected = isCustom,
            onClick = {
                onConfigChange(
                    config.copy(
                        userAgentMode = UserAgentMode.CUSTOM,
                        kernelFlavor = com.webtoapp.core.kernel.KernelFlavor.SYSTEM_DEFAULT,
                        enableKernelDisguise = false
                    )
                )
            },
            label = Strings.userAgentCustom,
            leadingIcon = Icons.Outlined.Edit,
            showSelectedCheck = false
        )

        AnimatedVisibility(
            visible = isCustom,
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            PremiumTextField(
                value = config.customUserAgent ?: "",
                onValueChange = { onConfigChange(config.copy(customUserAgent = it.ifBlank { null })) },
                label = { Text("User-Agent") },
                placeholder = { Text(Strings.userAgentCustomHint) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                minLines = 2,
                maxLines = 4
            )
        }

        WtaToggleRow(
            title = Strings.desktopModeLabel,
            checked = config.desktopMode,
            onCheckedChange = { onConfigChange(config.copy(desktopMode = it)) }
        )

        AnimatedVisibility(
            visible = isEnabled && !isCustom && !currentUa.isNullOrBlank(),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            WtaStatusBanner(
                title = Strings.currentUserAgent,
                message = currentUa ?: "",
                tone = WtaStatusTone.Info
            )
        }
    }
}

@Composable
fun BrowserToolbarCard(
    enabled: Boolean,
    webViewConfig: WebViewConfig = WebViewConfig(),
    onEnabledChange: (Boolean) -> Unit,
    onWebViewConfigChange: (WebViewConfig) -> Unit = {}
) {
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.WebAsset,
            title = Strings.browserToolbarLabel,
            checked = enabled,
            onCheckedChange = onEnabledChange
        )

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.browserToolbarLabel, enabled),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column {
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowTitleLabel,
                    subtitle = Strings.toolbarShowTitleHint.ifDescriptionsShown(),
                    checked = webViewConfig.toolbarShowTitle,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowTitle = it))
                    }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowUrlLabel,
                    subtitle = Strings.toolbarShowUrlHint.ifDescriptionsShown(),
                    checked = webViewConfig.toolbarShowUrl,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowUrl = it))
                    }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowBackLabel,
                    checked = webViewConfig.toolbarShowBack,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowBack = it))
                    }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowForwardLabel,
                    checked = webViewConfig.toolbarShowForward,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowForward = it))
                    }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowRefreshLabel,
                    checked = webViewConfig.toolbarShowRefresh,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowRefresh = it))
                    }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowConsoleLabel,
                    checked = webViewConfig.toolbarShowConsole,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowConsole = it))
                    }
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.toolbarShowFindLabel,
                    checked = webViewConfig.toolbarShowFind,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(toolbarShowFind = it))
                    }
                )
            }
        }
    }
}

@Composable
fun FullscreenModeCard(
    enabled: Boolean,
    showStatusBar: Boolean = false,
    showNavigationBar: Boolean = false,
    webViewConfig: WebViewConfig = WebViewConfig(),
    onEnabledChange: (Boolean) -> Unit,
    onShowStatusBarChange: (Boolean) -> Unit = {},
    onShowNavigationBarChange: (Boolean) -> Unit = {},
    onWebViewConfigChange: (WebViewConfig) -> Unit = {}
) {
    var statusBarConfigExpanded by rememberWtaSettingExpansion(Strings.statusBarCustomizeLabel)
    var perSidePaddingExpanded by rememberWtaSettingExpansion(Strings.fullscreenPaddingPerSide)
    var statusBarModeTab by remember { mutableStateOf(0) }

    WtaSettingCard {
        WtaToggleRow(
                icon = Icons.Outlined.Fullscreen,
                title = Strings.fullscreenMode,
                checked = enabled,
                onCheckedChange = onEnabledChange
        )

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.fullscreenMode, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
              Column {
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.showStatusBar,
                    subtitle = Strings.showStatusBarHint.ifDescriptionsShown(),
                    checked = showStatusBar,
                    onCheckedChange = onShowStatusBarChange
                )
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.showNavigationBar,
                    subtitle = Strings.showNavigationBarHint.ifDescriptionsShown(),
                    checked = showNavigationBar,
                    onCheckedChange = onShowNavigationBarChange
                )

                WtaSectionDivider()
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    )
                ) {
                    Text(
                        text = Strings.displayCutoutModeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    val cutoutModes = listOf(
                        Triple(DisplayCutoutMode.SHORT_EDGES, Strings.displayCutoutModeShortEdges, Strings.displayCutoutModeShortEdgesDesc),
                        Triple(DisplayCutoutMode.DEFAULT, Strings.displayCutoutModeDefault, Strings.displayCutoutModeDefaultDesc),
                        Triple(DisplayCutoutMode.NEVER, Strings.displayCutoutModeNever, Strings.displayCutoutModeNeverDesc)
                    )
                    cutoutModes.forEach { (mode, label, desc) ->
                        WtaSelectableRow(
                            title = label,
                            subtitle = desc.ifDescriptionsShown(),
                            selected = webViewConfig.displayCutoutMode == mode,
                            onClick = {
                                onWebViewConfigChange(webViewConfig.copy(displayCutoutMode = mode))
                            }
                        )
                    }
                }

                WtaSectionDivider()
                WtaSliderRow(
                    title = Strings.fullscreenContentPadding,
                    subtitle = Strings.fullscreenContentPaddingHint.ifDescriptionsShown(),
                    value = webViewConfig.fullscreenContentPaddingDp.toFloat(),
                    onValueChange = {
                        onWebViewConfigChange(
                            webViewConfig.copy(fullscreenContentPaddingDp = it.toInt())
                        )
                    },
                    valueLabel = "${webViewConfig.fullscreenContentPaddingDp}dp",
                    valueRange = 0f..48f,
                    presets = listOf("0dp" to 0f, "8dp" to 8f, "16dp" to 16f, "24dp" to 24f)
                )

                WtaSectionDivider()
                WtaChoiceRow(
                    title = Strings.fullscreenPaddingPerSide,
                    icon = Icons.Outlined.Padding,
                    value = if (perSidePaddingExpanded) Strings.collapse else Strings.expand,
                    isExpanded = perSidePaddingExpanded,
                    onClick = { perSidePaddingExpanded = !perSidePaddingExpanded }
                )
                AnimatedVisibility(
                    visible = perSidePaddingExpanded,
                    enter = CardExpandTransition,
                    exit = CardCollapseTransition
                ) {
                    Column {
                        val uniform = webViewConfig.fullscreenContentPaddingDp
                        WtaSliderRow(
                            title = Strings.paddingSideTop,
                            value = (webViewConfig.fullscreenContentPaddingTopDp ?: uniform).toFloat(),
                            onValueChange = {
                                onWebViewConfigChange(
                                    webViewConfig.copy(fullscreenContentPaddingTopDp = it.toInt())
                                )
                            },
                            valueLabel = "${webViewConfig.fullscreenContentPaddingTopDp ?: uniform}dp",
                            valueRange = 0f..48f
                        )
                        WtaSliderRow(
                            title = Strings.paddingSideBottom,
                            value = (webViewConfig.fullscreenContentPaddingBottomDp ?: uniform).toFloat(),
                            onValueChange = {
                                onWebViewConfigChange(
                                    webViewConfig.copy(fullscreenContentPaddingBottomDp = it.toInt())
                                )
                            },
                            valueLabel = "${webViewConfig.fullscreenContentPaddingBottomDp ?: uniform}dp",
                            valueRange = 0f..48f
                        )
                        WtaSliderRow(
                            title = Strings.paddingSideLeft,
                            value = (webViewConfig.fullscreenContentPaddingStartDp ?: uniform).toFloat(),
                            onValueChange = {
                                onWebViewConfigChange(
                                    webViewConfig.copy(fullscreenContentPaddingStartDp = it.toInt())
                                )
                            },
                            valueLabel = "${webViewConfig.fullscreenContentPaddingStartDp ?: uniform}dp",
                            valueRange = 0f..48f
                        )
                        WtaSliderRow(
                            title = Strings.paddingSideRight,
                            value = (webViewConfig.fullscreenContentPaddingEndDp ?: uniform).toFloat(),
                            onValueChange = {
                                onWebViewConfigChange(
                                    webViewConfig.copy(fullscreenContentPaddingEndDp = it.toInt())
                                )
                            },
                            valueLabel = "${webViewConfig.fullscreenContentPaddingEndDp ?: uniform}dp",
                            valueRange = 0f..48f
                        )
                    }
                }

                AnimatedVisibility(
                    visible = wtaSettingChildrenVisible(Strings.showStatusBar, showStatusBar),
                    enter = CardExpandTransition,
                    exit = CardCollapseTransition
                ) {
                    Column {
                        WtaSectionDivider()

                        WtaChoiceRow(
                            title = Strings.statusBarCustomizeLabel,
                            icon = Icons.Outlined.Tune,
                            value = if (statusBarConfigExpanded) Strings.collapse else Strings.expand,
                            isExpanded = statusBarConfigExpanded,
                            onClick = { statusBarConfigExpanded = !statusBarConfigExpanded }
                        )

                        AnimatedVisibility(
                            visible = statusBarConfigExpanded,
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = WtaSpacing.RowHorizontal,
                                    vertical = WtaSpacing.ContentGap
                                ),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                                ) {
                                    WtaChip(
                                        selected = statusBarModeTab == 0,
                                        onClick = { statusBarModeTab = 0 },
                                        label = Strings.statusBarLightModeLabel,
                                        modifier = Modifier.weight(1f),
                                        showSelectedCheck = false
                                    )
                                    WtaChip(
                                        selected = statusBarModeTab == 1,
                                        onClick = { statusBarModeTab = 1 },
                                        label = Strings.statusBarDarkModeLabel,
                                        modifier = Modifier.weight(1f),
                                        showSelectedCheck = false
                                    )
                                }
                                if (statusBarModeTab == 0) {
                                    StatusBarConfigCard(
                                        config = webViewConfig,
                                        onConfigChange = onWebViewConfigChange
                                    )
                                } else {

                                    StatusBarConfigCard(
                                        config = webViewConfig.copy(
                                            statusBarColorMode = webViewConfig.statusBarColorModeDark,
                                            statusBarColor = webViewConfig.statusBarColorDark,
                                            statusBarDarkIcons = webViewConfig.statusBarDarkIconsDark,
                                            statusBarBackgroundType = webViewConfig.statusBarBackgroundTypeDark,
                                            statusBarBackgroundImage = webViewConfig.statusBarBackgroundImageDark,
                                            statusBarBackgroundAlpha = webViewConfig.statusBarBackgroundAlphaDark
                                        ),
                                        onConfigChange = { newConfig ->
                                            onWebViewConfigChange(
                                                webViewConfig.copy(
                                                    statusBarColorModeDark = newConfig.statusBarColorMode,
                                                    statusBarColorDark = newConfig.statusBarColor,
                                                    statusBarDarkIconsDark = newConfig.statusBarDarkIcons,
                                                    statusBarBackgroundTypeDark = newConfig.statusBarBackgroundType,
                                                    statusBarBackgroundImageDark = newConfig.statusBarBackgroundImage,
                                                    statusBarBackgroundAlphaDark = newConfig.statusBarBackgroundAlpha,
                                                    statusBarHeightDp = newConfig.statusBarHeightDp
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
              }
            }
    }
}

@Composable
private fun ShareReceiveRows(
    webViewConfig: WebViewConfig,
    onWebViewConfigChange: (WebViewConfig) -> Unit
) {
    var deliveryModeExpanded by rememberWtaSettingExpansion(Strings.receiveShareDeliveryMode)

    val receiveImages = webViewConfig.receiveShareImages
    val receiveText = webViewConfig.receiveShareText
    val enabled = receiveImages || receiveText
    val deliveryMode = webViewConfig.shareDeliveryMode

    Column {
        WtaToggleRow(
            icon = Icons.Outlined.Share,
            title = Strings.receiveShare,
            subtitle = Strings.receiveShareHint.ifDescriptionsShown(),
            checked = enabled,
            onCheckedChange = { on ->
                onWebViewConfigChange(
                    webViewConfig.copy(
                        receiveShareImages = on,
                        receiveShareText = if (on) receiveText else false
                    )
                )
            }
        )

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.receiveShare, enabled),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column {
                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.receiveShareImages,
                    subtitle = Strings.receiveShareImagesHint.ifDescriptionsShown(),
                    checked = receiveImages,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(receiveShareImages = it))
                    }
                )

                WtaSectionDivider()
                WtaToggleRow(
                    title = Strings.receiveShareText,
                    subtitle = Strings.receiveShareTextHint.ifDescriptionsShown(),
                    checked = receiveText,
                    onCheckedChange = {
                        onWebViewConfigChange(webViewConfig.copy(receiveShareText = it))
                    }
                )

                WtaSectionDivider()
                WtaChoiceRow(
                    title = Strings.receiveShareDeliveryMode,
                    icon = Icons.Outlined.AltRoute,
                    value = when (deliveryMode) {
                        ShareDeliveryMode.JS_EVENT -> Strings.receiveShareModeEvent
                        ShareDeliveryMode.FILE_CHOOSER_PREFILL -> Strings.receiveShareModeChooser
                        ShareDeliveryMode.BOTH -> Strings.receiveShareModeBoth
                    },
                    isExpanded = deliveryModeExpanded,
                    onClick = { deliveryModeExpanded = !deliveryModeExpanded }
                )

                AnimatedVisibility(
                    visible = deliveryModeExpanded,
                    enter = CardExpandTransition,
                    exit = CardCollapseTransition
                ) {
                    Column(
                        modifier = Modifier.padding(
                            horizontal = WtaSpacing.RowHorizontal,
                            vertical = WtaSpacing.ContentGap
                        ),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
                    ) {
                        Text(
                            text = Strings.receiveShareDeliveryMode,
                            modifier = Modifier.wtaSettingAnchor(Strings.receiveShareDeliveryMode),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        WtaSegmentedRow(
                            options = listOf(
                                Strings.receiveShareModeEvent,
                                Strings.receiveShareModeChooser,
                                Strings.receiveShareModeBoth
                            ),
                            selectedIndex = when (deliveryMode) {
                                ShareDeliveryMode.JS_EVENT -> 0
                                ShareDeliveryMode.FILE_CHOOSER_PREFILL -> 1
                                ShareDeliveryMode.BOTH -> 2
                            },
                            onSelect = { index ->
                                onWebViewConfigChange(
                                    webViewConfig.copy(
                                        shareDeliveryMode = when (index) {
                                            0 -> ShareDeliveryMode.JS_EVENT
                                            1 -> ShareDeliveryMode.FILE_CHOOSER_PREFILL
                                            else -> ShareDeliveryMode.BOTH
                                        }
                                    )
                                )
                            }
                        )

                        Text(
                            text = when (deliveryMode) {
                                ShareDeliveryMode.JS_EVENT -> Strings.receiveShareModeEventHint
                                ShareDeliveryMode.FILE_CHOOSER_PREFILL -> Strings.receiveShareModeChooserHint
                                ShareDeliveryMode.BOTH -> Strings.receiveShareModeBothHint
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (deliveryMode != ShareDeliveryMode.JS_EVENT) {
                    WtaSectionDivider()
                    WtaToggleRow(
                        title = Strings.receiveSharePromptBeforeUse,
                        subtitle = Strings.receiveSharePromptBeforeUseHint.ifDescriptionsShown(),
                        checked = webViewConfig.sharePromptBeforeUse,
                        onCheckedChange = {
                            onWebViewConfigChange(webViewConfig.copy(sharePromptBeforeUse = it))
                        }
                    )
                    WtaSectionDivider()
                    WtaToggleRow(
                        title = Strings.receiveShareShowToast,
                        subtitle = Strings.receiveShareShowToastHint.ifDescriptionsShown(),
                        checked = webViewConfig.shareShowReceivedToast,
                        onCheckedChange = {
                            onWebViewConfigChange(webViewConfig.copy(shareShowReceivedToast = it))
                        }
                    )
                }

                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    )
                ) {
                    Text(
                        text = Strings.receiveShareCaveat,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        WtaSectionDivider()
        WtaToggleRow(
            icon = Icons.Outlined.FileOpen,
            title = Strings.openWithTitle,
            subtitle = Strings.openWithHint.ifDescriptionsShown(),
            checked = webViewConfig.openWithEnabled,
            onCheckedChange = {
                onWebViewConfigChange(webViewConfig.copy(openWithEnabled = it))
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LandscapeModeCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    orientationMode: com.webtoapp.data.model.OrientationMode = if (enabled) com.webtoapp.data.model.OrientationMode.LANDSCAPE else com.webtoapp.data.model.OrientationMode.PORTRAIT,
    onOrientationModeChange: (com.webtoapp.data.model.OrientationMode) -> Unit = { mode ->
        onEnabledChange(mode == com.webtoapp.data.model.OrientationMode.LANDSCAPE)
    }
) {
    val isCustomOrientation = orientationMode != com.webtoapp.data.model.OrientationMode.PORTRAIT
    var advancedExpanded by rememberWtaSettingExpansion(Strings.orientationAdvancedLabel,

        orientationMode in listOf(
            com.webtoapp.data.model.OrientationMode.REVERSE_PORTRAIT,
            com.webtoapp.data.model.OrientationMode.REVERSE_LANDSCAPE,
            com.webtoapp.data.model.OrientationMode.SENSOR_PORTRAIT,
            com.webtoapp.data.model.OrientationMode.SENSOR_LANDSCAPE
        )
    )

    WtaSettingCard {
        WtaToggleRow(
                icon = Icons.Outlined.ScreenRotation,
                title = Strings.orientationModeLabel,
                checked = isCustomOrientation,
                onCheckedChange = { checked ->
                    if (checked) {
                        onOrientationModeChange(com.webtoapp.data.model.OrientationMode.LANDSCAPE)
                    } else {
                        onOrientationModeChange(com.webtoapp.data.model.OrientationMode.PORTRAIT)
                    }
                }
        )

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.orientationModeLabel, isCustomOrientation),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column {
                    WtaSectionDivider()
                    Text(
                        text = Strings.orientationBasicLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(
                            start = WtaSpacing.RowHorizontal,
                            top = WtaSpacing.ContentGap,
                            bottom = WtaSpacing.ContentGap
                        ).wtaSettingAnchor(Strings.orientationBasicLabel)
                    )

                    val basicModes = listOf(
                        Triple(com.webtoapp.data.model.OrientationMode.LANDSCAPE, Icons.Outlined.StayCurrentLandscape, Strings.orientationLandscape),
                        Triple(com.webtoapp.data.model.OrientationMode.AUTO, Icons.Outlined.ScreenRotation, Strings.orientationAuto)
                    )

                    basicModes.forEach { (mode, icon, label) ->
                        OrientationModeItem(
                            icon = icon,
                            title = label,
                            subtitle = when (mode) {
                                com.webtoapp.data.model.OrientationMode.LANDSCAPE -> Strings.orientationLandscapeDesc
                                com.webtoapp.data.model.OrientationMode.AUTO -> Strings.orientationAutoDesc
                                else -> ""
                            },
                            selected = orientationMode == mode,
                            onClick = { onOrientationModeChange(mode) }
                        )
                        if (mode != basicModes.last().first) {
                            WtaSectionDivider()
                        }
                    }

                    WtaSectionDivider()
                    WtaChoiceRow(
                        title = Strings.orientationAdvancedLabel,
                        icon = Icons.Outlined.Tune,
                        value = if (advancedExpanded) Strings.collapse else Strings.expand,
                        onClick = { advancedExpanded = !advancedExpanded }
                    )

                    AnimatedVisibility(
                        visible = advancedExpanded,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        Column {
                            Text(
                                text = Strings.orientationReversedLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(
                                    start = WtaSpacing.RowHorizontal,
                                    top = WtaSpacing.ContentGap,
                                    bottom = WtaSpacing.ContentGap
                                ).wtaSettingAnchor(Strings.orientationReversedLabel)
                            )

                            OrientationModeItem(
                                icon = Icons.Outlined.StayCurrentPortrait,
                                title = Strings.orientationReversePortrait,
                                subtitle = Strings.orientationReversePortraitDesc.ifDescriptionsShown(),
                                selected = orientationMode == com.webtoapp.data.model.OrientationMode.REVERSE_PORTRAIT,
                                onClick = { onOrientationModeChange(com.webtoapp.data.model.OrientationMode.REVERSE_PORTRAIT) }
                            )
                            WtaSectionDivider()
                            OrientationModeItem(
                                icon = Icons.Outlined.StayCurrentLandscape,
                                title = Strings.orientationReverseLandscape,
                                subtitle = Strings.orientationReverseLandscapeDesc.ifDescriptionsShown(),
                                selected = orientationMode == com.webtoapp.data.model.OrientationMode.REVERSE_LANDSCAPE,
                                onClick = { onOrientationModeChange(com.webtoapp.data.model.OrientationMode.REVERSE_LANDSCAPE) }
                            )

                            WtaSectionDivider()
                            Text(
                                text = Strings.orientationSensorLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(
                                    start = WtaSpacing.RowHorizontal,
                                    top = WtaSpacing.ContentGap,
                                    bottom = WtaSpacing.ContentGap
                                ).wtaSettingAnchor(Strings.orientationSensorLabel)
                            )

                            OrientationModeItem(
                                icon = Icons.Outlined.StayCurrentPortrait,
                                title = Strings.orientationSensorPortrait,
                                subtitle = Strings.orientationSensorPortraitDesc.ifDescriptionsShown(),
                                selected = orientationMode == com.webtoapp.data.model.OrientationMode.SENSOR_PORTRAIT,
                                onClick = { onOrientationModeChange(com.webtoapp.data.model.OrientationMode.SENSOR_PORTRAIT) }
                            )
                            WtaSectionDivider()
                            OrientationModeItem(
                                icon = Icons.Outlined.StayCurrentLandscape,
                                title = Strings.orientationSensorLandscape,
                                subtitle = Strings.orientationSensorLandscapeDesc.ifDescriptionsShown(),
                                selected = orientationMode == com.webtoapp.data.model.OrientationMode.SENSOR_LANDSCAPE,
                                onClick = { onOrientationModeChange(com.webtoapp.data.model.OrientationMode.SENSOR_LANDSCAPE) }
                            )
                        }
                    }

                    val currentModeHint = when (orientationMode) {
                        com.webtoapp.data.model.OrientationMode.AUTO -> Strings.orientationAutoHint
                        com.webtoapp.data.model.OrientationMode.SENSOR_PORTRAIT -> Strings.orientationSensorPortraitHint
                        com.webtoapp.data.model.OrientationMode.SENSOR_LANDSCAPE -> Strings.orientationSensorLandscapeHint
                        else -> null
                    }

                    AnimatedVisibility(
                        visible = currentModeHint != null,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        if (currentModeHint != null) {
                            Column {
                                WtaSectionDivider()
                                WtaStatusBanner(
                                    message = currentModeHint,
                                    tone = WtaStatusTone.Info,
                                    modifier = Modifier.padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    )
                                )
                            }
                        }
                    }
                }
            }
    }
}

@Composable
private fun OrientationModeItem(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    WtaSettingRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onClick = onClick
    ) {
            if (selected) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeepScreenOnCard(
    screenAwakeMode: com.webtoapp.data.model.ScreenAwakeMode,
    onScreenAwakeModeChange: (com.webtoapp.data.model.ScreenAwakeMode) -> Unit,
    screenAwakeTimeoutMinutes: Int,
    onScreenAwakeTimeoutChange: (Int) -> Unit,
    screenBrightness: Int,
    onScreenBrightnessChange: (Int) -> Unit
) {
    val isEnabled = screenAwakeMode != com.webtoapp.data.model.ScreenAwakeMode.OFF
    val primary = MaterialTheme.colorScheme.primary

    data class AwakeModeOption(
        val mode: com.webtoapp.data.model.ScreenAwakeMode,
        val icon: ImageVector,
        val title: String,
        val subtitle: String?
    )

    val modeOptions = listOf(
        AwakeModeOption(
            mode = com.webtoapp.data.model.ScreenAwakeMode.OFF,
            icon = Icons.Outlined.BedtimeOff,
            title = Strings.screenAwakeOff,
            subtitle = Strings.screenAwakeOffDesc.ifDescriptionsShown()
        ),
        AwakeModeOption(
            mode = com.webtoapp.data.model.ScreenAwakeMode.ALWAYS,
            icon = Icons.Outlined.LightMode,
            title = Strings.screenAwakeAlways,
            subtitle = Strings.screenAwakeAlwaysDesc.ifDescriptionsShown()
        ),
        AwakeModeOption(
            mode = com.webtoapp.data.model.ScreenAwakeMode.TIMED,
            icon = Icons.Outlined.Timer,
            title = Strings.screenAwakeTimed,
            subtitle = Strings.screenAwakeTimedDesc.ifDescriptionsShown()
        )
    )

    WtaSettingCard {
        WtaToggleRow(
            title = Strings.keepScreenOnLabel,
            icon = Icons.Outlined.Lightbulb,
            checked = isEnabled,
            onCheckedChange = { checked ->
                        if (checked) {
                            onScreenAwakeModeChange(com.webtoapp.data.model.ScreenAwakeMode.ALWAYS)
                        } else {
                            onScreenAwakeModeChange(com.webtoapp.data.model.ScreenAwakeMode.OFF)
                        }
            }
        )

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.keepScreenOnLabel, isEnabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column {
                    WtaSectionDivider()
                    Text(
                        text = Strings.screenAwakeModeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = primary,
                        modifier = Modifier.padding(
                            start = WtaSpacing.RowHorizontal,
                            top = WtaSpacing.ContentGap,
                            bottom = WtaSpacing.ContentGap
                        ).wtaSettingAnchor(Strings.screenAwakeModeLabel)
                    )

                    Column {
                        modeOptions.filter { it.mode != com.webtoapp.data.model.ScreenAwakeMode.OFF }.forEach { option ->
                            val isSelected = screenAwakeMode == option.mode
                            WtaSettingRow(
                                title = option.title,
                                subtitle = option.subtitle,
                                icon = option.icon,
                                onClick = { onScreenAwakeModeChange(option.mode) }
                            ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                            }
                            if (option.mode != com.webtoapp.data.model.ScreenAwakeMode.TIMED) {
                                WtaSectionDivider()
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = screenAwakeMode == com.webtoapp.data.model.ScreenAwakeMode.TIMED ||
                            wtaSettingRequested(Strings.screenAwakeTimeoutLabel),
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        Column {
                            WtaSectionDivider()
                            WtaSliderRow(
                                title = Strings.screenAwakeTimeoutLabel,
                                value = screenAwakeTimeoutMinutes.toFloat(),
                                onValueChange = { onScreenAwakeTimeoutChange(it.toInt()) },
                                valueLabel = Strings.screenAwakeTimeoutValue(screenAwakeTimeoutMinutes),
                                valueRange = 5f..120f,
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                listOf(10, 30, 60, 120).forEach { minutes ->
                                    WtaChip(
                                        selected = screenAwakeTimeoutMinutes == minutes,
                                        onClick = { onScreenAwakeTimeoutChange(minutes) },
                                        label = Strings.screenAwakeTimeoutValue(minutes),
                                        showSelectedCheck = false
                                    )
                                }
                            }
                        }
                    }

                    WtaSectionDivider()
                    WtaSettingRow(
                        title = Strings.screenBrightnessLabel,
                        icon = Icons.Outlined.BrightnessLow
                    ) {
                        Text(
                            text = if (screenBrightness < 0) Strings.screenBrightnessAuto else "${screenBrightness}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(
                                horizontal = WtaSpacing.RowHorizontal,
                                vertical = WtaSpacing.ContentGap
                            ),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        val isAuto = screenBrightness < 0
                        WtaChip(
                            selected = isAuto,
                            onClick = { onScreenBrightnessChange(-1) },
                            label = Strings.screenBrightnessAuto,
                            showSelectedCheck = false
                        )
                        WtaChip(
                            selected = !isAuto,
                            onClick = { if (isAuto) onScreenBrightnessChange(80) },
                            label = Strings.screenBrightnessManual,
                            showSelectedCheck = false
                        )
                    }

                    AnimatedVisibility(
                        visible = screenBrightness >= 0,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = WtaSpacing.RowHorizontal),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BrightnessLow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Slider(
                                value = (if (screenBrightness < 0) 80 else screenBrightness).toFloat(),
                                onValueChange = { onScreenBrightnessChange(it.toInt()) },
                                valueRange = 5f..100f,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp)
                            )
                            Icon(
                                imageVector = Icons.Outlined.BrightnessHigh,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    WtaStatusBanner(
                        message = when (screenAwakeMode) {
                            com.webtoapp.data.model.ScreenAwakeMode.ALWAYS -> Strings.screenAwakeBatteryWarning
                            com.webtoapp.data.model.ScreenAwakeMode.TIMED -> Strings.screenAwakeTimedHint
                            else -> ""
                        },
                        tone = if (screenAwakeMode == com.webtoapp.data.model.ScreenAwakeMode.ALWAYS)
                            WtaStatusTone.Warning
                        else
                            WtaStatusTone.Info,
                        modifier = Modifier.padding(
                            horizontal = WtaSpacing.RowHorizontal,
                            vertical = WtaSpacing.ContentGap
                        )
                    )
                }
            }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KeyboardAdjustModeCard(
    mode: com.webtoapp.data.model.KeyboardAdjustMode,
    onModeChange: (com.webtoapp.data.model.KeyboardAdjustMode) -> Unit
) {
    val modes = listOf(
        com.webtoapp.data.model.KeyboardAdjustMode.RESIZE to Strings.keyboardAdjustResize,
        com.webtoapp.data.model.KeyboardAdjustMode.NOTHING to Strings.keyboardAdjustNothing
    )
    val hintText = when (mode) {
        com.webtoapp.data.model.KeyboardAdjustMode.RESIZE -> Strings.keyboardAdjustResizeHint
        com.webtoapp.data.model.KeyboardAdjustMode.NOTHING -> Strings.keyboardAdjustNothingHint
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.RowVertical),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            Column {
                Text(
                    text = Strings.keyboardAdjustModeLabel,
                    modifier = Modifier.wtaSettingAnchor(Strings.keyboardAdjustModeLabel),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = Strings.keyboardAdjustModeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                modes.forEach { (m, label) ->
                    WtaChip(
                        selected = mode == m,
                        onClick = { onModeChange(m) },
                        label = label,
                        showSelectedCheck = false
                    )
                }
            }

            WtaStatusBanner(
                message = hintText,
                tone = WtaStatusTone.Info
            )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ErrorPageConfigCard(
    config: com.webtoapp.core.errorpage.ErrorPageConfig,
    onConfigChange: (com.webtoapp.core.errorpage.ErrorPageConfig) -> Unit
) {
    val isCustomized = config.mode != com.webtoapp.core.errorpage.ErrorPageMode.DEFAULT

    Column(modifier = Modifier.fillMaxWidth()) {
        WtaToggleRow(
            title = Strings.errorPageTitle,
            subtitle = Strings.errorPageSubtitle.ifDescriptionsShown(),
            checked = isCustomized,
            onCheckedChange = { checked ->
                if (checked) {
                    onConfigChange(config.copy(mode = com.webtoapp.core.errorpage.ErrorPageMode.BUILTIN_STYLE))
                } else {
                    onConfigChange(config.copy(mode = com.webtoapp.core.errorpage.ErrorPageMode.DEFAULT))
                }
            }
        )

        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.errorPageTitle, isCustomized),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = WtaSpacing.RowHorizontal,
                    vertical = WtaSpacing.ContentGap
                ),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
            ) {
                    Text(
                        text = Strings.errorPageSubtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        val modes = listOf(
                            com.webtoapp.core.errorpage.ErrorPageMode.BUILTIN_STYLE to Strings.errorPageModeBuiltIn,
                            com.webtoapp.core.errorpage.ErrorPageMode.CUSTOM_HTML to Strings.errorPageModeCustomHtml,
                            com.webtoapp.core.errorpage.ErrorPageMode.CUSTOM_MEDIA to Strings.errorPageModeCustomMedia,
                            com.webtoapp.core.errorpage.ErrorPageMode.SUPPRESSED to Strings.errorPageModeSuppressed
                        )
                        modes.forEach { (mode, label) ->
                            WtaChip(
                                selected = config.mode == mode,
                                onClick = { onConfigChange(config.copy(mode = mode)) },
                                label = label,
                                showSelectedCheck = false
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = config.mode == com.webtoapp.core.errorpage.ErrorPageMode.BUILTIN_STYLE,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                            Text(
                                text = Strings.errorPageStyleLabel,
                                modifier = Modifier.wtaSettingAnchor(Strings.errorPageStyleLabel),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                val styles = listOf(
                                    com.webtoapp.core.errorpage.ErrorPageStyle.MATERIAL to Strings.errorPageStyleMaterial,
                                    com.webtoapp.core.errorpage.ErrorPageStyle.SATELLITE to Strings.errorPageStyleSatellite,
                                    com.webtoapp.core.errorpage.ErrorPageStyle.OCEAN to Strings.errorPageStyleOcean,
                                    com.webtoapp.core.errorpage.ErrorPageStyle.FOREST to Strings.errorPageStyleForest,
                                    com.webtoapp.core.errorpage.ErrorPageStyle.MINIMAL to Strings.errorPageStyleMinimal,
                                    com.webtoapp.core.errorpage.ErrorPageStyle.NEON to Strings.errorPageStyleNeon
                                )
                                styles.forEach { (style, label) ->
                                    WtaChip(
                                        selected = config.builtInStyle == style,
                                        onClick = { onConfigChange(config.copy(builtInStyle = style)) },
                                        label = label,
                                        showSelectedCheck = false
                                    )
                                }
                            }

                            WtaToggleRow(
                                title = Strings.errorPageMiniGameLabel,
                                subtitle = Strings.errorPageMiniGameDesc.ifDescriptionsShown(),
                                checked = config.showMiniGame,
                                onCheckedChange = { onConfigChange(config.copy(showMiniGame = it)) }
                            )

                            AnimatedVisibility(
                                visible = config.showMiniGame,
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                                    ) {
                                        val games = listOf(
                                            com.webtoapp.core.errorpage.MiniGameType.RANDOM to Strings.errorPageGameRandom,
                                            com.webtoapp.core.errorpage.MiniGameType.BREAKOUT to Strings.errorPageGameBreakout,
                                            com.webtoapp.core.errorpage.MiniGameType.MAZE to Strings.errorPageGameMaze,
                                            com.webtoapp.core.errorpage.MiniGameType.STAR_CATCH to Strings.errorPageGameStarCatch,
                                            com.webtoapp.core.errorpage.MiniGameType.INK_ZEN to Strings.errorPageGameInkZen
                                        )
                                        games.forEach { (type, label) ->
                                            WtaChip(
                                                selected = config.miniGameType == type,
                                                onClick = { onConfigChange(config.copy(miniGameType = type)) },
                                                label = label,
                                                showSelectedCheck = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = config.mode == com.webtoapp.core.errorpage.ErrorPageMode.CUSTOM_HTML,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        CustomHtmlEditorRow(
                            customHtml = config.customHtml,
                            onCustomHtmlChange = { onConfigChange(config.copy(customHtml = it)) }
                        )
                    }

                    AnimatedVisibility(
                        visible = config.mode == com.webtoapp.core.errorpage.ErrorPageMode.CUSTOM_MEDIA,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        CustomMediaPickerRow(
                            customMediaPath = config.customMediaPath,
                            onCustomMediaPathChange = { onConfigChange(config.copy(customMediaPath = it)) }
                        )
                    }

                    WtaToggleRow(
                        title = Strings.errorPageAutoRetryLabel,
                        subtitle = if (config.autoRetrySeconds > 0)
                            Strings.errorPageAutoRetryDesc.replace("%d", config.autoRetrySeconds.toString())
                        else Strings.errorPageAutoRetryOff,
                        checked = config.autoRetrySeconds > 0,
                        onCheckedChange = { checked ->
                            onConfigChange(config.copy(autoRetrySeconds = if (checked) 15 else 0))
                        }
                    )

                    AnimatedVisibility(
                        visible = config.autoRetrySeconds > 0,
                        enter = CardExpandTransition,
                        exit = CardCollapseTransition
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                            Text(
                                text = "${config.autoRetrySeconds}${Strings.seconds}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Slider(
                                value = config.autoRetrySeconds.toFloat(),
                                onValueChange = {
                                    onConfigChange(config.copy(autoRetrySeconds = it.toInt()))
                                },
                                valueRange = 5f..60f,
                                steps = 10
                            )
                        }
                    }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecialSettingsCard(
    supportsReadingResume: Boolean,
    config: com.webtoapp.data.model.WebViewConfig,
    onConfigChange: (com.webtoapp.data.model.WebViewConfig) -> Unit,
    runtimePermissions: com.webtoapp.data.model.ApkRuntimePermissions,
    onRuntimePermissionsTransform: ((com.webtoapp.data.model.ApkRuntimePermissions) -> com.webtoapp.data.model.ApkRuntimePermissions) -> Unit,
    audioMixingEngine: com.webtoapp.core.engine.EngineType?,
    onAudioMixingEngineSelected: (com.webtoapp.core.engine.EngineType) -> Unit,
    onOpenBrowserKernel: () -> Unit,
) {
    var expanded by rememberWtaSettingExpansion(Strings.specialSettingsTitle)
    val context = LocalContext.current
    val downloadFolderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { treeUri ->
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            onConfigChange(config.copy(customDownloadDirUri = treeUri.toString()))
        }
    }

    WtaSettingCard {
        Column {
            WtaChoiceRow(
                title = Strings.specialSettingsTitle,
                subtitle = null,
                icon = Icons.Outlined.Science,
                value = "",
                isExpanded = expanded,
                onClick = { expanded = !expanded }
            )

            AnimatedVisibility(
                visible = expanded,
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = WtaSpacing.RowHorizontal,
                        vertical = WtaSpacing.ContentGap
                    ),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap)
                ) {

                    WtaSection(
                        title = Strings.specialBrowsingSectionTitle,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.imageRepairTitle,
                                subtitle = Strings.imageRepairDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Image,
                                checked = config.enableImageRepair,
                                onCheckedChange = { onConfigChange(config.copy(enableImageRepair = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.scrollMemoryTitle,
                                subtitle = Strings.scrollMemoryDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.BookmarkBorder,
                                checked = config.enableScrollMemory,
                                onCheckedChange = { onConfigChange(config.copy(enableScrollMemory = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.backStatePreservationTitle,
                                subtitle = Strings.backStatePreservationDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.History,
                                checked = config.enableBackStatePreservation,
                                onCheckedChange = { onConfigChange(config.copy(enableBackStatePreservation = it)) }
                            )
                            WtaSectionDivider()
                            if (supportsReadingResume) {
                                WtaToggleRow(
                                    title = Strings.resumeLastPageOnLaunchTitle,
                                    subtitle = Strings.resumeLastPageOnLaunchDesc.ifDescriptionsShown(),
                                    icon = Icons.Outlined.PlayCircleOutline,
                                    checked = config.resumeLastPageOnLaunch && !config.clearBrowsingDataOnLaunch,
                                    enabled = !config.clearBrowsingDataOnLaunch,
                                    onCheckedChange = { onConfigChange(config.copy(resumeLastPageOnLaunch = it)) }
                                )
                                WtaSectionDivider()
                            }
                            WtaToggleRow(
                                title = Strings.followSystemDarkModeTitle,
                                subtitle = Strings.followSystemDarkModeDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.DarkMode,
                                checked = config.followSystemDarkMode,
                                onCheckedChange = { onConfigChange(config.copy(followSystemDarkMode = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.cookiePersistenceTitle,
                                subtitle = Strings.cookiePersistenceDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Save,
                                checked = config.enableCookiePersistence,
                                onCheckedChange = { onConfigChange(config.copy(enableCookiePersistence = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.databaseStorageTitle,
                                subtitle = Strings.databaseStorageDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Storage,
                                checked = config.databaseEnabled,
                                onCheckedChange = { onConfigChange(config.copy(databaseEnabled = it)) }
                            )
                            WtaSectionDivider()
                        }
                        SpecialAdvancedRow(
                            title = Strings.thirdPartyCookiesTitle,
                            subtitle = Strings.thirdPartyCookiesDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Cookie,
                            checked = config.acceptThirdPartyCookies,
                            onCheckedChange = { onConfigChange(config.copy(acceptThirdPartyCookies = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.thirdPartyCookieModeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.ThirdPartyCookieMode.NONE to Strings.thirdPartyCookieModeNone,
                                    com.webtoapp.data.model.ThirdPartyCookieMode.SAME_SITE_LAX to Strings.thirdPartyCookieModeSameSite,
                                    com.webtoapp.data.model.ThirdPartyCookieMode.ALL to Strings.thirdPartyCookieModeAll
                                ),
                                selected = config.thirdPartyCookieMode,
                                onSelect = { onConfigChange(config.copy(thirdPartyCookieMode = it)) }
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.antiCaptureTitle,
                                subtitle = Strings.antiCaptureDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Shield,
                                checked = config.antiCapture,
                                onCheckedChange = { onConfigChange(config.copy(antiCapture = it)) }
                            )
                        }
                    }

                    WtaSection(
                        title = Strings.specialMediaSectionTitle,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.mediaAutoplayTitle,
                                subtitle = Strings.mediaAutoplayDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.PlayCircle,
                                checked = config.mediaAutoplayEnabled,
                                onCheckedChange = { onConfigChange(config.copy(mediaAutoplayEnabled = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.enableMediaSessionTitle,
                                subtitle = Strings.enableMediaSessionDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.PlayCircle,
                                checked = config.enableMediaSession,
                                onCheckedChange = { enabled ->
                                    onConfigChange(
                                        config.copy(
                                            enableMediaSession = enabled,
                                            backgroundMediaPlayback = if (enabled) {
                                                config.backgroundMediaPlayback
                                            } else {
                                                false
                                            }
                                        )
                                    )
                                }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.backgroundMediaPlaybackTitle,
                                subtitle = Strings.backgroundMediaPlaybackDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Headphones,
                                checked = config.backgroundMediaPlayback,
                                onCheckedChange = { enabled ->
                                    onConfigChange(
                                        if (enabled) {
                                            config.copy(
                                                backgroundMediaPlayback = true,
                                                enableMediaSession = true
                                            )
                                        } else {
                                            config.copy(backgroundMediaPlayback = false)
                                        }
                                    )
                                }
                            )
                            if (audioMixingEngine != null) {
                                WtaSectionDivider()
                                AudioMixingSettingRow(
                                    engine = audioMixingEngine,
                                    echEnabled = config.dnsConfig.echEffective,
                                    onEngineSelected = onAudioMixingEngineSelected,
                                    onOpenBrowserKernel = onOpenBrowserKernel
                                )
                            }
                        }
                        SpecialAdvancedRow(
                            title = Strings.fullscreenVideoOrientationTitle,
                            subtitle = Strings.fullscreenVideoOrientationDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.ScreenRotation,
                            checked = config.fullscreenVideoOrientation != com.webtoapp.data.model.FullscreenVideoOrientation.KEEP_CURRENT,
                            onCheckedChange = { enabled ->
                                onConfigChange(
                                    config.copy(
                                        fullscreenVideoOrientation = if (enabled) {
                                            com.webtoapp.data.model.FullscreenVideoOrientation.AUTO_SENSOR_LANDSCAPE
                                        } else {
                                            com.webtoapp.data.model.FullscreenVideoOrientation.KEEP_CURRENT
                                        }
                                    )
                                )
                            }
                        ) {

                            ChoiceChipRow(
                                label = Strings.fullscreenVideoOrientationModeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.FullscreenVideoOrientation.AUTO_SENSOR_LANDSCAPE
                                        to Strings.fullscreenVideoOrientationModeAuto,
                                    com.webtoapp.data.model.FullscreenVideoOrientation.FORCE_LANDSCAPE
                                        to Strings.fullscreenVideoOrientationModeForce
                                ),
                                selected = if (config.fullscreenVideoOrientation == com.webtoapp.data.model.FullscreenVideoOrientation.KEEP_CURRENT) {
                                    com.webtoapp.data.model.FullscreenVideoOrientation.AUTO_SENSOR_LANDSCAPE
                                } else config.fullscreenVideoOrientation,
                                onSelect = { onConfigChange(config.copy(fullscreenVideoOrientation = it)) }
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.hideStatusBarInVideoFullscreenTitle,
                                subtitle = Strings.hideStatusBarInVideoFullscreenDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.HideImage,
                                checked = config.hideStatusBarInVideoFullscreen,
                                onCheckedChange = { onConfigChange(config.copy(hideStatusBarInVideoFullscreen = it)) }
                            )
                        }
                        SpecialAdvancedRow(
                            title = Strings.primeUserActivationTitle,
                            subtitle = Strings.primeUserActivationDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.TouchApp,
                            checked = config.primeUserActivation,
                            onCheckedChange = { onConfigChange(config.copy(primeUserActivation = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.primeActivationModeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.PrimeUserActivationMode.SYNTHETIC_TAP to Strings.primeActivationModeTap,
                                    com.webtoapp.data.model.PrimeUserActivationMode.DPAD_OK to Strings.primeActivationModeDpad,
                                    com.webtoapp.data.model.PrimeUserActivationMode.BOTH to Strings.primeActivationModeBoth
                                ),
                                selected = config.primeUserActivationMode,
                                onSelect = { onConfigChange(config.copy(primeUserActivationMode = it)) }
                            )
                            ChoiceChipRow(
                                label = Strings.primeActivationTimingLabel,
                                options = listOf(
                                    com.webtoapp.data.model.PrimeUserActivationTiming.ON_PAGE_FINISHED to Strings.primeActivationTimingFinished,
                                    com.webtoapp.data.model.PrimeUserActivationTiming.ON_FIRST_VISIBLE to Strings.primeActivationTimingVisible
                                ),
                                selected = config.primeUserActivationTiming,
                                onSelect = { onConfigChange(config.copy(primeUserActivationTiming = it)) }
                            )
                        }

                    }

                    WtaSection(
                        title = Strings.specialSystemBridgeSectionTitle,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.clipboardPolyfillTitle,
                                subtitle = Strings.clipboardPolyfillDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.ContentPaste,
                                checked = config.enableClipboardPolyfill,
                                onCheckedChange = { onConfigChange(config.copy(enableClipboardPolyfill = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.notificationPolyfillTitle,
                                subtitle = Strings.notificationPolyfillDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Notifications,
                                checked = config.enableNotificationPolyfill,
                                onCheckedChange = { onConfigChange(config.copy(enableNotificationPolyfill = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.orientationPolyfillTitle,
                                subtitle = Strings.orientationPolyfillDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.ScreenRotation,
                                checked = config.enableOrientationPolyfill,
                                onCheckedChange = { onConfigChange(config.copy(enableOrientationPolyfill = it)) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.compatPolyfillsTitle,
                                subtitle = Strings.compatPolyfillsDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Build,
                                checked = config.enableCompatPolyfills,
                                onCheckedChange = { onConfigChange(config.copy(enableCompatPolyfills = it)) }
                            )
                        }
                        SpecialAdvancedRow(
                            title = Strings.nativeBridgeTitle,
                            subtitle = Strings.nativeBridgeDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Api,
                            checked = config.enableNativeBridge,
                            onCheckedChange = { onConfigChange(config.copy(enableNativeBridge = it)) }
                        ) {
                            val caps = config.nativeBridgeCapabilities
                            Text(
                                text = Strings.nativeBridgeCapabilitiesTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
                                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                            ) {
                                WtaChip(
                                    selected = caps.clipboard,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(clipboard = !caps.clipboard))) },
                                    label = Strings.nativeBridgeCapsClipboard,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.vibration,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(vibration = !caps.vibration))) },
                                    label = Strings.nativeBridgeCapsVibration,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.geolocation,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(geolocation = !caps.geolocation))) },
                                    label = Strings.nativeBridgeCapsGeolocation,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.brightness,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(brightness = !caps.brightness))) },
                                    label = Strings.nativeBridgeCapsBrightness,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.notification,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(notification = !caps.notification))) },
                                    label = Strings.nativeBridgeCapsNotification,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.notificationScheduled,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(notificationScheduled = !caps.notificationScheduled))) },
                                    label = Strings.nativeBridgeCapsNotificationScheduled,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.notificationPersistent,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(notificationPersistent = !caps.notificationPersistent))) },
                                    label = Strings.nativeBridgeCapsNotificationPersistent,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.download,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(download = !caps.download))) },
                                    label = Strings.nativeBridgeCapsDownload,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.privateNetwork,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(privateNetwork = !caps.privateNetwork))) },
                                    label = Strings.nativeBridgeCapsPrivateNetwork,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.screenWake,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(screenWake = !caps.screenWake))) },
                                    label = Strings.nativeBridgeCapsScreenWake,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.openExternal,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(openExternal = !caps.openExternal))) },
                                    label = Strings.nativeBridgeCapsOpenExternal,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.deviceInfo,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(deviceInfo = !caps.deviceInfo))) },
                                    label = Strings.nativeBridgeCapsDeviceInfo,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.securityInfo,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(securityInfo = !caps.securityInfo))) },
                                    label = Strings.nativeBridgeCapsSecurityInfo,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.networkInfo,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(networkInfo = !caps.networkInfo))) },
                                    label = Strings.nativeBridgeCapsNetworkInfo,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.toast,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(toast = !caps.toast))) },
                                    label = Strings.nativeBridgeCapsToast,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.logging,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(logging = !caps.logging))) },
                                    label = Strings.nativeBridgeCapsLogging,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.findInPage,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(findInPage = !caps.findInPage))) },
                                    label = Strings.nativeBridgeCapsFindInPage,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.orientation,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(orientation = !caps.orientation))) },
                                    label = Strings.nativeBridgeCapsOrientation,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.fullscreen,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(fullscreen = !caps.fullscreen))) },
                                    label = Strings.nativeBridgeCapsFullscreen,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.print,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(print = !caps.print))) },
                                    label = Strings.nativeBridgeCapsPrint,
                                    showSelectedCheck = false
                                )
                                WtaChip(
                                    selected = caps.directory,
                                    onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(directory = !caps.directory))) },
                                    label = Strings.nativeBridgeCapsDirectory,
                                    showSelectedCheck = false
                                )
                                if (!BuildConfig.FDROID) {
                                    WtaChip(
                                        selected = caps.googleSignIn,
                                        onClick = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(googleSignIn = !caps.googleSignIn))) },
                                        label = Strings.nativeBridgeCapsGoogleSignIn,
                                        showSelectedCheck = false
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = caps.directory && LocalShowDescriptions.current,
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                Text(
                                    text = Strings.nativeBridgeDirectoryHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!BuildConfig.FDROID) {
                                AnimatedVisibility(
                                    visible = caps.googleSignIn,
                                    enter = CardExpandTransition,
                                    exit = CardCollapseTransition
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                                        Text(
                                            text = Strings.googleSignInHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        PremiumTextField(
                                            value = caps.googleSignInClientId,
                                            onValueChange = { onConfigChange(config.copy(nativeBridgeCapabilities = caps.copy(googleSignInClientId = it))) },
                                            label = { Text(Strings.googleSignInClientIdLabel, modifier = Modifier.wtaSettingAnchor(Strings.googleSignInClientIdLabel)) },
                                            placeholder = { Text(Strings.googleSignInClientIdPlaceholder) },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true
                                        )
                                    }
                                }
                            }
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.enablePrintBridgeTitle,
                                subtitle = Strings.enablePrintBridgeDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Print,
                                checked = config.enablePrintBridge,
                                onCheckedChange = { onConfigChange(config.copy(enablePrintBridge = it)) }
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.cameraAccessTitle,
                                subtitle = Strings.cameraAccessDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.PhotoCamera,
                                checked = runtimePermissions.camera,
                                onCheckedChange = { checked ->
                                    onRuntimePermissionsTransform { p -> p.copy(camera = checked) }
                                }
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.microphoneAccessTitle,
                                subtitle = Strings.microphoneAccessDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Mic,
                                checked = runtimePermissions.microphone,
                                onCheckedChange = { checked ->
                                    onRuntimePermissionsTransform { p -> p.copy(microphone = checked) }
                                }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.geolocationTitle,
                            subtitle = Strings.geolocationDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.LocationOn,
                            checked = config.geolocationEnabled,
                            onCheckedChange = { onConfigChange(config.copy(geolocationEnabled = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.geolocationAccuracyLabel,
                                options = listOf(
                                    com.webtoapp.data.model.GeolocationAccuracy.COARSE to Strings.geolocationAccuracyCoarse,
                                    com.webtoapp.data.model.GeolocationAccuracy.FINE to Strings.geolocationAccuracyFine
                                ),
                                selected = config.geolocationAccuracy,
                                onSelect = { onConfigChange(config.copy(geolocationAccuracy = it)) }
                            )
                            ChoiceChipRow(
                                label = Strings.geolocationPolicyLabel,
                                options = listOf(
                                    com.webtoapp.data.model.GeolocationPolicy.ALWAYS_ASK to Strings.geolocationPolicyAlwaysAsk,
                                    com.webtoapp.data.model.GeolocationPolicy.REMEMBER_PER_HOST to Strings.geolocationPolicyRemember,
                                    com.webtoapp.data.model.GeolocationPolicy.DENY_ALL to Strings.geolocationPolicyDeny
                                ),
                                selected = config.geolocationPolicy,
                                onSelect = { onConfigChange(config.copy(geolocationPolicy = it)) }
                            )
                        }

                    }

                    WtaSection(
                        title = Strings.specialLinksSectionTitle,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.appReturnTitle,
                                subtitle = Strings.appReturnDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Link,
                                checked = config.enableAppReturn,
                                onCheckedChange = { onConfigChange(config.copy(enableAppReturn = it)) }
                            )

                            AnimatedVisibility(
                                visible = wtaSettingChildrenVisible(Strings.appReturnTitle, config.enableAppReturn),
                                enter = CardExpandTransition,
                                exit = CardCollapseTransition
                            ) {
                                var customSchemesText by remember(config.customAppReturnSchemes) {
                                    mutableStateOf(config.customAppReturnSchemes.joinToString("\n"))
                                }
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = WtaSpacing.RowHorizontal,
                                        vertical = WtaSpacing.ContentGap
                                    )
                                ) {
                                    Text(
                                        text = Strings.appReturnCustomSchemesLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(bottom = 4.dp).wtaSettingAnchor(Strings.appReturnCustomSchemesLabel)
                                    )
                                    AnimatedVisibility(
                                        visible = LocalShowDescriptions.current,
                                        enter = CardExpandTransition,
                                        exit = CardCollapseTransition
                                    ) {
                                        Text(
                                            text = Strings.appReturnCustomSchemesHint,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                    PremiumTextField(
                                        value = customSchemesText,
                                        onValueChange = { newText ->
                                            customSchemesText = newText
                                            val schemes = newText.split("\n", ",", " ")
                                                .map { it.trim() }
                                                .filter { it.isNotBlank() }
                                            onConfigChange(config.copy(customAppReturnSchemes = schemes))
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = false,
                                        minLines = 2,
                                        maxLines = 4
                                    )
                                }
                            }
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.outboundShareTitle,
                                subtitle = Strings.outboundShareDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.Share,
                                checked = config.enableShareBridge,
                                onCheckedChange = { onConfigChange(config.copy(enableShareBridge = it)) }
                            )
                            WtaSectionDivider()
                            ShareReceiveRows(
                                webViewConfig = config,
                                onWebViewConfigChange = onConfigChange
                            )
                        }
                        SpecialAdvancedRow(
                            title = Strings.decodeBase64DeepLinksTitle,
                            subtitle = Strings.decodeBase64DeepLinksDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Link,
                            checked = config.decodeBase64DeepLinks,
                            onCheckedChange = { onConfigChange(config.copy(decodeBase64DeepLinks = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.base64ModeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.Base64DeepLinkMode.GESTURE_ONLY to Strings.base64ModeGesture,
                                    com.webtoapp.data.model.Base64DeepLinkMode.ALWAYS to Strings.base64ModeAlways
                                ),
                                selected = config.decodeBase64Mode,
                                onSelect = { onConfigChange(config.copy(decodeBase64Mode = it)) }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.jsCanOpenWindowsTitle,
                            subtitle = Strings.jsCanOpenWindowsDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.OpenInBrowser,
                            checked = config.javaScriptCanOpenWindows,
                            onCheckedChange = { onConfigChange(config.copy(javaScriptCanOpenWindows = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.jsOpenPolicyLabel,
                                options = listOf(
                                    com.webtoapp.data.model.JsOpenWindowsPolicy.ALLOW to Strings.jsOpenPolicyAllow,
                                    com.webtoapp.data.model.JsOpenWindowsPolicy.BLOCK to Strings.jsOpenPolicyBlock,
                                    com.webtoapp.data.model.JsOpenWindowsPolicy.PROMPT to Strings.jsOpenPolicyPrompt
                                ),
                                selected = config.jsOpenWindowsPolicy,
                                onSelect = { onConfigChange(config.copy(jsOpenWindowsPolicy = it)) }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.blobDownloadTitle,
                            subtitle = Strings.blobDownloadDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.CloudDownload,
                            checked = config.enableBlobDownloadInterception,
                            onCheckedChange = { onConfigChange(config.copy(enableBlobDownloadInterception = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.downloadLocationLabel,
                                options = listOf(
                                    com.webtoapp.data.model.DownloadLocationMode.SYSTEM_DOWNLOAD to Strings.downloadLocationSystem,
                                    com.webtoapp.data.model.DownloadLocationMode.APP_PRIVATE to Strings.downloadLocationAppPrivate,
                                    com.webtoapp.data.model.DownloadLocationMode.CUSTOM to Strings.downloadLocationCustom,
                                    com.webtoapp.data.model.DownloadLocationMode.ASK to Strings.downloadLocationAsk
                                ),
                                selected = config.downloadLocationMode,
                                onSelect = { onConfigChange(config.copy(downloadLocationMode = it)) }
                            )
                            if (config.downloadLocationMode == com.webtoapp.data.model.DownloadLocationMode.SYSTEM_DOWNLOAD) {
                                PremiumTextField(
                                    value = config.mediaAlbumName,
                                    onValueChange = { raw ->
                                        val cleaned = raw.replace(Regex("""[\\/:*?"<>|]"""), "").take(64)
                                        onConfigChange(config.copy(mediaAlbumName = cleaned))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text(Strings.mediaAlbumNameLabel, modifier = Modifier.wtaSettingAnchor(Strings.mediaAlbumNameLabel)) },
                                    placeholder = { Text("WebToApp") },
                                    supportingText = if (LocalShowDescriptions.current) {
                                        { Text(Strings.mediaAlbumNameHint) }
                                    } else {
                                        null
                                    }
                                )
                            }
                            if (config.downloadLocationMode == com.webtoapp.data.model.DownloadLocationMode.CUSTOM) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = displayDownloadDir(config.customDownloadDirUri)
                                            .ifEmpty { Strings.downloadLocationCustomEmpty },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    OutlinedButton(
                                        onClick = { downloadFolderPickerLauncher.launch(null) }
                                    ) {
                                        Text(Strings.downloadLocationCustomPick, modifier = Modifier.wtaSettingAnchor(Strings.downloadLocationCustomPick))
                                    }
                                }
                            }
                            ChoiceChipRow(
                                label = Strings.blobInterceptScopeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.BlobInterceptScope.ALL to Strings.blobInterceptScopeAll,
                                    com.webtoapp.data.model.BlobInterceptScope.SIZE_OVER_THRESHOLD to Strings.blobInterceptScopeOver
                                ),
                                selected = config.blobInterceptScope,
                                onSelect = { onConfigChange(config.copy(blobInterceptScope = it)) }
                            )
                            if (config.blobInterceptScope == com.webtoapp.data.model.BlobInterceptScope.SIZE_OVER_THRESHOLD) {
                                IntegerField(
                                    label = Strings.blobInterceptThresholdLabel,
                                    value = config.blobInterceptThresholdMb,
                                    minValue = 1,
                                    maxValue = 1024,
                                    onValueChange = { onConfigChange(config.copy(blobInterceptThresholdMb = it)) }
                                )
                            }
                        }

                    }

                    WtaSection(
                        title = Strings.specialSiteCompatSectionTitle,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        SpecialAdvancedRow(
                            title = Strings.kernelDisguiseTitle,
                            subtitle = Strings.kernelDisguiseDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Security,
                            checked = config.enableKernelDisguise,
                            onCheckedChange = { onConfigChange(config.copy(enableKernelDisguise = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.kernelDisguiseLevelLabel,
                                options = listOf(
                                    com.webtoapp.data.model.KernelDisguiseLevel.BASIC to Strings.kernelDisguiseLevelBasic,
                                    com.webtoapp.data.model.KernelDisguiseLevel.STANDARD to Strings.kernelDisguiseLevelStandard,
                                    com.webtoapp.data.model.KernelDisguiseLevel.DEEP to Strings.kernelDisguiseLevelDeep
                                ),
                                selected = config.kernelDisguiseLevel,
                                onSelect = { onConfigChange(config.copy(kernelDisguiseLevel = it)) }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.cloudflareCompatTitle,
                            subtitle = Strings.cloudflareCompatDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.VerifiedUser,
                            checked = config.enableCloudflareCompat,
                            onCheckedChange = { onConfigChange(config.copy(enableCloudflareCompat = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.cloudflareCompatModeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.CloudflareCompatMode.AUTO_DETECT to Strings.cloudflareCompatModeAuto,
                                    com.webtoapp.data.model.CloudflareCompatMode.ALWAYS_ON to Strings.cloudflareCompatModeAlways
                                ),
                                selected = config.cloudflareCompatMode,
                                onSelect = { onConfigChange(config.copy(cloudflareCompatMode = it)) }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.mixedContentTitle,
                            subtitle = Strings.mixedContentDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Http,
                            checked = config.allowMixedContent,
                            onCheckedChange = { onConfigChange(config.copy(allowMixedContent = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.mixedContentModeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.MixedContentMode.NEVER to Strings.mixedContentModeNever,
                                    com.webtoapp.data.model.MixedContentMode.COMPATIBILITY to Strings.mixedContentModeCompat,
                                    com.webtoapp.data.model.MixedContentMode.ALWAYS to Strings.mixedContentModeAlways
                                ),
                                selected = config.mixedContentMode,
                                onSelect = { onConfigChange(config.copy(mixedContentMode = it)) }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.privateNetworkBridgeTitle,
                            subtitle = Strings.privateNetworkBridgeDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Lan,
                            checked = config.enablePrivateNetworkBridge,
                            onCheckedChange = { onConfigChange(config.copy(enablePrivateNetworkBridge = it)) }
                        ) {
                            ChoiceChipRow(
                                label = Strings.privateNetworkScopeLabel,
                                options = listOf(
                                    com.webtoapp.data.model.PrivateNetworkScope.LOCAL_ONLY to Strings.privateNetworkScopeLocal,
                                    com.webtoapp.data.model.PrivateNetworkScope.ALL to Strings.privateNetworkScopeAll
                                ),
                                selected = config.privateNetworkScope,
                                onSelect = { onConfigChange(config.copy(privateNetworkScope = it)) }
                            )
                        }

                        SpecialAdvancedRow(
                            title = Strings.corsBypassTitle,
                            subtitle = Strings.corsBypassDesc.ifDescriptionsShown(),
                            icon = Icons.Outlined.Security,
                            checked = config.enableCorsBypass,
                            onCheckedChange = { onConfigChange(config.copy(enableCorsBypass = it)) }
                        ) {
                            Text(
                                text = Strings.corsBypassWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FailoverAdvancedRow(
                            config = config,
                            onConfigChange = onConfigChange
                        )

                    }

                    WtaSection(
                        title = Strings.errorUiSectionTitle,
                        headerStyle = WtaSectionHeaderStyle.Quiet,
                        collapsible = true,
                        initiallyExpanded = false
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            WtaToggleRow(
                                title = Strings.showHttp4xxErrorUiTitle,
                                subtitle = Strings.showHttp4xxErrorUiDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.ErrorOutline,
                                checked = config.errorPageConfig.showHttp4xxErrorUi,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = config.errorPageConfig.copy(showHttp4xxErrorUi = it))) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.showHttp5xxErrorUiTitle,
                                subtitle = Strings.showHttp5xxErrorUiDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.CloudOff,
                                checked = config.errorPageConfig.showHttp5xxErrorUi,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = config.errorPageConfig.copy(showHttp5xxErrorUi = it))) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.showNetworkErrorUiTitle,
                                subtitle = Strings.showNetworkErrorUiDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.WifiOff,
                                checked = config.errorPageConfig.showNetworkErrorUi,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = config.errorPageConfig.copy(showNetworkErrorUi = it))) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.showSslErrorUiTitle,
                                subtitle = null,
                                icon = Icons.Outlined.Lock,
                                checked = config.errorPageConfig.showSslErrorUi,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = config.errorPageConfig.copy(showSslErrorUi = it))) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.ignoreSslErrorsTitle,
                                subtitle = Strings.ignoreSslErrorsDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.GppBad,
                                checked = config.errorPageConfig.ignoreSslErrors,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = config.errorPageConfig.copy(ignoreSslErrors = it))) }
                            )
                            WtaSectionDivider()
                            WtaToggleRow(
                                title = Strings.showRenderCrashErrorUiTitle,
                                subtitle = Strings.showRenderCrashErrorUiDesc.ifDescriptionsShown(),
                                icon = Icons.Outlined.BrokenImage,
                                checked = config.errorPageConfig.showRenderCrashErrorUi,
                                onCheckedChange = { onConfigChange(config.copy(errorPageConfig = config.errorPageConfig.copy(showRenderCrashErrorUi = it))) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpecialAdvancedRow(
    title: String,
    subtitle: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        WtaToggleRow(
            title = title,
            subtitle = subtitle,
            icon = icon,
            checked = checked,
            onCheckedChange = onCheckedChange
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(title, checked),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = WtaSpacing.RowHorizontal,
                    vertical = WtaSpacing.ContentGap
                ),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceChipRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            options.forEach { (value, text) ->
                WtaChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = text,
                    showSelectedCheck = false
                )
            }
        }
    }
}

@Composable
private fun IntegerField(
    label: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    onValueChange: (Int) -> Unit,
) {
    var raw by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = raw,
        onValueChange = { input ->
            raw = input.filter { it.isDigit() }.take(6)
            raw.toIntOrNull()?.coerceIn(minValue, maxValue)?.let { onValueChange(it) }
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FailoverAdvancedRow(
    config: com.webtoapp.data.model.WebViewConfig,
    onConfigChange: (com.webtoapp.data.model.WebViewConfig) -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }

    SpecialAdvancedRow(
        title = Strings.failoverTitle,
        subtitle = Strings.failoverDesc.ifDescriptionsShown(),
        icon = Icons.Outlined.SwapHoriz,
        checked = config.failoverEnabled,
        onCheckedChange = { onConfigChange(config.copy(failoverEnabled = it)) }
    ) {
        Text(
            text = Strings.failoverUrlsLabel,
            modifier = Modifier.wtaSettingAnchor(Strings.failoverUrlsLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )

        com.webtoapp.ui.components.WtaReorderableUrlList(
            items = config.failoverUrls,
            onItemsChange = { onConfigChange(config.copy(failoverUrls = it)) },
            onAddRequest = { showAddDialog = true },
            emptyHint = Strings.failoverEmptyHint,
            addButtonText = Strings.failoverAddUrl,
        )

        Text(
            text = Strings.failoverTriggersLabel,
            modifier = Modifier.wtaSettingAnchor(Strings.failoverTriggersLabel),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            val triggers = config.failoverTriggers
            WtaChip(
                selected = triggers.networkError,
                onClick = {
                    onConfigChange(config.copy(failoverTriggers = triggers.copy(networkError = !triggers.networkError)))
                },
                label = Strings.failoverTriggerNetworkError,
                showSelectedCheck = false
            )
            WtaChip(
                selected = triggers.http5xx,
                onClick = {
                    onConfigChange(config.copy(failoverTriggers = triggers.copy(http5xx = !triggers.http5xx)))
                },
                label = Strings.failoverTriggerHttp5xx,
                showSelectedCheck = false
            )
            WtaChip(
                selected = triggers.http4xx,
                onClick = {
                    onConfigChange(config.copy(failoverTriggers = triggers.copy(http4xx = !triggers.http4xx)))
                },
                label = Strings.failoverTriggerHttp4xx,
                showSelectedCheck = false
            )
            WtaChip(
                selected = triggers.timeout,
                onClick = {
                    onConfigChange(config.copy(failoverTriggers = triggers.copy(timeout = !triggers.timeout)))
                },
                label = Strings.failoverTriggerTimeout,
                showSelectedCheck = false
            )
        }

        AnimatedVisibility(
            visible = config.failoverTriggers.timeout || wtaSettingRequested(Strings.failoverTimeoutSecondsLabel),
            enter = CardExpandTransition,
            exit = CardCollapseTransition
        ) {
            IntegerField(
                label = Strings.failoverTimeoutSecondsLabel,
                value = config.failoverTimeoutSeconds,
                minValue = 5,
                maxValue = 60,
                onValueChange = { onConfigChange(config.copy(failoverTimeoutSeconds = it)) }
            )
        }
    }

    if (showAddDialog) {
        FailoverAddUrlDialog(
            existingUrls = config.failoverUrls,
            onDismiss = { showAddDialog = false },
            onConfirm = { url ->
                onConfigChange(config.copy(failoverUrls = config.failoverUrls + url))
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun FailoverAddUrlDialog(
    existingUrls: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    com.webtoapp.ui.design.WtaAlertDialog(
        onDismissRequest = onDismiss,
        title = Strings.failoverAddUrl,
        content = {
            com.webtoapp.ui.design.WtaTextField(
                value = input,
                onValueChange = {
                    input = it
                    errorText = null
                },
                placeholder = Strings.failoverUrlInputHint,
                isError = errorText != null,
                supportingText = errorText,
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
                    autoCorrect = false
                )
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = input.trim()
                val lower = trimmed.lowercase()
                when {
                    !(lower.startsWith("http://") || lower.startsWith("https://")) -> {
                        errorText = Strings.failoverUrlInvalid
                    }
                    existingUrls.any { it.equals(trimmed, ignoreCase = true) } -> {
                        errorText = Strings.failoverUrlDuplicate
                    }
                    else -> onConfirm(trimmed)
                }
            }) { Text(Strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.cancel) }
        }
    )
}

@Composable
private fun CustomHtmlEditorRow(
    customHtml: String?,
    onCustomHtmlChange: (String?) -> Unit,
) {
    var showEditor by remember { mutableStateOf(false) }
    val hasContent = !customHtml.isNullOrBlank()
    val lineCount = customHtml?.count { it == '\n' }?.plus(1) ?: 0

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasContent) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WtaRadius.Card))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(WtaRadius.Card)
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(WtaSize.Icon)
                )
                Spacer(Modifier.width(WtaSpacing.Small))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.errorPageHtmlSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "$lineCount ${if (lineCount == 1) "line" else "lines"}, ${customHtml?.length ?: 0} chars",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onCustomHtmlChange(null) }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = Strings.errorPageClearMedia,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                }
            }
        } else {
            Text(
                text = Strings.errorPageHtmlEmpty,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        WtaCard(
            onClick = { showEditor = true },
            tone = WtaCardTone.Surface,
            contentPadding = PaddingValues(vertical = WtaSpacing.Medium, horizontal = WtaSpacing.Large),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Outlined.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(WtaSize.IconSmall)
                )
                Spacer(Modifier.width(WtaSpacing.Small))
                Text(
                    text = if (hasContent) Strings.errorPageEditCodeAgain else Strings.errorPageOpenCodeEditor,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }

    if (showEditor) {
        WtaCodeEditorDialog(
            language = "HTML",
            initialContent = customHtml ?: "",
            placeholder = Strings.errorPageCustomHtmlHint,

            canSaveEmpty = true,
            onSave = { content ->
                onCustomHtmlChange(content.takeIf { it.isNotBlank() })
                showEditor = false
            },
            onDismiss = { showEditor = false }
        )
    }
}

@Composable
private fun CustomMediaPickerRow(
    customMediaPath: String?,
    onCustomMediaPathChange: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasContent = !customMediaPath.isNullOrBlank()

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {

            val mimeType = context.contentResolver.getType(uri) ?: ""
            val isVideo = mimeType.startsWith("video/")
            val savedPath = MediaStorage.saveMedia(context, uri, isVideo = isVideo)
            if (savedPath != null) {

                if (hasContent) MediaStorage.deleteMedia(customMediaPath)
                onCustomMediaPathChange(savedPath)
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasContent) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(WtaRadius.Card))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(WtaRadius.Card)
                    )
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
            ) {
                AsyncImage(
                    model = customMediaPath,
                    contentDescription = null,
                    modifier = Modifier
                        .size(width = 80.dp, height = 56.dp)
                        .clip(RoundedCornerShape(WtaRadius.Chip)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Strings.errorPageMediaSelected,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = customMediaPath?.substringAfterLast('/') ?: "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { mediaPickerLauncher.launch("*/*") }) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = Strings.errorPageReplaceMedia,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                }
                IconButton(onClick = {
                    MediaStorage.deleteMedia(customMediaPath)
                    onCustomMediaPathChange(null)
                }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = Strings.errorPageClearMedia,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                }
            }
        } else {
            Text(
                text = Strings.errorPageMediaEmpty,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            WtaCard(
                onClick = { mediaPickerLauncher.launch("*/*") },
                tone = WtaCardTone.Surface,
                contentPadding = PaddingValues(vertical = WtaSpacing.Medium, horizontal = WtaSpacing.Large),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Outlined.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(WtaSize.IconSmall)
                    )
                    Spacer(Modifier.width(WtaSpacing.Small))
                    Text(
                        text = Strings.errorPagePickMedia,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

internal fun displayDownloadDir(raw: String): String {
    if (raw.isBlank()) return ""
    if (!raw.startsWith("content://")) return raw
    return try {
        val docId = android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(raw))
        val parts = docId.split(":")
        val label = if (parts.size > 1) parts[1] else parts[0]
        label.ifBlank { raw }
    } catch (_: Exception) {
        raw
    }
}
