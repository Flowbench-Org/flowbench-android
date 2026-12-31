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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.AgentItem
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.data.formatClockSkew
import com.flowbench.companion.data.formatDuration
import com.flowbench.companion.data.formatSpeedKbs
import com.flowbench.companion.data.matchesAgentQuery
import com.flowbench.companion.ui.components.MetricStatTile
import com.flowbench.companion.ui.components.PcConnectionBanner
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.components.stateBadgeColors
import com.flowbench.companion.ui.components.usageColor
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.AppUiState
import com.flowbench.companion.viewmodel.ConnectionState

@Composable
fun ServersScreen(
    state: AppUiState,
    onRefreshAgents: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAllOnline: () -> Unit,
    onSelectAgentIds: (Collection<String>) -> Unit,
    onUnselectAgentIds: (Collection<String>) -> Unit,
    onClearSelection: () -> Unit,
    onStartAgents: (List<String>) -> Unit,
    onPauseAgents: (List<String>) -> Unit,
    onResumeAgents: (List<String>) -> Unit,
    onStopAgents: (List<String>) -> Unit,
    onOpenAgentMonitor: (String) -> Unit,
    onRetryConnect: () -> Unit = {},
    onRepairQr: () -> Unit = {},
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val focusManager = LocalFocusManager.current
    val status = state.status
    val agents = status?.agents
    val items = agents?.items.orEmpty()
    val allowControl = status?.pc?.allowControl ?: true
    val selected = state.selectedAgentIds
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showBatchSheet by remember { mutableStateOf(false) }
    val isSearching = searchQuery.isNotBlank()
    val filteredItems = remember(items, searchQuery) {
        if (searchQuery.isBlank()) items else items.filter { matchesAgentQuery(it, searchQuery) }
    }
    val filteredIds = remember(filteredItems) { filteredItems.map { it.agentId } }
    val allFilteredSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selected }
    val allItemsSelected = items.isNotEmpty() && items.all { it.agentId in selected }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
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

        // Summary, Search & Selection header card
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.l("服务器节点管理", "Server Agents"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val connText = when {
                                state.connectionState == ConnectionState.OFFLINE -> s.pcNotConnectedShort()
                                state.connectionState == ConnectionState.REVOKED -> s.l("设备配对已失效", "Device Pairing Revoked")
                                agents == null -> s.l("等待连接电脑…", "Waiting for PC…")
                                !agents.configured -> s.l("电脑端尚未配置控制通道", "Not configured on PC")
                                agents.connection == "error" -> s.l("通道错误：${agents.connectionError}", "Channel error: ${agents.connectionError}")
                                else -> s.l(
                                    "在线 ${agents.onlineCount}/${items.size} · 运行中 ${agents.runningCount} · 合计 ${String.format("%.1f", agents.totalQps)} QPS",
                                    "${agents.onlineCount}/${items.size} online · ${agents.runningCount} active · ${String.format("%.1f", agents.totalQps)} QPS",
                                )
                            }
                            Text(
                                text = connText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (agents?.connection == "error" || state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.REVOKED) {
                                    sem.danger
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        IconButton(
                            onClick = onRefreshAgents,
                            enabled = !state.actionBusy && agents?.configured == true,
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = s.l("刷新节点", "Refresh"))
                        }
                    }

                    if (items.isNotEmpty()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            placeholder = {
                                Text(
                                    text = s.l("搜索名称、ID、主机名、系统或状态…", "Search name, ID, host, OS, or state…"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = s.l("清除搜索", "Clear search"),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isSearching) {
                                TextButton(
                                    onClick = {
                                        if (allFilteredSelected) onUnselectAgentIds(filteredIds)
                                        else onSelectAgentIds(filteredIds)
                                    },
                                    enabled = filteredIds.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (allFilteredSelected) {
                                            s.l("取消选中 (${filteredIds.size})", "Unselect (${filteredIds.size})")
                                        } else {
                                            s.l("全选匹配 (${filteredIds.size})", "Select All (${filteredIds.size})")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (selected.isNotEmpty()) {
                                    TextButton(
                                        onClick = onClearSelection,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = s.l("清空 (${selected.size})", "Clear (${selected.size})"),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        if (allItemsSelected) onClearSelection()
                                        else onSelectAgentIds(items.map { it.agentId })
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.SelectAll, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (allItemsSelected) {
                                            s.l("取消全选", "Unselect All")
                                        } else {
                                            s.l("全选 (${items.size})", "Select All (${items.size})")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (selected.isNotEmpty()) {
                                    TextButton(
                                        onClick = onClearSelection,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = s.l("清空 (${selected.size})", "Clear (${selected.size})"),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                } else if ((agents?.onlineCount ?: 0) in 1 until items.size) {
                                    TextButton(
                                        onClick = onSelectAllOnline,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = s.l("仅选在线 (${agents?.onlineCount ?: 0})", "Online (${agents?.onlineCount ?: 0})"),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            if (selected.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { showBatchSheet = true },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = s.l("批量操作 (${selected.size})", "Batch (${selected.size})"),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showBatchSheet = true },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = s.l("批量操作", "Batch"),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Aggregate Telemetry across ALL servers (shown above list when not actively searching)
        if (items.isNotEmpty() && agents != null && !isSearching) {
            item {
                val totalTx = agents.totalTx.takeIf { it > 0L } ?: items.sumOf { it.job.bytesTx }
                val totalQps = agents.totalQps.takeIf { it > 0.0 } ?: items.sumOf { it.job.qps }
                val totalReq = agents.totalRequests.takeIf { it > 0L } ?: items.sumOf { it.job.total }
                val totalOk = agents.totalSuccess.takeIf { it > 0L } ?: items.sumOf { it.job.success }
                val totalFail = agents.totalFail.takeIf { it > 0L } ?: items.sumOf { it.job.fail }
                val totalActive = agents.totalActive.takeIf { it > 0 } ?: items.sumOf { it.job.active }
                val avgMs = agents.avgMs.takeIf { it > 0.0 } ?: run {
                    val reqSum = items.filter { it.job.total > 0L && it.job.avgMs > 0.0 }.sumOf { it.job.total }
                    if (reqSum > 0L) {
                        items.filter { it.job.total > 0L && it.job.avgMs > 0.0 }
                            .sumOf { it.job.avgMs * it.job.total } / reqSum
                    } else {
                        val pos = items.map { it.job.avgMs }.filter { it > 0.0 }
                        if (pos.isNotEmpty()) pos.average() else 0.0
                    }
                }
                val runningIds = items.filter { it.job.state.lowercase() in setOf("running", "starting") }.map { it.agentId }
                val pausedIds = items.filter { it.job.state.lowercase() == "paused" }.map { it.agentId }
                val activeOrPausedIds = items.filter { it.job.state.lowercase() in setOf("running", "starting", "paused") }.map { it.agentId }
                val anyCompleted = items.any { it.job.state.equals("completed", ignoreCase = true) }
                val overallState = when {
                    runningIds.isNotEmpty() -> "running"
                    pausedIds.isNotEmpty() -> "paused"
                    anyCompleted -> "completed"
                    else -> "idle"
                }
                val (stBg, stFg, stDot) = stateBadgeColors(overallState)
                val aggProgress = (agents.progress.takeIf { it > 0.0 } ?: run {
                    val activeProgs = items.filter { it.job.state.lowercase() in setOf("running", "starting", "paused") }.map { it.job.progress }
                    val doneProgs = items.filter { it.job.state.equals("completed", ignoreCase = true) || it.job.total > 0L }.map { it.job.progress }
                    when {
                        activeProgs.isNotEmpty() -> activeProgs.average()
                        doneProgs.isNotEmpty() -> doneProgs.average()
                        else -> 0.0
                    }
                }).coerceIn(0.0, 1.0)
                val successRate = if (totalReq > 0L) (totalOk * 100.0 / totalReq) else 0.0
                val totalUpKbs = agents.totalUploadKbs.takeIf { it > 0.0 }
                    ?: items.filter { it.online }.mapNotNull { it.metrics }.sumOf { it.uploadKbs.coerceAtLeast(0.0) }
                val totalDownKbs = agents.totalDownloadKbs.takeIf { it > 0.0 }
                    ?: items.filter { it.online }.mapNotNull { it.metrics }.sumOf { it.downloadKbs.coerceAtLeast(0.0) }
                val hasAnyMetrics = items.any { it.online && it.metrics != null }

                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.l("全部服务器汇总数据", "All Servers Aggregate"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            StatusPill(
                                text = s.stressStateLabel(overallState),
                                containerColor = stBg,
                                contentColor = stFg,
                                dotColor = stDot,
                            )
                        }

                        if (activeOrPausedIds.isNotEmpty() || totalReq > 0L) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = s.l(
                                            "运行 ${runningIds.size} 台 · 暂停 ${pausedIds.size} 台 · 在线 ${agents.onlineCount}/${items.size} 台",
                                            "${runningIds.size} running · ${pausedIds.size} paused · ${agents.onlineCount}/${items.size} online",
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = String.format("%.1f%%", aggProgress * 100.0),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { aggProgress.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    strokeCap = StrokeCap.Round,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                )
                            }
                        }

                        // Row 1: Total Sent Traffic & Total Live QPS
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            MetricStatTile(
                                label = s.l("总发送流量", "Total Sent Traffic"),
                                value = formatBytes(totalTx),
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("合计实时 QPS", "Total Live QPS"),
                                value = String.format("%.1f", totalQps),
                                valueColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Row 2: Total Requests, Success, Failed
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricStatTile(
                                label = s.l("总请求", "Total"),
                                value = "$totalReq",
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("成功", "Success"),
                                value = "$totalOk",
                                valueColor = sem.success,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("失败", "Failed"),
                                value = "$totalFail",
                                valueColor = if (totalFail > 0L) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Row 3: Success Rate, Weighted Avg Latency, Active Threads
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MetricStatTile(
                                label = s.l("成功率", "Success %"),
                                value = if (totalReq > 0L) String.format("%.1f%%", successRate) else "--",
                                valueColor = if (totalReq > 0L && successRate < 95.0) sem.warning else MaterialTheme.colorScheme.onSurface,
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("平均延迟", "Avg ms"),
                                value = String.format("%.1f", avgMs),
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                            MetricStatTile(
                                label = s.l("活跃线程", "Threads"),
                                value = "$totalActive",
                                compact = true,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Combined Live NIC Speed across online servers
                        if (hasAnyMetrics) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = s.l("全部节点实时带宽", "Combined Server Bandwidth"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = sem.chartUp, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = formatSpeedKbs(totalUpKbs),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = sem.chartDown, modifier = Modifier.size(15.dp))
                                            Text(
                                                text = formatSpeedKbs(totalDownKbs),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quick all-server controls when any node is running/paused and no subset selected
                        if (activeOrPausedIds.isNotEmpty() && selected.isEmpty()) {
                            val showBothPauseAndResume = runningIds.isNotEmpty() && pausedIds.isNotEmpty()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (runningIds.isNotEmpty()) {
                                    FilledTonalButton(
                                        onClick = { onPauseAgents(runningIds) },
                                        enabled = allowControl && !state.actionBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (showBothPauseAndResume) s.l("暂停", "Pause") else s.l("暂停全部", "Pause All"),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (pausedIds.isNotEmpty()) {
                                    Button(
                                        onClick = { onResumeAgents(pausedIds) },
                                        enabled = allowControl && !state.actionBusy,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (showBothPauseAndResume) s.l("继续", "Resume") else s.l("继续全部", "Resume All"),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onStopAgents(activeOrPausedIds) },
                                    enabled = allowControl && !state.actionBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                ) {
                                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (showBothPauseAndResume) s.l("停止", "Stop") else s.l("停止全部", "Stop All"),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Dns,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (agents?.configured == true) {
                                s.l("暂未检测到已连接的服务器节点", "No server agents loaded yet")
                            } else {
                                s.l("未配置服务器节点", "Server agents not configured")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = s.l(
                                "在电脑端 FlowBench「服务器节点」页生成并启动节点后，点右上角刷新即可在手机上实时查看资源与控制任务。",
                                "Configure and start server agents in FlowBench Desktop → Server Agents, then tap refresh here.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                        )
                        if (agents?.configured == true) {
                            FilledTonalButton(onClick = onRefreshAgents, enabled = !state.actionBusy) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.l("立即刷新", "Refresh Now"))
                            }
                        }
                    }
                }
            }
        } else if (filteredItems.isEmpty()) {
            item {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(38.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = s.l("未找到匹配的服务器节点", "No matching server agents"),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = s.l(
                                "可尝试按名称、ID、主机名、Linux/Windows 或在线/离线搜索。",
                                "Try searching by name, ID, hostname, Linux/Windows, or online/offline.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp),
                        )
                        FilledTonalButton(onClick = { searchQuery = "" }) {
                            Text(s.l("清除搜索", "Clear Search"))
                        }
                    }
                }
            }
        } else {
            items(filteredItems, key = { it.agentId }) { agent ->
                ServerAgentCard(
                    agent = agent,
                    checked = agent.agentId in selected,
                    allowControl = allowControl,
                    busy = state.actionBusy,
                    onCheckedChange = { onToggleSelect(agent.agentId) },
                    onStart = { onStartAgents(listOf(agent.agentId)) },
                    onPause = { onPauseAgents(listOf(agent.agentId)) },
                    onResume = { onResumeAgents(listOf(agent.agentId)) },
                    onStop = { onStopAgents(listOf(agent.agentId)) },
                    onViewMonitor = { onOpenAgentMonitor(agent.agentId) },
                )
            }
        }
    }

    if (showBatchSheet) {
        ServerBatchActionsSheet(
            items = items,
            selected = selected,
            allowControl = allowControl,
            busy = state.actionBusy,
            onSelectAllOnline = onSelectAllOnline,
            onSelectAll = { onSelectAgentIds(items.map { it.agentId }) },
            onClearSelection = onClearSelection,
            onStart = { ids ->
                showBatchSheet = false
                onStartAgents(ids)
            },
            onPause = { ids ->
                showBatchSheet = false
                onPauseAgents(ids)
            },
            onResume = { ids ->
                showBatchSheet = false
                onResumeAgents(ids)
            },
            onStop = { ids ->
                showBatchSheet = false
                onStopAgents(ids)
            },
            onDismiss = { showBatchSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServerBatchActionsSheet(
    items: List<AgentItem>,
    selected: Set<String>,
    allowControl: Boolean,
    busy: Boolean,
    onSelectAllOnline: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onStart: (List<String>) -> Unit,
    onPause: (List<String>) -> Unit,
    onResume: (List<String>) -> Unit,
    onStop: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val ids = selected.toList()
    val byId = remember(items) { items.associateBy { it.agentId } }
    val onlineCount = ids.count { byId[it]?.online == true }
    val offlineCount = ids.size - onlineCount
    val totalOnlineCount = items.count { it.online }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = s.l("批量操作", "Batch Actions"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (ids.isNotEmpty()) {
                    StatusPill(
                        text = s.l("已选 ${ids.size} 台", "${ids.size} selected"),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            // Quick selection actions inside sheet
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (totalOnlineCount > 0) {
                    FilledTonalButton(
                        onClick = onSelectAllOnline,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = s.l("仅选在线 ($totalOnlineCount)", "Online ($totalOnlineCount)"),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onSelectAll,
                    enabled = items.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = s.l("全选 (${items.size})", "Select All (${items.size})"),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (ids.isNotEmpty()) {
                    TextButton(
                        onClick = onClearSelection,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = s.l("清空选择", "Clear Selection"),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            // Selection & online/offline status hint
            when {
                ids.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = s.l(
                                "尚未选择服务器节点，请先勾选或使用上方快捷选择。",
                                "No server agents selected. Check servers in the list or use the quick options above.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                onlineCount == 0 -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = sem.warningContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = sem.onWarningContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = s.l(
                                    "所选服务器均不在线，无法发送指令。",
                                    "Selected server(s) are offline; cannot send commands.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.onWarningContainer,
                            )
                        }
                    }
                }

                offlineCount > 0 -> {
                    Text(
                        text = s.l(
                            "已选择 ${ids.size} 台（在线 $onlineCount 台 · 离线 $offlineCount 台，发送时将跳过离线节点）",
                            "${ids.size} selected ($onlineCount online · $offlineCount offline will be skipped)",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.warning,
                    )
                }

                else -> {
                    Text(
                        text = s.l(
                            "已选择 ${ids.size} 台在线服务器",
                            "${ids.size} online server(s) selected",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Batch command buttons (2x2 clean layout)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { onStart(ids) },
                    enabled = allowControl && !busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.l("启动", "Start"), maxLines = 1, softWrap = false)
                }
                FilledTonalButton(
                    onClick = { onPause(ids) },
                    enabled = allowControl && !busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.l("暂停", "Pause"), maxLines = 1, softWrap = false)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = { onResume(ids) },
                    enabled = allowControl && !busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.l("继续", "Resume"), maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = { onStop(ids) },
                    enabled = allowControl && !busy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = sem.danger),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.l("停止", "Stop"), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun ServerAgentCard(
    agent: AgentItem,
    checked: Boolean,
    allowControl: Boolean,
    busy: Boolean,
    onCheckedChange: () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onViewMonitor: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val jobState = agent.job.state.lowercase()
    val isActiveJob = jobState in setOf("running", "starting", "paused")
    val isPaused = jobState == "paused"
    val (jobBg, jobFg, jobDot) = stateBadgeColors(jobState)
    val osIcon = when (agent.os.lowercase()) {
        "windows" -> Icons.Rounded.Computer
        "linux" -> Icons.Rounded.Terminal
        else -> Icons.Rounded.Dns
    }

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header row: checkbox, OS icon, name/meta, online badge (tapping anywhere on header toggles selection)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onCheckedChange() }
                    .padding(end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onCheckedChange() },
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(osIcon, contentDescription = null, modifier = Modifier.padding(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = agent.name.ifBlank { agent.agentId },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = listOf(
                        agent.os.replaceFirstChar { it.uppercase() }.ifBlank { s.l("服务器", "Server") },
                        agent.hostname,
                        agent.agentId,
                    ).filter { it.isNotBlank() }.joinToString(" · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(
                    text = if (agent.online) s.l("在线", "Online") else s.l("离线", "Offline"),
                    containerColor = if (agent.online) sem.successContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = if (agent.online) sem.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    dotColor = if (agent.online) sem.success else MaterialTheme.colorScheme.outline,
                )
            }

            // Limits + Clock skew
            agent.limits?.let { lim ->
                Text(
                    text = s.l(
                        "节点上限：${lim.maxRate.toInt()} QPS · ${lim.maxDuration} 秒 · ${lim.maxThreads} 线程",
                        "Limits: ${lim.maxRate.toInt()} QPS · ${lim.maxDuration}s · ${lim.maxThreads} threads",
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val skewText = formatClockSkew(agent.clockSkew, s.isZh)
            if (skewText != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = sem.warning, modifier = Modifier.size(16.dp))
                    Text(skewText, style = MaterialTheme.typography.labelSmall, color = sem.warning)
                }
            }

            // Job Status Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            text = s.stressStateLabel(jobState),
                            containerColor = jobBg,
                            contentColor = jobFg,
                            dotColor = jobDot,
                        )
                        Text(
                            text = String.format("%.1f QPS · %s", agent.job.qps, formatBytes(agent.job.bytesTx)),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (agent.job.target.isNotBlank()) {
                        val protoPrefix = if (agent.job.protocol.isNotBlank()) "${agent.job.protocol} · " else ""
                        val timeSuffix = if (agent.job.durationSeconds > 0.0) {
                            " · ${formatDuration(agent.job.elapsedSeconds, s.isZh)} / ${formatDuration(agent.job.durationSeconds, s.isZh)}"
                        } else ""
                        Text(
                            text = "$protoPrefix${agent.job.target}$timeSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isActiveJob || jobState == "completed") {
                        LinearProgressIndicator(
                            progress = { agent.job.progress.toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            strokeCap = StrokeCap.Round,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        )
                    }
                    Text(
                        text = s.l(
                            "总请求 ${agent.job.total} · 成功 ${agent.job.success} · 失败 ${agent.job.fail} · 延迟 ${String.format("%.1f", agent.job.avgMs)} ms · 线程 ${agent.job.active}",
                            "Total ${agent.job.total} · OK ${agent.job.success} · Fail ${agent.job.fail} · Avg ${String.format("%.1f", agent.job.avgMs)} ms · Threads ${agent.job.active}",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (agent.job.error.isNotBlank()) {
                        Text(
                            text = s.errorCodeLabel(agent.job.error),
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.danger,
                        )
                    }
                }
            }

            // Inline System Usage Mini-Bars (CPU / Memory / Network)
            val m = agent.metrics
            if (m != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MiniUsagePill(
                        label = "CPU",
                        percent = m.cpuPercent,
                        modifier = Modifier.weight(1f),
                    )
                    MiniUsagePill(
                        label = s.l("内存", "RAM"),
                        percent = m.memoryPercent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = "↓ ${formatSpeedKbs(m.downloadKbs)}   ↑ ${formatSpeedKbs(m.uploadKbs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Per-server controls + Monitor jump button
            val offlineTonalColors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val offlinePrimaryColors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isActiveJob) {
                    if (isPaused) {
                        Button(
                            onClick = onResume,
                            enabled = allowControl && !busy,
                            colors = if (agent.online) ButtonDefaults.buttonColors() else offlinePrimaryColors,
                            modifier = Modifier.weight(1.15f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = s.l("继续", "Resume"),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        FilledTonalButton(
                            onClick = onPause,
                            enabled = allowControl && !busy,
                            colors = if (agent.online) ButtonDefaults.filledTonalButtonColors() else offlineTonalColors,
                            modifier = Modifier.weight(1.1f),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = s.l("暂停", "Pause"),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onStop,
                        enabled = allowControl && !busy,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (agent.online) sem.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier.weight(0.9f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = s.l("停止", "Stop"),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = onStart,
                        enabled = allowControl && !busy,
                        colors = if (agent.online) ButtonDefaults.filledTonalButtonColors() else offlineTonalColors,
                        modifier = Modifier.weight(1.25f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = s.l("启动任务", "Start Job"),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OutlinedButton(
                    onClick = onViewMonitor,
                    modifier = if (isActiveJob) Modifier.weight(0.95f) else Modifier,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.MonitorHeart, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = s.l("曲线", "Chart"),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniUsagePill(
    label: String,
    percent: Double,
    modifier: Modifier = Modifier,
) {
    val clamped = percent.coerceIn(0.0, 100.0)
    val c = usageColor(clamped)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(String.format("%.1f%%", clamped), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c)
        }
        LinearProgressIndicator(
            progress = { (clamped / 100.0).toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = c,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
        )
    }
}
