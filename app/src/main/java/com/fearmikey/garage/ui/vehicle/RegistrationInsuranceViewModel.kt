package com.fearmikey.garage.ui.vehicle

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.inspection.InspectionDraft
import com.fearmikey.garage.data.inspection.InspectionRecords
import com.fearmikey.garage.data.local.entity.CustomDocument
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.RecurringCost
import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import com.fearmikey.garage.data.repository.ChargingRepository
import com.fearmikey.garage.data.repository.CustomDocumentRepository
import com.fearmikey.garage.data.repository.FuelRepository
import com.fearmikey.garage.data.repository.InspectionRepository
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.obd.ObdScanSummary
import com.fearmikey.garage.data.repository.ImageStorageManager
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.RecurringCostRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.notification.WorkScheduler
import com.fearmikey.garage.ui.components.OdometerReadings
import com.fearmikey.garage.ui.fuel.OdometerReading
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.widget.WidgetRefresher
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class RegistrationInsuranceUiState(
    val record: VehicleRegistrationInsurance? = null,
    val currencySymbol: String = "$",
    val obdReadiness: ObdScanSummary.SavedReadiness? = null,
    val obdReadinessDate: Long? = null,
    /** User-named documents (warranty, roadside assistance, title...). */
    val customDocuments: List<CustomDocument> = emptyList(),
    /** Insurance, tax, registration, loan/lease payments counted in Cost of Ownership (issue #79). */
    val recurringCosts: List<RecurringCost> = emptyList(),
    /** Inspection records (timeline records with the inspection task, Garage Server #53), newest first. */
    val inspections: List<MaintenanceRecord> = emptyList(),
    /** For the "Inspection done" sheet: odometer prefill, order check and units. */
    val inspectionOdometer: InspectionOdometer = InspectionOdometer(),
)

/** What the "Inspection done" sheet needs to prefill and check the odometer. */
data class InspectionOdometer(
    val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    /** The latest known reading (or the initial mileage), canonical miles. */
    val latestMileage: Double? = null,
    val initialMileage: Double? = null,
    val readings: List<OdometerReading> = emptyList(),
    val vehicleVin: String? = null,
)

@HiltViewModel
class RegistrationInsuranceViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    vehicleRepository: VehicleRepository,
    private val imageStorageManager: ImageStorageManager,
    preferencesRepository: PreferencesRepository,
    private val maintenanceRepository: MaintenanceRepository? = null,
    private val customDocumentRepository: CustomDocumentRepository? = null,
    private val recurringCostRepository: RecurringCostRepository? = null,
    fuelRepository: FuelRepository? = null,
    chargingRepository: ChargingRepository? = null,
    private val inspectionRepository: InspectionRepository? = null,
    @ApplicationContext private val context: Context? = null,
) : ViewModel() {

    val vehicleId: Long = checkNotNull(savedStateHandle[Destinations.VEHICLE_ID_ARG])

    private val latestObdScan: Flow<MaintenanceRecord?> =
        maintenanceRepository?.getRecordsForVehicle(vehicleId)
            ?.map { records ->
                records.filter { it.taskName == ObdScanSummary.SCAN_TASK_NAME }.maxByOrNull { it.date }
            }
            ?: flowOf(null)

    private val maintenanceRecords: Flow<List<MaintenanceRecord>> =
        maintenanceRepository?.getRecordsForVehicle(vehicleId) ?: flowOf(emptyList())

    /** Odometer readings from every log, for the "Inspection done" sheet's prefill and order check. */
    private val inspectionOdometer: Flow<InspectionOdometer> = combine(
        maintenanceRecords,
        fuelRepository?.getRecordsForVehicle(vehicleId) ?: flowOf(emptyList()),
        chargingRepository?.getRecordsForVehicle(vehicleId) ?: flowOf(emptyList()),
        vehicleRepository.getVehicleById(vehicleId),
        preferencesRepository.unitSystem,
    ) { maintenance, fuel, charging, vehicle, units ->
        val readings = OdometerReading.fromRecords(maintenance, fuel, charging)
        InspectionOdometer(
            unitSystem = units,
            latestMileage = OdometerReadings.knownMileage(readings.maxOfOrNull { it.mileage }, vehicle?.initialMileage),
            initialMileage = vehicle?.initialMileage,
            readings = readings,
            vehicleVin = vehicle?.vin,
        )
    }

    private val baseState: Flow<RegistrationInsuranceUiState> = combine(
        vehicleRepository.getRegistrationInsurance(vehicleId),
        preferencesRepository.appCurrency,
        latestObdScan,
        customDocumentRepository?.getDocumentsForVehicle(vehicleId) ?: flowOf(emptyList()),
        recurringCostRepository?.getForVehicle(vehicleId) ?: flowOf(emptyList()),
    ) { record, currency, obdScan, customDocuments, recurringCosts ->
        val readiness = obdScan?.description?.let(ObdScanSummary::parseReadiness)
        RegistrationInsuranceUiState(
            record = record,
            currencySymbol = currency.symbol,
            obdReadiness = readiness,
            obdReadinessDate = obdScan?.date?.takeIf { readiness != null },
            customDocuments = customDocuments,
            recurringCosts = recurringCosts,
        )
    }

    val uiState: StateFlow<RegistrationInsuranceUiState> = combine(
        baseState,
        maintenanceRecords,
        inspectionOdometer,
    ) { base, records, odometer ->
        base.copy(inspections = InspectionRecords.of(records), inspectionOdometer = odometer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RegistrationInsuranceUiState())

    /**
     * "Inspection done" (Garage Server #53): saves the inspection record with its certificates and, for a
     * passed inspection, the new inspection dates, then refreshes reminders, widgets and LubeLogger.
     */
    /** An inspection record edited from the history (e.g. a certificate attached later); saved like any timeline record. */
    fun saveInspectionRecord(record: MaintenanceRecord, pickedFiles: List<Uri>, removedAttachments: List<MaintenanceAttachment>) {
        val repository = maintenanceRepository ?: return
        viewModelScope.launch {
            repository.saveRecord(record, pickedFiles, removedAttachments)
            context?.let { WorkScheduler.triggerImmediateLubeLoggerSync(it) }
        }
    }

    fun saveInspection(draft: InspectionDraft, certificates: List<Uri>) {
        val repository = inspectionRepository ?: return
        viewModelScope.launch {
            repository.save(vehicleId, draft, certificates)
            context?.let {
                WorkScheduler.triggerImmediateReminderCheck(it)
                WorkScheduler.triggerImmediateLubeLoggerSync(it)
                WidgetRefresher.refresh(it)
            }
        }
    }

    fun imageFileFor(filename: String): File = imageStorageManager.imageFile(filename)

    fun saveCustomDocument(document: CustomDocument, pickedFiles: List<Uri>, removedAttachments: List<MaintenanceAttachment>) {
        val repository = customDocumentRepository ?: return
        viewModelScope.launch {
            repository.saveDocument(
                document = document.copy(vehicleId = vehicleId),
                newPickedFiles = pickedFiles,
                removedAttachments = removedAttachments,
            )
        }
    }

    fun deleteCustomDocument(document: CustomDocument) {
        val repository = customDocumentRepository ?: return
        viewModelScope.launch { repository.deleteDocument(document) }
    }

    fun saveRecurringCost(cost: RecurringCost) {
        val repository = recurringCostRepository ?: return
        viewModelScope.launch { repository.save(cost.copy(vehicleId = vehicleId)) }
    }

    fun deleteRecurringCost(cost: RecurringCost) {
        val repository = recurringCostRepository ?: return
        viewModelScope.launch { repository.delete(cost) }
    }
}
