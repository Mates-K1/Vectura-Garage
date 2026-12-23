package com.fearmikey.garage.ui.components

import androidx.lifecycle.ViewModel
import com.fearmikey.garage.data.repository.ChargingRepository
import com.fearmikey.garage.data.repository.FuelRepository
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.ui.fuel.OdometerReading
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject

/**
 * Every dated odometer reading of a vehicle (maintenance, fuel, charging) for the Update odometer
 * dialog, so it runs the same date-aware check ([OdometerReadings.findConflict]) as the forms.
 */
@HiltViewModel
class OdometerReadingsViewModel @Inject constructor(
    private val maintenanceRepository: MaintenanceRepository,
    private val fuelRepository: FuelRepository,
    private val chargingRepository: ChargingRepository,
) : ViewModel() {

    fun readingsFor(vehicleId: Long): Flow<List<OdometerReading>> = combine(
        maintenanceRepository.getRecordsForVehicle(vehicleId),
        fuelRepository.getRecordsForVehicle(vehicleId),
        chargingRepository.getRecordsForVehicle(vehicleId),
    ) { maintenance, fuel, charging -> OdometerReading.fromRecords(maintenance, fuel, charging) }
}
