package com.fearmikey.garage.ui.trip

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.trip.TripDates
import com.fearmikey.garage.data.trip.TripDeduction
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.ui.components.GarageDatePickerDialog
import com.fearmikey.garage.ui.components.moneyPrefix
import com.fearmikey.garage.ui.components.moneySuffix
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.fromUtcDatePickerMillis
import com.fearmikey.garage.ui.util.label
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import com.fearmikey.garage.ui.util.saveIfChanged
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.util.toMoneyInputText
import com.fearmikey.garage.ui.util.toUtcDatePickerMillis
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Log Trip / Edit Trip. [justRecorded] is the trip "Stop & Save" just saved: it is already in the
 * list, so the dismiss button reads "Keep" (not "Cancel", which suggested nothing was saved) and
 * "Discard trip" deletes it after a confirmation (persona finding E15).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTripDialog(
    initialTrip: TripRecord? = null,
    defaultRate: Double,
    currencySymbol: String,
    unitSystem: UnitSystem,
    onDismiss: () -> Unit,
    onSave: (TripRecord) -> Unit,
    defaultCategory: TripCategory = TripCategory.BUSINESS,
    justRecorded: Boolean = false,
    onDiscard: (TripRecord) -> Unit = {},
) {
    val distanceUnit = unitSystem.distanceUnit
    var category by remember { mutableStateOf(initialTrip?.category ?: defaultCategory) }
    // Stored in miles and per mile (DECISIONS.md D7); shown and typed in the user's unit.
    var distance by remember {
        mutableStateOf(initialTrip?.let { TripUnits.distanceInputText(TripUnits.miles(it, unitSystem), unitSystem) } ?: "")
    }
    // New trips start from the user's configured default rate (Settings > Mileage reimbursement rate),
    // which is already per displayed unit.
    var rate by remember {
        mutableStateOf(
            initialTrip?.let { TripUnits.rateInputText(TripUnits.ratePerMile(it, unitSystem), unitSystem) }
                ?: defaultRate.toString()
        )
    }
    // Tolls and parking (money, blank = none), counted in a deductible trip's amount like Garage Server.
    var tolls by remember { mutableStateOf(tripExpenseInputText(initialTrip?.tollExpense)) }
    var parking by remember { mutableStateOf(tripExpenseInputText(initialTrip?.parkingExpense)) }
    var notes by remember { mutableStateOf(initialTrip?.notes ?: "") }
    var categoryDropdownExpanded by remember { mutableStateOf(false) }

    // Date and optional time (E14): forgotten trips can be backdated. A new trip starts now; an
    // edit shows its stored day and time (none for a day-only trip).
    val zone = remember { ZoneId.systemDefault() }
    val openedAt = remember { System.currentTimeMillis() }
    var date by rememberSaveable { mutableStateOf(TripDates.localDate(initialTrip?.startDate ?: openedAt, zone)) }
    var time by rememberSaveable {
        mutableStateOf(TripDates.localTime(initialTrip?.startDate ?: openedAt, zone)?.withSecond(0)?.withNano(0))
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = TripDates.startMillis(date, null, zone).toUtcDatePickerMillis(),
        )
        GarageDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { utc ->
                        val picked = TripDates.localDate(utc.fromUtcDatePickerMillis(), zone)
                        // A new trip's prefilled "now" means nothing on another day: drop it, the
                        // user can add the real time.
                        if ((initialTrip == null) && (picked != date)) time = null
                        date = picked
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initial = time ?: LocalTime.now(zone)
        val timePickerState = rememberTimePickerState(
            initialHour = initial.hour,
            initialMinute = initial.minute,
            is24Hour = DateFormat.is24HourFormat(context),
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    time = LocalTime.of(timePickerState.hour, timePickerState.minute)
                    showTimePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
            text = { TimePicker(state = timePickerState) },
        )
    }

    if (confirmDiscard && (initialTrip != null)) {
        val whenText = tripWhenText(initialTrip.startDate, context)
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.trip_discard_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.trip_discard_confirm_text,
                        TripUnits.formatDistance(TripUnits.miles(initialTrip, unitSystem), unitSystem),
                        whenText,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onDiscard(initialTrip)
                }) { Text(stringResource(R.string.trip_discard), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initialTrip == null) R.string.trip_log_title else R.string.trip_edit_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                ExposedDropdownMenuBox(
                    expanded = categoryDropdownExpanded,
                    onExpandedChange = { categoryDropdownExpanded = it },
                ) {
                    OutlinedTextField(
                        value = category.label(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.mods_category_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                        modifier = Modifier.menuAnchor(
                            type = androidx.compose.material3.ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                            enabled = true
                        ).fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = categoryDropdownExpanded,
                        onDismissRequest = { categoryDropdownExpanded = false }
                    ) {
                        TripCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label()) },
                                onClick = {
                                    category = cat
                                    categoryDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Stacked, not side by side: "Dec 23, 2026" and "10:12 AM" were cut off at 360 dp.
                PickerField(
                    value = TripDates.startMillis(date, null, zone).toDisplayDate(),
                    label = stringResource(R.string.trip_date),
                    onClick = { showDatePicker = true },
                    trailing = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.trip_date))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                PickerField(
                    value = time?.let { tripTimeText(TripDates.startMillis(date, it, zone), context) }.orEmpty(),
                    label = stringResource(R.string.trip_time_optional),
                    onClick = { showTimePicker = true },
                    trailing = if (time != null) {
                        {
                            IconButton(onClick = { time = null }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.trip_time_clear))
                            }
                        }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )

                OutlinedTextField(
                    value = distance,
                    onValueChange = { distance = it },
                    label = { Text(stringResource(R.string.trip_distance, distanceUnit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                // Only deductible categories have a rate to enter (E6); a hidden field keeps its value.
                if (TripDeduction.isDeductible(category)) {
                    OutlinedTextField(
                        value = rate,
                        onValueChange = { rate = it },
                        label = { Text(stringResource(R.string.trip_rate, currencySymbol, distanceUnit)) },
                        prefix = moneyPrefix(currencySymbol),
                        suffix = moneySuffix(currencySymbol),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.trip_not_deductible_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                OutlinedTextField(
                    value = tolls,
                    onValueChange = { tolls = it },
                    label = { Text(stringResource(R.string.trip_tolls_optional)) },
                    prefix = moneyPrefix(currencySymbol),
                    suffix = moneySuffix(currencySymbol),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = parking,
                    onValueChange = { parking = it },
                    label = { Text(stringResource(R.string.trip_parking_optional)) },
                    prefix = moneyPrefix(currencySymbol),
                    suffix = moneySuffix(currencySymbol),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.trip_notes)) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                if (justRecorded && (initialTrip != null)) {
                    TextButton(
                        onClick = { confirmDiscard = true },
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(stringResource(R.string.trip_discard), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val (start, end) = TripDates.dialogTimes(initialTrip, date, time, zone)
                val trip = tripFromDialog(
                    initial = initialTrip,
                    category = category,
                    distanceText = distance,
                    rateText = rate,
                    notes = notes,
                    tollsText = tolls,
                    parkingText = parking,
                    unitSystem = unitSystem,
                    startMs = start,
                    endMs = end,
                )
                // An untouched edit isn't saved: it would bump updatedAt and queue a sync.
                saveIfChanged(initialTrip, trip, { it.copy(uuid = "", updatedAt = 0) }, onSave, onDismiss)
            }) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (justRecorded) R.string.trip_keep else R.string.common_cancel))
            }
        }
    )
}

/** A read-only field that opens a picker when tapped anywhere on it. */
@Composable
private fun PickerField(
    value: String,
    label: String,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label, maxLines = 1) },
            trailingIcon = trailing,
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false },
        )
        // Leaves the trailing icon (clear button) tappable.
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(end = if (trailing != null) 48.dp else 0.dp)
                .clickable(onClick = onClick)
        )
    }
}

