package com.webtoapp.ui.components

import com.webtoapp.ui.design.rememberImageReveal
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.apkbuilder.ApkTemplate
import com.webtoapp.core.apkbuilder.LauncherMonogram
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.WebApp
import com.webtoapp.ui.design.WtaSegmentedRow
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.theme.ifDescriptionsShown

@Composable
fun WtaAppIcon(
    app: WebApp,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    val iconPath = app.iconPath
    if (!iconPath.isNullOrBlank()) {
        AppIconImage(
            model = iconPath,
            contentDescription = app.name,
            modifier = modifier.size(size)
        )
    } else {
        Surface(
            modifier = modifier.size(size),
            shape = RoundedCornerShape(size / 4.5f),
            color = Color.Transparent
        ) {
            GeneratedAppIcon(app.name, app.apkExportConfig?.iconBackgroundColor, app.name)
        }
    }
}

@Composable
internal fun GeneratedAppIcon(name: String, background: String?, description: String) {
    val colors = MaterialTheme.colorScheme
    val backgroundOverride = remember(background) { ApkTemplate.parseIconBackgroundColor(background) }
    val monogram = remember(name, colors.primary, colors.onPrimary, backgroundOverride) {
        LauncherMonogram.from(name, colors, backgroundOverride)
    }
    val image = remember(monogram) { monogram.render(192).asImageBitmap() }
    Image(image, contentDescription = description, modifier = Modifier.fillMaxSize())
}

@Composable
fun AppIconImage(
    model: Any,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    crossfade: Boolean = false
) {
    val (reveal, ready) = rememberImageReveal(model)
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(model)
            .crossfade(false)
            .build(),
        contentDescription = contentDescription,
        modifier = modifier.then(reveal),
        onSuccess = { ready(!crossfade && it.result.dataSource == coil.decode.DataSource.MEMORY_CACHE) },
        contentScale = ContentScale.Fit
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppIconStyleSelector(
    preserveIconShape: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Strings.appIconStyle,
                modifier = Modifier.wtaSettingAnchor(Strings.appIconStyle),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            trailingAction?.invoke()
        }
        WtaSegmentedRow(
            options = listOf(Strings.adaptiveAppIcon, Strings.preserveAppIcon),
            selectedIndex = if (preserveIconShape) 1 else 0,
            onSelect = { onChange(it == 1) },
            enabled = enabled
        )
        Strings.appIconStyleHint.ifDescriptionsShown()?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
