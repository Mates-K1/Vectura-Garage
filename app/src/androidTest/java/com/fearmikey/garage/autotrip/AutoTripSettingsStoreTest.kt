package com.fearmikey.garage.autotrip

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Real DataStore: the per-vehicle car device and the state machine survive a reopen. */
@RunWith(AndroidJUnit4::class)
class AutoTripSettingsStoreTest {

    @Test
    fun deviceMovesBetweenVehiclesAndStatePersists() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AutoTripSettingsStore(context)
        val a = "test-vehicle-a"
        val b = "test-vehicle-b"
        withTimeout(10_000) {
            val originalState = store.machineState()
            try {
                store.setDevice(a, AutoTripDevice("aa:bb:cc:dd:ee:01", "My Car"))
                assertEquals(AutoTripDevice("AA:BB:CC:DD:EE:01", "My Car"), AutoTripSettingsStore(context).devicesNow()[a])

                // Picking the same device for another vehicle moves it.
                store.setDevice(b, AutoTripDevice("AA:BB:CC:DD:EE:01", "My Car"))
                val reopened = AutoTripSettingsStore(context).devicesNow()
                assertNull(reopened[a])
                assertEquals("AA:BB:CC:DD:EE:01", reopened[b]?.address)

                val grace = AutoTripState.Grace(7L, "AA:BB:CC:DD:EE:01", 1_000L, 301_000L)
                store.setMachineState(grace)
                assertEquals(grace, AutoTripSettingsStore(context).machineState())
            } finally {
                store.clearDevice(a)
                store.clearDevice(b)
                store.setMachineState(originalState)
            }
            assertNull(store.devicesNow()[b])
        }
    }
}
