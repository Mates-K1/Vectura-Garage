package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.util.UnitSystem

/**
 * Which trips earn a mileage deduction / reimbursement (persona finding E6).
 *
 * Business, Medical and Charity are the categories mileage is commonly deducted or reimbursed for
 * (the US IRS standard mileage rates cover exactly these three). Personal, Commute and Other never
 * show a "Deduction" line and never count toward a total, whatever rate the row stores. The rate
 * itself is kept on every row (switching a trip back to Business restores its amount), and Garage
 * Server's data is unchanged.
 */
object TripDeduction {
    val DEDUCTIBLE: Set<TripCategory> = setOf(TripCategory.BUSINESS, TripCategory.MEDICAL, TripCategory.CHARITY)

    fun isDeductible(category: TripCategory): Boolean = category in DEDUCTIBLE

    /** The trip's deduction, or null when its category isn't deductible or it has no rate. */
    fun amount(trip: TripRecord, unitSystem: UnitSystem): Double? {
        if (!isDeductible(trip.category) || (trip.reimbursementRate <= 0.0)) return null
        return TripUnits.amount(trip, unitSystem)
    }

    /** Sum of [amount] over [trips]; non-deductible trips add nothing. */
    fun total(trips: List<TripRecord>, unitSystem: UnitSystem): Double =
        trips.sumOf { amount(it, unitSystem) ?: 0.0 }
}
