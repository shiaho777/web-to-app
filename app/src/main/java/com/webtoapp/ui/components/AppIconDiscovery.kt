@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.components

import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.webtoapp.core.host.icons.IconSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaLoadingIndicator
import com.webtoapp.ui.design.WtaToggleRow
import com.webtoapp.ui.design.wtaSettingAnchor
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.util.FaviconFetcher
import kotlinx.coroutines.delay
import java.io.File

@Stable
class AppIconDiscovery internal constructor(
    internal val source: IconSource?,
    internal val automatic: Boolean,
    internal val toggle: (Boolean) -> Unit,
    internal val manual: () -> Unit
) {
    internal var busy by mutableStateOf(false)
    internal var failed by mutableStateOf(false)
    internal var choices by mutableStateOf(emptyList<FaviconFetcher.Choice>())
    internal var selected by mutableStateOf<FaviconFetcher.Choice?>(null)
    internal var request by mutableIntStateOf(0)
    internal var pending by mutableStateOf<FaviconFetcher.Choice?>(null)
}

@Composable
internal fun rememberAppIconDiscovery(
    source: IconSource?,
    currentPath: String?,
    newProject: Boolean,
    apply: (String?) -> Unit
): AppIconDiscovery {
    val context = LocalContext.current
    val path by rememberUpdatedState(currentPath)
    val update by rememberUpdatedState(apply)
    var automatic by rememberSaveable { mutableStateOf(newProject && currentPath == null) }
    var automaticPath by rememberSaveable { mutableStateOf<String?>(null) }
    var previous by remember { mutableStateOf(source) }
    var generation by remember { mutableIntStateOf(0) }
    val controller = remember(source, automatic, generation) {
        AppIconDiscovery(source, automatic, toggle = {
            automatic = it
            generation++
        }, manual = {
            automatic = false
            automaticPath = null
            generation++
        })
    }
    LaunchedEffect(controller, controller.request, controller.pending) {
        val token = generation
        val replacingAuto = path != null && path == automaticPath
        if (replacingAuto && (previous != source || !automatic)) {
            update(null)
            automaticPath = null
        }
        previous = source
        if (source == null) return@LaunchedEffect
        val explicit = controller.request > 0
        val selection = controller.pending
        val canApply = path == null || replacingAuto
        fun isCurrent() = generation == token && (selection != null || path == null || path == automaticPath)
        if (selection == null && !explicit && !automatic) return@LaunchedEffect
        if (!explicit && selection == null) delay(if (source is IconSource.Website) 700 else 150)
        controller.busy = true
        controller.failed = false
        try {
            val choice = selection ?: run {
                val options = FaviconFetcher.discover(source, allowGoogleFallback = explicit)
                controller.selected = null
                controller.choices = options
                controller.failed = options.isEmpty()
                if (!canApply) return@LaunchedEffect
                options.firstOrNull() ?: return@LaunchedEffect
            }
            if (!isCurrent()) return@LaunchedEffect
            val saved = FaviconFetcher.stage(context, choice)
            if (saved == null) {
                controller.failed = true
                return@LaunchedEffect
            }
            if (!isCurrent()) return@LaunchedEffect
            automaticPath = saved.takeIf { selection == null && automatic }
            controller.selected = choice
            update(saved)
        } finally {
            controller.busy = false
        }
    }
    return controller
}

@Composable
internal fun rememberProjectIconDiscovery(
    directory: String?,
    icon: Uri?,
    isEdit: Boolean,
    staticDir: String? = null,
    update: (Uri?) -> Unit
) = rememberAppIconDiscovery(IconSource.directory(directory, staticDir), icon?.path, !isEdit) { path ->
    update(path?.let { Uri.fromFile(File(it)) })
}

internal suspend fun AppIconDiscovery.outputIcon(context: Context, directory: String, current: Uri?): Uri? {
    if (!automatic || current != null) return current
    val project = IconSource.directory(directory) ?: return null
    val choice = FaviconFetcher.discover(project, firstOnly = true).firstOrNull() ?: return null
    return try {
        FaviconFetcher.stage(context, choice)?.let { Uri.fromFile(File(it)) }
    } finally {
        choice.bitmap.recycle()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppIconControls(discovery: AppIconDiscovery, chooseIcon: @Composable () -> Unit) {
    WtaToggleRow(
        title = Strings.autoAppIcon,
        checked = discovery.automatic,
        onCheckedChange = discovery.toggle,
        subtitle = discovery.selected?.let { "${it.name} · ${it.bitmap.width} × ${it.bitmap.height}" }
            ?: Strings.autoAppIconHint.ifDescriptionsShown(),
        modifier = Modifier.wtaSettingAnchor(Strings.autoAppIcon)
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        chooseIcon()
        TextButton(
            enabled = discovery.source != null && !discovery.busy,
            onClick = {
                discovery.pending = null
                discovery.request++
            },
            modifier = Modifier.wtaSettingAnchor(Strings.fetchWebsiteIcon)
        ) {
            if (discovery.busy) {
                WtaLoadingIndicator(size = 16.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(if (discovery.choices.isEmpty()) Strings.fetchWebsiteIcon else Strings.refresh)
        }
        if (discovery.failed) {
            Text(Strings.noAppIconFound, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (discovery.choices.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                discovery.choices.forEach { choice ->
                    val active = discovery.selected == choice
                    val bitmap = choice.bitmap
                    TonalToggleButton(
                        checked = active, enabled = !discovery.busy,
                        onCheckedChange = { discovery.pending = choice },
                        contentPadding = PaddingValues(8.dp),
                        modifier = Modifier.size(56.dp).semantics { role = Role.RadioButton }
                    ) {
                        Image(bitmap.asImageBitmap(), "${Strings.labelIcon} ${choice.name} ${bitmap.width} × ${bitmap.height}",
                            Modifier.size(40.dp))
                    }
                }
            }
        }
    }
}
