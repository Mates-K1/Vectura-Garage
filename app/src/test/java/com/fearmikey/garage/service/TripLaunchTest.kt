package com.fearmikey.garage.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripLaunchTest {

    @Test
    fun `requested vehicle wins when it still exists`() {
        assertEquals(2L, TripLaunch.vehicleFor(2L, listOf(1L, 2L)))
    }

    @Test
    fun `a deleted requested vehicle falls back to the only vehicle, never to a guess among several`() {
        assertEquals(1L, TripLaunch.vehicleFor(9L, listOf(1L)))
        assertNull(TripLaunch.vehicleFor(9L, listOf(1L, 2L)))
        assertNull(TripLaunch.vehicleFor(null, listOf(1L, 2L)))
        assertNull(TripLaunch.vehicleFor(null, emptyList()))
    }

    @Test
    fun `missing location opens the explanation instead of starting`() {
        assertEquals(
            TripLaunchDecision.NEEDS_LOCATION,
            TripLaunch.decide(recording = false, hasPreciseLocation = false, vehicleId = 1L, vehicleCount = 1),
        )
    }

    @Test
    fun `a running trip is shown, not restarted, even without permission`() {
        assertEquals(
            TripLaunchDecision.ALREADY_RECORDING,
            TripLaunch.decide(recording = true, hasPreciseLocation = false, vehicleId = null, vehicleCount = 3),
        )
    }

    @Test
    fun `vehicle questions come before the permission question`() {
        assertEquals(TripLaunchDecision.NO_VEHICLE, TripLaunch.decide(false, hasPreciseLocation = false, vehicleId = null, vehicleCount = 0))
        assertEquals(TripLaunchDecision.CHOOSE_VEHICLE, TripLaunch.decide(false, hasPreciseLocation = false, vehicleId = null, vehicleCount = 2))
    }

    @Test
    fun `everything in place starts recording`() {
        assertEquals(TripLaunchDecision.START, TripLaunch.decide(false, hasPreciseLocation = true, vehicleId = 1L, vehicleCount = 2))
    }
}
