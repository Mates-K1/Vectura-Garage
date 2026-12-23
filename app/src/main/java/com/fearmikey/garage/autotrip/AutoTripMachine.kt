package com.fearmikey.garage.autotrip

/**
 * Pure state machine behind "Start trips automatically" (#113 phase 3): which Bluetooth event
 * starts, keeps or ends a trip, for which vehicle, and the grace period that keeps a short stop
 * (a fuel stop with the engine off) from splitting one drive into two trips.
 *
 * No Android types: [AutoTripCoordinator] feeds it events from the Bluetooth receiver and the trip
 * service, persists the returned state and carries out the returned effects. See
 * docs/DECISIONS.md (D4-D6) for why it works this way.
 */
object AutoTripMachine {

    /**
     * How long a trip keeps going after the car's Bluetooth disconnects. Long enough for a fuel
     * stop; the trip's end time is backdated to the disconnect and no distance is counted while
     * the timer runs, so a longer grace only keeps the notification (and GPS) around a bit longer.
     */
    const val DEFAULT_GRACE_MILLIS: Long = 5 * 60 * 1000L

    fun reduce(state: AutoTripState, event: AutoTripEvent, context: AutoTripContext): AutoTripTransition {
        // The trip can end without us (process death, Stop in the app): never act on a stale state.
        val current = if (!context.tripRunning && event !is AutoTripEvent.TripStarted &&
            (state is AutoTripState.Recording || state is AutoTripState.Grace)
        ) {
            AutoTripState.Idle
        } else {
            state
        }
        return when (event) {
            is AutoTripEvent.Connected -> onConnected(current, event, context)
            is AutoTripEvent.Disconnected -> onDisconnected(current, event, context)
            is AutoTripEvent.GraceTimer -> onGraceTimer(current, event)
            is AutoTripEvent.TripStarted -> onTripStarted(current, event)
            AutoTripEvent.TripEnded -> when (current) {
                is AutoTripState.Recording, is AutoTripState.Grace -> AutoTripTransition(AutoTripState.Idle)
                else -> AutoTripTransition(current)
            }
            is AutoTripEvent.StartFailed -> AutoTripTransition(
                AutoTripState.Asking(event.vehicleId, event.address),
                listOf(AutoTripEffect.AskToStart(event.vehicleId, event.address)),
            )
            AutoTripEvent.Detach -> when (current) {
                is AutoTripState.Asking -> AutoTripTransition(AutoTripState.Idle, listOf(AutoTripEffect.DismissAsk))
                is AutoTripState.Grace -> AutoTripTransition(AutoTripState.Idle, listOf(AutoTripEffect.EndGrace))
                is AutoTripState.Recording -> AutoTripTransition(AutoTripState.Idle)
                AutoTripState.Idle -> AutoTripTransition(current)
            }
        }
    }

    private fun onConnected(
        state: AutoTripState,
        event: AutoTripEvent.Connected,
        context: AutoTripContext,
    ): AutoTripTransition {
        val address = normalizeAddress(event.address)
        // Unknown device (headphones, a watch) or, defensively, one listed for two vehicles.
        val vehicleId = context.vehiclesByAddress[address]?.singleOrNull()
            ?: return AutoTripTransition(state)
        return when (state) {
            AutoTripState.Idle -> when {
                // A trip the user started by hand is theirs: never take it over.
                context.tripRunning -> AutoTripTransition(state)
                context.canStartInBackground -> AutoTripTransition(
                    AutoTripState.Recording(vehicleId, address),
                    listOf(AutoTripEffect.StartTrip(vehicleId, address)),
                )
                else -> AutoTripTransition(
                    AutoTripState.Asking(vehicleId, address),
                    listOf(AutoTripEffect.AskToStart(vehicleId, address)),
                )
            }
            is AutoTripState.Asking -> if (state.address == address) {
                AutoTripTransition(state)
            } else {
                AutoTripTransition(
                    AutoTripState.Asking(vehicleId, address),
                    listOf(AutoTripEffect.AskToStart(vehicleId, address)),
                )
            }
            // Duplicate event (one per transport) or another car's device while this one is connected.
            is AutoTripState.Recording -> AutoTripTransition(state)
            is AutoTripState.Grace -> when {
                state.address == address -> AutoTripTransition(
                    AutoTripState.Recording(state.vehicleId, address),
                    listOf(AutoTripEffect.EndGrace),
                )
                // Parked one car and got into another within the grace period: end the first trip
                // at its disconnect time and record the second car.
                else -> AutoTripTransition(
                    AutoTripState.Recording(vehicleId, address),
                    listOf(AutoTripEffect.SwitchTrip(vehicleId, address, endTime = state.disconnectedAt)),
                )
            }
        }
    }

