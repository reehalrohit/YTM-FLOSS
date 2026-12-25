package io.github.reehalrohit.ytmfloss.desktop

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val DesktopHairline = Color.White.copy(alpha = 0.08f)
internal val DesktopHairlineStrong = Color.White.copy(alpha = 0.14f)

/**
 * Compact 3-bar equalizer indicator for the active track row.
 * Automatically stays static when paused or when Battery Saver (`ecoMode`) is active.
 */
@Composable
internal fun DesktopPlayingBars(
    isPlaying: Boolean,
    color: Color,
    ecoMode: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 15.dp
) {
    val animate = isPlaying && !ecoMode
    val fractions = if (animate) {
        val transition = rememberInfiniteTransition(label = "desktopEqBars")
        val b1 by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(480, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b1"
        )
        val b2 by transition.animateFloat(
            initialValue = 0.90f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(380, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b2"
        )
        val b3 by transition.animateFloat(
            initialValue = 0.38f,
            targetValue = 0.86f,
            animationSpec = infiniteRepeatable(
                animation = tween(550, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b3"
        )
        listOf(b1, b2, b3)
    } else {
        listOf(0.42f, 0.78f, 0.36f)
    }

    Row(
        modifier = modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        fractions.forEach { f ->
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight(f.coerceIn(0.2f, 1f))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

/**
 * Sleek segmented pill tab bar used in the Right Panel (Queue / Lyrics / Details) and Search.
 */
@Composable
internal fun DesktopSegmentedTabs(
    labels: List<String>,
    selectedIndex: Int,
    accentColor: Color,
    containerColor: Color,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .border(1.dp, DesktopHairline, RoundedCornerShape(12.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) accentColor.copy(alpha = 0.24f) else Color.Transparent)
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) accentColor.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(9.dp)
                    )
                    .clickable { onSelect(idx) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    color = if (selected) Color.White else Color(0xFF9E9EB0),
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun DesktopKeycap(keys: String, accentColor: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        keys.split("+").map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, part ->
            if (idx > 0) {
                Text("+", color = Color(0xFF7A7A8C), fontSize = 11.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, DesktopHairlineStrong, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    part,
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

internal fun desktopRankBrush(rank: Int, accentColor: Color): Brush = when (rank) {
    1 -> Brush.horizontalGradient(listOf(Color(0xFFFFC837), Color(0xFFFF8008)))
    2 -> Brush.horizontalGradient(listOf(Color(0xFFE0E5EC), Color(0xFFA0AEC0)))
    3 -> Brush.horizontalGradient(listOf(Color(0xFFDF9A57), Color(0xFF9E5A2B)))
    else -> Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.78f), accentColor.copy(alpha = 0.35f)))
}
