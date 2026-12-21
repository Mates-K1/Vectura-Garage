package com.fearmikey.garage.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * What a [CustomDocument] is (issue #126). Stored by name; unknown names read back as [OTHER].
 * Synced with LubeLogger tax records in the "Garage Category" extra field; records without it are
 * guessed by DocumentCategoryClassifier.
 */
enum class CustomDocumentCategory {
    REGISTRATION,
    INSURANCE,
    TAX,
    FINE,
    ROADSIDE,
    OTHER,
}

/**
 * A free-form vehicle document the user names themselves (extended warranty, roadside
 * assistance, title, loan/lease contract, club membership...), for anything the fixed
 * sections of [VehicleRegistrationInsurance] don't cover.
 *
 * [expiration] participates in document renewal reminders just like the built-in sections.
 *
 * Synced two-way with LubeLogger tax records (issue #126): title <-> description, [cost], [date],
 * [notes]; [category], [referenceNumber] and [expiration] travel in "Garage ..." extra fields, and
 * [attachments] are mirrored with the record's documents like maintenance attachments.
 */
@Entity(
    tableName = "custom_documents",
    foreignKeys = [
        ForeignKey(
            entity = Vehicle::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("uuid"), Index("vehicleId")],
)
data class CustomDocument(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val vehicleId: Long,
    val title: String,
    /** Policy / contract / account / reference number. */
    val referenceNumber: String? = null,
    val expiration: Long? = null,
    val cost: Double? = null,
    val notes: String? = null,
    /** Sync key shared with Garage Server (see SyncSchema); filled in by database triggers. */
    @ColumnInfo(defaultValue = "")
    val uuid: String = "",
    /** Last local change, epoch ms; stamped by database triggers (see SyncSchema). */
    @ColumnInfo(defaultValue = "0")
    val updatedAt: Long = 0,
    @ColumnInfo(defaultValue = "OTHER")
    val category: CustomDocumentCategory = CustomDocumentCategory.OTHER,
    /** When the document was issued or paid (a LubeLogger tax record's date), epoch ms; distinct from [expiration]. */
    val date: Long? = null,
    /**
     * Attached photos and PDFs (DB v48; replaced the single `imageUri`). Files live under
     * ImageStorageManager's images dir, so backups carry them.
     */
    @ColumnInfo(defaultValue = "[]")
    val attachments: List<MaintenanceAttachment> = emptyList(),
    @ColumnInfo(defaultValue = "NULL")
    val lubeLoggerId: Int? = null,
    @ColumnInfo(defaultValue = "NULL")
    val lubeLoggerSyncHash: String? = null,
    /**
     * Every LubeLogger document location this document has mirrored, so a file removed in Garage
     * isn't downloaded again (see LubeLoggerAttachmentSync).
     */
    @ColumnInfo(defaultValue = "[]")
    val lubeLoggerFileLocations: List<String> = emptyList(),
)
