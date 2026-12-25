package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitSystem
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** The date ranges the mileage report offers (DECISIONS D13). */
enum class ReportPeriod { THIS_WEEK, THIS_MONTH, THIS_YEAR, LAST_YEAR, CUSTOM }

/** An inclusive range of local calendar days. */
data class ReportRange(val start: LocalDate, val endInclusive: LocalDate) {
    /** [start, end) in epoch millis: local midnight of [start] to local midnight after [endInclusive]. */
    fun millis(zone: ZoneId): LongRange {
        val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = endInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return from until until
    }

    fun contains(millis: Long, zone: ZoneId): Boolean = millis in millis(zone)
}

/** Distance and money for one trip category within a report. Distances are canonical miles. */
data class CategoryTotal(
    val category: TripCategory,
    val trips: Int,
    val miles: Double,
    /** Deduction (mileage + tolls + parking per TripDeduction); always 0 for non-deductible categories. */
    val amount: Double,
    val tolls: Double,
    val parking: Double,
)

data class MileageSummary(
    /** Business, Medical, Charity, in that order, including empty ones. */
    val deductible: List<CategoryTotal>,
    /** Personal, Commute, Other, in that order, including empty ones. */
    val nonDeductible: List<CategoryTotal>,
) {
    val deductibleMiles: Double get() = deductible.sumOf { it.miles }
    val deductibleAmount: Double get() = deductible.sumOf { it.amount }
    val nonDeductibleMiles: Double get() = nonDeductible.sumOf { it.miles }
    val totalMiles: Double get() = deductibleMiles + nonDeductibleMiles
    val tripCount: Int get() = deductible.sumOf { it.trips } + nonDeductible.sumOf { it.trips }

    fun forCategory(category: TripCategory): CategoryTotal =
        (deductible + nonDeductible).first { it.category == category }
}

/**
 * The mileage / business report (DECISIONS D13): which trips fall in a period, and their totals.
 *
 * A trip belongs to the local day of its start (`startDate`), like the Trip Logger list; a day-only
 * trip (stored at local midnight) belongs to that day. Weeks start on the locale's first day of the
 * week. Amounts come from [TripDeduction] (distance x rate + tolls + parking, deductible categories
 * only), distances from [TripUnits.miles] (canonical miles, legacy rows read in the current unit).
 */
object MileageReport {

    private val DEDUCTIBLE_ORDER = listOf(TripCategory.BUSINESS, TripCategory.MEDICAL, TripCategory.CHARITY)
    private val NON_DEDUCTIBLE_ORDER = listOf(TripCategory.PERSONAL, TripCategory.COMMUTE, TripCategory.OTHER)

    /**
     * The days [period] covers around [today]. [CUSTOM] uses [customStart]..[customEnd] (swapped
     * when given backwards; today when missing). "This week/month/year" end on their last day, not
     * today, so a trip logged ahead for later this week is still counted.
     */
    fun range(
        period: ReportPeriod,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null,
    ): ReportRange = when (period) {
        ReportPeriod.THIS_WEEK -> {
            val start = today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
            ReportRange(start, start.plusDays(6))
        }
        ReportPeriod.THIS_MONTH -> ReportRange(today.withDayOfMonth(1), today.with(TemporalAdjusters.lastDayOfMonth()))
        ReportPeriod.THIS_YEAR -> ReportRange(today.withDayOfYear(1), today.with(TemporalAdjusters.lastDayOfYear()))
        ReportPeriod.LAST_YEAR -> {
            val lastYear = today.minusYears(1)
            ReportRange(lastYear.withDayOfYear(1), lastYear.with(TemporalAdjusters.lastDayOfYear()))
        }
        ReportPeriod.CUSTOM -> {
            val a = customStart ?: customEnd ?: today
            val b = customEnd ?: customStart ?: today
            if (a <= b) ReportRange(a, b) else ReportRange(b, a)
        }
    }

    /**
     * Trips of [vehicleId] (every vehicle when null) starting within [range], oldest first (the order
     * a mileage log is read and exported in).
     */
    fun tripsIn(trips: List<TripRecord>, range: ReportRange, vehicleId: Long?, zone: ZoneId): List<TripRecord> {
        val window = range.millis(zone)
        return trips
            .filter { ((vehicleId == null) || (it.vehicleId == vehicleId)) && (it.startDate in window) }
            .sortedWith(compareBy<TripRecord> { it.startDate }.thenBy { it.id })
    }

    fun summarize(trips: List<TripRecord>, unitSystem: UnitSystem): MileageSummary {
        val byCategory = trips.groupBy { it.category }
        fun total(category: TripCategory): CategoryTotal {
            val list = byCategory[category].orEmpty()
            return CategoryTotal(
                category = category,
                trips = list.size,
                miles = list.sumOf { TripUnits.miles(it, unitSystem) },
                amount = TripDeduction.total(list, unitSystem),
                tolls = list.sumOf { it.tollExpense },
                parking = list.sumOf { it.parkingExpense },
            )
        }
        return MileageSummary(
            deductible = DEDUCTIBLE_ORDER.map(::total),
            nonDeductible = NON_DEDUCTIBLE_ORDER.map(::total),
        )
    }

    /**
     * Business trips of [vehicleId] in [period] around [today], for the Trips tab card:
     * (canonical miles, deduction amount).
     */
    fun businessTotals(
        trips: List<TripRecord>,
        period: ReportPeriod,
        today: LocalDate,
        firstDayOfWeek: DayOfWeek,
        vehicleId: Long?,
        unitSystem: UnitSystem,
        zone: ZoneId,
    ): Pair<Double, Double> {
        val business = tripsIn(trips, range(period, today, firstDayOfWeek), vehicleId, zone)
            .filter { it.category == TripCategory.BUSINESS }
        return business.sumOf { TripUnits.miles(it, unitSystem) } to TripDeduction.total(business, unitSystem)
    }

    /**
     * Whether the trip's odometer readings are real readings worth exporting. Trips the app records
     * or logs keep start 0 and end = distance (the D7 canonical marker), and older rows have both 0;
     * only a start odometer entered on Garage Server is a reading.
     */
    fun hasRealOdometer(trip: TripRecord): Boolean = trip.startOdometer > 0.0 && TripUnits.isCanonical(trip)
}
