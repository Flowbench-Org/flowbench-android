package com.flowbench.companion.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.BuildConfig
import com.flowbench.companion.R
import com.flowbench.companion.data.AppIconStyle
import com.flowbench.companion.data.AppLanguage
import com.flowbench.companion.data.PairedComputer
import com.flowbench.companion.data.ThemeColor
import com.flowbench.companion.data.ThemeMode
import com.flowbench.companion.notifications.CompanionNotificationHelper
import com.flowbench.companion.ui.components.ExpressiveSegmentedRow
import com.flowbench.companion.ui.components.FlowBenchSnackbarHost
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalIsDarkTheme
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.ui.theme.scheme
import com.flowbench.companion.viewmodel.AppUiState
import com.flowbench.companion.viewmodel.ConnectionState
import com.flowbench.companion.viewmodel.UpdateStatus
import kotlinx.coroutines.CancellationException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSwitchComputer: (String) -> Unit,
    onRemoveComputer: (String) -> Unit,
    onAddComputer: () -> Unit,
    onSetPollInterval: (Long) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetThemeColor: (ThemeColor) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetAppIcon: (AppIconStyle) -> Unit = {},
    onSetLanguage: (AppLanguage) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit = {},
    onSetLiveStatusNotificationEnabled: (Boolean) -> Unit = {},
    onSetTaskAlertsEnabled: (Boolean) -> Unit = {},
    onSetConnectionAlertsEnabled: (Boolean) -> Unit = {},
    onNotificationPermissionResult: (Boolean) -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onShowDesktopWindow: () -> Unit,
    onOpenDesktopLogs: () -> Unit,
    onCloseDesktopLogs: () -> Unit,
    onShutdownPc: () -> Unit,
    onCancelShutdownPc: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onSetChinaMirror: (Boolean) -> Unit = {},
    onOpenReleasesInBrowser: () -> Unit,
    onDisableLanguagePack: (String) -> Unit = {},
    onOpenPluginsTab: () -> Unit = {},
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    var pendingRemove by remember { mutableStateOf<PairedComputer?>(null) }
    var showShutdownConfirm by remember { mutableStateOf(false) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        onNotificationPermissionResult(granted)
    }

    PredictiveBackHandler(enabled = state.showSettings && !state.showWizard) { progress ->
        try {
            progress.collect { backEvent ->
                backProgress = backEvent.progress
                backEdge = backEvent.swipeEdge
            }
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (backProgress > 0f) {
                    val scale = 1f - (backProgress * 0.06f)
                    scaleX = scale
                    scaleY = scale
                    val direction = if (backEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                    translationX = direction * backProgress * 36.dp.toPx()
                    shape = RoundedCornerShape((backProgress * 24f).dp)
                    clip = true
                }
            },
        topBar = {
            TopAppBar(
                title = { Text(s.l("设置与电脑连接", "Settings & Devices")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.l("返回", "Back"))
                    }
                },
            )
        },
        snackbarHost = { FlowBenchSnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Paired PCs card
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = s.l("已配对的电脑", "Paired Computers"),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        state.computers.forEachIndexed { idx, pc ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            val isActive = pc.id == state.activeComputerId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSwitchComputer(pc.id) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.Computer,
                                    contentDescription = null,
                                    tint = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pc.pcName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${pc.activeHost}:${pc.port} · ${s.hostKindLabel(pc.activeHostKind)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { pendingRemove = pc }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = s.l("移除", "Remove"),
                                        tint = sem.danger,
                                    )
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = onAddComputer,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(s.l("连接新电脑 / 重新运行向导", "Pair New PC / Run Setup Wizard"))
                        }
                    }
                }
            }

            // Desktop Remote Utilities
            item {
                val allowControl = state.status?.pc?.allowControl ?: true
                val allowPower = state.status?.pc?.allowPower ?: true
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = s.l("电脑端远程工具", "Desktop Utilities"),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onShowDesktopWindow,
                                enabled = allowControl && !state.actionBusy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.l("唤起电脑窗口", "Show Window"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenDesktopLogs,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.l("查看审计日志", "Audit Logs"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showShutdownConfirm = true },
                                enabled = allowControl && allowPower && !state.actionBusy,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.l("关闭电脑", "Shut Down PC"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (state.shutdownScheduled) {
                                FilledTonalButton(
                                    onClick = onCancelShutdownPc,
                                    enabled = allowControl && allowPower && !state.actionBusy,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = s.l("取消关机", "Cancel"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        if (state.connectionState == ConnectionState.OFFLINE) {
                            Text(
                                text = s.l(
                                    "当前未连接到电脑，连接恢复后即可使用远程工具。",
                                    "Not connected to PC. Remote tools will work once reconnected.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.warning,
                            )
                        } else if (!allowControl || !allowPower) {
                            Text(
                                text = if (!allowControl) {
                                    s.l("电脑端当前处于只读模式，远程窗口与关机控制已禁用。",
                                        "PC is in view-only mode; remote window and shutdown controls are disabled.")
                                } else {
                                    s.l("电脑端未开启“允许手机远程关闭电脑”，请在电脑 FlowBench「手机互联」中开启。",
                                        "Remote PC shutdown is turned off on the PC. Enable it in FlowBench Desktop → Mobile Companion.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Polling frequency
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = s.l("数据刷新频率", "Refresh Interval"),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val options = listOf(
                            1000L to s.l("1 秒", "1s"),
                            1500L to s.l("1.5 秒", "1.5s"),
                            3000L to s.l("3 秒", "3s"),
                            5000L to s.l("5 秒", "5s"),
                        )
                        ExpressiveSegmentedRow(
                            options = options,
                            selected = state.pollIntervalMs,
                            onSelect = onSetPollInterval,
                        )
                    }
                }
            }

            // Notifications & Live Status
            item {
                val notif = state.notifications
                val permGranted = state.notificationPermissionGranted
                val statusPill = when {
                    !notif.enabled -> Triple(
                        s.l("已关闭", "Off"),
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    !permGranted -> Triple(
                        s.l("未授权", "No permission"),
                        sem.warningContainer,
                        sem.onWarningContainer,
                    )

                    else -> Triple(
                        s.l("已开启", "On"),
                        sem.successContainer,
                        sem.onSuccessContainer,
                    )
                }
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = s.l("通知提醒", "Notifications"),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            StatusPill(
                                text = statusPill.first,
                                containerColor = statusPill.second,
                                contentColor = statusPill.third,
                                dotColor = when {
                                    !notif.enabled -> MaterialTheme.colorScheme.outline
                                    !permGranted -> sem.warning
                                    else -> sem.success
                                },
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.l("状态与事件通知", "Status & Event Notifications"),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = s.l(
                                        "通过系统通知及时告知任务进度、完成结果与电脑连接状态",
                                        "Use system notifications for task progress, completion, and PC connection status",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = notif.enabled,
                                onCheckedChange = { enable ->
                                    if (enable &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !CompanionNotificationHelper.hasRuntimePermissionOnly(context)
                                    ) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        onSetNotificationsEnabled(enable)
                                    }
                                },
                            )
                        }

                        if (notif.enabled && !permGranted) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = sem.warningContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = s.l(
                                            "尚未开启系统通知权限，无法发送状态与完成提醒。",
                                            "System notification permission is off; status and completion alerts cannot be delivered.",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sem.onWarningContainer,
                                    )
                                    Button(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                                !CompanionNotificationHelper.hasRuntimePermissionOnly(context)
                                            ) {
                                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                onOpenNotificationSettings()
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Text(s.l("开启通知权限", "Enable Permission"))
                                    }
                                }
                            }
                        }

                        if (notif.enabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.l("实时状态常驻通知", "Live Status Notification"),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = s.l(
                                            "在通知栏常驻显示电脑状态与任务进度，并支持后台持续监控",
                                            "Keep an ongoing status notification for live progress and background monitoring",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = notif.liveStatusEnabled,
                                    onCheckedChange = onSetLiveStatusNotificationEnabled,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.l("任务与服务器提醒", "Task & Server Alerts"),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = s.l(
                                            "电脑压测、服务器节点及协同任务完成或出错时提醒",
                                            "Alert when PC stress tests, server jobs, or collab sessions finish or fail",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = notif.taskAlertsEnabled,
                                    onCheckedChange = onSetTaskAlertsEnabled,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.l("电脑断连与重连提醒", "Connection Alerts"),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = s.l(
                                            "未连接到电脑、恢复连接或配对失效时提醒",
                                            "Alert when disconnected from PC, reconnected, or pairing is revoked",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = notif.connectionAlertsEnabled,
                                    onCheckedChange = onSetConnectionAlertsEnabled,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onSendTestNotification,
                                    enabled = permGranted,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = s.l("发送测试通知", "Send Test"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenNotificationSettings,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = s.l("系统设置", "System Settings"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Appearance & Language (Material You)
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = s.l("外观与语言", "Appearance & Language"),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val themes = listOf(
                            ThemeMode.SYSTEM to s.l("跟随系统", "System"),
                            ThemeMode.LIGHT to s.l("浅色", "Light"),
                            ThemeMode.DARK to s.l("深色", "Dark"),
                        )
                        ExpressiveSegmentedRow(
                            options = themes,
                            selected = state.themeMode,
                            onSelect = onSetThemeMode,
                        )

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.l("Material You 动态取色", "Material You Dynamic Color"), style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        s.l("跟随系统壁纸配色（Android 12+）", "Match your system wallpaper palette (Android 12+)"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = state.dynamicColor, onCheckedChange = onSetDynamicColor)
                            }
                        }

                        ThemeColorPicker(
                            selected = if (state.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                null
                            } else {
                                state.themeColor
                            },
                            onSelect = onSetThemeColor,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        AppIconPicker(
                            selected = state.appIcon,
                            onSelect = onSetAppIcon,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        val langs = listOf(
                            AppLanguage.AUTO to s.l("跟随系统", "Auto"),
                            AppLanguage.ZH to "简体中文",
                            AppLanguage.EN to "English",
                        )
                        ExpressiveSegmentedRow(
                            options = langs,
                            selected = state.language,
                            onSelect = onSetLanguage,
                        )

                        state.activeI18nPlugin?.let { pack ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = s.l(
                                        "语言包已生效：${pack.manifest.displayName(s.isZh)}",
                                        "Active language pack: ${pack.manifest.displayName(s.isZh)}",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.info,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onDisableLanguagePack(pack.id) }) {
                                    Text(s.l("停用", "Disable"))
                                }
                            }
                        } ?: run {
                            TextButton(
                                onClick = onOpenPluginsTab,
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    text = s.l("需要更多语言或自定义工具？前往「插件」管理 →", "Need more languages or custom tools? Manage Plugins →"),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }

            // App Updates (GitHub Releases; hidden on F-Droid flavor)
            if (state.update.enabled) {
                item {
                    val upd = state.update
                    val isChecking = upd.status == UpdateStatus.CHECKING
                    val isDownloading = upd.status == UpdateStatus.DOWNLOADING
                    SectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = s.l("软件更新", "App Updates"),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                when {
                                    upd.hasUpdate && upd.release != null -> {
                                        StatusPill(
                                            text = s.l("新版本 ${upd.release.tagName}", "New ${upd.release.tagName}"),
                                            containerColor = sem.infoContainer.copy(alpha = 0.6f),
                                            contentColor = sem.info,
                                            dotColor = sem.info,
                                            border = BorderStroke(1.2.dp, sem.info.copy(alpha = 0.8f)),
                                        )
                                    }

                                    upd.status == UpdateStatus.UP_TO_DATE -> {
                                        StatusPill(
                                            text = s.l("已是最新", "Up to date"),
                                            containerColor = sem.successContainer,
                                            contentColor = sem.onSuccessContainer,
                                            dotColor = sem.success,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = when {
                                    upd.hasUpdate && upd.release != null -> if (upd.release.fromChinaMirror) {
                                        s.l(
                                            "当前版本 v${BuildConfig.VERSION_NAME}，Gitee 镜像已有新版 ${upd.release.tagName}。",
                                            "Current v${BuildConfig.VERSION_NAME}; ${upd.release.tagName} is available on the Gitee mirror.",
                                        )
                                    } else {
                                        s.l(
                                            "当前版本 v${BuildConfig.VERSION_NAME}，GitHub Releases 已有新版 ${upd.release.tagName}。",
                                            "Current v${BuildConfig.VERSION_NAME}; ${upd.release.tagName} is available on GitHub Releases.",
                                        )
                                    }

                                    upd.status == UpdateStatus.ERROR && !upd.error.isNullOrBlank() -> upd.error
                                    state.chinaMirror -> s.l(
                                        "通过 Gitee 镜像检查并下载 FlowBench 安卓端更新（当前 v${BuildConfig.VERSION_NAME}）。",
                                        "Check and download FlowBench Android updates from the Gitee mirror (current v${BuildConfig.VERSION_NAME}).",
                                    )

                                    else -> s.l(
                                        "通过 GitHub Releases 检查并下载 FlowBench 安卓端更新（当前 v${BuildConfig.VERSION_NAME}）。",
                                        "Check and download FlowBench Android updates from GitHub Releases (current v${BuildConfig.VERSION_NAME}).",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (upd.status == UpdateStatus.ERROR) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (upd.hasUpdate) {
                                    Button(
                                        onClick = onOpenUpdateDialog,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isDownloading) Icons.Rounded.Download else Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isDownloading) s.l("查看下载进度", "Progress") else s.l("立即更新", "Update Now"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = onCheckForUpdates,
                                        enabled = !isChecking,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    ) {
                                        if (isChecking) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (isChecking) s.l("检查中…", "Checking…") else s.l("检查更新", "Check Updates"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = onOpenReleasesInBrowser,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Releases",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.l("启动时自动检查更新", "Auto-check on startup"),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = if (state.chinaMirror) {
                                            s.l("静默查询 Gitee 镜像最新正式版", "Silently query latest Gitee mirror release")
                                        } else {
                                            s.l("静默查询 GitHub Releases 最新正式版", "Silently query latest GitHub Release")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = upd.autoCheckEnabled,
                                    onCheckedChange = onSetAutoCheckUpdates,
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = s.l("中国大陆镜像", "Mainland China mirror"),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = s.l(
                                            "优先使用 Gitee 镜像（https://gitee.com/flowbench-org/flowbench-android）检查更新与下载插件",
                                            "Prefer the Gitee mirror (https://gitee.com/flowbench-org/flowbench-android) for updates and plugins",
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.chinaMirror,
                                    onCheckedChange = onSetChinaMirror,
                                )
                            }
                        }
                    }
                }
            } else {
                // F-Droid flavor: still expose Mainland China mirror for Plugin Marketplace downloads
                item {
                    SectionCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.l("中国大陆镜像", "Mainland China mirror"),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = s.l(
                                        "优先使用 Gitee 镜像（https://gitee.com/flowbench-org/flowbench-android）下载插件",
                                        "Prefer the Gitee mirror (https://gitee.com/flowbench-org/flowbench-android) for marketplace plugins",
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.chinaMirror,
                                onCheckedChange = onSetChinaMirror,
                            )
                        }
                    }
                }
            }

            // About & Architecture note
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isDark) {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Image(
                                    painter = painterResource(
                                        id = if (isDark) R.drawable.flowbench_logo_dark else R.drawable.flowbench_logo
                                    ),
                                    contentDescription = "FlowBench",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = s.l("关于 FlowBench 安卓端", "About FlowBench Companion"),
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.DISTRIBUTION_CHANNEL})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            text = s.l(
                                "仅用于同一局域网或 Tailscale 等虚拟局域网内监控与控制 FlowBench 桌面端及服务器节点。" +
                                    "本客户端不包含内网穿透服务，也不内置本地压测引擎。",
                                "Remote monitor & controller for FlowBench Desktop and server agents over LAN or Tailscale. " +
                                    "Includes no tunneling service and no local load-testing engine.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!state.update.enabled) {
                            Text(
                                text = s.l(
                                    "当前为 F-Droid 分发版，应用更新由 F-Droid 客户端管理。",
                                    "F-Droid edition: updates are managed by the F-Droid client.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirm unpair dialog
    pendingRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text(s.l("移除已配对电脑", "Remove Paired PC")) },
            text = {
                Text(
                    s.l(
                        "确定移除「${target.pcName}」？后续需要重新扫码才能再次连接。",
                        "Remove “${target.pcName}”? You will need to scan the QR code again to reconnect.",
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemove = null
                        onRemoveComputer(target.id)
                    }
                ) {
                    Text(s.l("移除", "Remove"), color = sem.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text(s.l("取消", "Cancel"))
                }
            },
        )
    }

    // Confirm remote PC shutdown dialog
    if (showShutdownConfirm) {
        val pcName = state.status?.pc?.hostname?.ifBlank { state.activeComputer?.pcName.orEmpty() }
            ?: state.activeComputer?.pcName.orEmpty().ifBlank { "PC" }
        AlertDialog(
            onDismissRequest = { showShutdownConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = sem.danger,
                )
            },
            title = { Text(s.l("确认远程关闭电脑", "Shut Down PC?")) },
            text = {
                Text(
                    s.l(
                        "确定要关闭电脑「$pcName」吗？\n电脑将在 10 秒后开始关机，请确保已保存所有重要文件（关机前可点击“取消关机”中止）。",
                        "Are you sure you want to shut down “$pcName”?\nThe PC will power off in 10 seconds. Make sure unsaved work is saved (you can tap Cancel before it starts).",
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showShutdownConfirm = false
                        onShutdownPc()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = sem.danger,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(s.l("确认关机", "Shut Down"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showShutdownConfirm = false }) {
                    Text(s.l("取消", "Cancel"))
                }
            },
        )
    }

    // Desktop Audit Log viewer dialog
    if (state.showLogsDialog) {
        AlertDialog(
            onDismissRequest = onCloseDesktopLogs,
            title = { Text(s.l("电脑端审计日志", "PC Audit Logs")) },
            text = {
                if (state.logsLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (state.logsLines.isEmpty()) {
                    Text(s.l("暂无日志记录", "No audit log entries found."))
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.logsLines.asReversed().forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onCloseDesktopLogs) {
                    Text(s.l("关闭", "Close"))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeColorPicker(selected: ThemeColor?, onSelect: (ThemeColor) -> Unit) {
    val s = LocalAppStrings.current
    val dark = LocalIsDarkTheme.current
    fun label(color: ThemeColor) = when (color) {
        ThemeColor.BLUE -> s.l("经典蓝", "Classic blue")
        ThemeColor.TEAL -> s.l("青绿", "Teal")
        ThemeColor.PURPLE -> s.l("紫罗兰", "Violet")
        ThemeColor.ROSE -> s.l("玫红", "Rose")
        ThemeColor.ORANGE -> s.l("暖橙", "Warm orange")
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(s.l("主题色", "Theme color"), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = selected?.let(::label) ?: s.l("跟随壁纸", "Wallpaper"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ThemeColor.entries.forEach { color ->
                val scheme = color.scheme(dark)
                val checked = color == selected
                val name = label(color)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(selected = checked, role = Role.RadioButton, onClick = { onSelect(color) })
                        .semantics { contentDescription = name }
                        .padding(2.dp)
                        .then(if (checked) Modifier.border(2.dp, scheme.primary, CircleShape) else Modifier)
                        .padding(5.dp)
                        .background(scheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (checked) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconPicker(
    selected: AppIconStyle,
    onSelect: (AppIconStyle) -> Unit,
) {
    val s = LocalAppStrings.current
    fun label(style: AppIconStyle) = when (style) {
        AppIconStyle.SYSTEM -> s.l("跟随系统", "System")
        AppIconStyle.LIGHT -> s.l("浅色", "Light")
        AppIconStyle.DARK -> s.l("深色", "Dark")
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(s.l("应用图标", "App icon"), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = label(selected),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIconStyle.entries.forEach { style ->
                val checked = style == selected
                val name = label(style)
                val borderColor = if (checked) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                }
                val containerColor = if (checked) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(containerColor)
                        .border(if (checked) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
                        .selectable(
                            selected = checked,
                            role = Role.RadioButton,
                            onClick = { onSelect(style) },
                        )
                        .semantics { contentDescription = name }
                        .padding(vertical = 10.dp, horizontal = 6.dp),
                ) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(16.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AppIconPreviewBadge(style = style)
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (checked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Text(
            text = s.l(
                "切换后桌面图标可能需要几秒刷新，部分桌面需返回主屏幕生效",
                "The home screen icon may take a few seconds to refresh after switching.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AppIconPreviewBadge(style: AppIconStyle) {
    Box(
        modifier = Modifier.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (style) {
            AppIconStyle.LIGHT -> {
                Image(
                    painter = painterResource(id = R.drawable.flowbench_logo),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                )
            }

            AppIconStyle.DARK -> {
                Image(
                    painter = painterResource(id = R.drawable.flowbench_logo_dark),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                )
            }

            AppIconStyle.SYSTEM -> {
                Image(
                    painter = painterResource(id = R.drawable.flowbench_logo),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(right = size.width / 2f) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .padding(4.dp),
                )
                Image(
                    painter = painterResource(id = R.drawable.flowbench_logo_dark),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(left = size.width / 2f) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .padding(4.dp),
                )
            }
        }
    }
}
