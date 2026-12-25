package com.fearmikey.garage.ui.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/** Formats a raw mileage value for display with thousands separators, e.g. "15,230". */
fun Int.toDisplayMileage(): String = "%,d".format(this)

/** The number part of a currency pattern such as "¤#,##0.00". */
private val CURRENCY_PATTERN_NUMBER = Regex("[#0,.]+")

/**
 * Money for display in the app's language, with the user's chosen currency symbol placed and
 * separated the way that language does it: "$1,560.00" (English), "1.560,00 €" (German),
 * "1 560,00 €" (French). Display only: stored values, CSV/PDF data exports and sync keep plain
 * numbers. Currencies written after the amount in their own countries (PLN, CZK, HUF, SEK, NOK, DKK;
 * see [AppCurrency.isSymbolAfterAmount]) are always shown that way, with the language's separators:
 * "138.00 zł" (English), "138,00 zł" (Polish). [locale] defaults to the current app language (read on every call).
 */
fun formatMoney(
    amount: Double,
    currencySymbol: String,
    minFractionDigits: Int = 2,
    maxFractionDigits: Int = minFractionDigits,
    locale: Locale = Locale.getDefault(),
): String {
    // No symbol (e.g. a chart axis): just the number, without a dangling separator space.
    if (currencySymbol.isBlank()) return formatDecimal(amount, minFractionDigits, maxFractionDigits, locale)
    val format = NumberFormat.getCurrencyInstance(locale)
    if (format !is DecimalFormat) {
        val number = formatDecimal(amount, minFractionDigits, maxFractionDigits, locale)
        return if (AppCurrency.isSymbolAfterAmount(currencySymbol)) "$number\u00A0$currencySymbol" else currencySymbol + number
    }
    if (AppCurrency.isSymbolAfterAmount(currencySymbol)) {
        // Keep the language's digits and separators, but put the symbol (¤) after the number.
        val number = CURRENCY_PATTERN_NUMBER.find(format.toPattern())?.value ?: "#,##0.00"
        format.applyPattern("$number\u00A0¤")
    }
    // After applyPattern, which resets them.
    format.minimumFractionDigits = minFractionDigits
    format.maximumFractionDigits = maxOf(minFractionDigits, maxFractionDigits)
    val symbols = format.decimalFormatSymbols
    symbols.currencySymbol = currencySymbol
    format.decimalFormatSymbols = symbols
    return format.format(amount)
}

/** A price per unit, e.g. "$0.725/mi" or "0,4505 €/km"; prices keep 3 decimals by default. */
fun formatMoneyPerUnit(
    amount: Double,
    currencySymbol: String,
    unit: String,
    minFractionDigits: Int = 3,
    maxFractionDigits: Int = minFractionDigits,
    locale: Locale = Locale.getDefault(),
): String = "${formatMoney(amount, currencySymbol, minFractionDigits, maxFractionDigits, locale)}/$unit"

/** A plain number with the language's grouping and decimal separators, e.g. "1,234.5" / "1.234,5". */
fun formatDecimal(
    value: Double,
    minFractionDigits: Int,
    maxFractionDigits: Int = minFractionDigits,
    locale: Locale = Locale.getDefault(),
): String {
    val format = NumberFormat.getNumberInstance(locale)
    format.minimumFractionDigits = minFractionDigits
    format.maximumFractionDigits = maxOf(minFractionDigits, maxFractionDigits)
    return format.format(value)
}

/**
 * Editable text for a stored money amount in a form field: two decimals in the app language, like
 * the volume field ("25.00", "52,80" in German) instead of "25.0". A value with more precision keeps
 * it ("25.125"), so saving unchanged doesn't round it; "" for null.
 */
fun Double?.toMoneyInputText(locale: Locale = Locale.getDefault()): String {
    if (this == null) return ""
    val cents = String.format(locale, "%.2f", this)
    return if (cents.parseToDoubleOrNull() == this) cents else toString()
}

/**
 * Parses a string to a [Double] accepting both dot ('.') and comma (',') as decimal separators,
 * as well as handling strings with mixed separators (thousands vs decimal).
 */
