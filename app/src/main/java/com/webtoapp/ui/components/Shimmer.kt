package com.webtoapp.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

@Composable
fun ShimmerBrush(target: @Composable (brush: Brush) -> Unit) {
    val colors = androidx.compose.material3.MaterialTheme.colorScheme
    val opacity = if (com.webtoapp.ui.design.progressMotionEnabled()) {
        val pulse = rememberInfiniteTransition(label = "loading")
        pulse.animateFloat(
            initialValue = .07f,
            targetValue = .14f,
            animationSpec = infiniteRepeatable(
                animation = com.webtoapp.ui.design.WtaMotion.standardTween(850),
                repeatMode = RepeatMode.Reverse
            ),
            label = "loadingOpacity"
        ).value
    } else .10f
    target(androidx.compose.ui.graphics.SolidColor(colors.onSurface.copy(alpha = opacity)))
}

@Composable
fun PostCardSkeleton(modifier: Modifier = Modifier) {
    ShimmerBrush { brush ->
        Row(
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top
        ) {

            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(brush)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {

                Box(
                    modifier = Modifier.width(100.dp).height(14.dp)
                        .clip(RoundedCornerShape(4.dp)).background(brush)
                )
                Spacer(Modifier.height(6.dp))

                Box(
                    modifier = Modifier.width(160.dp).height(10.dp)
                        .clip(RoundedCornerShape(4.dp)).background(brush)
                )
                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier.fillMaxWidth().height(12.dp)
                        .clip(RoundedCornerShape(4.dp)).background(brush)
                )
                Spacer(Modifier.height(6.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(0.7f).height(12.dp)
                        .clip(RoundedCornerShape(4.dp)).background(brush)
                )
                Spacer(Modifier.height(10.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Box(Modifier.width(32.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                    Box(Modifier.width(32.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                    Box(Modifier.width(32.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(brush))
                }
            }
        }
    }
}

@Composable
fun PostCardSkeletonList(count: Int = 4, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { PostCardSkeleton() }
    }
}
