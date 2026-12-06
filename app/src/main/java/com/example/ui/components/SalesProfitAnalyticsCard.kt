package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailySalesProfitRow
import com.example.domain.model.SalesProfitAnalytics
import com.example.domain.model.TopExpenseItemRow
import com.example.ui.theme.LocalSemanticColors

@Composable
fun SalesProfitAnalyticsCard(
    analytics: SalesProfitAnalytics,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    var showAllDays by remember(analytics.periodLabel) { mutableStateOf(false) }

    SectionCard(modifier = modifier.testTag("sales_profit_analytics_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Analitik Usaha Jualan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = analytics.periodLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            if (analytics.cashCloseCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                val allMatched = analytics.cashCloseBalancedCount == analytics.cashCloseCount
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (allMatched) sem.successBadge else sem.warningContainer
                ) {
                    Text(
                        text = "Tutup Kas ${analytics.cashCloseBalancedCount}/${analytics.cashCloseCount} pas",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allMatched) sem.onSuccessContainer else sem.onWarningContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!analytics.hasAnyData) {
            Text(
                text = "Belum ada data omzet atau belanja jualan pada periode ini.",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )
            return@SectionCard
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatTile(
                label = "Omzet / Masuk",
                value = AllocationEngine.formatRupiah(analytics.totalOmzet),
                valueColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatTile(
                label = "Modal Jualan",
                value = AllocationEngine.formatRupiah(analytics.totalModalJualan),
                valueColor = if (analytics.totalModalJualan > 0L) sem.warning else sem.mutedText,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val profitColor = when {
                analytics.netBusinessProfit > 0L -> sem.success
                analytics.netBusinessProfit < 0L -> sem.danger
                else -> MaterialTheme.colorScheme.onSurface
            }
            val marginHelper = analytics.businessMarginPercent?.let {
                "Margin ${AllocationEngine.formatPercent(it)}"
            }
            StatTile(
                label = "Laba Usaha",
                value = formatSignedRupiah(analytics.netBusinessProfit, plusIfPositive = false),
                valueColor = profitColor,
                helperText = marginHelper,
                modifier = Modifier.weight(1f)
            )

            val afterPersonalColor = when {
                analytics.netAfterPersonal > 0L -> sem.success
                analytics.netAfterPersonal < 0L -> sem.danger
                else -> MaterialTheme.colorScheme.onSurface
            }
            val ratioHelper = analytics.personalVsProfitRatioPercent?.let {
                "Pribadi ${AllocationEngine.formatPercent(it)} dr laba"
            } ?: "Pribadi ${AllocationEngine.formatRupiah(analytics.totalPribadiExpense)}"
            StatTile(
                label = "Sisa Stlh Pribadi",
                value = formatSignedRupiah(analytics.netAfterPersonal, plusIfPositive = false),
                valueColor = afterPersonalColor,
                helperText = ratioHelper,
                modifier = Modifier.weight(1f)
            )
        }

        if (analytics.topJualanItems.isNotEmpty() || analytics.topPribadiItems.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = sem.cardBorder)
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (analytics.topJualanItems.isNotEmpty()) {
            TopExpenseItemsBlock(
                title = "Belanja Jualan Terbesar",
                items = analytics.topJualanItems,
                accentColor = sem.warning
            )
        }

        if (analytics.topPribadiItems.isNotEmpty()) {
            if (analytics.topJualanItems.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
            }
            TopExpenseItemsBlock(
                title = "Pengeluaran Pribadi Terbesar",
                items = analytics.topPribadiItems,
                accentColor = MaterialTheme.colorScheme.primary
            )
        }

        if (analytics.dailyBreakdown.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = sem.cardBorder)
            Spacer(modifier = Modifier.height(12.dp))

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
                        Text(if (showAllDays) "Ringkas" else "Lihat Semua (${analytics.dailyBreakdown.size})")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            val displayedRows = if (showAllDays) analytics.dailyBreakdown else analytics.dailyBreakdown.take(7)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                displayedRows.forEach { row ->
                    DailyProfitBreakdownRow(row = row)
                }
            }
        }
    }
}

@Composable
private fun TopExpenseItemsBlock(
    title: String,
    items: List<TopExpenseItemRow>,
    accentColor: androidx.compose.ui.graphics.Color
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
private fun DailyProfitBreakdownRow(row: DailySalesProfitRow) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportExportShareCard(
    periodLabel: String,
    onExportPdf: () -> Unit,
    onExportText: () -> Unit,
    onShareText: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    SectionCard(modifier = modifier.testTag("report_export_share_card")) {
        Text(
            text = "Ekspor & Bagikan Laporan",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Simpan laporan periode $periodLabel sebagai PDF/teks offline atau bagikan ke aplikasi lain.",
            style = MaterialTheme.typography.bodySmall,
            color = sem.mutedText
        )
        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onExportPdf,
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_export_pdf_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Simpan PDF", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onExportText,
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_export_txt_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Simpan TXT", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onShareText,
                shape = MaterialTheme.shapes.small,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("report_share_text_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bagikan", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
