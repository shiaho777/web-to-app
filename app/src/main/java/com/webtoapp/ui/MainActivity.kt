package com.webtoapp.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import com.webtoapp.ui.design.MotionFrameClock
import com.webtoapp.WebToAppApplication
import com.webtoapp.core.agent.mcp.HostMcpController
import com.webtoapp.core.agent.permission.ChoiceRequest
import com.webtoapp.core.agent.permission.PermissionRequest
import com.webtoapp.core.i18n.InitializeLanguage
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.onboarding.OnboardingPrefs
import com.webtoapp.ui.agent.components.ChoiceBottomSheet
import com.webtoapp.ui.agent.components.PermissionDialog
import com.webtoapp.ui.components.FirstLaunchLanguageScreen
import com.webtoapp.ui.components.HostStartupPermissionGuide
import com.webtoapp.ui.animation.DialogBackdrop
import com.webtoapp.ui.animation.StartupPage
import com.webtoapp.ui.animation.StartupTransition
import com.webtoapp.ui.design.LocalDialogBackdrop
import com.webtoapp.ui.navigation.AppNavigation
import com.webtoapp.ui.shared.configureEdgeToEdge
import com.webtoapp.ui.shell.ShellActivity
import com.webtoapp.ui.theme.CircularRevealOverlay
import com.webtoapp.ui.theme.LocalThemeRevealState
import com.webtoapp.ui.appearance.HostAppearanceTheme
import com.webtoapp.ui.theme.rememberThemeRevealState
import com.webtoapp.ui.webview.WebViewActivity
import com.webtoapp.ui.viewmodel.MainViewModel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.koin.androidx.compose.koinViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.lifecycle("MainActivity", "onCreate", "savedInstanceState=${savedInstanceState != null}")

        if (!isTaskRoot &&
            intent?.action == Intent.ACTION_MAIN &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true
        ) {
            AppLogger.i(
                "MainActivity",
                "Spurious launcher relaunch detected (task root exists), finishing to let system bring existing task forward"
            )
            finish()
            return
        }

        val isShell = try {
            val shellManager = WebToAppApplication.shellMode
            val result = shellManager.isShellMode()
            AppLogger.d("MainActivity", "Shell mode check: isShellMode=$result")
            result
        } catch (e: Exception) {
            AppLogger.e("MainActivity", "Shell mode check failed", e)
            false
        } catch (e: Error) {
            AppLogger.e("MainActivity", "Shell mode check critical error", Error(e))
            false
        }

        if (isShell) {

            AppLogger.i("MainActivity", "Entering shell mode, redirecting to ShellActivity")
            try {
                startActivity(Intent(this, ShellActivity::class.java))
                finish()
                return
            } catch (e: Exception) {
                AppLogger.e("MainActivity", "Failed to start ShellActivity", e)

            }
        }

        if (handleIncomingUrlIntent(intent)) {
            return
        }

        AppLogger.i("MainActivity", "Normal mode, showing main UI")

        try {
            configureEdgeToEdge()
        } catch (e: Exception) {
            AppLogger.w("MainActivity", "enableEdgeToEdge failed", e)
        }

        var navigation: NavController? = null
        val source = checkNotNull(AndroidUiDispatcher.CurrentThread[MonotonicFrameClock])
        val clock = MotionFrameClock(source) {
            lifecycle.currentState == Lifecycle.State.RESUMED &&
                navigation?.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.STARTED
        }
        val recomposer = window.decorView.createLifecycleAwareWindowRecomposer(clock, lifecycle)
        setContent(parent = recomposer) {
            val hasSelectedLanguage = InitializeLanguage()
            val context = LocalContext.current
            val onboardingPrefs = remember { OnboardingPrefs.getInstance(context) }
            val onboardingCompleted by remember {
                onboardingPrefs.completedFlow.map<Boolean, Boolean?> { it }
            }.collectAsState(initial = null)
            val startupReady = hasSelectedLanguage == true && onboardingCompleted == true
            if (startupReady) {
                val home = koinViewModel<MainViewModel>()
                LaunchedEffect(home) {
                    home.webAppSummaries.filterNotNull().first()
                }
            }
            val themeRevealState = rememberThemeRevealState()

            HostAppearanceTheme { isDarkTheme ->

                val themeColors = MaterialTheme.colorScheme
                LaunchedEffect(isDarkTheme, themeColors.background) {
                    val bg = themeColors.background.toArgb()
                    configureEdgeToEdge(bg)
                    if (android.os.Build.VERSION.SDK_INT in 29..34) {
                        window.isStatusBarContrastEnforced = false
                        window.isNavigationBarContrastEnforced = false
                    }
                    window.decorView.setBackgroundColor(bg)
                }

                var firstEditor by rememberSaveable { mutableStateOf<String?>(null) }
                val startupPage = when {
                    hasSelectedLanguage == false -> StartupPage.Language
                    hasSelectedLanguage == true && onboardingCompleted == false -> StartupPage.Onboarding
                    startupReady -> StartupPage.Home
                    else -> StartupPage.Loading
                }

                CompositionLocalProvider(
                    LocalDialogBackdrop provides @Composable { DialogBackdrop() },
                    LocalThemeRevealState provides themeRevealState
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {

                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            StartupTransition(startupPage) { page ->
                                when (page) {
                                    StartupPage.Loading -> Unit
                                    StartupPage.Language -> FirstLaunchLanguageScreen()
                                    StartupPage.Onboarding -> com.webtoapp.ui.components.OnboardingScreen(
                                        onFinished = { editor ->
                                            firstEditor = editor
                                            onboardingPrefs.setCompleted(true)
                                        }
                                    )
                                    StartupPage.Home -> AppNavigation(
                                        onControllerChanged = { navigation = it },
                                        initialEditor = firstEditor,
                                        onEditorOpened = { firstEditor = null },
                                        startupDialogs = { messages ->
                                            if (startupReady) HostStartupPermissionGuide(onboardingPrefs, messages)
                                        }
                                    )
                                }
                            }
                        }

                        CircularRevealOverlay(revealState = themeRevealState)
                    }
                }

                var mcpPermission by remember { mutableStateOf<PermissionRequest?>(null) }
                var mcpChoice by remember { mutableStateOf<ChoiceRequest?>(null) }
                LaunchedEffect(Unit) {
                    launch {
                        HostMcpController.prompter.requests.collect { mcpPermission = it }
                    }
                    launch {
                        HostMcpController.prompter.choices.collect { mcpChoice = it }
                    }
                }
                mcpPermission?.let { req ->
                    PermissionDialog(req) { response ->
                        mcpPermission = null
                        HostMcpController.prompter.respond(req.toolCallId, response)
                    }
                }
                mcpChoice?.let { req ->
                    ChoiceBottomSheet(req) { response ->
                        mcpChoice = null
                        HostMcpController.prompter.respondChoice(req.id, response)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLogger.lifecycle("MainActivity", "onStart")
    }

    override fun onResume() {
        super.onResume()
        AppLogger.lifecycle("MainActivity", "onResume")
    }

    override fun onPause() {
        AppLogger.lifecycle("MainActivity", "onPause")
        super.onPause()
    }

    override fun onStop() {
        AppLogger.lifecycle("MainActivity", "onStop")
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppLogger.lifecycle("MainActivity", "onNewIntent")
        setIntent(intent)

        val isShell = try {
            WebToAppApplication.shellMode.isShellMode()
        } catch (e: Exception) {
            AppLogger.e("MainActivity", "Shell mode re-check failed in onNewIntent", e)
            false
        } catch (e: Error) {
            AppLogger.e("MainActivity", "Shell mode re-check critical error in onNewIntent", Error(e))
            false
        }

        if (isShell) {
            AppLogger.i("MainActivity", "Shell mode onNewIntent, redirecting to ShellActivity")
            try {
                startActivity(Intent(this, ShellActivity::class.java).apply {
                    action = intent.action
                    data = intent.data
                    flags = intent.flags
                    intent.extras?.let { putExtras(it) }
                })
                finish()
                return
            } catch (e: Exception) {
                AppLogger.e("MainActivity", "Failed to redirect ShellActivity from onNewIntent", e)
            }
        }

        handleIncomingUrlIntent(intent)
    }

    private fun handleIncomingUrlIntent(intent: Intent?): Boolean {
        if (intent == null) return false

        val url: String? = when (intent.action) {
            Intent.ACTION_VIEW -> {

                intent.data?.toString()
            }
            Intent.ACTION_SEND -> {

                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                extractUrlFromText(sharedText)
            }
            else -> null
        }

        if (!url.isNullOrBlank() && (url.startsWith("http://") || url.startsWith("https://"))) {
            AppLogger.i("MainActivity", "Handling incoming URL intent: $url")
            WebViewActivity.startWithUrl(this, url)

            return true
        }

        return false
    }

    private fun extractUrlFromText(text: String?): String? {
        if (text.isNullOrBlank()) return null

        val trimmed = text.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {

            return trimmed.split("\\s".toRegex()).firstOrNull()
        }

        val urlPattern = Regex("https?://[^\\s]+")
        return urlPattern.find(text)?.value
    }

    override fun onDestroy() {
        AppLogger.lifecycle("MainActivity", "onDestroy")
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        AppLogger.lifecycle("MainActivity", "onSaveInstanceState")
        super.onSaveInstanceState(outState)
    }
}
