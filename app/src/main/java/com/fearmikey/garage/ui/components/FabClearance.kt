package com.fearmikey.garage.ui.components

import androidx.compose.ui.unit.dp

/**
 * Bottom content padding for a list under one floating action button, so its last row (delete
 * icon, totals, "Log now") scrolls clear of the FAB: 56 dp FAB + 16 dp Scaffold margin + room to spare.
 */
val FabListBottomPadding = 104.dp

/** Bottom content padding for a list under a small FAB stacked on a regular one (40 + 8 + 56 + 16 + room). */
val FabStackListBottomPadding = 152.dp
