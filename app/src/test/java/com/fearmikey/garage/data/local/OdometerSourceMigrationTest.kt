package com.fearmikey.garage.data.local

import com.fearmikey.garage.data.local.entity.OdometerSource
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager

/**
 * MIGRATION_48_49 on desktop SQLite: the real v48 schema gets `fuel_records.odometerSource` (issue
 * #113 phase 2), matching the v49 schema Room exported; existing fill-ups (and old backups) become
 * typed readings (MANUAL), and the sync triggers still stamp and queue a change of the source.
 */
class OdometerSourceMigrationTest {
    private lateinit var dir: File
    private lateinit var db: Connection

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("odometer-source-migration").toFile()
        db = DriverManager.getConnection("jdbc:sqlite:${File(dir, "garage.db").path}")
        exec("PRAGMA foreign_keys = ON")
        createStatements(schema(48)).forEach(::exec)
        SyncSchema.setup(48).forEach(::exec)
        exec("INSERT INTO vehicles (id, vin, make, model, trim) VALUES (1, '', 'Toyota', 'Tacoma', '')")
        exec(
            "INSERT INTO fuel_records (id, vehicleId, date, mileage, gallons, totalCost, pricePerGallon, isFullTank, missedFuelUp, notes) " +
                "VALUES (10, 1, 1000, 52000, 15.2, 53.2, 3.5, 1, 0, 'Costco')",
        )
        exec("PRAGMA user_version = 48")
    }

    @After
    fun tearDown() {
        if (!db.isClosed) db.close()
        dir.deleteRecursively()
    }

    @Test
    fun `migration adds odometerSource as in the exported v49 schema and keeps existing rows`() {
        MIGRATION_48_49_STATEMENTS.forEach(::exec)

        val expected = createStatements(schema(49).entity("fuel_records")).first()
        val reference = DriverManager.getConnection("jdbc:sqlite::memory:").use { ref ->
            ref.createStatement().use { it.execute(expected) }
            columns(ref)
        }
        assertEquals(reference, columns(db))
        assertEquals(OdometerSource.MANUAL.name, string("SELECT odometerSource FROM fuel_records WHERE id = 10"))
        assertEquals("Costco", string("SELECT notes FROM fuel_records WHERE id = 10"))
        assertEquals(52000L, long("SELECT CAST(mileage AS INTEGER) FROM fuel_records WHERE id = 10"))

        // Rows written without the column (older code paths, old backups) still get the default.
        exec("INSERT INTO fuel_records (vehicleId, date, mileage, gallons, totalCost, pricePerGallon, isFullTank) VALUES (1, 2000, 52300, 10, 35, 3.5, 1)")
        assertEquals("MANUAL", string("SELECT odometerSource FROM fuel_records WHERE mileage = 52300"))
    }

    @Test
    fun `migration is registered and the database is at least on v49`() {
        assertTrue(GARAGE_DATABASE_VERSION >= 49)
        assertTrue(ALL_MANUAL_MIGRATIONS.any { it === MIGRATION_48_49 && it.startVersion == 48 && it.endVersion == 49 })
    }

    @Test
    fun `changing the source stamps updatedAt and queues the row for sync`() {
        MIGRATION_48_49_STATEMENTS.forEach(::exec)
        exec("DELETE FROM sync_outbox")
        exec("UPDATE fuel_records SET updatedAt = 1 WHERE id = 10")
        exec("DELETE FROM sync_outbox")
        exec("UPDATE fuel_records SET odometerSource = 'GPS_ESTIMATE' WHERE id = 10")
        assertTrue(long("SELECT updatedAt FROM fuel_records WHERE id = 10") > 1L)
        assertEquals(1L, long("SELECT COUNT(*) FROM sync_outbox WHERE tbl = 'fuel_records'"))
    }

    @Test
    fun `unknown stored values read as a typed reading`() {
        val converters = Converters()
        assertEquals(OdometerSource.MANUAL, converters.toOdometerSource("SOMETHING_NEW"))
        assertEquals(OdometerSource.MANUAL, converters.toOdometerSource(null))
        assertEquals(OdometerSource.GPS_ESTIMATE, converters.toOdometerSource(converters.fromOdometerSource(OdometerSource.GPS_ESTIMATE)))
    }

    private fun string(sql: String): String =
        db.createStatement().use { s -> s.executeQuery(sql).use { it.next(); it.getString(1) } }

    private fun exec(sql: String) {
        db.createStatement().use { it.execute(sql) }
    }

    private fun long(sql: String): Long =
        db.createStatement().use { s -> s.executeQuery(sql).use { it.next(); it.getLong(1) } }

    /** name -> (type, notNull, default) of fuel_records. */
    private fun columns(conn: Connection): Map<String, Triple<String, Boolean, String?>> =
        conn.createStatement().use { s ->
            s.executeQuery("PRAGMA table_info(`fuel_records`)").use { rs ->
                buildMap {
                    while (rs.next()) put(rs.getString("name"), Triple(rs.getString("type"), rs.getInt("notnull") == 1, rs.getString("dflt_value")))
                }
            }
        }

    private fun schema(version: Int): JsonObject {
        val file = File("schemas/com.fearmikey.garage.data.local.GarageDatabase/$version.json")
        return JsonParser.parseString(file.readText()).asJsonObject.getAsJsonObject("database")
    }

    private fun JsonObject.entity(table: String): JsonObject {
        val match = getAsJsonArray("entities").map { it.asJsonObject }.first { it.get("tableName").asString == table }
        return JsonObject().apply { add("entities", com.google.gson.JsonArray().apply { add(match) }) }
    }

    private fun createStatements(schema: JsonObject): List<String> =
        schema.getAsJsonArray("entities").flatMap { e ->
            val entity = e.asJsonObject
            val indices = entity.getAsJsonArray("indices")?.map { it.asJsonObject.get("createSql").asString }.orEmpty()
            (listOf(entity.get("createSql").asString) + indices).map { it.replace("\${TABLE_NAME}", entity.get("tableName").asString) }
        }
}
