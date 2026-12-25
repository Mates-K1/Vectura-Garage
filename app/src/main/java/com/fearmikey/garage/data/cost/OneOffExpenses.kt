package com.fearmikey.garage.data.cost

import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord

/**
 * What a one-off expense pays for (DECISIONS D14). [taskName] is stored in English in
 * `MaintenanceRecord.taskName`, like "Odometer Check-in" and "Vehicle Inspection", and translated only
 * for display, so phones in different languages, Garage Server and LubeLogger see the same name.
 * Never rename a [taskName]: it is how a stored record is recognized.
 */
enum class ExpenseType(val taskName: String) {
    CAR_WASH("Car Wash"),
    TOLLS("Tolls"),
    PARKING("Parking"),
    EVENT_FEE("Track or Event Fee"),
    FEES("Registration & Fees"),
    OTHER("Other Expense"),
    ;

    companion object {
        fun fromTaskName(name: String?): ExpenseType? =
            name?.trim()?.let { n -> entries.firstOrNull { it.taskName.equals(n, ignoreCase = true) } }
    }
}

/**
 * One-off vehicle costs (car wash, tolls, parking, track/event fees, registration and fees...) kept
 * as maintenance records (DECISIONS D14): category [MaintenanceCategory.OTHER], an [ExpenseType]
 * task name, the amount as `cost`, the note as `notes`, receipts as attachments, and no odometer
 * (`mileage` 0 = unknown, D11). That table already syncs with Garage Server and LubeLogger, is in
 * backups and counts in Expenses, so no schema change is needed. The Expenses tab lists them in their
 * own group; the Timeline and the service book leave them out (they aren't service work).
 */
object OneOffExpenses {

    fun typeOf(record: MaintenanceRecord): ExpenseType? =
        if (record.category == MaintenanceCategory.OTHER) ExpenseType.fromTaskName(record.taskName) else null

    fun isExpense(record: MaintenanceRecord): Boolean = typeOf(record) != null

    /** [records] without one-off expenses (Timeline, service book). */
    fun withoutExpenses(records: List<MaintenanceRecord>): List<MaintenanceRecord> = records.filterNot(::isExpense)

    /**
     * The record to save for an expense. [existing] keeps its id, odometer, sync and LubeLogger fields;
     * a new one gets mileage 0 (unknown).
     */
    fun record(
        vehicleId: Long,
        type: ExpenseType,
        date: Long,
        amount: Double,
        note: String,
        existing: MaintenanceRecord? = null,
        attachments: List<MaintenanceAttachment> = existing?.attachments.orEmpty(),
    ): MaintenanceRecord {
        val base = existing ?: MaintenanceRecord(
            vehicleId = vehicleId,
            date = date,
            mileage = 0.0,
            description = type.taskName,
            cost = amount,
            category = MaintenanceCategory.OTHER,
        )
        // The description follows the type (it's the record's title in LubeLogger and on the server).
        val description = if ((existing == null) || (typeOf(existing) != type)) type.taskName else existing.description
        return base.copy(
            vehicleId = vehicleId,
            date = date,
            description = description,
            cost = amount,
            category = MaintenanceCategory.OTHER,
            taskName = type.taskName,
            notes = note.trim(),
            attachments = attachments,
        )
    }
}
