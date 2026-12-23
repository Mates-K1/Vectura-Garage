package com.fearmikey.garage.ui.trip

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.R
import com.fearmikey.garage.autotrip.AutoTripMachine
import com.fearmikey.garage.autotrip.AutoTripPermissions
import com.fearmikey.garage.autotrip.AutoTripStatus
import com.fearmikey.garage.autotrip.PairedDevice
import com.fearmikey.garage.autotrip.PairedDevices
import com.fearmikey.garage.notification.POST_NOTIFICATIONS_PERMISSION

object AutoTripTestTags {
    const val SWITCH = "autotrip_switch"
    const val STATUS = "autotrip_status"
    const val FIX = "autotrip_fix"
    const val CHANGE = "autotrip_change"
    const val PICKER = "autotrip_picker"
}

/**
 * "Start trips automatically" for this vehicle: off switch, the chosen car device, what it will do
 * right now (live, re-read on resume) and a button for whatever is missing. Every permission is
 * asked here, in context, only after the user turns the feature on.
 */
@Composable
fun AutoTripCard(viewModel: AutoTripViewModel = hiltViewModel()) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = LocalActivity.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    val device = ui.device
    val status = remember(device, refresh) { AutoTripPermissions.status(context, device != null) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showBackgroundExplain by rememberSaveable { mutableStateOf(false) }

    // A permission Android no longer shows a dialog for (denied twice): open the app's settings.
    fun afterDenial(permission: String) {
        if (activity != null && !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)) {
            openAppSettings(context)
        }
    }

    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (!granted) afterDenial(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }
    var backgroundAfterPrecise by remember { mutableStateOf(false) }
    val preciseLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        refresh++
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            if (backgroundAfterPrecise) backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            afterDenial(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        backgroundAfterPrecise = false
    }
    fun requestBackground() {
        if (AutoTripPermissions.hasPreciseLocation(context)) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else {
            // Android grants "all the time" only on top of foreground location.
            backgroundAfterPrecise = true
            preciseLauncher.launch(AutoTripPermissions.preciseLocationPermissions)
        }
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (!AutoTripPermissions.hasBackgroundLocation(context)) showBackgroundExplain = true
        if (!granted) afterDenial(POST_NOTIFICATIONS_PERMISSION)
    }
    // After a device is picked: notifications (they show the trip and the "Start trip?" question),
    // then the optional "all the time" explanation.
    fun afterDeviceChosen() {
        if (!AutoTripPermissions.notificationsEnabled(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(POST_NOTIFICATIONS_PERMISSION)
        } else if (!AutoTripPermissions.hasBackgroundLocation(context)) {
            showBackgroundExplain = true
        }
    }
    var openPickerAfterGrant by remember { mutableStateOf(false) }
    val bluetoothLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        refresh++
        if (result.values.all { it }) {
            if (openPickerAfterGrant) showPicker = true
        } else {
            AutoTripPermissions.bluetoothPermissions.forEach(::afterDenial)
        }
        openPickerAfterGrant = false
    }
    fun openPicker() {
        if (AutoTripPermissions.hasBluetooth(context)) {
            showPicker = true
        } else {
            openPickerAfterGrant = true
            bluetoothLauncher.launch(AutoTripPermissions.bluetoothPermissions)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.autotrip_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = device?.let { stringResource(R.string.autotrip_car_device, it.name.ifBlank { it.address }) }
                            ?: stringResource(R.string.autotrip_off_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = device != null,
                    enabled = ui.loaded && ui.vehicleUuid.isNotBlank(),
                    onCheckedChange = { on -> if (on) openPicker() else viewModel.turnOff() },
                    modifier = Modifier.testTag(AutoTripTestTags.SWITCH),
                )
            }
            if (device != null) {
                val graceText = pluralStringResource(
                    R.plurals.autotrip_grace_minutes,
                    GRACE_MINUTES,
                    GRACE_MINUTES,
                )
                Text(
                    text = when (status) {
                        AutoTripStatus.AUTOMATIC -> stringResource(R.string.autotrip_status_automatic, graceText)
                        AutoTripStatus.ASKS_FIRST -> stringResource(R.string.autotrip_status_asks, graceText)
                        AutoTripStatus.NEEDS_BLUETOOTH_PERMISSION -> stringResource(R.string.autotrip_status_needs_bluetooth)
                        AutoTripStatus.NEEDS_PRECISE_LOCATION -> stringResource(R.string.autotrip_status_needs_location)
                        AutoTripStatus.NEEDS_NOTIFICATIONS -> stringResource(R.string.autotrip_status_needs_notifications)
                        AutoTripStatus.OFF -> ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status == AutoTripStatus.AUTOMATIC || status == AutoTripStatus.ASKS_FIRST) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.testTag(AutoTripTestTags.STATUS),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { openPicker() }, modifier = Modifier.testTag(AutoTripTestTags.CHANGE)) {
                        Text(stringResource(R.string.autotrip_action_change_device))
                    }
                    val fix: (() -> Unit)? = when (status) {
                        AutoTripStatus.NEEDS_BLUETOOTH_PERMISSION -> {
                            { bluetoothLauncher.launch(AutoTripPermissions.bluetoothPermissions) }
                        }
                        AutoTripStatus.NEEDS_PRECISE_LOCATION -> {
                            { preciseLauncher.launch(AutoTripPermissions.preciseLocationPermissions) }
                        }
                        AutoTripStatus.NEEDS_NOTIFICATIONS -> {
                            {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(POST_NOTIFICATIONS_PERMISSION)
                                } else {
                                    openAppSettings(context)
                                }
                            }
                        }
                        AutoTripStatus.ASKS_FIRST -> {
                            { showBackgroundExplain = true }
                        }
                        AutoTripStatus.AUTOMATIC, AutoTripStatus.OFF -> null
                    }
                    if (fix != null) {
                        TextButton(onClick = fix, modifier = Modifier.testTag(AutoTripTestTags.FIX)) {
                            Text(
                                if (status == AutoTripStatus.ASKS_FIRST) {
                                    backgroundOptionLabel(context)
                                } else {
                                    stringResource(R.string.autotrip_action_allow)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        val debugExtra by PairedDevices.debugExtra.collectAsState()
        val paired = remember(refresh, debugExtra) { PairedDevices.list(context) }
        AutoTripDevicePickerDialog(
            devices = paired,
            selectedAddress = device?.address,
            usedByOtherVehicle = ui.usedByOtherVehicle,
            onPick = {
                showPicker = false
                viewModel.choose(it)
                afterDeviceChosen()
            },
            onOpenBluetoothSettings = { openBluetoothSettings(context) },
            onDismiss = { showPicker = false },
        )
    }

    if (showBackgroundExplain) {
        AlertDialog(
            onDismissRequest = { showBackgroundExplain = false },
            title = { Text(stringResource(R.string.autotrip_bg_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.autotrip_bg_body,
                        device?.name?.ifBlank { device.address } ?: stringResource(R.string.autotrip_your_car),
                        backgroundOptionLabel(context),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackgroundExplain = false
                    requestBackground()
                }) { Text(backgroundOptionLabel(context)) }
            },
            dismissButton = {
                TextButton(onClick = { showBackgroundExplain = false }) {
                    Text(stringResource(R.string.autotrip_bg_ask_each_time))
                }
            },
        )
    }
}

/** Grace period in whole minutes, as shown to the user. */
private val GRACE_MINUTES: Int = (AutoTripMachine.DEFAULT_GRACE_MILLIS / 60_000L).toInt()

/** Android's own label for the "all the time" choice (localized by the system on Android 11+). */
@Composable
private fun backgroundOptionLabel(context: Context): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.packageManager.backgroundPermissionOptionLabel.toString()
            .ifBlank { stringResource(R.string.autotrip_action_allow_all_the_time) }
    } else {
        stringResource(R.string.autotrip_action_allow_all_the_time)
    }

@Composable
private fun AutoTripDevicePickerDialog(
    devices: List<PairedDevice>,
    selectedAddress: String?,
    usedByOtherVehicle: Map<String, String>,
    onPick: (PairedDevice) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.autotrip_picker_title)) },
        text = {
            if (devices.isEmpty()) {
                Text(stringResource(R.string.autotrip_picker_empty))
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp).testTag(AutoTripTestTags.PICKER)) {
                    items(devices, key = { it.address }) { device ->
                        val usedBy = usedByOtherVehicle[device.address]
                        val selected = selectedAddress?.let(AutoTripMachine::normalizeAddress) == device.address
                        ListItem(
                            headlineContent = { Text(device.name) },
                            supportingContent = when {
                                usedBy != null -> {
                                    { Text(stringResource(R.string.autotrip_picker_used_by, usedBy)) }
                                }
                                device.isCarAudio -> {
                                    { Text(stringResource(R.string.autotrip_picker_car_audio)) }
                                }
                                else -> null
                            },
                            leadingContent = { Icon(Icons.Filled.Bluetooth, contentDescription = null) },
                            trailingContent = if (selected) {
                                { Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else {
                                null
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { onPick(device) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenBluetoothSettings) { Text(stringResource(R.string.autotrip_picker_open_settings)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

private fun openBluetoothSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openAppSettings(context)
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
