package com.webtoapp.ui.shell

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.crypto.SecureAssetLoader
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.MultiWebShellConfig
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.data.model.MultiWebAppearance
import com.webtoapp.data.model.MultiWebPicture
import com.webtoapp.ui.shared.TopTabAppearance
import com.webtoapp.ui.shared.TopTabChrome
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
    val foreground = siteForeground(base)
    Box(modifier.background(base)) {
        appearance?.background?.let {
            MultiWebImage(it, Modifier.matchParentSize())
            Spacer(Modifier.matchParentSize().background(base.copy(alpha = 0.66f)))
        }
        CompositionLocalProvider(LocalContentColor provides foreground, content = content)
    }
}

internal fun MultiWebAppearance.samplesTabHeader(top: Boolean): Boolean = when (backgroundMode(top)) {
    "PAGE" -> true
    "CUSTOM" -> top && background == null && parseBandColor(backgroundColor)?.alpha == 1f
    else -> false
}

internal fun MultiWebAppearance.resolveTabBar(top: Boolean, surface: Color, page: TopTabAppearance?): TopTabAppearance {
    val mode = backgroundMode(top)
    val color = when (mode) {
        "PAGE" -> parseBandColor(page?.background)
        "CUSTOM" -> parseBandColor(backgroundColor)
        else -> null
    }
    val visible = color?.compositeOver(surface) ?: surface
    val hex = "#%06X".format(visible.toArgb() and 0xFFFFFF)
    if (!top || !samplesTabHeader(top)) return TopTabAppearance(hex)
    val header = page?.takeIf { hex.equals(it.background, ignoreCase = true) }?.darkContent
    val darkContent = when {
        header != null -> header
        preferLightTabText(visible, hex) -> false
        else -> null
    }
    return TopTabAppearance(hex, darkContent)
}

private const val MIN_WHITE_TAB_CONTRAST = 4f
private const val MIN_TAB_SATURATION = 0.5f

private fun preferLightTabText(background: Color, hex: String): Boolean {
    val whiteContrast = contrast(Color.White, background)
    if (whiteContrast < MIN_WHITE_TAB_CONTRAST || whiteContrast >= contrast(Color.Black, background)) return false
    if (!TopTabChrome.textIsLightOn(hex)) return false
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(background.toArgb(), hsl)
    return hsl[1] >= MIN_TAB_SATURATION
}

internal fun readableOn(background: Color): Color =
    if (background.luminance() > 0.179f) Color.Black else Color.White

internal data class SiteTone(val panel: Color, val ink: Color, val resting: Color = ink)

internal fun headerTabTone(surface: Color, darkContent: Boolean): SiteTone {
    val ink = if (darkContent) Color.Black else Color.White
    val shade = if (darkContent) Color.White else Color.Black
    val panel = shade.copy(alpha = 0.18f).compositeOver(surface)
    val muted = ink.copy(alpha = 0.88f).compositeOver(surface)
    return SiteTone(panel, ink, if (contrast(muted, surface) >= 3f) muted else ink)
}

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance() + 0.05f
    val y = b.luminance() + 0.05f
    return maxOf(x, y) / minOf(x, y)
}

@Composable
internal fun siteForeground(background: Color): Color {
    val standard = MaterialTheme.colorScheme.onSurface
    return if (contrast(standard, background) >= 4.5f) standard else readableOn(background)
}

internal fun resolveSiteTone(seed: Color, surface: Color): SiteTone {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val light = surface.luminance() > 0.179f
    val chroma = hsl[1].coerceAtMost(0.68f)
    val base = Color.hsl(hsl[0], chroma, if (light) 0.42f else 0.72f)
    val panel = base.copy(alpha = if (light) 0.14f else 0.20f).compositeOver(surface)
    val strong = readableOn(surface)
    val selected = if (contrast(strong, panel) >= 4.5f) panel
        else lerp(surface, if (light) Color.White else Color.Black, 0.32f)
    val text = Color.hsl(hsl[0], chroma, if (light) 0.32f else 0.80f)
    for (step in 0..5) {
        val ink = lerp(text, strong, step / 5f)
        if (contrast(ink, selected) >= 4.5f && contrast(ink, surface) >= 4.5f) return SiteTone(selected, ink)
    }
    return SiteTone(selected, strong)
}

@Composable
internal fun siteTone(site: MultiWebSiteShellConfig?, surface: Color): SiteTone {
    val seed = parseBandColor(site?.artwork?.accent)?.compositeOver(surface) ?: MaterialTheme.colorScheme.primary
    return remember(seed, surface) { resolveSiteTone(seed, surface) }
}

@Composable
internal fun SitePlate(size: Dp, tone: SiteTone, content: @Composable () -> Unit) {
    Box(Modifier.size(size).background(tone.panel, RoundedCornerShape(32)),
        contentAlignment = Alignment.Center) { content() }
}

