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
 * MIGRATION_46_47 on desktop SQLite: the real v46 schema gets `modification_records.partNumber`
 * (Vectura-Garage-Server#45), matching the v47 schema Room exported; existing mods (and old
 * backups) get an empty part number, and the sync triggers still stamp `updatedAt` when it changes.
 */
class ModPartNumberMigrationTest {
    private lateinit var dir: File
    private lateinit var db: Connection

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("mod-part-number-migration").toFile()
        db = DriverManager.getConnection("jdbc:sqlite:${File(dir, "garage.db").path}")
        exec("PRAGMA foreign_keys = ON")
        createStatements(schema(46)).forEach(::exec)
        SyncSchema.setup(46).forEach(::exec)
        exec("INSERT INTO vehicles (id, vin, make, model, trim) VALUES (1, '', 'Toyota', 'Tacoma', '')")
        exec(
            "INSERT INTO modification_records (id, vehicleId, title, category, description, date, cost, productUrl) " +
                "VALUES (10, 1, 'Lift kit', 'SUSPENSION', '2 inch', 1000, 1200.0, 'https://example.com/lift')",
        )
        exec("PRAGMA user_version = 46")
    }

    @After
    fun tearDown() {
        if (!db.isClosed) db.close()
        dir.deleteRecursively()
    }

    @Test
    fun `migration adds partNumber as in the exported v47 schema and keeps existing rows`() {
        MIGRATION_46_47_STATEMENTS.forEach(::exec)

        val expected = createStatements(schema(47).entity("modification_records")).first()
        val reference = DriverManager.getConnection("jdbc:sqlite::memory:").use { ref ->
            ref.createStatement().use { it.execute(expected) }
            columns(ref)
        }
        assertEquals(reference, columns(db))
        assertEquals("", string("SELECT partNumber FROM modification_records WHERE id = 10"))
        assertEquals("Lift kit", string("SELECT title FROM modification_records WHERE id = 10"))
        assertEquals("https://example.com/lift", string("SELECT productUrl FROM modification_records WHERE id = 10"))

        // Rows written without the column (older code paths, old backups) still get the default.
        exec("INSERT INTO modification_records (vehicleId, title, category, description, date, cost) VALUES (1, 'Tint', 'EXTERIOR', '', 2000, 0)")
        assertEquals("", string("SELECT partNumber FROM modification_records WHERE title = 'Tint'"))
    }

    @Test
    fun `migration is the last manual step and the database is on v47`() {
        assertEquals(47, GARAGE_DATABASE_VERSION)
        assertTrue(ALL_MANUAL_MIGRATIONS.last() === MIGRATION_46_47)
        assertTrue(MIGRATION_46_47.startVersion == 46 && MIGRATION_46_47.endVersion == 47)
    }

    @Test
    fun `editing the part number stamps updatedAt so sync sends it`() {
        MIGRATION_46_47_STATEMENTS.forEach(::exec)
        exec("UPDATE modification_records SET updatedAt = 1 WHERE id = 10")
        exec("UPDATE modification_records SET partNumber = 'RC-123' WHERE id = 10")
        assertTrue(long("SELECT updatedAt FROM modification_records WHERE id = 10") > 1L)
        assertEquals("RC-123", string("SELECT partNumber FROM modification_records WHERE id = 10"))
    }

    private fun string(sql: String): String =
        db.createStatement().use { s -> s.executeQuery(sql).use { it.next(); it.getString(1) } }

    private fun exec(sql: String) {
        db.createStatement().use { it.execute(sql) }
    }

    private fun long(sql: String): Long =
        db.createStatement().use { s -> s.executeQuery(sql).use { it.next(); it.getLong(1) } }

    /** name -> (type, notNull, default) of modification_records. */
    private fun columns(conn: Connection): Map<String, Triple<String, Boolean, String?>> =
        conn.createStatement().use { s ->
            s.executeQuery("PRAGMA table_info(`modification_records`)").use { rs ->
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
