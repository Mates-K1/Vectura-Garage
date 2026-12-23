package com.fearmikey.garage.ui.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The one delete waiting out its Undo window. Pure so the hand-off rules are unit-tested: a new
 * request hands back the previous item (it must be deleted for real right away), Undo drops the
 * item, and settling (snackbar timed out, screen left) hands it back for the real delete.
 */
class PendingDelete<T : Any> {
    var item: T? = null
        private set

    /** Starts the Undo window for [newItem]; returns the item that was still pending, to delete now. */
    fun request(newItem: T): T? {
        val previous = item
        item = newItem
        return previous
    }

    /** Undo: [target] stays. False when [target] is no longer the pending item. */
    fun undo(target: T): Boolean {
        if (item !== target) return false
        item = null
        return true
    }

    /** The Undo window ended for [target]: returns it for the real delete, or null if it's not pending. */
    fun settle(target: T): T? {
        if (item !== target) return null
        item = null
        return target
    }

    /** Leaving the screen: returns whatever is pending, for the real delete. */
    fun settleAll(): T? {
        val pending = item
        item = null
        return pending
    }
}

/**
 * Deletes with Undo: [request] hides the item at once (filter it out with [pending]), shows a
 * snackbar with Undo, and only calls the real delete when the snackbar goes away without Undo, a
 * second delete starts, or the screen is left. Nothing is re-inserted, so attachments, sync and
 * LubeLogger see exactly one delete or none.
 */
class UndoableDeleteController<T : Any> internal constructor(
    private val scope: CoroutineScope,
    private val snackbarHostState: SnackbarHostState,
    private val onDelete: State<(T) -> Unit>,
) {
    private val state = PendingDelete<T>()
    private var job: Job? = null

    /** The item waiting for its Undo window, hidden from the list meanwhile. */
    var pending by mutableStateOf<T?>(null)
        private set

    fun request(item: T, message: String, undoLabel: String) {
        state.request(item)?.let { onDelete.value(it) }
        pending = item
        job?.cancel()
        job = scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                if (state.undo(item)) pending = null
            } else {
                state.settle(item)?.let {
                    pending = null
                    onDelete.value(it)
                }
            }
        }
    }

    internal fun settleAll() {
        state.settleAll()?.let { onDelete.value(it) }
        pending = null
    }
}

@Composable
fun <T : Any> rememberUndoableDelete(
    snackbarHostState: SnackbarHostState,
    onDelete: (T) -> Unit,
): UndoableDeleteController<T> {
    val scope = rememberCoroutineScope()
    val currentOnDelete = rememberUpdatedState(onDelete)
    val controller = remember(snackbarHostState) {
        UndoableDeleteController(scope, snackbarHostState, currentOnDelete)
    }
    // Leaving the screen (tab switch, back) ends the Undo window: delete for real.
    DisposableEffect(controller) {
        onDispose { controller.settleAll() }
    }
    return controller
}
