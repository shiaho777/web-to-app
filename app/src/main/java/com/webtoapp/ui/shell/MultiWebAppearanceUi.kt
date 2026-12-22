package com.webtoapp.ui.shell

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import com.webtoapp.data.model.MultiWebAppearance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.crypto.SecureAssetLoader
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.ui.shared.parseBandColor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val LocalMultiWebStyle = staticCompositionLocalOf { MultiWebShellConfig() }
internal val LocalMultiWebProject = staticCompositionLocalOf<File?> { null }

@Composable
internal fun MultiWebImage(picture: MultiWebPicture, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop, onError: () -> Unit = {}) {
    val context = LocalContext.current
    val root = LocalMultiWebProject.current
    val model by produceState<Any?>(null, picture.asset, picture.pickedUri, root) {
        value = null
        value = when {
            picture.pickedUri != null -> Uri.parse(picture.pickedUri)
            !picture.hasStoredAsset() -> null
            root != null -> picture.file(root)
            else -> withContext(Dispatchers.IO) {
                val path = picture.packagedPath()
                val loader = SecureAssetLoader.getInstance(context)
                if (loader.isEncrypted(path)) loader.openAssetStream(path)?.use { it.readBytes() }
                else "file:///android_asset/$path"
            }
        }
    }
    val request = remember(context, model, picture.asset) {
        ImageRequest.Builder(context).data(model).apply {
            if (model is ByteArray) memoryCacheKey(picture.asset)
        }.build()
    }
    if (model == null) {
        Spacer(modifier)
        return
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        onError = { onError() },
        modifier = modifier,
        contentScale = scale,
        alignment = BiasAbsoluteAlignment(
            picture.focusX.coerceIn(0f, 1f) * 2f - 1f,
            picture.focusY.coerceIn(0f, 1f) * 2f - 1f
        )
    )
}

@Composable
internal fun MultiWebBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val appearance = LocalMultiWebStyle.current.appearance
    val surface = MaterialTheme.colorScheme.surface
    val base = parseBandColor(appearance?.backgroundColor)?.compositeOver(surface) ?: surface
    val foreground = readableOn(base)
    Box(modifier.background(base)) {
        appearance?.background?.let {
            MultiWebImage(it, Modifier.matchParentSize())
            Spacer(Modifier.matchParentSize().background(base.copy(alpha = 0.66f)))
        }
        CompositionLocalProvider(LocalContentColor provides foreground, content = content)
    }
}

internal fun readableOn(background: Color): Color =
    if (background.luminance() > 0.179f) Color.Black else Color.White

@Composable
internal fun MaterialSiteCard(
    site: MultiWebSiteShellConfig,
    showIcon: Boolean,
    aspect: Float,
    metrics: SiteCardMetrics,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val accent = parseBandColor(site.artwork?.accent)
    val container = accent?.compositeOver(colors.surfaceContainer) ?: colors.surfaceContainer
    val foreground = if (accent != null) readableOn(container) else colors.onSurface
    val cover = site.artwork?.cover
    val style = LocalMultiWebStyle.current.appearance ?: MultiWebAppearance()
    val title = when (style.cardTitle) {
        "TOP" -> Alignment.TopStart
        "CENTER" -> Alignment.CenterStart
        else -> Alignment.BottomStart
    }
    Card(
        onClick = onClick,
        modifier = modifier.aspectRatio(aspect).alpha(style.cardOpacity.coerceIn(30, 100) / 100f),
        shape = RoundedCornerShape(style.cardRadius.coerceIn(0, 36).dp),
        elevation = CardDefaults.cardElevation(defaultElevation = style.cardShadow.coerceIn(0, 12).dp),
        border = if (style.cardBorder) BorderStroke(1.dp, colors.outline) else null,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = foreground)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 96.dp
            val showDomain = maxHeight >= 62.dp && LocalMultiWebStyle.current.appearance?.showDomains != false
            val inset = if (compact) 5.dp else metrics.paddingDp.dp
            if (cover != null && style.coverPercent > 0) MultiWebImage(
                cover,
                Modifier.fillMaxWidth().fillMaxHeight(style.coverPercent.coerceIn(0, 100) / 100f)
                    .align(if (style.cardTitle == "TOP") Alignment.BottomCenter else Alignment.TopCenter),
                when (style.coverScale) {
                    "FIT" -> ContentScale.Fit
                    "FILL" -> ContentScale.FillBounds
                    else -> ContentScale.Crop
                }
            )
            Column(
                Modifier.align(title).fillMaxWidth()
                    .then(if (cover != null) Modifier.background(container.copy(alpha = 0.94f)) else Modifier)
                    .padding(inset),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (showIcon && !compact) SiteIconContent(site, 20.dp, 18.sp, foreground)
                val domain = extractDomain(site.url)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (showIcon && compact) SiteIconContent(site, 14.dp, 12.sp, foreground)
                    Text(site.name.ifBlank { domain }, style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall,
                        maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                }
                if (showDomain && domain.isNotBlank() && domain != site.name) {
                    Text(domain, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = foreground.copy(alpha = 0.8f))
                }
            }
        }
    }
}
