package com.fearmikey.garage.data.sync

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trip units across two phones syncing one garage through Garage Server (DECISIONS.md D7), on real
 * (desktop) SQLite with the app's schema, sync triggers and sync engine: one phone metric, one
 * imperial, older trips in both, updated one after the other.
 */
class TripUnitsSyncTest {

    private val vehicleUuid = "veh-1"

    private fun vehicle() = RemoteRecord(
        "vehicles", vehicleUuid, 1_000, null,
        JsonObject().apply { addProperty("make", "Honda"); addProperty("model", "Civic"); addProperty("vin", ""); addProperty("trim", "") },
    )

    private fun newPhone(): JdbcSupportDatabase =
        JdbcSupportDatabase.create().also { it.engine().apply(listOf(vehicle()), force = false) }

    private fun vehicleId(db: JdbcSupportDatabase): Long = db.long("SELECT id FROM vehicles WHERE uuid = ?", vehicleUuid)

    /** A trip row as an older app version wrote it: the typed number, odometers 0. */
    private fun insertLegacyTrip(db: JdbcSupportDatabase, uuid: String, typed: Double, rate: Double) {
        db.execSQL(
            "INSERT INTO trip_records (vehicleId, startDate, endDate, startOdometer, endOdometer, calculatedDistance, category, " +
                "reimbursementRate, tollExpense, parkingExpense, notes, isReimbursed, uuid) VALUES (?, 1000, 2000, 0.0, 0.0, ?, 'BUSINESS', ?, 0.0, 0.0, '', 0, ?)",
            arrayOf<Any?>(vehicleId(db), typed, rate, uuid),
        )
    }

    /** A trip as this version saves it (TripUnits.withCanonical), e.g. from the trip dialog. */
    private fun insertTrip(db: JdbcSupportDatabase, uuid: String, trip: TripRecord) {
        db.execSQL(
            "INSERT INTO trip_records (vehicleId, startDate, endDate, startOdometer, endOdometer, calculatedDistance, category, " +
                "reimbursementRate, tollExpense, parkingExpense, notes, isReimbursed, uuid) VALUES (?, 1000, 2000, ?, ?, ?, 'BUSINESS', ?, 0.0, 0.0, '', 0, ?)",
            arrayOf<Any?>(vehicleId(db), trip.startOdometer, trip.endOdometer, trip.calculatedDistance, trip.reimbursementRate, uuid),
        )
    }

    private fun blank() = TripRecord(
        vehicleId = 1, startDate = 1000, endDate = 2000, startOdometer = 0.0, endOdometer = 0.0, calculatedDistance = 0.0,
        category = TripCategory.BUSINESS, reimbursementRate = 0.0, tollExpense = 0.0, parkingExpense = 0.0, notes = "", isReimbursed = false,
    )

