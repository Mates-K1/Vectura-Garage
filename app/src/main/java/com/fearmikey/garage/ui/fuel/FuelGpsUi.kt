package com.fearmikey.garage.ui.fuel

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.R
import com.fearmikey.garage.data.fuel.GpsEconomyEntry
import com.fearmikey.garage.data.fuel.GpsInterval
import com.fearmikey.garage.data.fuel.GpsOdometerEstimate
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import java.util.Locale
import kotlin.math.abs

/** A trip/interval distance with one decimal in the user's unit, e.g. "294.0 mi" or "473.2 km". */
internal fun formatTripDistance(miles: Double, unitSystem: UnitSystem, locale: Locale = Locale.getDefault()): String {
    val value = if (unitSystem == UnitSystem.METRIC) UnitConverter.milesToKm(miles) else miles
    return String.format(locale, "%,.1f %s", value, unitSystem.distanceUnit)
}

/** Signed GPS-vs-odometer difference with one decimal, e.g. "-2.0%" or "+0.4%". */
internal fun formatGpsDifference(percent: Double, locale: Locale = Locale.getDefault()): String {
    // Avoid "-0.0%" for differences that round to zero.
    val rounded = Math.round(percent * 10.0) / 10.0
    return if (rounded == 0.0) String.format(locale, "%.1f%%", 0.0) else String.format(locale, "%+.1f%%", rounded)
}

/**
 * Issue #113: trip distance recorded between the previous fill-up and this one, next to the odometer
 * distance with the difference in %, and the GPS-based consumption when the segment is covered.
 * Shows nothing when no trip falls in the interval.
 */
@Composable
internal fun GpsDistanceInfo(
    interval: GpsInterval?,
    economy: GpsEconomyEntry?,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    if (interval == null || !interval.trips.isCovered) return
    val gpsText = formatTripDistance(interval.gpsMiles, unitSystem)
    val difference = interval.differencePercent
    Column(modifier = modifier.padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(14.dp).padding(end = 2.dp),
            )
            Text(
                text = if (difference != null) {
                    stringResource(
                        R.string.fuel_gps_vs_odometer,
                        gpsText,
                        formatTripDistance(interval.odometerMiles, unitSystem),
                        formatGpsDifference(difference),
                    )
                } else {
                    stringResource(R.string.fuel_gps_distance_only, gpsText)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (difference != null && abs(difference) >= LARGE_DIFFERENCE_PERCENT) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        val details = buildList {
            add(pluralStringResource(R.plurals.fuel_gps_trip_count, interval.trips.tripCount, interval.trips.tripCount))
            if (interval.trips.splitTripCount > 0) add(stringResource(R.string.fuel_gps_split_trip))
            if (difference != null && abs(difference) >= LARGE_DIFFERENCE_PERCENT) add(stringResource(R.string.fuel_gps_large_difference))
        }
        Text(
            text = details.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 18.dp),
        )
        economy?.let { entry ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.fuel_gps_economy, UnitConverter.formatFuelEconomy(entry.mpg, unitSystem)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** A difference this large (either way) usually means trips weren't recorded or a reading is off. */
internal const val LARGE_DIFFERENCE_PERCENT = 15.0

/** Odometer field hint: a blank odometer will be saved as this GPS estimate (issue #113 phase 2). */
@Composable
internal fun GpsEstimateHint(estimate: GpsOdometerEstimate, unitSystem: UnitSystem) {
    Text(
        stringResource(
            R.string.fuel_gps_estimate_hint_reading,
            UnitConverter.formatDistance(estimate.miles, unitSystem),
            UnitConverter.formatDistance(estimate.base.miles, unitSystem),
            formatTripDistance(estimate.trips.miles, unitSystem),
            pluralStringResource(R.plurals.fuel_gps_trip_count, estimate.trips.tripCount, estimate.trips.tripCount),
        ),
    )
}
