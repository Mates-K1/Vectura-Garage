package com.fearmikey.garage.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R

/**
 * Sheet state for an add/edit form sheet that must not lose typed changes silently: a tap on the
 * scrim or a swipe down only close it while [isDirty] is false; otherwise [onDismissBlocked] runs
 * (show [DiscardChangesDialog]) and the sheet stays open. Back needs [discardGuardSheetProperties]
 * plus [DiscardGuardBackHandler] too. Saving closes the sheet by removing it from composition,
 * which this doesn't block.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberDiscardGuardedSheetState(
    isDirty: () -> Boolean,
    onDismissBlocked: () -> Unit,
): SheetState {
    val currentIsDirty by rememberUpdatedState(isDirty)
    val currentOnBlocked by rememberUpdatedState(onDismissBlocked)
    return rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && currentIsDirty()) {
                currentOnBlocked()
                false
            } else {
                true
            }
        },
    )
}

/**
 * Sheet properties for a guarded form: while [isDirty], Back no longer closes the sheet on its own
 * (Material's sheet hides on Back without asking its state), so [DiscardGuardBackHandler] can ask.
 */
@OptIn(ExperimentalMaterial3Api::class)
fun discardGuardSheetProperties(isDirty: Boolean): ModalBottomSheetProperties =
    ModalBottomSheetProperties(shouldDismissOnBackPress = !isDirty)

/** Put inside a guarded sheet's content: Back with unsaved edits runs [onBlocked] (show the dialog). */
@Composable
fun DiscardGuardBackHandler(isDirty: Boolean, onBlocked: () -> Unit) {
    BackHandler(enabled = isDirty, onBack = onBlocked)
}

/** "Discard changes?" with Keep editing / Discard, for forms closed with unsaved edits. */
@Composable
fun DiscardChangesDialog(
    onKeepEditing: () -> Unit,
    onDiscard: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        title = { Text(stringResource(R.string.common_discard_changes_title)) },
        text = { Text(stringResource(R.string.common_discard_changes_message)) },
        confirmButton = {
            TextButton(
                onClick = onDiscard,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.common_discard))
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) {
                Text(stringResource(R.string.common_keep_editing))
            }
        },
    )
}
