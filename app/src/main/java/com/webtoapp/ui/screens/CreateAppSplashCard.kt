package com.webtoapp.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.components.*
import com.webtoapp.ui.design.*
import com.webtoapp.ui.viewmodel.EditState

fun checkMediaExists(context: android.content.Context, uri: android.net.Uri?, savedPath: String?): Boolean {

    if (!savedPath.isNullOrEmpty()) {
        return java.io.File(savedPath).exists()
    }

    if (uri != null) {
        return try {
            context.contentResolver.openInputStream(uri)?.close()
            true
        } catch (e: Exception) {
            false
        }
    }
    return false
}

@Composable
fun SplashScreenCard(
    editState: EditState,
    onEnabledChange: (Boolean) -> Unit,
    onSelectImage: () -> Unit,
    onSelectVideo: () -> Unit,
    onSelectLottie: (Uri) -> Unit,
    onLottieChange: (LottieSplashOptions) -> Unit,
    onDurationChange: (Int) -> Unit,
    onClickToSkipChange: (Boolean) -> Unit,
    onShowCountdownChange: (Boolean) -> Unit,
    onOrientationChange: (SplashOrientation) -> Unit,
    onFillScreenChange: (Boolean) -> Unit,
    onEnableAudioChange: (Boolean) -> Unit,
    onVideoTrimChange: (startMs: Long, endMs: Long, totalDurationMs: Long) -> Unit,
    onClearMedia: () -> Unit
) {
    SplashScreenCard(
        enabled = editState.splashEnabled,
        splashConfig = editState.splashConfig,
        splashMediaUri = editState.splashMediaUri,
        savedSplashPath = editState.savedSplashPath,
        sampleName = editState.name,
        sampleIcon = editState.iconBitmap ?: editState.iconUri ?: editState.savedIconPath,
        onEnabledChange = onEnabledChange,
        onSelectImage = onSelectImage,
        onSelectVideo = onSelectVideo,
        onSelectLottie = onSelectLottie,
        onLottieChange = onLottieChange,
        onDurationChange = onDurationChange,
        onClickToSkipChange = onClickToSkipChange,
        onShowCountdownChange = onShowCountdownChange,
        onOrientationChange = onOrientationChange,
        onFillScreenChange = onFillScreenChange,
        onEnableAudioChange = onEnableAudioChange,
        onVideoTrimChange = onVideoTrimChange,
        onClearMedia = onClearMedia
    )
}

