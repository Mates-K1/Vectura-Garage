## [Unreleased]

### Added

* **Add Expense:** The Expenses tab has an "Add expense" button for one-off costs: car wash, tolls, parking, track or event fees, registration and fees, or anything else. Pick what it was for, the date and the amount, and add a note or a receipt photo or PDF if you like. Expenses count in the total and show as their own "One-off expenses" group; tap one to change or delete it. They stay off the Timeline and out of the service history, and sync to Vectura Garage Server and LubeLogger and go into backups like your other records.
* **Mileage Report:** The Trips tab has a "Business trips" card with this week's and this month's business distance and deduction, and a Mileage report button (also under Settings › Data, Backup & Sync › Reports). Pick this week, this month, this year, last year or your own dates, and one vehicle or all of them, to see the deductible distance and amount for Business, Medical and Charity trips (distance × rate + tolls + parking, the same amount each trip shows), your Personal, Commute and Other distance separately, and the trip list. Share it as a CSV for a spreadsheet or your accountant (date, time, vehicle, category, notes, odometer readings when the trip has them, distance in your units, rate, tolls, parking, amount, reimbursed) or as a PDF, or print it.
* **Inspection Certificates and History:** Documents › Inspection has an "Inspection done" button. It saves the inspection (date, odometer, result, cost, notes and the certificate as a PDF or photo) and moves the next due date forward from the inspection date by your interval, worked out from your last two inspections or the saved dates (2 years otherwise), keeping an end-of-month due date at the end of the month; you see the new date and can change it (1-4 years or any date) before saving. A failed inspection is saved without moving the due date. The card shows the current certificate and a history of earlier inspections, and "Add past inspection" adds older ones. Each inspection is also on the Timeline, counts in Expenses and syncs to Vectura Garage Server and LubeLogger with its files (Vectura Garage Server #53).
* **Read the Odometer over OBD2:** The Update odometer dialog has a "Read from OBD" button when an OBD2 adapter is set up. It reads the odometer from the car (standard PID A6, which most cars built since 2019 support) and fills it in, converted to your units; you check it and tap Save, nothing is saved on its own. The OBD2 scanner's Distance card has an "Update odometer" button that opens the same dialog with the scanned reading. Cars that don't report their odometer get a plain message instead (the app checks the car's supported-PID list first), and a warning shows if the car's VIN doesn't match the vehicle (#113).
* **GPS Distance Between Fill-Ups:** Turn on Settings › User Preferences › GPS distance on fill-ups to see, on each fill-up, the distance of the trips on the Trips tab since the previous fill-up next to the odometer distance, with the difference in %, and a GPS-based consumption (mpg or L/100 km) for each full-tank segment the trips cover. A trip that runs across a fill-up is split by time, and partial and missed fill-ups follow the same rules as the regular fuel economy. Off by default (part of #113).
* **Fill-Ups Without an Odometer:** With GPS distance on fill-ups turned on, you can leave the odometer blank when trips were recorded since the previous fill-up: the fill-up is saved with the previous reading plus the trip distance, marked "≈ … (GPS estimate)" in the list. Type the real reading in the fill-up later to correct it. LubeLogger gets the estimate as the odometer with a "Garage Odometer Source: GPS estimate" extra field, and Vectura Garage Server and backups carry the new source column (part of #113, DB v48 → v49).

### Changed

* **Service History Report:** The PDF button on a vehicle (now labeled "Service history report") opens "Service history" instead of "Seller Report Generator". After creating the report you can Share it (any app that takes a PDF), Print it (Android's print preview, any printer or Save as PDF), Open it in a PDF viewer or Save it to Downloads, with a confirmation each time. Turn on "Include resale summary" for the total care investment card and resale subtitle you'd give a buyer. The report also lists the registration and insurance expiration dates when they're saved.
* **Honest Recall Campaigns in the Report:** NHTSA lists recalls by year, make and model, not by VIN, so the report no longer says "4 Open / 4 Total" as if every campaign applied to your car. It says how many campaigns were found for the model and year and to check with a dealer or by VIN whether they apply. Mark a campaign Serviced or Not Affected (here or on the Recalls tab) after a VIN or dealer check and the report shows that instead. If NHTSA can't be reached, the report says recalls weren't checked rather than "Clear".
* **Trip Widget and "Start Trip" Shortcut:** A new Trip home-screen widget shows a vehicle (tap its name to switch when you have several) with a Start button for GPS trip recording. While a trip records it shows "Recording" with the live distance and a Stop button, which asks "Stop and save this trip?" first, like the trip notification. Long-press the app icon for "Start a GPS trip": with one vehicle it starts right away, with several it asks which one, then shows the vehicle's Trips tab. If location permission is missing, both open an explanation with Allow instead of doing nothing, and point to App info once Android stops asking.
* **Tolls and Parking on Trips:** Log Trip and Edit Trip have optional Tolls and Parking fields. On Business, Medical and Charity trips they're added to the Deduction (distance × rate + tolls + parking), the same amount Vectura Garage Server shows; Personal, Commute and Other trips still show no deduction.
* **Personal Trips Show No Deduction:** Only Business, Medical and Charity trips show a "Deduction" amount; Personal, Commute and Other trips don't (and the trip dialog hides the rate for them). New trips start in the category of your previous trip instead of always Business.
* **Date and Time on Logged Trips:** Log Trip has a date and an optional time, so a forgotten shift can be backdated. When several trips share a day, the list shows each one's time.
* **Undo After Deleting:** Deleting a service record, fill-up or charging session now names the entry in the confirmation ("Delete “Oil change” from Mar 3, 2026?") and shows an Undo snackbar for a few seconds before the entry is really deleted. Ignoring a task on the Schedule tab shows the same Undo.
* **Ask Before Discarding a Form:** Closing the service, fill-up, charging or other-document sheet, or leaving the Documents screen, with unsaved changes now asks "Discard changes?" instead of throwing the typing away. The Documents screen is titled "Add Documents" until something is saved, and only offers a section's Delete button once that section is saved.
* **Vehicle Screen Header:** The vehicle photo header collapses as you scroll a tab's list and comes back at the top, a vehicle without a photo gets a short header band instead of a tall empty box, the name keeps to two lines, and the tab row fades at an edge when more tabs scroll in. Tapping a service record on the Timeline opens it for editing, like fill-ups, and a vehicle opened from the dashboard returns to the tab it was on last.
* **Support Prompt Waits for Real Use:** The "Support Vectura Garage" dialog only appears once the app has been installed for a week and has at least ten saved entries, only when the app opens on the dashboard, and never after a save or in the middle of a task. "Don't ask again" still turns it off for good.
* **Confirm Before Stopping a Trip from the Notification:** Stop & Save on the trip notification now asks "Stop and save this trip?" first, so a stray tap in the notification shade doesn't end a trip. Stop on the Trips tab still stops right away (#113).

### Fixed

* **Schedule Task Not Finding Its Service Records:** A custom task on the Schedule tab whose name was saved with an extra space (phone keyboards add one after a word) never counted the service records logged for it on the Timeline, so an overdue oil change could show as if it had never been done. Extra spaces and capitalization no longer matter, existing tasks are fixed without re-entering anything, and editing such a task no longer adds a second one (#151).
* **Currency Symbol After the Amount for PLN, CZK, HUF, SEK, NOK and DKK:** Amounts in these currencies now read "138.00 zł" or "2 299,00 Kč" in every app language, including English, instead of "zł138.00": in lists, totals, unit prices, charts, widgets and the PDF reports, and next to the money input fields. The service history list now also uses your language's decimal and thousands separators, and the LubeLogger duplicates screen shows your currency instead of always "$". Other currencies look the same as before (#150).
* **Recall List Showed Accessory Campaigns:** A 2006 WRX listed an aftermarket lamp campaign (06E060000) as one of its recalls. Equipment, tire and child-seat campaigns, which cover parts sold for a model rather than the car itself, are no longer listed, and only campaigns NHTSA files under the vehicle's own year, make and model are shown. (A campaign whose text starts with another model, like "2009-2013 Forester ..., 2004-2014 WRX", does cover the WRX.)
* **No "0 mi" in the Service History Report:** A vehicle with no logged readings shows "Not recorded" for the logged range, and fill-ups without an odometer show a dash, instead of "0 mi".
* **Quick Actions Odometer Button:** The middle Quick Actions button opens Update odometer but its icon looked like a record button; it is a gauge now (also on the Update odometer shortcut, tile and widget), and on a 3x1 widget each button shows a one-word label under its icon.
* **GPS Trip Lost When Android Closed the App:** If Android stops Vectura Garage while a trip is recording (low memory, force stop), the distance is no longer lost: the recording carries on when Android allows it, otherwise the trip is saved up to that point and a "Trip interrupted - saved X mi" message says so. A leftover trip is also no longer added to the next one you start.
* **Undo for Deleted Trips:** Deleting a trip shows an Undo snackbar instead of deleting it on the spot.
* **Keep or Discard After Stop & Save:** The Edit Trip dialog that opens after Stop & Save says Keep instead of Cancel (the trip is already saved) and has a Discard trip button that asks first.
* **Large Font Sizes:** Fixed layouts that broke with a large font and display size: Documents card titles shown one letter per line next to their status chip, the photo Replace/Remove buttons and "Total Cost of Ownership" amount split apart, the setup guide's step title hidden under "Step N of 6" and its "Add my first vehicle" button cut off, the Add Vehicle color row and Car/Motorcycle toggle crammed, the date picker running off the screen, the OBD2 scanner's intro card cut off, and the Expenses period chips running off the screen. Lists under the + buttons now scroll far enough that their last row isn't covered.
* **Expenses With No Costs in a Period:** Picking a period with no costs on the Expenses tab now says "Nothing spent in “Last Year”" instead of "No cost records logged yet" when the vehicle does have costs in other periods.
* **Trip Distances After Switching Units:** Trips are now stored the same way as odometer readings and converted when you switch between miles and kilometers, so a 46 mi trip shows as 74.03 km in metric instead of "46.0 km", and switching back shows 46.0 mi again. The reimbursement amount stays the same in both units, and GPS distance on fill-ups uses the converted distance. Trips logged before this update are read once in the unit you have set when you update (the same number you saw before), and phones syncing through Vectura Garage Server get the same converted trips.
* **Blank Mileage on Service Records:** Leaving Mileage blank on a maintenance record now means "unknown" instead of 0 mi. The record still counts for date-based reminders, but it no longer shows "last done at 0 mi", sets off a false Overdue alert, or prints "0 mi" in the PDF report. Records saved this way before are read the same way, so their false alerts go away. The field says what blank does.
* **Decimals in Trip Distance:** "Distance since last reading" on a fill-up takes decimals in your language (395.2 or 395,2). Before, the decimal point was dropped while typing and 395.2 became 3,952.
* **GPS Odometer Estimate Uses the Newest Reading:** A fill-up saved without an odometer now starts from the latest reading of any kind (odometer check-in, service record, fill-up or charge) plus the GPS distance since then, not from the last fill-up, which could save a lower odometer and an absurd mpg. If the estimate is still below a reading from earlier or the same day, the sheet says so and asks before saving, like the Update odometer dialog.
* **Trip Distance on the First Fill-Up:** The vehicle's starting mileage counts as a reading, so the first fill-up can be logged by distance too.
* **Odometer Checks for Older Receipts:** The maintenance, fuel and odometer forms all compare a reading only with readings dated before it (and after it), in neutral words ("119,402 mi was logged earlier, on Dec 23, 2026"). An older receipt is no longer compared with the starting mileage, and the Update odometer dialog names the reading it is below.
* **Schedule Tasks Never Logged:** A schedule task with no record shows "No record yet" and "Never logged. When was it last done?" with Log now, instead of "On track" with a made-up due mileage, and it no longer sends due reminders.
* **Save Button Explains Itself:** When the fill-up sheet's Save button is disabled, a line under it now says what's missing (amount of fuel, a valid cost, or the odometer, and with GPS distance on, why trips can't stand in for it) instead of just greying out.
* **Start Trips Automatically:** On a vehicle's Trips tab, turn on "Start trips automatically" and pick your car's Bluetooth from your paired devices. When the phone connects to it, a GPS trip starts for that vehicle; when it disconnects, the trip stops and saves after 5 minutes (backdated to the disconnect, so a fuel stop with the engine off doesn't split the trip, and reconnecting continues it). With location set to "Allow all the time" it starts on its own; without it, a notification asks you to tap Start trip. The trip notification says it was started automatically, shows when it will stop, and offers Keep recording. Trips you start by hand are never stopped automatically. Off by default; the car device stays on this phone (not synced or backed up) (#113).

## [1.7.0] - 2026-12-16

### Added

* **Notes on Fill-Ups:** Fill-ups have an optional Notes field in the add/edit sheet, shown (up to 3 lines) in the fuel list. Notes sync both ways with LubeLogger's gas record notes and with Vectura Garage Server, are in backups, and are read from Spritmonitor, Fuelly and Fuelio imports (generic CSV files get a Notes column) (#103, DB v45 → v46).
* **Part Numbers on Mods:** Modifications have a Part # field like supplies. It shows on the mod cards and the detail sheet (copyable), leads the description in the seller report's mods table, syncs with Vectura Garage Server and with LubeLogger (in a "Garage Part Number" extra field), and is in backups (DB v46 → v47).
* **Quick-Add Specs:** The Specs editor has a Quick add section with common specs grouped by motor & drivetrain; tires, brakes & suspension; battery; and other. Tap one to add it as a custom spec row with a translated label, then fill in the value. Specs you already have are hidden, even if you added them in another app language. It's open by default for motorcycles and EVs, behind a toggle for other vehicles (#116).

### Fixed

* **Odometer Readings Out of Order:** Maintenance, fill-up and charging forms, and the Timeline odometer dialog, now warn when a reading doesn't fit the timeline by date (higher than a later-dated record, or lower than an earlier one) and ask "Save anyway" before saving. Backdated entries that fit, same-day readings and unchanged edits aren't flagged (#118). <!-- whatsnew: headline -->
* **Mileage Reimbursement Rate Not Saved:** Changing the mileage reimbursement rate in Settings now sticks (#104).
* **Default Tabs from Setup Not Saved:** The vehicle tabs chosen in the setup guide are now kept as the default for new vehicles (#107).
* **Custom Schedule Rules Shown Twice:** A custom or edited rule that has a card on the Schedule tab is no longer listed again under "Your custom rules". The card shows a Custom badge and the rule's interval, with Reset to default for an edited built-in rule (#102).
* **Translated Task Names When Editing a Rule:** The Schedule rule editor shows task names and notes in your language instead of switching back to English, and saving them unchanged keeps schedule matching and LubeLogger sync working (#110).
* **Remaining Untranslated Text:** Onboarding palette names (which now wrap instead of being cut off), the charger speed in charging trend details, untitled Cost of Ownership entries and the Developer Favorites category headers are translated in every language, and a few German and Russian strings were corrected (#111).
* **Cents in Money Fields:** Editing a service record or fill-up shows its cost with two decimals in your language (25.00, 52,80 in German) instead of 25.0.
* **Log Now / Ignore Buttons:** On Schedule cards, when the translated buttons don't fit next to the status chip (Polish, German), they move below it instead of wrapping their text.
* **Fuel Grades from Imports:** Fill-ups whose grade was stored as a name such as "Premium" (CSV imports, other tools) now open with that grade selected and its translated label, instead of "Other" with the word in the custom field.

## [1.6.1] - 2026-12-13

### Added

* **What's New:** The first time you open the app after an update, a short "What's new" list shows that version's main changes, with "See all changes" for the full release notes. If you skipped versions, it lists the headlines of each one since the version you last opened, newest first (the latest two in full, older ones under "See all changes"). It shows once, only on the home screen, and not after a fresh install. Open it again from Settings › What's new in <version>.
* **Scan to Connect:** Settings › Data, Backup & Sync › Vectura Garage Server sync has "Scan to connect": scan the QR code Vectura Garage Server shows after its setup or in its Settings › Connect a phone, check the server, username and (hidden) app password, tap Connect, and sync is set up and tested in one step. Turning sync on afterwards asks Replace or Merge as before. If WebDAV Cloud Sync isn't set up yet, it is filled in with the same server (backups stay off until you turn them on). Tapping the code's link on the phone opens the same confirmation.

### Changed

* **What's New in Every Release:** `scripts/whatsnew_from_changelog.py X.Y.Z` builds the "What's new" entry and English strings from the version's CHANGELOG section and leaves marked translation placeholders for the other 12 languages. A unit test fails while the app's version has no entry (unless it's listed as silent) or a placeholder is left, and `scripts/build-release.sh` refuses to build such a tag. The release steps in AGENTS.md include it. <!-- whatsnew: skip -->

### Fixed

* **Crash When Saving an Edit:** On some phones (seen on a Pixel with Android 17), saving a change to an existing entry, such as a supply's quantity, crashed the app with "too many levels of trigger recursion". Edits now save normally on every Android version, and they are still sent to Vectura Garage Server. <!-- whatsnew: headline -->
* **Electric Vehicles Stay Electric in LubeLogger Sync:** If the LubeLogger server didn't report a vehicle's fuel type, a sync that updated the vehicle sent it back as Gasoline, even for an EV added as Electric. Vehicles Vectura Garage knows are electric (including from their decoded specs) now go back as Electric in that case and sync charging sessions, and a vehicle added to LubeLogger is linked right away.
* **No Battery Levels on Gas Fill-Ups:** Fill-ups sent to LubeLogger no longer include a made-up 20% → 80% state of charge. Only charging sessions send battery levels; edited fill-ups keep whatever the server has.
* **Confirm Before Importing a Backup:** Settings › Data, Backup & Sync › Import backup now asks "Replace all data?" after you pick the file, and nothing changes until you tap Replace. Cancel leaves your data as it is.
* **Add My First Vehicle:** At the end of the setup guide, "Add my first vehicle" opens the Add Vehicle screen again instead of the empty home screen.
* **Changing a Vehicle's VIN:** Entering a different VIN on an existing vehicle now replaces the old vehicle's decoded specs, trim, drivetrain and fuel type with the new decode. Clearing the VIN, or changing it without decoding, drops the old decoded specs. Your own custom spec rows are kept.
* **Keyboard on Forms:** Opening the keyboard no longer pushes the top bar (back, title, delete) off the screen on Add/Edit Vehicle and other full-screen forms; the form scrolls above the keyboard instead.
* **Engine Displacement:** The Specs tab rounds decoded displacement to one decimal (3.0 L instead of 2.998832712 L).
* **VIN Checks:** A VIN that isn't 17 characters shows a hint under the field, and saving a new or changed VIN that is non-standard or already used by another vehicle asks first. You can still save it (older cars and motorcycles can have shorter VINs).
* **Lower Odometer Readings:** Updating the odometer with a reading lower than the vehicle's latest one shows a warning and asks before saving.
* **Initial Mileage on the Home Screen:** A vehicle with an initial mileage and no records yet shows that mileage on its card instead of "No mileage".
* **Odometer Updates on the Timeline:** Odometer updates and check-ins no longer show a $0.00 cost.
* **Edit Maintenance Record Title:** Editing a maintenance record shows "Edit Maintenance Record" instead of "Add Maintenance Record".
* **Electric Vehicle Wording:** For electric vehicles, the Fuel tab is called Charging, and Expenses shows "Charging Spent" with the number of charging sessions instead of fill-ups.
* **Saving Without Changes in Metric Units:** Opening a fill-up, charging session or service record and tapping Save without changing anything no longer shifts its odometer or fuel amount slightly (for example 85,600 mi becoming 85,600.095) and no longer marks it as changed for sync.
* **Money in Your Language:** Totals now have thousands separators ($42,005.85), and the currency symbol, decimal comma and spacing follow the app language (619,39 € in German). This covers Cost of Ownership, recurring costs, documents, fuel and charging, mods, supplies, trips, widgets and the PDF report. Prices per unit (0,725 €/km) follow it too. <!-- whatsnew: headline -->
* **Recall Dates:** Recall report dates are shown in your language's date format (Mar 6, 2019) instead of NHTSA's day/month/year text, which read as month/day in the US.
* **Days Until a Document Expires:** "Expires in" counted 24-hour blocks and showed one day too few for most of the day. It now counts calendar days, so a document expiring Dec 24 shows 11 days all of Dec 13.
* **Mileage Rate When Switching Units:** Switching between miles and kilometers converts the mileage reimbursement rate (0.725 per mile becomes 0.4505 per km) instead of keeping the number with the new unit. Changing the currency doesn't convert it.
* **Fuel Economy After Importing Old Fill-Ups:** A jump of thousands of miles between two fill-ups (for example older fill-ups imported from Fuelly next to this year's) is treated like a missed fill-up and left out of average, best and worst economy, instead of showing 2,600 mpg.
* **Chips Wrapping Letter by Letter:** Fuel and charging list labels like "Partial", "Home" or "DC Fast Charging" no longer wrap one letter per line; they move to the next line when there's no room. "Maintenance & Repairs" on the Cost of Ownership card wraps instead of being cut off.
* **Documents Tab Buttons:** The list and the empty-state text on the Documents tab now scroll clear of the three buttons in the corner.

## [1.6.0] - 2026-12-12

### Added

* **New App Icon:** The launcher icon is now a gauge whose needle is a wrench, with a V for Vectura, on the same deep navy. Android 13+ themed icons get their own monochrome version.
* **New Name: Vectura Garage:** Garage is now called Vectura Garage, and Garage Server is now Vectura Garage Server. The new name shows in the app title, About screen, store listing, backup and sync messages, and every language. Nothing else changes: the app updates in place, and backups, sync, LubeLogger fields and settings keep working as before. The default color palette is now called Vectura Blue (same colors).
* **Vectura Garage Server Sync:** Two-way sync with a self-hosted Vectura Garage Server, set up in Settings › Data, Backup & Sync › Vectura Garage Server sync. Vehicles, logs, photos and attachments sync about 45 seconds after each edit, every 15 minutes in the background and when the app starts. The sync screen shows the status and a log of conflicts. On the first sync, if both the phone and the server already have data, you choose whether to replace the phone's data with the server's (a backup ZIP is saved first), merge them, or cancel. Merging links records that match (vehicles by VIN or year, make and model; logs by date, odometer and amount) instead of duplicating them. Deleting many records at once asks for confirmation before the server applies it. Changing the server address starts a fresh first sync (DB v39 → v40).
* **Settings Sync with Vectura Garage Server:** Settings that mean the same on the phone and on Vectura Garage Server sync both ways: units (including UK mixed units), currency, theme, cost totals (mods, purchase price), mileage reimbursement rate, maintenance and document reminder windows, default hidden tabs, dashboard cards and the default vehicle. The newest change wins per setting. Turn it off with "Sync settings" on the Vectura Garage Server sync screen. Servers without settings support are skipped.
* **App Colors on Vectura Garage Server:** Backups now include `appearance.json` with the chosen palette and the resulting light and dark colors (wallpaper colors when in use). Sync sends the same file, so the server's web pages can match the app's accent color. Restores ignore it.
* **Import from Other Apps:** Settings › Data, Backup & Sync › Import from other apps reads Spritmonitor fuel and cost exports, Fuelly exports, Fuelio CSV backups, and any other CSV fuel log through a column mapping. It previews what will be imported, converts units, skips records already in the app, and files service costs into categories by their description.
* **Czech:** Vectura Garage is now available in Czech (Čeština), including the store listing.
* **Several Attachments per Service Record:** Maintenance records hold any number of attachments (photos, PDFs, or any file synced from LubeLogger) instead of a single receipt. Pick several files at once; each shows as a chip on the timeline card. Attachments sync both ways with LubeLogger's record documents, without deleting or overwriting anything on either side. An existing receipt becomes the first attachment, and the PDF service book notes how many attachments back each entry (DB v38 → v39).
* **Notes on Service Records:** Maintenance records have an optional Notes field with Markdown formatting, shown on timeline cards with Show more/less and clickable links. Notes sync both ways with LubeLogger and are printed in the PDF export (DB v40 → v41).
* **Custom Service Tasks:** The Specific task list of a service record has "Add custom task…", so tasks like "Manual transmission flush" stay in their category's list for every vehicle, next to the built-in tasks. Rename or delete them in Settings › Custom tasks; saved records keep the name they were logged with. They're in backups and sync with Vectura Garage Server versions that support them (DB v41 → v42).
* **Recurring Costs:** Add insurance, vehicle tax, registration, loan/lease or other payments to a vehicle on its Documents tab (repeat button), with an amount paid monthly, quarterly or annually, a first payment date and an optional last payment date. Cost of Ownership counts every payment made so far in the selected period, grouped by category (a payment on Jan 31 repeats on the last day of shorter months). The existing insurance premium and registration fee fields aren't counted, so nothing is counted twice. Recurring costs are in backups and sync with Vectura Garage Server versions that support them; they aren't synced with LubeLogger (DB v42 → v43).
* **PDFs for Registration, Insurance and Bill of Sale:** The standard Documents slots (registration front and back, insurance card, bill of sale) now take a PDF as well as a photo, like other documents. A PDF shows as a "View PDF" button that opens it in your PDF viewer. PDFs are in backups and sync with Vectura Garage Server (#84).
* **Log a Fill-Up by Trip Distance:** The fill-up sheet has an Odometer / Trip distance switch. In trip mode, type the distance driven since the last reading and the odometer is worked out from the latest earlier fuel, charging or maintenance entry and shown before saving. The last chosen mode is remembered.
* **Edit Fuel and Charging Entries:** Tap any fill-up or charging session in the list to edit it. The charging sheet has an optional price per kWh that fills in the total cost, pre-filled from your last home charge.
* **Missed Fill-Ups:** If you forgot to log a fill-up, turn on "Missed a fill-up before this one" on the next fill-up you did log. That gap is left out of fuel economy (average, best, worst, widgets and trend charts), so one forgotten fill-up no longer shows a huge MPG spike. Fill-ups whose MPG is far above the vehicle's usual get a "Mark missed" button. The flag syncs with LubeLogger's missed fuel-up field and with Vectura Garage Server versions that support it (DB v44 → v45).
* **Indonesian Rupiah:** IDR (Rp) is now in the currency picker.

### Changed

* **Redesigned Home Screen Widgets:** All four widgets (Maintenance, Log Fuel, Odometer, Quick Actions) adapt their layout to any size from 1×1 up, follow the app's colors (wallpaper colors or the chosen palette, light and dark), and have rounded corners on every Android version. The Maintenance widget lists every overdue and upcoming task in a scrollable list sorted by urgency, with how far off each one is ("300 mi left · in 12 days", "2 days overdue"), and tapping a task opens that vehicle's schedule. Log Fuel shows the last tank and average economy and the last fill-up or charge; Odometer shows the next service due. With more than one vehicle, tap the vehicle name on a widget to switch it (the Maintenance widget also has "All vehicles"); each widget remembers its own choice. The widget picker now shows each widget's name and a preview instead of the app icon.
* **Service Categories for LubeLogger Records:** Service records pulled from LubeLogger without a category are filed by keywords in their description (oil, brakes, tires…). Existing "Other" records without a task are re-filed once; records that don't match stay in Other, and a category you pick is never changed (DB v43 → v44).
* **WebDAV Backups Pause During Sync:** While Vectura Garage Server sync is on and the WebDAV address points at the same server, the daily WebDAV upload and Back up now are paused, since the server already has your data. They resume by themselves when sync is turned off or moved to another server. Local backups keep running.

### Fixed

* **Repeated Reminder Alerts:** The same overdue items no longer alert many times a day (after every new log entry, settings change or app start). Only newly due items alert. A still-overdue item alerts again at most once per period, set in Reminders › Push notifications › "Remind me about overdue items" (daily by default, weekly or monthly). Notifications you dismissed aren't posted again.
* **Fill-Ups with No Cost:** Fill-ups with a $0.00 total (for example imported records) can be saved again. The total cost is now optional.
* **Log Now for Custom Rules:** Custom rule cards on the Schedule tab have a Log now button, so a rule whose task has no schedule card can still be logged.
* **Saving Several Document Photos:** Saving the vehicle documents form with several newly picked photos or PDFs could lose the whole form, because leaving the screen stopped the save part way. The save now always finishes.
* **Vectura Garage Server Sync Integrity:** Several ways a sync could lose data are closed:
  * Records on an earlier page of the server's change list than their vehicle (for example after the vehicle was edited on the web) were skipped for good on a first sync, a "Replace" or a large catch-up. They now wait for their vehicle, and the sync position never moves past a record that wasn't saved.
  * A photo, scan or PDF whose download failed (or a sync interrupted before its downloads) was never downloaded again. Every sync now fetches any file a record points to that the phone doesn't have yet.
  * An edit made while a sync was sending the previous version of the same record could be overwritten by the server's answer. The newer edit now stays queued and is sent next.
  * An edit saved from a screen opened before the sync adjusted the record's time stamp (phones whose clock runs ahead) wasn't queued for sync at all. Every edit is queued now.
  * Merging duplicate vehicles on Vectura Garage Server could delete a record on the phone that still had an unsent edit. The record now moves to the kept vehicle with the edit.
  * A first sync interrupted after some batches asked "Replace or Merge" on the next try, and "Replace" deleted the records not sent yet. It now goes on sending them.
  * "Merge" replaced the phone's version of a matched record with a newer server version without a trace. The phone's version is now sent first and shows up on Vectura Garage Server's Sync page as a conflict you can restore.
  * A server or reverse proxy refusing a large photo or PDF (HTTP 413) now says so.
* **Widgets:** The Maintenance widget no longer shows engine-only tasks (oil changes) for electric vehicles, matching the Schedule tab, and no longer stops at five reminders.

## [1.5.1] - 2026-11-30

### Fixed
* **Non-ELM327 OBD Adapters:** If an adapter doesn't answer the ELM327 reset (sent twice), the scanner now says the adapter doesn't speak ELM327, instead of a generic timeout. Deep OBD adapter owners are told to flash the ELM327 firmware from the Deep OBD app. This also catches a wrong Wi-Fi port or a paired device that isn't an OBD adapter.
* **Cover Photo on Wide Screens:** On landscape phones and car head units, the vehicle cover photo in the add/edit screen no longer fills the whole screen. It's capped at 40% of the window height, so the form can be scrolled.

## [1.5.0] - 2026-11-29

### Added
* **Android 10, 11 and 12 Support:** Garage now installs on Android 10 and newer (previously Android 13 and newer). Where wallpaper-based colors aren't available (Android 10 and 11), the app uses its own color palettes. Paired OBD-II adapters connect without a Bluetooth permission prompt on Android 10 and 11; scanning for Bluetooth LE adapters there needs the Location permission with Location turned on, which Android requires for Bluetooth scans.
* **In-App Language on Older Android:** The language picker in Settings and during onboarding also works on Android 10 to 12, which have no per-app language setting of their own.
* **Supply Links:** Supplies can have a product link. It's shown on the supply card and syncs with the supply's link in LubeLogger (DB v37 → v38).

### Changed
* **Mod Links in LubeLogger:** A mod's product link now syncs as a regular LubeLogger link instead of a "Garage Product URL" extra field. Existing fields are converted on the next sync, and a link added in LubeLogger shows up in Garage.

### Fixed
* **Maintenance Suggestions Crash:** Schedules that mix mileage-based tasks with time-only tasks (e.g. yearly checks) no longer crash when they're sorted.

## [1.4.3] - 2026-11-19

### Added
* **Parts & Supplies:** The Parts tab is now "Parts & Supplies". Below the parts quick reference, keep a list of parts and fluids you've bought or have in stock (description, part number, supplier, quantity, cost, purchase date). Oil filter, spark plug and air filter part numbers have an "Add as supply" shortcut. Supplies don't count toward cost of ownership, so repairs aren't counted twice (DB v35 → v36).
* **LubeLogger Supplies & Notes Sync:** Supplies sync with LubeLogger's Supplies, and Knowledge notes sync with LubeLogger's vehicle Notes (DB v36 → v37). Servers without these features are skipped.
* **LubeLogger Purchase Info Sync:** The purchase date and price sync both ways with the LubeLogger vehicle. Garage can only send changes when you sign in with a username and password. With an API key, the server's values are pulled but Garage edits stay local.
* **More Synced Details:** Maintenance category, task and deferral settings, fuel grade, EV charger details, and mod categories and product links now sync to LubeLogger as "Garage ..." extra fields. Your own extra fields are kept.
* **Urdu:** Garage is now available in Urdu (اردو), with right-to-left layout.
* **Pakistani Rupee (PKR):** Added to the currency picker.

### Fixed
* **LubeLogger Data Loss on Edit:** Editing a synced record in Garage no longer wipes its notes, tags, attachments, your own extra fields, the missed fill-up flag or equipment links on the LubeLogger server. LubeLogger clears every field an update leaves out, so Garage now sends them back unchanged.
* **Sync Restarting Mid-Run:** A LubeLogger sync no longer restarts every time it saves a record, which could also leave server records unlinked. Edits made during a sync are sent in one follow-up sync.
* **Wrong Record Links:** Two jobs logged at the same date and mileage (e.g. an oil change and a tire rotation) are no longer linked to each other's server record. Two vehicles of the same year, make and model with different VINs or plates are no longer merged.
* **Mods in LubeLogger:** A mod's title and description are now sent as LubeLogger's description and notes, instead of being joined as "Title - Description". Records sent by older versions are split back automatically, as are maintenance records saved by older versions as "Description (Task)".
* **EV Fuel Type:** New LubeLogger vehicles are created with fuel type Electric or Diesel based on the specs, so charging sessions are read as kWh.

## [1.4.2] - 2026-11-18

### Added
* **Simplified Chinese:** Garage is now available in Simplified Chinese (简体中文), including the F-Droid store listing. Pick it in Settings, during onboarding, or from Android's per-app language settings.
* **Chinese Yuan (CNY):** Added to the currency picker.

### Changed
* **Translated PDF Report:** The maintenance history PDF is now generated in your app language. Long labels no longer overlap: values follow the label, and table cells are shortened to fit their column.
* **Translated Maintenance Names:** Built-in task names (e.g. oil change, tire rotation) and the preset schedule templates, with their titles, descriptions and notes, now show in your language in the timeline, suggestions, templates, notifications and the home-screen widget. They're still stored in English, so schedules and LubeLogger sync are unaffected.
* **Translated OBD-II Scanner:** Connection progress and errors, sensor/PID names, readiness monitors and module names are now translated. Trouble-code descriptions are still English.
* **Translated Messages:** Document renewal notifications, the trip-tracking notification, and VIN decoding, recall, backup, WebDAV and LubeLogger error messages now appear in your language, as does the LubeLogger duplicate-cleanup confirmation (with proper plural forms).

## [1.4.1] - 2026-11-17

### Fixed
* **Spec Weights in Your Units:** Curb weight, GVWR, GCWR and towing capacities entered as plain numbers now show and edit in kg for metric/UK users and lbs for imperial users, instead of always "lbs". GVWR now gets a unit too. Values that already include a unit (e.g. NHTSA's "4480 lbs") are shown as stored.
* **Motorcycle Displacement in cc:** Motorcycle specs show and edit engine displacement in cc (e.g. "452 cc" instead of "0.452 L"). It's still stored in litres, so parts estimates are unchanged.
* **Comma Decimals in Specs:** Spec values typed with a comma decimal separator (e.g. "1,6") are now recognized as numbers and get their unit.

## [1.4.0] - 2026-11-14

### Added
* **Fuel Grade:** Fill-ups can record the fuel grade: Regular, Mid-grade, Premium, Diesel, E85, or your own text (e.g. "98 RON", "E10"). The last grade you used is pre-selected, and LubeLogger syncs keep the grade you entered locally (DB v34 → v35).
* **Translated Store Listing:** The F-Droid title and descriptions are now available in all 10 supported languages, and the English description lists the app's full feature set.

### Changed
* **Compact Mod Cards:** Mod photos now show as a small thumbnail (with a "+N" badge for extra photos) instead of a large banner, so more mods fit on screen.
* **Precise Location for GPS Trips:** If only approximate location is allowed, Garage now explains that GPS trips need precise location instead of starting a trip that can't track.

### Fixed
* **Registration & Insurance Data Loss:** Opening the Registration & Insurance editor before your saved details had loaded could show an empty form, and saving it erased the stored documents. The editor now waits for your data to load, and keeps your edits when you rotate the screen.
* **Safer Backups:** Backups are taken from a consistent database snapshot, so they can no longer be corrupted when the app writes data during a backup. A failed restore is rolled back to your previous data and asks you to restart the app.
* **WebDAV Auto-Backup Retries:** When sync isn't set up or the server rejects your credentials, the daily backup no longer retries over and over. Network and server errors are still retried.
* **EV Detection:** Vehicles like Chevrolet models or the Range Rover Evoque are no longer mistaken for EVs or plug-in hybrids. Opening the fuel log from a widget or tile now opens the correct fuel or charging form.
* **No-Browser Crashes:** Opening links (license, recalls, support, settings) no longer crashes when no web browser is installed.
* **Widget Deep Links:** Rotating the screen or changing the theme no longer re-runs the widget or notification action that opened the app.
* **Document Reminders:** Turning off document reminders now also clears expiry notifications that are already showing.
* **GPS Trip Service:** A trip that fails to start no longer leaves a broken tracking notification, and stale pause/resume actions no longer fake an active trip.
* **OBD-II Parsing:** A truncated multi-frame response from the adapter no longer fails the whole read.

## [1.3.9] - 2026-11-10

### Added
* **Android 13 Support:** Garage now installs on Android 13 (API 33) as well as Android 14 and newer. The Quick Settings tiles use the launch method each version supports.
* **More Brand Emblems:** Alfa Romeo, Jaguar and Land Rover vehicles now show their logos (the artwork was bundled but never connected).

### Changed
* **Privacy: No Google Cloud Backup:** Garage data is no longer uploaded to Google's Android backup. Use the built-in local backup or WebDAV sync instead. Direct phone-to-phone transfers still copy your data, but saved WebDAV and LubeLogger passwords must be re-entered afterwards.
* **HTTPS for NHTSA:** VIN decoding and recall lookups can only use HTTPS. Plain HTTP stays available for self-hosted LubeLogger/WebDAV servers.
* **Leaner App:** Removed the AppCompat and Material Components libraries (the VIN scanner now uses plain Android views), shared one HTTP client across all network features, and updated libraries (OkHttp 5, AndroidX Core, DataStore, Room, WorkManager, Compose, and others).
* **Full Translations:** Roughly 600 pieces of on-screen text that were hard-coded in English are now translated into all 10 supported languages (English, German, French, Spanish, Italian, Portuguese, Dutch, Polish, Russian, Turkish). This covers Settings, Add/Edit Vehicle, Documents, Fuel & Charging (including trend charts), Mods, Parts, the Maintenance timeline, filters, schedule and templates, Cost of Ownership, Trips, Knowledge, Recalls, the Dashboard, home-screen widgets, dialogs, toasts and accessibility labels.
* **Translated Labels:** Vehicle types, drivetrain, maintenance and mod categories, charger types, trip categories, accent colors, theme and unit choices now show in your language (saved data is unchanged). Currency names use the system's localized names, and counts such as "1 day / 5 days" use proper plural forms (including Polish and Russian).
* **Localized Dates:** Dates follow your language's format (e.g. "10.11.2026" in German, "10 нояб. 2026 г." in Russian) instead of always using the US "Nov 10, 2026" order. The "since last full tank" fuel badge is translated too.
* **German Tone:** All German text now consistently uses the formal "Sie", matching the onboarding screens.
* **Translations (earlier):** Added missing "Knowledge" and "Trips" tab names in all languages and the missing French onboarding text.

### Fixed
* **EV Charging Form Crash:** Opening the charging form no longer crashes in English, French, Spanish, Portuguese, Italian, Russian and Turkish (a stray `%` in the "Est. Range @ 100% SoC" label).
* **Startup Hang:** App start no longer blocks on reading cloud-backup settings.
* **Credential Restore Crash:** If saved WebDAV/LubeLogger credentials can't be decrypted (for example after restoring from an old backup), they're reset instead of crashing the app.

## [1.3.8] - 2026-11-08

### Added
* **Editable Vehicle Specs:** An Edit button on the Specs tab lets you correct any VIN-decoded spec (blank hides it) and add your own name/value rows, e.g. for vehicles the NHTSA decoder only partially covers (DB v32 → v33).

### Fixed
* **Recall Check HTTP 400:** NHTSA answers "no recalls for this year/make/model" (including makes it doesn't know, such as many non-US motorcycles) with HTTP 400. This is now shown as "no open recalls" instead of an error, and network/server failures get readable messages.
* **Recall Error Flicker:** Pressing Retry no longer flashes the error message away before it can be read.
* **Kilometer Round-Trips:** Distances are stored as fractional miles, so km values no longer come back ±1 km (DB v33 → v34). LubeLogger sync and deferred-maintenance reminders convert units correctly.
* **Tire Pressure & Wiper Units:** The Parts edit screen now shows and saves values in your unit (bar/PSI, mm/in), matching the Parts list.
* **GPS Trip Drift:** Trip logging ignores inaccurate or stale GPS fixes and jitter, saves the trip on Stop & Save (including from the notification), and shows distance in your configured unit.
* **Tab Lists Scroll Position:** Lists jump back to the top when a new entry is added, instead of hiding it above the viewport.

## [1.3.7] - 2026-11-04

### Added
* **Updated Document Management:** Track custom vehicle documents, receipts, certificates, and files with dedicated document storage and management UI.
* **Foreground Trip Tracking Service:** Dedicated background service for real-time trip and mileage tracking.
* **Advanced Timeline Filtering:** Interactive timeline filter bar and category chips for filtering maintenance records and vehicle events.
* **Customizable Vehicle Tabs & Smart Alerts:** Personalized vehicle tab configuration and dynamic tab notification badges.
* **Database Migrations (Schemas 30-32):** Room database schema updates supporting custom documents and enhanced trip records.
* **Expanded Test Suite:** Comprehensive unit test coverage for document expiration engines, trip repositories, and timeline filters.
* **GPS trip logging:** App can now log expensable trips with GPS enabled.
* **Enhanced onboarding:** App now features a better onboarding workflow.

## [1.3.6] - 2026-10-26

### Added
* **Trip & Mileage Tracking:** Log vehicle trips, record business vs. personal mileage, start/end odometers, trip categories, and expense tags.
* **Vehicle Knowledge Base & Torque Specs Directory:** Built-in factory torque specification catalog, custom vehicle notes, technical cheat sheets, and component torque lookup.
* **Redesigned Modular Settings & Accent Themes:** Overhauled Settings interface with sub-screens (Appearance, Backup, Reminders) and customizable vehicle color theme palettes.
* **Motorcycle & Powersports Brand Emblems:** Added vector emblems for Harley-Davidson, Honda Motorcycle, Kawasaki, Piaggio, Triumph, and Yamaha.
* **Expanded Test Suite:** Unit test coverage for `MaintenanceScheduleEngineTest`, `StartupViewModelTest`, `DashboardViewModelTest`, `VehicleDetailViewModelTest`, `SettingsViewModelTest`, and `MainViewModelTest`.

## [1.3.5] - 2026-10-10

### Added
* **Vehicle Manufacturer Brand Emblems:** Added vector brand logos for over 60 vehicle makes (Ford, Toyota, Honda, BMW, Mercedes, Porsche, Chevrolet, Audi, Tesla, Volvo, etc.) displayed on vehicle dashboard cards and creation screens.
* **LubeLogger Vehicle Details & Gas DTO Sync:** Expanded LubeLogger DTO mapper for full vehicle metadata and fuel log synchronization.

## [1.3.4] - 2026-10-09

### Added
* **Number & Currency Formatting Refinements:** Improved number and financial formatting utilities (`NumberFormatting`, `UnitConverter`) across odometer updates, fuel logs, modification details, and vehicle registration screens.
* **LubeLogger DTO & Mapping Enhancements:** Refined LubeLogger vehicle and gas record DTO mapping for robust cloud synchronization.
* **Expanded Test Suite:** Updated `NumberFormattingTest` and `LubeLoggerMapperTest` unit test suites.

## [1.3.3] - 2026-10-08

### Added
* **Parts Directory & Estimator Localization:** Fully localized vehicle parts catalog, parts cost estimator, parts details, and vehicle specs screens across all supported languages.
* **Unit Converter Refinements:** Enhanced unit conversion formatting and localized labels for distance, volume, and fuel efficiency metrics.
* **Comprehensive ViewModel Test Suite:** Expanded unit test coverage across `AddEditVehicleViewModelTest`, `VehicleDetailViewModelTest`, `RegistrationInsuranceViewModelTest`, `MaintenanceExportViewModelTest`, `UnitConverterTest`, and `DashboardViewModelTest`.

## [1.3.2] - 2026-10-08

### Added
* **Comprehensive String Localization:** Expanded localized string translations across German, Spanish, French, Italian, Dutch, Polish, Portuguese, Russian, and Turkish.
* **Localized Maintenance Task Formatter (`TaskNameFormatter`):** Dynamic localization for default maintenance tasks and suggestion labels across timeline, vehicle tabs, cost analytics, and maintenance templates.

## [1.3.1] - 2026-10-07

### Added
* **Multi-Language Localization Support:** Added full internationalization and native translations for German (`de`), Spanish (`es`), French (`fr`), Italian (`it`), Dutch (`nl`), Polish (`pl`), Portuguese (`pt`), Russian (`ru`), and Turkish (`tr`).
* **Per-App Language Preferences:** Integrated `locales_config.xml` support allowing users to select their preferred language directly in system or in-app settings.

## [1.3.0] - 2026-10-07

### Added
* **Enhanced Background Sync & State Management:** Refined LubeLogger background sync worker, credentials manager, and ViewModel state synchronization across fuel, timeline, and suggestions screens.
* **OBD2 Telemetry & Scanner Refinements:** Improved live diagnostic scanner stability, OBD2 reading state flows, and unit test coverage.
* **Expanded Unit Test Suite:** Updated test suites for `ObdViewModelTest` and `LubeLoggerMapperTest`.

## [1.2.9] - 2026-10-05

### Added
* **Enhanced LubeLogger Integration & Bidirectional Sync:** Full synchronization support for service logs, repairs, upgrades, fuel records, and EV charging sessions with self-hosted LubeLogger instances.
* **LubeLogger Duplicate Resolver:** Dedicated screen and ViewModel for detecting, reviewing, and resolving duplicate records between local storage and LubeLogger.
* **LubeLogger Pending Deletion Tracking:** Local pending delete queue to safely propagate record deletions across sync cycles.
* **Database Migration (Schema 25):** Room database updates for LubeLogger sync status metadata and pending delete tracking entities.
* **Expanded Test Suite:** Unit test coverage for `LubeLoggerRecordSyncTest`, `LubeLoggerDuplicatesViewModelTest`, and updated sync ViewModels.

## [1.2.8] - 2026-10-05

### Added
* **LubeLogger Self-Hosted Sync:** Sync vehicle service logs and fuel fill-up records directly with your self-hosted LubeLogger instance.
* **Interactive Fuel Trend Analytics:** Added interactive fuel economy trend charts, cost breakdown graphs, and efficiency analytics across US/UK MPG, L/100km, and km/L.
* **Expanded OBD2 Diagnostics & DTC Lookup:** Upgraded OBD2 Bluetooth/Wi-Fi diagnostic scanner with full Freeze Frame decoding, comprehensive offline DTC trouble code definitions, live PID readings, and adapter device selection.
* **F-Droid Store Screenshots:** Updated high-resolution store screenshots for F-Droid listings in Fastlane metadata.

### Changed
* **F-Droid Reproducible Build Compliance:** Disabled VCS info in Gradle release builds to ensure deterministic, reproducible APK generation for F-Droid.
* **Expanded Test Suite:** Added unit test coverage for `ObdScannerContentTest`, `LubeLoggerMapperTest`, `TrendStatsTest`, `FuelTrendsTest`, and `ObdViewModelTest`.

## [1.2.6] - 2026-09-29

### Added
* **Engine & Cabin Air Filter Tracking:** Added dedicated specification fields and parts directory support for engine air filter and cabin air filter part numbers.
* **OBD2 Odometer Logging:** Automatically records vehicle odometer readings from OBD2 Bluetooth diagnostic scans directly to the vehicle timeline.
* **Database Migration (Schema 23):** Room database schema update adding engine and cabin filter fields to vehicle parts info.

## [1.2.5] - 2026-09-29

### Added
* **OBD2 Bluetooth Diagnostics:** Added live diagnostic scanner support for reading vehicle engine telemetry (RPM, speed, coolant temperature, fuel level, VIN) and scanning diagnostic trouble codes (DTCs) via Bluetooth OBD2 adapters.
* **Recall Campaign Status Tracking:** Track and persist individual recall campaign resolution statuses per vehicle (Open, Serviced/Completed, Does Not Affect Vehicle).
* **Database Migration (Schema 22):** Room database migration adding `recall_campaign_states` entity for recall status tracking.
* **Expanded Test Suite:** Unit test coverage for `ObdParserTest` and `RecallStateRepository`.

## [1.2.4] - 2026-09-29

### Added
* **Initial Mileage & New Vehicle Tracking:** Added support for recording a vehicle's initial mileage and whether it was purchased new.
* **Dashboard Preferences:** Added customizable dashboard settings to toggle the visibility of the Fuel Trend Graph and Fleet Overview sections.

## [1.2.3] - 2026-09-19

### Added
* **EV Charging Logging & Cost Calculator:** Added full support for electric vehicle charging sessions, energy tracking (kWh), charge rates, and cost estimations.
* **VIN Camera Barcode Scanner:** Added integrated camera barcode scanner for quick VIN scanning when adding vehicles.
* **Document Expiration Alerts:** Added registration and insurance document expiration tracking with proactive reminder notifications.
* **Home Screen Quick Action Widgets & Shortcuts:** Added new Glance widgets for logging fuel and updating vehicle odometers, plus launcher app shortcuts.
* **Database Migrations (Schemas 17-19):** Schema updates supporting EV charging records, document tracking, and custom rules.
* **Expanded Test Coverage:** Added unit test suites for charging calculations, document expiration logic, export utilities, and dashboard views.

## [1.2.2] - 2026-09-19

### Added
* **Updated Build & Dependency Settings:** Updated dependencies and resolved F-Droid build configuration compliance checks.

## [1.2.1] - 2026-09-19

### Added
* **Cost of Ownership Analytics:** Overhauled cost analytics screen with detailed expense breakdown charts and category filtering.
* **Expanded Test Coverage:** Added comprehensive unit tests for `CostOfOwnershipViewModelTest` and `MaintenanceScheduleEngineTest`.

### Changed
* **Maintenance Schedule Engine:** Refined suggestion logic and interval calculation thresholds.
* **Parts Estimator UI:** Improved parts estimation layout and calculations.

## [1.2.0] - 2026-09-19

### Added
* **Enhanced Vehicle Modifications & Upgrades:** Overhauled modification logging with expanded category selection, filtering, detailed cost/part stats, and custom modification entries.
* **Custom Scrollbar Component:** Added smooth custom-styled scrollbars across major screens for enhanced navigation.
* **Database Migrations (Schemas 13-16):** Database schema updates for vehicle specifications, modification fields, and reminder data handling.
* **Expanded Test Suite:** Added unit test coverage for `NumberFormattingTest`, `AddEditVehicleViewModelTest`, and `ModsViewModelTest`.

### Changed
* **Integrated Reminders System:** Streamlined maintenance reminder logic directly into the schedule engine and notification workers.
* **UI & Widget Refinements:** Enhanced vehicle cards, fuel fill-up logs, maintenance suggestions screen, and home screen Glance app widget.

## [1.1.9] - 2026-09-12

### Added
* **Privacy Policy (`PRIVACY.md`):** Added a dedicated offline-first Privacy Policy document outlining local-only data storage and zero-telemetry practices.
* **F-Droid Release Assets:** Added high-resolution store screenshots and F-Droid compliant metadata.

### Changed
* **Help & FAQ Link:** Updated Settings screen Help/FAQ entry to point directly to GitHub Discussions for community support.
* **Repository Cleanups:** Updated `.gitignore` rules to exclude release APK outputs and temporary build artifacts.

## [1.1.8] - 2026-09-12

### Added
* **Fleet Summary Header:** Added an aggregate fleet overview header on the Dashboard screen displaying total vehicles, active reminder alerts, overall fuel efficiency, and fleet health metrics.
* **Maintenance Schedule Templates:** Added preset maintenance schedule templates (Standard, Severe Service, High Mileage) with a 1-click apply bottom sheet.
* **FileProvider Support for Media Sharing:** Added `file_paths.xml` FileProvider configuration for secure cross-app photo and document sharing.
* **Database Migration Schema 12:** Room database migration supporting template metadata and service record attachments.

### Changed
* **Dashboard & Timeline UI:** Refined vehicle cards, service logging flow, and timeline rendering.

## [1.1.7] - 2026-09-12

### Added
* **Vehicle Modifications & Upgrades Tracking:** Track aftermarket parts, performance modifications, tuning, installation dates, costs, and categorizations.
* **Vehicle Registration & Insurance Management:** Manage registration renewal dates, insurance policy details, provider information, policy expiration reminders, and premium costs.
* **Tabbed Vehicle Interface:** Re-architected vehicle detail view with intuitive tabs for Specs, Maintenance, Fuel, Mods, and Registration/Insurance.
* **Support Open Source Dialog:** Added "Buy Me a Coffee" support dialog in Settings for optional developer appreciation.
* **Database Migration Schemas (9, 10, 11):** Room database updates supporting modification logs, registration details, and policy tracking.
* **Expanded Test Suite:** Added unit test coverage for `ModsViewModelTest`, `RegistrationInsuranceViewModelTest`, `DateFormattingTest`, and `MainViewModelTest`.

### Changed
* **Cost Analytics Integration:** Integrated modification and insurance expense metrics into the overall cost of ownership calculations.

## [1.1.6] - 2026-09-12

### Added
* **Expanded Vehicle Specifications (Database Schema 8):** Added support for extended technical specs including engine displacement, cylinder count, drive type, transmission type, fuel type details, GVWR, and manufacturer info.
* **Enhanced NHTSA VIN Decoding:** Improved automated specs extraction from NHTSA API responses.
* **Comprehensive Test Suite Expansion:** Added unit test coverage for `VehicleRepositoryTest`, `VehicleDetailViewModelTest`, `ReminderCheckWorkerTest`, and `MaintenanceScheduleEngineTest`.

### Changed
* **Maintenance Schedule & Reminders Engine:** Refined reminder check worker algorithms and notification dispatch logic.

## [1.1.5] - 2026-09-12

### Added
* **Multi-Currency Support:** Added currency selector dialog allowing users to choose their preferred currency (USD, EUR, GBP, CAD, AUD, JPY, etc.) across financial screens and cost tracking metrics.
* **100% FOSS Distribution:** Consolidated application structure to be strictly open-source (FOSS) for stores like F-Droid, removing proprietary Google Play dependencies and ad SDKs.
* **Expanded Unit Tests:** Added unit test coverage for unit converters, cost calculation ViewModels, and notification scheduling.

### Changed
* **Unit Converter:** Refactored unit conversions and formatting utilities for enhanced accuracy across distance and volume metrics.

## [1.1.4] - 2026-09-11

### Added
* **Product Flavor Dimensions (`foss` & `play`):** Introduced build flavors to support both open-source F-Droid builds and Google Play builds.
* **Fastlane Automation:** Added Fastlane configuration for automated app deployments and release management.
* **Fuel Economy Tests:** Added comprehensive unit test coverage for fuel economy calculations and widget UI updates.

### Changed
* **Modularized VIN Scanning:** Separated CameraX and ML Kit VIN scanning into the Play distribution flavor.

## [1.1.3] - 2026-09-08

### Added
* **Automated Local Backups:** Scheduled automatic local database and media backups with configurable retention policies and automatic cleanup.
* **WebDAV Backup Schedules:** Configurable auto-backup intervals (daily, weekly, monthly) for WebDAV cloud sync in Settings.
* **Widget Auto-Refresher:** Real-time home screen Glance widget updates whenever vehicles, service records, or fuel logs change.
* **Expanded Test Suite:** Added unit tests for DashboardViewModel, SettingsViewModel, CostOfOwnershipViewModel, and StartupViewModel.

### Changed
* **Backup Repository Improvements:** Enhanced backup ZIP archiving and restore validation logic for local and cloud operations.

## [1.1.2] - 2026-09-08

### Added
* **Notification Permission Management:** Added notification permission status indicators and direct system settings launcher in the Settings screen.
* **Send Test Notification:** Added a "Send Test Notification" feature in Settings to verify push notification delivery and channel setup.

### Changed
* **Lifecycle State Sync:** Automatically refreshes notification permission status when returning to the Settings screen.

## [1.1.1] - 2026-09-08

### Added
* **Report a Bug & Feedback Popup:** Updated Settings menu option with an interactive popup dialog linking directly to GitHub Issues and GitHub Discussions.
* **Benchmark Build Variant:** Added a `benchmark` build configuration with R8 optimizations enabled for realistic performance evaluation.

### Changed
* **Image Processing & Performance:** Integrated `androidx.exifinterface` to downsample vehicle photos on ingest while preserving EXIF orientation, eliminating scroll and navigation jank.
* **Photo Deletion Safety:** Deferred deletion of replaced vehicle photos until changes are explicitly saved, preventing accidental photo loss if editing is canceled.

## [1.1.0] - 2026-09-08

### Added
* **Fuel Tracking & Economy Analytics:** Log fuel fill-ups and track fuel efficiency with automatic calculations in MPG, L/100km, or km/L.
* **Cost of Ownership Dashboard:** Detailed cost analysis and financial breakdown comparing maintenance vs. fuel expenses over time and per distance.
* **NHTSA Safety Recalls Integration:** Real-time lookup of active manufacturer safety recalls by VIN, make, model, and year.
* **Vehicle Parts Catalog & Estimator:** Track replacement part numbers (filters, spark plugs, fluids, tire sizes) and estimate servicing costs.
* **PDF Maintenance Report Export:** Export complete service history and maintenance logs to clean, shareable PDF documents.
* **Home Screen App Widget:** Android Glance home screen widget displaying vehicle status and maintenance reminders with quick-log shortcuts.
* **WebDAV Cloud Backup & Sync:** Automated and manual cloud backups via WebDAV with encrypted credential storage.
* **Custom Maintenance Rules:** Personalized maintenance interval rules and thresholds per vehicle.
* **License:** Added formal MIT License.

### Changed
* **App Icon:** Added dedicated launcher icon branding.
* **Maintenance Schedule Engine:** Enhanced rules engine with improved interval algorithms and custom user rule mapping.
* **Documentation & README:** Completely revamped project documentation and GitHub repository overview.

## [1.0.1] - 2024-05-22

### Changed
* Bumped version from 1.0 to 1.0.1.

## [1.0.0] - 2024-05-22

### Added
* Initial release of the Garage application.
* Support for vehicle profile creation and management.
* VIN scanning functionality using CameraX.
* Maintenance history tracking and timeline view.
* Automated maintenance reminders via WorkManager.
* Local data persistence using Room.
* Data backup and restoration capabilities.
* Dashboard for overview of all managed vehicles.
