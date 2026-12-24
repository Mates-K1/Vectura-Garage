package com.fearmikey.garage.data.inspection

import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/*
 * Inspection certificates, "Inspection done" and inspection history (Vectura Garage Server
 * docs/INSPECTION-DESIGN.md, option C, Garage Server issue #53). Every inspection is a timeline record
 * (category INSPECTION, the fixed English task name [InspectionRecords.TASK_NAME], translated only for
 * display) that carries the certificate as its attachments. The registration record's inspection
 * fields stay the current state and the one renewal reminder. No schema change: the server and older
 * app versions sync, show and keep these records already. Kept in step with the server's Inspections.kt.
 */

/** Recognizes inspection records and picks the current one. */
object InspectionRecords {
    /** Stored in English, never translated in storage (like "Odometer Check-in" and "OBD2 Scan"). */
    const val TASK_NAME = "Vehicle Inspection"

    fun isInspection(record: MaintenanceRecord): Boolean = isTask(record.taskName)

    fun isTask(taskName: String?): Boolean = taskName?.trim()?.equals(TASK_NAME, ignoreCase = true) == true

    /** The vehicle's inspection records, newest first. */
    fun of(records: List<MaintenanceRecord>): List<MaintenanceRecord> =
        records.filter(::isInspection).sortedWith(compareByDescending<MaintenanceRecord> { it.date }.thenByDescending { it.id })

    /**
     * The current inspection's record: the one dated on the registration's last inspection day, or the
     * newest when no last inspection date is saved. Null when none matches (the card then offers to attach
     * a certificate for the saved date).
     */
    fun current(inspections: List<MaintenanceRecord>, lastInspection: Long?, zone: ZoneId = ZoneId.systemDefault()): MaintenanceRecord? =
        if (lastInspection == null) {
            inspections.firstOrNull()
        } else {
            val day = localDay(lastInspection, zone)
            inspections.firstOrNull { localDay(it.date, zone) == day }
        }

    fun localDay(ms: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    /** Local midnight of [day], as the app's date pickers store dates. */
    fun startOfDay(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()
}

/** The interval rule (design section 6). Pure; the server's InspectionInterval has the same cases. */
object InspectionInterval {
    const val DEFAULT_YEARS = 2

    /** The interval chips. */
    val CHOICES = listOf(1, 2, 3, 4)
    private val ACCEPTED = 1..10

    enum class Source { RECORDS, SECTION, DEFAULT }

    data class Guess(val years: Int, val source: Source)

    /**
     * Years between inspections: the gap between the two newest inspection records (rounded to whole
     * years, 1..10); else expiration year minus last inspection year (1..10); else 2. Only records up to
     * the last inspection date count: a later one is a failed inspection that didn't move the dates. A
     * re-test a few weeks after a failed inspection rounds to 0 years and is skipped, so the gap is taken
     * to the next older record instead.
     */
    fun infer(recordDates: List<LocalDate>, lastInspection: LocalDate?, expiration: LocalDate?): Guess {
        val sorted = recordDates.distinct().filter { lastInspection == null || !it.isAfter(lastInspection) }.sortedDescending()
        if (sorted.size >= 2) {
            val newest = sorted.first()
            for (older in sorted.drop(1)) {
                val years = (ChronoUnit.DAYS.between(older, newest) / 365.25).roundToInt()
                if (years == 0) continue
                if (years in ACCEPTED) return Guess(years, Source.RECORDS)
                break
            }
        }
        if (lastInspection != null && expiration != null) {
            val years = expiration.year - lastInspection.year
            if (years in ACCEPTED) return Guess(years, Source.SECTION)
        }
        return Guess(DEFAULT_YEARS, Source.DEFAULT)
    }

    /**
     * The next expiration: [inspected] plus [years]. When the old expiration was the last day of a month
     * (Italy and Germany count to the end of the month) the new one is too; otherwise the same day and
     * month (Feb 29 becomes Feb 28).
     */
    fun next(inspected: LocalDate, years: Int, oldExpiration: LocalDate?): LocalDate {
        val base = inspected.plusYears(years.toLong())
        return if (oldExpiration != null && isMonthEnd(oldExpiration)) base.withDayOfMonth(base.lengthOfMonth()) else base
    }

    fun isMonthEnd(day: LocalDate): Boolean = day.dayOfMonth == day.lengthOfMonth()
}

/** What "Inspection done" saves, as the sheet confirmed it. */
data class InspectionDraft(
    val date: Long,
    val mileage: Double,
    val cost: Double,
    val result: String,
    val notes: String,
    val passed: Boolean,
    /** The new expiration; used only for a passed inspection. */
    val expiration: Long?,
)

/** Builds the rows "Inspection done" writes (InspectionRepository runs them in one transaction). */
object InspectionDone {
    /** The inspection's timeline record; the repository appends the picked certificate files. */
    fun record(vehicleId: Long, draft: InspectionDraft): MaintenanceRecord = MaintenanceRecord(
        vehicleId = vehicleId,
        date = draft.date,
        mileage = draft.mileage,
        description = draft.result.trim(),
        cost = draft.cost,
        category = MaintenanceCategory.INSPECTION,
        taskName = InspectionRecords.TASK_NAME,
        notes = draft.notes.trim(),
    )

    /**
     * The registration row after a passed inspection: only the last inspection date, the expiration and
     * the result change; every other field is kept. Null for a failed inspection: the registration keeps
     * describing the inspection that is still valid, and the due date doesn't move.
     */
    fun updatedRegistration(existing: VehicleRegistrationInsurance?, vehicleId: Long, draft: InspectionDraft): VehicleRegistrationInsurance? {
        if (!draft.passed || draft.expiration == null) return null
        return (existing ?: VehicleRegistrationInsurance(vehicleId = vehicleId)).copy(
            inspectionDate = draft.date,
            inspectionExpiration = draft.expiration,
            inspectionResult = draft.result.trim(),
        )
    }
}
