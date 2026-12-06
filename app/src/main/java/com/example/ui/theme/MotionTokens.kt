package com.example.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Token kurva, durasi, dan helper animasi terpusat agar gerak di seluruh aplikasi
 * terasa konsisten, halus, responsif, dan menghormati preferensi Kurangi Animasi.
 */
object MotionTokens {
    val EaseSmooth = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val EaseExit = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    const val DurationFast = 160
    const val DurationStandard = 240
    const val DurationEmphasis = 320
    const val DurationCounter = 380

    fun <T> springStandard(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 420f
    )

    fun <T> springPress(): SpringSpec<T> = spring(
        dampingRatio = 0.68f,
        stiffness = 550f
    )

    fun <T> tweenSmooth(durationMillis: Int = DurationStandard): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = EaseSmooth
    )

    fun <T> tweenExit(durationMillis: Int = DurationFast): TweenSpec<T> = tween(
        durationMillis = durationMillis,
        easing = EaseExit
    )
}

/**
 * Efek skala tekan mikro yang lembut dan responsif saat komponen disentuh.
 */
fun Modifier.animatePressScale(
    interactionSource: MutableInteractionSource,
    isReducedMotion: Boolean,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !isReducedMotion) pressedScale else 1f,
        animationSpec = if (isReducedMotion) snap() else MotionTokens.springPress(),
        label = "press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
