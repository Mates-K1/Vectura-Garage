package com.fearmikey.garage.data.schedule

import com.fearmikey.garage.data.repository.ReminderStatus

/**
 * A [MaintenanceRule] evaluated against a specific vehicle's service history
 * and current mileage/date.
 *
 * [nextDueMileage] is only non-null when the rule specifies
 * [MaintenanceRule.intervalMiles], and likewise [nextDueDate] is only
 * non-null when the rule specifies [MaintenanceRule.intervalMonths] -- a
 * rule (most commonly a user-defined custom one) may set only one of the two.
 * The UI should show whichever of the two is present/more relevant -- see
 * [status], which already reflects "whichever comes first" between the two.
 */
data class MaintenanceSuggestion(
    val rule: MaintenanceRule,
    val lastServiceMileage: Double?,
    val lastServiceDate: Long?,
    val nextDueMileage: Double?,
    val nextDueDate: Long?,
    /**
     * Reuses [ReminderStatus] so the UI can share [com.fearmikey.garage.ui.components.StatusChip].
     * Can be [ReminderStatus.OVERDUE], [ReminderStatus.UPCOMING], or [ReminderStatus.OK] based on
     * vehicle mileage and time intervals evaluated against recorded service history.
     */
    val status: ReminderStatus,
    /**
     * True when [rule] is a custom rule that replaces a built-in rule for this vehicle with the
     * same task name (e.g. the user edited the default oil change interval). The Schedule tab
     * offers "Reset to default" for these instead of a plain delete.
     */
    val overridesBuiltIn: Boolean = false,
    /**
     * No record matches [rule] yet. There is nothing to project a due point from, so [status] is
     * [ReminderStatus.OK] only to keep it out of alerts, badges and widgets; the Schedule tab shows
     * a distinct "No record yet" state instead of "On track" and asks when it was last done.
     */
    val neverLogged: Boolean = false,
    /**
     * The last matching record was saved without a mileage (blank field, stored as 0). It still
     * sets the date-based due point; [lastServiceMileage] and [nextDueMileage] are null.
     */
    val lastServiceMileageUnknown: Boolean = false,
)
