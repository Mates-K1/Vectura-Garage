package com.fearmikey.garage.obd

import android.content.ContextWrapper
import com.fearmikey.garage.ui.util.UnitSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Odometer PID A6 decoding and the supported-PID decision (issue #113 phase 4), from raw ELM327 replies. */
class ObdOdometerTest {

    private fun msgs(raw: String) = ObdResponseParser.messages(raw, "01A6")

    @Test
    fun `decodes four bytes as tenths of a kilometer`() {
        // 0x0012D687 = 1,234,567 -> 123,456.7 km
        assertEquals(123_456.7, ObdOdometer.parseKm(msgs("41 A6 00 12 D6 87"))!!, 1e-9)
        assertEquals(1000.0, ObdOdometer.parseKm(msgs("41 A6 00 00 27 10"))!!, 1e-9)
        // Without spaces (ATS0) and after the protocol search chatter.
        assertEquals(0.1, ObdOdometer.parseKm(msgs("SEARCHING...\r41A600000001"))!!, 1e-9)
    }

    @Test
    fun `uses the first module that answers with a full value`() {
        assertEquals(123_456.7, ObdOdometer.parseKm(msgs("41 A6 00 12\r41 A6 00 12 D6 87"))!!, 1e-9)
    }

    @Test
    fun `no data, short, zero and garbage replies give no reading`() {
        assertNull(ObdOdometer.parseKm(msgs("NO DATA")))
        assertNull(ObdOdometer.parseKm(msgs("?")))
        assertNull(ObdOdometer.parseKm(msgs("41 A6 00 12 D6")))
        assertNull(ObdOdometer.parseKm(msgs("41 A6 00 00 00 00")))
        assertNull(ObdOdometer.parseKm(msgs("41 A6 FF FF FF FF")))
        // A reply for another PID isn't an odometer.
        assertNull(ObdOdometer.parseKm(msgs("41 A5 00 12 D6 87")))
    }

    @Test
    fun `a6 in the bitmaps means supported`() {
        assertEquals(
            OdometerSupport.SUPPORTED,
            ObdOdometer.support(setOf(0x20, 0x40, 0x60, 0x80, 0xA0, 0xA6), setOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0)),
        )
        // Real bitmap bytes: 01 A0 -> 04 00 00 00 sets only PID A6.
        assertEquals(setOf(0xA6), ObdResponseParser.parseSupportedPids(msgs("41 A0 04 00 00 00"), 0xA0))
    }

    @Test
    fun `a chain that ends before a0 means not supported`() {
        // Typical pre-2019 car: 0140's last bit is clear, so nothing above 0x60 exists.
        assertEquals(OdometerSupport.NOT_SUPPORTED, ObdOdometer.support(setOf(0x05, 0x20, 0x31, 0x40, 0x42), setOf(0x00, 0x20, 0x40)))
        // Only 0100 answered and it doesn't advertise 0x20.
        assertEquals(OdometerSupport.NOT_SUPPORTED, ObdOdometer.support(setOf(0x05, 0x0C), setOf(0x00)))
    }

    @Test
    fun `a0 read without the a6 bit means not supported`() {
        assertEquals(
            OdometerSupport.NOT_SUPPORTED,
            ObdOdometer.support(setOf(0x20, 0x40, 0x60, 0x80, 0xA0, 0xA4), setOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0)),
        )
    }

    @Test
    fun `missing bitmap answers leave support unknown`() {
        assertEquals(OdometerSupport.UNKNOWN, ObdOdometer.support(emptySet(), emptySet()))
        // 0120 was advertised but timed out: the rest of the chain is unknown.
        assertEquals(OdometerSupport.UNKNOWN, ObdOdometer.support(setOf(0x05, 0x20), setOf(0x00)))
        // 0x80 advertised A0, but 01A0 itself went unanswered.
        assertEquals(OdometerSupport.UNKNOWN, ObdOdometer.support(setOf(0x20, 0x40, 0x60, 0x80, 0xA0), setOf(0x00, 0x20, 0x40, 0x60, 0x80)))
    }

    @Test
    fun `converts to the user's distance unit`() {
        assertEquals(123_457, ObdOdometer.displayValue(123_456.7, UnitSystem.METRIC))
        assertEquals(76_712, ObdOdometer.displayValue(123_456.7, UnitSystem.IMPERIAL))
        assertEquals(76_712, ObdOdometer.displayValue(123_456.7, UnitSystem.UK_MIXED))
        assertEquals(7_456, ObdOdometer.displayValue(12_000.0, UnitSystem.IMPERIAL))
    }
}

