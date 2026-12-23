package com.fearmikey.garage.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.obd.ObdOdometer
import com.fearmikey.garage.obd.OdometerReadResult
import com.fearmikey.garage.ui.obd.ObdOdometerReadRow
import com.fearmikey.garage.ui.obd.ObdOdometerViewModel
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.parseToIntOrNull
import com.fearmikey.garage.ui.util.sanitizeMileageInput
import com.fearmikey.garage.ui.util.toDisplayDate
import kotlinx.coroutines.flow.Flow

private fun Vehicle.displayName(): String =
    listOfNotNull(year?.toString(), make, model).joinToString(" ").ifBlank { vin }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateOdometerDialog(
    vehicles: List<Vehicle>,
    initialVehicleId: Long?,
    getLatestMileageFlow: (vehicleId: Long) -> Flow<Double?>,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
    onSave: (vehicleId: Long, canonicalMileage: Double, date: Long, notes: String) -> Unit,
    /** "Read from OBD" (issue #113 phase 4): offered when an OBD2 adapter is saved. */
    obdViewModel: ObdOdometerViewModel = hiltViewModel(),
) {
    if (vehicles.isEmpty()) return

    var selectedVehicle by remember(initialVehicleId, vehicles) {
        mutableStateOf(vehicles.find { it.id == initialVehicleId } ?: vehicles.first())
    }

    val latestMileageFlow = remember(selectedVehicle.id) { getLatestMileageFlow(selectedVehicle.id) }
    val latestReading by latestMileageFlow.collectAsStateWithLifecycle(initialValue = null)
    // Falls back to the vehicle's initial mileage while nothing has been logged yet.
    val currentMileage = OdometerReadings.knownMileage(latestReading, selectedVehicle.initialMileage)

    val displayCurrentMileage = currentMileage?.let {
        UnitConverter.displayDistanceValue(it, unitSystem)
    }

    var mileageInput by remember(selectedVehicle.id, displayCurrentMileage) {
        mutableStateOf(displayCurrentMileage?.toString().orEmpty())
    }

    // OBD2 odometer: never saved by itself; a reading only prefills the field for the user to check.
    val obdAdapter by obdViewModel.savedAdapter.collectAsStateWithLifecycle()
    val obdState by obdViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(selectedVehicle.id) { obdViewModel.onVehicleSelected(selectedVehicle.id) }
    DisposableEffect(obdViewModel) { onDispose { obdViewModel.reset() } }
    val obdKm = ((obdState as? ObdOdometerViewModel.State.Done)?.result as? OdometerReadResult.Success)?.km
    // Keyed on the current reading too: the field is re-created when it loads, so prefill again after that.
    LaunchedEffect(obdKm, displayCurrentMileage) {
        if (obdKm != null) mileageInput = ObdOdometer.displayValue(obdKm, unitSystem).toString()
    }

    var notesInput by remember { mutableStateOf("") }
    var selectedDate by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val numericInput = mileageInput.parseToIntOrNull()
    val canSave = (numericInput != null) && (numericInput > 0)
    val canonicalInput = numericInput?.let { UnitConverter.canonicalMilesFromInput(it, unitSystem) }
    val isBelowLatest = canonicalInput != null && OdometerReadings.isBelowLatest(canonicalInput, currentMileage)
    var showLowerConfirm by remember { mutableStateOf(false) }

    val save = {
        val input = mileageInput.parseToIntOrNull() ?: 0
        val canonicalMileage = UnitConverter.canonicalMilesFromInput(input, unitSystem)
        onSave(
            selectedVehicle.id,
            canonicalMileage,
            selectedDate,
            // Stays English: LubeLoggerMapper uses this exact text to recognise odometer check-ins.
            notesInput.ifBlank { "Odometer check-in" },
        )
    }

    if (showLowerConfirm && currentMileage != null && canonicalInput != null) {
        LowerOdometerConfirmDialog(
            newReading = UnitConverter.formatDistance(canonicalInput, unitSystem),
            latestReading = UnitConverter.formatDistance(currentMileage, unitSystem),
            onConfirm = {
                showLowerConfirm = false
                save()
            },
            onDismiss = { showLowerConfirm = false },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_update_odometer_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (vehicles.size > 1) {
                    var vehicleDropdownExpanded by remember { mutableStateOf(false) }
                    
                    ExposedDropdownMenuBox(
                        expanded = vehicleDropdownExpanded,
                        onExpandedChange = { vehicleDropdownExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedVehicle.displayName(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.odo_vehicle)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = vehicleDropdownExpanded)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = vehicleDropdownExpanded,
                            onDismissRequest = { vehicleDropdownExpanded = false },
                        ) {
                            vehicles.forEach { vehicle ->
                                DropdownMenuItem(
                                    text = { Text(vehicle.displayName()) },
                                    onClick = {
                                        selectedVehicle = vehicle
                                        vehicleDropdownExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                currentMileage?.let { miles ->
                    Text(
                        text = stringResource(R.string.odo_current, UnitConverter.formatDistance(miles, unitSystem)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = mileageInput,
                    onValueChange = { mileageInput = sanitizeMileageInput(it) },
                    label = { Text(stringResource(R.string.odo_new_reading, unitSystem.distanceUnit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    visualTransformation = com.fearmikey.garage.ui.util.ThousandsSeparatorVisualTransformation(),
                    singleLine = true,
                    supportingText = currentMileage?.takeIf { isBelowLatest }?.let { latest ->
                        { LowerOdometerHint(UnitConverter.formatDistance(latest, unitSystem)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (obdAdapter != null || obdState is ObdOdometerViewModel.State.Done) {
                    Spacer(modifier = Modifier.height(4.dp))
                    ObdOdometerReadRow(
                        state = obdState,
                        showButton = obdAdapter != null,
                        needsBluetooth = obdAdapter?.type?.requiresBluetooth == true,
                        unitSystem = unitSystem,
                        vehicleVin = selectedVehicle.vin,
                        onRead = obdViewModel::read,
                        onPermissionDenied = obdViewModel::onPermissionDenied,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it },
                    label = { Text(stringResource(R.string.odo_notes_optional)) },
                    placeholder = { Text(stringResource(R.string.odo_notes_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.dup_date, selectedDate.toDisplayDate()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (isBelowLatest) showLowerConfirm = true else save() },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}

/** Inline note under a reading lower than the vehicle's latest one ([latestReading] is formatted). */
@Composable
internal fun LowerOdometerHint(latestReading: String) {
    Text(
        stringResource(R.string.odo_lower_hint, latestReading),
        color = MaterialTheme.colorScheme.error,
    )
}

/** Asks before saving a reading lower than the latest one; the user may still save it (e.g. a typo fix or an old receipt). */
@Composable
internal fun LowerOdometerConfirmDialog(
    newReading: String,
    latestReading: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    OdometerSaveAnywayDialog(
        title = stringResource(R.string.odo_lower_title),
        message = stringResource(R.string.odo_lower_message, newReading, latestReading),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun OdometerSaveAnywayDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.vehicle_save_anyway)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

/** Inline note under a reading that doesn't fit the vehicle's other readings by date (issue #118). */
@Composable
internal fun OdometerConflictHint(conflict: OdometerConflict, unitSystem: UnitSystem) {
    val other = UnitConverter.formatDistance(conflict.otherMiles, unitSystem)
    val text = when (conflict) {
        is OdometerConflict.EarlierHigher ->
            stringResource(R.string.odo_earlier_higher_hint, other, conflict.otherDate.toDisplayDate())
        is OdometerConflict.LaterLower ->
            stringResource(R.string.odo_later_lower_hint, other, conflict.otherDate.toDisplayDate())
        is OdometerConflict.BelowLatest -> stringResource(R.string.odo_lower_hint, other)
    }
    Text(text, color = MaterialTheme.colorScheme.error)
}

/**
 * Asks before saving a reading of [newMiles] that doesn't fit the vehicle's other readings by
 * date; "Save anyway" calls [onConfirm], Cancel returns to the form with its input intact.
 */
@Composable
internal fun OdometerConflictDialog(
    conflict: OdometerConflict,
    newMiles: Double,
    unitSystem: UnitSystem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val newReading = UnitConverter.formatDistance(newMiles, unitSystem)
    val other = UnitConverter.formatDistance(conflict.otherMiles, unitSystem)
    when (conflict) {
        is OdometerConflict.BelowLatest ->
            LowerOdometerConfirmDialog(newReading, other, onConfirm, onDismiss)
        is OdometerConflict.EarlierHigher -> OdometerSaveAnywayDialog(
            title = stringResource(R.string.odo_order_title),
            message = stringResource(
                R.string.odo_earlier_higher_message, newReading, other, conflict.otherDate.toDisplayDate(),
            ),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
        is OdometerConflict.LaterLower -> OdometerSaveAnywayDialog(
            title = stringResource(R.string.odo_order_title),
            message = stringResource(
                R.string.odo_later_lower_message, newReading, other, conflict.otherDate.toDisplayDate(),
            ),
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}
