package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.security.AppLockState
import com.example.security.LockAuthMode
import com.example.ui.components.AlertBanner
import com.example.ui.components.BannerTone
import com.example.ui.components.rememberReducedMotion
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalSemanticColors
import com.example.ui.theme.MotionTokens

@Composable
fun LockScreenOverlay(
    lockState: AppLockState,
    lockErrorMessage: String?,
    lockoutRemainingSeconds: Int,
    onSubmitPin: (String) -> Unit,
    onBiometricClick: () -> Unit,
    modifier: Modifier = Modifier,
    lockAuthMode: LockAuthMode = if (lockState.canUseBiometricUnlock) {
        LockAuthMode.BIOMETRIC_FIRST
    } else {
        LockAuthMode.PIN_FALLBACK
    },
    onSwitchToPin: () -> Unit = {}
) {
    // Mencegah tombol Back menutup layar kunci
    BackHandler(enabled = true) { }

    val sem = LocalSemanticColors.current
    val isReducedMotion = rememberReducedMotion()
    var pinInput by remember { mutableStateOf("") }
    val isLockedOut = lockoutRemainingSeconds > 0
    val effectiveMode = if (lockState.canUseBiometricUnlock) {
        lockAuthMode
    } else {
        LockAuthMode.PIN_FALLBACK
    }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0F172A),
            Color(0xFF1E293B)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .safeDrawingPadding()
            .padding(20.dp)
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = if (isReducedMotion) snap() else MotionTokens.springStandard()
                ),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp
        ) {
            AnimatedContent(
                targetState = effectiveMode,
                transitionSpec = {
                    if (isReducedMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (fadeIn(MotionTokens.tweenSmooth(220)) + scaleIn(
                            initialScale = 0.96f,
                            animationSpec = MotionTokens.tweenSmooth(220)
                        )) togetherWith fadeOut(MotionTokens.tweenExit(150))
                    }
                },
                label = "lock_auth_mode_transition"
            ) { mode ->
                when (mode) {
                    LockAuthMode.BIOMETRIC_FIRST -> {
                        val pulseTransition = rememberInfiniteTransition(label = "bio_pulse")
                        val pulseScale by pulseTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = if (isReducedMotion) 1f else 1.24f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1200, easing = MotionTokens.EaseSmooth),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "bio_ring_scale"
                        )
                        val pulseAlpha by pulseTransition.animateFloat(
                            initialValue = if (isReducedMotion) 0f else 0.36f,
                            targetValue = 0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1200, easing = MotionTokens.EaseSmooth),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "bio_ring_alpha"
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.size(84.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!isReducedMotion) {
                                    Box(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .graphicsLayer {
                                                scaleX = pulseScale
                                                scaleY = pulseScale
                                                alpha = pulseAlpha
                                            }
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = "Verifikasi sidik jari",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Verifikasi Sidik Jari",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Tempelkan jari pada sensor perangkat untuk membuka Atur Duit",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                textAlign = TextAlign.Center
                            )

                            AnimatedVisibility(
                                visible = isLockedOut,
                                enter = fadeIn() + expandVertically(),
                                exit = fadeOut() + shrinkVertically()
                            ) {
                                Column {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    AlertBanner(tone = BannerTone.Danger) {
                                        Text(
                                            text = "PIN sedang jeda ($lockoutRemainingSeconds detik). Anda tetap dapat membuka dengan sidik jari.",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.testTag("lock_cooldown_message")
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Button(
                                onClick = onBiometricClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("unlock_with_biometric_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fingerprint,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Pindai Sidik Jari", style = MaterialTheme.typography.titleSmall)
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            TextButton(
                                onClick = onSwitchToPin,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("switch_to_pin_button")
                            ) {
                                Text(
                                    text = "Gunakan PIN",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    LockAuthMode.PIN_FALLBACK -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Aplikasi terkunci",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Atur Duit Terkunci",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Masukkan PIN 4–6 digit untuk melanjutkan",
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.mutedText,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(6)
                                    pinInput = digits
                                },
                                enabled = !isLockedOut,
                                label = { Text("PIN (4–6 digit)") },
                                visualTransformation = PasswordVisualTransformation(),
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMono,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    letterSpacing = 6.sp
                                ),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (!isLockedOut && pinInput.length in 4..6) {
                                            val submitted = pinInput
                                            pinInput = ""
                                            onSubmitPin(submitted)
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lock_pin_input")
                            )

                            AnimatedVisibility(
                                visible = isLockedOut || !lockErrorMessage.isNullOrBlank(),
                                enter = fadeIn(if (isReducedMotion) snap() else MotionTokens.tweenSmooth(180)) + expandVertically(),
                                exit = fadeOut(if (isReducedMotion) snap() else MotionTokens.tweenExit(140)) + shrinkVertically()
                            ) {
                                Column {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    if (isLockedOut) {
                                        AlertBanner(tone = BannerTone.Danger) {
                                            Text(
                                                text = "Terlalu banyak PIN salah (5x). Coba lagi dalam $lockoutRemainingSeconds detik.",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.testTag("lock_cooldown_message")
                                            )
                                        }
                                    } else if (!lockErrorMessage.isNullOrBlank()) {
                                        AlertBanner(tone = BannerTone.Danger) {
                                            Text(
                                                text = lockErrorMessage,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.testTag("lock_error_message")
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Button(
                                onClick = {
                                    val submitted = pinInput
                                    pinInput = ""
                                    onSubmitPin(submitted)
                                },
                                enabled = !isLockedOut && pinInput.length in 4..6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("unlock_with_pin_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text("Buka Kunci", style = MaterialTheme.typography.titleSmall)
                            }

                            if (lockState.canUseBiometricUnlock) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onBiometricClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 50.dp)
                                        .testTag("unlock_with_biometric_button"),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = "Sidik jari",
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Buka dengan sidik jari")
                                }
                            } else if (!lockState.biometricStatusMessage.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = lockState.biometricStatusMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.mutedText,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