    /** What TripUnitNormalizer does, against the same SQL condition TripDao selects with. */
    private fun normalize(db: JdbcSupportDatabase, units: UnitSystem): Int {
        val legacy = db.query(
            "SELECT id, startOdometer, endOdometer, calculatedDistance, reimbursementRate FROM trip_records WHERE " + TripUnits.NOT_CANONICAL_SQL,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    blank().copy(id = c.getLong(0), startOdometer = c.getDouble(1), endOdometer = c.getDouble(2), calculatedDistance = c.getDouble(3), reimbursementRate = c.getDouble(4)),
                )
            }
        }
        val rewritten = legacy.mapNotNull { TripUnits.normalized(it, units) }
        for (t in rewritten) {
            db.execSQL(
                "UPDATE trip_records SET calculatedDistance = ?, endOdometer = ?, reimbursementRate = ? WHERE id = ?",
                arrayOf<Any?>(t.calculatedDistance, t.endOdometer, t.reimbursementRate, t.id),
            )
        }
        return rewritten.size
    }

    /** One push from [from] to Garage Server and the pull on [to], through the JSON wire form. */
    private fun sync(from: JdbcSupportDatabase, to: JdbcSupportDatabase): Int {
        val outgoing = from.engine().collectOutbox()
        val remote = outgoing.map { r ->
            val wire = JsonObject().apply { addProperty("entity", r.entity); addProperty("uuid", r.uuid); addProperty("updatedAt", r.updatedAt); add("fields", r.fields) }
            val back = JsonParser.parseString(wire.toString()).asJsonObject
            RemoteRecord(back.get("entity").asString, back.get("uuid").asString, back.get("updatedAt").asLong, null, back.getAsJsonObject("fields"))
        }
        to.engine().apply(remote, force = false)
        from.engine().clearOutboxUpTo(from.engine().maxOutboxSeq())
        return outgoing.size
    }

    private data class Stored(val miles: Double, val endOdometer: Double, val ratePerMile: Double)

    private fun stored(db: JdbcSupportDatabase, uuid: String): Stored =
        db.query("SELECT calculatedDistance, endOdometer, reimbursementRate FROM trip_records WHERE uuid = ?", arrayOf(uuid)).use { c ->
            c.moveToFirst(); Stored(c.getDouble(0), c.getDouble(1), c.getDouble(2))
        }

    private fun row(db: JdbcSupportDatabase, uuid: String): TripRecord =
        stored(db, uuid).let { blank().copy(calculatedDistance = it.miles, endOdometer = it.endOdometer, reimbursementRate = it.ratePerMile) }

    @Test
    fun phonesWithDifferentUnitsEndUpWithTheSameTripsAndNeverConvertTwice() {
        val metricPhone = newPhone()
        val imperialPhone = newPhone()
        val metric = UnitSystem.METRIC
        val imperial = UnitSystem.IMPERIAL

        // Before the update: the metric phone logged "46" (km), and that row synced to the other phone.
        insertLegacyTrip(metricPhone, "t-km", typed = 46.0, rate = 0.45)
        sync(metricPhone, imperialPhone)
        assertEquals(46.0, stored(imperialPhone, "t-km").miles, 0.0)

        // The metric phone updates first: its upgrade pass reads the row in km, once.
        assertEquals(1, normalize(metricPhone, metric))
        assertEquals(46.0 / UnitConverter.KM_PER_MILE, stored(metricPhone, "t-km").miles, 1e-12)
        assertEquals(0, normalize(metricPhone, metric))
        // The rewrite is a normal edit: it is queued and reaches the other phone.
        assertTrue(metricPhone.long("SELECT COUNT(*) FROM sync_outbox WHERE tbl = 'trip_records'") == 1L)
        sync(metricPhone, imperialPhone)
        assertEquals(stored(metricPhone, "t-km"), stored(imperialPhone, "t-km"))

        // The imperial phone updates later: the synced row is already canonical, nothing to convert.
        assertEquals(0, normalize(imperialPhone, imperial))
        assertEquals(46.0 / UnitConverter.KM_PER_MILE, stored(imperialPhone, "t-km").miles, 1e-12)

        // Both show the same trip in their own unit, with the same reimbursement (46 x 0.45 = 20.70).
        val onMetric = row(metricPhone, "t-km")
        val onImperial = row(imperialPhone, "t-km")
        assertEquals(46.0, TripUnits.displayDistance(TripUnits.miles(onMetric, metric), metric), 1e-9)
        assertEquals(28.5830, TripUnits.displayDistance(TripUnits.miles(onImperial, imperial), imperial), 1e-4)
        assertEquals(20.70, TripUnits.amount(onMetric, metric), 1e-9)
        assertEquals(20.70, TripUnits.amount(onImperial, imperial), 1e-9)

        // A new 30 mi trip logged on the imperial phone shows as 48.28 km on the metric one.
        insertTrip(imperialPhone, "t-mi", TripUnits.withCanonical(blank(), 30.0, 0.725))
        sync(imperialPhone, metricPhone)
        assertEquals(0, normalize(metricPhone, metric))
        assertEquals(48.28032, TripUnits.displayDistance(TripUnits.miles(row(metricPhone, "t-mi"), metric), metric), 1e-9)
        assertEquals(21.75, TripUnits.amount(row(metricPhone, "t-mi"), metric), 1e-9)

        // Switching units and running the pass again (it runs before every unit switch) changes nothing.
        for (units in UnitSystem.entries) {
            assertEquals(0, normalize(metricPhone, units))
            assertEquals(0, normalize(imperialPhone, units))
        }
        assertEquals(stored(metricPhone, "t-km"), stored(imperialPhone, "t-km"))
        assertEquals(stored(metricPhone, "t-mi"), stored(imperialPhone, "t-mi"))
    }

    @Test
    fun anOlderRowPulledAfterTheUpgradeIsReadOnceInThisPhonesUnit() {
        // A phone still on the older version keeps logging typed numbers; an updated phone pulls them.
        val oldPhone = newPhone()
        val updated = newPhone()
        insertLegacyTrip(oldPhone, "t-old", typed = 10.0, rate = 0.0)
        sync(oldPhone, updated)
        // Before the pass the updated phone already reads it in its unit (no flicker), then pins it.
        assertEquals(10.0 / UnitConverter.KM_PER_MILE, TripUnits.miles(row(updated, "t-old"), UnitSystem.METRIC), 1e-12)
        assertEquals(1, normalize(updated, UnitSystem.METRIC))
        assertEquals(0, normalize(updated, UnitSystem.IMPERIAL))
        assertEquals(10.0 / UnitConverter.KM_PER_MILE, stored(updated, "t-old").miles, 1e-12)
    }
}