/** readOdometer() over the in-memory ELM327 with the scenarios the emulator fake also serves. */
@OptIn(ExperimentalCoroutinesApi::class)
class ObdOdometerSessionTest {

    private fun supportedCar(odometerReply: String = "41 A6 00 12 D6 87") = FakeElm327.canCar().apply {
        responses["0140"] = "41 40 44 00 00 01"
        responses["0160"] = "41 60 00 00 00 01"
        responses["0180"] = "41 80 00 00 00 01"
        responses["01A0"] = "41 A0 04 00 00 00"
        responses["01A6"] = odometerReply
    }

    @Test
    fun `supported car reads the odometer`() = runTest {
        val elm = supportedCar()
        val parser = ObdParser(elm.input, elm.output, StandardTestDispatcher(testScheduler))
        parser.init()

        assertEquals(OdometerSupport.SUPPORTED, parser.odometerSupport)
        assertEquals(setOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0), parser.supportedPidBitmaps)
        assertEquals(OdometerReading.Km(123_456.7), parser.readOdometer())
        assertEquals(123_456, parser.readOdometerKm())
    }

    @Test
    fun `pre 2019 car is not asked`() = runTest {
        val elm = FakeElm327.canCar()
        val parser = ObdParser(elm.input, elm.output, StandardTestDispatcher(testScheduler))
        parser.init()

        assertEquals(OdometerSupport.NOT_SUPPORTED, parser.odometerSupport)
        assertEquals(OdometerReading.NotSupported, parser.readOdometer())
        assertFalse("01A6" in elm.commands)
    }

    @Test
    fun `advertised but no data`() = runTest {
        val elm = supportedCar(odometerReply = "NO DATA")
        val parser = ObdParser(elm.input, elm.output, StandardTestDispatcher(testScheduler))
        parser.init()

        assertEquals(OdometerReading.NoData(OdometerSupport.SUPPORTED), parser.readOdometer())
        assertTrue("01A6" in elm.commands)
    }

    @Test
    fun `no bitmaps at all means just ask`() = runTest {
        val elm = supportedCar().apply { responses["0100"] = "SEARCHING...\rNO DATA" }
        val parser = ObdParser(elm.input, elm.output, StandardTestDispatcher(testScheduler))
        parser.init()

        assertEquals(OdometerSupport.UNKNOWN, parser.odometerSupport)
        assertEquals(OdometerReading.Km(123_456.7), parser.readOdometer())
    }

    @Test
    fun `a bitmap that times out leaves support unknown and the odometer is still tried`() = runTest {
        val elm = supportedCar().apply { silentCommands += "0160" }
        val parser = ObdParser(elm.input, elm.output, StandardTestDispatcher(testScheduler))
        parser.init()

        assertEquals(setOf(0x00, 0x20, 0x40), parser.supportedPidBitmaps)
        assertEquals(OdometerSupport.UNKNOWN, parser.odometerSupport)
        assertEquals(OdometerReading.Km(123_456.7), parser.readOdometer())
    }
}

/** The one-shot reader behind "Read from OBD": connect, init, read, always disconnect. */
@OptIn(ExperimentalCoroutinesApi::class)
class ObdOdometerReaderTest {

    private class FakeManager(private val dispatcher: CoroutineDispatcher, var elm: FakeElm327) :
        ObdConnectionManager(ContextWrapper(null)) {
        var connectResult = true
        var open = false
        var connects = 0
        var disconnects = 0
        override val isConnected: Boolean get() = open
        override suspend fun connect(config: ObdAdapterConfig): Boolean {
            connects++
            return connectResult
        }
        override fun createSession(): ObdParser = ObdParser(elm.input, elm.output, dispatcher)
        override fun disconnect() {
            disconnects++
        }
    }

    private val wifi = ObdAdapterConfig.wifi("127.0.0.1", 35000)

