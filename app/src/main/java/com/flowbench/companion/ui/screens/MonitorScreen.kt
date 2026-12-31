package com.flowbench.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.AgentItem
import com.flowbench.companion.data.MonitorSourceItem
import com.flowbench.companion.data.formatSpeedKbs
import com.flowbench.companion.data.matchesMonitorSourceQuery
import com.flowbench.companion.ui.components.ChartSeries
import com.flowbench.companion.ui.components.ExpressiveSegmentedRow
import com.flowbench.companion.ui.components.MetricLineChart
import com.flowbench.companion.ui.components.MetricStatTile
import com.flowbench.companion.ui.components.PcConnectionBanner
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.components.UsageMeterRow
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.AppUiState
import com.flowbench.companion.viewmodel.ConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonitorScreen(
    state: AppUiState,
    onSelectSource: (String) -> Unit,
    onSelectWindow: (Int) -> Unit,
    onTogglePaused: () -> Unit,
    onRetryConnect: () -> Unit = {},
    onRepairQr: () -> Unit = {},
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val focusManager = LocalFocusManager.current
    val monitor = state.monitor
    val pcName = state.status?.pc?.hostname?.ifBlank { state.activeComputer?.pcName.orEmpty() }
        ?: state.activeComputer?.pcName.orEmpty()

    val agentById = remember(state.status?.agents?.items) {
        state.status?.agents?.items.orEmpty().associateBy { it.agentId }
    }

    val sources = monitor?.sources?.takeIf { it.isNotEmpty() } ?: buildList {
        add(MonitorSourceItem(id = "", name = pcName.ifBlank { s.l("本机电脑", "This PC") }, kind = "pc", online = true))
        state.status?.agents?.items.orEmpty().forEach { ag ->
            add(MonitorSourceItem(id = ag.agentId, name = ag.name.ifBlank { ag.agentId }, kind = "agent", online = ag.online))
        }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAllSourcesSheet by remember { mutableStateOf(false) }

    val filteredSources = remember(sources, searchQuery, agentById) {
        if (searchQuery.isBlank()) {
            sources
        } else {
            sources.filter { src ->
                matchesMonitorSourceQuery(src, searchQuery, agentById[src.id])
            }
        }
    }

    val samples = monitor?.samples.orEmpty()
    val latest = monitor?.latest ?: if (state.monitorSource.isEmpty()) state.status?.system else null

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

        // Source selector + search + time window + pause toggle
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = s.l("监控对象", "Monitor Source"),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TextButton(
                            onClick = { showAllSourcesSheet = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.List, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = s.l("全部 (${sources.size})", "All (${sources.size})"),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        placeholder = {
                            Text(
                                text = s.l("搜索电脑或服务器名称 / ID…", "Search PC or server name / ID…"),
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
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (filteredSources.size == 1) {
                                    onSelectSource(filteredSources.first().id)
                                }
                                focusManager.clearFocus()
                            }
                        ),
                    )

                    if (filteredSources.isEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.l("未找到匹配的监控对象", "No matching monitor sources"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = { searchQuery = "" }) {
                                Text(s.l("清除", "Clear"))
                            }
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filteredSources, key = { it.id }) { src ->
                                val isSelected = src.id == state.monitorSource
                                val label = if (src.kind == "pc") {
                                    s.l("电脑 · ${src.name}", "PC · ${src.name}")
                                } else {
                                    src.name
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        onSelectSource(src.id)
                                        focusManager.clearFocus()
                                    },
                                    label = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                            if (src.kind != "pc") {
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(if (src.online) sem.success else MaterialTheme.colorScheme.outline)
                                                )
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (src.kind == "pc") Icons.Rounded.Computer else Icons.Rounded.Dns,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val windows = listOf(
                            60 to s.l("1 分钟", "1 min"),
                            300 to s.l("5 分钟", "5 min"),
                            900 to s.l("15 分钟", "15 min"),
                        )
                        ExpressiveSegmentedRow(
                            options = windows,
                            selected = state.monitorWindow,
                            onSelect = onSelectWindow,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalIconButton(onClick = onTogglePaused) {
                            Icon(
                                imageVector = if (state.monitorPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (state.monitorPaused) s.l("继续刷新曲线", "Resume charts") else s.l("暂停曲线", "Pause charts"),
                            )
                        }
                    }

                    if (monitor != null && monitor.status != "ok" && state.monitorSource.isNotEmpty()) {
                        val msg = when (monitor.status) {
                            "unsupported" -> s.l("该服务器节点版本较旧，未上报系统监控数据。", "This older server agent does not report system metrics.")
                            "unavailable" -> s.l("服务器暂无法采集系统指标：${monitor.error}", "Metrics unavailable: ${monitor.error}")
                            else -> s.l("正在等待服务器心跳上报监控数据…", "Waiting for server heartbeat metrics…")
                        }
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = sem.warning)
                    }
                }
            }
        }

        // Current snapshot tiles
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    UsageMeterRow(
                        title = s.l("CPU 使用率", "CPU Usage"),
                        percent = latest?.cpuPercent ?: 0.0,
                    )
                    val memSub = if ((latest?.memoryTotalGb ?: 0.0) > 0.0) {
                        String.format("%.1f / %.1f GB", latest?.memoryUsedGb ?: 0.0, latest?.memoryTotalGb ?: 0.0)
                    } else null
                    UsageMeterRow(
                        title = s.l("内存占用", "Memory Usage"),
                        percent = latest?.memoryPercent ?: 0.0,
                        subtitle = memSub,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricStatTile(
                            label = s.l("TCP 连接数", "TCP Connections"),
                            value = if ((latest?.tcpConnections ?: -1) >= 0) latest!!.tcpConnections.toString() else "--",
                            modifier = Modifier.weight(1f),
                        )
                        MetricStatTile(
                            label = s.l("进程数", "Processes"),
                            value = if ((latest?.processCount ?: -1) >= 0) latest!!.processCount.toString() else "--",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // CPU & Memory Trend Chart
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.l("CPU / 内存趋势", "CPU / Memory Trend"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    MetricLineChart(
                        seriesList = listOf(
                            ChartSeries(
                                label = "CPU",
                                color = sem.chartCpu,
                                values = samples.map { it.cpuPercent },
                                latestText = String.format("%.1f%%", latest?.cpuPercent ?: 0.0),
                            ),
                            ChartSeries(
                                label = s.l("内存", "Memory"),
                                color = sem.chartMemory,
                                values = samples.map { it.memoryPercent },
                                latestText = String.format("%.1f%%", latest?.memoryPercent ?: 0.0),
                            ),
                        ),
                        fixedMaxY = 100.0,
                        yLabelFormatter = { "${it.toInt()}%" },
                        emptyText = s.l("正在收集实时采样数据…", "Collecting live samples…"),
                    )
                }
            }
        }

        // Network Throughput Chart
        item {
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.l("网络吞吐速率", "Network Throughput"),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    MetricLineChart(
                        seriesList = listOf(
                            ChartSeries(
                                label = s.l("下行", "Download"),
                                color = sem.chartDown,
                                values = samples.map { it.downloadKbs },
                                latestText = formatSpeedKbs(latest?.downloadKbs ?: 0.0),
                            ),
                            ChartSeries(
                                label = s.l("上行", "Upload"),
                                color = sem.chartUp,
                                values = samples.map { it.uploadKbs },
                                latestText = formatSpeedKbs(latest?.uploadKbs ?: 0.0),
                            ),
                        ),
                        fixedMaxY = null,
                        yLabelFormatter = { v ->
                            if (v >= 1024.0) String.format("%.1fM", v / 1024.0)
                            else String.format("%.0fK", v)
                        },
                        emptyText = s.l("正在收集网络速率采样…", "Collecting network samples…"),
                    )
                }
            }
        }
    }

    if (showAllSourcesSheet) {
        MonitorSourcePickerSheet(
            sources = sources,
            agentById = agentById,
            selectedId = state.monitorSource,
            initialQuery = searchQuery,
            onSelect = { id ->
                onSelectSource(id)
                showAllSourcesSheet = false
            },
            onDismiss = { showAllSourcesSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonitorSourcePickerSheet(
    sources: List<MonitorSourceItem>,
    agentById: Map<String, AgentItem>,
    selectedId: String,
    initialQuery: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    var query by remember { mutableStateOf(initialQuery) }
    val filtered = remember(sources, query, agentById) {
        if (query.isBlank()) sources
        else sources.filter { src -> matchesMonitorSourceQuery(src, query, agentById[src.id]) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = s.l("选择监控对象 (${sources.size})", "Select Monitor Source (${sources.size})"),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = {
                    Text(
                        text = s.l("按名称、主机名、ID 或系统搜索…", "Search by name, hostname, ID, or OS…"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = s.l("清除", "Clear"))
                        }
                    }
                },
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = s.l("没有匹配的监控对象", "No matching monitor sources"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = { it.id }) { src ->
                        val isSelected = src.id == selectedId
                        val agent = agentById[src.id]
                        val title = if (src.kind == "pc") {
                            s.l("电脑 · ${src.name}", "PC · ${src.name}")
                        } else {
                            src.name
                        }
                        val sub = if (src.kind == "pc") {
                            s.l("当前连接的本机电脑", "Connected desktop PC")
                        } else {
                            listOf(
                                agent?.os?.replaceFirstChar { it.uppercase() }.orEmpty(),
                                agent?.hostname.orEmpty(),
                                src.id,
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                        }
                        ListItem(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelect(src.id) },
                            headlineContent = {
                                Text(
                                    text = title,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = {
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = if (src.kind == "pc") Icons.Rounded.Computer else Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (src.kind != "pc") {
                                        StatusPill(
                                            text = if (src.online) s.l("在线", "Online") else s.l("离线", "Offline"),
                                            containerColor = if (src.online) sem.successContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                            contentColor = if (src.online) sem.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                            dotColor = if (src.online) sem.success else MaterialTheme.colorScheme.outline,
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}
