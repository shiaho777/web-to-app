package com.webtoapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.ui.design.*
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
internal fun ProjectDates(app: WebAppSummary) {
    val locale = Strings.lang.locale
    val dates = remember(app.createdAt, app.updatedAt, locale, Strings.lang) {
        val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
        listOfNotNull(
            app.updatedAt.takeIf { it > 0 }?.let { Strings.homeUpdated.format(format.format(Date(it))) },
            app.createdAt.takeIf { it > 0 && it / 60_000 != app.updatedAt / 60_000 }?.let { Strings.homeCreated.format(format.format(Date(it))) }
        )
    }
    for (date in dates) {
        Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun HomeThumbnail(
    app: WebAppSummary,
    imageLoader: ImageLoader,
    path: String?,
    version: Int,
    loading: Boolean,
    failed: Boolean,
    onRefresh: (() -> Unit)?,
    onLaunch: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(app.id) { mutableStateOf(false) }
    val request = remember(context, path, app.id, app.updatedAt, version) {
        path?.let {
            val key = "wta_shot_${app.id}_${app.updatedAt}_${it}_v$version"
            ImageRequest.Builder(context)
                .data(File(it))
                .memoryCacheKey(key)
                .diskCacheKey(key)
                .crossfade(false)
                .build()
        }
    }
    var unreadable by remember(request) { mutableStateOf(false) }
    val label = "${Strings.homeThumbnail} · ${app.name}"
    Box(
        modifier = Modifier
            .size(60.dp, 76.dp)
            .clip(RoundedCornerShape(WtaRadius.Control))
            .background(colors.surfaceContainerHigh)
            .clickable(role = Role.Button, onClickLabel = label) { expanded = true },
        contentAlignment = Alignment.Center
    ) {
        if (request != null && !unreadable) {
            AsyncImage(
                model = request, imageLoader = imageLoader, contentDescription = label,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter, onError = { unreadable = true }
            )
        } else if (!loading) {
            Icon(Icons.Outlined.BrokenImage, Strings.homeThumbnailFailed, tint = colors.onSurfaceVariant)
        }
        if (loading) WtaLoadingIndicator(size = WtaSize.Icon, color = colors.primary)
    }
    if (!expanded) return
    HostModalSheet(onDismiss = { expanded = false }) { closeWith ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.ScreenHorizontal)
                .padding(bottom = WtaSpacing.Medium),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.Medium)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.name, style = MaterialTheme.typography.titleLargeEmphasized,
                    modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                WtaIconButton({ closeWith { expanded = false } }, Icons.Outlined.Close, Strings.close)
            }
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
            ) {
                if (request != null && !unreadable) {
                    AsyncImage(
                        model = request, imageLoader = imageLoader, contentDescription = label,
                        contentScale = ContentScale.Fit,
                        onError = { unreadable = true },
                        modifier = Modifier.fillMaxWidth()
                            .heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.52f)
                            .clip(MaterialTheme.shapes.large)
                            .background(colors.surfaceContainerLow)
                    )
                }
                if (loading) {
                    WtaLoadingIndicator(size = WtaSize.Icon, modifier = Modifier.align(Alignment.CenterHorizontally))
                } else if (failed || unreadable || request == null) {
                    Text(Strings.homeThumbnailFailed, color = colors.error, style = MaterialTheme.typography.bodyMedium)
                }
                ProjectDates(app)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                if (onRefresh != null) {
                    WtaButton(
                        onRefresh, Strings.refresh, Modifier.weight(1f), variant = WtaButtonVariant.Tonal,
                        leadingIcon = Icons.Outlined.Refresh, enabled = !loading
                    )
                }
                WtaButton(
                    { closeWith { expanded = false; onLaunch() } },
                    Strings.btnPreview, Modifier.weight(1f), leadingIcon = Icons.Outlined.PlayArrow
                )
            }
        }
    }
}
