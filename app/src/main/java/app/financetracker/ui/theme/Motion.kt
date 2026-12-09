package app.financetracker.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlin.math.PI

/**
 * Every animation in the app comes from here, so movement feels the same on every screen.
 *
 * Springs are described the way Apple does: [response] is roughly how long one swing takes,
 * in seconds, and damping 1 means it settles without overshooting. They are converted to
 * Compose's stiffness (mass 1): stiffness = (2π / response)².
 *
 * - [smooth]: anything that moves across the screen: navigation, sheets, layout, charts.
 * - [snappy]: controls answering a tap: switches, segmented controls, tab selection.
 * - [bouncy]: glass reacting to a finger, which should feel alive.
 * - [press]: the finger-down half of a press, quick and without bounce.
 * - [fade]: opacity alone, with Apple's default ease curve.
 */
object Motion {
    fun <T> spring(response: Float, damping: Float, visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = damping, stiffness = stiffness(response), visibilityThreshold = visibilityThreshold)

    fun <T> smooth(visibilityThreshold: T? = null): SpringSpec<T> = spring(0.5f, 1f, visibilityThreshold)
    fun <T> snappy(visibilityThreshold: T? = null): SpringSpec<T> = spring(0.35f, 0.82f, visibilityThreshold)
    fun <T> bouncy(visibilityThreshold: T? = null): SpringSpec<T> = spring(0.45f, 0.65f, visibilityThreshold)
    fun <T> press(visibilityThreshold: T? = null): SpringSpec<T> = spring(0.18f, 1f, visibilityThreshold)

    /** Apple's default ease-in-out (UIView.animate). */
    val Ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
    const val FADE_MILLIS = 250
    fun <T> fade(delayMillis: Int = 0): TweenSpec<T> = tween(FADE_MILLIS, delayMillis, Ease)

    /** Solid things shrink a little under a finger; glass swells. */
    const val PRESSED_SCALE = 0.96f
    const val GLASS_PRESSED_SCALE = 1.06f

    /** A press stays visible at least this long, so quick taps still show feedback. */
    const val MIN_PRESS_MILLIS = 90L

    private fun stiffness(response: Float): Float {
        val w = 2 * PI / response
        return (w * w).toFloat()
    }
}
