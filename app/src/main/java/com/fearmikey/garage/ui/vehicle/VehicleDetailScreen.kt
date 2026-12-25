package com.fearmikey.garage.ui.vehicle

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.ui.theme.buildVehicleColorScheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TabRowDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.fearmikey.garage.data.repository.ReminderStatus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.TwoWheeler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.res.stringResource
import com.fearmikey.garage.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.material.icons.filled.CarRepair
import com.fearmikey.garage.ui.cost.CostOfOwnershipScreen
import com.fearmikey.garage.ui.fuel.FuelScreen
import com.fearmikey.garage.ui.knowledge.VehicleKnowledgeScreen
import com.fearmikey.garage.ui.trip.TripLoggerScreen
import com.fearmikey.garage.ui.maintenance.MaintenanceSuggestionsScreen
import com.fearmikey.garage.ui.maintenance.MaintenanceTimelineScreen
import com.fearmikey.garage.ui.mod.ModsScreen
import com.fearmikey.garage.ui.recall.RecallsScreen

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun VehicleDetailScreen(
    onBack: () -> Unit,
    onEditVehicle: (Long) -> Unit,
    onEditParts: (Long) -> Unit = {},
    onEditDocuments: (Long) -> Unit = {},
    onExportMaintenance: (Long) -> Unit = {},
    onOpenObd: (Long) -> Unit = {},
    onOpenMileageReport: (Long) -> Unit = {},
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedContentScope,
    viewModel: VehicleDetailViewModel = hiltViewModel(),
) {
    val vehicle by viewModel.vehicle.collectAsStateWithLifecycle()
    val imageFiles by viewModel.imageFiles.collectAsStateWithLifecycle()
    val shouldOpenAddSheet by viewModel.shouldOpenAddSheet.collectAsStateWithLifecycle()
    val vehicleThemingEnabled by viewModel.vehicleThemingEnabled.collectAsStateWithLifecycle()
    val themeType by viewModel.themeType.collectAsStateWithLifecycle()
    val amoledDark by viewModel.amoledDark.collectAsStateWithLifecycle()
    val hiddenTabs by viewModel.hiddenTabs.collectAsStateWithLifecycle()
    val tabAlerts by viewModel.tabAlerts.collectAsStateWithLifecycle()
    val tabOrder by viewModel.tabOrder.collectAsStateWithLifecycle()
    val isPureEv by viewModel.isPureEv.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(VehicleTab.fromOrdinal(viewModel.startTab)) }
    var showCustomizeTabs by rememberSaveable { mutableStateOf(false) }
    val headerState = remember { CollapsingHeaderState() }
    // A tab whose content doesn't scroll could never expand the header again: show it on each switch.
    LaunchedEffect(selectedTab) { headerState.expand() }
    val visibleTabs = remember(tabOrder, hiddenTabs, selectedTab) {
        tabOrder.filter { it !in hiddenTabs || it == selectedTab }
    }

    if (showCustomizeTabs) {
        CustomizeTabsDialog(
            tabOrder = tabOrder,
            hiddenTabs = hiddenTabs,
            onDismiss = { showCustomizeTabs = false },
            onSave = { orderedTabs, hiddenSet ->
                viewModel.setTabCustomization(orderedTabs, hiddenSet)
                showCustomizeTabs = false
            },
        )
    }

    val systemInDark = isSystemInDarkTheme()
    val isDark = when (themeType) {
        "dark" -> true
        "light" -> false
        else -> systemInDark
    }

    val vehicleThemeColor = vehicle?.themeColor?.let { Color(it) }
    val vehicleColorScheme = remember(vehicleThemeColor, isDark, amoledDark, vehicleThemingEnabled) {
        if (vehicleThemingEnabled && vehicleThemeColor != null) {
            buildVehicleColorScheme(
                seedColor = vehicleThemeColor,
                darkTheme = isDark,
                amoled = amoledDark,
            )
        } else {
            null
        }
    }

    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    val vehicleImageHeader = @Composable {
        with(sharedTransitionScope) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        when {
                            isLandscape -> Modifier.fillMaxSize()
                            // No photo: a short band, not a tall empty box that eats the list's space.
                            imageFiles.isEmpty() -> Modifier.heightIn(min = NO_PHOTO_HEADER_HEIGHT)
                            else -> Modifier.aspectRatio(21f / 9f)
                        },
                    )
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .sharedElement(
                        rememberSharedContentState(key = "vehicle-image-${viewModel.vehicleId}"),
                        animatedVisibilityScope = animatedVisibilityScope,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (imageFiles.isNotEmpty()) {
                    if (imageFiles.size == 1) {
                        val singlePhoto = imageFiles.first()
                        AsyncImage(
                            model = singlePhoto.first,
                            contentDescription = vehicle?.let { "${it.year ?: ""} ${it.make} ${it.model}".trim() },
                            contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(0f, singlePhoto.second),
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val pagerState = rememberPagerState(pageCount = { imageFiles.size })
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val photo = imageFiles[page]
                            AsyncImage(
                                model = photo.first,
                                contentDescription = vehicle?.let { "${it.year ?: ""} ${it.make} ${it.model}".trim() },
                                contentScale = ContentScale.Crop,
                                alignment = BiasAlignment(0f, photo.second),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.4f),
                                    shape = CircleShape,
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            repeat(imageFiles.size) { iteration ->
                                val color = if (pagerState.currentPage == iteration) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(color, shape = CircleShape)
                                )
                            }
                        }
                    }
                } else {
                    // No photo: the band shows the full name next to the car icon (the app bar title
                    // may be shortened at large font sizes).
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (vehicle?.isMotorcycle == true) {
                                Icons.Outlined.TwoWheeler
                            } else {
                                Icons.Outlined.DirectionsCar
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!isLandscape) {
                            vehicle?.let { v ->
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "${v.year ?: ""} ${v.make} ${v.model}".trim(),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val vehicleTabsAndContent = @Composable {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TabRowDefaults.secondaryContainerColor),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tabScrollState = rememberScrollState()
                val fadeColor = TabRowDefaults.secondaryContainerColor
                SecondaryScrollableTabRow(
                    selectedTabIndex = visibleTabs.indexOf(selectedTab).coerceAtLeast(0),
                    modifier = Modifier
                        .weight(1f)
                        // Fades the edge where more tabs are scrolled out of view, so a tab cut off
                        // next to the tab-settings icon reads as "scroll for more" (it looked hidden).
                        .scrollFadeEdges(tabScrollState, fadeColor),
                    scrollState = tabScrollState,
                    edgePadding = 16.dp,
                    divider = {},
                ) {
                    visibleTabs.forEach { tab ->
                        val title = stringResource(EvWording.tabTitleRes(tab, isPureEv))
                        val alert = tabAlerts[tab]
                        val alertDescription = when (alert) {
                            ReminderStatus.OVERDUE -> stringResource(R.string.tab_alert_overdue, title)
                            ReminderStatus.UPCOMING -> stringResource(R.string.tab_alert_upcoming, title)
                            else -> null
                        }
                        Tab(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                viewModel.onTabSelected(tab)
                            },
                            modifier = if (alertDescription != null) {
                                Modifier.semantics { contentDescription = alertDescription }
                            } else {
                                Modifier
                            },
                            text = {
                                BadgedBox(
                                    badge = {
                                        if (alert != null) {
                                            Badge(
                                                containerColor = if (alert == ReminderStatus.OVERDUE) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.tertiary
                                                },
                                                modifier = Modifier.offset(x = 6.dp, y = (-4).dp),
                                            )
                                        }
                                    },
                                ) {
                                    Text(title, style = MaterialTheme.typography.labelLarge)
                                }
                            },
                        )
                    }
                }
                IconButton(onClick = { showCustomizeTabs = true }) {
                    Icon(Icons.Filled.Tune, contentDescription = stringResource(R.string.customize_tabs))
                }
            }
            HorizontalDivider()
            when (selectedTab) {
                VehicleTab.TIMELINE -> MaintenanceTimelineScreen(
                    autoOpenAddSheet = shouldOpenAddSheet && (viewModel.initialTab == VehicleTab.TIMELINE.ordinal),
                    onAddSheetConsumed = viewModel::consumeAddSheet,
                )
                VehicleTab.SCHEDULE -> MaintenanceSuggestionsScreen()
                VehicleTab.FUEL -> FuelScreen(
                    autoOpenAddSheet = shouldOpenAddSheet && (viewModel.initialTab == VehicleTab.FUEL.ordinal),
                    onAddSheetConsumed = viewModel::consumeAddSheet,
                )
                VehicleTab.EXPENSES -> CostOfOwnershipScreen()
                VehicleTab.SPECS -> VehicleSpecsScreen()
                VehicleTab.PARTS -> PartsScreen(onEditParts = { onEditParts(viewModel.vehicleId) })
                VehicleTab.MODS -> ModsScreen()
                VehicleTab.DOCUMENTS -> RegistrationInsuranceScreen(onEditDocuments = { onEditDocuments(viewModel.vehicleId) })
                VehicleTab.RECALLS -> RecallsScreen()
                VehicleTab.KNOWLEDGE -> VehicleKnowledgeScreen()
                VehicleTab.TRIPS -> TripLoggerScreen(onOpenReport = { onOpenMileageReport(viewModel.vehicleId) })
            }
        }
    }

    val content = @Composable {
        Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    // At most two lines, shrinking to fit: at large font sizes the name wrapped to four
                    // lines and ran up into the status bar.
                    BasicText(
                        text = vehicle?.let { "${it.year ?: ""} ${it.make} ${it.model}".trim() } ?: stringResource(R.string.odo_vehicle),
                        style = LocalTextStyle.current.copy(color = LocalContentColor.current),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 12.sp,
                            maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.common_back))
                    }
                },
                actions = {
                    vehicle?.let {
                        IconButton(onClick = { onOpenObd(it.id) }) {
                            Icon(Icons.Filled.CarRepair, contentDescription = stringResource(R.string.vehicle_cd_obd))
                        }
                        IconButton(onClick = { onExportMaintenance(it.id) }) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = stringResource(R.string.vehicle_cd_export))
                        }
                        IconButton(onClick = { onEditVehicle(it.id) }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.vehicle_edit_title))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (isLandscape) {
            Row(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
                Box(modifier = Modifier.weight(0.4f)) {
                    vehicleImageHeader()
                }
                Box(modifier = Modifier.weight(0.6f)) {
                    vehicleTabsAndContent()
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .nestedScroll(headerState.connection),
            ) {
                Box(modifier = Modifier.collapsingHeader(headerState)) {
                    vehicleImageHeader()
                }
                vehicleTabsAndContent()
            }
        }
    }
    }

    if (vehicleColorScheme != null) {
        MaterialTheme(
            colorScheme = vehicleColorScheme,
            content = content,
        )
    } else {
        content()
    }
}