fun String.parseToDoubleOrNull(): Double? {
    val trimmed = this.trim()
    if (trimmed.isEmpty()) return null

    val normalized = if (trimmed.contains(',') && trimmed.contains('.')) {
        val lastComma = trimmed.lastIndexOf(',')
        val lastDot = trimmed.lastIndexOf('.')
        if (lastComma > lastDot) {
            // EU style: 1.234,56 -> 1234.56
            trimmed.replace(".", "").replace(',', '.')
        } else {
            // US style: 1,234.56 -> 1234.56
            trimmed.replace(",", "")
        }
    } else {
        // Single separator (comma or dot) or none
        trimmed.replace(',', '.')
    }

    return normalized.toDoubleOrNull()
}

/**
 * Parses a string representing an integer (like mileage or odometer reading) accepting
 * numbers with thousands separators (commas, dots, spaces) or decimal numbers (e.g. 120,5 km -> 121).
 */
fun String.parseToIntOrNull(): Int? {
    val trimmed = this.trim()
    if (trimmed.isEmpty()) return null

    // Direct integer parse
    trimmed.toIntOrNull()?.let { return it }

    val hasComma = trimmed.contains(',')
    val hasDot = trimmed.contains('.')

    if (hasComma && !hasDot) {
        val parts = trimmed.split(',')
        if ((parts.size == 2) && (parts[1].length in 1..2)) {
            trimmed.replace(',', '.').toDoubleOrNull()?.let { return it.roundToInt() }
        }
    } else if (hasDot && !hasComma) {
        val parts = trimmed.split('.')
        if ((parts.size == 2) && (parts[1].length in 1..2)) {
            trimmed.toDoubleOrNull()?.let { return it.roundToInt() }
        }
    }

    return trimmed.filter { it.isDigit() }.toIntOrNull()
}

/**
 * Formats a user-entered mileage string with thousands separators (commas) as they type.
 * e.g. "12345" -> "12,345".
 */
fun formatMileageInput(input: String): String {
    val digits = input.filter(Char::isDigit)
    if (digits.isEmpty()) return ""
    val parsed = digits.toLongOrNull() ?: return digits
    return "%,d".format(parsed)
}

/**
 * Sanitizes raw mileage input to contain only digits, stripping leading zeros when followed by other digits,
 * while supporting decimal km/miles input (e.g. "120,5" -> "121").
 */
fun sanitizeMileageInput(input: String): String {
    val intValue = input.parseToIntOrNull()
    if (intValue != null) return intValue.toString()
    val digits = input.filter(Char::isDigit)
    if (digits.isEmpty()) return ""
    val trimmed = digits.dropWhile { it == '0' }
    return trimmed.ifEmpty { "0" }
}

/**
 * Raw text of a distance field that takes decimals, like a trip meter's "395.2" (persona testing:
 * [sanitizeMileageInput] dropped the decimal point while typing, so 395.2 became 3952). Keeps the
 * digits and one decimal separator, stored as [locale]'s own separator, with at most
 * [maxFractionDigits] digits after it. Either '.' or ',' typed by itself is taken as the decimal
 * separator (keyboards in comma locales often only offer '.'), except that a lone separator other
 * than the locale's followed by exactly three digits ("1,234" in English) is a thousands separator.
 * Text with both separators keeps the locale's own one as the decimal separator.
 */
