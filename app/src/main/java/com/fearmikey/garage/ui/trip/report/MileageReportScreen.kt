package com.fearmikey.garage.ui.trip.report

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.R
import com.fearmikey.garage.ui.components.GarageDatePickerDialog
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.trip.CategoryTotal
import com.fearmikey.garage.data.trip.MileageReportCsv
import com.fearmikey.garage.data.trip.ReportPeriod
import com.fearmikey.garage.data.trip.TripDates
import com.fearmikey.garage.data.trip.TripDeduction
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.ui.util.formatMoney
import com.fearmikey.garage.ui.util.label
import com.fearmikey.garage.ui.util.labelRes
import com.fearmikey.garage.ui.util.toDisplayDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Period choice labels, in chip order. */
private val PERIODS = listOf(
    ReportPeriod.THIS_WEEK to R.string.mileage_report_period_week,
    ReportPeriod.THIS_MONTH to R.string.mileage_report_period_month,
    ReportPeriod.THIS_YEAR to R.string.mileage_report_period_year,
    ReportPeriod.LAST_YEAR to R.string.mileage_report_period_last_year,
    ReportPeriod.CUSTOM to R.string.mileage_report_period_custom,
)

private enum class ExportKind { CSV, PDF, PRINT }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MileageReportScreen(
    onBack: () -> Unit,
    viewModel: MileageReportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var showRangePicker by rememberSaveable { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }

    fun export(kind: ExportKind) {
        if (exporting) return
        exporting = true
        val snapshot = state
        scope.launch {
            val stem = "mileage-report-${snapshot.range.start}_${snapshot.range.endInclusive}"
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    if (kind == ExportKind.CSV) {
                        val file = ReportSharing.newFile(context, "$stem.csv")
                        file.writeText(buildCsv(snapshot, resources), Charsets.UTF_8)
                        file
                    } else {
                        val file = ReportSharing.newFile(context, "$stem.pdf")
                        file.outputStream().use { MileageReportPdf.write(context, snapshot, it) }
                        file
                    }
                }
            }.getOrNull()
            exporting = false
            if (file == null) {
                Toast.makeText(context, resources.getString(R.string.mileage_report_export_failed), Toast.LENGTH_LONG).show()
                return@launch
            }
            val title = resources.getString(R.string.mileage_report_title)
            val subject = "$title · " + resources.getString(
                R.string.mileage_report_range,
                snapshot.range.start.toDisplayDate(),
                snapshot.range.endInclusive.toDisplayDate(),
            )
            runCatching {
                when (kind) {
                    ExportKind.CSV -> ReportSharing.share(context, file, "text/csv", resources.getString(R.string.mileage_report_share_chooser), subject)
                    ExportKind.PDF -> ReportSharing.share(context, file, "application/pdf", resources.getString(R.string.mileage_report_share_chooser), subject)
                    ExportKind.PRINT -> check(ReportSharing.print(context, file, subject))
                }
            }.onFailure {
                Toast.makeText(context, resources.getString(R.string.mileage_report_export_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showRangePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.range.start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = state.range.endInclusive.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        // The app's picker dialog: scales down instead of clipping at large display sizes.
        GarageDatePickerDialog(
            onDismissRequest = { showRangePicker = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedStartDateMillis != null,
                    onClick = {
                        val start = pickerState.selectedStartDateMillis?.utcDate()
                        if (start != null) {
                            viewModel.setCustomRange(start, pickerState.selectedEndDateMillis?.utcDate() ?: start)
                        }
                        showRangePicker = false
                    },
                ) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showRangePicker = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DateRangePicker(
                state = pickerState,
                title = {
                    Text(
                        stringResource(R.string.mileage_report_pick_range),
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                    )
                },
                modifier = Modifier.height(480.dp),
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mileage_report_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PERIODS.forEach { (period, label) ->
                        FilterChip(
                            selected = state.period == period,
                            onClick = {
                                if (period == ReportPeriod.CUSTOM) showRangePicker = true else viewModel.setPeriod(period)
                            },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
                Text(
                    text = stringResource(
                        R.string.mileage_report_range,
                        state.range.start.toDisplayDate(),
                        state.range.endInclusive.toDisplayDate(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.vehicles.size > 1) {
                item { VehiclePicker(state = state, onPick = viewModel::setVehicle) }
            }
            item {
                SummaryCard(state = state)
            }
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedButton(onClick = { export(ExportKind.CSV) }, enabled = !exporting) {
                        Icon(Icons.Filled.TableChart, contentDescription = null)
                        Text(stringResource(R.string.mileage_report_export_csv), modifier = Modifier.padding(start = 8.dp))
                    }
                    OutlinedButton(onClick = { export(ExportKind.PDF) }, enabled = !exporting) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
                        Text(stringResource(R.string.mileage_report_export_pdf), modifier = Modifier.padding(start = 8.dp))
                    }
                    OutlinedButton(onClick = { export(ExportKind.PRINT) }, enabled = !exporting) {
                        Icon(Icons.Filled.Print, contentDescription = null)
                        Text(stringResource(R.string.mileage_report_print), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            item {
                Text(
                    text = stringResource(R.string.mileage_report_trip_list),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (state.trips.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.mileage_report_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.trips, key = { it.id }) { trip ->
                    TripRow(trip = trip, state = state)
                }
            }
        }
    }
}

@Composable
private fun VehiclePicker(state: MileageReportUiState, onPick: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = stringResource(R.string.mileage_report_all_vehicles)
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = state.vehicleId?.let { state.vehicleName(it) } ?: allLabel,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = stringResource(R.string.mileage_report_vehicle))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(allLabel) }, onClick = { expanded = false; onPick(null) })
            state.vehicles.forEach { vehicle ->
                DropdownMenuItem(
                    text = { Text(state.vehicleName(vehicle.id)) },
                    onClick = { expanded = false; onPick(vehicle.id) },
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(state: MileageReportUiState) {
    val unit = state.unitSystem
    val symbol = state.currency.symbol
    val summary = state.summary
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.mileage_report_deductible),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            summary.deductible.forEach { total -> CategoryLine(total, state, showMoney = true) }
            HorizontalDivider()
            SummaryLine(
                title = stringResource(R.string.mileage_report_total_deductible),
                detail = TripUnits.formatDistance(summary.deductibleMiles, unit),
                amount = formatMoney(summary.deductibleAmount, symbol),
                bold = true,
            )
            Text(
                stringResource(R.string.mileage_report_non_deductible),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            summary.nonDeductible.forEach { total -> CategoryLine(total, state, showMoney = false) }
            HorizontalDivider()
            SummaryLine(
                title = stringResource(R.string.mileage_report_total_non_deductible),
                detail = null,
                amount = TripUnits.formatDistance(summary.nonDeductibleMiles, unit),
                bold = true,
            )
            Text(
                stringResource(R.string.mileage_report_non_deductible_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CategoryLine(total: CategoryTotal, state: MileageReportUiState, showMoney: Boolean) {
    val unit = state.unitSystem
    val symbol = state.currency.symbol
    val trips = pluralStringResource(R.plurals.mileage_report_trips, total.trips, total.trips)
    val distance = TripUnits.formatDistance(total.miles, unit)
    val extras = total.tolls + total.parking
    SummaryLine(
        title = stringResource(total.category.labelRes),
        detail = listOfNotNull(
            trips,
            if (showMoney && extras > 0.0) stringResource(R.string.mileage_report_tolls_parking, formatMoney(extras, symbol)) else null,
        ).joinToString(" · "),
        amount = if (showMoney) "$distance · ${formatMoney(total.amount, symbol)}" else distance,
        bold = false,
    )
}

@Composable
private fun SummaryLine(title: String, detail: String?, amount: String, bold: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            )
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            amount,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun TripRow(trip: TripRecord, state: MileageReportUiState) {
    val context = LocalContext.current
    val unit = state.unitSystem
    val amount = TripDeduction.amount(trip, unit)
    val time = TripDates.localTime(trip.startDate)?.let {
        android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(trip.startDate))
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = listOfNotNull(trip.startDate.toDisplayDate(), time).joinToString(" "),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(TripUnits.formatDistance(TripUnits.miles(trip, unit), unit), style = MaterialTheme.typography.titleSmall)
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = listOfNotNull(
                        trip.category.label(),
                        if (state.vehicleId == null) state.vehicleName(trip.vehicleId).ifBlank { null } else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (amount != null) {
                    Text(formatMoney(amount, state.currency.symbol), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (trip.notes.isNotBlank()) {
                Text(trip.notes, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
        }
    }
}

private fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** The CSV text with headers in the app language (DECISIONS D13). */
internal fun buildCsv(state: MileageReportUiState, resources: android.content.res.Resources): String {
    val unit = state.unitSystem.distanceUnit
    val labels = MileageReportCsv.Labels(
        headers = listOf(
            resources.getString(R.string.mileage_csv_date),
            resources.getString(R.string.mileage_csv_time),
            resources.getString(R.string.mileage_csv_vehicle),
            resources.getString(R.string.mileage_csv_category),
            resources.getString(R.string.mileage_csv_notes),
            resources.getString(R.string.mileage_csv_start_odometer, unit),
            resources.getString(R.string.mileage_csv_end_odometer, unit),
            resources.getString(R.string.mileage_csv_distance, unit),
            resources.getString(R.string.mileage_csv_rate, state.currency.code, unit),
            resources.getString(R.string.mileage_csv_tolls, state.currency.code),
            resources.getString(R.string.mileage_csv_parking, state.currency.code),
            resources.getString(R.string.mileage_csv_amount, state.currency.code),
            resources.getString(R.string.mileage_csv_reimbursed),
        ),
        yes = resources.getString(R.string.mileage_csv_yes),
        no = resources.getString(R.string.mileage_csv_no),
        category = { resources.getString(it.labelRes) },
    )
    return MileageReportCsv.build(state.trips, state::vehicleName, state.unitSystem, labels, ZoneId.systemDefault())
}
