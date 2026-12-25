package com.fearmikey.garage.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.fearmikey.garage.ui.util.AppCurrency

/**
 * Currency symbol in front of a money input field, or null for the currencies written after the
 * amount ([AppCurrency.isSymbolAfterAmount]), which [moneySuffix] shows instead. Pass both to the field.
 */
fun moneyPrefix(currencySymbol: String): (@Composable () -> Unit)? =
    if (AppCurrency.isSymbolAfterAmount(currencySymbol)) null else ({ Text(currencySymbol) })

/** Counterpart of [moneyPrefix]; [perUnit] is what the amount is per, e.g. "km" gives "/km" or "zł/km". */
fun moneySuffix(currencySymbol: String, perUnit: String? = null): (@Composable () -> Unit)? {
    val symbol = if (AppCurrency.isSymbolAfterAmount(currencySymbol)) currencySymbol else ""
    val text = symbol + perUnit?.let { "/$it" }.orEmpty()
    return if (text.isEmpty()) null else ({ Text(text) })
}
