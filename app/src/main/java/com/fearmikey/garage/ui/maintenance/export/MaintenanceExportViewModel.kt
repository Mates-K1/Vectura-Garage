package com.fearmikey.garage.ui.maintenance.export

import com.fearmikey.garage.data.cost.OneOffExpenses
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.local.entity.ChargingRecord
import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.ModificationRecord
import com.fearmikey.garage.data.local.entity.RecallState
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.local.entity.VehiclePartsInfo
import com.fearmikey.garage.data.local.entity.VehicleRegistrationInsurance
import com.fearmikey.garage.data.local.entity.VehicleSpecs
import com.fearmikey.garage.data.repository.ChargingRepository
import com.fearmikey.garage.data.repository.FuelRepository
import com.fearmikey.garage.data.repository.ImageStorageManager
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.data.repository.ModificationRepository
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.RecallLookupResult
import com.fearmikey.garage.data.repository.RecallRepository
import com.fearmikey.garage.data.repository.RecallStateRepository
import com.fearmikey.garage.data.repository.VehicleRecall
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.notification.PdfExportNotifier
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.util.AppCurrency
import com.fearmikey.garage.ui.util.UnitSystem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class ExportUiState(
    val vehicle: Vehicle? = null,
    val specs: VehicleSpecs? = null,
    val parts: VehiclePartsInfo? = null,
    val maintenanceRecords: List<MaintenanceRecord> = emptyList(),
    val modificationRecords: List<ModificationRecord> = emptyList(),
    val fuelRecords: List<FuelRecord> = emptyList(),
    val chargingRecords: List<ChargingRecord> = emptyList(),
    val recalls: List<VehicleRecall> = emptyList(),
    /** Saved per-campaign states (shared with the Recalls screen): what the owner confirmed by VIN or with a dealer. */
    val recallStates: Map<String, RecallState> = emptyMap(),
    val isCheckingRecalls: Boolean = false,
    /** NHTSA couldn't be reached: the report says recalls weren't checked instead of "none found". */
    val recallLookupFailed: Boolean = false,
    /** Registration/insurance expiration dates for the report's documents line. */
    val documents: VehicleRegistrationInsurance? = null,
    val currencySymbol: String = "$",
    val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    val includeMods: Boolean = true,
    val includePartsSpecs: Boolean = true,
    val includeRecalls: Boolean = true,
    val includeFuel: Boolean = false,
    /** Resale extras (care investment card, resale subtitle); off for a plain service history. */
    val includeResaleSummary: Boolean = false,
    val vehiclePhotoFile: File? = null,
) {
    val recallItems: List<RecallReportItem>
        get() = ServiceHistoryReport.recallItems(recalls, recallStates)

    val recallSummary: RecallReportSummary
        get() = ServiceHistoryReport.summary(recallItems)

    val totalMaintenanceCost: Double
        get() = maintenanceRecords.sumOf { it.cost }

    val totalModificationCost: Double
        get() = if (includeMods) modificationRecords.sumOf { it.cost } else 0.0

    val totalFuelCost: Double
        get() = if (includeFuel) fuelRecords.sumOf { it.totalCost } + chargingRecords.sumOf { it.totalCost } else 0.0

    val totalCareInvestment: Double
        get() = totalMaintenanceCost + totalModificationCost
}

private data class VehicleDetails(
    val vehicle: Vehicle?,
    val specs: VehicleSpecs?,
    val parts: VehiclePartsInfo?,
    val documents: VehicleRegistrationInsurance?,
)

private data class RecallLookup(
    val recalls: List<VehicleRecall> = emptyList(),
    val checking: Boolean = false,
    val failed: Boolean = false,
)

private data class RecordDetails(
    val maintenance: List<MaintenanceRecord>,
    val mods: List<ModificationRecord>,
    val fuel: List<FuelRecord>,
    val charging: List<ChargingRecord>,
)

private data class OptionDetails(
    val currency: AppCurrency,
    val unitSystem: UnitSystem,
    val includeMods: Boolean,
    val includePartsSpecs: Boolean,
    val includeRecalls: Boolean,
    val includeFuel: Boolean,
    val includeResaleSummary: Boolean,
)

