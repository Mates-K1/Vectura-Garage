package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.fuel.GpsDistanceCalculator
import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.fearmikey.garage.ui.trip.tripFromDialog
import java.util.Locale

/** Trip distances in canonical miles and the one-time rewrite of older rows (DECISIONS.md D7). */
class TripUnitsTest {

    private fun trip(
        distance: Double,
        rate: Double = 0.0,
        start: Double = 0.0,
        end: Double = 0.0,
        uuid: String = "",
    ) = TripRecord(
        vehicleId = 1, startDate = 1_000L, endDate = 2_000L, startOdometer = start, endOdometer = end,
        calculatedDistance = distance, category = TripCategory.BUSINESS, reimbursementRate = rate,
        tollExpense = 0.0, parkingExpense = 0.0, notes = "", isReimbursed = false, uuid = uuid,
    )

    /** A trip the way this version saves it: [miles] typed or measured in [units], rate per [units]. */
    private fun saved(typed: Double, units: UnitSystem, typedRate: Double = 0.0, uuid: String = ""): TripRecord {
        val miles = TripUnits.milesFromInput(typed.toString(), units, null)!!
        val rate = TripUnits.ratePerMileFromInput(typedRate.toString(), units, null)!!
        return TripUnits.withCanonical(trip(0.0, uuid = uuid), miles, rate)
    }

    // --- Conversion ---

    @Test
    fun `a 46 mile trip stays 46 miles and shows as 74 km after switching to metric`() {
        val t = saved(46.0, UnitSystem.IMPERIAL)
        assertTrue(TripUnits.isCanonical(t))
        assertEquals(46.0, t.calculatedDistance, 1e-12)
        assertEquals(46.0, t.endOdometer, 1e-12)
        assertEquals("46.0 mi", TripUnits.formatDistance(TripUnits.miles(t, UnitSystem.IMPERIAL), UnitSystem.IMPERIAL, Locale.US))
        assertEquals("74.03 km", TripUnits.formatDistance(TripUnits.miles(t, UnitSystem.METRIC), UnitSystem.METRIC, Locale.US))
        assertEquals("46.0 mi", TripUnits.formatDistance(TripUnits.miles(t, UnitSystem.UK_MIXED), UnitSystem.UK_MIXED, Locale.US))
        // Switching back is lossless: the row never changed.
        assertEquals(46.0, TripUnits.miles(t, UnitSystem.IMPERIAL), 1e-12)
    }

    @Test
    fun `a 46 km trip is stored as miles and shows 46 km again`() {
        val t = saved(46.0, UnitSystem.METRIC)
        assertEquals(46.0 / UnitConverter.KM_PER_MILE, t.calculatedDistance, 1e-12)
        assertEquals("46.0 km", TripUnits.formatDistance(TripUnits.miles(t, UnitSystem.METRIC), UnitSystem.METRIC, Locale.US))
        assertEquals("28.58 mi", TripUnits.formatDistance(TripUnits.miles(t, UnitSystem.IMPERIAL), UnitSystem.IMPERIAL, Locale.US))
        assertEquals("46", TripUnits.distanceInputText(t.calculatedDistance, UnitSystem.METRIC))
    }

    @Test
    fun `the reimbursement amount is the same in every unit system`() {
        // 46 mi at 0.725/mi = 33.35; in metric the same trip is 74.03 km at 0.4505/km.
        val t = saved(46.0, UnitSystem.IMPERIAL, typedRate = 0.725)
        for (units in UnitSystem.entries) assertEquals(33.35, TripUnits.amount(t, units), 1e-9)
        assertEquals("0.725", TripUnits.rateInputText(t.reimbursementRate, UnitSystem.IMPERIAL))
        assertEquals("0.4505", TripUnits.rateInputText(t.reimbursementRate, UnitSystem.METRIC))

        // Logged in metric: 100 km at 0.45/km = 45.00, stored as 62.14 mi at 0.7242/mi.
        val km = saved(100.0, UnitSystem.METRIC, typedRate = 0.45)
        assertEquals(0.45 * UnitConverter.KM_PER_MILE, km.reimbursementRate, 1e-12)
        for (units in UnitSystem.entries) assertEquals(45.0, TripUnits.amount(km, units), 1e-9)
    }

    @Test
    fun `saving the dialog unchanged keeps the stored values exactly`() {
        val t = saved(46.0, UnitSystem.METRIC, typedRate = 0.45)
        for (units in UnitSystem.entries) {
            val distText = TripUnits.distanceInputText(t.calculatedDistance, units)
            val rateText = TripUnits.rateInputText(t.reimbursementRate, units)
            assertEquals(t.calculatedDistance, TripUnits.milesFromInput(distText, units, t.calculatedDistance)!!, 0.0)
            assertEquals(t.reimbursementRate, TripUnits.ratePerMileFromInput(rateText, units, t.reimbursementRate)!!, 0.0)
        }
        // A real edit converts the new number.
        assertEquals(50.0 / UnitConverter.KM_PER_MILE, TripUnits.milesFromInput("50", UnitSystem.METRIC, t.calculatedDistance)!!, 1e-12)
        // Comma decimals are accepted; negative and junk are refused.
        assertEquals(12.5, TripUnits.milesFromInput("12,5", UnitSystem.IMPERIAL, null)!!, 1e-12)
        assertNull(TripUnits.milesFromInput("-3", UnitSystem.IMPERIAL, null))
        assertNull(TripUnits.milesFromInput("abc", UnitSystem.IMPERIAL, null))
    }

