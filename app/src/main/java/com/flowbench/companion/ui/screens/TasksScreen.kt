package com.flowbench.companion.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GroupWork
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.CollabStatus
import com.flowbench.companion.data.StressPlanInfo
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.data.formatDuration
import com.flowbench.companion.ui.components.ExpressiveSegmentedRow
import com.flowbench.companion.ui.components.MetricStatTile
import com.flowbench.companion.ui.components.PcConnectionBanner
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.components.stateBadgeColors
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.AppUiState
import com.flowbench.companion.viewmodel.ConnectionState

@Composable
fun TasksScreen(
    state: AppUiState,
    onStartLocalStress: () -> Unit,
    onPauseLocalStress: () -> Unit,
    onResumeLocalStress: () -> Unit,
    onStopLocalStress: () -> Unit,
    onHostCollab: (mode: String, maxNodes: Int) -> Unit,
    onStartCollabBroadcast: () -> Unit,
    onStopCollabBroadcast: () -> Unit,
    onMessage: (String) -> Unit,
    onCloseCollabSession: () -> Unit,
    onRetryConnect: () -> Unit = {},
    onRepairQr: () -> Unit = {},
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val clipboard = LocalClipboardManager.current
    val onCopy: (String, String) -> Unit = { text, confirmation ->
        clipboard.setText(AnnotatedString(text))
        onMessage(confirmation)
    }
    val status = state.status
    val stress = status?.stress
    val collab = status?.collab
    val allowControl = status?.pc?.allowControl ?: true
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Local Stress, 1 = Collab

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.REVOKED) {
            item {
                PcConnectionBanner(
                    connectionState = state.connectionState,
                    onRetryConnect = onRetryConnect,
                    onRepairQr = onRepairQr,
                    isRetrying = state.retryingConnection,
                )
            }
        }

        // Sub-section switcher inside Tasks (Local Stress vs Collaborative Testing)
        item {
            val collabLabel = if (collab?.active == true) {
                s.l("协同测试 (${collab.nodeCount})", "Collab (${collab.nodeCount})")
            } else {
                s.l("协同测试", "Collab")
            }
            ExpressiveSegmentedRow(
                options = listOf(
                    0 to s.l("本机压测", "Local Test"),
                    1 to collabLabel,
                ),
                selected = subTab,
                onSelect = { subTab = it },
            )
        }

        if (subTab == 0) {
            // Live status & controls card
            item {
                val stName = stress?.state ?: "idle"
                val (bg, fg, dot) = stateBadgeColors(stName)
                val pct = ((stress?.progress ?: 0.0) * 100.0).coerceIn(0.0, 100.0)

                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.l("电脑压测实时进度", "PC Live Test Progress"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            StatusPill(
                                text = s.stressStateLabel(stName),
                                containerColor = bg,
                                contentColor = fg,
                                dotColor = dot,
                            )
                        }

                        // Progress bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val timeText = if (stress != null && (stress.running || stress.state == "completed")) {
                                "${formatDuration(stress.elapsedSeconds, s.isZh)} / ${formatDuration(stress.durationSeconds, s.isZh)}"
                            } else {
                                s.l("尚未运行", "Not running")
                            }
                            Text(timeText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                String.format("%.1f%%", pct),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (stress?.progress ?: 0.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            strokeCap = StrokeCap.Round,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )

                        // 6 telemetry tiles (2x3)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricStatTile(
                                label = s.l("已发送", "Sent"),
                                value = "${stress?.total ?: 0}",
                                valueColor = MaterialTheme.colorScheme.primary,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("成功", "Success"),
                                value = "${stress?.success ?: 0}",
                                valueColor = sem.success,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("失败", "Failed"),
                                value = "${stress?.fail ?: 0}",
                                valueColor = if ((stress?.fail ?: 0L) > 0) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricStatTile(
                                label = s.l("实时 QPS", "Live QPS"),
                                value = String.format("%.1f", stress?.qps ?: 0.0),
                                valueColor = MaterialTheme.colorScheme.primary,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("平均延迟", "Avg ms"),
                                value = String.format("%.1f", stress?.avgMs ?: 0.0),
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("活跃线程", "Threads"),
                                value = "${stress?.activeThreads ?: 0}",
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        MetricStatTile(
                            label = s.l("总发送流量", "Total Sent Traffic"),
                            value = formatBytes(stress?.bytesTx ?: 0L),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (!stress?.lastError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = sem.dangerContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = s.l("最近错误：", "Last error: ") + s.errorCodeLabel(stress!!.lastError),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.onDangerContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (stress?.running == true) {
                                if (stress.paused) {
                                    Button(
                                        onClick = onResumeLocalStress,
                                        enabled = allowControl && !state.actionBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.l("继续", "Resume"))
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = onPauseLocalStress,
                                        enabled = allowControl && !state.actionBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.l("暂停", "Pause"))
                                    }
                                }
                                OutlinedButton(
                                    onClick = onStopLocalStress,
                                    enabled = allowControl && !state.actionBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.l("停止任务", "Stop"))
                                }
                            } else {
                                Button(
                                    onClick = onStartLocalStress,
                                    enabled = allowControl && !state.actionBusy && (stress?.plan?.allAuthorized == true),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(s.l("使用电脑端预设配置启动测试", "Start PC Configured Test"))
                                }
                            }
                        }
                    }
                }
            }

            // Quick jump banner when Collaborative Testing is active
            if (collab != null && collab.active) {
                item {
                    val roleLabel = if (collab.role == "host") s.l("主控模式", "Host") else s.l("节点模式", "Node")
                    SectionCard(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { subTab = 1 },
                        containerColor = sem.infoContainer.copy(alpha = 0.55f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.GroupWork, contentDescription = null, tint = sem.info)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.l("协同测试进行中", "Collaborative Session Active"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = sem.onInfoContainer,
                                )
                                Text(
                                    text = "$roleLabel · ${s.l("在线节点 ${collab.nodeCount}", "${collab.nodeCount} nodes")} · ${String.format("%.1f QPS", collab.qps)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.onInfoContainer.copy(alpha = 0.85f),
                                )
                            }
                            Text(
                                text = s.l("查看 →", "View →"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = sem.info,
                            )
                        }
                    }
                }
            }

            // Per-target live breakdown (when multi-target or active)
            val liveTargets = stress?.targets.orEmpty()
            if (liveTargets.isNotEmpty()) {
                item {
                    SectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = s.l("分目标实时统计（${liveTargets.size}）", "Per-Target Live Stats (${liveTargets.size})"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            liveTargets.forEachIndexed { idx, t ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(t.host, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "✓ ${t.success}  ✗ ${t.fail}  ·  ${String.format("%.1f ms", t.avgMs)}  ·  ${formatBytes(t.bytesTx)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = String.format("%.1f QPS", t.qps),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Desktop Test Plan (Read-only preview — reminds Android doesn't run local tests)
            item {
                val plan = stress?.plan
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.l("电脑端测试计划", "PC Test Plan"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            if (plan != null) {
                                val protoText = if (plan.protocol == "ICMP") "ICMP" else "${plan.protocol} · ${plan.port}"
                                StatusPill(
                                    text = protoText,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }

                        if (plan == null || plan.totalCount == 0) {
                            Text(
                                text = s.l("电脑端压力测试页当前未填写目标。", "No targets currently entered on the PC Stress Test page."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = plan.targets.joinToString("\n") { "• $it" },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricStatTile(
                                    label = s.l("速率上限", "Rate Cap"),
                                    value = "${plan.rate * plan.totalCount} QPS",
                                    modifier = Modifier.weight(1f),
                                )
                                MetricStatTile(
                                    label = s.l("并发 / 时长", "Threads / Dur"),
                                    value = "${plan.threads * plan.totalCount} · ${formatDuration(plan.durationSeconds.toDouble(), s.isZh)}",
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            val authProgress = if (plan.totalCount > 0) plan.authorizedCount.toFloat() / plan.totalCount else 0f
                            LinearProgressIndicator(
                                progress = { authProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (plan.allAuthorized) sem.success else sem.warning,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            )
                            Text(
                                text = if (plan.allAuthorized) {
                                    s.l(
                                        "已授权 ${plan.authorizedCount} / ${plan.totalCount} · 可远程启动",
                                        "Authorized ${plan.authorizedCount} / ${plan.totalCount} · Ready to start remotely",
                                    )
                                } else {
                                    s.l(
                                        "已授权 ${plan.authorizedCount} / ${plan.totalCount} · 请先在电脑端确认目标授权",
                                        "Authorized ${plan.authorizedCount} / ${plan.totalCount} · Authorize targets on PC first",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (plan.allAuthorized) sem.success else sem.warning,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = s.l(
                                    "安卓版不内置本地压测功能，目标编辑与合规授权请在电脑端完成。",
                                    "Android has no local load engine; target configuration and legal authorization stay on the PC.",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Latest Summary Report
            val report = stress?.lastReport
            if (report != null) {
                item {
                    val errRate = if (report.total > 0) report.fail * 100.0 / report.total else 0.0
                    SectionCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = s.l("最近一次汇总报告", "Latest Summary Report"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${report.protocol} · ${report.target} · ${formatDuration(report.duration, s.isZh)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricStatTile(
                                    label = s.l("总请求 / 错误率", "Total / Err%"),
                                    value = "${report.total} (${String.format("%.1f%%", errRate)})",
                                    modifier = Modifier.weight(1f),
                                )
                                MetricStatTile(
                                    label = s.l("发送流量", "Traffic"),
                                    value = formatBytes(report.bytesTx),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MetricStatTile(label = "Avg", value = String.format("%.1fms", report.avg), compact = true, modifier = Modifier.weight(1f))
                                MetricStatTile(label = "P50", value = String.format("%.1fms", report.p50), compact = true, modifier = Modifier.weight(1f))
                                MetricStatTile(label = "P90", value = String.format("%.1fms", report.p90), compact = true, modifier = Modifier.weight(1f))
                                MetricStatTile(label = "P99", value = String.format("%.1fms", report.p99), compact = true, modifier = Modifier.weight(1f))
                            }
                            if (report.errors.isNotEmpty()) {
                                val breakdown = report.errors.entries
                                    .sortedByDescending { it.value }
                                    .take(4)
                                    .joinToString(" · ") { "${s.errorCodeLabel(it.key)} ×${it.value}" }
                                Text(
                                    text = s.l("失败分布：", "Errors: ") + breakdown,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.danger,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Collaborative Testing full view (inside Tasks tab)
            item {
                CollabSessionCard(
                    collab = collab,
                    plan = stress?.plan,
                    allowControl = allowControl,
                    actionBusy = state.actionBusy,
                    onHostCollab = onHostCollab,
                    onStartCollabBroadcast = onStartCollabBroadcast,
                    onStopCollabBroadcast = onStopCollabBroadcast,
                    onCloseCollabSession = onCloseCollabSession,
                    onCopy = onCopy,
                )
            }

            if (collab != null && (collab.active || collab.total > 0L)) {
                item {
                    CollabAggregateCard(collab = collab)
                }
            }

            if (collab != null && (collab.active || collab.nodes.isNotEmpty())) {
                item {
                    CollabNodesCard(collab = collab)
                }
            }

            item {
                CollabLogsCard(logs = collab?.logs.orEmpty(), onCopy = onCopy)
            }
        }
    }
}

@Composable
private fun CollabSessionCard(
    collab: CollabStatus?,
    plan: StressPlanInfo?,
    allowControl: Boolean,
    actionBusy: Boolean,
    onHostCollab: (mode: String, maxNodes: Int) -> Unit,
    onStartCollabBroadcast: () -> Unit,
    onStopCollabBroadcast: () -> Unit,
    onCopy: (String, String) -> Unit,
    onCloseCollabSession: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current

    var selectedMode by rememberSaveable { mutableStateOf("relay") }

    val role = collab?.role ?: "idle"
    val roleLabel = when (role) {
        "host" -> s.l("主控模式", "Host")
        "node" -> s.l("节点模式", "Node")
        else -> s.l("未开启", "Inactive")
    }
    val (pillBg, pillFg, pillDot) = when (role) {
        "host" -> Triple(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, MaterialTheme.colorScheme.primary)
        "node" -> Triple(sem.successContainer, sem.onSuccessContainer, sem.success)
        else -> Triple(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.outline)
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
                    Icon(Icons.Rounded.GroupWork, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = s.l("协同测试会话", "Collaborative Session"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                StatusPill(
                    text = roleLabel,
                    containerColor = pillBg,
                    contentColor = pillFg,
                    dotColor = pillDot,
                )
            }

            if (collab == null || !collab.active) {
                Text(
                    text = s.l(
                        "电脑端当前未开启协同测试。可直接在此选择模式并发起协同会话，生成邀请码供其他节点加入。",
                        "No active collaborative session on PC. Pick a connection mode below to host a session and generate an invite code for other nodes.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ExpressiveSegmentedRow(
                    options = listOf(
                        "relay" to s.l("中继模式（外网）", "Relay (WAN)"),
                        "direct" to s.l("直连模式（局域网）", "Direct (LAN)"),
                    ),
                    selected = selectedMode,
                    onSelect = { selectedMode = it },
                )
                val defaultMaxNodes = collab?.maxNodes?.takeIf { it > 0 }?.coerceIn(1, 64) ?: 8
                Button(
                    onClick = { onHostCollab(selectedMode, defaultMaxNodes) },
                    enabled = allowControl && !actionBusy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.l("发起协同（生成邀请码）", "Host Session (Generate Invite)"),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!allowControl) {
                    Text(
                        text = s.l(
                            "电脑端当前为只读模式，请在电脑开启「允许手机控制」后操作。",
                            "PC is in view-only mode; enable remote control on the PC to start.",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = sem.warning,
                    )
                }
            } else {
                // Connection mode & network info
                val isRelay = collab.mode.equals("relay", ignoreCase = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = if (isRelay) s.l("中继模式", "Relay") else s.l("直连模式（局域网）", "Direct (LAN)"),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    if (isRelay) {
                        StatusPill(
                            text = if (collab.relayConnected) s.l("中继已连通", "Relay Connected") else s.l("中继连接中", "Connecting Relay"),
                            containerColor = if (collab.relayConnected) sem.successContainer else sem.warningContainer,
                            contentColor = if (collab.relayConnected) sem.onSuccessContainer else sem.onWarningContainer,
                            dotColor = if (collab.relayConnected) sem.success else sem.warning,
                        )
                    }
                }

                if (isRelay && collab.relayAddr.isNotBlank()) {
                    Text(
                        text = s.localizeCollabRelayAddr(collab.relayAddr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (role == "node" && collab.nodeName.isNotBlank()) {
                    Text(
                        text = s.l("当前节点名：", "Node name: ") + collab.nodeName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Invite code box (with countdown, one-tap copy & regenerate when expired)
                if (collab.inviteCode.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = s.l("邀请码", "Invite Code"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = collab.inviteCode,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (role == "host" && collab.inviteRemainingSeconds >= 0) {
                                    val ttlText = if (collab.inviteRemainingSeconds > 0) {
                                        s.l(
                                            "剩余有效期 ${formatDuration(collab.inviteRemainingSeconds.toDouble(), true)}",
                                            "Expires in ${formatDuration(collab.inviteRemainingSeconds.toDouble(), false)}",
                                        )
                                    } else {
                                        s.l("邀请码已过期（已加入节点不受影响）", "Invite expired (joined nodes stay connected)")
                                    }
                                    Text(
                                        text = ttlText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (collab.inviteRemainingSeconds > 0) MaterialTheme.colorScheme.onSurfaceVariant else sem.warning,
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (role == "host" && collab.inviteRemainingSeconds == 0) {
                                    val regenMaxNodes = collab.maxNodes.takeIf { it > 0 }?.coerceIn(1, 64) ?: 8
                                    IconButton(
                                        onClick = { onHostCollab(collab.mode, regenMaxNodes) },
                                        enabled = allowControl && !actionBusy,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = s.l("重新生成邀请码", "Regenerate invite code"),
                                            tint = sem.warning,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        onCopy(collab.inviteCode, s.l("邀请码已复制", "Invite code copied"))
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = s.l("复制邀请码", "Copy invite code"),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Direct LAN host address (copyable)
                if (collab.lanAddress.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.l("主控局域网地址", "Host LAN Address"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = collab.lanAddress,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            IconButton(
                                onClick = {
                                    onCopy(collab.lanAddress, s.l("局域网地址已复制", "LAN address copied"))
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = s.l("复制局域网地址", "Copy LAN Address"),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                if (role == "host") {
                    val hasTargets = (plan?.totalCount ?: 0) > 0
                    val planAuthorized = plan?.allAuthorized == true
                    val canBroadcastStart = allowControl && !actionBusy && collab.nodeCount > 0 && planAuthorized

                    if (hasTargets && plan != null) {
                        val firstTarget = plan.targets.firstOrNull().orEmpty()
                        val protoPort = if (plan.protocol == "ICMP") "ICMP" else "${plan.protocol} · ${plan.port}"
                        Text(
                            text = s.l(
                                "将广播配置：$protoPort · $firstTarget · ${plan.rate} QPS/节点",
                                "Broadcast config: $protoPort · $firstTarget · ${plan.rate} QPS/node",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val startHint = when {
                        !allowControl -> s.l("电脑端当前为只读模式，无法广播控制。", "PC is in view-only mode; broadcast controls are disabled.")
                        collab.nodeCount <= 0 -> s.l("等待至少 1 个节点加入后可广播开始", "Wait for at least 1 node to join before broadcasting start")
                        !hasTargets -> s.l("请先在电脑端「压力测试」页填写测试目标", "Configure a target on the PC Stress Test page first")
                        !planAuthorized -> s.l("请先在电脑端确认目标授权后方可广播开始", "Authorize the target on PC before broadcasting start")
                        else -> null
                    }
                    if (startHint != null) {
                        Text(
                            text = startHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = sem.warning,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onStartCollabBroadcast,
                            enabled = canBroadcastStart,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = s.l("广播开始", "Broadcast Start"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = onStopCollabBroadcast,
                            enabled = allowControl && !actionBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = s.l("广播停止", "Broadcast Stop"),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    TextButton(
                        onClick = onCloseCollabSession,
                        enabled = allowControl && !actionBusy,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.l("关闭协同房间", "Close Collab Room"))
                    }
                }
            }
        }
    }
}

@Composable
private fun CollabAggregateCard(collab: CollabStatus) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = s.l("协同聚合统计", "Collab Aggregate Stats"),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricStatTile(
                    label = s.l("累计请求", "Total"),
                    value = "${collab.total}",
                    valueColor = MaterialTheme.colorScheme.primary,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricStatTile(
                    label = s.l("累计成功", "Success"),
                    value = "${collab.success}",
                    valueColor = sem.success,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricStatTile(
                    label = s.l("失败", "Failed"),
                    value = "${collab.fail}",
                    valueColor = if (collab.fail > 0L) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricStatTile(
                    label = s.l("协同 QPS", "Collab QPS"),
                    value = String.format("%.1f", collab.qps),
                    valueColor = MaterialTheme.colorScheme.primary,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
                MetricStatTile(
                    label = s.l("总发送流量", "Total Sent Traffic"),
                    value = formatBytes(collab.bytesTx),
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CollabNodesCard(collab: CollabStatus) {
    val s = LocalAppStrings.current
    val countBadge = if (collab.role == "host" && collab.maxNodes > 0) {
        "${collab.nodeCount} / ${collab.maxNodes}"
    } else {
        "${collab.nodeCount}"
    }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = s.l("节点状态", "Node Status"),
                    style = MaterialTheme.typography.titleMedium,
                )
                StatusPill(
                    text = s.l("在线 $countBadge", "$countBadge online"),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (collab.nodes.isEmpty()) {
                Text(
                    text = s.l("暂无节点连接，等待节点使用邀请码加入…", "No nodes connected yet; waiting for nodes to join…"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                collab.nodes.forEachIndexed { idx, node ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                    val (bg, fg, dot) = stateBadgeColors(node.state)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = node.name.ifBlank { "-" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                StatusPill(
                                    text = s.stressStateLabel(node.state),
                                    containerColor = bg,
                                    contentColor = fg,
                                    dotColor = dot,
                                )
                            }
                            Text(
                                text = "✓ ${node.success}  ✗ ${node.fail}  ·  ${formatBytes(node.bytesTx)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = String.format("%.1f QPS", node.qps),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollabLogsCard(logs: List<String>, onCopy: (String, String) -> Unit) {
    val s = LocalAppStrings.current

    val localizedLogs = remember(logs, s) {
        logs.map { s.localizeCollabLogLine(it) }
    }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = s.l("协同日志", "Collab Log"),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (localizedLogs.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onCopy(localizedLogs.joinToString("\n"), s.l("日志已复制", "Logs copied"))
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.l("复制日志", "Copy Log"), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (localizedLogs.isEmpty()) {
                Text(
                    text = s.l("暂无协同日志", "No collaborative log entries yet"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    localizedLogs.asReversed().forEach { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
