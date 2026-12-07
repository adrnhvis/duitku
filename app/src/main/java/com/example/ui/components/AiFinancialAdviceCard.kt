package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.PersonalizedFinancialAdvice
import com.example.ui.theme.LocalSemanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface AiAdviceUiState {
    data object Idle : AiAdviceUiState
    data object Loading : AiAdviceUiState
    data class Success(val advice: PersonalizedFinancialAdvice) : AiAdviceUiState
    data class Error(
        val message: String,
        val technicalDetail: String? = null
    ) : AiAdviceUiState
}

/**
 * Kartu saran & tips keuangan harian yang dipersonalisasi oleh Gemini (Firebase AI Logic)
 * berdasarkan riwayat pengeluaran yang tersimpan di Room database.
 */
@Composable
fun AiFinancialAdviceCard(
    adviceState: AiAdviceUiState,
    expenseCount: Int,
    onRequestAdvice: () -> Unit,
    isAiConfigured: Boolean = true,
    activeAiSummary: String? = null,
    onOpenAiSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current

    SectionCard(
        modifier = modifier.testTag("ai_financial_advice_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Asisten Saran Keuangan",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Saran Keuangan Harian",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (!activeAiSummary.isNullOrBlank()) {
                        activeAiSummary
                    } else {
                        "Dipersonalisasi dari catatan pengeluaranmu"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = sem.mutedText
                )
            }
            if (onOpenAiSettings != null) {
                IconButton(
                    onClick = onOpenAiSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("advice_open_ai_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Atur Key dan Model AI",
                        tint = sem.mutedText
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (adviceState) {
            is AiAdviceUiState.Idle -> {
                if (!isAiConfigured) {
                    AlertBanner(
                        tone = BannerTone.Warning,
                        modifier = Modifier.testTag("advice_missing_ai_config_banner")
                    ) {
                        Text(
                            text = "Isi API Key, Base URL, dan pilih model terlebih dahulu agar Saran Keuangan AI dapat dijalankan.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (onOpenAiSettings != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenAiSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("advice_setup_ai_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Buka Konfigurasi AI",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (expenseCount > 0) {
                            "Tersedia $expenseCount catatan pengeluaran di perangkat. Ketuk tombol di bawah untuk mendapatkan 3 tips harian yang sesuai kondisi kasmu."
                        } else {
                            "Belum ada pengeluaran tercatat. AI tetap bisa menyusun tips awal berdasarkan target harian dan daftar posmu."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    FilledTonalButton(
                        onClick = onRequestAdvice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("request_ai_advice_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Minta Saran Hari Ini",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            is AiAdviceUiState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .testTag("ai_advice_loading"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Menganalisis data pengeluaranmu...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = sem.mutedText
                    )
                }
            }

            is AiAdviceUiState.Error -> {
                AlertBanner(
                    tone = BannerTone.Danger,
                    modifier = Modifier.testTag("ai_advice_error_banner")
                ) {
                    AiErrorDetailBlock(
                        message = adviceState.message,
                        technicalDetail = adviceState.technicalDetail,
                        detailToggleTag = "ai_advice_error_detail_toggle"
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onRequestAdvice,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("retry_ai_advice_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Coba Lagi",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (onOpenAiSettings != null) {
                        OutlinedButton(
                            onClick = onOpenAiSettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("advice_error_open_settings_button"),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Atur AI",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            is AiAdviceUiState.Success -> {
                val advice = adviceState.advice
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = advice.focusTag,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatGeneratedTime(advice.generatedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.mutedText
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = advice.headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("ai_advice_headline")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    advice.tips.forEachIndexed { idx, tip ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tip.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tip.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.mutedText
                                )
                            }
                        }
                        if (idx < advice.tips.lastIndex) {
                            HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.6f))
                        }
                    }
                }

                if (advice.nextAction.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = sem.successContainer,
                        border = BorderStroke(1.dp, sem.successBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = sem.success,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Langkah hari ini: ${advice.nextAction}",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.onSuccessContainer,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedButton(
                    onClick = onRequestAdvice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("refresh_ai_advice_button"),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Perbarui Saran",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun AiErrorDetailBlock(
    message: String,
    technicalDetail: String?,
    detailToggleTag: String = "ai_error_detail_toggle"
) {
    val sem = LocalSemanticColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium
        )
        if (!technicalDetail.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 4.dp)
                    .testTag(detailToggleTag),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (expanded) "Sembunyikan Detail Penyebab" else "Lihat Detail Penyebab",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = sem.danger
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Tutup detail penyebab error" else "Buka detail penyebab error",
                    tint = sem.danger,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, sem.danger.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = technicalDetail,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

private fun formatGeneratedTime(millis: Long): String {
    return try {
        val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID"))
        "Diperbarui ${fmt.format(Date(millis))}"
    } catch (_: Exception) {
        "Baru saja"
    }
}
