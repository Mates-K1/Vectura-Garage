package com.fearmikey.garage

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import com.fearmikey.garage.ui.util.rememberSafeUriHandler
import com.fearmikey.garage.data.sync.ConnectLink
import com.fearmikey.garage.data.sync.ConnectLinkInbox
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fearmikey.garage.ui.components.BuyMeACoffeeDialog
import com.fearmikey.garage.ui.navigation.Destinations
import com.fearmikey.garage.ui.navigation.GarageNavHost
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fearmikey.garage.ui.theme.GarageTheme
import com.fearmikey.garage.ui.util.AppLanguage
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only for a fresh launch: on recreation (rotation, theme change, restore after process
        // death) the original widget/notification intent is still attached and was already handled.
        if (savedInstanceState == null) {
            handleDeepLinkIntent(intent)
        }
        setContent {
            val themeType by mainViewModel.themeType.collectAsStateWithLifecycle()
            val amoledDark by mainViewModel.amoledDark.collectAsStateWithLifecycle()
            val dynamicColor by mainViewModel.dynamicColor.collectAsStateWithLifecycle()
            val appPalette by mainViewModel.appPalette.collectAsStateWithLifecycle()
            val pendingDeepLink by mainViewModel.pendingDeepLink.collectAsStateWithLifecycle()
            val isOnboardingCompleted by mainViewModel.isOnboardingCompleted.collectAsStateWithLifecycle()
            val showBuyMeACoffeePrompt by mainViewModel.showBuyMeACoffeePrompt.collectAsStateWithLifecycle()
            val whatsNew by mainViewModel.whatsNew.collectAsStateWithLifecycle()
            val supportPromptEligible by mainViewModel.supportPromptEligible.collectAsStateWithLifecycle()
            val uriHandler = rememberSafeUriHandler()
            val navController = rememberNavController()
            val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
            // The support prompt is decided once per launch, and only while the dashboard is showing.
            LaunchedEffect(supportPromptEligible, currentRoute) {
                if (currentRoute != null) {
                    mainViewModel.onSupportPromptCheckpoint(onDashboard = currentRoute == Destinations.DASHBOARD)
                }
            }

            val isDarkTheme = when (themeType) {
                "light" -> false
                "dark" -> true
                else -> isSystemInDarkTheme()
            }

            GarageTheme(
                darkTheme = isDarkTheme,
                amoledDark = amoledDark,
                dynamicColor = dynamicColor,
                paletteId = appPalette,
            ) {
                GarageNavHost(
                    navController = navController,
                    mainViewModel = mainViewModel,
                    pendingDeepLink = pendingDeepLink,
                    onDeepLinkHandled = mainViewModel::clearPendingDeepLink,
                    isOnboardingCompleted = isOnboardingCompleted,
                )

                // Never stack the support prompt on top of the "What's new" dialog or over another screen.
                if (showBuyMeACoffeePrompt && whatsNew == null && currentRoute == Destinations.DASHBOARD) {
                    BuyMeACoffeeDialog(
                        onSupportClicked = {
                            mainViewModel.onBuyMeACoffeeClicked()
                            uriHandler.openUri("https://buymeacoffee.com/XimW7nXI1j")
                        },
                        onDontAskAgainClicked = {
                            mainViewModel.onBuyMeACoffeeDontAskAgain()
                        },
                        onMaybeLaterClicked = {
                            mainViewModel.onBuyMeACoffeeMaybeLater()
                        },
                    )
                }
            }
        }
    }

    // Handles the case where the activity is already running (e.g. app was already
    // open when a widget button was tapped) so the deep link still gets processed.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW && ConnectLink.looksLikeConnectLink(intent.dataString)) {
            // Relaunching from Recents redelivers the old intent: don't offer the link again.
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
                intent.dataString?.let(ConnectLinkInbox::offer)
                mainViewModel.openGarageSync()
            }
            // The link carries the app password: drop it from the activity's intent once handed over.
            setIntent(Intent(intent).setData(null))
            return
        }
        mainViewModel.handleDeepLinkIntent(
            intent.action,
            intent.getLongExtra(EXTRA_VEHICLE_ID, NO_VEHICLE_ID_EXTRA),
        )
    }

    companion object {
        const val ACTION_LOG_SERVICE = "com.fearmikey.garage.action.LOG_SERVICE"
        const val ACTION_LOG_FUEL = "com.fearmikey.garage.action.LOG_FUEL"
        const val ACTION_UPDATE_ODOMETER = "com.fearmikey.garage.action.UPDATE_ODOMETER"
        const val ACTION_OPEN_REMINDERS = "com.fearmikey.garage.action.OPEN_REMINDERS"
        const val ACTION_OPEN_DOCUMENTS = "com.fearmikey.garage.action.OPEN_DOCUMENTS"
        const val ACTION_OPEN_DRIVERS_LICENSE = "com.fearmikey.garage.action.OPEN_DRIVERS_LICENSE"
        /** "Start trip" launcher shortcut, and the Trip widget when it can't start by itself. */
        const val ACTION_START_TRIP = "com.fearmikey.garage.action.START_TRIP"
        const val EXTRA_VEHICLE_ID = "vehicleId"
        const val NO_VEHICLE_ID_EXTRA = -1L
    }
}
