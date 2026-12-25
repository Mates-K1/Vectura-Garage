package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord

/**
 * What TripTrackingService keeps on disk about the trip it is recording (PreferencesManager
 * active_trip_* keys), so a trip survives Android killing the process (low memory, `kill -9`,
 * force stop). Written when the trip starts, after every counted GPS segment and every
 * [TripRecovery.HEARTBEAT_MILLIS] while recording; cleared when the trip is saved.
 */
data class ActiveTripSnapshot(
    val vehicleId: Long?,
    /** Trip start, epoch ms; 0 when no trip was ever started. */
    val startTime: Long,
    val distanceMeters: Double,
    val isPaused: Boolean,
    /** Last time the recording service was known alive (heartbeat or counted segment), epoch ms; 0 = unknown. */
    val updatedAt: Long,
    val lastLat: Double?,
    val lastLng: Double?,
    /** Car device that started the trip automatically, else null. */
    val autoAddress: String? = null,
    val autoDeviceName: String? = null,
)

/** What to do with a leftover [ActiveTripSnapshot] when no trip is running in this process. */
sealed interface TripRecoveryPlan {
    /** Nothing worth keeping (no trip, no vehicle, no distance): just clear the snapshot. */
    data object Discard : TripRecoveryPlan

    /** Carry on recording the same trip (the service was restarted soon after it died). */
    data class Resume(val snapshot: ActiveTripSnapshot) : TripRecoveryPlan

    /** Save what was recorded as its own trip, ending when the service was last alive. */
    data class SaveInterrupted(val vehicleId: Long, val startTime: Long, val endTime: Long, val miles: Double) :
        TripRecoveryPlan
}

/**
 * Pure rules for trips cut short by the process dying (persona finding E3). Never loses recorded
 * distance: anything with distance is either resumed or saved; only an empty trip is dropped.
 */
object TripRecovery {
    /** How often the recording service refreshes [ActiveTripSnapshot.updatedAt]. */
    const val HEARTBEAT_MILLIS = 30_000L

    /**
     * A restart later than this after the last sign of life saves the trip instead of resuming
     * it: the drive has most likely ended, and resuming would glue two drives together.
     */
    const val RESUME_WINDOW_MILLIS = 10 * 60_000L

    private const val METERS_PER_MILE = 1609.344

    /**
     * @param canResume true only on the service's own restart when Android lets it record again
     *   (foreground start allowed, precise location granted); the app's screens pass false.
     */
    fun plan(snapshot: ActiveTripSnapshot?, now: Long, canResume: Boolean): TripRecoveryPlan {
        if ((snapshot == null) || (snapshot.startTime <= 0L)) return TripRecoveryPlan.Discard
        val vehicleId = snapshot.vehicleId ?: return TripRecoveryPlan.Discard
        val lastAlive = lastAlive(snapshot)
        if (canResume && (now - lastAlive) in 0..RESUME_WINDOW_MILLIS) return TripRecoveryPlan.Resume(snapshot)
        if (snapshot.distanceMeters <= 0.0) return TripRecoveryPlan.Discard
        return TripRecoveryPlan.SaveInterrupted(
            vehicleId = vehicleId,
            startTime = snapshot.startTime,
            endTime = lastAlive.coerceAtMost(now.coerceAtLeast(snapshot.startTime)),
            miles = snapshot.distanceMeters / METERS_PER_MILE,
        )
    }

    /** Last moment the trip was known to be recording; the start when nothing later was written. */
    fun lastAlive(snapshot: ActiveTripSnapshot): Long = maxOf(snapshot.updatedAt, snapshot.startTime)

    /**
     * The row a recorded trip is saved as (Stop & Save, automatic stop, or an interrupted trip), in
     * canonical miles with the rate per mile (DECISIONS.md D7).
     */
    fun recordedTrip(
        vehicleId: Long,
        startTime: Long,
        endTime: Long,
        miles: Double,
        ratePerMile: Double,
        category: TripCategory,
    ): TripRecord = TripUnits.withCanonical(
        TripRecord(
            vehicleId = vehicleId,
            startDate = if (startTime > 0) startTime else endTime,
            endDate = endTime,
            startOdometer = 0.0,
            endOdometer = 0.0,
            calculatedDistance = 0.0,
            category = category,
            reimbursementRate = 0.0,
            tollExpense = 0.0,
            parkingExpense = 0.0,
            notes = "",
            isReimbursed = false,
        ),
        miles = miles,
        ratePerMile = ratePerMile,
    )
}
