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

## D7. Trip distances are stored in canonical miles; older rows are read once in the unit active at upgrade

**Problem.** Trips stored `calculatedDistance` as the number typed (or measured by GPS) in the unit
active at save time, and the Trip Logger showed it with whatever unit was current: a 46 mi trip read
"46.0 km" after switching to metric, and the GPS-distance-on-fill-ups figures (#113) were off by
1.609 after a switch. Every other distance in the database (fuel/maintenance/charging odometers) is
canonical miles converted only for display, and Vectura Garage Server already reads trip
`calculatedDistance` as miles (it computes it as `endOdometer - startOdometer` from its miles
odometer fields) and `reimbursementRate` as "Rate per mile".

**Decision: no schema change.** Trips follow the same convention (`data/trip/TripUnits.kt`):

* `calculatedDistance` is miles and `reimbursementRate` is money per mile. The Trip dialog shows
  and parses both in the current unit (km and per km for metric; UK mixed counts miles), keeping
  the stored value exactly when a field is saved untouched; an untouched edit isn't saved at all.
  TripTrackingService (hand-started and automatic trips) stores meters / 1609.344 and converts the
  Settings rate (which is per displayed unit, see `mileageRateAfterUnitChange`) to per mile.
  The reimbursement amount is miles x rate per mile, the same number in every unit.
  GpsDistanceCalculator.tripSpans reads the same miles.
* **Marker.** A canonical row has `endOdometer - startOdometer == calculatedDistance` (tolerance
  1e-6 mi): the app writes `endOdometer = startOdometer + miles` (start stays 0 for app trips, a
  server-entered start odometer is kept), and server-created trips already satisfy it. Rows from
  older app versions have both odometers 0 and a distance > 0, so they don't. The marker travels in
  existing synced columns, so it reaches every phone, the server and backups without a server change.
* **Older rows (unknown unit).** Until rewritten, a non-canonical row is read in the phone's current
  unit (what older versions showed). `TripUnitNormalizer` rewrites every non-canonical row into
  canonical form, reading it in the unit active at that moment: distance and rate are converted
  together, so the amount the old version showed is kept. It runs at app start (so: once at upgrade,
  and after restoring an older backup, since a restore restarts the app), at the start of each
  Garage Server sync cycle, and before a unit switch in Settings. Each rewrite is an ordinary edit
  (the sync triggers stamp and queue it), and a rewritten row is canonical, so no phone ever
  converts it again: running the pass any number of times, on any phone, converts nothing twice.
* **Mixed units across synced phones.** The first updated phone that sees an older row decides its
  unit for everyone; the others receive the canonical row and leave it alone. With settings sync on
  (the default) both phones share the unit, so that is the unit the trips were typed in. With
  settings sync off and different units, an older row logged on the other phone gets this phone's
  unit; those rows were already shown wrong on one of the two phones before this change, and nothing
  in the data says which phone typed them. A row edited later on a phone still running an older
  version is non-canonical again and is read once more, in the unit of the updated phone that pulls it.
* **Why not a unit column (DB v50).** A per-row unit column needs a server change and still can't
  label the rows older phones keep writing (they don't know the column), so it doesn't remove the
  mixed-version case; the odometer-span marker gets the same idempotency with no migration.
* LubeLogger has no trip records (nothing mapped). CSV imports don't create trips. Backups carry the
  rows as stored; an older backup is converted by the pass after the restore restarts the app.

## D11. Unknown mileage, never-logged schedule tasks and the odometer order check (persona round 2)

**Blank mileage = unknown, with no schema change.** `MaintenanceRecord.mileage` is `REAL NOT NULL`. A
nullable column (DB v50) would need a migration, a server schema bump and sync changes for every
older phone. The app already stored a blank Mileage as `0.0` and already read `<= 0` as unknown in
several places (the edit form shows it blank, `findConflict` and `knownMileage` skip it), so the
fix makes every remaining consumer read it the same way: the schedule engine uses such a record for
the date-based due point only (`lastServiceMileageUnknown`; a newer unknown-mileage record beats an
older known one, because it is the real last service), the timeline and PDF leave the mileage out,
and trip-distance and GPS bases skip it. Existing 0-mileage records are fixed the moment the app
reads them, with no migration. Rejected: requiring the field (people who don't know it would type 0
or guess) and defaulting to the latest reading (an older receipt would silently get a too-high
mileage and a wrong due point). Cost: a real reading of 0 (a new car at delivery) also reads as
unknown, which changes nothing useful.

**Never-logged tasks get no due point.** Projecting "due at the next round multiple of the interval"
for a task with no history said "On track" for a 150,000-mile car that never logged a timing belt.
The engine now returns `neverLogged = true` with no due mileage or date. Its status stays `OK` so
reminders, badges, widgets and the dashboard count ignore it without each needing a new case; the
Schedule card shows the interval, "Never logged. When was it last done?" and a neutral "No record
yet" chip, with Log now. These cards sort after the tracked ones.

**One order check everywhere.** The maintenance, fuel and charging forms and both odometer dialogs
use `OdometerReadings.findConflict`: compare only with readings from earlier days (must not be
higher) and later days (must not be lower). Same-day readings carry no reliable time (a record's
time is when it was typed), so they never conflict, except for an entry that stands for the
odometer right now (`currentReading`: the Update odometer dialog and a GPS-estimated fill-up). The
initial mileage has no date, so it is only checked for entries dated today or later. Hint text is
neutral ("119,402 mi was logged earlier, on Dec 23, 2026", not an error color) and the confirm
dialog is the same everywhere ("Check the odometer", Save / Cancel).
## D10. Trips: surviving a killed process, which trips are deductible, trip dates (persona round 2)

**Recording survives Android killing the app (E3).** TripTrackingService keeps the running trip in
PreferencesManager (`active_trip_*`: start, vehicle, distance, last counted fix, paused, automatic
trip's car, and `active_trip_updated_at`), rewritten after every counted GPS segment and every 30 s
(heartbeat). The service is START_STICKY while a trip runs, so after a low-memory kill or `kill -9`
Android restarts it with a null intent. `TripRecovery.plan` (pure, `TripRecoveryTest`) decides:

* **Resume** when the restart comes within 10 min of the last heartbeat and precise location is
  granted, and only if `startForeground(type=location)` and the GPS request succeed. Android 12+
  refuses a foreground-service start from the background unless an exemption applies, and Android 14+
  refuses a location FGS without while-in-use access; no new permission is requested for this, so on
  phones where the restart isn't exempt the next case applies. A resumed trip counts the gap from the
  last saved fix in a straight line (an underestimate, never phantom distance).
* **Save** otherwise: the distance so far becomes its own trip ending at the last heartbeat, and a
  notification says "Trip interrupted - saved X mi" (the Trip Logger shows the same as a snackbar with
  Edit). Force-stop doesn't restart services, so the next Start (or opening the Trip Logger) saves the
  leftover trip first. Older versions added a leftover distance to the next trip started; that merge is
  gone.
* **Drop** only a trip with no distance (or no vehicle): nothing to lose.

All paths run under `TripRecoveryManager.mutex`, and Stop & Save marks the trip stopped only after it
is saved, so a trip is resumed or saved exactly once. No schema change; the keys are device-local like
the rest of the active-trip state.

**Deductible categories (E6).** Business, Medical and Charity show "Deduction" and count toward any
total (`TripDeduction`); Personal, Commute and Other never do, whatever rate the row stores (the rate
is kept so switching back restores the amount, and the dialog hides the rate field for them). These
are the categories US standard mileage rates cover; Other is excluded because it's a catch-all.
Vectura Garage Server applies the same rule on its trip pages (server PR #67).

**Tolls and parking count (owner decision, Dec 24 2026: "make the app match the server").** A
deductible trip's amount is distance x rate + `tollExpense` + `parkingExpense`, exactly the server's
`TripDeduction.amount`: no rate means no mileage part (tolls and parking still count), and an amount
of 0 shows no "Deduction" line. Non-deductible trips show nothing even with tolls stored. Log Trip
and Edit Trip (including the one after Stop & Save) have optional Tolls and Parking money fields for
every category (blank = 0, decimals in the app language, `tripExpenseInputText` /
`tripExpenseFromInput`); an untouched field keeps its stored value exactly, so an unchanged edit
still saves nothing. The columns already existed and synced, so there is no schema or wire change.
`TripTollsParkingTest` repeats the server's `TripsMileageParityTest` cases with the same numbers.

**Default category (E15).** A new trip (typed, or recorded by GPS / automatically) takes the category
of the vehicle's most recent trip, Business for the first. A rideshare driver keeps getting Business
with no extra tap, and someone who logs personal trips isn't handed a deduction they have to undo.

**Trip dates (E14).** Log Trip has a date and an optional time. A start at exactly local midnight is
day-only, the fuel-record convention GpsDistanceCalculator already uses (counted at the end of that
day). A new trip starts "now"; picking another day clears the prefilled time. Editing the date/time
of a GPS trip moves its end too, keeping the duration; an untouched date/time keeps both stored values
exactly. The list adds the time to trips that share a day with another timed trip.

**Delete (E16).** Trip > Delete hides the trip with an Undo snackbar; the row is deleted only when the
snackbar goes away without Undo (or the screen closes), so Undo never re-creates a row that sync has
already tombstoned. "Discard trip" in the dialog after Stop & Save asks first, then goes through the
same Undo path; its dismiss button reads Keep instead of Cancel, since the trip is already saved.

## D12. Inspection records, "Inspection done" and the inspection history (Garage Server #53)

Owner-approved design: Vectura Garage Server `docs/INSPECTION-DESIGN.md`, option C, all recommended answers
accepted (Dec 23, 2026). The server PR ships the same feature on the web.

**An inspection is a timeline record.** Category Inspection, the fixed English task name "Vehicle Inspection"
(translated only for display, like "Odometer Check-in"), the result as the description, the fee as the cost,
the odometer reading, notes, and the certificate as attachments. No schema change, so no DB bump and no lockstep
release: older apps and the server already sync, show and keep these records with their files, and LubeLogger
gets a service record with Garage Category/Task and the documents. The registration's inspection date,
expiration and result stay the current state and the one renewal reminder (`DocumentExpirationEngine`), so
reminders don't change and records never remind.

**Inspection done** writes the record and, for a passed inspection, only those three registration fields, in
one Room transaction. The next due date is computed from the inspection date (inspecting early moves it
earlier) by the interval from the gap between the two newest inspection records, else expiration year minus
last inspection year, else 2 years; a month-end due date stays at the month end. It is always on screen with
1-4 year chips and a date picker before Save. The odometer is required, prefilled from every log (with the
#118 order check), and "Read from OBD" from #141 is offered when an adapter is saved.

**Failed inspections** are an explicit Passed / Failed choice next to the free-text result (text can't be
matched across languages). Failed writes only the record; the registration keeps describing the inspection
that is still valid. The interval rule only counts records up to the last inspection date (a later one is
a failed inspection), and a gap that rounds to 0 years (a re-test weeks after a failure) is skipped.

**Current certificate** = the record dated on the registration's last inspection day (the newest when none
is saved); the history lists the others, newest first. A missing certificate is attached by editing that
record, or by "Add past inspection" for a saved date with no record (back-fill); that sheet never changes the
registration. The timeline editor keeps category and task read-only on inspection records, so they can't drop
out of the history by accident.

## D15. Service history report: name, actions and recall wording (persona round 2)

D-number taken at PR time (D14 is #155); renumber at merge if taken. Owner-approved in chat (Dec 25, 2026, feature 6).

**Name.** The vehicle's PDF button opened "Seller Report Generator", which told people who wanted a
record for a mechanic, an insurer or themselves that the screen wasn't for them. It is "Service
history" now, and the resale extras (the total care investment card and the "Resale & continuous
care" subtitle) moved behind **Include resale summary**, off by default, so a seller still gets the
old report with one switch. Recommended default: off; turning it on by default would bring back a
sales pitch for everyone else.

**Actions.** The PDF is written to `cache/reports/` (only the newest report is kept) and exposed
through the existing `${applicationId}.fileprovider` with a new `cache-path` entry limited to that
directory. Share = `ACTION_SEND` + `ClipData` + read grant; Print = `PrintManager` with an adapter
that copies the finished file (no new dependency or permission; the system print service gives
preview, printers and Save as PDF); Open = `ACTION_VIEW`; Save to Downloads = MediaStore
`Downloads` insert with `IS_PENDING` (no storage permission on Android 10+), replacing the SAF
picker, and the existing "PDF exported" notification still fires. Each action confirms with a
snackbar. The report is Letter-sized as before; printing on A4 scales it.

**Recalls.** NHTSA's `recallsByVehicle` is keyed by year/make/model, so a campaign there says the
model was recalled, not that this car still needs the repair. The report therefore never counts a
campaign as open on its own: with nothing confirmed it says "N recall campaigns found for this
model/year - check with a dealer or by VIN whether they apply". What the owner confirmed is the
existing per-campaign state (`recall_campaign_states`, shared with the Recalls tab and synced):
no row = not checked, Open = confirmed to apply, Serviced = repaired, Does not affect = a VIN or
dealer check said no. The export screen edits that state instead of its old throwaway checklist
(and "Not checked" clears the row), and the "All serviced / All open" shortcuts are gone because
one tap could mark every campaign repaired. A failed lookup is shown as "couldn't check", never as
"Clear (0 Open)" (round 2 saw that on a slow connection).

**The Forester-on-a-WRX report.** NHTSA's answer for a 2006 WRX was correct: 20V001000 is a
multi-model Takata campaign whose summary starts with "2009-2013 Forester" but also lists
"2004-2014 WRX". What was wrong: the list also held 06E060000, an *equipment* campaign for
aftermarket replacement lamps, and nothing checked the rows against the vehicle. `RecallMatching`
now keeps only vehicle campaigns (the third character of the campaign number: `E` equipment, `T`
tires and `C` child seats are dropped) whose `Make`/`Model`/`ModelYear` equal the vehicle's
(letters and digits only, so F-150 = F150; rows without those fields are kept).
`RecallRepositoryTest` replays the real 2006 WRX answer plus rows for another model and year. This
also changes the Recalls tab (same repository). Recommended: keep the equipment filter; someone
who fitted those lamps learns nothing about the car from it.

**Mileage.** 0 means not recorded (D11): the logged-range card prints "Not recorded" and fuel rows
a dash. No schema change, no new permission or dependency.
## D16. Trip widget and the "Start trip" shortcut (persona round 2)

D-number taken at PR time; renumber at merge if taken (D14 is #155, D15 the Service history PR #156). Owner-approved
in chat (Dec 25, 2026, feature 5). Glance, like the other four widgets; no new permission or dependency.

**Start goes through an invisible activity.** The widget's Start opens `TripStartActivity`
(translucent, no history, own task affinity), which checks precise location and the vehicle and
calls `startForegroundService` itself. A start from a visible activity is allowed to start a
`location` foreground service on Android 12+ and gets while-in-use location on Android 14+ (D4's
rule 2); the logcat on the Android 14 emulator shows `Background started FGS: Allowed ... uidState:
TOP`. A service started from Glance's action broadcast would depend on the launcher's
PendingIntent options instead. Anything the activity can't do on its own (no permission, the
vehicle was deleted, a trip already running) hands over to `MainActivity.ACTION_START_TRIP`.

**`ACTION_START_TRIP` (shortcut and hand-over).** `StartTripFlow` decides with the pure
`TripLaunch.decide` (`TripLaunchTest`): a running trip is shown, never restarted; no vehicle says
so; several vehicles and none requested asks which (the default vehicle preselected); missing
precise location shows "Allow location for trips" with Allow / Not now, and when Android no longer
shows its dialog, "Location is off" with Open App info. Otherwise it starts and opens the
vehicle's Trips tab (shown even when the tab is hidden, like other deep links). Notifications are
asked in the same request, as the Trips tab already does.

**Stop asks first.** The widget's Stop opens the existing `TripStopConfirmActivity` (D6), so one
tap on the home screen never ends a trip. Pause/resume stay on the notification and the Trips tab.

**Live state.** The widget collects `TripTrackingService.tripState` while its Glance session runs,
and the service wakes it (`TripWidgetUpdater.updateAll`) on start, pause, resume and stop, and at
most every 10 s for distance. While recording, the widget shows the trip's vehicle, not the one
picked on the widget, and hides the vehicle switch.

**Quick Actions.** The odometer action's icon (also the Update odometer shortcut, tile and widget)
is a gauge instead of a dial with a dot that read as "record"; the trip notification gets its own
navigation-arrow icon. A 3x1 Quick Actions widget (a new 180 x 70 dp size bucket) shows icon-over-
label buttons; shorter rows keep icons only.

**Not done.** The widget doesn't re-read the permission when it is granted in system settings; it
says "Location needed: tap Start" until the next widget update, and Start works anyway.
## D14. One-off expenses are maintenance records (owner-approved feature 4)

Approved by the owner in chat (feature batch from persona testing, "All"). D-number taken at PR time; renumber at
merge if taken (the mileage report PR uses D13).

**Checked first: which table.** Expenses (`CostOfOwnershipViewModel`) adds maintenance, fuel, charging, mods
(optional), recurring cost payments and the purchase price. Candidates already in the schema:

* `custom_documents` (DB v48: category, date, cost, attachments; LubeLogger tax records): not counted in the app's
  Expenses, and every car wash would become a "document" on the Documents tab with renewal fields around it.
* `recurring_costs`: no attachments, not synced with LubeLogger, built around an interval.
* `maintenance_records` with category Other: already counted in Expenses on the phone and as "Service" on Vectura
  Garage Server, already has date, cost, notes and receipt attachments, syncs with the server and LubeLogger (service
  record with the "Garage Category"/"Garage Task" extra fields and the receipt as a document), and is in backups.

**Decision: maintenance records, no schema change.** An expense is a record with category Other, a fixed English task
name per type ("Car Wash", "Tolls", "Parking", "Track or Event Fee", "Registration & Fees", "Other Expense"; translated
only for display, like "Odometer Check-in" and "Vehicle Inspection" in D12), the type as description, the amount as cost,
the note as notes, receipts as attachments and mileage 0 (unknown, D11; the odometer reading logic already skips it).
`OneOffExpenses` recognizes them by category + task name. No DB bump, no server change and no lockstep release: older
apps and the server show them as plain "Other" records with that title.

* **Where they show.** The Expenses tab counts them in the total but not in "Maintenance & Repairs", and lists them as a
  "One-off expenses" group (a sub-stat when there are any); tapping a row opens the expense sheet (edit, delete with a
  confirmation). The Timeline and the service book leave them out: they aren't service work, and a weekly car wash or
  daily tolls would bury the history a buyer reads. The schedule engine is unaffected (a record with a task name only
  matches a rule of the same name, so a custom "Car Wash" task would be satisfied, which is right).
* **Cost.** A record a user saved earlier as Other with one of these exact task names (e.g. a custom task "Car Wash")
  now shows as an expense instead of on the Timeline. Older app versions show expenses on their Timeline, and the
  server lists them with its service records; a server follow-up can label or filter them.
* **Trip tolls and parking** (D10) stay on the trip and in the mileage deduction, not in Expenses; a Tolls expense is a
  separate cost, so nothing is counted twice in the app. (Vectura Garage Server's Expenses tab already adds trip tolls
  and parking, custom document costs and supplies, which the app's Expenses doesn't: an existing parity gap, not
  changed here.)
* Rejected: a new `expenses` table or an expense-type column (DB v50 + a server schema PR + sync for older phones) for
  what the existing table already carries.

## D13. Mileage report: periods, totals, CSV and sharing (owner-approved feature 1)

Approved by the owner in chat (feature batch from persona testing, "All"). D-number taken at PR time; renumber at
merge if taken.

**Totals reuse the trip rules, no schema change.** The report reads `trip_records` only. Deductible = Business,
Medical, Charity with `TripDeduction.amount` (distance x rate + tolls + parking, D10), so every number matches the
trip cards and Vectura Garage Server's trip pages. Personal, Commute and Other show distance only (with a note that
they never count). Distances go through `TripUnits.miles` (canonical miles, D7; a legacy row is read in the current
unit like everywhere else) and are converted for display; UK mixed shows miles.

**Periods are local calendar days.** A trip belongs to the local day of its start (a day-only trip, stored at local
midnight, to that day), the same rule as the trip list. This week/month/year run to their last day (a trip logged
ahead for Friday still counts on Wednesday); weeks start on the locale's first day of the week (`WeekFields`), so US
weeks start Sunday and most of Europe Monday. Custom ranges include both end days. Boundaries are local midnights,
so DST days are 23/25 hours long and nothing is lost or double counted. `MileageReport` is pure and JVM-tested.

**CSV for spreadsheets and accountants.** One row per trip, oldest first: date (ISO), time (24 h, blank for day-only
trips), vehicle, category, purpose/notes, start and end odometer, distance, rate, tolls, parking, amount, reimbursed.
Headers are in the app language with the unit and currency code in them ("Distance (km)", "Amount (USD)"); numbers
are plain with a dot so any spreadsheet reads them as numbers. Odometers are filled only when the trip has a real
start reading (entered on the server): app trips store start 0 and end = distance as the D7 marker, which is not a
reading. Rate and amount are blank for non-deductible trips (the trip dialog hides the rate for them too); tolls and
parking are listed for every trip. RFC 4180 quoting, CRLF, UTF-8 with a BOM (Excel otherwise garbles non-ASCII
notes), and a leading apostrophe on text cells starting with = + - @ so a note can't run as a spreadsheet formula.

**PDF and sharing.** The PDF is drawn with `PdfDocument` on Letter pages in the service book's style (banner, summary,
trip table with page x of y); fixed row heights give the page count up front. Files go to `filesDir/shared_reports/`
(already covered by the FileProvider's `files-path`, outside the backup's `images/`), emptied before each export, and
are shared with ACTION_SEND + a read grant (ClipData) or sent to Android's print service (Print, or Save as PDF there).
No new permission or dependency. If the Service history Print/Share PR lands first, both keep their own small helper;
merging them into one is a follow-up, not a blocker.

**Entry points.** A "Business trips" card at the top of each vehicle's Trips tab (this week / this month, this vehicle,
shown once the vehicle has a trip) opens the report for that vehicle; Settings > Data, Backup & Sync > Reports opens it
for all vehicles. The period, vehicle and custom dates are kept in the screen's saved state, so coming back from the
share sheet keeps them.

**Server follow-up (not in this PR).** A matching download on Vectura Garage Server's trip pages (same columns and
rules) so the report can be pulled from a browser.

## D17. Currency symbol after the amount for PLN, CZK, HUF, SEK, NOK and DKK (#150)

Approved by the owner in chat (Dec 25, 2026).

**Rule.** `formatMoney` puts the symbol after the number, with a no-break space, for these six currencies in every app
language. Decimal and thousands separators still follow the language: "138.00 zł" in English, "138,00 zł" in Polish.
Every other currency keeps the placement of the app language ("€12.50" in English, "12,50 €" in German).
Unit prices ("6.500 zł/L"), the service history PDF and the mileage report go through the same functions.

**Matched by symbol, not code.** Callers pass only the symbol, and zł, Kč and Ft are unique in `AppCurrency`. "kr" is
shared by SEK, NOK and DKK, but all three follow the rule, so telling them apart doesn't matter.
`MoneyFormattingTest` fails if a new currency reuses one of these symbols. An ISO code outside the list (ISK, for
example) keeps the language's placement.

**Input fields** use `moneyPrefix`/`moneySuffix` (`ui/components/MoneyFieldAffixes.kt`), so the symbol sits on the same
side as in the formatted amount. CSV, sync and stored values are plain numbers and don't change.

Rejected: a setting for the symbol position (one more option for something the currency already decides), and fixing
only the service history card (an English app with PLN would still show "zł138.00" everywhere).
