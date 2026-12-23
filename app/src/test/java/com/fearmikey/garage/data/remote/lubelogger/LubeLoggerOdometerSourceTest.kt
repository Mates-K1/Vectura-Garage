package com.fearmikey.garage.data.remote.lubelogger

import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.OdometerSource
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Issue #113 phase 2: a fill-up saved without an odometer sends its GPS estimate as the LubeLogger
 * odometer (the field is required there) and says so in a "Garage Odometer Source" extra field.
 */
class LubeLoggerOdometerSourceTest {

    private val day: Long = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    private fun record(source: OdometerSource, mileage: Double = 50_312.4) = FuelRecord(
        id = 3, vehicleId = 1, date = day, mileage = mileage, gallons = 12.0, totalCost = 42.0, pricePerGallon = 3.5,
        lubeLoggerId = 7, odometerSource = source,
    )

    private fun field(dto: LubeLoggerGasRecordDto) = dto.extraFields.fieldValue("Garage Odometer Source")

    @Test
    fun `an estimate goes up as the odometer, rounded, with the source field`() {
        val dto = record(OdometerSource.GPS_ESTIMATE).toLubeLoggerDto(42)
        assertEquals("50312", dto.odometer)
        assertEquals(ODOMETER_SOURCE_GPS, field(dto))
        // Metric servers get kilometres, as for every reading.
        assertEquals("80970", record(OdometerSource.GPS_ESTIMATE).toLubeLoggerDto(42, "metric").odometer)
    }

    @Test
    fun `a typed reading sends no source field and drops an old one`() {
        val stale = record(OdometerSource.GPS_ESTIMATE).toLubeLoggerDto(42)
        val dto = record(OdometerSource.MANUAL).toLubeLoggerDto(42, remote = stale.copy(id = 7))
        assertNull(field(dto))
    }

    @Test
    fun `estimates round-trip through JSON with the same fingerprint`() {
        val gson = Gson()
        val local = record(OdometerSource.GPS_ESTIMATE)
        val pushed = gson.fromJson(gson.toJson(local.toLubeLoggerDto(42)), LubeLoggerGasRecordDto::class.java).copy(id = 7)
        val pulled = pushed.toFuelRecord(1L, existing = local)!!
        assertEquals(OdometerSource.GPS_ESTIMATE, pulled.odometerSource)
        // The sync worker compares this remote fingerprint (pulled without `existing`) with the local one.
        assertEquals(local.syncFingerprint(), pushed.toFuelRecord(1L)!!.syncFingerprint())
    }

    @Test
    fun `a reading corrected in LubeLogger becomes a typed reading even if the field stays`() {
        val local = record(OdometerSource.GPS_ESTIMATE)
        val corrected = local.toLubeLoggerDto(42).copy(id = 7, odometer = "50330")
        assertEquals(OdometerSource.MANUAL, corrected.toFuelRecord(1L, existing = local)!!.odometerSource)
    }

    @Test
    fun `server records without the field are typed readings`() {
        val dto = LubeLoggerGasRecordDto(
            id = 7, date = "2025-03-01", odometer = "50000", fuelConsumed = "12.000", cost = "42.00",
            isFillToFull = "True", missedFuelUp = "False",
        )
        assertEquals(OdometerSource.MANUAL, dto.toFuelRecord(1L)!!.odometerSource)
    }

    @Test
    fun `fingerprint of a typed reading is unchanged so stored hashes stay valid`() {
        val legacy = "2025-03-01|50000|12.00|42.00|true"
        assertEquals(legacy, record(OdometerSource.MANUAL, 50_000.0).syncFingerprint())
        assertEquals("$legacy|odo:gps", record(OdometerSource.GPS_ESTIMATE, 50_000.0).syncFingerprint())
        assertTrue(record(OdometerSource.GPS_ESTIMATE).syncFingerprint() != record(OdometerSource.MANUAL).syncFingerprint())
    }
}