    @Test
    fun `GPS distance and reimbursement use the converted distance`() {
        // A GPS trip of 10 km saved by TripTrackingService (meters -> miles) and a typed km trip.
        val gps = TripUnits.withCanonical(trip(0.0), 10_000.0 / 1609.344, 0.725)
        val spansMetric = GpsDistanceCalculator.tripSpans(listOf(gps), UnitSystem.METRIC)
        val spansImperial = GpsDistanceCalculator.tripSpans(listOf(gps), UnitSystem.IMPERIAL)
        assertEquals(10.0 / UnitConverter.KM_PER_MILE, spansMetric.single().miles, 1e-9)
        assertEquals(spansMetric.single().miles, spansImperial.single().miles, 0.0)
    }

    // --- One-time upgrade rule ---

    @Test
    fun `older rows are read in the unit active at upgrade`() {
        val legacy = trip(46.0, rate = 0.45) // typed as "46" in an older version, odometers 0
        assertFalse(TripUnits.isCanonical(legacy))

        val metric = TripUnits.normalized(legacy, UnitSystem.METRIC)!!
        assertTrue(TripUnits.isCanonical(metric))
        assertEquals(46.0 / UnitConverter.KM_PER_MILE, metric.calculatedDistance, 1e-12)
        assertEquals("46.0 km", TripUnits.formatDistance(metric.calculatedDistance, UnitSystem.METRIC, Locale.US))
        // The amount the older version showed (46 x 0.45 = 20.70) is kept.
        assertEquals(20.70, TripUnits.amount(metric, UnitSystem.IMPERIAL), 1e-9)

        val imperial = TripUnits.normalized(legacy, UnitSystem.IMPERIAL)!!
        assertEquals(46.0, imperial.calculatedDistance, 0.0)
        assertEquals(0.45, imperial.reimbursementRate, 0.0)
        assertEquals(46.0, imperial.endOdometer, 0.0)

        // UK mixed counts distance in miles.
        assertEquals(46.0, TripUnits.normalized(legacy, UnitSystem.UK_MIXED)!!.calculatedDistance, 0.0)
    }

    @Test
    fun `the upgrade rewrite is idempotent and never converts twice`() {
        val legacy = trip(46.0, rate = 0.45)
        val once = TripUnits.normalized(legacy, UnitSystem.METRIC)!!
        for (units in UnitSystem.entries) assertNull(TripUnits.normalized(once, units))
        // Reading it before and after the rewrite gives the same miles in the same unit.
        assertEquals(TripUnits.miles(legacy, UnitSystem.METRIC), TripUnits.miles(once, UnitSystem.METRIC), 0.0)
    }

    @Test
    fun `rows the server computed from odometers and empty rows are already canonical`() {
        // Garage Server's trip form stores calculatedDistance = endOdometer - startOdometer in miles.
        val server = trip(46.0, start = 12_000.0, end = 12_046.0)
        assertTrue(TripUnits.isCanonical(server))
        assertNull(TripUnits.normalized(server, UnitSystem.METRIC))
        assertEquals("74.03 km", TripUnits.formatDistance(TripUnits.miles(server, UnitSystem.METRIC), UnitSystem.METRIC, Locale.US))
        assertTrue(TripUnits.isCanonical(trip(0.0)))
        // An edit keeps the start odometer and moves the end with the distance.
        val edited = TripUnits.withCanonical(server, 50.0, 0.0)
        assertEquals(12_050.0, edited.endOdometer, 1e-9)
        assertTrue(TripUnits.isCanonical(edited))
        val km = TripUnits.withCanonical(server, 50.0 / UnitConverter.KM_PER_MILE, 0.0)
        assertTrue(TripUnits.isCanonical(km))
    }

    // --- Trip dialog ---

