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

/**
 * Money for display in the app's language, with the user's chosen currency symbol placed and
 * separated the way that language does it: "$1,560.00" (English), "1.560,00 €" (German),
 * "1 560,00 €" (French). Display only: stored values, CSV/PDF data exports and sync keep plain
 * numbers. [locale] defaults to the current app language (read on every call).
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
    format.minimumFractionDigits = minFractionDigits
    format.maximumFractionDigits = maxOf(minFractionDigits, maxFractionDigits)
    if (format !is DecimalFormat) {
        return currencySymbol + formatDecimal(amount, minFractionDigits, maxFractionDigits, locale)
    }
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
