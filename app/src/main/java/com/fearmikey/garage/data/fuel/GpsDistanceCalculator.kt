package com.fearmikey.garage.data.fuel

import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.ui.util.UnitSystem
import java.time.Instant
import java.time.ZoneId

/**
 * One recorded trip as the GPS math sees it: its time span (epoch ms) and its distance in canonical
 * miles. Built from a TripRecord by the caller, which owns the unit conversion (see
 * [GpsDistanceCalculator]).
 */
data class TripSpan(val start: Long, val end: Long, val miles: Double)

/** Trip distance attributed to one time window (see [GpsDistanceCalculator.tripMilesIn]). */
data class TripWindowDistance(
    val miles: Double,
    /** Trips that overlap the window at all. */
    val tripCount: Int,
    /** Of those, trips that also run outside it (a fill-up happened during the trip); counted pro rata. */
    val splitTripCount: Int,
) {
    /** At least one recorded trip with a distance falls in the window. */
    val isCovered: Boolean get() = (tripCount > 0) && (miles > 0.0)

    companion object {
        val NONE = TripWindowDistance(0.0, 0, 0)
    }
}

/** GPS vs. odometer distance between two consecutive fill-ups ([previous] -> [record]). */
data class GpsInterval(
    val previous: FuelRecord,
    val record: FuelRecord,
    /** `record.mileage - previous.mileage`. */
    val odometerMiles: Double,
    val trips: TripWindowDistance,
) {
    val gpsMiles: Double get() = trips.miles

    /** Either reading was estimated from trips (phase 2), so the odometer distance isn't an independent measurement. */
    val odometerEstimated: Boolean get() = previous.isOdometerEstimated || record.isOdometerEstimated

    /**
     * (GPS - odometer) / odometer in percent: negative when the trips add up to less than the
     * odometer moved. Null when the interval isn't covered, the odometer didn't move forward, or
     * either reading is a GPS estimate (comparing GPS with itself means nothing).
     */
    val differencePercent: Double?
        get() = if (trips.isCovered && (odometerMiles > 0.0) && !odometerEstimated) {
            (gpsMiles - odometerMiles) / odometerMiles * 100.0
        } else {
            null
        }
}

/** Consumption of one full-to-full segment measured with trip distance instead of the odometer. */
data class GpsEconomyEntry(
    val record: FuelRecord,
    val gpsMiles: Double,
    val gallonsUsed: Double,
) {
    val mpg: Double get() = gpsMiles / gallonsUsed
}

/** Everything the fuel list shows from GPS, keyed by the id of the fill-up that ends the interval/segment. */
data class GpsFuelSummary(
    val intervals: Map<Long, GpsInterval> = emptyMap(),
    val economy: Map<Long, GpsEconomyEntry> = emptyMap(),
)

/**
 * One dated odometer reading of any kind (fill-up, charge, maintenance record, odometer check-in)
 * that a GPS estimate can start from. [miles] is canonical.
 */
data class OdometerBase(val date: Long, val miles: Double)

/**
 * An odometer reading estimated as the latest earlier reading of any kind ([base]) + the trip
 * distance since then (phase 2).
 */
data class GpsOdometerEstimate(
    val base: OdometerBase,
    val trips: TripWindowDistance,
) {
    val miles: Double get() = base.miles + trips.miles
}

/**
 * Trip distance between fill-ups (issue #113, phase 1).
 *
 * **What counts.** Every trip record of the vehicle (GPS trips saved by TripTrackingService and
 * trips typed into the Trip Logger alike: both are "recorded trip distance"). A fill-up interval
 * runs from the previous fill-up's time (exclusive) to this fill-up's time (inclusive). Fill-ups
 * are ordered by odometer, as [FuelEconomyCalculator] orders them. A trip lying inside the window
 * counts in full; a trip that runs across a fill-up (the user fuelled without stopping the trip) is
 * split by the share of its duration on each side; a trip with no duration (start = end) counts in
 * the window that contains its time. Trip distances must already be canonical miles.
 *
 * **Day-only dates.** A fill-up whose date was picked in the date picker is stored at local midnight
 * and carries no time of day. Such a date (exactly local midnight) is treated as the END of that day,
 * so trips on the same day count toward that fill-up.
 *
 * **Covered.** An interval is covered when at least one trip with a distance overlaps it
 * ([TripWindowDistance.isCovered]). Nothing can prove that every drive was recorded; a large
 * GPS-vs-odometer difference is the visible sign of a missed trip.
 *
 * **Consumption.** GPS consumption uses the same full-to-full segments as
 * [FuelEconomyCalculator.entriesFor]: partial fill-ups roll their fuel into the next full tank, a
 * missed fill-up drops its segment, odometer gaps are skipped. A segment gets a GPS figure only when
 * every fill-up interval inside it is covered. The distance comparison itself is shown for missed
 * fill-ups too (both distances are still real; only the fuel is unknown).
 *
 * **Estimated odometers (phase 2).** A fill-up saved without an odometer stores the latest earlier
 * odometer reading of any kind (fill-up, charge, maintenance, check-in) + the trip distance since
 * then ([estimateOdometer]) and is flagged OdometerSource.GPS_ESTIMATE. Persona testing found the
 * estimate built on the last fill-up even when newer check-ins existed, which saved a lower odometer.
 * Intervals touching such a reading show no difference in %.
 */
object GpsDistanceCalculator {

