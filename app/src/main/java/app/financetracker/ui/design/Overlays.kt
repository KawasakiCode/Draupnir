package app.financetracker.ui.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/*
 * Alerts, sheets and toasts are drawn inside the app's own window by an OverlayHost at the
 * root, rather than as separate dialog windows. That way they are real glass over the app
 * (a dialog window cannot see the content behind it), they animate with the same springs,
 * and the keyboard pushes them up like any other content.
 *
 * Screens use them like dialogs: `if (show) AppAlert(...)`. Leaving composition starts the
 * exit animation; the host keeps drawing the overlay until it has finished.
 */

internal enum class OverlayKind { Alert, Sheet }

@Stable
internal class OverlayEntry(val id: Long, val kind: OverlayKind) {
    var content: @Composable () -> Unit by mutableStateOf({})
    // Only called, never read while composing, so a plain field is enough.
    var onDismissRequest: () -> Unit = {}
    var dismissible by mutableStateOf(true)
    val visible = MutableTransitionState(false).apply { targetState = true }
    var leaving by mutableStateOf(false)
}

@Stable
class OverlayState internal constructor() {
    internal val entries = mutableStateListOf<OverlayEntry>()
    private var nextId = 0L
    internal fun newId() = nextId++
    var toast by mutableStateOf<ToastMessage?>(null)
        private set

    /** Shows a short message at the bottom of the screen for a few seconds. */
    fun toast(text: String) {
        toast = ToastMessage(newId(), text)
    }

    internal fun clearToast(id: Long) {
        if (toast?.id == id) toast = null
    }
}

data class ToastMessage(val id: Long, val text: String)

val LocalOverlays = staticCompositionLocalOf<OverlayState> { error("No OverlayHost") }

/** Wraps the whole app; everything inside becomes the backdrop of alerts, sheets and toasts. */
@Composable
fun OverlayHost(bottomInset: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    val state = remember { OverlayState() }
    val backdrop = rememberLayerBackdrop()
    CompositionLocalProvider(LocalOverlays provides state) {
        Box(Modifier.fillMaxSize()) {
            val blocking = state.entries.any { !it.leaving }
            Box(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .then(if (blocking) Modifier.clearAndSetSemantics {} else Modifier),
            ) { content() }
            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                state.entries.forEach { entry ->
                    key(entry.id) { OverlayFrame(entry, onGone = { state.entries.remove(entry) }) }
                }
                ToastLayer(state, bottomInset)
            }
        }
    }
}

@Composable
private fun Overlay(kind: OverlayKind, onDismissRequest: () -> Unit, dismissible: Boolean, content: @Composable () -> Unit) {
    val host = LocalOverlays.current
    val latest = rememberUpdatedState(content)
    val entry = remember { OverlayEntry(host.newId(), kind).apply { this.content = { latest.value() } } }
    entry.onDismissRequest = onDismissRequest
    entry.dismissible = dismissible
    DisposableEffect(entry) {
        host.entries.add(entry)
        onDispose {
            entry.leaving = true
            entry.visible.targetState = false
        }
    }
}

@Composable
private fun OverlayFrame(entry: OverlayEntry, onGone: () -> Unit) {
    LaunchedEffect(entry) {
        snapshotFlow { entry.leaving && entry.visible.isIdle && !entry.visible.currentState }.first { it }
        onGone()
    }
    BackHandler(enabled = !entry.leaving && entry.dismissible) { entry.onDismissRequest() }

    val transition = rememberTransition(entry.visible, label = "overlay")
    val scrim by transition.animateFloat({ Motion.fade() }, label = "scrim") { if (it) 1f else 0f }
    val c = AppTheme.colors
    val blockTouches = Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
        if (entry.kind == OverlayKind.Sheet && entry.dismissible && !entry.leaving) entry.onDismissRequest()
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = scrim }.background(c.scrim).then(blockTouches))
        when (entry.kind) {
            OverlayKind.Alert -> {
                val alpha by transition.animateFloat({ if (targetState) Motion.snappy() else Motion.fade() }, label = "a") { if (it) 1f else 0f }
                // Alerts settle into place from slightly larger, then simply fade when closing.
                val enterScale by transition.animateFloat({ Motion.snappy() }, label = "s") { if (it) 1f else 1.12f }
                Box(
                    Modifier.fillMaxSize().imePadding().padding(horizontal = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            this.alpha = alpha
                            val s = if (entry.visible.targetState) enterScale else 1f
                            scaleX = s
                            scaleY = s
                        },
                    ) { entry.content() }
                }
            }
            OverlayKind.Sheet -> {
                val offset by transition.animateFloat({ Motion.smooth() }, label = "o") { if (it) 0f else 1f }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.graphicsLayer { translationY = size.height * offset }) { entry.content() }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Alert
