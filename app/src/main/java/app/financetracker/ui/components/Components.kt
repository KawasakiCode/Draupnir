package app.financetracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.financetracker.data.db.TransactionDetails
import app.financetracker.domain.Money
import app.financetracker.domain.Period
import app.financetracker.domain.PeriodKind
import app.financetracker.domain.TransactionType
import app.financetracker.domain.label
import app.financetracker.ui.theme.expenseColor
import app.financetracker.ui.theme.incomeColor
import java.time.YearMonth
import java.util.Currency
import java.util.Locale

@Composable
fun MonthSwitcher(month: YearMonth, onMonthChange: (YearMonth) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Text(
            text = month.label(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { onMonthChange(month.plusMonths(1)) },
            enabled = month < YearMonth.now(),
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
        }
    }
}

/** Month / Year / All time selector with previous and next arrows. */
@Composable
fun PeriodSwitcher(period: Period, onChange: (Period) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        val kinds = PeriodKind.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            kinds.forEachIndexed { i, k ->
                SegmentedButton(
                    selected = period.kind == k,
                    onClick = { onChange(period.copy(kind = k)) },
                    shape = SegmentedButtonDefaults.itemShape(i, kinds.size),
                    icon = {},
                ) { Text(k.label, maxLines = 1) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onChange(period.previous()) }, enabled = period.canGoBack) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous")
            }
            Text(
                text = period.label,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onChange(period.next()) }, enabled = period.canGoForward) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next")
            }
        }
    }
}

/** Round coloured badge with an emoji, used for categories and accounts. */
@Composable
fun EmojiBadge(emoji: String, color: Color, size: Int = 40) {
    Box(
        modifier = Modifier.size(size.dp).background(color.copy(alpha = 0.22f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size * 0.45f).sp)
    }
}

@Composable
fun signedAmountColor(type: TransactionType): Color = when (type) {
    TransactionType.INCOME -> incomeColor
    TransactionType.EXPENSE -> expenseColor
    TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurfaceVariant
}

fun signedAmountText(amount: Long, type: TransactionType, currency: String): String = when (type) {
    TransactionType.INCOME -> Money.formatSigned(amount, currency)
    TransactionType.EXPENSE -> Money.formatSigned(-amount, currency)
    TransactionType.TRANSFER -> Money.format(amount, currency)
}

@Composable
fun TransactionRow(item: TransactionDetails, currency: String, onClick: () -> Unit) {
    val tx = item.tx
    val title = when {
        tx.payee.isNotBlank() -> tx.payee
        tx.type == TransactionType.TRANSFER -> "Transfer"
        else -> item.categoryName ?: "Uncategorised"
    }
    val subtitle = when (tx.type) {
        TransactionType.TRANSFER -> "${item.accountName} → ${item.toAccountName ?: "?"}"
        else -> listOfNotNull(item.categoryName, item.accountName).joinToString(" · ")
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            if (tx.type == TransactionType.TRANSFER) {
                EmojiBadge("🔄", MaterialTheme.colorScheme.secondary)
            } else {
                EmojiBadge(item.categoryEmoji ?: "❓", Color(item.categoryColor ?: 0xFF9E9E9E))
            }
        },
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Text(
                signedAmountText(tx.amount, tx.type, currency),
                color = signedAmountColor(tx.type),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
        },
    )
}

/** Card with a title row and optional action, used to build dashboard sections. */
@Composable
fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
        content()
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(24.dp),
    )
}

/** Label + value pair stacked vertically, e.g. "Income / €2,850.00". */
@Composable
fun StatColumn(label: String, value: String, color: Color, modifier: Modifier = Modifier, valueStyle: TextStyle = MaterialTheme.typography.titleMedium) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = valueStyle, color = color, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A read-only text field that opens a dropdown of options when tapped. */
@Composable
fun <T> SelectorField(
    label: String,
    selectedText: String,
    options: List<T>,
    optionText: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // Transparent overlay so a tap anywhere on the field opens the menu.
        Box(Modifier.matchParentSize().clickable { expanded = true })
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionText(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

private data class CurrencyOption(val code: String, val name: String, val symbol: String)

private val allCurrencies: List<CurrencyOption> by lazy {
    val locale = Locale.getDefault()
    Currency.getAvailableCurrencies()
        .map { CurrencyOption(it.currencyCode, it.getDisplayName(locale), it.getSymbol(locale)) }
        .sortedBy { it.name.lowercase(locale) }
}

private val popularCodes = listOf("EUR", "USD", "GBP", "TRY", "CHF", "JPY", "CAD", "AUD", "PLN", "SEK", "INR", "BRL")

@Composable
fun CurrencyPickerDialog(
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Choose currency",
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            val popular = popularCodes.mapNotNull { c -> allCurrencies.firstOrNull { it.code == c } }
            popular + allCurrencies.filterNot { it.code in popularCodes }
        } else {
            allCurrencies.filter { it.code.contains(q, true) || it.name.contains(q, true) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                    items(filtered, key = { it.code }) { c ->
                        ListItem(
                            modifier = Modifier.clickable { onPick(c.code) },
                            colors = ListItemDefaults.colors(
                                containerColor = if (c.code == selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            ),
                            headlineContent = { Text(c.name) },
                            supportingContent = { Text(c.code) },
                            trailingContent = { Text(c.symbol, style = MaterialTheme.typography.titleMedium) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Horizontal layout helper for evenly spaced stats. */
@Composable
fun StatRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}
