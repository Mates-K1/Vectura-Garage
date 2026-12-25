package com.fearmikey.garage.autotrip

import com.fearmikey.garage.autotrip.AutoTripEffect.AskToStart
import com.fearmikey.garage.autotrip.AutoTripEffect.BeginGrace
import com.fearmikey.garage.autotrip.AutoTripEffect.DismissAsk
import com.fearmikey.garage.autotrip.AutoTripEffect.EndGrace
import com.fearmikey.garage.autotrip.AutoTripEffect.StartTrip
import com.fearmikey.garage.autotrip.AutoTripEffect.StopTrip
import com.fearmikey.garage.autotrip.AutoTripEffect.SwitchTrip
import com.fearmikey.garage.autotrip.AutoTripEvent.Connected
import com.fearmikey.garage.autotrip.AutoTripEvent.Detach
import com.fearmikey.garage.autotrip.AutoTripEvent.Disconnected
import com.fearmikey.garage.autotrip.AutoTripEvent.GraceTimer
import com.fearmikey.garage.autotrip.AutoTripEvent.StartFailed
import com.fearmikey.garage.autotrip.AutoTripEvent.TripEnded
import com.fearmikey.garage.autotrip.AutoTripEvent.TripStarted
import com.fearmikey.garage.autotrip.AutoTripState.Asking
import com.fearmikey.garage.autotrip.AutoTripState.Grace
import com.fearmikey.garage.autotrip.AutoTripState.Idle
import com.fearmikey.garage.autotrip.AutoTripState.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoTripMachineTest {

    private val car = "AA:BB:CC:DD:EE:01"
    private val truck = "AA:BB:CC:DD:EE:02"
    private val headphones = "11:22:33:44:55:66"
    private val grace = AutoTripMachine.DEFAULT_GRACE_MILLIS

    private fun ctx(
        tripRunning: Boolean = false,
        background: Boolean = true,
        map: Map<String, List<Long>> = mapOf(car to listOf(1L), truck to listOf(2L)),
    ) = AutoTripContext(vehiclesByAddress = map, tripRunning = tripRunning, canStartInBackground = background)

    private fun reduce(state: AutoTripState, event: AutoTripEvent, context: AutoTripContext = ctx()) =
        AutoTripMachine.reduce(state, event, context)

    @Test
    fun `connect starts a trip for the vehicle that chose the device`() {
        val t = reduce(Idle, Connected(car, 0))
        assertEquals(Recording(1L, car), t.state)
        assertEquals(listOf(StartTrip(1L, car)), t.effects)
    }

    @Test
    fun `addresses match regardless of case and spaces`() {
        val t = reduce(Idle, Connected(" aa:bb:cc:dd:ee:02 ", 0))
        assertEquals(Recording(2L, truck), t.state)
    }

    @Test
    fun `unknown device is ignored`() {
        val t = reduce(Idle, Connected(headphones, 0))
        assertEquals(Idle, t.state)
        assertTrue(t.effects.isEmpty())
    }

    @Test
    fun `device listed for two vehicles is ignored`() {
        val t = reduce(Idle, Connected(car, 0), ctx(map = mapOf(car to listOf(1L, 3L))))
        assertEquals(Idle, t.state)
        assertTrue(t.effects.isEmpty())
    }

    @Test
    fun `without background start it asks with a notification`() {
        val t = reduce(Idle, Connected(car, 0), ctx(background = false))
        assertEquals(Asking(1L, car), t.state)
        assertEquals(listOf(AskToStart(1L, car)), t.effects)
    }

    @Test
    fun `a trip started by hand is never taken over`() {
        val t = reduce(Idle, Connected(car, 0), ctx(tripRunning = true))
        assertEquals(Idle, t.state)
        assertTrue(t.effects.isEmpty())
        // ...and a disconnect of that car doesn't stop it either.
        val d = reduce(Idle, Disconnected(car, 10), ctx(tripRunning = true))
        assertTrue(d.effects.isEmpty())
    }

    @Test
    fun `disconnect starts the grace period instead of stopping`() {
        val t = reduce(Recording(1L, car), Disconnected(car, 1_000), ctx(tripRunning = true))
        assertEquals(Grace(1L, car, disconnectedAt = 1_000, stopAt = 1_000 + grace), t.state)
        assertEquals(listOf(BeginGrace(1_000, 1_000 + grace)), t.effects)
    }

    @Test
    fun `reconnect within the grace period keeps the same trip`() {
        val g = Grace(1L, car, 1_000, 1_000 + grace)
        val t = reduce(g, Connected(car, 60_000), ctx(tripRunning = true))
        assertEquals(Recording(1L, car), t.state)
        assertEquals(listOf(EndGrace), t.effects)
    }

    @Test
    fun `grace timer stops the trip backdated to the disconnect`() {
        val g = Grace(1L, car, 1_000, 1_000 + grace)
        val early = reduce(g, GraceTimer(1_000 + grace - 1), ctx(tripRunning = true))
        assertEquals(g, early.state)
        assertTrue(early.effects.isEmpty())
        val due = reduce(g, GraceTimer(1_000 + grace), ctx(tripRunning = true))
        assertEquals(Idle, due.state)
        assertEquals(listOf(StopTrip(endTime = 1_000)), due.effects)
    }

    @Test
    fun `repeated disconnect does not push the deadline out`() {
        val g = Grace(1L, car, 1_000, 1_000 + grace)
        val t = reduce(g, Disconnected(car, 90_000), ctx(tripRunning = true))
        assertEquals(g, t.state)
        assertTrue(t.effects.isEmpty())
    }

    @Test
    fun `other devices disconnecting do not end the trip`() {
        val r = Recording(1L, car)
        val t = reduce(r, Disconnected(headphones, 5), ctx(tripRunning = true))
        assertEquals(r, t.state)
        assertTrue(t.effects.isEmpty())
    }

    @Test
    fun `duplicate connect while recording is ignored`() {
        val r = Recording(1L, car)
        assertEquals(AutoTripTransition(r), reduce(r, Connected(car, 5), ctx(tripRunning = true)))
        assertEquals(AutoTripTransition(r), reduce(r, Connected(truck, 5), ctx(tripRunning = true)))
    }

    @Test
    fun `switching cars during the grace period saves the first trip and records the second`() {
        val g = Grace(1L, car, 1_000, 1_000 + grace)
        val t = reduce(g, Connected(truck, 30_000), ctx(tripRunning = true))
        assertEquals(Recording(2L, truck), t.state)
        assertEquals(listOf(SwitchTrip(2L, truck, endTime = 1_000)), t.effects)
    }

    @Test
    fun `stale recording state after the trip ended is treated as idle`() {
        // Process died or the user stopped the trip: the next connect starts a fresh trip.
        val t = reduce(Recording(1L, car), Connected(car, 0), ctx(tripRunning = false))
        assertEquals(Recording(1L, car), t.state)
        assertEquals(listOf(StartTrip(1L, car)), t.effects)
        val g = reduce(Grace(1L, car, 0, grace), GraceTimer(grace), ctx(tripRunning = false))
        assertEquals(Idle, g.state)
        assertTrue(g.effects.isEmpty())
    }

    @Test
    fun `trip ended clears recording and grace`() {
        assertEquals(Idle, reduce(Recording(1L, car), TripEnded, ctx(tripRunning = true)).state)
        assertEquals(Idle, reduce(Grace(1L, car, 0, 1), TripEnded, ctx(tripRunning = true)).state)
        assertEquals(Asking(1L, car), reduce(Asking(1L, car), TripEnded).state)
    }

    @Test
    fun `asking is dismissed when the car disconnects`() {
        val t = reduce(Asking(1L, car), Disconnected(car, 5), ctx(background = false))
        assertEquals(Idle, t.state)
        assertEquals(listOf(DismissAsk), t.effects)
    }

    @Test
    fun `tapping Start on the question records an automatic trip`() {
        val t = reduce(Asking(1L, car), TripStarted(1L, autoAddress = car), ctx(tripRunning = true))
        assertEquals(Recording(1L, car), t.state)
        assertEquals(listOf(DismissAsk), t.effects)
    }

    @Test
    fun `starting by hand while asked dismisses the question`() {
        val t = reduce(Asking(1L, car), TripStarted(1L, autoAddress = null), ctx(tripRunning = true))
        assertEquals(Idle, t.state)
        assertEquals(listOf(DismissAsk), t.effects)
    }

    @Test
    fun `a refused background start falls back to asking`() {
        val t = reduce(Recording(1L, car), StartFailed(1L, car), ctx(tripRunning = false))
        assertEquals(Asking(1L, car), t.state)
        assertEquals(listOf(AskToStart(1L, car)), t.effects)
    }

    @Test
    fun `detach stops managing the trip`() {
        assertEquals(AutoTripTransition(Idle), reduce(Recording(1L, car), Detach, ctx(tripRunning = true)))
        assertEquals(
            AutoTripTransition(Idle, listOf(EndGrace)),
            reduce(Grace(1L, car, 0, 1), Detach, ctx(tripRunning = true)),
        )
        assertEquals(AutoTripTransition(Idle, listOf(DismissAsk)), reduce(Asking(1L, car), Detach))
    }

    @Test
    fun `gas station stop keeps one trip end to end`() {
        var state: AutoTripState = Idle
        val effects = mutableListOf<AutoTripEffect>()
        fun step(e: AutoTripEvent, running: Boolean) {
            val t = reduce(state, e, ctx(tripRunning = running))
            state = t.state
            effects += t.effects
        }
        step(Connected(car, 0), running = false)
        step(Disconnected(car, 600_000), running = true) // engine off at the pump
        step(GraceTimer(650_000), running = true) // early wake-up: nothing happens
        step(Connected(car, 840_000), running = true) // back in after 4 minutes
        step(Disconnected(car, 2_000_000), running = true) // home
        step(GraceTimer(2_000_000 + grace), running = true)
        assertEquals(Idle, state)
        assertEquals(
            listOf(
                StartTrip(1L, car),
                BeginGrace(600_000, 600_000 + grace),
                EndGrace,
                BeginGrace(2_000_000, 2_000_000 + grace),
                StopTrip(endTime = 2_000_000),
            ),
            effects,
        )
    }

    @Test
    fun `state survives encode and decode`() {
        listOf(
            Idle,
            Asking(3L, car),
            Recording(4L, truck),
            Grace(5L, car, 1_234L, 5_678L),
        ).forEach { assertEquals(it, AutoTripState.decode(AutoTripState.encode(it))) }
        assertEquals(Idle, AutoTripState.decode(null))
        assertEquals(Idle, AutoTripState.decode("garbage"))
        assertEquals(Idle, AutoTripState.decode("grace|1|$car|x"))
    }

    @Test
    fun `vehicles by address skips deleted vehicles and groups duplicates`() {
        val map = AutoTripMachine.vehiclesByAddress(
            addressByVehicleUuid = mapOf("u1" to car.lowercase(), "u2" to truck, "gone" to headphones),
            vehicleIdByUuid = mapOf("u1" to 1L, "u2" to 2L),
        )
        assertEquals(mapOf(car to listOf(1L), truck to listOf(2L)), map)
    }

    @Test
    fun `assigning a device moves it away from another vehicle`() {
        val current = mapOf("u1" to car, "u2" to truck.lowercase())
        assertEquals(listOf("u2"), AutoTripMachine.uuidsToClearOnAssign(current, "u1", truck))
        assertEquals(emptyList<String>(), AutoTripMachine.uuidsToClearOnAssign(current, "u1", car))
    }

    @Test
    fun `LE links of dual-mode head units are ignored`() {
        assertEquals(false, AutoTripMachine.isRelevantTransport(transport = 2, deviceType = 3))
        assertEquals(true, AutoTripMachine.isRelevantTransport(transport = 1, deviceType = 3))
        assertEquals(true, AutoTripMachine.isRelevantTransport(transport = 2, deviceType = 2))
        assertEquals(true, AutoTripMachine.isRelevantTransport(transport = -1, deviceType = 0))
    }

    @Test
    fun `status explains what is missing in order`() {
        fun s(d: Boolean = true, bt: Boolean = true, fine: Boolean = true, bg: Boolean = true, n: Boolean = true) =
            AutoTripStatus.of(d, bt, fine, bg, n)
        assertEquals(AutoTripStatus.OFF, s(d = false, bt = false))
        assertEquals(AutoTripStatus.NEEDS_BLUETOOTH_PERMISSION, s(bt = false, fine = false))
        assertEquals(AutoTripStatus.NEEDS_PRECISE_LOCATION, s(fine = false))
        assertEquals(AutoTripStatus.AUTOMATIC, s(n = false))
        assertEquals(AutoTripStatus.NEEDS_NOTIFICATIONS, s(bg = false, n = false))
        assertEquals(AutoTripStatus.ASKS_FIRST, s(bg = false))
    }
}
