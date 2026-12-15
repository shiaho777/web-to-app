package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.webtoapp.core.download.DependencyDownloadEngine
import com.webtoapp.core.download.DependencyDownloadEngine.State
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.progressMotionEnabled

internal fun nextBuildPercent(previous: Int?, reported: Int): Int? =
    if (reported <= (previous ?: 0)) previous else reported.coerceAtMost(99)

internal enum class ApkStage(val start: Int) {
    Prepare(0), Package(10), Sign(70), Verify(85), Analyze(90);

    companion object {
        fun current(percent: Int?): ApkStage = entries.last { it.start <= (percent ?: 0).coerceAtLeast(0) }
    }
}

internal fun buildPhase(percent: Int?): String = when (ApkStage.current(percent)) {
    ApkStage.Prepare -> Strings.preparing
    ApkStage.Package -> Strings.shareApkBuilding
    ApkStage.Sign -> Strings.signingApk
    ApkStage.Verify -> Strings.updateVerifying
    ApkStage.Analyze -> Strings.apkAnalysisTitle
}

internal data class RuntimeProgress(
    val label: String,
    val details: String? = null,
    val fraction: Float? = null,
    val paused: Boolean = false,
    val transferStart: Long? = null
)

private fun transferProgress(
    name: String,
    bytes: Long,
    total: Long,
    started: Long,
    speed: Long?
): RuntimeProgress {
    val paused = speed == null
    val details = buildString {
        append(DependencyDownloadEngine.formatSize(bytes))
        if (total > 0) append(" / ").append(DependencyDownloadEngine.formatSize(total))
        if (speed != null) append(" · ").append(DependencyDownloadEngine.formatSpeed(speed))
    }
    return RuntimeProgress(
        label = if (paused) "${Strings.depDlPaused} · $name" else name,
        details = details,
        fraction = if (total > 0) (bytes.toDouble() / total).coerceIn(0.0, 1.0).toFloat() else null,
        paused = paused,
        transferStart = started
    )
}

internal fun State.runtimeProgress(): RuntimeProgress? = when (this) {
    is State.Downloading -> transferProgress(
        displayName, bytesDownloaded, totalBytes, startTimeMillis, speedBytesPerSec.takeUnless { isPaused }
    )
    is State.Paused -> transferProgress(displayName, bytesDownloaded, totalBytes, startTimeMillis, null)
    is State.Verifying -> RuntimeProgress(Strings.verifyingFile.replace("%s", displayName))
    is State.Extracting -> RuntimeProgress("${Strings.depDownloadExtracting} · $displayName")
    State.Idle, State.Complete, is State.Error -> null
}

@Composable
internal fun BuildProgress(percent: Int?, stageLabel: String? = null, transfer: RuntimeProgress? = null) {
    if (percent == null && transfer != null) {
        RuntimeTaskProgress(transfer)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        val motion = MaterialTheme.motionScheme
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(WtaSpacing.Small)
        ) {
            AnimatedContent(
                targetState = stageLabel ?: buildPhase(percent),
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                transitionSpec = {
                    (fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())).using(null)
                },
                label = "buildPhase"
            ) { phase ->
                Text(phase, style = MaterialTheme.typography.titleSmall)
            }
            if (percent != null) {
                Text("$percent%", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
            }
        }
        TaskProgressBar(percent?.div(100f))
    }
}

@Composable
internal fun RuntimeTaskProgress(progress: RuntimeProgress) {
    Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
        Text(
            progress.label,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleSmall
        )
        key(progress.transferStart) {
            TaskProgressBar(progress.fraction, progress.paused)
        }
        progress.details?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TaskProgressBar(fraction: Float?, paused: Boolean = false) {
    val moving = !paused && progressMotionEnabled()
    val track = Modifier.fillMaxWidth()
    Box(
        modifier = track.height(WavyProgressIndicatorDefaults.LinearContainerHeight),
        contentAlignment = Alignment.Center
    ) {
        when {
            moving && fraction == null -> LinearWavyProgressIndicator(modifier = track)
            fraction == null -> Spacer(
                track.height(4.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                    .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
            )
            !moving || fraction == 1f -> LinearProgressIndicator(progress = { fraction }, modifier = track)
            else -> {
                val animated = animateFloatAsState(
                    fraction, MaterialTheme.motionScheme.fastEffectsSpec(), label = "taskProgress"
                )
                LinearWavyProgressIndicator(
                    progress = { animated.value },
                    modifier = track.clearAndSetSemantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    }
                )
            }
        }
    }
}
