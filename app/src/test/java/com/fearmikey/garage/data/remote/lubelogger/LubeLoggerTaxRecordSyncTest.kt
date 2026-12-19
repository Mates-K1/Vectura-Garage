package com.fearmikey.garage.data.remote.lubelogger

import com.fearmikey.garage.data.local.entity.CustomDocument
import com.fearmikey.garage.data.local.entity.CustomDocumentCategory
import com.fearmikey.garage.data.local.entity.LubeLoggerPendingDelete
import com.fearmikey.garage.data.local.entity.LubeLoggerRecordType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Runs [syncLubeLoggerRecords] with the real tax record mappers against an in-memory fake of
 * LubeLogger's tax record API, wired the way LubeLoggerSyncWorker.syncTaxRecords wires it.
 */
class LubeLoggerTaxRecordSyncTest {

    private fun day(value: String): Long = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)!!.time

    private class FakeServer(records: List<LubeLoggerTaxRecordDto>) {
        val records = records.toMutableList()
        var nextId = 100

        fun add(dto: LubeLoggerTaxRecordDto): Int = nextId++.also { records += dto.copy(id = it.toString()) }
        fun update(dto: LubeLoggerTaxRecordDto): Boolean {
            val i = records.indexOfFirst { it.id == dto.id }
            if (i < 0) return false
            records[i] = dto
            return true
        }
        fun delete(id: Int): Boolean = records.removeAll { it.id == id.toString() }
    }

    private class Phone(docs: List<CustomDocument>) {
        val docs = docs.toMutableList()
        var nextId = 500L
        val pendingDeletes = mutableListOf<LubeLoggerPendingDelete>()

        fun save(doc: CustomDocument) {
            if (doc.id == 0L) docs += doc.copy(id = nextId++) else docs.replaceAll { if (it.id == doc.id) doc else it }
        }
    }

    private suspend fun sync(phone: Phone, server: FakeServer) = syncLubeLoggerRecords(
        localRecords = phone.docs.filter { it.isPushableToLubeLogger },
        remoteRecords = server.records.toList(),
        pendingDeletes = phone.pendingDeletes.filter { it.type == LubeLoggerRecordType.TAX },
        getLubeLoggerId = { it.lubeLoggerId },
        getRemoteId = { parseLubeLoggerInt(it.id) ?: 0 },
        getStoredHash = { it.lubeLoggerSyncHash },
        getLocalFingerprint = { it.syncFingerprint() },
        getRemoteFingerprint = { it.toCustomDocument(VEHICLE)?.syncFingerprint().orEmpty() },
        toDto = { local, remote -> local.toLubeLoggerTaxDto(LL_VEHICLE, remote) },
        toLocal = { dto, existing -> dto.toCustomDocument(VEHICLE, existing) },
        isSameReadingAs = { local, remote -> local.isSameTaxRecordAs(remote) },
        addLocal = phone::save,
        updateLocal = phone::save,
        deleteLocal = { doc -> phone.docs.removeAll { it.id == doc.id } },
        addRemote = server::add,
        updateRemote = server::update,
        deleteRemote = server::delete,
        onPendingDeleteProcessed = { phone.pendingDeletes.remove(it) },
        withSyncState = { local, remoteId, hash -> local.copy(lubeLoggerId = remoteId, lubeLoggerSyncHash = hash) },
    )

    @Test
    fun `server tax records are pulled with a guessed category and stay put on the next sync`() = runTest {
        val server = FakeServer(listOf(LubeLoggerTaxRecordDto(id = "1", description = "Registration", cost = "85.00", date = "2026-03-01", tags = "dmv")))
        val phone = Phone(emptyList())
        sync(phone, server)
        val doc = phone.docs.single()
        assertEquals(CustomDocumentCategory.REGISTRATION, doc.category)
        assertEquals(1, doc.lubeLoggerId)
        val before = server.records.toList()
        sync(phone, server)
        assertEquals(before, server.records)
        assertEquals(listOf(doc), phone.docs)
    }

    @Test
    fun `new Garage documents are pushed with their Garage fields, and blank titles stay local`() = runTest {
        val server = FakeServer(emptyList())
        val phone = Phone(
            listOf(
                CustomDocument(id = 1, vehicleId = VEHICLE, title = "Speeding ticket", cost = 150.0, date = day("2026-04-02"), category = CustomDocumentCategory.FINE, referenceNumber = "C-77"),
                CustomDocument(id = 2, vehicleId = VEHICLE, title = " ", date = day("2026-04-02")),
            ),
        )
        sync(phone, server)
        val pushed = server.records.single()
        assertEquals("Speeding ticket", pushed.description)
        assertEquals("150.00", pushed.cost)
        assertTrue(pushed.extraFields!!.any { it.name == "Garage Reference" && it.value == "C-77" })
        assertEquals(100, phone.docs.first { it.id == 1L }.lubeLoggerId)
        assertNull(phone.docs.first { it.id == 2L }.lubeLoggerId)
        // Nothing changes on a second pass.
        val before = server.records.toList()
        sync(phone, server)
        assertEquals(before, server.records)
    }

    @Test
    fun `a Garage edit is pushed and keeps the server's tags and files`() = runTest {
        val server = FakeServer(listOf(LubeLoggerTaxRecordDto(id = "1", description = "Auto insurance", cost = "600.00", date = "2026-02-15", tags = "car")))
        val phone = Phone(emptyList())
        sync(phone, server)
        phone.save(phone.docs.single().copy(category = CustomDocumentCategory.OTHER, notes = "switched carrier"))
        sync(phone, server)
        val record = server.records.single()
        assertEquals("switched carrier", record.notes)
        assertEquals("car", record.tags)
        assertTrue(record.extraFields!!.any { it.name == "Garage Category" && it.value == "OTHER" })
        // The user's pick sticks after the round trip.
        sync(phone, server)
        assertEquals(CustomDocumentCategory.OTHER, phone.docs.single().category)
    }

    @Test
    fun `an unlinked document with the same day, description and cost is linked, not duplicated`() = runTest {
        val server = FakeServer(listOf(LubeLoggerTaxRecordDto(id = "9", description = "Road tax", cost = "120.00", date = "2026-05-01")))
        val phone = Phone(listOf(CustomDocument(id = 1, vehicleId = VEHICLE, title = "road tax", cost = 120.0, date = day("2026-05-01"), referenceNumber = "RT")))
        sync(phone, server)
        assertEquals(1, server.records.size)
        assertEquals(1, phone.docs.size)
        assertEquals(9, phone.docs.single().lubeLoggerId)
        assertEquals("RT", phone.docs.single().referenceNumber)
    }

    @Test
    fun `deletes travel both ways`() = runTest {
        val server = FakeServer(
            listOf(
                LubeLoggerTaxRecordDto(id = "1", description = "Tax A", cost = "1", date = "2026-01-01"),
                LubeLoggerTaxRecordDto(id = "2", description = "Tax B", cost = "2", date = "2026-01-02"),
                LubeLoggerTaxRecordDto(id = "3", description = "Tax C", cost = "3", date = "2026-01-03"),
            ),
        )
        val phone = Phone(emptyList())
        sync(phone, server)
        // Deleted in Garage: queued like CustomDocumentRepository.deleteDocument does.
        val deleted = phone.docs.first { it.lubeLoggerId == 1 }
        phone.docs.remove(deleted)
        phone.pendingDeletes += LubeLoggerPendingDelete(id = 1, type = LubeLoggerRecordType.TAX, lubeLoggerId = 1, lubeLoggerVehicleId = VEHICLE)
        // Deleted in LubeLogger.
        server.delete(2)
        sync(phone, server)
        assertEquals(listOf("3"), server.records.map { it.id })
        assertEquals(listOf(3), phone.docs.map { it.lubeLoggerId })
        assertTrue(phone.pendingDeletes.isEmpty())
    }

    private companion object {
        const val VEHICLE = 7L
        const val LL_VEHICLE = 42
    }
}
