package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Mileage report periods, totals, units and CSV (DECISIONS D13). */
class MileageReportTest {

    private val zone: ZoneId = ZoneId.of("America/Chicago")

    private fun at(date: LocalDate, time: LocalTime? = LocalTime.NOON): Long = TripDates.startMillis(date, time, zone)

    private var nextId = 1L

    /** A canonical trip (odometer span = distance), like the app writes. */
    private fun trip(
        start: Long,
        category: TripCategory = TripCategory.BUSINESS,
        miles: Double = 10.0,
        rate: Double = 0.70,
        tolls: Double = 0.0,
        parking: Double = 0.0,
        vehicleId: Long = 1,
        notes: String = "",
        startOdometer: Double = 0.0,
        reimbursed: Boolean = false,
    ) = TripRecord(
        id = nextId++, vehicleId = vehicleId, startDate = start, endDate = start, startOdometer = startOdometer,
        endOdometer = startOdometer + miles, calculatedDistance = miles, category = category, reimbursementRate = rate,
        tollExpense = tolls, parkingExpense = parking, notes = notes, isReimbursed = reimbursed,
    )

    // --- Periods ---

    @Test
    fun `this week starts on the locale's first day and spans seven days`() {
        val thursday = LocalDate.of(2026, 12, 24)
        assertEquals(
            ReportRange(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 26)),
            MileageReport.range(ReportPeriod.THIS_WEEK, thursday, DayOfWeek.SUNDAY),
        )
        assertEquals(
            ReportRange(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 27)),
            MileageReport.range(ReportPeriod.THIS_WEEK, thursday, DayOfWeek.MONDAY),
        )
        // The first day itself starts its own week.
        val sunday = LocalDate.of(2026, 12, 20)
        assertEquals(sunday, MileageReport.range(ReportPeriod.THIS_WEEK, sunday, DayOfWeek.SUNDAY).start)
        assertEquals(LocalDate.of(2026, 12, 14), MileageReport.range(ReportPeriod.THIS_WEEK, sunday, DayOfWeek.MONDAY).start)
    }

    @Test
    fun `month, year and last year are whole calendar ranges, leap years included`() {
        val today = LocalDate.of(2028, 2, 10)
        assertEquals(ReportRange(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)), MileageReport.range(ReportPeriod.THIS_MONTH, today, DayOfWeek.SUNDAY))
        assertEquals(ReportRange(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31)), MileageReport.range(ReportPeriod.THIS_YEAR, today, DayOfWeek.SUNDAY))
        assertEquals(ReportRange(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31)), MileageReport.range(ReportPeriod.LAST_YEAR, today, DayOfWeek.SUNDAY))
    }

    @Test
    fun `custom range is ordered and falls back to today`() {
        val today = LocalDate.of(2026, 12, 24)
        val a = LocalDate.of(2026, 3, 1)
        val b = LocalDate.of(2026, 3, 31)
        assertEquals(ReportRange(a, b), MileageReport.range(ReportPeriod.CUSTOM, today, DayOfWeek.SUNDAY, b, a))
        assertEquals(ReportRange(a, a), MileageReport.range(ReportPeriod.CUSTOM, today, DayOfWeek.SUNDAY, a, null))
        assertEquals(ReportRange(today, today), MileageReport.range(ReportPeriod.CUSTOM, today, DayOfWeek.SUNDAY))
    }

    @Test
    fun `period boundaries are local midnights, both end days included`() {
        val range = ReportRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        val trips = listOf(
            trip(at(LocalDate.of(2026, 11, 30), LocalTime.of(23, 59)), notes = "before"),
            trip(at(LocalDate.of(2026, 12, 1), null), notes = "first day, day only"),
            trip(at(LocalDate.of(2026, 12, 1), LocalTime.of(0, 1)), notes = "first day"),
            trip(at(LocalDate.of(2026, 12, 31), LocalTime.of(23, 59)), notes = "last day"),
            trip(at(LocalDate.of(2027, 1, 1), null), notes = "after"),
        )
        assertEquals(
            listOf("first day, day only", "first day", "last day"),
            MileageReport.tripsIn(trips, range, null, zone).map { it.notes },
        )
        // The same instants in another zone fall on other days.
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertFalse(range.contains(at(LocalDate.of(2026, 12, 31), LocalTime.of(23, 59)), tokyo))
    }

    @Test
    fun `daylight saving days keep their local boundaries`() {
        // Chicago springs forward on Mar 8, 2026: that day has 23 hours.
        val range = ReportRange(LocalDate.of(2026, 3, 8), LocalDate.of(2026, 3, 8))
        val window = range.millis(zone)
        assertEquals(23L * 3600 * 1000, window.last + 1 - window.first)
        assertTrue(range.contains(at(LocalDate.of(2026, 3, 8), LocalTime.of(23, 30)), zone))
        assertFalse(range.contains(at(LocalDate.of(2026, 3, 9), null), zone))
    }

    @Test
    fun `vehicle filter and oldest-first order`() {
        val range = ReportRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        val late = trip(at(LocalDate.of(2026, 12, 20)), vehicleId = 1)
        val early = trip(at(LocalDate.of(2026, 12, 2)), vehicleId = 1)
        val other = trip(at(LocalDate.of(2026, 12, 10)), vehicleId = 2)
        assertEquals(listOf(early, other, late), MileageReport.tripsIn(listOf(late, early, other), range, null, zone))
        assertEquals(listOf(early, late), MileageReport.tripsIn(listOf(late, early, other), range, 1, zone))
        assertEquals(listOf(other), MileageReport.tripsIn(listOf(late, early, other), range, 2, zone))
    }

    // --- Totals ---

    @Test
    fun `summary splits deductible and non-deductible with tolls and parking`() {
        val day = at(LocalDate.of(2026, 12, 2))
        val trips = listOf(
            trip(day, TripCategory.BUSINESS, miles = 100.0, rate = 0.70, tolls = 4.50, parking = 12.0),
            trip(day, TripCategory.BUSINESS, miles = 20.0, rate = 0.70),
            trip(day, TripCategory.MEDICAL, miles = 30.0, rate = 0.21),
            trip(day, TripCategory.CHARITY, miles = 10.0, rate = 0.0, parking = 5.0),
            trip(day, TripCategory.PERSONAL, miles = 40.0, rate = 0.70, tolls = 3.0),
            trip(day, TripCategory.COMMUTE, miles = 15.0),
            trip(day, TripCategory.OTHER, miles = 5.0),
        )
        val s = MileageReport.summarize(trips, UnitSystem.IMPERIAL)
        assertEquals(listOf(TripCategory.BUSINESS, TripCategory.MEDICAL, TripCategory.CHARITY), s.deductible.map { it.category })
        assertEquals(listOf(TripCategory.PERSONAL, TripCategory.COMMUTE, TripCategory.OTHER), s.nonDeductible.map { it.category })

        val business = s.forCategory(TripCategory.BUSINESS)
        assertEquals(2, business.trips)
        assertEquals(120.0, business.miles, 1e-9)
        assertEquals(120 * 0.70 + 4.50 + 12.0, business.amount, 1e-9)
        assertEquals(30 * 0.21, s.forCategory(TripCategory.MEDICAL).amount, 1e-9)
        // No rate: tolls and parking still count (D10).
        assertEquals(5.0, s.forCategory(TripCategory.CHARITY).amount, 1e-9)
        // Non-deductible: distance only, never an amount, whatever the row stores.
        assertEquals(0.0, s.forCategory(TripCategory.PERSONAL).amount, 0.0)
        assertEquals(3.0, s.forCategory(TripCategory.PERSONAL).tolls, 0.0)

        assertEquals(160.0, s.deductibleMiles, 1e-9)
        assertEquals(60.0, s.nonDeductibleMiles, 1e-9)
        assertEquals(220.0, s.totalMiles, 1e-9)
        assertEquals(7, s.tripCount)
        assertEquals(TripDeduction.total(trips, UnitSystem.IMPERIAL), s.deductibleAmount, 1e-9)
    }

    @Test
    fun `empty report has every category at zero`() {
        val s = MileageReport.summarize(emptyList(), UnitSystem.METRIC)
        assertEquals(6, s.deductible.size + s.nonDeductible.size)
        assertEquals(0.0, s.totalMiles, 0.0)
        assertEquals(0.0, s.deductibleAmount, 0.0)
    }

    @Test
    fun `units - canonical miles convert for display, amounts stay the same, legacy rows read in the current unit`() {
        val day = at(LocalDate.of(2026, 12, 2))
        val canonical = trip(day, miles = 62.137119223733395, rate = 0.70)
        val metric = MileageReport.summarize(listOf(canonical), UnitSystem.METRIC)
        assertEquals(100.0, TripUnits.displayDistance(metric.deductibleMiles, UnitSystem.METRIC), 1e-9)
        assertEquals(
            MileageReport.summarize(listOf(canonical), UnitSystem.IMPERIAL).deductibleAmount,
            metric.deductibleAmount, 1e-9,
        )
        // An older row (both odometers 0) typed as 100 km at 0.40 per km.
        val legacy = TripRecord(
            id = 99, vehicleId = 1, startDate = day, endDate = day, startOdometer = 0.0, endOdometer = 0.0,
            calculatedDistance = 100.0, category = TripCategory.BUSINESS, reimbursementRate = 0.40,
            tollExpense = 0.0, parkingExpense = 0.0, notes = "", isReimbursed = false,
        )
        val legacyMetric = MileageReport.summarize(listOf(legacy), UnitSystem.METRIC)
        assertEquals(100.0, TripUnits.displayDistance(legacyMetric.deductibleMiles, UnitSystem.METRIC), 1e-9)
        assertEquals(40.0, legacyMetric.deductibleAmount, 1e-9)
    }

    @Test
    fun `business card totals count only business trips of the vehicle in the period`() {
        val today = LocalDate.of(2026, 12, 24) // Thursday
        val trips = listOf(
            trip(at(LocalDate.of(2026, 12, 21)), miles = 10.0, rate = 0.5),
            trip(at(LocalDate.of(2026, 12, 22)), TripCategory.PERSONAL, miles = 50.0),
            trip(at(LocalDate.of(2026, 12, 3)), miles = 20.0, rate = 0.5, tolls = 2.0),
            trip(at(LocalDate.of(2026, 12, 23)), miles = 7.0, vehicleId = 2),
            trip(at(LocalDate.of(2026, 11, 30)), miles = 99.0),
        )
        val week = MileageReport.businessTotals(trips, ReportPeriod.THIS_WEEK, today, DayOfWeek.MONDAY, 1, UnitSystem.IMPERIAL, zone)
        assertEquals(10.0 to 5.0, week)
        val month = MileageReport.businessTotals(trips, ReportPeriod.THIS_MONTH, today, DayOfWeek.MONDAY, 1, UnitSystem.IMPERIAL, zone)
        assertEquals(30.0, month.first, 1e-9)
        assertEquals(5.0 + 10.0 + 2.0, month.second, 1e-9)
    }

    @Test
    fun `odometer is real only when a start reading exists on a canonical row`() {
        assertFalse(MileageReport.hasRealOdometer(trip(0, startOdometer = 0.0)))
        assertTrue(MileageReport.hasRealOdometer(trip(0, startOdometer = 12_000.0)))
        val inconsistent = trip(0, startOdometer = 12_000.0).copy(endOdometer = 12_000.0)
        assertFalse(MileageReport.hasRealOdometer(inconsistent))
    }

    // --- CSV ---

    private val labels = MileageReportCsv.Labels(
        headers = listOf(
            "Date", "Time", "Vehicle", "Category", "Purpose / notes", "Start odometer (mi)", "End odometer (mi)",
            "Distance (mi)", "Rate (USD per mi)", "Tolls (USD)", "Parking (USD)", "Amount (USD)", "Reimbursed",
        ),
        yes = "Yes",
        no = "No",
        category = { it.name.lowercase().replaceFirstChar(Char::uppercase) },
    )

    @Test
    fun `csv escaping follows RFC 4180 and defuses formulas`() {
        assertEquals("plain", MileageReportCsv.escape("plain"))
        assertEquals("\"a,b\"", MileageReportCsv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", MileageReportCsv.escape("say \"hi\""))
        assertEquals("\"line1\nline2\"", MileageReportCsv.escape("line1\nline2"))
        assertEquals("\"cr\r\"", MileageReportCsv.escape("cr\r"))
        assertEquals("\" padded \"", MileageReportCsv.escape(" padded "))
        assertEquals("", MileageReportCsv.escape(""))
        assertEquals("'=SUM(A1:A9)", MileageReportCsv.escapeText("=SUM(A1:A9)"))
        assertEquals("'+1", MileageReportCsv.escapeText("+1"))
        assertEquals("'-trip", MileageReportCsv.escapeText("-trip"))
        assertEquals("\"'@x,y\"", MileageReportCsv.escapeText("@x,y"))
        assertEquals("Café ☕ – Zürich", MileageReportCsv.escapeText("Café ☕ – Zürich"))
    }

    @Test
    fun `csv rows carry date, time, units, rate, money and reimbursed`() {
        val day = LocalDate.of(2026, 12, 2)
        val business = trip(
            at(day, LocalTime.of(8, 5)), miles = 12.345, rate = 0.725, tolls = 1.5, parking = 0.25,
            notes = "Client visit, \"ACME\"", reimbursed = true,
        )
        val personal = trip(at(day, null), TripCategory.PERSONAL, miles = 3.0, rate = 0.725, tolls = 2.0)
        val withOdometer = trip(at(day, LocalTime.of(17, 0)), miles = 10.0, rate = 0.5, startOdometer = 12_000.04)
        val csv = MileageReportCsv.build(listOf(business, personal, withOdometer), { "2019 Honda Civic" }, UnitSystem.IMPERIAL, labels, zone)

        assertTrue(csv.startsWith(MileageReportCsv.BOM))
        val lines = csv.removePrefix(MileageReportCsv.BOM).split("\r\n")
        assertEquals(5, lines.size) // header, 3 rows, trailing empty after the last CRLF
        assertEquals("", lines.last())
        assertEquals(labels.headers.joinToString(","), lines[0])
        assertEquals("2026-12-02,08:05,2019 Honda Civic,Business,\"Client visit, \"\"ACME\"\"\",,,12.35,0.725,1.50,0.25,10.70,Yes", lines[1])
        // Day-only: no time. Not deductible: no rate, no amount; tolls still listed.
        assertEquals("2026-12-02,,2019 Honda Civic,Personal,,,,3.00,,2.00,0.00,,No", lines[2])
        assertEquals("2026-12-02,17:00,2019 Honda Civic,Business,,12000.0,12010.0,10.00,0.5,0.00,0.00,5.00,No", lines[3])
    }

    @Test
    fun `csv converts distance, odometer and rate to kilometers for metric`() {
        val t = trip(at(LocalDate.of(2026, 12, 2)), miles = 62.137119223733395, rate = 0.40 * 1.609344, startOdometer = 6213.7119223733395)
        val row = MileageReportCsv.row(t, { "Car" }, UnitSystem.METRIC, labels, zone)
        assertEquals("10000.0", row[5])
        assertEquals("10100.0", row[6])
        assertEquals("100.00", row[7])
        assertEquals("0.4", row[8])
        assertEquals("40.00", row[11])
        // UK mixed counts miles.
        val uk = MileageReportCsv.row(t, { "Car" }, UnitSystem.UK_MIXED, labels, zone)
        assertEquals("62.14", uk[7])
    }

    @Test(expected = IllegalArgumentException::class)
    fun `labels need one header per column`() {
        labels.copy(headers = labels.headers.drop(1))
    }
}