@Composable
internal fun MaterialSiteCard(
    site: MultiWebSiteShellConfig,
    showIcon: Boolean,
    aspect: Float,
    metrics: SiteCardMetrics,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    saved: Boolean,
    onSavedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    legacyColor: Color? = null
) {
    val colors = MaterialTheme.colorScheme
    val style = LocalMultiWebStyle.current.appearance ?: MultiWebAppearance()
    val accent = parseBandColor(site.artwork?.accent)
    val tone = legacyColor?.let { resolveSiteTone(it, colors.surface) } ?: siteTone(site, colors.surface)
    val container = when {
        legacyColor != null -> tone.panel
        accent == null -> colors.surfaceContainer
        colors.surface.luminance() < 0.18f && accent.luminance() > 0.45f -> tone.panel
        else -> accent.compositeOver(colors.surfaceContainer)
    }
    val foreground = siteForeground(container)
    val cover = site.artwork?.cover?.takeIf { style.coverPercent > 0 }
    val title = when (style.cardTitle) {
        "TOP" -> Alignment.TopStart
        "CENTER" -> Alignment.CenterStart
        else -> Alignment.BottomStart
    }
    val radius = if (legacyColor != null) metrics.cornerDp else style.cardRadius.coerceIn(0, 36)
    Card(
        modifier = modifier.aspectRatio(aspect).alpha(style.cardOpacity.coerceIn(30, 100) / 100f),
        shape = RoundedCornerShape(radius.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = style.cardShadow.coerceIn(0, 12).dp),
        border = if (style.cardBorder) BorderStroke(1.dp, foreground.copy(alpha = 0.26f)) else null,
        colors = CardDefaults.cardColors(containerColor = container, contentColor = foreground)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().combinedClickable(
            onClick = onClick, onLongClickLabel = Strings.multiWebEditSite, onLongClick = onEdit
        )) {
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            val compact = maxHeight < (88 + 44 * fontScale).dp || maxWidth < 116.dp
            val domain = extractDomain(site.url)
            val subtitle = when {
                maxHeight < (24 + 44 * fontScale).dp -> null
                saved && site.category.isNotBlank() -> site.category
                style.showDomains && site.name.isNotBlank() && domain.isNotBlank() && domain != site.name -> domain
                else -> null
            }
            val inset = if (compact) 8.dp else metrics.paddingDp.dp
            val plate = if (legacyColor != null || accent != null) tone.copy(panel = colors.surface) else tone
            val fitsIcon = showIcon && maxWidth >= (44 + 28 * fontScale).dp
            val singleLine = compact || subtitle != null || maxHeight < (90 + 48 * fontScale).dp
            val label: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(site.name.ifBlank { domain },
                        style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold, maxLines = if (singleLine) 1 else 2,
                        overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, color = foreground.copy(alpha = 0.78f))
                    }
                }
            }
            if (cover != null) {
                MultiWebImage(
                    cover,
                    Modifier.fillMaxWidth().fillMaxHeight(style.coverPercent.coerceAtMost(100) / 100f)
                        .align(if (style.cardTitle == "TOP") Alignment.BottomCenter else Alignment.TopCenter),
                    when (style.coverScale) {
                        "FIT" -> ContentScale.Fit
                        "FILL" -> ContentScale.FillBounds
                        else -> ContentScale.Crop
                    }
                )
            }
            if (compact || cover != null) {
                val editVisible = maxWidth >= (102 + 30 * fontScale).dp
                val inlineIcon = fitsIcon && (!editVisible || maxWidth >= 155.dp)
                Row(
                    Modifier.align(title).fillMaxWidth()
                        .then(if (cover != null) Modifier.background(container.copy(alpha = 0.94f)) else Modifier)
                        .heightIn(min = 48.dp).padding(start = inset, end = if (editVisible) 2.dp else inset),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (inlineIcon) {
                        if (compact) SiteIconContent(site, 18.dp, foreground)
                        else SitePlate(34.dp, plate) { SiteIconContent(site, 20.dp, plate.ink) }
                    }
                    Box(Modifier.weight(1f).padding(vertical = 4.dp)) { label() }
                    if (editVisible) SiteEditButton(site)
                }
            } else {
                val iconSize = metrics.iconDp.dp
                val showBoth = maxWidth >= inset + (if (showIcon) iconSize else 0.dp) + 104.dp
                Row(
                    Modifier.fillMaxWidth().padding(start = inset, end = 4.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showIcon) SitePlate(iconSize, plate) { SiteIconContent(site, iconSize * 0.58f, plate.ink) }
                    Spacer(Modifier.weight(1f))
                    SiteEditButton(site)
                    if (showBoth) SiteSaveButton(saved, onSavedChange)
                }
                Box(Modifier.fillMaxSize().padding(start = inset, end = inset, top = 66.dp, bottom = inset),
                    contentAlignment = title) {
                    label()
                }
            }
        }
    }
}
