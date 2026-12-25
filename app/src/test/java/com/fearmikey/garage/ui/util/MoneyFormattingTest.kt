package com.fearmikey.garage.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class MoneyFormattingTest {

    /** The JDK puts a no-break space between number and symbol; compare with plain spaces. */
    private fun String.plain() = replace('\u00A0', ' ').replace('\u202F', ' ')

    @Test
    fun `english totals get thousands separators and a leading symbol`() {
        assertEquals("$1,560.00", formatMoney(1560.0, "$", locale = Locale.US))
        assertEquals("$42,005.85", formatMoney(42005.85, "$", locale = Locale.US))
        assertEquals("$0.00", formatMoney(0.0, "$", locale = Locale.US))
    }

    @Test
    fun `german puts the symbol after the number with german separators`() {
        assertEquals("619,39 €", formatMoney(619.39, "€", locale = Locale.GERMANY).plain())
        assertEquals("42.005,85 €", formatMoney(42005.85, "€", locale = Locale.GERMANY).plain())
        // Language-only locale (how the in-app language can arrive) behaves the same.
        assertEquals("1.560,00 $", formatMoney(1560.0, "$", locale = Locale.GERMAN).plain())
    }

    @Test
    fun `the app's chosen symbol wins over the locale's own currency`() {
        assertEquals("£12.50", formatMoney(12.5, "£", locale = Locale.US))
        assertEquals("12,50 £", formatMoney(12.5, "£", locale = Locale.GERMANY).plain())
    }

    @Test
    fun `per unit prices keep three decimals and localize the separator`() {
        assertEquals("$0.725/mi", formatMoneyPerUnit(0.725, "$", "mi", locale = Locale.US))
        assertEquals("0,725 €/km", formatMoneyPerUnit(0.725, "€", "km", locale = Locale.GERMANY).plain())
        assertEquals("$3.500/gal", formatMoneyPerUnit(3.5, "$", "gal", locale = Locale.US))
    }

    @Test
    fun `a fraction range drops only the trailing zeros beyond the minimum`() {
        assertEquals("$0.725/mi", formatMoneyPerUnit(0.725, "$", "mi", 2, 4, Locale.US))
        assertEquals("0,4505 €/km", formatMoneyPerUnit(0.4505, "€", "km", 2, 4, Locale.GERMANY).plain())
        assertEquals("$0.70/mi", formatMoneyPerUnit(0.7, "$", "mi", 2, 4, Locale.US))
    }

    @Test
    fun `koruna, zloty, forint and krone go after the amount in every language`() {
        for (code in listOf("PLN", "CZK", "HUF", "SEK", "NOK", "DKK")) {
            val symbol = AppCurrency.fromCode(code).symbol
            // English UI (issue #150): was "zł138.00".
            assertEquals("138.00\u00A0$symbol", formatMoney(138.0, symbol, locale = Locale.US))
            assertEquals("2,299.00\u00A0$symbol", formatMoney(2299.0, symbol, locale = Locale.UK))
            assertEquals("-5.00\u00A0$symbol", formatMoney(-5.0, symbol, locale = Locale.US))
            // Languages that put the symbol first for their own currency.
            for (tag in listOf("nl", "tr", "pt-BR", "zh-CN")) {
                val text = formatMoney(138.0, symbol, locale = Locale.forLanguageTag(tag))
                assertEquals("$code in $tag: $text", true, text.endsWith("\u00A0$symbol") && text.first() == '1')
            }
        }
        assertEquals("138,00 zł", formatMoney(138.0, "zł", locale = Locale.forLanguageTag("pl")).plain())
        assertEquals("2 299,00 Kč", formatMoney(2299.0, "Kč", locale = Locale.forLanguageTag("cs")).plain())
        assertEquals("2.299,00 kr", formatMoney(2299.0, "kr", locale = Locale.GERMANY).plain())
    }

    @Test
    fun `symbol after the amount also applies to unit prices`() {
        assertEquals("6.500 zł/L", formatMoneyPerUnit(6.5, "zł", "L", locale = Locale.US).plain())
        assertEquals("6,500 zł/L", formatMoneyPerUnit(6.5, "zł", "L", locale = Locale.forLanguageTag("pl")).plain())
        assertEquals("0.89 zł/km", formatMoneyPerUnit(0.89, "zł", "km", 2, 4, Locale.US).plain())
        assertEquals("0.8925 zł/km", formatMoneyPerUnit(0.8925, "zł", "km", 2, 4, Locale.US).plain())
    }

    @Test
    fun `only those six currencies have the symbol after the amount`() {
        // formatMoney only gets the symbol, so no other currency may share one of theirs.
        val after = AppCurrency.SUPPORTED_CURRENCIES.filter { AppCurrency.isSymbolAfterAmount(it.symbol) }.map { it.code }
        assertEquals(setOf("PLN", "CZK", "HUF", "SEK", "NOK", "DKK"), after.toSet())
        for (currency in AppCurrency.SUPPORTED_CURRENCIES.filterNot { it.code in after }) {
            val text = formatMoney(138.0, currency.symbol, locale = Locale.US)
            assertEquals("${currency.code}: $text", true, text.startsWith(currency.symbol))
        }
    }

    @Test
    fun `no symbol gives just the number`() {
        assertEquals("1,234.50", formatMoney(1234.5, "", locale = Locale.US))
        assertEquals("1.234,50", formatMoney(1234.5, " ", locale = Locale.GERMANY))
    }

    @Test
    fun `plain decimals use the language's separators`() {
        assertEquals("1,234.5", formatDecimal(1234.5, 1, locale = Locale.US))
        assertEquals("1.234,5", formatDecimal(1234.5, 1, locale = Locale.GERMANY))
    }
}
