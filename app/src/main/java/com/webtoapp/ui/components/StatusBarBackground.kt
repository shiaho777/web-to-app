package com.webtoapp.ui.components

import com.webtoapp.ui.shared.StatusBarAppearance
import android.content.Context
import android.graphics.Bitmap
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.shared.SafeBitmapImage
import com.webtoapp.util.BoundedBitmaps
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import java.io.File

private fun loadStatusBarImageBitmap(context: Context, backgroundImagePath: String): android.graphics.Bitmap? {
    return try {
        val file = File(backgroundImagePath)
        if (file.exists()) {
            if (!BoundedBitmaps.isProbablyImageFile(file)) return null
            BoundedBitmaps.decodeBoundedBitmapFile(backgroundImagePath)
        } else {
            val assetPath = backgroundImagePath.removePrefix("assets/")
            context.assets.open(assetPath).use { inputStream ->
                BoundedBitmaps.decodeBoundedBitmapStream(inputStream)
            }
        }
    } catch (e: Exception) {
        AppLogger.e("StatusBarBackground", "加载状态栏背景图片失败: $backgroundImagePath", e)
        null
    }
}

internal class StatusBarImage(val bitmap: ImageBitmap, val samples: IntArray)

internal fun statusBarImageSamples(bitmap: Bitmap, width: Int, height: Int): IntArray {
    val scale = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
    if (width <= 0 || height <= 0) return intArrayOf()
    val cropWidth = width / scale
    val cropHeight = height / scale
    return IntArray(80) { index ->
        val xFraction = ((index % 10) + 0.5f) / 32f
        val x = if (index % 20 < 10) xFraction else 1f - xFraction
        val y = ((index / 20) + 0.5f) / 4f
        bitmap.getPixel(
            (bitmap.width / 2f + (x - 0.5f) * cropWidth).toInt().coerceIn(0, bitmap.width - 1),
            (bitmap.height / 2f + (y - 0.5f) * cropHeight).toInt().coerceIn(0, bitmap.height - 1)
        )
    }
}

@Composable
internal fun rememberStatusBarImage(path: String?, heightDp: Int, widthPx: Int? = null): StatusBarImage? {
    if (path.isNullOrBlank() || heightDp == 0) return null
    val context = LocalContext.current
    val density = LocalDensity.current
    val width = widthPx ?: with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val height = if (heightDp < 0) WindowInsets.statusBars.getTop(density) else with(density) { heightDp.dp.roundToPx() }
    if (height <= 0) return null
    val bitmap = remember(context, path) { loadStatusBarImageBitmap(context, path) } ?: return null
    return remember(bitmap, width, height) {
        StatusBarImage(bitmap.asImageBitmap(), statusBarImageSamples(bitmap, width, height))
    }
}

@Composable
internal fun StatusBarOverlay(
    appearance: StatusBarAppearance,
    heightDp: Int,
    modifier: Modifier = Modifier,
    image: StatusBarImage? = null
) {
    if (appearance.bandColor == null && image == null) return

    val density = LocalDensity.current
    val actualHeight = if (heightDp >= 0) heightDp.dp else with(density) {
        WindowInsets.statusBars.getTop(density).toDp()
    }
    if (actualHeight <= 0.dp) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(actualHeight)
            .background(appearance.bandColor?.let { Color(it) } ?: Color.Transparent)
    ) {
        if (image != null) {
            SafeBitmapImage(
                bitmap = image.bitmap,
                contentDescription = Strings.statusBarBackground,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = appearance.imageAlpha
            )
        }
    }
}
