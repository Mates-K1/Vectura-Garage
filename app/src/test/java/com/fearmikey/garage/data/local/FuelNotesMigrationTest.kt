package com.fearmikey.garage.data.local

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
 * MIGRATION_45_46 on desktop SQLite: the real v45 schema gets `fuel_records.notes` (issue #103),
 * matching the v46 schema Room exported; existing fill-ups (and old backups) get empty notes, and
 * the sync triggers still stamp `updatedAt` when notes change.
 */
class FuelNotesMigrationTest {
    private lateinit var dir: File
    private lateinit var db: Connection

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("fuel-notes-migration").toFile()
        db = DriverManager.getConnection("jdbc:sqlite:${File(dir, "garage.db").path}")
        exec("PRAGMA foreign_keys = ON")
        createStatements(schema(45)).forEach(::exec)
        SyncSchema.setup(45).forEach(::exec)
        exec("INSERT INTO vehicles (id, vin, make, model, trim) VALUES (1, '', 'Toyota', 'Tacoma', '')")
        exec(
            "INSERT INTO fuel_records (id, vehicleId, date, mileage, gallons, totalCost, pricePerGallon, isFullTank, missedFuelUp) " +
                "VALUES (10, 1, 1000, 52000, 15.2, 53.2, 3.5, 1, 1)",
        )
        exec("PRAGMA user_version = 45")
    }

    @After
    fun tearDown() {
        if (!db.isClosed) db.close()
        dir.deleteRecursively()
    }

    @Test
    fun `migration adds notes as in the exported v46 schema and keeps existing rows`() {
        MIGRATION_45_46_STATEMENTS.forEach(::exec)

        val expected = createStatements(schema(46).entity("fuel_records")).first()
        val reference = DriverManager.getConnection("jdbc:sqlite::memory:").use { ref ->
            ref.createStatement().use { it.execute(expected) }
            columns(ref)
        }
        assertEquals(reference, columns(db))
        assertEquals("", string("SELECT notes FROM fuel_records WHERE id = 10"))
        assertEquals(1L, long("SELECT missedFuelUp FROM fuel_records WHERE id = 10"))
        assertEquals(52000L, long("SELECT CAST(mileage AS INTEGER) FROM fuel_records WHERE id = 10"))

        // Rows written without the column (older code paths, old backups) still get the default.
        exec("INSERT INTO fuel_records (vehicleId, date, mileage, gallons, totalCost, pricePerGallon, isFullTank) VALUES (1, 2000, 52300, 10, 35, 3.5, 1)")
        assertEquals("", string("SELECT notes FROM fuel_records WHERE mileage = 52300"))
    }

    @Test
    fun `migration is registered and the database is at least on v46`() {
        assertTrue(GARAGE_DATABASE_VERSION >= 46)
        assertTrue(ALL_MANUAL_MIGRATIONS.any { it === MIGRATION_45_46 && it.startVersion == 45 && it.endVersion == 46 })
    }

    @Test
    fun `editing notes stamps updatedAt so sync sends them`() {
        MIGRATION_45_46_STATEMENTS.forEach(::exec)
        exec("UPDATE fuel_records SET updatedAt = 1 WHERE id = 10")
        exec("UPDATE fuel_records SET notes = 'Costco, cheap gas' WHERE id = 10")
        assertEquals(true, long("SELECT updatedAt FROM fuel_records WHERE id = 10") > 1L)
        assertEquals("Costco, cheap gas", string("SELECT notes FROM fuel_records WHERE id = 10"))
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
