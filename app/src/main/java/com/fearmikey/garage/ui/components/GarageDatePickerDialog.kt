package com.fearmikey.garage.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Width of Material 3's date picker dialog: its calendar grid is laid out for exactly this. */
private const val DATE_PICKER_WIDTH_DP = 360f

/** Room kept free on each side of the dialog. */
private const val DATE_PICKER_SIDE_MARGIN_DP = 12f

/**
 * How much to shrink the date picker so its fixed 360 dp width fits a window [windowWidthDp] wide
 * (1 = no change). With "Display size" set larger the window is narrower than 360 dp and Material's
 * own dialog ran off the right edge, cutting off Saturday and the OK button.
 */
internal fun datePickerScale(windowWidthDp: Float): Float {
    val available = windowWidthDp - (2 * DATE_PICKER_SIDE_MARGIN_DP)
    return (available / DATE_PICKER_WIDTH_DP).coerceIn(0.5f, 1f)
}

/**
 * Drop-in replacement for Material 3's `DatePickerDialog` that always fits on screen: on narrow
 * windows (large display size) it scales the whole picker down instead of clipping it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GarageDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val windowWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp().value }
    val scale = datePickerScale(windowWidthDp)
    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier.wrapContentHeight(),
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Inside the dialog window: shrink dp (and with it text) so the 360 dp layout fits.
        val fitted = Density(density = density.density * scale, fontScale = density.fontScale)
        CompositionLocalProvider(LocalDensity provides fitted) {
            Surface(
                modifier = Modifier
                    .requiredWidth(DATE_PICKER_WIDTH_DP.dp)
                    .heightIn(max = 568.dp),
                shape = DatePickerDefaults.shape,
                color = DatePickerDefaults.colors().containerColor,
                tonalElevation = DatePickerDefaults.TonalElevation,
            ) {
                Column(verticalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f, fill = false)) { content() }
                    Box(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(start = 12.dp, end = 6.dp, bottom = 8.dp),
                    ) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.primary) {
                            ProvideTextStyle(MaterialTheme.typography.labelLarge) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                    dismissButton?.invoke()
                                    confirmButton()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
