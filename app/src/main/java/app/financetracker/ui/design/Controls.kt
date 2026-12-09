package app.financetracker.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion

// ---------------------------------------------------------------------------------------------
// Buttons
// ---------------------------------------------------------------------------------------------

enum class ButtonStyle {
    /** The one main action on a screen. */
    Filled,

    /** A secondary action that still needs weight. */
    Tinted,

    /** Text only, like a link. */
    Plain,

    /** On glass, floating over content. */
    Glass,
}

@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ButtonStyle = ButtonStyle.Filled,
    enabled: Boolean = true,
    destructive: Boolean = false,
    icon: ImageVector? = null,
) {
    val c = AppTheme.colors
    val tone = if (destructive) c.expense else c.accent
    val (container, content) = when (style) {
        ButtonStyle.Filled -> tone to c.onAccent
        ButtonStyle.Tinted -> tone.copy(alpha = if (c.isDark) 0.24f else 0.14f) to tone
        ButtonStyle.Plain -> Color.Transparent to tone
        ButtonStyle.Glass -> Color.Transparent to (if (destructive) c.expense else c.label)
    }
    val shape = AppShapes.capsule
    val base = modifier
        .heightIn(min = if (style == ButtonStyle.Plain) 44.dp else 52.dp)
        .alpha(if (enabled) 1f else 0.4f)
    val surface = when (style) {
        ButtonStyle.Glass -> base.glass(shape).glassPressable(enabled, onClick = onClick)
        else -> base.clip(shape).background(container).pressable(enabled, onClick = onClick)
    }
    Row(
        surface.padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.padding(end = 8.dp).size(20.dp))
        }
        Text(
            text,
            style = AppTheme.type.headline.copy(fontWeight = if (style == ButtonStyle.Plain) FontWeight.Normal else FontWeight.SemiBold),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A round glass button holding one symbol: navigation bar actions, the tab bar's add button. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = AppTheme.colors.label,
    glassTint: Color? = null,
    enabled: Boolean = true,
) {
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.4f)
            .glass(CircleShape, tint = glassTint)
            .glassPressable(enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

// ---------------------------------------------------------------------------------------------
// Switch
// ---------------------------------------------------------------------------------------------

/** Apple-style toggle: 51 × 31, green when on, the knob stretching while held. */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val track by animateColorAsState(if (checked) c.toggle else c.fill, Motion.snappy(), label = "track")
    val knobWidth by animateDpAsState(if (pressed) 33.dp else 27.dp, Motion.snappy(), label = "knob")
    val travel by animateFloatAsState(if (checked) 1f else 0f, Motion.snappy(), label = "travel")
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(checked, source, indication = null, enabled = enabled, role = Role.Switch) {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onCheckedChange(it)
        }
    } else Modifier
    Box(
        modifier
            .then(toggle)
            .alpha(if (enabled) 1f else 0.4f)
            .size(51.dp, 31.dp)
            .clip(AppShapes.capsule)
            .background(track)
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset(x = (47.dp - knobWidth) * travel)
                .size(knobWidth, 27.dp)
                .shadow(3.dp, AppShapes.capsule, ambientColor = Color.Black.copy(0.2f), spotColor = Color.Black.copy(0.2f))
                .background(Color.White, AppShapes.capsule),
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Segmented control
// ---------------------------------------------------------------------------------------------

@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    val haptics = LocalHapticFeedback.current
    val position by animateFloatAsState(selectedIndex.toFloat(), Motion.snappy(), label = "segment")
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(AppShapes.capsule)
            .background(c.secondaryFill)
            .padding(2.dp),
    ) {
        val segment = maxWidth / options.size
        Box(
            Modifier
                .offset(x = segment * position)
                .width(segment)
                .fillMaxHeight()
                .shadow(2.dp, AppShapes.capsule, ambientColor = Color.Black.copy(0.12f), spotColor = Color.Black.copy(0.12f))
                .background(if (c.isDark) Color(0xFF636366) else Color.White, AppShapes.capsule),
        )
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { i, label ->
                val selected = i == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                            if (!selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(i)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = AppTheme.type.subheadline.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                        color = c.label,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Chips
// ---------------------------------------------------------------------------------------------

/** A capsule that can be chosen, such as a category while entering a transaction. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, leading: String? = null) {
    val c = AppTheme.colors
    val bg by animateColorAsState(if (selected) c.accent else c.secondaryFill, Motion.snappy(), label = "chip")
    val fg by animateColorAsState(if (selected) c.onAccent else c.label, Motion.snappy(), label = "chipText")
    Row(
        modifier
            .height(36.dp)
            .clip(AppShapes.capsule)
            .background(bg)
            .pressable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Text(leading, style = AppTheme.type.subheadline, modifier = Modifier.padding(end = 6.dp))
        Text(text, style = AppTheme.type.subheadline.copy(fontWeight = FontWeight.Medium), color = fg, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Progress
// ---------------------------------------------------------------------------------------------

/** A capsule bar; changes in [fraction] glide with [Motion.smooth]. */
@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), Motion.smooth(), label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(AppShapes.capsule)
            .background(AppTheme.colors.fill),
    ) {
        if (animated > 0f) {
            Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(AppShapes.capsule).background(color))
        }
    }
}

