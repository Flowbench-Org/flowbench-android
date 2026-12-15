package com.flowbench.companion.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.data.formatDuration
import com.flowbench.companion.data.formatSpeedKbs
import com.flowbench.companion.ui.components.MetricStatTile
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.components.UsageMeterRow
import com.flowbench.companion.ui.components.stateBadgeColors
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.AppUiState
import com.flowbench.companion.viewmodel.ConnectionState

@Composable
fun OverviewScreen(
    state: AppUiState,
    onRetryConnect: () -> Unit,
    onRepairQr: () -> Unit,
    onStartLocalStress: () -> Unit,
    onPauseLocalStress: () -> Unit,
    onResumeLocalStress: () -> Unit,
    onStopLocalStress: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenServers: () -> Unit,
    onOpenMonitor: () -> Unit,
    onPauseAllRunningServers: () -> Unit,
    onResumeAllPausedServers: () -> Unit,
    onStopAllRunningServers: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val status = state.status
    val allowControl = status?.pc?.allowControl ?: true

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Connection / Revoked alert banner if needed
        if (state.connectionState == ConnectionState.REVOKED) {
            item {
                SectionCard(containerColor = sem.dangerContainer) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = s.l("设备配对已失效", "Device Pairing Revoked"),
                            style = MaterialTheme.typography.titleMedium,
                            color = sem.onDangerContainer,
                        )
                        Text(
                            text = s.l(
                                "电脑端已移除本机授权。请打开电脑端 FlowBench「手机互联」重新扫码配对。",
                                "This device was removed on the PC. Open FlowBench Desktop → Mobile Companion and scan again.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.onDangerContainer,
                        )
                        Button(onClick = onRepairQr) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(s.l("重新扫码配对", "Scan QR to Re-pair"))
                        }
                    }
                }
            }
        } else if (state.connectionState == ConnectionState.OFFLINE) {
            item {
                SectionCard(containerColor = sem.warningContainer) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = sem.onWarningContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.l("正在重连电脑…", "Reconnecting to PC…"),
                                style = MaterialTheme.typography.titleSmall,
                                color = sem.onWarningContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = s.l(
                                    "请确认电脑 FlowBench 正在运行，且处于同一局域网或 Tailscale 网络。",
                                    "Ensure FlowBench is running on the PC and both devices share the same LAN or Tailscale network.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.onWarningContainer,
                            )
                        }
                        TextButton(onClick = onRetryConnect) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Read-only notice if disabled on desktop
        if (status != null && !allowControl) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = s.l("当前为只读监控模式（电脑端已关闭远程控制）", "View-only mode (remote control disabled on PC)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        // Hero Card: Local PC Stress Task Progress & Controls
        item {
            val stress = status?.stress
            val stName = stress?.state ?: "idle"
            val (bg, fg, dot) = stateBadgeColors(stName)
            val progressPct = ((stress?.progress ?: 0.0) * 100.0).coerceIn(0.0, 100.0)

            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.l("电脑压测任务", "PC Stress Task"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val subtitle = when {
                                stress == null -> s.l("等待同步电脑状态…", "Waiting for PC status…")
                                stress.plan.targets.isNotEmpty() -> {
                                    val first = stress.plan.targets.first()
                                    val extra = if (stress.plan.targets.size > 1) " +${stress.plan.targets.size - 1}" else ""
                                    "${stress.plan.protocol} · $first$extra"
                                }
                                else -> s.l("电脑端尚未配置测试目标", "No target configured on PC yet")
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        StatusPill(
                            text = s.stressStateLabel(stName),
                            containerColor = bg,
                            contentColor = fg,
                            dotColor = dot,
                        )
                    }

                    // Progress bar + elapsed/total
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (stress != null && (stress.running || stress.state == "completed")) {
                                    "${formatDuration(stress.elapsedSeconds, s.isZh)} / ${formatDuration(stress.durationSeconds, s.isZh)}"
                                } else {
                                    s.l("计划时长 ${formatDuration((stress?.plan?.durationSeconds ?: 0).toDouble(), s.isZh)}",
                                        "Planned ${formatDuration((stress?.plan?.durationSeconds ?: 0).toDouble(), s.isZh)}")
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = String.format("%.0f%%", progressPct),
                                style = MaterialTheme.typography.labelLarge,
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
                    }

                    // Key live stats row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricStatTile(
                            label = s.l("实时 QPS", "Live QPS"),
                            value = String.format("%.1f", stress?.qps ?: 0.0),
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MetricStatTile(
                            label = s.l("成功 / 失败", "OK / Fail"),
                            value = "${stress?.success ?: 0} / ${stress?.fail ?: 0}",
                            valueColor = if ((stress?.fail ?: 0L) > 0) sem.danger else sem.success,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricStatTile(
                            label = s.l("平均延迟", "Avg Latency"),
                            value = String.format("%.1f ms", stress?.avgMs ?: 0.0),
                            modifier = Modifier.weight(1f),
                        )
                        MetricStatTile(
                            label = s.l("总发送流量", "Sent Traffic"),
                            value = formatBytes(stress?.bytesTx ?: 0L),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Direct Task Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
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
                                    Text(s.l("继续任务", "Resume"))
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
                                    Text(s.l("暂停任务", "Pause"))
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
                                Text(s.l("停止", "Stop"))
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onStartLocalStress,
                                enabled = allowControl && !state.actionBusy && (stress?.plan?.allAuthorized == true),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.l("启动电脑预设任务", "Start PC Plan"))
                            }
                            TextButton(onClick = onOpenTasks) {
                                Text(s.l("详情", "Details"))
                            }
                        }
                    }
                }
            }
        }

        // PC Resource Utilization Card
        item {
            val sys = status?.system
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = s.l("电脑资源占用", "PC Resource Usage"),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TextButton(onClick = onOpenMonitor) {
                            Text(s.l("实时曲线", "Charts"))
                        }
                    }

                    UsageMeterRow(
                        title = "CPU",
                        percent = sys?.cpuPercent ?: 0.0,
                    )

                    val memSubtitle = if ((sys?.memoryTotalGb ?: 0.0) > 0.0) {
                        String.format("%.1f / %.1f GB", sys?.memoryUsedGb ?: 0.0, sys?.memoryTotalGb ?: 0.0)
                    } else null
                    UsageMeterRow(
                        title = s.l("内存", "Memory"),
                        percent = sys?.memoryPercent ?: 0.0,
                        subtitle = memSubtitle,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = sem.chartDown, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(s.l("下行", "Down"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatSpeedKbs(sys?.downloadKbs ?: 0.0), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = sem.chartUp, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(s.l("上行", "Up"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatSpeedKbs(sys?.uploadKbs ?: 0.0), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val tcpStr = if ((sys?.tcpConnections ?: -1) >= 0) sys!!.tcpConnections.toString() else "--"
                        val procStr = if ((sys?.processCount ?: -1) >= 0) sys!!.processCount.toString() else "--"
                        Text(
                            text = s.l("TCP 连接：$tcpStr", "TCP connections: $tcpStr"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = s.l("进程数：$procStr", "Processes: $procStr"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Server Agents Summary Card
        item {
            val agents = status?.agents
            val agentItems = agents?.items.orEmpty()
            val totalServers = agentItems.size
            val onlineServers = agents?.onlineCount ?: 0
            val runningServers = agents?.runningCount ?: 0
            val pausedServers = agents?.pausedCount?.takeIf { it > 0 }
                ?: agentItems.count { it.job.state.equals("paused", ignoreCase = true) }
            val activeRunningCount = agentItems.count {
                it.job.state.lowercase() in setOf("running", "starting")
            }
            val anyRunning = runningServers > 0
            val totalTx = agents?.totalTx?.takeIf { it > 0 } ?: agentItems.sumOf { it.job.bytesTx }
            val totalReq = agents?.totalRequests?.takeIf { it > 0 } ?: agentItems.sumOf { it.job.total }
            val totalOk = agents?.totalSuccess?.takeIf { it > 0 } ?: agentItems.sumOf { it.job.success }
            val totalFail = agents?.totalFail?.takeIf { it > 0 } ?: agentItems.sumOf { it.job.fail }
            val avgMs = agents?.avgMs?.takeIf { it > 0.0 } ?: run {
                val reqSum = agentItems.filter { it.job.total > 0 && it.job.avgMs > 0.0 }.sumOf { it.job.total }
                if (reqSum > 0L) {
                    agentItems.filter { it.job.total > 0 && it.job.avgMs > 0.0 }
                        .sumOf { it.job.avgMs * it.job.total } / reqSum
                } else 0.0
            }
            val aggProgress = (agents?.progress ?: 0.0).coerceIn(0.0, 1.0)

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
                            Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = s.l("服务器节点", "Server Agents"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        TextButton(onClick = onOpenServers) {
                            Text(s.l("管理全部", "Manage All"))
                        }
                    }

                    if (agents == null || !agents.configured) {
                        Text(
                            text = s.l(
                                "电脑端尚未配置服务器节点控制通道。在电脑 FlowBench「服务器节点」页配置后，即可在此统一监控和控制。",
                                "No server control channel configured on the PC yet. Configure it in FlowBench Desktop → Server Agents.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (anyRunning || totalReq > 0L) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = s.l("全部服务器综合进度", "Combined Server Progress"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = String.format("%.0f%%", aggProgress * 100.0),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { aggProgress.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    strokeCap = StrokeCap.Round,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricStatTile(
                                label = s.l("在线节点", "Online"),
                                value = "$onlineServers / $totalServers",
                                valueColor = if (onlineServers > 0) sem.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("运行任务", "Active Jobs"),
                                value = "$runningServers",
                                valueColor = if (anyRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("合计 QPS", "Total QPS"),
                                value = String.format("%.0f", agents.totalQps),
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricStatTile(
                                label = s.l("全部发送流量", "Total Sent"),
                                value = formatBytes(totalTx),
                                valueColor = MaterialTheme.colorScheme.primary,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("成功 / 失败", "OK / Fail"),
                                value = "$totalOk / $totalFail",
                                valueColor = if (totalFail > 0L) sem.danger else if (totalOk > 0L) sem.success else MaterialTheme.colorScheme.onSurface,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("平均延迟", "Avg ms"),
                                value = String.format("%.1f", avgMs),
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        if (anyRunning) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (activeRunningCount > 0) {
                                    FilledTonalButton(
                                        onClick = onPauseAllRunningServers,
                                        enabled = allowControl && !state.actionBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.l("暂停全部", "Pause All"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                } else if (pausedServers > 0) {
                                    Button(
                                        onClick = onResumeAllPausedServers,
                                        enabled = allowControl && !state.actionBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(s.l("继续全部", "Resume All"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onStopAllRunningServers,
                                    enabled = allowControl && !state.actionBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.l("停止全部", "Stop All"), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