@Composable
fun SplashScreenCard(
    enabled: Boolean,
    splashConfig: SplashConfig,
    splashMediaUri: Uri?,
    savedSplashPath: String?,
    sampleName: String = "",
    sampleIcon: Any? = null,
    onEnabledChange: (Boolean) -> Unit,
    onSelectImage: () -> Unit,
    onSelectVideo: () -> Unit,
    onSelectLottie: (Uri) -> Unit,
    onLottieChange: (LottieSplashOptions) -> Unit,
    onDurationChange: (Int) -> Unit,
    onClickToSkipChange: (Boolean) -> Unit,
    onShowCountdownChange: (Boolean) -> Unit,
    onOrientationChange: (SplashOrientation) -> Unit,
    onFillScreenChange: (Boolean) -> Unit,
    onEnableAudioChange: (Boolean) -> Unit,
    onVideoTrimChange: (startMs: Long, endMs: Long, totalDurationMs: Long) -> Unit,
    onClearMedia: () -> Unit
) {
    val context = LocalContext.current
    val lottiePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { it?.let(onSelectLottie) }

    val mediaExists = remember(splashMediaUri, savedSplashPath) {
        checkMediaExists(context, splashMediaUri, savedSplashPath)
    }

    LaunchedEffect(mediaExists, splashMediaUri) {
        if (!mediaExists && splashMediaUri != null) {
            onClearMedia()
        }
    }

    WtaSettingCard {
        Column {

            WtaToggleRow(
                icon = Icons.Outlined.Wallpaper,
                title = Strings.splashScreen,
                subtitle = null,
                checked = enabled,
                onCheckedChange = onEnabledChange
            )

            AnimatedVisibility(
                visible = wtaSettingChildrenVisible(Strings.splashScreen, enabled),
                enter = CardExpandTransition,
                exit = CardCollapseTransition
            ) {
              Column(
                  modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                  verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
              ) {
                val hasMedia = mediaExists && (splashMediaUri != null || !savedSplashPath.isNullOrBlank())
                if (enabled && hasMedia && splashConfig.type == SplashType.LOTTIE) {
                    LottieSplashSettings(savedSplashPath ?: splashConfig.mediaPath.orEmpty(), splashConfig.lottie, onLottieChange, onClearMedia)
                } else if (enabled) {
                    SplashSample(splashConfig, if (hasMedia) splashMediaUri ?: savedSplashPath else null,
                        sampleName, sampleIcon, onClearMedia)
                }
                if (hasMedia && splashConfig.type == SplashType.VIDEO) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                Strings.videoCrop,
                                style = MaterialTheme.typography.labelMedium
                            )
                            TextButton(onClick = onClearMedia) {
                                Icon(Icons.Default.Close, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.remove, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        VideoTrimmer(
                            videoPath = savedSplashPath ?: splashMediaUri.toString(),
                            startMs = splashConfig.videoStartMs,
                            endMs = splashConfig.videoEndMs,
                            videoDurationMs = splashConfig.videoDurationMs,
                            onTrimChange = onVideoTrimChange
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)
                ) {
                    SplashMediaAction(Strings.selectImage, Icons.Outlined.Image, onSelectImage)
                    SplashMediaAction(Strings.selectVideo, Icons.Outlined.VideoFile, onSelectVideo)
                    SplashMediaAction(Strings.selectLottie, Icons.Outlined.Animation) {
                        lottiePicker.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                    }
                }

                AnimatedVisibility(
                    visible = enabled || hasMedia,
                    enter = CardExpandTransition,
                    exit = CardCollapseTransition
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Tiny)) {
                        AnimatedVisibility(
                            visible = splashConfig.type == SplashType.IMAGE,
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            Column {
                                WtaLabeledChoices(
                                    title = Strings.displayDuration,
                                    labels = (1..5).map { it.toString() + "s" },
                                    selected = splashConfig.duration - 1, enabled = enabled,
                                    onSelect = { onDurationChange(it + 1) }
                                )
                            }
                        }
                        WtaOptionGrid(
                            options = buildList {
                                add(WtaOption(Strings.allowSkip, splashConfig.clickToSkip, Icons.Outlined.TouchApp,
                                    enabled = enabled, change = onClickToSkipChange))
                                add(WtaOption(Strings.splashShowCountdownLabel, splashConfig.showCountdown, Icons.Outlined.Timer,
                                    enabled = enabled, change = onShowCountdownChange))
                                add(WtaOption(Strings.landscapeDisplay, splashConfig.orientation == SplashOrientation.LANDSCAPE,
                                    Icons.Outlined.ScreenRotation, enabled = enabled) {
                                    onOrientationChange(if (it) SplashOrientation.LANDSCAPE else SplashOrientation.PORTRAIT)
                                })
                                if (splashConfig.type != SplashType.LOTTIE) {
                                    add(WtaOption(Strings.fillScreen, splashConfig.fillScreen, Icons.Outlined.AspectRatio,
                                        enabled = enabled, change = onFillScreenChange))
                                }
                                if (splashConfig.type == SplashType.VIDEO) {
                                    add(WtaOption(Strings.enableAudio, splashConfig.enableAudio, Icons.AutoMirrored.Outlined.VolumeUp,
                                        enabled = enabled, change = onEnableAudioChange))
                                }
                            },
                            columns = 2,
                            modifier = Modifier.padding(bottom = WtaSpacing.Small)
                        )
                    }
                }
              }
            }
        }
    }
}

@Composable
private fun RowScope.SplashMediaAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    TextButton(
        modifier = Modifier.weight(1f).fillMaxHeight().wtaSettingAnchor(title),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        onClick = onClick
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(WtaSpacing.Tiny))
        Text(title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