/** Apple's spinning spokes. */
@Composable
fun ActivityIndicator(modifier: Modifier = Modifier, size: Dp = 28.dp, color: Color = AppTheme.colors.secondaryLabel) {
    val spokes = 8
    val turn by rememberInfiniteTransition(label = "spin").animateFloat(
        0f,
        spokes.toFloat(),
        infiniteRepeatable(tween(800, easing = LinearEasing)),
        label = "spin",
    )
    Canvas(modifier.size(size).rotate((turn.toInt() % spokes) * 360f / spokes)) {
        val stroke = this.size.minDimension * 0.09f
        val inner = this.size.minDimension * 0.22f
        val outer = this.size.minDimension * 0.46f
        for (i in 0 until spokes) {
            val angle = Math.toRadians(i * 360.0 / spokes - 90)
            val dx = kotlin.math.cos(angle).toFloat()
            val dy = kotlin.math.sin(angle).toFloat()
            drawLine(
                color.copy(alpha = color.alpha * (0.25f + 0.75f * ((spokes - i) % spokes) / spokes)),
                center + Offset(dx * inner, dy * inner),
                center + Offset(dx * outer, dy * outer),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Text input
// ---------------------------------------------------------------------------------------------

/** A borderless text field with a placeholder, for use inside rows and boxes. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = AppTheme.type.body,
    textAlign: TextAlign = TextAlign.Start,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    isError: Boolean = false,
) {
    val c = AppTheme.colors
    val style = textStyle.copy(color = if (isError) c.expense else c.label, textAlign = textAlign)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        textStyle = style,
        singleLine = singleLine,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        cursorBrush = SolidColor(c.accent),
        decorationBox = { inner ->
            val align = when (textAlign) {
                TextAlign.End -> Alignment.CenterEnd
                TextAlign.Center -> Alignment.Center
                else -> Alignment.CenterStart
            }
            Box(contentAlignment = align) {
                if (value.isEmpty()) {
                    Text(placeholder, style = style.copy(color = c.tertiaryLabel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        },
    )
}

/** A filled capsule field with a magnifying glass and a clear button. */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(AppShapes.capsule)
            .background(c.tertiaryFill)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = c.secondaryLabel, modifier = Modifier.size(20.dp))
        AppTextField(value, onValueChange, placeholder, Modifier.weight(1f).padding(horizontal = 6.dp), textStyle = AppTheme.type.body)
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Cancel,
                contentDescription = "Clear",
                tint = c.tertiaryLabel,
                modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onValueChange("") },
            )
        }
    }
}

/** A filled rounded box around a field, for fields that stand on their own. */
@Composable
fun FieldBox(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(AppShapes.control)
            .background(AppTheme.colors.tertiaryFill)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
