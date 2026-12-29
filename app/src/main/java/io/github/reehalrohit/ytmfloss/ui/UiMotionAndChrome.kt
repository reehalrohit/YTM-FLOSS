package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val YtmHairline: Color
    get() = if (YtmIsLight) Color(0xFF0A0A0E).copy(alpha = 0.09f) else Color.White.copy(alpha = 0.08f)
internal val YtmHairlineStrong: Color
    get() = if (YtmIsLight) Color(0xFF0A0A0E).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.14f)
internal val YtmChipBg: Color
    get() = if (YtmIsLight) Color(0xFF0A0A0E).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.07f)
internal val YtmCardStroke: Color
    get() = if (YtmIsLight) Color(0xFF0A0A0E).copy(alpha = 0.07f) else Color.White.copy(alpha = 0.06f)

/**
 * Compact 3-bar animated equalizer indicator shown over the currently playing track artwork.
 */
@Composable
fun PlayingEqualizerBars(
    isPlaying: Boolean,
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    height: Dp = 16.dp
) {
    if (isPlaying) {
        AnimatedEqBars(color = color, modifier = modifier, height = height)
    } else {
        EqBarsRow(
            fractions = listOf(0.45f, 0.72f, 0.36f),
            color = color,
            modifier = modifier,
            height = height
        )
    }
}

@Composable
private fun AnimatedEqBars(
    color: Color,
    modifier: Modifier,
    height: Dp
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val b1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 390, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b3"
    )
    EqBarsRow(fractions = listOf(b1, b2, b3), color = color, modifier = modifier, height = height)
}

@Composable
private fun EqBarsRow(
    fractions: List<Float>,
    color: Color,
    modifier: Modifier,
    height: Dp
) {
    Row(
        modifier = modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        fractions.forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(frac.coerceIn(0.2f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

/**
 * Subtle circular translucent icon button backdrop used in top bars for crisp obsidian-glass contrast.
 */
@Composable
fun GlassCircleBadge(
    accentTint: Color = Color.Transparent,
    size: Dp = 38.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(
                if (accentTint.alpha > 0f) accentTint.copy(alpha = 0.16f)
                else if (YtmIsLight) Color(0xFF0A0A0E).copy(alpha = 0.06f)
                else Color.White.copy(alpha = 0.06f)
            )
            .border(
                width = 1.dp,
                color = if (accentTint.alpha > 0f) accentTint.copy(alpha = 0.38f) else YtmHairline,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

fun rankBadgeBrush(rank: Int, accentColor: Color): Brush = when (rank) {
    1 -> Brush.horizontalGradient(listOf(Color(0xFFFFC837), Color(0xFFFF8008)))
    2 -> Brush.horizontalGradient(listOf(Color(0xFFE0E5EC), Color(0xFFA0AEC0)))
    3 -> Brush.horizontalGradient(listOf(Color(0xFFDF9A57), Color(0xFF9E5A2B)))
    else -> Brush.horizontalGradient(
        listOf(
            Color.Black.copy(alpha = 0.78f),
            accentColor.copy(alpha = 0.32f)
        )
    )
}
