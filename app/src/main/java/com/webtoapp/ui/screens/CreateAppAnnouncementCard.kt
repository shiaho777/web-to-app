@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.screens

import androidx.compose.material.icons.outlined.Check
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import com.webtoapp.core.announcement.palette
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.AnnouncementTemplateType
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.components.announcement.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.ui.viewmodel.EditState
import com.webtoapp.util.BoundedBitmaps
import com.webtoapp.util.IconStorage

internal fun announcementStyles() = listOf(
    AnnouncementTemplateType.XIAOHONGSHU to Strings.announcementSunrise,
    AnnouncementTemplateType.DARK to Strings.announcementMoon,
    AnnouncementTemplateType.NATURE to Strings.announcementForest,
    AnnouncementTemplateType.GRADIENT to Strings.announcementSilk,
    AnnouncementTemplateType.NEON to Strings.announcementCity,
    AnnouncementTemplateType.GLASSMORPHISM to Strings.announcementGlass,
    AnnouncementTemplateType.CUTE to Strings.announcementFloral,
    AnnouncementTemplateType.ELEGANT to Strings.announcementGold,
    AnnouncementTemplateType.FESTIVE to Strings.announcementFestival,
    AnnouncementTemplateType.MINIMAL to Strings.announcementSimple
)

@Composable
fun AnnouncementCard(
    editState: EditState,
    onEnabledChange: (Boolean) -> Unit,
    onAnnouncementChange: (Announcement) -> Unit
) = AnnouncementCard(editState.announcementEnabled, editState.announcement, onEnabledChange, onAnnouncementChange)