    /**
     * The instant a fill-up's [date] stands for: the date itself, or the end of that local day when
     * it is a day-only date (exactly local midnight in [zone]).
     */
    fun boundaryTime(date: Long, zone: ZoneId): Long {
        val local = Instant.ofEpochMilli(date).atZone(zone)
        val startOfDay = local.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        if (startOfDay != date) return date
        val nextDay = local.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return nextDay - 1
    }

    /**
     * [TripSpan]s for trip records. TripRecord.calculatedDistance is stored in canonical miles
     * ([TripUnits], DECISIONS.md D7), so switching units never changes the GPS figures; [unitSystem]
     * only reads an older row that hasn't been converted yet, the same way the Trip Logger lists it.
     */
    fun tripSpans(trips: List<TripRecord>, unitSystem: UnitSystem): List<TripSpan> =
        trips.map { TripSpan(it.startDate, it.endDate, TripUnits.miles(it, unitSystem)) }

    /** Trip distance in the window ([fromExclusive], [toInclusive]]; see the class doc for the rules. */
    fun tripMilesIn(trips: List<TripSpan>, fromExclusive: Long, toInclusive: Long): TripWindowDistance {
        if (toInclusive <= fromExclusive) return TripWindowDistance.NONE
        var miles = 0.0
        var count = 0
        var split = 0
        for (trip in trips) {
            if (trip.miles <= 0.0) continue
            val start = minOf(trip.start, trip.end)
            val end = maxOf(trip.start, trip.end)
            if (end == start) {
                if ((start > fromExclusive) && (start <= toInclusive)) {
                    miles += trip.miles
                    count++
                }
                continue
            }
            val overlap = minOf(end, toInclusive) - maxOf(start, fromExclusive)
            if (overlap <= 0) continue
            val share = overlap.toDouble() / (end - start).toDouble()
            miles += trip.miles * share
            count++
            if (share < 1.0) split++
        }
        return TripWindowDistance(miles, count, split)
    }

    /** GPS intervals and GPS consumption for one vehicle's fill-ups and trips. */
    fun summarize(records: List<FuelRecord>, trips: List<TripSpan>, zone: ZoneId): GpsFuelSummary {
        if (records.size < 2 || trips.isEmpty()) return GpsFuelSummary()
        val sorted = records.sortedBy { it.mileage }
        val intervals = LinkedHashMap<Long, GpsInterval>()
        for (i in 1 until sorted.size) {
            val previous = sorted[i - 1]
            val record = sorted[i]
            val window = tripMilesIn(trips, boundaryTime(previous.date, zone), boundaryTime(record.date, zone))
            intervals[record.id] = GpsInterval(previous, record, record.mileage - previous.mileage, window)
        }
        val indexById = sorted.withIndex().associate { (index, r) -> r.id to index }
        val economy = LinkedHashMap<Long, GpsEconomyEntry>()
        for (entry in FuelEconomyCalculator.entriesFor(records)) {
            val start = entry.start ?: continue
            val from = indexById[start.id] ?: continue
            val to = indexById[entry.record.id] ?: continue
            if (to <= from) continue
            val parts = (from + 1..to).map { intervals[sorted[it].id] }
            if (parts.any { it == null || !it.trips.isCovered }) continue
            val gpsMiles = parts.sumOf { it!!.gpsMiles }
            if (gpsMiles > 0.0 && entry.gallonsUsed > 0.0) {
                economy[entry.record.id] = GpsEconomyEntry(entry.record, gpsMiles, entry.gallonsUsed)
            }
        }
        return GpsFuelSummary(intervals, economy)
    }

    /**
     * The fill-up a new reading at [date] follows: the latest one (by [boundaryTime], ties broken by
     * odometer) strictly before this fill-up's time, ignoring [editingId] (the record being edited).
     */
    fun previousFillUp(records: List<FuelRecord>, date: Long, zone: ZoneId, editingId: Long? = null): FuelRecord? {
        val end = boundaryTime(date, zone)
        return records
            .filter { editingId == null || it.id != editingId }
            .map { it to boundaryTime(it.date, zone) }
            .filter { (_, t) -> t < end }
            .maxWithOrNull(compareBy<Pair<FuelRecord, Long>> { it.second }.thenBy { it.first.mileage })
            ?.first
    }

    /**
     * The reading a new reading at [date] follows: the latest of [readings] (by [boundaryTime], ties
     * broken by odometer) strictly before this one's time. Unknown readings (0 or less) are skipped.
     * The caller leaves out the record being edited.
     */
    fun latestReadingBefore(readings: List<OdometerBase>, date: Long, zone: ZoneId): OdometerBase? {
        val end = boundaryTime(date, zone)
        return readings
            .filter { it.miles > 0.0 }
            .map { it to boundaryTime(it.date, zone) }
            .filter { (_, t) -> t < end }
            .maxWithOrNull(compareBy<Pair<OdometerBase, Long>> { it.second }.thenBy { it.first.miles })
            ?.first
    }

    /**
     * Issue #113 phase 2: the odometer for a fill-up at [date] estimated from trips, i.e. the
     * [latestReadingBefore]'s value plus the trip distance since it. Null when there is no earlier
     * reading or no trip covers the window (see [TripWindowDistance.isCovered]).
     */
    fun estimateOdometer(
        readings: List<OdometerBase>,
        trips: List<TripSpan>,
        date: Long,
        zone: ZoneId,
    ): GpsOdometerEstimate? {
        val base = latestReadingBefore(readings, date, zone) ?: return null
        val window = tripMilesIn(trips, boundaryTime(base.date, zone), boundaryTime(date, zone))
        return GpsOdometerEstimate(base, window).takeIf { window.isCovered }
    }
}
