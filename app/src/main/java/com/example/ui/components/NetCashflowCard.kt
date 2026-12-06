package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.NetCashflowSummary
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.abs

/**
 * Kartu Arus Kas Bersih & Laba Usaha untuk halaman Laporan > Ringkasan.
 * Menyatukan total pendapatan masuk, belanja modal/jualan, pengeluaran pribadi, dan pemakaian saldo pos
 * tanpa mengubah logika pembagian pos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetCashflowCard(
    summary: NetCashflowSummary,
    periodLabel: String,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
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

    val jualanBarColor = sem.warning
    val pribadiBarColor = MaterialTheme.colorScheme.primary
    val posBarColor = Color(0xFF64748B)
    val surplusBarColor = sem.success

    SectionCard(
        modifier = modifier.testTag("net_cashflow_summary_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Arus Kas Bersih & Laba",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = periodLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusBadgePill(
                text = statusLabel,
                tone = when {
                    netPositive -> NetStatusTone.Success
                    netNegative -> NetStatusTone.Danger
                    else -> NetStatusTone.Neutral
                }
            )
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
            MoneyText(
                text = formatSignedRupiah(summary.netCashflow),
                color = netColor,
                fontSize = 26.sp,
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
            NetCashflowCompositionBar(
                jualan = summary.jualanTotal,
                pribadi = summary.pribadiTotal,
                pos = summary.posUsageTotal,
                surplus = summary.netCashflow.coerceAtLeast(0L),
                jualanColor = jualanBarColor,
                pribadiColor = pribadiBarColor,
                posColor = posBarColor,
                surplusColor = surplusBarColor
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LegendDot(color = jualanBarColor, label = "Modal Jualan")
                LegendDot(color = pribadiBarColor, label = "Pribadi")
                LegendDot(color = posBarColor, label = "Pakai Pos")
                if (summary.netCashflow > 0L) {
                    LegendDot(color = surplusBarColor, label = "Sisa Bersih")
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
                CashflowLineRow(
                    label = "Uang Masuk (Pendapatan)",
                    amountText = AllocationEngine.formatRupiah(summary.totalIncome),
                    amountColor = MaterialTheme.colorScheme.primary
                )
                CashflowLineRow(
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
                        MoneyText(
                            text = formatSignedRupiah(summary.netBusinessProfit, plusIfPositive = false),
                            color = profitColor,
                            fontSize = 15.sp,
                            modifier = Modifier.testTag("net_business_profit_value")
                        )
                    }
                }

                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.65f))

                CashflowLineRow(
                    label = "Pengeluaran Pribadi",
                    amountText = if (summary.pribadiTotal > 0L) {
                        "-${AllocationEngine.formatRupiah(summary.pribadiTotal)}"
                    } else {
                        "Rp 0"
                    },
                    amountColor = if (summary.pribadiTotal > 0L) MaterialTheme.colorScheme.onSurface else sem.mutedText
                )
                CashflowLineRow(
                    label = "Pemakaian Saldo Pos",
                    amountText = if (summary.posUsageTotal > 0L) {
                        "-${AllocationEngine.formatRupiah(summary.posUsageTotal)}"
                    } else {
                        "Rp 0"
                    },
                    amountColor = if (summary.posUsageTotal > 0L) MaterialTheme.colorScheme.onSurface else sem.mutedText
                )
            }
        }
    }
}

private enum class NetStatusTone {
    Success, Danger, Neutral
}

@Composable
private fun StatusBadgePill(
    text: String,
    tone: NetStatusTone
) {
    val sem = LocalSemanticColors.current
    val (bg, fg) = when (tone) {
        NetStatusTone.Success -> sem.successBadge to sem.onSuccessContainer
        NetStatusTone.Danger -> sem.dangerBadge to sem.onDangerContainer
        NetStatusTone.Neutral -> MaterialTheme.colorScheme.surfaceVariant to sem.mutedText
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 11.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CashflowLineRow(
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
private fun NetCashflowCompositionBar(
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

internal fun formatSignedRupiah(amount: Long, plusIfPositive: Boolean = true): String {
    return when {
        amount > 0L -> if (plusIfPositive) "+${AllocationEngine.formatRupiah(amount)}" else AllocationEngine.formatRupiah(amount)
        amount < 0L -> "-${AllocationEngine.formatRupiah(abs(amount))}"
        else -> AllocationEngine.formatRupiah(0L)
    }
}
