@file:OptIn(ExperimentalLayoutApi::class)

package com.fearmikey.garage.ui.vehicle

import com.fearmikey.garage.ui.components.moneyPrefix
import com.fearmikey.garage.ui.components.moneySuffix
import com.fearmikey.garage.ui.util.formatMoney
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import com.fearmikey.garage.ui.components.GarageDatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import com.fearmikey.garage.ui.components.DiscardChangesDialog
import com.fearmikey.garage.ui.components.DiscardGuardBackHandler
import com.fearmikey.garage.ui.components.discardGuardSheetProperties
import com.fearmikey.garage.ui.components.rememberDiscardGuardedSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.data.local.entity.CustomDocument
import com.fearmikey.garage.data.local.entity.CustomDocumentCategory
import com.fearmikey.garage.data.local.entity.MaintenanceAttachment
import com.fearmikey.garage.ui.maintenance.ATTACHMENT_PICKER_TYPES
import com.fearmikey.garage.ui.maintenance.MaintenanceAttachmentChips
import com.fearmikey.garage.ui.maintenance.MaintenanceAttachmentsEditor
import com.fearmikey.garage.ui.util.label
import com.fearmikey.garage.ui.theme.GarageTheme
import com.fearmikey.garage.ui.util.fromUtcDatePickerMillis
import com.fearmikey.garage.ui.util.parseToDoubleOrNull
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.util.toUtcDatePickerMillis
import java.io.File
import java.util.concurrent.TimeUnit

/** Icon for a custom document category (Documents tab). */
internal fun CustomDocumentCategory.icon(): ImageVector = when (this) {
    CustomDocumentCategory.REGISTRATION -> Icons.Default.Badge
    CustomDocumentCategory.INSURANCE -> Icons.Default.Shield
    CustomDocumentCategory.TAX -> Icons.Default.AccountBalance
    CustomDocumentCategory.FINE -> Icons.Default.Gavel
    CustomDocumentCategory.ROADSIDE -> Icons.Default.LocalShipping
    CustomDocumentCategory.OTHER -> Icons.Default.Description
}

/** Read-only card for a user-named document on the Documents tab. */
@Composable
internal fun CustomDocumentCard(
    document: CustomDocument,
    currencySymbol: String,
    attachmentFileProvider: (String) -> File,
    onEdit: () -> Unit,
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = document.category.icon(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.common_edit_item, document.title))
                }
            }

            // FlowRow: the expiration chip wraps under the category at large font sizes.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        text = document.category.label(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                ExpirationStatusChip(expirationDate = document.expiration)
            }

            val hasDetails = (document.date != null) || (document.expiration != null) || !document.referenceNumber.isNullOrBlank() ||
                (document.cost != null) || !document.notes.isNullOrBlank() || document.attachments.isNotEmpty()
            if (hasDetails) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))
            }

            document.date?.let { date ->
                InfoRow(
                    icon = Icons.Default.Event,
                    label = stringResource(R.string.custom_doc_date),
                    value = date.toDisplayDate(),
                    isCopyable = false,
                )
            }
            document.expiration?.let { exp ->
                InfoRow(
                    icon = Icons.Default.CalendarToday,
                    label = stringResource(R.string.custom_doc_expiration),
                    value = exp.toDisplayDate(),
                    isCopyable = false,
                )
            }
            if (!document.referenceNumber.isNullOrBlank()) {
                InfoRow(
                    icon = Icons.Default.ConfirmationNumber,
                    label = stringResource(R.string.custom_doc_reference_short),
                    value = document.referenceNumber,
                )
            }
            document.cost?.let { cost ->
                InfoRow(
                    icon = Icons.Default.Payments,
                    label = stringResource(R.string.common_cost),
                    value = formatMoney(cost, currencySymbol),
                    isCopyable = false,
                )
            }
            if (!document.notes.isNullOrBlank()) {
                InfoRow(
                    icon = Icons.AutoMirrored.Filled.Notes,
                    label = stringResource(R.string.common_notes),
                    value = document.notes,
                )
            }
            if (document.attachments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                MaintenanceAttachmentChips(
                    attachments = document.attachments,
                    fileProvider = attachmentFileProvider,
                    forDocuments = true,
                )
            }
        }
    }
}

