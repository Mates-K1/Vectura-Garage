package com.fearmikey.garage.data.fuel

import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.OdometerSource
import com.fearmikey.garage.ui.fuel.FuelSaveBlock
import com.fearmikey.garage.ui.fuel.GpsOdometerState
import com.fearmikey.garage.ui.fuel.fuelSaveBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Issue #113 phase 2: a fill-up saved without an odometer when trips cover the interval. */
class GpsOdometerEstimateTest {

    private val zone: ZoneId = ZoneId.of("America/Chicago")

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun fill(id: Long, date: Long, mileage: Double, source: OdometerSource = OdometerSource.MANUAL) = FuelRecord(
        id = id, vehicleId = 1, date = date, mileage = mileage, gallons = 10.0, totalCost = 35.0, pricePerGallon = 3.5,
        odometerSource = source,
    )

    private val records = listOf(fill(1, at(1, 8), 1000.0), fill(2, at(5, 8), 1300.0))

    /** The readings the fill-up sheet passes in: every record's (date, mileage), minus the one edited. */
    private fun bases(fills: List<FuelRecord>, editingId: Long? = null, extra: List<OdometerBase> = emptyList()) =
        fills.filter { it.id != editingId }.map { OdometerBase(it.date, it.mileage) } + extra

    private fun estimate(fills: List<FuelRecord>, trips: List<TripSpan>, date: Long, editingId: Long? = null, extra: List<OdometerBase> = emptyList()) =
        GpsDistanceCalculator.estimateOdometer(bases(fills, editingId, extra), trips, date, zone)

    @Test
    fun `estimate is the previous fill-up plus trips since`() {
        val trips = listOf(TripSpan(at(6, 9), at(6, 10), 120.0), TripSpan(at(7, 9), at(7, 10), 80.5))
        val estimate = estimate(records, trips, at(8, 18))!!
        assertEquals(OdometerBase(at(5, 8), 1300.0), estimate.base)
        assertEquals(1500.5, estimate.miles, 1e-9)
        assertEquals(2, estimate.trips.tripCount)
    }

    @Test
    fun `a newer odometer check-in is the base, not the last fill-up (persona E7)`() {
        // Last fill-up 119,285 at 08:00, check-ins 119,290 at 09:00 and 119,402 at 15:00, a 9 mi GPS
        // trip after that. The old estimate was 119,285 + all trips since the fill-up = 119,294,
        // below the 119,402 check-in, which saved a lower odometer and a 4.3 mpg fill-up.
        val fills = listOf(fill(1, at(20, 8), 119_285.0))
        val checkIns = listOf(OdometerBase(at(20, 9), 119_290.0), OdometerBase(at(20, 15), 119_402.0))
        val trips = listOf(TripSpan(at(20, 16), at(20, 17), 9.0))
        val estimate = estimate(fills, trips, at(20, 18), extra = checkIns)!!
        assertEquals(OdometerBase(at(20, 15), 119_402.0), estimate.base)
        assertEquals(119_411.0, estimate.miles, 1e-9)
    }

    @Test
    fun `trips before the newest reading are not added again`() {
        val fills = listOf(fill(1, at(20, 8), 1000.0))
        val checkIn = OdometerBase(at(20, 12), 1100.0)
        val trips = listOf(TripSpan(at(20, 9), at(20, 11), 95.0), TripSpan(at(20, 13), at(20, 14), 20.0))
        val estimate = estimate(fills, trips, at(20, 18), extra = listOf(checkIn))!!
        assertEquals(1120.0, estimate.miles, 1e-9)
        assertEquals(1, estimate.trips.tripCount)
    }

