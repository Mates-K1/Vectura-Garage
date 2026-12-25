package com.fearmikey.garage.ui.trip

import com.fearmikey.garage.ui.util.formatMoney
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R
import com.fearmikey.garage.ui.util.label
import com.fearmikey.garage.ui.util.toDisplayDate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import android.widget.Toast
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import com.fearmikey.garage.notification.POST_NOTIFICATIONS_PERMISSION
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.fearmikey.garage.service.TripTrackingService
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.trip.TripDates
import com.fearmikey.garage.data.trip.TripDeduction
import com.fearmikey.garage.data.trip.TripUnits
import kotlinx.coroutines.launch
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.components.EmptyState

@Composable
fun TripLoggerScreen(
    onOpenReport: () -> Unit = {},
    viewModel: TripViewModel = hiltViewModel(),
) {
    val trips by viewModel.trips.collectAsStateWithLifecycle()
    val defaultRate by viewModel.defaultReimbursementRate.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val unitSystem by viewModel.unitSystem.collectAsStateWithLifecycle()
    
    val defaultCategory by viewModel.defaultCategory.collectAsStateWithLifecycle()
    val businessSummary by viewModel.businessSummary.collectAsStateWithLifecycle()

    var showAddDialog by remember { mutableStateOf(value = false) }
    var editingTrip by remember { mutableStateOf<TripRecord?>(null) }
    // The trip "Stop & Save" just saved: its dialog offers Keep / Discard trip (E15).
    var justRecordedId by remember { mutableStateOf<Long?>(null) }
    var selectedFilter by remember { mutableStateOf<TripCategory?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current

    // Delete with Undo (E16): the trip disappears at once and is only deleted for real when the
    // snackbar goes away without Undo.
    fun deleteWithUndo(trip: TripRecord) {
        viewModel.requestDelete(trip)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(
                    R.string.trip_deleted,
                    TripUnits.formatDistance(TripUnits.miles(trip, unitSystem), unitSystem),
                ),
                actionLabel = resources.getString(R.string.trip_undo),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(trip) else viewModel.commitDelete(trip)
        }
    }

    // After a GPS trip is stopped and saved, open it for editing (category, notes, etc.).
    val lastSavedGpsTrip by viewModel.lastSavedGpsTrip.collectAsStateWithLifecycle()
    LaunchedEffect(lastSavedGpsTrip) {
        val saved = lastSavedGpsTrip ?: return@LaunchedEffect
        if (saved.vehicleId == viewModel.vehicleId) {
            editingTrip = saved
            justRecordedId = saved.id
        }
        viewModel.consumeLastSavedGpsTrip()
    }

    // A trip Android cut short by stopping the app was saved (E3): say so, offer to edit it.
    val interruptedTrip by viewModel.interruptedTrip.collectAsStateWithLifecycle()
    LaunchedEffect(interruptedTrip) {
        val saved = interruptedTrip ?: return@LaunchedEffect
        if (saved.vehicleId != viewModel.vehicleId) {
            viewModel.consumeInterruptedTrip()
            return@LaunchedEffect
        }
        // Consumed only once shown: consuming first changes this effect's key and cancels it.
        val result = snackbarHostState.showSnackbar(
            message = resources.getString(
                R.string.trip_interrupted_saved,
                TripUnits.formatDistance(saved.calculatedDistance, unitSystem),
            ),
            actionLabel = resources.getString(R.string.common_edit),
            duration = SnackbarDuration.Long,
        )
        viewModel.consumeInterruptedTrip()
        if (result == SnackbarResult.ActionPerformed) editingTrip = saved
    }

    // Trips sharing a day show their time, so they can be told apart (E14).
    val tripsNeedingTime = remember(trips) { TripDates.idsNeedingTime(trips) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.trip_cd_add))
            }
        },
    ) { innerPadding ->
        if (showAddDialog || (editingTrip != null)) {
            val editing = editingTrip
            AddTripDialog(
                initialTrip = editing,
                defaultRate = defaultRate,
                currencySymbol = currency.symbol,
                unitSystem = unitSystem,
                defaultCategory = defaultCategory,
                justRecorded = (editing != null) && (editing.id == justRecordedId),
                onDismiss = {
                    showAddDialog = false
                    editingTrip = null
                    justRecordedId = null
                },
                onSave = {
                    viewModel.saveTrip(it)
                    showAddDialog = false
                    editingTrip = null
                    justRecordedId = null
                },
                onDiscard = {
                    deleteWithUndo(it)
                    editingTrip = null
                    justRecordedId = null
                },
            )
        }

        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (trips.isNotEmpty()) {
                item {
                    BusinessSummaryCard(
                        summary = businessSummary,
                        unitSystem = unitSystem,
                        currencySymbol = currency.symbol,
                        onOpenReport = onOpenReport,
                    )
                }
            }

            item {
                ActiveTripCard(viewModel = viewModel, distanceUnit = unitSystem.distanceUnit)
            }

            item {
                AutoTripCard()
            }

            if (trips.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = selectedFilter == null,
                                onClick = { selectedFilter = null },
                                label = { Text(stringResource(R.string.trend_range_all)) }
                            )
                        }
                        items(TripCategory.entries) { category ->
                            FilterChip(
                                selected = selectedFilter == category,
                                onClick = { selectedFilter = category },
                                label = { Text(category.label()) }
                            )
                        }
                    }
                }

                val filteredTrips = if (selectedFilter != null) {
                    trips.filter { it.category == selectedFilter }
                } else {
                    trips
                }

                items(filteredTrips) { trip ->
                    TripRecordCard(
                        trip = trip,
                        currencySymbol = currency.symbol,
                        unitSystem = unitSystem,
                        showTime = trip.id in tripsNeedingTime,
                        onEdit = { editingTrip = trip },
                        onDelete = { deleteWithUndo(trip) },
                    )
                }
            } else {
                item {
                    EmptyState(
                        message = stringResource(R.string.trip_empty),
                        modifier = Modifier.fillMaxWidth().padding(top = 32.dp)
                    )
                }
            }
        }
    }
}

