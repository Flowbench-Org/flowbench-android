package com.flowbench.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowbench.companion.ui.components.ComputerSwitcherSheet
import com.flowbench.companion.ui.components.FlowBenchSnackbarHost
import com.flowbench.companion.ui.components.HighRateConfirmDialog
import com.flowbench.companion.ui.components.UpdateDialog
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.i18n.rememberAppStrings
import com.flowbench.companion.ui.screens.MonitorScreen
import com.flowbench.companion.ui.screens.OverviewScreen
import com.flowbench.companion.ui.screens.ServersScreen
import com.flowbench.companion.ui.screens.SettingsScreen
import com.flowbench.companion.ui.screens.TasksScreen
import com.flowbench.companion.ui.theme.FlowBenchTheme
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.ui.wizard.SetupWizardScreen
import com.flowbench.companion.viewmodel.ConnectionState
import com.flowbench.companion.viewmodel.FlowBenchViewModel
import com.flowbench.companion.viewmodel.MainTab

class MainActivity : ComponentActivity() {
    private val viewModel: FlowBenchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val strings = rememberAppStrings(state.language)

            FlowBenchTheme(
                themeMode = state.themeMode,
                dynamicColor = state.dynamicColor,
            ) {
                CompositionLocalProvider(LocalAppStrings provides strings) {
                    FlowBenchCompanionApp(viewModel = viewModel)
                }
            }
        }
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

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                withDismissAction = true,
                duration = SnackbarDuration.Short,
            )
        }
    }

    // First-run or "Pair new PC" Setup Wizard
    if (state.showWizard) {
        SetupWizardScreen(
            canCancel = state.wizardCanCancel,
            pairState = state.wizardState,
            onPairQr = viewModel::pairFromQrText,
            onPairManual = viewModel::pairManual,
            onResetPairState = viewModel::resetWizardState,
            onFinish = viewModel::finishWizardAndEnter,
            onCancel = viewModel::cancelWizard,
        )
        return
    }

    // Settings screen
    if (state.showSettings) {
        SettingsScreen(
            state = state,
            snackbarHostState = snackbarHostState,
            onBack = { viewModel.setShowSettings(false) },
            onSwitchComputer = viewModel::switchComputer,
            onRemoveComputer = viewModel::removeComputer,
            onAddComputer = viewModel::openAddComputerWizard,
            onSetPollInterval = viewModel::setPollIntervalMs,
            onSetThemeMode = viewModel::setThemeMode,
            onSetDynamicColor = viewModel::setDynamicColor,
            onSetLanguage = viewModel::setLanguage,
            onShowDesktopWindow = viewModel::showDesktopWindow,
            onOpenDesktopLogs = viewModel::openDesktopLogs,
            onCloseDesktopLogs = viewModel::closeDesktopLogs,
            onShutdownPc = { viewModel.shutdownDesktopPc(10) },
            onCancelShutdownPc = viewModel::cancelDesktopShutdown,
            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
            onOpenUpdateDialog = viewModel::openUpdateDialog,
            onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
            onOpenReleasesInBrowser = viewModel::openReleaseInBrowser,
        )
        if (state.update.showDialog) {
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
        return
    }

    val activePc = state.activeComputer
    val statusDotColor = when (state.connectionState) {
        ConnectionState.ONLINE -> sem.success
        ConnectionState.CONNECTING -> sem.warning
        ConnectionState.OFFLINE, ConnectionState.REVOKED -> sem.danger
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
                                        append(s.hostKindLabel(activePc.activeHostKind))
                                    }
                                    if (state.connectionState == ConnectionState.ONLINE && state.latencyMs != null) {
                                        append(" · ${state.latencyMs}ms")
                                    }
                                }
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            if (state.update.enabled && state.update.hasUpdate) {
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
                    selected = state.currentTab == MainTab.OVERVIEW,
                    onClick = { viewModel.selectTab(MainTab.OVERVIEW) },
                    icon = { Icon(Icons.Rounded.Dashboard, contentDescription = null) },
                    label = { Text(s.l("概览", "Overview")) },
                )
                NavigationBarItem(
                    selected = state.currentTab == MainTab.TASKS,
                    onClick = { viewModel.selectTab(MainTab.TASKS) },
                    icon = { Icon(Icons.Rounded.Speed, contentDescription = null) },
                    label = { Text(s.l("任务", "Tasks")) },
                )
                NavigationBarItem(
                    selected = state.currentTab == MainTab.SERVERS,
                    onClick = { viewModel.selectTab(MainTab.SERVERS) },
                    icon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
                    label = { Text(s.l("服务器", "Servers")) },
                )
                NavigationBarItem(
                    selected = state.currentTab == MainTab.MONITOR,
                    onClick = { viewModel.selectTab(MainTab.MONITOR) },
                    icon = { Icon(Icons.Rounded.MonitorHeart, contentDescription = null) },
                    label = { Text(s.l("监控", "Monitor")) },
                )
            }
        },
        snackbarHost = { FlowBenchSnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.currentTab) {
                MainTab.OVERVIEW -> {
                    val runningAgentIds = state.status?.agents?.items
                        ?.filter { it.job.state.lowercase() in setOf("running", "starting") }
                        ?.map { it.agentId }
                        .orEmpty()
                    val pausedAgentIds = state.status?.agents?.items
                        ?.filter { it.job.state.lowercase() == "paused" }
                        ?.map { it.agentId }
                        .orEmpty()
                    val activeOrPausedAgentIds = state.status?.agents?.items
                        ?.filter { it.job.state.lowercase() in setOf("running", "starting", "paused") }
                        ?.map { it.agentId }
                        .orEmpty()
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
                        onStopCollabBroadcast = viewModel::stopCollabBroadcast,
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
                    )
                }

                MainTab.MONITOR -> {
                    MonitorScreen(
                        state = state,
                        onSelectSource = viewModel::setMonitorSource,
                        onSelectWindow = viewModel::setMonitorWindow,
                        onTogglePaused = viewModel::toggleMonitorPaused,
                    )
                }
            }
        }
    }

    // High-rate confirmation dialog (>500 QPS)
    state.pendingHighRate?.let { pending ->
        HighRateConfirmDialog(
            action = pending,
            onDismiss = viewModel::dismissHighRateDialog,
            onConfirm = viewModel::confirmHighRateDialog,
        )
    }

    // Connected PC switcher bottom sheet
    if (showSwitcherSheet) {
        ComputerSwitcherSheet(
            computers = state.computers,
            activeId = state.activeComputerId,
            onSelect = viewModel::switchComputer,
            onAddNew = viewModel::openAddComputerWizard,
            onDismiss = { showSwitcherSheet = false },
        )
    }

    // GitHub Releases update dialog
    if (state.update.showDialog) {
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
