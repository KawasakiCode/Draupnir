package app.financetracker.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.financetracker.ui.theme.AppShapes
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.tabular

/** Separator inset for rows that start with an icon or badge, so lines start under the text. */
val IconRowInset = 62.dp

/**
 * An inset grouped section: a rounded card of rows with hairlines between them, an optional
 * small header above and a footnote below. Rows decide their own height; the section draws
 * the separators.
 */
@Composable
fun Section(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    separatorInset: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    val c = AppTheme.colors
    Column(modifier.fillMaxWidth()) {
        header?.let { SectionLabel(it) }
        val lines = remember { ArrayList<Int>() }
        Layout(
            content = content,
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppShapes.card)
                .background(c.surface)
                .drawWithContent {
                    drawContent()
                    val inset = separatorInset.toPx()
                    val stroke = maxOf(1f, 0.5.dp.toPx())
                    lines.forEach { y ->
                        drawLine(c.separator, Offset(inset, y - stroke / 2), Offset(size.width, y - stroke / 2), stroke)
                    }
                },
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
            val height = placeables.sumOf { it.height }
            layout(constraints.maxWidth, height) {
                lines.clear()
                var y = 0
                val visible = placeables.filter { it.height > 0 }
                visible.forEachIndexed { i, p ->
                    p.place(0, y)
                    y += p.height
                    if (i < visible.lastIndex) lines.add(y)
                }
            }
        }
        footer?.let {
            Text(
                it,
                style = AppTheme.type.footnote,
                color = c.secondaryLabel,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
            )
        }
    }
}

/** Small header above a grouped section, as in Settings. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = AppTheme.type.footnote,
        color = AppTheme.colors.secondaryLabel,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 7.dp),
    )
}

/** Bold header above a block of a dashboard, with an optional "See all" style action. */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AppTheme.type.title3, color = AppTheme.colors.label, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(
                action,
                style = AppTheme.type.body,
                color = AppTheme.colors.accent,
                modifier = Modifier.clip(AppShapes.capsule).pressable(onClick = onAction).padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * The one list row. [value] sits on the right in grey, [trailing] replaces it with a control,
 * and a chevron appears for rows that open something.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    titleColor: Color = AppTheme.colors.label,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = AppTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (value != null) {
            Text(
                value,
                style = AppTheme.type.body,
                color = c.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
        if (chevron) {
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = c.tertiaryLabel,
                modifier = Modifier.padding(start = 4.dp).size(22.dp),
            )
        }
    }
}

/** A row whose value opens a list of choices. */
@Composable
fun PickerRow(title: String, value: String, onClick: () -> Unit, leading: (@Composable () -> Unit)? = null) {
    ListRow(
        title = title,
        value = value,
        leading = leading,
        trailing = { Icon(Icons.Rounded.UnfoldMore, null, tint = AppTheme.colors.tertiaryLabel, modifier = Modifier.size(18.dp)) },
        onClick = onClick,
    )
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    ListRow(
        title = title,
        subtitle = subtitle,
        leading = leading,
        trailing = { AppSwitch(checked, onCheckedChange) },
    )
}

/** A choice in a list; the chosen one carries a checkmark. */
@Composable
fun CheckRow(title: String, selected: Boolean, onClick: () -> Unit, subtitle: String? = null, leading: (@Composable () -> Unit)? = null) {
    ListRow(
        title = title,
        subtitle = subtitle,
        leading = leading,
        trailing = {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Rounded.Check, null, tint = AppTheme.colors.accent, modifier = Modifier.size(22.dp))
            }
        },
        onClick = onClick,
    )
}

/** A centred text action inside a section, such as "Delete Account". */
@Composable
fun ActionRow(text: String, onClick: () -> Unit, destructive: Boolean = false, enabled: Boolean = true) {
    val c = AppTheme.colors
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = AppTheme.type.body,
            color = (if (destructive) c.expense else c.accent).copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}

/** Coloured rounded square with a white symbol, as in iOS Settings. */
@Composable
fun IconTile(icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(30.dp).clip(AppShapes.iconTile).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
    }
}

/** Centred grey text for lists with nothing in them. */
@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = AppTheme.type.subheadline,
        color = AppTheme.colors.secondaryLabel,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
    )
}

/** A label above a value, such as "Income" over an amount. */
@Composable
fun Stat(label: String, value: String, color: Color, modifier: Modifier = Modifier, sensitivity: Sensitivity = Sensitivity.TOTAL) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = AppTheme.type.footnote, color = AppTheme.colors.secondaryLabel, maxLines = 1)
        Text(
            value,
            style = AppTheme.type.headline.tabular(),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.sensitive(sensitivity),
        )
    }
}

/** A row holding a text field (or a label and a field), padded like every other row. */
@Composable
fun FieldRow(label: String? = null, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (label != null) {
            Text(label, style = AppTheme.type.body, color = AppTheme.colors.label, modifier = Modifier.padding(end = 16.dp))
        }
        Box(Modifier.weight(1f)) { content() }
    }
}
