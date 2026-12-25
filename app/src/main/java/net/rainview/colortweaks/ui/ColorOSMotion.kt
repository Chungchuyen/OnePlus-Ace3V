package net.rainview.colortweaks.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically

/**
 * Motion constants extracted from ColorOS `oplus-framework-res.apk`
 * (`oplus_open_slide_*` / `oplus_close_slide_*`).
 */
object ColorOSMotion {
    const val SLIDE_DURATION_MS = 350
    const val EXPAND_DURATION_MS = 300
    const val ALPHA_IN_DURATION_MS = 250
    const val ALPHA_OUT_DURATION_MS = 200
    const val PARALLAX_RATIO = 0.30f
    const val BACK_MIN_ALPHA = 0.50f

    val OpenEnterTranslateEasing = CubicBezierEasing(0.3f, 0.1f, 0.3f, 1f)
    val OpenExitTranslateEasing = CubicBezierEasing(0.3f, 0.15f, 0.3f, 1f)
    val CloseEnterTranslateEasing = CubicBezierEasing(0.3f, 0.26f, 0.4f, 1f)
    val CloseExitTranslateEasing = CubicBezierEasing(0.25f, 0.1f, 0.3f, 1f)
    val AlphaEasing = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)

    fun expandEnter(): EnterTransition =
        expandVertically(
            animationSpec = tween(EXPAND_DURATION_MS, easing = OpenEnterTranslateEasing),
        ) + fadeIn(
            animationSpec = tween(ALPHA_IN_DURATION_MS, easing = AlphaEasing),
        )

    fun expandExit(): ExitTransition =
        shrinkVertically(
            animationSpec = tween(EXPAND_DURATION_MS, easing = CloseExitTranslateEasing),
        ) + fadeOut(
            animationSpec = tween(ALPHA_OUT_DURATION_MS, easing = AlphaEasing),
        )
}
