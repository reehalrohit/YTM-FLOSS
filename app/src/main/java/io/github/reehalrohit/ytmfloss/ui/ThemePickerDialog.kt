package io.github.reehalrohit.ytmfloss.ui

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.reehalrohit.ytmfloss.data.AppThemePreset
import io.github.reehalrohit.ytmfloss.data.ThemeCategory

/**
 * Visual theme studio dialog with category filters (incl. Light), live mini-UI swatch cards,
 * independent pure-black AMOLED overlay toggle, custom accent color picker, and shareable
 * theme code export/import. Selections apply live without closing the dialog.
 */
@Composable
fun ThemePickerDialog(
    currentPreset: AppThemePreset,
    amoledOverlay: Boolean,
    customAccentHex: Long,
    onSelectPreset: (AppThemePreset) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onSelectCustomAccent: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var selectedCategory by remember { mutableStateOf(ThemeCategory.ALL) }
    var hexInput by remember(customAccentHex) {
        mutableStateOf(
            if ((customAccentHex and 0x00FFFFFFL) != 0L) {
                ThemePaletteEngine.formatHexColor(customAccentHex)
            } else ""
        )
    }
    var hexError by remember { mutableStateOf(false) }
    var codeInput by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf(false) }

    val filteredPresets = remember(selectedCategory) {
        if (selectedCategory == ThemeCategory.ALL) AppThemePreset.entries
        else AppThemePreset.entries.filter { it.category == selectedCategory }
    }

    val containerBg by animateColorAsState(targetValue = YtmSurfaceElevated, label = "pickerBg")
    val accent by animateColorAsState(targetValue = YtmAccent, label = "pickerAccent")
    val onAccent by animateColorAsState(targetValue = YtmOnAccent, label = "pickerOnAccent")
    val onSurface by animateColorAsState(targetValue = YtmOnSurface, label = "pickerOnSurface")
    val outlineColor = onSurface.copy(alpha = if (YtmIsLight) 0.16f else 0.12f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = containerBg,
            border = BorderStroke(0.75.dp, outlineColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Theme",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = onSurface
                        )
                        Text(
                            text = "Tap any theme to preview live",
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmSubtext
                        )
                    }
                    TextButton(
                        onClick = {
                            onSelectPreset(AppThemePreset.OBSIDIAN)
                            onToggleAmoled(false)
                            onSelectCustomAccent(0L)
                            hexError = false
                            codeError = false
                        }
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = YtmSubtext,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", color = YtmSubtext, fontSize = 12.sp)
                    }
                }

                // Category filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeCategory.entries.forEach { category ->
                        val active = category == selectedCategory
                        val chipCount = if (category == ThemeCategory.ALL) AppThemePreset.entries.size
                        else AppThemePreset.entries.count { it.category == category }
                        Surface(
                            color = if (active) accent else YtmSurface,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(0.75.dp, if (active) accent else outlineColor),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedCategory = category }
                        ) {
                            Text(
                                text = "${category.label} ($chipCount)",
                                color = if (active) onAccent else onSurface.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // 2-column visual swatch grid
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 280.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredPresets, key = { it.name }) { preset ->
                        val resolved = ThemePaletteEngine.resolve(
                            preset = preset,
                            amoledOverlay = amoledOverlay,
                            customAccentHex = if (preset == currentPreset) customAccentHex else 0L
                        )
                        ThemeSwatchCard(
                            preset = preset,
                            palette = resolved,
                            selected = preset == currentPreset,
                            onClick = { onSelectPreset(preset) }
                        )
                    }
                }

                HorizontalDivider(color = outlineColor)

                // Independent AMOLED True Black overlay toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(YtmSurface)
                        .clickable { onToggleAmoled(!amoledOverlay) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DarkMode,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AMOLED True Black Overlay",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurface
                        )
                        Text(
                            text = "Pure #000000 background while keeping your accent",
                            style = MaterialTheme.typography.labelSmall,
                            color = YtmSubtext,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = amoledOverlay,
                        onCheckedChange = onToggleAmoled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = onAccent,
                            checkedTrackColor = accent
                        )
                    )
                }

                // Custom Accent Color row
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Custom Accent",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurface
                        )
                        if ((customAccentHex and 0x00FFFFFFL) != 0L) {
                            Text(
                                text = "Use preset default",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        onSelectCustomAccent(0L)
                                        hexError = false
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ThemePaletteEngine.CURATED_ACCENTS.forEach { dotHex ->
                            val isSelected = (customAccentHex and 0x00FFFFFFL) == (dotHex and 0x00FFFFFFL)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(dotHex))
                                    .then(
                                        if (isSelected) Modifier.border(2.dp, onSurface, CircleShape)
                                        else Modifier.border(0.75.dp, outlineColor, CircleShape)
                                    )
                                    .clickable {
                                        onSelectCustomAccent(dotHex)
                                        hexError = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color(ThemePaletteEngine.onColorHex(dotHex)),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = {
                                hexInput = it.take(9)
                                hexError = false
                            },
                            placeholder = { Text("#38BDF8", color = YtmSubtext, fontSize = 13.sp) },
                            isError = hexError,
                            singleLine = true,
                            label = { Text("Hex color", fontSize = 11.sp) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                unfocusedBorderColor = outlineColor,
                                focusedTextColor = onSurface,
                                unfocusedTextColor = onSurface,
                                focusedLabelColor = accent,
                                unfocusedLabelColor = YtmSubtext
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val parsed = ThemePaletteEngine.parseHexColor(hexInput)
                                if (parsed != null) {
                                    onSelectCustomAccent(parsed)
                                    hexError = false
                                } else {
                                    hexError = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = onAccent
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Apply", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (hexError) {
                        Text(
                            text = "Enter a valid 6-digit hex color like #38BDF8",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(color = outlineColor)

                // Share / Import Theme Code
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Share Theme Code",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurface
                        )
                        TextButton(
                            onClick = {
                                val code = ThemePaletteEngine.encodeThemeCode(
                                    preset = currentPreset,
                                    amoledOverlay = amoledOverlay,
                                    customAccentHex = customAccentHex
                                )
                                clipboard.setText(AnnotatedString(code))
                                Toast.makeText(context, "Copied $code", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, tint = accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = {
                                codeInput = it
                                codeError = false
                            },
                            placeholder = { Text("YTMTHEME:MIDNIGHT_OCEAN:1:#38BDF8", color = YtmSubtext, fontSize = 11.sp) },
                            isError = codeError,
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = accent,
                                unfocusedBorderColor = outlineColor,
                                focusedTextColor = onSurface,
                                unfocusedTextColor = onSurface
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val decoded = ThemePaletteEngine.decodeThemeCode(codeInput)
                                if (decoded != null) {
                                    onSelectPreset(decoded.preset)
                                    onToggleAmoled(decoded.amoledOverlay)
                                    onSelectCustomAccent(decoded.customAccentHex)
                                    codeInput = ""
                                    codeError = false
                                    Toast.makeText(context, "Applied ${decoded.preset.label}", Toast.LENGTH_SHORT).show()
                                } else {
                                    codeError = true
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Text("Import", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (codeError) {
                        Text(
                            text = "Invalid theme code (expected YTMTHEME:PRESET:0/1:#HEX)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Done button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = onAccent
                    )
                ) {
                    Text("Done", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    preset: AppThemePreset,
    palette: ResolvedThemePalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = Color(palette.bgHex)
    val surface = Color(palette.surfaceHex)
    val accent = Color(palette.accentHex)
    val onAccent = Color(palette.onAccentHex)
    val onBg = Color(palette.onBgHex)
    val secondary = Color(palette.secondaryHex)
    val subtext = Color(palette.subtextHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(
                width = if (selected) 2.dp else 0.75.dp,
                color = if (selected) accent else onBg.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mini player UI mockup preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(surface)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(accent.copy(alpha = 0.35f))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(onBg.copy(alpha = 0.85f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(secondary.copy(alpha = 0.85f))
                )
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = onAccent,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        // Mock progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(onBg.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(accent)
            )
        }

        // Title + subtitle + checkmark
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.label,
                    color = onBg,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.category.label,
                    color = subtext,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}
