package com.fearmikey.garage.data.remote.lubelogger

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

/**
 * LubeLogger's TaxRecordExportModel (api/vehicle/taxrecords), synced with Garage's custom documents
 * (issue #126). Updates overwrite every field they're sent, so [tags], the user's own [extraFields]
 * and [files] are sent back from the server copy. The export model has no recurring settings: the
 * update endpoint keeps the stored record's IsRecurring/RecurringInterval, so Garage never touches
 * them, and recurrences LubeLogger creates arrive as ordinary records.
 */
data class LubeLoggerTaxRecordDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("vehicleId") val vehicleId: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("notes") val notes: String? = null,
    @SerializedName("cost") val cost: String? = null,
    @SerializedName("tags") val tags: String? = null,
    @SerializedName("extraFields") val extraFields: List<LubeLoggerExtraFieldDto>? = null,
    /** Attachments and links (LubeLogger `UploadedFiles`), round-tripped as-is. */
    @SerializedName("files") val files: List<JsonObject>? = null,
)
