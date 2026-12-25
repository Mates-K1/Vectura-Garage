package com.fearmikey.garage.ui.trip

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.MainActivity
import com.fearmikey.garage.R
import com.fearmikey.garage.autotrip.AutoTripPermissions
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.notification.POST_NOTIFICATIONS_PERMISSION
import com.fearmikey.garage.service.TripLaunch
import com.fearmikey.garage.service.TripLaunchDecision
import com.fearmikey.garage.service.TripTrackingService

private enum class StartTripStep { CHECK, CHOOSE, EXPLAIN, DENIED }

/**
 * "Start trip" from the launcher shortcut or the Trip widget: picks the vehicle (asks when there
 * are several and none was chosen), explains and asks for precise location when it's missing
 * (or points to App info once Android stops asking), then starts recording and shows the
 * vehicle's Trips tab. A trip that is already recording is shown instead of starting another.
 */
@Composable
fun StartTripFlow(
    preselectedVehicleId: Long,
    chooseVehicle: Boolean,
    vehicles: List<Vehicle>,
    onShowTrips: (vehicleId: Long) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val activity = LocalActivity.current
    val tripState by TripTrackingService.tripState.collectAsStateWithLifecycle()
    var vehicleId by rememberSaveable {
        mutableStateOf(preselectedVehicleId.takeIf { it != MainActivity.NO_VEHICLE_ID_EXTRA })
    }
    var step by rememberSaveable { mutableStateOf(StartTripStep.CHECK) }
    var vehicleConfirmed by rememberSaveable { mutableStateOf(!chooseVehicle) }

    fun proceed() {
        val active = tripState as? TripTrackingService.TripState.Active
        // The view model found no vehicle at all when nothing was preselected.
        val vehicleCount = if (preselectedVehicleId == MainActivity.NO_VEHICLE_ID_EXTRA) 0 else maxOf(1, vehicles.size)
        val decision = TripLaunch.decide(
            recording = active != null,
            hasPreciseLocation = AutoTripPermissions.hasPreciseLocation(context),
            vehicleId = vehicleId.takeIf { vehicleConfirmed },
            vehicleCount = vehicleCount,
        )
        when (decision) {
            TripLaunchDecision.START -> {
                val id = vehicleId ?: return
                TripLaunch.startRecording(context, id)
                Toast.makeText(context, resources.getString(R.string.trip_start_started), Toast.LENGTH_SHORT).show()
                onShowTrips(id)
                onDone()
            }
            TripLaunchDecision.ALREADY_RECORDING -> {
                Toast.makeText(context, resources.getString(R.string.trip_start_already_recording), Toast.LENGTH_SHORT).show()
                (active?.vehicleId ?: vehicleId)?.let(onShowTrips)
                onDone()
            }
            TripLaunchDecision.NO_VEHICLE -> {
                Toast.makeText(context, resources.getString(R.string.trip_start_no_vehicle), Toast.LENGTH_LONG).show()
                onDone()
            }
            TripLaunchDecision.CHOOSE_VEHICLE -> step = StartTripStep.CHOOSE
            TripLaunchDecision.NEEDS_LOCATION -> step = StartTripStep.EXPLAIN
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        when {
            result[Manifest.permission.ACCESS_FINE_LOCATION] == true -> proceed()
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true -> {
                // Approximate only: GPS trips need precise location.
                Toast.makeText(context, resources.getString(R.string.trip_precise_location_required), Toast.LENGTH_LONG).show()
                step = StartTripStep.DENIED
            }
            (activity != null) && !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION) ->
                // Android no longer shows its dialog: only App info can turn location on now.
                step = StartTripStep.DENIED
            else -> {
                Toast.makeText(context, resources.getString(R.string.trip_start_not_started), Toast.LENGTH_LONG).show()
                onDone()
            }
        }
    }

    LaunchedEffect(step, vehicles.isNotEmpty()) {
        if (step == StartTripStep.CHECK) {
            // Wait for the vehicle list when one was preselected (it loads asynchronously).
            if ((preselectedVehicleId != MainActivity.NO_VEHICLE_ID_EXTRA) && vehicles.isEmpty()) return@LaunchedEffect
            proceed()
        }
    }

    when (step) {
        StartTripStep.CHECK -> Unit
        StartTripStep.CHOOSE -> AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(R.string.trip_start_choose_title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    vehicles.forEach { vehicle ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { vehicleId = vehicle.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = vehicleId == vehicle.id, onClick = { vehicleId = vehicle.id })
                            Text(listOfNotNull(vehicle.year?.toString(), vehicle.make, vehicle.model).joinToString(" ").ifBlank { vehicle.vin })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vehicleConfirmed = true
                        proceed()
                    },
                    enabled = vehicleId != null,
                    modifier = Modifier.testTag("start_trip_confirm"),
                ) { Text(stringResource(R.string.trip_start_action)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.common_cancel)) } },
        )
        StartTripStep.EXPLAIN -> AlertDialog(
            onDismissRequest = onDone,
            icon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
            title = { Text(stringResource(R.string.trip_location_title)) },
            text = { Text(stringResource(R.string.trip_location_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val permissions = buildList {
                            addAll(AutoTripPermissions.preciseLocationPermissions)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(POST_NOTIFICATIONS_PERMISSION)
                        }
                        permissionLauncher.launch(permissions.toTypedArray())
                    },
                    modifier = Modifier.testTag("start_trip_allow"),
                ) { Text(stringResource(R.string.trip_location_allow)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.trip_location_not_now)) } },
        )
        StartTripStep.DENIED -> AlertDialog(
            onDismissRequest = onDone,
            icon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
            title = { Text(stringResource(R.string.trip_location_off_title)) },
            text = { Text(stringResource(R.string.trip_location_off_text)) },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }
                    onDone()
                }) { Text(stringResource(R.string.trip_location_open_settings)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.trip_location_not_now)) } },
        )
    }
}
