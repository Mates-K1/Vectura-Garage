package com.fearmikey.garage.autotrip

/** What "Start trips automatically" will actually do for a vehicle right now, for the settings card. */
enum class AutoTripStatus {
    /** No car device chosen: the feature is off for this vehicle. */
    OFF,

    /** Android 12+ without Nearby devices permission: connection events never arrive. */
    NEEDS_BLUETOOTH_PERMISSION,

    /** No precise location: a trip can't record at all. */
    NEEDS_PRECISE_LOCATION,

    /** Would have to ask with a notification, but notifications are off. */
    NEEDS_NOTIFICATIONS,

    /** Works, but asks with a notification (one tap) instead of starting by itself. */
    ASKS_FIRST,

    /** Starts and stops on its own. */
    AUTOMATIC,
    ;

    companion object {
        fun of(
            deviceChosen: Boolean,
            bluetoothPermission: Boolean,
            preciseLocation: Boolean,
            backgroundLocation: Boolean,
            notifications: Boolean,
        ): AutoTripStatus = when {
            !deviceChosen -> OFF
            !bluetoothPermission -> NEEDS_BLUETOOTH_PERMISSION
            !preciseLocation -> NEEDS_PRECISE_LOCATION
            backgroundLocation -> AUTOMATIC
            !notifications -> NEEDS_NOTIFICATIONS
            else -> ASKS_FIRST
        }
    }
}
