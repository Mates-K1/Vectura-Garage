package com.fearmikey.garage.widget

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.fearmikey.garage.MainActivity
import com.fearmikey.garage.autotrip.AutoTripPermissions
import com.fearmikey.garage.service.TripLaunch
import com.fearmikey.garage.service.TripLaunchDecision
import com.fearmikey.garage.service.TripTrackingService
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The Trip widget's Start button. An invisible activity, so the start counts as the user opening
 * the app: Android 12+ allows the foreground-service start and Android 14+ grants while-in-use
 * location to it (a service started from a background broadcast would get neither).
 *
 * With precise location and a vehicle it starts recording and closes at once. Anything else
 * (no permission, the vehicle is gone, a trip already running) opens the app with
 * [MainActivity.ACTION_START_TRIP], which explains or asks instead of failing silently.
 */
class TripStartActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = intent.getLongExtra(MainActivity.EXTRA_VEHICLE_ID, MainActivity.NO_VEHICLE_ID_EXTRA)
            .takeIf { it != MainActivity.NO_VEHICLE_ID_EXTRA }
        lifecycleScope.launch {
            val entryPoint = EntryPointAccessors.fromApplication<GarageWidgetEntryPoint>(applicationContext)
            val ids = entryPoint.vehicleRepository().getAllVehicles().first().map { it.id }
            val vehicleId = TripLaunch.vehicleFor(requested, ids)
            val decision = TripLaunch.decide(
                recording = TripTrackingService.tripState.value is TripTrackingService.TripState.Active,
                hasPreciseLocation = AutoTripPermissions.hasPreciseLocation(this@TripStartActivity),
                vehicleId = vehicleId,
                vehicleCount = ids.size,
            )
            if ((decision == TripLaunchDecision.START) && (vehicleId != null)) {
                TripLaunch.startRecording(this@TripStartActivity, vehicleId)
            } else {
                startActivity(
                    Intent(this@TripStartActivity, MainActivity::class.java)
                        .setAction(MainActivity.ACTION_START_TRIP)
                        .putExtra(MainActivity.EXTRA_VEHICLE_ID, vehicleId ?: MainActivity.NO_VEHICLE_ID_EXTRA)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }
            finish()
        }
    }
}
