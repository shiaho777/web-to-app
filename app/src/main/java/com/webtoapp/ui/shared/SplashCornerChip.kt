package com.webtoapp.ui.shared

import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings

fun splashCornerChipVisible(
    showCountdown: Boolean,
    displayTimeSeconds: Int,
    skipAvailable: Boolean,
): Boolean = (showCountdown && displayTimeSeconds > 0) || skipAvailable

@Composable
internal fun SplashCornerChip(
    showCountdown: Boolean,
    seconds: Int,
    onSkip: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (!splashCornerChipVisible(showCountdown, seconds, onSkip != null)) return
    val tones = MaterialTheme.colorScheme
    val label: @Composable () -> Unit = {
        Row(
            Modifier.heightIn(min = if (onSkip == null) 36.dp else 44.dp).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCountdown && seconds > 0) {
                val motion = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = seconds,
                    transitionSpec = { fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                    label = "skipCountdown"
                ) { remaining ->
                    Text(Strings.autoRefreshIntervalValue(remaining),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                }
            }
            if (onSkip != null) Text(Strings.skip, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
    if (onSkip == null) {
        Surface(modifier, CircleShape, tones.primaryContainer, tones.onPrimaryContainer, content = label)
    } else {
        Surface(onClick = onSkip, modifier = modifier, shape = CircleShape,
            color = tones.primary, contentColor = tones.onPrimary, content = label)
    }
}
