package com.fearmikey.garage.data.trip

import com.fearmikey.garage.data.local.entity.TripCategory
import com.fearmikey.garage.data.local.entity.TripRecord
import com.fearmikey.garage.ui.trip.tripExpenseFromInput
import com.fearmikey.garage.ui.trip.tripExpenseInputText
import com.fearmikey.garage.ui.trip.tripFromDialog
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.isUnchangedEdit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/**
 * A deductible trip's amount is distance x rate + tolls + parking (DECISIONS D10), the same rule as
 * Vectura Garage Server's TripDeduction.amount. The first two tests use the server's
 * TripsMileageParityTest cases with the same numbers, so both sides compute identical amounts.
 */
class TripTollsParkingTest {

    private val savedLocale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(savedLocale)

    /** The server test's `trip(...)`: 100 mi at 0.5 per mile by default, canonical (odometer span = distance). */
    private fun trip(
        category: TripCategory,
        miles: Double = 100.0,
        rate: Double = 0.5,
        tolls: Double = 0.0,
        parking: Double = 0.0,
        reimbursed: Boolean = false,
    ) = TripRecord(
        vehicleId = 1, startDate = 0, endDate = 0, startOdometer = 1000.0, endOdometer = 1000.0 + miles,
        calculatedDistance = miles, category = category, reimbursementRate = rate, tollExpense = tolls,
        parkingExpense = parking, notes = "", isReimbursed = reimbursed,
    )

    private fun amount(t: TripRecord) = TripDeduction.amount(t, UnitSystem.IMPERIAL)

    // --- Server parity (TripsMileageParityTest) ---

    @Test
    fun `only business, medical and charity have an amount`() {
        val expected = mapOf(
            TripCategory.BUSINESS to 50.0, TripCategory.MEDICAL to 50.0, TripCategory.CHARITY to 50.0,
            TripCategory.PERSONAL to null, TripCategory.COMMUTE to null, TripCategory.OTHER to null,
        )
        assertEquals(TripCategory.entries.toSet(), expected.keys)
        for ((category, value) in expected) {
            assertEquals(category.name, value, amount(trip(category)))
            assertEquals("total for $category", value ?: 0.0, TripDeduction.total(listOf(trip(category)), UnitSystem.IMPERIAL), 0.0)
        }
        // No rate: nothing; tolls and parking of a deductible trip still count.
        assertNull(amount(trip(TripCategory.BUSINESS, rate = 0.0)))
        assertEquals(12.5, amount(trip(TripCategory.MEDICAL, rate = 0.0, tolls = 10.0, parking = 2.5))!!, 0.0)
        assertNull(amount(trip(TripCategory.PERSONAL, tolls = 10.0, parking = 2.5)))
    }

    @Test
    fun `open deductible trips sum like the server's not-yet-reimbursed total`() {
        val trips = listOf(
            trip(TripCategory.BUSINESS), // 50
            trip(TripCategory.MEDICAL, miles = 20.0, rate = 0.25, tolls = 3.0), // 8
            trip(TripCategory.CHARITY, reimbursed = true), // already paid
            trip(TripCategory.PERSONAL, tolls = 4.0),
            trip(TripCategory.COMMUTE),
            trip(TripCategory.OTHER),
        )
        assertEquals(58.0, TripDeduction.total(trips.filterNot { it.isReimbursed }, UnitSystem.IMPERIAL), 1e-9)
    }

    // --- App-side cases ---

    @Test
    fun `tolls and parking add to a business trip in every unit system`() {
        val t = trip(TripCategory.BUSINESS, miles = 10.0, rate = 0.7, tolls = 3.5, parking = 12.0)
        for (units in UnitSystem.entries) assertEquals(units.name, 22.5, TripDeduction.amount(t, units)!!, 1e-9)
        // A personal trip with tolls still shows nothing.
        assertNull(amount(t.copy(category = TripCategory.PERSONAL)))
    }