    private fun onDisconnected(
        state: AutoTripState,
        event: AutoTripEvent.Disconnected,
        context: AutoTripContext,
    ): AutoTripTransition {
        val address = normalizeAddress(event.address)
        return when (state) {
            is AutoTripState.Asking -> if (state.address == address) {
                AutoTripTransition(AutoTripState.Idle, listOf(AutoTripEffect.DismissAsk))
            } else {
                AutoTripTransition(state)
            }
            is AutoTripState.Recording -> if (state.address == address) {
                val stopAt = event.now + context.graceMillis
                AutoTripTransition(
                    AutoTripState.Grace(state.vehicleId, address, disconnectedAt = event.now, stopAt = stopAt),
                    listOf(AutoTripEffect.BeginGrace(disconnectedAt = event.now, stopAt = stopAt)),
                )
            } else {
                AutoTripTransition(state)
            }
            // A repeated disconnect must not push the deadline out.
            is AutoTripState.Grace, AutoTripState.Idle -> AutoTripTransition(state)
        }
    }

    private fun onGraceTimer(state: AutoTripState, event: AutoTripEvent.GraceTimer): AutoTripTransition =
        if (state is AutoTripState.Grace && event.now >= state.stopAt) {
            AutoTripTransition(AutoTripState.Idle, listOf(AutoTripEffect.StopTrip(endTime = state.disconnectedAt)))
        } else {
            AutoTripTransition(state)
        }

    private fun onTripStarted(state: AutoTripState, event: AutoTripEvent.TripStarted): AutoTripTransition {
        val autoAddress = event.autoAddress?.let(::normalizeAddress)
        return when {
            autoAddress != null -> AutoTripTransition(
                AutoTripState.Recording(event.vehicleId, autoAddress),
                if (state is AutoTripState.Asking) listOf(AutoTripEffect.DismissAsk) else emptyList(),
            )
            // The user started a trip by hand while we were asking: that answers the question.
            state is AutoTripState.Asking -> AutoTripTransition(AutoTripState.Idle, listOf(AutoTripEffect.DismissAsk))
            else -> AutoTripTransition(state)
        }
    }

    fun normalizeAddress(address: String): String = address.trim().uppercase()

    /**
     * Address -> vehicle ids, from the per-vehicle choices (keyed by vehicle uuid). Vehicles that
     * no longer exist are dropped.
     */
    fun vehiclesByAddress(
        addressByVehicleUuid: Map<String, String>,
        vehicleIdByUuid: Map<String, Long>,
    ): Map<String, List<Long>> = addressByVehicleUuid.entries
        .mapNotNull { (uuid, address) -> vehicleIdByUuid[uuid]?.let { normalizeAddress(address) to it } }
        .groupBy({ it.first }, { it.second })

    /**
     * The vehicle uuids that lose [address] when it is assigned to [vehicleUuid]: one car device
     * belongs to one vehicle, so picking it for another vehicle moves it.
     */
    fun uuidsToClearOnAssign(
        addressByVehicleUuid: Map<String, String>,
        vehicleUuid: String,
        address: String,
    ): List<String> {
        val normalized = normalizeAddress(address)
        return addressByVehicleUuid
            .filter { (uuid, other) -> uuid != vehicleUuid && normalizeAddress(other) == normalized }
            .keys.sorted()
    }

    /**
     * Whether an ACL event should count. Dual-mode devices (most head units) also open
     * Bluetooth LE links that come and go on their own; only the classic link says whether the
     * phone is in the car. LE-only devices are judged by their LE link.
     */
    fun isRelevantTransport(transport: Int, deviceType: Int): Boolean =
        !(transport == TRANSPORT_LE && deviceType == DEVICE_TYPE_DUAL)

    /** BluetoothDevice.TRANSPORT_LE. */
    const val TRANSPORT_LE = 2

