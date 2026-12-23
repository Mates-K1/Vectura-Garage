package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Deduction rules (E6) and trip dates / default category (E14, E15). */
class TripDeductionAndDatesTest {

    private fun trip(
        miles: Double,
        rate: Double,
        category: TripCategory,
        id: Long = 0,
        start: Long = 0,
        end: Long = start,
    ) = TripUnits.withCanonical(
        TripRecord(
            id = id, vehicleId = 1, startDate = start, endDate = end, startOdometer = 0.0, endOdometer = 0.0,
            calculatedDistance = 0.0, category = category, reimbursementRate = 0.0, tollExpense = 0.0,
            parkingExpense = 0.0, notes = "", isReimbursed = false,
        ),
        miles, rate,
    )

    // --- Deductions ---

    @Test
    fun `only business, medical and charity trips are deductible`() {
        val deductible = TripCategory.entries.filter { TripDeduction.isDeductible(it) }.toSet()
        assertEquals(setOf(TripCategory.BUSINESS, TripCategory.MEDICAL, TripCategory.CHARITY), deductible)
    }

    @Test
    fun `a personal trip shows no deduction even with a rate stored`() {
        for (category in listOf(TripCategory.PERSONAL, TripCategory.COMMUTE, TripCategory.OTHER)) {
            assertNull(category.name, TripDeduction.amount(trip(10.0, 0.7, category), UnitSystem.IMPERIAL))
        }
        assertEquals(7.0, TripDeduction.amount(trip(10.0, 0.7, TripCategory.BUSINESS), UnitSystem.IMPERIAL)!!, 1e-9)
        // Same amount in every unit system (distance x rate per mile, DECISIONS.md D7).
        assertEquals(7.0, TripDeduction.amount(trip(10.0, 0.7, TripCategory.MEDICAL), UnitSystem.METRIC)!!, 1e-9)
    }

    @Test
    fun `no rate means no deduction line`() {
        assertNull(TripDeduction.amount(trip(10.0, 0.0, TripCategory.BUSINESS), UnitSystem.IMPERIAL))
    }

    @Test
    fun `totals leave out non-deductible trips`() {
        val trips = listOf(
            trip(10.0, 0.7, TripCategory.BUSINESS),
            trip(100.0, 0.7, TripCategory.PERSONAL),
            trip(4.0, 0.5, TripCategory.CHARITY),
            trip(20.0, 0.7, TripCategory.COMMUTE),
        )
        assertEquals(9.0, TripDeduction.total(trips, UnitSystem.IMPERIAL), 1e-9)
    }

    // --- Dates ---

    private val zone = ZoneId.of("America/Chicago")
    private val day = LocalDate.of(2026, 12, 22)

    @Test
    fun `a date without a time is day only (local midnight)`() {
        val start = TripDates.startMillis(day, null, zone)
        assertEquals(day.atStartOfDay(zone).toInstant().toEpochMilli(), start)
        assertNull(TripDates.localTime(start, zone))
        val withTime = TripDates.startMillis(day, LocalTime.of(15, 12), zone)
        assertEquals(LocalTime.of(15, 12), TripDates.localTime(withTime, zone))
        assertEquals(day, TripDates.localDate(withTime, zone))
    }

    @Test
    fun `a new backdated trip starts at the chosen date and time`() {
        val (start, end) = TripDates.dialogTimes(null, day, LocalTime.of(6, 30), zone)
        assertEquals(day.atTime(6, 30).atZone(zone).toInstant().toEpochMilli(), start)
        assertEquals(start, end)
    }

    @Test
    fun `an edit that keeps the date and time keeps the stored times exactly`() {
        // A GPS trip with seconds in its start and a 25-minute duration.
        val start = day.atTime(15, 12, 41).atZone(zone).toInstant().toEpochMilli()
        val gps = trip(5.0, 0.7, TripCategory.BUSINESS, id = 1, start = start, end = start + 25 * 60_000L)
        assertEquals(gps.startDate to gps.endDate, TripDates.dialogTimes(gps, day, LocalTime.of(15, 12), zone))
    }

    @Test
    fun `moving a recorded trip to another day keeps its duration`() {
        val start = day.atTime(15, 12).atZone(zone).toInstant().toEpochMilli()
        val gps = trip(5.0, 0.7, TripCategory.BUSINESS, id = 1, start = start, end = start + 25 * 60_000L)
        val (newStart, newEnd) = TripDates.dialogTimes(gps, day.minusDays(1), LocalTime.of(15, 12), zone)
        assertEquals(day.minusDays(1).atTime(15, 12).atZone(zone).toInstant().toEpochMilli(), newStart)
        assertEquals(25 * 60_000L, newEnd - newStart)
    }

    @Test
    fun `clearing the time of an edit makes it day only`() {
        val start = day.atTime(15, 12).atZone(zone).toInstant().toEpochMilli()
        val typed = trip(5.0, 0.7, TripCategory.BUSINESS, id = 1, start = start)
        val (newStart, _) = TripDates.dialogTimes(typed, day, null, zone)
        assertEquals(day.atStartOfDay(zone).toInstant().toEpochMilli(), newStart)
    }

    @Test
    fun `the list shows times only for timed trips that share a day`() {
        fun at(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        val trips = listOf(
            trip(1.0, 0.0, TripCategory.BUSINESS, id = 1, start = at(day, 9, 0)),
            trip(1.0, 0.0, TripCategory.BUSINESS, id = 2, start = at(day, 17, 30)),
            trip(1.0, 0.0, TripCategory.BUSINESS, id = 3, start = TripDates.startMillis(day, null, zone)),
            trip(1.0, 0.0, TripCategory.BUSINESS, id = 4, start = at(day.minusDays(1), 12, 0)),
        )
        assertEquals(setOf(1L, 2L), TripDates.idsNeedingTime(trips, zone))
    }

    // --- Default category (E15) ---

    @Test
    fun `a new trip takes the latest trip's category, business for the first`() {
        assertEquals(TripCategory.BUSINESS, TripDates.defaultCategory(emptyList()))
        val trips = listOf(
            trip(1.0, 0.0, TripCategory.BUSINESS, id = 1, start = 1_000),
            trip(1.0, 0.0, TripCategory.PERSONAL, id = 2, start = 5_000),
            trip(1.0, 0.0, TripCategory.MEDICAL, id = 3, start = 3_000),
        )
        assertEquals(TripCategory.PERSONAL, TripDates.defaultCategory(trips))
        assertFalse(TripDeduction.isDeductible(TripDates.defaultCategory(trips)))
        assertTrue(TripDeduction.isDeductible(TripDates.defaultCategory(trips.take(1))))
    }
}
