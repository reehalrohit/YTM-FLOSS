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
                Text("Equalizer & Audio FX", fontWeight = FontWeight.Bold)
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = YtmAccent)
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                selectedContainerColor = YtmAccent,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                AudioFxMath.BAND_LABELS.forEachIndexed { idx, label ->
                    val level = settings.bandsMb.getOrElse(idx) { 0 }
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            Text(
                                text = AudioFxMath.formatDb(level),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (settings.enabled && level != 0) YtmAccent else YtmSubtext
                            )
                        }
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { onChangeBand(idx, (it / 50f).toInt() * 50) },
                            valueRange = AudioFxMath.MIN_BAND_MB.toFloat()..AudioFxMath.MAX_BAND_MB.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = YtmAccent, activeTrackColor = YtmAccent)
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
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.enabled && settings.bassBoostStrength > 0) YtmAccent else YtmSubtext
                        )
                    }
                    Slider(
                        value = settings.bassBoostStrength.toFloat(),
                        onValueChange = { onChangeBass(it.toInt()) },
                        valueRange = 0f..AudioFxMath.MAX_BASS_STRENGTH.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = YtmAccent, activeTrackColor = YtmAccent)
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
                            style = MaterialTheme.typography.labelSmall,
                            color = if (settings.enabled && settings.loudnessGainMb > 0) YtmAccent else YtmSubtext
                        )
                    }
                    Slider(
                        value = settings.loudnessGainMb.toFloat(),
                        onValueChange = { onChangeLoudness((it / 50f).toInt() * 50) },
                        valueRange = 0f..AudioFxMath.MAX_LOUDNESS_MB.toFloat(),
                        colors = SliderDefaults.colors(thumbColor = YtmAccent, activeTrackColor = YtmAccent)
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
                Text("Done", color = YtmAccent)
            }
        }
    )
}
