package com.fearmikey.garage.ui.maintenance

import com.fearmikey.garage.data.local.entity.CustomMaintenanceRule
import com.fearmikey.garage.data.schedule.CustomTaskNames
import com.fearmikey.garage.data.schedule.MaintenanceSuggestion

/**
 * How the Schedule tab shows custom rules (issue #102): a custom rule that already has a
 * schedule card (a [MaintenanceSuggestion] built from it) is shown only there, marked as custom.
 * Only custom rules without a card (e.g. their task is ignored) stay in "Your custom rules".
 */
internal data class ScheduleCustomRules(
    /** Custom rules shown on a schedule card, keyed by [CustomTaskNames.key]. */
    val onScheduleCards: Map<String, CustomMaintenanceRule>,
    /** Custom rules without a schedule card, listed under "Your custom rules". */
    val standalone: List<CustomMaintenanceRule>,
)

internal fun splitCustomRules(
    customRules: List<CustomMaintenanceRule>,
    suggestions: List<MaintenanceSuggestion>,
): ScheduleCustomRules {
    val customTaskCards = suggestions
        .filter { it.rule.isCustom }
        .map { CustomTaskNames.key(it.rule.taskName) }
        .toSet()
    val (onCards, standalone) = customRules.partition { CustomTaskNames.key(it.taskName) in customTaskCards }
    return ScheduleCustomRules(
        // First one wins, like the schedule engine, when two rules differ only in spacing.
        onScheduleCards = onCards.asReversed().associateBy { CustomTaskNames.key(it.taskName) },
        standalone = standalone,
    )
}

/** The custom rule behind [suggestion]'s card, if it comes from one. */
internal fun ScheduleCustomRules.ruleFor(suggestion: MaintenanceSuggestion): CustomMaintenanceRule? =
    if (suggestion.rule.isCustom) onScheduleCards[CustomTaskNames.key(suggestion.rule.taskName)] else null
