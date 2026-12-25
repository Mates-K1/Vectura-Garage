package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitSystem
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * CSV export of the mileage report (DECISIONS D13).
 *
 * RFC 4180: comma separated, CRLF line ends, fields quoted when they hold a comma, quote, line
 * break or edge whitespace (inner quotes doubled), UTF-8 with a byte order mark so spreadsheet apps
 * read non-ASCII names and notes correctly. Dates are ISO (yyyy-MM-dd), times 24 h HH:mm (blank for
 * a day-only trip), numbers plain with a dot so every spreadsheet reads them as numbers whatever its
 * language. Distances and rates are in the user's unit (the header says which), money in the app
 * currency. Text cells that a spreadsheet would run as a formula (=, +, -, @ first) get a leading
 * apostrophe.
 */
object MileageReportCsv {

    const val BOM = "\uFEFF"
    private const val EOL = "\r\n"
    private val DATE = DateTimeFormatter.ISO_LOCAL_DATE
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    /** Localized header and value text, supplied by the screen (tests pass English). */
    data class Labels(
        val headers: List<String>,
        val yes: String,
        val no: String,
        val category: (TripCategory) -> String,
    ) {
        init {
            require(headers.size == COLUMN_COUNT) { "expected $COLUMN_COUNT headers, got ${headers.size}" }
        }
    }

    /**
     * Date, Time, Vehicle, Category, Purpose / notes, Start odometer, End odometer, Distance, Rate,
     * Tolls, Parking, Amount, Reimbursed.
     */
    const val COLUMN_COUNT = 13

    fun build(
        trips: List<TripRecord>,
        vehicleName: (Long) -> String,
        unitSystem: UnitSystem,
        labels: Labels,
        zone: ZoneId,
    ): String = buildString {
        append(BOM)
        append(labels.headers.joinToString(",") { escape(it) }).append(EOL)
        trips.forEach { trip -> append(row(trip, vehicleName, unitSystem, labels, zone).joinToString(",")).append(EOL) }
    }

    /** One trip's escaped cells, in [Labels.headers] order. */
    fun row(
        trip: TripRecord,
        vehicleName: (Long) -> String,
        unitSystem: UnitSystem,
        labels: Labels,
        zone: ZoneId,
    ): List<String> {
        val start = Instant.ofEpochMilli(trip.startDate).atZone(zone)
        val time = TripDates.localTime(trip.startDate, zone)
        val deductible = TripDeduction.isDeductible(trip.category)
        val realOdometer = MileageReport.hasRealOdometer(trip)
        return listOf(
            start.toLocalDate().format(DATE),
            time?.format(TIME).orEmpty(),
            escapeText(vehicleName(trip.vehicleId)),
            escapeText(labels.category(trip.category)),
            escapeText(trip.notes),
            if (realOdometer) plain(TripUnits.displayDistance(trip.startOdometer, unitSystem), 1) else "",
            if (realOdometer) plain(TripUnits.displayDistance(trip.endOdometer, unitSystem), 1) else "",
            plain(TripUnits.displayDistance(TripUnits.miles(trip, unitSystem), unitSystem), 2),
            if (deductible) plain(TripUnits.displayRate(TripUnits.ratePerMile(trip, unitSystem), unitSystem), 4, strip = true) else "",
            plain(trip.tollExpense, 2),
            plain(trip.parkingExpense, 2),
            if (deductible) plain(TripDeduction.amount(trip, unitSystem) ?: 0.0, 2) else "",
            if (trip.isReimbursed) escapeText(labels.yes) else escapeText(labels.no),
        )
    }

    /** RFC 4180 quoting. */
    fun escape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' } ||
            (value.isNotEmpty() && (value.first().isWhitespace() || value.last().isWhitespace()))
        return if (needsQuotes) "\"" + value.replace("\"", "\"\"") + "\"" else value
    }

    /** [escape] for free text, defusing spreadsheet formulas first. */
    fun escapeText(value: String): String {
        val safe = if (value.isNotEmpty() && value.first() in FORMULA_STARTS) "'$value" else value
        return escape(safe)
    }

    private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t')

    private fun plain(value: Double, decimals: Int, strip: Boolean = false): String {
        val rounded = BigDecimal(value.toString()).setScale(decimals, RoundingMode.HALF_UP)
            .let { if (it.signum() == 0) BigDecimal.ZERO.setScale(decimals) else it }
        return (if (strip) rounded.stripTrailingZeros() else rounded).toPlainString()
    }
}
