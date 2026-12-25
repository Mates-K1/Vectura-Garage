package com.fearmikey.garage.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.fearmikey.garage.R
import com.fearmikey.garage.autotrip.AutoTripCoordinator
import com.fearmikey.garage.autotrip.AutoTripEvent
import com.fearmikey.garage.autotrip.AutoTripNotifications
import com.fearmikey.garage.autotrip.TripStopConfirmActivity
import com.fearmikey.garage.data.local.PreferencesManager
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.trip.ActiveTripSnapshot
import com.fearmikey.garage.data.trip.TripRecovery
import com.fearmikey.garage.data.trip.TripRecoveryPlan
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.MainActivity
import com.fearmikey.garage.widget.TripWidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import javax.inject.Inject
import kotlin.math.max

@AndroidEntryPoint
class TripTrackingService : Service() {

    @Inject
    lateinit var preferencesManager: PreferencesManager

    @Inject
    lateinit var autoTripCoordinator: AutoTripCoordinator

    @Inject
    lateinit var tripRecovery: TripRecoveryManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var locationManager: LocationManager
    private var isTracking = false
    private var isPaused = false
    private var distanceMeters = 0.0
    /**
     * The last fix that was actually counted toward the trip distance. Jittery fixes while
     * stationary wander around this anchor without moving it, so they never accumulate.
     */
    private var anchorLocation: Location? = null
    private var unitSystem: UnitSystem = UnitSystem.IMPERIAL
    
    private var startTimeMillis: Long = 0L
    private var vehicleId: Long? = null

    /** Car device whose connection started this trip ("Start trips automatically"), else null. */
    private var autoAddress: String? = null
    private var autoDeviceName: String? = null

    /**
     * Set while the car is disconnected and the trip waits out its grace period: no distance is
     * counted (the car is parked), and the trip stops at this time unless the car reconnects.
     */
    private var graceStopAt: Long? = null
    private var graceJob: Job? = null

    /** Refreshes the saved trip state every [TripRecovery.HEARTBEAT_MILLIS] while recording. */
    private var heartbeatJob: Job? = null

    // For simplicity, we expose a companion object state for the UI to observe instantly.
    // In a larger app, this might live in a Singleton Repository.
    companion object {
        private val _tripState = MutableStateFlow<TripState>(TripState.Stopped)
        val tripState: StateFlow<TripState> = _tripState.asStateFlow()

        /** The trip most recently saved by "Stop & Save", so the UI can offer to edit its details. */
        private val _lastSavedTrip = MutableStateFlow<TripRecord?>(null)
        val lastSavedTrip: StateFlow<TripRecord?> = _lastSavedTrip.asStateFlow()

        fun consumeLastSavedTrip() {
            _lastSavedTrip.value = null
        }
        
        const val ACTION_START = "ACTION_START"
        const val ACTION_PAUSE = "ACTION_PAUSE"
        const val ACTION_RESUME = "ACTION_RESUME"
        const val ACTION_STOP = "ACTION_STOP"
        const val EXTRA_VEHICLE_ID = "EXTRA_VEHICLE_ID"

        // "Start trips automatically" (#113 phase 3), sent by AutoTripCoordinator.
        /** The car disconnected: wait until [EXTRA_STOP_AT], counting no distance. */
        const val ACTION_AUTO_GRACE_BEGIN = "ACTION_AUTO_GRACE_BEGIN"
        /** The car reconnected in time: carry on with the same trip. */
        const val ACTION_AUTO_GRACE_END = "ACTION_AUTO_GRACE_END"
        /** "Keep recording" on the notification: don't stop this trip automatically. */
        const val ACTION_KEEP_RECORDING = "ACTION_KEEP_RECORDING"
        /** Another car connected during the grace period: save this trip, record the next one. */
        const val ACTION_SWITCH_VEHICLE = "ACTION_SWITCH_VEHICLE"
        private const val ACTION_GRACE_CHECK = "ACTION_GRACE_CHECK"
        const val EXTRA_AUTO_ADDRESS = "EXTRA_AUTO_ADDRESS"
        const val EXTRA_AUTO_DEVICE_NAME = "EXTRA_AUTO_DEVICE_NAME"
        const val EXTRA_STOP_AT = "EXTRA_STOP_AT"
        /** With ACTION_STOP / ACTION_SWITCH_VEHICLE: the trip's end time (the car's disconnect). */
        const val EXTRA_END_TIME = "EXTRA_END_TIME"

        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "trip_tracking_channel"

        // Drift filtering
        private const val MAX_ACCURACY_METERS = 20f
        private const val MIN_SEGMENT_METERS = 15f
        private const val MAX_FIX_AGE_NANOS = 10_000_000_000L
        private const val MIN_MOVING_SPEED_MPS = 1.0f // ~3.6 km/h
        private const val MAX_PLAUSIBLE_SPEED_MPS = 70f // ~250 km/h
        private const val METERS_PER_MILE = 1609.344
        private const val METERS_PER_KM = 1000.0
    }
    
