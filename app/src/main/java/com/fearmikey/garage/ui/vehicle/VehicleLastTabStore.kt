package com.fearmikey.garage.ui.vehicle

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Remembers which tab each vehicle's detail screen showed last, so opening the vehicle again from
 * the dashboard returns there instead of always starting on Timeline. Device-local UI state: kept
 * out of backups' data tables and sync.
 */
@Singleton
class VehicleLastTabStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(vehicleId: Long): Int? = prefs.getInt(key(vehicleId), -1).takeIf { it >= 0 }

    fun set(vehicleId: Long, tabOrdinal: Int) {
        prefs.edit { putInt(key(vehicleId), tabOrdinal) }
    }

    private fun key(vehicleId: Long) = "vehicle_$vehicleId"

    companion object {
        private const val PREFS_NAME = "vehicle_last_tab"

        /**
         * The tab to open: an explicit [requestedTab] (widget "Log fuel", a reminder, a card's fuel
         * graph) wins; [Destinations.VEHICLE_DETAIL_LAST_TAB] means "where I left off", falling back to
         * Timeline. Unknown ordinals (a tab removed in an update) also fall back to Timeline.
         */
        fun resolveStartTab(requestedTab: Int, rememberedTab: Int?): Int {
            val wanted = if (requestedTab == com.fearmikey.garage.ui.navigation.Destinations.VEHICLE_DETAIL_LAST_TAB) {
                rememberedTab ?: VehicleTab.TIMELINE.ordinal
            } else {
                requestedTab
            }
            return wanted.takeIf { it in VehicleTab.entries.indices } ?: VehicleTab.TIMELINE.ordinal
        }
    }
}