    @Test
    fun `the dialog stores typed km as miles and an untouched edit is the same record`() {
        val new = tripFromDialog(null, TripCategory.PERSONAL, "46", "0.45", "Airport", UnitSystem.METRIC, startMs = 5L)
        assertEquals(46.0 / UnitConverter.KM_PER_MILE, new.calculatedDistance, 1e-12)
        assertEquals(0.45 * UnitConverter.KM_PER_MILE, new.reimbursementRate, 1e-12)
        assertTrue(TripUnits.isCanonical(new))
        assertEquals(5L, new.startDate)

        // Saved, synced (uuid filled in), then opened again in metric and in imperial.
        val stored = new.copy(id = 7, vehicleId = 1, uuid = "u-1", updatedAt = 99, tollExpense = 3.5)
        for (units in UnitSystem.entries) {
            val unchanged = tripFromDialog(
                stored, stored.category,
                TripUnits.distanceInputText(TripUnits.miles(stored, units), units),
                TripUnits.rateInputText(TripUnits.ratePerMile(stored, units), units),
                stored.notes, units, startMs = stored.startDate, endMs = stored.endDate,
            )
            assertEquals(stored, unchanged)
        }

        // A real edit in imperial keeps the sync key, dates and tolls.
        val edited = tripFromDialog(stored, stored.category, "30", "0.725", "Airport", UnitSystem.IMPERIAL, startMs = stored.startDate, endMs = stored.endDate)
        assertEquals(30.0, edited.calculatedDistance, 0.0)
        assertEquals("u-1", edited.uuid)
        assertEquals(5L, edited.startDate)
        assertEquals(3.5, edited.tollExpense, 0.0)
        assertTrue(TripUnits.isCanonical(edited))
    }

    @Test
    fun `opening an older row in the dialog shows it in the current unit`() {
        val legacy = trip(46.0, rate = 0.45)
        assertEquals("46", TripUnits.distanceInputText(TripUnits.miles(legacy, UnitSystem.METRIC), UnitSystem.METRIC))
        assertEquals("0.45", TripUnits.rateInputText(TripUnits.ratePerMile(legacy, UnitSystem.METRIC), UnitSystem.METRIC))
        val saved = tripFromDialog(legacy, legacy.category, "46", "0.45", "", UnitSystem.METRIC, startMs = legacy.startDate, endMs = legacy.endDate)
        assertEquals(TripUnits.normalized(legacy, UnitSystem.METRIC), saved)
    }

    // --- Mixed units across synced phones ---

    /** A row as the sync wire carries it: the same columns arrive on the other phone. */
    private fun viaSync(row: TripRecord): TripRecord = row.copy(id = 0)

    @Test
    fun `two phones with different units agree on every synced trip`() {
        val phoneA = UnitSystem.METRIC
        val phoneB = UnitSystem.IMPERIAL

        // Before the update: A typed 46 (km), B typed 30 (mi); both are synced to both phones.
        val legacyFromA = trip(46.0, rate = 0.45, uuid = "a")
        val legacyFromB = trip(30.0, rate = 0.725, uuid = "b")

        // B updates first and rewrites every legacy row it holds in its own unit (miles)...
        val bRows = listOf(legacyFromA, legacyFromB).map { TripUnits.normalized(it, phoneB) ?: it }
        // ...and pushes them; A (updated later) pulls canonical rows and has nothing left to convert.
        val aRows = bRows.map(::viaSync)
        assertTrue(aRows.all { TripUnits.normalized(it, phoneA) == null })

        // From now on both phones show the same distance in their own unit, and the same amount.
        for ((a, b) in aRows.zip(bRows)) {
            val milesA = TripUnits.miles(a, phoneA)
            val milesB = TripUnits.miles(b, phoneB)
            assertEquals(milesB, milesA, 0.0)
            assertEquals(TripUnits.amount(b, phoneB), TripUnits.amount(a, phoneA), 0.0)
            assertEquals(UnitConverter.milesToKm(milesB), TripUnits.displayDistance(milesA, phoneA), 1e-12)
        }

        // New trips logged after the update agree as well: 46 km on A is 28.58 mi on B.
        val newOnA = saved(46.0, phoneA, typedRate = 0.45, uuid = "c")
        val onB = viaSync(newOnA)
        assertNull(TripUnits.normalized(onB, phoneB))
        assertEquals("28.58 mi", TripUnits.formatDistance(TripUnits.miles(onB, phoneB), phoneB, Locale.US))
        assertEquals("46.0 km", TripUnits.formatDistance(TripUnits.miles(newOnA, phoneA), phoneA, Locale.US))
        assertEquals(20.70, TripUnits.amount(onB, phoneB), 1e-9)

        // Switching A to imperial and back changes nothing stored.
        for (units in listOf(UnitSystem.IMPERIAL, UnitSystem.METRIC)) {
            assertNull(TripUnits.normalized(newOnA, units))
            assertEquals(newOnA.calculatedDistance, TripUnits.miles(newOnA, units), 0.0)
        }
    }

    @Test
    fun `a row edited on a phone that still runs an older version is read once more by an updated phone`() {
        val canonical = saved(46.0, UnitSystem.IMPERIAL, uuid = "x")
        // The older dialog saves the typed number with both odometers 0 (e.g. 50 in its unit, km).
        val fromOldPhone = canonical.copy(calculatedDistance = 50.0, startOdometer = 0.0, endOdometer = 0.0)
        assertFalse(TripUnits.isCanonical(fromOldPhone))
        val fixed = TripUnits.normalized(viaSync(fromOldPhone), UnitSystem.METRIC)!!
        assertEquals(50.0 / UnitConverter.KM_PER_MILE, fixed.calculatedDistance, 1e-12)
        assertNull(TripUnits.normalized(fixed, UnitSystem.IMPERIAL))
    }
}
