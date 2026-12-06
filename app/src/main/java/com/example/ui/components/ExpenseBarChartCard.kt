package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.ExpenseBarPoint
import com.example.domain.model.ExpenseChartGranularity
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ReportDateRange
import com.example.domain.model.ReportPeriodMode
import com.example.ui.theme.LocalSemanticColors
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Kartu grafik batang interaktif untuk menampilkan ringkasan pengeluaran
 * harian atau mingguan (dengan tooltip detail saat batang diketuk, garis rata-rata, dan grid).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseBarChartCard(
    expenses: List<ExpenseEntry>,
    activeRange: ReportDateRange,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()

    var granularity by remember(activeRange.mode) {
        mutableStateOf(
            if (activeRange.mode == ReportPeriodMode.ALL) {
                ExpenseChartGranularity.WEEKLY
            } else {
                ExpenseChartGranularity.DAILY
            }
        )
    }

    val points = remember(expenses, granularity, activeRange.startIso, activeRange.endIso) {
        AllocationEngine.buildExpenseBarSeries(
            expenses = expenses,
            granularity = granularity,
            startIso = activeRange.startIso,
            endIso = activeRange.endIso
        )
    }

    val hasAnyExpense = remember(points) { points.any { it.totalAmount > 0L } }

    var selectedKey by remember(points, granularity) {
        mutableStateOf(
            points.lastOrNull { it.totalAmount > 0L }?.key ?: points.lastOrNull()?.key
        )
    }

    val animProgress by animateFloatAsState(
        targetValue = if (hasAnyExpense) 1f else 0f,
        animationSpec = if (isReducedMotion) {
            tween(0)
        } else {
            tween(durationMillis = 240, easing = FastOutSlowInEasing)
        },
        label = "expense_bar_anim"
    )

    SectionCard(modifier = modifier.testTag("expense_trend_bar_chart_card")) {
        Text(
            text = "Ringkasan Pengeluaran",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Pola pengeluaran ${granularity.label.lowercase()} pada ${activeRange.displayLabel}. Ketuk batang untuk rincian.",
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText
        )

        Spacer(modifier = Modifier.height(12.dp))

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("expense_chart_granularity_selector")
        ) {
            ExpenseChartGranularity.entries.forEachIndexed { index, mode ->
                val selected = granularity == mode
                SegmentedButton(
                    selected = selected,
                    onClick = { granularity = mode },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ExpenseChartGranularity.entries.size
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("expense_chart_mode_${mode.name.lowercase()}")
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!hasAnyExpense || points.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = sem.mutedText,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Belum ada pengeluaran tercatat pada periode ini. Catat lewat menu Pos → Catat Pemakaian.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val nonZeroPoints = points.filter { it.totalAmount > 0L }
            val avgAmount = if (nonZeroPoints.isNotEmpty()) {
                (nonZeroPoints.sumOf { it.totalAmount }.toDouble() / nonZeroPoints.size).roundToLong()
            } else {
                0L
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(
                    color = sem.danger,
                    label = "Total Keluar"
                )
                LegendDot(
                    color = MaterialTheme.colorScheme.primary,
                    label = "Rata-rata ${formatCompactRupiah(avgAmount)}"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpenseBarChartCanvas(
                points = points,
                selectedKey = selectedKey,
                averageAmount = avgAmount,
                animProgress = animProgress,
                onSelectPoint = { selectedKey = it },
                barColor = sem.danger,
                selectedBarHighlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                avgLineColor = MaterialTheme.colorScheme.primary,
                gridColor = sem.cardBorder,
                labelColor = sem.mutedText
            )

            val activePoint = points.find { it.key == selectedKey }
                ?: points.lastOrNull { it.totalAmount > 0L }
                ?: points.firstOrNull()

            if (activePoint != null) {
                Spacer(modifier = Modifier.height(12.dp))
                ExpensePointTooltipCard(
                    point = activePoint,
                    granularity = granularity
                )
            }
        }
    }
}

@Composable
private fun ExpenseBarChartCanvas(
    points: List<ExpenseBarPoint>,
    selectedKey: String?,
    averageAmount: Long,
    animProgress: Float,
    onSelectPoint: (String) -> Unit,
    barColor: Color,
    selectedBarHighlight: Color,
    avgLineColor: Color,
    gridColor: Color,
    labelColor: Color
) {
    val maxVal = remember(points, averageAmount) {
        val peak = max(points.maxOfOrNull { it.totalAmount } ?: 0L, averageAmount)
        max(1_000L, peak).toDouble() * 1.18
    }

    val yAxisWidthDp = 64.dp
    val slotWidthDp = 52.dp
    val slotGapDp = 8.dp
    val horizontalPadDp = 8.dp
    val calculatedWidthDp = (horizontalPadDp * 2) + (slotWidthDp + slotGapDp) * points.size
    val minPlotWidthDp = 260.dp
    val finalPlotWidthDp = if (calculatedWidthDp > minPlotWidthDp) calculatedWidthDp else minPlotWidthDp

    val density = LocalDensity.current
    val labelSizePx = with(density) { 12.sp.toPx() }

    val xLabelPaint = remember(labelColor, labelSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = labelSizePx
            textAlign = android.graphics.Paint.Align.CENTER
            color = labelColor.toArgb()
        }
    }

    val selectedXLabelPaint = remember(barColor, labelSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = labelSizePx
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
            color = barColor.toArgb()
        }
    }

    val yLabelPaint = remember(labelColor, labelSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = labelSizePx
            textAlign = android.graphics.Paint.Align.RIGHT
            color = labelColor.toArgb()
        }
    }

    val topLabel = formatCompactRupiah(maxVal.roundToLong())
    val midLabel = formatCompactRupiah((maxVal * 0.5).roundToLong())

    Row(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .width(yAxisWidthDp)
                .height(210.dp)
        ) {
            val topPad = 16.dp.toPx()
            val bottomPad = 32.dp.toPx()
            val chartH = size.height - topPad - bottomPad
            val textX = size.width - 6.dp.toPx()

            drawContext.canvas.nativeCanvas.drawText(
                topLabel,
                textX,
                topPad + 4.dp.toPx(),
                yLabelPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                midLabel,
                textX,
                topPad + chartH / 2f + 4.dp.toPx(),
                yLabelPaint
            )
            drawContext.canvas.nativeCanvas.drawText(
                "Rp 0",
                textX,
                topPad + chartH + 4.dp.toPx(),
                yLabelPaint
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
        ) {
            Canvas(
                modifier = Modifier
                    .width(finalPlotWidthDp)
                    .height(210.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val padL = horizontalPadDp.toPx()
                            val slotW = slotWidthDp.toPx()
                            val gap = slotGapDp.toPx()
                            val step = slotW + gap
                            val relX = offset.x - padL
                            if (relX >= 0f) {
                                val idx = floor(relX / step).toInt()
                                val inSlotX = relX - idx * step
                                if (idx in points.indices && inSlotX <= slotW) {
                                    onSelectPoint(points[idx].key)
                                }
                            }
                        }
                    }
                    .testTag("expense_trend_bar_chart_canvas")
            ) {
                val topPad = 16.dp.toPx()
                val bottomPad = 32.dp.toPx()
                val chartH = size.height - topPad - bottomPad
                val padL = horizontalPadDp.toPx()
                val slotW = slotWidthDp.toPx()
                val gap = slotGapDp.toPx()
                val barW = 28.dp.toPx()
                val corner = 7.dp.toPx()
                val minBarH = 3.dp.toPx()

                val gridDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad),
                    end = Offset(size.width, topPad),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = gridDash
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + chartH / 2f),
                    end = Offset(size.width, topPad + chartH / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = gridDash
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + chartH),
                    end = Offset(size.width, topPad + chartH),
                    strokeWidth = 1.2.dp.toPx()
                )

                points.forEachIndexed { idx, point ->
                    val slotX = padL + idx * (slotW + gap)
                    val isSelected = point.key == selectedKey

                    if (isSelected) {
                        drawRoundRect(
                            color = selectedBarHighlight,
                            topLeft = Offset(slotX, topPad - 4.dp.toPx()),
                            size = Size(slotW, chartH + 8.dp.toPx()),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }

                    val ratio = (point.totalAmount.toDouble() / maxVal).toFloat() * animProgress
                    val barH = if (point.totalAmount > 0L) max(minBarH, ratio * chartH) else 0f
                    if (barH > 0f) {
                        val barLeft = slotX + (slotW - barW) / 2f
                        val barTop = topPad + chartH - barH
                        val brush = if (isSelected) {
                            Brush.verticalGradient(
                                colors = listOf(barColor, barColor.copy(alpha = 0.88f)),
                                startY = barTop,
                                endY = topPad + chartH
                            )
                        } else {
                            Brush.verticalGradient(
                                colors = listOf(barColor.copy(alpha = 0.85f), barColor.copy(alpha = 0.55f)),
                                startY = barTop,
                                endY = topPad + chartH
                            )
                        }
                        drawRoundRect(
                            brush = brush,
                            topLeft = Offset(barLeft, barTop),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(corner, corner)
                        )
                    } else {
                        // Titik tipis penanda hari tanpa pengeluaran agar tetap terlihat di sumbu X
                        val dotLeft = slotX + (slotW - barW * 0.5f) / 2f
                        drawRoundRect(
                            color = gridColor,
                            topLeft = Offset(dotLeft, topPad + chartH - 2.dp.toPx()),
                            size = Size(barW * 0.5f, 2.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }

                    val paint = if (isSelected) selectedXLabelPaint else xLabelPaint
                    drawContext.canvas.nativeCanvas.drawText(
                        point.shortLabel,
                        slotX + slotW / 2f,
                        topPad + chartH + 20.dp.toPx(),
                        paint
                    )
                }

                if (averageAmount > 0L) {
                    val avgY = topPad + chartH - ((averageAmount.toDouble() / maxVal) * chartH).toFloat()
                    drawLine(
                        color = avgLineColor,
                        start = Offset(0f, avgY),
                        end = Offset(size.width, avgY),
                        strokeWidth = 1.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpensePointTooltipCard(
    point: ExpenseBarPoint,
    granularity: ExpenseChartGranularity
) {
    val sem = LocalSemanticColors.current
    val prefixLabel = if (granularity == ExpenseChartGranularity.DAILY) "Tanggal" else "Minggu"

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expense_chart_detail_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$prefixLabel: ${point.fullLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (point.transactionCount > 0) {
                            "${point.transactionCount} transaksi tercatat"
                        } else {
                            "Tidak ada pengeluaran tercatat"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                MoneyText(
                    text = AllocationEngine.formatRupiah(point.totalAmount),
                    color = if (point.totalAmount > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp
                )
            }

            point.topCategoryName?.let { topCategory ->
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(999.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Terbanyak: $topCategory",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun formatCompactRupiah(amount: Long): String {
    return when {
        amount >= 1_000_000_000L -> {
            val v = amount / 1_000_000_000.0
            "Rp " + String.format(Locale.forLanguageTag("id-ID"), "%.1fM", v).replace(",0", "")
        }
        amount >= 1_000_000L -> {
            val v = amount / 1_000_000.0
            "Rp " + String.format(Locale.forLanguageTag("id-ID"), "%.1fjt", v).replace(",0", "")
        }
        amount >= 1_000L -> {
            val v = amount / 1_000L
            "Rp ${v}rb"
        }
        else -> "Rp $amount"
    }
}
