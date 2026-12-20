package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import com.example.ui.theme.BackgroundPreset
import com.example.ui.theme.BackgroundThemePreference

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackgroundColorPickerDialog(
    currentPreference: BackgroundThemePreference,
    onSelectPreference: (BackgroundThemePreference) -> Unit,
    onDismiss: () -> Unit
) {
    val initialHsv = remember(currentPreference.customColorArgb) {
        val hsv = FloatArray(3)
        val sourceArgb = currentPreference.customColorArgb
            ?: currentPreference.preset.backgroundColor.toArgb()
        AndroidColor.colorToHSV(sourceArgb, hsv)
        hsv
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 0.45f)) }
    var brightness by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0.08f, 1f)) }

    val customColorArgb = remember(hue, saturation, brightness) {
        AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 700.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Pilih Warna Background",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Aktif: ${currentPreference.displayName()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_background_picker_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Tutup pemilih warna")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Live Preview Banner
                    val activeBg = currentPreference.resolvedBackgroundColor()
                    val activeSurface = currentPreference.resolvedSurfaceColor()
                    val activeOnText = if (currentPreference.resolvedIsDark()) {
                        Color(0xFFE6F1F1)
                    } else {
                        Color(0xFF102022)
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = activeBg,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Pratinjau Warna Layar",
                                style = MaterialTheme.typography.labelMedium,
                                color = activeOnText,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = activeSurface
                            ) {
                                Text(
                                    text = "Teks dan kartu klinis otomatis menyesuaikan kontras agar tetap nyaman dibaca.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = activeOnText,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                )
                            }
                        }
                    }

                    // Preset Color Swatches
                    Text(
                        text = "Warna Pilihan (Nyaman di Mata)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BackgroundPreset.entries.forEach { preset ->
                            val isSelected = !currentPreference.isCustom && currentPreference.preset == preset
                            PresetColorSwatch(
                                preset = preset,
                                isSelected = isSelected,
                                onClick = {
                                    onSelectPreference(
                                        BackgroundThemePreference(
                                            preset = preset,
                                            customColorArgb = null
                                        )
                                    )
                                }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Custom Color Sliders
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Racik Warna Sendiri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(customColorArgb))
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Nuansa Warna (${hue.toInt()}°)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = hue,
                            onValueChange = {
                                hue = it
                                val argb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
                                onSelectPreference(
                                    currentPreference.copy(customColorArgb = argb)
                                )
                            },
                            valueRange = 0f..360f,
                            modifier = Modifier.testTag("custom_bg_hue_slider")
                        )

                        Text(
                            text = "Kelembutan / Saturasi (${(saturation * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = saturation,
                            onValueChange = {
                                saturation = it
                                val argb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
                                onSelectPreference(
                                    currentPreference.copy(customColorArgb = argb)
                                )
                            },
                            valueRange = 0f..0.45f,
                            modifier = Modifier.testTag("custom_bg_sat_slider")
                        )

                        Text(
                            text = "Kecerahan Layar (${(brightness * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = brightness,
                            onValueChange = {
                                brightness = it
                                val argb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
                                onSelectPreference(
                                    currentPreference.copy(customColorArgb = argb)
                                )
                            },
                            valueRange = 0.08f..1f,
                            modifier = Modifier.testTag("custom_bg_brightness_slider")
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            onSelectPreference(
                                BackgroundThemePreference(
                                    preset = BackgroundPreset.PORCELAIN,
                                    customColorArgb = null
                                )
                            )
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reset_background_button")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Default")
                    }
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("apply_background_button")
                    ) {
                        Text("Selesai")
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetColorSwatch(
    preset: BackgroundPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isDarkSwatch = ColorUtils.calculateLuminance(preset.backgroundColor.toArgb()) < 0.35
    val checkTint = if (isDarkSwatch) Color.White else MaterialTheme.colorScheme.primary

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("bg_preset_${preset.id}")
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(preset.backgroundColor)
                .border(
                    width = if (isSelected) 3.dp else 1.5.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Terpilih",
                    tint = checkTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}
