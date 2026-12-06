package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.domain.model.CategoryBudgetStatus
import com.example.domain.model.CategoryLimitAlertTone
import com.example.ui.theme.LocalSemanticColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Banner ringkas peringatan dini di bagian atas daftar pengeluaran jika ada kategori
 * yang sudah mencapai 80% atau melewati batas pengeluaran.
 */
@Composable
fun CategoryLimitEarlyWarningBanner(
    statuses: List<CategoryBudgetStatus>,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alerts = statuses.filter { it.tone != CategoryLimitAlertTone.SAFE }
    if (alerts.isEmpty()) return

    val exceededCount = alerts.count { it.tone == CategoryLimitAlertTone.EXCEEDED }
    val warningCount = alerts.count { it.tone == CategoryLimitAlertTone.WARNING }
    val topAlert = alerts.first()
    val bannerTone = if (exceededCount > 0) BannerTone.Danger else BannerTone.Warning

    val headline = when {
        exceededCount > 0 && warningCount > 0 ->
            "$exceededCount kategori lewat batas, $warningCount mendekati batas"
        exceededCount == 1 ->
            "Kategori ${topAlert.category.nama} melewati batas (${AllocationEngine.formatRupiah(abs(topAlert.remainingAmount))})"
        exceededCount > 1 ->
            "$exceededCount kategori melewati batas pengeluaran"
        warningCount == 1 ->
            "Kategori ${topAlert.category.nama} mencapai ${topAlert.progressPercent.roundToInt()}% batas"
        else ->
            "$warningCount kategori mendekati batas pengeluaran"
    }

    val detail = "${topAlert.category.nama} (${topAlert.period.label}): ${AllocationEngine.formatRupiah(topAlert.spentAmount)} / ${AllocationEngine.formatRupiah(topAlert.limitAmount)}"

    AlertBanner(
        tone = bannerTone,
        modifier = modifier.testTag("category_limit_early_warning_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text("Atur", fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Kartu pemantau seluruh batas pengeluaran kategori (Harian & Bulanan) beserta progres bar
 * dan indikator status Aman (<80%), Mendekati (80–99%), atau Terlampaui (>=100%).
 */
@Composable
fun CategoryBudgetMonitorCard(
    statuses: List<CategoryBudgetStatus>,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current

    SectionCard(modifier = modifier.testTag("category_budget_monitor_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Batas Pengeluaran Kategori",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (statuses.isEmpty()) {
                        "Pasang batas harian atau bulanan per kategori untuk peringatan dini."
                    } else {
                        "${statuses.size} kategori dipantau"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("open_category_limits_button"),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (statuses.isEmpty()) "Pasang Batas" else "Atur",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        if (statuses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                statuses.forEachIndexed { idx, status ->
                    CategoryBudgetStatusRow(status = status)
                    if (idx < statuses.lastIndex) {
                        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.45f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryBudgetStatusRow(status: CategoryBudgetStatus) {
    val sem = LocalSemanticColors.current
    val (barColor, badgeBg, badgeFg, statusText) = when (status.tone) {
        CategoryLimitAlertTone.EXCEEDED -> QuadTone(
            bar = sem.danger,
            badgeBg = sem.dangerBadge,
            badgeFg = sem.onDangerContainer,
            label = "Lewat ${AllocationEngine.formatRupiah(abs(status.remainingAmount))}"
        )
        CategoryLimitAlertTone.WARNING -> QuadTone(
            bar = sem.warning,
            badgeBg = sem.warningContainer,
            badgeFg = sem.onWarningContainer,
            label = "Sisa ${AllocationEngine.formatRupiah(status.remainingAmount)}"
        )
        CategoryLimitAlertTone.SAFE -> QuadTone(
            bar = MaterialTheme.colorScheme.primary,
            badgeBg = MaterialTheme.colorScheme.surfaceVariant,
            badgeFg = sem.mutedText,
            label = "Sisa ${AllocationEngine.formatRupiah(status.remainingAmount)}"
        )
    }

    val fraction = (status.progressPercent / 100.0).toFloat().coerceIn(0f, 1f)
    val percentInt = status.progressPercent.roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("category_budget_status_${status.category.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = status.category.nama,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, sem.cardBorder)
                ) {
                    Text(
                        text = "${status.period.label} • ${status.referenceLabel}",
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = sem.mutedText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "$percentInt%",
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeFg,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        AnimatedBudgetProgressBar(
            progress = fraction,
            color = barColor
        )

        Spacer(modifier = Modifier.height(5.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${AllocationEngine.formatRupiah(status.spentAmount)} / ${AllocationEngine.formatRupiah(status.limitAmount)}",
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = when (status.tone) {
                    CategoryLimitAlertTone.EXCEEDED -> sem.danger
                    CategoryLimitAlertTone.WARNING -> sem.warning
                    CategoryLimitAlertTone.SAFE -> sem.success
                },
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private data class QuadTone(
    val bar: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    val label: String
)
