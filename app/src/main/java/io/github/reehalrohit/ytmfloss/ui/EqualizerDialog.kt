package io.github.reehalrohit.ytmfloss.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.reehalrohit.ytmfloss.data.AudioFxMath
import io.github.reehalrohit.ytmfloss.data.AudioFxSettings
import io.github.reehalrohit.ytmfloss.data.EqPreset

@Composable
fun EqualizerDialog(
    settings: AudioFxSettings,
    accentColor: Color = YtmAccent,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onChangeBand: (Int, Int) -> Unit,
    onChangeBass: (Int) -> Unit,
    onChangeLoudness: (Int) -> Unit,
    onReset: () -> Unit,
    onOpenSystemEq: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = YtmSurfaceElevated,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("10-Band Equalizer", fontWeight = FontWeight.Bold)
                    Text(
                        text = if (settings.enabled) settings.preset.label else "Bypassed",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.enabled) accentColor else YtmSubtext
                    )
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accentColor)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EqPreset.entries.filter { it != EqPreset.CUSTOM }.forEach { preset ->
                        FilterChip(
                            selected = settings.preset == preset,
                            onClick = { onSelectPreset(preset) },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                AudioFxMath.BAND_LABELS.forEachIndexed { idx, label ->
                    val level = settings.bandsMb.getOrElse(idx) { 0 }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.width(42.dp)
                        )
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { onChangeBand(idx, (it / 50f).toInt() * 50) },
                            valueRange = AudioFxMath.MIN_BAND_MB.toFloat()..AudioFxMath.MAX_BAND_MB.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
                            modifier = Modifier.weight(1f).height(26.dp)
                        )
                        Text(
                            text = AudioFxMath.formatDb(level),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (settings.enabled && level != 0) accentColor else YtmSubtext,
                            modifier = Modifier.width(56.dp)
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Bass Boost", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Text(
                            text = "${settings.bassBoostStrength / 10}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (settings.enabled && settings.bassBoostStrength > 0) accentColor else YtmSubtext
                        )
                    }
                    Slider(
                        value = settings.bassBoostStrength.toFloat(),
                        onValueChange = { onChangeBass(it.toInt()) },
                        valueRange = 0f..AudioFxMath.MAX_BASS_STRENGTH.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Volume Normalization", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Text(
                            text = AudioFxMath.formatDb(settings.loudnessGainMb),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = if (settings.enabled && settings.loudnessGainMb > 0) accentColor else YtmSubtext
                        )
                    }
                    Slider(
                        value = settings.loudnessGainMb.toFloat(),
                        onValueChange = { onChangeLoudness((it / 50f).toInt() * 50) },
                        valueRange = 0f..AudioFxMath.MAX_LOUDNESS_MB.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                    )
                }

                TextButton(
                    onClick = onOpenSystemEq,
                    modifier = Modifier.align(Alignment.Start),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                ) {
                    Text("Open System Equalizer", color = YtmSubtext, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onReset) {
                Text("Reset", color = YtmSubtext)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = accentColor)
            }
        }
    )
}
