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
    /** The vehicle's dated readings, so a lower entry names the reading it is below (same rule as the forms). */
    readingsViewModel: OdometerReadingsViewModel = hiltViewModel(),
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
    val readingsFlow = remember(selectedVehicle.id) { readingsViewModel.readingsFor(selectedVehicle.id) }
    val readings by readingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    // This dialog records the odometer right now, so same-day readings count as earlier ones.
    val odometerConflict = canonicalInput?.let { miles ->
        OdometerReadings.findConflict(
            newMiles = miles,
            date = selectedDate,
            readings = readings,
            initialMileage = selectedVehicle.initialMileage,
            currentReading = true,
        )
    }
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

    if (showLowerConfirm && odometerConflict != null && canonicalInput != null) {
        OdometerConflictDialog(
            conflict = odometerConflict,
            newMiles = canonicalInput,
            unitSystem = unitSystem,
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
                    supportingText = odometerConflict?.let { conflict ->
                        { OdometerConflictHint(conflict, unitSystem) }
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
                onClick = { if (odometerConflict != null) showLowerConfirm = true else save() },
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

/**
 * Inline note under a reading that doesn't fit the vehicle's other readings by date (issue #118).
 * Neutral wording and color: an older receipt or a typo fix is often right, so this only names the
 * reading it is compared with.
 */
@Composable
internal fun OdometerConflictHint(conflict: OdometerConflict, unitSystem: UnitSystem) {
    val other = UnitConverter.formatDistance(conflict.otherMiles, unitSystem)
    val text = when (conflict) {
        is OdometerConflict.EarlierHigher ->
            stringResource(R.string.odo_check_earlier_hint, other, conflict.otherDate.toDisplayDate())
        is OdometerConflict.LaterLower ->
            stringResource(R.string.odo_check_later_hint, other, conflict.otherDate.toDisplayDate())
        is OdometerConflict.BelowInitial -> stringResource(R.string.odo_check_initial_hint, other)
    }
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * Asks before saving a reading of [newMiles] that doesn't fit the vehicle's other readings by
 * date; Save calls [onConfirm], Cancel returns to the form with its input intact. Same title and
 * buttons in the maintenance, fuel and odometer forms.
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
    val message = when (conflict) {
        is OdometerConflict.EarlierHigher -> stringResource(
            R.string.odo_check_earlier_message, newReading, other, conflict.otherDate.toDisplayDate(),
        )
        is OdometerConflict.LaterLower -> stringResource(
            R.string.odo_check_later_message, newReading, other, conflict.otherDate.toDisplayDate(),
        )
        is OdometerConflict.BelowInitial -> stringResource(R.string.odo_check_initial_message, newReading, other)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.odo_check_title)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}
