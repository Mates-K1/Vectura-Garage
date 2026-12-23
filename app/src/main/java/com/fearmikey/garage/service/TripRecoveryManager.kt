package com.fearmikey.garage.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fearmikey.garage.MainActivity
import com.fearmikey.garage.R
import com.fearmikey.garage.autotrip.AutoTripCoordinator
import com.fearmikey.garage.autotrip.AutoTripEvent
import com.fearmikey.garage.autotrip.AutoTripNotifications
import com.fearmikey.garage.data.local.PreferencesManager
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.repository.TripRepository
import com.fearmikey.garage.data.trip.TripDates
import com.fearmikey.garage.data.trip.TripRecovery
import com.fearmikey.garage.data.trip.TripRecoveryPlan
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.notification.POST_NOTIFICATIONS_PERMISSION
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves recorded trips and recovers the one a killed process left behind (persona finding E3).
 *
 * TripTrackingService keeps the running trip in PreferencesManager (active_trip_* keys). When
 * Android kills the process, the service (START_STICKY while recording) is restarted and either
 * resumes the trip or saves it as an interrupted trip with a notification. When it isn't restarted
 * (force stop), the next Start or a visit to the Trip Logger saves it. Every path goes through
 * [mutex], so a trip is resumed or saved exactly once.
 */
@Singleton
class TripRecoveryManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesManager: PreferencesManager,
    private val tripRepository: TripRepository,
    private val autoTripCoordinator: AutoTripCoordinator,
) {
    /** Held while the recorded trip's saved state is read and acted on. */
    val mutex = Mutex()

    private val _interruptedTrip = MutableStateFlow<TripRecord?>(null)

    /** The trip most recently saved after an interruption, for the Trip Logger's message. */
    val interruptedTrip: StateFlow<TripRecord?> = _interruptedTrip.asStateFlow()

    fun consumeInterruptedTrip() {
        _interruptedTrip.value = null
    }

    /**
     * Saves a recorded trip in canonical miles with the Settings rate converted to per mile
     * (DECISIONS.md D7). Its category is the vehicle's previous trip's (Business for the first).
     */
    suspend fun saveRecordedTrip(vehicleId: Long?, startTime: Long, endTime: Long, meters: Double): TripRecord? {
        val vid = vehicleId ?: preferencesManager.activeTripVehicleId.first()
        if (vid == null) {
            Log.w(TAG, "No vehicle for recorded trip; not saving")
            return null
        }
        return try {
            val units = preferencesManager.unitSystem.first()
            val ratePerMile = TripUnits.ratePerMileFromDisplay(preferencesManager.mileageReimbursementRate.first(), units)
            val previous = tripRepository.getLatestTripForVehicle(vid)
            val trip = TripRecovery.recordedTrip(
                vehicleId = vid,
                startTime = startTime,
                endTime = endTime,
                miles = meters / METERS_PER_MILE,
                ratePerMile = ratePerMile,
                category = TripDates.defaultCategory(listOfNotNull(previous)),
            )
            trip.copy(id = tripRepository.insertTrip(trip))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save recorded trip", e)
            null
        }
    }

    /**
     * For screens and new starts: if a trip was left recording by a process that died and no trip
     * runs now, save it as its own trip. Returns the saved trip, or null.
     */
    suspend fun recoverOrphanedTrip(notify: Boolean = false): TripRecord? = mutex.withLock {
        if (TripTrackingService.tripState.value is TripTrackingService.TripState.Active) return@withLock null
        recoverLocked(notify)
    }

    /**
     * With [mutex] held and no trip running: save or drop the leftover trip, never resume it.
     * [endAutoTrip] tells the automatic-trip machine the old trip ended; false when a new trip is
     * starting right now (its TripStarted is already on the way and must not be undone).
     */
    suspend fun recoverLocked(notify: Boolean, endAutoTrip: Boolean = true): TripRecord? {
        val snapshot = preferencesManager.activeTripSnapshot() ?: return null
        return when (val plan = TripRecovery.plan(snapshot, System.currentTimeMillis(), canResume = false)) {
            is TripRecoveryPlan.SaveInterrupted -> saveInterruptedLocked(plan, notify, endAutoTrip)
            else -> {
                preferencesManager.clearActiveTrip()
                if (endAutoTrip) autoTripCoordinator.post(AutoTripEvent.TripEnded)
                null
            }
        }
    }

    /** With [mutex] held: saves [plan]'s trip, clears the saved state and tells the user. */
    suspend fun saveInterruptedLocked(
        plan: TripRecoveryPlan.SaveInterrupted,
        notify: Boolean,
        endAutoTrip: Boolean = true,
    ): TripRecord? {
        val saved = saveRecordedTrip(plan.vehicleId, plan.startTime, plan.endTime, plan.miles * METERS_PER_MILE)
        if (saved == null) return null // keep the saved state so a later attempt can still save it
        preferencesManager.clearActiveTrip()
        if (endAutoTrip) autoTripCoordinator.post(AutoTripEvent.TripEnded)
        Log.i(TAG, "Saved interrupted trip ${saved.id}: ${plan.miles} mi")
        _interruptedTrip.value = saved
        if (notify) showInterruptedNotification(saved)
        return saved
    }

    private suspend fun showInterruptedNotification(trip: TripRecord) {
        if (ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        AutoTripNotifications.ensureChannel(context)
        val units = preferencesManager.unitSystem.first()
        val distance = TripUnits.formatDistance(trip.calculatedDistance, units)
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.trip_interrupted_notif_text)
        val notification = NotificationCompat.Builder(context, AutoTripNotifications.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shortcut_odometer)
            .setContentTitle(context.getString(R.string.trip_interrupted_saved, distance))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(INTERRUPTED_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notifications turned off in between; the Trip Logger still shows the message.
        }
    }

    companion object {
        private const val TAG = "TripRecovery"
        private const val METERS_PER_MILE = 1609.344
        private const val INTERRUPTED_NOTIFICATION_ID = 1003
        private const val REQUEST_OPEN = 22
    }
}