/** "3:12 PM" / "15:12" in the user's clock format. */
internal fun tripTimeText(millis: Long, context: android.content.Context): String =
    DateFormat.getTimeFormat(context).format(java.util.Date(millis))

/** "Dec 23, 2026" or "Dec 23, 2026 · 3:12 PM" for a trip with a time. */
internal fun tripWhenText(startMillis: Long, context: android.content.Context): String {
    val day = startMillis.toDisplayDate()
    return if (TripDates.localTime(startMillis) == null) day else "$day · ${tripTimeText(startMillis, context)}"
}

/**
 * The trip the dialog saves: distance and rate typed in [unitSystem]'s distance unit, stored in
 * canonical miles and per mile ([TripUnits.withCanonical]), starting at [startMs] and ending at
 * [endMs] (TripDates.dialogTimes). An edit keeps every field the dialog doesn't show (sync uuid,
 * start odometer, reimbursed flag), and an untouched distance, rate, tolls or parking field keeps
 * its stored value exactly. Unparseable or negative numbers save as 0, as before; blank tolls or
 * parking are 0. A null [tollsText] / [parkingText] keeps the stored value (callers without the
 * fields).
 */
internal fun tripFromDialog(
    initial: TripRecord?,
    category: TripCategory,
    distanceText: String,
    rateText: String,
    notes: String,
    unitSystem: UnitSystem,
    startMs: Long,
    endMs: Long = startMs,
    tollsText: String? = null,
    parkingText: String? = null,
): TripRecord {
    val miles = TripUnits.milesFromInput(distanceText, unitSystem, initial?.let { TripUnits.miles(it, unitSystem) }) ?: 0.0
    val ratePerMile = TripUnits.ratePerMileFromInput(rateText, unitSystem, initial?.let { TripUnits.ratePerMile(it, unitSystem) }) ?: 0.0
    val base = initial ?: TripRecord(
        vehicleId = 0, // Assigned by the ViewModel
        startDate = startMs,
        endDate = endMs,
        startOdometer = 0.0,
        endOdometer = 0.0,
        calculatedDistance = 0.0,
        category = category,
        reimbursementRate = 0.0,
        tollExpense = 0.0,
        parkingExpense = 0.0,
        notes = notes,
        isReimbursed = false,
    )
    val tolls = tollsText?.let { tripExpenseFromInput(it, initial?.tollExpense) } ?: base.tollExpense
    val parking = parkingText?.let { tripExpenseFromInput(it, initial?.parkingExpense) } ?: base.parkingExpense
    return TripUnits.withCanonical(
        base.copy(
            category = category, notes = notes, startDate = startMs, endDate = endMs,
            tollExpense = tolls, parkingExpense = parking,
        ),
        miles,
        ratePerMile,
    )
}

/**
 * Text the Tolls / Parking fields show for a stored amount: blank for none (0 or a new trip),
 * otherwise two decimals in the app language like the other money fields ([toMoneyInputText]).
 */
internal fun tripExpenseInputText(stored: Double?): String =
    if ((stored == null) || (stored == 0.0)) "" else stored.toMoneyInputText()

/**
 * Typed tolls / parking -> amount: blank is 0, "3,50" and "3.50" both read as 3.5, and unparseable
 * or negative text is 0 (like the distance and rate fields). Returns [stored] as-is while the text is
 * still what [tripExpenseInputText] showed for it, so an untouched field never changes the row.
 */
internal fun tripExpenseFromInput(text: String, stored: Double?): Double {
    if ((stored != null) && (text == tripExpenseInputText(stored))) return stored
    if (text.isBlank()) return 0.0
    return text.parseToDoubleOrNull()?.takeIf { it.isFinite() && (it >= 0.0) } ?: 0.0
}
