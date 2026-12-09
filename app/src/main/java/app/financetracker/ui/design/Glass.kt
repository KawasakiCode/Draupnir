package app.financetracker.ui.design

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.financetracker.ui.theme.AppTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.emptyBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/*
 * Liquid Glass, after Apple's design: a pane that blurs and bends what scrolls beneath it,
 * with a bright rim and a soft shadow. The effect comes from the open-source backdrop
 * library: the content under the glass is recorded into a layer (Modifier.layerBackdrop)
 * and each glass element redraws that layer through its effects.
 *
 * Blur needs Android 12 and the lens needs Android 13. Below that the same tint is drawn
 * more opaquely, so text on glass stays readable.
 */

/** What the glass in this part of the screen shows through. Provided by screens and the app root. */
val LocalBackdrop = staticCompositionLocalOf<Backdrop> { emptyBackdrop() }

enum class GlassStyle {
    /** Bars and buttons: thin, clear, with a strong lens at the edges. */
    Regular,

    /** Alerts, sheets, toasts: frosted enough to hold paragraphs of text. */
    Thick,
}

private val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun Modifier.glass(
    shape: Shape,
    style: GlassStyle = GlassStyle.Regular,
    backdrop: Backdrop = LocalBackdrop.current,
    tint: Color? = null,
): Modifier {
    val colors = AppTheme.colors
    val baseTint = tint ?: if (style == GlassStyle.Regular) colors.glassTint else colors.glassTintThick
    // Without blur, a see-through tint over text would be unreadable.
    val surface = if (blurSupported) baseTint else baseTint.copy(alpha = maxOf(baseTint.alpha, 0.94f))
    val dark = colors.isDark
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            when (style) {
                GlassStyle.Regular -> {
                    blur(5.dp.toPx())
                    lens(12.dp.toPx(), 24.dp.toPx())
                }
                GlassStyle.Thick -> {
                    blur(28.dp.toPx())
                    lens(10.dp.toPx(), 16.dp.toPx())
                }
            }
        },
        highlight = { Highlight.Default.copy(alpha = if (dark) 0.45f else 0.9f) },
        shadow = { Shadow(radius = 20.dp, color = Color.Black.copy(alpha = if (dark) 0.3f else 0.08f)) },
        onDrawSurface = { drawRect(surface) },
    )
}

/** A glass pane holding [content]. */
@Composable
fun GlassSurface(
    shape: Shape,
    modifier: Modifier = Modifier,
    style: GlassStyle = GlassStyle.Regular,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.glass(shape, style), contentAlignment = contentAlignment, content = content)
}
