package com.fearmikey.garage.ui.fuel

import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import com.fearmikey.garage.ui.components.FabListBottomPadding
import com.fearmikey.garage.ui.components.GarageDatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.fearmikey.garage.ui.components.DiscardChangesDialog
import com.fearmikey.garage.ui.components.DiscardGuardBackHandler
import com.fearmikey.garage.ui.components.discardGuardSheetProperties
import com.fearmikey.garage.ui.components.rememberDiscardGuardedSheetState
import com.fearmikey.garage.ui.components.rememberUndoableDelete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.fearmikey.garage.R
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.data.fuel.BatteryHealthPoint
import com.fearmikey.garage.data.fuel.BatteryHealthSummary
import com.fearmikey.garage.data.local.entity.ChargerSpeed
import com.fearmikey.garage.data.local.entity.ChargerVendorType
import com.fearmikey.garage.data.fuel.ChargingCalculator
import com.fearmikey.garage.data.fuel.GpsEconomyEntry
import com.fearmikey.garage.data.fuel.GpsInterval
import com.fearmikey.garage.data.local.entity.ChargingRecord
import com.fearmikey.garage.data.local.entity.FuelGrade
import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.OdometerSource
import com.fearmikey.garage.service.TripTrackingService
import com.fearmikey.garage.ui.components.EmptyState
import com.fearmikey.garage.ui.components.TrendChart
import com.fearmikey.garage.ui.components.OdometerConflictDialog
import com.fearmikey.garage.ui.components.OdometerConflictHint
import com.fearmikey.garage.ui.components.OdometerReadings
import com.fearmikey.garage.ui.components.TrendFooter
import com.fearmikey.garage.ui.components.TrendPoint
import com.fearmikey.garage.ui.components.verticalScrollbar
import com.fearmikey.garage.ui.theme.FuelBestContainerDark
import com.fearmikey.garage.ui.theme.FuelBestContainerLight
import com.fearmikey.garage.ui.theme.FuelBestOnContainerDark
import com.fearmikey.garage.ui.theme.FuelBestOnContainerLight
import com.fearmikey.garage.ui.theme.FuelWorstContainerDark
import com.fearmikey.garage.ui.theme.FuelWorstContainerLight
import com.fearmikey.garage.ui.theme.FuelWorstOnContainerDark
import com.fearmikey.garage.ui.theme.FuelWorstOnContainerLight
import com.fearmikey.garage.ui.theme.GarageTheme
import com.fearmikey.garage.ui.util.SampleData
import com.fearmikey.garage.ui.util.DecimalGroupingVisualTransformation
import com.fearmikey.garage.ui.util.ThousandsSeparatorVisualTransformation
import com.fearmikey.garage.ui.components.ChipLabel
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.formatMoney
import com.fearmikey.garage.ui.util.formatMoneyPerUnit
import com.fearmikey.garage.ui.util.saveIfChanged
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.fromUtcDatePickerMillis
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import com.fearmikey.garage.ui.util.toMoneyInputText
import com.fearmikey.garage.ui.util.parseToIntOrNull
import com.fearmikey.garage.ui.util.sanitizeDecimalInput
import com.fearmikey.garage.ui.util.sanitizeMileageInput
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.util.toUtcDatePickerMillis
import com.fearmikey.garage.ui.util.label
import com.fearmikey.garage.ui.util.fuelGradeLabel
import kotlin.math.abs
import com.fearmikey.garage.ui.components.ScrollToTopOnInsert

