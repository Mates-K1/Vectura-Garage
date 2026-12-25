package com.fearmikey.garage.ui.cost

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.di.ApplicationScope
import com.fearmikey.garage.notification.WorkScheduler
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.util.AppCurrency
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Saves and deletes one-off expenses from the Expenses tab (DECISIONS D14). */
@HiltViewModel
class ExpenseViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val maintenanceRepository: MaintenanceRepository,
    preferencesRepository: PreferencesRepository,
    @ApplicationContext private val context: Context,
    /** A save or delete must finish even when the sheet closes the screen right after. */
    @ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    val vehicleId: Long = checkNotNull(savedStateHandle[Destinations.VEHICLE_ID_ARG])

    val records: StateFlow<List<MaintenanceRecord>> = maintenanceRepository.getRecordsForVehicle(vehicleId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val currency: StateFlow<AppCurrency> = preferencesRepository.appCurrency
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppCurrency.USD)

    fun receiptFileFor(filename: String): File? = maintenanceRepository.imageFileFor(filename)

    fun save(record: MaintenanceRecord, pickedFiles: List<Uri>, removedAttachments: List<MaintenanceAttachment>) {
        appScope.launch {
            maintenanceRepository.saveRecord(record.copy(vehicleId = vehicleId), pickedFiles, removedAttachments)
            WorkScheduler.triggerImmediateLubeLoggerSync(context)
        }
    }

    fun delete(record: MaintenanceRecord) {
        appScope.launch {
            maintenanceRepository.deleteRecord(record)
            WorkScheduler.triggerImmediateLubeLoggerSync(context)
        }
    }
}
