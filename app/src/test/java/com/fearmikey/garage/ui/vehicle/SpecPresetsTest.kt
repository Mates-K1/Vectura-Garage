package com.fearmikey.garage.ui.vehicle

import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.CustomSpec
import com.fearmikey.garage.data.local.entity.CustomSpecGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun add_setsTheGroupOfThePresetGroup() {
        val result = SpecPresets.add(emptyList(), "Nominal power (W)", CustomSpecGroup.ENGINE)
        assertEquals(listOf(CustomSpec("Nominal power (W)", "", CustomSpecGroup.ENGINE)), result)
    }

    @Test
    fun presetGroups_carryTheirSectionKeys() {
        assertEquals(
            listOf(CustomSpecGroup.ENGINE, CustomSpecGroup.WHEELS, CustomSpecGroup.BATTERY, CustomSpecGroup.OTHER),
            SpecPresets.groups.map { it.groupKey },
        )
        assertEquals(CustomSpecGroup.ENGINE, SpecPresets.groupOf(R.string.spec_preset_nominal_power))
        assertEquals(CustomSpecGroup.BATTERY, SpecPresets.groupOf(R.string.spec_preset_capacity))
        assertEquals(CustomSpecGroup.WHEELS, SpecPresets.groupOf(R.string.spec_preset_tire_size))
        assertNull(SpecPresets.groupOf(R.string.specs_group_custom))
    }

    private val translations = mapOf(
        R.string.spec_preset_nominal_power to setOf("Nominal power (W)", "Potência nominal (W)"),
        R.string.spec_preset_capacity to setOf("Capacity (Ah)", "Capacidade (Ah)"),
        R.string.spec_preset_dimensions to setOf("Dimensions", "Dimensões"),
    )

    @Test
    fun effectiveGroup_explicitGroupWins() {
        val byLabel = SpecPresets.groupByLabel(translations)
        // A preset label moved to Body by the user stays in Body.
        assertEquals(CustomSpecGroup.BODY, SpecPresets.effectiveGroup(CustomSpec("Nominal power (W)", "800", "body"), byLabel))
        assertEquals(CustomSpecGroup.WEIGHTS, SpecPresets.effectiveGroup(CustomSpec("Payload", "120 kg", " Weights "), byLabel))
    }

    @Test
    fun effectiveGroup_legacyRowsFollowTheirPresetInAnyLanguage() {
        val byLabel = SpecPresets.groupByLabel(translations)
        // 1.7.0 rows had no group: the reporter's Portuguese "Potência nominal (W)" belongs to Engine.
        assertEquals(CustomSpecGroup.ENGINE, SpecPresets.effectiveGroup(CustomSpec("Potência nominal (W)", "500"), byLabel))
        assertEquals(CustomSpecGroup.ENGINE, SpecPresets.effectiveGroup(CustomSpec(" nominal power (w) ", "500"), byLabel))
        assertEquals(CustomSpecGroup.BATTERY, SpecPresets.effectiveGroup(CustomSpec("Capacidade (Ah)", "15"), byLabel))
        assertEquals(CustomSpecGroup.OTHER, SpecPresets.effectiveGroup(CustomSpec("Dimensões", "1x1"), byLabel))
    }

    @Test
    fun effectiveGroup_unknownOrHandTypedRowsGoToOther() {
        val byLabel = SpecPresets.groupByLabel(translations)
        assertEquals(CustomSpecGroup.OTHER, SpecPresets.effectiveGroup(CustomSpec("Chain size", "520"), byLabel))
        assertEquals(CustomSpecGroup.OTHER, SpecPresets.effectiveGroup(CustomSpec("Chain size", "520", "made-up"), byLabel))
        // An unknown key on a preset label still falls back to the preset's group.
        assertEquals(CustomSpecGroup.ENGINE, SpecPresets.effectiveGroup(CustomSpec("Nominal power (W)", "", "made-up"), byLabel))
    }

    @Test
    fun customSpecGroup_parse() {
        assertEquals(CustomSpecGroup.ENGINE, CustomSpecGroup.parse(" Engine "))
        assertNull(CustomSpecGroup.parse(""))
        assertNull(CustomSpecGroup.parse(null))
        assertNull(CustomSpecGroup.parse("drivetrain"))
    }
}
