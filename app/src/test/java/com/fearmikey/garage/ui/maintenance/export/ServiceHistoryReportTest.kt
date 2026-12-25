package com.fearmikey.garage.ui.maintenance.export

import com.fearmikey.garage.data.local.entity.RecallState
import com.fearmikey.garage.data.repository.VehicleRecall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceHistoryReportTest {

    private fun recall(n: String) = VehicleRecall(n, "AIR BAGS", "summary", "", "", null, parkIt = false, parkOutside = false)

    private val recalls = listOf(recall("A"), recall("B"), recall("C"), recall("D"))

    @Test
    fun `campaigns without a saved state are unchecked, never open`() {
        val items = ServiceHistoryReport.recallItems(recalls, emptyMap())
        assertTrue(items.all { it.status == RecallReportStatus.UNCHECKED })
        val summary = ServiceHistoryReport.summary(items)
        assertTrue(summary.nothingChecked)
        assertEquals(0, summary.open)
        assertEquals(4, summary.needsAttention)
    }

    @Test
    fun `saved states map to report statuses and open campaigns sort first`() {
        val items = ServiceHistoryReport.recallItems(
            recalls,
            mapOf("A" to RecallState.SERVICED, "B" to RecallState.DOES_NOT_AFFECT, "D" to RecallState.OPEN),
        )
        assertEquals(listOf("D", "C", "A", "B"), items.map { it.recall.campaignNumber })
        assertEquals(
            listOf(RecallReportStatus.OPEN, RecallReportStatus.UNCHECKED, RecallReportStatus.REPAIRED, RecallReportStatus.NOT_AFFECTED),
            items.map { it.status },
        )
        val summary = ServiceHistoryReport.summary(items)
        assertFalse(summary.nothingChecked)
        assertEquals(1, summary.open)
        assertEquals(1, summary.unchecked)
        assertEquals(1, summary.repaired)
        assertEquals(1, summary.notAffected)
    }

    @Test
    fun `no campaigns is not the same as nothing checked`() {
        val summary = ServiceHistoryReport.summary(emptyList())
        assertFalse(summary.nothingChecked)
        assertEquals(0, summary.total)
    }

    @Test
    fun `zero mileage is not recorded`() {
        assertNull(ServiceHistoryReport.knownDistance(0.0))
        assertNull(ServiceHistoryReport.knownDistance(null))
        assertNull(ServiceHistoryReport.knownDistance(-5.0))
        assertEquals(12.5, ServiceHistoryReport.knownDistance(12.5)!!, 0.0)
    }

    @Test
    fun `file name is safe and readable`() {
        assertEquals("2006_Subaru_WRX_Service_History.pdf", ServiceHistoryReport.fileName(2006, "Subaru", "WRX"))
        assertEquals("Land_Rover_Range_Rover_Sport_Service_History.pdf", ServiceHistoryReport.fileName(null, "Land Rover", "Range Rover/Sport"))
        assertEquals("Vehicle_Service_History.pdf", ServiceHistoryReport.fileName(null, " ", ""))
    }
}
