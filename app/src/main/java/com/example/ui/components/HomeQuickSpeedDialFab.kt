package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AllocationEngine
import com.example.domain.model.CashCloseDiscrepancyStatus
import com.example.domain.model.DailyCashCloseRecord
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.animatePressScale

@Composable
fun HomeQuickSpeedDialFab(
    expanded: Boolean,
    todayExpenseTotal: Long,
    todayCashClose: DailyCashCloseRecord?,
    onToggleExpanded: () -> Unit,
    onDismiss: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenQuickAi: () -> Unit,
    onOpenCashClose: () -> Unit,
    onOpenDailyNotes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()
    val fabBottomOffset = if (LocalFloatingNavBottomPadding.current > 24.dp) {
        FloatingBottomNavTotalHeight + 16.dp
    } else {
        16.dp
    }
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = tween(durationMillis = if (isReducedMotion) 0 else 180),
        label = "home_fab_rotation"
    )

    BackHandler(enabled = expanded, onBack = onDismiss)

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(if (isReducedMotion) 0 else 160)),
            exit = fadeOut(tween(if (isReducedMotion) 0 else 140))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = fabBottomOffset),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(if (isReducedMotion) 0 else 180)) +
                    slideInVertically(tween(if (isReducedMotion) 0 else 180)) { it / 4 },
                exit = fadeOut(tween(if (isReducedMotion) 0 else 140)) +
                    slideOutVertically(tween(if (isReducedMotion) 0 else 140)) { it / 4 }
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val cashCloseBadge = when (todayCashClose?.status) {
                        CashCloseDiscrepancyStatus.BALANCED -> "Kas Pas"
                        CashCloseDiscrepancyStatus.SURPLUS -> "Lebih"
                        CashCloseDiscrepancyStatus.SHORTAGE -> "Kurang"
                        null -> "Belum dicek"
                    }
                    SpeedDialActionPill(
                        label = "Catatan Harian",
                        subtitle = "Notepad & ceklis",
                        icon = Icons.Outlined.EditNote,
                        testTag = "home_fab_daily_notes",
                        onClick = {
                            onDismiss()
                            onOpenDailyNotes()
                        }
                    )
                    SpeedDialActionPill(
                        label = "Tutup Kas Hari Ini",
                        subtitle = cashCloseBadge,
                        icon = Icons.Rounded.PointOfSale,
                        testTag = "home_fab_cash_close",
                        onClick = {
                            onDismiss()
                            onOpenCashClose()
                        }
                    )
                    SpeedDialActionPill(
                        label = "Input Cepat AI",
                        subtitle = "Teks atau foto struk",
                        icon = Icons.Rounded.DocumentScanner,
                        testTag = "home_fab_quick_ai",
                        onClick = {
                            onDismiss()
                            onOpenQuickAi()
                        }
                    )
                    SpeedDialActionPill(
                        label = "Catat Pengeluaran",
                        subtitle = if (todayExpenseTotal > 0L) {
                            "Hari ini ${AllocationEngine.formatRupiah(todayExpenseTotal)}"
                        } else {
                            "Jualan atau pribadi"
                        },
                        icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                        tint = sem.warning,
                        testTag = "home_fab_add_expense",
                        onClick = {
                            onDismiss()
                            onAddExpense()
                        }
                    )
                }
            }

            ExtendedFloatingActionButton(
                onClick = onToggleExpanded,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = if (expanded) "Tutup aksi cepat" else "Buka aksi cepat",
                        modifier = Modifier.rotate(iconRotation)
                    )
                },
                text = {
                    Text(
                        text = if (expanded) "Tutup" else "Aksi Cepat",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("home_quick_fab")
            )
        }
    }
}

@Composable
private fun SpeedDialActionPill(
    label: String,
    subtitle: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, sem.cardBorder),
        shadowElevation = 6.dp,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .animatePressScale(interactionSource, isReducedMotion, 0.96f)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = tint.copy(alpha = 0.12f)
            ) {
                Box(
                    modifier = Modifier.padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
