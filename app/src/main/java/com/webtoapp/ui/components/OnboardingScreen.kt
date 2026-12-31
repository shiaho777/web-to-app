package com.webtoapp.ui.components

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.animation.startupActionColors
import com.webtoapp.ui.animation.tourPageMotion
import com.webtoapp.ui.appearance.AppearancePalette
import com.webtoapp.ui.appearance.ThemeChoices
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaButtonSize
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSelectableRow
import com.webtoapp.ui.design.WtaSettingCard
import com.webtoapp.ui.design.WtaSettingRow
import com.webtoapp.ui.design.WtaSize
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.progressMotionEnabled
import com.webtoapp.ui.navigation.Routes
import com.webtoapp.ui.screens.CreateRoute
import com.webtoapp.ui.screens.HomeTypeIcon
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ThemeManager
import com.webtoapp.ui.theme.ifDescriptionsShown
import kotlinx.coroutines.launch
import java.io.IOException

private enum class TourPage(val title: () -> String, val description: () -> String) {
    Appearance(Strings::onboardingPage1Title, Strings::onboardingPage1Body),
    Source(Strings::onboardingPage2Title, Strings::onboardingPage2Body),
    Steps(Strings::onboardingPage3Title, Strings::onboardingPage3Body)
}

internal enum class FirstProject(val source: CreateRoute, val editor: String, val instruction: () -> String) {
    Website(CreateRoute.Web, Routes.CREATE_APP, Strings::onboardingWebsite),
    Html(CreateRoute.Html, Routes.CREATE_HTML_APP, Strings::onboardingHtml),
    Frontend(CreateRoute.Frontend, Routes.CREATE_FRONTEND_APP, Strings::onboardingFrontend),
    MultiWeb(CreateRoute.MultiWeb, Routes.CREATE_MULTI_WEB_APP, Strings::onboardingMultiWeb),
    Gallery(CreateRoute.Gallery, Routes.CREATE_GALLERY_APP, Strings::onboardingGallery)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnboardingScreen(replay: Boolean = false, onFinished: suspend (String?) -> Unit) {
    val pager = rememberPagerState { TourPage.entries.size }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val animated = progressMotionEnabled()
    val snap = motion.defaultSpatialSpec<Float>()
    var project by rememberSaveable { mutableStateOf(FirstProject.Website) }
    var finishing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val lastPage = pager.settledPage == TourPage.Steps.ordinal

    fun finish(editor: String?) {
        if (finishing) return
        finishing = true
        failed = false
        scope.launch {
            try {
                onFinished(editor)
            } catch (_: IOException) {
                finishing = false
                failed = true
            }
        }
    }

    fun goTo(index: Int) {
        if (finishing) return
        scope.launch {
            if (animated) pager.animateScrollToPage(index, animationSpec = snap)
            else pager.scrollToPage(index)
        }
    }

    BackHandler(enabled = pager.currentPage > 0 || finishing) {
        goTo((pager.currentPage - 1).coerceAtLeast(0))
    }

    Box(
        Modifier.fillMaxSize().background(colors.background).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = pager.currentPage > 0,
                    enter = expandHorizontally(motion.fastSpatialSpec(), Alignment.Start) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkHorizontally(motion.fastSpatialSpec(), Alignment.Start) + fadeOut(motion.fastEffectsSpec())
                ) {
                    WtaIconButton(
                        onClick = { goTo((pager.currentPage - 1).coerceAtLeast(0)) },
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = Strings.previousStep,
                        enabled = !finishing
                    )
                }
                Text(
                    text = Strings.featureTourTitle,
                    modifier = Modifier.padding(start = WtaSpacing.Small),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = colors.onSurface
                )
                Text(
                    text = "${pager.currentPage + 1} / ${pager.pageCount}",
                    modifier = Modifier.padding(start = WtaSpacing.Small).weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
                TextButton(
                    enabled = !finishing,
                    colors = ButtonDefaults.textButtonColors(disabledContentColor = colors.primary),
                    onClick = { finish(null) }
                ) {
                    Text(
                        when {
                            replay -> Strings.close
                            lastPage -> Strings.myApps
                            else -> Strings.onboardingSkip
                        }
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TourPage.entries.forEachIndexed { index, page ->
                    val title = page.title()
                    val distance = kotlin.math.abs(pager.currentPage + pager.currentPageOffsetFraction - index)
                    val emphasis = if (animated) 1f - distance.coerceIn(0f, 1f)
                        else if (pager.currentPage == index) 1f else 0f
                    Box(
                        Modifier.size(48.dp).selectable(
                            selected = pager.currentPage == index,
                            enabled = !finishing, role = Role.Tab, onClick = { goTo(index) }
                        ).semantics { contentDescription = title },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(Modifier.width(10.dp + 22.dp * emphasis).height(10.dp)
                            .background(lerp(colors.surfaceContainerHighest, colors.primary, emphasis), CircleShape))
                    }
                }
            }
            HorizontalPager(
                state = pager,
                userScrollEnabled = !finishing,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = snap),
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) { index ->
                val page = TourPage.entries[index]
                Column(
                    Modifier.fillMaxSize().tourPageMotion(pager, index)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = WtaSpacing.ScreenHorizontal, vertical = WtaSpacing.ExtraLarge),
                    verticalArrangement = Arrangement.spacedBy(WtaSpacing.SectionGap, Alignment.CenterVertically)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.Small)
                            .padding(bottom = WtaSpacing.Small),
                        verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                    ) {
                        Text(
                            page.title(),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineMediumEmphasized,
                            color = colors.onSurface
                        )
                        if (LocalShowDescriptions.current) {
                            Text(page.description(), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                        }
                    }
                    when (page) {
                        TourPage.Appearance -> TourAppearance()
                        TourPage.Source -> TourSources(project) { project = it }
                        TourPage.Steps -> TourSteps(project) { goTo(TourPage.Source.ordinal) }
                    }
                }
            }
            if (failed) {
                Text(
                    Strings.saveFailed,
                    Modifier.padding(horizontal = WtaSpacing.ScreenHorizontal)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    color = colors.error
                )
            }
            WtaButton(
                onClick = {
                    if (lastPage && pager.currentPage == pager.settledPage && !pager.isScrollInProgress) {
                        finish(if (replay) null else project.editor)
                    } else if (!lastPage) {
                        goTo(pager.settledPage + 1)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal)
                    .padding(top = WtaSpacing.Small, bottom = WtaSpacing.ScreenVertical),
                enabled = !finishing,
                colors = startupActionColors(),
                size = WtaButtonSize.Large
            ) {
                Crossfade(
                    targetState = when {
                        !lastPage -> Strings.onboardingNext
                        replay -> Strings.done
                        else -> Strings.onboardingStart
                    },
                    animationSpec = motion.fastEffectsSpec(),
                    label = "tourAction"
                ) { label ->
                    Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(WtaSpacing.Small))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(WtaSize.Icon))
            }
        }
    }
}

