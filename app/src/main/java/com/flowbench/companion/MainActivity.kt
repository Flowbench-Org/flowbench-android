package com.flowbench.companion

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowbench.companion.notifications.CompanionNotificationHelper
import com.flowbench.companion.notifications.NotificationDestination
import com.flowbench.companion.ui.components.ComputerSwitcherSheet
import com.flowbench.companion.ui.components.FlowBenchSnackbarHost
import com.flowbench.companion.ui.components.HighRateConfirmDialog
import com.flowbench.companion.ui.components.UpdateDialog
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.i18n.rememberAppStrings
import com.flowbench.companion.ui.screens.MonitorScreen
import com.flowbench.companion.ui.screens.OverviewScreen
import com.flowbench.companion.ui.screens.PluginHostScreen
import com.flowbench.companion.ui.screens.PluginsScreen
import com.flowbench.companion.ui.screens.ServersScreen
import com.flowbench.companion.ui.screens.SettingsScreen
import com.flowbench.companion.ui.screens.TasksScreen
import com.flowbench.companion.ui.theme.FlowBenchTheme
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.ui.wizard.SetupWizardScreen
import com.flowbench.companion.viewmodel.AppUiState
import com.flowbench.companion.viewmodel.ConnectionState
import com.flowbench.companion.viewmodel.FlowBenchViewModel
import com.flowbench.companion.viewmodel.MainTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val viewModel: FlowBenchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val strings = rememberAppStrings(
                language = state.language,
                i18nPack = state.activeI18nPlugin?.i18nData,
            )

            FlowBenchTheme(
                themeMode = state.themeMode,
                themeColor = state.themeColor,
                dynamicColor = state.dynamicColor,
            ) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    FlowBenchCompanionApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val rawDest = intent?.getStringExtra(CompanionNotificationHelper.EXTRA_DESTINATION)
        val dest = NotificationDestination.fromKey(rawDest) ?: return
        viewModel.handleNotificationDestination(dest)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setForeground(true)
    }

    override fun onStop() {
        super.onStop()
        viewModel.setForeground(false)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlowBenchCompanionApp(viewModel: FlowBenchViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSwitcherSheet by remember { mutableStateOf(false) }

    val initialNotifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted, fromUserToggle = false)
    }

    LaunchedEffect(state.showWizard, state.shouldRequestNotificationPermission) {
        if (!state.showWizard && state.shouldRequestNotificationPermission) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                viewModel.consumeInitialNotificationPermissionPrompt()
                initialNotifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.consumeInitialNotificationPermissionPrompt()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collectLatest { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                withDismissAction = true,
                duration = SnackbarDuration.Short,
            )
        }
    }

    val showMain = !state.showWizard || state.computers.isNotEmpty()
    val hasActivePlugin = state.activePlugin != null
    val isMainVisible = !state.showWizard && !state.showSettings && !hasActivePlugin
    var frozenMainState by remember { mutableStateOf(state) }
    if (isMainVisible) {
        frozenMainState = state
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (showMain) {
            val mainState = if (isMainVisible) state else frozenMainState
            val activePc = mainState.activeComputer
            val statusDotColor = when (mainState.connectionState) {
                ConnectionState.ONLINE -> sem.success
                ConnectionState.CONNECTING -> sem.warning
                ConnectionState.OFFLINE, ConnectionState.REVOKED -> sem.danger
            }
            var tabBackProgress by remember { mutableFloatStateOf(0f) }
            var tabBackEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

            PredictiveBackHandler(enabled = state.canNavigateBackInMain && isMainVisible) { progress ->
                try {
                    progress.collect { backEvent ->
                        tabBackProgress = backEvent.progress
                        tabBackEdge = backEvent.swipeEdge
                    }
                    tabBackProgress = 0f
                    viewModel.navigateBack()
                } catch (_: CancellationException) {
                    tabBackProgress = 0f
                }
            }

            Scaffold(
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                        ),
                        title = {
                            Surface(
                                onClick = { showSwitcherSheet = true },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusDotColor)
                                    )
                                    Column {
                                        Text(
                                            text = activePc?.pcName ?: "FlowBench",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val sub = buildString {
                                            if (activePc != null) {
                                                append(activePc.activeHost)
                                                append(" · ")
                                                when (mainState.connectionState) {
                                                    ConnectionState.ONLINE -> {
                                                        append(s.hostKindLabel(activePc.activeHostKind))
                                                        if (mainState.latencyMs != null) {
                                                            append(" · ${mainState.latencyMs}ms")
                                                        }
                                                    }
                                                    ConnectionState.CONNECTING -> append(s.l("连接中…", "Connecting…"))
                                                    ConnectionState.OFFLINE -> append(s.pcNotConnectedShort())
                                                    ConnectionState.REVOKED -> append(s.l("配对已失效", "Pairing revoked"))
                                                }
                                            }
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (mainState.connectionState == ConnectionState.OFFLINE ||
                                                    mainState.connectionState == ConnectionState.REVOKED
                                                ) {
                                                    sem.danger
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { viewModel.setShowSettings(true) }) {
                                Box {
                                    Icon(Icons.Rounded.Settings, contentDescription = s.l("设置", "Settings"))
                                    if (mainState.update.enabled && mainState.update.hasUpdate) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                    }
                                }
                            }
                        },
                    )
                },
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = mainState.currentTab == MainTab.OVERVIEW,
                            onClick = { viewModel.selectTab(MainTab.OVERVIEW) },
                            icon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                            label = { Text(s.l("概览", "Overview"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = mainState.currentTab == MainTab.TASKS,
                            onClick = { viewModel.selectTab(MainTab.TASKS) },
                            icon = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                            label = { Text(s.l("任务", "Tasks"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = mainState.currentTab == MainTab.SERVERS,
                            onClick = { viewModel.selectTab(MainTab.SERVERS) },
                            icon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
                            label = { Text(s.l("服务器", "Servers"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = mainState.currentTab == MainTab.MONITOR,
                            onClick = { viewModel.selectTab(MainTab.MONITOR) },
                            icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                            label = { Text(s.l("监控", "Monitor"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                        NavigationBarItem(
                            selected = mainState.currentTab == MainTab.PLUGINS,
                            onClick = { viewModel.selectTab(MainTab.PLUGINS) },
                            icon = { Icon(Icons.Rounded.Extension, contentDescription = null) },
                            label = { Text(s.l("插件", "Plugins"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                },
                snackbarHost = { FlowBenchSnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
            ) { innerPadding ->
                KeepAliveMainTabs(
                    state = mainState,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .graphicsLayer {
                            if (tabBackProgress > 0f) {
                                val scale = 1f - (tabBackProgress * 0.04f)
                                scaleX = scale
                                scaleY = scale
                                val direction = if (tabBackEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                                translationX = direction * tabBackProgress * 28.dp.toPx()
                                alpha = 1f - (tabBackProgress * 0.12f)
                            }
                        },
                )
            }
        }

        var wasShowingWizard by remember { mutableStateOf(state.showWizard) }
        val closingSettingsBehindWizard = wasShowingWizard && !state.showWizard && !state.showSettings
        SideEffect {
            wasShowingWizard = state.showWizard
        }

        AnimatedVisibility(
            visible = state.showSettings,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f),
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            ) { it },
            exit = if (closingSettingsBehindWizard) {
                ExitTransition.None
            } else {
                slideOutHorizontally(
                    animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
                ) { it }
            },
        ) {
            SettingsScreen(
                state = state,
                snackbarHostState = snackbarHostState,
                onBack = { viewModel.setShowSettings(false) },
                onSwitchComputer = viewModel::switchComputer,
                onRemoveComputer = viewModel::removeComputer,
                onAddComputer = viewModel::openAddComputerWizard,
                onSetPollInterval = viewModel::setPollIntervalMs,
                onSetThemeMode = viewModel::setThemeMode,
                onSetThemeColor = viewModel::setThemeColor,
                onSetDynamicColor = viewModel::setDynamicColor,
                onSetAppIcon = viewModel::setAppIcon,
                onSetLanguage = viewModel::setLanguage,
                onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                onSetLiveStatusNotificationEnabled = viewModel::setLiveStatusNotificationEnabled,
                onSetTaskAlertsEnabled = viewModel::setTaskAlertsEnabled,
                onSetConnectionAlertsEnabled = viewModel::setConnectionAlertsEnabled,
                onNotificationPermissionResult = { granted ->
                    viewModel.onNotificationPermissionResult(granted, fromUserToggle = true)
                },
                onSendTestNotification = viewModel::sendTestNotification,
                onOpenNotificationSettings = viewModel::openSystemNotificationSettings,
                onShowDesktopWindow = viewModel::showDesktopWindow,
                onOpenDesktopLogs = viewModel::openDesktopLogs,
                onCloseDesktopLogs = viewModel::closeDesktopLogs,
                onShutdownPc = { viewModel.shutdownDesktopPc(10) },
                onCancelShutdownPc = viewModel::cancelDesktopShutdown,
                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                onOpenUpdateDialog = viewModel::openUpdateDialog,
                onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                onSetChinaMirror = viewModel::setChinaMirrorEnabled,
                onOpenReleasesInBrowser = viewModel::openReleaseInBrowser,
                onDisableLanguagePack = { id -> viewModel.togglePluginEnabled(id, false) },
                onOpenPluginsTab = { viewModel.selectTab(MainTab.PLUGINS) },
            )
        }

        val activePlugin = state.activePlugin
        var lastOpenedPlugin by remember { mutableStateOf(activePlugin) }
        if (activePlugin != null) {
            lastOpenedPlugin = activePlugin
        }
        AnimatedVisibility(
            visible = activePlugin != null && !state.showWizard,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1.5f),
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            ) { it },
            exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
            ) { it },
        ) {
            val runningPlugin = activePlugin ?: lastOpenedPlugin
            if (runningPlugin != null) {
                val hostDelegate = remember(viewModel) { viewModel.createPluginHostDelegate() }
                PluginHostScreen(
                    plugin = runningPlugin,
                    pluginManager = viewModel.pluginManager,
                    statusSnapshot = viewModel.buildSanitizedStatusSnapshot(),
                    hostDelegate = hostDelegate,
                    snackbarHostState = snackbarHostState,
                    onBack = viewModel::closePlugin,
                )
            }
        }

        AnimatedVisibility(
            visible = state.showWizard,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(2f),
            enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            ) { it },
            exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing),
            ) { it },
        ) {
            SetupWizardScreen(
                isVisible = state.showWizard,
                canCancel = state.wizardCanCancel,
                pairState = state.wizardState,
                onPairQr = viewModel::pairFromQrText,
                onPairManual = viewModel::pairManual,
                onResetPairState = viewModel::resetWizardState,
                onFinish = viewModel::finishWizardAndEnter,
                onCancel = viewModel::cancelWizard,
            )
        }
    }

    // High-rate confirmation dialog (>500 QPS) — also shown when triggered by a plugin with control permission
    if (!state.showWizard && !state.showSettings) {
        state.pendingHighRate?.let { pending ->
            HighRateConfirmDialog(
                action = pending,
                onDismiss = viewModel::dismissHighRateDialog,
                onConfirm = viewModel::confirmHighRateDialog,
            )
        }
    }

    // Connected PC switcher bottom sheet
    if (isMainVisible && showSwitcherSheet) {
        ComputerSwitcherSheet(
            computers = state.computers,
            activeId = state.activeComputerId,
            onSelect = viewModel::switchComputer,
            onAddNew = viewModel::openAddComputerWizard,
            onDismiss = { showSwitcherSheet = false },
        )
    }

    // GitHub Releases update dialog
    if (!state.showWizard && state.update.showDialog) {
        UpdateDialog(
            update = state.update,
            onStartDownload = viewModel::startUpdateDownload,
            onCancelDownload = viewModel::cancelUpdateDownload,
            onInstallNow = viewModel::installDownloadedUpdate,
            onOpenPermissionSettings = viewModel::openUnknownSourcesSettings,
            onOpenInBrowser = viewModel::openReleaseInBrowser,
            onIgnoreVersion = viewModel::ignoreCurrentUpdate,
            onDismiss = viewModel::dismissUpdateDialog,
        )
    }
}

@Composable
private fun KeepAliveMainTabs(
    state: AppUiState,
    viewModel: FlowBenchViewModel,
    modifier: Modifier = Modifier,
) {
    val activeTab = state.currentTab
    var mountedTabs by remember { mutableStateOf(setOf(activeTab)) }
    if (activeTab !in mountedTabs) {
        mountedTabs = mountedTabs + activeTab
    }

    var settledTab by remember { mutableStateOf(activeTab) }
    var exitingTab by remember { mutableStateOf<MainTab?>(null) }
    var transitionDirection by remember { mutableIntStateOf(1) }
    val transitionProgress = remember { Animatable(1f) }

    val isStartingTransition = activeTab != settledTab
    val effectiveExitingTab = if (isStartingTransition) settledTab else exitingTab
    val effectiveDirection = if (isStartingTransition) {
        val slideBack = state.lastNavigationWasBack || activeTab.ordinal < settledTab.ordinal
        if (slideBack) -1 else 1
    } else {
        transitionDirection
    }

    LaunchedEffect(activeTab) {
        if (activeTab != settledTab) {
            val previous = settledTab
            val slideBack = state.lastNavigationWasBack || activeTab.ordinal < previous.ordinal
            transitionProgress.snapTo(0f)
            exitingTab = previous
            transitionDirection = if (slideBack) -1 else 1
            settledTab = activeTab
            try {
                transitionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                )
            } finally {
                if (exitingTab == previous) {
                    exitingTab = null
                }
            }
        }
    }

    val tabBackground = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier.clipToBounds(),
    ) {
        MainTab.entries.forEach { tab ->
            if (tab !in mountedTabs) return@forEach
            val isActive = tab == activeTab
            val isExiting = tab == effectiveExitingTab && !isActive
            var frozenTabState by remember(tab) { mutableStateOf(state) }
            if (isActive) {
                frozenTabState = state
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (isActive) 1f else if (isExiting) 0.5f else 0f)
                    .then(if (isActive) Modifier else Modifier.clearAndSetSemantics {})
                    .graphicsLayer {
                        val p = if (isStartingTransition) 0f else transitionProgress.value
                        when {
                            isActive -> {
                                if (effectiveExitingTab != null) {
                                    alpha = (p * 1.4f).coerceAtMost(1f)
                                    translationX = effectiveDirection * (1f - p) * (size.width * 0.08f)
                                } else {
                                    alpha = 1f
                                    translationX = 0f
                                }
                            }

                            isExiting -> {
                                alpha = 1f - (p * 0.35f)
                                translationX = -effectiveDirection * p * (size.width * 0.05f)
                            }

                            else -> {
                                alpha = 0f
                                translationX = size.width * 2f
                            }
                        }
                    }
                    .background(tabBackground),
            ) {
                MainTabContent(
                    tab = tab,
                    state = frozenTabState,
                    viewModel = viewModel,
                )
            }
        }
    }
}

@Composable
private fun MainTabContent(
    tab: MainTab,
    state: AppUiState,
    viewModel: FlowBenchViewModel,
) {
    when (tab) {
        MainTab.OVERVIEW -> {
            val agentItems = state.status?.agents?.items
            val runningAgentIds = remember(agentItems) {
                agentItems
                    ?.filter { it.job.state.lowercase() in setOf("running", "starting") }
                    ?.map { it.agentId }
                    .orEmpty()
            }
            val pausedAgentIds = remember(agentItems) {
                agentItems
                    ?.filter { it.job.state.lowercase() == "paused" }
                    ?.map { it.agentId }
                    .orEmpty()
            }
            val activeOrPausedAgentIds = remember(agentItems) {
                agentItems
                    ?.filter { it.job.state.lowercase() in setOf("running", "starting", "paused") }
                    ?.map { it.agentId }
                    .orEmpty()
            }
            OverviewScreen(
                state = state,
                onRetryConnect = viewModel::refreshNow,
                onRepairQr = viewModel::openAddComputerWizard,
                onStartLocalStress = { viewModel.startLocalStress(false) },
                onPauseLocalStress = viewModel::pauseLocalStress,
                onResumeLocalStress = viewModel::resumeLocalStress,
                onStopLocalStress = viewModel::stopLocalStress,
                onOpenTasks = { viewModel.selectTab(MainTab.TASKS) },
                onOpenServers = { viewModel.selectTab(MainTab.SERVERS) },
                onOpenMonitor = { viewModel.selectTab(MainTab.MONITOR) },
                onPauseAllRunningServers = { viewModel.pauseServerAgents(runningAgentIds) },
                onResumeAllPausedServers = { viewModel.resumeServerAgents(pausedAgentIds) },
                onStopAllRunningServers = { viewModel.stopServerAgents(activeOrPausedAgentIds) },
            )
        }

        MainTab.TASKS -> {
            TasksScreen(
                state = state,
                onStartLocalStress = { viewModel.startLocalStress(false) },
                onPauseLocalStress = viewModel::pauseLocalStress,
                onResumeLocalStress = viewModel::resumeLocalStress,
                onStopLocalStress = viewModel::stopLocalStress,
                onHostCollab = viewModel::hostCollabSession,
                onStartCollabBroadcast = { viewModel.startCollabBroadcast(false) },
                onStopCollabBroadcast = viewModel::stopCollabBroadcast,
                onCloseCollabSession = viewModel::closeCollabSession,
                onMessage = viewModel::emitMessage,
                onRetryConnect = viewModel::refreshNow,
                onRepairQr = viewModel::openAddComputerWizard,
            )
        }

        MainTab.SERVERS -> {
            ServersScreen(
                state = state,
                onRefreshAgents = viewModel::refreshServerAgents,
                onToggleSelect = viewModel::toggleAgentSelection,
                onSelectAllOnline = viewModel::selectAllOnlineAgents,
                onSelectAgentIds = viewModel::selectAgentIds,
                onUnselectAgentIds = viewModel::unselectAgentIds,
                onClearSelection = viewModel::clearAgentSelection,
                onStartAgents = { ids -> viewModel.startServerAgents(ids, false) },
                onPauseAgents = viewModel::pauseServerAgents,
                onResumeAgents = viewModel::resumeServerAgents,
                onStopAgents = viewModel::stopServerAgents,
                onOpenAgentMonitor = viewModel::openMonitorForAgent,
                onRetryConnect = viewModel::refreshNow,
                onRepairQr = viewModel::openAddComputerWizard,
            )
        }

        MainTab.MONITOR -> {
            MonitorScreen(
                state = state,
                onSelectSource = viewModel::setMonitorSource,
                onSelectWindow = viewModel::setMonitorWindow,
                onTogglePaused = viewModel::toggleMonitorPaused,
                onRetryConnect = viewModel::refreshNow,
                onRepairQr = viewModel::openAddComputerWizard,
            )
        }

        MainTab.PLUGINS -> {
            PluginsScreen(
                state = state,
                onImportPluginUri = viewModel::importPluginFromUri,
                onOpenPlugin = viewModel::openPlugin,
                onTogglePluginEnabled = viewModel::togglePluginEnabled,
                onRemovePlugin = viewModel::removePlugin,
                onRefreshMarket = { viewModel.refreshPluginMarket(manual = true) },
                onInstallMarketPlugin = viewModel::installMarketPlugin,
            )
        }
    }
}
