package com.fearmikey.garage.obd

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of a one-shot "Read from OBD" odometer read (issue #113 phase 4). */
sealed interface OdometerReadResult {
    /** [km] at the PID's 0.1 km resolution; [vin] when the car also answered the VIN request. */
    data class Success(val km: Double, val vin: String?) : OdometerReadResult

    /** The car's supported-PID bitmaps don't include the odometer (most cars built before 2019). */
    data object NotSupported : OdometerReadResult

    /** The car was asked but sent no odometer value. [advertised]: its bitmaps claimed support. */
    data class NoData(val advertised: Boolean) : OdometerReadResult

    /** No adapter has been set up on the OBD2 scanner screen. */
    data object NoAdapter : OdometerReadResult

    /** The OBD2 scanner screen holds the connection right now. */
    data object AdapterBusy : OdometerReadResult

    /** The link to the adapter couldn't be opened. */
    data class ConnectFailed(val config: ObdAdapterConfig) : OdometerReadResult

    /** The adapter answered but can't talk to the car (ignition off, bus error, not an ELM327...). */
    data class AdapterError(val reason: ObdAdapterError, val detail: String?) : OdometerReadResult

    /** The adapter stopped answering. */
    data object Timeout : OdometerReadResult

    /** The link dropped mid-read. */
    data object ConnectionLost : OdometerReadResult
}

/**
 * Connects to the saved adapter, initializes the ELM327, reads the odometer (and the VIN, so the
 * caller can warn about a different car), then disconnects. Used by the Update-odometer dialog.
 * It never writes anything: the caller prefills the reading and the user confirms it.
 */
@Singleton
open class ObdOdometerReader @Inject constructor(
    private val connectionManager: ObdConnectionManager,
) {
    open suspend fun read(config: ObdAdapterConfig): OdometerReadResult {
        // Opening a second link would close the scanner screen's session under it.
        if (connectionManager.isConnected) return OdometerReadResult.AdapterBusy
        try {
            if (!connectionManager.connect(config)) return OdometerReadResult.ConnectFailed(config)
            val session = connectionManager.createSession() ?: return OdometerReadResult.ConnectFailed(config)
            session.init()
            return when (val reading = session.readOdometer()) {
                is OdometerReading.Km -> OdometerReadResult.Success(reading.km, readVinQuietly(session))
                OdometerReading.NotSupported -> OdometerReadResult.NotSupported
                is OdometerReading.NoData -> OdometerReadResult.NoData(advertised = reading.support == OdometerSupport.SUPPORTED)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ObdAdapterException) {
            return OdometerReadResult.AdapterError(e.reason, e.detail)
        } catch (_: ObdTimeoutException) {
            return OdometerReadResult.Timeout
        } catch (_: IOException) {
            return OdometerReadResult.ConnectionLost
        } finally {
            withContext(NonCancellable) { runCatching { connectionManager.disconnect() } }
        }
    }

    /** The VIN only feeds a warning, so any failure just leaves it out. */
    private suspend fun readVinQuietly(session: ObdParser): String? = try {
        session.readVin()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
