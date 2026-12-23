package com.fearmikey.garage.data.trip

import android.util.Log
import com.fearmikey.garage.data.local.dao.TripDao
import com.fearmikey.garage.data.repository.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rewrites legacy trip rows (distance and rate in an unknown unit, see [TripUnits]) into canonical
 * miles, reading each one in the distance unit active right now (docs/DECISIONS.md D7).
 *
 * Runs at app start (which also covers a restored pre-fix backup, since a restore restarts the app)
 * and before each Garage Server push and local unit switch, so a row synced from a phone that still
 * runs an older version is fixed by the first updated phone that sees it. Each rewrite is an
 * ordinary local edit: the sync triggers stamp it and queue it, so the canonical row reaches the
 * server and the other phones, where it is recognized as canonical and left alone. Rows already in
 * canonical form are never touched, so running it any number of times converts nothing twice.
 */
@Singleton
class TripUnitNormalizer @Inject constructor(
    private val tripDao: TripDao,
    private val preferencesRepository: PreferencesRepository,
) {
    private val mutex = Mutex()

    /** Converts every legacy trip row; returns how many were rewritten. Never throws. */
    suspend fun normalizeLegacyTrips(): Int = mutex.withLock {
        try {
            val legacy = tripDao.getTripsWithoutCanonicalDistance()
            if (legacy.isEmpty()) return@withLock 0
            val units = preferencesRepository.unitSystem.first()
            val rewritten = legacy.mapNotNull { TripUnits.normalized(it, units) }
            if (rewritten.isNotEmpty()) tripDao.updateTrips(rewritten)
            Log.i(TAG, "Converted ${rewritten.size} older trips to canonical miles (read as ${units.distanceUnit})")
            rewritten.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't convert older trips", e)
            0
        }
    }

    private companion object {
        const val TAG = "TripUnitNormalizer"
    }
}
