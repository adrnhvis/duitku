package com.example.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import kotlinx.coroutines.launch

/**
 * Penyimpanan lokal status onboarding agar overlay panduan hanya muncul otomatis
 * saat pengguna baru membuka aplikasi pertama kali (terpisah dari ekspor cadangan).
 */
interface OnboardingStorage {
    fun hasSeenOnboarding(): Boolean
    fun markOnboardingSeen()
    fun resetOnboardingSeen()
}

class AndroidOnboardingStorage(context: Context) : OnboardingStorage {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun hasSeenOnboarding(): Boolean = prefs.getBoolean(KEY_SEEN_ONBOARDING, false)

    override fun markOnboardingSeen() {
        prefs.edit().putBoolean(KEY_SEEN_ONBOARDING, true).apply()
    }

    override fun resetOnboardingSeen() {
        prefs.edit().putBoolean(KEY_SEEN_ONBOARDING, false).apply()
    }

    companion object {
        private const val PREFS_NAME = "atur_duit_ui_prefs"
        private const val KEY_SEEN_ONBOARDING = "has_seen_onboarding"
    }
}

class InMemoryOnboardingStorage(initialSeen: Boolean = false) : OnboardingStorage {
    private var seen = initialSeen
    override fun hasSeenOnboarding(): Boolean = seen
    override fun markOnboardingSeen() {
        seen = true
    }

    override fun resetOnboardingSeen() {
        seen = false
    }
}

private data class OnboardingStepSpec(
    val badge: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

private val onboardingSteps = listOf(
    OnboardingStepSpec(
        badge = "Langkah 1 dari 3",
        title = "Bagi Otomatis Sesuai Prioritas",
        description = "Cukup masukkan pendapatan hari ini di Beranda. Uang langsung dibagi ke pos harian mulai dari Prioritas 1 ke bawah hingga target harian masing-masing terpenuhi.",
        icon = Icons.Rounded.FormatListNumbered
    ),
    OnboardingStepSpec(
        badge = "Langkah 2 dari 3",
        title = "Jika Pendapatan Kurang atau Lebih",
        description = "Saat pendapatan belum cukup, pos yang kurang otomatis mencatat kekurangan untuk ditutup di hari berikutnya. Jika berlebih, sisa uang masuk ke Dana Penyangga & Jajan sesuai pembagian.",
        icon = Icons.Rounded.AutoGraph
    ),
    OnboardingStepSpec(
        badge = "Langkah 3 dari 3",
        title = "Pantau Pos, Pengeluaran & Tugas",
        description = "Catat pemakaian uang di menu Pos, pantau Pengeluaran & Tugas harian di bar bawah, serta buka Hutang & Piutang atau Pengaturan lewat menu di kiri atas.",
        icon = Icons.Rounded.AccountBalanceWallet
    )
)

/**
 * Overlay onboarding tipis dan ringkas di atas layar Beranda untuk pengguna baru.
 */
@Composable
fun OnboardingOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = true) {
        onDismiss()
    }

    val sem = LocalSemanticColors.current
    val pagerState = rememberPagerState(pageCount = { onboardingSteps.size })
    val scope = rememberCoroutineScope()
    val currentPage = pagerState.currentPage
    val isLastPage = currentPage == onboardingSteps.lastIndex

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.54f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { /* Mencegah sentuhan tembus ke layar belakang */ }
            )
            .safeDrawingPadding()
            .padding(horizontal = 18.dp, vertical = 20.dp)
            .testTag("onboarding_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 14.dp,
            border = BorderStroke(1.dp, sem.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                // Header tipis: badge langkah + tombol Lewati / Tutup
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = onboardingSteps[currentPage].badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isLastPage) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("onboarding_skip_button")
                            ) {
                                Text("Lewati", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("onboarding_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Tutup panduan",
                                    tint = sem.mutedText
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { pageIndex ->
                    val step = onboardingSteps[pageIndex]
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = step.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = step.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.mutedText,
                            textAlign = TextAlign.Center,
                            lineHeight = 19.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Kartu ilustrasi visual ringkas per langkah
                        when (pageIndex) {
                            0 -> StepOneMiniFlowCard()
                            1 -> StepTwoShortfallSurplusCard()
                            else -> StepThreeWorkspaceCard()
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Indikator titik halaman
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(onboardingSteps.size) { idx ->
                        val active = idx == currentPage
                        val width by animateDpAsState(
                            targetValue = if (active) 22.dp else 7.dp,
                            label = "onboarding_dot_width"
                        )
                        val dotColor by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                sem.cardBorder
                            },
                            label = "onboarding_dot_color"
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(7.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Tombol aksi bawah
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage((currentPage - 1).coerceAtLeast(0))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_prev_button"),
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Kembali")
                        }
                    }

                    Button(
                        onClick = {
                            if (isLastPage) {
                                onDismiss()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(currentPage + 1)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(if (currentPage > 0) 1.35f else 1f)
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_next_button"),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = if (isLastPage) "Mulai Catat" else "Lanjut",
                            fontWeight = FontWeight.Bold
                        )
                        if (!isLastPage) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepOneMiniFlowCard() {
    val sem = LocalSemanticColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, sem.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Contoh: Masuk Rp 20.000",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Target Rp 35.000",
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
            }
            MiniPriorityRow("1. Angsuran rumah", "Terisi Rp 10.000", isFull = true)
            MiniPriorityRow("2. Simpanan bulanan", "Terisi Rp 5.000", isFull = true)
            MiniPriorityRow("3. Paket bulanan", "Terisi Rp 5.000", isFull = true)
            MiniPriorityRow("4–6. Pos berikutnya", "Catat kurang Rp 15.000", isFull = false)
        }
    }
}

@Composable
private fun MiniPriorityRow(
    label: String,
    amountLabel: String,
    isFull: Boolean
) {
    val sem = LocalSemanticColors.current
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
                imageVector = if (isFull) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.TrendingDown,
                contentDescription = null,
                tint = if (isFull) sem.success else sem.warning,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = amountLabel,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMono,
            color = if (isFull) sem.success else sem.warning,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun StepTwoShortfallSurplusCard() {
    val sem = LocalSemanticColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = sem.warningContainer,
            border = BorderStroke(1.dp, sem.warningBorder)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.TrendingDown,
                    contentDescription = null,
                    tint = sem.warning,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Saat Kurang (< Target)",
                        style = MaterialTheme.typography.labelLarge,
                        color = sem.onWarningContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Prioritas utama tetap diamankan; selisihnya disimpan sebagai kekurangan pos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.onWarningContainer
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            color = sem.successContainer,
            border = BorderStroke(1.dp, sem.successBorder)
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Savings,
                    contentDescription = null,
                    tint = sem.success,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Saat Lebih (>= Target)",
                        style = MaterialTheme.typography.labelLarge,
                        color = sem.onSuccessContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Kekurangan pos dilunasi otomatis, lalu sisa dibagi ke Dana Penyangga & Jajan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.onSuccessContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun StepThreeWorkspaceCard() {
    val sem = LocalSemanticColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, sem.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Pos: catat saat uang pos dipakai.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Tugas & Hutang/Piutang: pantau jadwal serta cicilan.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = sem.success,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Data tersimpan otomatis & offline di HP Anda.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
