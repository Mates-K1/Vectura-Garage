# Decisions

Design decisions that aren't obvious from the code, numbered so later changes can refer to them.

## D4. Automatic trips: how a trip starts from the background on Android 14-17 (#113 phase 3)

**Problem.** "Start trips automatically" has to start `TripTrackingService` (a `location` foreground
service) when the phone connects to the car's Bluetooth, usually with the app closed. Two separate
Android rules apply:

1. **Background FGS start (Android 12+).** `startForegroundService()` from the background throws
   `ForegroundServiceStartNotAllowedException` unless one of the listed exemptions applies.
2. **While-in-use location (Android 11+, enforced as a `SecurityException` at `startForeground()` on
   Android 14+ for apps targeting 34+).** A `location` FGS created while the app isn't visible only
   gets location if the app holds `ACCESS_BACKGROUND_LOCATION`, or the start falls under the short
   while-in-use exemption list (notification/widget tap, system component, visible app's
   PendingIntent, device owner, ...). In AOSP this is `ForegroundServiceTypePolicy`: the location
   app-op must be `MODE_ALLOWED` ("all the time"); `MODE_FOREGROUND` ("while using the app") only
   passes when `ActiveServices.shouldAllowFgsWhileInUsePermissionLocked` allows while-in-use.

**Options compared.**

| | A: CompanionDeviceManager | B: ACL broadcast receiver (chosen) |
|---|---|---|
| Wake-up | `startObservingDevicePresence()` + `CompanionDeviceService` bound on presence (classic BT connect events only reliable on Android 13+; `EVENT_BT_CONNECTED` is API 36) | Manifest receiver for `ACTION_ACL_CONNECTED/DISCONNECTED` (on the implicit-broadcast exception list, works on every supported version) |
| Rule 1 (BG start) | Exempt with `REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND` (new manifest permission) | Exempt: the Bluetooth stack sends ACL broadcasts with a 20 s FGS temp allowlist (`Utils.getTempBroadcastOptions()`, `PowerExemptionManager.REASON_BLUETOOTH_BROADCAST`, AOSP android14-release through main) |
| Rule 2 (location) | **Not exempt.** CDM is not on the while-in-use list (`shouldAllowFgsWhileInUsePermissionLocked` has no companion case), so it still needs `ACCESS_BACKGROUND_LOCATION` | Not exempt either: needs `ACCESS_BACKGROUND_LOCATION` |
| User flow | System association dialog per car + the location prompt | Pick a paired device in the app + the location prompt |
| Permissions | `BLUETOOTH_CONNECT` (already declared for OBD2), `REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND`, `ACCESS_BACKGROUND_LOCATION`, `uses-feature companion_device_setup` | `BLUETOOTH_CONNECT` (already declared), `ACCESS_BACKGROUND_LOCATION` |

Neither option avoids "Allow all the time": no Play-Services-free path gives a background-started
GPS service location access without it (activity recognition/geofence exemptions need Play
Services). CDM would add one more permission, a system dialog and a bound service for no gain, so
**B** is the least-permission option.

**Fallback without "Allow all the time".** The one new permission stays optional. Without it, a car
connection posts a "Connected to <car>: Start trip?" notification; tapping **Start trip**
(`PendingIntent.getForegroundService`) counts as a notification interaction, which exempts both
rules, so the trip records normally. Stopping never needs an exemption (the service is already in
the foreground), so the automatic stop works in both modes. If Android refuses a background start
anyway (`ForegroundServiceStartNotAllowedException`, or the `SecurityException` at
`startForeground()`), the coordinator falls back to the same notification. When the app itself is
on screen at connect time, it starts directly (while-in-use applies).

**Other details.** The receiver is `android:enabled="false"` in the manifest and only enabled
while at least one vehicle has a car device, so nobody's headphones wake the app when the feature
is unused. `BLUETOOTH_CONNECT` is a runtime permission on Android 12+ (needed to receive ACL
broadcasts and list paired devices); Android 10/11 use the install-time `BLUETOOTH` permission.
The trip notification is the existing ongoing `location` FGS notification (always shown while
recording) and says the trip was started automatically.

## D5. Automatic trips: which vehicle, and the disconnect grace period (#113 phase 3)

* **One car device per vehicle, one vehicle per device.** Picking a device that another vehicle uses
  moves it (the picker says so). The state machine ignores a device that still maps to two vehicles.
* **Hand-started trips are never touched.** A car connecting while a trip runs that the user started
  doesn't take it over, and its disconnect doesn't stop it.
* **Grace period: 5 minutes** (`AutoTripMachine.DEFAULT_GRACE_MILLIS`). When the car disconnects the
  trip keeps going; reconnecting within the grace period continues the same trip. The issue
  suggested about 2 minutes, but a fuel stop with the engine off usually takes longer than that, and
  a longer grace costs nothing in the data: while the timer runs no distance is counted (the
  anchor fix is kept, so if the car drives on after reconnecting the gap is counted from where it
  stopped), and when the timer runs out the trip is saved with its end time **backdated to the
  disconnect**. The only cost is the notification and GPS staying on a few minutes longer at home.
  "Keep recording" on the notification cancels the automatic stop for that trip.
* **Switching cars within the grace period** (park one, drive off in another): the first trip is
  saved, ending at its disconnect, and the service keeps recording for the second vehicle.
* **Dual-mode head units:** Bluetooth LE links come and go independently of the car's classic link,
  so LE ACL events of dual-mode devices are ignored; LE-only devices count by their LE link.
* The grace timer is a coroutine in the running service plus an inexact `setAndAllowWhileIdle`
  alarm as a doze backstop (no exact-alarm permission). A late timer only delays the notification;
  the saved end time is still the disconnect.
* All of this lives in `AutoTripMachine` (pure Kotlin, JVM-tested); its state is persisted, so a
  process death between Bluetooth events doesn't lose it, and a stale "recording" state is dropped
  when no trip is actually running.

## D6. Automatic trips: storage and the notification Stop (#113 phase 3)

* The chosen car device (Bluetooth address + name) is stored per vehicle **uuid** in its own
  DataStore file (`auto_trip`), not in the database or the shared settings: a pairing belongs to
  this phone, so it never syncs to Vectura Garage Server or other phones, isn't in backups, and is
  excluded from phone-to-phone transfer (`data_extraction_rules.xml`). No schema change.
* The trip notification's **Stop & Save** now opens a "Stop and save this trip?" confirmation for
  every GPS trip, not only automatic ones (owner's rule: destructive actions outside the main
  screen ask first). Stop on the Trips tab itself still stops at once.
