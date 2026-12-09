package app.financetracker.ui.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.financetracker.ui.theme.AppTheme
import app.financetracker.ui.theme.Motion
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JavaTextStyle
import java.time.temporal.WeekFields
import java.util.Currency
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Date
// ---------------------------------------------------------------------------------------------

/** A month calendar in a sheet. Future days cannot be picked when [allowFuture] is false. */
@Composable
fun DatePickerSheet(
    selected: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
    allowFuture: Boolean = true,
) {
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    var forward by remember { mutableStateOf(true) }
    val today = LocalDate.now()
    val locale = Locale.getDefault()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val c = AppTheme.colors

    AppSheet(onDismissRequest = onDismissRequest, header = { SheetHeader("Date", onCancel = onDismissRequest) }) {
        Column(
            Modifier.fillMaxWidth().clip(app.financetracker.ui.theme.AppShapes.card).background(c.surface).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${month.month.getDisplayName(JavaTextStyle.FULL_STANDALONE, locale)} ${month.year}",
                    style = AppTheme.type.headline,
                    color = c.label,
                    modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                RoundIcon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month") { forward = false; month = month.minusMonths(1) }
                RoundIcon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    "Next month",
                    enabled = allowFuture || month < YearMonth.from(today),
                ) { forward = true; month = month.plusMonths(1) }
            }
            Row {
                (0 until 7).forEach { i ->
                    val dow = firstDay.plus(i.toLong())
                    Text(
                        dow.getDisplayName(JavaTextStyle.SHORT, locale).uppercase(locale),
                        style = AppTheme.type.caption2,
                        color = c.tertiaryLabel,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            AnimatedContent(
                targetState = month,
                transitionSpec = {
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(Motion.smooth()) { it * dir } + fadeIn(Motion.fade()))
                        .togetherWith(slideOutHorizontally(Motion.smooth()) { -it * dir } + fadeOut(Motion.fade()))
                        .using(SizeTransform(clip = true) { _, _ -> Motion.smooth() })
                },
                label = "month",
            ) { m ->
                MonthGrid(m, firstDay, selected, today, allowFuture, onPick)
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    firstDay: DayOfWeek,
    selected: LocalDate,
    today: LocalDate,
    allowFuture: Boolean,
    onPick: (LocalDate) -> Unit,
) {
    val c = AppTheme.colors
    val lead = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val cells = lead + month.lengthOfMonth()
    Column {
        for (week in 0 until (cells + 6) / 7) {
            Row {
                for (col in 0 until 7) {
                    val day = week * 7 + col - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (day in 1..month.lengthOfMonth()) {
                            val date = month.atDay(day)
                            val isSelected = date == selected
                            val enabled = allowFuture || !date.isAfter(today)
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) c.accent else Color.Transparent)
                                    .clickable(enabled) { onPick(date) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    day.toString(),
                                    style = AppTheme.type.body.copy(
                                        fontWeight = if (isSelected || date == today) FontWeight.SemiBold else FontWeight.Normal,
                                    ),
                                    color = when {
                                        isSelected -> c.onAccent
                                        !enabled -> c.tertiaryLabel
                                        date == today -> c.accent
                                        else -> c.label
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (enabled) c.accent else c.tertiaryLabel, modifier = Modifier.size(28.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// Currency
// ---------------------------------------------------------------------------------------------

private data class CurrencyOption(val code: String, val name: String, val symbol: String)

private val allCurrencies: List<CurrencyOption> by lazy {
    val locale = Locale.getDefault()
    Currency.getAvailableCurrencies()
        .map { CurrencyOption(it.currencyCode, it.getDisplayName(locale), it.getSymbol(locale)) }
        .sortedBy { it.name.lowercase(locale) }
}

private val popularCodes = listOf("EUR", "USD", "GBP", "TRY", "CHF", "JPY", "CAD", "AUD", "PLN", "SEK", "INR", "BRL")

@Composable
fun CurrencyPickerSheet(
    selected: String,
    onPick: (String) -> Unit,
    onDismissRequest: () -> Unit,
    title: String = "Currency",
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim()
        if (q.isEmpty()) {
            val popular = popularCodes.mapNotNull { code -> allCurrencies.firstOrNull { it.code == code } }
            popular + allCurrencies.filterNot { it.code in popularCodes }
        } else {
            allCurrencies.filter { it.code.contains(q, true) || it.name.contains(q, true) }
        }
    }
    AppSheet(onDismissRequest = onDismissRequest, header = {
        Column {
            SheetHeader(title, onCancel = onDismissRequest)
            SearchField(query, { query = it }, "Search", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
        }
    }) {
        if (filtered.isEmpty()) EmptyMessage("No currency matches “$query”.")
        Section {
            // Long lists are capped; searching narrows them down.
            filtered.take(80).forEach { cur ->
                key(cur.code) {
                    CheckRow(
                        title = cur.name,
                        subtitle = "${cur.code} · ${cur.symbol}",
                        selected = cur.code == selected,
                        onClick = { onPick(cur.code) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Numbers
// ---------------------------------------------------------------------------------------------

/**
 * Text whose characters roll vertically when they change, like Apple's numeric text
 * transition. Used for the big amounts that change when the period changes.
 */
@Composable
fun NumericText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.heightIn(min = 1.dp)) {
        val chars = text.toList()
        chars.forEachIndexed { i, ch ->
            // Keyed from the right, so digits keep their place value when the length changes.
            key(chars.size - i) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        (slideInVertically(Motion.snappy()) { it / 2 } + fadeIn(Motion.fade()))
                            .togetherWith(slideOutVertically(Motion.snappy()) { -it / 2 } + fadeOut(Motion.fade()))
                            .using(SizeTransform(clip = false) { _, _ -> Motion.snappy() })
                    },
                    label = "digit",
                ) { Text(it.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            }
        }
    }
}
