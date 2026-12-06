package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailySalesProfitRow
import com.example.domain.model.NetCashflowSummary
import com.example.domain.model.SalesProfitAnalytics
import com.example.domain.model.TopExpenseItemRow
import com.example.ui.theme.LocalSemanticColors

/**
 * Kartu terpadu Arus Kas Bersih & Laba Usaha untuk tab Laporan > Ringkasan.
 * Menggabungkan ringkasan arus kas nyata, margin usaha, rasio pengeluaran pribadi,
 * status tutup kas, serta rincian item terbesar & rekap laba-rugi harian yang dapat dilipat.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessProfitAndCashflowCard(
    summary: NetCashflowSummary,
    analytics: SalesProfitAnalytics,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var showDetails by remember(analytics.periodLabel) { mutableStateOf(false) }
    var showAllDays by remember(analytics.periodLabel) { mutableStateOf(false) }

    val netPositive = summary.netCashflow > 0L
    val netNegative = summary.netCashflow < 0L
    val netColor = when {
        netPositive -> sem.success
        netNegative -> sem.danger
        else -> MaterialTheme.colorScheme.onSurface
    }
    val statusLabel = when {
        summary.totalIncome == 0L && summary.totalOutflow == 0L -> "Belum ada data"
        netPositive -> "Surplus"
        netNegative -> "Defisit"
        else -> "Seimbang"
    }

    val jualanColor = sem.warning
    val pribadiColor = MaterialTheme.colorScheme.primary
    val posColor = Color(0xFF64748B)
    val surplusColor = sem.success
    val hasDetails = analytics.topJualanItems.isNotEmpty() ||
        analytics.topPribadiItems.isNotEmpty() ||
        analytics.dailyBreakdown.isNotEmpty()

    SectionCard(modifier = modifier.testTag("net_cashflow_summary_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Arus Kas & Laba Usaha",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = analytics.periodLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (analytics.cashCloseCount > 0) {
                    val allMatched = analytics.cashCloseBalancedCount == analytics.cashCloseCount
                    UnifiedPill(
                        text = "Kas ${analytics.cashCloseBalancedCount}/${analytics.cashCloseCount} pas",
                        bg = if (allMatched) sem.successBadge else sem.warningContainer,
                        fg = if (allMatched) sem.onSuccessContainer else sem.onWarningContainer
                    )
                }
                val (statusBg, statusFg) = when {
                    netPositive -> sem.successBadge to sem.onSuccessContainer
                    netNegative -> sem.dangerBadge to sem.onDangerContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant to sem.mutedText
                }
                UnifiedPill(text = statusLabel, bg = statusBg, fg = statusFg)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Sisa Arus Kas Nyata",
            style = MaterialTheme.typography.labelMedium,
            color = sem.mutedText
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            AnimatedMoneyText(
                amount = summary.netCashflow,
                color = netColor,
                fontSize = 26.sp,
                formatter = { formatSignedRupiah(it) },
                modifier = Modifier.testTag("net_cashflow_value")
            )
            val pct = summary.netCashflowPercent
            if (pct != null && (summary.totalIncome > 0L || summary.totalOutflow > 0L)) {
                Text(
                    text = "${AllocationEngine.formatPercent(pct)} dari masuk",
                    style = MaterialTheme.typography.labelMedium,
                    color = netColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Uang masuk dikurangi modal jualan, pengeluaran pribadi, dan pemakaian pos.",
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText
        )

        if (summary.totalIncome > 0L || summary.totalOutflow > 0L) {
            Spacer(modifier = Modifier.height(14.dp))
            UnifiedCompositionBar(
                jualan = summary.jualanTotal,
                pribadi = summary.pribadiTotal,
                pos = summary.posUsageTotal,
                surplus = summary.netCashflow.coerceAtLeast(0L),
                jualanColor = jualanColor,
                pribadiColor = pribadiColor,
                posColor = posColor,
                surplusColor = surplusColor
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LegendDot(color = jualanColor, label = "Modal Jualan")
                LegendDot(color = pribadiColor, label = "Pribadi")
                LegendDot(color = posColor, label = "Pakai Pos")
                if (summary.netCashflow > 0L) {
                    LegendDot(color = surplusColor, label = "Sisa Bersih")
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
            border = BorderStroke(1.dp, sem.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnifiedCashflowLineRow(
                    label = "Uang Masuk (Omzet)",
                    amountText = AllocationEngine.formatRupiah(summary.totalIncome),
                    amountColor = MaterialTheme.colorScheme.primary
                )
                UnifiedCashflowLineRow(
                    label = "Belanja Modal / Jualan",
                    amountText = if (summary.jualanTotal > 0L) {
                        "-${AllocationEngine.formatRupiah(summary.jualanTotal)}"
                    } else {
                        "Rp 0"
                    },
                    amountColor = if (summary.jualanTotal > 0L) sem.warning else sem.mutedText
                )

                val profitColor = when {
                    summary.netBusinessProfit > 0L -> sem.success
                    summary.netBusinessProfit < 0L -> sem.danger
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val marginNote = when {
                    summary.jualanTotal == 0L && summary.totalIncome > 0L -> "belum ada belanja jualan"
                    summary.businessMarginPercent != null && summary.jualanTotal > 0L ->
                        "margin ${AllocationEngine.formatPercent(summary.businessMarginPercent)}"
                    else -> null
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Laba Bersih Usaha",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (marginNote != null) {
                                Text(
                                    text = marginNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        AnimatedMoneyText(
                            amount = summary.netBusinessProfit,
                            color = profitColor,
                            fontSize = 15.sp,
                            formatter = { formatSignedRupiah(it, plusIfPositive = false) },
                            modifier = Modifier.testTag("net_business_profit_value")
                        )
                    }
                }

                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.65f))

                val personalHelper = analytics.personalVsProfitRatioPercent?.let {
                    "Pengeluaran Pribadi (${AllocationEngine.formatPercent(it)} dr laba)"
                } ?: "Pengeluaran Pribadi"

                UnifiedCashflowLineRow(
                    label = personalHelper,
                    amountText = if (summary.pribadiTotal > 0L) {
                        "-${AllocationEngine.formatRupiah(summary.pribadiTotal)}"
                    } else {
                        "Rp 0"
                    },
                    amountColor = if (summary.pribadiTotal > 0L) MaterialTheme.colorScheme.onSurface else sem.mutedText
                )
                UnifiedCashflowLineRow(
                    label = "Pemakaian Saldo Pos",
                    amountText = if (summary.posUsageTotal > 0L) {
                        "-${AllocationEngine.formatRupiah(summary.posUsageTotal)}"
                    } else {
                        "Rp 0"
                    },
                    amountColor = if (summary.posUsageTotal > 0L) MaterialTheme.colorScheme.onSurface else sem.mutedText
                )
                UnifiedCashflowLineRow(
                    label = "Sisa Setelah Pribadi",
                    amountText = formatSignedRupiah(analytics.netAfterPersonal, plusIfPositive = false),
                    amountColor = when {
                        analytics.netAfterPersonal > 0L -> sem.success
                        analytics.netAfterPersonal < 0L -> sem.danger
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }

        if (hasDetails) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showDetails = !showDetails },
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_business_details_button")
            ) {
                Icon(
                    imageVector = if (showDetails) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showDetails) "Tutup Rincian Item & Harian" else "Lihat Rincian Item & Harian",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            AnimatedVisibility(visible = showDetails) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (analytics.topJualanItems.isNotEmpty()) {
                        UnifiedTopExpenseBlock(
                            title = "Belanja Jualan Terbesar",
                            items = analytics.topJualanItems,
                            accentColor = sem.warning
                        )
                    }
                    if (analytics.topPribadiItems.isNotEmpty()) {
                        UnifiedTopExpenseBlock(
                            title = "Pengeluaran Pribadi Terbesar",
                            items = analytics.topPribadiItems,
                            accentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (analytics.dailyBreakdown.isNotEmpty()) {
                        HorizontalDivider(color = sem.cardBorder)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rekap Laba-Rugi Harian",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (analytics.dailyBreakdown.size > 7) {
                                TextButton(
                                    onClick = { showAllDays = !showAllDays },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(if (showAllDays) "Ringkas" else "Semua (${analytics.dailyBreakdown.size})")
                                }
                            }
                        }
                        val displayedRows = if (showAllDays) {
                            analytics.dailyBreakdown
                        } else {
                            analytics.dailyBreakdown.take(7)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            displayedRows.forEach { row ->
                                UnifiedDailyProfitRow(row = row)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Baris aksi cepat ringkas di bawah pemilih periode Laporan > Ringkasan:
 * Ekspor PDF, TXT, Bagikan laporan, serta pintasan Tutup Kas Harian.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactExportActionRow(
    onExportPdf: () -> Unit,
    onExportText: () -> Unit,
    onShareText: () -> Unit,
    onOpenCashClose: () -> Unit,
    hasCashCloseToday: Boolean,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_export_action_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompactReportChipButton(
            label = "PDF",
            icon = Icons.Rounded.PictureAsPdf,
            tint = MaterialTheme.colorScheme.primary,
            onClick = onExportPdf,
            testTag = "report_export_pdf_button"
        )
        CompactReportChipButton(
            label = "TXT",
            icon = Icons.Rounded.Description,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onExportText,
            testTag = "report_export_txt_button"
        )
        CompactReportChipButton(
            label = "Bagikan",
            icon = Icons.Rounded.Share,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onShareText,
            testTag = "report_share_text_button"
        )
        CompactReportChipButton(
            label = if (hasCashCloseToday) "Tutup Kas ✓" else "Tutup Kas",
            icon = Icons.Rounded.PointOfSale,
            tint = if (hasCashCloseToday) sem.success else MaterialTheme.colorScheme.primary,
            onClick = onOpenCashClose,
            testTag = "summary_cash_close_button"
        )
    }
}

@Composable
private fun CompactReportChipButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun UnifiedPill(
    text: String,
    bg: Color,
    fg: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun UnifiedCashflowLineRow(
    label: String,
    amountText: String,
    amountColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        MoneyText(
            text = amountText,
            color = amountColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun UnifiedCompositionBar(
    jualan: Long,
    pribadi: Long,
    pos: Long,
    surplus: Long,
    jualanColor: Color,
    pribadiColor: Color,
    posColor: Color,
    surplusColor: Color
) {
    val segments = listOf(
        jualan to jualanColor,
        pribadi to pribadiColor,
        pos to posColor,
        surplus to surplusColor
    ).filter { it.first > 0L }

    val total = segments.sumOf { it.first }.coerceAtLeast(1L)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )
        if (segments.isEmpty()) return@Canvas

        val gapPx = if (segments.size > 1) 2.5.dp.toPx() else 0f
        val availableWidth = (size.width - gapPx * (segments.size - 1)).coerceAtLeast(1f)
        var x = 0f

        segments.forEachIndexed { index, (amount, color) ->
            val segWidth = if (index == segments.lastIndex) {
                (size.width - x).coerceAtLeast(0f)
            } else {
                (availableWidth * (amount.toFloat() / total.toFloat())).coerceAtLeast(2.dp.toPx())
            }
            if (segWidth > 0f) {
                drawRect(
                    color = color,
                    topLeft = Offset(x, 0f),
                    size = Size(segWidth, size.height)
                )
            }
            x += segWidth + gapPx
        }
    }
}

@Composable
private fun UnifiedTopExpenseBlock(
    title: String,
    items: List<TopExpenseItemRow>,
    accentColor: Color
) {
    val sem = LocalSemanticColors.current
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.categoryName} • ${item.count}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.mutedText
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(item.totalAmount),
                        color = accentColor,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun UnifiedDailyProfitRow(row: DailySalesProfitRow) {
    val sem = LocalSemanticColors.current
    val labaColor = when {
        row.labaUsaha > 0L -> sem.success
        row.labaUsaha < 0L -> sem.danger
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, sem.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AllocationEngine.formatFriendlyDate(row.dateIso),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                MoneyText(
                    text = "Laba ${formatSignedRupiah(row.labaUsaha, plusIfPositive = false)}",
                    color = labaColor,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Omzet ${AllocationEngine.formatRupiah(row.omzet)} • Modal ${AllocationEngine.formatRupiah(row.modalJualan)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText,
                    modifier = Modifier.weight(1f)
                )
                row.cashCloseDiscrepancy?.let { diff ->
                    val closeLabel = when {
                        diff == 0L -> "Kas Pas"
                        diff > 0L -> "Kas +${AllocationEngine.formatRupiah(diff)}"
                        else -> "Kas -${AllocationEngine.formatRupiah(-diff)}"
                    }
                    Text(
                        text = closeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (diff == 0L) sem.success else sem.warning
                    )
                }
            }
        }
    }
}
