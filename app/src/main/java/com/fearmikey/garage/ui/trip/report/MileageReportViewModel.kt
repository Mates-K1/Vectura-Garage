package com.fearmikey.garage.ui.trip.report

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.TripRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.data.trip.MileageReport
import com.fearmikey.garage.data.trip.MileageSummary
import com.fearmikey.garage.data.trip.ReportPeriod
import com.fearmikey.garage.data.trip.ReportRange
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.util.AppCurrency
import com.fearmikey.garage.ui.util.UnitSystem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import javax.inject.Inject

/** What the mileage report screen shows (DECISIONS D13). */
data class MileageReportUiState(
    val loaded: Boolean = false,
    val period: ReportPeriod = ReportPeriod.THIS_MONTH,
    val range: ReportRange = ReportRange(LocalDate.now(), LocalDate.now()),
    /** Null = all vehicles. */
    val vehicleId: Long? = null,
    val vehicles: List<Vehicle> = emptyList(),
    /** Trips in the range for the chosen vehicle(s), oldest first. */
    val trips: List<TripRecord> = emptyList(),
    val summary: MileageSummary = MileageReport.summarize(emptyList(), UnitSystem.IMPERIAL),
    val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    val currency: AppCurrency = AppCurrency.USD,
) {
    fun vehicleName(id: Long): String =
        vehicles.firstOrNull { it.id == id }?.let { "${it.year ?: ""} ${it.make} ${it.model}".trim() }.orEmpty()
}

@HiltViewModel
class MileageReportViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    tripRepository: TripRepository,
    vehicleRepository: VehicleRepository,
    preferencesRepository: PreferencesRepository,
) : ViewModel() {

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val firstDayOfWeek: DayOfWeek get() = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    init {
        // The opening vehicle (Trips tab) is preselected; Settings opens it for every vehicle.
        if (!savedStateHandle.contains(KEY_VEHICLE)) {
            val arg = savedStateHandle.get<Long>(Destinations.VEHICLE_ID_ARG) ?: Destinations.NO_VEHICLE_ID
            savedStateHandle[KEY_VEHICLE] = arg
        }
    }

    // Choices live in SavedStateHandle so they survive the share sheet / process death.
    private val periodFlow = savedStateHandle.getStateFlow(KEY_PERIOD, ReportPeriod.THIS_MONTH.name)
    private val vehicleFlow = savedStateHandle.getStateFlow(KEY_VEHICLE, Destinations.NO_VEHICLE_ID)
    private val customStartFlow = savedStateHandle.getStateFlow(KEY_CUSTOM_START, NO_DAY)
    private val customEndFlow = savedStateHandle.getStateFlow(KEY_CUSTOM_END, NO_DAY)

    private val choices = combine(periodFlow, vehicleFlow, customStartFlow, customEndFlow) { period, vehicle, start, end ->
        Choices(
            period = runCatching { ReportPeriod.valueOf(period) }.getOrDefault(ReportPeriod.THIS_MONTH),
            vehicleId = vehicle.takeIf { it != Destinations.NO_VEHICLE_ID },
            customStart = start.takeIf { it != NO_DAY }?.let(LocalDate::ofEpochDay),
            customEnd = end.takeIf { it != NO_DAY }?.let(LocalDate::ofEpochDay),
        )
    }

    val uiState: StateFlow<MileageReportUiState> = combine(
        tripRepository.getAllTrips(),
        vehicleRepository.getAllVehicles(),
        preferencesRepository.unitSystem,
        preferencesRepository.appCurrency,
        choices,
    ) { trips, vehicles, unitSystem, currency, choice ->
        // A vehicle deleted meanwhile falls back to every vehicle.
        val vehicleId = choice.vehicleId?.takeIf { id -> vehicles.any { it.id == id } }
        val range = MileageReport.range(choice.period, LocalDate.now(zone), firstDayOfWeek, choice.customStart, choice.customEnd)
        val inRange = MileageReport.tripsIn(trips, range, vehicleId, zone)
        MileageReportUiState(
            loaded = true,
            period = choice.period,
            range = range,
            vehicleId = vehicleId,
            vehicles = vehicles,
            trips = inRange,
            summary = MileageReport.summarize(inRange, unitSystem),
            unitSystem = unitSystem,
            currency = currency,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MileageReportUiState())

    fun setPeriod(period: ReportPeriod) {
        savedStateHandle[KEY_PERIOD] = period.name
    }

    fun setCustomRange(start: LocalDate, end: LocalDate) {
        savedStateHandle[KEY_CUSTOM_START] = minOf(start, end).toEpochDay()
        savedStateHandle[KEY_CUSTOM_END] = maxOf(start, end).toEpochDay()
        savedStateHandle[KEY_PERIOD] = ReportPeriod.CUSTOM.name
    }

    /** Null = all vehicles. */
    fun setVehicle(vehicleId: Long?) {
        savedStateHandle[KEY_VEHICLE] = vehicleId ?: Destinations.NO_VEHICLE_ID
    }

    private data class Choices(
        val period: ReportPeriod,
        val vehicleId: Long?,
        val customStart: LocalDate?,
        val customEnd: LocalDate?,
    )

    private companion object {
        const val KEY_PERIOD = "report_period"
        const val KEY_VEHICLE = "report_vehicle"
        const val KEY_CUSTOM_START = "report_custom_start"
        const val KEY_CUSTOM_END = "report_custom_end"
        const val NO_DAY = Long.MIN_VALUE
    }
}
