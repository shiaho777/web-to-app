@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.gallery

import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.WtaPopIn
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.core.logging.AppLogger
import androidx.compose.ui.geometry.isSpecified
import com.webtoapp.ui.shell.GalleryEntry
import com.webtoapp.ui.shell.GalleryCollection
import kotlinx.coroutines.flow.first
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.webtoapp.ui.shared.*
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.*
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.shared.AspectRatioSurface
import com.webtoapp.ui.shared.GalleryVideoResume
import com.webtoapp.ui.shared.GalleryWatchHistory
import com.webtoapp.ui.shared.SaveGalleryPlaybackOnStop
import com.webtoapp.ui.shared.applyGalleryPlaybackSpeed
import com.webtoapp.ui.shared.ZoomableState
import com.webtoapp.ui.shared.zoomable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GalleryPlayerScreen(
    config: GalleryConfig,
    startIndex: Int,
    onBack: () -> Unit,
    positionKey: String? = null,
    startInOverview: Boolean = true,
    history: GalleryWatchHistory,
    startVideoId: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val positionPrefs = remember(positionKey) {
        positionKey?.let {
            context.getSharedPreferences(GALLERY_POSITION_PREFS, android.content.Context.MODE_PRIVATE)
        }
    }

    val initialOrder = remember(config) {
        when (config.playMode) {
            GalleryPlayMode.SHUFFLE -> config.getSortedItems().shuffled()
            else -> config.getSortedItems()
        }
    }
    var items by remember(config) { mutableStateOf(initialOrder) }

    val pagerState = rememberPagerState(
        initialPage = initialOrder.indexOfFirst { it.id == startVideoId }.takeIf { it >= 0 } ?: startIndex,
        pageCount = { items.size }
    )

    val currentIndex by remember { derivedStateOf { pagerState.settledPage } }
    val currentItem = items.getOrNull(currentIndex)

    LaunchedEffect(currentIndex) {
        val key = positionKey
        if (key != null && currentIndex in items.indices) {
            positionPrefs?.edit()?.putInt(key, currentIndex)?.apply()
        }
    }

    var showGrid by remember { mutableStateOf(startInOverview) }
    val canReturnToGrid = startInOverview
    androidx.activity.compose.BackHandler(enabled = !showGrid && canReturnToGrid) {
        showGrid = true
    }

    val bgColor = mediaBackground(config.backgroundColor)

    var continueRequested by remember { mutableStateOf(false) }

    val overviewState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if (showGrid) {
        overviewState.SaveableStateProvider("overview") {
            GalleryOverview(
                config = config,
                items = items,
                history = history,
                onBack = onBack,
                onItemClick = { index, resume ->
                    continueRequested = resume
                    scope.launch {
                        showGrid = false
                        pagerState.scrollToPage(index.coerceIn(0, items.size - 1))
                    }
                }
            )
        }
        return
    }

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(continueRequested || startVideoId != null || config.autoPlay) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1f) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var thumbnailScrolling by remember { mutableStateOf(false) }
    var thumbnailBarHeight by remember { mutableIntStateOf(0) }
    val controlsBottomPadding = with(LocalDensity.current) { thumbnailBarHeight.toDp() }

    LaunchedEffect(currentIndex, isPlaying, thumbnailScrolling) {

        if (isPlaying && currentItem?.type == GalleryItemType.IMAGE && !thumbnailScrolling) {
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
            delay(config.imageInterval * 1000L)

            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
            if (pagerState.settledPage != currentIndex) return@LaunchedEffect
            val advance = com.webtoapp.ui.shared.galleryAutoAdvanceTarget(
                currentIndex, items.size, config.loop, config.shuffleOnLoop
            )
            if (advance != null) {
                if (advance.reshuffle) items = items.shuffled()
                pagerState.animateScrollToPage(advance.targetIndex)
            } else {
                isPlaying = false
            }
        }
    }

    LaunchedEffect(showControls, isPlaying, speedMenuOpen, currentIndex, thumbnailScrolling, pagerState.isScrollInProgress) {
        if (showControls && isPlaying && !speedMenuOpen && !thumbnailScrolling && !pagerState.isScrollInProgress) {
            delay(3000)
            showControls = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showControls = !showControls }
                )
            }
    ) {

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items.getOrNull(page)
            if (item != null) {
                when (item.type) {
                    GalleryItemType.IMAGE -> {
                        GalleryImageViewer(
                            item = item,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    GalleryItemType.VIDEO -> {
                        GalleryVideoPlayer(
                            item = item,
                            resume = remember(history, item.id) {
                                GalleryVideoResume(history, item.id, item.name.ifBlank { File(item.path).name }, emptyList())
                            },
                            isCurrentPage = page == currentIndex,
                            isPlaying = isPlaying && page == currentIndex,
                            enableAudio = config.enableAudio,
                            showControls = showControls,
                            playbackSpeed = playbackSpeed,
                            onSpeedChange = { playbackSpeed = it },
                            onSpeedMenuOpenChange = { speedMenuOpen = it },
                            controlsBottomPadding = controlsBottomPadding,
                            onPlayStateChange = { playing -> isPlaying = playing },
                            repeatVideo = config.playMode == GalleryPlayMode.SINGLE_LOOP ||
                                (config.videoAutoNext && config.loop && items.size == 1),
                            onVideoEnded = {
                                val advance = if (config.videoAutoNext) {
                                    com.webtoapp.ui.shared.galleryAutoAdvanceTarget(
                                        currentIndex, items.size, config.loop, config.shuffleOnLoop
                                    )
                                } else null
                                if (advance == null) {
                                    isPlaying = false
                                    showControls = true
                                } else {
                                    scope.launch {
                                        if (advance.reshuffle) items = items.shuffled()
                                        pagerState.animateScrollToPage(advance.targetIndex)
                                    }
                                }
                            },
                            onToggleControls = { showControls = !showControls },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showControls && config.showMediaInfo,
            enter = WtaFadeIn + slideInVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
            exit = WtaFadeOut + slideOutVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            GalleryInfoBar(currentItem?.name.orEmpty(), currentItem?.type == GalleryItemType.VIDEO, currentIndex,
                items.size) { if (canReturnToGrid) showGrid = true else onBack() }
        }

        if (config.showThumbnailBar) {
            AnimatedVisibility(
                visible = showControls,
                enter = WtaFadeIn + slideInVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), initialOffsetY = { it }),
                exit = WtaFadeOut + slideOutVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(), targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { thumbnailBarHeight = it.height }
            ) {
                GalleryThumbnailStrip(
                    count = items.size,
                    currentIndex = currentIndex,
                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    isVideo = { items[it].type == GalleryItemType.VIDEO },
                    onScroll = { thumbnailScrolling = it },
                    onItemClick = { index -> scope.launch { pagerState.animateScrollToPage(index) } }
                ) { index ->
                    val item = items[index]
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(File(item.thumbnailPath ?: item.path)).crossfade(true).build(),
                        contentDescription = item.name, modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            }
        }

        if (currentItem?.type == GalleryItemType.IMAGE) {
            AnimatedVisibility(
                visible = showControls,
                enter = WtaPopIn,
                exit = WtaPopOut,
                modifier = Modifier.align(Alignment.Center)
            ) {
                PlaybackButton(isPlaying, { isPlaying = !isPlaying }, 64.dp)
            }
        }

        AnimatedVisibility(
            visible = showControls && currentIndex > 0,
            enter = WtaPopIn,
            exit = WtaPopOut,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(16.dp)
        ) {
            FilledTonalIconButton(
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage(currentIndex - 1)
                    }
                },
                modifier = Modifier.size(48.dp),
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = Strings.galleryPlayerPrevious
                )
            }
        }

        AnimatedVisibility(
            visible = showControls && currentIndex < items.size - 1,
            enter = WtaPopIn,
            exit = WtaPopOut,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(16.dp)
        ) {
            FilledTonalIconButton(
                onClick = {
                    scope.launch {
                        pagerState.animateScrollToPage(currentIndex + 1)
                    }
                },
                modifier = Modifier.size(48.dp),
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = Strings.galleryPlayerNext
                )
            }
        }
    }
}

