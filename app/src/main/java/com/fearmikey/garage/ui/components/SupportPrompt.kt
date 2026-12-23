package com.fearmikey.garage.ui.components

import android.content.Context
import com.fearmikey.garage.data.repository.ChargingRepository
import com.fearmikey.garage.data.repository.FuelRepository
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * When the "Support Vectura Garage" prompt may appear. Persona testing (D22/A18/E23) had it pop up
 * on the second launch, minutes after install, and mid-task. Now it needs real use first: a week
 * since install and at least ten saved entries, plus the existing open-count snooze and
 * "Don't ask again". It is decided once per launch, and only shown on the dashboard.
 */
object SupportPromptPolicy {
    const val MIN_DAYS_INSTALLED = 7L
    const val MIN_SAVED_ENTRIES = 10

    fun isEligible(
        openCount: Int,
        nextPromptOpenCount: Int,
        dontAskAgain: Boolean,
        onboardingCompleted: Boolean,
        installedAtMillis: Long?,
        nowMillis: Long,
        savedEntries: Int,
    ): Boolean {
        if (dontAskAgain || !onboardingCompleted) return false
        if (openCount < nextPromptOpenCount) return false
        if (installedAtMillis == null || nowMillis - installedAtMillis < TimeUnit.DAYS.toMillis(MIN_DAYS_INSTALLED)) return false
        return savedEntries >= MIN_SAVED_ENTRIES
    }
}

/** What [SupportPromptPolicy] needs from the app beyond preferences. */
interface SupportPromptFacts {
    /** When the app was first installed, or null when unknown. */
    suspend fun installedAtMillis(): Long?

    /** Maintenance, fuel and charging entries saved across all vehicles. */
    suspend fun savedEntryCount(): Int
}

class AppSupportPromptFacts @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vehicleRepository: VehicleRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val fuelRepository: FuelRepository,
    private val chargingRepository: ChargingRepository,
) : SupportPromptFacts {
    override suspend fun installedAtMillis(): Long? =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrNull()

    override suspend fun savedEntryCount(): Int =
        vehicleRepository.getAllVehicles().first().sumOf { vehicle ->
            maintenanceRepository.getRecordsForVehicle(vehicle.id).first().size +
                fuelRepository.getRecordsForVehicle(vehicle.id).first().size +
                chargingRepository.getRecordsForVehicle(vehicle.id).first().size
        }
}
