package com.fearmikey.garage.autotrip

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fearmikey.garage.MainActivity
import com.fearmikey.garage.R
import com.fearmikey.garage.notification.POST_NOTIFICATIONS_PERMISSION
import com.fearmikey.garage.service.TripTrackingService

/**
 * The "Start trip?" notification shown when the car connects but Android won't let the trip start
 * on its own (no "all the time" location). Tapping Start counts as the user starting it, which
 * Android allows from a notification.
 */
object AutoTripNotifications {

    const val CHANNEL_ID = "trip_auto_channel"
    private const val ASK_NOTIFICATION_ID = 1002

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.autotrip_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.autotrip_channel_description)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun showAsk(context: Context, vehicleId: Long, address: String, vehicleName: String, deviceName: String) {
        // ContextCompat answers "notifications enabled" on Android 10-12 (see NotificationPermission.kt).
        if (ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS_PERMISSION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        val start = Intent(context, TripTrackingService::class.java)
            .setAction(TripTrackingService.ACTION_START)
            .putExtra(TripTrackingService.EXTRA_VEHICLE_ID, vehicleId)
            .putExtra(TripTrackingService.EXTRA_AUTO_ADDRESS, address)
            .putExtra(TripTrackingService.EXTRA_AUTO_DEVICE_NAME, deviceName)
        val startPending = PendingIntent.getForegroundService(
            context, REQUEST_START, start, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            Intent(context, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val text = context.getString(R.string.autotrip_ask_text, vehicleName.ifBlank { deviceName })
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shortcut_odometer)
            .setContentTitle(context.getString(R.string.autotrip_ask_title, deviceName))
            .setContentText(text)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(text + "\n" + context.getString(R.string.autotrip_ask_hint)),
            )
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.autotrip_ask_start), startPending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ASK_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notifications were turned off in between; the settings card says so.
        }
    }

    fun dismissAsk(context: Context) {
        NotificationManagerCompat.from(context).cancel(ASK_NOTIFICATION_ID)
    }

    private const val REQUEST_START = 20
    private const val REQUEST_OPEN = 21
}
