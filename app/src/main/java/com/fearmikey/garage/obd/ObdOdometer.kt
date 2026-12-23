package com.fearmikey.garage.obd

import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import kotlin.math.roundToInt

/**
 * Whether a vehicle reports its odometer over OBD2 (Mode 01 PID A6, added to SAE J1979 in 2019;
 * most older cars don't have it), decided from the supported-PID bitmaps before asking for it.
 */
enum class OdometerSupport {
    /** PID A6 is set in the 01 A0 bitmap. */
    SUPPORTED,

    /** The bitmaps were read and A6 isn't in them (the chain ended before 01 A0, or A6's bit is clear). */
    NOT_SUPPORTED,

    /** No usable bitmap answer (none at all, or one in the chain went unanswered): worth just asking. */
    UNKNOWN,
}

/** What a single odometer request over an open ELM327 session gave. */
sealed interface OdometerReading {
    /** [km] keeps the PID's 0.1 km resolution. */
    data class Km(val km: Double) : OdometerReading

    /** The vehicle's bitmaps say it has no odometer PID; it wasn't asked. */
    data object NotSupported : OdometerReading

    /** Asked, but no usable answer came back (NO DATA, a short reply, 0 or an impossible value). */
    data class NoData(val support: OdometerSupport) : OdometerReading
}

/** Pure decoding and support logic for the OBD2 odometer (issue #113 phase 4). JVM-tested with byte strings. */
object ObdOdometer {
    const val PID = 0xA6

    /** The supported-PID bitmap whose range (A1-C0) holds the odometer. */
    private const val ODOMETER_BITMAP = 0xA0

    /** Anything above this is a garbage reply (all bits set is 429,496,729.5 km), not a real odometer. */
    const val MAX_PLAUSIBLE_KM = 5_000_000.0

    /**
     * Decides support from the PIDs the vehicle advertised ([supportedPids]) and the bitmap
     * requests that actually got a bitmap back ([bitmapsAnswered]: 0x00, 0x20, ...).
     *
     * Each bitmap's last bit says whether the next bitmap exists, so a chain that ends before
     * 01 A0 (the usual pre-2019 car stops at 01 40 or 01 60) means "not supported". A bitmap that
     * should have been answered but wasn't (timeout) leaves it unknown.
     */
    fun support(supportedPids: Set<Int>, bitmapsAnswered: Set<Int>): OdometerSupport {
        if (PID in supportedPids) return OdometerSupport.SUPPORTED
        if (ODOMETER_BITMAP in bitmapsAnswered) return OdometerSupport.NOT_SUPPORTED
        var base = 0x00
        while (base < ODOMETER_BITMAP) {
            if (base !in bitmapsAnswered) return OdometerSupport.UNKNOWN
            if ((base + 0x20) !in supportedPids) return OdometerSupport.NOT_SUPPORTED
            base += 0x20
        }
        return OdometerSupport.UNKNOWN
    }

    /**
     * Decodes a `41 A6 AA BB CC DD` reply: (A·2²⁴ + B·2¹⁶ + C·2⁸ + D) / 10 km. Returns null for
     * NO DATA (no message), fewer than 4 data bytes, 0 (some modules send zeros when the value
     * isn't available) and implausible values.
     */
    fun parseKm(messages: List<String>): Double? {
        val d = ObdResponseParser.pidData(messages, PID, minBytes = 4) ?: return null
        val raw = (d[0].toLong() shl 24) or (d[1].toLong() shl 16) or (d[2].toLong() shl 8) or d[3].toLong()
        if (raw <= 0L) return null
        val km = raw / 10.0
        return km.takeIf { it <= MAX_PLAUSIBLE_KM }
    }

    /** The whole number to put in an odometer field in [unitSystem]'s distance unit (km or mi). */
    fun displayValue(km: Double, unitSystem: UnitSystem): Int = when (unitSystem) {
        UnitSystem.METRIC -> km.roundToInt()
        UnitSystem.IMPERIAL, UnitSystem.UK_MIXED -> UnitConverter.kmToMiles(km).roundToInt()
    }
}
