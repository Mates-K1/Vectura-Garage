package com.fearmikey.garage.data.local

import com.fearmikey.garage.data.local.entity.CustomSpec
import com.fearmikey.garage.data.local.entity.VehicleSpecs
import com.fearmikey.garage.ui.vehicle.VehicleSpecsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomSpecsTest {
    private val converters = Converters()

    @Test
    fun customSpecs_roundTripThroughConverter() {
        val specs = listOf(CustomSpec("Chain size", "520"), CustomSpec("Tire PSI", "36 / 42"))
        assertEquals(specs, converters.toCustomSpecs(converters.fromCustomSpecs(specs)))
    }

    @Test
    fun customSpecs_toleratesMalformedOrDefaultJson() {
        assertEquals(emptyList<CustomSpec>(), converters.toCustomSpecs("[]"))
        assertEquals(emptyList<CustomSpec>(), converters.toCustomSpecs("not json"))
        assertEquals(emptyList<CustomSpec>(), converters.toCustomSpecs(null))
        assertEquals(listOf(CustomSpec("", "x")), converters.toCustomSpecs("""[{"value":"x"}]"""))
    }

    @Test
    fun normalize_blanksBecomeNullAndEmptyCustomRowsDropped() {
        val normalized = VehicleSpecsViewModel.normalize(
            VehicleSpecs(
                vehicleId = 1,
                engineHp = "  ",
                displacementL = " 0.65 ",
                customSpecs = listOf(CustomSpec(" ", ""), CustomSpec(" Chain ", " 520 ")),
            ),
        )
        assertNull(normalized.engineHp)
        assertEquals("0.65", normalized.displacementL)
        assertEquals(listOf(CustomSpec("Chain", "520")), normalized.customSpecs)
    }

    @Test
    fun isEmpty_considersCustomSpecs() {
        assertTrue(VehicleSpecs(vehicleId = 1).isEmpty())
        assertFalse(VehicleSpecs(vehicleId = 1, customSpecs = listOf(CustomSpec("Chain", "520"))).isEmpty())
    }

    @Test
    fun customSpecs_groupRoundTripsAndIsOmittedWhenNull() {
        val specs = listOf(CustomSpec("Nominal power (W)", "800", "engine"), CustomSpec("Chain size", "520"))
        val json = converters.fromCustomSpecs(specs)
        assertEquals(specs, converters.toCustomSpecs(json))
        // Ungrouped rows serialize exactly as before groups existed (older apps and the server read them).
        assertEquals("""[{"label":"Nominal power (W)","value":"800","group":"engine"},{"label":"Chain size","value":"520"}]""", json)
    }

    @Test
    fun customSpecs_jsonWithoutOrWithBlankGroupReadsAsNull() {
        assertEquals(listOf(CustomSpec("Range", "40 km", null)), converters.toCustomSpecs("""[{"label":"Range","value":"40 km"}]"""))
        assertEquals(listOf(CustomSpec("Range", "40 km", null)), converters.toCustomSpecs("""[{"label":"Range","value":"40 km","group":" "}]"""))
        assertEquals(listOf(CustomSpec("Range", "40 km", "battery")), converters.toCustomSpecs("""[{"label":"Range","value":"40 km","group":"battery"}]"""))
    }

    @Test
    fun normalize_keepsGroup() {
        val normalized = VehicleSpecsViewModel.normalize(
            VehicleSpecs(vehicleId = 1, customSpecs = listOf(CustomSpec(" Range ", " 40 ", "battery"), CustomSpec("Chain", "520", " "))),
        )
        assertEquals(listOf(CustomSpec("Range", "40", "battery"), CustomSpec("Chain", "520", null)), normalized.customSpecs)
    }
}
