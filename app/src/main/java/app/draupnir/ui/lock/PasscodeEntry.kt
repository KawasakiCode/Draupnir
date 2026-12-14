package app.draupnir.ui.lock

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.draupnir.security.PasscodeKind
import app.draupnir.security.Passcodes
import app.draupnir.ui.design.AppButton
import app.draupnir.ui.design.AppTextField
import app.draupnir.ui.design.ButtonStyle
import app.draupnir.ui.design.FieldBox
import app.draupnir.ui.design.pressable
import app.draupnir.ui.theme.AppTheme

/**
 * A PIN pad or a password field.
 *
 * With [length] known, the PIN is sent as soon as its last digit is in, as on iOS. While a new
 * PIN is being chosen there is no length yet, so a button sends it once it is long enough.
 * Each time [rejections] goes up the entry shakes and empties itself.
 */
@Composable
fun PasscodeEntry(
    kind: PasscodeKind,
    length: Int?,
    submitLabel: String,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    rejections: Int = 0,
    onFingerprint: (() -> Unit)? = null,
) {
    var text by rememberSaveable(kind) { mutableStateOf("") }
    val shake = remember { Animatable(0f) }
    val density = LocalDensity.current
    LaunchedEffect(rejections) {
        if (rejections == 0) return@LaunchedEffect
        text = ""
        for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, tween(45))
    }
    val shaken = Modifier.graphicsLayer { translationX = with(density) { shake.value.dp.toPx() } }

    when (kind) {
        PasscodeKind.PIN -> Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Dots(filled = text.length, slots = length ?: maxOf(Passcodes.PIN_MIN, text.length), modifier = shaken)
            Spacer(Modifier.height(36.dp))
            PinPad(
                enabled = enabled,
                onDigit = { d ->
                    val max = length ?: Passcodes.PIN_MAX
                    if (text.length < max) {
                        text += d
                        if (text.length == length) onSubmit(text)
                    }
                },
                onDelete = { text = text.dropLast(1) },
                onFingerprint = onFingerprint,
            )
            if (length == null) {
                Spacer(Modifier.height(20.dp))
                AppButton(
                    submitLabel,
                    { onSubmit(text) },
                    Modifier.width(220.dp),
                    enabled = enabled && Passcodes.isValid(kind, text),
                )
            }
        }
        PasscodeKind.PASSWORD -> Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            val send = { if (enabled && Passcodes.isValid(kind, text)) onSubmit(text) }
            FieldBox(shaken) {
                AppTextField(
                    text,
                    { text = it.take(Passcodes.PASSWORD_MAX) },
                    "Password",
                    Modifier.weight(1f).focusRequester(focus),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { send() }),
                )
            }
            Spacer(Modifier.height(16.dp))
            AppButton(submitLabel, send, Modifier.fillMaxWidth(), enabled = enabled && Passcodes.isValid(kind, text))
            if (onFingerprint != null) {
                AppButton("Use Fingerprint", onFingerprint, style = ButtonStyle.Plain, icon = Icons.Rounded.Fingerprint, enabled = enabled)
            }
        }
    }
}

@Composable
private fun Dots(filled: Int, slots: Int, modifier: Modifier) {
    val c = AppTheme.colors
    Row(
        modifier.semantics { contentDescription = "$filled of $slots digits entered" },
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        repeat(slots) { i ->
            val color by animateColorAsState(if (i < filled) c.label else c.label.copy(alpha = 0f), tween(90), label = "dot")
            Box(
                Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.5.dp, c.label, CircleShape),
            )
        }
    }
}

@Composable
private fun PinPad(enabled: Boolean, onDigit: (Char) -> Unit, onDelete: () -> Unit, onFingerprint: (() -> Unit)?) {
    val rows = listOf("123", "456", "789")
    Column(
        Modifier.alpha(if (enabled) 1f else 0.4f),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { d -> DigitKey(d, enabled) { onDigit(d) } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (onFingerprint != null) {
                IconKey(enabled, "Use fingerprint", onFingerprint) {
                    Icon(Icons.Rounded.Fingerprint, null, tint = AppTheme.colors.accent, modifier = Modifier.size(34.dp))
                }
            } else {
                Spacer(Modifier.size(KEY))
            }
            DigitKey('0', enabled) { onDigit('0') }
            IconKey(enabled, "Delete", onDelete) {
                Icon(Icons.AutoMirrored.Rounded.Backspace, null, tint = AppTheme.colors.label, modifier = Modifier.size(26.dp))
            }
        }
    }
}

private val KEY = 78.dp

@Composable
private fun DigitKey(digit: Char, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(KEY).clip(CircleShape).background(AppTheme.colors.tertiaryFill).pressable(enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(digit.toString(), color = AppTheme.colors.label, style = AppTheme.type.title1.copy(fontSize = 32.sp, fontWeight = FontWeight.Normal))
    }
}

@Composable
private fun IconKey(enabled: Boolean, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(KEY).clip(CircleShape).pressable(enabled, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}
