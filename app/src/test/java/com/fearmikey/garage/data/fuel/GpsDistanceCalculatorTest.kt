package com.fearmikey.garage.data.fuel

import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class GpsDistanceCalculatorTest {

    private val zone: ZoneId = ZoneId.of("America/Chicago")

    /** Epoch ms of a local date-time in [zone]. */
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun fill(
        id: Long,
        date: Long,
        mileage: Double,
        gallons: Double = 10.0,
        full: Boolean = true,
        missed: Boolean = false,
    ) = FuelRecord(
        id = id, vehicleId = 1, date = date, mileage = mileage, gallons = gallons, totalCost = gallons * 3.5,
        pricePerGallon = 3.5, isFullTank = full, missedFuelUp = missed,
    )

    private fun trip(start: Long, end: Long, miles: Double) = TripSpan(start, end, miles)

    @Test
    fun `no trips gives no intervals and no economy`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1300.0))
        val summary = GpsDistanceCalculator.summarize(records, emptyList(), zone)
        assertTrue(summary.intervals.isEmpty())
        assertTrue(summary.economy.isEmpty())
    }

    @Test
    fun `trips outside every interval leave it uncovered`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1300.0))
        val trips = listOf(trip(at(6, 9), at(6, 10), 40.0)) // after the last fill-up
        val interval = GpsDistanceCalculator.summarize(records, trips, zone).intervals.getValue(2)
        assertFalse(interval.trips.isCovered)
        assertNull(interval.differencePercent)
    }

    @Test
    fun `trips between two full tanks give distance, difference and consumption`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1300.0, gallons = 10.0))
        val trips = listOf(
            trip(at(1, 9), at(1, 10), 100.0),
            trip(at(3, 9), at(3, 11), 94.0),
            trip(at(4, 17), at(4, 18), 100.0),
        )
        val summary = GpsDistanceCalculator.summarize(records, trips, zone)
        val interval = summary.intervals.getValue(2)
        assertEquals(294.0, interval.gpsMiles, 1e-9)
        assertEquals(300.0, interval.odometerMiles, 1e-9)
        assertEquals(-2.0, interval.differencePercent!!, 1e-9)
        assertEquals(3, interval.trips.tripCount)
        assertEquals(0, interval.trips.splitTripCount)
        assertEquals(29.4, summary.economy.getValue(2).mpg, 1e-9)
    }

    @Test
    fun `a trip straddling a fill-up is split by time`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 10), 1200.0), fill(3, at(9, 8), 1400.0))
        // 60-minute trip, fill-up 2 at 15 minutes in: a quarter before it, three quarters after.
        val trips = listOf(trip(at(5, 9, 45), at(5, 10, 45), 40.0))
        val summary = GpsDistanceCalculator.summarize(records, trips, zone)
        val before = summary.intervals.getValue(2).trips
        val after = summary.intervals.getValue(3).trips
        assertEquals(10.0, before.miles, 1e-9)
        assertEquals(30.0, after.miles, 1e-9)
        assertEquals(1, before.splitTripCount)
        assertEquals(1, after.splitTripCount)
        assertEquals(40.0, before.miles + after.miles, 1e-9)
    }

    @Test
    fun `a trip ending exactly at the fill-up time belongs to that fill-up`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 10), 1200.0), fill(3, at(9, 8), 1400.0))
        val trips = listOf(trip(at(5, 9), at(5, 10), 25.0))
        val summary = GpsDistanceCalculator.summarize(records, trips, zone)
        assertEquals(25.0, summary.intervals.getValue(2).gpsMiles, 1e-9)
        assertEquals(0, summary.intervals.getValue(2).trips.splitTripCount)
        assertFalse(summary.intervals.getValue(3).trips.isCovered)
    }

    @Test
    fun `instant trips count in the window holding their time`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 10), 1200.0))
        val manual = listOf(trip(at(2, 12), at(2, 12), 15.0), trip(at(1, 8), at(1, 8), 99.0))
        // The second one sits exactly on the previous fill-up: the window's start is exclusive.
        assertEquals(15.0, GpsDistanceCalculator.summarize(records, manual, zone).intervals.getValue(2).gpsMiles, 1e-9)
    }

    @Test
    fun `day-only fill-up dates stand for the end of that day`() {
        val midnight = at(5, 0)
        assertEquals(at(6, 0) - 1, GpsDistanceCalculator.boundaryTime(midnight, zone))
        assertEquals(at(5, 13, 30), GpsDistanceCalculator.boundaryTime(at(5, 13, 30), zone))
        // A trip in the afternoon of a day-only fill-up counts toward it, not the next interval.
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, midnight, 1100.0), fill(3, at(9, 8), 1200.0))
        val trips = listOf(trip(at(5, 15), at(5, 16), 30.0))
        val summary = GpsDistanceCalculator.summarize(records, trips, zone)
        assertEquals(30.0, summary.intervals.getValue(2).gpsMiles, 1e-9)
        assertFalse(summary.intervals.getValue(3).trips.isCovered)
    }

    @Test
    fun `partial fill-ups roll into the next full tank and need every interval covered`() {
        val records = listOf(
            fill(1, at(1, 8), 1000.0, full = true),
            fill(2, at(3, 8), 1150.0, gallons = 4.0, full = false),
            fill(3, at(5, 8), 1300.0, gallons = 6.0, full = true),
        )
        val both = listOf(trip(at(2, 9), at(2, 10), 145.0), trip(at(4, 9), at(4, 10), 145.0))
        val economy = GpsDistanceCalculator.summarize(records, both, zone).economy
        // No figure on the partial itself; the full tank gets 290 GPS miles / (4 + 6) gallons.
        assertNull(economy[2])
        assertEquals(29.0, economy.getValue(3).mpg, 1e-9)

        // Trips only after the partial: the segment isn't covered, so no GPS consumption.
        val onlyLater = listOf(trip(at(4, 9), at(4, 10), 145.0))
        val summary = GpsDistanceCalculator.summarize(records, onlyLater, zone)
        assertNull(summary.economy[3])
        assertEquals(145.0, summary.intervals.getValue(3).gpsMiles, 1e-9)
    }

    @Test
    fun `a missed fill-up keeps the distance comparison but drops consumption`() {
        val records = listOf(
            fill(1, at(1, 8), 1000.0),
            fill(2, at(5, 8), 1600.0, missed = true),
            fill(3, at(9, 8), 1900.0, gallons = 10.0),
        )
        val trips = listOf(trip(at(3, 9), at(3, 10), 590.0), trip(at(7, 9), at(7, 10), 297.0))
        val summary = GpsDistanceCalculator.summarize(records, trips, zone)
        val missedInterval = summary.intervals.getValue(2)
        assertEquals(590.0, missedInterval.gpsMiles, 1e-9)
        assertEquals(-1.6667, missedInterval.differencePercent!!, 1e-3)
        assertNull(summary.economy[2])
        // The missed full tank is the next baseline, as in FuelEconomyCalculator.
        assertEquals(29.7, summary.economy.getValue(3).mpg, 1e-9)
    }

    @Test
    fun `fill-ups follow odometer order like the economy calculator`() {
        // Listed out of order: intervals still pair 1000 -> 1300 -> 1600.
        val records = listOf(fill(3, at(9, 8), 1600.0), fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1300.0))
        val trips = listOf(trip(at(2, 9), at(2, 10), 300.0), trip(at(6, 9), at(6, 10), 310.0))
        val summary = GpsDistanceCalculator.summarize(records, trips, zone)
        assertEquals(1L, summary.intervals.getValue(2).previous.id)
        assertEquals(2L, summary.intervals.getValue(3).previous.id)
        assertEquals(310.0, summary.intervals.getValue(3).gpsMiles, 1e-9)
    }

    @Test
    fun `a window that runs backwards in time is never covered`() {
        val records = listOf(fill(1, at(5, 8), 1000.0), fill(2, at(1, 8), 1300.0))
        val trips = listOf(trip(at(3, 9), at(3, 10), 300.0))
        assertFalse(GpsDistanceCalculator.summarize(records, trips, zone).intervals.getValue(2).trips.isCovered)
    }

    @Test
    fun `trip distances are read in the current unit and shown per the app's units`() {
        val km = TripRecord(
            vehicleId = 1, startDate = at(2, 9), endDate = at(2, 10), startOdometer = 0.0, endOdometer = 0.0,
            calculatedDistance = 160.9344, category = TripCategory.PERSONAL, reimbursementRate = 0.0,
            tollExpense = 0.0, parkingExpense = 0.0, notes = "", isReimbursed = false,
        )
        assertEquals(100.0, GpsDistanceCalculator.tripSpans(listOf(km), UnitSystem.METRIC).single().miles, 1e-9)
        assertEquals(160.9344, GpsDistanceCalculator.tripSpans(listOf(km), UnitSystem.IMPERIAL).single().miles, 1e-9)
        assertEquals(160.9344, GpsDistanceCalculator.tripSpans(listOf(km), UnitSystem.UK_MIXED).single().miles, 1e-9)

        // 100 GPS miles on 4 US gallons = 25 mpg = 9.4 L/100km = 30.0 UK mpg.
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1100.0, gallons = 4.0))
        val metricTrips = GpsDistanceCalculator.tripSpans(listOf(km), UnitSystem.METRIC)
        val mpg = GpsDistanceCalculator.summarize(records, metricTrips, zone).economy.getValue(2).mpg
        assertEquals(25.0, mpg, 1e-9)
        assertEquals("25.0 mpg", UnitConverter.formatFuelEconomy(mpg, UnitSystem.IMPERIAL))
        assertEquals("%.1f L/100km".format(9.4), UnitConverter.formatFuelEconomy(mpg, UnitSystem.METRIC))
        assertEquals("%.1f mpg".format(30.0), UnitConverter.formatFuelEconomy(mpg, UnitSystem.UK_MIXED))
    }

    @Test
    fun `trips without distance never cover an interval`() {
        val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1300.0))
        val trips = listOf(trip(at(2, 9), at(2, 10), 0.0))
        val interval = GpsDistanceCalculator.summarize(records, trips, zone).intervals.getValue(2)
        assertFalse(interval.trips.isCovered)
        assertEquals(0, interval.trips.tripCount)
    }
}
