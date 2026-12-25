package com.fearmikey.garage.ui.vehicle

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.R
import com.fearmikey.garage.data.inspection.InspectionDraft
import com.fearmikey.garage.data.inspection.InspectionInterval
import com.fearmikey.garage.data.inspection.InspectionRecords
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import com.fearmikey.garage.obd.ObdOdometer
import com.fearmikey.garage.obd.OdometerReadResult
import com.fearmikey.garage.ui.components.DiscardChangesDialog
import com.fearmikey.garage.ui.components.DiscardGuardBackHandler
import com.fearmikey.garage.ui.components.GarageDatePickerDialog
import com.fearmikey.garage.ui.components.OdometerConflictDialog
import com.fearmikey.garage.ui.components.OdometerConflictHint
import com.fearmikey.garage.ui.components.OdometerReadings
import com.fearmikey.garage.ui.components.discardGuardSheetProperties
import com.fearmikey.garage.ui.components.moneyPrefix
import com.fearmikey.garage.ui.components.moneySuffix
import com.fearmikey.garage.ui.components.rememberDiscardGuardedSheetState
import com.fearmikey.garage.ui.maintenance.ATTACHMENT_PICKER_TYPES
import com.fearmikey.garage.ui.maintenance.MaintenanceAttachmentChips
import com.fearmikey.garage.ui.maintenance.MaintenanceAttachmentsEditor
import com.fearmikey.garage.ui.obd.ObdOdometerReadRow
import com.fearmikey.garage.ui.obd.ObdOdometerViewModel
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.ThousandsSeparatorVisualTransformation
import com.fearmikey.garage.ui.util.formatMoney
import com.fearmikey.garage.ui.util.fromUtcDatePickerMillis
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import com.fearmikey.garage.ui.util.parseToIntOrNull
import com.fearmikey.garage.ui.util.sanitizeMileageInput
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.util.toUtcDatePickerMillis
import java.io.File
import java.time.LocalDate

/*
 * Documents › Inspection: the current certificate, "Inspection done" and the history of earlier
 * inspections (Garage Server #53, docs/INSPECTION-DESIGN.md option C). Each inspection is a timeline
 * record; the data rules live in data/inspection/Inspections.kt.
 */

/** Opens the "Inspection done" sheet, or the "Add a past inspection" one ([pastOnly]). */
internal data class InspectionSheetRequest(val pastOnly: Boolean)