// ---------------------------------------------------------------------------------------------

enum class ActionStyle { Default, Cancel, Primary, Destructive }

data class AlertAction(
    val label: String,
    val style: ActionStyle = ActionStyle.Default,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * A modal question with up to three answers. Two actions sit side by side, more are stacked.
 * Back counts as the Cancel action when there is one; tapping outside does nothing, as on iOS.
 */
@Composable
fun AppAlert(
    title: String,
    actions: List<AlertAction>,
    message: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val cancel = actions.firstOrNull { it.style == ActionStyle.Cancel }
    Overlay(OverlayKind.Alert, onDismissRequest = { cancel?.onClick?.invoke() }, dismissible = cancel != null) {
        val c = AppTheme.colors
        Column(
            Modifier
                .width(320.dp)
                .glass(AppShapes.alert, GlassStyle.Thick)
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = AppTheme.type.headline, color = c.label)
            if (message != null) Text(message, style = AppTheme.type.subheadline, color = c.label.copy(alpha = 0.8f))
            content?.invoke(this)
            Spacer(Modifier.height(6.dp))
            if (actions.size == 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    actions.forEach { AlertButton(it, Modifier.weight(1f)) }
                }
            } else {
                actions.forEach { AlertButton(it, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun AlertButton(action: AlertAction, modifier: Modifier) {
    val c = AppTheme.colors
    val (bg, fg) = when (action.style) {
        ActionStyle.Primary -> c.accent to c.onAccent
        ActionStyle.Destructive -> c.expense.copy(alpha = if (c.isDark) 0.28f else 0.14f) to c.expense
        ActionStyle.Default -> c.secondaryFill to c.accent
        ActionStyle.Cancel -> c.secondaryFill to c.label
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .graphicsLayer { alpha = if (action.enabled) 1f else 0.4f }
            .clip(AppShapes.capsule)
            .background(bg)
            .pressable(action.enabled, onClick = action.onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            action.label,
            style = AppTheme.type.body.copy(fontWeight = if (action.style == ActionStyle.Cancel) FontWeight.Medium else FontWeight.SemiBold),
            color = fg,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/** A blocking "please wait" panel for slow work. */
@Composable
fun BusyAlert(text: String) {
    Overlay(OverlayKind.Alert, onDismissRequest = {}, dismissible = false) {
        Row(
            Modifier.glass(AppShapes.alert, GlassStyle.Thick).padding(horizontal = 26.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActivityIndicator()
            Text(text, style = AppTheme.type.body, color = AppTheme.colors.label, modifier = Modifier.padding(start = 14.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Sheets
// ---------------------------------------------------------------------------------------------

/**
 * A glass sheet rising from the bottom. Drag the top edge down, tap outside or press Back
 * to dismiss. [header] sits next to the grabber; the body scrolls when it is long.
 */
@Composable
fun AppSheet(
    onDismissRequest: () -> Unit,
    header: @Composable () -> Unit,
    dismissible: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) {
    Overlay(OverlayKind.Sheet, onDismissRequest, dismissible) {
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val drag = remember { Animatable(0f) }
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        BoxWithConstraints(Modifier.fillMaxWidth().imePadding()) {
            val maxHeight = maxHeight - top - 12.dp
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .graphicsLayer { translationY = drag.value }
                    .glass(AppShapes.sheet, GlassStyle.Thick)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .navigationBarsPadding(),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } },
                            Orientation.Vertical,
                            enabled = dismissible,
                            onDragStopped = { velocity ->
                                val far = drag.value > with(density) { 120.dp.toPx() } || velocity > 1500f
                                if (far) onDismissRequest() else drag.animateTo(0f, Motion.snappy())
                            },
                        ),
                ) {
                    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(38.dp, 5.dp).clip(AppShapes.capsule).background(AppTheme.colors.tertiaryLabel))
                    }
                    header()
                }
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    content = body,
                )
            }
        }
    }
}

/** The title row of a sheet with an optional Cancel and confirming action. */
@Composable
fun SheetHeader(
    title: String,
    onCancel: (() -> Unit)? = null,
    confirmLabel: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp)) {
        if (onCancel != null) {
            SheetButton("Cancel", onCancel, prominent = false, enabled = true, modifier = Modifier.align(Alignment.CenterStart))
        }
        Text(
            title,
            style = AppTheme.type.headline,
            color = c.label,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp),
        )
        if (confirmLabel != null && onConfirm != null) {
            SheetButton(confirmLabel, onConfirm, prominent = true, enabled = confirmEnabled, modifier = Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
private fun SheetButton(text: String, onClick: () -> Unit, prominent: Boolean, enabled: Boolean, modifier: Modifier) {
    val c = AppTheme.colors
    Box(
        modifier
            .heightIn(min = 40.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(AppShapes.capsule)
            .background(if (prominent) c.accent else c.secondaryFill)
            .pressable(enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = AppTheme.type.body.copy(fontWeight = if (prominent) FontWeight.SemiBold else FontWeight.Medium),
            color = if (prominent) c.onAccent else c.label,
        )
    }
}

/** A form in a sheet: Cancel on the left, the confirming action on the right. */
@Composable
fun FormSheet(
    title: String,
    onCancel: () -> Unit,
    confirmLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    AppSheet(
        onDismissRequest = onCancel,
        header = { SheetHeader(title, onCancel, confirmLabel, confirmEnabled, onConfirm) },
        body = body,
    )
}

/** Pick one of a few options; choosing closes the sheet. */
@Composable
fun <T> OptionSheet(
    title: String,
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismissRequest: () -> Unit,
    footer: String? = null,
    leading: (@Composable (T) -> Unit)? = null,
) {
    AppSheet(onDismissRequest = onDismissRequest, header = { SheetHeader(title, onCancel = onDismissRequest) }) {
        Section(footer = footer, separatorInset = if (leading != null) IconRowInset else 16.dp) {
            options.forEach { option ->
                CheckRow(
                    title = label(option),
                    selected = option == selected,
                    leading = leading?.let { { it(option) } },
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Toast
// ---------------------------------------------------------------------------------------------

@Composable
private fun ToastLayer(state: OverlayState, bottomInset: androidx.compose.ui.unit.Dp) {
    val message = state.toast
    // Keep the last text while it slides away.
    val last = remember { arrayOfNulls<ToastMessage>(1) }
    if (message != null) last[0] = message
    val shown = last[0]
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = message != null
    LaunchedEffect(message?.id) {
        val id = message?.id ?: return@LaunchedEffect
        delay(3500)
        state.clearToast(id)
    }
    val transition = rememberTransition(visible, label = "toast")
    val progress by transition.animateFloat({ Motion.smooth() }, label = "toast") { if (it) 1f else 0f }
    val text = shown?.text ?: return
    if (progress <= 0.001f && !visible.targetState) return
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize().padding(bottom = navBottom + bottomInset + 12.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .graphicsLayer {
                    alpha = progress
                    translationY = (1f - progress) * 40.dp.toPx()
                }
                .glass(AppShapes.capsule, GlassStyle.Thick)
                .clickable(remember { MutableInteractionSource() }, indication = null) { message?.let { state.clearToast(it.id) } }
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Text(text, style = AppTheme.type.subheadline, color = AppTheme.colors.label, textAlign = TextAlign.Center)
        }
    }
}
