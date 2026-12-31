@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.shell

import com.webtoapp.ui.design.WtaPopOut
import com.webtoapp.ui.design.WtaPopIn
import kotlinx.coroutines.flow.first
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import com.webtoapp.ui.shared.*
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.GalleryShellConfig
import com.webtoapp.ui.design.WtaFadeIn
import com.webtoapp.ui.design.WtaFadeOut
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.shared.AspectRatioSurface
import com.webtoapp.ui.shared.GalleryVideoResume
import com.webtoapp.ui.shared.GalleryWatchHistory
import com.webtoapp.ui.shared.SaveGalleryPlaybackOnStop
import com.webtoapp.ui.shared.applyGalleryPlaybackSpeed
import com.webtoapp.ui.shared.ZoomableState
import com.webtoapp.ui.shared.zoomable
import com.webtoapp.util.BoundedBitmaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ShellGalleryPlayer(
    galleryConfig: GalleryShellConfig,
    onBack: () -> Unit,
    positionKeySuffix: String? = null
) {
    val libraryKey = positionKeySuffix ?: "shell"
    val context = LocalContext.current
    if (galleryConfig.useDeviceFolder) {
        GalleryDeviceFolderLibrary(libraryKey, onBack) { videos, index, history, folderIds, back ->
            ShellGalleryPlayback(
                galleryConfig = galleryConfig.copy(
                    items = videos,
                    rememberPosition = false,
                    playMode = "SEQUENTIAL",
                    shuffleOnLoop = false,
                    sortOrder = "CUSTOM"
                ),
                onBack = back,
                startIndex = index,
                useDeviceFiles = true,
                history = history,
                folderIds = folderIds
            )
        }
    } else {
        val history = remember(libraryKey) { GalleryWatchHistory(context, "$libraryKey/bundled") }
        val watched = history.latestEntry.collectAsState()
        GalleryFolderNavigator(
            galleryConfig.categories,
            onBack,
            latestVideo = {
                watched.value?.takeIf { entry ->
                    galleryConfig.items.any { it.watchId() == entry.videoId && it.type.equals("VIDEO", true) }
                }
            }
        ) { categoryId, videoId, back ->
            val scopedConfig = if (categoryId == null) galleryConfig else galleryConfig.copy(
                items = galleryConfig.items.filter { it.categoryId == categoryId },
                rememberPosition = false
            )
            ShellGalleryPlayback(
                galleryConfig = scopedConfig,
                onBack = back,
                positionKeySuffix = positionKeySuffix,
                scanAssetsIfEmpty = categoryId == null,
                history = history,
                startVideoId = videoId
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ShellGalleryPlayback(
    galleryConfig: GalleryShellConfig,
    onBack: () -> Unit,
    positionKeySuffix: String? = null,
    startIndex: Int? = null,
    useDeviceFiles: Boolean = false,
    scanAssetsIfEmpty: Boolean = false,
    history: GalleryWatchHistory,
    folderIds: List<String> = emptyList(),
    startVideoId: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val assetDecryptor = remember { com.webtoapp.core.crypto.AssetDecryptor(context) }

    val items = remember(galleryConfig) {
        val sorted = sortedShellGalleryItems(galleryConfig.items, galleryConfig.sortOrder)
        when (galleryConfig.playMode) {
            "SHUFFLE" -> sorted.shuffled()
            else -> sorted
        }
    }
    var effectiveItems by remember { mutableStateOf(items) }

    LaunchedEffect(items) {
        effectiveItems = if (items.isNotEmpty() || !scanAssetsIfEmpty) {
            items
        } else {
            val derived = deriveGalleryItemsFromAssets(context)
            if (derived.isNotEmpty()) derived else items
        }
    }

    if (effectiveItems.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Strings.galleryEmpty, color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = onBack) { Text(Strings.back) }
            }
        }
        return
    }

    val initialVideoPage = startVideoId?.let { id -> effectiveItems.indexOfFirst { it.watchId() == id } }
        ?.takeIf { it >= 0 }
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = initialVideoPage ?: startIndex?.coerceIn(effectiveItems.indices) ?: 0,
        pageCount = { effectiveItems.size }
    )

    val currentIndex by remember { derivedStateOf { pagerState.settledPage } }
    val currentItem = effectiveItems.getOrNull(currentIndex)

    val positionPrefs = remember {
        context.getSharedPreferences(SHELL_GALLERY_POSITION_PREFS, android.content.Context.MODE_PRIVATE)
    }
    val positionKey = remember(positionKeySuffix) {
        if (positionKeySuffix.isNullOrBlank()) SHELL_GALLERY_POSITION_KEY
        else "${SHELL_GALLERY_POSITION_KEY}_$positionKeySuffix"
    }
    val rememberLegacyPosition = galleryConfig.rememberPosition && effectiveItems.none { it.type.equals("VIDEO", true) }
    var positionRestored by remember { mutableStateOf(!rememberLegacyPosition) }
    var showGrid by remember { mutableStateOf(startIndex == null && initialVideoPage == null) }
    var enteredInPager by remember { mutableStateOf(!showGrid) }
    androidx.activity.compose.BackHandler(enabled = !showGrid && !enteredInPager) {
        showGrid = true
    }
    LaunchedEffect(effectiveItems) {
        if (rememberLegacyPosition && !positionRestored && effectiveItems.isNotEmpty()) {
            positionRestored = true
            val saved = positionPrefs.getInt(positionKey, 0)
                .coerceIn(0, effectiveItems.size - 1)
            if (saved > 0) {
                pagerState.scrollToPage(saved)
                showGrid = false
                enteredInPager = true
            }
        }
    }
    LaunchedEffect(currentIndex) {
        if (rememberLegacyPosition && positionRestored && currentIndex in effectiveItems.indices) {
            positionPrefs.edit().putInt(positionKey, currentIndex).apply()
        }
    }

    val bgColor = mediaBackground(galleryConfig.backgroundColor)

    var continueRequested by remember { mutableStateOf(false) }

    val overviewState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if (showGrid) {
        overviewState.SaveableStateProvider("overview") {
            ShellGalleryOverview(
                galleryConfig = galleryConfig,
                items = effectiveItems,
                assetDecryptor = assetDecryptor,
                history = history,
                onBack = onBack,
                onItemClick = { index, resume ->
                    continueRequested = resume
                    scope.launch {
                        showGrid = false
                        pagerState.scrollToPage(index.coerceIn(0, effectiveItems.size - 1))
                    }
                }
            )
        }
        return
    }

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(continueRequested || startIndex != null || initialVideoPage != null || galleryConfig.autoPlay) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1f) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var thumbnailScrolling by remember { mutableStateOf(false) }
    var thumbnailBarHeight by remember { mutableIntStateOf(0) }
    val controlsBottomPadding = with(LocalDensity.current) { thumbnailBarHeight.toDp() }

    LaunchedEffect(currentIndex, isPlaying, thumbnailScrolling) {
        if (isPlaying && currentItem?.type == "IMAGE" && !thumbnailScrolling) {
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
            kotlinx.coroutines.delay(galleryConfig.imageInterval * 1000L)
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
            if (pagerState.settledPage != currentIndex) return@LaunchedEffect
            val advance = com.webtoapp.ui.shared.galleryAutoAdvanceTarget(
                currentIndex, effectiveItems.size, galleryConfig.loop, galleryConfig.shuffleOnLoop
            )
            if (advance != null) {
                if (advance.reshuffle) effectiveItems = effectiveItems.shuffled()
                pagerState.animateScrollToPage(advance.targetIndex)
            } else {
                isPlaying = false
            }
        }
    }

    LaunchedEffect(showControls, isPlaying, speedMenuOpen, currentIndex, thumbnailScrolling, pagerState.isScrollInProgress) {
        if (showControls && isPlaying && !speedMenuOpen && !thumbnailScrolling && !pagerState.isScrollInProgress) {
            kotlinx.coroutines.delay(3000)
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

        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = effectiveItems.getOrNull(page)
            if (item != null) {
                when (item.type) {
                    "IMAGE" -> {
                        ShellGalleryImageViewer(
                            item = item,
                            assetDecryptor = assetDecryptor,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    "VIDEO" -> {
                        ShellGalleryVideoPlayer(
                            item = item,
                            resume = remember(history, item.watchId(), folderIds) {
                                GalleryVideoResume(history, item.watchId(), item.name.ifBlank { item.assetPath.substringAfterLast('/') }, folderIds)
                            },
                            assetDecryptor = assetDecryptor,
                            isCurrentPage = page == currentIndex,
                            isPlaying = isPlaying && page == currentIndex,
                            enableAudio = galleryConfig.enableAudio,
                            showControls = showControls,
                            useDeviceFile = useDeviceFiles,
                            playbackSpeed = playbackSpeed,
                            onSpeedChange = { playbackSpeed = it },
                            onSpeedMenuOpenChange = { speedMenuOpen = it },
                            controlsBottomPadding = controlsBottomPadding,
                            onPlayStateChange = { playing -> isPlaying = playing },
                            repeatVideo = galleryConfig.playMode == "SINGLE_LOOP" ||
                                (galleryConfig.videoAutoNext && galleryConfig.loop && effectiveItems.size == 1),
                            onVideoEnded = {
                                val advance = if (galleryConfig.videoAutoNext) {
                                    com.webtoapp.ui.shared.galleryAutoAdvanceTarget(
                                        currentIndex, effectiveItems.size, galleryConfig.loop, galleryConfig.shuffleOnLoop
                                    )
                                } else null
                                if (advance == null) {
                                    isPlaying = false
                                    showControls = true
                                } else {
                                    scope.launch {
                                        if (advance.reshuffle) effectiveItems = effectiveItems.shuffled()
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
            visible = showControls && galleryConfig.showMediaInfo,
            enter = WtaFadeIn + slideInVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
            exit = WtaFadeOut + slideOutVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            GalleryInfoBar(currentItem?.name.orEmpty(), currentItem?.type == "VIDEO", currentIndex,
                effectiveItems.size) { if (!enteredInPager) showGrid = true else onBack() }
        }

        if (galleryConfig.showThumbnailBar) {
            AnimatedVisibility(
                visible = showControls,
                enter = WtaFadeIn + slideInVertically(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(), initialOffsetY = { it }),
                exit = WtaFadeOut + slideOutVertically(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(), targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { thumbnailBarHeight = it.height }
            ) {
                GalleryThumbnailStrip(
                    count = effectiveItems.size,
                    currentIndex = currentIndex,
                    position = { pagerState.currentPage + pagerState.currentPageOffsetFraction },
                    isVideo = { effectiveItems[it].type == "VIDEO" },
                    onScroll = { thumbnailScrolling = it },
                    onItemClick = { index -> scope.launch { pagerState.animateScrollToPage(index) } }
                ) { index ->
                    ShellThumbnailCell(item = effectiveItems[index], assetDecryptor = assetDecryptor)
                }
            }
        }

        if (currentItem?.type == "IMAGE") {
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
                    scope.launch { pagerState.animateScrollToPage(currentIndex - 1) }
                },
                modifier = Modifier.size(48.dp),
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(
                    Icons.Default.ChevronLeft,
                    contentDescription = Strings.cdPrevious
                )
            }
        }

        AnimatedVisibility(
            visible = showControls && currentIndex < effectiveItems.size - 1,
            enter = WtaPopIn,
            exit = WtaPopOut,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(16.dp)
        ) {
            FilledTonalIconButton(
                onClick = {
                    scope.launch { pagerState.animateScrollToPage(currentIndex + 1) }
                },
                modifier = Modifier.size(48.dp),
                shapes = IconButtonDefaults.shapes()
            ) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = Strings.cdNext
                )
            }
        }
    }
}

internal fun sortedShellGalleryItems(
    items: List<com.webtoapp.core.shell.GalleryShellItem>,
    sortOrder: String
): List<com.webtoapp.core.shell.GalleryShellItem> = when (sortOrder.uppercase()) {
    "NAME_ASC" -> items.sortedBy { it.name.lowercase() }
    "NAME_DESC" -> items.sortedByDescending { it.name.lowercase() }
    "DATE_ASC" -> items.sortedBy { it.createdAt }
    "DATE_DESC" -> items.sortedByDescending { it.createdAt }
    "TYPE" -> items.sortedBy { if (it.type == "VIDEO") 1 else 0 }
    else -> if (items is PagedGalleryItems) items else items.sortedBy { it.sortIndex }
}

private fun isLocalMediaAssetPath(path: String) = path.startsWith("/")

private val galleryBitmapDispatcher = Dispatchers.IO.limitedParallelism(2)

private suspend fun decodeGalleryAsset(
    context: android.content.Context,
    assetDecryptor: com.webtoapp.core.crypto.AssetDecryptor,
    assetPath: String,
    maxDimension: Int = BoundedBitmaps.DEFAULT_MAX_DIMENSION
): android.graphics.Bitmap? = withContext(galleryBitmapDispatcher) {
    val file = java.io.File(assetPath)
    if (isLocalMediaAssetPath(assetPath) && file.isFile && file.canRead()) {
        BoundedBitmaps.decodeBoundedBitmapFile(assetPath, maxDimension)
    } else {
        decodeMediaAsset(context, assetPath, maxDimension, assetDecryptor)
    }
}

private fun deriveGalleryItemsFromAssets(
    context: android.content.Context
): List<com.webtoapp.core.shell.GalleryShellItem> {
    return try {
        val assetEntries = context.assets.list("gallery")?.toList().orEmpty()
        if (assetEntries.isEmpty()) return emptyList()

        val entrySet = assetEntries.toSet()
        val normalized = assetEntries.map { name ->
            if (name.endsWith(".enc")) name.removeSuffix(".enc") else name
        }.toSet()

        val videoExts = setOf("mp4", "webm", "mkv", "avi", "mov", "3gp", "m4v")
        val imageExts = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "heic", "heif")

        normalized
            .filter { it.startsWith("item_") }
            .mapNotNull { name ->
                val ext = name.substringAfterLast('.', "").lowercase()
                val type = when {
                    ext in videoExts -> "VIDEO"
                    ext in imageExts -> "IMAGE"
                    else -> null
                } ?: return@mapNotNull null

                val index = name.substringAfter("item_").substringBefore(".").toIntOrNull()
                val thumbName = index?.let { "thumb_$it.jpg" }
                val thumbExists = thumbName?.let { tn -> tn in normalized || "${tn}.enc" in entrySet } == true

                val displayName = index?.let { "Media ${it + 1}" } ?: name
                val sortKey = index ?: Int.MAX_VALUE

                com.webtoapp.core.shell.GalleryShellItem(
                    id = name,
                    assetPath = "gallery/$name",
                    type = type,
                    name = displayName,
                    duration = 0,
                    thumbnailPath = if (thumbExists) "gallery/$thumbName" else null
                ) to sortKey
            }
            .sortedBy { it.second }
            .map { it.first }
    } catch (e: Exception) {
        AppLogger.w("ShellGallery", "Failed to derive gallery assets", e)
        emptyList()
    }
}

@Composable
fun ShellGalleryImageViewer(
    item: com.webtoapp.core.shell.GalleryShellItem,
    assetDecryptor: com.webtoapp.core.crypto.AssetDecryptor,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember(item.assetPath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var isLoading by remember(item.assetPath) { mutableStateOf(true) }

    LaunchedEffect(item.assetPath) {
        isLoading = true
        try {
            bitmap = decodeGalleryAsset(context, assetDecryptor, item.assetPath)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e("ShellGallery", "Failed to load image: ${item.assetPath}", e)
        }
        isLoading = false
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            WtaLoadingIndicator(color = MaterialTheme.colorScheme.primary)
        } else {
            bitmap?.let { bmp ->
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    val density = LocalDensity.current
                    val zoom = remember(item.assetPath) {
                        ZoomableState()
                    }
                    val viewportPx = with(density) {
                        Size(
                            maxWidth.toPx(),
                            maxHeight.toPx()
                        )
                    }
                    LaunchedEffect(viewportPx, bmp.width, bmp.height) {
                        zoom.setLayout(
                            viewportPx,
                            ZoomableState.fittedContentSize(
                                bmp.width, bmp.height, viewportPx
                            )
                        )
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = item.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(item.assetPath) {
                                detectTapGestures(
                                    onDoubleTap = { tap -> zoom.toggleZoom(tap) }
                                )
                            }
                            .zoomable(zoom),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                }
            }
        }
    }
}

@Composable
private fun ShellGalleryVideoPlayer(
    item: com.webtoapp.core.shell.GalleryShellItem,
    resume: GalleryVideoResume,
    assetDecryptor: com.webtoapp.core.crypto.AssetDecryptor,
    isCurrentPage: Boolean,
    isPlaying: Boolean,
    enableAudio: Boolean,
    showControls: Boolean,
    onPlayStateChange: (Boolean) -> Unit,
    onVideoEnded: () -> Unit,
    onToggleControls: () -> Unit,
    modifier: Modifier = Modifier,
    useDeviceFile: Boolean = false,
    playbackSpeed: Float = 1f,
    onSpeedChange: (Float) -> Unit = {},
    onSpeedMenuOpenChange: (Boolean) -> Unit = {},
    controlsBottomPadding: Dp = 0.dp,
    repeatVideo: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val onVideoCompleted by rememberUpdatedState(onVideoEnded)
    val isActivePage by rememberUpdatedState(isCurrentPage)
    var player by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
    var surfaceHolder by remember { mutableStateOf<android.view.SurfaceHolder?>(null) }
    var isPrepared by remember { mutableStateOf(false) }
    var tempVideoFile by remember { mutableStateOf<java.io.File?>(null) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var playbackFailed by remember(item.assetPath) { mutableStateOf(false) }
    val isEncrypted = remember(item.assetPath, useDeviceFile) {
        !useDeviceFile && assetDecryptor.isEncrypted(item.assetPath)
    }

    DisposableEffect(item.assetPath, useDeviceFile, isEncrypted) {
        val mediaPlayer = android.media.MediaPlayer()
        var assetFd: android.content.res.AssetFileDescriptor? = null

        val job = scope.launch(Dispatchers.IO) {
            try {

                withContext(Dispatchers.Main) {
                    mediaPlayer.setOnPreparedListener { mp ->
                        duration = mp.duration.toLong()
                        videoWidth = mp.videoWidth
                        videoHeight = mp.videoHeight
                        surfaceHolder?.let { mp.setDisplay(it) }
                        resume.restore(mp) {
                            currentPosition = mp.currentPosition.toLong()
                            isPrepared = true
                        }
                    }
                    mediaPlayer.setOnVideoSizeChangedListener { _, width, height ->
                        videoWidth = width
                        videoHeight = height
                    }
                    mediaPlayer.setOnCompletionListener {
                        resume.complete()
                        if (isActivePage) onVideoCompleted()
                    }
                    mediaPlayer.setOnErrorListener { _, _, _ ->
                        playbackFailed = true
                        true
                    }
                }

                if (useDeviceFile) {
                    val uri = Uri.parse(item.assetPath)
                    require(uri.scheme == "content")
                    val descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r")
                        ?: throw java.io.IOException("Video provider returned no file")
                    descriptor.use {
                        withContext(Dispatchers.Main) {
                            if (descriptor.declaredLength >= 0L) {
                                mediaPlayer.setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.declaredLength)
                            } else {
                                mediaPlayer.setDataSource(descriptor.fileDescriptor)
                            }
                            mediaPlayer.prepareAsync()
                        }
                    }
                    return@launch
                }

                if (!isEncrypted) {
                    val localFile = item.assetPath
                        .takeIf { isLocalMediaAssetPath(it) }
                        ?.let { java.io.File(it) }
                        ?.takeIf { it.isFile && it.canRead() }
                    if (localFile != null) {
                        withContext(Dispatchers.Main) {
                            mediaPlayer.setDataSource(localFile.absolutePath)
                            mediaPlayer.prepareAsync()
                        }
                        return@launch
                    }

                    try {
                        assetFd = context.assets.openFd(item.assetPath)
                        withContext(Dispatchers.Main) {
                            mediaPlayer.setDataSource(
                                assetFd!!.fileDescriptor,
                                assetFd!!.startOffset,
                                assetFd!!.length
                            )
                            mediaPlayer.prepareAsync()
                        }
                        return@launch
                    } catch (e: Exception) {
                        AppLogger.w("ShellGallery", "openFd failed, fallback to stream copy: ${item.assetPath}", e)
                    }

                    val ext = item.assetPath.substringAfterLast('.', "mp4")
                    val tempFile = java.io.File(context.cacheDir, "gallery_video_${System.currentTimeMillis()}.$ext")
                    context.assets.open(item.assetPath).use { input ->
                        tempFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    tempVideoFile = tempFile
                    withContext(Dispatchers.Main) {
                        mediaPlayer.setDataSource(tempFile.absolutePath)
                        mediaPlayer.prepareAsync()
                    }
                } else {

                    val encryptedPath =
                        item.assetPath + com.webtoapp.core.crypto.CryptoConstants.ENCRYPTED_EXTENSION
                    val decrypted = assetDecryptor.openEncryptedAsset(encryptedPath)
                        ?: throw java.io.IOException("加密视频不可读: $encryptedPath")
                    val ext = item.assetPath.substringAfterLast('.', "mp4")
                    val tempFile = java.io.File(context.cacheDir, "gallery_video_${System.currentTimeMillis()}.$ext")
                    decrypted.stream.use { input ->
                        tempFile.outputStream().use { output ->
                            input.copyTo(output, 64 * 1024)
                        }
                    }
                    tempVideoFile = tempFile
                    withContext(Dispatchers.Main) {
                        mediaPlayer.setDataSource(tempFile.absolutePath)
                        mediaPlayer.prepareAsync()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("ShellGallery", "Failed to load video: ${item.assetPath}", e)
                withContext(Dispatchers.Main) { playbackFailed = true }
            }
        }

        player = mediaPlayer

        onDispose {
            if (isPrepared) resume.save(mediaPlayer)
            job.cancel()
            try {
                assetFd?.close()
            } catch (e: Exception) {

            }
            try {
                mediaPlayer.release()
            } catch (e: Exception) {

            }
            player = null
            isPrepared = false
            videoWidth = 0
            videoHeight = 0

            tempVideoFile?.delete()
            tempVideoFile = null
        }
    }

    SaveGalleryPlaybackOnStop(resume, player, isPrepared)
    LaunchedEffect(isPlaying, isPrepared, isCurrentPage, playbackSpeed) {
        player?.let { mp ->
            if (isPrepared) {
                resume.setActive(mp, isCurrentPage, isPlaying)
                if (isPlaying && isCurrentPage) {
                    if (!mp.isPlaying) mp.start()
                    mp.applyGalleryPlaybackSpeed(playbackSpeed)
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
                    resume.tick(mp)
                } catch (e: Exception) {

                }
            }
            kotlinx.coroutines.delay(100)
        }
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleControls() },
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
                    }
                )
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

        if (playbackFailed) {
            Text(
                Strings.playbackFailed,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Center).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large).padding(24.dp)
            )
        }

        AnimatedVisibility(
            visible = showControls,
            enter = WtaPopIn,
            exit = WtaPopOut,
            modifier = Modifier.align(Alignment.BottomCenter)
                .padding(bottom = controlsBottomPadding)
                .consumeWindowInsets(PaddingValues(bottom = controlsBottomPadding))
        ) {
            GalleryVideoControls(
                currentPosition, duration, isPlaying, playbackSpeed,
                onPlayPause = { onPlayStateChange(!isPlaying) },
                onSeek = { position ->
                    if (isPrepared) player?.let { mp ->
                        mp.seekTo(position.toInt())
                        currentPosition = position
                    }
                },
                onSpeedChange = onSpeedChange,
                onSpeedMenuOpenChange = onSpeedMenuOpenChange
            )
        }
    }
}

@Composable
private fun ShellThumbnailCell(
    item: com.webtoapp.core.shell.GalleryShellItem,
    assetDecryptor: com.webtoapp.core.crypto.AssetDecryptor,
    description: String? = item.name
) {
    val context = LocalContext.current
    val thumbAssetPath = item.thumbnailPath
        ?: if (item.type == "IMAGE") item.assetPath else null

    var dimension by remember { mutableIntStateOf(0) }
    var bitmap by remember(thumbAssetPath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    val layoutModifier = Modifier.fillMaxSize().onSizeChanged {
        dimension = (maxOf(it.width, it.height) * 2).coerceAtMost(BoundedBitmaps.DEFAULT_MAX_DIMENSION)
    }

    LaunchedEffect(thumbAssetPath, dimension) {
        if (thumbAssetPath == null || dimension == 0) return@LaunchedEffect
        bitmap = try {
            decodeGalleryAsset(context, assetDecryptor, thumbAssetPath, dimension)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.e("ShellGallery", "Failed to load thumbnail: $thumbAssetPath", e)
            null
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = description,
            modifier = layoutModifier,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
    } else {
        Box(
            modifier = layoutModifier
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (item.type == "VIDEO") Icons.Outlined.Videocam else Icons.Outlined.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private const val SHELL_GALLERY_POSITION_PREFS = "shell_gallery"
private const val SHELL_GALLERY_POSITION_KEY = "last_index"

@Composable
private fun ShellGalleryOverview(
    galleryConfig: com.webtoapp.core.shell.GalleryShellConfig,
    items: List<com.webtoapp.core.shell.GalleryShellItem>,
    assetDecryptor: com.webtoapp.core.crypto.AssetDecryptor,
    history: GalleryWatchHistory,
    onBack: () -> Unit,
    onItemClick: (Int, Boolean) -> Unit
) {
    val entries = remember(items) {
        items.map { GalleryEntry(it.watchId(), it.name.ifBlank { it.assetPath.substringAfterLast('/') },
            it.createdAt, it.type == "VIDEO", it.duration) }
    }
    GalleryCollection(entries, galleryConfig.defaultView.uppercase(), galleryConfig.gridColumns,
        history, onBack, onItemClick) { index, description ->
        ShellThumbnailCell(items[index], assetDecryptor, description)
    }
}

private fun com.webtoapp.core.shell.GalleryShellItem.watchId(): String = id.ifBlank { assetPath }