    sealed class TripState {
        object Stopped : TripState()
        data class Active(
            val distanceMeters: Double,
            val isPaused: Boolean,
            val startTime: Long,
            val vehicleId: Long?,
            /** Name of the car device that started this trip automatically, else null. */
            val autoDeviceName: String? = null,
            /** While the car is disconnected: when the trip stops unless it reconnects. */
            val autoStopAt: Long? = null,
        ) : TripState()
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (isPaused) return
            // Parked with the car disconnected: keep the anchor, so if the car reconnects and
            // drives on, the gap is counted from where it stopped.
            if (graceStopAt != null) return
            if (!isUsableFix(location)) return

            val anchor = anchorLocation
            if (anchor == null) {
                anchorLocation = location
                saveProgress(location)
                return
            }

            val segment = anchor.distanceTo(location)
            // A move only counts once it clearly exceeds the combined uncertainty of both fixes.
            val threshold = max(MIN_SEGMENT_METERS, anchor.accuracy + location.accuracy)
            if (segment < threshold) return

            // If the receiver reports we're essentially stationary, treat the offset as drift.
            if (location.hasSpeed() && location.speed < MIN_MOVING_SPEED_MPS) return

            val elapsedSec = (location.elapsedRealtimeNanos - anchor.elapsedRealtimeNanos) / 1e9
            if (elapsedSec > 0 && segment / elapsedSec > MAX_PLAUSIBLE_SPEED_MPS) return // GPS jump

            distanceMeters += segment
            anchorLocation = location
            updateNotification()
            publishState(widgetForce = false)