@Composable
fun FuelScreen(
    autoOpenAddSheet: Boolean = false,
    onAddSheetConsumed: () -> Unit = {},
    viewModel: FuelViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showAddFuelSheet by rememberSaveable { mutableStateOf(false) }
    var showAddChargingSheet by rememberSaveable { mutableStateOf(false) }
    var editingFuelRecord by remember { mutableStateOf<FuelRecord?>(null) }
    var editingChargingRecord by remember { mutableStateOf<ChargingRecord?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    // Deletes with Undo (A11): the row disappears at once and is deleted when the snackbar goes.
    val undoFuelDelete = rememberUndoableDelete<FuelRecord>(snackbarHostState, viewModel::deleteRecord)
    val undoChargingDelete = rememberUndoableDelete<ChargingRecord>(snackbarHostState, viewModel::deleteChargingRecord)
    val pendingFuelId = undoFuelDelete.pending?.id
    val pendingChargingId = undoChargingDelete.pending?.id
    val fillUpDeleted = stringResource(R.string.fuel_fillup_deleted_snackbar)
    val chargingDeleted = stringResource(R.string.fuel_charging_deleted_snackbar)
    val undoLabel = stringResource(R.string.common_undo)

    // Wait for the real state: before it loads, isPureEv is always false and EVs would get the fuel sheet.
    LaunchedEffect(autoOpenAddSheet, uiState.isLoaded) {
        if (autoOpenAddSheet && uiState.isLoaded) {
            if (uiState.isPureEv) {
                showAddChargingSheet = true
            } else {
                showAddFuelSheet = true
            }
            onAddSheetConsumed()
        }
    }

    // Issue #113 phase 2: a running GPS trip of this vehicle isn't saved yet, so it can't feed an estimate.
    val tripState by TripTrackingService.tripState.collectAsStateWithLifecycle()
    val tripRecording = (tripState as? TripTrackingService.TripState.Active)
        ?.let { it.vehicleId == null || it.vehicleId == viewModel.vehicleId } == true

    FuelContent(
        uiState = if (pendingFuelId == null && pendingChargingId == null) {
            uiState
        } else {
            uiState.copy(
                records = uiState.records.filter { it.id != pendingFuelId },
                chargingRecords = uiState.chargingRecords.filter { it.id != pendingChargingId },
            )
        },
        snackbarHostState = snackbarHostState,
        onAddFuelClicked = { showAddFuelSheet = true },
        onAddChargingClicked = { showAddChargingSheet = true },
        onDeleteRecord = { record ->
            undoFuelDelete.request(record, fillUpDeleted.format(record.date.toDisplayDate()), undoLabel)
        },
        onDeleteChargingRecord = { record ->
            undoChargingDelete.request(record, chargingDeleted.format(record.date.toDisplayDate()), undoLabel)
        },
        onEditFuelRecord = { editingFuelRecord = it },
        onEditChargingRecord = { editingChargingRecord = it },
        onMarkMissed = viewModel::markMissedFuelUp,
    )

    editingFuelRecord?.let { record ->
        key(record.id) {
            AddEditFuelRecordSheet(
                initial = record,
                unitSystem = uiState.unitSystem,
                currencySymbol = uiState.currencySymbol,
                odometerReadings = uiState.odometerReadings,
                initialMileage = uiState.initialMileage,
                tripDistanceMode = uiState.fuelTripDistanceMode,
                onTripDistanceModeChange = viewModel::setFuelTripDistanceMode,
                gpsOdometer = { date -> viewModel.gpsOdometerState(uiState, date, record.id, tripRecording) },
                onDismiss = { editingFuelRecord = null },
                onSave = { updated ->
                    viewModel.saveRecord(updated)
                    editingFuelRecord = null
                },
            )
        }
    }

    editingChargingRecord?.let { record ->
        key(record.id) {
            AddEditChargingRecordSheet(
                initial = record,
                unitSystem = uiState.unitSystem,
                currencySymbol = uiState.currencySymbol,
                odometerReadings = uiState.odometerReadings,
                initialMileage = uiState.initialMileage,
                onDismiss = { editingChargingRecord = null },
                onSave = { updated ->
                    viewModel.saveChargingRecord(updated)
                    editingChargingRecord = null
                },
            )
        }
    }

    if (showAddFuelSheet) {
        AddEditFuelRecordSheet(
            // Most people buy the same grade every time, so pre-select the last one used.
            defaultFuelGrade = uiState.records.maxByOrNull { it.date }?.fuelGrade,
            unitSystem = uiState.unitSystem,
            currencySymbol = uiState.currencySymbol,
            odometerReadings = uiState.odometerReadings,
            initialMileage = uiState.initialMileage,
            tripDistanceMode = uiState.fuelTripDistanceMode,
            onTripDistanceModeChange = viewModel::setFuelTripDistanceMode,
            gpsOdometer = { date -> viewModel.gpsOdometerState(uiState, date, null, tripRecording) },
            onDismiss = { showAddFuelSheet = false },
            onSave = { record ->
                viewModel.saveRecord(record)
                showAddFuelSheet = false
            },
        )
    }

    if (showAddChargingSheet) {
        AddEditChargingRecordSheet(
            // Home electricity rates rarely change, so start from the last home charge's price.
            defaultPricePerKwh = ChargingCalculator.lastHomePricePerKwh(uiState.chargingRecords),
            unitSystem = uiState.unitSystem,
            currencySymbol = uiState.currencySymbol,
            odometerReadings = uiState.odometerReadings,
            initialMileage = uiState.initialMileage,
            onDismiss = { showAddChargingSheet = false },
            onSave = { record ->
                viewModel.saveChargingRecord(record)
                showAddChargingSheet = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FuelContent(
    uiState: FuelUiState,
    onAddFuelClicked: () -> Unit,
    onAddChargingClicked: () -> Unit,
    onDeleteRecord: (FuelRecord) -> Unit,
    onDeleteChargingRecord: (ChargingRecord) -> Unit,
    onEditFuelRecord: (FuelRecord) -> Unit = {},
    onEditChargingRecord: (ChargingRecord) -> Unit = {},
    onMarkMissed: (FuelRecord) -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    // 0 = Charging, 1 = Fuel
    var selectedEvTab by remember(uiState.isEvOrPhev, uiState.isPureEv) {
        mutableIntStateOf(if (uiState.isPureEv) 0 else if (uiState.isEvOrPhev && uiState.records.isEmpty() && uiState.chargingRecords.isNotEmpty()) 0 else 1)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (uiState.isEvOrPhev && !uiState.isPureEv) {
                // PHEV: can add either charging or fuel
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingActionButton(onClick = onAddChargingClicked, containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(Icons.Filled.EvStation, contentDescription = stringResource(R.string.fuel_cd_add_charging))
                    }
                    FloatingActionButton(onClick = onAddFuelClicked) {
                        Icon(Icons.Filled.LocalGasStation, contentDescription = stringResource(R.string.fuel_cd_add_fillup))
                    }
                }
            } else if (uiState.isPureEv) {
                FloatingActionButton(onClick = onAddChargingClicked) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.fuel_cd_add_charging))
                }
            } else {
                FloatingActionButton(onClick = onAddFuelClicked) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.fuel_cd_add_fillup))
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            if (uiState.isEvOrPhev && !uiState.isPureEv) {
                // PHEV mode: Toggle between Charging and Fuel
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    SegmentedButton(
                        selected = selectedEvTab == 0,
                        onClick = { selectedEvTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text("⚡ ${stringResource(R.string.fuel_tab_charging)} (${uiState.chargingRecords.size})")
                    }
                    SegmentedButton(
                        selected = selectedEvTab == 1,
                        onClick = { selectedEvTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text("⛽ ${stringResource(R.string.fuel_tab_fuel)} (${uiState.records.size})")
                    }
                }
            }

            val showChargingView = uiState.isPureEv || (uiState.isEvOrPhev && (selectedEvTab == 0))

            if (showChargingView) {
                if (uiState.chargingRecords.isEmpty()) {
                    EmptyState(
                        message = stringResource(R.string.fuel_empty_charging),
                    )
                } else {
                    val listState = rememberLazyListState()
                    ScrollToTopOnInsert(listState, uiState.chargingRecords.firstOrNull()?.id)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.verticalScrollbar(listState),
                        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = FabListBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            ChargingSummaryCard(
                                averageWhPerMi = uiState.averageWhPerMi,
                                averageMpge = uiState.averageMpge,
                                totalSpent = uiState.totalChargingSpent,
                                unitSystem = uiState.unitSystem,
                                currencySymbol = uiState.currencySymbol,
                            )
                        }
                        if (uiState.chargingRecords.size >= 2) {
                            item(key = "charging-trend") {
                                ChargingTrendCard(
                                    entries = uiState.chargingEntries,
                                    records = uiState.chargingRecords,
                                    unitSystem = uiState.unitSystem,
                                    currencySymbol = uiState.currencySymbol,
                                    onEditRecord = onEditChargingRecord,
                                )
                            }
                        }
                        if (uiState.batteryHealth.history.isNotEmpty()) {
                            item {
                                BatteryHealthCard(
                                    summary = uiState.batteryHealth,
                                    unitSystem = uiState.unitSystem,
                                )
                            }
                        }
                        items(uiState.chargingRecords, key = { it.id }) { record ->
                            ChargingRecordRow(
                                record = record,
                                unitSystem = uiState.unitSystem,
                                currencySymbol = uiState.currencySymbol,
                                onEdit = { onEditChargingRecord(record) },
                                onDelete = { onDeleteChargingRecord(record) },
                            )
                        }
                    }
                }
            } else {
                if (uiState.records.isEmpty()) {
                    EmptyState(
                        message = stringResource(R.string.fuel_empty_fuel),
                    )
                } else {
                    val listState = rememberLazyListState()
                    ScrollToTopOnInsert(listState, uiState.records.firstOrNull()?.id)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.verticalScrollbar(listState),
                        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = FabListBottomPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FuelSummaryCard(
                                averageMpg = uiState.averageMpg,
                                bestMpg = uiState.bestMpg,
                                worstMpg = uiState.worstMpg,
                                totalSpent = uiState.totalSpent,
                                unitSystem = uiState.unitSystem,
                                currencySymbol = uiState.currencySymbol,
                            )
                        }
                        if (uiState.records.size >= 2) {
                            item(key = "fuel-trend") {
                                FuelTrendCard(
                                    entries = uiState.fuelEntries,
                                    records = uiState.records,
                                    unitSystem = uiState.unitSystem,
                                    currencySymbol = uiState.currencySymbol,
                                    onEditRecord = onEditFuelRecord,
                                )
                            }
                        }
                        items(uiState.records, key = { it.id }) { record ->
                            FuelRecordRow(
                                record = record,
                                segmentMpg = uiState.mpgByRecordId[record.id],
                                isLikelyMissed = record.id in uiState.likelyMissedIds,
                                onMarkMissed = { onMarkMissed(record) },
                                gpsInterval = uiState.gps.intervals[record.id],
                                gpsEconomy = uiState.gps.economy[record.id],
                                unitSystem = uiState.unitSystem,
                                currencySymbol = uiState.currencySymbol,
                                bestMpg = uiState.bestMpg,
                                worstMpg = uiState.worstMpg,
                                onEdit = { onEditFuelRecord(record) },
                                onDelete = { onDeleteRecord(record) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChargingSummaryCard(
    averageWhPerMi: Double?,
    averageMpge: Double?,
    totalSpent: Double,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
    currencySymbol: String = "$",
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.fuel_charging_efficiency),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val (avgBg, avgFg) = averageMpgColors()

                MpgStatBox(
                    label = if (unitSystem == UnitSystem.METRIC) "Wh/km" else "Wh/mi",
                    value = UnitConverter.formatWhPerMi(averageWhPerMi, unitSystem),
                    containerColor = avgBg,
                    contentColor = avgFg,
                    modifier = Modifier.weight(1f),
                )
                MpgStatBox(
                    label = if (unitSystem == UnitSystem.METRIC) "kWh/100km" else "kWh/100mi",
                    value = UnitConverter.formatKwhPer100Km(averageWhPerMi, unitSystem),
                    containerColor = avgBg,
                    contentColor = avgFg,
                    modifier = Modifier.weight(1f),
                )
                MpgStatBox(
                    label = "MPGe",
                    value = UnitConverter.formatMpge(averageMpge),
                    containerColor = avgBg,
                    contentColor = avgFg,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.fuel_total_charging_spent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMoney(totalSpent, currencySymbol),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun BatteryHealthCard(
    summary: BatteryHealthSummary,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        Icons.Filled.BatteryChargingFull,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.fuel_battery_health_card),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                summary.capacityRetentionPercent?.let { retention ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fuel_health_percent, retention),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(stringResource(R.string.fuel_est_range_100), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = summary.currentRangeAt100?.let { UnitConverter.formatDistance(it, unitSystem) } ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.fuel_initial_range_100), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = summary.initialRangeAt100?.let { UnitConverter.formatDistance(it, unitSystem) } ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (summary.history.size >= 2) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text(
                    text = stringResource(R.string.fuel_soc_trend),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                val resources = LocalResources.current
                val points = remember(summary.history, unitSystem) {
                    summary.history.mapIndexed { index, point ->
                        TrendPoint(
                            id = index.toLong(),
                            date = point.date,
                            value = UnitConverter.displayDistanceValue(point.rangeAt100, unitSystem).toDouble(),
                            detail = resources.getString(
                                R.string.fuel_at_mileage,
                                UnitConverter.formatDistance(point.mileage, unitSystem),
                            ),
                        )
                    }
                }
                TrendChart(
                    points = points,
                    formatValue = { "%.0f %s".format(it, unitSystem.distanceUnit) },
                    interactive = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                )
                Spacer(modifier = Modifier.height(4.dp))
                TrendFooter(startDate = points.first().date, endDate = points.last().date)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChargingRecordRow(
    record: ChargingRecord,
    unitSystem: UnitSystem,
    currencySymbol: String,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {},
) {
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.fuel_delete_charging_title)) },
            // Names the entry, so the right one is deleted (A11).
            text = {
                Text(
                    stringResource(
                        R.string.fuel_delete_charging_named,
                        record.date.toDisplayDate(),
                        formatMoney(record.totalCost, currencySymbol),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    Card(modifier = modifier.fillMaxWidth(), onClick = onEdit) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // FlowRow: chips move to the next line instead of squeezing to one letter per line.
                FlowRow(
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "%.2f kWh".format(record.kwhAdded),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = { ChipLabel(record.chargerSpeed.label()) },
                    )
                    AssistChip(
                        onClick = {},
                        enabled = false,
                        label = { ChipLabel(record.vendor.ifBlank { record.vendorType.label() }) },
                    )
                }
                Text(
                    "${record.date.toDisplayDate()} · ${UnitConverter.formatDistance(record.mileage, unitSystem)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(
                        R.string.fuel_total_line,
                        formatMoney(record.totalCost, currencySymbol),
                        "%d%% → %d%%".format(record.batteryPercentStart, record.batteryPercentEnd),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                record.estimatedRangeAt100?.let { range ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.fuel_est_range_chip, UnitConverter.formatDistance(range, unitSystem)),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            IconButton(onClick = { showDeleteDialog = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.fuel_cd_delete_charging))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddEditChargingRecordSheet(
    onDismiss: () -> Unit,
    onSave: (ChargingRecord) -> Unit,
    initial: ChargingRecord? = null,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    currencySymbol: String = "$",
    /** Price per kWh pre-filled for a new charge (ignored when editing [initial]). */
    defaultPricePerKwh: Double? = null,
    /** The vehicle's dated odometer readings, to warn about an out-of-order entry (issue #118). */
    odometerReadings: List<OdometerReading> = emptyList(),
    /** The vehicle's initial mileage, checked only while nothing dated has been logged. */
    initialMileage: Double? = null,
) {
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isFormDirty: () -> Boolean = { false }
    // Back, a scrim tap or a swipe down with unsaved edits asks first instead of discarding (A10).
    val sheetState = rememberDiscardGuardedSheetState(
        isDirty = { isFormDirty() },
        onDismissBlocked = { showDiscardDialog = true },
    )
    var mileage by remember {
        mutableStateOf(
            initial?.let { UnitConverter.displayDistanceValue(it.mileage, unitSystem).toString() }.orEmpty()
        )
    }
    var kwhAdded by remember { mutableStateOf(initial?.kwhAdded?.toString().orEmpty()) }
    var chargerSpeed by remember { mutableStateOf(initial?.chargerSpeed ?: ChargerSpeed.LEVEL_2) }
    var vendorType by remember { mutableStateOf(initial?.vendorType ?: ChargerVendorType.HOME) }
    var vendorName by remember { mutableStateOf(initial?.vendor.orEmpty()) }
    var percentStart by remember { mutableStateOf(initial?.batteryPercentStart?.toString() ?: "20") }
    var percentEnd by remember { mutableStateOf(initial?.batteryPercentEnd?.toString() ?: "80") }
    var totalCost by remember { mutableStateOf(initial?.totalCost.toMoneyInputText()) }
    // Optional helper: typing a price per kWh fills in the total cost (price x kWh), and typing
    // a total updates the price. Only totalCost is stored.
    var pricePerKwh by remember {
        mutableStateOf(
            when {
                initial == null -> defaultPricePerKwh?.let(::formatPricePerKwh).orEmpty()
                (initial.kwhAdded > 0.0) && (initial.totalCost > 0.0) -> formatPricePerKwh(initial.totalCost / initial.kwhAdded)
                else -> ""
            }
        )
    }
    var estRange100 by remember {
        mutableStateOf(
            initial?.estimatedRangeAt100?.let { UnitConverter.displayDistanceValue(it, unitSystem).toString() }.orEmpty()
        )
    }
    var rangeAtEnd by remember { mutableStateOf("") }
    var date by remember { mutableLongStateOf(initial?.date ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val formFields = listOf(mileage, kwhAdded, chargerSpeed, vendorType, vendorName, percentStart, percentEnd, totalCost, pricePerKwh, estRange100, rangeAtEnd, date)
    val openedWith = remember { formFields }
    isFormDirty = { formFields != openedWith }
    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onDismiss()
            },
        )
    }

    val kwhValue = kwhAdded.parseToDoubleOrNull()
    val totalCostValue = totalCost.parseToDoubleOrNull()
    val canSave = (mileage.parseToIntOrNull() != null) &&
        (kwhValue != null) && (kwhValue > 0.0) &&
        (totalCostValue != null)

    // Out-of-order odometer check (issue #118): warn, but let the user save anyway.
    val canonicalInput = mileage.parseToIntOrNull()
        ?.let { UnitConverter.canonicalMilesFromInput(it, unitSystem, initial?.mileage) }
    val odometerConflict = canonicalInput?.let { miles ->
        OdometerReadings.findConflict(
            newMiles = miles,
            date = date,
            readings = odometerReadings,
            editing = initial?.takeIf { it.id != 0L }
                ?.let { OdometerReading(it.date, it.mileage, chargingRecordId = it.id) },
            initialMileage = initialMileage,
        )
    }
    var showConflictConfirm by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.toUtcDatePickerMillis()
        )

        GarageDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            date = utcMillis.fromUtcDatePickerMillis()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val focusManager = LocalFocusManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = discardGuardSheetProperties(isFormDirty()),
    ) {
        DiscardGuardBackHandler(isFormDirty()) { showDiscardDialog = true }
        val sheetScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(sheetScrollState)
                .verticalScrollbar(sheetScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (initial != null) stringResource(R.string.fuel_edit_charging) else stringResource(R.string.fuel_log_charging), style = MaterialTheme.typography.titleLarge)

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = date.toDisplayDate(),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.doc_select_date)) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.doc_select_date))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusProperties { canFocus = false },
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { showDatePicker = true }
                )
            }

            OutlinedTextField(
                value = kwhAdded,
                onValueChange = {
                    kwhAdded = it.filter { c -> c.isDigit() || c == '.' || c == ',' }
                    val kwh = kwhAdded.parseToDoubleOrNull()
                    val price = pricePerKwh.parseToDoubleOrNull()
                    if ((kwh != null) && (kwh > 0.0) && (price != null)) {
                        totalCost = formatTotalCost(price * kwh)
                    }
                },
                label = { Text(stringResource(R.string.fuel_kwh_added)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Text(stringResource(R.string.fuel_charger_speed), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChargerSpeed.entries.forEach { speed ->
                    FilterChip(
                        selected = chargerSpeed == speed,
                        onClick = { chargerSpeed = speed },
                        label = { ChipLabel(speed.label()) },
                    )
                }
            }

            Text(stringResource(R.string.fuel_location_vendor), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChargerVendorType.entries.forEach { type ->
                    FilterChip(
                        selected = vendorType == type,
                        onClick = { vendorType = type },
                        label = { ChipLabel(type.label()) },
                    )
                }
            }

            OutlinedTextField(
                value = vendorName,
                onValueChange = { vendorName = it },
                label = { Text(stringResource(R.string.fuel_vendor_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = percentStart,
                    onValueChange = { percentStart = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.fuel_battery_start)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = percentEnd,
                    onValueChange = { percentEnd = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.fuel_battery_end)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = pricePerKwh,
                onValueChange = {
                    pricePerKwh = it.filter { c -> c.isDigit() || c == '.' || c == ',' }
                    val price = pricePerKwh.parseToDoubleOrNull()
                    if ((kwhValue != null) && (kwhValue > 0.0) && (price != null)) {
                        totalCost = formatTotalCost(price * kwhValue)
                    }
                },
                label = { Text(stringResource(R.string.fuel_price_per_kwh, currencySymbol)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = totalCost,
                onValueChange = {
                    totalCost = it.filter { c -> c.isDigit() || c == '.' || c == ',' }
                    val cost = totalCost.parseToDoubleOrNull()
                    if ((kwhValue != null) && (kwhValue > 0.0) && (cost != null)) {
                        pricePerKwh = formatPricePerKwh(cost / kwhValue)
                    }
                },
                label = { Text(stringResource(R.string.fuel_total_cost)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = mileage,
                onValueChange = { mileage = sanitizeMileageInput(it) },
                label = { Text(stringResource(R.string.fuel_odometer_reading, unitSystem.distanceUnit)) },
                singleLine = true,
                visualTransformation = ThousandsSeparatorVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                supportingText = odometerConflict?.let { conflict ->
                    { OdometerConflictHint(conflict, unitSystem) }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider()

            Text(stringResource(R.string.fuel_battery_health_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = estRange100,
                    onValueChange = { estRange100 = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.fuel_est_range_soc, unitSystem.distanceUnit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = rangeAtEnd,
                    onValueChange = { rangeAtEnd = it.filter(Char::isDigit) },
                    label = { Text(stringResource(R.string.fuel_est_range_end)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val endPct = percentEnd.toIntOrNull()
                        val endRng = rangeAtEnd.toIntOrNull()
                        if (endPct != null && endPct > 0 && endRng != null) {
                            val calc100 = (endRng / (endPct / 100.0)).toInt()
                            estRange100 = calc100.toString()
                        }
                    },
                    enabled = percentEnd.toIntOrNull() != null && rangeAtEnd.toIntOrNull() != null,
                ) {
                    Text(stringResource(R.string.fuel_auto_calculate))
                }
            }

            val saveRecord = {
                val inputMileage = mileage.parseToIntOrNull() ?: 0
                // Unchanged fields keep their stored values (no unit-rounding drift).
                val canonicalMileage = UnitConverter.canonicalMilesFromInput(inputMileage, unitSystem, initial?.mileage)
                val canonicalKwh = kwhValue ?: 0.0
                val finalTotalCost = totalCostValue ?: 0.0
                val inputEstRange = estRange100.parseToIntOrNull()
                val canonicalEstRange = inputEstRange?.let {
                    UnitConverter.canonicalWholeMilesFromInput(it, unitSystem, initial?.estimatedRangeAt100)
                }

                saveIfChanged(
                    initial = initial?.takeIf { it.id != 0L },
                    normalize = { it.copy(uuid = "", updatedAt = 0L) },
                    onSave = onSave,
                    onUnchanged = onDismiss,
                    edited = ChargingRecord(
                        id = initial?.id ?: 0,
                        vehicleId = initial?.vehicleId ?: 0,
                        date = date,
                        mileage = canonicalMileage,
                        kwhAdded = canonicalKwh,
                        chargerSpeed = chargerSpeed,
                        batteryPercentStart = percentStart.parseToIntOrNull() ?: 20,
                        batteryPercentEnd = percentEnd.parseToIntOrNull() ?: 80,
                        totalCost = finalTotalCost,
                        vendor = vendorName,
                        vendorType = vendorType,
                        estimatedRangeAt100 = canonicalEstRange,
                        lubeLoggerId = initial?.lubeLoggerId,
                        lubeLoggerSyncHash = initial?.lubeLoggerSyncHash,
                    ),
                )
            }

            if (showConflictConfirm && odometerConflict != null && canonicalInput != null) {
                OdometerConflictDialog(
                    conflict = odometerConflict,
                    newMiles = canonicalInput,
                    unitSystem = unitSystem,
                    onConfirm = {
                        showConflictConfirm = false
                        saveRecord()
                    },
                    onDismiss = { showConflictConfirm = false },
                )
            }

            Button(
                onClick = { if (odometerConflict != null) showConflictConfirm = true else saveRecord() },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.fuel_save_charging))
            }
        }
    }
}

/** Formats a price per kWh for the input field: up to 3 decimals, no trailing zeros. */
internal fun formatPricePerKwh(value: Double): String =
    String.format(Locale.ROOT, "%.3f", value).trimEnd('0').trimEnd('.')

/** Formats a computed total cost for the input field with 2 decimals. */
internal fun formatTotalCost(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

@Composable
private fun bestMpgColors(): Pair<Color, Color> {
    return if (isSystemInDarkTheme()) {
        FuelBestContainerDark to FuelBestOnContainerDark
    } else {
        FuelBestContainerLight to FuelBestOnContainerLight
    }
}

@Composable
private fun worstMpgColors(): Pair<Color, Color> {
    return if (isSystemInDarkTheme()) {
        FuelWorstContainerDark to FuelWorstOnContainerDark
    } else {
        FuelWorstContainerLight to FuelWorstOnContainerLight
    }
}

@Composable
private fun averageMpgColors(): Pair<Color, Color> {
    return MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
}

@Composable
private fun FuelSummaryCard(
    averageMpg: Double?,
    bestMpg: Double?,
    worstMpg: Double?,
    totalSpent: Double,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
    currencySymbol: String = "$",
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.fuel_economy_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 12.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val (bestBg, bestFg) = bestMpgColors()
                val (avgBg, avgFg) = averageMpgColors()
                val (worstBg, worstFg) = worstMpgColors()

                MpgStatBox(
                    label = stringResource(R.string.fuel_best),
                    value = UnitConverter.formatFuelEconomy(bestMpg, unitSystem),
                    containerColor = bestBg,
                    contentColor = bestFg,
                    modifier = Modifier.weight(1f),
                )
                MpgStatBox(
                    label = stringResource(R.string.fuel_average),
                    value = UnitConverter.formatFuelEconomy(averageMpg, unitSystem),
                    containerColor = avgBg,
                    contentColor = avgFg,
                    modifier = Modifier.weight(1f),
                )
                MpgStatBox(
                    label = stringResource(R.string.fuel_worst),
                    value = UnitConverter.formatFuelEconomy(worstMpg, unitSystem),
                    containerColor = worstBg,
                    contentColor = worstFg,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.fuel_total_spent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMoney(totalSpent, currencySymbol),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun MpgStatBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            color = containerColor,
            contentColor = contentColor,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FuelRecordRow(
    record: FuelRecord,
    segmentMpg: Double?,
    unitSystem: UnitSystem,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: () -> Unit = {},
    currencySymbol: String = "$",
    bestMpg: Double? = null,
    worstMpg: Double? = null,
    isLikelyMissed: Boolean = false,
    onMarkMissed: () -> Unit = {},
    gpsInterval: GpsInterval? = null,
    gpsEconomy: GpsEconomyEntry? = null,
) {
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.fuel_delete_fillup_title)) },
            // Names the entry, so the right one is deleted (A11).
            text = {
                Text(
                    stringResource(
                        R.string.fuel_delete_fillup_named,
                        record.date.toDisplayDate(),
                        formatMoney(record.totalCost, currencySymbol),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                ) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }

    Card(modifier = modifier.fillMaxWidth(), onClick = onEdit) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                // FlowRow: chips move to the next line instead of squeezing to one letter per line.
                FlowRow(
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        UnitConverter.formatVolume(record.gallons, unitSystem),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    fuelGradeLabel(record.fuelGrade)?.let { grade ->
                        AssistChip(onClick = {}, enabled = false, label = { ChipLabel(grade) })
                    }
                    if (!record.isFullTank) {
                        AssistChip(onClick = {}, enabled = false, label = { ChipLabel(stringResource(R.string.fuel_partial)) })
                    }
                }
                if (record.missedFuelUp) {
                    Text(
                        stringResource(R.string.fuel_missed_chip),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                Text(
                    if (record.isOdometerEstimated) {
                        // Issue #113 phase 2: a reading estimated from trips is marked wherever it's listed.
                        stringResource(
                            R.string.fuel_odometer_estimated_line,
                            record.date.toDisplayDate(),
                            UnitConverter.formatDistance(record.mileage, unitSystem),
                        )
                    } else {
                        "${record.date.toDisplayDate()} · ${UnitConverter.formatDistance(record.mileage, unitSystem)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(
                        R.string.fuel_total_line,
                        formatMoney(record.totalCost, currencySymbol),
                        UnitConverter.formatPricePerVolume(record.pricePerGallon, unitSystem, currencySymbol),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Notes (issue #103): plain text, a few lines in the list; the full text is in the edit sheet.
                if (record.notes.isNotBlank()) {
                    Text(
                        record.notes.trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                segmentMpg?.let { mpg ->
                    val isBest = (bestMpg != null) && (worstMpg != null) && (bestMpg != worstMpg) && (abs(mpg - bestMpg) < 0.001)
                    val isWorst = (bestMpg != null) && (worstMpg != null) && (bestMpg != worstMpg) && (abs(mpg - worstMpg) < 0.001)
                    val (segmentBg, segmentFg) = when {
                        isBest -> bestMpgColors()
                        isWorst -> worstMpgColors()
                        else -> averageMpgColors()
                    }
                    Surface(
                        color = segmentBg,
                        contentColor = segmentFg,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.fuel_since_full_tank,
                                UnitConverter.formatFuelEconomy(mpg, unitSystem),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                GpsDistanceInfo(interval = gpsInterval, economy = gpsEconomy, unitSystem = unitSystem)
                if (isLikelyMissed && !record.missedFuelUp) {
                    LikelyMissedHint(onMarkMissed = onMarkMissed)
                }
            }
            IconButton(onClick = { showDeleteDialog = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.fuel_cd_delete_fillup))
            }
        }
    }
}

/** Offer to mark a fill-up whose economy is far too high, which usually means one wasn't logged. */
@Composable
private fun LikelyMissedHint(onMarkMissed: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp)) {
            Text(stringResource(R.string.fuel_likely_missed), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onMarkMissed, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.fuel_mark_missed))
            }
        }
    }
}

/**
 * Whether the fill-up sheet can be saved. Odometer and a positive volume are required; the
 * total cost is optional (blank or 0 saves as 0), so free or unknown-cost fill-ups and imported
 * records with no cost can be logged and edited.
 */
internal fun canSaveFuelRecord(mileage: String, volume: String, totalCost: String): Boolean =
    fuelSaveBlock(mileage, volume, totalCost) == null

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AddEditFuelRecordSheet(
    onDismiss: () -> Unit,
    onSave: (FuelRecord) -> Unit,
    initial: FuelRecord? = null,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    currencySymbol: String = "$",
    /** Grade pre-selected for a new fill-up (ignored when editing [initial]). */
    defaultFuelGrade: String? = null,
    /** The vehicle's odometer readings; trip distance mode adds to the latest earlier one. */
    odometerReadings: List<OdometerReading> = emptyList(),
    /** The vehicle's initial mileage, checked only while nothing dated has been logged (issue #118). */
    initialMileage: Double? = null,
    /** Distance entry mode to start in (true = trip distance), i.e. the last one chosen. */
    tripDistanceMode: Boolean = false,
    onTripDistanceModeChange: (Boolean) -> Unit = {},
    /** Issue #113 phase 2: estimating a blank odometer from trips, for the sheet's date. */
    gpsOdometer: (date: Long) -> GpsOdometerState = { GpsOdometerState() },
) {
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isFormDirty: () -> Boolean = { false }
    // Back, a scrim tap or a swipe down with unsaved edits asks first instead of discarding (A10).
    val sheetState = rememberDiscardGuardedSheetState(
        isDirty = { isFormDirty() },
        onDismissBlocked = { showDiscardDialog = true },
    )
    // Decimal separator of the app language, for the trip distance field.
    val locale = LocalConfiguration.current.locales[0]
    var mileage by remember {
        mutableStateOf(
            initial?.let { UnitConverter.displayDistanceValue(it.mileage, unitSystem).toString() }.orEmpty()
        )
    }
    val editingReading = initial?.let { OdometerReading(it.date, it.mileage, fuelRecordId = it.id) }
    var isTripMode by remember { mutableStateOf(tripDistanceMode) }
    // Editing in trip mode starts from the distance this record already covers since its base reading.
    val initialTripBase = remember {
        initial?.let { tripBaseMileage(odometerReadings, it.date, editingReading, initialMileage = initialMileage) }
    }
    val initialTripDistance = remember {
        initial?.let { record -> initialTripBase?.let { tripDistanceInputText(record.mileage, it, unitSystem, locale) } }.orEmpty()
    }
    var tripDistance by remember { mutableStateOf(initialTripDistance) }
    var gallons by remember {
        mutableStateOf(
            initial?.let { UnitConverter.volumeInputText(it.gallons, unitSystem) }.orEmpty()
        )
    }
    var totalCost by remember { mutableStateOf(initial?.totalCost.toMoneyInputText()) }
    var isFullTank by remember { mutableStateOf(initial?.isFullTank ?: true) }
    var missedFuelUp by remember { mutableStateOf(initial?.missedFuelUp ?: false) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    val startGrade = if (initial != null) initial.fuelGrade else defaultFuelGrade
    var selectedGrade by remember { mutableStateOf(FuelGrade.fromStored(startGrade)) }
    var isCustomGrade by remember { mutableStateOf(!startGrade.isNullOrBlank() && (FuelGrade.fromStored(startGrade) == null)) }
    var customGrade by remember { mutableStateOf(if (FuelGrade.fromStored(startGrade) == null) startGrade.orEmpty() else "") }
    var date by remember { mutableLongStateOf(initial?.date ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    val formFields = listOf(mileage, tripDistance, gallons, totalCost, isFullTank, missedFuelUp, notes, selectedGrade, isCustomGrade, customGrade, date)
    val openedWith = remember { formFields }
    isFormDirty = { formFields != openedWith }
    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onDismiss()
            },
        )
    }

    // The vehicle's initial mileage counts as a reading, so the first fill-up can use trip distance too.
    val tripBase = remember(odometerReadings, date, initialMileage) {
        tripBaseMileage(odometerReadings, date, editingReading, initialMileage = initialMileage)
    }
    val tripBaseDisplay = tripBase?.let { UnitConverter.displayDistanceValue(it, unitSystem) }
    // Trip mode needs an earlier reading; without one the sheet falls back to the odometer field.
    val useTripDistance = isTripMode && (tripBase != null)
    // Decimals count ("395.2" / "395,2"). An untouched distance keeps the stored odometer exactly.
    val tripResult = if ((initial != null) && initialTripDistance.isNotEmpty() &&
        (tripDistance == initialTripDistance) && (tripBase == initialTripBase)
    ) {
        initial.mileage
    } else {
        tripResultMiles(tripBase, tripDistance, unitSystem)
    }
    val effectiveMileage = if (useTripDistance) {
        tripResult?.let { UnitConverter.displayDistanceValue(it, unitSystem).toString() }.orEmpty()
    } else {
        mileage
    }

    val gallonsValue = gallons.parseToDoubleOrNull()
    val totalCostValue = totalCost.parseToDoubleOrNull()
    // Issue #113 phase 2: a blank odometer is filled in from trips when they cover the interval.
    val gpsState = gpsOdometer(date)
    val gpsEstimate = gpsState.estimate?.takeIf { effectiveMileage.isBlank() && gpsState.canEstimate }
    val saveBlock = fuelSaveBlock(effectiveMileage, gallons, totalCost, gpsState)
    val canSave = saveBlock == null

    // Out-of-order odometer check (issue #118): warn, but let the user save anyway.
    val canonicalInput = gpsEstimate?.miles
        ?: (if (useTripDistance) tripResult else null)
        ?: effectiveMileage.parseToIntOrNull()?.let { UnitConverter.canonicalMilesFromInput(it, unitSystem, initial?.mileage) }
    // An estimated reading the user didn't touch stays an estimate; any typed change makes it real.
    val keepsStoredEstimate = (initial != null) && initial.isOdometerEstimated && (canonicalInput == initial.mileage)
    val odometerConflict = canonicalInput?.let { miles ->
        OdometerReadings.findConflict(
            newMiles = miles,
            date = date,
            readings = odometerReadings,
            editing = editingReading?.takeIf { initial?.id != 0L },
            initialMileage = initialMileage,
            // A GPS estimate stands for the odometer now: below any reading up to today, warn
            // like the Update odometer dialog does.
            currentReading = gpsEstimate != null,
        )
    }
    var showConflictConfirm by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.toUtcDatePickerMillis()
        )

        GarageDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            date = utcMillis.fromUtcDatePickerMillis()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(R.string.common_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val focusManager = LocalFocusManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = discardGuardSheetProperties(isFormDirty()),
    ) {
        DiscardGuardBackHandler(isFormDirty()) { showDiscardDialog = true }
        val sheetScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(sheetScrollState)
                .verticalScrollbar(sheetScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (initial != null) stringResource(R.string.fuel_edit_fillup) else stringResource(R.string.fuel_log_fillup), style = MaterialTheme.typography.titleLarge)

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = date.toDisplayDate(),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.doc_select_date)) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.doc_select_date))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusProperties { canFocus = false },
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable { showDatePicker = true }
                )
            }

            OutlinedTextField(
                value = gallons,
                onValueChange = { gallons = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                label = { Text(if (unitSystem == UnitSystem.IMPERIAL) stringResource(R.string.fuel_gallons) else stringResource(R.string.fuel_liters)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = totalCost,
                onValueChange = { totalCost = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                label = { Text(stringResource(R.string.fuel_total_cost)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                supportingText = {
                    if ((gallonsValue != null) && (gallonsValue > 0.0) && (totalCostValue != null)) {
                        val unitLabel = unitSystem.volumeUnit
                        Text(formatMoneyPerUnit(totalCostValue / gallonsValue, currencySymbol, unitLabel))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !useTripDistance,
                    onClick = {
                        if (useTripDistance) {
                            // Carry the computed reading over so switching modes doesn't lose it.
                            tripResult?.let { mileage = UnitConverter.displayDistanceValue(it, unitSystem).toString() }
                            isTripMode = false
                            onTripDistanceModeChange(false)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = {},
                ) {
                    Text(stringResource(R.string.fuel_entry_mode_odometer), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SegmentedButton(
                    selected = useTripDistance,
                    onClick = {
                        if (!useTripDistance) {
                            val typed = mileage.parseToIntOrNull()
                            if ((typed != null) && (tripBaseDisplay != null) && (typed >= tripBaseDisplay)) {
                                tripDistance = (typed - tripBaseDisplay).toString()
                            }
                            isTripMode = true
                            onTripDistanceModeChange(true)
                        }
                    },
                    enabled = tripBase != null,
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = {},
                ) {
                    Text(stringResource(R.string.fuel_entry_mode_trip), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (tripBase == null) {
                Text(
                    stringResource(R.string.fuel_trip_needs_earlier_reading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (useTripDistance) {
                OutlinedTextField(
                    value = tripDistance,
                    onValueChange = { tripDistance = sanitizeDecimalInput(it, locale) },
                    label = { Text(stringResource(R.string.fuel_trip_distance, unitSystem.distanceUnit)) },
                    singleLine = true,
                    visualTransformation = DecimalGroupingVisualTransformation(locale),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() },
                    ),
                    supportingText = {
                        val baseText = UnitConverter.formatDistance(tripBase ?: 0.0, unitSystem)
                        if (tripResult != null) {
                            Column {
                                val resultText = UnitConverter.formatDistance(tripResult, unitSystem)
                                Text(stringResource(R.string.fuel_trip_resulting_odometer, resultText, baseText))
                                odometerConflict?.let { OdometerConflictHint(it, unitSystem) }
                            }
                        } else if (gpsEstimate != null) {
                            // The estimate and, below it, the reading it doesn't fit (issue: persona E7).
                            Column {
                                GpsEstimateHint(gpsEstimate, unitSystem)
                                odometerConflict?.let { OdometerConflictHint(it, unitSystem) }
                            }
                        } else {
                            Text(stringResource(R.string.fuel_trip_last_reading, baseText))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = mileage,
                    onValueChange = { mileage = sanitizeMileageInput(it) },
                    label = { Text(stringResource(R.string.fuel_odometer_reading, unitSystem.distanceUnit)) },
                    singleLine = true,
                    visualTransformation = ThousandsSeparatorVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() },
                    ),
                    supportingText = when {
                        gpsEstimate != null -> {
                            // The estimate and, below it, the reading it doesn't fit (persona E7).
                            {
                                Column {
                                    GpsEstimateHint(gpsEstimate, unitSystem)
                                    odometerConflict?.let { OdometerConflictHint(it, unitSystem) }
                                }
                            }
                        }
                        odometerConflict != null -> {
                            { OdometerConflictHint(odometerConflict, unitSystem) }
                        }
                        keepsStoredEstimate -> {
                            { Text(stringResource(R.string.fuel_odometer_estimated_edit_hint)) }
                        }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text(stringResource(R.string.fuel_grade_title), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FuelGrade.entries.forEach { grade ->
                    FilterChip(
                        selected = selectedGrade == grade,
                        // Tapping the selected chip again clears it: the grade is optional.
                        onClick = {
                            selectedGrade = if (selectedGrade == grade) null else grade
                            isCustomGrade = false
                        },
                        label = { ChipLabel(grade.label()) },
                    )
                }
                FilterChip(
                    selected = isCustomGrade,
                    onClick = {
                        isCustomGrade = !isCustomGrade
                        if (isCustomGrade) selectedGrade = null
                    },
                    label = { Text(stringResource(R.string.fuel_grade_other)) },
                )
            }
            if (isCustomGrade) {
                OutlinedTextField(
                    value = customGrade,
                    onValueChange = { customGrade = it.take(MAX_CUSTOM_GRADE_LENGTH) },
                    label = { Text(stringResource(R.string.fuel_grade_custom_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { focusManager.clearFocus() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isFullTank = !isFullTank },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(stringResource(R.string.fuel_filled_full), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.fuel_full_tank_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isFullTank, onCheckedChange = { isFullTank = it })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { missedFuelUp = !missedFuelUp },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.fuel_missed_before), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.fuel_missed_before_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = missedFuelUp, onCheckedChange = { missedFuelUp = it })
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.common_notes)) },
                minLines = 2,
                maxLines = 6,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            val saveRecord = {
                val inputMileage = effectiveMileage.parseToIntOrNull() ?: 0
                // Unchanged fields keep their stored values (no unit-rounding drift). A blank
                // odometer takes the GPS estimate (latest reading + trips since), flagged as such.
                // Trip distance keeps its decimals (base reading + distance, not rounded).
                val canonicalMileage = gpsEstimate?.miles
                    ?: (if (useTripDistance) tripResult else null)
                    ?: UnitConverter.canonicalMilesFromInput(inputMileage, unitSystem, initial?.mileage)
                val odometerSource = if ((gpsEstimate != null) || keepsStoredEstimate) OdometerSource.GPS_ESTIMATE else OdometerSource.MANUAL
                val inputGallons = gallonsValue ?: 0.0
                val canonicalGallons = UnitConverter.canonicalGallonsFromInput(inputGallons, unitSystem, initial?.gallons)
                val finalTotalCost = totalCostValue ?: 0.0
                val pricePerGallon = when {
                    (initial != null) && (canonicalGallons == initial.gallons) && (finalTotalCost == initial.totalCost) -> initial.pricePerGallon
                    canonicalGallons > 0.0 -> finalTotalCost / canonicalGallons
                    else -> 0.0
                }
                saveIfChanged(
                    initial = initial?.takeIf { it.id != 0L },
                    normalize = { it.copy(uuid = "", updatedAt = 0L) },
                    onSave = onSave,
                    onUnchanged = onDismiss,
                    edited = FuelRecord(
                        id = initial?.id ?: 0,
                        vehicleId = initial?.vehicleId ?: 0,
                        date = date,
                        mileage = canonicalMileage,
                        gallons = canonicalGallons,
                        totalCost = finalTotalCost,
                        pricePerGallon = pricePerGallon,
                        isFullTank = isFullTank,
                        missedFuelUp = missedFuelUp,
                        lubeLoggerId = initial?.lubeLoggerId,
                        lubeLoggerSyncHash = initial?.lubeLoggerSyncHash,
                        fuelGrade = when {
                            isCustomGrade -> customGrade.trim().takeIf { it.isNotEmpty() }
                            // An unchanged grade keeps its stored text ("Premium" from an import), so
                            // saving without changes doesn't mark the fill-up as changed for sync.
                            selectedGrade != null && selectedGrade == FuelGrade.fromStored(startGrade) -> startGrade
                            else -> selectedGrade?.name
                        },
                        notes = notes.trim(),
                        odometerSource = odometerSource,
                    ),
                )
            }

            if (showConflictConfirm && odometerConflict != null && canonicalInput != null) {
                OdometerConflictDialog(
                    conflict = odometerConflict,
                    newMiles = canonicalInput,
                    unitSystem = unitSystem,
                    onConfirm = {
                        showConflictConfirm = false
                        saveRecord()
                    },
                    onDismiss = { showConflictConfirm = false },
                )
            }

            Button(
                onClick = { if (odometerConflict != null) showConflictConfirm = true else saveRecord() },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.common_save))
            }
            // A disabled Save button says why (issue #113: it used to grey out silently).
            saveBlock?.let { block ->
                Text(
                    stringResource(block.messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun FuelScreenPreview() {
    GarageTheme {
        FuelContent(
            uiState = FuelUiState(
                records = SampleData.tacomaFuelRecords,
                mpgByRecordId = SampleData.tacomaFuelMpgByRecordId,
                averageMpg = SampleData.tacomaAverageMpg,
                bestMpg = SampleData.tacomaBestMpg,
                worstMpg = SampleData.tacomaWorstMpg,
                totalSpent = SampleData.tacomaFuelRecords.sumOf { it.totalCost },
            ),
            onAddFuelClicked = {},
            onAddChargingClicked = {},
            onDeleteRecord = {},
            onDeleteChargingRecord = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ChargingScreenPreview() {
    GarageTheme {
        FuelContent(
            uiState = FuelUiState(
                isEvOrPhev = true,
                isPureEv = true,
                chargingRecords = listOf(
                    ChargingRecord(
                        id = 1,
                        vehicleId = 1,
                        date = System.currentTimeMillis() - 86400000L * 5,
                        mileage = 12000.0,
                        kwhAdded = 48.5,
                        chargerSpeed = ChargerSpeed.LEVEL_2,
                        batteryPercentStart = 20,
                        batteryPercentEnd = 80,
                        totalCost = 6.30,
                        vendor = "Home",
                        vendorType = ChargerVendorType.HOME,
                        estimatedRangeAt100 = 295,
                    ),
                    ChargingRecord(
                        id = 2,
                        vehicleId = 1,
                        date = System.currentTimeMillis(),
                        mileage = 12220.0,
                        kwhAdded = 52.0,
                        chargerSpeed = ChargerSpeed.DC_FAST,
                        batteryPercentStart = 15,
                        batteryPercentEnd = 85,
                        totalCost = 14.20,
                        vendor = "Electrify America",
                        vendorType = ChargerVendorType.PUBLIC,
                        estimatedRangeAt100 = 290,
                    ),
                ),
                averageWhPerMi = 236.0,
                averageMpge = 142.8,
                totalChargingSpent = 20.50,
                batteryHealth = BatteryHealthSummary(
                    initialRangeAt100 = 295,
                    currentRangeAt100 = 290,
                    capacityRetentionPercent = 98.3,
                    degradationPercent = 1.7,
                    history = listOf(
                        BatteryHealthPoint(System.currentTimeMillis() - 86400000L * 5, 12000.0, 295),
                        BatteryHealthPoint(System.currentTimeMillis(), 12220.0, 290),
                    ),
                ),
            ),
            onAddFuelClicked = {},
            onAddChargingClicked = {},
            onDeleteRecord = {},
            onDeleteChargingRecord = {},
        )
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun FuelScreenEmptyPreview() {
    GarageTheme {
        FuelContent(
            uiState = FuelUiState(),
            onAddFuelClicked = {},
            onAddChargingClicked = {},
            onDeleteRecord = {},
            onDeleteChargingRecord = {},
        )
    }
}

/** Enough for labels like "Super Plus 98 E5"; keeps the list chip from wrapping. */
private const val MAX_CUSTOM_GRADE_LENGTH = 30