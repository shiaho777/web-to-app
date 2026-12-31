package com.webtoapp.ui.agent.components

import com.webtoapp.ui.screens.ToolGlyph
import com.webtoapp.ui.screens.ToolSecondary
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.webtoapp.core.agent.session.AgentSession
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.agent.AgentUiState
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AgentWelcome(
    state: AgentUiState,
    onPickSession: (String) -> Unit,
    onOpenSessions: () -> Unit,
    onFillComposer: (String) -> Unit,
    onOpenModel: () -> Unit,
    onOpenContext: () -> Unit,
    onOpenTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val recent = remember(state.sessions) {
        state.sessions.filter { it.messages.isNotEmpty() }
            .sortedWith(compareByDescending<AgentSession> { it.pinned }.thenByDescending { it.updatedAt })
            .take(3)
    }
    var tab by rememberSaveable { mutableIntStateOf(if (state.selectedContextCount > 0) 1 else 0) }
    val motion = MaterialTheme.motionScheme
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.Small),
        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
    ) {
        item("welcome") {
            Column(Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Tiny, vertical = WtaSpacing.Small)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        Strings.agentHomeTitle,
                        modifier = Modifier.align(Alignment.CenterVertically),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    ToolSecondary(
                        onOpenTools, Strings.agentToolsTitle,
                        size = WtaButtonSize.Small,
                        leadingIcon = Icons.Outlined.Build
                    )
                }
                if (LocalShowDescriptions.current) {
                    Text(
                        if (state.modelMissing) Strings.agentSetupHint else Strings.agentHomeSubtitle,
                        modifier = Modifier.padding(top = WtaSpacing.Small),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.modelMissing) {
                    WtaButton(
                        onOpenModel, Strings.addModel, Modifier.padding(top = WtaSpacing.Medium),
                        leadingIcon = Icons.Outlined.Add
                    )
                }
            }
        }
        item("tasks") {
            WtaTabRow(
                listOf(WtaTab(Strings.agentCreateTab), WtaTab(Strings.agentImproveTab)),
                tab, { tab = it }
            )
            Spacer(Modifier.height(WtaSpacing.Small))
            WtaSettingCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                            .using(SizeTransform { _, _ -> motion.defaultSpatialSpec() })
                    },
                    label = "Agent tasks"
                ) { page ->
                    Column {
                        if (page == 1) {
                            WtaSettingRow(
                                title = Strings.agentContextChipLabel,
                                subtitle = Strings.agentPickContext.ifDescriptionsShown(),
                                iconContent = { ToolGlyph(Icons.Outlined.FolderOpen) }, showIconPlate = false,
                                onClick = onOpenContext
                            ) {
                                if (state.selectedContextCount > 0) {
                                    Text(state.selectedContextCount.toString(), color = MaterialTheme.colorScheme.primary)
                                } else {
                                    Icon(Icons.Outlined.Add, null)
                                }
                            }
                            WtaSectionDivider()
                        }
                        val tasks = if (page == 0) listOf(
                            StarterTask(Strings.agentStarterTodoLabel, Strings.agentStarterPrompt1, Icons.Outlined.Checklist),
                            StarterTask(Strings.agentStarterPortfolioLabel, Strings.agentStarterPrompt2, Icons.Outlined.Web),
                            StarterTask(Strings.agentStarterHtmlLabel, Strings.agentStarterPrompt3, Icons.Outlined.Code),
                            StarterTask(Strings.agentStarterLandingLabel, Strings.agentStarterPrompt4, Icons.Outlined.Smartphone)
                        ) else listOf(
                            StarterTask(Strings.agentLayoutTask, Strings.agentLayoutPrompt, Icons.Outlined.PhoneAndroid),
                            StarterTask(Strings.agentSpeedTask, Strings.agentSpeedPrompt, Icons.Outlined.Speed),
                            StarterTask(Strings.agentExportTask, Strings.agentExportPrompt, Icons.AutoMirrored.Outlined.FactCheck)
                        )
                        tasks.forEachIndexed { index, task ->
                            if (index > 0) WtaSectionDivider()
                            WtaSettingRow(
                                title = task.label,
                                subtitle = task.prompt.ifDescriptionsShown(),
                                iconContent = { ToolGlyph(task.icon) }, showIconPlate = false,
                                onClick = { onFillComposer(task.prompt) }
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item("recent") {
                WtaSettingCard {
                    Row(
                        Modifier.padding(start = WtaSpacing.RowHorizontal, end = WtaSpacing.Small),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(Strings.agentHomeRecentTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        WtaButton(onOpenSessions, Strings.agentHomeRecentSeeAll, variant = WtaButtonVariant.Text)
                    }
                    recent.forEach { session ->
                        WtaSectionDivider()
                        RecentSessionRow(session) { onPickSession(session.id) }
                    }
                }
            }
        }
    }
}

private data class StarterTask(val label: String, val prompt: String, val icon: ImageVector)

@Composable
private fun RecentSessionRow(session: AgentSession, onClick: () -> Unit) {
    WtaSettingRow(
        title = session.title.ifBlank { Strings.agentHomeUntitledSession },
        subtitle = agentSessionSubtitle(session),
        icon = if (session.pinned) Icons.Outlined.PushPin else Icons.Outlined.History,
        showIconPlate = false,
        titleMaxLines = 1,
        subtitleMaxLines = 1,
        titleStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        onClick = onClick
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(WtaSize.IconSmall)
        )
    }
}
