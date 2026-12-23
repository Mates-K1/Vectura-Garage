package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

/**
 * Trip distances and rates in the app's canonical units (docs/DECISIONS.md D7).
 *
 * A trip stores [TripRecord.calculatedDistance] in **miles** and [TripRecord.reimbursementRate] as
 * money **per mile**, like every other distance in the database (fuel/maintenance odometers) and
 * like Vectura Garage Server already reads them. Screens convert to the user's unit for display and
 * back on save, so switching units never changes a saved trip.
 *
 * Older versions saved the number as typed or measured in the unit active at the time, with both
 * odometers 0. A row in canonical form is recognized by its odometer span: `endOdometer -
 * startOdometer == calculatedDistance` (the app writes start + miles, Garage Server computes the
 * distance from the odometers). A row that doesn't match is a legacy row in an unknown unit: it is
 * read in the phone's current unit ([miles], [ratePerMile]) until [TripUnitNormalizer] rewrites it
 * once into canonical form ([normalized]), after which every phone and the server agree on it.
 */
object TripUnits {
    /**
     * SQL condition for rows that aren't canonical yet ([isCanonical] negated, same tolerance);
     * TripDao.getTripsWithoutCanonicalDistance selects with it.
     */
    const val NOT_CANONICAL_SQL = "ABS((endOdometer - startOdometer) - calculatedDistance) > 0.000001"

    /** Odometer span vs. distance tolerance, in miles. */
    private const val CANONICAL_TOLERANCE = 0.000001

    private const val DISTANCE_INPUT_DECIMALS = 2
    private const val RATE_INPUT_DECIMALS = 4

    /** True when [trip] is stored in canonical miles (see the class doc). */
    fun isCanonical(trip: TripRecord): Boolean =
        abs((trip.endOdometer - trip.startOdometer) - trip.calculatedDistance) <= CANONICAL_TOLERANCE

    /** The trip's distance in miles; a legacy row is read in [unitSystem]. */
    fun miles(trip: TripRecord, unitSystem: UnitSystem): Double =
        if (isCanonical(trip)) trip.calculatedDistance
        else UnitConverter.canonicalMilesFromInput(trip.calculatedDistance, unitSystem)

    /** The trip's reimbursement rate per mile; a legacy row's rate is per [unitSystem]'s distance unit. */
    fun ratePerMile(trip: TripRecord, unitSystem: UnitSystem): Double =
        if (isCanonical(trip)) trip.reimbursementRate
        else ratePerMileFromDisplay(trip.reimbursementRate, unitSystem)

    /** Reimbursement amount: distance x rate, the same number in every unit system. */
    fun amount(trip: TripRecord, unitSystem: UnitSystem): Double =
        miles(trip, unitSystem) * ratePerMile(trip, unitSystem)

    /** Distance in the user's unit (km for metric, miles otherwise). */
    fun displayDistance(miles: Double, unitSystem: UnitSystem): Double =
        if (unitSystem.distanceUnit == "km") UnitConverter.milesToKm(miles) else miles

    /** A rate per displayed unit (per km for metric, like the Settings rate) -> per mile. */
    fun ratePerMileFromDisplay(rate: Double, unitSystem: UnitSystem): Double =
        if (unitSystem.distanceUnit == "km") rate * UnitConverter.KM_PER_MILE else rate

    /** A rate per mile -> per displayed unit. */
    fun displayRate(ratePerMile: Double, unitSystem: UnitSystem): Double =
        if (unitSystem.distanceUnit == "km") ratePerMile / UnitConverter.KM_PER_MILE else ratePerMile

    /**
     * [trip] holding [miles] and [ratePerMile] in canonical form: the end odometer becomes start +
     * miles, which is what marks the row as canonical for every phone and the server.
     */
    fun withCanonical(trip: TripRecord, miles: Double, ratePerMile: Double): TripRecord =
        trip.copy(
            calculatedDistance = miles,
            endOdometer = trip.startOdometer + miles,
            reimbursementRate = ratePerMile,
        )

    /**
     * The one-time rewrite of a legacy row, read in [unitSystem] (the unit active on the phone that
     * first sees it after the upgrade), or null when [trip] is already canonical. Idempotent: the
     * result is canonical, so a second pass (on this or any other phone) leaves it alone.
     */
    fun normalized(trip: TripRecord, unitSystem: UnitSystem): TripRecord? =
        if (isCanonical(trip)) null
        else withCanonical(trip, miles(trip, unitSystem), ratePerMile(trip, unitSystem))

    // --- Form text ---

    /** Text the trip dialog shows for a stored distance: up to 2 decimals in the user's unit. */
    fun distanceInputText(miles: Double, unitSystem: UnitSystem): String =
        plainDecimal(displayDistance(miles, unitSystem), DISTANCE_INPUT_DECIMALS)

    /**
     * Typed distance -> miles, or null when it isn't a number >= 0. Returns [storedMiles] as-is when
     * the text is still what [distanceInputText] showed for it, so saving an untouched field never
     * shifts the stored value by a unit round trip.
     */
    fun milesFromInput(text: String, unitSystem: UnitSystem, storedMiles: Double?): Double? {
        val value = parseNonNegative(text) ?: return null
        if ((storedMiles != null) && (normalizeInput(text) == distanceInputText(storedMiles, unitSystem))) return storedMiles
        return UnitConverter.canonicalMilesFromInput(value, unitSystem)
    }

    /** Text the trip dialog shows for a stored rate per mile: up to 4 decimals per displayed unit. */
    fun rateInputText(ratePerMile: Double, unitSystem: UnitSystem): String =
        plainDecimal(displayRate(ratePerMile, unitSystem), RATE_INPUT_DECIMALS)

    /** Typed rate per displayed unit -> per mile; keeps [storedRatePerMile] when the text is unchanged. */
    fun ratePerMileFromInput(text: String, unitSystem: UnitSystem, storedRatePerMile: Double?): Double? {
        val value = parseNonNegative(text) ?: return null
        if ((storedRatePerMile != null) && (normalizeInput(text) == rateInputText(storedRatePerMile, unitSystem))) return storedRatePerMile
        return ratePerMileFromDisplay(value, unitSystem)
    }

    /** "46.0 km" / "28.58 mi": 1-2 decimals in [locale] plus the unit label. */
    fun formatDistance(miles: Double, unitSystem: UnitSystem, locale: Locale = Locale.getDefault()): String {
        val format = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 1
            maximumFractionDigits = DISTANCE_INPUT_DECIMALS
        }
        return "${format.format(displayDistance(miles, unitSystem))} ${unitSystem.distanceUnit}"
    }

    private fun normalizeInput(text: String): String = text.trim().replace(',', '.')

    private fun parseNonNegative(text: String): Double? =
        normalizeInput(text).toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

    /** Plain dot-decimal text (what the dialog parses back), rounded half-up, no trailing zeros. */
    private fun plainDecimal(value: Double, decimals: Int): String =
        BigDecimal(value.toString()).setScale(decimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            .let { if (it == "-0") "0" else it }
}