fun sanitizeDecimalInput(input: String, locale: Locale = Locale.getDefault(), maxFractionDigits: Int = 2): String {
    val decimalSeparator = java.text.DecimalFormatSymbols.getInstance(locale).decimalSeparator
    val kept = input.filter { it.isDigit() || it == '.' || it == ',' }
    val separators = kept.filter { it == '.' || it == ',' }
    val decimalIndex = when {
        separators.isEmpty() -> -1
        // Both kinds: the locale's decimal separator wins and the other one is grouping
        // ("1,234.5" in English); a stray separator typed after the decimal one is dropped.
        separators.toSet().size > 1 ->
            kept.indexOf(decimalSeparator).takeIf { it >= 0 } ?: kept.indexOfLast { it == '.' || it == ',' }
        // Repeated decimal separator (typed twice): the first one counts, the rest are dropped.
        separators.length > 1 && separators[0] == decimalSeparator -> kept.indexOf(decimalSeparator)
        separators.length > 1 -> -1 // "1,234,567": grouping only
        else -> {
            val index = kept.indexOfFirst { it == '.' || it == ',' }
            val fraction = kept.length - index - 1
            if (kept[index] != decimalSeparator && fraction == 3) -1 else index
        }
    }
    val integerDigits = (if (decimalIndex >= 0) kept.substring(0, decimalIndex) else kept).filter(Char::isDigit)
    val integerPart = integerDigits.dropWhile { it == '0' }.ifEmpty { if (integerDigits.isNotEmpty() || decimalIndex >= 0) "0" else "" }
    if (decimalIndex < 0) return integerPart
    val fractionPart = kept.substring(decimalIndex + 1).filter(Char::isDigit).take(maxFractionDigits)
    return integerPart + decimalSeparator + fractionPart
}

/** Text for a stored decimal distance in a [sanitizeDecimalInput] field: up to two decimals, no grouping. */
fun decimalInputText(value: Double, locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getNumberInstance(locale)
    format.isGroupingUsed = false
    format.minimumFractionDigits = 0
    format.maximumFractionDigits = 2
    return format.format(value)
}

/**
 * Shows the integer part of a [sanitizeDecimalInput] value with [locale]'s grouping separator
 * ("1234,5" -> "1.234,5" in German) without changing the raw text or moving the cursor.
 */
class DecimalGroupingVisualTransformation(private val locale: Locale = Locale.getDefault()) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val symbols = java.text.DecimalFormatSymbols.getInstance(locale)
        val decimalIndex = raw.indexOf(symbols.decimalSeparator).let { if (it < 0) raw.length else it }
        val integerPart = raw.substring(0, decimalIndex)
        if (integerPart.length <= 3 || !integerPart.all(Char::isDigit)) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val grouped = StringBuilder()
        // Number of grouping characters inserted before each original offset in the integer part.
        val insertedBefore = IntArray(integerPart.length + 1)
        var inserted = 0
        integerPart.forEachIndexed { index, c ->
            if (index > 0 && (integerPart.length - index) % 3 == 0) {
                grouped.append(symbols.groupingSeparator)
                inserted++
            }
            insertedBefore[index] = inserted
            grouped.append(c)
        }
        insertedBefore[integerPart.length] = inserted
        val transformed = grouped.toString() + raw.substring(decimalIndex)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                return clamped + insertedBefore[clamped.coerceAtMost(integerPart.length)]
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transformed.length)
                var original = 0
                while (original < raw.length && originalToTransformed(original + 1) <= clamped) original++
                return original
            }
        }
        return TransformedText(AnnotatedString(transformed), mapping)
    }
}

/**
 * A [VisualTransformation] that formats numeric input (digits) with thousands separators (commas)
 * without altering the underlying raw digit string or shifting cursor position.
 */
class ThousandsSeparatorVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val originalText = text.text
        if (originalText.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }

        val formattedText = formatMileageInput(originalText)

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clampedOffset = offset.coerceIn(0, originalText.length)
                var digitCount = 0
                var transformedIndex = 0
                while ((transformedIndex < formattedText.length) && (digitCount < clampedOffset)) {
                    if (formattedText[transformedIndex].isDigit()) {
                        digitCount++
                    }
                    transformedIndex++
                }
                while ((transformedIndex < formattedText.length) && !formattedText[transformedIndex].isDigit()) {
                    transformedIndex++
                }
                return transformedIndex
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clampedOffset = offset.coerceIn(0, formattedText.length)
                var digitCount = 0
                for (i in 0 until clampedOffset) {
                    if (formattedText[i].isDigit()) {
                        digitCount++
                    }
                }
                return digitCount.coerceIn(0, originalText.length)
            }
        }

        return TransformedText(AnnotatedString(formattedText), offsetMapping)
    }
}
