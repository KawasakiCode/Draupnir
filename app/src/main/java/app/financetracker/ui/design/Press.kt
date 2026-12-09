package app.financetracker.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.semantics.Role
import app.financetracker.ui.theme.Motion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Three kinds of touch feedback, and nothing else in the app:
 * - rows in lists light up behind the finger (HighlightIndication, the default for clickable)
 * - solid buttons and cards shrink slightly (ShrinkIndication)
 * - glass swells, as Apple's Liquid Glass does (GlassIndication)
 * All of them follow Motion.press going down and Motion.snappy / bouncy coming back.
 */

/** Tracks a press and animates a 0..1 value, keeping even a quick tap visible for a moment. */
private abstract class PressNode(private val source: InteractionSource) : Modifier.Node(), DrawModifierNode {
    protected val progress = Animatable(0f)
    private var job: Job? = null
    private var pressedAt = 0L

    abstract val releaseSpec: AnimationSpec<Float>

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { onInteraction(it) }
        }
    }

    private fun onInteraction(interaction: Interaction) {
        when (interaction) {
            is PressInteraction.Press -> {
                pressedAt = System.currentTimeMillis()
                job?.cancel()
                job = coroutineScope.launch {
                    progress.animateTo(1f, Motion.press()) { invalidateDraw() }
                }
            }
            is PressInteraction.Release, is PressInteraction.Cancel -> {
                val previous = job
                job = coroutineScope.launch {
                    val held = System.currentTimeMillis() - pressedAt
                    if (held < Motion.MIN_PRESS_MILLIS) delay(Motion.MIN_PRESS_MILLIS - held)
                    previous?.cancel()
                    progress.animateTo(0f, releaseSpec) { invalidateDraw() }
                }
            }
        }
    }
}

private class HighlightNode(source: InteractionSource, private val color: Color) : PressNode(source) {
    override val releaseSpec: AnimationSpec<Float> = Motion.fade()
    override fun ContentDrawScope.draw() {
        drawContent()
        val p = progress.value
        if (p > 0f) drawRect(color, alpha = p)
    }
}

private class ScaleNode(source: InteractionSource, private val target: Float, bouncy: Boolean) : PressNode(source) {
    override val releaseSpec: AnimationSpec<Float> = if (bouncy) Motion.bouncy() else Motion.snappy()
    override fun ContentDrawScope.draw() {
        val s = 1f + (target - 1f) * progress.value
        scale(s) { this@draw.drawContent() }
    }
}

/** Rows: a soft overlay while pressed, fading out with [Motion.fade]. */
class HighlightIndication(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = HighlightNode(interactionSource, color)
    override fun equals(other: Any?) = other is HighlightIndication && other.color == color
    override fun hashCode() = color.hashCode()
}

/** Solid buttons and cards. */
object ShrinkIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        ScaleNode(interactionSource, Motion.PRESSED_SCALE, bouncy = false)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 1
}

/** Glass buttons and bars. */
object GlassIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        ScaleNode(interactionSource, Motion.GLASS_PRESSED_SCALE, bouncy = true)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 2
}

/** clickable() for buttons and cards: shrinks under the finger. */
@Composable
fun Modifier.pressable(enabled: Boolean = true, role: Role? = Role.Button, onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, ShrinkIndication, enabled = enabled, role = role, onClick = onClick)

/** clickable() for glass: swells under the finger. */
@Composable
fun Modifier.glassPressable(enabled: Boolean = true, role: Role? = Role.Button, onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, GlassIndication, enabled = enabled, role = role, onClick = onClick)
