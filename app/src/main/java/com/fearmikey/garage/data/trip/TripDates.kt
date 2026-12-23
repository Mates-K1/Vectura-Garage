package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Trip date/time rules for the Log Trip dialog and the trip list (persona finding E14), plus the
 * category a new trip starts with (E15).
 *
 * A trip whose start is exactly local midnight is "day only" (typed with a date and no time), the
 * same convention fuel records use (GpsDistanceCalculator.boundaryTime counts it at the end of
 * that day). Any other start carries its time.
 */
object TripDates {

    fun localDate(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    /** The trip's time of day, or null for a day-only start (local midnight). */
    fun localTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalTime? =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalTime().takeIf { it != LocalTime.MIDNIGHT }

    /** Start millis for a date and optional time; no time = day only (local midnight). */
    fun startMillis(date: LocalDate, time: LocalTime?, zone: ZoneId = ZoneId.systemDefault()): Long =
        (if (time == null) date.atStartOfDay(zone) else date.atTime(time).atZone(zone)).toInstant().toEpochMilli()

    /**
     * Start and end the dialog saves. A new trip starts at the chosen date/time and has no
     * duration. An edit keeps both stored times exactly when the date and time weren't changed,
     * and otherwise moves the end with the start so a GPS trip keeps its duration.
     */
    fun dialogTimes(
        initial: TripRecord?,
        date: LocalDate,
        time: LocalTime?,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Pair<Long, Long> {
        if ((initial != null) && (localDate(initial.startDate, zone) == date) &&
            (localTime(initial.startDate, zone)?.withSecond(0)?.withNano(0) == time?.withSecond(0)?.withNano(0))
        ) {
            return initial.startDate to initial.endDate
        }
        val start = startMillis(date, time, zone)
        val duration = initial?.let { (it.endDate - it.startDate).coerceAtLeast(0L) } ?: 0L
        return start to (start + duration)
    }

    /**
     * Ids of the trips the list shows with a time: those sharing their local day with another
     * trip, except day-only ones (they have no time to show).
     */
    fun idsNeedingTime(trips: List<TripRecord>, zone: ZoneId = ZoneId.systemDefault()): Set<Long> =
        trips.groupBy { localDate(it.startDate, zone) }
            .values
            .filter { it.size > 1 }
            .flatten()
            .filter { localTime(it.startDate, zone) != null }
            .map { it.id }
            .toSet()

    /**
     * Category for a new trip (typed or recorded): the vehicle's most recent trip's category, so a
     * driver who logs personal trips isn't handed "Business" every time; Business for the first.
     */
    fun defaultCategory(trips: List<TripRecord>): TripCategory =
        trips.maxByOrNull { it.startDate }?.category ?: TripCategory.BUSINESS
}
