package com.fearmikey.garage.ui.maintenance

import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.remote.lubelogger.isOdometerCheckIn
import com.fearmikey.garage.data.remote.lubelogger.odometerCheckInRecord
import com.fearmikey.garage.data.remote.lubelogger.toLubeLoggerOdometerDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Issue #137: the Timeline speedometer button and the widget/shortcut check-in must save the
 * same kind of record (both go through [odometerCheckInRecord]).
 */
class OdometerCheckInRecordTest {

    private val date = 1_798_000_000_000L

    /** What the widget/shortcut path (MainViewModel.insertOdometerRecord) saved before #137. */
    private val legacyWidgetRecord = MaintenanceRecord(
        vehicleId = 3L,
        date = date,
        mileage = 52_000.0,
        description = "Odometer check-in",
        cost = 0.0,
        category = MaintenanceCategory.INSPECTION,
        taskName = "Odometer Check-in",
    )

    @Test
    fun `widget path with blank notes keeps the existing check-in record`() {
        val widget = odometerCheckInRecord(vehicleId = 3L, date = date, mileage = 52_000.0, notes = "  ")
        assertEquals(legacyWidgetRecord, widget)
    }

    @Test
    fun `timeline path saves the same record as the widget path`() {
        // AddOdometerUpdateDialog builds it with vehicleId 0; MaintenanceTimelineViewModel.saveRecord sets the vehicle.
        val timeline = odometerCheckInRecord(vehicleId = 0L, date = date, mileage = 52_000.0).copy(vehicleId = 3L)
        val widget = odometerCheckInRecord(vehicleId = 3L, date = date, mileage = 52_000.0, notes = "")

        assertEquals(widget, timeline)
        assertEquals(MaintenanceCategory.INSPECTION, timeline.category)
        assertEquals("Odometer Check-in", timeline.taskName)
        assertEquals("Odometer check-in", timeline.description)
        assertEquals(0.0, timeline.cost, 0.0)
    }

    @Test
    fun `timeline check-in syncs to LubeLogger as an odometer record`() {
        val timeline = odometerCheckInRecord(vehicleId = 3L, date = date, mileage = 52_000.0)

        assertTrue(timeline.isOdometerCheckIn)
        assertTrue(timeline.isOdometerOnlyEntry)
        assertTrue(timeline.isAutoEntry)
        assertEquals("", timeline.toLubeLoggerOdometerDto(1).notes)
    }

    @Test
    fun `widget notes become the description`() {
        val widget = odometerCheckInRecord(vehicleId = 3L, date = date, mileage = 52_000.0, notes = "Road trip")
        assertEquals("Road trip", widget.description)
        assertTrue(widget.isOdometerCheckIn)
    }
}
