package com.webtoapp.ui.components

import androidx.compose.ui.graphics.FilterQuality
import com.webtoapp.ui.design.WtaIconButton
import com.webtoapp.ui.design.WtaFineSlider
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaLoadingState
import com.webtoapp.ui.theme.LocalShowDescriptions
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StatusBarImageCropper(
    imageUri: Uri,
    statusBarHeightDp: Int,
    onCropComplete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val screenWidthPx = LocalWindowInfo.current.containerSize.width.takeIf { it > 0 }
        ?: context.resources.displayMetrics.widthPixels
    val topInset = WindowInsets.statusBars.getTop(density)
    val targetHeightPx = with(density) {
        if (statusBarHeightDp > 0) statusBarHeightDp.dp.roundToPx()
        else topInset.takeIf { it > 0 } ?: 24.dp.roundToPx()
    }.coerceAtLeast(1)
    var originalSize by remember(imageUri) { mutableStateOf(IntSize.Zero) }
    var originalBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var errorMessage by remember(imageUri) { mutableStateOf<String?>(null) }
    var position by rememberSaveable(imageUri) { mutableFloatStateOf(.5f) }
    var isCropping by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri) {
        try {
            val (dimensions, decoded) = withContext(Dispatchers.IO) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(imageUri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = calculateInSampleSize(bounds, 2048, 2048)
                }
                IntSize(bounds.outWidth, bounds.outHeight) to context.contentResolver.openInputStream(imageUri)?.use {
                    BitmapFactory.decodeStream(it, null, options)
                }
            }
            originalSize = dimensions
            originalBitmap = decoded
            if (originalBitmap == null) errorMessage = Strings.cannotParseImage
        } catch (e: java.io.IOException) {
            errorMessage = Strings.loadImageFailed.format(e.message)
        } catch (e: SecurityException) {
            errorMessage = Strings.cannotOpenImage
        }
    }
    val bitmap = originalBitmap
    val target = IntSize(screenWidthPx.coerceAtLeast(1), targetHeightPx)
    val crop = bitmap?.let {
        val scale = minOf(it.width.toDouble() / target.width, it.height.toDouble() / target.height)
        IntSize((scale * target.width).roundToInt().coerceIn(1, it.width),
            (scale * target.height).roundToInt().coerceIn(1, it.height))
    }
    val offset = if (bitmap == null || crop == null) IntOffset.Zero else IntOffset(
        ((bitmap.width - crop.width) * position).roundToInt(),
        ((bitmap.height - crop.height) * position).roundToInt()
    )
    WtaAlertDialog(
        onDismissRequest = { if (!isCropping) onDismiss() },
        icon = Icons.Default.CropFree, title = Strings.cropStatusBarBg,
        content = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (bitmap != null && crop != null) {
                    val vertical = crop.height < bitmap.height
                    val span = if (vertical) bitmap.height - crop.height else bitmap.width - crop.width
                    val pixel = if (vertical) offset.y else offset.x
                    if (span > 0) {
                        if (LocalShowDescriptions.current) {
                            Text(Strings.dragToSelectArea, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CropPreview(bitmap, crop, offset, !isCropping) { position = it }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${Strings.cropSize}  ${target.width} × ${target.height}",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text("${Strings.originalSize}  ${originalSize.width} × ${originalSize.height}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (span > 0) WtaIconButton({ position = .5f }, Icons.Outlined.RestartAlt, Strings.btnReset,
                            enabled = !isCropping && pixel != (span * .5f).roundToInt())
                    }
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Canvas(Modifier.fillMaxWidth().aspectRatio(target.width.toFloat() / target.height)) {
                        drawImage(image, srcOffset = offset, srcSize = crop,
                            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                            filterQuality = FilterQuality.Low)
                    }
                    if (span > 0) {
                        WtaFineSlider(if (vertical) Strings.multiWebFocusY else Strings.multiWebFocusX,
                            pixel, 0..span, display = "$pixel px", enabled = !isCropping) {
                            position = it.toFloat() / span
                        }
                    }
                } else if (errorMessage == null) {
                    WtaLoadingState(Modifier.padding(24.dp), Strings.loadingImage, fillMaxSize = false)
                }
                errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (isCropping) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (bitmap != null && crop != null) {
                        isCropping = true
                        errorMessage = null
                        scope.launch {
                            val result = cropAndSave(context, bitmap, offset, crop, target)
                            isCropping = false
                            if (result != null) onCropComplete(result) else errorMessage = Strings.saveFailed
                        }
                    }
                },
                enabled = bitmap != null && !isCropping
            ) { Text(Strings.confirmCrop) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isCropping) { Text(Strings.btnCancel) } }
    )
}

