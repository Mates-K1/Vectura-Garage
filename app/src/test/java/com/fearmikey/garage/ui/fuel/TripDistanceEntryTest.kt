package com.fearmikey.garage.ui.fuel

import com.fearmikey.garage.ui.util.DecimalGroupingVisualTransformation
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.sanitizeDecimalInput
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class TripDistanceEntryTest {

    private val zone: ZoneId = ZoneId.of("America/Chicago")

    private fun day(year: Int, month: Int, dayOfMonth: Int, hour: Int = 0): Long =
        LocalDate.of(year, month, dayOfMonth).atStartOfDay(zone).plusHours(hour.toLong()).toInstant().toEpochMilli()

    @Test
    fun noEarlierReading_isUnavailable() {
        assertNull(tripBaseMileage(emptyList(), day(2026, 12, 6), zone = zone))
    }

    @Test
    fun onlyLaterReadings_isUnavailable() {
        val readings = listOf(OdometerReading(day(2026, 12, 10), 12_000.0))
        assertNull(tripBaseMileage(readings, day(2026, 12, 6), zone = zone))
    }

    @Test
    fun newFillUp_usesHighestReadingAcrossRecordTypes() {
        val readings = listOf(
            OdometerReading(day(2026, 11, 1), 10_000.0, fuelRecordId = 1),
            OdometerReading(day(2026, 11, 20), 10_450.0), // maintenance
            OdometerReading(day(2026, 11, 25), 10_300.0), // charging, lower than the oil change
        )
        assertEquals(10_450.0, tripBaseMileage(readings, day(2026, 12, 6, hour = 15), zone = zone)!!, 0.0)
    }

    @Test
    fun newFillUp_includesReadingsFromTheSameDay() {
        val readings = listOf(
            OdometerReading(day(2026, 12, 1), 10_000.0, fuelRecordId = 1),
            OdometerReading(day(2026, 12, 6, hour = 8), 10_200.0), // maintenance logged this morning
        )
        assertEquals(10_200.0, tripBaseMileage(readings, day(2026, 12, 6, hour = 18), zone = zone)!!, 0.0)
    }

    @Test
    fun newFillUp_backdated_ignoresLaterReadings() {
        val readings = listOf(
            OdometerReading(day(2026, 11, 1), 10_000.0, fuelRecordId = 1),
            OdometerReading(day(2026, 12, 1), 10_800.0, fuelRecordId = 2),
        )
        assertEquals(10_000.0, tripBaseMileage(readings, day(2026, 11, 15), zone = zone)!!, 0.0)
    }

    @Test
    fun editing_usesLatestReadingBeforeTheRecordNotTheNewest() {
        val edited = OdometerReading(day(2026, 11, 15), 10_400.0, fuelRecordId = 2)
        val readings = listOf(
            OdometerReading(day(2026, 11, 1), 10_000.0, fuelRecordId = 1),
            edited,
            OdometerReading(day(2026, 12, 1), 10_800.0, fuelRecordId = 3),
        )
        assertEquals(10_000.0, tripBaseMileage(readings, edited.date, editing = edited, zone = zone)!!, 0.0)
    }

    @Test
    fun editing_neverUsesTheRecordItself() {
        val edited = OdometerReading(day(2026, 11, 1), 10_000.0, fuelRecordId = 1)
        assertNull(tripBaseMileage(listOf(edited), edited.date, editing = edited, zone = zone))
    }

    @Test
    fun editing_sameDayReadings_orderedByOdometer() {
        val edited = OdometerReading(day(2026, 11, 15), 10_400.0, fuelRecordId = 2)
        val readings = listOf(
            OdometerReading(day(2026, 11, 1), 10_000.0, fuelRecordId = 1),
            OdometerReading(day(2026, 11, 15), 10_250.0), // earlier the same day
            edited,
            OdometerReading(day(2026, 11, 15), 10_600.0, fuelRecordId = 3), // later the same day
        )
        assertEquals(10_250.0, tripBaseMileage(readings, edited.date, editing = edited, zone = zone)!!, 0.0)
    }

    @Test
    fun editing_withChangedDate_usesTheNewDate() {
        val edited = OdometerReading(day(2026, 11, 15), 10_400.0, fuelRecordId = 2)
        val readings = listOf(
            OdometerReading(day(2026, 11, 1), 10_000.0, fuelRecordId = 1),
            edited,
            OdometerReading(day(2026, 12, 1), 10_800.0, fuelRecordId = 3),
        )
        assertEquals(10_800.0, tripBaseMileage(readings, day(2026, 12, 5), editing = edited, zone = zone)!!, 0.0)
    }

    @Test
    fun firstFillUp_usesInitialMileage() {
        // Persona E12: "Trip distance needs an earlier odometer reading" on the first fill-up, although
        // the vehicle was added with its mileage.
        assertEquals(118_500.0, tripBaseMileage(emptyList(), day(2026, 12, 6), zone = zone, initialMileage = 118_500.0)!!, 0.0)
        assertNull(tripBaseMileage(emptyList(), day(2026, 12, 6), zone = zone, initialMileage = 0.0))
    }

    @Test
    fun earlierReading_beatsInitialMileage() {
        val readings = listOf(OdometerReading(day(2026, 12, 1), 118_700.0, fuelRecordId = 1))
        assertEquals(118_700.0, tripBaseMileage(readings, day(2026, 12, 6), zone = zone, initialMileage = 118_500.0)!!, 0.0)
    }

    @Test
    fun unknownReadings_areNotABase() {
        val readings = listOf(OdometerReading(day(2026, 12, 1), 0.0, maintenanceRecordId = 4))
        assertNull(tripBaseMileage(readings, day(2026, 12, 6), zone = zone))
    }

    @Test
    fun resultIsBasePlusDistance() {
        assertEquals(10_317.0, tripResultMiles(10_000.0, "317", UnitSystem.IMPERIAL)!!, 1e-9)
        assertEquals(10_000.0, tripResultMiles(10_000.0, "0", UnitSystem.IMPERIAL)!!, 1e-9)
    }

    @Test
    fun resultKeepsDecimals_dotAndComma() {
        // Persona E2: "395.2" became 3,952.
        assertEquals(119_680.2, tripResultMiles(119_285.0, "395.2", UnitSystem.IMPERIAL)!!, 1e-9)
        assertEquals(119_680.2, tripResultMiles(119_285.0, "395,2", UnitSystem.IMPERIAL)!!, 1e-9)
        // km: 100.5 km = 62.447... mi
        assertEquals(1_000.0 + 100.5 / 1.609344, tripResultMiles(1_000.0, "100,5", UnitSystem.METRIC)!!, 1e-6)
    }

    @Test
    fun resultMissingWithoutBaseOrDistance() {
        assertNull(tripResultMiles(null, "317", UnitSystem.IMPERIAL))
        assertNull(tripResultMiles(10_000.0, "", UnitSystem.IMPERIAL))
    }

    @Test
    fun editText_isTheDistanceWithDecimalsInTheLocale() {
        assertEquals("395.2", tripDistanceInputText(119_680.2, 119_285.0, UnitSystem.IMPERIAL, Locale.US))
        assertEquals("395,2", tripDistanceInputText(119_680.2, 119_285.0, UnitSystem.IMPERIAL, Locale.GERMANY))
        assertEquals("317", tripDistanceInputText(10_317.0, 10_000.0, UnitSystem.IMPERIAL, Locale.US))
        assertNull(tripDistanceInputText(9_000.0, 10_000.0, UnitSystem.IMPERIAL, Locale.US))
    }

    @Test
    fun typingADecimalKeepsTheSeparator_keystrokeByKeystroke() {
        // The field re-sanitizes after every keystroke: the trailing "." must survive.
        fun type(text: String, locale: Locale): String =
            text.fold("") { field, c -> sanitizeDecimalInput(field + c, locale) }
        assertEquals("395.2", type("395.2", Locale.US))
        assertEquals("395,2", type("395,2", Locale.GERMANY))
        // A keyboard with only "." in a comma locale still gives a decimal.
        assertEquals("395,2", type("395.2", Locale.GERMANY))
        assertEquals("395.2", type("395,2", Locale.US))
        assertEquals("0.5", type(".5", Locale.US))
        assertEquals("12.34", type("12.345", Locale.US))
        assertEquals("1.2", type("1..2", Locale.US))
        assertEquals("395.2", type("395.2,", Locale.US))
    }

    @Test
    fun pastedNumbers_keepGroupingApartFromDecimals() {
        assertEquals("1234.5", sanitizeDecimalInput("1,234.5", Locale.US))
        assertEquals("1234,5", sanitizeDecimalInput("1.234,5", Locale.GERMANY))
        assertEquals("1234", sanitizeDecimalInput("1,234", Locale.US))
        assertEquals("1234", sanitizeDecimalInput("1.234", Locale.GERMANY))
        assertEquals("1234567", sanitizeDecimalInput("1,234,567", Locale.US))
        assertEquals("", sanitizeDecimalInput("", Locale.US))
        assertEquals("7", sanitizeDecimalInput("007", Locale.US))
    }

    @Test
    fun groupingTransformation_showsLocaleSeparatorsAndMapsTheCursor() {
        val us = DecimalGroupingVisualTransformation(Locale.US).filter(AnnotatedString("1234.5"))
        assertEquals("1,234.5", us.text.text)
        assertEquals(0, us.offsetMapping.originalToTransformed(0))
        assertEquals(3, us.offsetMapping.originalToTransformed(2)) // after "12" -> after "1,2"
        assertEquals(7, us.offsetMapping.originalToTransformed(6))
        assertEquals(6, us.offsetMapping.transformedToOriginal(7))
        assertEquals(1, us.offsetMapping.transformedToOriginal(2)) // after "1," -> after "1"
        val de = DecimalGroupingVisualTransformation(Locale.GERMANY).filter(AnnotatedString("1234,5"))
        assertEquals("1.234,5", de.text.text)
        assertEquals("395.2", DecimalGroupingVisualTransformation(Locale.US).filter(AnnotatedString("395.2")).text.text)
    }
}
