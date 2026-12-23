package com.fearmikey.garage.ui.obd

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.R
import com.fearmikey.garage.obd.OdometerReadResult
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.asString

/**
 * "Read from OBD" button plus its status line, for the Update-odometer dialog (issue #113 phase 4).
 * Asks for the Bluetooth permission first when the saved adapter needs it.
 *
 * @param showButton false while no adapter is saved: then only a handed-over scan result shows.
 */
@Composable
fun ObdOdometerReadRow(
    state: ObdOdometerViewModel.State,
    showButton: Boolean,
    needsBluetooth: Boolean,
    unitSystem: UnitSystem,
    vehicleVin: String?,
    onRead: () -> Unit,
    onPermissionDenied: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted -> if (granted.values.all { it }) onRead() else onPermissionDenied() }
    val reading = state == ObdOdometerViewModel.State.Reading

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (showButton) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        if (needsBluetooth && !hasObdBluetoothPermissions(context)) {
                            permissionLauncher.launch(obdBluetoothPermissions)
                        } else {
                            onRead()
                        }
                    },
                    enabled = !reading,
                ) { Text(stringResource(R.string.obd_odo_read_button)) }
                if (reading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.obd_odo_reading), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        when (state) {
            is ObdOdometerViewModel.State.Done -> {
                val result = state.result
                if (result is OdometerReadResult.Success) {
                    Text(
                        stringResource(
                            R.string.obd_odo_read_result,
                            UnitConverter.formatDistance(UnitConverter.kmToMiles(result.km), unitSystem),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (isOtherCar(result.vin, vehicleVin)) {
                        Text(
                            stringResource(R.string.obd_odo_vin_mismatch, result.vin.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                } else {
                    odometerReadMessage(result)?.let { message ->
                        Text(
                            message.asString(),
                            style = MaterialTheme.typography.bodySmall,
                            // "This car doesn't report it" is information, not a failure.
                            color = if (result == OdometerReadResult.NotSupported) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                }
            }
            ObdOdometerViewModel.State.PermissionDenied -> Text(
                stringResource(R.string.obd_odo_permission_needed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            else -> Unit
        }
    }
}
