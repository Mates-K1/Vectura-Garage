package com.fearmikey.garage.ui.fuel

import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class FuelGpsFormattingTest {

    @Test
    fun `trip distance is shown with one decimal in the user's unit`() {
        assertEquals("294.0 mi", formatTripDistance(294.0, UnitSystem.IMPERIAL, Locale.US))
        assertEquals("1,234.5 mi", formatTripDistance(1234.5, UnitSystem.UK_MIXED, Locale.US))
        assertEquals("160.9 km", formatTripDistance(100.0, UnitSystem.METRIC, Locale.US))
        assertEquals("160,9 km", formatTripDistance(100.0, UnitSystem.METRIC, Locale.GERMANY))
    }

    @Test
    fun `difference carries its sign and never shows minus zero`() {
        assertEquals("-2.0%", formatGpsDifference(-2.0, Locale.US))
        assertEquals("+0.4%", formatGpsDifference(0.36, Locale.US))
        assertEquals("0.0%", formatGpsDifference(-0.04, Locale.US))
        assertEquals("-1,7%", formatGpsDifference(-1.6667, Locale.GERMANY))
    }
}
