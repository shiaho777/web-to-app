package com.webtoapp.ui.splash

import android.content.Intent
import com.webtoapp.core.logging.AppLogger
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.webtoapp.core.appmodifier.AppModifyPayload
import com.webtoapp.data.model.Announcement
import com.webtoapp.data.model.SplashConfig
import com.webtoapp.data.model.SplashOrientation
import com.webtoapp.data.model.SplashType
import com.webtoapp.ui.components.announcement.toUiTemplate
import com.webtoapp.ui.design.WtaButton
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.appearance.HostAppearanceTheme
import com.webtoapp.util.normalizeExternalIntentUrl
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class SplashLauncherActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PAYLOAD_JSON = "app_modify_payload"
        const val EXTRA_PAYLOAD_SIGNATURE = "app_modify_payload_sig"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val payloadJson = intent.getStringExtra(EXTRA_PAYLOAD_JSON)
        if (!com.webtoapp.core.appmodifier.PayloadIntegrity.verify(
                this, payloadJson, intent.getStringExtra(EXTRA_PAYLOAD_SIGNATURE)
            )
        ) {
            AppLogger.w("SplashLauncherActivity", "Rejected unsigned or tampered payload, finishing")
            finish()
            return
        }

        val payload = AppModifyPayload.fromJson(payloadJson)
        if (payload == null || payload.targetPackage.isBlank()) {
            AppLogger.w("SplashLauncherActivity", "Missing or invalid payload, finishing")
            finish()
            return
        }

        val splashPath = payload.splashConfig.mediaPath
        val hasValidSplash = payload.splashEnabled &&
            splashPath != null &&
            File(splashPath).exists()

        if (hasValidSplash && payload.splashConfig.orientation == SplashOrientation.LANDSCAPE) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }

        setContent {
            HostAppearanceTheme { _ ->
                SplashLauncherScreen(
                    payload = payload,
                    hasValidSplash = hasValidSplash,
                    onLaunchTarget = { launchTargetApp(payload.targetPackage) }
                )
            }
        }
    }

    private fun launchTargetApp(packageName: String) {
        try {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
            }
        } catch (e: Exception) {
            AppLogger.e("SplashLauncherActivity", "Operation failed", e)
        }

        finishAndRemoveTask()
    }
}

