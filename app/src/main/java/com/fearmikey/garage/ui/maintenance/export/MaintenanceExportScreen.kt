package com.fearmikey.garage.ui.maintenance.export

import com.fearmikey.garage.ui.util.formatMoney
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.fearmikey.garage.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withTranslation
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.data.local.entity.ChargingRecord
import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.ModificationRecord
import com.fearmikey.garage.data.local.entity.RecallState
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.local.entity.VehiclePartsInfo
import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import com.fearmikey.garage.data.local.entity.VehicleSpecs
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.labelRes
import com.fearmikey.garage.ui.util.localizedTaskName
import com.fearmikey.garage.ui.util.markdownToPlainText
import com.fearmikey.garage.ui.util.taskNameRes
import com.fearmikey.garage.ui.util.toDisplayDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Longest maintenance note the PDF report prints (plain text, characters). */
private const val PDF_NOTES_MAX_LENGTH = 400

private data class FuelEntryItem(
    val date: Long,
    val mileage: Double,
    val type: String,
    val details: String,
    val cost: Double,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MaintenanceExportScreen(
    onBack: () -> Unit,
    viewModel: MaintenanceExportViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // The last generated report (app cache), offered for Share / Print / Open / Save to Downloads.
    var generatedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var generating by remember { mutableStateOf(false) }
    val generatedFile = generatedPath?.let { File(it) }?.takeIf { it.exists() }

    // Changing what goes into the report makes the generated file stale.
    LaunchedEffect(
        uiState.includeMods,
        uiState.includePartsSpecs,
        uiState.includeRecalls,
        uiState.includeFuel,
        uiState.includeResaleSummary,
        uiState.recallStates,
    ) {
        if (!generating) generatedPath = null
    }

    fun showMessage(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val vehicle = uiState.vehicle
        if (vehicle == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else {
            val fileName = ServiceHistoryReport.fileName(vehicle.year, vehicle.make, vehicle.model)
            val vehicleTitle = "${vehicle.year ?: ""} ${vehicle.make} ${vehicle.model} ${vehicle.trim}".trim()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Header Banner Card
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.export_book_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.export_book_desc),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                // Summary Preview Card
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.export_summary_preview),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = vehicleTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        if (vehicle.vin.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.export_vin, vehicle.vin),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        if (uiState.includeResaleSummary) {
                            SummaryRow(
                                label = stringResource(R.string.export_total_investment),
                                value = formatMoney(uiState.totalCareInvestment, uiState.currencySymbol),
                                valueColor = MaterialTheme.colorScheme.primary,
                            )
                        }

                        SummaryRow(
                            label = stringResource(R.string.export_service_records),
                            value = pluralStringResource(
                                R.plurals.export_records_logged,
                                uiState.maintenanceRecords.size,
                                uiState.maintenanceRecords.size,
                            ),
                        )

                        if (uiState.includeMods && uiState.modificationRecords.isNotEmpty()) {
                            SummaryRow(
                                label = stringResource(R.string.export_upgrades_colon),
                                value = pluralStringResource(
                                    R.plurals.export_mods_items,
                                    uiState.modificationRecords.size,
                                    uiState.modificationRecords.size,
                                    formatMoney(uiState.totalModificationCost, uiState.currencySymbol),
                                ),
                            )
                        }

                        if (uiState.includeRecalls) {
                            RecallPreview(uiState)
                        }
                    }
                }

                // Inclusions & Options Card
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.export_included_sections),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )

                        OptionSwitchRow(
                            title = stringResource(R.string.export_upgrades),
                            description = stringResource(R.string.export_upgrades_desc),
                            checked = uiState.includeMods,
                            onCheckedChange = viewModel::toggleIncludeMods,
                        )

                        HorizontalDivider()

                        OptionSwitchRow(
                            title = stringResource(R.string.export_parts),
                            description = stringResource(R.string.export_parts_desc),
                            checked = uiState.includePartsSpecs,
                            onCheckedChange = viewModel::toggleIncludePartsSpecs,
                        )

                        HorizontalDivider()

                        Column {
                            OptionSwitchRow(
                                title = stringResource(R.string.export_recalls),
                                description = stringResource(R.string.export_recalls_desc),
                                checked = uiState.includeRecalls,
                                onCheckedChange = viewModel::toggleIncludeRecalls,
                            )

                            // Per-campaign status: what the owner confirmed by VIN or with a dealer.
                            AnimatedVisibility(visible = uiState.includeRecalls && uiState.recalls.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .padding(top = 12.dp)
                                        .fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HorizontalDivider()
                                    Text(
                                        text = stringResource(R.string.export_recall_mark_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    uiState.recallItems.forEach { item ->
                                        RecallCampaignRow(
                                            item = item,
                                            onStatusChange = { status -> viewModel.setRecallState(item.recall.campaignNumber, status) },
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        OptionSwitchRow(
                            title = stringResource(R.string.export_fuel),
                            description = stringResource(R.string.export_fuel_desc),
                            checked = uiState.includeFuel,
                            onCheckedChange = viewModel::toggleIncludeFuel,
                        )

                        HorizontalDivider()

                        OptionSwitchRow(
                            title = stringResource(R.string.export_resale),
                            description = stringResource(R.string.export_resale_desc),
                            checked = uiState.includeResaleSummary,
                            onCheckedChange = viewModel::toggleIncludeResaleSummary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        generating = true
                        scope.launch {
                            val file = ServiceHistoryActions.reportFile(context, fileName)
                            val success = generatePdf(context, file, uiState)
                            generating = false
                            if (success) {
                                generatedPath = file.absolutePath
                                showMessage(resources.getString(R.string.export_ready_snackbar))
                            } else {
                                generatedPath = null
                                showMessage(resources.getString(R.string.export_generate_failed))
                            }
                        }
                    },
                    enabled = !generating && !uiState.isCheckingRecalls,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (generating) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(stringResource(R.string.export_generate))
                }

                if (generatedFile != null) {
                    ReportReadyCard(
                        fileName = generatedFile.name,
                        onShare = {
                            if (!ServiceHistoryActions.share(context, generatedFile, resources.getString(R.string.export_share_chooser))) {
                                showMessage(resources.getString(R.string.export_no_share_app))
                            }
                        },
                        onPrint = {
                            if (!ServiceHistoryActions.print(context, generatedFile, resources.getString(R.string.export_print_job, vehicleTitle))) {
                                showMessage(resources.getString(R.string.export_print_unavailable))
                            }
                        },
                        onOpen = {
                            if (!ServiceHistoryActions.open(context, generatedFile)) {
                                showMessage(resources.getString(R.string.export_no_pdf_app))
                            }
                        },
                        onSave = {
                            scope.launch {
                                val saved = ServiceHistoryActions.saveToDownloads(context, generatedFile)
                                if (saved != null) {
                                    viewModel.pdfExportNotifier.notifyPdfExported(saved.uri, saved.displayName)
                                    showMessage(resources.getString(R.string.export_saved_downloads, saved.displayName))
                                } else {
                                    showMessage(resources.getString(R.string.export_save_failed))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun OptionSwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** The recall line of the preview: NHTSA lists campaigns per model/year, so it never says "open" for this car unless the owner confirmed it. */
@Composable
private fun RecallPreview(uiState: ExportUiState) {
    val summary = uiState.recallSummary
    val value = when {
        uiState.isCheckingRecalls -> stringResource(R.string.export_checking)
        uiState.recallLookupFailed -> stringResource(R.string.export_recalls_failed)
        summary.total == 0 -> stringResource(R.string.export_recalls_none)
        else -> pluralStringResource(R.plurals.export_recalls_found, summary.total, summary.total)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.export_recall_status), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (uiState.isCheckingRecalls) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        } else if (summary.total == 0 && !uiState.recallLookupFailed) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        } else if (summary.needsAttention > 0) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
        }
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
    if (!uiState.isCheckingRecalls && summary.total > 0) {
        Text(
            text = recallStatusText(summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "3 recall campaigns found for this model/year - check ..." or "1 repaired · 2 not checked". */
@Composable
private fun recallStatusText(summary: RecallReportSummary): String = if (summary.nothingChecked) {
    pluralStringResource(R.plurals.export_recalls_check_hint, summary.total, summary.total)
} else {
    listOfNotNull(
        summary.open.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.export_recall_count_open, it, it) },
        summary.unchecked.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.export_recall_count_unchecked, it, it) },
        summary.repaired.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.export_recall_count_repaired, it, it) },
        summary.notAffected.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.export_recall_count_not_affected, it, it) },
    ).joinToString(" · ")
}

@Composable
private fun RecallReportStatus.label(): String = when (this) {
    RecallReportStatus.UNCHECKED -> stringResource(R.string.export_recall_state_unchecked)
    RecallReportStatus.OPEN -> stringResource(R.string.recalls_state_open)
    RecallReportStatus.REPAIRED -> stringResource(R.string.recalls_state_serviced)
    RecallReportStatus.NOT_AFFECTED -> stringResource(R.string.recalls_state_not_affected)
}

private fun RecallReportStatus.toSavedState(): RecallState? = when (this) {
    RecallReportStatus.UNCHECKED -> null
    RecallReportStatus.OPEN -> RecallState.OPEN
    RecallReportStatus.REPAIRED -> RecallState.SERVICED
    RecallReportStatus.NOT_AFFECTED -> RecallState.DOES_NOT_AFFECT
}

@Composable
private fun RecallCampaignRow(item: RecallReportItem, onStatusChange: (RecallState?) -> Unit) {
    val recall = item.recall
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (item.status == RecallReportStatus.OPEN) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.recalls_campaign, recall.campaignNumber),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    TextButton(
                        onClick = { menuOpen = true },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text(
                            text = item.status.label(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            // Confirmed open: error. Not checked yet: tertiary (a to-do, not an alarm).
                            color = when (item.status) {
                                RecallReportStatus.OPEN -> MaterialTheme.colorScheme.error
                                RecallReportStatus.UNCHECKED -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = stringResource(R.string.export_recall_change_status))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        RecallReportStatus.entries.forEach { status ->
                            DropdownMenuItem(
                                text = { Text(status.label()) },
                                onClick = {
                                    menuOpen = false
                                    if (status != item.status) onStatusChange(status.toSavedState())
                                },
                            )
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.export_component, recall.component),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            if (recall.summary.isNotBlank()) {
                Text(
                    text = recall.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ReportReadyCard(
    fileName: String,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.export_ready_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onShare, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.export_share))
                }
                OutlinedButton(onClick = onPrint, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.export_print))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onOpen, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.export_open))
                }
                OutlinedButton(onClick = onSave, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.export_save_downloads), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

suspend fun generatePdf(
    context: Context,
    file: File,
    uiState: ExportUiState,
): Boolean {
    val vehicle = uiState.vehicle ?: return false
    return generatePdf(
        context = context,
        file = file,
        vehicle = vehicle,
        specs = uiState.specs,
        parts = uiState.parts,
        maintenanceRecords = uiState.maintenanceRecords,
        modificationRecords = uiState.modificationRecords,
        fuelRecords = uiState.fuelRecords,
        chargingRecords = uiState.chargingRecords,
        recallItems = uiState.recallItems,
        recallLookupFailed = uiState.recallLookupFailed,
        documents = uiState.documents,
        currencySymbol = uiState.currencySymbol,
        unitSystem = uiState.unitSystem,
        includeMods = uiState.includeMods,
        includePartsSpecs = uiState.includePartsSpecs,
        includeRecalls = uiState.includeRecalls,
        includeFuel = uiState.includeFuel,
        includeResaleSummary = uiState.includeResaleSummary,
        vehiclePhotoFile = uiState.vehiclePhotoFile,
    )
}

suspend fun generatePdf(
    context: Context,
    file: File,
    vehicle: Vehicle,
    specs: VehicleSpecs? = null,
    parts: VehiclePartsInfo? = null,
    maintenanceRecords: List<MaintenanceRecord> = emptyList(),
    modificationRecords: List<ModificationRecord> = emptyList(),
    fuelRecords: List<FuelRecord> = emptyList(),
    chargingRecords: List<ChargingRecord> = emptyList(),
    recallItems: List<RecallReportItem> = emptyList(),
    recallLookupFailed: Boolean = false,
    documents: VehicleRegistrationInsurance? = null,
    currencySymbol: String = "$",
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    includeMods: Boolean = true,
    includePartsSpecs: Boolean = true,
    includeRecalls: Boolean = true,
    includeFuel: Boolean = false,
    includeResaleSummary: Boolean = false,
    vehiclePhotoFile: File? = null,
): Boolean = withContext(Dispatchers.IO) {
    val document = PdfDocument()

    val pageWidth = 612 // 8.5" x 11" at 72 dpi
    val pageHeight = 792
    val marginLeft = 36f
    val marginRight = 576f
    val marginTop = 36f
    val marginBottom = 752f
    val printWidth = 540f

    val vehicleTitle = "${vehicle.year ?: ""} ${vehicle.make} ${vehicle.model} ${vehicle.trim}".trim()

    val colorSlate800 = Color.rgb(30, 41, 59)
    val colorBlue600 = Color.rgb(37, 99, 235)
    val colorSlate900 = Color.rgb(15, 23, 42)
    val colorSlate700 = Color.rgb(51, 65, 85)
    val colorSlate500 = Color.rgb(100, 116, 139)
    val colorSlate200 = Color.rgb(226, 232, 240)
    val colorSlate100 = Color.rgb(241, 245, 249)
    val colorSlate50 = Color.rgb(248, 250, 252)

    val fillPaint = Paint().apply { style = Paint.Style.FILL }
    val strokePaint = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = colorSlate200 }

    val bannerTitlePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 15f
        color = Color.WHITE
        isAntiAlias = true
    }
    val bannerSubtitlePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        textSize = 9f
        color = Color.rgb(203, 213, 225)
        isAntiAlias = true
    }
    val bannerDatePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 8.5f
        color = Color.rgb(203, 213, 225)
        isAntiAlias = true
        textAlign = Paint.Align.RIGHT
    }

    val sectionTitlePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11f
        color = colorSlate900
        isAntiAlias = true
    }
    val labelPaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 8.5f
        color = colorSlate500
        isAntiAlias = true
    }
    val valueBoldPaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 9.5f
        color = colorSlate900
        isAntiAlias = true
    }
    val valueNormalPaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 9f
        color = colorSlate700
        isAntiAlias = true
    }

    // The report is drawn in the app language; labels vary in length, so values are placed after the
    // measured label and fixed-width table cells are ellipsized instead of overlapping the next column.
    fun str(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)
    fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
        context.resources.getQuantityString(id, count, *args)
    fun fit(text: String, paint: TextPaint, width: Float): String =
        TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()
    fun drawLabeled(c: Canvas, label: String, value: String, x: Float, y: Float, valuePaint: TextPaint, maxWidth: Float) {
        c.drawText(fit(label, labelPaint, maxWidth * 0.6f), x, y, labelPaint)
        val valueX = x + minOf(labelPaint.measureText(label), maxWidth * 0.6f) + 5f
        c.drawText(fit(value, valuePaint, maxWidth - (valueX - x)), valueX, y, valuePaint)
    }
    /** Built-in task names (and descriptions auto-filled with one) are stored in English. */
    fun displayTask(text: String): String = if (taskNameRes(text) != null) context.localizedTaskName(text) else text
    fun recordText(record: MaintenanceRecord): String {
        val text = when {
            (!record.taskName.isNullOrBlank()) && record.description.isNotBlank() && (record.taskName != record.description) ->
                "${displayTask(record.taskName)}: ${record.description}"
            record.description.isNotBlank() -> displayTask(record.description)
            else -> displayTask(record.taskName.orEmpty())
        }
        // Receipts and other files stay in the app; the report notes how many back each entry.
        val attachmentCount = record.attachments.size
        val withAttachments = if (attachmentCount == 0) text else "$text · ${plural(R.plurals.pdf_attachments, attachmentCount, attachmentCount)}"
        // Markdown notes as plain text on their own line, capped so one entry can't outgrow a page.
        val notes = markdownToPlainText(record.notes, maxLength = PDF_NOTES_MAX_LENGTH)
        return if (notes.isEmpty()) withAttachments else "$withAttachments\n$notes"
    }
    val noSummary = str(R.string.pdf_no_summary)
    fun odometerHeader(): String = if (unitSystem == UnitSystem.METRIC) {
        str(R.string.pdf_col_odometer, unitSystem.distanceUnit.uppercase())
    } else {
        str(R.string.pdf_col_mileage)
    }

    val recallSummary = ServiceHistoryReport.summary(recallItems)
    val ymm = "${vehicle.year ?: ""} ${vehicle.make} ${vehicle.model}".trim()
    fun recallStatusLabel(status: RecallReportStatus): String = str(
        when (status) {
            RecallReportStatus.UNCHECKED -> R.string.pdf_recall_status_unchecked
            RecallReportStatus.OPEN -> R.string.pdf_recall_status_open
            RecallReportStatus.REPAIRED -> R.string.pdf_recall_status_repaired
            RecallReportStatus.NOT_AFFECTED -> R.string.pdf_recall_status_not_affected
        },
    )
    // NHTSA lists campaigns per year/make/model, so the note says what the owner confirmed by VIN
    // (the saved per-campaign states) and never calls an unchecked campaign open on this car.
    val recallNote = when {
        recallSummary.total == 0 -> ""
        recallSummary.nothingChecked -> plural(R.plurals.pdf_recalls_check_note, recallSummary.total, recallSummary.total, ymm)
        else -> str(
            R.string.pdf_recalls_status_note,
            ymm,
            listOfNotNull(
                recallSummary.open.takeIf { it > 0 }?.let { plural(R.plurals.export_recall_count_open, it, it) },
                recallSummary.unchecked.takeIf { it > 0 }?.let { plural(R.plurals.export_recall_count_unchecked, it, it) },
                recallSummary.repaired.takeIf { it > 0 }?.let { plural(R.plurals.export_recall_count_repaired, it, it) },
                recallSummary.notAffected.takeIf { it > 0 }?.let { plural(R.plurals.export_recall_count_not_affected, it, it) },
            ).joinToString(" · "),
        )
    }
    val recallNotePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 8.5f
        color = colorSlate700
        isAntiAlias = true
    }
    val recallNoteLayout = StaticLayout.Builder.obtain(recallNote, 0, recallNote.length, recallNotePaint, printWidth.toInt())
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.1f)
        .setIncludePad(false)
        .build()
    /** Open and unchecked campaigns print their summary; repaired / not-applying ones one line each. */
    fun recallShowsSummary(item: RecallReportItem): Boolean =
        (item.status == RecallReportStatus.OPEN) || (item.status == RecallReportStatus.UNCHECKED)
    fun recallSummaryLayout(item: RecallReportItem, paint: TextPaint): StaticLayout {
        val summaryText = item.recall.summary.ifBlank { noSummary }
        return StaticLayout.Builder.obtain(summaryText, 0, summaryText.length, paint, 510)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.1f)
            .setIncludePad(false)
            .build()
    }
    fun recallItemHeight(item: RecallReportItem, paint: TextPaint): Float =
        if (recallShowsSummary(item)) maxOf(32f, recallSummaryLayout(item, paint).height.toFloat() + 24f) else 20f

    // Registration / insurance expiration dates, when saved (no policy numbers or plates).
    val documentsLine = listOfNotNull(
        documents?.registrationExpiration?.let { str(R.string.pdf_registration_expires, it.toDisplayDate()) },
        documents?.insuranceExpiration?.let { str(R.string.pdf_insurance_expires, it.toDisplayDate()) },
    ).joinToString("   ·   ")

    // --- PASS 1: Calculate total pages ---
    var totalPages = 1
    var calcY = marginTop

    fun checkCalcOverflow(needed: Float) {
        if (calcY + needed > marginBottom) {
            totalPages++
            calcY = marginTop + 34f
        }
    }

    calcY += 56f + 12f // Cover banner
    calcY += 126f + 12f // Overview card
    if (documentsLine.isNotEmpty()) calcY += 24f // Registration / insurance line
    if (includeResaleSummary) calcY += 68f + 12f // Care investment card

    val warnTextPaintCalc = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 8.5f
    }
    if (includeRecalls) {
        if (recallLookupFailed || recallItems.isEmpty()) {
            checkCalcOverflow(44f)
            calcY += 38f + 12f
        } else {
            checkCalcOverflow(60f + recallNoteLayout.height)
            calcY += 22f + recallNoteLayout.height + 8f
            for (item in recallItems) {
                val itemHeight = recallItemHeight(item, warnTextPaintCalc)
                checkCalcOverflow(itemHeight + 6f)
                calcY += itemHeight + 6f
            }
            calcY += 8f
        }
    }

    if (includePartsSpecs && parts != null && !parts.isEmpty()) {
        checkCalcOverflow(80f)
        calcY += 16f
        val partsItemsCount = listOfNotNull(
            parts.oilViscosity, parts.oilCapacity, parts.oilFilterPartNumber,
            parts.sparkPlugPartNumber, parts.sparkPlugGap, parts.tireSizeFront,
            parts.tireSizeRear, parts.tirePsiFront, parts.tirePsiRear,
            parts.wiperBladeSizeDriver, parts.wiperBladeSizePassenger, parts.wiperBladeSizeRear,
        ).count { it.isNotBlank() }

        if (partsItemsCount > 0) {
            val gridCols = 3
            var itemIdx = 0
            while (itemIdx < partsItemsCount) {
                checkCalcOverflow(20f)
                if ((itemIdx % gridCols == gridCols - 1) || (itemIdx == partsItemsCount - 1)) {
                    calcY += 24f
                }
                itemIdx++
            }
            calcY += 8f
        }
    }

    if (includeMods && modificationRecords.isNotEmpty()) {
        checkCalcOverflow(80f)
        calcY += 16f
        checkCalcOverflow(22f)
        calcY += 20f
        repeat(modificationRecords.size) {
            checkCalcOverflow(20f)
            calcY += 18f
        }
        calcY += 12f
    }

    if (includeFuel && (fuelRecords.isNotEmpty() || chargingRecords.isNotEmpty())) {
        checkCalcOverflow(80f)
        calcY += 16f
        checkCalcOverflow(22f)
        calcY += 20f
        val fuelCount = fuelRecords.size + chargingRecords.size
        repeat(fuelCount) {
            checkCalcOverflow(20f)
            calcY += 18f
        }
        calcY += 12f
    }

    checkCalcOverflow(80f)
    calcY += 16f
    checkCalcOverflow(20f)
    calcY += 20f

    if (maintenanceRecords.isEmpty()) {
        calcY += 24f
    } else {
        val bodyTextPaintCalc = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 8.5f
        }
        for (record in maintenanceRecords) {
            val taskText = recordText(record)

            val staticLayout = StaticLayout.Builder.obtain(taskText, 0, taskText.length, bodyTextPaintCalc, 260)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.1f)
                .setIncludePad(false)
                .build()

            val rowHeight = maxOf(18f, staticLayout.height.toFloat() + 6f)
            checkCalcOverflow(rowHeight)
            calcY += rowHeight
        }
    }

    // --- PASS 2: Render PDF pages ---
    var pageNumber = 1
    var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
    var page = document.startPage(pageInfo)
    var canvas = page.canvas

    var yPos = marginTop

    fun drawFooter(c: Canvas, pNum: Int) {
        val linePaint = Paint().apply { color = colorSlate200; strokeWidth = 0.8f }
        c.drawLine(marginLeft, 760f, marginRight, 760f, linePaint)

        val fText = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 8f
            color = colorSlate500
            isAntiAlias = true
        }
        c.drawText(str(R.string.pdf_footer), marginLeft, 772f, fText)

        val pText = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8f
            color = colorSlate500
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }
        c.drawText(str(R.string.pdf_page_of, pNum, totalPages), marginRight, 772f, pText)
    }

    fun drawSubpageHeader(c: Canvas) {
        fillPaint.color = colorSlate800
        c.drawRect(marginLeft, marginTop, marginRight, marginTop + 24f, fillPaint)

        val hText = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 9f
            color = Color.WHITE
            isAntiAlias = true
        }
        c.drawText(fit(str(R.string.pdf_header_continued_title, vehicleTitle), hText, printWidth - 90f), marginLeft + 8f, marginTop + 16f, hText)

        val cText = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 8f
            color = Color.rgb(203, 213, 225)
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }
        c.drawText(str(R.string.pdf_continued), marginRight - 8f, marginTop + 16f, cText)

        val lineP = Paint().apply { color = colorBlue600; strokeWidth = 2f }
        c.drawLine(marginLeft, marginTop + 25f, marginRight, marginTop + 25f, lineP)
    }

    fun checkPageOverflow(needed: Float): Boolean {
        if (yPos + needed > marginBottom) {
            drawFooter(canvas, pageNumber)
            document.finishPage(page)

            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            yPos = marginTop

            drawSubpageHeader(canvas)
            yPos += 34f
            return true
        }
        return false
    }

    // --- 1. COVER BANNER ---
    fillPaint.color = colorSlate800
    val bannerRect = RectF(marginLeft, yPos, marginRight, yPos + 54f)
    canvas.drawRoundRect(bannerRect, 6f, 6f, fillPaint)

    canvas.drawText(fit(str(R.string.pdf_banner_title), bannerTitlePaint, printWidth - 170f), marginLeft + 12f, yPos + 24f, bannerTitlePaint)
    val bannerSubtitle = str(if (includeResaleSummary) R.string.pdf_banner_subtitle_resale else R.string.pdf_banner_subtitle)
    canvas.drawText(fit(bannerSubtitle, bannerSubtitlePaint, printWidth - 24f), marginLeft + 12f, yPos + 40f, bannerSubtitlePaint)
    val formattedToday = System.currentTimeMillis().toDisplayDate()
    canvas.drawText(str(R.string.pdf_generated, formattedToday), marginRight - 12f, yPos + 24f, bannerDatePaint)

    yPos += 56f
    val accentLinePaint = Paint().apply { color = colorBlue600; strokeWidth = 2.5f }
    canvas.drawLine(marginLeft, yPos, marginRight, yPos, accentLinePaint)
    yPos += 12f

    // --- 2. VEHICLE OVERVIEW CARD ---
    val cardTop = yPos
    val cardHeight = 126f
    val cardRect = RectF(marginLeft, cardTop, marginRight, cardTop + cardHeight)

    fillPaint.color = colorSlate50
    canvas.drawRoundRect(cardRect, 6f, 6f, fillPaint)
    strokePaint.color = colorSlate200
    canvas.drawRoundRect(cardRect, 6f, 6f, strokePaint)

    var contentX = marginLeft + 12f

    if (vehiclePhotoFile != null && vehiclePhotoFile.exists()) {
        try {
            val bitmap = BitmapFactory.decodeFile(vehiclePhotoFile.absolutePath)
            if (bitmap != null) {
                val imgFrame = RectF(marginLeft + 10f, cardTop + 10f, marginLeft + 140f, cardTop + 98f)
                canvas.drawRoundRect(imgFrame, 4f, 4f, strokePaint)
                val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
                canvas.drawBitmap(bitmap, srcRect, imgFrame, null)
                bitmap.recycle()
                contentX = marginLeft + 150f
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    val titlePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 13.5f
        color = colorSlate900
        isAntiAlias = true
    }
    canvas.drawText(vehicleTitle, contentX, cardTop + 24f, titlePaint)

    val allMileages = (listOfNotNull(vehicle.initialMileage) + maintenanceRecords.map { it.mileage } + fuelRecords.map { it.mileage } + chargingRecords.map { it.mileage })
        .filter { it > 0 }
    val maxMileage = allMileages.maxOrNull()
    val minMileage = allMileages.minOrNull()

    val notRecorded = str(R.string.pdf_not_recorded)
    val formattedMileage = maxMileage?.let { UnitConverter.formatDistance(it, unitSystem) } ?: notRecorded

    val col1X = contentX
    val col2X = contentX + (marginRight - contentX) / 2f + 10f
    val col1Width = col2X - col1X - 8f
    val col2Width = marginRight - 12f - col2X
    val isMetric = unitSystem == UnitSystem.METRIC

    drawLabeled(canvas, str(R.string.pdf_label_vin), vehicle.vin.ifBlank { str(R.string.pdf_not_specified) }, col1X, cardTop + 44f, valueBoldPaint, col1Width)

    val currentLabel = str(if (isMetric) R.string.pdf_label_current_odometer else R.string.pdf_label_current_mileage)
    drawLabeled(canvas, currentLabel, formattedMileage, col2X, cardTop + 44f, valueBoldPaint, col2Width)

    // FWD/RWD/AWD/4WD read the same in every language; only "Unknown" is translated (see EnumLabels).
    val drivetrainDisplay = if (vehicle.drivetrain == com.fearmikey.garage.data.local.entity.Drivetrain.UNKNOWN) {
        str(R.string.drivetrain_unknown)
    } else {
        vehicle.drivetrain.displayName
    }
    drawLabeled(canvas, str(R.string.pdf_label_drivetrain), drivetrainDisplay, col1X, cardTop + 62f, valueNormalPaint, col1Width)

    val transDisplay = listOfNotNull(specs?.transmissionStyle, specs?.transmissionSpeeds?.let { str(R.string.pdf_transmission_speeds, it) }).joinToString(" ")
        .ifBlank { str(R.string.pdf_standard) }
    drawLabeled(canvas, str(R.string.pdf_label_transmission), transDisplay, col2X, cardTop + 62f, valueNormalPaint, col2Width)

    val engineDisplay = listOfNotNull(specs?.displacementL?.let { "${it}L" }, specs?.engineCylinders?.let { str(R.string.pdf_engine_cylinders, it) }, specs?.engineHp?.let { "($it hp)" }).joinToString(" ")
        .ifBlank { str(R.string.pdf_standard_engine) }
    drawLabeled(canvas, str(R.string.pdf_label_engine), engineDisplay, col1X, cardTop + 80f, valueNormalPaint, col1Width)

    // The fuel type comes from the NHTSA decode (English) or the user; it's shown as stored.
    val fuelDisplay = specs?.fuelType ?: str(R.string.pdf_not_specified)
    drawLabeled(canvas, str(R.string.pdf_label_fuel_type), fuelDisplay, col2X, cardTop + 80f, valueNormalPaint, col2Width)

    val purchasedDisplay = str(if (vehicle.purchasedNew) R.string.vehicle_condition_new else R.string.vehicle_condition_used)
    drawLabeled(canvas, str(R.string.pdf_label_purchased), purchasedDisplay, col1X, cardTop + 98f, valueNormalPaint, col1Width)

    val initialLabel = str(if (isMetric) R.string.pdf_label_initial_odometer else R.string.pdf_label_initial_mileage)
    val initialDisplay = vehicle.initialMileage?.let { UnitConverter.formatDistance(it, unitSystem) } ?: notRecorded
    drawLabeled(canvas, initialLabel, initialDisplay, col2X, cardTop + 98f, valueNormalPaint, col2Width)

    if (specs != null && (specs.bodyClass != null || specs.manufacturer != null)) {
        val extraDisplay = listOfNotNull(specs.bodyClass, specs.manufacturer).joinToString(" • ")
        drawLabeled(canvas, str(R.string.pdf_label_specs), extraDisplay, col1X, cardTop + 116f, valueNormalPaint, marginRight - 12f - col1X)
    }

    yPos = cardTop + cardHeight + 12f

    if (documentsLine.isNotEmpty()) {
        canvas.drawText(fit(documentsLine, valueNormalPaint, printWidth - 16f), marginLeft + 8f, yPos + 4f, valueNormalPaint)
        yPos += 24f
    }

    // --- 3. TOTAL CARE INVESTMENT SUMMARY CARD (resale summary only) ---
    if (includeResaleSummary) {
    val totalMaintCost = maintenanceRecords.sumOf { it.cost }
    val totalModCost = if (includeMods) modificationRecords.sumOf { it.cost } else 0.0
    val totalCareInvestment = totalMaintCost + totalModCost

    val summaryHeight = 68f
    val summaryRect = RectF(marginLeft, yPos, marginRight, yPos + summaryHeight)

    fillPaint.color = colorSlate50
    canvas.drawRoundRect(summaryRect, 6f, 6f, fillPaint)
    strokePaint.color = colorBlue600
    strokePaint.strokeWidth = 1.2f
    canvas.drawRoundRect(summaryRect, 6f, 6f, strokePaint)
    strokePaint.strokeWidth = 1f

    val summaryTitlePaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 9.5f
        color = colorBlue600
        isAntiAlias = true
    }
    canvas.drawText(str(R.string.pdf_summary_title), marginLeft + 12f, yPos + 18f, summaryTitlePaint)

    val metricWidth = (printWidth - 24f) / 4f
    val metricTextWidth = metricWidth - 6f
    val metricSubPaint = TextPaint(bannerSubtitlePaint).apply { color = colorSlate500 }

    var mX = marginLeft + 12f
    canvas.drawText(fit(str(R.string.pdf_total_investment), labelPaint, metricTextWidth), mX, yPos + 32f, labelPaint)
    val totalValPaint = TextPaint().apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 12.5f
        color = colorSlate900
        isAntiAlias = true
    }
    canvas.drawText(formatMoney(totalCareInvestment, currencySymbol), mX, yPos + 48f, totalValPaint)

    mX += metricWidth
    canvas.drawText(fit(str(R.string.pdf_maintenance_care), labelPaint, metricTextWidth), mX, yPos + 32f, labelPaint)
    canvas.drawText(formatMoney(totalMaintCost, currencySymbol), mX, yPos + 47f, valueBoldPaint)
    val recordsLogged = plural(R.plurals.pdf_records_logged, maintenanceRecords.size, maintenanceRecords.size)
    canvas.drawText(fit(recordsLogged, metricSubPaint, metricTextWidth), mX, yPos + 58f, metricSubPaint)

    mX += metricWidth
    canvas.drawText(fit(str(R.string.pdf_upgrades_mods), labelPaint, metricTextWidth), mX, yPos + 32f, labelPaint)
    canvas.drawText(formatMoney(totalModCost, currencySymbol), mX, yPos + 47f, valueBoldPaint)
    val itemsInstalled = plural(R.plurals.pdf_installed_items, modificationRecords.size, modificationRecords.size)
    canvas.drawText(fit(itemsInstalled, metricSubPaint, metricTextWidth), mX, yPos + 58f, metricSubPaint)

    mX += metricWidth
    canvas.drawText(fit(str(R.string.pdf_logged_range), labelPaint, metricTextWidth), mX, yPos + 32f, labelPaint)
    // No logged readings: "Not recorded", never "0 mi" (0 means not recorded, DECISIONS D11).
    val startStr = minMileage?.let { UnitConverter.formatDistance(it, unitSystem) } ?: notRecorded
    canvas.drawText(fit(startStr, valueBoldPaint, metricTextWidth), mX, yPos + 47f, valueBoldPaint)
    if (minMileage != null) {
        canvas.drawText(fit(str(R.string.pdf_range_to, formattedMileage), metricSubPaint, metricTextWidth), mX, yPos + 58f, metricSubPaint)
    }

    yPos += summaryHeight + 12f
    }

    // --- 4. RECALL CAMPAIGNS ---
    if (includeRecalls) {
        if (recallLookupFailed || recallItems.isEmpty()) {
            checkPageOverflow(44f)
            val recallHeight = 38f
            val recallRect = RectF(marginLeft, yPos, marginRight, yPos + recallHeight)

            // Not reached: neutral gray, and it says so instead of "none found".
            val textColor = if (recallLookupFailed) colorSlate700 else Color.rgb(4, 120, 87)
            val bgPaint = Paint().apply { color = if (recallLookupFailed) colorSlate100 else Color.rgb(236, 253, 245); style = Paint.Style.FILL }
            val borderPaint = Paint().apply { color = if (recallLookupFailed) colorSlate500 else textColor; style = Paint.Style.STROKE; strokeWidth = 1f }

            canvas.drawRoundRect(recallRect, 6f, 6f, bgPaint)
            canvas.drawRoundRect(recallRect, 6f, 6f, borderPaint)

            val clearTextPaint = TextPaint().apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textSize = 9.5f
                color = textColor
                isAntiAlias = true
            }
            val title = str(if (recallLookupFailed) R.string.pdf_recalls_not_checked else R.string.pdf_recalls_clear)
            canvas.drawText(fit(title, clearTextPaint, printWidth - 24f), marginLeft + 12f, yPos + 16f, clearTextPaint)

            val subClearPaint = TextPaint().apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textSize = 8.5f
                color = textColor
                isAntiAlias = true
            }
            val detailMsg = str(if (recallLookupFailed) R.string.pdf_recalls_not_checked_detail else R.string.pdf_recalls_verified_none, ymm)
            canvas.drawText(fit(detailMsg, subClearPaint, printWidth - 24f), marginLeft + 12f, yPos + 28f, subClearPaint)

            yPos += recallHeight + 12f
        } else {
            checkPageOverflow(60f + recallNoteLayout.height)
            yPos += 6f

            val attention = recallSummary.needsAttention > 0
            val headColor = if (recallSummary.open > 0) Color.rgb(185, 28, 28) else if (attention) Color.rgb(146, 64, 14) else colorSlate900
            val recallsTitlePaint = TextPaint(sectionTitlePaint).apply { color = headColor }
            canvas.drawText(
                fit(plural(R.plurals.pdf_recalls_found_title, recallSummary.total, recallSummary.total), recallsTitlePaint, printWidth),
                marginLeft,
                yPos,
                recallsTitlePaint,
            )
            yPos += 4f
            val lineP = Paint().apply { color = headColor; strokeWidth = 1f }
            canvas.drawLine(marginLeft, yPos, marginRight, yPos, lineP)
            yPos += 8f
            canvas.withTranslation(marginLeft, yPos) { recallNoteLayout.draw(this) }
            yPos += recallNoteLayout.height + 8f

            for (item in recallItems) {
                // Open (confirmed): red. Not checked: amber. Repaired / doesn't apply: gray.
                val (bg, fg) = when (item.status) {
                    RecallReportStatus.OPEN -> Color.rgb(254, 242, 242) to Color.rgb(153, 27, 27)
                    RecallReportStatus.UNCHECKED -> Color.rgb(255, 251, 235) to Color.rgb(146, 64, 14)
                    RecallReportStatus.REPAIRED, RecallReportStatus.NOT_AFFECTED -> colorSlate50 to colorSlate700
                }
                val itemBgPaint = Paint().apply { color = bg; style = Paint.Style.FILL }
                val itemStrokePaint = Paint().apply { color = fg; style = Paint.Style.STROKE; strokeWidth = 0.8f }
                val itemTitlePaint = TextPaint().apply {
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textSize = 9f
                    color = fg
                    isAntiAlias = true
                }
                val itemStatusPaint = TextPaint(itemTitlePaint).apply { textAlign = Paint.Align.RIGHT; textSize = 8f }
                val itemTextPaint = TextPaint().apply {
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    textSize = 8.5f
                    color = fg
                    isAntiAlias = true
                }

                val itemHeight = recallItemHeight(item, itemTextPaint)
                checkPageOverflow(itemHeight + 6f)

                val itemRect = RectF(marginLeft, yPos, marginRight, yPos + itemHeight)
                canvas.drawRoundRect(itemRect, 4f, 4f, itemBgPaint)
                canvas.drawRoundRect(itemRect, 4f, 4f, itemStrokePaint)

                val statusText = recallStatusLabel(item.status)
                val statusWidth = itemStatusPaint.measureText(statusText)
                canvas.drawText(statusText, marginRight - 10f, yPos + 13f, itemStatusPaint)
                val titleStr = fit(str(R.string.pdf_recall_item, item.recall.campaignNumber, item.recall.component), itemTitlePaint, printWidth - 36f - statusWidth)
                canvas.drawText(titleStr, marginLeft + 10f, yPos + 13f, itemTitlePaint)

                if (recallShowsSummary(item)) {
                    val layout = recallSummaryLayout(item, itemTextPaint)
                    canvas.withTranslation(marginLeft + 18f, yPos + 20f) { layout.draw(this) }
                }

                yPos += itemHeight + 6f
            }
            yPos += 8f
        }
    }

    // --- 5. PARTS & FLUID SPECIFICATIONS ---
    if (includePartsSpecs && parts != null && !parts.isEmpty()) {
        checkPageOverflow(80f)

        canvas.drawText(str(R.string.pdf_parts_title), marginLeft, yPos, sectionTitlePaint)
        yPos += 4f
        val lineP = Paint().apply { color = colorSlate200; strokeWidth = 1f }
        canvas.drawLine(marginLeft, yPos, marginRight, yPos, lineP)
        yPos += 12f

        val partsItems = buildList {
            parts.oilViscosity?.takeIf { it.isNotBlank() }?.let { add(str(R.string.parts_oil_viscosity) to it) }
            parts.oilCapacity?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatOilCapacity(it, unitSystem)?.let { formatted -> add(str(R.string.parts_oil_capacity) to formatted) } }
            parts.oilFilterPartNumber?.takeIf { it.isNotBlank() }?.let { add(str(R.string.parts_oil_filter_num) to it) }
            parts.sparkPlugPartNumber?.takeIf { it.isNotBlank() }?.let { add(str(R.string.parts_spark_plug_num) to it) }
            parts.sparkPlugGap?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatSparkPlugGap(it, unitSystem)?.let { formatted -> add(str(R.string.parts_spark_plug_gap) to formatted) } }
            parts.tireSizeFront?.takeIf { it.isNotBlank() }?.let { add(str(R.string.parts_front_tire_size) to it) }
            parts.tireSizeRear?.takeIf { it.isNotBlank() }?.let { add(str(R.string.parts_rear_tire_size) to it) }
            parts.tirePsiFront?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatTirePressure(it, unitSystem)?.let { formatted -> add(str(R.string.parts_front_tire_psi) to formatted) } }
            parts.tirePsiRear?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatTirePressure(it, unitSystem)?.let { formatted -> add(str(R.string.parts_rear_tire_psi) to formatted) } }
            parts.wiperBladeSizeDriver?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatWiperSize(it, unitSystem)?.let { formatted -> add(str(R.string.parts_driver_wiper) to formatted) } }
            parts.wiperBladeSizePassenger?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatWiperSize(it, unitSystem)?.let { formatted -> add(str(R.string.parts_passenger_wiper) to formatted) } }
            parts.wiperBladeSizeRear?.takeIf { it.isNotBlank() }?.let { UnitConverter.formatWiperSize(it, unitSystem)?.let { formatted -> add(str(R.string.parts_rear_wiper) to formatted) } }
        }

        if (partsItems.isNotEmpty()) {
            val gridCols = 3
            val colW = printWidth / gridCols
            var itemIdx = 0
            while (itemIdx < partsItems.size) {
                checkPageOverflow(20f)
                val cX = marginLeft + (itemIdx % gridCols) * colW
                val (lbl, valStr) = partsItems[itemIdx]

                canvas.drawText(fit(lbl.uppercase(), labelPaint, colW - 8f), cX, yPos, labelPaint)
                canvas.drawText(fit(valStr, valueBoldPaint, colW - 8f), cX, yPos + 12f, valueBoldPaint)

                if ((itemIdx % gridCols == gridCols - 1) || (itemIdx == partsItems.size - 1)) {
                    yPos += 24f
                }
                itemIdx++
            }
            yPos += 8f
        }
    }

    // --- 6. UPGRADES & MODIFICATIONS TABLE ---
    if (includeMods && modificationRecords.isNotEmpty()) {
        checkPageOverflow(80f)

        canvas.drawText(str(R.string.pdf_mods_title), marginLeft, yPos, sectionTitlePaint)
        yPos += 4f
        val lineP = Paint().apply { color = colorSlate200; strokeWidth = 1f }
        canvas.drawLine(marginLeft, yPos, marginRight, yPos, lineP)
        yPos += 12f

        checkPageOverflow(22f)
        fillPaint.color = colorSlate800
        canvas.drawRect(marginLeft, yPos, marginRight, yPos + 18f, fillPaint)

        val tblHeaderPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = Color.WHITE
            isAntiAlias = true
        }
        canvas.drawText(fit(str(R.string.pdf_col_date), tblHeaderPaint, 58f), marginLeft + 8f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_item), tblHeaderPaint, 154f), marginLeft + 70f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_category), tblHeaderPaint, 86f), marginLeft + 230f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_description), tblHeaderPaint, 164f), marginLeft + 320f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_cost), tblHeaderPaint, 46f), marginRight - 48f, yPos + 12f, tblHeaderPaint)

        yPos += 20f

        for ((idx, mod) in modificationRecords.sortedByDescending { it.date }.withIndex()) {
            checkPageOverflow(20f)

            if (idx % 2 == 1) {
                fillPaint.color = colorSlate100
                canvas.drawRect(marginLeft, yPos - 2f, marginRight, yPos + 16f, fillPaint)
            }

            canvas.drawText(mod.date.toDisplayDate(), marginLeft + 8f, yPos + 10f, valueNormalPaint)
            canvas.drawText(fit(mod.title, valueBoldPaint, 154f), marginLeft + 70f, yPos + 10f, valueBoldPaint)
            canvas.drawText(fit(str(mod.category.labelRes), valueNormalPaint, 86f), marginLeft + 230f, yPos + 10f, valueNormalPaint)
            // The part number (if any) leads the description column, like the server's report.
            val modDetails = listOfNotNull(
                mod.partNumber.trim().takeIf { it.isNotEmpty() }?.let { "#$it" },
                mod.description.replace('\n', ' ').takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            canvas.drawText(fit(modDetails, valueNormalPaint, 164f), marginLeft + 320f, yPos + 10f, valueNormalPaint)
            val costStr = formatMoney(mod.cost, currencySymbol)
            canvas.drawText(costStr, marginRight - 48f, yPos + 10f, valueBoldPaint)

            yPos += 18f
        }
        yPos += 12f
    }

    // --- 6.5. FUEL & CHARGING HISTORY LOG ---
    if (includeFuel && (fuelRecords.isNotEmpty() || chargingRecords.isNotEmpty())) {
        checkPageOverflow(80f)

        canvas.drawText(str(R.string.pdf_fuel_title), marginLeft, yPos, sectionTitlePaint)
        yPos += 4f
        val lineP = Paint().apply { color = colorSlate200; strokeWidth = 1f }
        canvas.drawLine(marginLeft, yPos, marginRight, yPos, lineP)
        yPos += 12f

        checkPageOverflow(22f)
        fillPaint.color = colorSlate800
        canvas.drawRect(marginLeft, yPos, marginRight, yPos + 18f, fillPaint)

        val tblHeaderPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = Color.WHITE
            isAntiAlias = true
        }
        val odoHeader = odometerHeader()
        canvas.drawText(fit(str(R.string.pdf_col_date), tblHeaderPaint, 60f), marginLeft + 8f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(odoHeader, tblHeaderPaint, 62f), marginLeft + 72f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_type), tblHeaderPaint, 83f), marginLeft + 138f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_details), tblHeaderPaint, 240f), marginLeft + 225f, yPos + 12f, tblHeaderPaint)

        val rightHeaderPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = Color.WHITE
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(str(R.string.pdf_col_cost), marginRight - 8f, yPos + 12f, rightHeaderPaint)
        yPos += 20f

        val fuelType = str(R.string.cost_fuel_fillup)
        val chargingType = str(R.string.cost_ev_charging)
        val combinedFuelEntries = buildList {
            fuelRecords.forEach { add(FuelEntryItem(it.date, it.mileage, fuelType, UnitConverter.formatVolume(it.gallons, unitSystem), it.totalCost)) }
            chargingRecords.forEach { add(FuelEntryItem(it.date, it.mileage, chargingType, "%.1f kWh".format(it.kwhAdded), it.totalCost)) }
        }.sortedByDescending { it.date }

        val rightCostPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = colorSlate900
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }

        for ((idx, entry) in combinedFuelEntries.withIndex()) {
            checkPageOverflow(20f)
            if (idx % 2 == 1) {
                fillPaint.color = colorSlate100
                canvas.drawRect(marginLeft, yPos - 1f, marginRight, yPos + 16f, fillPaint)
            }
            canvas.drawText(entry.date.toDisplayDate(), marginLeft + 8f, yPos + 10f, valueNormalPaint)
            // Unknown odometer (stored as 0) prints a dash, like the service table.
            val entryDistance = ServiceHistoryReport.knownDistance(entry.mileage)?.let { UnitConverter.formatDistance(it, unitSystem) } ?: "\u2014"
            canvas.drawText(entryDistance, marginLeft + 72f, yPos + 10f, valueNormalPaint)
            canvas.drawText(fit(entry.type, valueNormalPaint, 83f), marginLeft + 138f, yPos + 10f, valueNormalPaint)
            canvas.drawText(fit(entry.details, valueNormalPaint, 240f), marginLeft + 225f, yPos + 10f, valueNormalPaint)
            val costStr = formatMoney(entry.cost, currencySymbol)
            canvas.drawText(costStr, marginRight - 8f, yPos + 10f, rightCostPaint)
            yPos += 18f
        }
        yPos += 12f
    }

    // --- 7. CONTINUOUS SERVICE HISTORY LOG ---
    checkPageOverflow(80f)

    canvas.drawText(str(R.string.pdf_service_title), marginLeft, yPos, sectionTitlePaint)
    yPos += 4f
    val lineP = Paint().apply { color = colorSlate200; strokeWidth = 1f }
    canvas.drawLine(marginLeft, yPos, marginRight, yPos, lineP)
    yPos += 12f

    fun drawMaintenanceTableHeader() {
        fillPaint.color = colorSlate800
        canvas.drawRect(marginLeft, yPos, marginRight, yPos + 18f, fillPaint)

        val tblHeaderPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = Color.WHITE
            isAntiAlias = true
        }
        val odoHeader = odometerHeader()
        canvas.drawText(fit(str(R.string.pdf_col_date), tblHeaderPaint, 60f), marginLeft + 8f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(odoHeader, tblHeaderPaint, 62f), marginLeft + 72f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_category), tblHeaderPaint, 83f), marginLeft + 138f, yPos + 12f, tblHeaderPaint)
        canvas.drawText(fit(str(R.string.pdf_col_service), tblHeaderPaint, 240f), marginLeft + 225f, yPos + 12f, tblHeaderPaint)

        val rightHeaderPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = Color.WHITE
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(str(R.string.pdf_col_cost), marginRight - 8f, yPos + 12f, rightHeaderPaint)
        yPos += 20f
    }

    drawMaintenanceTableHeader()

    if (maintenanceRecords.isEmpty()) {
        canvas.drawText(str(R.string.pdf_no_maintenance), marginLeft + 8f, yPos + 12f, valueNormalPaint)
        yPos += 24f
    } else {
        val bodyTextPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textSize = 8.5f
            color = colorSlate700
            isAntiAlias = true
        }

        val rightCostPaint = TextPaint().apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 8.5f
            color = colorSlate900
            isAntiAlias = true
            textAlign = Paint.Align.RIGHT
        }

        val descWidth = 260

        for ((idx, record) in maintenanceRecords.sortedByDescending { it.date }.withIndex()) {
            val taskText = recordText(record)

            val staticLayout = StaticLayout.Builder.obtain(taskText, 0, taskText.length, bodyTextPaint, descWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 1.1f)
                .setIncludePad(false)
                .build()

            val rowHeight = maxOf(18f, staticLayout.height.toFloat() + 6f)

            if (yPos + rowHeight > marginBottom) {
                drawFooter(canvas, pageNumber)
                document.finishPage(page)

                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                page = document.startPage(pageInfo)
                canvas = page.canvas
                yPos = marginTop

                drawSubpageHeader(canvas)
                yPos += 34f
                drawMaintenanceTableHeader()
            }

            if (idx % 2 == 1) {
                fillPaint.color = colorSlate100
                canvas.drawRect(marginLeft, yPos - 1f, marginRight, yPos + rowHeight - 1f, fillPaint)
            }

            canvas.drawText(record.date.toDisplayDate(), marginLeft + 8f, yPos + 11f, valueNormalPaint)
            // Unknown mileage (blank field, stored as 0) prints a dash, not "0 mi".
            val miStr = ServiceHistoryReport.knownDistance(record.mileage)?.let { UnitConverter.formatDistance(it, unitSystem) } ?: "\u2014"
            canvas.drawText(miStr, marginLeft + 72f, yPos + 11f, valueNormalPaint)
            canvas.drawText(fit(str(record.category.labelRes), valueNormalPaint, 83f), marginLeft + 138f, yPos + 11f, valueNormalPaint)

            canvas.withTranslation(marginLeft + 225f, yPos + 3f) {
                staticLayout.draw(this)
            }

            val costStr = formatMoney(record.cost, currencySymbol)
            canvas.drawText(costStr, marginRight - 8f, yPos + 11f, rightCostPaint)

            yPos += rowHeight
        }
    }

    drawFooter(canvas, pageNumber)
    document.finishPage(page)

    var success = false
    try {
        file.parentFile?.mkdirs()
        file.outputStream().use { output ->
            document.writeTo(output)
            success = true
        }
    } catch (e: Exception) {
        e.printStackTrace()
    } finally {
        document.close()
    }
    success
}
