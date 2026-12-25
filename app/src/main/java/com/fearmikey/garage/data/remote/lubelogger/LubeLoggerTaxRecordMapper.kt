package com.fearmikey.garage.data.remote.lubelogger

import com.fearmikey.garage.data.documents.DocumentCategoryClassifier
import com.fearmikey.garage.data.local.entity.CustomDocument
import com.fearmikey.garage.data.local.entity.CustomDocumentCategory
import java.util.Locale

// ---------------------------------------------------------------------------------------------
// Tax records (LubeLogger) <-> custom documents (Garage), issue #126
//
// description <-> title, cost <-> cost, date <-> date, notes <-> notes. Garage-only fields travel
// in extra fields: the category always (it also tells a Garage-categorized record from one made in
// LubeLogger, whose category is guessed by DocumentCategoryClassifier), the reference number and
// expiration only when set. Attachments are mirrored separately (LubeLoggerAttachmentSync).
// ---------------------------------------------------------------------------------------------

internal const val TAX_FIELD_CATEGORY = "Garage Category"
internal const val TAX_FIELD_REFERENCE = "Garage Reference"
/** Expiration date as yyyy-MM-dd. */
internal const val TAX_FIELD_EXPIRATION = "Garage Expiration"

private val TAX_FIELDS = listOf(TAX_FIELD_CATEGORY, TAX_FIELD_REFERENCE, TAX_FIELD_EXPIRATION)

/** LubeLogger requires a description, date and cost; documents without a title stay local. */
val CustomDocument.isPushableToLubeLogger: Boolean
    get() = title.isNotBlank()

/**
 * The tax record for this document. [remote] is the current server copy when updating (see
 * [syncLubeLoggerRecords]'s `toDto`): its tags, files and the user's own extra fields are kept.
 * A document without a date goes up with [fallbackDate] (LubeLogger requires one); the worker
 * fills in the date locally before syncing, so this only guards direct calls.
 */
fun CustomDocument.toLubeLoggerTaxDto(
    lubeLoggerVehicleId: Int,
    remote: LubeLoggerTaxRecordDto? = null,
    fallbackDate: Long = System.currentTimeMillis(),
): LubeLoggerTaxRecordDto {
    val garageFields = listOfNotNull(
        LubeLoggerExtraFieldDto(name = TAX_FIELD_CATEGORY, value = category.name),
        referenceNumber?.trim()?.takeIf { it.isNotEmpty() }?.let { LubeLoggerExtraFieldDto(name = TAX_FIELD_REFERENCE, value = it) },
        expiration?.let { LubeLoggerExtraFieldDto(name = TAX_FIELD_EXPIRATION, value = formatDate(it)) },
    )
    return LubeLoggerTaxRecordDto(
        id = lubeLoggerId?.toString(),
        vehicleId = lubeLoggerVehicleId.toString(),
        date = formatDate(date ?: fallbackDate),
        description = title.trim(),
        notes = normalizeNotes(notes).trim(),
        cost = "%.2f".format(Locale.US, cost ?: 0.0),
        tags = remote?.tags,
        extraFields = mergeExtraFields(remote?.extraFields, garageFields, TAX_FIELDS),
        files = remote?.files,
    )
}

/**
 * Converts a tax record into a custom document, or null if it has no usable ID. [existing] is the
 * local document it updates or gets linked to: its id, sync uuid, attachments and file bookkeeping
 * are kept. A never-synced document keeps its own reference number, expiration and category when
 * the server record doesn't carry them; for a linked one the server is right.
 */
fun LubeLoggerTaxRecordDto.toCustomDocument(localVehicleId: Long, existing: CustomDocument? = null): CustomDocument? {
    val recordId = parseLubeLoggerInt(id)?.takeIf { it > 0 } ?: return null
    val title = description?.trim().orEmpty()
    val noteText = normalizeNotes(notes).trim().ifEmpty { null }
    val neverSynced = existing != null && existing.lubeLoggerId == null
    val parsedCost = parseLubeLoggerDouble(cost)
    val categoryField = extraFields.fieldValue(TAX_FIELD_CATEGORY)
    val category = CustomDocumentCategory.entries.firstOrNull { it.name.equals(categoryField, ignoreCase = true) }
        // Without the field (a record made in LubeLogger): keep a category already chosen in Garage,
        // else guess it once from the description.
        ?: existing?.category?.takeIf { !neverSynced || it != CustomDocumentCategory.OTHER }
        ?: DocumentCategoryClassifier.classify(title, noteText)
    val base = existing ?: CustomDocument(vehicleId = localVehicleId, title = title)
    return base.copy(
        vehicleId = localVehicleId,
        title = title,
        // LubeLogger always has a cost; 0 means none unless Garage had an explicit 0.
        cost = parsedCost?.takeIf { it != 0.0 } ?: existing?.cost?.takeIf { parsedCost == 0.0 && it == 0.0 },
        date = parseDateToEpochMillisOrNull(date) ?: existing?.date,
        notes = noteText,
        category = category,
        referenceNumber = extraFields.fieldValue(TAX_FIELD_REFERENCE)
            ?: existing?.referenceNumber?.takeIf { neverSynced },
        expiration = parseDateToEpochMillisOrNull(extraFields.fieldValue(TAX_FIELD_EXPIRATION))
            ?: existing?.expiration?.takeIf { neverSynced },
        lubeLoggerId = recordId,
        lubeLoggerSyncHash = existing?.lubeLoggerSyncHash,
    )
}

/**
 * What the three-way merge compares for a document. The reference number and expiration are
 * appended only when set; attachments are not part of it (they are mirrored separately).
 */
fun CustomDocument.syncFingerprint(): String {
    val base = "${date?.let(::formatDate).orEmpty()}|${title.trim()}|${"%.2f".format(Locale.US, cost ?: 0.0)}|" +
        "${normalizeNotes(notes).trim()}|${category.name}"
    val ref = referenceNumber?.trim().orEmpty()
    val withRef = if (ref.isEmpty()) base else "$base|ref:$ref"
    return expiration?.let { "$withRef|exp:${formatDate(it)}" } ?: withRef
}

/**
 * An unlinked local document and a server record are the same document when they share the day,
 * the description (case-insensitive) and the cost.
 */
fun CustomDocument.isSameTaxRecordAs(remote: LubeLoggerTaxRecordDto): Boolean {
    val localDate = date ?: return false
    val remoteDate = parseDateToEpochMillisOrNull(remote.date) ?: return false
    return title.isNotBlank() &&
        formatDate(localDate) == formatDate(remoteDate) &&
        title.trim().equals(remote.description?.trim(), ignoreCase = true) &&
        "%.2f".format(Locale.US, cost ?: 0.0) == "%.2f".format(Locale.US, parseLubeLoggerDouble(remote.cost) ?: 0.0)
}