/**
 * Bottom sheet for adding/editing a [CustomDocument]. [onSave] receives the edited document (with
 * the attachments kept), the files picked in this session, and the saved attachments removed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddEditCustomDocumentSheet(
    initial: CustomDocument?,
    currencySymbol: String,
    attachmentFileProvider: (String) -> File,
    onDismiss: () -> Unit,
    onSave: (document: CustomDocument, pickedFiles: List<Uri>, removedAttachments: List<MaintenanceAttachment>) -> Unit,
    onDelete: (CustomDocument) -> Unit,
) {
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isFormDirty: () -> Boolean = { false }
    // Back, a scrim tap or a swipe down with unsaved edits asks first instead of discarding (A10).
    val sheetState = rememberDiscardGuardedSheetState(
        isDirty = { isFormDirty() },
        onDismissBlocked = { showDiscardDialog = true },
    )
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var referenceNumber by remember { mutableStateOf(initial?.referenceNumber.orEmpty()) }
    var expiration by remember { mutableStateOf(initial?.expiration) }
    var cost by remember { mutableStateOf(initial?.cost?.let { "%.2f".format(it) }.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: CustomDocumentCategory.OTHER) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var date by remember { mutableStateOf(initial?.date) }
    var keptAttachments by remember { mutableStateOf(initial?.attachments.orEmpty()) }
    var removedAttachments by remember { mutableStateOf(emptyList<MaintenanceAttachment>()) }
    var pickedFiles by remember { mutableStateOf(emptyList<Uri>()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDocumentDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val formFields = listOf(title, referenceNumber, expiration, cost, notes, category, date)
    val openedWith = remember { formFields }
    isFormDirty = { (formFields != openedWith) || pickedFiles.isNotEmpty() || removedAttachments.isNotEmpty() }
    if (showDiscardDialog) {
        DiscardChangesDialog(
            onKeepEditing = { showDiscardDialog = false },
            onDiscard = {
                showDiscardDialog = false
                onDismiss()
            },
        )
    }

    val attachmentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) pickedFiles = (pickedFiles + uris).distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        properties = discardGuardSheetProperties(isFormDirty()),
    ) {
        DiscardGuardBackHandler(isFormDirty()) { showDiscardDialog = true }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(if (initial == null) R.string.custom_doc_add_title else R.string.custom_doc_edit_title),
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.custom_doc_name_label)) },
                placeholder = { Text(stringResource(R.string.custom_doc_name_placeholder)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )

            ExposedDropdownMenuBox(
                expanded = categoryMenuExpanded,
                onExpandedChange = { categoryMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = category.label(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.custom_doc_category_label)) },
                    leadingIcon = { Icon(category.icon(), contentDescription = null) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                ExposedDropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false },
                ) {
                    CustomDocumentCategory.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label()) },
                            leadingIcon = { Icon(option.icon(), contentDescription = null) },
                            onClick = {
                                category = option
                                categoryMenuExpanded = false
                            },
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = date?.toDisplayDate().orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.custom_doc_date_optional)) },
                    trailingIcon = {
                        Row {
                            if (date != null) {
                                IconButton(onClick = { date = null }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.custom_doc_clear_date))
                                }
                            }
                            IconButton(onClick = { showDocumentDatePicker = true }) {
                                Icon(Icons.Default.Event, contentDescription = stringResource(R.string.custom_doc_select_date))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (date == null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { showDocumentDatePicker = true },
                    )
                }
            }

            OutlinedTextField(
                value = referenceNumber,
                onValueChange = { referenceNumber = it },
                label = { Text(stringResource(R.string.custom_doc_reference_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = expiration?.toDisplayDate().orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.custom_doc_expiration_optional)) },
                    trailingIcon = {
                        Row {
                            if (expiration != null) {
                                IconButton(onClick = { expiration = null }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.custom_doc_clear_expiration))
                                }
                            }
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(Icons.Default.CalendarToday, contentDescription = stringResource(R.string.doc_select_expiration_date))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (expiration == null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { showDatePicker = true },
                    )
                }
            }

            OutlinedTextField(
                value = cost,
                onValueChange = { value -> cost = value.filter { it.isDigit() || it == '.' || it == ',' } },
                label = { Text(stringResource(R.string.common_cost_optional)) },
                prefix = moneyPrefix(currencySymbol),
                suffix = moneySuffix(currencySymbol),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.common_notes)) },
                placeholder = { Text(stringResource(R.string.custom_doc_notes_placeholder)) },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            MaintenanceAttachmentsEditor(
                kept = keptAttachments,
                picked = pickedFiles,
                fileProvider = attachmentFileProvider,
                onPickFiles = { attachmentPicker.launch(ATTACHMENT_PICKER_TYPES) },
                onRemoveKept = { attachment ->
                    keptAttachments = keptAttachments - attachment
                    removedAttachments = removedAttachments + attachment
                },
                onRemovePicked = { uri -> pickedFiles = pickedFiles - uri },
                forDocuments = true,
            )

            Button(
                onClick = {
                    val document = (initial ?: CustomDocument(vehicleId = 0L, title = "")).copy(
                        title = title.trim(),
                        referenceNumber = referenceNumber.trim().ifBlank { null },
                        expiration = expiration,
                        cost = cost.parseToDoubleOrNull(),
                        notes = notes.trim().ifBlank { null },
                        category = category,
                        date = date,
                        attachments = keptAttachments,
                    )
                    onSave(document, pickedFiles, removedAttachments)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.custom_doc_save)) }

            if (initial != null) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.custom_doc_delete))
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = expiration?.toUtcDatePickerMillis())
        GarageDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { expiration = it.fromUtcDatePickerMillis() }
                    showDatePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(state = datePickerState) }
    }

    if (showDocumentDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = date?.toUtcDatePickerMillis())
        GarageDatePickerDialog(
            onDismissRequest = { showDocumentDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { date = it.fromUtcDatePickerMillis() }
                    showDocumentDatePicker = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDocumentDatePicker = false }) { Text(stringResource(R.string.common_cancel)) } },
        ) { DatePicker(state = datePickerState) }
    }

    if (showDeleteConfirm && (initial != null)) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.custom_doc_delete_title, initial.title)) },
            text = { Text(stringResource(R.string.custom_doc_delete_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(initial)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.common_delete)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.common_cancel)) } },
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CustomDocumentCardPreview() {
    GarageTheme {
        CustomDocumentCard(
            document = CustomDocument(
                id = 1,
                vehicleId = 1,
                title = "Extended Warranty",
                referenceNumber = "EW-55821",
                expiration = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(20),
                cost = 1899.0,
                notes = "Powertrain + electrical, \$100 deductible. Call 1-800-555-0100.",
                category = CustomDocumentCategory.OTHER,
                date = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(300),
            ),
            currencySymbol = "$",
            attachmentFileProvider = { File("") },
            onEdit = {},
        )
    }
}
