package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.viewmodel.AppTab

/**
 * Spesifikasi 5 tab utama navigasi bawah: Beranda | Pos | Pengeluaran | Tugas | Laporan.
 * Fitur yang jarang dipakai (Hutang & Piutang, Pengaturan) diakses lewat Sidebar.
 */
data class NavItemSpec(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

val appNavItems = listOf(
    NavItemSpec(AppTab.Home, "Beranda", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavItemSpec(AppTab.Positions, "Pos", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_positions"),
    NavItemSpec(AppTab.Expenses, "Pengeluaran", Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_expenses"),
    NavItemSpec(AppTab.Tasks, "Tugas", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle, "nav_tasks"),
    NavItemSpec(AppTab.Reports, "Laporan", Icons.Rounded.BarChart, Icons.Outlined.BarChart, "nav_reports")
)

private val IosBadgeRed = Color(0xFFFF3B30)
private val IosEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

val FloatingBottomNavPillHeight = 64.dp
val FloatingBottomNavBottomMargin = 12.dp
val FloatingBottomNavTotalHeight = FloatingBottomNavPillHeight + FloatingBottomNavBottomMargin

/**
 * Komponen Floating Bottom Navigation bergaya glassmorphism dengan 5 tab utama.
 * - Label selalu tampil di setiap tab.
 * - Latar kurang tembus pandang (opasitas ~0.90) agar teks di belakangnya tidak terbaca.
 * - Area sentuh minimal 48x48dp di setiap tab.
 * - Badge merah (#FF3B30) di tab Tugas untuk tugas/deadline terlambat atau hari ini (sembunyi jika 0).
 */
@Composable
fun FloatingGlassBottomNav(
    items: List<NavItemSpec>,
    activeTab: AppTab,
    taskBadgeCount: Int,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val isDarkTheme = LocalIsDarkTheme.current
    val accentColor = MaterialTheme.colorScheme.primary
    val isReducedMotion = rememberReducedMotion()

    val pillShape = RoundedCornerShape(30.dp)
    val glassFillColor = if (isDarkTheme) {
        Color(0xFF111827).copy(alpha = 0.94f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.95f)
    }
    val outerHairlineColor = if (isDarkTheme) {
        Color(0xFF94A3B8).copy(alpha = 0.18f)
    } else {
        Color(0xFF0F172A).copy(alpha = 0.09f)
    }
    val innerRimColor = if (isDarkTheme) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.65f)
    }
    val specularBrush = Brush.verticalGradient(
        colors = if (isDarkTheme) {
            listOf(Color.White.copy(alpha = 0.05f), Color.Transparent)
        } else {
            listOf(Color.White.copy(alpha = 0.35f), Color(0xFFF8FAFC).copy(alpha = 0.12f))
        }
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 12.dp, end = 12.dp, bottom = FloatingBottomNavBottomMargin),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(FloatingBottomNavPillHeight)
                .shadow(
                    elevation = 14.dp,
                    shape = pillShape,
                    ambientColor = Color(0xFF0F172A).copy(alpha = 0.10f),
                    spotColor = Color(0xFF0F172A).copy(alpha = 0.12f)
                )
                .clip(pillShape)
                .background(glassFillColor)
                .background(specularBrush)
                .border(width = 1.dp, color = outerHairlineColor, shape = pillShape)
                .padding(1.dp)
                .border(width = 1.dp, color = innerRimColor, shape = RoundedCornerShape(29.dp))
                .testTag("floating_bottom_nav")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 2.dp)
            ) {
                val slotWidth = maxWidth / items.size.coerceAtLeast(1)
                val activeIndex = items.indexOfFirst { it.tab == activeTab }.coerceAtLeast(0)

                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * activeIndex,
                    animationSpec = if (isReducedMotion) {
                        snap()
                    } else {
                        tween(durationMillis = 220, easing = IosEase)
                    },
                    label = "floating_nav_indicator_offset"
                )

                // Kapsul indikator geser di belakang tab aktif
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(accentColor.copy(alpha = if (isDarkTheme) 0.15f else 0.09f))
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEach { item ->
                        val isSelected = item.tab == activeTab
                        val badgeCount = if (item.tab == AppTab.Tasks) taskBadgeCount else 0

                        FloatingNavTabItem(
                            item = item,
                            selected = isSelected,
                            badgeCount = badgeCount,
                            accentColor = accentColor,
                            isReducedMotion = isReducedMotion,
                            onClick = {
                                if (!isSelected) {
                                    runCatching {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    }
                                    onSelectTab(item.tab)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavTabItem(
    item: NavItemSpec,
    selected: Boolean,
    badgeCount: Int,
    accentColor: Color,
    isReducedMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !isReducedMotion) 0.92f else 1f,
        animationSpec = if (isReducedMotion) {
            snap()
        } else {
            spring(dampingRatio = 0.65f, stiffness = 500f)
        },
        label = "nav_item_press_scale"
    )

    val inactiveTint = if (LocalIsDarkTheme.current) Color(0xFF94A3B8) else Color(0xFF64748B)
    val itemTint by animateColorAsState(
        targetValue = if (selected) accentColor else inactiveTint,
        animationSpec = if (isReducedMotion) {
            snap()
        } else {
            tween(durationMillis = 220, easing = IosEase)
        },
        label = "nav_item_tint"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                this.selected = selected
                contentDescription = if (badgeCount > 0) {
                    "${item.label}, $badgeCount tugas perlu perhatian"
                } else {
                    item.label
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(item.testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .padding(horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center
            ) {
                SfSymbolTabIcon(
                    tab = item.tab,
                    filled = selected,
                    tint = itemTint,
                    modifier = Modifier.size(22.dp)
                )

                if (badgeCount > 0) {
                    val badgeText = if (badgeCount > 99) "99+" else badgeCount.toString()
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 8.dp, y = (-4).dp)
                            .defaultMinSize(minWidth = 17.dp, minHeight = 17.dp)
                            .clip(CircleShape)
                            .background(IosBadgeRed)
                            .border(1.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                            .testTag("nav_tasks_badge"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = badgeText,
                            color = Color.White,
                            fontSize = 10.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = item.label,
                color = itemTint,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Ikon vektor kustom bergaya iOS SF Symbols berukuran konsisten untuk 5 tab utama.
 */
@Composable
private fun SfSymbolTabIcon(
    tab: AppTab,
    filled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        val u = size.minDimension / 24f
        val strokeWidth = 1.75.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (tab) {
            AppTab.Home -> {
                if (filled) {
                    val housePath = Path().apply {
                        fillType = PathFillType.EvenOdd
                        moveTo(12f * u, 3.3f * u)
                        lineTo(3.5f * u, 10.6f * u)
                        lineTo(5.6f * u, 10.6f * u)
                        lineTo(5.6f * u, 19.3f * u)
                        quadraticTo(5.6f * u, 20.5f * u, 6.8f * u, 20.5f * u)
                        lineTo(17.2f * u, 20.5f * u)
                        quadraticTo(18.4f * u, 20.5f * u, 18.4f * u, 19.3f * u)
                        lineTo(18.4f * u, 10.6f * u)
                        lineTo(20.5f * u, 10.6f * u)
                        close()
                        addRoundRect(
                            RoundRect(
                                left = 9.9f * u,
                                top = 13.6f * u,
                                right = 14.1f * u,
                                bottom = 20.5f * u,
                                topLeftCornerRadius = CornerRadius(2f * u),
                                topRightCornerRadius = CornerRadius(2f * u)
                            )
                        )
                    }
                    drawPath(housePath, color = tint)
                } else {
                    val roof = Path().apply {
                        moveTo(3.4f * u, 10.6f * u)
                        lineTo(12f * u, 3.6f * u)
                        lineTo(20.6f * u, 10.6f * u)
                    }
                    drawPath(roof, color = tint, style = stroke)

                    val body = Path().apply {
                        moveTo(5.8f * u, 9.8f * u)
                        lineTo(5.8f * u, 18.8f * u)
                        quadraticTo(5.8f * u, 20.2f * u, 7.2f * u, 20.2f * u)
                        lineTo(16.8f * u, 20.2f * u)
                        quadraticTo(18.2f * u, 20.2f * u, 18.2f * u, 18.8f * u)
                        lineTo(18.2f * u, 9.8f * u)
                    }
                    drawPath(body, color = tint, style = stroke)

                    val door = Path().apply {
                        moveTo(10f * u, 20.2f * u)
                        lineTo(10f * u, 14.8f * u)
                        quadraticTo(10f * u, 13.6f * u, 11.2f * u, 13.6f * u)
                        lineTo(12.8f * u, 13.6f * u)
                        quadraticTo(14f * u, 13.6f * u, 14f * u, 14.8f * u)
                        lineTo(14f * u, 20.2f * u)
                    }
                    drawPath(door, color = tint, style = stroke)
                }
            }

            AppTab.Positions -> {
                if (filled) {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(4.8f * u, 4.2f * u),
                        size = Size(13f * u, 4.2f * u),
                        cornerRadius = CornerRadius(2f * u)
                    )
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(3.2f * u, 6.8f * u),
                        size = Size(17.6f * u, 13f * u),
                        cornerRadius = CornerRadius(3.2f * u)
                    )
                    drawRoundRect(
                        color = Color.Black,
                        topLeft = Offset(14.8f * u, 11f * u),
                        size = Size(6.4f * u, 4.4f * u),
                        cornerRadius = CornerRadius(2.2f * u),
                        blendMode = BlendMode.Clear
                    )
                    drawCircle(
                        color = tint,
                        radius = 1.15f * u,
                        center = Offset(17.2f * u, 13.2f * u)
                    )
                } else {
                    val topCard = Path().apply {
                        moveTo(5.4f * u, 6.8f * u)
                        lineTo(5.4f * u, 5.4f * u)
                        quadraticTo(5.4f * u, 4.3f * u, 6.5f * u, 4.3f * u)
                        lineTo(17.2f * u, 4.3f * u)
                    }
                    drawPath(topCard, color = tint, style = stroke)

                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(3.4f * u, 6.8f * u),
                        size = Size(17.2f * u, 12.8f * u),
                        cornerRadius = CornerRadius(3f * u),
                        style = stroke
                    )
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(15.2f * u, 11.2f * u),
                        size = Size(5.4f * u, 4f * u),
                        cornerRadius = CornerRadius(2f * u),
                        style = stroke
                    )
                    drawCircle(
                        color = tint,
                        radius = 0.95f * u,
                        center = Offset(17.2f * u, 13.2f * u)
                    )
                }
            }

            AppTab.Expenses -> {
                val receiptPath = Path().apply {
                    moveTo(5.2f * u, 4.2f * u)
                    lineTo(18.8f * u, 4.2f * u)
                    lineTo(18.8f * u, 19.6f * u)
                    lineTo(16.2f * u, 18.0f * u)
                    lineTo(13.6f * u, 19.6f * u)
                    lineTo(12.0f * u, 18.2f * u)
                    lineTo(10.4f * u, 19.6f * u)
                    lineTo(7.8f * u, 18.0f * u)
                    lineTo(5.2f * u, 19.6f * u)
                    close()
                }
                if (filled) {
                    drawPath(receiptPath, color = tint)
                    drawLine(
                        color = Color.Black,
                        start = Offset(8.2f * u, 8.8f * u),
                        end = Offset(15.8f * u, 8.8f * u),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                        blendMode = BlendMode.Clear
                    )
                    drawLine(
                        color = Color.Black,
                        start = Offset(8.2f * u, 12.4f * u),
                        end = Offset(14.2f * u, 12.4f * u),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round,
                        blendMode = BlendMode.Clear
                    )
                } else {
                    drawPath(receiptPath, color = tint, style = stroke)
                    drawLine(
                        color = tint,
                        start = Offset(8.2f * u, 8.8f * u),
                        end = Offset(15.8f * u, 8.8f * u),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = tint,
                        start = Offset(8.2f * u, 12.4f * u),
                        end = Offset(14.2f * u, 12.4f * u),
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                }
            }

            AppTab.Tasks -> {
                if (filled) {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(4f * u, 4f * u),
                        size = Size(16f * u, 16f * u),
                        cornerRadius = CornerRadius(4.2f * u)
                    )
                    val checkPath = Path().apply {
                        moveTo(8.2f * u, 12.2f * u)
                        lineTo(10.8f * u, 14.8f * u)
                        lineTo(16.0f * u, 9.2f * u)
                    }
                    drawPath(
                        checkPath,
                        color = Color.Black,
                        style = stroke,
                        blendMode = BlendMode.Clear
                    )
                } else {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(4f * u, 4f * u),
                        size = Size(16f * u, 16f * u),
                        cornerRadius = CornerRadius(4.2f * u),
                        style = stroke
                    )
                    val checkPath = Path().apply {
                        moveTo(8.2f * u, 12.2f * u)
                        lineTo(10.8f * u, 14.8f * u)
                        lineTo(16.0f * u, 9.2f * u)
                    }
                    drawPath(checkPath, color = tint, style = stroke)
                }
            }

            AppTab.Reports -> {
                val barStyle = if (filled) null else stroke
                val bars = listOf(
                    Rect(4f * u, 11.2f * u, 7.8f * u, 19.6f * u),
                    Rect(10.1f * u, 4.8f * u, 13.9f * u, 19.6f * u),
                    Rect(16.2f * u, 8.4f * u, 20f * u, 19.6f * u)
                )
                bars.forEach { rect ->
                    if (barStyle == null) {
                        drawRoundRect(
                            color = tint,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(1.6f * u)
                        )
                    } else {
                        drawRoundRect(
                            color = tint,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(1.6f * u),
                            style = barStyle
                        )
                    }
                }
            }
        }
    }
}
