package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Crash recovery for GPS trips (persona finding E3): recorded distance is resumed or saved, never lost. */
class TripRecoveryTest {

    private val start = 1_700_000_000_000L

    private fun snapshot(
        meters: Double = 8046.72, // 5 mi
        updatedAt: Long = start + 20 * 60_000L,
        vehicleId: Long? = 3L,
        startTime: Long = start,
    ) = ActiveTripSnapshot(
        vehicleId = vehicleId,
        startTime = startTime,
        distanceMeters = meters,
        isPaused = false,
        updatedAt = updatedAt,
        lastLat = 41.88,
        lastLng = -87.63,
    )

    @Test
    fun `a restart right after the kill resumes the same trip when Android allows it`() {
        val snap = snapshot()
        val plan = TripRecovery.plan(snap, now = snap.updatedAt + 15_000L, canResume = true)
        assertEquals(TripRecoveryPlan.Resume(snap), plan)
    }

    @Test
    fun `without permission to resume the distance is saved, ending when the service was last alive`() {
        val snap = snapshot()
        val plan = TripRecovery.plan(snap, now = snap.updatedAt + 15_000L, canResume = false)
        assertTrue(plan is TripRecoveryPlan.SaveInterrupted)
        plan as TripRecoveryPlan.SaveInterrupted
        assertEquals(3L, plan.vehicleId)
        assertEquals(start, plan.startTime)
        assertEquals(snap.updatedAt, plan.endTime)
        assertEquals(5.0, plan.miles, 1e-9)
    }

    @Test
    fun `a late restart saves instead of gluing two drives together`() {
        val snap = snapshot()
        val late = snap.updatedAt + TripRecovery.RESUME_WINDOW_MILLIS + 1
        assertTrue(TripRecovery.plan(snap, late, canResume = true) is TripRecoveryPlan.SaveInterrupted)
        // Exactly at the window edge it still resumes.
        assertTrue(
            TripRecovery.plan(snap, snap.updatedAt + TripRecovery.RESUME_WINDOW_MILLIS, canResume = true)
                is TripRecoveryPlan.Resume,
        )
    }

    @Test
    fun `a trip killed before any heartbeat ends at its start`() {
        val snap = snapshot(updatedAt = 0L)
        val plan = TripRecovery.plan(snap, now = start + 60 * 60_000L, canResume = false) as TripRecoveryPlan.SaveInterrupted
        assertEquals(start, plan.endTime)
    }

    @Test
    fun `a phone clock set back never gives an end before the start`() {
        val snap = snapshot()
        val plan = TripRecovery.plan(snap, now = start - 5_000L, canResume = false) as TripRecoveryPlan.SaveInterrupted
        assertTrue(plan.endTime >= plan.startTime)
    }

    @Test
    fun `nothing worth saving is dropped`() {
        assertEquals(TripRecoveryPlan.Discard, TripRecovery.plan(null, start, canResume = true))
        assertEquals(TripRecoveryPlan.Discard, TripRecovery.plan(snapshot(startTime = 0L), start, canResume = false))
        assertEquals(TripRecoveryPlan.Discard, TripRecovery.plan(snapshot(vehicleId = null), start, canResume = false))
        // No distance yet: nothing to lose, so no empty trip is added (late or not resumable).
        assertEquals(TripRecoveryPlan.Discard, TripRecovery.plan(snapshot(meters = 0.0), start + 30 * 60_000L, canResume = false))
    }

    @Test
    fun `an empty trip killed moments ago is still resumed`() {
        val snap = snapshot(meters = 0.0, updatedAt = start)
        assertTrue(TripRecovery.plan(snap, start + 10_000L, canResume = true) is TripRecoveryPlan.Resume)
    }

    @Test
    fun `the saved row is canonical miles with the rate per mile`() {
        val trip = TripRecovery.recordedTrip(
            vehicleId = 3L, startTime = start, endTime = start + 1000, miles = 5.0, ratePerMile = 0.7,
            category = TripCategory.PERSONAL,
        )
        assertTrue(TripUnits.isCanonical(trip))
        assertEquals(5.0, trip.calculatedDistance, 0.0)
        assertEquals(5.0, trip.endOdometer - trip.startOdometer, 0.0)
        assertEquals(0.7, trip.reimbursementRate, 0.0)
        assertEquals(TripCategory.PERSONAL, trip.category)
        assertEquals(start, trip.startDate)
        assertEquals(start + 1000, trip.endDate)
    }

    @Test
    fun `a recorded trip without a start time starts at its end`() {
        val trip = TripRecovery.recordedTrip(3L, 0L, start, 1.0, 0.0, TripCategory.BUSINESS)
        assertEquals(start, trip.startDate)
    }
}
