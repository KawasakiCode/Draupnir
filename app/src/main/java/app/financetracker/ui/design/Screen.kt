package app.financetracker.ui.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import kotlin.math.roundToInt

/** Space the floating tab bar takes at the bottom of tab screens; provided by the app root. */
val LocalBottomBarHeight = compositionLocalOf { 0.dp }

private val BarHeight = 56.dp
private val ActionHeight = 44.dp
private const val LARGE_TITLE_KEY = "__large_title"

/**
 * The frame of every screen: content scrolls edge to edge under a navigation bar of glass
 * buttons, with a soft blurred edge at the top once something is underneath it.
 *
 * Tab screens use a [largeTitle] that scrolls away and hands over to a small centred title,
 * as on iOS; pushed screens and modals show the small title from the start.
 *
 * Content goes in a lazy list. Do not put glass inside it: glass in the bars already shows
 * the list through itself, and a pane cannot show itself.
 */
@Composable
fun AppScreen(
    title: String,
    modifier: Modifier = Modifier,
    largeTitle: Boolean = false,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    spacing: Dp = 20.dp,
    content: LazyListScope.() -> Unit,
) {
    val c = AppTheme.colors
    val backdrop = rememberLayerBackdrop()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalBottomBarHeight.current

    // 0 while the large title is fully visible, 1 once it has scrolled under the bar.
    val collapse by remember(largeTitle) {
        derivedStateOf {
            if (!largeTitle) return@derivedStateOf 1f
            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == LARGE_TITLE_KEY }
                ?: return@derivedStateOf 1f
            (-item.offset.toFloat() / item.size.coerceAtLeast(1)).coerceIn(0f, 1f)
        }
    }
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 } }
    val edgeAlpha by animateFloatAsState(if (scrolled) 1f else 0f, Motion.fade(), label = "edge")
    val titleAlpha = if (largeTitle) ((collapse - 0.6f) / 0.4f).coerceIn(0f, 1f) else 1f

    Box(modifier.fillMaxSize().background(c.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(c.background)
                .imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top + BarHeight, bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
        ) {
            if (largeTitle) {
                item(key = LARGE_TITLE_KEY) {
                    Text(
                        title,
                        style = AppTheme.type.largeTitle,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp, bottom = 0.dp).alpha(1f - collapse * 0.6f),
                    )
                }
            }
            content()
        }

        // Soft scroll edge: what scrolls under the bar blurs and fades out.
        Box(
            Modifier
                .fillMaxWidth()
                .height(top + BarHeight + 18.dp)
                .graphicsLayer {
                    alpha = edgeAlpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawPlainBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = { blur(10.dp.toPx()) },
                    onDrawSurface = { drawRect(c.background.copy(alpha = 0.55f)) },
                    onDrawFront = {
                        drawRect(
                            Brush.verticalGradient(0f to Color.Black, 0.62f to Color.Black, 1f to Color.Transparent),
                            blendMode = BlendMode.DstIn,
                        )
                    },
                ),
        )

        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = top)
                    .height(BarHeight)
                    .padding(horizontal = 16.dp),
            ) {
                Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        leading != null -> leading()
                        onBack != null -> BackButton(onBack)
                    }
                }
                Text(
                    title,
                    style = AppTheme.type.headline,
                    color = c.label,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 96.dp)
                        .alpha(titleAlpha),
                )
                if (actions != null && !largeTitle) {
                    Row(
                        Modifier.align(Alignment.CenterEnd),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
            }

            // With a large title, the actions sit level with it and ride up as it scrolls away,
            // then stay in the bar. They live outside the list: glass cannot sit inside the
            // content it shows through.
            if (actions != null && largeTitle) {
                Row(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 16.dp)
                        .height(ActionHeight)
                        .offset {
                            val barCenter = (top + BarHeight / 2).toPx()
                            val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == LARGE_TITLE_KEY }
                            val titleCenter = item?.let { (top + BarHeight).toPx() + it.offset + it.size / 2f } ?: barCenter
                            IntOffset(0, (maxOf(barCenter, titleCenter) - ActionHeight.toPx() / 2).roundToInt())
                        },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    GlassIconButton(Icons.AutoMirrored.Rounded.ArrowBackIos, "Back", onClick, modifier = Modifier, size = 44.dp)
}

/**
 * A text button in a navigation bar, on glass. [prominent] marks the confirming action
 * (Save, Done), drawn in the accent colour as Apple does.
 */
@Composable
fun BarButton(text: String, onClick: () -> Unit, prominent: Boolean = false, enabled: Boolean = true) {
    val c = AppTheme.colors
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .glass(AppShapes.capsule, tint = if (prominent) c.accent.copy(alpha = 0.92f) else null)
            .glassPressable(enabled, onClick = onClick)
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