@Composable
private fun CropPreview(
    bitmap: Bitmap,
    crop: IntSize,
    offset: IntOffset,
    enabled: Boolean,
    move: (Float) -> Unit
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val colors = MaterialTheme.colorScheme
    val vertical = crop.height < bitmap.height
    val span = if (vertical) bitmap.height - crop.height else bitmap.width - crop.width
    val length = if (vertical) crop.height else crop.width
    val current by rememberUpdatedState(if (vertical) offset.y else offset.x)
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center
    ) {
        val height = minOf(280.dp, maxWidth * (bitmap.height.toFloat() / bitmap.width))
        val width = minOf(maxWidth, height * (bitmap.width.toFloat() / bitmap.height))
        Canvas(Modifier.size(width, height).clip(MaterialTheme.shapes.medium)
            .pointerInput(enabled, span, vertical, length) {
                if (!enabled || span == 0) return@pointerInput
                detectTapGestures { point ->
                    val fraction = if (vertical) point.y / size.height else point.x / size.width
                    move(((fraction * (span + length) - length / 2f) / span).coerceIn(0f, 1f))
                }
            }.pointerInput(enabled, span, vertical, length) {
                if (!enabled || span == 0) return@pointerInput
                var start = 0f
                detectDragGestures(onDragStart = { start = current.toFloat() }) { event, delta ->
                    event.consume()
                    start += (if (vertical) delta.y / size.height else delta.x / size.width) * (span + length)
                    start = start.coerceIn(0f, span.toFloat())
                    move(start / span)
                }
            }
        ) {
            drawImage(image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            val shade = colors.scrim.copy(alpha = .58f)
            val scale = if (vertical) size.height / bitmap.height else size.width / bitmap.width
            val a = current * scale
            val b = (current + length) * scale
            if (vertical) {
                drawRect(shade, size = Size(size.width, a))
                drawRect(shade, Offset(0f, b), Size(size.width, (size.height - b).coerceAtLeast(0f)))
            } else {
                drawRect(shade, size = Size(a, size.height))
                drawRect(shade, Offset(b, 0f), Size((size.width - b).coerceAtLeast(0f), size.height))
            }
        }
    }
}

private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
    var inSampleSize = 1
    while (options.outWidth / inSampleSize > reqWidth * 2 || options.outHeight / inSampleSize > reqHeight * 2 ||
        options.outWidth.toLong() * options.outHeight / inSampleSize / inSampleSize > reqWidth.toLong() * reqHeight * 2) {
        inSampleSize *= 2
    }
    return inSampleSize
}

private suspend fun cropAndSave(
    context: android.content.Context,
    bitmap: Bitmap,
    offset: IntOffset,
    crop: IntSize,
    target: IntSize
): String? = withContext(Dispatchers.IO) {
    try {
        val output = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        try {
            android.graphics.Canvas(output).drawBitmap(
                bitmap,
                android.graphics.Rect(offset.x, offset.y, offset.x + crop.width, offset.y + crop.height),
                android.graphics.Rect(0, 0, target.width, target.height),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
            val directory = File(context.filesDir, "statusbar_backgrounds")
            if (!directory.isDirectory && !directory.mkdirs()) throw java.io.IOException()
            val file = File.createTempFile("statusbar_bg_", ".png", directory)
            try {
                FileOutputStream(file).use { stream ->
                    if (!output.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw java.io.IOException()
                }
                file.absolutePath
            } catch (failure: java.io.IOException) {
                file.delete()
                throw failure
            }
        } finally {
            output.recycle()
        }
    } catch (e: Exception) {
        AppLogger.e("StatusBarImageCropper", "Operation failed", e)
        null
    }
}