@HiltViewModel
class MaintenanceExportViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    vehicleRepository: VehicleRepository,
    maintenanceRepository: MaintenanceRepository,
    modificationRepository: ModificationRepository,
    fuelRepository: FuelRepository,
    chargingRepository: ChargingRepository,
    private val recallRepository: RecallRepository,
    private val recallStateRepository: RecallStateRepository,
    preferencesRepository: PreferencesRepository,
    private val imageStorageManager: ImageStorageManager,
    val pdfExportNotifier: PdfExportNotifier,
) : ViewModel() {

    val vehicleId: Long = checkNotNull(savedStateHandle[Destinations.VEHICLE_ID_ARG])

    private val _includeMods = MutableStateFlow(true)
    private val _includePartsSpecs = MutableStateFlow(true)
    private val _includeRecalls = MutableStateFlow(true)
    private val _includeFuel = MutableStateFlow(false)
    private val _includeResaleSummary = MutableStateFlow(false)

    private val _recallLookup = MutableStateFlow(RecallLookup())
    private var recallCheckAttempted = false

    val vehicle: StateFlow<Vehicle?> = vehicleRepository.getVehicleById(vehicleId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // One-off expenses (car wash, tolls...; D14) aren't service work: the service book leaves them out.
    val records: StateFlow<List<MaintenanceRecord>> = maintenanceRepository.getRecordsForVehicle(vehicleId)
        .map(OneOffExpenses::withoutExpenses)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currencySymbol: StateFlow<String> = preferencesRepository.appCurrency
        .map { it.symbol }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "$")

    private val vehicleDetailsFlow = combine(
        vehicleRepository.getVehicleById(vehicleId),
        vehicleRepository.getVehicleSpecs(vehicleId),
        vehicleRepository.getVehicleParts(vehicleId),
        vehicleRepository.getRegistrationInsurance(vehicleId),
    ) { v, s, p, d ->
        VehicleDetails(v, s, p, d)
    }

    private val recallStatesFlow = recallStateRepository.getStatesForVehicle(vehicleId)
        .map { states -> states.associateBy({ it.campaignNumber }, { it.state }) }

    private val recordDetailsFlow = combine(
        maintenanceRepository.getRecordsForVehicle(vehicleId),
        modificationRepository.getModsForVehicle(vehicleId),
        fuelRepository.getRecordsForVehicle(vehicleId),
        chargingRepository.getRecordsForVehicle(vehicleId),
    ) { m, mods, f, c ->
        RecordDetails(OneOffExpenses.withoutExpenses(m), mods, f, c)
    }

    private val optionsFlow = combine(
        preferencesRepository.appCurrency,
        preferencesRepository.unitSystem,
        _includeMods,
        _includePartsSpecs,
        _includeRecalls,
        _includeFuel,
        _includeResaleSummary,
    ) { array ->
        OptionDetails(
            currency = array[0] as AppCurrency,
            unitSystem = array[1] as UnitSystem,
            includeMods = array[2] as Boolean,
            includePartsSpecs = array[3] as Boolean,
            includeRecalls = array[4] as Boolean,
            includeFuel = array[5] as Boolean,
            includeResaleSummary = array[6] as Boolean,
        )
    }

    val uiState: StateFlow<ExportUiState> = combine(
        vehicleDetailsFlow,
        recordDetailsFlow,
        optionsFlow,
        _recallLookup,
        recallStatesFlow,
    ) { vDetails, rDetails, options, lookup, recallStates ->
        val v = vDetails.vehicle
        if ((v != null) && !recallCheckAttempted && (v.year != null) && v.make.isNotBlank() && v.model.isNotBlank()) {
            recallCheckAttempted = true
            fetchRecalls(v.year, v.make, v.model)
        }

        val photoFile = v?.imageUri?.let { imageStorageManager.imageFile(it) }?.takeIf { it.exists() }

        ExportUiState(
            vehicle = v,
            specs = vDetails.specs,
            parts = vDetails.parts,
            maintenanceRecords = rDetails.maintenance,
            modificationRecords = rDetails.mods,
            fuelRecords = rDetails.fuel,
            chargingRecords = rDetails.charging,
            recalls = lookup.recalls,
            recallStates = recallStates,
            isCheckingRecalls = lookup.checking,
            recallLookupFailed = lookup.failed,
            documents = vDetails.documents,
            currencySymbol = options.currency.symbol,
            unitSystem = options.unitSystem,
            includeMods = options.includeMods,
            includePartsSpecs = options.includePartsSpecs,
            includeRecalls = options.includeRecalls,
            includeFuel = options.includeFuel,
            includeResaleSummary = options.includeResaleSummary,
            vehiclePhotoFile = photoFile,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExportUiState())

    fun toggleIncludeMods(enabled: Boolean) {
        _includeMods.value = enabled
    }

    fun toggleIncludePartsSpecs(enabled: Boolean) {
        _includePartsSpecs.value = enabled
    }

    fun toggleIncludeRecalls(enabled: Boolean) {
        _includeRecalls.value = enabled
    }

    fun toggleIncludeFuel(enabled: Boolean) {
        _includeFuel.value = enabled
    }

    fun toggleIncludeResaleSummary(enabled: Boolean) {
        _includeResaleSummary.value = enabled
    }

    /**
     * Saves what the owner confirmed for a campaign (the Recalls screen shows the same state).
     * null clears it back to "not checked".
     */
    fun setRecallState(campaignNumber: String, state: RecallState?) {
        viewModelScope.launch {
            if (state == null) {
                recallStateRepository.clearState(vehicleId, campaignNumber)
            } else {
                recallStateRepository.saveState(vehicleId, campaignNumber, state)
            }
        }
    }

    private fun fetchRecalls(year: Int, make: String, model: String) {
        viewModelScope.launch {
            _recallLookup.value = RecallLookup(checking = true)
            _recallLookup.value = when (val result = recallRepository.getRecalls(year, make, model)) {
                is RecallLookupResult.Success -> RecallLookup(recalls = result.recalls)
                is RecallLookupResult.Error -> RecallLookup(failed = true)
            }
        }
    }
}
