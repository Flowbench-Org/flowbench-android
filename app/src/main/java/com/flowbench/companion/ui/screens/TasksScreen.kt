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
import androidx.compose.material.icons.rounded.GroupWork
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.data.formatDuration
import com.flowbench.companion.ui.components.MetricStatTile
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.components.stateBadgeColors
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.AppUiState

@Composable
fun TasksScreen(
    state: AppUiState,
    onStartLocalStress: () -> Unit,
    onPauseLocalStress: () -> Unit,
    onResumeLocalStress: () -> Unit,
    onStopLocalStress: () -> Unit,
    onStopCollabBroadcast: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val status = state.status
    val stress = status?.stress
    val allowControl = status?.pc?.allowControl ?: true

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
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
                                s.l("已授权 ${plan.authorizedCount} / ${plan.totalCount} · 可远程启动",
                                    "Authorized ${plan.authorizedCount} / ${plan.totalCount} · Ready to start remotely")
                            } else {
                                s.l("已授权 ${plan.authorizedCount} / ${plan.totalCount} · 请先在电脑端确认目标授权",
                                    "Authorized ${plan.authorizedCount} / ${plan.totalCount} · Authorize targets on PC first")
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

        // Collaborative Testing status card (if active)
        val collab = status?.collab
        if (collab != null && collab.active) {
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        val roleLabel = if (collab.role == "host") s.l("主控模式", "Host") else s.l("节点模式", "Node")
                        Text(
                            text = buildString {
                                append(roleLabel)
                                append(" · ")
                                append(s.l("在线节点 ${collab.nodeCount}", "${collab.nodeCount} nodes"))
                                if (collab.inviteCode.isNotBlank()) {
                                    append(" · ")
                                    append(s.l("邀请码 ${collab.inviteCode}", "Code ${collab.inviteCode}"))
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricStatTile(label = s.l("协同 QPS", "Collab QPS"), value = String.format("%.1f", collab.qps), modifier = Modifier.weight(1f))
                            MetricStatTile(label = s.l("累计请求", "Total"), value = "${collab.total}", modifier = Modifier.weight(1f))
                        }
                        if (collab.role == "host") {
                            OutlinedButton(
                                onClick = onStopCollabBroadcast,
                                enabled = allowControl && !state.actionBusy,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.l("广播停止所有协同节点", "Broadcast Stop to All Nodes"))
                            }
                        }
                    }
                }
            }
        }
    }
}
