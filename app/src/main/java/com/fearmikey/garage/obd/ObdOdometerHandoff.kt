package com.fearmikey.garage.obd

import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Carries an odometer value read during an OBD2 scan to the Update-odometer dialog, which the
 * scanner screen opens with it prefilled (the user still checks it and taps Save). In memory only;
 * taken once, for the same vehicle, within [MAX_AGE_MS].
 */
@Singleton
class ObdOdometerHandoff @Inject constructor() {
    data class Pending(val vehicleId: Long, val km: Double, val vin: String?, val createdAt: Long)

    private val pending = AtomicReference<Pending?>(null)

    fun offer(vehicleId: Long, km: Double, vin: String?, now: Long = System.currentTimeMillis()) {
        pending.set(Pending(vehicleId, km, vin, now))
    }

    /** Returns and clears the pending reading for [vehicleId], or null (none, other vehicle, or stale). */
    fun take(vehicleId: Long, now: Long = System.currentTimeMillis()): Pending? {
        val p = pending.get() ?: return null
        if (p.vehicleId != vehicleId) return null
        if (!pending.compareAndSet(p, null)) return null
        return p.takeIf { now - it.createdAt in 0..MAX_AGE_MS }
    }

    companion object {
        const val MAX_AGE_MS = 10 * 60 * 1000L
    }
}