/** Business distance and deduction this week / this month, opening the mileage report (D13). */
@Composable
private fun BusinessSummaryCard(
    summary: BusinessSummary,
    unitSystem: UnitSystem,
    currencySymbol: String,
    onOpenReport: () -> Unit,
) {
    Card(
        onClick = onOpenReport,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.trip_business_summary_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            BusinessSummaryRow(
                label = stringResource(R.string.mileage_report_period_week),
                value = businessValue(summary.weekMiles, summary.weekAmount, unitSystem, currencySymbol),
            )
            BusinessSummaryRow(
                label = stringResource(R.string.mileage_report_period_month),
                value = businessValue(summary.monthMiles, summary.monthAmount, unitSystem, currencySymbol),
            )
            TextButton(onClick = onOpenReport, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Filled.Summarize, contentDescription = null)
                Text(stringResource(R.string.trip_open_mileage_report), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun BusinessSummaryRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

private fun businessValue(miles: Double, amount: Double, unitSystem: UnitSystem, currencySymbol: String): String =
    "${TripUnits.formatDistance(miles, unitSystem)} · ${formatMoney(amount, currencySymbol)}"

@Composable
private fun TripRecordCard(
    trip: TripRecord,
    currencySymbol: String,
    unitSystem: UnitSystem,
    showTime: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(value = false) }
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = trip.category.label(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        // Stored in miles (DECISIONS.md D7), shown in the current unit.
                        text = listOfNotNull(
                            trip.startDate.toDisplayDate(),
                            if (showTime) tripTimeText(trip.startDate, context) else null,
                            TripUnits.formatDistance(TripUnits.miles(trip, unitSystem), unitSystem),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Column {
                    IconButton(onClick = { expanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.trip_cd_more))
                    }
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_edit)) },
                            onClick = { 
                                expanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.common_delete)) },
                            onClick = { 
                                expanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
            if (trip.notes.isNotBlank()) {
                Text(
                    text = trip.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            // Only deductible categories (Business, Medical, Charity) show a deduction (E6).
            val deduction = TripDeduction.amount(trip, unitSystem)
            if (deduction != null) {
                Text(
                    text = stringResource(
                        R.string.trip_deduction,
                        formatMoney(deduction, currencySymbol),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ActiveTripCard(
    viewModel: TripViewModel,
    distanceUnit: String,
) {
    val tripState by viewModel.tripState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current

    // The service tracks with the GPS provider only, which requires precise (fine) location.
    // With "approximate" alone the location request is refused, so explain instead of starting.
    fun startTripOrExplain(fineGranted: Boolean, coarseGranted: Boolean) {
        if (fineGranted) {
            val intent = Intent(context, TripTrackingService::class.java).apply {
                action = TripTrackingService.ACTION_START
                putExtra(TripTrackingService.EXTRA_VEHICLE_ID, viewModel.vehicleId)
            }
            context.startForegroundService(intent)
        } else if (coarseGranted) {
            Toast.makeText(
                context,
                resources.getString(R.string.trip_precise_location_required),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        Log.d("TripLoggerScreen", "Permission result: fine=$fineGranted, coarse=$coarseGranted")
        startTripOrExplain(fineGranted, coarseGranted)
    }
    
    when (val state = tripState) {
        is TripTrackingService.TripState.Stopped -> {
            Button(
                onClick = {
                    val hasFine = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    Log.d("TripLoggerScreen", "Start clicked: hasFine=$hasFine, hasCoarse=$hasCoarse")

                    val permissionsToRequest = arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                        POST_NOTIFICATIONS_PERMISSION,
                    )

                    if (hasFine) {
                        startTripOrExplain(fineGranted = true, coarseGranted = hasCoarse)
                    } else {
                        // Also covers approximate-only: the system dialog offers the upgrade to precise.
                        locationPermissionLauncher.launch(permissionsToRequest)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            ) {
                Text(stringResource(R.string.trip_start_gps))
            }
        }
        is TripTrackingService.TripState.Active -> {
            val distance = state.distanceMeters / if (distanceUnit == "km") 1000.0 else 1609.344
            
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(if (state.isPaused) R.string.trip_paused else R.string.trip_tracking),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "%.2f %s".format(distance, distanceUnit),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    state.autoDeviceName?.let { deviceName ->
                        val stopAt = state.autoStopAt
                        Text(
                            text = if (stopAt != null) {
                                stringResource(
                                    R.string.autotrip_notif_grace_text,
                                    android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(stopAt)),
                                    deviceName,
                                )
                            } else {
                                stringResource(R.string.autotrip_notif_started_by, deviceName)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        if (state.isPaused) {
                            Button(onClick = {
                                context.startService(Intent(context, TripTrackingService::class.java).apply { action = TripTrackingService.ACTION_RESUME })
                            }) {
                                Text(stringResource(R.string.trip_resume))
                            }
                        } else {
                            OutlinedButton(onClick = {
                                context.startService(Intent(context, TripTrackingService::class.java).apply { action = TripTrackingService.ACTION_PAUSE })
                            }) {
                                Text(stringResource(R.string.trip_pause))
                            }
                        }
                        
                        Button(onClick = {
                            // The service saves the trip; the screen then opens it for editing.
                            context.startService(Intent(context, TripTrackingService::class.java).apply { action = TripTrackingService.ACTION_STOP })
                        }) {
                            Text(stringResource(R.string.trip_stop_save))
                        }
                    }
                }
            }
        }
    }
}
