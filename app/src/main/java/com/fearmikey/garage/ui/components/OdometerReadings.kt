package com.fearmikey.garage.ui.components

import com.fearmikey.garage.ui.fuel.OdometerReading
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Why an odometer reading doesn't fit the vehicle's other readings (issue #118). */
sealed interface OdometerConflict {
    /** Canonical miles of the reading it clashes with. */
    val otherMiles: Double

    /** A record dated before the entry has a higher reading. */
    data class EarlierHigher(override val otherMiles: Double, val otherDate: Long) : OdometerConflict

    /** A record dated after the entry has a lower reading. */
    data class LaterLower(override val otherMiles: Double, val otherDate: Long) : OdometerConflict

    /** Nothing dated to compare with, but the entry is below the vehicle's initial mileage. */
    data class BelowLatest(override val otherMiles: Double) : OdometerConflict
}

/** Pure rules for odometer readings shared by the odometer dialogs and the dashboard. */
object OdometerReadings {

    /** Readings within this many miles count as equal (km input is rounded when converted). */
    private const val TOLERANCE_MILES = 1.0

    /**
     * The vehicle's known odometer: its highest logged reading, or the initial mileage entered
     * on the vehicle when nothing has been logged yet (null when neither exists).
     */
    fun knownMileage(latestReading: Double?, initialMileage: Double?): Double? =
        latestReading?.takeIf { it > 0 } ?: initialMileage?.takeIf { it > 0 }

    /** True when [newMiles] is lower than [latestMiles], which odometers don't normally do. */
    fun isBelowLatest(newMiles: Double, latestMiles: Double?): Boolean =
        latestMiles != null && newMiles < latestMiles - TOLERANCE_MILES

    /**
     * Checks a reading of [newMiles] dated [date] against the vehicle's other [readings] by date:
     * a record from an earlier day with a higher reading, or one from a later day with a lower
     * reading, is a conflict. Readings from the same day carry no time of day, so they never
     * conflict. Backdated entries that fit the timeline pass.
     *
     * - [editing]: the stored record being edited. It is left out of [readings], and an edit
     *   that keeps its day and reading is never flagged (the user already accepted it).
     * - [initialMileage]: the vehicle's initial mileage, used only when there is no other
     *   reading to compare with (it has no date).
     *
     * Readings of 0 or less mean "unknown" and are ignored. Returns null when nothing conflicts.
     */
    fun findConflict(
        newMiles: Double,
        date: Long,
        readings: List<OdometerReading>,
        editing: OdometerReading? = null,
        initialMileage: Double? = null,
        zone: ZoneId = ZoneId.systemDefault(),
    ): OdometerConflict? {
        if (newMiles <= 0) return null
        val day = date.toLocalDate(zone)
        if (editing != null && editing.date.toLocalDate(zone) == day &&
            kotlin.math.abs(editing.mileage - newMiles) <= TOLERANCE_MILES
        ) {
            return null
        }
        val others = readings.filter { it.mileage > 0 && !it.isSameRecord(editing) }
        if (others.isEmpty()) {
            val initial = initialMileage?.takeIf { it > 0 } ?: return null
            return if (isBelowLatest(newMiles, initial)) OdometerConflict.BelowLatest(initial) else null
        }
        val earlierHigher = others
            .filter { it.date.toLocalDate(zone).isBefore(day) }
            .maxByOrNull { it.mileage }
        if (earlierHigher != null && newMiles < earlierHigher.mileage - TOLERANCE_MILES) {
            return OdometerConflict.EarlierHigher(earlierHigher.mileage, earlierHigher.date)
        }
        val laterLower = others
            .filter { it.date.toLocalDate(zone).isAfter(day) }
            .minByOrNull { it.mileage }
        if (laterLower != null && newMiles > laterLower.mileage + TOLERANCE_MILES) {
            return OdometerConflict.LaterLower(laterLower.mileage, laterLower.date)
        }
        return null
    }

    private fun Long.toLocalDate(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
}
