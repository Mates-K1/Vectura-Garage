package com.fearmikey.garage.ui.maintenance.export

import com.fearmikey.garage.data.local.entity.RecallState
import com.fearmikey.garage.data.repository.VehicleRecall

/**
 * What the owner has confirmed about one NHTSA campaign. NHTSA lists campaigns by year/make/model,
 * so a campaign without a saved state is only "listed for this model", never "open on this car".
 */
enum class RecallReportStatus {
    /** No saved state: listed for the model/year, not checked against this VIN. */
    UNCHECKED,

    /** Saved as Open on the Recalls screen (or here): confirmed to apply, repair not done. */
    OPEN,

    /** Saved as Serviced: the repair was done. */
    REPAIRED,

    /** Saved as Does not affect: a VIN check or dealer said it doesn't apply. */
    NOT_AFFECTED,
}

data class RecallReportItem(val recall: VehicleRecall, val status: RecallReportStatus)

/** Counts for the report's recall line. */
data class RecallReportSummary(
    val total: Int,
    val unchecked: Int,
    val open: Int,
    val repaired: Int,
    val notAffected: Int,
) {
    /** Nothing was confirmed for this vehicle yet: the report must not read as if any campaign applies. */
    val nothingChecked: Boolean get() = (total > 0) && (unchecked == total)

    /** Campaigns that still need attention (confirmed open or not checked yet). */
    val needsAttention: Int get() = unchecked + open
}

object ServiceHistoryReport {

    /**
     * Maps the saved per-campaign states (Recalls screen and this screen share them) to report
     * statuses. A missing row is UNCHECKED; an explicit OPEN row means the owner confirmed it applies.
     * Open and unchecked campaigns sort first, in NHTSA's order.
     */
    fun recallItems(recalls: List<VehicleRecall>, savedStates: Map<String, RecallState>): List<RecallReportItem> =
        recalls.map { recall ->
            val status = when (savedStates[recall.campaignNumber]) {
                null -> RecallReportStatus.UNCHECKED
                RecallState.OPEN -> RecallReportStatus.OPEN
                RecallState.SERVICED -> RecallReportStatus.REPAIRED
                RecallState.DOES_NOT_AFFECT -> RecallReportStatus.NOT_AFFECTED
            }
            RecallReportItem(recall, status)
        }.sortedBy { item ->
            when (item.status) {
                RecallReportStatus.OPEN -> 0
                RecallReportStatus.UNCHECKED -> 1
                RecallReportStatus.REPAIRED -> 2
                RecallReportStatus.NOT_AFFECTED -> 3
            }
        }

    fun summary(items: List<RecallReportItem>): RecallReportSummary = RecallReportSummary(
        total = items.size,
        unchecked = items.count { it.status == RecallReportStatus.UNCHECKED },
        open = items.count { it.status == RecallReportStatus.OPEN },
        repaired = items.count { it.status == RecallReportStatus.REPAIRED },
        notAffected = items.count { it.status == RecallReportStatus.NOT_AFFECTED },
    )

    /**
     * A distance the report may print. 0 (or less) means "not recorded" (DECISIONS D11: a blank
     * Mileage is stored as 0), so it returns null and the caller prints a dash or "Not recorded".
     */
    fun knownDistance(miles: Double?): Double? = miles?.takeIf { it > 0.0 }

    /** "2006_Subaru_WRX_Service_History.pdf"; characters file systems reject become underscores. */
    fun fileName(year: Int?, make: String, model: String): String {
        val base = listOfNotNull(year?.toString(), make.trim().ifBlank { null }, model.trim().ifBlank { null })
            .joinToString("_")
            .ifBlank { "Vehicle" }
        val safe = base.replace(Regex("""[\\/:*?"<>|\s]+"""), "_").trim('_')
        return "${safe}_Service_History.pdf"
    }
}
