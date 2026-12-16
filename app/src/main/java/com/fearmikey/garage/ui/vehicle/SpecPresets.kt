package com.fearmikey.garage.ui.vehicle

import androidx.annotation.StringRes
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.CustomSpec

/**
 * Grouped quick-add suggestions for the Specs editor (issue #116). Tapping one adds a
 * [CustomSpec] row with the label filled in and an empty value. No schema change: the row
 * stores the label text as shown when it was added, exactly like a manually typed custom row.
 */
data class SpecPresetGroup(
    @StringRes val titleRes: Int,
    @StringRes val labelRes: List<Int>,
)

object SpecPresets {

    val groups: List<SpecPresetGroup> = listOf(
        SpecPresetGroup(
            R.string.spec_preset_group_motor,
            listOf(
                R.string.spec_preset_motor_count,
                R.string.spec_preset_nominal_power,
                R.string.spec_preset_peak_power,
                R.string.spec_preset_top_speed,
                R.string.spec_preset_motor_serial,
                R.string.spec_preset_controller_serial,
                R.string.spec_preset_display_serial,
            ),
        ),
        SpecPresetGroup(
            R.string.spec_preset_group_wheels,
            listOf(
                R.string.spec_preset_tire_type,
                R.string.spec_preset_tire_size,
                R.string.spec_preset_brake_type,
                R.string.spec_preset_brake_count,
                R.string.spec_preset_suspension_type,
                R.string.spec_preset_suspension_size,
            ),
        ),
        SpecPresetGroup(
            R.string.spec_preset_group_battery,
            listOf(
                R.string.spec_preset_nominal_voltage,
                R.string.spec_preset_max_voltage,
                R.string.spec_preset_capacity,
                R.string.spec_preset_charge_time,
                R.string.spec_preset_range,
            ),
        ),
        SpecPresetGroup(
            R.string.spec_preset_group_other,
            listOf(
                R.string.spec_preset_dimensions,
                R.string.spec_preset_recommended_load,
                R.string.spec_preset_max_load,
                R.string.spec_preset_water_resistance,
            ),
        ),
    )

    private fun key(label: String) = label.trim().lowercase()

    /** Preset labels not yet present among [existing] rows (trimmed, case-insensitive match). */
    fun missing(labels: List<String>, existing: List<CustomSpec>): List<String> {
        val have = existing.mapTo(HashSet()) { key(it.label) }
        return labels.filter { key(it) !in have }
    }

    /** Appends an empty-valued row for [label] unless a row with that label already exists. */
    fun add(existing: List<CustomSpec>, label: String): List<CustomSpec> =
        if (missing(listOf(label), existing).isEmpty()) existing else existing + CustomSpec(label = label.trim())

    /** Suggestions start expanded for EVs and motorcycles; other vehicles get them behind a toggle. */
    fun expandedByDefault(isMotorcycle: Boolean, isElectric: Boolean): Boolean = isMotorcycle || isElectric
}
