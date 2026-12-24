package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitSystem

/**
 * Which trips earn a deduction / reimbursement, and how much (persona finding E6, DECISIONS D10).
 *
 * Business, Medical and Charity are the categories mileage is commonly deducted or reimbursed for
 * (the US IRS standard mileage rates cover exactly these three). Personal, Commute and Other never
 * show a "Deduction" line and never count toward a total, whatever rate, tolls or parking the row
 * stores. The rate itself is kept on every row (switching a trip back to Business restores its
 * amount).
 *
 * The amount is distance x rate plus tolls and parking, the same rule as Vectura Garage Server's
 * TripDeduction.amount, so the phone and the server's trip pages show the same number.
 */
object TripDeduction {
    val DEDUCTIBLE: Set<TripCategory> = setOf(TripCategory.BUSINESS, TripCategory.MEDICAL, TripCategory.CHARITY)

    fun isDeductible(category: TripCategory): Boolean = category in DEDUCTIBLE

    /**
     * The trip's amount: miles x rate per mile (none without a rate) plus tolls and parking, or null
     * when its category isn't deductible or the amount comes to zero.
     */
    fun amount(trip: TripRecord, unitSystem: UnitSystem): Double? {
        if (!isDeductible(trip.category)) return null
        val mileage = if (TripUnits.ratePerMile(trip, unitSystem) > 0.0) TripUnits.amount(trip, unitSystem) else 0.0
        return (mileage + trip.tollExpense + trip.parkingExpense).takeIf { it > 0.0 }
    }

    /** Sum of [amount] over [trips]; non-deductible trips add nothing. */
    fun total(trips: List<TripRecord>, unitSystem: UnitSystem): Double =
        trips.sumOf { amount(it, unitSystem) ?: 0.0 }
}
