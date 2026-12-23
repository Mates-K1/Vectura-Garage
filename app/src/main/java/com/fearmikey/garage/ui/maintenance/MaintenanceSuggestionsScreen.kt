package com.fearmikey.garage.ui.maintenance

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.ui.draw.clip
import com.fearmikey.garage.ui.components.ChipLabel
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.fearmikey.garage.ui.components.FabListBottomPadding
import com.fearmikey.garage.ui.components.verticalScrollbar
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalResources
import com.fearmikey.garage.ui.util.taskNameRes
import kotlinx.coroutines.launch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R
import com.fearmikey.garage.ui.util.label
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.data.local.entity.CustomMaintenanceRule
import com.fearmikey.garage.data.local.entity.IgnoredMaintenanceRule
import com.fearmikey.garage.data.local.entity.MaintenanceCategory
import com.fearmikey.garage.data.local.entity.MaintenanceRecord
import com.fearmikey.garage.data.local.entity.VehicleType
import com.fearmikey.garage.data.schedule.CustomTaskNames
import com.fearmikey.garage.data.schedule.MaintenanceRule
import com.fearmikey.garage.data.schedule.MaintenanceSuggestion
import com.fearmikey.garage.data.schedule.toMaintenanceRule
import com.fearmikey.garage.ui.components.EmptyState
import com.fearmikey.garage.ui.components.StatusChip
import com.fearmikey.garage.ui.theme.GarageTheme
import com.fearmikey.garage.ui.util.SampleData
import com.fearmikey.garage.ui.util.ThousandsSeparatorVisualTransformation
import com.fearmikey.garage.ui.util.UnitConverter
import com.fearmikey.garage.ui.util.UnitSystem
import com.fearmikey.garage.ui.util.formatTaskName
import com.fearmikey.garage.ui.util.keepStoredIfUnchanged
import com.fearmikey.garage.ui.util.localizedTaskName
import com.fearmikey.garage.ui.util.scheduleNote
import com.fearmikey.garage.ui.util.sanitizeMileageInput
import com.fearmikey.garage.ui.util.toDisplayDate
import com.fearmikey.garage.ui.components.ScrollToTopOnInsert

@Composable
fun MaintenanceSuggestionsScreen(
    viewModel: MaintenanceSuggestionsViewModel = hiltViewModel(),
) {
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val customRules by viewModel.customRules.collectAsStateWithLifecycle()
    val ignoredRules by viewModel.ignoredRules.collectAsStateWithLifecycle()
    val latestMileage by viewModel.latestMileage.collectAsStateWithLifecycle()
    val odometerReadings by viewModel.odometerReadings.collectAsStateWithLifecycle()
    val initialMileage by viewModel.initialMileage.collectAsStateWithLifecycle()
    val unitSystem by viewModel.unitSystem.collectAsStateWithLifecycle()
    val vehicleType by viewModel.vehicleType.collectAsStateWithLifecycle()
    var logSheetRule by remember { mutableStateOf<MaintenanceRule?>(null) }
    var showAddRuleSheet by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<MaintenanceRule?>(null) }
    var showApplyTemplateSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val undoLabel = stringResource(R.string.common_undo)

    MaintenanceSuggestionsContent(
        suggestions = suggestions,
        customRules = customRules,
        ignoredRules = ignoredRules,
        unitSystem = unitSystem,
        onLogNow = { logSheetRule = it.rule },
        onLogCustomRule = { logSheetRule = it.toMaintenanceRule() },
        onIgnoreRule = { suggestion ->
            // Ignore takes effect at once (it can be restored from "Ignored tasks"); the snackbar
            // names the task and offers Undo, since the row vanished with no confirmation (A11).
            val taskName = suggestion.rule.taskName
            viewModel.ignoreRule(taskName)
            val shownName = taskNameRes(taskName)?.let(resources::getString) ?: taskName
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(
                    message = resources.getString(R.string.sugg_ignored_snackbar, shownName),
                    actionLabel = undoLabel,
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) viewModel.unignoreRule(taskName)
            }
        },
        onRestoreRule = { viewModel.unignoreRule(it.taskName) },
        onAddCustomRule = { showAddRuleSheet = true },
        onEditRule = {
            editingRule = it
            showAddRuleSheet = true
        },
        onDeleteCustomRule = viewModel::deleteCustomRule,
        snackbarHostState = snackbarHostState,
    )

    logSheetRule?.let { rule ->
        AddEditMaintenanceRecordSheet(
            unitSystem = unitSystem,
            vehicleType = vehicleType,
            latestMileage = latestMileage,
            odometerReadings = odometerReadings,
            initialMileage = initialMileage,
            receiptFileProvider = viewModel::receiptFileFor,
            onDismiss = { logSheetRule = null },
            onSave = { record, pickedFiles, removedAttachments ->
                viewModel.logMaintenance(record, pickedFiles, removedAttachments)
                logSheetRule = null
            },
            initial = prefilledLogRecord(
                rule = rule,
                description = formatTaskName(rule.taskName),
                latestMileage = latestMileage,
                now = System.currentTimeMillis(),
            ),
        )
    }

    if (showAddRuleSheet) {
        AddCustomMaintenanceRuleSheet(
            unitSystem = unitSystem,
            vehicleType = vehicleType,
            initialRule = editingRule,
            onDismiss = {
                showAddRuleSheet = false
                editingRule = null
            },
            onOpenApplyTemplate = {
                showAddRuleSheet = false
                editingRule = null
                showApplyTemplateSheet = true
            },
            onSave = { rule ->
                viewModel.saveCustomRule(rule)
                showAddRuleSheet = false
                editingRule = null
            },
        )
    }

    if (showApplyTemplateSheet) {
        ApplyTemplateSheet(
            unitSystem = unitSystem,
            vehicleType = vehicleType,
            onDismiss = { showApplyTemplateSheet = false },
            onApplyTemplate = { template ->
                viewModel.applyTemplate(template)
                showApplyTemplateSheet = false
            },
        )
    }
}

