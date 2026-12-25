package com.fearmikey.garage.ui.fuel

import com.fearmikey.garage.data.local.entity.ChargingRecord
import com.fearmikey.garage.data.local.entity.FuelRecord
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.decimalInputText
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * One odometer reading the app knows about for a vehicle: the same maintenance, fuel, and charging
 * records that make up its "last odometer" (see MaintenanceDao.getLatestMileageForVehicle).
 * The record id matching its source ([fuelRecordId], [maintenanceRecordId] or [chargingRecordId])
 * is set so the record being edited can be left out.
 */
data class OdometerReading(
    val date: Long,
    /** Canonical miles, as stored in the database. */
    val mileage: Double,
    val fuelRecordId: Long? = null,
    val maintenanceRecordId: Long? = null,
    val chargingRecordId: Long? = null,
) {
    /** True when both readings come from the same stored record (never for unsaved ones). */
    fun isSameRecord(other: OdometerReading?): Boolean = other != null && (
        (fuelRecordId != null && fuelRecordId == other.fuelRecordId) ||
            (maintenanceRecordId != null && maintenanceRecordId == other.maintenanceRecordId) ||
            (chargingRecordId != null && chargingRecordId == other.chargingRecordId)
        )

    companion object {
        /** Every reading in the maintenance, fuel, and charging logs, tagged with its record id. */
        fun fromRecords(
            maintenance: List<MaintenanceRecord>,
            fuel: List<FuelRecord>,
            charging: List<ChargingRecord>,
        ): List<OdometerReading> =
            maintenance.map { OdometerReading(it.date, it.mileage, maintenanceRecordId = it.id) } +
                fuel.map { OdometerReading(it.date, it.mileage, fuelRecordId = it.id) } +
                charging.map { OdometerReading(it.date, it.mileage, chargingRecordId = it.id) }
    }
}

/**
 * The odometer reading a trip distance is added to when logging a fill-up by distance (issue #57).
 *
 * - New fill-up ([editing] null): the highest reading dated on or before [date]'s day, which for
 *   a fill-up dated today is the vehicle's last odometer reading.
 * - Editing [editing]: the highest reading dated before [date]'s day, plus readings on that same day
 *   that are lower than the record's own odometer (same-day readings carry no time of day, so the
 *   odometer decides their order). The record itself is never its own base.
 *
 * With no earlier reading, the vehicle's [initialMileage] (the odometer when it was added) is the
 * base, so the first fill-up can be logged by distance too. Null when neither exists.
 */
internal fun tripBaseMileage(
    readings: List<OdometerReading>,
    date: Long,
    editing: OdometerReading? = null,
    zone: ZoneId = ZoneId.systemDefault(),
    initialMileage: Double? = null,
): Double? {
    val day = date.toLocalDate(zone)
    val earlier = readings
        .asSequence()
        .filter { (editing == null) || (editing.fuelRecordId == null) || (it.fuelRecordId != editing.fuelRecordId) }
        .filter { reading ->
            val readingDay = reading.date.toLocalDate(zone)
            when {
                readingDay.isBefore(day) -> true
                readingDay.isAfter(day) -> false
                editing == null -> true
                else -> reading.mileage < editing.mileage
            }
        }
        .filter { it.mileage > 0 }
        .maxOfOrNull { it.mileage }
    return earlier ?: initialMileage?.takeIf { it > 0 }
}

/**
 * The odometer (canonical miles) a trip distance produces: [baseMiles] plus the distance typed in the
 * user's unit, decimals included ("395.2", "395,2"). Null when either part is missing.
 */
internal fun tripResultMiles(baseMiles: Double?, tripDistance: String, unitSystem: UnitSystem): Double? {
    val distance = tripDistance.parseToDoubleOrNull()?.takeIf { it >= 0.0 } ?: return null
    if (baseMiles == null) return null
    return baseMiles + UnitConverter.canonicalMilesFromInput(distance, unitSystem)
}

/**
 * The distance field's text for a stored fill-up edited in trip mode: its odometer minus the base
 * reading in the user's unit, up to two decimals. Null when the record is below its base.
 */
internal fun tripDistanceInputText(
    recordMiles: Double,
    baseMiles: Double,
    unitSystem: UnitSystem,
    locale: Locale = Locale.getDefault(),
): String? {
    val miles = recordMiles - baseMiles
    if (miles < 0.0) return null
    val display = if (unitSystem == UnitSystem.METRIC) UnitConverter.milesToKm(miles) else miles
    return decimalInputText(Math.round(display * 100.0) / 100.0, locale)
}

private fun Long.toLocalDate(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
