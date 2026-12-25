package com.fearmikey.garage.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.fearmikey.garage.MainActivity
import com.fearmikey.garage.R
import com.fearmikey.garage.autotrip.AutoTripPermissions
import com.fearmikey.garage.autotrip.TripStopConfirmActivity
import com.fearmikey.garage.data.trip.TripUnits
import com.fearmikey.garage.service.TripTrackingService
import com.fearmikey.garage.ui.util.UnitSystem

/**
 * Trip widget: the chosen vehicle and a Start / Stop button for GPS trip recording. While a trip
 * records it shows the live distance (the composition collects [TripTrackingService.tripState];
 * the service also pokes [TripWidgetUpdater] so a sleeping widget session wakes up).
 *
 * Start goes through [TripStartActivity] (permission and vehicle checks, then the service); Stop
 * opens the same "Stop and save this trip?" confirmation as the trip notification.
 */
class TripWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(57.dp, 57.dp),
            DpSize(57.dp, 120.dp),
            DpSize(110.dp, 50.dp),
            DpSize(250.dp, 50.dp),
            DpSize(110.dp, 110.dp),
            DpSize(250.dp, 110.dp),
            DpSize(110.dp, 180.dp),
            DpSize(250.dp, 180.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideWidgetContent(context, id, ReminderScope.NONE, includeFuel = false) { snapshot ->
            TripWidgetContent(snapshot)
        }
    }
}

/** Wakes placed Trip widgets when recording starts, stops or the distance moves on. */
object TripWidgetUpdater {
    private const val MIN_DISTANCE_INTERVAL_MILLIS = 10_000L

    @Volatile
    private var lastDistanceUpdate = 0L

    /** [force] for start / pause / stop; distance updates are throttled. */
    suspend fun update(context: Context, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastDistanceUpdate < MIN_DISTANCE_INTERVAL_MILLIS)) return
        lastDistanceUpdate = now
        runCatching { TripWidget().updateAll(context) }
    }
}

/** The trip line: "Recording · 2.4 mi" while recording, else whether a start can go ahead. */
internal fun tripWidgetDistance(meters: Double, unitSystem: UnitSystem): String =
    TripUnits.formatDistance(meters / METERS_PER_MILE, unitSystem)

private const val METERS_PER_MILE = 1609.344

private fun startIntent(context: Context, vehicleId: Long?): Intent =
    Intent(context, TripStartActivity::class.java).apply {
        vehicleId?.let { putExtra(MainActivity.EXTRA_VEHICLE_ID, it) }
    }

private fun stopIntent(context: Context): Intent =
    Intent(context, TripStopConfirmActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

@Composable
private fun TripWidgetContent(snapshot: WidgetSnapshot) {
    val context = LocalContext.current
    val size = LocalSize.current
    val trip by TripTrackingService.tripState.collectAsState()
    val active = trip as? TripTrackingService.TripState.Active

    if ((active == null) && (snapshot.vehicle == null)) {
        NoVehicleContent()
        return
    }

    // While recording, the widget follows the trip's vehicle, whatever this widget had chosen.
    val vehicleLabel = active?.vehicleId?.let { id -> snapshot.vehicles.find { it.id == id }?.label }
        ?: snapshot.vehicle?.label.orEmpty()
    val distance = active?.let { tripWidgetDistance(it.distanceMeters, snapshot.unitSystem) }
    val hasLocation = AutoTripPermissions.hasPreciseLocation(context)
    val status = when {
        active == null -> context.getString(if (hasLocation) R.string.widget_trip_ready else R.string.widget_trip_needs_location)
        active.isPaused -> context.getString(R.string.widget_trip_paused, distance)
        else -> context.getString(R.string.widget_trip_recording, distance)
    }
    val action: Action = if (active == null) {
        actionStartActivity(startIntent(context, snapshot.vehicle?.id))
    } else {
        actionStartActivity(stopIntent(context))
    }
    val recording = active != null
    val buttonIcon = if (recording) R.drawable.ic_widget_stop else R.drawable.ic_widget_play
    val buttonLabel = context.getString(if (recording) R.string.widget_trip_stop else R.string.widget_trip_start)
    val buttonBackground = if (recording) GlanceTheme.colors.error else GlanceTheme.colors.primary
    val buttonForeground = if (recording) GlanceTheme.colors.onError else GlanceTheme.colors.onPrimary

    when (widgetTier(size.width.value, size.height.value)) {
        WidgetTier.TINY -> WidgetFrame(onClick = action, padding = 4.dp, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                WidgetBadge(buttonIcon, buttonBackground, buttonForeground, size = 40.dp)
                Spacer(GlanceModifier.height(4.dp))
                Text(
                    text = distance ?: context.getString(R.string.widget_trip_start_short),
                    maxLines = 1,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        color = GlanceTheme.colors.onSurface,
                    ),
                )
            }
        }

        WidgetTier.ROW -> WidgetFrame(padding = 8.dp, verticalAlignment = Alignment.CenterVertically) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight().padding(start = 4.dp)) {
                    TripStatusText(status, recording, fontSize = 14)
                    WidgetSecondaryText(vehicleLabel)
                }
                Spacer(GlanceModifier.width(6.dp))
                PillButton(
                    icon = buttonIcon,
                    label = context.getString(if (recording) R.string.widget_trip_stop_short else R.string.widget_trip_start_short)
                        .takeIf { size.width >= 250.dp },
                    contentDescription = buttonLabel,
                    onClick = action,
                    background = buttonBackground,
                    foreground = buttonForeground,
                    modifier = GlanceModifier.height(40.dp).width(if (size.width >= 250.dp) 96.dp else 48.dp),
                )
            }
        }

        WidgetTier.COMPACT, WidgetTier.FULL -> WidgetFrame(padding = 10.dp) {
            WidgetHeader(
                title = vehicleLabel,
                kind = WidgetKind.TRIP,
                // The recording trip's vehicle can't change from here.
                canSwitch = snapshot.canSwitchVehicle && !recording,
            )
            Spacer(GlanceModifier.height(6.dp))
            TripStatusText(status, recording, fontSize = if (recording) 18 else 14)
            Spacer(GlanceModifier.defaultWeight())
            PillButton(
                icon = buttonIcon,
                label = buttonLabel.takeIf { size.width >= NARROW_WIDTH },
                contentDescription = buttonLabel,
                onClick = action,
                background = buttonBackground,
                foreground = buttonForeground,
                modifier = GlanceModifier.fillMaxWidth().height(40.dp),
            )
        }
    }
}

@Composable
private fun TripStatusText(text: String, recording: Boolean, fontSize: Int) {
    val color: ColorProvider = if (recording) GlanceTheme.colors.error else GlanceTheme.colors.onSurface
    Text(
        text = text,
        maxLines = 2,
        style = TextStyle(fontSize = fontSize.sp, fontWeight = FontWeight.Bold, color = color),
    )
}
