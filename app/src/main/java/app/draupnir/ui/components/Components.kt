package app.draupnir.ui.components

import app.draupnir.ui.design.sensitive
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.draupnir.data.db.TransactionDetails
import app.draupnir.domain.BudgetLevel
import app.draupnir.domain.Money
import app.draupnir.domain.Period
import app.draupnir.domain.PeriodKind
import app.draupnir.domain.TransactionType
import app.draupnir.domain.label
import app.draupnir.ui.design.ProgressBar
import app.draupnir.ui.design.SegmentedControl
import app.draupnir.ui.design.pressable
import app.draupnir.ui.theme.AppShapes
import app.draupnir.ui.theme.AppTheme
import app.draupnir.ui.theme.Motion
import app.draupnir.ui.theme.tabular
import java.time.YearMonth

/** Month title between previous and next buttons; the title slides in the direction of travel. */
@Composable
fun MonthSwitcher(month: YearMonth, onMonthChange: (YearMonth) -> Unit, modifier: Modifier = Modifier) {
    Stepper(
        label = month.label(),
        canGoBack = true,
        canGoForward = month < YearMonth.now(),
        onBack = { onMonthChange(month.minusMonths(1)) },
        onForward = { onMonthChange(month.plusMonths(1)) },
        modifier = modifier,
    )
}

/** Month / Year / All time, plus previous and next. */
@Composable
fun PeriodSwitcher(period: Period, onChange: (Period) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val kinds = PeriodKind.entries
        SegmentedControl(kinds.map { it.label }, kinds.indexOf(period.kind), { onChange(period.copy(kind = kinds[it])) })
        Stepper(
            label = period.label,
            canGoBack = period.canGoBack,
            canGoForward = period.canGoForward,
            onBack = { onChange(period.previous()) },
            onForward = { onChange(period.next()) },
        )
    }
}

@Composable
private fun Stepper(
    label: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var forward by remember { mutableStateOf(true) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous", canGoBack) { forward = false; onBack() }
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                val dir = if (forward) 1 else -1
                (slideInHorizontally(Motion.smooth()) { it / 3 * dir } + fadeIn(Motion.fade()))
                    .togetherWith(slideOutHorizontally(Motion.smooth()) { -it / 3 * dir } + fadeOut(Motion.fade()))
            },
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
            label = "period",
        ) { text ->
            Text(text, style = AppTheme.type.headline, color = AppTheme.colors.label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        StepButton(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next", canGoForward) { forward = true; onForward() }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    Box(
        Modifier
            .size(36.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .clip(CircleShape)
            .background(c.secondaryFill)
            .pressable(enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = c.label, modifier = Modifier.size(24.dp))
    }
}

/**
 * Round badge with an emoji on the category's colour, for categories and accounts.
 *
 * The colour is strong on purpose: many emoji are pale (a grey cart, a white plate) and
 * vanish on a faint pastel. A soft top-to-bottom shade, as on iOS avatars, keeps the strong
 * colour from looking flat.
 */
@Composable
fun EmojiBadge(emoji: String, color: Color, size: Int = 40) {
    val (top, bottom) = if (AppTheme.colors.isDark) 0.75f to 0.95f else 0.88f to 1f
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(color.copy(alpha = top), color.copy(alpha = bottom)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size * 0.48f).sp)
    }
}

/** Income in green, spending in the normal text colour, transfers in grey. Red is kept for problems. */
@Composable
fun signedAmountColor(type: TransactionType): Color = when (type) {
    TransactionType.INCOME -> AppTheme.colors.income
    TransactionType.EXPENSE -> AppTheme.colors.label
    TransactionType.TRANSFER -> AppTheme.colors.secondaryLabel
}

/** What is left after spending: green when positive, red when negative, neutral at zero. */
@Composable
fun netColor(net: Long): Color = when {
    net > 0 -> AppTheme.colors.income
    net < 0 -> AppTheme.colors.expense
    else -> AppTheme.colors.label
}

fun signedAmountText(amount: Long, type: TransactionType, currency: String): String = when (type) {
    TransactionType.INCOME -> Money.formatSigned(amount, currency)
    TransactionType.EXPENSE -> Money.formatSigned(-amount, currency)
    TransactionType.TRANSFER -> Money.format(amount, currency)
}

/** A budget's bar: blue, amber from the warning percentage in Settings, red once the limit is spent. */
@Composable
fun BudgetBar(spent: Long, limit: Long, warningPercent: Int, height: Dp = 6.dp) {
    val color = when (BudgetLevel.of(spent, limit, warningPercent)) {
        BudgetLevel.FINE -> AppTheme.colors.accent
        BudgetLevel.NEAR -> AppTheme.colors.warning
        BudgetLevel.FULL -> AppTheme.colors.expense
    }
    ProgressBar(if (limit > 0) spent.toFloat() / limit else 0f, color, height = height)
}

/** One transaction as a row inside a Section. */
@Composable
fun TransactionRow(item: TransactionDetails, currency: String, onClick: () -> Unit) {
    val tx = item.tx
    val c = AppTheme.colors
    val title = when {
        tx.payee.isNotBlank() -> tx.payee
        tx.type == TransactionType.TRANSFER -> "Transfer"
        else -> item.categoryName ?: "Uncategorised"
    }
    val subtitle = when (tx.type) {
        TransactionType.TRANSFER -> "${item.accountName} → ${item.toAccountName ?: "?"}"
        else -> listOfNotNull(item.categoryName, item.accountName).joinToString(" · ")
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (tx.type == TransactionType.TRANSFER) {
            EmojiBadge("🔄", c.secondaryLabel)
        } else {
            EmojiBadge(item.categoryEmoji ?: "❓", Color(item.categoryColor ?: 0xFF8E8E93))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppTheme.type.body, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = AppTheme.type.footnote, color = c.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            signedAmountText(tx.amount, tx.type, currency),
            style = AppTheme.type.body.copy(fontWeight = FontWeight.SemiBold).tabular(),
            color = signedAmountColor(tx.type),
            modifier = Modifier.padding(start = 12.dp).sensitive(),
        )
    }
}

/** Evenly spaced stats inside a card. */
@Composable
fun StatRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShapes.card)
            .background(AppTheme.colors.surface)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}
