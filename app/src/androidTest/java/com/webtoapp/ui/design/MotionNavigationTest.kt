package com.webtoapp.ui.design

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.webtoapp.ui.MainActivity
import com.webtoapp.ui.animation.rememberPageTransitions
import com.webtoapp.ui.navigation.popBackStackSafely
import com.webtoapp.ui.theme.WebToAppTheme
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.yield
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MotionNavigationTest {
    @Test
    fun rapidReturnOnlyPopsTheVisibleDestinationOnce() {
        val result = CompletableFuture<Boolean>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    WebToAppTheme { _ ->
                        val nav = rememberNavController()
                        val motion = rememberPageTransitions()
                        NavHost(
                            nav, "home", enterTransition = { motion.enter }, exitTransition = { motion.exit },
                            popEnterTransition = { motion.popEnter }, popExitTransition = { motion.popExit }
                        ) {
                            composable("home") { Text("Home") }
                            composable("next") { Text("Next") }
                        }
                        LaunchedEffect(nav) {
                            withFrameNanos {}
                            nav.navigate("next")
                            val source = checkNotNull(nav.currentBackStackEntry)
                            withFrameNanos {}
                            val starting = source.lifecycle.currentState == Lifecycle.State.STARTED
                            val returned = nav.popBackStackSafely(source)
                            nav.navigate("next")
                            val latest = nav.currentBackStackEntry
                            val ignored = !nav.popBackStackSafely(source)
                            result.complete(starting && returned && ignored && latest !== source && nav.currentBackStackEntry === latest)
                        }
                    }
                }
            }
            check(result.get(10, TimeUnit.SECONDS))
        }
    }

    @Test
    fun distantTabsReverseWithoutSkippingTheIndicatorOrLosingTheLastTap() {
        val result = CompletableFuture<Boolean>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    WebToAppTheme { _ ->
                        val pager = rememberPagerState { 5 }
                        val motion = remember(pager) { PagerTabMotion(pager) }
                        val scope = rememberCoroutineScope()
                        val spec = mochiSpecs().settle
                        Column {
                            WtaTabRow(List(5) { WtaTab(it.toString()) }, motion.requested ?: pager.currentPage,
                                { motion.select(scope, it, spec) }, indicatorPosition = { motion.position })
                            HorizontalPager(pager, Modifier.fillMaxSize()) { Text("Panel $it") }
                        }
                        LaunchedEffect(motion) {
                            withFrameNanos {}
                            motion.select(scope, 4, spec)
                            yield()
                            val continuous = abs(motion.position) < .1f
                            repeat(4) { withFrameNanos {} }
                            motion.select(scope, 0, spec)
                            withFrameNanos {}
                            motion.select(scope, 4, spec)
                            motion.select(scope, 1, spec)
                            repeat(75) { withFrameNanos {} }
                            result.complete(continuous && motion.requested == null && pager.settledPage == 1 &&
                                abs(motion.position - 1f) < .001f)
                        }
                    }
                }
            }
            check(result.get(12, TimeUnit.SECONDS))
        }
    }
}