    /** BluetoothDevice.DEVICE_TYPE_DUAL. */
    const val DEVICE_TYPE_DUAL = 3
}

sealed interface AutoTripState {
    data object Idle : AutoTripState

    /** Car connected, but the trip can't start from the background: a notification asks. */
    data class Asking(val vehicleId: Long, val address: String) : AutoTripState

    /** Recording a trip that a car connection started. */
    data class Recording(val vehicleId: Long, val address: String) : AutoTripState

    /** The car disconnected; the trip ends at [stopAt] unless it reconnects first. */
    data class Grace(
        val vehicleId: Long,
        val address: String,
        val disconnectedAt: Long,
        val stopAt: Long,
    ) : AutoTripState

    companion object {
        /** Compact form for DataStore: survives process death between Bluetooth events. */
        fun encode(state: AutoTripState): String = when (state) {
            Idle -> "idle"
            is Asking -> "asking|${state.vehicleId}|${state.address}"
            is Recording -> "recording|${state.vehicleId}|${state.address}"
            is Grace -> "grace|${state.vehicleId}|${state.address}|${state.disconnectedAt}|${state.stopAt}"
        }

        fun decode(value: String?): AutoTripState {
            val parts = value?.split('|') ?: return Idle
            val vehicleId = parts.getOrNull(1)?.toLongOrNull()
            val address = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
            if (vehicleId == null || address == null) return Idle
            return when (parts[0]) {
                "asking" -> Asking(vehicleId, address)
                "recording" -> Recording(vehicleId, address)
                "grace" -> {
                    val disconnectedAt = parts.getOrNull(3)?.toLongOrNull()
                    val stopAt = parts.getOrNull(4)?.toLongOrNull()
                    if (disconnectedAt != null && stopAt != null) {
                        Grace(vehicleId, address, disconnectedAt, stopAt)
                    } else {
                        Idle
                    }
                }
                else -> Idle
            }
        }
    }
}

sealed interface AutoTripEvent {
    /** The phone connected to a Bluetooth device. */
    data class Connected(val address: String, val now: Long) : AutoTripEvent

    /** The phone lost its connection to a Bluetooth device. */
    data class Disconnected(val address: String, val now: Long) : AutoTripEvent

    /** The trip service's grace timer fired. */
    data class GraceTimer(val now: Long) : AutoTripEvent

    /** A trip started; [autoAddress] is the car device when a connection started it. */
    data class TripStarted(val vehicleId: Long, val autoAddress: String?) : AutoTripEvent

    /** The trip ended (saved, stopped in the app or from the notification). */
    data object TripEnded : AutoTripEvent

    /** Android refused the background start: fall back to asking with a notification. */
    data class StartFailed(val vehicleId: Long, val address: String) : AutoTripEvent

    /** "Keep recording", or the feature was turned off: stop managing the current trip. */
    data object Detach : AutoTripEvent
}

data class AutoTripContext(
    /** Normalized address -> vehicle ids that chose it (more than one is ignored). */
    val vehiclesByAddress: Map<String, List<Long>>,
    /** A trip is being recorded right now (started by hand or automatically). */
    val tripRunning: Boolean,
    /** Precise location plus "Allow all the time" (or the app is on screen): start without asking. */
    val canStartInBackground: Boolean,
    val graceMillis: Long = AutoTripMachine.DEFAULT_GRACE_MILLIS,
)

sealed interface AutoTripEffect {
    data class StartTrip(val vehicleId: Long, val address: String) : AutoTripEffect
    data class AskToStart(val vehicleId: Long, val address: String) : AutoTripEffect
    data object DismissAsk : AutoTripEffect
    data class BeginGrace(val disconnectedAt: Long, val stopAt: Long) : AutoTripEffect
    data object EndGrace : AutoTripEffect

    /** Stop and save the trip, ending it at [endTime]. */
    data class StopTrip(val endTime: Long) : AutoTripEffect

    /** Save the current trip (ending at [endTime]) and keep recording for another vehicle. */
    data class SwitchTrip(val vehicleId: Long, val address: String, val endTime: Long) : AutoTripEffect
}

data class AutoTripTransition(
    val state: AutoTripState,
    val effects: List<AutoTripEffect> = emptyList(),
)
