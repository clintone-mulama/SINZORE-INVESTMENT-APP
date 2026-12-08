package com.example.common.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FintechBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.InstitutionalRadius
import com.example.ui.theme.SurfaceContainer
import com.example.ui.theme.SurfaceContainerHighest
import com.example.ui.theme.SurfaceContainerLow

@Composable
fun PulseLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = FintechBlue,
    testTag: String = "pulse_loading_indicator"
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(56.dp)
            .testTag(testTag)
    ) {
        CircularProgressIndicator(
            color = color,
            trackColor = SurfaceContainerHighest,
            strokeWidth = 3.dp,
            modifier = Modifier.size(40.dp)
        )
    }
}

@Composable
fun LinearLoadingBar(
    modifier: Modifier = Modifier,
    testTag: String = "linear_loading_bar"
) {
    LinearProgressIndicator(
        color = FintechBlue,
        trackColor = SurfaceContainerHighest,
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .testTag(testTag)
    )
}

@Composable
fun ShimmerCardItem(
    modifier: Modifier = Modifier,
    testTag: String = "shimmer_card"
) {
    val transition = rememberInfiniteTransition(label = "shimmer_transition")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmer_alpha"
    )

    val skeletonColor = SurfaceContainerHighest

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(InstitutionalRadius.card))
            .background(SurfaceContainer)
            .border(1.dp, GlassBorder, RoundedCornerShape(InstitutionalRadius.card))
            .padding(16.dp)
            .testTag(testTag)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .alpha(pulseAlpha)
                    .background(skeletonColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Box(
                    modifier = Modifier
                        .size(width = 132.dp, height = 14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .alpha(pulseAlpha)
                        .background(skeletonColor)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(width = 88.dp, height = 12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .alpha(pulseAlpha)
                        .background(SurfaceContainerLow)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .alpha(pulseAlpha)
                .background(skeletonColor)
        )
    }
}