            // Saved for crash recovery (TripRecoveryManager): a killed process loses no distance.
            saveProgress(location)
        }

        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    /** Writes the distance so far (and the last counted fix) for crash recovery. */
    private fun saveProgress(location: Location? = null) {
        val meters = distanceMeters
        val now = System.currentTimeMillis()
        serviceScope.launch {
            preferencesManager.saveActiveTripProgress(meters, now, location?.latitude, location?.longitude)
        }
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (true) {
                delay(TripRecovery.HEARTBEAT_MILLIS)
                if (isTracking) saveProgress()
            }
        }
    }

    private fun isUsableFix(location: Location): Boolean {
        if (!location.hasAccuracy() || location.accuracy > MAX_ACCURACY_METERS) return false
        // Drop stale/cached fixes delivered when updates first start.
        val ageNanos = android.os.SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
        return ageNanos <= MAX_FIX_AGE_NANOS
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
        AutoTripNotifications.ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d("TripTrackingService", "onStartCommand action=${intent?.action}")
        when (intent?.action) {
            ACTION_START -> {
                if (!isTracking) {
                    vehicleId = intent.getLongExtra(EXTRA_VEHICLE_ID, -1L).takeIf { it != -1L }
                    autoAddress = intent.getStringExtra(EXTRA_AUTO_ADDRESS)
                    autoDeviceName = intent.getStringExtra(EXTRA_AUTO_DEVICE_NAME)
                        ?.takeIf { it.isNotBlank() } ?: autoAddress
                }
                startTracking()
            }
            ACTION_AUTO_GRACE_BEGIN -> if (isTracking) {
                beginGrace(intent.getLongExtra(EXTRA_STOP_AT, System.currentTimeMillis()))
            } else {
                stopIfIdle()
            }
            ACTION_AUTO_GRACE_END -> if (isTracking) endGrace() else stopIfIdle()
            ACTION_GRACE_CHECK -> if (isTracking) {
                autoTripCoordinator.post(AutoTripEvent.GraceTimer(System.currentTimeMillis()))
            } else {
                stopIfIdle()
            }
            ACTION_KEEP_RECORDING -> if (isTracking) {
                endGrace()
                autoTripCoordinator.post(AutoTripEvent.Detach)
            } else {
                stopIfIdle()
            }
            ACTION_SWITCH_VEHICLE -> {
                val newVehicleId = intent.getLongExtra(EXTRA_VEHICLE_ID, -1L).takeIf { it != -1L }
                if (isTracking && newVehicleId != null) {
                    switchVehicle(
                        newVehicleId,
                        intent.getStringExtra(EXTRA_AUTO_ADDRESS),
                        intent.getStringExtra(EXTRA_AUTO_DEVICE_NAME),
                        intent.getLongExtra(EXTRA_END_TIME, System.currentTimeMillis()),
                    )
                } else {
                    stopIfIdle()
                }
            }
            // Pause/resume only make sense for a running trip (e.g. not for a stale notification
            // action delivered to a freshly created service), otherwise they'd fake an active trip.
            ACTION_PAUSE -> if (isTracking) pauseTracking() else stopIfIdle()
            ACTION_RESUME -> if (isTracking) resumeTracking() else stopIfIdle()
            ACTION_STOP -> if (isTracking) {
                stopTracking(intent.getLongExtra(EXTRA_END_TIME, 0L).takeIf { it > 0L })
            } else {
                // A Stop for a trip this process doesn't run (it was killed): save what was recorded.
                recoverThenStop()
            }
            // Android restarting the service after killing the process mid-trip (START_STICKY).
            null -> handleRestart()
            else -> stopIfIdle()
        }
        // Sticky while recording: if Android kills the process, it restarts the service with a null
        // intent and handleRestart() resumes or saves the trip (persona finding E3). Otherwise not
        // sticky, so an idle service is never brought back.
        return if (isTracking || (intent == null)) START_STICKY else START_NOT_STICKY
    }

    /**
     * The process was killed while recording and Android restarted the service. Resume the trip
     * when it died recently and Android lets a location foreground service start here; otherwise
     * save the distance as an interrupted trip and say so in a notification. Never loses distance.
     */
    private fun handleRestart() {
        if (isTracking) return
        serviceScope.launch {
            tripRecovery.mutex.withLock {
                val snapshot = preferencesManager.activeTripSnapshot()
                val plan = TripRecovery.plan(snapshot, System.currentTimeMillis(), canResume = hasPreciseLocation())
                Log.i("TripTrackingService", "Restarted after the process died: $plan")
                val resumed = (plan is TripRecoveryPlan.Resume) &&
                    withContext(Dispatchers.Main) { resumeFrom(plan.snapshot) }
                if (!resumed) tripRecovery.recoverLocked(notify = true)
            }
            withContext(Dispatchers.Main) { stopIfIdle() }
        }
    }

    private fun recoverThenStop() {
        serviceScope.launch {
            tripRecovery.recoverOrphanedTrip(notify = false)
            withContext(Dispatchers.Main) { stopIfIdle() }
        }
    }

    private fun cancelResume(e: Exception): Boolean {
        Log.w("TripTrackingService", "Can't resume the interrupted trip here; saving it instead", e)
        runCatching { locationManager.removeUpdates(locationListener) }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        autoAddress = null
        autoDeviceName = null
        distanceMeters = 0.0
        return false
    }

    private fun hasPreciseLocation(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Carries on recording [snapshot]'s trip in this new process. False when Android refuses the
     * foreground start or the location request (e.g. background start rules on Android 12+), in
     * which case the caller saves the trip instead.
     */
    private fun resumeFrom(snapshot: ActiveTripSnapshot): Boolean {
        try {
            vehicleId = snapshot.vehicleId
            autoAddress = snapshot.autoAddress
            autoDeviceName = snapshot.autoDeviceName ?: snapshot.autoAddress
            distanceMeters = snapshot.distanceMeters
            startTimeMillis = snapshot.startTime
            isPaused = snapshot.isPaused
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 5f, locationListener)
        } catch (e: SecurityException) { // location (or the location FGS type) not allowed here
            return cancelResume(e)
        } catch (e: Exception) { // ForegroundServiceStartNotAllowedException (background start, Android 12+)
            return cancelResume(e)
        }
        // Count the gap from the last saved fix once the first new one arrives (straight line,
        // so an underestimate, never phantom distance).
        val lat = snapshot.lastLat
        val lng = snapshot.lastLng
        anchorLocation = if ((lat != null) && (lng != null)) {
            Location(LocationManager.GPS_PROVIDER).apply {
                latitude = lat
                longitude = lng
                accuracy = 0f
            }
        } else {
            null
        }
        isTracking = true
        publishState()
        startHeartbeat()
        saveProgress()
        serviceScope.launch {
            unitSystem = preferencesManager.unitSystem.first()
            withContext(Dispatchers.Main) { updateNotification() }
        }
        autoTripCoordinator.post(AutoTripEvent.TripStarted(vehicleId ?: -1L, autoAddress))
        Log.i("TripTrackingService", "Resumed interrupted trip at ${snapshot.distanceMeters} m")
        return true
    }

    private fun stopIfIdle() {
        if (!isTracking) stopSelf()
    }

    private fun startTracking() {
        Log.d("TripTrackingService", "startTracking called, isTracking=$isTracking")
        if (isTracking) {
            // Every startForegroundService() must be answered with startForeground().
            runCatching {
                startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            }
            return
        }

        try {
            val notification = buildNotification()
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            // GPS only: network fixes are accurate to tens/hundreds of meters, and mixing
            // providers makes the position hop between sources, which reads as phantom distance.
            // Throws SecurityException without precise location permission.
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                2000L,
                5f,
                locationListener,
            )
            Log.d("TripTrackingService", "startTracking successfully completed startForeground")
        } catch (e: SecurityException) {
            Log.e("TripTrackingService", "Missing location permission for trip tracking", e)
            abortStart()
            return
        } catch (e: Exception) {
            Log.e("TripTrackingService", "Error starting trip tracking", e)
            abortStart()
            return
        }

        isTracking = true
        distanceMeters = 0.0
        anchorLocation = null
        isPaused = false
        startTimeMillis = System.currentTimeMillis()
        publishState()
        startHeartbeat()
        autoTripCoordinator.post(AutoTripEvent.TripStarted(vehicleId ?: -1L, autoAddress))

        val start = startTimeMillis
        val startVehicle = vehicleId
        val startAddress = autoAddress
        val startDeviceName = autoDeviceName
        serviceScope.launch {
            try {
                unitSystem = preferencesManager.unitSystem.first()
                tripRecovery.mutex.withLock {
                    // A trip a killed process left behind is saved as its own trip, never merged
                    // into this one (older versions added its distance to the next trip).
                    tripRecovery.recoverLocked(notify = false, endAutoTrip = false)
                    preferencesManager.startActiveTrip(start, startVehicle, startAddress, startDeviceName)
                    // Distance counted while the old trip was being saved.
                    if (distanceMeters > 0.0) saveProgress()
                }
                updateNotification()
            } catch (e: Exception) {
                Log.e("TripTrackingService", "Error saving the new trip's state", e)
            }
        }
    }
    
    /**
     * Tears down a start that never got going (foreground start or location request refused).
     * Unlike [stopTracking] it saves nothing and leaves any crash-recovery state in preferences.
     */
    private fun abortStart() {
        runCatching { locationManager.removeUpdates(locationListener) }
        // An automatic start Android refused (no background location): ask with a notification.
        val failedVehicle = vehicleId
        val failedAddress = autoAddress
        if (failedVehicle != null && failedAddress != null) {
            autoTripCoordinator.post(AutoTripEvent.StartFailed(failedVehicle, failedAddress))
        }
        autoAddress = null
        autoDeviceName = null
        isTracking = false
        _tripState.value = TripState.Stopped
        refreshTripWidget(force = true)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun pauseTracking() {
        isPaused = true
        serviceScope.launch {
            preferencesManager.setActiveTripIsPaused(isPaused = true)
        }
        publishState()
        updateNotification()
    }

    private fun resumeTracking() {
        isPaused = false
        serviceScope.launch {
            preferencesManager.setActiveTripIsPaused(isPaused = false)
        }
        anchorLocation = null // Don't count the distance covered while paused
        publishState()
        updateNotification()
    }

    private fun stopTracking(endTimeOverride: Long? = null) {
        locationManager.removeUpdates(locationListener)
        cancelGrace()
        heartbeatJob?.cancel()
        val wasTracking = isTracking
        isTracking = false
        autoAddress = null
        autoDeviceName = null

        // An automatic stop ends the trip when the car disconnected, not when the grace ran out.
        val endTime = endTimeOverride?.coerceAtLeast(startTimeMillis) ?: System.currentTimeMillis()
        val finalMeters = distanceMeters
        val startTime = startTimeMillis
        val tripVehicleId = vehicleId

        serviceScope.launch {
            withContext(NonCancellable) {
                // Under the recovery lock, and Stopped only once saved: a screen checking for a
                // leftover trip in between would otherwise save it a second time.
                tripRecovery.mutex.withLock {
                    if (wasTracking) {
                        saveCompletedTrip(tripVehicleId, startTime, endTime, finalMeters)
                    }
                    preferencesManager.clearActiveTrip()
                    _tripState.value = TripState.Stopped
                }
                if (wasTracking) autoTripCoordinator.post(AutoTripEvent.TripEnded)
                TripWidgetUpdater.update(applicationContext, force = true)
            }
            distanceMeters = 0.0
            anchorLocation = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /**
     * Another car connected during the grace period: save the current trip (ending at the first
     * car's disconnect) and keep recording for the new vehicle without leaving the foreground.
     */
    private fun switchVehicle(newVehicleId: Long, address: String?, deviceName: String?, endTime: Long) {
        cancelGrace()
        val finishedVehicle = vehicleId
        val startTime = startTimeMillis
        val meters = distanceMeters
        val newStart = System.currentTimeMillis()
        vehicleId = newVehicleId
        autoAddress = address
        autoDeviceName = deviceName?.takeIf { it.isNotBlank() } ?: address
        distanceMeters = 0.0
        anchorLocation = null
        startTimeMillis = newStart
        isPaused = false
        publishState()
        updateNotification()
        val newAddress = autoAddress
        val newDeviceName = autoDeviceName
        serviceScope.launch {
            withContext(NonCancellable) {
                tripRecovery.mutex.withLock {
                    saveCompletedTrip(finishedVehicle, startTime, endTime.coerceAtLeast(startTime), meters)
                    preferencesManager.startActiveTrip(newStart, newVehicleId, newAddress, newDeviceName)
                    if (distanceMeters > 0.0) saveProgress()
                }
            }
        }
        autoTripCoordinator.post(AutoTripEvent.TripStarted(newVehicleId, address))
    }

    private fun beginGrace(stopAt: Long) {
        graceStopAt = stopAt
        graceJob?.cancel()
        graceJob = serviceScope.launch {
            delay((stopAt - System.currentTimeMillis()).coerceAtLeast(0L))
            autoTripCoordinator.handle(AutoTripEvent.GraceTimer(System.currentTimeMillis()))
        }
        // Backup wake-up in case the phone dozes through the coroutine's delay (inexact, no
        // exact-alarm permission needed; the trip's end time is the disconnect either way).
        val alarms = getSystemService(AlarmManager::class.java)
        alarms?.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP,
            SystemClock.elapsedRealtime() + (stopAt - System.currentTimeMillis()).coerceAtLeast(0L),
            graceCheckIntent(),
        )
        publishState()
        updateNotification()
    }

    private fun endGrace() {
        cancelGrace()
        publishState()
        updateNotification()
    }

    private fun cancelGrace() {
        graceStopAt = null
        graceJob?.cancel()
        graceJob = null
        runCatching { getSystemService(AlarmManager::class.java)?.cancel(graceCheckIntent()) }
    }

    private fun graceCheckIntent(): PendingIntent = PendingIntent.getService(
        this,
        5,
        Intent(this, TripTrackingService::class.java).setAction(ACTION_GRACE_CHECK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private suspend fun saveCompletedTrip(
        tripVehicleId: Long?,
        startTime: Long,
        endTime: Long,
        meters: Double,
    ) {
        tripRecovery.saveRecordedTrip(tripVehicleId, startTime, endTime, meters)?.let { _lastSavedTrip.value = it }
    }

    /** Wakes the Trip widget; distance-only changes ([widgetForce] false) are throttled there. */
    private fun refreshTripWidget(force: Boolean) {
        val context = applicationContext
        serviceScope.launch { TripWidgetUpdater.update(context, force) }
    }

    private fun publishState(widgetForce: Boolean = true) {
        refreshTripWidget(widgetForce)
        _tripState.value = TripState.Active(
            distanceMeters = distanceMeters,
            isPaused = isPaused,
            startTime = startTimeMillis,
            vehicleId = vehicleId,
            autoDeviceName = autoDeviceName,
            autoStopAt = graceStopAt,
        )
    }

    private fun buildNotification(): Notification {
        val perUnit = if (unitSystem == UnitSystem.METRIC) METERS_PER_KM else METERS_PER_MILE
        val stopAt = graceStopAt
        val deviceName = autoDeviceName
        val title = when {
            stopAt != null -> getString(R.string.autotrip_notif_grace_title)
            isPaused -> getString(R.string.trip_paused)
            else -> getString(R.string.trip_tracking)
        }
        val content = getString(
            R.string.trip_notification_distance,
            String.format(Locale.getDefault(), "%.2f %s", distanceMeters / perUnit, unitSystem.distanceUnit),
        )
        val autoLine = when {
            stopAt != null -> getString(
                R.string.autotrip_notif_grace_text,
                DateFormat.getTimeFormat(this).format(java.util.Date(stopAt)),
                deviceName.orEmpty(),
            )
            deviceName != null -> getString(R.string.autotrip_notif_started_by, deviceName)
            else -> null
        }

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingMainIntent = PendingIntent.getActivity(
            this, 0, mainIntent, PendingIntent.FLAG_IMMUTABLE,
        )

        val pauseResumeAction = if (isPaused) {
            val resumeIntent = Intent(this, TripTrackingService::class.java).apply { action = ACTION_RESUME }
            val pendingResume = PendingIntent.getService(this, 1, resumeIntent, PendingIntent.FLAG_IMMUTABLE)
            NotificationCompat.Action(0, getString(R.string.trip_resume), pendingResume)
        } else {
            val pauseIntent = Intent(this, TripTrackingService::class.java).apply { action = ACTION_PAUSE }
            val pendingPause = PendingIntent.getService(this, 2, pauseIntent, PendingIntent.FLAG_IMMUTABLE)
            NotificationCompat.Action(0, getString(R.string.trip_pause), pendingPause)
        }

        // Owner's rule: stopping from outside the main screen asks first (TripStopConfirmActivity).
        val confirmIntent = Intent(this, TripStopConfirmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val pendingStop = PendingIntent.getActivity(this, 3, confirmIntent, PendingIntent.FLAG_IMMUTABLE)
        val stopAction = NotificationCompat.Action(0, getString(R.string.trip_stop_save), pendingStop)

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(autoLine ?: content)
            .setSmallIcon(R.drawable.ic_widget_trip)
            .setContentIntent(pendingMainIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (autoLine != null) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(autoLine + "\n" + content))
        }
        if (stopAt != null) {
            val keepIntent = Intent(this, TripTrackingService::class.java).apply { action = ACTION_KEEP_RECORDING }
            val pendingKeep = PendingIntent.getService(this, 4, keepIntent, PendingIntent.FLAG_IMMUTABLE)
            builder.addAction(0, getString(R.string.autotrip_keep_recording), pendingKeep)
        } else {
            builder.addAction(pauseResumeAction)
        }
        return builder.addAction(stopAction).build()
    }

    private fun updateNotification() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.trip_channel_name),
            NotificationManager.IMPORTANCE_LOW, // Low importance so it doesn't beep every update
        ).apply {
            description = getString(R.string.trip_channel_description)
        }
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        cancelGrace()
        heartbeatJob?.cancel()
        locationManager.removeUpdates(locationListener)
        serviceScope.cancel()
    }
}
