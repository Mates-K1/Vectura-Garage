package com.fearmikey.garage.widget

import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TripWidgetLogicTest {

    @Test
    fun `quick actions stack labels under icons on medium rows only`() {
        assertTrue(canStackLabels(250f, 80f))
        assertFalse(canStackLabels(140f, 80f)) // two cells: icons only
        assertFalse(canStackLabels(250f, 50f)) // too short for icon + label
    }

    @Test
    fun `trip distance follows the unit system`() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            val imperial = tripWidgetDistance(1609.344 * 2.5, UnitSystem.IMPERIAL)
            val metric = tripWidgetDistance(10_000.0, UnitSystem.METRIC)
            assertTrue(imperial, imperial.startsWith("2.5") && imperial.contains("mi"))
            assertTrue(metric, metric.startsWith("10") && metric.contains("km"))
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `trip widget kind cycles through vehicles without an all-vehicles entry`() {
        assertFalse(WidgetKind.TRIP.allowAllVehicles)
        assertEquals(2L, nextWidgetVehicleSelection(listOf(1L, 2L), 1L, allowAll = WidgetKind.TRIP.allowAllVehicles))
    }
}
