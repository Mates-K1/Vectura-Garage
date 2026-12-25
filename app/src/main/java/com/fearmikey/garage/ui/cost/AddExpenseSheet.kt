package com.fearmikey.garage.ui.cost

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.R
import com.fearmikey.garage.data.cost.ExpenseType
import com.fearmikey.garage.data.cost.OneOffExpenses
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.ui.components.DiscardChangesDialog
import com.fearmikey.garage.ui.components.DiscardGuardBackHandler
import com.fearmikey.garage.ui.components.GarageDatePickerDialog
import com.fearmikey.garage.ui.components.discardGuardSheetProperties
import com.fearmikey.garage.ui.components.rememberDiscardGuardedSheetState
import com.fearmikey.garage.ui.maintenance.ATTACHMENT_PICKER_TYPES
import com.fearmikey.garage.ui.maintenance.MaintenanceAttachmentsEditor
import com.fearmikey.garage.ui.util.fromUtcDatePickerMillis
import com.fearmikey.garage.ui.util.isUnchangedEdit
import com.fearmikey.garage.ui.util.labelRes
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.util.toMoneyInputText
import com.fearmikey.garage.ui.util.toUtcDatePickerMillis
import java.io.File

/** Amount text -> a positive amount, or null (blank, not a number, 0 or less). */
internal fun expenseAmountFromInput(text: String): Double? = text.parseToDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }

/**
 * Add / edit a one-off expense (DECISIONS D14): what it was for, date, amount, an optional note and
 * receipts. [initial] null = a new expense. Closing with unsaved changes asks first, like the other
 * forms; Save on an untouched edit just closes.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddExpenseSheet(
    vehicleId: Long,
    initial: MaintenanceRecord?,
    currencySymbol: String,
    receiptFileProvider: (String) -> File?,
    onDismiss: () -> Unit,
    onSave: (record: MaintenanceRecord, pickedFiles: List<Uri>, removedAttachments: List<MaintenanceAttachment>) -> Unit,
    onDelete: (MaintenanceRecord) -> Unit,
) {
    val initialType = initial?.let(OneOffExpenses::typeOf)
    var type by rememberSaveable { mutableStateOf(initialType) }
    var date by rememberSaveable { mutableLongStateOf(initial?.date ?: System.currentTimeMillis()) }
    var amount by rememberSaveable { mutableStateOf(initial?.cost?.takeIf { it > 0.0 }.toMoneyInputText()) }
    var note by rememberSaveable { mutableStateOf(initial?.notes.orEmpty()) }
    var keptAttachments by remember { mutableStateOf(initial?.attachments.orEmpty()) }
    var removedAttachments by remember { mutableStateOf(emptyList<MaintenanceAttachment>()) }
    var pickedFiles by remember { mutableStateOf(emptyList<Uri>()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val fields = listOf(type, date, amount, note)
    val openedWith = remember { fields }
    val isDirty = (fields != openedWith) || pickedFiles.isNotEmpty() || removedAttachments.isNotEmpty()
    val sheetState = rememberDiscardGuardedSheetState(isDirty = { isDirty }, onDismissBlocked = { showDiscardDialog = true })

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) pickedFiles = (pickedFiles + uris).distinct()
    }

    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onDismiss()
            },
        )
    }
    if (showDeleteDialog && initial != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.expense_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.expense_delete_message,
                        stringResource((initialType ?: ExpenseType.OTHER).labelRes),
                        initial.date.toDisplayDate(),
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(initial)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.toUtcDatePickerMillis())
        GarageDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = it.fromUtcDatePickerMillis() }
                    showDatePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) {
            DatePicker(state = state)
        }
    }

    val focusManager = LocalFocusManager.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        properties = discardGuardSheetProperties(isDirty),
    ) {
        DiscardGuardBackHandler(isDirty) { showDiscardDialog = true }
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (initial == null) R.string.expense_add_title else R.string.expense_edit_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(stringResource(R.string.expense_type_label), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseType.entries.forEach { entry ->
                    FilterChip(
                        selected = type == entry,
                        onClick = { type = entry },
                        label = { Text(stringResource(entry.labelRes)) },
                    )
                }
            }
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = date.toDisplayDate(),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.maint_date)) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.doc_select_date))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false },
                )
                Box(modifier = Modifier.matchParentSize().clickable { showDatePicker = true })
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                label = { Text(stringResource(R.string.expense_amount, currencySymbol)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.expense_note)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                minLines = 1,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            MaintenanceAttachmentsEditor(
                kept = keptAttachments,
                picked = pickedFiles,
                fileProvider = receiptFileProvider,
                onPickFiles = { picker.launch(ATTACHMENT_PICKER_TYPES) },
                onRemoveKept = { attachment ->
                    keptAttachments = keptAttachments - attachment
                    removedAttachments = removedAttachments + attachment
                },
                onRemovePicked = { uri -> pickedFiles = pickedFiles - uri },
            )

            val selectedType = type
            val parsedAmount = expenseAmountFromInput(amount)
            Text(
                text = when {
                    selectedType == null -> stringResource(R.string.expense_pick_type_hint)
                    parsedAmount == null -> stringResource(R.string.expense_amount_hint)
                    else -> stringResource(R.string.expense_counts_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (initial != null) {
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.common_delete)) }
                }
                Button(
                    enabled = (selectedType != null) && (parsedAmount != null),
                    onClick = {
                        if ((selectedType == null) || (parsedAmount == null)) return@Button
                        // An untouched amount keeps its stored value exactly.
                        val cost = if ((initial != null) && (amount == initial.cost.toMoneyInputText())) initial.cost else parsedAmount
                        val edited = OneOffExpenses.record(
                            vehicleId = vehicleId,
                            type = selectedType,
                            date = date,
                            amount = cost,
                            note = note,
                            existing = initial,
                            attachments = keptAttachments,
                        )
                        val unchanged = pickedFiles.isEmpty() && removedAttachments.isEmpty() &&
                            isUnchangedEdit(initial, edited) { it.copy(uuid = "", updatedAt = 0L) }
                        if (unchanged) onDismiss() else onSave(edited, pickedFiles, removedAttachments)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.common_save)) }
            }
        }
    }
}
