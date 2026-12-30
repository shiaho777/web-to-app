package com.webtoapp.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.animation.CardCollapseTransition
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import com.webtoapp.R
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.theme.ifDescriptionsShown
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
                  verticalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                Spacer(Modifier.height(WtaSpacing.ContentGap))
                if (splashMediaUri != null && mediaExists) {
                    if (splashConfig.type == SplashType.LOTTIE) {
                        LottieSplashSettings(savedSplashPath ?: splashConfig.mediaPath.orEmpty(), splashConfig.lottie, onLottieChange, onClearMedia)
                    } else if (splashConfig.type == SplashType.VIDEO) {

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
                    } else {

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                    shape = MaterialTheme.shapes.medium
                                ),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(splashMediaUri)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = Strings.splashPreview,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )

                                IconButton(
                                    onClick = onClearMedia,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        Strings.remove,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                } else {

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.outline,
                                shape = MaterialTheme.shapes.medium
                            ),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Outlined.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = Strings.splashPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
                ) {
                    WtaButton(
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        onClick = onSelectImage,
                        variant = WtaButtonVariant.Outlined,
                        modifier = Modifier.weight(weight = 1f, fill = true)
                    ) {
                        Icon(Icons.Outlined.Image, null, modifier = Modifier.size(WtaSize.IconSmall))
                        Spacer(modifier = Modifier.width(WtaSpacing.Tiny))
                        Text(Strings.selectImage, modifier = Modifier.wtaSettingAnchor(Strings.selectImage))
                    }
                    WtaButton(
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        onClick = onSelectVideo,
                        variant = WtaButtonVariant.Outlined,
                        modifier = Modifier.weight(weight = 1f, fill = true)
                    ) {
                        Icon(Icons.Outlined.VideoFile, null, modifier = Modifier.size(WtaSize.IconSmall))
                        Spacer(modifier = Modifier.width(WtaSpacing.Tiny))
                        Text(Strings.selectVideo, modifier = Modifier.wtaSettingAnchor(Strings.selectVideo))
                    }
                }

                WtaButton(
                    onClick = { lottiePicker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    variant = WtaButtonVariant.Outlined,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Animation, null, modifier = Modifier.size(WtaSize.IconSmall))
                    Spacer(modifier = Modifier.width(WtaSpacing.Tiny))
                    Text(Strings.selectLottie, modifier = Modifier.wtaSettingAnchor(Strings.selectLottie))
                }
                AnimatedVisibility(
                    visible = splashMediaUri != null && mediaExists,
                    enter = CardExpandTransition,
                    exit = CardCollapseTransition
                ) {
                    Column {
                        AnimatedVisibility(
                            visible = splashConfig.type == SplashType.IMAGE,
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            Column {
                                WtaSliderRow(
                                    title = Strings.displayDuration,
                                    subtitle = Strings.displayDurationSeconds.replace("%d", splashConfig.duration.toString()),
                                    value = splashConfig.duration.toFloat(),
                                    onValueChange = { onDurationChange(it.toInt()) },
                                    valueLabel = "${splashConfig.duration}s",
                                    valueRange = 1f..5f
                                )
                            }
                        }

                        WtaToggleRow(
                            title = Strings.allowSkip,
                            subtitle = Strings.allowSkipHint.ifDescriptionsShown(),
                            icon = Icons.Outlined.TouchApp,
                            checked = splashConfig.clickToSkip,
                            onCheckedChange = onClickToSkipChange
                        )

                        WtaToggleRow(
                            title = Strings.splashShowCountdownLabel,
                            subtitle = Strings.splashShowCountdownHint.ifDescriptionsShown(),
                            icon = Icons.Outlined.Timer,
                            checked = splashConfig.showCountdown,
                            onCheckedChange = onShowCountdownChange
                        )

                        WtaToggleRow(
                            title = Strings.landscapeDisplay,
                            subtitle = Strings.landscapeDisplayHint.ifDescriptionsShown(),
                            icon = Icons.Outlined.ScreenRotation,
                            checked = splashConfig.orientation == SplashOrientation.LANDSCAPE,
                            onCheckedChange = { isLandscape ->
                                onOrientationChange(
                                    if (isLandscape) SplashOrientation.LANDSCAPE
                                    else SplashOrientation.PORTRAIT
                                )
                            }
                        )

                        if (splashConfig.type != SplashType.LOTTIE) WtaToggleRow(
                            title = Strings.fillScreen,
                            subtitle = Strings.fillScreenHint.ifDescriptionsShown(),
                            icon = Icons.Outlined.AspectRatio,
                            checked = splashConfig.fillScreen,
                            onCheckedChange = onFillScreenChange
                        )

                        AnimatedVisibility(
                            visible = splashConfig.type == SplashType.VIDEO,
                            enter = CardExpandTransition,
                            exit = CardCollapseTransition
                        ) {
                            Column {
                                WtaToggleRow(
                                    title = Strings.enableAudio,
                                    subtitle = Strings.enableAudioHint.ifDescriptionsShown(),
                                    icon = Icons.AutoMirrored.Outlined.VolumeUp,
                                    checked = splashConfig.enableAudio,
                                    onCheckedChange = onEnableAudioChange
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
