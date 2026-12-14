package com.webtoapp.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.progressMotionEnabled
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class OnboardingPage(
    val icon: ImageVector,
    val title: String,
    val body: String
)

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val pages = listOf(
        OnboardingPage(Icons.Outlined.PhoneAndroid, Strings.onboardingPage1Title, Strings.onboardingPage1Body),
        OnboardingPage(Icons.Outlined.Android, Strings.onboardingPage2Title, Strings.onboardingPage2Body),
        OnboardingPage(Icons.Outlined.Extension, Strings.onboardingPage3Title, Strings.onboardingPage3Body)
    )
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val animated = progressMotionEnabled()
    val snapSpec = motion.defaultSpatialSpec<Float>()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onFinished) {
                    Text(Strings.onboardingSkip)
                }
            }

            HorizontalPager(
                state = pagerState,
                flingBehavior = PagerDefaults.flingBehavior(pagerState, snapAnimationSpec = snapSpec),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { pageIndex ->
                val page = pages[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .graphicsLayer {
                                val distance = if (animated) {
                                    abs(pagerState.getOffsetDistanceInPages(pageIndex)).coerceAtMost(1f)
                                } else 0f
                                scaleX = 1f - distance * 0.12f
                                scaleY = scaleX
                                alpha = 1f - distance * 0.4f
                            }
                            .clip(CircleShape)
                            .background(colors.primary.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = colors.primary
                        )
                    }
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Canvas(Modifier.size(width = (16 * pages.size - 6).dp, height = 10.dp)) {
                val position = pagerState.currentPage + if (animated) pagerState.currentPageOffsetFraction else 0f
                repeat(pages.size) { index ->
                    val weight = (1f - abs(position - index)).coerceIn(0f, 1f)
                    val x = (5 + 16 * index).dp.toPx()
                    drawCircle(
                        color = lerp(colors.surfaceContainerHighest, colors.primary, weight),
                        radius = (4f + weight).dp.toPx(),
                        center = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - x else x, center.y)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            val isLastPage = pagerState.settledPage == pages.lastIndex
            WtaButton(
                onClick = {
                    val page = pagerState.settledPage
                    if (page == pages.lastIndex && pagerState.currentPage == page) {
                        onFinished()
                    } else {
                        val next = (page + 1).coerceAtMost(pages.lastIndex)
                        scope.launch {
                            if (animated) pagerState.animateScrollToPage(next, animationSpec = snapSpec)
                            else pagerState.scrollToPage(next)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                AnimatedContent(
                    targetState = isLastPage,
                    transitionSpec = {
                        (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())).using(null)
                    },
                    label = "onboardingAction"
                ) { last ->
                    Text(
                        text = if (last) Strings.onboardingStart else Strings.onboardingNext,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
