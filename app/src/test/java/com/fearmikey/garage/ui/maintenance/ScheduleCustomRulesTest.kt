package com.fearmikey.garage.ui.maintenance

import com.fearmikey.garage.data.local.entity.CustomMaintenanceRule
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.repository.ReminderStatus
import com.fearmikey.garage.data.schedule.MaintenanceRule
import com.fearmikey.garage.data.schedule.MaintenanceSuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ScheduleCustomRulesTest {

    private fun custom(id: Long, name: String) = CustomMaintenanceRule(
        id = id,
        vehicleId = 1,
        taskName = name,
        category = MaintenanceCategory.ENGINE,
        intervalMiles = 5_000.0,
        intervalMonths = 12,
    )

    private fun suggestion(name: String, isCustom: Boolean) = MaintenanceSuggestion(
        rule = MaintenanceRule(
            taskName = name,
            category = MaintenanceCategory.ENGINE,
            intervalMiles = 5_000.0,
            isCustom = isCustom,
        ),
        lastServiceMileage = null,
        lastServiceDate = null,
        nextDueMileage = null,
        nextDueDate = null,
        status = ReminderStatus.OK,
    )

    @Test
    fun `custom rule with a schedule card is not listed again`() {
        // Issue #102: the edited oil change showed as a custom rule card and a schedule card.
        val oil = custom(1, "Engine oil change")
        val ignored = custom(2, "Winch service")
        val oilCard = suggestion("engine oil change", isCustom = true)
        val builtInCard = suggestion("Tire rotation", isCustom = false)

        val split = splitCustomRules(listOf(oil, ignored), listOf(oilCard, builtInCard))

        assertEquals(listOf(ignored), split.standalone)
        assertSame(oil, split.ruleFor(oilCard))
        assertNull(split.ruleFor(builtInCard))
    }

    @Test
    fun `built-in card with the same name does not hide a custom rule`() {
        val rule = custom(1, "Tire rotation")
        val split = splitCustomRules(listOf(rule), listOf(suggestion("Tire rotation", isCustom = false)))

        assertEquals(listOf(rule), split.standalone)
    }

    @Test
    fun `names that differ only in spacing share one card backed by the rule it shows`() {
        val clean = custom(1, "Winch service")
        val spaced = custom(2, "Winch  service ")
        val card = suggestion("Winch service", isCustom = true)
        val split = splitCustomRules(listOf(clean, spaced), listOf(card))

        assertEquals(emptyList<CustomMaintenanceRule>(), split.standalone)
        assertSame(clean, split.ruleFor(card))
    }

    @Test
    fun `no suggestions keeps every custom rule in the list`() {
        val rules = listOf(custom(1, "A"), custom(2, "B"))
        assertEquals(rules, splitCustomRules(rules, emptyList()).standalone)
    }
}
