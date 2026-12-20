package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.DiabetesClinicalEngine
import com.example.model.GlucoseReading
import com.example.model.GlucoseTestType
import com.example.ui.theme.ClinicalNumberSmallStyle
import com.example.ui.theme.ClinicalNumberStyle
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private enum class CurveFilter(val label: String, val testType: GlucoseTestType?) {
    GDS("GDS", GlucoseTestType.GDS),
    ALL("Semua", null),
    GDP("GDP", GlucoseTestType.GDP),
    GD2JPP("GD2JPP", GlucoseTestType.GD2JPP)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GlucoseCurveChartCard(
    readingsState: UiState<List<GlucoseReading>>,
    onAddReadingClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allReadings = (readingsState as? UiState.Success)?.data.orEmpty()
    val hasGdsReadings = remember(allReadings) {
        allReadings.any { it.parsedTestType() == GlucoseTestType.GDS }
    }

    var selectedFilter by remember { mutableStateOf(CurveFilter.GDS) }
    var userManuallyPickedFilter by remember { mutableStateOf(false) }

    // Default to GDS if GDS readings exist; fall back to Semua if patient only has GDP/GD2JPP so curve is immediately visible
    LaunchedEffect(hasGdsReadings, allReadings.size) {
        if (!userManuallyPickedFilter && allReadings.isNotEmpty()) {
            selectedFilter = if (hasGdsReadings) CurveFilter.GDS else CurveFilter.ALL
        }
    }

    val chartPoints = remember(allReadings, selectedFilter) {
        val filtered = if (selectedFilter.testType == null) {
            allReadings
        } else {
            allReadings.filter { it.parsedTestType() == selectedFilter.testType }
        }
        filtered
            .sortedBy { it.measuredAtMillis }
            .takeLast(14)
    }

    var selectedPointIndex by remember(chartPoints) {
        mutableIntStateOf((chartPoints.size - 1).coerceAtLeast(0))
    }

    val selectedReading = chartPoints.getOrNull(selectedPointIndex)

    val targetUpper = when (selectedFilter) {
        CurveFilter.GDP -> 130.0
        CurveFilter.GD2JPP -> 180.0
        CurveFilter.GDS, CurveFilter.ALL -> 200.0
    }
    val targetLower = 70.0

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_gds_curve_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShowChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Grafik Kurva GDS & Gula Darah",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tren kadar gula darah (mg/dL) sesuai ambang batas WHO",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CurveFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = {
                            userManuallyPickedFilter = true
                            selectedFilter = filter
                        },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("curve_filter_${filter.name.lowercase()}")
                    )
                }
            }

            when (readingsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }

                is UiState.Error -> {
                    Text(
                        text = readingsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                is UiState.Success -> {
                    if (chartPoints.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (selectedFilter == CurveFilter.ALL) {
                                        "Belum ada data pemeriksaan gula darah untuk ditampilkan pada grafik."
                                    } else {
                                        "Belum ada riwayat pemeriksaan ${selectedFilter.label}. Pilih filter Semua atau catat pemeriksaan baru."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onAddReadingClick,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("curve_empty_add_reading_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Input Cek Gula Sekarang")
                                }
                            }
                        }
                    } else {
                        // Selected Point Clinical Callout
                        if (selectedReading != null) {
                            val risk = selectedReading.parsedRiskCategory()
                            val riskColors = riskColorsFor(risk)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = riskColors.container.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.Bottom,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "${selectedReading.glucoseMgDl.roundToInt()}",
                                                style = ClinicalNumberStyle.copy(fontSize = 24.sp),
                                                color = riskColors.accent
                                            )
                                            Text(
                                                text = "mg/dL (${selectedReading.parsedTestType().shortTitle})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = riskColors.content,
                                                modifier = Modifier.padding(bottom = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = DiabetesClinicalEngine.formatDateTimeIndonesian(selectedReading.measuredAtMillis),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = riskColors.content.copy(alpha = 0.85f)
                                        )
                                    }
                                    RiskBadge(riskCategory = risk)
                                }
                            }
                        }

                        // Responsive Smooth Curve Canvas
                        GlucoseSmoothLineCanvas(
                            readings = chartPoints,
                            selectedIndex = selectedPointIndex,
                            targetLower = targetLower,
                            targetUpper = targetUpper,
                            onSelectPoint = { idx -> selectedPointIndex = idx }
                        )

                        // Legend + Quick Add Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Zona hijau WHO: ${targetLower.roundToInt()}–${targetUpper.roundToInt()} mg/dL • Ketuk titik untuk detail",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlucoseSmoothLineCanvas(
    readings: List<GlucoseReading>,
    selectedIndex: Int,
    targetLower: Double,
    targetUpper: Double,
    onSelectPoint: (Int) -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val safeBandColor = Color(0xFF10B981)
    val highLineColor = Color(0xFFEF4444)
    val pointColors = readings.map { riskColorsFor(it.parsedRiskCategory()).accent }

    val rawMin = minOf(readings.minOf { it.glucoseMgDl }, targetLower)
    val rawMax = maxOf(readings.maxOf { it.glucoseMgDl }, targetUpper)
    val minY = (floor((rawMin - 20.0) / 20.0) * 20.0).coerceAtLeast(40.0)
    val maxY = (ceil((rawMax + 25.0) / 20.0) * 20.0).coerceAtLeast(minY + 80.0)
    val yRange = (maxY - minY).coerceAtLeast(1.0)

    val shortDateFmt = remember { SimpleDateFormat("dd/MM", Locale("id", "ID")) }
    val firstDateLabel = remember(readings) {
        readings.firstOrNull()?.let { shortDateFmt.format(Date(it.measuredAtMillis)) }.orEmpty()
    }
    val midDateLabel = remember(readings) {
        if (readings.size >= 3) {
            shortDateFmt.format(Date(readings[readings.size / 2].measuredAtMillis))
        } else {
            ""
        }
    }
    val lastDateLabel = remember(readings) {
        if (readings.size >= 2) {
            shortDateFmt.format(Date(readings.last().measuredAtMillis))
        } else {
            ""
        }
    }

    val midYLabel = ((minY + maxY) / 2.0).roundToInt()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(186.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Y-axis clinical labels
            Column(
                modifier = Modifier
                    .width(40.dp)
                    .height(176.dp)
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${maxY.roundToInt()}",
                    style = ClinicalNumberSmallStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$midYLabel",
                    style = ClinicalNumberSmallStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${minY.roundToInt()}",
                    style = ClinicalNumberSmallStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(186.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(readings) {
                            detectTapGestures { tapOffset ->
                                if (readings.isEmpty()) return@detectTapGestures
                                val padH = 18.dp.toPx()
                                val usableW = (size.width - padH * 2f).coerceAtLeast(1f)
                                val nearest = readings.indices.minByOrNull { idx ->
                                    val x = if (readings.size == 1) {
                                        size.width / 2f
                                    } else {
                                        padH + (idx.toFloat() / (readings.size - 1)) * usableW
                                    }
                                    abs(tapOffset.x - x)
                                } ?: 0
                                onSelectPoint(nearest)
                            }
                        }
                ) {
                    val padH = 18.dp.toPx()
                    val padV = 14.dp.toPx()
                    val chartW = (size.width - padH * 2f).coerceAtLeast(1f)
                    val chartH = (size.height - padV * 2f).coerceAtLeast(1f)

                    fun yForValue(v: Double): Float {
                        val norm = ((v - minY) / yRange).toFloat().coerceIn(0f, 1f)
                        return padV + chartH * (1f - norm)
                    }

                    // WHO Controlled Target Zone shaded band
                    val yTargetTop = yForValue(targetUpper)
                    val yTargetBottom = yForValue(targetLower)
                    drawRect(
                        color = safeBandColor.copy(alpha = 0.11f),
                        topLeft = Offset(padH, yTargetTop),
                        size = Size(chartW, (yTargetBottom - yTargetTop).coerceAtLeast(2f))
                    )

                    // Horizontal grid lines
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    drawLine(
                        color = highLineColor.copy(alpha = 0.45f),
                        start = Offset(padH, yTargetTop),
                        end = Offset(padH + chartW, yTargetTop),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = safeBandColor.copy(alpha = 0.45f),
                        start = Offset(padH, yTargetBottom),
                        end = Offset(padH + chartW, yTargetBottom),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = gridColor.copy(alpha = 0.55f),
                        start = Offset(padH, padV + chartH),
                        end = Offset(padH + chartW, padV + chartH),
                        strokeWidth = 1.dp.toPx()
                    )

                    // Compute screen points
                    val points = readings.mapIndexed { idx, reading ->
                        val x = if (readings.size == 1) {
                            padH + chartW / 2f
                        } else {
                            padH + (idx.toFloat() / (readings.size - 1)) * chartW
                        }
                        Offset(x, yForValue(reading.glucoseMgDl))
                    }

                    // Smooth cubic Bezier curve + vertical gradient fill
                    if (points.size >= 2) {
                        val curvePath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 0 until points.lastIndex) {
                                val p0 = points[i]
                                val p1 = points[i + 1]
                                val ctrlX = (p0.x + p1.x) / 2f
                                cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(curvePath)
                            lineTo(points.last().x, padV + chartH)
                            lineTo(points.first().x, padV + chartH)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.28f),
                                    primaryColor.copy(alpha = 0.02f)
                                ),
                                startY = padV,
                                endY = padV + chartH
                            )
                        )

                        drawPath(
                            path = curvePath,
                            color = primaryColor,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    // Selected point vertical guide line + data point dots
                    points.forEachIndexed { idx, pt ->
                        val dotColor = pointColors[idx]
                        val isSelected = idx == selectedIndex
                        if (isSelected) {
                            drawLine(
                                color = dotColor.copy(alpha = 0.35f),
                                start = Offset(pt.x, padV),
                                end = Offset(pt.x, padV + chartH),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = dashEffect
                            )
                            drawCircle(
                                color = dotColor.copy(alpha = 0.24f),
                                radius = 11.dp.toPx(),
                                center = pt
                            )
                        }
                        drawCircle(
                            color = surfaceColor,
                            radius = (if (isSelected) 6.5.dp else 5.dp).toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = dotColor,
                            radius = (if (isSelected) 5.dp else 3.5.dp).toPx(),
                            center = pt
                        )
                    }
                }
            }
        }

        // Bottom X-axis date labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp, end = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = firstDateLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (midDateLabel.isNotBlank()) {
                Text(
                    text = midDateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (lastDateLabel.isNotBlank()) {
                Text(
                    text = lastDateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
