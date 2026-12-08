package app.financetracker.domain

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Money is always stored as a [Long] count of minor units (e.g. cents) to avoid
 * floating-point rounding errors. This object converts between minor units and text.
 */
object Money {

    /** Number of decimal places for a currency (EUR = 2, JPY = 0, BHD = 3). */
    fun digits(currencyCode: String): Int =
        runCatching { Currency.getInstance(currencyCode).defaultFractionDigits }
            .getOrNull()
            ?.takeIf { it >= 0 }
            ?: 2

    fun toDecimal(minor: Long, currencyCode: String): BigDecimal =
        BigDecimal.valueOf(minor, digits(currencyCode))

    /** Locale-aware currency text, e.g. "€12.40" or "12,40 €". */
    fun format(minor: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String {
        val nf = NumberFormat.getCurrencyInstance(locale)
        runCatching { nf.currency = Currency.getInstance(currencyCode) }
        val d = digits(currencyCode)
        nf.minimumFractionDigits = d
        nf.maximumFractionDigits = d
        return nf.format(toDecimal(minor, currencyCode))
    }

    /** Like [format] but always shows a sign: "+€5.00" / "−€5.00". */
    fun formatSigned(minor: Long, currencyCode: String, locale: Locale = Locale.getDefault()): String {
        val abs = format(kotlin.math.abs(minor), currencyCode, locale)
        return when {
            minor > 0 -> "+$abs"
            minor < 0 -> "−$abs"
            else -> abs
        }
    }

    /** Plain number for an input field, e.g. 1240 -> "12.40". */
    fun toInputText(minor: Long, currencyCode: String): String =
        if (minor == 0L) "" else toDecimal(minor, currencyCode).toPlainString()

    /**
     * Parses user input into minor units. Accepts "12.40", "12,40", "1.234,50", "1,234.50".
     * The last '.' or ',' is treated as the decimal separator. Returns null for invalid,
     * negative or over-precise input.
     */
    fun parse(text: String, currencyCode: String): Long? {
        val cleaned = text.trim().filterNot { it.isWhitespace() || it == ' ' || it == '\'' }
        if (cleaned.isEmpty()) return null
        val lastSep = maxOf(cleaned.lastIndexOf('.'), cleaned.lastIndexOf(','))
        val normalized = if (lastSep < 0) {
            cleaned
        } else {
            val intPart = cleaned.substring(0, lastSep).replace(".", "").replace(",", "")
            val fracPart = cleaned.substring(lastSep + 1)
            if (fracPart.isEmpty()) intPart else "$intPart.$fracPart"
        }
        if (normalized.isEmpty() || !normalized.all { it.isDigit() || it == '.' }) return null
        val value = normalized.toBigDecimalOrNull() ?: return null
        val d = digits(currencyCode)
        if (value.signum() < 0 || value.stripTrailingZeros().scale() > d) return null
        return runCatching { value.setScale(d).unscaledValue().longValueExact() }.getOrNull()
    }

    fun symbol(currencyCode: String, locale: Locale = Locale.getDefault()): String =
        runCatching { Currency.getInstance(currencyCode).getSymbol(locale) }.getOrDefault(currencyCode)
}