/** Height of the header band shown when the vehicle has no photo. */
private val NO_PHOTO_HEADER_HEIGHT = 72.dp

/**
 * How far the vehicle photo header is collapsed, driven by the tab content's scrolling: scrolling
 * the list up first collapses the header, pulling down at the top of the list expands it again.
 */
internal class CollapsingHeaderState {
    var headerHeight by mutableIntStateOf(0)
    var collapsed by mutableFloatStateOf(0f)
        private set

    /** Applies a vertical scroll delta (negative = content moves up); returns the part it consumed. */
    fun consume(delta: Float, contentAtTop: Boolean): Float {
        val target = when {
            delta < 0f -> (collapsed - delta).coerceAtMost(headerHeight.toFloat())
            delta > 0f && contentAtTop -> (collapsed - delta).coerceAtLeast(0f)
            else -> collapsed
        }
        val consumed = collapsed - target
        collapsed = target
        return consumed
    }

    fun expand() {
        collapsed = 0f
    }

    val connection = object : NestedScrollConnection {
        // Collapse before the list scrolls.
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (available.y < 0f) Offset(0f, consume(available.y, contentAtTop = false)) else Offset.Zero

        // Expand only with what the list didn't use (it is back at its top).
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (available.y > 0f) Offset(0f, consume(available.y, contentAtTop = true)) else Offset.Zero
    }
}

private fun Modifier.collapsingHeader(state: CollapsingHeaderState): Modifier = this
    .clipToBounds()
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        state.headerHeight = placeable.height
        val offset = state.collapsed.roundToInt().coerceIn(0, placeable.height)
        layout(placeable.width, placeable.height - offset) {
            placeable.place(0, -offset)
        }
    }

/** Fades whichever horizontal edge has more content scrolled out of view. */
private fun Modifier.scrollFadeEdges(state: ScrollState, color: Color, width: Dp = 32.dp): Modifier = this
    .drawWithContent {
        drawContent()
        val fade = width.toPx()
        if (state.canScrollBackward) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(color, Color.Transparent), startX = 0f, endX = fade),
                size = Size(fade, size.height),
            )
        }
        if (state.canScrollForward) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, color), startX = size.width - fade, endX = size.width),
                topLeft = Offset(size.width - fade, 0f),
                size = Size(fade, size.height),
            )
        }
    }
