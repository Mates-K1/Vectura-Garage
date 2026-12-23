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

    @Test
    fun `estimate is the previous fill-up plus trips since`() {
        val trips = listOf(TripSpan(at(6, 9), at(6, 10), 120.0), TripSpan(at(7, 9), at(7, 10), 80.5))
        val estimate = GpsDistanceCalculator.estimateOdometer(records, trips, at(8, 18), zone)!!
        assertEquals(2L, estimate.previous.id)
        assertEquals(1500.5, estimate.miles, 1e-9)
        assertEquals(2, estimate.trips.tripCount)
    }

    @Test
    fun `no trips since the previous fill-up gives no estimate`() {
        val trips = listOf(TripSpan(at(3, 9), at(3, 10), 120.0)) // before fill-up 2
        assertNull(GpsDistanceCalculator.estimateOdometer(records, trips, at(8, 18), zone))
        assertNull(GpsDistanceCalculator.estimateOdometer(records, emptyList(), at(8, 18), zone))
    }

    @Test
    fun `no earlier fill-up gives no estimate`() {
        val trips = listOf(TripSpan(at(1, 9), at(1, 10), 50.0))
        assertNull(GpsDistanceCalculator.estimateOdometer(emptyList(), trips, at(2, 8), zone))
        assertNull(GpsDistanceCalculator.previousFillUp(records, at(1, 7), zone))
    }

    @Test
    fun `a backdated fill-up builds on the fill-up before its own date`() {
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 100.0), TripSpan(at(6, 9), at(6, 10), 999.0))
        val estimate = GpsDistanceCalculator.estimateOdometer(records, trips, at(3, 12), zone)!!
        assertEquals(1L, estimate.previous.id)
        assertEquals(1100.0, estimate.miles, 1e-9)
    }

    @Test
    fun `editing a fill-up never uses itself as the previous one`() {
        val trips = listOf(TripSpan(at(2, 9), at(2, 10), 280.0))
        val estimate = GpsDistanceCalculator.estimateOdometer(records, trips, at(5, 8), zone, editingId = 2)!!
        assertEquals(1L, estimate.previous.id)
        assertEquals(1280.0, estimate.miles, 1e-9)
    }

    @Test
    fun `a trip running across the previous fill-up counts only its later part`() {
        val trips = listOf(TripSpan(at(5, 7, 30), at(5, 8, 30), 40.0))
        val estimate = GpsDistanceCalculator.estimateOdometer(records, trips, at(6, 8), zone)!!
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
        val estimate = GpsOdometerEstimate(records[1], TripWindowDistance(200.0, 2, 0))
        val ok = GpsOdometerState(enabled = true, estimate = estimate, hasPreviousFillUp = true)
        assertNull(fuelSaveBlock("", "10", "", ok))
        assertEquals(FuelSaveBlock.ODOMETER_TRIP_RECORDING, fuelSaveBlock("", "10", "", ok.copy(tripRecording = true)))
        assertEquals(FuelSaveBlock.ODOMETER_NO_TRIPS, fuelSaveBlock("", "10", "", ok.copy(estimate = null)))
        assertEquals(
            FuelSaveBlock.ODOMETER_NO_EARLIER_FILL_UP,
            fuelSaveBlock("", "10", "", ok.copy(estimate = null, hasPreviousFillUp = false)),
        )
        // With the setting off, the odometer stays required whatever the trips say.
        assertEquals(FuelSaveBlock.ODOMETER_MISSING, fuelSaveBlock("", "10", "", ok.copy(enabled = false)))
        // A typed reading always wins.
        assertNull(fuelSaveBlock("1490", "10", "", ok.copy(tripRecording = true)))
    }
}
