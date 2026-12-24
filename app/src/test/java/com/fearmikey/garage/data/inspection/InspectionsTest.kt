package com.fearmikey.garage.data.inspection

import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import com.fearmikey.garage.data.remote.lubelogger.isOdometerCheckIn
import com.fearmikey.garage.data.remote.lubelogger.toLubeLoggerDto
import com.fearmikey.garage.data.remote.lubelogger.toMaintenanceRecord
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.schedule.DocumentExpirationEngine
import com.fearmikey.garage.data.schedule.MaintenanceScheduleEngine
import com.fearmikey.garage.data.schedule.MaintenanceScheduleRules
import com.fearmikey.garage.data.schedule.MaintenanceScheduleTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Inspection records, "Inspection done" and the history (Garage Server #53, docs/INSPECTION-DESIGN.md):
 * the interval rule (same cases as the server's InspectionsTest), the rows a save writes, the current
 * record, reminders, the schedule and LubeLogger.
 */
class InspectionsTest {
    private val zone: ZoneId = ZoneId.of("Europe/Rome")
    private fun d(s: String) = LocalDate.parse(s)
    private fun ms(s: String) = InspectionRecords.startOfDay(d(s), zone)

    // ---------------------------------------------------------------- interval rule (design section 6)

    @Test
    fun `interval comes from the two newest records, then the saved dates, then two years`() {
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.RECORDS), InspectionInterval.infer(listOf(d("2022-05-10"), d("2020-05-12")), d("2022-05-10"), d("2026-05-31")))
        assertEquals(1, InspectionInterval.infer(listOf(d("2025-03-01"), d("2024-02-20"), d("2020-01-01")), null, null).years)
        // A re-test weeks after a failed inspection: the gap goes to the next older record.
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.RECORDS), InspectionInterval.infer(listOf(d("2024-05-28"), d("2024-05-02"), d("2022-05-10")), null, null))
        // A failed inspection after the last (passed) one didn't move the dates: it doesn't count.
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.RECORDS), InspectionInterval.infer(listOf(d("2026-12-23"), d("2026-05-10"), d("2024-05-10")), d("2026-05-10"), d("2028-05-31")))
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.SECTION), InspectionInterval.infer(listOf(d("2024-05-10"), d("2010-05-10")), d("2024-05-10"), d("2026-05-31")))
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.SECTION), InspectionInterval.infer(emptyList(), d("2024-05-10"), d("2026-05-31")))
        assertEquals(4, InspectionInterval.infer(listOf(d("2022-05-10")), d("2022-05-10"), d("2026-05-31")).years)
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.DEFAULT), InspectionInterval.infer(emptyList(), null, d("2026-05-31")))
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.DEFAULT), InspectionInterval.infer(emptyList(), d("2026-05-10"), d("2026-05-31")))
        assertEquals(InspectionInterval.Guess(2, InspectionInterval.Source.DEFAULT), InspectionInterval.infer(emptyList(), d("2026-05-10"), d("2040-05-31")))
    }

    @Test
    fun `next expiration rolls from the inspection date and keeps a month end`() {
        // Italy: inspected 2022-05, due 2026-05-31; done 2026-05-10 with the recorded 2-year gap -> 2028-05-31.
        val guess = InspectionInterval.infer(listOf(d("2022-05-10"), d("2020-05-12")), d("2022-05-10"), d("2026-05-31"))
        assertEquals(d("2028-05-31"), InspectionInterval.next(d("2026-05-10"), guess.years, d("2026-05-31")))
        assertEquals(d("2027-03-15"), InspectionInterval.next(d("2025-03-15"), 2, d("2025-04-20")))
        assertEquals(d("2027-03-15"), InspectionInterval.next(d("2025-03-15"), 2, null))
        assertEquals(d("2028-02-29"), InspectionInterval.next(d("2026-02-03"), 2, d("2026-05-31")))
        assertEquals(d("2025-02-28"), InspectionInterval.next(d("2024-02-29"), 1, d("2024-03-15")))
        assertEquals(d("2026-02-28"), InspectionInterval.next(d("2024-02-29"), 2, d("2024-02-29")))
        assertTrue(InspectionInterval.isMonthEnd(d("2026-02-28")))
        assertFalse(InspectionInterval.isMonthEnd(d("2024-02-28")))
    }

    // ---------------------------------------------------------------- records

    private fun inspection(id: Long, date: String, result: String = "Regolare") = MaintenanceRecord(
        id = id, vehicleId = 1L, date = ms(date), mileage = 30_000.0 + id, description = result, cost = 79.02,
        category = MaintenanceCategory.INSPECTION, taskName = InspectionRecords.TASK_NAME,
    )

    @Test
    fun `history keeps only inspection records, newest first, and finds the current one`() {
        val obd = MaintenanceRecord(id = 9, vehicleId = 1L, date = ms("2026-01-01"), mileage = 1.0, description = "Scan", cost = 0.0, category = MaintenanceCategory.INSPECTION, taskName = "OBD2 Scan")
        val checkIn = MaintenanceRecord(id = 8, vehicleId = 1L, date = ms("2026-01-02"), mileage = 1.0, description = "Odometer check-in", cost = 0.0, category = MaintenanceCategory.INSPECTION, taskName = "Odometer Check-in")
        val i2020 = inspection(1, "2020-05-12")
        val i2022 = inspection(2, "2022-05-10")
        val failed = inspection(3, "2024-05-02", "Failed")
        val list = InspectionRecords.of(listOf(i2020, obd, failed, checkIn, i2022))
        assertEquals(listOf(3L, 2L, 1L), list.map { it.id })
        // The record on the registration's last inspection day is current, not the newer failed one.
        assertSame(i2022, InspectionRecords.current(list, ms("2022-05-10") + 3_600_000, zone))
        assertSame(failed, InspectionRecords.current(list, null, zone))
        assertNull(InspectionRecords.current(list, ms("2018-05-10"), zone))
        assertTrue(InspectionRecords.isTask(" vehicle inspection "))
    }

    @Test
    fun `a passed inspection writes the record and only the registration's three inspection fields`() {
        val existing = VehicleRegistrationInsurance(
            vehicleId = 1L, licensePlate = "FP123XY", inspectionDate = ms("2022-05-10"), inspectionExpiration = ms("2026-05-31"),
            inspectionResult = "Regolare", inspectionNotes = "Centro revisioni", inspectionStickerNumber = "S-1", insuranceProvider = "Assicura",
        )
        val draft = InspectionDraft(date = ms("2026-05-10"), mileage = 41_260.0, cost = 79.02, result = " Regolare ", notes = " Station 42 ", passed = true, expiration = ms("2028-05-31"))
        val record = InspectionDone.record(1L, draft)
        assertEquals(MaintenanceCategory.INSPECTION, record.category)
        assertEquals(InspectionRecords.TASK_NAME, record.taskName)
        assertEquals("Regolare", record.description)
        assertEquals("Station 42", record.notes)
        assertEquals(41_260.0, record.mileage, 0.0)
        assertEquals(ms("2026-05-10"), record.date)
        val updated = InspectionDone.updatedRegistration(existing, 1L, draft)!!
        assertEquals(existing.copy(inspectionDate = ms("2026-05-10"), inspectionExpiration = ms("2028-05-31"), inspectionResult = "Regolare"), updated)
        // No registration row yet: one is created with just the inspection fields.
        assertEquals(VehicleRegistrationInsurance(vehicleId = 2L, inspectionDate = ms("2026-05-10"), inspectionExpiration = ms("2028-05-31"), inspectionResult = "Regolare"), InspectionDone.updatedRegistration(null, 2L, draft))
    }

    @Test
    fun `a failed inspection or a past one leaves the registration alone`() {
        val existing = VehicleRegistrationInsurance(vehicleId = 1L, inspectionExpiration = ms("2026-05-31"))
        assertNull(InspectionDone.updatedRegistration(existing, 1L, InspectionDraft(ms("2026-05-10"), 41_000.0, 0.0, "Failed", "", passed = false, expiration = ms("2028-05-31"))))
        assertNull(InspectionDone.updatedRegistration(existing, 1L, InspectionDraft(ms("2018-05-10"), 9_000.0, 0.0, "Passed", "", passed = true, expiration = null)))
    }

    @Test
    fun `reminders stay one inspection renewal from the registration`() {
        val now = ms("2027-12-01")
        val updated = InspectionDone.updatedRegistration(VehicleRegistrationInsurance(vehicleId = 1L, inspectionExpiration = ms("2026-05-31")), 1L,
            InspectionDraft(ms("2026-05-10"), 41_000.0, 0.0, "Passed", "", passed = true, expiration = ms("2028-05-31")))!!
        val reminders = DocumentExpirationEngine.checkExpirations(record = updated, upcomingWindowDays = 30, now = now).filter { it.idKey == "inspection" }
        assertEquals(1, reminders.size)
        assertEquals(ms("2028-05-31"), reminders.single().expirationDate)
    }

    @Test
    fun `the inspection task matches no schedule rule or template and fulfils nothing`() {
        assertTrue(MaintenanceScheduleRules.rules.none { InspectionRecords.isTask(it.taskName) })
        assertTrue(MaintenanceScheduleTemplates.templates.flatMap { it.rules }.none { InspectionRecords.isTask(it.taskName) })
        assertNull(MaintenanceScheduleRules.categoryForTask(InspectionRecords.TASK_NAME))
        val vehicle = Vehicle(id = 1L, make = "Fiat", model = "Panda", year = 2016, vin = "")
        val before = MaintenanceScheduleEngine.suggestionsFor(vehicle = vehicle, latestMileage = 41_000.0, records = emptyList(), now = ms("2026-06-01"))
        val after = MaintenanceScheduleEngine.suggestionsFor(vehicle = vehicle, latestMileage = 41_000.0, records = listOf(inspection(1, "2026-05-10")), now = ms("2026-06-01"))
        assertEquals(before.map { it.rule.taskName to it.status }, after.map { it.rule.taskName to it.status })
    }

    @Test
    fun `an inspection record goes to LubeLogger as a service record and comes back the same`() {
        val record = inspection(4, "2026-05-10").copy(
            notes = "Centro revisioni", lubeLoggerId = 12,
            attachments = listOf(MaintenanceAttachment(filename = "cert.pdf", name = "revisione-2026.pdf")),
        )
        assertFalse(record.isOdometerCheckIn)
        val dto = record.toLubeLoggerDto(42)
        assertEquals("Regolare", dto.description)
        assertEquals("INSPECTION", dto.extraFields?.first { it.name == "Garage Category" }?.value)
        assertEquals(InspectionRecords.TASK_NAME, dto.extraFields?.first { it.name == "Garage Task" }?.value)
        assertEquals("79.02", dto.cost)
        val back = dto.copy(id = 12).toMaintenanceRecord(1L)!!
        assertEquals(MaintenanceCategory.INSPECTION, back.category)
        assertEquals(InspectionRecords.TASK_NAME, back.taskName)
        assertEquals("Regolare", back.description)
        assertEquals("Centro revisioni", back.notes)
        assertTrue(InspectionRecords.isInspection(back))
    }
}
