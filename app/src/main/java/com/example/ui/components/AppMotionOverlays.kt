package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MotionTokens

/**
 * Layar pembuka bermerek singkat saat aplikasi pertama kali dijalankan.
 * Menghormati preferensi Kurangi Animasi dan menyatu halus ke layar kunci atau Beranda.
 */
@Composable
fun AppLaunchIntroOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val isReducedMotion = rememberReducedMotion()
    val isDark = LocalIsDarkTheme.current
    val sem = LocalSemanticColors.current

    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = if (isReducedMotion) {
            fadeOut(snap())
        } else {
            fadeOut(MotionTokens.tweenSmooth(240)) +
                scaleOut(
                    targetScale = 1.04f,
                    animationSpec = MotionTokens.tweenSmooth(240)
                )
        },
        modifier = modifier
    ) {
        val logoScale = remember { Animatable(if (isReducedMotion) 1f else 0.86f) }
        val logoAlpha = remember { Animatable(if (isReducedMotion) 1f else 0f) }
        val taglineAlpha = remember { Animatable(if (isReducedMotion) 1f else 0f) }

        LaunchedEffect(isReducedMotion) {
            if (!isReducedMotion) {
                logoAlpha.animateTo(1f, tween(220, easing = MotionTokens.EaseSmooth))
            }
        }
        LaunchedEffect(isReducedMotion) {
            if (!isReducedMotion) {
                logoScale.animateTo(
                    1f,
                    spring(dampingRatio = 0.72f, stiffness = 380f)
                )
            }
        }
        LaunchedEffect(isReducedMotion) {
            if (!isReducedMotion) {
                taglineAlpha.animateTo(
                    1f,
                    tween(durationMillis = 240, delayMillis = 120, easing = MotionTokens.EaseSmooth)
                )
            }
        }

        val barFraction by animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = if (isReducedMotion) snap() else tween(440, easing = MotionTokens.EaseSmooth),
            label = "intro_accent_bar"
        )

        val bgTop = if (isDark) Color(0xFF090D16) else Color(0xFFFFFFFF)
        val bgBottom = if (isDark) Color(0xFF111827) else Color(0xFFF8FAFC)
        val glowColor = if (isDark) sem.success.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
                .safeDrawingPadding()
                .testTag("app_launch_intro_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = glowColor,
                    radius = size.minDimension * 0.45f,
                    center = Offset(size.width * 0.5f, size.height * 0.42f)
                )
            }

            Column(
                modifier = Modifier.padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .size(76.dp)
                        .graphicsLayer {
                            scaleX = logoScale.value
                            scaleY = logoScale.value
                            alpha = logoAlpha.value
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = "Logo Atur Duit Harian",
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Atur Duit Harian",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = logoAlpha.value
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Kelola arus kas harian lebih tenang",
                    style = MaterialTheme.typography.bodyMedium,
                    color = sem.mutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = taglineAlpha.value
                    }
                )

                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(barFraction)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(sem.success)
                    )
                }
            }
        }
    }
}

/**
 * Konfirmasi keluar singkat saat pengguna menekan tombol kembali di halaman akar Beranda.
 */
@Composable
fun ExitAppConfirmationDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirmExit: () -> Unit
) {
    if (!visible) return
    val sem = LocalSemanticColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("exit_confirm_dialog"),
        icon = {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = "Keluar dari Atur Duit?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = "Semua catatan dan pengaturan Anda sudah tersimpan aman di perangkat.",
                style = MaterialTheme.typography.bodyMedium,
                color = sem.mutedText,
                fontSize = 14.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmExit,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("exit_confirm_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = MaterialTheme.shapes.small
            ) {
                Text("Keluar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("exit_cancel_button")
            ) {
                Text("Tetap di Sini", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
