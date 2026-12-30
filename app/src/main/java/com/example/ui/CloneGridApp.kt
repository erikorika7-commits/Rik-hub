package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.CloneInstanceEntity
import androidx.compose.ui.platform.LocalContext
import com.example.ui.screens.CloneEditorSheet
import com.example.ui.screens.CloudScreen
import com.example.ui.screens.ContainerScreen
import com.example.ui.screens.GridScreen
import com.example.ui.screens.OpsAiScreen
import com.example.ui.screens.RecoveryScreen
import com.example.ui.screens.SettingsScreen

private const val ROUTE_GRID = "grid"
private const val ROUTE_RECOVERY = "recovery"
private const val ROUTE_AI = "ai"
private const val ROUTE_CLOUD = "cloud"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_CONTAINER = "container/{cloneId}"

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    NavTab(ROUTE_GRID, R.string.nav_grid, Icons.Rounded.GridView, Icons.Outlined.GridView),
    NavTab(ROUTE_RECOVERY, R.string.nav_recovery, Icons.Rounded.Shield, Icons.Outlined.Shield),
    NavTab(ROUTE_AI, R.string.nav_ai, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTab(ROUTE_CLOUD, R.string.nav_cloud, Icons.Rounded.Cloud, Icons.Outlined.Cloud),
    NavTab(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun CloneGridApp(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isInContainer = currentRoute?.startsWith("container/") == true

    val clones by viewModel.clones.collectAsStateWithLifecycle()
    val recoveryEvents by viewModel.recoveryEvents.collectAsStateWithLifecycle()
    val hosts by viewModel.cloudHosts.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val watchdogPulse by viewModel.watchdogPulse.collectAsStateWithLifecycle()
    val telemetry by viewModel.deviceTelemetry.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val vaultSizeKb by viewModel.vaultSizeKb.collectAsStateWithLifecycle()
    val pingingHostIds by viewModel.pingingHostIds.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val fleetBriefState by viewModel.fleetBriefState.collectAsStateWithLifecycle()
    val tuningState by viewModel.tuningState.collectAsStateWithLifecycle()
    val snapshotInsightState by viewModel.snapshotInsightState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isChatBusy by viewModel.isChatBusy.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val snackbarHostState = remember { SnackbarHostState() }
    var editorVisible by remember { mutableStateOf(false) }
    var editingClone by remember { mutableStateOf<CloneInstanceEntity?>(null) }

    val activeIssueCount = remember(clones) { clones.count { it.cloneStatus.isIssue } }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.dismissBanner()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = if (isInContainer) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isInContainer && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = backStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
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
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        issueCount = activeIssueCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (!isInContainer && currentRoute == ROUTE_GRID) {
                    FloatingActionButton(
                        onClick = {
                            editingClone = null
                            editorVisible = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_new_clone")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.action_new_clone)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isInContainer && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TopTabs.forEach { tab ->
                            val selected = backStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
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
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        issueCount = activeIssueCount
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_tab_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentWidthModifier = if (isInContainer) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .widthIn(max = 960.dp)
                            .fillMaxSize()
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_GRID,
                        modifier = contentWidthModifier
                    ) {
                        composable(ROUTE_GRID) {
                            GridScreen(
                                clones = clones,
                                hosts = hosts,
                                telemetry = telemetry,
                                watchdogPulse = watchdogPulse,
                                selectedFilter = selectedFilter,
                                isGridLayout = preferences.isGridLayout,
                                globalWatchdogEnabled = preferences.globalWatchdogEnabled,
                                onSelectFilter = viewModel::setFilter,
                                onToggleLayout = { viewModel.setGridLayout(!preferences.isGridLayout) },
                                onLaunchClone = { clone ->
                                    navController.navigate("container/${clone.id}")
                                },
                                onEditClone = { clone ->
                                    editingClone = clone
                                    editorVisible = true
                                },
                                onCreateClone = {
                                    editingClone = null
                                    editorVisible = true
                                },
                                onSetStatus = viewModel::setCloneStatus,
                                onRestartClone = viewModel::restartClone,
                                onDeleteClone = viewModel::deleteClone,
                                onInjectFault = viewModel::triggerDiagnosticFault,
                                onStartAll = viewModel::startAllClones,
                                onPauseAll = viewModel::pauseAllClones,
                                onHealthSweep = viewModel::runManualHealthSweep
                            )
                        }

                        composable(ROUTE_RECOVERY) {
                            RecoveryScreen(
                                clones = clones,
                                events = recoveryEvents,
                                preferences = preferences,
                                watchdogPulse = watchdogPulse,
                                onToggleWatchdog = viewModel::setGlobalWatchdogEnabled,
                                onChangeFreezeTimeout = viewModel::setFreezeTimeoutSec,
                                onChangeWhiteThreshold = viewModel::setWhiteScreenThresholdPct,
                                onChangeBackoffSec = viewModel::setAutoRecoveryBackoffSec,
                                onRunSweep = viewModel::runManualHealthSweep,
                                onInjectFault = viewModel::triggerDiagnosticFault,
                                onClearLogs = viewModel::clearRecoveryLogs
                            )
                        }

                        composable(ROUTE_AI) {
                            OpsAiScreen(
                                clones = clones,
                                fleetBriefState = fleetBriefState,
                                tuningState = tuningState,
                                snapshotInsightState = snapshotInsightState,
                                chatMessages = chatMessages,
                                isChatBusy = isChatBusy,
                                chatError = chatError,
                                onGenerateBrief = viewModel::generateFleetBrief,
                                onGenerateTuning = viewModel::generateRecoveryTuningPlan,
                                onApplyTuning = viewModel::applyTuningPlan,
                                onInspectSnapshot = { clone -> viewModel.inspectCloneSnapshot(context, clone) },
                                onSendMessage = viewModel::sendChatMessage,
                                onClearChat = viewModel::clearChat
                            )
                        }

                        composable(ROUTE_CLOUD) {
                            CloudScreen(
                                hosts = hosts,
                                clones = clones,
                                telemetry = telemetry,
                                pingingHostIds = pingingHostIds,
                                onAddHost = viewModel::addCloudHost,
                                onPingHost = viewModel::pingCloudHost,
                                onDeleteHost = viewModel::deleteCloudHost
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                preferences = preferences,
                                vaultSizeKb = vaultSizeKb,
                                onChangeTheme = viewModel::setThemeMode,
                                onChangeThumbnailRefresh = viewModel::setThumbnailRefreshSec,
                                onClearThumbnails = viewModel::clearThumbnailCache
                            )
                        }

                        composable(
                            route = ROUTE_CONTAINER,
                            arguments = listOf(navArgument("cloneId") { type = NavType.StringType })
                        ) { entry ->
                            val cloneId = entry.arguments?.getString("cloneId")
                            val clone = clones.firstOrNull { it.id == cloneId }
                            if (clone != null) {
                                ContainerScreen(
                                    clone = clone,
                                    thumbnailRefreshSec = preferences.thumbnailRefreshSec,
                                    recoveryCommands = viewModel.recoveryCommands,
                                    onBack = { navController.popBackStack() },
                                    onRegisterActive = viewModel::registerContainerActive,
                                    onUnregisterActive = viewModel::unregisterContainerActive,
                                    onHeartbeat = viewModel::onWebViewHeartbeat,
                                    onFrameCaptured = viewModel::processContainerFrame,
                                    onRenderCrash = viewModel::reportRenderProcessCrash,
                                    onRestartClone = viewModel::restartClone,
                                    onSetStatus = viewModel::setCloneStatus,
                                    onInjectFault = viewModel::triggerDiagnosticFault
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editorVisible) {
        CloneEditorSheet(
            editingClone = editingClone,
            nextSlotIndex = (clones.maxOfOrNull { it.slotIndex } ?: -1) + 1,
            hosts = hosts,
            defaultFreezeTimeoutSec = preferences.defaultFreezeTimeoutSec,
            onDismiss = { editorVisible = false },
            onSave = { existingId, name, accountLabel, mode, targetUrl, nodeId, profile, autoRecovery, freezeTimeout, artKey ->
                viewModel.createOrUpdateClone(
                    existingId = existingId,
                    name = name,
                    accountLabel = accountLabel,
                    mode = mode,
                    targetUrl = targetUrl,
                    nodeId = nodeId,
                    profile = profile,
                    autoRecoveryEnabled = autoRecovery,
                    freezeTimeoutSec = freezeTimeout,
                    previewArtKey = artKey
                )
                editorVisible = false
            }
        )
    }
}

@Composable
private fun TabIconWithBadge(
    tab: NavTab,
    selected: Boolean,
    issueCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab.route == ROUTE_RECOVERY && issueCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                    Text("$issueCount")
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
}
