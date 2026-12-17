package com.flowbench.companion.viewmodel

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.flowbench.companion.BuildConfig
import com.flowbench.companion.data.ApkInstaller
import com.flowbench.companion.data.AppLanguage
import com.flowbench.companion.data.AppUpdater
import com.flowbench.companion.data.CandidateHost
import com.flowbench.companion.data.CompanionApi
import com.flowbench.companion.data.CompanionApiException
import com.flowbench.companion.data.CompanionStorage
import com.flowbench.companion.data.GITHUB_RELEASES_URL
import com.flowbench.companion.data.MonitorResponse
import com.flowbench.companion.data.PairedComputer
import com.flowbench.companion.data.PairingQrPayload
import com.flowbench.companion.data.ReleaseInfo
import com.flowbench.companion.data.StatusResponse
import com.flowbench.companion.data.ThemeMode
import com.flowbench.companion.data.UpdateVerificationException
import com.flowbench.companion.data.cleanupOldUpdates
import com.flowbench.companion.data.isNewerVersion
import com.flowbench.companion.data.isVerifiedApkFile
import com.flowbench.companion.data.parsePairingQr
import com.flowbench.companion.data.sanitizeTagForFilename
import com.flowbench.companion.data.updatesCacheDir
import com.flowbench.companion.ui.i18n.AppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

enum class ConnectionState {
    CONNECTING,
    ONLINE,
    OFFLINE,
    REVOKED,
}

enum class MainTab {
    OVERVIEW,
    TASKS,
    SERVERS,
    MONITOR,
}

sealed interface PendingHighRateAction {
    data class LocalStress(val rate: Double, val targets: List<String>) : PendingHighRateAction
    data class ServerAgents(val agentIds: List<String>, val rate: Double, val targets: List<String>) :
        PendingHighRateAction
}

data class WizardPairState(
    val busy: Boolean = false,
    val statusLog: List<String> = emptyList(),
    val error: String? = null,
    val errorCode: String? = null,
    val pairedPc: PairedComputer? = null,
    val latencyMs: Long? = null,
)

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    NEED_INSTALL_PERMISSION,
    ERROR,
}

data class UpdateUiState(
    val enabled: Boolean = BuildConfig.ENABLE_IN_APP_UPDATER,
    val autoCheckEnabled: Boolean = true,
    val status: UpdateStatus = UpdateStatus.IDLE,
    val release: ReleaseInfo? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedFilePath: String? = null,
    val error: String? = null,
    val showDialog: Boolean = false,
) {
    val hasUpdate: Boolean
        get() = release != null && status in setOf(
            UpdateStatus.AVAILABLE,
            UpdateStatus.DOWNLOADING,
            UpdateStatus.READY_TO_INSTALL,
            UpdateStatus.NEED_INSTALL_PERMISSION,
            UpdateStatus.ERROR,
        )
}

data class AppUiState(
    val computers: List<PairedComputer> = emptyList(),
    val activeComputerId: String? = null,
    val showWizard: Boolean = true,
    val wizardCanCancel: Boolean = false,
    val wizardReturnToSettings: Boolean = false,
    val wizardState: WizardPairState = WizardPairState(),
    val currentTab: MainTab = MainTab.OVERVIEW,
    val tabBackStack: List<MainTab> = emptyList(),
    val lastNavigationWasBack: Boolean = false,
    val showSettings: Boolean = false,
    val connectionState: ConnectionState = ConnectionState.CONNECTING,
    val connectionError: String? = null,
    val latencyMs: Long? = null,
    val status: StatusResponse? = null,
    val monitor: MonitorResponse? = null,
    val monitorSource: String = "",
    val monitorWindow: Int = 60,
    val monitorPaused: Boolean = false,
    val selectedAgentIds: Set<String> = emptySet(),
    val actionBusy: Boolean = false,
    val pendingHighRate: PendingHighRateAction? = null,
    val showLogsDialog: Boolean = false,
    val logsLoading: Boolean = false,
    val logsLines: List<String> = emptyList(),
    val shutdownScheduled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val language: AppLanguage = AppLanguage.AUTO,
    val pollIntervalMs: Long = 1500L,
    val update: UpdateUiState = UpdateUiState(),
) {
    val activeComputer: PairedComputer?
        get() = computers.firstOrNull { it.id == activeComputerId } ?: computers.firstOrNull()

    val canNavigateBackInMain: Boolean
        get() = showSettings || tabBackStack.isNotEmpty() || currentTab != MainTab.OVERVIEW
}

internal fun pushTabBackStack(
    currentTab: MainTab,
    backStack: List<MainTab>,
    targetTab: MainTab,
): List<MainTab> {
    if (targetTab == currentTab) return backStack
    if (targetTab == MainTab.OVERVIEW) return emptyList()
    return (backStack - targetTab) + currentTab
}

class FlowBenchViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = CompanionStorage(application)
    private val api = CompanionApi()
    private val updater = AppUpdater(userAgent = "FlowBench-Android/${BuildConfig.VERSION_NAME}")
    private val deviceId = storage.getOrCreateDeviceId()

    private val _uiState = MutableStateFlow(loadInitialState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var pollJob: Job? = null
    private var monitorRefreshJob: Job? = null
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var consecutiveFailures = 0
    private var appInForeground = true

    init {
        if (!_uiState.value.showWizard && _uiState.value.activeComputer != null) {
            startPolling()
        }
        if (BuildConfig.ENABLE_IN_APP_UPDATER) {
            viewModelScope.launch(Dispatchers.IO) {
                cleanupOldUpdates(updatesCacheDir(getApplication()), BuildConfig.VERSION_NAME)
            }
            if (_uiState.value.update.autoCheckEnabled) {
                viewModelScope.launch {
                    delay(2500L)
                    checkForUpdates(manual = false)
                }
            }
        }
    }

    private fun loadInitialState(): AppUiState {
        val list = storage.loadComputers()
        val savedActive = storage.getActiveComputerId()
        val activeId = list.firstOrNull { it.id == savedActive }?.id ?: list.firstOrNull()?.id
        return AppUiState(
            computers = list,
            activeComputerId = activeId,
            showWizard = list.isEmpty(),
            wizardCanCancel = list.isNotEmpty(),
            themeMode = storage.getThemeMode(),
            dynamicColor = storage.isDynamicColorEnabled(),
            language = storage.getLanguage(),
            pollIntervalMs = storage.getPollIntervalMs(),
            update = UpdateUiState(
                enabled = BuildConfig.ENABLE_IN_APP_UPDATER,
                autoCheckEnabled = storage.isAutoCheckUpdatesEnabled(),
            ),
        )
    }

    fun setForeground(foreground: Boolean) {
        appInForeground = foreground
        if (foreground) {
            if (!_uiState.value.showWizard && _uiState.value.activeComputer != null) {
                startPolling()
            }
            // Automatically continue installation after user grants "Allow from this source"
            val upd = _uiState.value.update
            if (BuildConfig.ENABLE_IN_APP_UPDATER &&
                upd.status == UpdateStatus.NEED_INSTALL_PERMISSION &&
                !upd.downloadedFilePath.isNullOrBlank() &&
                ApkInstaller.canInstallPackages(getApplication())
            ) {
                installDownloadedUpdate()
            }
        } else {
            pollJob?.cancel()
            pollJob = null
        }
    }

    // ---- Navigation & Preferences ----

    fun selectTab(tab: MainTab) {
        _uiState.update {
            it.copy(
                currentTab = tab,
                tabBackStack = pushTabBackStack(it.currentTab, it.tabBackStack, tab),
                lastNavigationWasBack = false,
                showSettings = false,
            )
        }
        if (tab == MainTab.MONITOR) {
            refreshMonitorNow(delayMs = 220L)
        }
    }

    fun openMonitorForAgent(agentId: String) {
        _uiState.update {
            it.copy(
                currentTab = MainTab.MONITOR,
                tabBackStack = pushTabBackStack(it.currentTab, it.tabBackStack, MainTab.MONITOR),
                lastNavigationWasBack = false,
                showSettings = false,
                monitorSource = agentId,
                monitorPaused = false,
            )
        }
        refreshMonitorNow(delayMs = 220L)
    }

    fun navigateBack(): Boolean {
        val current = _uiState.value
        if (current.showSettings) {
            _uiState.update { it.copy(showSettings = false, lastNavigationWasBack = true) }
            return true
        }
        if (current.tabBackStack.isNotEmpty()) {
            val previousTab = current.tabBackStack.last()
            val remaining = current.tabBackStack.dropLast(1)
            _uiState.update {
                it.copy(
                    currentTab = previousTab,
                    tabBackStack = remaining,
                    lastNavigationWasBack = true,
                )
            }
            if (previousTab == MainTab.MONITOR) {
                refreshMonitorNow(delayMs = 220L)
            }
            return true
        }
        if (current.currentTab != MainTab.OVERVIEW) {
            _uiState.update { it.copy(currentTab = MainTab.OVERVIEW, lastNavigationWasBack = true) }
            return true
        }
        return false
    }

    fun setShowSettings(show: Boolean) {
        _uiState.update { it.copy(showSettings = show, lastNavigationWasBack = !show) }
    }

    fun openAddComputerWizard() {
        _uiState.update {
            it.copy(
                showWizard = true,
                wizardCanCancel = it.computers.isNotEmpty(),
                wizardReturnToSettings = it.showSettings,
                wizardState = WizardPairState(),
                lastNavigationWasBack = false,
                showSettings = false,
            )
        }
    }

    fun cancelWizard() {
        if (_uiState.value.computers.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    showWizard = false,
                    showSettings = it.wizardReturnToSettings,
                    wizardReturnToSettings = false,
                    wizardState = WizardPairState(),
                    lastNavigationWasBack = true,
                )
            }
            startPolling()
        }
    }

    fun resetWizardState() {
        _uiState.update { it.copy(wizardState = WizardPairState()) }
    }

    fun setThemeMode(mode: ThemeMode) {
        storage.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        storage.setDynamicColorEnabled(enabled)
        _uiState.update { it.copy(dynamicColor = enabled) }
    }

    fun setLanguage(lang: AppLanguage) {
        storage.setLanguage(lang)
        _uiState.update { it.copy(language = lang) }
    }

    fun setPollIntervalMs(ms: Long) {
        storage.setPollIntervalMs(ms)
        _uiState.update { it.copy(pollIntervalMs = ms) }
    }

    private fun currentStrings(): AppStrings {
        val isZh = when (_uiState.value.language) {
            AppLanguage.ZH -> true
            AppLanguage.EN -> false
            AppLanguage.AUTO -> Locale.getDefault().language.lowercase().startsWith("zh")
        }
        return AppStrings(isZh = isZh)
    }

    private fun t(zh: String, en: String): String = currentStrings().l(zh, en)

    private fun localizeApiError(err: CompanionApiException): String {
        val s = currentStrings()
        val mapped = s.errorCodeLabel(err.code)
        return if (mapped != err.code) mapped else err.message
    }

    // ---- Setup Wizard & Pairing ----

    fun pairFromQrText(rawQr: String) {
        val parsed = parsePairingQr(rawQr)
        if (parsed == null) {
            _uiState.update {
                it.copy(
                    wizardState = WizardPairState(
                        busy = false,
                        error = t(
                            "无法识别该二维码，请扫描电脑端 FlowBench「手机互联」页面的配对二维码。",
                            "Unrecognized QR code. Scan the pairing QR code shown in FlowBench Desktop → Mobile Companion.",
                        ),
                        errorCode = "invalid_qr",
                    )
                )
            }
            return
        }
        pairWithPayload(parsed)
    }

    fun pairManual(hostInput: String, port: Int, code: String) {
        val cleanHost = hostInput.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .trim()
        val parsedHost: String
        val parsedPort: Int
        if (cleanHost.contains(":") && !cleanHost.startsWith("[")) {
            val idx = cleanHost.lastIndexOf(':')
            parsedHost = cleanHost.substring(0, idx).trim()
            parsedPort = cleanHost.substring(idx + 1).toIntOrNull() ?: port
        } else {
            parsedHost = cleanHost
            parsedPort = port
        }

        if (parsedHost.isBlank() || code.trim().isBlank()) {
            _uiState.update {
                it.copy(
                    wizardState = WizardPairState(
                        busy = false,
                        error = t(
                            "请填写电脑的局域网或 Tailscale IP 以及配对码",
                            "Enter the PC's LAN or Tailscale IP and pairing code",
                        ),
                        errorCode = "missing_fields",
                    )
                )
            }
            return
        }

        val kind = if (parsedHost.startsWith("100.")) "tailscale" else "custom"
        val payload = PairingQrPayload(
            app = "flowbench",
            v = 1,
            name = parsedHost,
            port = parsedPort.coerceIn(1, 65535),
            hosts = listOf(CandidateHost(ip = parsedHost, kind = kind, label = parsedHost)),
            code = code.trim(),
        )
        pairWithPayload(payload)
    }

    private fun pairWithPayload(payload: PairingQrPayload) {
        viewModelScope.launch {
            val hosts = payload.hosts.filter { it.ip.isNotBlank() }
            if (hosts.isEmpty()) {
                _uiState.update {
                    it.copy(
                        wizardState = WizardPairState(
                            busy = false,
                            error = t(
                                "二维码中未包含有效的电脑网络地址，请检查电脑网络连接。",
                                "The QR code contains no valid PC network address. Check your PC network connection.",
                            ),
                            errorCode = "no_hosts",
                        )
                    )
                }
                return@launch
            }

            val logs = mutableListOf<String>()
            fun pushLog(msg: String) {
                logs.add(msg)
                _uiState.update { st ->
                    st.copy(wizardState = st.wizardState.copy(busy = true, statusLog = logs.toList(), error = null))
                }
            }

            _uiState.update { it.copy(wizardState = WizardPairState(busy = true)) }
            pushLog(
                t(
                    "正在探测电脑局域网 / Tailscale 地址（共 ${hosts.size} 个候选）…",
                    "Probing PC LAN / Tailscale addresses (${hosts.size} candidate(s))…",
                )
            )

            val probe = api.probeBestHost(hosts, payload.port)
            if (probe == null) {
                val tried = hosts.joinToString(", ") { "${it.ip}:${payload.port}" }
                _uiState.update {
                    it.copy(
                        wizardState = WizardPairState(
                            busy = false,
                            statusLog = logs.toList(),
                            error = t(
                                "无法连接到电脑（已尝试 $tried）。请确认：\n1. 手机与电脑在同一局域网或同一 Tailscale 网络\n2. 电脑端 FlowBench 已开启「手机互联」服务\n3. 已在电脑端点击「放行 Windows 防火墙」",
                                "Cannot reach PC (tried $tried). Please verify:\n1. Both devices share the same LAN or Tailscale network\n2. FlowBench Desktop → Mobile Companion service is enabled\n3. You clicked \"Allow in Windows Firewall\" on the PC",
                            ),
                            errorCode = "unreachable",
                        )
                    )
                }
                return@launch
            }

            pushLog(
                t(
                    "已连通 ${probe.host.ip}:${probe.port}（延迟 ${probe.latencyMs} ms）",
                    "Connected to ${probe.host.ip}:${probe.port} (${probe.latencyMs} ms latency)",
                )
            )
            pushLog(
                t(
                    "正在与 ${probe.ping.pcName.ifBlank { payload.name }} 验证配对码…",
                    "Verifying pairing code with ${probe.ping.pcName.ifBlank { payload.name }}…",
                )
            )

            val deviceModel = listOf(Build.MANUFACTURER, Build.MODEL)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { "Android" }
            val deviceName = Build.MODEL.ifBlank { "Android Device" }

            try {
                val resp = api.pair(
                    host = probe.host.ip,
                    port = probe.port,
                    code = payload.code,
                    deviceId = deviceId,
                    deviceName = deviceName,
                    deviceModel = deviceModel,
                    appVersion = BuildConfig.VERSION_NAME,
                )
                val pcName = resp.pcName.ifBlank { probe.ping.pcName.ifBlank { payload.name.ifBlank { probe.host.ip } } }
                val existing = _uiState.value.computers.firstOrNull {
                    it.pcName.equals(pcName, ignoreCase = true) && it.port == probe.port
                }
                val newPc = PairedComputer(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    pcName = pcName,
                    activeHost = probe.host.ip,
                    activeHostKind = probe.host.kind,
                    port = probe.port,
                    candidateHosts = hosts,
                    token = resp.token,
                    deviceId = resp.deviceId.ifBlank { deviceId },
                    appVersion = resp.appVersion.ifBlank { probe.ping.appVersion },
                    pairedAtMs = System.currentTimeMillis(),
                )
                val updatedList = _uiState.value.computers.filterNot { it.id == newPc.id } + newPc
                storage.saveComputers(updatedList)
                storage.setActiveComputerId(newPc.id)

                pushLog(t("配对成功！", "Pairing succeeded!"))
                _uiState.update {
                    it.copy(
                        computers = updatedList,
                        activeComputerId = newPc.id,
                        wizardState = WizardPairState(
                            busy = false,
                            statusLog = logs.toList(),
                            pairedPc = newPc,
                            latencyMs = probe.latencyMs,
                        ),
                    )
                }
            } catch (err: CompanionApiException) {
                _uiState.update {
                    it.copy(
                        wizardState = WizardPairState(
                            busy = false,
                            statusLog = logs.toList(),
                            error = localizeApiError(err),
                            errorCode = err.code,
                        )
                    )
                }
            } catch (exc: Exception) {
                _uiState.update {
                    it.copy(
                        wizardState = WizardPairState(
                            busy = false,
                            statusLog = logs.toList(),
                            error = exc.message ?: t("配对失败", "Pairing failed"),
                            errorCode = "network_error",
                        )
                    )
                }
            }
        }
    }

    fun finishWizardAndEnter() {
        _uiState.update {
            it.copy(
                showWizard = false,
                wizardCanCancel = true,
                wizardReturnToSettings = false,
                wizardState = WizardPairState(),
                showSettings = false,
                tabBackStack = emptyList(),
                connectionState = ConnectionState.CONNECTING,
                connectionError = null,
                status = null,
                monitor = null,
                monitorSource = "",
                selectedAgentIds = emptySet(),
                shutdownScheduled = false,
            )
        }
        consecutiveFailures = 0
        startPolling()
    }

    fun switchComputer(computerId: String) {
        if (_uiState.value.computers.none { it.id == computerId }) return
        storage.setActiveComputerId(computerId)
        consecutiveFailures = 0
        _uiState.update {
            it.copy(
                activeComputerId = computerId,
                connectionState = ConnectionState.CONNECTING,
                connectionError = null,
                status = null,
                monitor = null,
                monitorSource = "",
                selectedAgentIds = emptySet(),
                shutdownScheduled = false,
            )
        }
        startPolling()
    }

    fun removeComputer(computerId: String) {
        val target = _uiState.value.computers.firstOrNull { it.id == computerId } ?: return
        viewModelScope.launch {
            api.unpair(target)
            val remaining = _uiState.value.computers.filterNot { it.id == computerId }
            val nextActive = if (_uiState.value.activeComputerId == computerId) {
                remaining.firstOrNull()?.id
            } else {
                _uiState.value.activeComputerId
            }
            storage.saveComputers(remaining)
            storage.setActiveComputerId(nextActive)
            _uiState.update {
                it.copy(
                    computers = remaining,
                    activeComputerId = nextActive,
                    showWizard = remaining.isEmpty(),
                    wizardCanCancel = remaining.isNotEmpty(),
                    status = if (nextActive == null) null else it.status,
                    monitor = if (nextActive == null) null else it.monitor,
                    showSettings = if (remaining.isEmpty()) false else it.showSettings,
                )
            }
            if (remaining.isEmpty()) {
                pollJob?.cancel()
                pollJob = null
            } else {
                startPolling()
            }
        }
    }

    // ---- Live Polling & Seamless LAN <-> Tailscale Failover ----

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive && appInForeground) {
                val pc = _uiState.value.activeComputer
                if (pc == null || _uiState.value.showWizard) break

                fetchTick(pc)
                delay(_uiState.value.pollIntervalMs)
            }
        }
    }

    fun refreshNow() {
        val pc = _uiState.value.activeComputer ?: return
        viewModelScope.launch {
            fetchTick(pc)
        }
    }

    private suspend fun fetchTick(pc: PairedComputer) {
        try {
            val (statusResp, latency) = api.getStatus(pc)
            consecutiveFailures = 0
            // Sync updated PC hostname/version if changed
            var currentPc = pc
            if (statusResp.pc.hostname.isNotBlank() && statusResp.pc.hostname != pc.pcName) {
                currentPc = pc.copy(
                    pcName = statusResp.pc.hostname,
                    appVersion = statusResp.pc.appVersion.ifBlank { pc.appVersion },
                )
                persistUpdatedComputer(currentPc)
            }
            val validAgentIds = statusResp.agents.items.map { it.agentId }.toSet()
            _uiState.update { st ->
                st.copy(
                    connectionState = ConnectionState.ONLINE,
                    connectionError = null,
                    latencyMs = latency,
                    status = statusResp,
                    selectedAgentIds = st.selectedAgentIds.intersect(validAgentIds),
                )
            }
            if (_uiState.value.currentTab == MainTab.MONITOR && !_uiState.value.monitorPaused) {
                fetchMonitorInternal(currentPc)
            }
        } catch (err: CompanionApiException) {
            if (err.httpStatus == 401 || err.code == "device_revoked") {
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.REVOKED,
                        connectionError = err.message,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.OFFLINE,
                        connectionError = err.message,
                    )
                }
            }
        } catch (exc: Exception) {
            consecutiveFailures += 1
            // Auto-failover between saved LAN & Tailscale candidate IPs on network change!
            if (consecutiveFailures >= 2 && pc.candidateHosts.size > 1) {
                val alternates = pc.candidateHosts.filterNot { it.ip == pc.activeHost }
                val found = api.probeBestHost(alternates, pc.port)
                if (found != null) {
                    val switched = pc.copy(
                        activeHost = found.host.ip,
                        activeHostKind = found.host.kind,
                    )
                    persistUpdatedComputer(switched)
                    consecutiveFailures = 0
                    val kindLabel = currentStrings().hostKindLabel(found.host.kind)
                    emitMessage(
                        t(
                            "已自动切换至 ${found.host.ip} ($kindLabel)",
                            "Switched automatically to ${found.host.ip} ($kindLabel)",
                        )
                    )
                    return
                }
            }
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.OFFLINE,
                    connectionError = exc.message ?: t("无法连接到电脑", "Cannot reach PC"),
                    shutdownScheduled = false,
                )
            }
        }
    }

    private fun persistUpdatedComputer(updated: PairedComputer) {
        val list = _uiState.value.computers.map { if (it.id == updated.id) updated else it }
        storage.saveComputers(list)
        _uiState.update { it.copy(computers = list) }
    }

    // ---- Monitor Controls ----

    fun setMonitorSource(source: String) {
        _uiState.update { it.copy(monitorSource = source) }
        refreshMonitorNow()
    }

    fun setMonitorWindow(windowSeconds: Int) {
        _uiState.update { it.copy(monitorWindow = windowSeconds) }
        refreshMonitorNow()
    }

    fun toggleMonitorPaused() {
        val next = !_uiState.value.monitorPaused
        _uiState.update { it.copy(monitorPaused = next) }
        if (!next) refreshMonitorNow()
    }

    private fun refreshMonitorNow(delayMs: Long = 0L) {
        val pc = _uiState.value.activeComputer ?: return
        monitorRefreshJob?.cancel()
        monitorRefreshJob = viewModelScope.launch {
            if (delayMs > 0L) delay(delayMs)
            fetchMonitorInternal(pc)
        }
    }

    private suspend fun fetchMonitorInternal(pc: PairedComputer) {
        try {
            val resp = api.getMonitor(pc, _uiState.value.monitorSource, _uiState.value.monitorWindow)
            _uiState.update { it.copy(monitor = resp) }
        } catch (err: CompanionApiException) {
            if (err.code == "unknown_source" && _uiState.value.monitorSource.isNotEmpty()) {
                _uiState.update { it.copy(monitorSource = "") }
            }
        } catch (_: Exception) {
        }
    }

    // ---- Local Stress Test Controls ----

    fun startLocalStress(confirmHighRate: Boolean = false) {
        runAction { pc ->
            try {
                api.startStress(pc, confirmHighRate = confirmHighRate)
                emitMessage(t("已发送启动测试指令", "Start test command sent"))
                fetchTick(pc)
            } catch (err: CompanionApiException) {
                if (err.code == "high_rate_confirmation_required") {
                    _uiState.update {
                        it.copy(
                            pendingHighRate = PendingHighRateAction.LocalStress(
                                rate = err.rate ?: 0.0,
                                targets = err.targets,
                            )
                        )
                    }
                } else {
                    throw err
                }
            }
        }
    }

    fun pauseLocalStress() = runAction { pc ->
        api.pauseStress(pc)
        emitMessage(t("已暂停电脑测试任务", "PC stress test paused"))
        fetchTick(pc)
    }

    fun resumeLocalStress() = runAction { pc ->
        api.resumeStress(pc)
        emitMessage(t("已恢复电脑测试任务", "PC stress test resumed"))
        fetchTick(pc)
    }

    fun stopLocalStress() = runAction { pc ->
        api.stopStress(pc)
        emitMessage(t("已发送停止测试指令", "Stop test command sent"))
        fetchTick(pc)
    }

    // ---- Server Agent Selection & Controls ----

    fun toggleAgentSelection(agentId: String) {
        _uiState.update { st ->
            val next = st.selectedAgentIds.toMutableSet()
            if (!next.add(agentId)) next.remove(agentId)
            st.copy(selectedAgentIds = next)
        }
    }

    fun selectAllOnlineAgents() {
        val online = _uiState.value.status?.agents?.items
            ?.filter { it.online }
            ?.map { it.agentId }
            ?.toSet()
            .orEmpty()
        _uiState.update { it.copy(selectedAgentIds = online) }
    }

    fun selectAgentIds(agentIds: Collection<String>) {
        if (agentIds.isEmpty()) return
        val valid = _uiState.value.status?.agents?.items?.map { it.agentId }?.toSet().orEmpty()
        val toAdd = agentIds.filter { it in valid }
        if (toAdd.isEmpty()) return
        _uiState.update { st -> st.copy(selectedAgentIds = st.selectedAgentIds + toAdd) }
    }

    fun unselectAgentIds(agentIds: Collection<String>) {
        if (agentIds.isEmpty()) return
        _uiState.update { st -> st.copy(selectedAgentIds = st.selectedAgentIds - agentIds.toSet()) }
    }

    fun clearAgentSelection() {
        _uiState.update { it.copy(selectedAgentIds = emptySet()) }
    }

    fun refreshServerAgents() = runAction { pc ->
        api.refreshAgents(pc)
        emitMessage(t("已刷新服务器节点列表", "Server agent list refreshed"))
        fetchTick(pc)
    }

    fun startServerAgents(agentIds: List<String>, confirmHighRate: Boolean = false) {
        if (agentIds.isEmpty()) return
        runAction { pc ->
            try {
                val res = api.startAgents(pc, agentIds, confirmHighRate = confirmHighRate)
                val ok = res.results.count { it.ok }
                val fail = res.results.count { !it.ok }
                emitMessage(
                    if (fail > 0) {
                        t("已向 $ok 台服务器发送启动指令（$fail 台失败）", "Sent start command to $ok server(s) ($fail failed)")
                    } else {
                        t("已向 $ok 台服务器发送启动指令", "Sent start command to $ok server(s)")
                    }
                )
                fetchTick(pc)
            } catch (err: CompanionApiException) {
                if (err.code == "high_rate_confirmation_required") {
                    _uiState.update {
                        it.copy(
                            pendingHighRate = PendingHighRateAction.ServerAgents(
                                agentIds = agentIds,
                                rate = err.rate ?: 0.0,
                                targets = err.targets,
                            )
                        )
                    }
                } else {
                    throw err
                }
            }
        }
    }

    fun pauseServerAgents(agentIds: List<String>) = sendAgentCommand("pause", agentIds, "暂停", "pause")

    fun resumeServerAgents(agentIds: List<String>) = sendAgentCommand("resume", agentIds, "恢复", "resume")

    fun stopServerAgents(agentIds: List<String>) = sendAgentCommand("stop", agentIds, "停止", "stop")

    private fun sendAgentCommand(cmd: String, agentIds: List<String>, verbZh: String, verbEn: String) {
        if (agentIds.isEmpty()) return
        runAction { pc ->
            val res = api.commandAgents(pc, cmd, agentIds)
            val ok = res.results.count { it.ok }
            val fail = res.results.count { !it.ok }
            emitMessage(
                if (fail > 0) {
                    t("已向 $ok 台服务器发送${verbZh}指令（$fail 台失败）", "Sent $verbEn command to $ok server(s) ($fail failed)")
                } else {
                    t("已向 $ok 台服务器发送${verbZh}指令", "Sent $verbEn command to $ok server(s)")
                }
            )
            fetchTick(pc)
        }
    }

    fun dismissHighRateDialog() {
        _uiState.update { it.copy(pendingHighRate = null) }
    }

    fun confirmHighRateDialog() {
        val pending = _uiState.value.pendingHighRate ?: return
        _uiState.update { it.copy(pendingHighRate = null) }
        when (pending) {
            is PendingHighRateAction.LocalStress -> startLocalStress(confirmHighRate = true)
            is PendingHighRateAction.ServerAgents -> startServerAgents(pending.agentIds, confirmHighRate = true)
        }
    }

    // ---- Collab, Desktop Window & Audit Logs ----

    fun stopCollabBroadcast() = runAction { pc ->
        api.stopCollab(pc)
        emitMessage(t("已向协同节点广播停止指令", "Broadcasted stop command to collab nodes"))
        fetchTick(pc)
    }

    fun showDesktopWindow() = runAction { pc ->
        api.showDesktopWindow(pc)
        emitMessage(t("已将电脑端 FlowBench 窗口置前", "Brought FlowBench desktop window to front"))
    }

    fun shutdownDesktopPc(delaySeconds: Int = 10) = runAction { pc ->
        val res = api.shutdownPc(pc, delaySeconds = delaySeconds)
        val delay = if (res.delaySeconds > 0) res.delaySeconds else delaySeconds
        _uiState.update { it.copy(shutdownScheduled = true) }
        emitMessage(
            t(
                "已发送关机指令，电脑将在 $delay 秒后关机",
                "Shutdown command sent; PC will power off in ${delay}s",
            )
        )
    }

    fun cancelDesktopShutdown() = runAction { pc ->
        api.cancelShutdownPc(pc)
        _uiState.update { it.copy(shutdownScheduled = false) }
        emitMessage(t("已取消电脑关机计划", "Cancelled scheduled PC shutdown"))
    }

    fun openDesktopLogs() {
        val pc = _uiState.value.activeComputer ?: return
        _uiState.update { it.copy(showLogsDialog = true, logsLoading = true) }
        viewModelScope.launch {
            try {
                val res = api.getLogs(pc, limit = 100)
                _uiState.update { it.copy(logsLoading = false, logsLines = res.lines) }
            } catch (exc: Exception) {
                _uiState.update { it.copy(logsLoading = false) }
                emitMessage(exc.message ?: t("读取电脑日志失败", "Failed to load PC audit logs"))
            }
        }
    }

    fun closeDesktopLogs() {
        _uiState.update { it.copy(showLogsDialog = false) }
    }

    // ---- GitHub Releases App Updates (github flavor) ----

    fun setAutoCheckUpdates(enabled: Boolean) {
        storage.setAutoCheckUpdatesEnabled(enabled)
        _uiState.update { it.copy(update = it.update.copy(autoCheckEnabled = enabled)) }
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (!BuildConfig.ENABLE_IN_APP_UPDATER) return
        val cur = _uiState.value.update.status
        if (cur == UpdateStatus.CHECKING || cur == UpdateStatus.DOWNLOADING) return

        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            if (manual) {
                _uiState.update {
                    it.copy(
                        update = it.update.copy(
                            status = UpdateStatus.CHECKING,
                            error = null,
                        )
                    )
                }
            }
            try {
                val info = updater.checkLatestRelease()
                if (isNewerVersion(info.version, BuildConfig.VERSION_NAME)) {
                    val cached = File(
                        updatesCacheDir(getApplication()),
                        "FlowBench-Android-${sanitizeTagForFilename(info.tagName)}.apk",
                    )
                    val asset = info.asset
                    val alreadyDownloaded = asset != null &&
                        isVerifiedApkFile(cached, asset.sizeBytes, asset.sha256)
                    val ignored = !manual && storage.getIgnoredUpdateTag() == info.tagName
                    _uiState.update {
                        it.copy(
                            update = it.update.copy(
                                status = if (alreadyDownloaded) UpdateStatus.READY_TO_INSTALL else UpdateStatus.AVAILABLE,
                                release = info,
                                downloadedFilePath = if (alreadyDownloaded) cached.absolutePath else null,
                                downloadedBytes = if (alreadyDownloaded) cached.length() else 0L,
                                totalBytes = asset?.sizeBytes ?: 0L,
                                error = null,
                                showDialog = !ignored,
                            )
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            update = it.update.copy(
                                status = UpdateStatus.UP_TO_DATE,
                                release = null,
                                downloadedFilePath = null,
                                error = null,
                                showDialog = false,
                            )
                        )
                    }
                    if (manual) {
                        emitMessage(
                            t(
                                "当前已是最新版本 (v${BuildConfig.VERSION_NAME})",
                                "You are on the latest version (v${BuildConfig.VERSION_NAME})",
                            )
                        )
                    }
                }
            } catch (exc: CancellationException) {
                throw exc
            } catch (exc: Exception) {
                if (manual) {
                    val errMsg = t(
                        "检查更新失败：${exc.message ?: "请检查网络连接或稍后重试"}",
                        "Update check failed: ${exc.message ?: "check your network and try again"}",
                    )
                    _uiState.update {
                        it.copy(
                            update = it.update.copy(
                                status = UpdateStatus.ERROR,
                                error = errMsg,
                            )
                        )
                    }
                    emitMessage(errMsg)
                } else {
                    _uiState.update {
                        it.copy(update = it.update.copy(status = UpdateStatus.IDLE))
                    }
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (!BuildConfig.ENABLE_IN_APP_UPDATER) return
        if (_uiState.value.update.release != null) {
            _uiState.update { it.copy(update = it.update.copy(showDialog = true)) }
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun dismissUpdateDialog() {
        if (_uiState.value.update.status == UpdateStatus.DOWNLOADING) return
        _uiState.update { it.copy(update = it.update.copy(showDialog = false)) }
    }

    fun ignoreCurrentUpdate() {
        val tag = _uiState.value.update.release?.tagName ?: return
        storage.setIgnoredUpdateTag(tag)
        _uiState.update { it.copy(update = it.update.copy(showDialog = false)) }
        emitMessage(t("已忽略版本 $tag 的自动提示", "Skipped automatic prompts for $tag"))
    }

    fun startUpdateDownload() {
        if (!BuildConfig.ENABLE_IN_APP_UPDATER) return
        val release = _uiState.value.update.release ?: return
        if (release.asset == null) {
            openReleaseInBrowser()
            return
        }
        if (_uiState.value.update.status == UpdateStatus.DOWNLOADING) return

        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    update = it.update.copy(
                        status = UpdateStatus.DOWNLOADING,
                        downloadedBytes = 0L,
                        totalBytes = release.asset.sizeBytes,
                        error = null,
                        showDialog = true,
                    )
                )
            }
            try {
                val apkFile = updater.downloadApk(
                    release = release,
                    updatesDir = updatesCacheDir(getApplication()),
                ) { progress ->
                    _uiState.update {
                        it.copy(
                            update = it.update.copy(
                                downloadedBytes = progress.downloadedBytes,
                                totalBytes = progress.totalBytes,
                            )
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        update = it.update.copy(
                            status = UpdateStatus.READY_TO_INSTALL,
                            downloadedFilePath = apkFile.absolutePath,
                            error = null,
                        )
                    )
                }
                installDownloadedUpdate()
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        update = it.update.copy(
                            status = UpdateStatus.AVAILABLE,
                            downloadedBytes = 0L,
                            error = null,
                        )
                    )
                }
                emitMessage(t("已取消下载更新", "Update download cancelled"))
            } catch (exc: UpdateVerificationException) {
                _uiState.update {
                    it.copy(
                        update = it.update.copy(
                            status = UpdateStatus.ERROR,
                            error = t(
                                "安装包完整性校验失败（${exc.message}），请重试或改用浏览器下载。",
                                "APK integrity check failed (${exc.message}). Retry or download in browser.",
                            ),
                        )
                    )
                }
            } catch (exc: Exception) {
                _uiState.update {
                    it.copy(
                        update = it.update.copy(
                            status = UpdateStatus.ERROR,
                            error = t(
                                "下载失败：${exc.message ?: "网络异常"}，可点击重试或改用浏览器下载。",
                                "Download failed: ${exc.message ?: "network error"}. Retry or download in browser.",
                            ),
                        )
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
    }

    fun installDownloadedUpdate() {
        if (!BuildConfig.ENABLE_IN_APP_UPDATER) return
        val path = _uiState.value.update.downloadedFilePath
        val file = path?.let(::File)
        if (file == null || !file.isFile) {
            _uiState.update {
                it.copy(
                    update = it.update.copy(
                        status = UpdateStatus.AVAILABLE,
                        downloadedFilePath = null,
                    )
                )
            }
            startUpdateDownload()
            return
        }
        val app = getApplication<Application>()
        if (!ApkInstaller.canInstallPackages(app)) {
            _uiState.update {
                it.copy(
                    update = it.update.copy(
                        status = UpdateStatus.NEED_INSTALL_PERMISSION,
                        showDialog = true,
                    )
                )
            }
            return
        }
        _uiState.update { it.copy(update = it.update.copy(status = UpdateStatus.READY_TO_INSTALL)) }
        val launched = ApkInstaller.launchApkInstaller(app, file)
        if (!launched) {
            _uiState.update {
                it.copy(
                    update = it.update.copy(
                        status = UpdateStatus.ERROR,
                        error = t(
                            "无法拉起系统安装器，请改用浏览器下载安装。",
                            "Could not open Android package installer. Try downloading in your browser.",
                        ),
                    )
                )
            }
        }
    }

    fun openUnknownSourcesSettings() {
        val opened = ApkInstaller.openUnknownSourcesSettings(getApplication())
        if (!opened) {
            emitMessage(
                t(
                    "无法打开系统安装权限设置，请在系统设置中手动允许 FlowBench 安装未知应用。",
                    "Could not open install permission settings. Allow FlowBench to install unknown apps in Settings.",
                )
            )
        }
    }

    fun openReleaseInBrowser() {
        val url = _uiState.value.update.release?.htmlUrl ?: GITHUB_RELEASES_URL
        val opened = ApkInstaller.openInBrowser(getApplication(), url)
        if (!opened) {
            emitMessage(t("无法打开浏览器：$url", "Could not open browser: $url"))
        }
    }

    private fun runAction(block: suspend (PairedComputer) -> Unit) {
        val pc = _uiState.value.activeComputer ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(actionBusy = true) }
            try {
                block(pc)
            } catch (err: CompanionApiException) {
                if (err.httpStatus == 401 || err.code == "device_revoked") {
                    _uiState.update {
                        it.copy(
                            connectionState = ConnectionState.REVOKED,
                            connectionError = localizeApiError(err),
                        )
                    }
                }
                emitMessage(localizeApiError(err))
            } catch (exc: Exception) {
                emitMessage(exc.message ?: t("操作失败，请检查局域网连接", "Action failed. Check your LAN connection."))
            } finally {
                _uiState.update { it.copy(actionBusy = false) }
            }
        }
    }

    private fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }
}
