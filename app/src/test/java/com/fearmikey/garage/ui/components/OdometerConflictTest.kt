package com.fearmikey.garage.ui.components

import com.fearmikey.garage.data.local.entity.ChargingRecord
import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.ui.fuel.OdometerReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Date-aware odometer order check (issue #118). */
class OdometerConflictTest {

    private val zone: ZoneId = ZoneOffset.UTC

    private fun day(iso: String, hour: Int = 12): Long =
        LocalDate.parse(iso).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun check(
        miles: Double,
        date: Long,
        readings: List<OdometerReading>,
        editing: OdometerReading? = null,
        initialMileage: Double? = null,
    ) = OdometerReadings.findConflict(miles, date, readings, editing, initialMileage, zone)

    private val lastYear = OdometerReading(day("2025-06-01"), 20_000.0, maintenanceRecordId = 1)

    @Test
    fun `lower reading after a higher earlier one conflicts (reporter's case)`() {
        val conflict = check(18_000.0, day("2026-12-16"), listOf(lastYear))
        assertEquals(OdometerConflict.EarlierHigher(20_000.0, lastYear.date), conflict)
    }

    @Test
    fun `higher reading dated before a lower later one conflicts`() {
        val conflict = check(25_000.0, day("2025-01-01"), listOf(lastYear))
        assertEquals(OdometerConflict.LaterLower(20_000.0, lastYear.date), conflict)
    }

    @Test
    fun `backdated entry that fits the timeline passes`() {
        val later = OdometerReading(day("2026-06-01"), 30_000.0, fuelRecordId = 7)
        assertNull(check(25_000.0, day("2025-12-01"), listOf(lastYear, later)))
        assertNull(check(15_000.0, day("2025-01-01"), listOf(lastYear, later)))
        assertNull(check(31_000.0, day("2026-12-16"), listOf(lastYear, later)))
    }

    @Test
    fun `earlier conflict reports the highest earlier reading`() {
        val fuel = OdometerReading(day("2026-01-10"), 22_000.0, fuelRecordId = 3)
        val conflict = check(21_000.0, day("2026-12-16"), listOf(lastYear, fuel))
        assertEquals(OdometerConflict.EarlierHigher(22_000.0, fuel.date), conflict)
    }

    @Test
    fun `later conflict reports the lowest later reading`() {
        val charge = OdometerReading(day("2026-03-01"), 21_000.0, chargingRecordId = 4)
        val fuel = OdometerReading(day("2026-05-01"), 23_000.0, fuelRecordId = 3)
        val conflict = check(22_000.0, day("2025-12-01"), listOf(lastYear, charge, fuel))
        assertEquals(OdometerConflict.LaterLower(21_000.0, charge.date), conflict)
    }

    @Test
    fun `same-day readings never conflict`() {
        assertNull(check(19_000.0, day("2025-06-01", hour = 18), listOf(lastYear)))
        assertNull(check(21_000.0, day("2025-06-01", hour = 6), listOf(lastYear)))
    }

    @Test
    fun `one mile tolerance absorbs km rounding`() {
        assertNull(check(19_999.4, day("2026-12-16"), listOf(lastYear)))
        assertTrue(check(19_998.0, day("2026-12-16"), listOf(lastYear)) is OdometerConflict.EarlierHigher)
    }

    @Test
    fun `record being edited is left out`() {
        val editing = OdometerReading(day("2026-01-01"), 21_000.0, fuelRecordId = 9)
        val readings = listOf(lastYear, editing)
        // Moved to a date before lastYear with a lower reading: fits once the old copy is ignored.
        assertNull(check(19_000.0, day("2025-01-01"), readings, editing))
        // Same id in a different log is a different record.
        val otherLog = OdometerReading(day("2026-02-01"), 20_500.0, maintenanceRecordId = 9)
        assertEquals(
            OdometerConflict.LaterLower(20_500.0, otherLog.date),
            check(21_500.0, day("2026-01-15"), readings + otherLog, editing),
        )
    }

    @Test
    fun `unchanged edit of an already out-of-order record is not flagged`() {
        val editing = OdometerReading(day("2026-12-16"), 18_000.0, maintenanceRecordId = 2)
        assertNull(check(18_000.0, day("2026-12-16", hour = 0), listOf(lastYear, editing), editing))
        // Changing the reading re-checks it.
        assertTrue(check(18_500.0, day("2026-12-16"), listOf(lastYear, editing), editing) is OdometerConflict.EarlierHigher)
    }

    @Test
    fun `unknown readings are ignored`() {
        val unknown = OdometerReading(day("2024-01-01"), 0.0, maintenanceRecordId = 5)
        assertNull(check(10.0, day("2026-12-16"), listOf(unknown)))
        assertNull(check(0.0, day("2026-12-16"), listOf(lastYear)))
    }

    @Test
    fun `initial mileage is checked only when nothing dated exists`() {
        assertEquals(OdometerConflict.BelowLatest(85_000.0), check(80_000.0, day("2026-12-16"), emptyList(), initialMileage = 85_000.0))
        assertNull(check(86_000.0, day("2026-12-16"), emptyList(), initialMileage = 85_000.0))
        assertNull(check(80_000.0, day("2026-12-16"), emptyList()))
        // With dated readings, the timeline decides (a backdated pre-purchase record is fine).
        assertNull(check(15_000.0, day("2025-01-01"), listOf(lastYear), initialMileage = 85_000.0))
    }

    @Test
    fun `fromRecords tags each reading with its own log's id`() {
        val readings = OdometerReading.fromRecords(
            maintenance = listOf(MaintenanceRecord(id = 1, vehicleId = 1, date = 1L, mileage = 10.0, description = "x", cost = 0.0, category = MaintenanceCategory.OTHER)),
            fuel = listOf(FuelRecord(id = 1, vehicleId = 1, date = 2L, mileage = 20.0, gallons = 1.0, totalCost = 1.0, pricePerGallon = 1.0)),
            charging = listOf(ChargingRecord(id = 1, vehicleId = 1, date = 3L, mileage = 30.0, kwhAdded = 1.0, totalCost = 1.0)),
        )
        assertEquals(
            listOf(
                OdometerReading(1L, 10.0, maintenanceRecordId = 1),
                OdometerReading(2L, 20.0, fuelRecordId = 1),
                OdometerReading(3L, 30.0, chargingRecordId = 1),
            ),
            readings,
        )
    }
}