@Composable
fun SplashLauncherScreen(
    payload: AppModifyPayload,
    hasValidSplash: Boolean,
    onLaunchTarget: () -> Unit
) {
    val context = LocalContext.current
    val activation = com.webtoapp.WebToAppApplication.activation

    val splashConfig = payload.splashConfig
    val splashPath = splashConfig.mediaPath
    val splashType = splashConfig.type
    val splashDuration = splashConfig.duration
    val clickToSkip = splashConfig.clickToSkip
    val videoStartMs = splashConfig.videoStartMs
    val videoEndMs = splashConfig.videoEndMs
    val fillScreen = splashConfig.fillScreen
    val enableAudio = splashConfig.enableAudio

    val activationEnabled = payload.activationEnabled
    val activationRequireEveryTime = payload.activationRequireEveryTime
    val activationCodes = payload.activationCodes
    val remoteConfig = payload.activationRemoteConfig
    val announcement = payload.announcement
    val announcementEnabled = payload.announcementEnabled

    val activationAppId = remember(payload.targetPackage) {
        -(kotlin.math.abs(payload.targetPackage.hashCode().toLong()) + 100L)
    }

    var isActivated by remember { mutableStateOf(!activationEnabled) }
    var showActivationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (activationEnabled) {
            val ok = if (remoteConfig.enabled) {
                activation.resolveRemoteStartup(
                    activationAppId,
                    activation.buildRemoteRequest(
                        verifyUrl = remoteConfig.verifyUrl,
                        publicKeyBase64 = remoteConfig.publicKeyBase64,
                        offlinePolicy = remoteConfig.offlinePolicy,
                        deliverUrl = remoteConfig.deliverUrl,
                        encryptUrl = remoteConfig.encryptUrl,
                        aesKeyBase64 = remoteConfig.aesKeyBase64,
                        deviceBound = remoteConfig.deviceBound,
                        trustMode = remoteConfig.trustMode,
                        pinnedCertificate = remoteConfig.pinnedCertificate,
                        pinnedCertHost = remoteConfig.pinnedCertHost,
                        packageName = payload.targetPackage
                    ),
                    reverifyEveryLaunch = activationRequireEveryTime
                )
            } else if (activationRequireEveryTime) {
                activation.resolveRelaunchActivation(activationAppId, activationCodes)
            } else {
                activation.resolveStartupActivation(activationAppId)
            }
            isActivated = ok
            showActivationDialog = !ok
        }
    }

    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var remainingDaysNotice by remember {
        mutableStateOf<com.webtoapp.core.activation.RemainingDaysNotice?>(null)
    }

    val scope = rememberCoroutineScope()

    var showSplash by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(
        if (splashType == SplashType.VIDEO) ((videoEndMs - videoStartMs) / 1000).toInt() else splashDuration
    ) }

    suspend fun continueAfterActivationGate() {
        val announceNow = announcementEnabled && announcement.title.isNotEmpty() &&
            com.webtoapp.WebToAppApplication.announcement.shouldShowAnnouncement(activationAppId, announcement)
        if (announceNow) {
            showAnnouncementDialog = true
        } else if (hasValidSplash && splashPath != null) {
            showSplash = true
        } else {
            onLaunchTarget()
        }
    }

    LaunchedEffect(isActivated) {
        if (!isActivated) return@LaunchedEffect
        val notice = if (activationEnabled && !remoteConfig.enabled) {
            activation.remainingDaysNoticeForLaunch(activationAppId, activationCodes)
        } else {
            null
        }
        if (notice != null) {
            remainingDaysNotice = notice
        } else {
            continueAfterActivationGate()
        }
    }

    fun onAnnouncementDismiss() {
        showAnnouncementDialog = false
        scope.launch {
            com.webtoapp.WebToAppApplication.announcement.markAnnouncementShown(activationAppId, announcement.version)
        }
        if (hasValidSplash && splashPath != null) {
            showSplash = true
        } else {
            onLaunchTarget()
        }
    }

    LaunchedEffect(Unit) {
        if (!activationEnabled && !announcementEnabled && !hasValidSplash) {
            onLaunchTarget()
        }
    }

    if (showSplash && splashType == SplashType.IMAGE) {
        LaunchedEffect(countdown) {
            if (countdown > 0) {
                delay(1000L)
                countdown--
            } else {
                showSplash = false
                onLaunchTarget()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {

        if (!isActivated) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = com.webtoapp.core.i18n.Strings.appNeedsActivation,
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(16.dp))
                WtaButton(onClick = { showActivationDialog = true }) {
                    Text(com.webtoapp.core.i18n.Strings.enterActivationCode)
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash && splashPath != null,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(200))
        ) {
            SplashContent(
                splashType = splashType,
                lottie = splashConfig.lottie,
                splashPath = splashPath!!,
                countdown = countdown,
                clickToSkip = clickToSkip,
                videoStartMs = videoStartMs,
                videoEndMs = videoEndMs,
                fillScreen = fillScreen,
                enableAudio = enableAudio,
                showCountdown = splashConfig.showCountdown,
                onSkip = {
                    showSplash = false
                    onLaunchTarget()
                }
            )
        }

        if (!showActivationDialog && !showAnnouncementDialog && !showSplash &&
            remainingDaysNotice == null && isActivated
        ) {
            WtaLoadingIndicator(color = Color.White)
        }
    }

    if (showActivationDialog) {
        val dialogConfig = payload.activationDialogConfig
        com.webtoapp.ui.components.EnhancedActivationDialog(
            onDismiss = { showActivationDialog = false },
            onActivate = { code ->
                val result = if (remoteConfig.enabled) {
                    activation.verifyRemoteActivation(
                        activationAppId,
                        code,
                        activation.buildRemoteRequest(
                            verifyUrl = remoteConfig.verifyUrl,
                            publicKeyBase64 = remoteConfig.publicKeyBase64,
                            offlinePolicy = remoteConfig.offlinePolicy,
                            deliverUrl = remoteConfig.deliverUrl,
                            encryptUrl = remoteConfig.encryptUrl,
                            aesKeyBase64 = remoteConfig.aesKeyBase64,
                            deviceBound = remoteConfig.deviceBound,
                            trustMode = remoteConfig.trustMode,
                            pinnedCertificate = remoteConfig.pinnedCertificate,
                            pinnedCertHost = remoteConfig.pinnedCertHost,
                            packageName = payload.targetPackage
                        )
                    )
                } else {
                    activation.verifyActivationCodeWithObjects(
                        activationAppId,
                        code,
                        activationCodes
                    )
                }
                if (result is com.webtoapp.core.activation.ActivationResult.Success ||
                    result is com.webtoapp.core.activation.ActivationResult.AlreadyActivated
                ) {
                    isActivated = true
                }
                result
            },
            customTitle = dialogConfig.title,
            customSubtitle = dialogConfig.subtitle,
            customInputLabel = dialogConfig.inputLabel,
            customButtonText = dialogConfig.buttonText
        )
    }

    remainingDaysNotice?.let { notice ->
        com.webtoapp.ui.components.RemainingDaysNoticeDialog(
            notice = notice,
            onDismiss = {
                remainingDaysNotice = null
                scope.launch { continueAfterActivationGate() }
            }
        )
    }

    if (showAnnouncementDialog) {
        AnnouncementDialog(
            announcement = announcement,
            onDismiss = { onAnnouncementDismiss() },
            onLinkClick = { url ->
                val safeUrl = normalizeExternalUrlForIntent(url)
                if (safeUrl.isNotEmpty()) {
                    val intent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(safeUrl)
                    )
                    context.startActivity(intent)
                } else {
                    AppLogger.w("SplashLauncherActivity", "Blocked invalid announcement link: $url")
                }
            }
        )
    }
}

