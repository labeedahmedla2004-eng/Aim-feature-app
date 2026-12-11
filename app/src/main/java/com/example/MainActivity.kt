package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.VanguardViewModel
import com.example.ui.drills.DrillArenaScreen
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.CoachScreen
import com.example.ui.screens.CrosshairCustomizerScreen
import com.example.ui.screens.HudAndDocsScreen
import com.example.ui.screens.TrainHubScreen
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.TacticalSurface
import com.example.ui.theme.VanguardAimTheme

const val ROUTE_TRAIN = "train"
const val ROUTE_CROSSHAIR = "crosshair"
const val ROUTE_COACH = "coach"
const val ROUTE_ANALYTICS = "analytics"
const val ROUTE_HUD_DOCS = "hud_docs"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    NavTab(ROUTE_TRAIN, "Train", Icons.Filled.GpsFixed, Icons.Outlined.GpsFixed),
    NavTab(ROUTE_CROSSHAIR, "Reticle", Icons.Filled.CenterFocusStrong, Icons.Outlined.CenterFocusStrong),
    NavTab(ROUTE_COACH, "Coach", Icons.Filled.Psychology, Icons.Outlined.Psychology),
    NavTab(ROUTE_ANALYTICS, "Stats", Icons.Filled.Analytics, Icons.Outlined.Analytics),
    NavTab(ROUTE_HUD_DOCS, "HUD", Icons.Filled.Layers, Icons.Outlined.Layers)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VanguardAimTheme {
                VanguardAimRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VanguardAimRoot(viewModel: VanguardViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val activeDrill = uiState.activeDrillConfig

    // Full-screen interactive drill arena when a drill is active
    if (activeDrill != null) {
        DrillArenaScreen(
            config = activeDrill,
            crosshairConfig = uiState.preferences.crosshairConfig,
            hapticsEnabled = uiState.preferences.hapticsEnabled,
            selectedWeaponIndex = uiState.selectedWeaponIndex,
            onSessionCompleted = { viewModel.saveCompletedSession(it) },
            onSaveCalibrationDelta = { viewModel.saveCalibrationProfile(it) },
            onExit = { viewModel.exitActiveDrill() }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_TRAIN

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                val context = LocalContext.current
                val lifecycleOwner = LocalLifecycleOwner.current
                var canDraw by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            canDraw = Settings.canDrawOverlays(context)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }
                val overlayOn = uiState.preferences.overlayActive && canDraw
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "VANGUARD AIM",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = ElectricCyan
                        )
                    },
                    actions = {
                        Surface(
                            onClick = {
                                if (!canDraw) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    context.startActivity(intent)
                                } else if (overlayOn) {
                                    com.example.overlay.FloatingOverlayService.stop(context)
                                    viewModel.setOverlayActiveFlag(false)
                                } else {
                                    com.example.overlay.FloatingOverlayService.start(context)
                                    viewModel.setOverlayActiveFlag(true)
                                }
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (overlayOn) CyanContainer else TacticalSurface,
                            border = BorderStroke(
                                1.dp,
                                if (overlayOn) ElectricCyan else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .testTag("topbar_overlay_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = "Toggle display overlay",
                                    tint = if (overlayOn) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (overlayOn) "HUD ON" else "OVERLAY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (overlayOn) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = TacticalSurface
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = TacticalSurface) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = TacticalSurface) {
                        TopTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer
                                )
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_TRAIN,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        composable(ROUTE_TRAIN) {
                            TrainHubScreen(
                                uiState = uiState,
                                onSelectDrillType = viewModel::selectDrillType,
                                onSelectDifficulty = viewModel::selectDifficulty,
                                onSelectDuration = viewModel::setDurationSeconds,
                                onTargetSizeChanged = viewModel::setTargetSizeScale,
                                onSpeedChanged = viewModel::setMovementSpeedScale,
                                onSelectWeaponIndex = viewModel::setSelectedWeaponIndex,
                                onToggleSnapAssist = viewModel::toggleDraftSnapAssist,
                                onSnapStrengthChanged = viewModel::setSnapAssistStrength,
                                onLaunchDrill = viewModel::launchConfiguredDrill,
                                onLaunchRecommended = {
                                    viewModel.launchRecommendedDrill(uiState.coachReport.recommendation.recommendedDrill)
                                },
                                onLaunchQuickWarmup = { warmupConfig ->
                                    viewModel.launchRecommendedDrill(warmupConfig)
                                }
                            )
                        }
                        composable(ROUTE_CROSSHAIR) {
                            CrosshairCustomizerScreen(
                                uiState = uiState,
                                onApplyCrosshairConfig = viewModel::applyCrosshairConfig,
                                onSavePreset = viewModel::saveCrosshairPreset,
                                onDeletePreset = viewModel::deleteCrosshairPreset
                            )
                        }
                        composable(ROUTE_COACH) {
                            CoachScreen(
                                uiState = uiState,
                                onLaunchRecommendedDrill = viewModel::launchRecommendedDrill,
                                onAddCalibrationProfile = viewModel::saveCalibrationProfile,
                                onDeleteCalibrationProfile = viewModel::deleteCalibrationProfile
                            )
                        }
                        composable(ROUTE_ANALYTICS) {
                            AnalyticsScreen(
                                uiState = uiState,
                                onDeleteSession = viewModel::deleteSession,
                                onGoToTrain = {
                                    navController.navigate(ROUTE_TRAIN) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                        composable(ROUTE_HUD_DOCS) {
                            HudAndDocsScreen(
                                uiState = uiState,
                                onUpdateOverlayFields = viewModel::updateOverlayFields,
                                onSetOverlayActive = viewModel::setOverlayActiveFlag,
                                onSetCrosshairStyle = viewModel::setCrosshairStyle,
                                onSetCrosshairColorIndex = viewModel::setCrosshairColorIndex,
                                onSetHapticsEnabled = viewModel::setHapticsEnabled,
                                onSetDailyGoal = viewModel::setDailyGoal,
                                onUpdateReminders = viewModel::updateReminders,
                                onToggleSnapAssistOptIn = viewModel::toggleDraftSnapAssist,
                                onOpenCrosshairLab = {
                                    navController.navigate(ROUTE_CROSSHAIR) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onClearAllData = viewModel::clearAllLocalData
                            )
                        }
                    }
                }
            }
        }
    }
}
