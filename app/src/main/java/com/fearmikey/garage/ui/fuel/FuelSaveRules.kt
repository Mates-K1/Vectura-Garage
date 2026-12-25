package com.fearmikey.garage.ui.fuel

import androidx.annotation.StringRes
import com.fearmikey.garage.R
import com.fearmikey.garage.data.fuel.GpsOdometerEstimate
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import com.fearmikey.garage.ui.util.parseToIntOrNull

/**
 * Why the fill-up sheet's Save button is disabled (issue #113 phase 2: persona testing found Save
 * silently greyed out with an empty odometer). Checked in form order, so the first problem shown
 * is the first field to fix.
 */
enum class FuelSaveBlock(@StringRes val messageRes: Int) {
    VOLUME_MISSING(R.string.fuel_save_needs_volume),
    COST_INVALID(R.string.fuel_save_needs_cost),
    ODOMETER_MISSING(R.string.fuel_save_needs_odometer),
    /** GPS distance is on, but a trip of this vehicle is still recording, so its distance isn't saved yet. */
    ODOMETER_TRIP_RECORDING(R.string.fuel_save_needs_odometer_trip_running),
    /** GPS distance is on, but there is no earlier odometer reading of any kind to add trip distance to. */
    ODOMETER_NO_EARLIER_READING(R.string.fuel_save_needs_odometer_no_reading),
    /** GPS distance is on, but no trip was recorded since the latest earlier odometer reading. */
    ODOMETER_NO_TRIPS(R.string.fuel_save_needs_odometer_no_trips_since_reading),
}

/** What the sheet knows about estimating a missing odometer from trips. */
data class GpsOdometerState(
    /** The "GPS distance on fill-ups" setting is on. */
    val enabled: Boolean = false,
    /** Latest earlier reading (of any kind) + trip distance since, or null when trips don't cover the interval. */
    val estimate: GpsOdometerEstimate? = null,
    /** An earlier odometer reading exists (to tell "no reading" from "no trips"). */
    val hasEarlierReading: Boolean = false,
    /** A GPS trip for this vehicle is running right now. */
    val tripRecording: Boolean = false,
) {
    /** A blank odometer may be filled in from trips. */
    val canEstimate: Boolean get() = enabled && !tripRecording && (estimate != null)
}

/**
 * The reason the sheet can't be saved, or null when it can. A blank odometer is fine when
 * [gps] can estimate it; otherwise the reason says what's missing.
 */
fun fuelSaveBlock(mileage: String, volume: String, totalCost: String, gps: GpsOdometerState = GpsOdometerState()): FuelSaveBlock? {
    val volumeValue = volume.parseToDoubleOrNull()
    if ((volumeValue == null) || (volumeValue <= 0.0)) return FuelSaveBlock.VOLUME_MISSING
    val costValid = totalCost.isBlank() || ((totalCost.parseToDoubleOrNull() ?: -1.0) >= 0.0)
    if (!costValid) return FuelSaveBlock.COST_INVALID
    if (mileage.parseToIntOrNull() != null) return null
    return when {
        !gps.enabled -> FuelSaveBlock.ODOMETER_MISSING
        gps.tripRecording -> FuelSaveBlock.ODOMETER_TRIP_RECORDING
        !gps.hasEarlierReading -> FuelSaveBlock.ODOMETER_NO_EARLIER_READING
        gps.estimate == null -> FuelSaveBlock.ODOMETER_NO_TRIPS
        else -> null
    }
}
