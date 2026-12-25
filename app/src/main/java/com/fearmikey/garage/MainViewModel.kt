package com.fearmikey.garage

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.remote.lubelogger.odometerCheckInRecord
import com.fearmikey.garage.data.repository.MaintenanceRepository
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.notification.WorkScheduler
import com.fearmikey.garage.service.TripLaunch
import com.fearmikey.garage.ui.components.SupportPromptFacts
import com.fearmikey.garage.ui.components.SupportPromptPolicy
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.vehicle.VehicleTab
import com.fearmikey.garage.ui.whatsnew.WhatsNewUpdate
import com.fearmikey.garage.ui.whatsnew.WhatsNewPolicy
import com.fearmikey.garage.widget.WidgetRefresher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * A vehicle detail navigation request triggered from outside normal in-app
 * navigation, currently only the home screen widget's "Log Service"/"Log
 * Fuel" buttons (see [MainActivity]).
 */
data class PendingDeepLink(
    val vehicleId: Long,
    val tab: Int,
    val openAdd: Boolean = false,
    val openDriversLicenseTab: Boolean = false,
    val openOdometerDialog: Boolean = false,
    /** Scan to connect link: open Settings > Data, Backup & Sync > Vectura Garage Server sync. */
    val openGarageSync: Boolean = false,
    /** "Start trip" shortcut / Trip widget: start GPS recording, asking for the vehicle or location first if needed. */
    val startTrip: Boolean = false,
    /** With [startTrip]: several vehicles and none chosen, so ask ([vehicleId] is preselected). */
    val chooseVehicle: Boolean = false,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val preferencesRepository: PreferencesRepository,
    private val vehicleRepository: VehicleRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val supportPromptFacts: SupportPromptFacts? = null,
) : ViewModel() {

    private val _dismissedBuyMeACoffeeForSession = MutableStateFlow(value = false)

    /** Whether this launch qualifies for the support prompt ([SupportPromptPolicy]); null until known. */
    private val _supportPromptEligible = MutableStateFlow<Boolean?>(null)

    /** Set once per launch by [onSupportPromptCheckpoint]: eligible and on the dashboard at that moment. */
    private val _supportPromptArmed = MutableStateFlow(value = false)
    private var supportPromptDecided = false

    val allVehicles: StateFlow<List<Vehicle>> = vehicleRepository.getAllVehicles().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    val unitSystem: StateFlow<UnitSystem> = preferencesRepository.unitSystem.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UnitSystem.METRIC,
    )

    val isOnboardingCompleted: StateFlow<Boolean?> = preferencesRepository.onboardingCompleted
        .map<Boolean, Boolean?> { it }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null,
        )

    val themeType: StateFlow<String> = preferencesRepository.themeType.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "system"
    )

    val amoledDark: StateFlow<Boolean> = preferencesRepository.amoledDark.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false
    )

    val dynamicColor: StateFlow<Boolean> = preferencesRepository.dynamicColor.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = true
    )

    val appPalette: StateFlow<String> = preferencesRepository.appPalette.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = "default"
    )

    /**
     * The support prompt: decided once when the app starts (never as a reaction to a save or in the
     * middle of a flow) and only shown if the dashboard was on screen at that moment.
     */
    val showBuyMeACoffeePrompt: StateFlow<Boolean> = combine(
        _supportPromptArmed,
        preferencesRepository.buyMeACoffeeDontAskAgain,
        _dismissedBuyMeACoffeeForSession,
    ) { armed, dontAskAgain, dismissedForSession ->
        armed && !dontAskAgain && !dismissedForSession
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = false,
    )

    private val _pendingDeepLink = MutableStateFlow<PendingDeepLink?>(null)
    val pendingDeepLink: StateFlow<PendingDeepLink?> = _pendingDeepLink.asStateFlow()

    private val _whatsNew = MutableStateFlow<WhatsNewUpdate?>(null)

    /** The "What's new" entries (every version since the last one opened) to show on the dashboard once after an update, or null. */
    val whatsNew: StateFlow<WhatsNewUpdate?> = _whatsNew.asStateFlow()

    init {
        viewModelScope.launch {
            val openCount = preferencesRepository.incrementAppOpenCount()
            val facts = supportPromptFacts
            _supportPromptEligible.value = (facts != null) && SupportPromptPolicy.isEligible(
                openCount = openCount,
                nextPromptOpenCount = preferencesRepository.buyMeACoffeeNextPromptOpenCount.first(),
                dontAskAgain = preferencesRepository.buyMeACoffeeDontAskAgain.first(),
                onboardingCompleted = preferencesRepository.onboardingCompleted.first(),
                installedAtMillis = facts.installedAtMillis(),
                nowMillis = System.currentTimeMillis(),
                savedEntries = facts.savedEntryCount(),
            )
        }
        viewModelScope.launch {
            _whatsNew.value = WhatsNewPolicy.resolve(
                preferences = preferencesRepository,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME,
            )
        }
    }

    /** "Got it", "See all changes" or dismissing the dialog: this version's notes count as seen. */
    fun onWhatsNewDismissed() {
        if (_whatsNew.value == null) return
        _whatsNew.value = null
        // One popup per launch: the support prompt waits for another session.
        _dismissedBuyMeACoffeeForSession.value = true
        viewModelScope.launch {
            WhatsNewPolicy.record(preferencesRepository, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        }
    }

    /**
     * Called with whether the dashboard is the current screen, whenever that or the eligibility
     * changes. The first call after eligibility is known decides the prompt for this launch: shown
     * only if the user is on the dashboard right then, never later (e.g. after saving an entry).
     */
    fun onSupportPromptCheckpoint(onDashboard: Boolean) {
        val eligible = _supportPromptEligible.value ?: return
        if (supportPromptDecided) return
        supportPromptDecided = true
        _supportPromptArmed.value = eligible && onDashboard
    }

    /** Eligibility for this launch, null while it is being worked out. */
    val supportPromptEligible: StateFlow<Boolean?> = _supportPromptEligible.asStateFlow()

    fun getLatestMileageForVehicle(vehicleId: Long): Flow<Double?> =
        maintenanceRepository.getLatestMileageForVehicle(vehicleId)

    fun onBuyMeACoffeeClicked() {
        _dismissedBuyMeACoffeeForSession.value = true
        viewModelScope.launch {
            preferencesRepository.setBuyMeACoffeeDontAskAgain(true)
        }
    }

    fun onBuyMeACoffeeDontAskAgain() {
        _dismissedBuyMeACoffeeForSession.value = true
        viewModelScope.launch {
            preferencesRepository.setBuyMeACoffeeDontAskAgain(true)
        }
    }

    fun onBuyMeACoffeeMaybeLater() {
        _dismissedBuyMeACoffeeForSession.value = true
        viewModelScope.launch {
            val currentOpenCount = preferencesRepository.appOpenCount.first()
            preferencesRepository.setBuyMeACoffeeNextPromptOpenCount(currentOpenCount + 4)
        }
    }

    /**
     * Resolves a widget-launched [action]/[vehicleIdExtra] (see [MainActivity]'s
     * ACTION_LOG_SERVICE/ACTION_LOG_FUEL/ACTION_UPDATE_ODOMETER) into a navigable [PendingDeepLink].
     */
    /** A tapped vecturagarage://connect link (already in ConnectLinkInbox): show the sync screen. */
    fun openGarageSync() {
        _pendingDeepLink.value = PendingDeepLink(vehicleId = MainActivity.NO_VEHICLE_ID_EXTRA, tab = 0, openGarageSync = true)
    }

    fun handleDeepLinkIntent(action: String?, vehicleIdExtra: Long) {
        if (action == MainActivity.ACTION_START_TRIP) {
            viewModelScope.launch {
                val ids = vehicleRepository.getAllVehicles().first().map { it.id }
                val requested = vehicleIdExtra.takeIf { it != MainActivity.NO_VEHICLE_ID_EXTRA }
                // Several vehicles and none requested: StartTripFlow asks, preselecting the default.
                val chosen = TripLaunch.vehicleFor(requested, ids)
                val preselected = chosen
                    ?: preferencesRepository.defaultVehicleId.first()?.takeIf { it in ids }
                    ?: ids.firstOrNull()
                _pendingDeepLink.value = PendingDeepLink(
                    vehicleId = preselected ?: MainActivity.NO_VEHICLE_ID_EXTRA,
                    tab = VehicleTab.TRIPS.ordinal,
                    startTrip = true,
                    chooseVehicle = (chosen == null) && (ids.size > 1),
                )
            }
            return
        }

        if (action == MainActivity.ACTION_OPEN_DRIVERS_LICENSE) {
            _pendingDeepLink.value = PendingDeepLink(
                vehicleId = MainActivity.NO_VEHICLE_ID_EXTRA,
                tab = 0,
                openAdd = false,
                openDriversLicenseTab = true,
            )
            return
        }

        if (action == MainActivity.ACTION_UPDATE_ODOMETER) {
            viewModelScope.launch {
                val vehicles = vehicleRepository.getAllVehicles().first()
                val defaultId = preferencesRepository.defaultVehicleId.first()
                val vehicleId = vehicleIdExtra.takeIf { (it != MainActivity.NO_VEHICLE_ID_EXTRA) && vehicles.any { v -> v.id == it } }
                    ?: defaultId.takeIf { id -> vehicles.any { v -> v.id == id } }
                    ?: vehicles.firstOrNull()?.id
                    ?: MainActivity.NO_VEHICLE_ID_EXTRA
                _pendingDeepLink.value = PendingDeepLink(
                    vehicleId = vehicleId,
                    tab = VehicleTab.TIMELINE.ordinal,
                    openAdd = false,
                    openOdometerDialog = true,
                )
            }
            return
        }

        val (tab, openAdd) = when (action) {
            MainActivity.ACTION_LOG_SERVICE -> VehicleTab.TIMELINE.ordinal to true
            MainActivity.ACTION_LOG_FUEL -> VehicleTab.FUEL.ordinal to true
            MainActivity.ACTION_OPEN_REMINDERS -> VehicleTab.SCHEDULE.ordinal to false
            MainActivity.ACTION_OPEN_DOCUMENTS -> VehicleTab.DOCUMENTS.ordinal to false
            else -> return
        }
        viewModelScope.launch {
            val vehicles = vehicleRepository.getAllVehicles().first()
            val defaultId = preferencesRepository.defaultVehicleId.first()
            val vehicleId = vehicleIdExtra.takeIf { (it != MainActivity.NO_VEHICLE_ID_EXTRA) && vehicles.any { v -> v.id == it } }
                ?: defaultId.takeIf { id -> vehicles.any { v -> v.id == id } }
                ?: vehicles.firstOrNull()?.id
                ?: return@launch
            _pendingDeepLink.value = PendingDeepLink(vehicleId, tab, openAdd = openAdd)
        }
    }

    fun insertOdometerRecord(
        vehicleId: Long,
        canonicalMileage: Double,
        date: Long,
        notes: String,
        context: Context,
    ) {
        viewModelScope.launch {
            maintenanceRepository.saveRecord(
                odometerCheckInRecord(
                    vehicleId = vehicleId,
                    date = date,
                    mileage = canonicalMileage,
                    notes = notes,
                )
            )
            WidgetRefresher.refresh(context)
            WorkScheduler.triggerImmediateReminderCheck(context)
            WorkScheduler.triggerImmediateLubeLoggerSync(context)
            clearPendingDeepLink()
        }
    }

    fun clearPendingDeepLink() {
        _pendingDeepLink.value = null
    }
}