@Composable
fun GalleryImageViewer(
    item: GalleryItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val zoom = remember(item.path) { ZoomableState() }
        var intrinsicSizePx by remember(item.path) { mutableStateOf<Size?>(null) }
        val viewportPx = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }

        LaunchedEffect(viewportPx, intrinsicSizePx) {
            intrinsicSizePx?.let { size ->
                zoom.setLayout(viewportPx, ZoomableState.fittedContentSize(size.width.toInt(), size.height.toInt(), viewportPx))
            }
        }

        var failed by remember(item.path) { mutableStateOf(false) }
        var attempt by remember(item.path) { mutableIntStateOf(0) }
        key(attempt) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(File(item.path))
                    .crossfade(true)
                    .build(),
                contentDescription = item.name,
                onState = { state ->
                    failed = state is coil.compose.AsyncImagePainter.State.Error
                    val painterSize = (state as? coil.compose.AsyncImagePainter.State.Success)
                        ?.painter?.intrinsicSize
                    if (painterSize != null && painterSize.isSpecified && painterSize.width > 0f && painterSize.height > 0f) {
                        intrinsicSizePx = painterSize
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .galleryZoom(zoom),
                contentScale = ContentScale.Fit
            )
        }
        if (failed) MediaLoadError {
            failed = false
            attempt++
        }
    }
}

