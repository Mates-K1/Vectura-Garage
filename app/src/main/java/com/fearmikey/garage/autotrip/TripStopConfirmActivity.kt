package com.fearmikey.garage.autotrip

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R
import com.fearmikey.garage.service.TripTrackingService
import com.fearmikey.garage.ui.theme.GarageTheme

/**
 * "Stop and save this trip?" opened by the trip notification's Stop action. Owner's rule: a
 * destructive action outside the main screen asks first, so a stray tap on the shade (or a trip
 * that started by itself) never ends a trip in one touch.
 */
class TripStopConfirmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val active = TripTrackingService.tripState.value as? TripTrackingService.TripState.Active
        if (active == null) {
            finish()
            return
        }
        setContent {
            GarageTheme {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text(stringResource(R.string.autotrip_confirm_stop_title)) },
                    text = {
                        Text(
                            active.autoDeviceName?.let { stringResource(R.string.autotrip_confirm_stop_body_auto, it) }
                                ?: stringResource(R.string.autotrip_confirm_stop_body),
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                startService(
                                    Intent(this, TripTrackingService::class.java)
                                        .setAction(TripTrackingService.ACTION_STOP),
                                )
                                finish()
                            },
                            modifier = Modifier.testTag("trip_stop_confirm"),
                        ) { Text(stringResource(R.string.trip_stop_save)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { finish() }) {
                            Text(stringResource(R.string.autotrip_keep_recording))
                        }
                    },
                )
            }
        }
    }
}