/**
 * The inspection card's lower part: Certificate, the "Inspection done" button and History. Rows open
 * the timeline record editor ([onOpenRecord]) so a certificate can be attached or a value corrected.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InspectionRecordsSection(
    record: VehicleRegistrationInsurance?,
    inspections: List<MaintenanceRecord>,
    currencySymbol: String,
    unitSystem: com.fearmikey.garage.ui.util.UnitSystem,
    fileProvider: (String) -> File,
    onInspectionDone: (InspectionSheetRequest) -> Unit,
    onOpenRecord: (MaintenanceRecord) -> Unit,
) {
    val current = InspectionRecords.current(inspections, record?.inspectionDate)
    val history = inspections.filter { it !== current }

    if (current != null || record?.inspectionDate != null) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.insp_certificate),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val files = current?.attachments.orEmpty().filter { fileProvider(it.filename).exists() }
        if (current != null && files.isNotEmpty()) {
            MaintenanceAttachmentChips(attachments = current.attachments, fileProvider = fileProvider, forDocuments = true)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.insp_no_certificate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                // Attach to the current record, or back-fill one for the saved inspection date.
                TextButton(onClick = { if (current != null) onOpenRecord(current) else onInspectionDone(InspectionSheetRequest(pastOnly = true)) }) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.insp_attach_certificate))
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))
    FilledTonalButton(
        onClick = { onInspectionDone(InspectionSheetRequest(pastOnly = false)) },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.insp_done_button))
    }

    Spacer(modifier = Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.insp_history),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { onInspectionDone(InspectionSheetRequest(pastOnly = true)) }) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.insp_add_past))
        }
    }
    if (history.isEmpty()) {
        Text(
            text = stringResource(R.string.insp_history_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            history.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenRecord(item) },
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = listOf(item.date.toDisplayDate(), item.description.trim()).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        val meta = listOfNotNull(
                            item.mileage.takeIf { it > 0 }?.let { UnitConverter.formatDistance(it, unitSystem) },
                            item.cost.takeIf { it > 0 }?.let { formatMoney(it, currencySymbol) },
                        )
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (item.attachments.isNotEmpty()) {
                            MaintenanceAttachmentChips(attachments = item.attachments, fileProvider = fileProvider, forDocuments = true)
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Inspection done" (or "Add a past inspection" when [pastOnly]): date, odometer (prefilled, with
 * "Read from OBD" when an adapter is saved), outcome, result, cost, notes, certificate files, and the
 * computed next due date with 1-4 year chips and a date picker. Nothing is saved before Save, and the
 * new due date is always on screen.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun InspectionDoneSheet(
    vehicleId: Long,
    pastOnly: Boolean,
    record: VehicleRegistrationInsurance?,
    inspections: List<MaintenanceRecord>,
    odometer: InspectionOdometer,
    currencySymbol: String,
    fileProvider: (String) -> File,
    onDismiss: () -> Unit,
    onSave: (InspectionDraft, List<Uri>) -> Unit,
    obdViewModel: ObdOdometerViewModel = hiltViewModel(),
) {
    val unitSystem = odometer.unitSystem
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isFormDirty: () -> Boolean = { false }
    val sheetState = rememberDiscardGuardedSheetState(
        isDirty = { isFormDirty() },
        onDismissBlocked = { showDiscardDialog = true },
    )

    val today = remember { InspectionRecords.startOfDay(LocalDate.now()) }
    var date by remember { mutableLongStateOf(if (pastOnly) record?.inspectionDate ?: today else today) }
    val prefillMiles = if (pastOnly) null else odometer.latestMileage
    var mileage by remember { mutableStateOf(prefillMiles?.let { UnitConverter.displayDistanceValue(it, unitSystem).toString() }.orEmpty()) }
    val passedText = stringResource(R.string.insp_outcome_passed)
    val failedText = stringResource(R.string.insp_outcome_failed)
    var passed by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf(if (pastOnly) record?.inspectionResult ?: passedText else passedText) }
    var cost by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var pickedFiles by remember { mutableStateOf(emptyList<Uri>()) }

    val oldExpiration = record?.inspectionExpiration?.let { InspectionRecords.localDay(it) }
    val guess = remember(inspections, record) {
        InspectionInterval.infer(
            inspections.map { InspectionRecords.localDay(it.date) },
            record?.inspectionDate?.let { InspectionRecords.localDay(it) },
            oldExpiration,
        )
    }
    var years by remember { mutableIntStateOf(guess.years) }
    // A due date picked by hand wins until the date or the interval changes again.
    var dueOverride by remember { mutableStateOf<Long?>(null) }
    val computedDue = InspectionRecords.startOfDay(InspectionInterval.next(InspectionRecords.localDay(date), years, oldExpiration))
    val due = dueOverride ?: computedDue

    var showDatePicker by remember { mutableStateOf(false) }
    var showDuePicker by remember { mutableStateOf(false) }
    var showConflictConfirm by remember { mutableStateOf(false) }

    val formFields = listOf(date, mileage, passed, result, cost, notes, years, dueOverride)
    val openedWith = remember { formFields }
    isFormDirty = { (formFields != openedWith) || pickedFiles.isNotEmpty() }

    // OBD2 odometer (issue #113 phase 4), as in the Update odometer dialog: a reading only prefills the field.
    val obdAdapter by obdViewModel.savedAdapter.collectAsStateWithLifecycle()
    val obdState by obdViewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(vehicleId) { obdViewModel.onVehicleSelected(vehicleId) }
    DisposableEffect(obdViewModel) { onDispose { obdViewModel.reset() } }
    val obdKm = ((obdState as? ObdOdometerViewModel.State.Done)?.result as? OdometerReadResult.Success)?.km
    LaunchedEffect(obdKm) { if (obdKm != null) mileage = ObdOdometer.displayValue(obdKm, unitSystem).toString() }

    val miles = mileage.parseToIntOrNull()?.takeIf { it > 0 }?.let { UnitConverter.canonicalMilesFromInput(it, unitSystem, prefillMiles) }
    val conflict = miles?.let { OdometerReadings.findConflict(it, date, odometer.readings, initialMileage = odometer.initialMileage) }
    val dueValid = pastOnly || !passed || due > date
    val canSave = miles != null && dueValid

    val save = {
        onSave(
            InspectionDraft(
                date = date,
                mileage = miles ?: 0.0,
                cost = cost.parseToDoubleOrNull()?.takeIf { it >= 0 } ?: 0.0,
                result = result.trim().ifBlank { if (passed) passedText else failedText },
                notes = notes,
                passed = passed,
                expiration = if (pastOnly || !passed) null else due,
            ),
            pickedFiles,
        )
    }

    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onDismiss()
            },
        )
    }
    if (showConflictConfirm && conflict != null && miles != null) {
        OdometerConflictDialog(
            conflict = conflict,
            newMiles = miles,
            unitSystem = unitSystem,
            onConfirm = {
                showConflictConfirm = false
                save()
            },
            onDismiss = { showConflictConfirm = false },
        )
    }

    val attachmentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) pickedFiles = (pickedFiles + uris).distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = discardGuardSheetProperties(isFormDirty()),
    ) {
        DiscardGuardBackHandler(isFormDirty()) { showDiscardDialog = true }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (pastOnly) R.string.insp_past_title else R.string.insp_done_title),
                style = MaterialTheme.typography.titleLarge,
            )
            if (pastOnly) {
                Text(
                    text = stringResource(R.string.insp_past_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = date.toDisplayDate(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.insp_date_label)) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Default.Event, contentDescription = stringResource(R.string.insp_date_label))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(modifier = Modifier.matchParentSize().clickable { showDatePicker = true })
            }

            OutlinedTextField(
                value = mileage,
                onValueChange = { mileage = sanitizeMileageInput(it) },
                label = { Text(stringResource(R.string.insp_odometer_label, unitSystem.distanceUnit)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = ThousandsSeparatorVisualTransformation(),
                singleLine = true,
                isError = mileage.isNotEmpty() && miles == null,
                supportingText = {
                    if (conflict != null) {
                        OdometerConflictHint(conflict, unitSystem)
                    } else if (prefillMiles != null) {
                        Text(stringResource(R.string.insp_odometer_hint))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (obdAdapter != null || obdState is ObdOdometerViewModel.State.Done) {
                ObdOdometerReadRow(
                    state = obdState,
                    showButton = obdAdapter != null,
                    needsBluetooth = obdAdapter?.type?.requiresBluetooth == true,
                    unitSystem = unitSystem,
                    vehicleVin = odometer.vehicleVin,
                    onRead = obdViewModel::read,
                    onPermissionDenied = obdViewModel::onPermissionDenied,
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = passed,
                    onClick = {
                        if (!passed && result.trim() == failedText) result = passedText
                        passed = true
                    },
                    label = { Text(passedText) },
                )
                FilterChip(
                    selected = !passed,
                    onClick = {
                        if (passed && result.trim() == passedText) result = failedText
                        passed = false
                    },
                    label = { Text(failedText) },
                )
            }

            OutlinedTextField(
                value = result,
                onValueChange = { result = it },
                label = { Text(stringResource(R.string.insp_result_label)) },
                supportingText = { Text(stringResource(R.string.insp_result_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = cost,
                onValueChange = { value -> cost = value.filter { it.isDigit() || it == '.' || it == ',' } },
                label = { Text(stringResource(R.string.common_cost_optional)) },
                prefix = moneyPrefix(currencySymbol),
                suffix = moneySuffix(currencySymbol),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.common_notes)) },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            MaintenanceAttachmentsEditor(
                kept = emptyList(),
                picked = pickedFiles,
                fileProvider = fileProvider,
                onPickFiles = { attachmentPicker.launch(ATTACHMENT_PICKER_TYPES) },
                onRemoveKept = {},
                onRemovePicked = { uri -> pickedFiles = pickedFiles - uri },
                forDocuments = true,
            )

            if (!pastOnly) {
                Text(stringResource(R.string.insp_next_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (record?.inspectionDate != null || record?.inspectionExpiration != null) {
                    Text(
                        text = stringResource(
                            R.string.insp_current_dates,
                            record?.inspectionDate?.toDisplayDate() ?: "–",
                            record?.inspectionExpiration?.toDisplayDate() ?: "–",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (passed) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (InspectionInterval.CHOICES + guess.years).distinct().sorted().forEach { option ->
                            FilterChip(
                                selected = years == option && dueOverride == null,
                                onClick = {
                                    years = option
                                    dueOverride = null
                                },
                                label = { Text(pluralStringResource(R.plurals.insp_every_years, option, option)) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            when (guess.source) {
                                InspectionInterval.Source.RECORDS -> R.string.insp_source_records
                                InspectionInterval.Source.SECTION -> R.string.insp_source_section
                                InspectionInterval.Source.DEFAULT -> R.string.insp_source_default
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.insp_next_due, due.toDisplayDate()),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                if (dueOverride == null) {
                                    Text(
                                        text = pluralStringResource(R.plurals.insp_every_years, years, years) + " · " + stringResource(
                                            if (oldExpiration != null && InspectionInterval.isMonthEnd(oldExpiration)) R.string.insp_due_month_end else R.string.insp_due_from_date,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                            IconButton(onClick = { showDuePicker = true }) {
                                Icon(Icons.Default.Event, contentDescription = stringResource(R.string.insp_pick_due), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                } else {
                    val oldDue = record?.inspectionExpiration
                    Text(
                        text = if (oldDue != null) stringResource(R.string.insp_failed_note, oldDue.toDisplayDate()) else stringResource(R.string.insp_failed_note_no_date),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = { if (conflict != null) showConflictConfirm = true else save() },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.insp_save)) }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.toUtcDatePickerMillis())
        GarageDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        date = it.fromUtcDatePickerMillis()
                        dueOverride = null
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(state = state) }
    }
    if (showDuePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = due.toUtcDatePickerMillis())
        GarageDatePickerDialog(
            onDismissRequest = { showDuePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { dueOverride = it.fromUtcDatePickerMillis() }
                    showDuePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDuePicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(state = state) }
    }
}
