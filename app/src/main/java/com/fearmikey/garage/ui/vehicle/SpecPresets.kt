package com.fearmikey.garage.ui.vehicle

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.XmlResourceParser
import androidx.annotation.StringRes
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.CustomSpec
import java.util.Locale

/**
 * Grouped quick-add suggestions for the Specs editor (issue #116). Tapping one adds a
 * [CustomSpec] row with the label filled in and an empty value. No schema change: the row
 * stores the label text as shown when it was added, exactly like a manually typed custom row.
 * A preset counts as added when a row carries its label in any app language, so switching the
 * app language doesn't offer the same spec again.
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

    /** One preset as offered now: [label] in the current language, [aliases] in every app language. */
    data class Preset(val label: String, val aliases: Set<String> = emptySet())

    /**
     * Labels of the [presets] not yet present among [existing] rows: a row whose label matches the
     * preset's current label or any of its [Preset.aliases] (trimmed, case-insensitive) hides it.
     */
    fun missingPresets(presets: List<Preset>, existing: List<CustomSpec>): List<String> {
        val have = existing.mapTo(HashSet()) { key(it.label) }
        return presets.filter { p -> key(p.label) !in have && p.aliases.none { key(it) in have } }.map { it.label }
    }

    /**
     * Every preset label in every language listed in `res/xml/locales_config.xml`, keyed by string
     * resource. Read once per screen; 13 small configuration contexts.
     */
    @SuppressLint("AppBundleLocaleChanges") // Garage ships as a universal APK, never as language splits.
    fun translations(context: Context): Map<Int, Set<String>> {
        val ids = groups.flatMap { it.labelRes }
        val out = ids.associateWith { HashSet<String>() }
        for (tag in appLocaleTags(context)) {
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val res = context.createConfigurationContext(config).resources
            ids.forEach { out.getValue(it) += res.getString(it) }
        }
        return out
    }

    private fun appLocaleTags(context: Context): List<String> {
        val tags = ArrayList<String>()
        context.resources.getXml(R.xml.locales_config).use { parser ->
            while (parser.next() != XmlResourceParser.END_DOCUMENT) {
                if (parser.eventType == XmlResourceParser.START_TAG && parser.name == "locale") {
                    parser.getAttributeValue(ANDROID_NS, "name")?.let(tags::add)
                }
            }
        }
        return tags
    }

    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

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