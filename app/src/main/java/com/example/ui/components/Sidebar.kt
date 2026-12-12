package com.example.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.SettingsSection
import kotlin.math.roundToInt

private val SidebarRedBadge = Color(0xFFFF3B30)
private val SidebarEasing = CubicBezierEasing(0.25f, 0.8f, 0.25f, 1f)

/**
 * Sidebar drawer dari kiri layar:
 * - Dibuka HANYA melalui tombol menu hamburger di header halaman utama (tanpa geser tepi layar).
 * - Lebar 80% layar (maksimal 320.dp), latar solid sesuai tema, dan overlay gelap 40%.
 * - Dapat ditutup dengan 4 cara: ketuk overlay, geser drawer ke kiri, tombol kembali Android,
 *   atau memilih salah satu menu. Animasi 250ms (menghormati preferensi kurangi animasi).
 * - Selalu dirender di bawah LockScreenOverlay dan tidak dapat dibuka saat aplikasi terkunci.
 */
@Composable
fun Sidebar(
    isOpen: Boolean,
    currentDestination: AppDestination,
    hasUrgentDebtOrReceivable: Boolean,
    hasAvailableUpdate: Boolean = false,
    onClose: () -> Unit,
    onSelectDestination: (AppDestination) -> Unit,
    onOpenCashClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isReducedMotion = rememberReducedMotion()
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }

    val openFraction by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = if (isReducedMotion) {
            snap()
        } else {
            tween(durationMillis = 250, easing = SidebarEasing)
        },
        label = "sidebar_open_fraction"
    )

    LaunchedEffect(isOpen, openFraction) {
        if (isOpen || openFraction <= 0.001f) {
            dragOffsetPx = 0f
        }
    }

    // Saat tertutup penuh, jangan tahan sentuhan atau tepi layar agar gestur kembali Android tetap lancar
    if (!isOpen && openFraction <= 0.001f) {
        return
    }

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("app_sidebar_root")
    ) {
        val drawerWidthDp = minOf(maxWidth * 0.80f, 320.dp)
        val drawerWidthPx = with(density) { drawerWidthDp.toPx() }.coerceAtLeast(1f)
        val baseOffsetPx = -drawerWidthPx * (1f - openFraction)
        val effectiveOffsetPx = (baseOffsetPx + dragOffsetPx).coerceIn(-drawerWidthPx, 0f)
        val visibleRatio = (1f + (effectiveOffsetPx / drawerWidthPx)).coerceIn(0f, 1f)

        // Overlay gelap 40% di belakang drawer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.40f * visibleRatio))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = isOpen,
                    onClick = onClose
                )
                .testTag("sidebar_scrim_overlay")
        )

        // Panel drawer solid sesuai tema; hanya merespons geser ke kiri saat drawer terbuka
        Surface(
            modifier = Modifier
                .width(drawerWidthDp)
                .fillMaxHeight()
                .offset { IntOffset(effectiveOffsetPx.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = isOpen,
                    state = rememberDraggableState { delta ->
                        dragOffsetPx = (dragOffsetPx + delta).coerceIn(-drawerWidthPx, 0f)
                    },
                    onDragStopped = { velocity ->
                        val shouldClose = dragOffsetPx < -drawerWidthPx * 0.25f || velocity < -600f
                        if (shouldClose) {
                            onClose()
                        } else {
                            dragOffsetPx = 0f
                        }
                    }
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* Menahan ketukan di dalam panel agar tidak menembus scrim */ }
                )
                .testTag("sidebar_drawer_panel"),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 12.dp
        ) {
            SidebarContent(
                currentDestination = currentDestination,
                hasUrgentDebtOrReceivable = hasUrgentDebtOrReceivable,
                hasAvailableUpdate = hasAvailableUpdate,
                onSelectDestination = onSelectDestination,
                onOpenCashClose = onOpenCashClose
            )
        }
    }
}

