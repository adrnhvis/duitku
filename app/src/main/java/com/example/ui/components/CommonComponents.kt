package com.example.ui.components

import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AllocationEngine
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MotionTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Mengembalikan true jika pengguna mengaktifkan preferensi kurangi animasi pada perangkat.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Kartu dasar aplikasi berdesain bersih tanpa border tebal yang repetitif;
 * pemisahan blok mengandalkan kontras lembut permukaan terhadap latar kertas hangat/charcoal.
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalSemanticColors.current.cardBorder,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    animateSize: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val isReducedMotion = rememberReducedMotion()
    val borderStroke = if (borderColor != Color.Transparent) {
        BorderStroke(1.dp, borderColor)
    } else {
        null
    }
    val cardModifier = if (animateSize) {
        modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (isReducedMotion) snap() else MotionTokens.springStandard()
            )
    } else {
        modifier.fillMaxWidth()
    }
    Card(
        modifier = cardModifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun StatTile(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    helperText: String? = null,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, sem.cardBorder),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText,
                fontWeight = FontWeight.SemiBold
            )
            if (!helperText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = helperText,
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            MoneyText(
                text = value,
                color = valueColor,
                fontSize = 19.sp
            )
        }
    }
}

@Composable
fun AnimatedMoneyStatTile(
    label: String,
    amount: Long,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    helperText: String? = null,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, sem.cardBorder),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = sem.mutedText,
                fontWeight = FontWeight.SemiBold
            )
            if (!helperText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = helperText,
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            AnimatedMoneyText(
                amount = amount,
                color = valueColor,
                fontSize = 19.sp
            )
        }
    }
}

/**
 * Teks angka keuangan dengan font monospace tabular rapat tanpa pemotongan elipsis.
 */
@Composable
fun MoneyText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    letterSpacing: TextUnit = (-0.4).sp
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = LocalTextStyle.current.copy(
            fontFamily = JetBrainsMono,
            fontWeight = fontWeight,
            fontSize = fontSize,
            letterSpacing = letterSpacing,
            fontFeatureSettings = "tnum"
        ),
        softWrap = true
    )
}

/**
 * Teks angka keuangan yang berhitung halus setiap kali nilai nominal berubah,
 * aman terhadap nominal Rupiah hingga miliaran tanpa kehilangan presisi Long.
 */
@Composable
fun AnimatedMoneyText(
    amount: Long,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    letterSpacing: TextUnit = (-0.4).sp,
    animateOnFirstAppear: Boolean = false,
    formatter: (Long) -> String = { AllocationEngine.formatRupiah(it) }
) {
    val isReducedMotion = rememberReducedMotion()
    var hasInitialized by remember { mutableStateOf(false) }
    var fromAmount by remember { mutableLongStateOf(if (animateOnFirstAppear && !isReducedMotion) 0L else amount) }
    var displayedAmount by remember { mutableLongStateOf(if (animateOnFirstAppear && !isReducedMotion) 0L else amount) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(amount, isReducedMotion) {
        if (isReducedMotion) {
            fromAmount = amount
            displayedAmount = amount
            progress.snapTo(1f)
            hasInitialized = true
            return@LaunchedEffect
        }
        if (!hasInitialized && !animateOnFirstAppear) {
            hasInitialized = true
            fromAmount = amount
            displayedAmount = amount
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        hasInitialized = true
        val start = displayedAmount
        if (start == amount) {
            fromAmount = amount
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        fromAmount = start
        progress.snapTo(0f)
        val diff = amount - start
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = MotionTokens.DurationCounter,
                easing = MotionTokens.EaseSmooth
            )
        ) {
            displayedAmount = if (value >= 0.999f) {
                amount
            } else {
                start + (diff.toDouble() * value.toDouble()).roundToLong()
            }
        }
        displayedAmount = amount
    }

    MoneyText(
        text = formatter(displayedAmount),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        letterSpacing = letterSpacing
    )
}

/**
 * Indikator progres linear yang teranimasi halus dan menghormati preferensi Kurangi Animasi.
 */
@Composable
fun AnimatedBudgetProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val isReducedMotion = rememberReducedMotion()
    val clamped = progress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (isReducedMotion) {
            snap()
        } else {
            tween(durationMillis = MotionTokens.DurationCounter, easing = MotionTokens.EaseSmooth)
        },
        label = "animated_budget_progress"
    )
    LinearProgressIndicator(
        progress = { animatedProgress },
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp)),
        color = color,
        trackColor = trackColor,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {}
    )
}

/**
 * Tombol hapus ringkas berbentuk ikon tempat sampah (outline) dengan area sentuh minimal 48x48dp.
 * Warna merah hanya dipakai pada dialog konfirmasi penghapusan, bukan di kartu utama.
 */
@Composable
fun OutlineDeleteIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val sem = LocalSemanticColors.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = contentDescription,
            tint = if (enabled) sem.mutedText else sem.mutedText.copy(alpha = 0.4f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun StatusPillBadge(
    text: String,
    isSuccess: Boolean,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val bgColor = if (isSuccess) sem.successBadge else sem.dangerBadge
    val textColor = if (isSuccess) sem.onSuccessContainer else sem.onDangerContainer

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.Bold
        )
    }
}

enum class BannerTone {
    Success, Danger, Warning
}

@Composable
fun AlertBanner(
    tone: BannerTone,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val sem = LocalSemanticColors.current
    val (bg, border, fg) = when (tone) {
        BannerTone.Success -> Triple(sem.successContainer, sem.successBorder, sem.onSuccessContainer)
        BannerTone.Danger -> Triple(sem.dangerContainer, sem.dangerBorder, sem.onDangerContainer)
        BannerTone.Warning -> Triple(sem.warningContainer, sem.warningBorder, sem.onWarningContainer)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = BorderStroke(1.dp, border),
        contentColor = fg
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsoDatePickerDialog(
    initialIsoDate: String,
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val initialMillis = isoDateToUtcMillis(initialIsoDate)
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selected = state.selectedDateMillis
                    if (selected != null) {
                        onDateSelected(utcMillisToIsoDate(selected))
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("Pilih")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    ) {
        DatePicker(state = state)
    }
}

private fun isoDateToUtcMillis(isoDate: String): Long? {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        sdf.parse(isoDate)?.time
    } catch (_: Exception) {
        null
    }
}

private fun utcMillisToIsoDate(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(Date(millis))
}

@Composable
fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LocalSemanticColors.current.mutedText
        )
    }
}

@Composable
fun CardHeaderRow(
    title: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

val LocalFloatingNavBottomPadding = staticCompositionLocalOf { FloatingBottomNavTotalHeight + 24.dp }

/**
 * Padding standar halaman mengikuti grid 8dp:
 * - Kiri/kanan: 16.dp, Atas: 16.dp
 * - Bawah: tinggi bar navigasi (76.dp) + 24.dp + safe area navigationBars = 100.dp + navBottom
 */
@Composable
fun appScreenContentPadding(extraBottomPx: androidx.compose.ui.unit.Dp = 0.dp): PaddingValues {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val extraBottom = maxOf(
        LocalFloatingNavBottomPadding.current + navBottom + extraBottomPx,
        imeBottom + 16.dp
    )
    return PaddingValues(
        start = 16.dp,
        top = 18.dp,
        end = 16.dp,
        bottom = extraBottom
    )
}
