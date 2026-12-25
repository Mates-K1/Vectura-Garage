package com.fearmikey.garage.service

import android.content.Context
import android.content.Intent

/**
 * What a "Start trip" from outside the Trips tab (the Trip widget, the launcher shortcut) should
 * do. Pure, so the rules are JVM-tested (TripLaunchTest).
 */
enum class TripLaunchDecision {
    /** Start recording now. */
    START,

    /** A trip is already recording: show it instead of starting another. */
    ALREADY_RECORDING,

    /** Precise location isn't granted: open the app's explanation instead of failing silently. */
    NEEDS_LOCATION,

    /** Several vehicles and none chosen: ask which one. */
    CHOOSE_VEHICLE,

    /** No vehicle exists yet. */
    NO_VEHICLE,
}

object TripLaunch {

    /**
     * The vehicle a start without a choice uses: the requested one if it still exists, else the
     * only vehicle. With several vehicles and no request, null (the app asks; the default vehicle
     * is preselected there).
     */
    fun vehicleFor(requested: Long?, vehicleIds: List<Long>): Long? =
        requested?.takeIf { it in vehicleIds } ?: vehicleIds.singleOrNull()

    fun decide(
        recording: Boolean,
        hasPreciseLocation: Boolean,
        vehicleId: Long?,
        vehicleCount: Int,
    ): TripLaunchDecision = when {
        recording -> TripLaunchDecision.ALREADY_RECORDING
        vehicleCount == 0 -> TripLaunchDecision.NO_VEHICLE
        vehicleId == null -> TripLaunchDecision.CHOOSE_VEHICLE
        !hasPreciseLocation -> TripLaunchDecision.NEEDS_LOCATION
        else -> TripLaunchDecision.START
    }

    /** Starts GPS recording for [vehicleId] (the caller checked precise location). */
    fun startRecording(context: Context, vehicleId: Long) {
        context.startForegroundService(
            Intent(context, TripTrackingService::class.java)
                .setAction(TripTrackingService.ACTION_START)
                .putExtra(TripTrackingService.EXTRA_VEHICLE_ID, vehicleId),
        )
    }
}