    @Test
    fun `unknown readings (0) are never a base`() {
        val fills = listOf(fill(1, at(1, 8), 1000.0))
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 50.0))
        val estimate = estimate(fills, trips, at(3, 8), extra = listOf(OdometerBase(at(2, 8), 0.0)))!!
        assertEquals(1050.0, estimate.miles, 1e-9)
    }

    @Test
    fun `a check-in alone is enough to estimate the first fill-up`() {
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 50.0))
        val estimate = estimate(emptyList(), trips, at(3, 8), extra = listOf(OdometerBase(at(1, 8), 5000.0)))!!
        assertEquals(5050.0, estimate.miles, 1e-9)
    }

    @Test
    fun `no trips since the previous fill-up gives no estimate`() {
        val trips = listOf(TripSpan(at(3, 9), at(3, 10), 120.0)) // before fill-up 2
        assertNull(estimate(records, trips, at(8, 18)))
        assertNull(estimate(records, emptyList(), at(8, 18)))
    }

    @Test
    fun `no earlier reading gives no estimate`() {
        val trips = listOf(TripSpan(at(1, 9), at(1, 10), 50.0))
        assertNull(estimate(emptyList(), trips, at(2, 8)))
        assertNull(GpsDistanceCalculator.latestReadingBefore(bases(records), at(1, 7), zone))
        assertNull(GpsDistanceCalculator.previousFillUp(records, at(1, 7), zone))
    }

    @Test
    fun `a backdated fill-up builds on the fill-up before its own date`() {
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 100.0), TripSpan(at(6, 9), at(6, 10), 999.0))
        val estimate = estimate(records, trips, at(3, 12))!!
        assertEquals(1000.0, estimate.base.miles, 1e-9)
        assertEquals(1100.0, estimate.miles, 1e-9)
    }

    @Test
    fun `editing a fill-up never uses itself as the previous one`() {
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 280.0))
        val estimate = estimate(records, trips, at(5, 8), editingId = 2)!!
        assertEquals(1000.0, estimate.base.miles, 1e-9)
        assertEquals(1280.0, estimate.miles, 1e-9)
    }

    @Test
    fun `a trip running across the previous fill-up counts only its later part`() {
        val trips = listOf(TripSpan(at(5, 7, 30), at(5, 8, 30), 40.0))
        val estimate = estimate(records, trips, at(6, 8))!!
        assertEquals(1320.0, estimate.miles, 1e-9)
        assertEquals(1, estimate.trips.splitTripCount)
    }

    @Test
    fun `intervals touching an estimated reading show no difference in percent`() {
        val withEstimate = records + fill(3, at(8, 18), 1500.0, OdometerSource.GPS_ESTIMATE)
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 290.0), TripSpan(at(6, 9), at(6, 10), 200.0))
        val intervals = GpsDistanceCalculator.summarize(withEstimate, trips, zone).intervals
        assertEquals(-3.3333, intervals.getValue(2).differencePercent!!, 1e-3)
        assertNull(intervals.getValue(3).differencePercent)
        assertEquals(200.0, intervals.getValue(3).gpsMiles, 1e-9)
    }

    @Test
    fun `save explains itself in form order when it is disabled`() {
        assertEquals(FuelSaveBlock.VOLUME_MISSING, fuelSaveBlock("", "", "x"))
        assertEquals(FuelSaveBlock.COST_INVALID, fuelSaveBlock("", "10", "x"))
        assertEquals(FuelSaveBlock.ODOMETER_MISSING, fuelSaveBlock("", "10", ""))
        assertNull(fuelSaveBlock("1500", "10", ""))
    }

    @Test
    fun `a blank odometer is fine only when trips can estimate it`() {
        val estimate = GpsOdometerEstimate(OdometerBase(records[1].date, records[1].mileage), TripWindowDistance(200.0, 2, 0))
        val ok = GpsOdometerState(enabled = true, estimate = estimate, hasEarlierReading = true)
        assertNull(fuelSaveBlock("", "10", "", ok))
        assertEquals(FuelSaveBlock.ODOMETER_TRIP_RECORDING, fuelSaveBlock("", "10", "", ok.copy(tripRecording = true)))
        assertEquals(FuelSaveBlock.ODOMETER_NO_TRIPS, fuelSaveBlock("", "10", "", ok.copy(estimate = null)))
        assertEquals(
            FuelSaveBlock.ODOMETER_NO_EARLIER_READING,
            fuelSaveBlock("", "10", "", ok.copy(estimate = null, hasEarlierReading = false)),
        )
        // With the setting off, the odometer stays required whatever the trips say.
        assertEquals(FuelSaveBlock.ODOMETER_MISSING, fuelSaveBlock("", "10", "", ok.copy(enabled = false)))
        // A typed reading always wins.
        assertNull(fuelSaveBlock("1490", "10", "", ok.copy(tripRecording = true)))
    }
}