@Composable
private fun TourAppearance() {
    val manager = ThemeManager.getInstance(LocalContext.current)
    val mode by manager.darkModeFlow.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    ThemeChoices(mode) { selected -> scope.launch { manager.setDarkMode(selected) } }
    AppearancePalette()
}

@Composable
private fun TourSources(selected: FirstProject, select: (FirstProject) -> Unit) {
    WtaSettingCard(
        modifier = Modifier.selectableGroup(),
        contentPadding = PaddingValues(WtaSpacing.Tiny)
    ) {
        FirstProject.entries.forEachIndexed { index, project ->
            if (index > 0) WtaSectionDivider()
            WtaSelectableRow(
                title = project.source.title(),
                subtitle = project.source.description().ifDescriptionsShown(),
                selected = project == selected,
                onClick = { select(project) },
                leading = { ProjectTypeIcon(project) }
            )
        }
    }
}

@Composable
private fun ProjectTypeIcon(project: FirstProject) {
    HomeTypeIcon(project.source.type, Modifier.size(WtaSize.IconPlate), Modifier.size(WtaSize.Icon))
}

@Composable
private fun TourSteps(project: FirstProject, editSource: () -> Unit) {
    WtaSettingCard {
        WtaSettingRow(
            title = project.source.title(),
            subtitle = project.instruction().ifDescriptionsShown(),
            iconContent = { ProjectTypeIcon(project) },
            showIconPlate = false,
            onClick = editSource
        ) {
            Icon(Icons.Outlined.Edit, Strings.previousStep, Modifier.size(WtaSize.Icon))
        }
        WtaSectionDivider()
        WtaSettingRow(
            title = Strings.btnPreview,
            subtitle = Strings.onboardingPreview.ifDescriptionsShown(),
            icon = Icons.Outlined.Visibility
        )
        WtaSectionDivider()
        WtaSettingRow(
            title = Strings.buildDialogTitle,
            subtitle = Strings.onboardingBuild.ifDescriptionsShown(),
            icon = Icons.Outlined.Android
        )
    }
    if (LocalShowDescriptions.current) {
        WtaSettingCard {
            WtaSettingRow(
                title = Strings.dataBackupTitle,
                subtitle = Strings.onboardingBackup,
                icon = Icons.Outlined.Backup,
                showIconPlate = false
            )
        }
    }
}