@Composable
private fun MaintenanceSuggestionsContent(
    suggestions: List<MaintenanceSuggestion>,
    customRules: List<CustomMaintenanceRule>,
    ignoredRules: List<IgnoredMaintenanceRule>,
    unitSystem: UnitSystem,
    onLogNow: (MaintenanceSuggestion) -> Unit,
    onLogCustomRule: (CustomMaintenanceRule) -> Unit,
    onIgnoreRule: (MaintenanceSuggestion) -> Unit,
    onRestoreRule: (IgnoredMaintenanceRule) -> Unit,
    onAddCustomRule: () -> Unit,
    onEditRule: (MaintenanceRule) -> Unit,
    onDeleteCustomRule: (CustomMaintenanceRule) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddCustomRule) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.sugg_cd_add_rule))
            }
        },
    ) { innerPadding ->
        if (suggestions.isEmpty() && customRules.isEmpty() && ignoredRules.isEmpty()) {
            EmptyState(
                message = stringResource(R.string.sugg_empty),
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            val split = remember(customRules, suggestions) { splitCustomRules(customRules, suggestions) }
            val listState = rememberLazyListState()
            ScrollToTopOnInsert(listState, customRules.firstOrNull()?.id to suggestions.firstOrNull()?.rule?.taskName)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .padding(innerPadding)
                    .verticalScrollbar(listState),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = FabListBottomPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (split.standalone.isNotEmpty()) {
                    item(key = "custom_rules_header") {
                        Text(
                            text = stringResource(R.string.sugg_custom_rules),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                        )
                    }
                    items(split.standalone, key = { "custom_${it.id}" }) { rule ->
                        CustomMaintenanceRuleRow(
                            rule = rule,
                            unitSystem = unitSystem,
                            onEdit = {
                                onEditRule(
                                    MaintenanceRule(
                                        taskName = rule.taskName,
                                        category = rule.category,
                                        intervalMiles = rule.intervalMiles,
                                        intervalMonths = rule.intervalMonths,
                                        notes = rule.notes,
                                        isCustom = true,
                                    )
                                )
                            },
                            onDelete = { onDeleteCustomRule(rule) },
                            onLogNow = { onLogCustomRule(rule) },
                        )
                    }
                }

                items(suggestions, key = { it.rule.taskName }) { suggestion ->
                    val customRule = split.ruleFor(suggestion)
                    MaintenanceSuggestionRow(
                        suggestion = suggestion,
                        unitSystem = unitSystem,
                        onEdit = { onEditRule(suggestion.rule) },
                        onLogNow = { onLogNow(suggestion) },
                        onIgnore = { onIgnoreRule(suggestion) },
                        onDeleteCustom = customRule?.let { rule -> { onDeleteCustomRule(rule) } },
                    )
                }

                if (ignoredRules.isNotEmpty()) {
                    item(key = "ignored_rules_header") {
                        Text(
                            text = stringResource(R.string.sugg_ignored_tasks, ignoredRules.size),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(ignoredRules, key = { "ignored_${it.id}" }) { ignored ->
                        IgnoredRuleRow(
                            rule = ignored,
                            onRestore = { onRestoreRule(ignored) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomMaintenanceRuleRow(
    rule: CustomMaintenanceRule,
    unitSystem: UnitSystem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLogNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = onEdit,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(rule.category.label(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(formatTaskName(rule.taskName), style = MaterialTheme.typography.titleMedium)

                    Text(ruleIntervalText(rule.intervalMiles, rule.intervalMonths, unitSystem), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    rule.notes?.let {
                        Text(scheduleNote(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.sugg_cd_edit_rule))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.sugg_cd_delete_rule))
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = onLogNow) {
                    Text(stringResource(R.string.sugg_log_now))
                }
            }
        }
    }
}

@Composable
private fun MaintenanceSuggestionRow(
    suggestion: MaintenanceSuggestion,
    unitSystem: UnitSystem,
    onEdit: () -> Unit,
    onLogNow: () -> Unit,
    onIgnore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Set when the card comes from a custom rule: removes it ("Reset to default" or delete). */
    onDeleteCustom: (() -> Unit)? = null,
) {
    val isCustom = suggestion.rule.isCustom
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = onEdit,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            suggestion.rule.category.label(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (isCustom) {
                            Spacer(modifier = Modifier.width(8.dp))
                            CustomRuleBadge()
                        }
                    }
                    Text(formatTaskName(suggestion.rule.taskName), style = MaterialTheme.typography.titleMedium)
                    if (isCustom || suggestion.neverLogged) {
                        Text(
                            ruleIntervalText(suggestion.rule.intervalMiles, suggestion.rule.intervalMonths, unitSystem),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.sugg_cd_edit_rule))
                    }
                    if (onDeleteCustom != null) {
                        IconButton(onClick = onDeleteCustom) {
                            if (suggestion.overridesBuiltIn) {
                                Icon(Icons.Filled.Restore, contentDescription = stringResource(R.string.sugg_cd_reset_rule))
                            } else {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.sugg_cd_delete_rule))
                            }
                        }
                    }
                }
            }

            val details = if (suggestion.neverLogged) {
                // No history: no made-up due point, just the question (Log now answers it).
                stringResource(R.string.sugg_never_logged)
            } else {
                listOfNotNull(
                    suggestion.lastServiceMileage?.let { stringResource(R.string.sugg_last_done_at, UnitConverter.formatDistance(it, unitSystem)) },
                    suggestion.lastServiceDate?.takeIf { suggestion.lastServiceMileageUnknown }
                        ?.let { stringResource(R.string.sugg_last_done_mileage_unknown, it.toDisplayDate()) },
                    suggestion.nextDueMileage?.let { stringResource(R.string.sugg_due_at, UnitConverter.formatDistance(it, unitSystem)) },
                    suggestion.nextDueDate?.let { stringResource(R.string.sugg_due_by, it.toDisplayDate()) },
                ).joinToString(" · ")
            }
            Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            suggestion.rule.notes?.let {
                Text(scheduleNote(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            StatusAndActions(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                status = {
                    if (suggestion.neverLogged) NoRecordChip() else StatusChip(status = suggestion.status)
                },
                actions = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onIgnore) {
                            Text(stringResource(R.string.sugg_ignore), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Button(onClick = onLogNow) {
                            Text(stringResource(R.string.sugg_log_now), maxLines = 1)
                        }
                    }
                },
            )
        }
    }
}

/** "Every 5,000 mi / 12 mo" for a rule's interval. */
@Composable
private fun ruleIntervalText(intervalMiles: Double?, intervalMonths: Int?, unitSystem: UnitSystem): String {
    val interval = listOfNotNull(
        intervalMiles?.let { UnitConverter.formatDistance(it, unitSystem) },
        intervalMonths?.let { stringResource(R.string.sugg_months_short, it) },
    ).joinToString(" / ")
    return stringResource(R.string.template_every, interval)
}

/**
 * Status pill for a task that was never logged: neutral (outline color), so it reads neither as
 * "On track" nor as a problem.
 */
@Composable
private fun NoRecordChip() {
    val color = MaterialTheme.colorScheme.outline
    AssistChip(
        onClick = {},
        enabled = false,
        label = { ChipLabel(stringResource(R.string.sugg_no_record_chip)) },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, color, CircleShape),
            )
        },
        colors = AssistChipDefaults.assistChipColors(
            disabledLabelColor = MaterialTheme.colorScheme.onSurface,
            disabledLeadingIconContentColor = color,
        ),
    )
}

