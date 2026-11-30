package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.example.domain.model.CategoryCashflowItem
import com.example.domain.model.DailyIncomeGroup
import com.example.domain.model.ExpenseEntry
import com.example.domain.model.ReportPeriodMode
import com.example.ui.components.ExpenseBarChartCard
import com.example.ui.components.LegendDot
import com.example.ui.components.LocalFloatingNavBottomPadding
import com.example.ui.components.MoneyText
import com.example.ui.components.OutlineDeleteIconButton
import com.example.ui.components.SectionCard
import com.example.ui.components.StatTile
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AturDuitUiState
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToLong

private val donutPalette = listOf(
    Color(0xFF0F766E),
    Color(0xFF2563EB),
    Color(0xFFD97706),
    Color(0xFFDC2626),
    Color(0xFF7C3AED),
    Color(0xFF0891B2),
    Color(0xFF16A34A),
    Color(0xFFDB2777)
)

@Composable
fun SummaryScreen(
    uiState: AturDuitUiState,
    onDeleteExpense: (String) -> Unit,
    dateRangePicker: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val activeRange = uiState.activeReportDateRange
    val periodKey = "${activeRange.mode.name}:${activeRange.startIso ?: "ALL"}:${activeRange.endIso ?: "ALL"}"

    val filteredHistory = remember(uiState.snapshot.history, activeRange.startIso, activeRange.endIso) {
        AllocationEngine.filterHistoryByRange(uiState.snapshot.history, activeRange.startIso, activeRange.endIso)
    }
    val groupedDays = remember(filteredHistory, uiState.snapshot.totalTarget) {
        AllocationEngine.groupHistoryByDate(filteredHistory, uiState.snapshot.totalTarget)
    }
    val report = remember(uiState.snapshot, activeRange.startIso, activeRange.endIso, periodKey) {
        AllocationEngine.buildCashflowReportForRange(
            snapshot = uiState.snapshot,
            startIso = activeRange.startIso,
            endIso = activeRange.endIso,
            periodKey = periodKey
        )
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val extraBottom = maxOf(LocalFloatingNavBottomPadding.current + navBottom, imeBottom + 16.dp)

    val totalIncome = report.totalIncome
    val totalExpense = report.totalExpense
    val netBalance = report.netBalance
    val avgIncome = if (groupedDays.isNotEmpty()) {
        (totalIncome.toDouble() / groupedDays.size).roundToLong()
    } else {
        0L
    }
    val enoughDays = groupedDays.count { it.isEnough }
    val shortDays = groupedDays.size - enoughDays
    val totalShortfall = uiState.totalShortfall

    var selectedCategoryId by remember(periodKey, report.categories) {
        mutableStateOf(
            report.categories.firstOrNull { it.incomeAllocated > 0L || it.expenseTotal > 0L }?.posId
                ?: report.categories.firstOrNull()?.posId
        )
    }
    var pendingDeleteExpense by remember { mutableStateOf<ExpenseEntry?>(null) }

    pendingDeleteExpense?.let { expense ->
        AlertDialog(
            onDismissRequest = { pendingDeleteExpense = null },
            title = { Text("Hapus Catatan Pengeluaran?") },
            text = {
                Text(
                    "Pengeluaran \"${expense.posName}\" sebesar ${AllocationEngine.formatRupiah(expense.amount)} akan dihapus dan saldonya dikembalikan ke pos tersebut."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExpense(expense.id)
                        pendingDeleteExpense = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = Color.White
                    )
                ) {
                    Text("Hapus & Kembalikan")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteExpense = null }) {
                    Text("Batal")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = extraBottom),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (dateRangePicker != null) {
            item(key = "summary_date_range_picker") {
                dateRangePicker()
            }
        }

        // 1. KPI Ringkasan sesuai periode terpilih
        item(key = "summary_kpi_card") {
            SectionCard {
                val summaryTitle = when (activeRange.mode) {
                    ReportPeriodMode.WEEK -> "Ringkasan Mingguan"
                    ReportPeriodMode.MONTH -> "Ringkasan Bulanan"
                    ReportPeriodMode.ALL -> "Ringkasan Semua Waktu"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = summaryTitle,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = activeRange.displayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("selected_period_summary_label")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatTile(
                        label = "Total Pendapatan",
                        value = AllocationEngine.formatRupiah(totalIncome),
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Total Pengeluaran",
                        value = AllocationEngine.formatRupiah(totalExpense),
                        valueColor = if (totalExpense > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatTile(
                        label = "Selisih / Sisa Kas",
                        value = AllocationEngine.formatRupiah(netBalance),
                        valueColor = when {
                            netBalance > 0L -> sem.success
                            netBalance < 0L -> sem.danger
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Rata-rata Harian",
                        value = AllocationEngine.formatRupiah(avgIncome),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Hari Cukup dan Hari Kurang terpisah sesuai ketentuan istilah
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatTile(
                        label = "Hari Cukup",
                        value = "$enoughDays hari",
                        valueColor = if (enoughDays > 0) sem.success else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Hari Kurang",
                        value = "$shortDays hari",
                        valueColor = if (shortDays > 0) sem.danger else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatTile(
                        label = "Kurang yang Belum Ditutup",
                        value = AllocationEngine.formatRupiah(totalShortfall),
                        valueColor = if (totalShortfall > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        label = "Dana Penyangga",
                        helperText = "cadangan untuk hari sepi",
                        value = AllocationEngine.formatRupiah(uiState.snapshot.bufferBalance),
                        valueColor = if (uiState.snapshot.bufferBalance > 0L) sem.success else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2. Grafik Batang Ringkasan Pengeluaran (Harian / Mingguan)
        item(key = "summary_expense_trend_bar_chart") {
            ExpenseBarChartCard(
                expenses = uiState.snapshot.expenses,
                activeRange = activeRange
            )
        }

        // 3. Grafik Pendapatan vs Pengeluaran per Kategori Prioritas
        item {
            SectionCard {
                Text(
                    text = "Pendapatan vs Pengeluaran per Prioritas",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Ketuk salah satu kategori pada grafik untuk melihat rincian nominalnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))

                val hasAnyCashflow = report.categories.any {
                    it.incomeAllocated > 0L || it.expenseTotal > 0L
                }

                if (!hasAnyCashflow) {
                    EmptyChartState(
                        icon = Icons.Rounded.BarChart,
                        message = "Belum ada catatan pendapatan maupun pengeluaran pada periode ini."
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        LegendDot(
                            color = MaterialTheme.colorScheme.primary,
                            label = "Pendapatan Masuk"
                        )
                        LegendDot(
                            color = sem.danger,
                            label = "Pengeluaran"
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    IncomeVsExpenseByCategoryChart(
                        categories = report.categories,
                        selectedCategoryId = selectedCategoryId,
                        onSelectCategory = { selectedCategoryId = it },
                        incomeColor = MaterialTheme.colorScheme.primary,
                        expenseColor = sem.danger,
                        gridColor = sem.cardBorder,
                        highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        labelColor = sem.mutedText
                    )

                    val inspected = report.categories.find { it.posId == selectedCategoryId }
                        ?: report.categories.firstOrNull()
                    if (inspected != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        CategoryInspectCard(item = inspected)
                    }
                }
            }
        }

        // 3. Grafik Donat: Proporsi Pengeluaran per Kategori Prioritas
        item {
            SectionCard {
                Text(
                    text = "Proporsi Pengeluaran per Kategori",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Pengeluaran tercatat otomatis saat memakai saldo melalui menu Pos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))

                val spendingCategories = remember(report.categories) {
                    report.categories
                        .filter { it.expenseTotal > 0L }
                        .sortedBy { it.priority }
                }

                if (spendingCategories.isEmpty() || report.totalExpense <= 0L) {
                    EmptyChartState(
                        icon = Icons.Rounded.PieChart,
                        message = "Belum ada pengeluaran tercatat pada periode ini. Catat lewat menu Pos → Catat Pemakaian."
                    )
                } else {
                    ExpenseDonutChartSection(
                        categories = spendingCategories,
                        totalExpense = report.totalExpense
                    )
                }
            }
        }

        // 4. Grafik Pendapatan vs Target Harian
        item {
            SectionCard {
                Text(
                    text = "Grafik Pendapatan vs Target Harian",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (groupedDays.isEmpty()) {
                    EmptyChartState(
                        icon = Icons.Rounded.BarChart,
                        message = "Belum ada data pendapatan harian pada periode ini."
                    )
                } else {
                    MonthlyIncomeBarChart(
                        dayGroups = groupedDays.sortedBy { it.dateIso },
                        target = uiState.snapshot.totalTarget,
                        showMonthInLabel = activeRange.mode != ReportPeriodMode.MONTH,
                        successColor = sem.success,
                        dangerColor = sem.danger,
                        targetLineColor = MaterialTheme.colorScheme.primary,
                        labelColor = sem.mutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        LegendDot(color = sem.success, label = "Cukup (≥ Target)")
                        LegendDot(color = sem.danger, label = "Kurang (< Target)")
                        LegendDot(color = MaterialTheme.colorScheme.primary, label = "Garis Target")
                    }
                }
            }
        }

        // 5. Rincian per Kategori Prioritas (Bulan Ini)
        item {
            SectionCard {
                Text(
                    text = "Rincian per Kategori Prioritas",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    report.categories.forEachIndexed { idx, item ->
                        CategoryCashflowRow(item = item)
                        if (idx < report.categories.lastIndex) {
                            HorizontalDivider(color = sem.cardBorder)
                        }
                    }
                }
            }
        }

        // 6. Riwayat Pengeluaran pada Periode Terpilih
        item {
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Riwayat Pengeluaran",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${report.monthExpenses.size} catatan",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                }

                if (report.monthExpenses.isEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = sem.mutedText,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Belum ada pengeluaran tercatat pada periode ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText
                        )
                    }
                }
            }
        }

        items(
            items = report.monthExpenses,
            key = { it.id }
        ) { expense ->
            ExpenseHistoryRowCard(
                expense = expense,
                onDeleteClick = { pendingDeleteExpense = expense }
            )
        }
    }
}

@Composable
private fun EmptyChartState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    message: String
) {
    val sem = LocalSemanticColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = sem.mutedText,
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun IncomeVsExpenseByCategoryChart(
    categories: List<CategoryCashflowItem>,
    selectedCategoryId: String?,
    onSelectCategory: (String) -> Unit,
    incomeColor: Color,
    expenseColor: Color,
    gridColor: Color,
    highlightColor: Color,
    labelColor: Color
) {
    val maxVal = remember(categories) {
        val peak = categories.maxOfOrNull { max(it.incomeAllocated, it.expenseTotal) } ?: 0L
        max(1_000L, peak).toDouble() * 1.15
    }

    val yAxisWidthDp = 64.dp
    val groupWidthDp = 82.dp
    val groupGapDp = 12.dp
    val horizontalPadDp = 8.dp
    val chartPlotWidthDp = (horizontalPadDp * 2) + (groupWidthDp + groupGapDp) * categories.size
    val minPlotWidthDp = 250.dp
    val finalPlotWidthDp = if (chartPlotWidthDp > minPlotWidthDp) chartPlotWidthDp else minPlotWidthDp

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

    val selectedXLabelPaint = remember(incomeColor, labelSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = labelSizePx
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
            color = incomeColor.toArgb()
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
                .height(220.dp)
        ) {
            val topPad = 16.dp.toPx()
            val bottomPad = 40.dp.toPx()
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
                    .height(220.dp)
                    .pointerInput(categories) {
                        detectTapGestures { offset ->
                            val padL = horizontalPadDp.toPx()
                            val groupW = groupWidthDp.toPx()
                            val gap = groupGapDp.toPx()
                            val step = groupW + gap
                            val idx = ((offset.x - padL) / step).toInt()
                            if (idx in categories.indices) {
                                onSelectCategory(categories[idx].posId)
                            }
                        }
                    }
                    .testTag("income_vs_expense_chart_canvas")
            ) {
                val topPad = 16.dp.toPx()
                val bottomPad = 40.dp.toPx()
                val chartH = size.height - topPad - bottomPad
                val padL = horizontalPadDp.toPx()
                val groupW = groupWidthDp.toPx()
                val gap = groupGapDp.toPx()
                val barW = 24.dp.toPx()
                val barPairGap = 6.dp.toPx()
                val corner = 6.dp.toPx()
                val minBarH = 3.dp.toPx()

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad),
                    end = Offset(size.width, topPad),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + chartH / 2f),
                    end = Offset(size.width, topPad + chartH / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
                drawLine(
                    color = gridColor,
                    start = Offset(0f, topPad + chartH),
                    end = Offset(size.width, topPad + chartH),
                    strokeWidth = 1.2.dp.toPx()
                )

                categories.forEachIndexed { idx, cat ->
                    val groupX = padL + idx * (groupW + gap)
                    val isSelected = cat.posId == selectedCategoryId

                    if (isSelected) {
                        drawRoundRect(
                            color = highlightColor,
                            topLeft = Offset(groupX, topPad - 4.dp.toPx()),
                            size = Size(groupW, chartH + 8.dp.toPx()),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                    }

                    val pairStartX = groupX + (groupW - (barW * 2 + barPairGap)) / 2f

                    val incRatio = (cat.incomeAllocated.toDouble() / maxVal).toFloat()
                    val incH = if (cat.incomeAllocated > 0L) max(minBarH, incRatio * chartH) else 0f
                    if (incH > 0f) {
                        drawRoundRect(
                            color = incomeColor,
                            topLeft = Offset(pairStartX, topPad + chartH - incH),
                            size = Size(barW, incH),
                            cornerRadius = CornerRadius(corner, corner)
                        )
                    }

                    val expRatio = (cat.expenseTotal.toDouble() / maxVal).toFloat()
                    val expH = if (cat.expenseTotal > 0L) max(minBarH, expRatio * chartH) else 0f
                    if (expH > 0f) {
                        drawRoundRect(
                            color = expenseColor,
                            topLeft = Offset(pairStartX + barW + barPairGap, topPad + chartH - expH),
                            size = Size(barW, expH),
                            cornerRadius = CornerRadius(corner, corner)
                        )
                    }

                    val shortName = formatShortCategoryLabel(cat)
                    val prefix = if (cat.isMandatoryPos) "P${cat.priority}" else ""
                    val paint = if (isSelected) selectedXLabelPaint else xLabelPaint

                    if (prefix.isNotEmpty()) {
                        drawContext.canvas.nativeCanvas.drawText(
                            prefix,
                            groupX + groupW / 2f,
                            topPad + chartH + 16.dp.toPx(),
                            paint
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            shortName,
                            groupX + groupW / 2f,
                            topPad + chartH + 31.dp.toPx(),
                            paint
                        )
                    } else {
                        drawContext.canvas.nativeCanvas.drawText(
                            shortName,
                            groupX + groupW / 2f,
                            topPad + chartH + 22.dp.toPx(),
                            paint
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryInspectCard(item: CategoryCashflowItem) {
    val sem = LocalSemanticColors.current
    val priorityLabel = when {
        item.isMandatoryPos -> "Prioritas ${item.priority}"
        item.posId == AllocationEngine.BUFFER_POS_ID -> "Dana Cadangan"
        else -> "Sisa Bebas"
    }
    val usedPercent = if (item.incomeAllocated > 0L) {
        ((item.expenseTotal.toDouble() / item.incomeAllocated.toDouble()) * 100.0)
    } else {
        0.0
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("category_inspect_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = priorityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pendapatan", style = MaterialTheme.typography.labelSmall, color = sem.mutedText)
                    Spacer(modifier = Modifier.height(2.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(item.incomeAllocated),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 14.sp
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pengeluaran", style = MaterialTheme.typography.labelSmall, color = sem.mutedText)
                    Spacer(modifier = Modifier.height(2.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(item.expenseTotal),
                        color = if (item.expenseTotal > 0L) sem.danger else MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text("Selisih", style = MaterialTheme.typography.labelSmall, color = sem.mutedText)
                    Spacer(modifier = Modifier.height(2.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(item.netAmount),
                        color = when {
                            item.netAmount > 0L -> sem.success
                            item.netAmount < 0L -> sem.danger
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        fontSize = 14.sp
                    )
                }
            }

            if (item.incomeAllocated > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Rasio terpakai pada periode ini: ${AllocationEngine.formatPercent(usedPercent)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
            }
        }
    }
}

@Composable
private fun ExpenseDonutChartSection(
    categories: List<CategoryCashflowItem>,
    totalExpense: Long
) {
    val sem = LocalSemanticColors.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(192.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("expense_donut_chart_canvas")
            ) {
                val strokeWidth = 28.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                val arcSize = Size(diameter, diameter)
                val gapAngle = if (categories.size > 1) 2.5f else 0f
                var startAngle = -90f

                categories.forEachIndexed { idx, cat ->
                    val fraction = cat.expenseTotal.toFloat() / totalExpense.toFloat()
                    val sweep = (fraction * 360f) - gapAngle
                    val sliceColor = donutPalette[idx % donutPalette.size]
                    if (sweep > 0f) {
                        drawArc(
                            color = sliceColor,
                            startAngle = startAngle + gapAngle / 2f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                    }
                    startAngle += fraction * 360f
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total Keluar",
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
                MoneyText(
                    text = AllocationEngine.formatRupiah(totalExpense),
                    color = sem.danger,
                    fontSize = 15.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            categories.forEachIndexed { idx, cat ->
                val sliceColor = donutPalette[idx % donutPalette.size]
                val pct = (cat.expenseTotal.toDouble() / totalExpense.toDouble()) * 100.0
                val tag = if (cat.isMandatoryPos) "P${cat.priority}" else "Pos"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(sliceColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "$tag · ${cat.name}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AllocationEngine.formatPercent(pct),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(cat.expenseTotal),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCashflowRow(item: CategoryCashflowItem) {
    val sem = LocalSemanticColors.current
    val prefix = if (item.isMandatoryPos) "${item.priority}. " else ""
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$prefix${item.name}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            MoneyText(
                text = AllocationEngine.formatRupiah(item.netAmount),
                color = when {
                    item.netAmount > 0L -> sem.success
                    item.netAmount < 0L -> sem.danger
                    else -> MaterialTheme.colorScheme.onSurface
                },
                fontSize = 14.sp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Masuk: ${AllocationEngine.formatRupiah(item.incomeAllocated)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Keluar: ${AllocationEngine.formatRupiah(item.expenseTotal)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (item.expenseTotal > 0L) sem.danger else sem.mutedText
            )
        }
    }
}

@Composable
private fun ExpenseHistoryRowCard(
    expense: ExpenseEntry,
    onDeleteClick: () -> Unit
) {
    val sem = LocalSemanticColors.current
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.posName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                val dateLabel = AllocationEngine.formatFriendlyDate(expense.dateIso)
                val subtitle = if (expense.note.isNotBlank()) {
                    "$dateLabel • ${expense.note}"
                } else {
                    dateLabel
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            MoneyText(
                text = "-${AllocationEngine.formatRupiah(expense.amount)}",
                color = sem.danger,
                fontSize = 15.sp
            )
            OutlineDeleteIconButton(
                contentDescription = "Hapus pengeluaran ${expense.posName}",
                onClick = onDeleteClick,
                modifier = Modifier.testTag("delete_expense_button_${expense.id}")
            )
        }
    }
}

@Composable
private fun MonthlyIncomeBarChart(
    dayGroups: List<DailyIncomeGroup>,
    target: Long,
    showMonthInLabel: Boolean,
    successColor: Color,
    dangerColor: Color,
    targetLineColor: Color,
    labelColor: Color
) {
    val maxIncome = dayGroups.maxOfOrNull { it.totalIncome } ?: 0L
    val maxVal = max(target * 1.2, maxIncome.toDouble()).coerceAtLeast(1.0)

    val barWidthDp = 28.dp
    val gapDp = 12.dp
    val horizontalPadDp = 12.dp
    val chartWidthDp = (horizontalPadDp * 2) + (barWidthDp + gapDp) * dayGroups.size
    val minWidthDp = 300.dp
    val finalWidthDp = if (chartWidthDp > minWidthDp) chartWidthDp else minWidthDp

    val density = LocalDensity.current
    val textSizePx = with(density) { 12.sp.toPx() }

    val labelPaint = remember(labelColor, textSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = textSizePx
            textAlign = android.graphics.Paint.Align.CENTER
            color = labelColor.toArgb()
        }
    }

    val targetLabelPaint = remember(targetLineColor, textSizePx) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = textSizePx
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.LEFT
            color = targetLineColor.toArgb()
        }
    }

    val targetFormatted = "Target ${AllocationEngine.formatRupiah(target)}"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        Canvas(
            modifier = Modifier
                .width(finalWidthDp)
                .height(190.dp)
                .testTag("monthly_bar_chart_canvas")
        ) {
            val topPad = 24.dp.toPx()
            val bottomPad = 28.dp.toPx()
            val chartHeight = size.height - topPad - bottomPad
            val barW = barWidthDp.toPx()
            val gap = gapDp.toPx()
            val padL = horizontalPadDp.toPx()
            val corner = 5.dp.toPx()

            dayGroups.forEachIndexed { idx, day ->
                val rawH = ((day.totalIncome.toDouble() / maxVal) * chartHeight).toFloat()
                val barH = max(4.dp.toPx(), rawH)
                val x = padL + idx * (barW + gap)
                val y = topPad + chartHeight - barH
                val barColor = if (day.isEnough) successColor else dangerColor

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(corner, corner)
                )

                val dayLabel = if (day.dateIso.length >= 10) {
                    if (showMonthInLabel) {
                        "${day.dateIso.substring(8, 10)}/${day.dateIso.substring(5, 7)}"
                    } else {
                        day.dateIso.substring(8, 10)
                    }
                } else {
                    day.dateIso
                }
                drawContext.canvas.nativeCanvas.drawText(
                    dayLabel,
                    x + barW / 2f,
                    topPad + chartHeight + 19.dp.toPx(),
                    labelPaint
                )
            }

            val targetY = topPad + chartHeight - ((target.toDouble() / maxVal) * chartHeight).toFloat()
            drawLine(
                color = targetLineColor,
                start = Offset(0f, targetY),
                end = Offset(size.width, targetY),
                strokeWidth = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            )
            drawContext.canvas.nativeCanvas.drawText(
                targetFormatted,
                6.dp.toPx(),
                max(14.dp.toPx(), targetY - 6.dp.toPx()),
                targetLabelPaint
            )
        }
    }
}

private fun formatShortCategoryLabel(item: CategoryCashflowItem): String {
    val base = when (item.posId) {
        AllocationEngine.BUFFER_POS_ID -> "Penyangga"
        AllocationEngine.JAJAN_POS_ID -> "Jajan"
        else -> item.name.trim()
    }
    return if (base.length > 8) base.take(8) else base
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