@Composable
private fun MediaLoadError(retry: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.loadFailed, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = retry) { Text(Strings.retry) }
        }
    }
}

@Composable
internal fun GalleryVideoPlayer(
    item: GalleryItem,
    resume: GalleryVideoResume?,
    isCurrentPage: Boolean,
    isPlaying: Boolean,
    enableAudio: Boolean,
    showControls: Boolean,
    onPlayStateChange: (Boolean) -> Unit,
    onVideoEnded: () -> Unit,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier,
    playbackSpeed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    onSpeedMenuOpenChange: (Boolean) -> Unit = {},
    controlsBottomPadding: Dp = 0.dp,
    repeatVideo: Boolean = false
) {

    val onVideoCompleted by rememberUpdatedState(onVideoEnded)
    val toggle by rememberUpdatedState(onToggleControls)
    var failed by remember(item.path) { mutableStateOf(false) }
    var retry by remember(item.path) { mutableIntStateOf(0) }
    val isActivePage by rememberUpdatedState(isCurrentPage)
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var surfaceHolder by remember { mutableStateOf<android.view.SurfaceHolder?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var isFastForwarding by remember { mutableStateOf(false) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }

    DisposableEffect(item.path, retry) {
        val mediaPlayer = android.media.MediaPlayer().apply {
            try {
                setDataSource(item.path)
                setOnPreparedListener { mp ->
                    duration = mp.duration.toLong()
                    videoWidth = mp.videoWidth
                    videoHeight = mp.videoHeight
                    surfaceHolder?.let { mp.setDisplay(it) }
                    val ready = {
                        currentPosition = mp.currentPosition.toLong()
                        isPrepared = true
                    }
                    if (resume == null) ready() else resume.restore(mp, ready)
                }
                setOnVideoSizeChangedListener { _, width, height ->
                    videoWidth = width
                    videoHeight = height
                }
                setOnCompletionListener {
                    resume?.complete()
                    if (isActivePage) onVideoCompleted()
                }
                setOnErrorListener { _, what, extra ->
                    AppLogger.e("GalleryVideo", "Playback failed: $what / $extra")
                    isPrepared = false
                    failed = true
                    true
                }
                prepareAsync()
            } catch (failure: Exception) {
                AppLogger.e("GalleryVideo", "Cannot prepare video", failure)
                failed = true
            }
        }
        player = mediaPlayer

        onDispose {
            if (isPrepared) resume?.save(mediaPlayer)
            mediaPlayer.setOnPreparedListener(null)
            mediaPlayer.setOnErrorListener(null)
            mediaPlayer.setOnCompletionListener(null)
            mediaPlayer.setOnVideoSizeChangedListener(null)
            mediaPlayer.release()
            player = null
            isPrepared = false
            videoWidth = 0
            videoHeight = 0
        }
    }

    SaveGalleryPlaybackOnStop(resume, player, isPrepared)
    LaunchedEffect(isPlaying, isPrepared, isCurrentPage, playbackSpeed, isFastForwarding) {
        player?.let { mp ->
            if (isPrepared) {
                resume?.setActive(mp, isCurrentPage, isPlaying)
                if (isPlaying && isCurrentPage) {
                    if (!mp.isPlaying) mp.start()
                    mp.applyGalleryPlaybackSpeed(if (isFastForwarding) 2f else playbackSpeed)
                } else {
                    if (mp.isPlaying) mp.pause()
                }
            }
        }
    }

    LaunchedEffect(isPrepared, repeatVideo) {
        if (isPrepared) player?.isLooping = repeatVideo
    }

    LaunchedEffect(enableAudio, isPrepared) {
        player?.let { mp ->
            if (isPrepared) {
                mp.setVolume(
                    if (enableAudio) 1f else 0f,
                    if (enableAudio) 1f else 0f
                )
            }
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            player?.let { mp ->
                try {
                    currentPosition = mp.currentPosition.toLong()
                    resume?.tick(mp)
                } catch (failure: IllegalStateException) {
                    AppLogger.e("GalleryVideo", "Cannot read playback position", failure)
                    isPrepared = false
                    failed = true
                    break
                }
            }
            delay(100)
        }
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { toggle() },
                    onDoubleTap = { offset ->
                        val width = size.width
                        val seekAmount = 10000
                        player?.let { mp ->
                            if (isPrepared) {
                                val newPosition = if (offset.x < width / 2) {

                                    (mp.currentPosition - seekAmount).coerceAtLeast(0)
                                } else {

                                    (mp.currentPosition + seekAmount).coerceAtMost(mp.duration)
                                }
                                mp.seekTo(newPosition)
                            }
                        }
                    },
                    onLongPress = {
                        isFastForwarding = true
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    waitForUpOrCancellation()
                    isFastForwarding = false
                }
            }
    ) {

        AspectRatioSurface(
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            fillScreen = false,
            modifier = Modifier.fillMaxSize(),
            onSurfaceCreated = { holder ->
                surfaceHolder = holder
                player?.setDisplay(holder)
            },
            onSurfaceDestroyed = {
                surfaceHolder = null
            }
        )

        Box(Modifier.align(Alignment.Center)) {
            if (failed) MediaLoadError {
                currentPosition = 0L
                duration = 0L
                failed = false
                retry++
            } else if (!isPrepared) WtaLoadingIndicator()
        }
        AnimatedVisibility(
            visible = showControls && isPrepared,
            enter = WtaPopIn,
            exit = WtaPopOut,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = controlsBottomPadding)
                .consumeWindowInsets(PaddingValues(bottom = controlsBottomPadding))
        ) {
            GalleryVideoControls(
                currentPosition = currentPosition,
                duration = duration,
                isPlaying = isPlaying,
                playbackSpeed = playbackSpeed,
                onPlayPause = { onPlayStateChange(!isPlaying) },
                onSeek = { position ->
                    if (isPrepared) player?.seekTo(position.toInt())
                    currentPosition = position
                },
                onSpeedChange = onSpeedChange,
                onSpeedMenuOpenChange = onSpeedMenuOpenChange
            )
        }

        AnimatedVisibility(
            visible = isFastForwarding,
            enter = WtaPopIn,
            exit = WtaPopOut,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.FastForward,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("2x", color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

internal const val GALLERY_POSITION_PREFS = "gallery_positions"

internal fun galleryPositionKey(galleryId: Long): String = "pos_$galleryId"

@Composable
private fun GalleryOverview(
    config: GalleryConfig,
    items: List<GalleryItem>,
    history: GalleryWatchHistory,
    onBack: () -> Unit,
    onItemClick: (Int, Boolean) -> Unit
) {
    val entries = remember(items) {
        items.map { GalleryEntry(it.id, it.name.ifBlank { File(it.path).name }, it.createdAt,
            it.type == GalleryItemType.VIDEO, it.duration) }
    }
    GalleryCollection(entries, config.defaultView.name, config.gridColumns, history, onBack, onItemClick) { index, description ->
        val item = items[index]
        val context = LocalContext.current
        val imagePath = item.thumbnailPath ?: item.path
        AsyncImage(
            model = remember(context, imagePath) {
                ImageRequest.Builder(context).data(File(imagePath)).crossfade(true).build()
            },
            contentDescription = description,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}
