package com.webtoapp.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.engine.download.EngineFileManager
import com.webtoapp.core.engine.download.GeckoEngineDownloader
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.ApkArchitecture
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.wtaSettingAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun EngineFileManager.geckoForExport(architecture: ApkArchitecture): Boolean =
    getDownloadedVersion(EngineType.GECKOVIEW) == GeckoEngineDownloader.DEFAULT_VERSION &&
        (isAbiDownloaded(EngineType.GECKOVIEW, getDevicePrimaryAbi()) ||
            architecture.abiFilters.any { isAbiDownloaded(EngineType.GECKOVIEW, it) })

@Composable
internal fun ProjectEngineRow(
    engine: EngineType,
    architecture: ApkArchitecture,
    onEngineSelected: (EngineType) -> Unit,
    onOpenBrowserKernel: () -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val geckoAvailable by produceState<Boolean?>(null, context, lifecycle, architecture) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) { EngineFileManager(context).geckoForExport(architecture) }
        }
    }
    Column(Modifier.wtaSettingAnchor(Strings.engineSelectTitle)
        .padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap)) {
        EngineSelectionCard(
            selectedEngine = engine.name,
            isGeckoDownloaded = geckoAvailable,
            onOpenBrowserKernel = onOpenBrowserKernel,
            canNavigate = true,
            onEngineSelected = { onEngineSelected(EngineType.fromString(it)) }
        )
    }
}
