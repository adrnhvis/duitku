package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.DailyExpenseMonthSummary
import com.example.ui.theme.LocalSemanticColors

/**
 * Komponen ringkasan bulanan Catatan Pengeluaran Harian:
 * - Total pengeluaran bulan ini
 * - Rincian per jenis (Pribadi, Jualan, Pos)
 * - Rata-rata per HARI yang memiliki catatan (bukan per entri)
 * - Rincian per kategori berupa bar horizontal dengan persentase
 * - Baris informasi netral pembanding pengeluaran Pribadi dengan Jajan terkumpul bulan ini
 */
@Composable
fun ExpenseSummary(
    summary: DailyExpenseMonthSummary,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard(modifier = Modifier.testTag("expense_month_summary_card")) {
            Text(
                text = "Ringkasan ${AllocationEngine.formatIndonesianMonth(summary.monthIso)}",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total Pengeluaran",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(summary.totalAmount),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 24.sp
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (summary.activeDayCount > 0) {
                            "Rata-rata/hari (${summary.activeDayCount} hari)"
                        } else {
                            "Rata-rata per hari"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.mutedText
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    MoneyText(
                        text = AllocationEngine.formatRupiah(summary.averagePerActiveDay),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 17.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(12.dp))

            // Rincian per jenis: Pribadi, Jualan, Pos
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TypeStatColumn(
                    label = "Pribadi",
                    amount = summary.pribadiTotal,
                    modifier = Modifier.weight(1f)
                )
                TypeStatColumn(
                    label = "Jualan",
                    amount = summary.jualanTotal,
                    modifier = Modifier.weight(1f)
                )
                TypeStatColumn(
                    label = "Pos",
                    amount = summary.posTotal,
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.categoryBreakdown.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Rincian per Kategori",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    summary.categoryBreakdown.forEach { item ->
                        val fraction = (item.percent / 100.0).toFloat().coerceIn(0f, 1f)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.namaKategori,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${AllocationEngine.formatRupiah(item.totalAmount)} (${AllocationEngine.formatPercent(item.percent)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Satu baris informasi netral (bukan peringatan): hanya membaca jenis Pribadi dan data Jajan
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("expense_pribadi_jajan_info"),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, sem.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = sem.mutedText,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Pengeluaran pribadi bulan ini ${AllocationEngine.formatRupiah(summary.pribadiTotal)}, Jajan terkumpul bulan ini ${AllocationEngine.formatRupiah(summary.monthlyJajanCollected)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun TypeStatColumn(
    label: String,
    amount: Long,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = sem.mutedText
        )
        Spacer(modifier = Modifier.height(2.dp))
        MoneyText(
            text = AllocationEngine.formatRupiah(amount),
            fontSize = 14.sp
        )
    }
}
