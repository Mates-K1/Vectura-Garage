package com.fearmikey.garage.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.width

/**
 * Quick actions widget: log fuel, update the odometer or log service. Icon + label side by side
 * when there's room, icon over a one-word label on medium rows (3x1), icons only when tiny;
 * stacked vertically on tall narrow placements.
 */
class QuickActionsWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(57.dp, 180.dp),
            DpSize(110.dp, 50.dp),
            // 3x1 on most phones: tall enough for icon-over-label buttons.
            DpSize(180.dp, 70.dp),
            DpSize(380.dp, 50.dp),
            DpSize(110.dp, 110.dp),
            DpSize(380.dp, 110.dp),
            DpSize(110.dp, 180.dp),
            DpSize(150.dp, 180.dp),
            DpSize(250.dp, 180.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideWidgetContent(context, id, ReminderScope.NONE, includeFuel = false) { snapshot ->
            QuickActionsWidgetContent(snapshot)
        }
    }
}

/** Width a row of three labeled buttons needs before the labels stop getting cut off. */
private val LABELED_ROW_WIDTH = 380.dp

@Composable
private fun QuickActionsWidgetContent(snapshot: WidgetSnapshot) {
    val size = LocalSize.current
    val vehicleId = snapshot.vehicle?.id
    val tier = widgetTier(size.width.value, size.height.value)

    when {
        tier == WidgetTier.TINY -> WidgetFrame(padding = 6.dp) {
            ActionColumn(vehicleId, labeled = false)
        }
        tier == WidgetTier.ROW -> WidgetFrame(padding = 6.dp, verticalAlignment = Alignment.CenterVertically) {
            ActionRow(vehicleId, labeled = size.width >= LABELED_ROW_WIDTH, stacked = canStackLabels(size.width.value, size.height.value))
        }
        else -> WidgetFrame(padding = 8.dp) {
            val vehicle = snapshot.vehicle
            if (vehicle != null) {
                WidgetHeader(title = vehicle.label, kind = WidgetKind.QUICK_ACTIONS, canSwitch = snapshot.canSwitchVehicle)
                Spacer(GlanceModifier.height(6.dp))
            }
            if ((tier == WidgetTier.FULL) && (size.width < LABELED_ROW_WIDTH)) {
                ActionColumn(vehicleId, labeled = size.width >= NARROW_WIDTH)
            } else {
                ActionRow(vehicleId, labeled = size.width >= LABELED_ROW_WIDTH, stacked = size.width >= STACKED_ROW_WIDTH)
            }
        }
    }
}

/** Narrowest row where three icon-over-label buttons still fit a one-word label. */
private val STACKED_ROW_WIDTH = 160.dp

/** Icon-over-label buttons need about 52 dp of button height (the frame pads 6 dp per side). */
internal fun canStackLabels(widthDp: Float, heightDp: Float): Boolean = (widthDp >= 160f) && (heightDp >= 64f)

@Composable
private fun ActionRow(vehicleId: Long?, labeled: Boolean, stacked: Boolean = false) {
    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        WidgetAction.entries.forEachIndexed { index, action ->
            if (index > 0) Spacer(GlanceModifier.width(if (labeled) 6.dp else 4.dp))
            WidgetActionButton(
                action = action,
                vehicleId = vehicleId,
                labeled = labeled,
                primary = index == 0,
                stacked = stacked,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun ActionColumn(vehicleId: Long?, labeled: Boolean) {
    Column(modifier = GlanceModifier.fillMaxSize()) {
        WidgetAction.entries.forEachIndexed { index, action ->
            if (index > 0) Spacer(GlanceModifier.height(6.dp))
            WidgetActionButton(
                action = action,
                vehicleId = vehicleId,
                labeled = labeled,
                primary = index == 0,
                modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
            )
        }
    }
}
