package com.fearmikey.garage.data.remote.lubelogger

import com.fearmikey.garage.data.local.entity.CustomDocument
import com.fearmikey.garage.data.local.entity.CustomDocumentCategory
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/** Custom documents <-> LubeLogger tax records (issue #126). */
class LubeLoggerTaxRecordMapperTest {

    private fun day(value: String): Long = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)!!.time

    private fun field(name: String, value: String) = LubeLoggerExtraFieldDto(name = name, value = value)

    private val link = JsonObject().apply { addProperty("name", "Portal"); addProperty("location", "https://dmv.example") }

    @Test
    fun `push maps title cost date notes and Garage fields`() {
        val doc = CustomDocument(
            vehicleId = 1, title = " Registration ", cost = 85.5, date = day("2026-03-01"), notes = "Renewed online\r\nPaid",
            category = CustomDocumentCategory.REGISTRATION, referenceNumber = "ABC-123", expiration = day("2027-03-01"), lubeLoggerId = 7,
        )
        val dto = doc.toLubeLoggerTaxDto(42)
        assertEquals("7", dto.id)
        assertEquals("42", dto.vehicleId)
        assertEquals("2026-03-01", dto.date)
        assertEquals("Registration", dto.description)
        assertEquals("85.50", dto.cost)
        assertEquals("Renewed online\nPaid", dto.notes)
        assertEquals(
            listOf("Garage Category" to "REGISTRATION", "Garage Reference" to "ABC-123", "Garage Expiration" to "2027-03-01"),
            dto.extraFields!!.map { it.name to it.value },
        )
    }

    @Test
    fun `reference and expiration are sent only when set, category always`() {
        val dto = CustomDocument(vehicleId = 1, title = "Fee", date = day("2026-01-01")).toLubeLoggerTaxDto(1)
        assertEquals(listOf("Garage Category" to "OTHER"), dto.extraFields!!.map { it.name to it.value })
        // LubeLogger requires a cost.
        assertEquals("0.00", dto.cost)
    }

    @Test
    fun `update keeps tags, files and the user's own extra fields from the server copy`() {
        val remote = LubeLoggerTaxRecordDto(
            id = "7", description = "Old", cost = "1", date = "2026-01-01", tags = "car dmv",
            extraFields = listOf(field("Garage Reference", "OLD"), field("Clerk", "Ann")),
            files = listOf(link),
        )
        val dto = CustomDocument(vehicleId = 1, title = "New", date = day("2026-01-01"), lubeLoggerId = 7).toLubeLoggerTaxDto(1, remote)
        assertEquals("car dmv", dto.tags)
        assertEquals(listOf(link), dto.files)
        // The cleared reference is removed; the user's field stays.
        assertEquals(listOf("Clerk" to "Ann", "Garage Category" to "OTHER"), dto.extraFields!!.map { it.name to it.value })
    }

    @Test
    fun `pull of a LubeLogger-made record guesses the category`() {
        val doc = LubeLoggerTaxRecordDto(id = "3", description = "Auto insurance", cost = "600.00", date = "2026-02-15", notes = "6 months")
            .toCustomDocument(9)!!
        assertEquals(CustomDocumentCategory.INSURANCE, doc.category)
        assertEquals("Auto insurance", doc.title)
        assertEquals(600.0, doc.cost!!, 0.0)
        assertEquals(day("2026-02-15"), doc.date)
        assertEquals("6 months", doc.notes)
        assertEquals(3, doc.lubeLoggerId)
        assertEquals(9L, doc.vehicleId)
        assertNull(doc.referenceNumber)
        assertNull(doc.expiration)
    }

    @Test
    fun `pull reads Garage fields and an en-US date`() {
        val doc = LubeLoggerTaxRecordDto(
            id = "3", description = "Something", cost = "0", date = "02/15/2026",
            extraFields = listOf(field("Garage Category", "FINE"), field("Garage Reference", "T-9"), field("Garage Expiration", "2026-04-01")),
        ).toCustomDocument(1)!!
        assertEquals(CustomDocumentCategory.FINE, doc.category)
        assertEquals("T-9", doc.referenceNumber)
        assertEquals(day("2026-04-01"), doc.expiration)
        assertEquals(day("2026-02-15"), doc.date)
        // Zero cost reads as no cost.
        assertNull(doc.cost)
    }

    @Test
    fun `a category picked in Garage is never re-guessed`() {
        val existing = CustomDocument(id = 5, vehicleId = 1, title = "Auto insurance", category = CustomDocumentCategory.OTHER, lubeLoggerId = 3)
        val doc = LubeLoggerTaxRecordDto(id = "3", description = "Auto insurance renewal", cost = "1", date = "2026-01-01").toCustomDocument(1, existing)!!
        assertEquals(CustomDocumentCategory.OTHER, doc.category)
    }

    @Test
    fun `pull keeps local id, uuid, attachments and file bookkeeping`() {
        val attachment = MaintenanceAttachment("a.pdf", "a.pdf", "/documents/a.pdf")
        val existing = CustomDocument(
            id = 5, vehicleId = 1, title = "Tax", uuid = "u-1", updatedAt = 99, attachments = listOf(attachment),
            lubeLoggerId = 3, lubeLoggerSyncHash = "h", lubeLoggerFileLocations = listOf("/documents/a.pdf"),
        )
        val doc = LubeLoggerTaxRecordDto(id = "3", description = "Tax 2026", cost = "10", date = "2026-01-01").toCustomDocument(1, existing)!!
        assertEquals(5L, doc.id)
        assertEquals("u-1", doc.uuid)
        assertEquals(listOf(attachment), doc.attachments)
        assertEquals(listOf("/documents/a.pdf"), doc.lubeLoggerFileLocations)
        assertEquals("h", doc.lubeLoggerSyncHash)
        assertEquals("Tax 2026", doc.title)
    }

    @Test
    fun `a never-synced document keeps its own fields when linked to a record without them`() {
        val existing = CustomDocument(
            id = 5, vehicleId = 1, title = "Plates", referenceNumber = "P-1", expiration = day("2027-01-01"),
            category = CustomDocumentCategory.REGISTRATION, date = day("2026-01-01"), cost = 50.0,
        )
        val doc = LubeLoggerTaxRecordDto(id = "8", description = "Plates", cost = "50.00", date = "2026-01-01").toCustomDocument(1, existing)!!
        assertEquals("P-1", doc.referenceNumber)
        assertEquals(day("2027-01-01"), doc.expiration)
        assertEquals(CustomDocumentCategory.REGISTRATION, doc.category)
        // A linked one follows the server, which cleared them.
        val linked = existing.copy(lubeLoggerId = 8)
        val pulled = LubeLoggerTaxRecordDto(id = "8", description = "Plates", cost = "50.00", date = "2026-01-01").toCustomDocument(1, linked)!!
        assertNull(pulled.referenceNumber)
        assertNull(pulled.expiration)
    }

    @Test
    fun `records without a usable id are skipped`() {
        assertNull(LubeLoggerTaxRecordDto(id = null, description = "x").toCustomDocument(1))
        assertNull(LubeLoggerTaxRecordDto(id = "0", description = "x").toCustomDocument(1))
    }

    @Test
    fun `fingerprint of a pushed document equals the fingerprint of its pulled copy`() {
        val doc = CustomDocument(
            vehicleId = 1, title = "Registration", cost = 85.5, date = day("2026-03-01"), notes = "n",
            category = CustomDocumentCategory.REGISTRATION, referenceNumber = "R", expiration = day("2027-03-01"),
        )
        val dto = doc.toLubeLoggerTaxDto(1).copy(id = "4")
        assertEquals(doc.syncFingerprint(), dto.toCustomDocument(1)!!.syncFingerprint())
        val plain = CustomDocument(vehicleId = 1, title = "Fee", date = day("2026-03-01"))
        assertEquals(plain.syncFingerprint(), plain.toLubeLoggerTaxDto(1).copy(id = "4").toCustomDocument(1)!!.syncFingerprint())
    }

    @Test
    fun `fingerprint ignores attachments but sees category and field changes`() {
        val doc = CustomDocument(vehicleId = 1, title = "Fee", date = day("2026-03-01"))
        assertEquals(doc.syncFingerprint(), doc.copy(attachments = listOf(MaintenanceAttachment("x.jpg"))).syncFingerprint())
        assertNotEquals(doc.syncFingerprint(), doc.copy(category = CustomDocumentCategory.TAX).syncFingerprint())
        assertNotEquals(doc.syncFingerprint(), doc.copy(referenceNumber = "1").syncFingerprint())
        assertNotEquals(doc.syncFingerprint(), doc.copy(expiration = day("2027-01-01")).syncFingerprint())
        assertEquals(doc.syncFingerprint(), doc.copy(cost = 0.0).syncFingerprint())
    }

    @Test
    fun `unlinked documents link only on same day, description and cost`() {
        val doc = CustomDocument(vehicleId = 1, title = "Road Tax", cost = 120.0, date = day("2026-05-01"))
        val remote = LubeLoggerTaxRecordDto(id = "1", description = "road tax", cost = "120.00", date = "2026-05-01")
        assertTrue(doc.isSameTaxRecordAs(remote))
        assertFalse(doc.isSameTaxRecordAs(remote.copy(cost = "121")))
        assertFalse(doc.isSameTaxRecordAs(remote.copy(date = "2026-05-02")))
        assertFalse(doc.isSameTaxRecordAs(remote.copy(description = "Registration")))
        assertFalse(doc.copy(date = null).isSameTaxRecordAs(remote))
    }

    @Test
    fun `documents without a title are not pushed`() {
        assertFalse(CustomDocument(vehicleId = 1, title = "  ").isPushableToLubeLogger)
        assertTrue(CustomDocument(vehicleId = 1, title = "x").isPushableToLubeLogger)
    }

    @Test
    fun `attachment plan for documents downloads unknown server files and uploads local ones`() {
        val doc = CustomDocument(
            vehicleId = 1, title = "Tax",
            attachments = listOf(MaintenanceAttachment("local.jpg"), MaintenanceAttachment("synced.pdf", lubeLoggerLocation = "/documents/s.pdf")),
            lubeLoggerFileLocations = listOf("/documents/s.pdf", "/documents/removed.pdf"),
        )
        val files = listOf("/documents/s.pdf", "/documents/removed.pdf", "/documents/new.pdf").map { loc ->
            JsonObject().apply { addProperty("name", loc.substringAfterLast('/')); addProperty("location", loc) }
        } + link
        val plan = planAttachmentSync(doc, files)
        assertEquals(listOf("/documents/new.pdf"), plan.toDownload.map { it.location })
        assertEquals(listOf("local.jpg"), plan.toUpload.map { it.filename })

        val after = doc.withDownloadedAttachment(plan.toDownload.single(), "stored.pdf")
            .withUploadedAttachments(mapOf("local.jpg" to LubeLoggerServerFile("local.jpg", "/documents/up.jpg")))
        assertEquals("/documents/up.jpg", after.attachments.first().lubeLoggerLocation)
        assertTrue("/documents/new.pdf" in after.lubeLoggerFileLocations)
        assertTrue(planAttachmentSync(after, files + filesWithUploads(null, listOf(LubeLoggerServerFile("local.jpg", "/documents/up.jpg")))).isEmpty)
    }
}
