package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.UpdateCheckState
import com.example.data.configureAppCheck
import com.example.ui.NavigatorViewModel
import com.example.ui.components.UpdateNotificationBanner
import com.example.ui.screens.ArCameraScreen
import com.example.ui.screens.MapScreen
import com.example.ui.screens.SignsJournalScreen
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.NavigatorTheme
import com.example.ui.theme.RouteCyan
import com.example.ui.theme.RouteCyanContainer
import com.example.ui.theme.TextSecondary

private object NavRoutes {
    const val MAP = "map"
    const val AR_CAMERA = "ar_camera"
    const val SIGNS = "signs"
}

private data class BottomTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check configuration with launch intent before UI/ViewModels/Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            NavigatorTheme(darkTheme = true) {
                NavigatorAppShell()
            }
        }
    }
}

@Composable
private fun NavigatorAppShell(
    viewModel: NavigatorViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.startSensors()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopSensors()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopSensors()
        }
    }

    val tabs = listOf(
        BottomTab(NavRoutes.MAP, R.string.nav_map, Icons.Rounded.Map, Icons.Outlined.Map, "tab_map"),
        BottomTab(NavRoutes.AR_CAMERA, R.string.nav_ar_camera, Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt, "tab_ar_camera"),
        BottomTab(NavRoutes.SIGNS, R.string.nav_signs, Icons.Rounded.Warning, Icons.Outlined.WarningAmber, "tab_signs"),
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NavRoutes.MAP

    Scaffold(
        containerColor = CockpitVoid,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(
                containerColor = CockpitSurface,
                contentColor = RouteCyan,
                windowInsets = WindowInsets.navigationBars,
            ) {
                tabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (currentRoute != tab.route) {
                                navController.navigate(tab.route) {
                                    popUpTo(NavRoutes.MAP) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        modifier = Modifier.testTag(tab.testTag),
                        icon = {
                            val alertsCount = state.signHistory.size + state.trafficLightHistory.size
                            val hasUpdate = state.updateCheckState is UpdateCheckState.UpdateAvailable
                            if (tab.route == NavRoutes.SIGNS && (alertsCount > 0 || hasUpdate)) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = RouteCyan, contentColor = CockpitVoid) {
                                            Text(if (hasUpdate) "!" else alertsCount.coerceAtMost(99).toString())
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes),
                                )
                            }
                        },
                        label = { Text(stringResource(tab.labelRes)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = RouteCyan,
                            selectedTextColor = RouteCyan,
                            indicatorColor = RouteCyanContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .consumeWindowInsets(innerPadding),
        ) {
            NavHost(
                navController = navController,
                startDestination = NavRoutes.MAP,
            ) {
                composable(NavRoutes.MAP) {
                    MapScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenArCamera = {
                            navController.navigate(NavRoutes.AR_CAMERA) {
                                popUpTo(NavRoutes.MAP) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable(NavRoutes.AR_CAMERA) {
                    ArCameraScreen(
                        state = state,
                        viewModel = viewModel,
                        onBackToMap = {
                            navController.navigate(NavRoutes.MAP) {
                                popUpTo(NavRoutes.MAP) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable(NavRoutes.SIGNS) {
                    SignsJournalScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenArCamera = {
                            navController.navigate(NavRoutes.AR_CAMERA) {
                                popUpTo(NavRoutes.MAP) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }

            // Automatic floating notification banner when a newer release is found on GitHub
            val availableUpdate = state.updateCheckState as? UpdateCheckState.UpdateAvailable
            AnimatedVisibility(
                visible = availableUpdate != null && !state.isUpdateBannerDismissed,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .widthIn(max = 560.dp)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                availableUpdate?.let { update ->
                    UpdateNotificationBanner(
                        update = update,
                        downloadState = state.updateDownloadState,
                        onStartDownload = viewModel::startUpdateDownload,
                        onInstallUpdate = viewModel::installDownloadedUpdate,
                        onDismiss = viewModel::dismissUpdateBanner,
                    )
                }
            }
        }
    }
}
