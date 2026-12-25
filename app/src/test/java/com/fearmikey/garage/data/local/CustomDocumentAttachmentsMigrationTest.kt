package com.fearmikey.garage.data.local

import com.fearmikey.garage.data.local.entity.CustomDocumentCategory
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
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
 * MIGRATION_47_48 on desktop SQLite (issue #126): `custom_documents` is rebuilt to the exported v48
 * schema; an old single `imageUri` becomes the first attachment (readable by Converters), other
 * fields, uuid and LubeLogger-free rows survive, the sync triggers work again, and migrated rows
 * with an attachment are queued so Garage Server gets the new value.
 */
class CustomDocumentAttachmentsMigrationTest {
    private lateinit var dir: File
    private lateinit var db: Connection

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("custom-doc-migration").toFile()
        db = DriverManager.getConnection("jdbc:sqlite:${File(dir, "garage.db").path}")
        exec("PRAGMA foreign_keys = ON")
        createStatements(schema(47)).forEach(::exec)
        SyncSchema.setup(47).forEach(::exec)
        exec("INSERT INTO vehicles (id, vin, make, model, trim) VALUES (1, '', 'Toyota', 'Tacoma', '')")
        exec(
            "INSERT INTO custom_documents (id, vehicleId, title, referenceNumber, expiration, cost, notes, imageUri) " +
                "VALUES (10, 1, 'Extended warranty', 'EW-1', 5000, 1899.0, 'Call', 'abc-123.jpg')",
        )
        exec("INSERT INTO custom_documents (id, vehicleId, title) VALUES (11, 1, 'Title')")
        exec("INSERT INTO custom_documents (id, vehicleId, title, imageUri) VALUES (12, 1, 'Loan', 'scan.pdf')")
        // Start from a clean outbox, as after a finished sync.
        exec("DELETE FROM sync_outbox")
        exec("PRAGMA user_version = 47")
    }

    @After
    fun tearDown() {
        if (!db.isClosed) db.close()
        dir.deleteRecursively()
    }

    @Test
    fun `migration produces the exported v48 table`() {
        MIGRATION_47_48_STATEMENTS.forEach(::exec)
        val expected = createStatements(schema(48).entity("custom_documents"))
        val reference = DriverManager.getConnection("jdbc:sqlite::memory:").use { ref ->
            ref.createStatement().use { st -> createStatements(schema(48).entity("vehicles")).forEach { st.execute(it) } }
            ref.createStatement().use { st -> expected.forEach { st.execute(it) } }
            columns(ref) to indexes(ref)
        }
        assertEquals(reference, columns(db) to indexes(db))
    }

    @Test
    fun `old image becomes the first attachment and other fields survive`() {
        val uuid = string("SELECT uuid FROM custom_documents WHERE id = 10")
        MIGRATION_47_48_STATEMENTS.forEach(::exec)

        val converters = Converters()
        assertEquals(
            listOf(MaintenanceAttachment(filename = "abc-123.jpg")),
            converters.toMaintenanceAttachments(string("SELECT attachments FROM custom_documents WHERE id = 10")),
        )
        assertEquals(
            listOf(MaintenanceAttachment(filename = "scan.pdf")),
            converters.toMaintenanceAttachments(string("SELECT attachments FROM custom_documents WHERE id = 12")),
        )
        assertEquals("[]", string("SELECT attachments FROM custom_documents WHERE id = 11"))
        assertEquals(uuid, string("SELECT uuid FROM custom_documents WHERE id = 10"))
        assertEquals("Extended warranty|EW-1|5000|1899.0|Call", string("SELECT title || '|' || referenceNumber || '|' || expiration || '|' || cost || '|' || notes FROM custom_documents WHERE id = 10"))
        assertEquals(CustomDocumentCategory.OTHER.name, string("SELECT category FROM custom_documents WHERE id = 10"))
        assertEquals("[]", string("SELECT lubeLoggerFileLocations FROM custom_documents WHERE id = 10"))
        assertEquals(0L, long("SELECT count(*) FROM custom_documents WHERE date IS NOT NULL OR lubeLoggerId IS NOT NULL OR lubeLoggerSyncHash IS NOT NULL"))
    }

    @Test
    fun `migrated rows with an attachment are queued for Garage Server, the rest are not`() {
        val stampedBefore = long("SELECT updatedAt FROM custom_documents WHERE id = 10")
        val untouchedBefore = long("SELECT updatedAt FROM custom_documents WHERE id = 11")
        MIGRATION_47_48_STATEMENTS.forEach(::exec)
        val queued = db.createStatement().use { s ->
            s.executeQuery("SELECT c.id FROM sync_outbox o JOIN custom_documents c ON c.uuid = o.uuid WHERE o.tbl = 'custom_documents' ORDER BY c.id").use { rs ->
                buildList { while (rs.next()) add(rs.getLong(1)) }
            }
        }
        assertEquals(listOf(10L, 12L), queued)
        assertTrue(long("SELECT updatedAt FROM custom_documents WHERE id = 10") > stampedBefore)
        assertEquals(untouchedBefore, long("SELECT updatedAt FROM custom_documents WHERE id = 11"))
    }

    @Test
    fun `sync triggers work on the rebuilt table`() {
        MIGRATION_47_48_STATEMENTS.forEach(::exec)
        exec("DELETE FROM sync_outbox")
        exec("INSERT INTO custom_documents (vehicleId, title, category) VALUES (1, 'Plates', 'REGISTRATION')")
        assertTrue(string("SELECT uuid FROM custom_documents WHERE title = 'Plates'").isNotEmpty())
        exec("UPDATE custom_documents SET category = 'TAX' WHERE id = 11")
        exec("DELETE FROM custom_documents WHERE id = 12")
        // Insert, update and delete are each queued.
        assertEquals(3L, long("SELECT count(*) FROM sync_outbox WHERE tbl = 'custom_documents'"))
        assertEquals(1L, long("SELECT count(*) FROM sync_tombstones WHERE tbl = 'custom_documents'"))
        // Rows written without the new columns (old backups, older code) get the defaults.
        assertEquals("REGISTRATION|[]|[]", string("SELECT category || '|' || attachments || '|' || lubeLoggerFileLocations FROM custom_documents WHERE title = 'Plates'"))
    }

    @Test
    fun `migration is registered and the database is at least on v48`() {
        assertTrue(GARAGE_DATABASE_VERSION >= 48)
        assertTrue(ALL_MANUAL_MIGRATIONS.any { it === MIGRATION_47_48 })
        assertTrue(MIGRATION_47_48.startVersion == 47 && MIGRATION_47_48.endVersion == 48)
    }

    private fun string(sql: String): String =
        db.createStatement().use { s -> s.executeQuery(sql).use { it.next(); it.getString(1) } }

    private fun exec(sql: String) {
        db.createStatement().use { it.execute(sql) }
    }

    private fun long(sql: String): Long =
        db.createStatement().use { s -> s.executeQuery(sql).use { it.next(); it.getLong(1) } }

    /** name -> (type, notNull, default, pk) of custom_documents. */
    private fun columns(conn: Connection): Map<String, List<Any?>> =
        conn.createStatement().use { s ->
            s.executeQuery("PRAGMA table_info(`custom_documents`)").use { rs ->
                buildMap {
                    while (rs.next()) put(rs.getString("name"), listOf(rs.getString("type"), rs.getInt("notnull"), rs.getString("dflt_value"), rs.getInt("pk")))
                }
            }
        }

    private fun indexes(conn: Connection): Set<String> =
        conn.createStatement().use { s ->
            s.executeQuery("SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'custom_documents' AND sql IS NOT NULL").use { rs ->
                buildSet { while (rs.next()) add(rs.getString(1)) }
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
