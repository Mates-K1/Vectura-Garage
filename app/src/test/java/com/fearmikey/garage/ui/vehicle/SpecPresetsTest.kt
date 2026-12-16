package com.fearmikey.garage.ui.vehicle

import com.fearmikey.garage.data.local.entity.CustomSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecPresetsTest {

    @Test
    fun add_appendsLabelOnlyRow() {
        val result = SpecPresets.add(listOf(CustomSpec("Chain", "520")), "Nominal power (W)")
        assertEquals(listOf(CustomSpec("Chain", "520"), CustomSpec("Nominal power (W)", "")), result)
    }

    @Test
    fun add_skipsLabelAlreadyPresentIgnoringCaseAndSpaces() {
        val existing = listOf(CustomSpec(" nominal POWER (w) ", "800"))
        assertSame(existing, SpecPresets.add(existing, "Nominal power (W)"))
    }

    @Test
    fun missing_hidesPresetsAlreadyAdded() {
        val labels = listOf("Motor count", "Top speed", "Range")
        val existing = listOf(CustomSpec("Top speed", "50 km/h"), CustomSpec("range", ""))
        assertEquals(listOf("Motor count"), SpecPresets.missing(labels, existing))
    }

    @Test
    fun missingPresets_hidesPresetAddedInAnotherLanguage() {
        // Added as "Tire size" in English, then the app switched to German.
        val existing = listOf(CustomSpec("Tire size", "225/40R18"))
        val presets = listOf(
            SpecPresets.Preset("Reifengröße", setOf("Tire size", "Reifengröße", "Rozmiar opon")),
            SpecPresets.Preset("Reifentyp", setOf("Tire type", "Reifentyp")),
        )
        assertEquals(listOf("Reifentyp"), SpecPresets.missingPresets(presets, existing))
    }

    @Test
    fun missingPresets_matchesCurrentLabelWithoutAliases() {
        val existing = listOf(CustomSpec(" top SPEED ", ""))
        val presets = listOf(SpecPresets.Preset("Top speed"), SpecPresets.Preset("Range"))
        assertEquals(listOf("Range"), SpecPresets.missingPresets(presets, existing))
    }

    @Test
    fun groups_coverEveryRequestedPresetWithoutDuplicates() {
        assertEquals(4, SpecPresets.groups.size)
        val all = SpecPresets.groups.flatMap { it.labelRes }
        assertEquals(22, all.size)
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun expandedByDefault_forEvsAndMotorcyclesOnly() {
        assertTrue(SpecPresets.expandedByDefault(isMotorcycle = true, isElectric = false))
        assertTrue(SpecPresets.expandedByDefault(isMotorcycle = false, isElectric = true))
        assertFalse(SpecPresets.expandedByDefault(isMotorcycle = false, isElectric = false))
    }
}