@Composable
fun AnnouncementCard(
    enabled: Boolean,
    announcement: Announcement,
    onEnabledChange: (Boolean) -> Unit,
    onAnnouncementChange: (Announcement) -> Unit
) {
    WtaSettingCard {
        WtaToggleRow(
            icon = Icons.Outlined.Campaign, title = Strings.popupAnnouncement,
            checked = enabled, onCheckedChange = onEnabledChange
        )
        AnimatedVisibility(
            visible = wtaSettingChildrenVisible(Strings.popupAnnouncement, enabled),
            enter = CardExpandTransition, exit = CardCollapseTransition
        ) {
            Column(Modifier.padding(bottom = WtaSpacing.ContentGap)) {
                val sample = announcement.title.isBlank() && announcement.content.isBlank()
                val display = if (sample) announcement.copy(
                    title = Strings.announcementWelcome, content = Strings.announcementWelcomeText
                ) else announcement
                val bitmap = remember(announcement.customIconPath) {
                    announcement.customIconPath?.let { BoundedBitmaps.decodeBoundedBitmapFile(it) }
                }
                val config = AnnouncementConfig(display, bitmap)
                var preview by rememberSaveable { mutableStateOf(false) }
                if (preview) {
                    AnnouncementDialog(config, onDismiss = { preview = false },
                        onLinkClick = { preview = false })
                }
                AnnouncementProof(config, sample) { preview = true }
                WtaEditorPanels(
                    listOf(Strings.announcementWriting, Strings.announcementDesign, Strings.announcementButtons, Strings.announcementTiming),
                    listOf(
                        listOf(Strings.announcementTitle, Strings.announcementContent, Strings.announcementContentHtml),
                        listOf(Strings.fwSectionAppearance, Strings.selectAnnouncementStyle, Strings.announcementShowIcon, Strings.announcementCustomIcon),
                        listOf(Strings.linkUrl, Strings.linkButtonText, Strings.announcementClose, Strings.displayFrequency, Strings.announcementConfirm, Strings.announcementOptOut),
                        listOf(Strings.announcementTriggerSettings, Strings.announcementTriggerInterval,
                            Strings.announcementTriggerOnLaunch, Strings.announcementTriggerOnNoNetwork)
                    )
                ) { page ->
                    when (page) {
                        0 -> AnnouncementWriting(announcement, sample, onAnnouncementChange)
                        1 -> AnnouncementDesign(announcement, config, onAnnouncementChange)
                        2 -> AnnouncementActions(announcement, onAnnouncementChange)
                        3 -> AnnouncementTiming(announcement, onAnnouncementChange)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementProof(config: AnnouncementConfig, sample: Boolean, preview: () -> Unit) {
    val note = config.announcement
    val art = note.template.palette(MaterialTheme.colorScheme)
    val paper = art.paper.announcementColor()
    val ink = art.ink.announcementColor()
    val accent = art.accent.announcementColor()
    val summary = remember(note.contentIsHtml, note.content) {
        if (note.contentIsHtml) HtmlCompat.fromHtml(note.content.take(4096), HtmlCompat.FROM_HTML_MODE_COMPACT)
            .toString().trim() else note.content
    }
    Surface(
        onClick = preview, modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal)
            .wtaSettingAnchor(Strings.previewAnnouncementEffect),
        color = paper, contentColor = ink, shape = MaterialTheme.shapes.large
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (note.showIcon) AnnouncementBadge(config, accent, Modifier.size(38.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(note.title.ifBlank { Strings.popupAnnouncement }, style = MaterialTheme.typography.titleMedium,
                    fontWeight = art.weight, fontFamily = art.typeface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (summary.isNotBlank()) Text(summary, color = ink.copy(alpha = .76f),
                    style = MaterialTheme.typography.bodySmall, fontFamily = art.typeface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!note.linkUrl.isNullOrBlank()) Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Icon(Icons.Outlined.OpenInNew, null, Modifier.size(15.dp), tint = accent)
                    Text(note.linkText?.ifBlank { null } ?: Strings.viewDetails, color = accent,
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.widthIn(max = 88.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Outlined.Visibility, null, Modifier.size(20.dp), tint = accent)
                Text(if (sample) Strings.announcementSample else Strings.preview, style = MaterialTheme.typography.labelMedium,
                    color = accent, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun AnnouncementWriting(note: Announcement, sample: Boolean, change: (Announcement) -> Unit) {
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        WtaTextField(note.title, { change(note.copy(title = it)) },
            Modifier.fillMaxWidth().wtaSettingAnchor(Strings.announcementTitle),
            label = Strings.announcementTitle, singleLine = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).wtaSettingAnchor(Strings.announcementContentHtml)) {
                WtaAdaptiveChoices(listOf(Strings.announcementPlainText, "HTML"), if (note.contentIsHtml) 1 else 0, true) {
                    change(note.copy(contentIsHtml = it == 1))
                }
            }
            if (sample) TextButton(onClick = {
                change(note.copy(title = Strings.announcementWelcome, content = Strings.announcementWelcomeText))
            }, modifier = Modifier.widthIn(max = 124.dp)) { Text(Strings.announcementUseWelcome) }
            else if (!note.contentIsHtml) Text("${note.content.length}/500", style = MaterialTheme.typography.labelMedium,
                color = if (note.content.length > 500) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (note.contentIsHtml) {
            AnnouncementMarkup(note.content) { change(note.copy(content = it)) }
            if (LocalShowDescriptions.current) Text(Strings.announcementContentHtmlDesc,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            WtaTextField(note.content, { change(note.copy(content = it)) },
                Modifier.fillMaxWidth().wtaSettingAnchor(Strings.announcementContent),
                label = Strings.announcementContent, minLines = 3, maxLines = 7,
                textStyle = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun AnnouncementMarkup(source: String, change: (String) -> Unit) {
    var editor by remember { mutableStateOf(TextFieldValue(source)) }
    val value = if (editor.text == source) editor else TextFieldValue(source, TextRange(source.length))
    fun update(next: TextFieldValue) {
        editor = next
        if (source != next.text) change(next.text)
    }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    Column(Modifier.wtaSettingAnchor(Strings.announcementContent)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("b", "i", "h2", "p", "br", "ul", "blockquote").forEach { tag ->
                TextButton(onClick = {
                    val start = value.selection.min
                    val end = value.selection.max
                    val open = if (tag == "ul") "<ul><li>" else "<$tag>"
                    val close = when (tag) { "br" -> ""; "ul" -> "</li></ul>"; else -> "</$tag>" }
                    val text = value.text.replaceRange(start, end, open + value.text.substring(start, end) + close)
                    update(TextFieldValue(text, TextRange(start + open.length, end + open.length)))
                    focus.requestFocus()
                }, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.defaultMinSize(minWidth = 42.dp)) {
                    Text("<$tag>", fontFamily = FontFamily.Monospace)
                }
            }
        }
        TextField(value, ::update, Modifier.fillMaxWidth().focusRequester(focus),
            label = { Text(Strings.announcementContent) }, minLines = 3, maxLines = 9,
            shape = MaterialTheme.shapes.medium,
            colors = TextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent
            ),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
    }
}

@Composable
private fun AnnouncementDesign(note: Announcement, config: AnnouncementConfig, change: (Announcement) -> Unit) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = IconStorage.saveIconFromUri(context, uri)
            if (saved != null) change(note.copy(customIconPath = saved))
            else android.widget.Toast.makeText(context, Strings.failedSaveIcon, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val colors = MaterialTheme.colorScheme
    val styles = announcementStyles()
    val columns = if (LocalDensity.current.fontScale > 1.12f || styles.any { it.second.length > 3 }) 2 else 5
    Column(Modifier.fillMaxWidth().wtaSettingAnchor(Strings.fwSectionAppearance)) {
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            styles.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    group.forEach { (style, label) ->
                        val art = style.palette(MaterialTheme.colorScheme)
                        val active = style == note.template
                        TonalToggleButton(
                            checked = active, onCheckedChange = { if (it) change(note.copy(template = style)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                                role = Role.RadioButton
                                selected = active
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            shapes = ToggleButtonDefaults.shapes(checkedShape = androidx.compose.foundation.shape.CircleShape),
                            colors = tonalChoiceColors()
                        ) {
                            Text(label, style = MaterialTheme.typography.labelLarge, fontFamily = art.typeface,
                                fontWeight = art.weight, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        WtaToggleRow(icon = Icons.Outlined.Image, title = Strings.announcementShowIcon,
            checked = note.showIcon, onCheckedChange = { change(note.copy(showIcon = it)) })
        WtaReveal(wtaSettingChildrenVisible(Strings.announcementShowIcon, note.showIcon)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnnouncementBadge(config, colors.primary, Modifier.size(40.dp))
                TextButton(onClick = { picker.launch("image/*") },
                    modifier = Modifier.weight(1f).wtaSettingAnchor(Strings.announcementCustomIcon)) {
                    Text(Strings.announcementCustomIcon)
                }
                if (note.customIconPath != null) IconButton(onClick = { change(note.copy(customIconPath = null)) }) {
                    Icon(Icons.Outlined.DeleteOutline, Strings.announcementRemoveCustomIcon, tint = colors.error)
                }
            }
        }
    }
}

@Composable
private fun AnnouncementActions(note: Announcement, change: (Announcement) -> Unit) {
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
        WtaTextField(note.linkUrl.orEmpty(), { change(note.copy(linkUrl = it.ifBlank { null })) },
            Modifier.fillMaxWidth().wtaSettingAnchor(Strings.linkUrl),
            label = Strings.linkUrl, placeholder = "https://…", leadingIcon = Icons.Outlined.Link, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        AnimatedVisibility(wtaSettingChildrenVisible(Strings.linkUrl, !note.linkUrl.isNullOrBlank()),
            enter = CardExpandTransition, exit = CardCollapseTransition) {
            WtaTextField(note.linkText.orEmpty(), { change(note.copy(linkText = it.ifBlank { null })) },
                Modifier.fillMaxWidth().wtaSettingAnchor(Strings.linkButtonText),
                label = Strings.linkButtonText, placeholder = Strings.viewDetails, singleLine = true)
        }
        WtaLabeledChoices(Strings.displayFrequency, listOf(Strings.showOnce, Strings.announcementRepeat),
            if (note.showOnce) 0 else 1) { change(note.copy(showOnce = it == 0)) }
        Text(Strings.announcementClose, Modifier.wtaSettingAnchor(Strings.announcementClose),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        WtaOptionGrid(listOf(
            WtaOption(Strings.announcementConfirm, note.requireConfirmation) { change(note.copy(requireConfirmation = it)) },
            WtaOption(Strings.announcementOptOut, !note.showOnce && note.allowNeverShow, enabled = !note.showOnce) {
                change(note.copy(allowNeverShow = it))
            }
        ), 2)
    }
}

@Composable
private fun AnnouncementTiming(note: Announcement, change: (Announcement) -> Unit) {
    val intervals = (listOf(0, 1, 3, 5, 10, 15, 30, 60) + note.triggerIntervalMinutes).distinct().sorted()
    Column(Modifier.wtaSettingAnchor(Strings.announcementTriggerSettings)) {
        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
            WtaOptionGrid(listOf(
                WtaOption(Strings.announcementTriggerOnLaunch, note.triggerOnLaunch, Icons.Outlined.RocketLaunch) {
                    change(note.copy(triggerOnLaunch = it))
                },
                WtaOption(Strings.announcementTriggerOnNoNetwork, note.triggerOnNoNetwork, Icons.Outlined.CloudOff) {
                    change(note.copy(triggerOnNoNetwork = it))
                }
            ), 2)
            Text(Strings.announcementTriggerInterval, Modifier.wtaSettingAnchor(Strings.announcementTriggerInterval),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            WtaOptionGrid(intervals.map { minutes ->
                WtaOption(if (minutes == 0) Strings.announcementIntervalDisabled else "$minutes ${Strings.minutesShort}",
                    note.triggerIntervalMinutes == minutes) { change(note.copy(triggerIntervalMinutes = minutes)) }
            }, 4, singleChoice = true, compact = true)
            if (!note.triggerOnLaunch && !note.triggerOnNoNetwork && note.triggerIntervalMinutes == 0) {
                Text(Strings.announcementNoTrigger, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        WtaReveal(wtaSettingChildrenVisible(Strings.announcementTriggerInterval, note.triggerIntervalMinutes > 0)) {
            WtaToggleRow(title = Strings.announcementTriggerIntervalIncludeLaunch,
                subtitle = Strings.announcementTriggerIntervalHint.ifDescriptionsShown(),
                enabled = note.triggerIntervalMinutes > 0, icon = Icons.Outlined.PlayCircle,
                checked = note.triggerIntervalIncludeLaunch,
                onCheckedChange = { change(note.copy(triggerIntervalIncludeLaunch = it)) })
        }
    }
}