@Composable
private fun SidebarContent(
    currentDestination: AppDestination,
    hasUrgentDebtOrReceivable: Boolean,
    hasAvailableUpdate: Boolean,
    onSelectDestination: (AppDestination) -> Unit,
    onOpenCashClose: () -> Unit
) {
    val sem = LocalSemanticColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp)
    ) {
        // Header: nama aplikasi "Atur Duit Harian"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountBalanceWallet,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Atur Duit Harian",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("sidebar_app_name")
                )
                Text(
                    text = "Catatan & Pembagian Keuangan",
                    style = MaterialTheme.typography.labelSmall,
                    color = sem.mutedText
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = sem.cardBorder.copy(alpha = 0.8f))
        Spacer(modifier = Modifier.height(14.dp))

        // Kelompok 1: Keuangan
        SidebarSectionLabel(text = "Keuangan")
        Spacer(modifier = Modifier.height(4.dp))
        SidebarMenuItem(
            label = "Hutang & Piutang",
            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
            selected = currentDestination == AppDestination.DebtsReceivables,
            showRedDot = hasUrgentDebtOrReceivable,
            testTag = "sidebar_item_debts",
            onClick = { onSelectDestination(AppDestination.DebtsReceivables) }
        )
        SidebarMenuItem(
            label = "Input Cepat AI",
            icon = Icons.Outlined.DocumentScanner,
            selected = currentDestination == AppDestination.QuickExpenseAi,
            showRedDot = false,
            testTag = "sidebar_item_quick_ai",
            onClick = { onSelectDestination(AppDestination.QuickExpenseAi) }
        )
        SidebarMenuItem(
            label = "Catatan Harian",
            icon = Icons.Outlined.EditNote,
            selected = currentDestination == AppDestination.DailyNotes,
            showRedDot = false,
            testTag = "sidebar_item_daily_notes",
            onClick = { onSelectDestination(AppDestination.DailyNotes) }
        )
        SidebarMenuItem(
            label = "Tutup Kas Harian",
            icon = Icons.Outlined.PointOfSale,
            selected = false,
            showRedDot = false,
            testTag = "sidebar_item_cash_close",
            onClick = onOpenCashClose
        )

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = sem.cardBorder.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Kelompok 2: Pengaturan
        SidebarSectionLabel(text = "Pengaturan")
        Spacer(modifier = Modifier.height(4.dp))

        val settingsItems = listOf(
            Triple(SettingsSection.Appearance, Icons.Outlined.Palette, "sidebar_item_appearance"),
            Triple(SettingsSection.AiConfig, Icons.Outlined.AutoAwesome, "sidebar_item_ai_config"),
            Triple(SettingsSection.Finance, Icons.Outlined.AccountBalanceWallet, "sidebar_item_finance"),
            Triple(SettingsSection.Categories, Icons.Outlined.Category, "sidebar_item_categories"),
            Triple(SettingsSection.Notifications, Icons.Outlined.NotificationsActive, "sidebar_item_notifications"),
            Triple(SettingsSection.Widgets, Icons.Outlined.Widgets, "sidebar_item_widgets"),
            Triple(SettingsSection.Security, Icons.Outlined.Lock, "sidebar_item_security"),
            Triple(SettingsSection.Backup, Icons.Outlined.Backup, "sidebar_item_backup"),
            Triple(SettingsSection.AppUpdate, Icons.Outlined.SystemUpdate, "sidebar_item_app_update"),
            Triple(SettingsSection.Advanced, Icons.Outlined.Science, "sidebar_item_advanced")
        )

        settingsItems.forEach { (section, icon, tag) ->
            val dest = AppDestination.Settings(section)
            val showDot = section == SettingsSection.AppUpdate && hasAvailableUpdate
            SidebarMenuItem(
                label = section.title,
                icon = icon,
                selected = currentDestination == dest,
                showRedDot = showDot,
                testTag = tag,
                onClick = { onSelectDestination(dest) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = sem.cardBorder.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(14.dp))

        // Kelompok 3: Bantuan
        SidebarSectionLabel(text = "Bantuan")
        Spacer(modifier = Modifier.height(4.dp))
        SidebarMenuItem(
            label = "Panduan Penggunaan",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            selected = currentDestination == AppDestination.AppGuide,
            showRedDot = false,
            testTag = "sidebar_item_app_guide",
            onClick = { onSelectDestination(AppDestination.AppGuide) }
        )
    }
}

@Composable
private fun SidebarSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = LocalSemanticColors.current.mutedText,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
    )
}

@Composable
private fun SidebarMenuItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    showRedDot: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fgColor = if (selected) accent else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else LocalSemanticColors.current.mutedText,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = fgColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
        if (showRedDot) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(SidebarRedBadge)
                    .testTag("${testTag}_red_dot")
            )
        }
    }
}
