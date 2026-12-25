package com.fearmikey.garage.data.cost

import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.ui.cost.expenseAmountFromInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One-off expenses stored as maintenance records (DECISIONS D14). */
class OneOffExpensesTest {

    @Test
    fun `a new expense is an OTHER maintenance record with the English task name and no odometer`() {
        val r = OneOffExpenses.record(7, ExpenseType.TOLLS, 1_000L, 4.5, "  I-90 to Chicago  ")
        assertEquals(0L, r.id)
        assertEquals(7L, r.vehicleId)
        assertEquals(MaintenanceCategory.OTHER, r.category)
        assertEquals("Tolls", r.taskName)
        assertEquals("Tolls", r.description)
        assertEquals(4.5, r.cost, 0.0)
        assertEquals(0.0, r.mileage, 0.0) // unknown (D11)
        assertEquals("I-90 to Chicago", r.notes)
        assertEquals(1_000L, r.date)
        assertEquals(ExpenseType.TOLLS, OneOffExpenses.typeOf(r))
    }

    @Test
    fun `editing keeps id, sync and LubeLogger fields and odometer, and follows a type change`() {
        val stored = OneOffExpenses.record(1, ExpenseType.PARKING, 1L, 10.0, "").copy(
            id = 42, uuid = "u-1", updatedAt = 99, lubeLoggerId = 5, mileage = 1234.0,
            attachments = listOf(MaintenanceAttachment(filename = "r.jpg")),
        )
        val same = OneOffExpenses.record(1, ExpenseType.PARKING, 1L, 10.0, "", existing = stored)
        assertEquals(stored, same)

        val changed = OneOffExpenses.record(1, ExpenseType.CAR_WASH, 2L, 12.0, "Detail", existing = stored, attachments = emptyList())
        assertEquals(42L, changed.id)
        assertEquals("u-1", changed.uuid)
        assertEquals(5, changed.lubeLoggerId)
        assertEquals(1234.0, changed.mileage, 0.0)
        assertEquals("Car Wash", changed.taskName)
        assertEquals("Car Wash", changed.description)
        assertTrue(changed.attachments.isEmpty())
    }

    @Test
    fun `only OTHER records with an expense task name are expenses`() {
        fun rec(category: MaintenanceCategory, task: String?) = MaintenanceRecord(
            vehicleId = 1, date = 0, mileage = 0.0, description = "x", cost = 1.0, category = category, taskName = task,
        )
        assertTrue(OneOffExpenses.isExpense(rec(MaintenanceCategory.OTHER, "Car Wash")))
        assertTrue(OneOffExpenses.isExpense(rec(MaintenanceCategory.OTHER, " registration & fees ")))
        assertFalse(OneOffExpenses.isExpense(rec(MaintenanceCategory.OTHER, null)))
        assertFalse(OneOffExpenses.isExpense(rec(MaintenanceCategory.OTHER, "Wiper blades")))
        assertFalse(OneOffExpenses.isExpense(rec(MaintenanceCategory.BODY, "Car Wash")))
        assertFalse(OneOffExpenses.isExpense(rec(MaintenanceCategory.INSPECTION, "Odometer Check-in")))
        val list = listOf(rec(MaintenanceCategory.OTHER, "Tolls"), rec(MaintenanceCategory.FLUIDS, "Oil change"))
        assertEquals(listOf("Oil change"), OneOffExpenses.withoutExpenses(list).map { it.taskName })
    }

    @Test
    fun `stored task names never change`() {
        // Records are recognized by these exact English names on every phone, the server and LubeLogger.
        assertEquals(
            listOf("Car Wash", "Tolls", "Parking", "Track or Event Fee", "Registration & Fees", "Other Expense"),
            ExpenseType.entries.map { it.taskName },
        )
        assertNull(ExpenseType.fromTaskName(""))
    }

    @Test
    fun `amount must be a positive number in either decimal style`() {
        assertEquals(12.5, expenseAmountFromInput("12.5")!!, 0.0)
        assertEquals(12.5, expenseAmountFromInput("12,5")!!, 0.0)
        assertNull(expenseAmountFromInput(""))
        assertNull(expenseAmountFromInput("0"))
        assertNull(expenseAmountFromInput("abc"))
    }
}