/** Small "Custom" pill on a schedule card that comes from the user's own rule. */
@Composable
private fun CustomRuleBadge() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = stringResource(R.string.sugg_custom_badge),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun IgnoredRuleRow(
    rule: IgnoredMaintenanceRule,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(formatTaskName(rule.taskName), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.sugg_ignored_for_vehicle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onRestore) {
                Text(stringResource(R.string.sugg_restore))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCustomMaintenanceRuleSheet(
    onDismiss: () -> Unit,
    initialRule: MaintenanceRule? = null,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    vehicleType: VehicleType = VehicleType.CAR,
    onOpenApplyTemplate: () -> Unit = {},
    customTasksViewModel: CustomTasksViewModel = hiltViewModel(),
    onSave: (CustomMaintenanceRule) -> Unit,
) {
    val customTasks by customTasksViewModel.tasks.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Built-in task names and preset notes are stored in English; show them translated and map an
    // unchanged translation back to the stored English text on save (see keepStoredIfUnchanged).
    val shownTaskName = initialRule?.taskName?.let { formatTaskName(it) }
    val shownNotes = initialRule?.notes?.let { scheduleNote(it) }
    // TextFieldValue so picking a suggestion can put the cursor after the picked name.
    var taskField by remember(initialRule) { mutableStateOf((shownTaskName ?: "").let { TextFieldValue(it, TextRange(it.length)) }) }
    val taskName = taskField.text
    var category by remember(initialRule) { mutableStateOf(initialRule?.category ?: MaintenanceCategory.OTHER) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var taskMenuExpanded by remember { mutableStateOf(false) }
    // Issue #127: the same "Specific task" list as Timeline (built-in tasks of the category, then the
    // user's custom tasks), shown translated; free text is still allowed.
    val taskOptions = remember(category, vehicleType, customTasks) {
        CustomTaskNames.options(category, vehicleType, customTasks).map { it.name }
    }
    val localContext = LocalContext.current
    val localizedTaskOptions = remember(taskOptions, localContext) {
        taskOptions.associateWith { localContext.localizedTaskName(it) }
    }
    // Typing filters the list; an exact match (e.g. a just-picked entry) still shows every option.
    val typedKey = CustomTaskNames.key(taskName)
    val shownTaskOptions = if (typedKey.isEmpty() || taskOptions.any { CustomTaskNames.key(localizedTaskOptions[it] ?: it) == typedKey }) {
        taskOptions
    } else {
        taskOptions.filter {
            CustomTaskNames.key(localizedTaskOptions[it] ?: it).contains(typedKey) || CustomTaskNames.key(it).contains(typedKey)
        }
    }
    var intervalMiles by remember(initialRule) { 
        mutableStateOf(initialRule?.intervalMiles?.let { UnitConverter.displayDistanceValue(it, unitSystem).toString() } ?: "") 
    }
    var intervalMonths by remember(initialRule) { mutableStateOf(initialRule?.intervalMonths?.toString() ?: "") }
    var notes by remember(initialRule) { mutableStateOf(shownNotes ?: "") }

    val canSave = taskName.isNotBlank() && (intervalMiles.isNotBlank() || intervalMonths.isNotBlank())

    val focusManager = LocalFocusManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        val sheetScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(sheetScrollState)
                .verticalScrollbar(sheetScrollState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(if (initialRule != null) R.string.sugg_edit_title else R.string.sugg_add_title), style = MaterialTheme.typography.titleLarge)

            if (initialRule == null) {
                Card(
                    onClick = onOpenApplyTemplate,
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.sugg_presets),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.sugg_presets_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            ExposedDropdownMenuBox(
                expanded = categoryMenuExpanded,
                onExpandedChange = { categoryMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = category.label(),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.mods_category_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .focusProperties { canFocus = false },
                )
                ExposedDropdownMenu(
                    expanded = categoryMenuExpanded,
                    onDismissRequest = { categoryMenuExpanded = false },
                ) {
                    MaintenanceCategory.entries.forEach { entry ->
                        DropdownMenuItem(
                            text = { Text(entry.label()) },
                            onClick = {
                                category = entry
                                categoryMenuExpanded = false
                            },
                        )
                    }
                }
            }

            // Changing the category keeps whatever was typed here.
            ExposedDropdownMenuBox(
                expanded = taskMenuExpanded && shownTaskOptions.isNotEmpty(),
                onExpandedChange = { taskMenuExpanded = it },
            ) {
                OutlinedTextField(
                    value = taskField,
                    onValueChange = {
                        if (it.text != taskField.text) taskMenuExpanded = true
                        taskField = it
                    },
                    label = { Text(stringResource(R.string.maint_specific_task)) },
                    singleLine = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = taskMenuExpanded && shownTaskOptions.isNotEmpty()) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            taskMenuExpanded = false
                            focusManager.moveFocus(FocusDirection.Down)
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
                )
                ExposedDropdownMenu(
                    expanded = taskMenuExpanded && shownTaskOptions.isNotEmpty(),
                    onDismissRequest = { taskMenuExpanded = false },
                ) {
                    shownTaskOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(localizedTaskOptions[option] ?: option) },
                            onClick = {
                                val picked = localizedTaskOptions[option] ?: option
                                taskField = TextFieldValue(picked, TextRange(picked.length))
                                taskMenuExpanded = false
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = intervalMiles,
                onValueChange = { intervalMiles = sanitizeMileageInput(it) },
                label = { Text(stringResource(R.string.sugg_interval_distance, unitSystem.distanceUnit)) },
                singleLine = true,
                visualTransformation = ThousandsSeparatorVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = intervalMonths,
                onValueChange = { intervalMonths = it.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.sugg_interval_months)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.common_notes)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() },
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = {
                    val inputMiles = intervalMiles.filter(Char::isDigit).toIntOrNull()
                    val canonicalIntervalMiles = inputMiles?.let { UnitConverter.canonicalMilesFromInput(it, unitSystem, initialRule?.intervalMiles) }
                    // A picked (translated) entry is stored under its English name, like Timeline.
                    val typedTaskKey = CustomTaskNames.key(taskName)
                    val pickedTask = taskOptions.firstOrNull { CustomTaskNames.key(localizedTaskOptions[it] ?: it) == typedTaskKey }
                    val enteredTask = pickedTask ?: keepStoredIfUnchanged(taskName, initialRule?.taskName, shownTaskName).trim()
                    val storedTaskName = CustomTaskNames.existingName(enteredTask, category, customTasks)
                        ?: enteredTask.replace(Regex("\\s+"), " ")
                    // Issue #127: a new name also joins the category's custom tasks, so Timeline lists it.
                    if (CustomTaskNames.shouldCreateCustomTask(storedTaskName, category, customTasks)) {
                        customTasksViewModel.add(category, storedTaskName)
                    }
                    onSave(
                        CustomMaintenanceRule(
                            vehicleId = 0,
                            taskName = storedTaskName,
                            category = category,
                            intervalMiles = canonicalIntervalMiles,
                            intervalMonths = intervalMonths.toIntOrNull(),
                            notes = keepStoredIfUnchanged(notes, initialRule?.notes, shownNotes).ifBlank { null },
                        ),
                    )
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.common_save))
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MaintenanceSuggestionsScreenPreview() {
    GarageTheme {
        MaintenanceSuggestionsContent(
            suggestions = SampleData.tacomaMaintenanceSuggestions,
            customRules = SampleData.tacomaCustomRules,
            ignoredRules = emptyList(),
            unitSystem = UnitSystem.IMPERIAL,
            onLogNow = {},
            onLogCustomRule = {},
            onIgnoreRule = {},
            onRestoreRule = {},
            onAddCustomRule = {},
            onEditRule = {},
            onDeleteCustomRule = {},
        )
    }
}

/**
 * Status on the left and actions on the right of one line. When a long translation ("Zapisz teraz",
 * "Jetzt erfassen") doesn't fit next to the status, the actions move below it, still right-aligned,
 * instead of wrapping or cutting the button text.
 */
@Composable
private fun StatusAndActions(
    status: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(status, actions), modifier = modifier) { (statusM, actionsM), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val s = statusM.first().measure(loose)
        val a = actionsM.first().measure(loose)
        val gap = 8.dp.roundToPx()
        val width = constraints.maxWidth
        if (s.width + gap + a.width <= width) {
            val height = maxOf(s.height, a.height)
            layout(width, height) {
                s.place(0, (height - s.height) / 2)
                a.place(width - a.width, (height - a.height) / 2)
            }
        } else {
            val height = s.height + gap / 2 + a.height
            layout(width, height) {
                s.place(0, 0)
                a.place(width - a.width, s.height + gap / 2)
            }
        }
    }
}