    @Test
    fun `an amount of zero shows no deduction line`() {
        assertNull(amount(trip(TripCategory.BUSINESS, miles = 0.0)))
        assertNull(amount(trip(TripCategory.CHARITY, miles = 0.0, rate = 0.0)))
        assertEquals(2.0, amount(trip(TripCategory.CHARITY, miles = 0.0, parking = 2.0))!!, 0.0)
        // A negative rate counts no mileage (server: rate must be > 0), tolls still count.
        assertEquals(3.5, amount(trip(TripCategory.BUSINESS, rate = -0.5, tolls = 3.5))!!, 0.0)
    }

    // --- Dialog fields ---

    @Test
    fun `tolls and parking fields read money in the app language, blank is zero`() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("", tripExpenseInputText(null))
        assertEquals("", tripExpenseInputText(0.0))
        assertEquals("3,50", tripExpenseInputText(3.5))
        assertEquals(3.5, tripExpenseFromInput("3,50", null), 0.0)
        assertEquals(3.5, tripExpenseFromInput("3.50", null), 0.0)
        assertEquals(0.0, tripExpenseFromInput("", null), 0.0)
        assertEquals(0.0, tripExpenseFromInput("  ", 4.0), 0.0) // cleared field
        assertEquals(0.0, tripExpenseFromInput("-2", null), 0.0)
        assertEquals(0.0, tripExpenseFromInput("abc", null), 0.0)
        // A stored value with more precision than cents survives an untouched field.
        assertEquals(1.125, tripExpenseFromInput(tripExpenseInputText(1.125), 1.125), 0.0)

        Locale.setDefault(Locale.US)
        assertEquals("12.00", tripExpenseInputText(12.0))
        assertEquals(12.0, tripExpenseFromInput("12", null), 0.0)
    }

    @Test
    fun `log trip saves typed tolls and parking and an untouched edit is unchanged`() {
        for (locale in listOf(Locale.US, Locale.GERMANY)) {
            Locale.setDefault(locale)
            val new = tripFromDialog(
                null, TripCategory.BUSINESS, "10", "0.7", "", UnitSystem.IMPERIAL, startMs = 5L,
                tollsText = if (locale == Locale.US) "3.50" else "3,50", parkingText = "12",
            )
            assertEquals(3.5, new.tollExpense, 0.0)
            assertEquals(12.0, new.parkingExpense, 0.0)
            assertEquals(22.5, amount(new)!!, 1e-9)

            val stored = new.copy(id = 9, vehicleId = 1, uuid = "u-9", updatedAt = 42)
            for (units in UnitSystem.entries) {
                val unchanged = tripFromDialog(
                    stored, stored.category,
                    TripUnits.distanceInputText(TripUnits.miles(stored, units), units),
                    TripUnits.rateInputText(TripUnits.ratePerMile(stored, units), units),
                    stored.notes, units, startMs = stored.startDate, endMs = stored.endDate,
                    tollsText = tripExpenseInputText(stored.tollExpense),
                    parkingText = tripExpenseInputText(stored.parkingExpense),
                )
                assertEquals(stored, unchanged)
                assertTrue(isUnchangedEdit(stored, unchanged) { it.copy(uuid = "", updatedAt = 0) })
            }

            // Clearing parking is a real edit; tolls stay.
            val cleared = tripFromDialog(
                stored, stored.category, "10", "0.7", "", UnitSystem.IMPERIAL, startMs = stored.startDate,
                endMs = stored.endDate, tollsText = tripExpenseInputText(3.5), parkingText = "",
            )
            assertEquals(3.5, cleared.tollExpense, 0.0)
            assertEquals(0.0, cleared.parkingExpense, 0.0)
            assertFalse(isUnchangedEdit(stored, cleared) { it.copy(uuid = "", updatedAt = 0) })
        }
    }

    @Test
    fun `a personal trip keeps its tolls but earns nothing`() {
        Locale.setDefault(Locale.US)
        val personal = tripFromDialog(
            null, TripCategory.PERSONAL, "8", "0.7", "", UnitSystem.IMPERIAL, startMs = 1L, tollsText = "2.25", parkingText = "",
        )
        assertEquals(2.25, personal.tollExpense, 0.0)
        assertNull(amount(personal))
        // Switching it to Business counts the stored rate and tolls again.
        assertEquals(7.85, amount(personal.copy(category = TripCategory.BUSINESS))!!, 1e-9)
    }
}