private fun normalizeExternalUrlForIntent(rawUrl: String): String {
    return normalizeExternalIntentUrl(rawUrl)
}

@Composable
fun AnnouncementDialog(
    announcement: Announcement,
    onDismiss: () -> Unit,
    onLinkClick: (String) -> Unit
) {
    com.webtoapp.ui.components.announcement.AnnouncementDialog(
        config = com.webtoapp.ui.components.announcement.AnnouncementConfig(
            announcement = announcement,
            template = announcement.template.toUiTemplate(),
            customIconBitmap = announcement.customIconPath?.let { p ->
                try { com.webtoapp.util.BoundedBitmaps.decodeBoundedBitmapFile(p) } catch (e: Exception) { null }
            }
        ),
        onDismiss = onDismiss,
        onLinkClick = { url -> onLinkClick(url) }
    )
}

@Composable
fun SplashContent(
    splashType: SplashType,
    lottie: com.webtoapp.data.model.LottieSplashOptions = com.webtoapp.data.model.LottieSplashOptions(),
    splashPath: String,
    countdown: Int,
    clickToSkip: Boolean,
    videoStartMs: Long,
    videoEndMs: Long,
    fillScreen: Boolean,
    enableAudio: Boolean = false,
    showCountdown: Boolean = true,
    onSkip: () -> Unit
) {
    val context = LocalContext.current
    val videoDurationMs = videoEndMs - videoStartMs
    val contentScaleMode = if (fillScreen) ContentScale.Crop else ContentScale.Fit

    var videoRemainingMs by remember { mutableLongStateOf(videoDurationMs) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (clickToSkip) {
                    Modifier.clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { onSkip() }
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        when (splashType) {
            SplashType.LOTTIE -> {
                com.webtoapp.ui.shared.LottieSplashOverlay(lottie, splashPath, showCountdown, onSkip.takeIf { clickToSkip }, onSkip)
                return
            }
            SplashType.IMAGE -> {
                Image(
                    painter = rememberAsyncImagePainter(
                        ImageRequest.Builder(context)
                            .data(File(splashPath))
                            .crossfade(true)
                            .build()
                    ),
                    contentDescription = com.webtoapp.core.i18n.Strings.splashScreen,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScaleMode
                )
            }
            SplashType.VIDEO -> {
                var mediaPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
                var isPlayerReady by remember { mutableStateOf(false) }

                LaunchedEffect(isPlayerReady) {
                    if (!isPlayerReady) return@LaunchedEffect
                    while (true) {
                        val mp = mediaPlayer ?: return@LaunchedEffect
                        try {
                            if (!mp.isPlaying) {
                                delay(50)
                                continue
                            }
                            val currentPos = mp.currentPosition

                            videoRemainingMs = (videoEndMs - currentPos).coerceAtLeast(0L)
                            if (currentPos >= videoEndMs) {
                                mp.pause()
                                onSkip()
                                break
                            }
                        } catch (e: IllegalStateException) {
                            return@LaunchedEffect
                        }
                        delay(100)
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        android.view.SurfaceView(ctx).apply {
                            holder.addCallback(object : android.view.SurfaceHolder.Callback {
                                override fun surfaceCreated(holder: android.view.SurfaceHolder) {
                                    try {
                                        mediaPlayer = android.media.MediaPlayer().apply {
                                            setDataSource(splashPath)
                                            setSurface(holder.surface)

                                            val volume = if (enableAudio) 1f else 0f
                                            setVolume(volume, volume)
                                            isLooping = false
                                            setOnPreparedListener { mp ->
                                                if (mediaPlayer !== mp) return@setOnPreparedListener
                                                try {
                                                    seekTo(videoStartMs.toInt())
                                                    start()
                                                    isPlayerReady = true
                                                } catch (e: IllegalStateException) {
                                                    AppLogger.e("SplashLauncherActivity", "Splash player released before prepared", e)
                                                }
                                            }
                                            setOnCompletionListener { mp ->
                                                if (mediaPlayer === mp) onSkip()
                                            }
                                            prepareAsync()
                                        }
                                    } catch (e: Exception) {
                                        AppLogger.e("SplashLauncherActivity", "Operation failed", e)
                                        onSkip()
                                    }
                                }
                                override fun surfaceChanged(h: android.view.SurfaceHolder, f: Int, w: Int, ht: Int) {}
                                override fun surfaceDestroyed(h: android.view.SurfaceHolder) {
                                    mediaPlayer?.setOnPreparedListener(null)
                                    mediaPlayer?.setOnCompletionListener(null)
                                    mediaPlayer?.release()
                                    mediaPlayer = null
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                DisposableEffect(Unit) {
                    onDispose {
                        mediaPlayer?.setOnPreparedListener(null)
                        mediaPlayer?.setOnCompletionListener(null)
                        mediaPlayer?.release()
                        mediaPlayer = null
                    }
                }
            }
        }

        val displayTime = if (splashType == SplashType.VIDEO) {
            ((videoRemainingMs + 999) / 1000).toInt()
        } else {
            countdown
        }
        val showNumber = showCountdown && displayTime > 0
        if (com.webtoapp.ui.shared.splashCornerChipVisible(showCountdown, displayTime, clickToSkip)) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp),
                shape = MaterialTheme.shapes.small,
                color = Color.Black.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showNumber) {
                        Text(
                            text = "${displayTime}s",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (clickToSkip) {
                        if (showNumber) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("|", color = Color.White.copy(alpha = 0.5f))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = com.webtoapp.core.i18n.Strings.skip,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}