    private fun supportedCar() = FakeElm327.canCar().apply {
        responses["0140"] = "41 40 44 00 00 01"
        responses["0160"] = "41 60 00 00 00 01"
        responses["0180"] = "41 80 00 00 00 01"
        responses["01A0"] = "41 A0 04 00 00 00"
        responses["01A6"] = "41 A6 00 12 D6 87"
    }

    @Test
    fun `reads km and vin, then disconnects`() = runTest {
        val manager = FakeManager(StandardTestDispatcher(testScheduler), supportedCar())
        val result = ObdOdometerReader(manager).read(wifi)

        assertEquals(OdometerReadResult.Success(123_456.7, "1HGCM82633A004352"), result)
        assertEquals(1, manager.disconnects)
    }

    @Test
    fun `unsupported car`() = runTest {
        val manager = FakeManager(StandardTestDispatcher(testScheduler), FakeElm327.canCar())
        assertEquals(OdometerReadResult.NotSupported, ObdOdometerReader(manager).read(wifi))
        assertEquals(1, manager.disconnects)
    }

    @Test
    fun `no data tells whether the car advertised it`() = runTest {
        val elm = supportedCar().apply { responses["01A6"] = "NO DATA" }
        val manager = FakeManager(StandardTestDispatcher(testScheduler), elm)
        assertEquals(OdometerReadResult.NoData(advertised = true), ObdOdometerReader(manager).read(wifi))
    }

    @Test
    fun `missing vin still returns the reading`() = runTest {
        val elm = supportedCar().apply { responses["0902"] = "NO DATA" }
        val manager = FakeManager(StandardTestDispatcher(testScheduler), elm)
        assertEquals(OdometerReadResult.Success(123_456.7, null), ObdOdometerReader(manager).read(wifi))
    }

    @Test
    fun `ignition off is an adapter error`() = runTest {
        val elm = supportedCar().apply { responses["0100"] = "SEARCHING...\rUNABLE TO CONNECT" }
        val manager = FakeManager(StandardTestDispatcher(testScheduler), elm)
        val result = ObdOdometerReader(manager).read(wifi)
        assertEquals(ObdAdapterError.UNABLE_TO_CONNECT, (result as OdometerReadResult.AdapterError).reason)
        assertEquals(1, manager.disconnects)
    }

    @Test
    fun `failed connect`() = runTest {
        val manager = FakeManager(StandardTestDispatcher(testScheduler), supportedCar()).apply { connectResult = false }
        assertEquals(OdometerReadResult.ConnectFailed(wifi), ObdOdometerReader(manager).read(wifi))
        assertEquals(1, manager.disconnects)
    }

    @Test
    fun `does not steal the scanner screen's open connection`() = runTest {
        val manager = FakeManager(StandardTestDispatcher(testScheduler), supportedCar()).apply { open = true }
        assertEquals(OdometerReadResult.AdapterBusy, ObdOdometerReader(manager).read(wifi))
        assertEquals(0, manager.connects)
        assertEquals(0, manager.disconnects)
    }

    @Test
    fun `adapter that stops answering is a timeout`() = runTest {
        val elm = supportedCar().apply { silentCommands += "ATZ" }
        val manager = FakeManager(StandardTestDispatcher(testScheduler), elm)
        // A reset nobody answers means "not an ELM327", reported as an adapter error.
        assertEquals(ObdAdapterError.NOT_ELM327, (ObdOdometerReader(manager).read(wifi) as OdometerReadResult.AdapterError).reason)
        val stalled = supportedCar().apply { silentCommands += "01A6" }
        manager.elm = stalled
        assertEquals(OdometerReadResult.Timeout, ObdOdometerReader(manager).read(wifi))
    }
}

class ObdOdometerHandoffTest {

    @Test
    fun `hands over once, only to the same vehicle, while fresh`() {
        val handoff = ObdOdometerHandoff()
        handoff.offer(vehicleId = 7, km = 1000.0, vin = "V", now = 0)

        assertNull(handoff.take(vehicleId = 8, now = 1))
        assertEquals(1000.0, handoff.take(vehicleId = 7, now = 2)!!.km, 0.0)
        assertNull(handoff.take(vehicleId = 7, now = 3))

        handoff.offer(vehicleId = 7, km = 1000.0, vin = null, now = 0)
        assertNull(handoff.take(vehicleId = 7, now = ObdOdometerHandoff.MAX_AGE_MS + 1))
    }
}
