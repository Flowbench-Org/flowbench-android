package com.flowbench.companion.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowbench.companion.data.isNewerVersion
import com.flowbench.companion.plugins.InstalledPlugin
import com.flowbench.companion.plugins.MAX_PLUGIN_ICON_BYTES
import com.flowbench.companion.plugins.MAX_PLUGIN_ICON_DECODE_PX
import com.flowbench.companion.plugins.MarketPluginEntry
import com.flowbench.companion.plugins.PluginIconSpec
import com.flowbench.companion.plugins.PluginPermission
import com.flowbench.companion.plugins.PluginType
import com.flowbench.companion.plugins.parsePluginIconSpec
import com.flowbench.companion.ui.components.ExpressiveSegmentedRow
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.flowbench.companion.ui.i18n.AppStrings
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.AppUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginsScreen(
    state: AppUiState,
    onImportPluginUri: (Uri) -> Unit,
    onOpenPlugin: (String) -> Unit,
    onTogglePluginEnabled: (String, Boolean) -> Unit,
    onRemovePlugin: (String) -> Unit,
    onRefreshMarket: () -> Unit,
    onInstallMarketPlugin: (MarketPluginEntry) -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current

    var subTab by remember { mutableIntStateOf(0) } // 0 = Installed, 1 = Marketplace
    var searchQuery by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf("all") }
    var detailPlugin by remember { mutableStateOf<InstalledPlugin?>(null) }
    var pendingDelete by remember { mutableStateOf<InstalledPlugin?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportPluginUri(uri)
        }
    }

    val installedById = remember(state.installedPlugins) {
        state.installedPlugins.associateBy { it.id }
    }

    val filteredMarket = remember(state.marketPlugins, searchQuery, categoryFilter, s.isZh) {
        val terms = searchQuery.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        state.marketPlugins.filter { entry ->
            val catMatch = when (categoryFilter) {
                "page" -> entry.pluginType == PluginType.PAGE
                "i18n" -> entry.pluginType == PluginType.I18N
                else -> true
            }
            if (!catMatch) return@filter false
            if (terms.isEmpty()) return@filter true
            val haystack = listOf(
                entry.id,
                entry.name.zh,
                entry.name.en,
                entry.description.zh,
                entry.description.en,
                entry.author,
                entry.category,
                entry.locale,
                entry.languageName,
            ).joinToString(" ").lowercase()
            terms.all { it in haystack }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Sub-tab switcher (Installed / Marketplace)
        item {
            val tabs = listOf(
                0 to s.l("已安装 (${state.installedPlugins.size})", "Installed (${state.installedPlugins.size})"),
                1 to s.l("插件市场", "Marketplace"),
            )
            ExpressiveSegmentedRow(
                options = tabs,
                selected = subTab,
                onSelect = { subTab = it },
            )
        }

        if (subTab == 0) {
            // Import local plugin card
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = s.l("扩展与插件", "Plugins & Extensions"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            StatusPill(
                                text = "API v1",
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Text(
                            text = s.l(
                                "支持导入单文件 HTML 沙箱页面插件（.html）、JSON 语言包（.json）及多文件插件包（.zip / .fbplugin）。",
                                "Import single-file HTML sandbox page plugins (.html), JSON language packs (.json), or multi-file packages (.zip / .fbplugin).",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    filePicker.launch(
                                        arrayOf(
                                            "text/html",
                                            "application/json",
                                            "application/zip",
                                            "application/octet-stream",
                                            "*/*",
                                        )
                                    )
                                },
                                enabled = !state.importingPlugin,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                if (state.importingPlugin) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (state.importingPlugin) s.l("导入中…", "Importing…") else s.l("导入本地插件", "Import File"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { subTab = 1 },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.l("浏览插件市场", "Browse Market"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Active language pack notice
            state.activeI18nPlugin?.let { activePack ->
                item {
                    SectionCard(containerColor = sem.infoContainer.copy(alpha = 0.55f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = sem.info,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = s.l(
                                        "当前生效语言包：${activePack.manifest.displayName(s.isZh)}",
                                        "Active language pack: ${activePack.manifest.displayName(s.isZh)}",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = sem.onInfoContainer,
                                )
                                Text(
                                    text = s.l("停用后将立即恢复系统内置语言", "Disable to revert to built-in language immediately"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = sem.onInfoContainer.copy(alpha = 0.85f),
                                )
                            }
                            TextButton(onClick = { onTogglePluginEnabled(activePack.id, false) }) {
                                Text(s.l("停用", "Disable"))
                            }
                        }
                    }
                }
            }

            if (state.installedPlugins.isEmpty()) {
                item {
                    SectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = s.l("还没有安装任何插件", "No Plugins Installed Yet"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = s.l(
                                    "你可以前往「插件市场」一键安装官方示例插件（含快速备注、实时告警看板与多国语言包），也可以导入自己编写的插件文件。",
                                    "Install official starter plugins from Marketplace (Quick Notes, Telemetry Alerts, language packs) or import your own .html / .json / .zip plugin.",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { subTab = 1 },
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.l("前往插件市场", "Open Marketplace"))
                            }
                        }
                    }
                }
            } else {
                items(state.installedPlugins, key = { it.id }) { plugin ->
                    InstalledPluginCard(
                        plugin = plugin,
                        onOpen = { onOpenPlugin(plugin.id) },
                        onToggle = { enabled -> onTogglePluginEnabled(plugin.id, enabled) },
                        onShowInfo = { detailPlugin = plugin },
                        onRequestDelete = { pendingDelete = plugin },
                    )
                }
            }
        } else {
            // Marketplace tab
            item {
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val focusManager = LocalFocusManager.current
                        val interactionSource = remember { MutableInteractionSource() }
                        val isFocused by interactionSource.collectIsFocusedAsState()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    width = if (isFocused) 1.5.dp else 1.dp,
                                    color = if (isFocused) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = if (searchQuery.isNotEmpty()) 4.dp else 12.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = s.l("搜索插件、作者或语言…", "Search plugins, authors…"),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            maxLines = 1,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            interactionSource = interactionSource,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                        )
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = s.l("清除", "Clear"),
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = onRefreshMarket,
                                enabled = !state.marketLoading,
                            ) {
                                if (state.marketLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Refresh, contentDescription = s.l("刷新市场", "Refresh"))
                                }
                            }
                        }

                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item {
                                FilterChip(
                                    selected = categoryFilter == "all",
                                    onClick = { categoryFilter = "all" },
                                    label = {
                                        Text(
                                            text = s.l("全部", "All"),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                            item {
                                FilterChip(
                                    selected = categoryFilter == "page",
                                    onClick = { categoryFilter = "page" },
                                    label = {
                                        Text(
                                            text = s.l("页面工具", "Tools"),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                            item {
                                FilterChip(
                                    selected = categoryFilter == "i18n",
                                    onClick = { categoryFilter = "i18n" },
                                    label = {
                                        Text(
                                            text = s.l("语言包", "Languages"),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (state.marketFromCache && state.marketError != null) {
                                    s.l(
                                        "在线索引暂不可用，当前显示内置示例与缓存列表。安装远程插件会强制校验 SHA-256。",
                                        "Remote index unavailable; showing bundled & cached plugins. Remote installs verify SHA-256.",
                                    )
                                } else {
                                    s.l(
                                        "插件运行于离线沙箱 WebView 内，无法读取设备令牌或擅自联网；安装远程插件前会校验 SHA-256。",
                                        "Plugins run in an offline sandboxed WebView without access to device tokens; remote downloads verify SHA-256.",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (filteredMarket.isEmpty()) {
                item {
                    SectionCard {
                        Text(
                            text = s.l("没有找到匹配的插件", "No matching plugins found"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filteredMarket, key = { it.id }) { entry ->
                    val installed = installedById[entry.id]
                    val isInstalling = entry.id in state.installingMarketIds
                    MarketPluginCard(
                        entry = entry,
                        installed = installed,
                        isInstalling = isInstalling,
                        onInstall = { onInstallMarketPlugin(entry) },
                        onOpen = { onOpenPlugin(entry.id) },
                    )
                }
            }
        }
    }

    // Plugin details dialog
    detailPlugin?.let { plugin ->
        val m = plugin.manifest
        AlertDialog(
            onDismissRequest = { detailPlugin = null },
            icon = {
                Icon(
                    imageVector = resolvePluginIcon(m.icon, m.pluginType),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text(m.displayName(s.isZh)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "ID: ${m.id} · v${m.version}" +
                            if (m.author.isNotBlank()) " · ${m.author}" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val desc = m.displayDescription(s.isZh)
                    if (desc.isNotBlank()) {
                        Text(desc, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = s.l("类型：", "Type: ") + when (m.pluginType) {
                            PluginType.PAGE -> s.l("沙箱 WebView 页面插件", "Sandboxed WebView Page")
                            PluginType.I18N -> s.l("JSON 语言包 (${m.locale.ifBlank { "-" }})", "JSON Language Pack (${m.locale.ifBlank { "-" }})")
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (m.pluginType == PluginType.PAGE) {
                        val perms = m.parsedPermissions
                        val permText = if (perms.isEmpty()) {
                            s.l("无特殊权限", "None")
                        } else {
                            perms.joinToString("、") { permissionLabel(it, s) }
                        }
                        Text(
                            text = s.l("声明权限：", "Permissions: ") + permText,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (m.hasControlPermission) {
                            Text(
                                text = s.l(
                                    "注意：此插件声明了“远程控制”权限，可触发压测启停（仍受电脑端只读模式、目标授权及高速率二次确认保护）。",
                                    "Note: This plugin declares Remote Control permission (still subject to PC view-only mode, target authorization, and high-rate confirmation).",
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = sem.warning,
                            )
                        }
                    }
                    if (!plugin.error.isNullOrBlank()) {
                        Text(
                            text = s.l("加载错误：", "Load error: ") + plugin.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.danger,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailPlugin = null }) {
                    Text(s.l("关闭", "Close"))
                }
            },
        )
    }

    // Confirm plugin deletion dialog
    pendingDelete?.let { plugin ->
        val name = plugin.manifest.displayName(s.isZh)
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(s.l("删除插件", "Remove Plugin")) },
            text = {
                Text(
                    s.l(
                        "确定删除插件「$name」？该插件的所有本地文件及插件私有数据将被一并清除。",
                        "Remove “$name”? All plugin files and private storage data for this plugin will be deleted.",
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onRemovePlugin(plugin.id)
                    }
                ) {
                    Text(s.l("删除", "Remove"), color = sem.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(s.l("取消", "Cancel"))
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledPluginCard(
    plugin: InstalledPlugin,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onShowInfo: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val m = plugin.manifest

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PluginIconBadge(
                    icon = m.icon,
                    type = m.pluginType,
                    iconFile = plugin.iconFile,
                    containerColor = if (plugin.enabled && plugin.isReady) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (plugin.enabled && plugin.isReady) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = m.displayName(s.isZh),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "v${m.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val sub = buildString {
                        append(
                            when (m.pluginType) {
                                PluginType.PAGE -> s.l("页面插件", "Page Plugin")
                                PluginType.I18N -> s.l("语言包", "Language Pack")
                            }
                        )
                        if (m.author.isNotBlank()) {
                            append(" · ")
                            append(m.author)
                        }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = plugin.enabled,
                    enabled = plugin.isReady,
                    onCheckedChange = onToggle,
                )
            }

            val desc = m.displayDescription(s.isZh)
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!plugin.isReady && !plugin.error.isNullOrBlank()) {
                StatusPill(
                    text = s.l("加载失败：${plugin.error}", "Error: ${plugin.error}"),
                    containerColor = sem.dangerContainer,
                    contentColor = sem.onDangerContainer,
                    dotColor = sem.danger,
                )
            } else if (m.pluginType == PluginType.PAGE && m.parsedPermissions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    m.parsedPermissions.forEach { perm ->
                        val isControl = perm == PluginPermission.CONTROL
                        StatusPill(
                            text = permissionLabel(perm, s),
                            containerColor = if (isControl) sem.warningContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isControl) sem.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            dotColor = if (isControl) sem.warning else null,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (m.pluginType == PluginType.PAGE) {
                    Button(
                        onClick = onOpen,
                        enabled = plugin.enabled && plugin.isReady,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.l("打开", "Open"))
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onShowInfo) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = s.l("详情", "Details"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = s.l("删除", "Remove"),
                        tint = sem.danger,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketPluginCard(
    entry: MarketPluginEntry,
    installed: InstalledPlugin?,
    isInstalling: Boolean,
    onInstall: () -> Unit,
    onOpen: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val hasUpdate = installed != null && isNewerVersion(entry.version, installed.manifest.version)

    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PluginIconBadge(
                    icon = entry.icon,
                    type = entry.pluginType,
                    iconFile = installed?.iconFile,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = entry.displayName(s.isZh),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            text = "v${entry.version}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val sub = buildString {
                        append(
                            when (entry.pluginType) {
                                PluginType.PAGE -> s.l("页面插件", "Page Plugin")
                                PluginType.I18N -> s.l("语言包", "Language Pack")
                            }
                        )
                        if (entry.author.isNotBlank()) {
                            append(" · ")
                            append(entry.author)
                        }
                        if (entry.bundledAssetPath.isNotBlank()) {
                            append(" · ")
                            append(s.l("内置示例", "Starter"))
                        }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val desc = entry.displayDescription(s.isZh)
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (entry.parsedPermissions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    entry.parsedPermissions.forEach { perm ->
                        val isControl = perm == PluginPermission.CONTROL
                        StatusPill(
                            text = permissionLabel(perm, s),
                            containerColor = if (isControl) sem.warningContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = if (isControl) sem.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            dotColor = if (isControl) sem.warning else null,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                when {
                    isInstalling -> {
                        FilledTonalButton(
                            onClick = {},
                            enabled = false,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(s.l("安装中…", "Installing…"))
                        }
                    }

                    hasUpdate -> {
                        Button(
                            onClick = onInstall,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.l("更新至 v${entry.version}", "Update to v${entry.version}"))
                        }
                    }

                    installed != null -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatusPill(
                                text = s.l("已安装", "Installed"),
                                containerColor = sem.successContainer,
                                contentColor = sem.onSuccessContainer,
                                dotColor = sem.success,
                            )
                            if (installed.type == PluginType.PAGE && installed.enabled && installed.isReady) {
                                OutlinedButton(
                                    onClick = onOpen,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Text(s.l("打开", "Open"))
                                }
                            }
                        }
                    }

                    else -> {
                        FilledTonalButton(
                            onClick = onInstall,
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.l("安装", "Install"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginIconBadge(
    icon: String,
    type: PluginType,
    iconFile: File?,
    containerColor: Color,
    contentColor: Color,
) {
    val spec = remember(icon, iconFile?.absolutePath) {
        parsePluginIconSpec(icon, allowLocalFile = iconFile != null)
    }
    val customBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = spec,
        key2 = iconFile?.absolutePath,
    ) {
        value = when (spec) {
            is PluginIconSpec.InlineImage -> withContext(Dispatchers.IO) {
                decodeSafePluginIconBytes(spec.bytes)
            }

            is PluginIconSpec.LocalFile -> if (iconFile != null) {
                withContext(Dispatchers.IO) {
                    decodeSafePluginIconFile(iconFile)
                }
            } else {
                null
            }

            else -> null
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            val bmp = customBitmap
            when {
                bmp != null -> {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp),
                    )
                }

                spec is PluginIconSpec.Emoji -> {
                    Text(
                        text = spec.text,
                        fontSize = 22.sp,
                        maxLines = 1,
                    )
                }

                else -> {
                    Icon(
                        imageVector = resolvePluginIcon(
                            iconName = (spec as? PluginIconSpec.Preset)?.name ?: "",
                            type = type,
                        ),
                        contentDescription = null,
                        tint = contentColor,
                    )
                }
            }
        }
    }
}

private fun decodeSafePluginIconFile(file: File): ImageBitmap? {
    return try {
        if (!file.isFile) return null
        val size = file.length()
        if (size <= 0L || size > MAX_PLUGIN_ICON_BYTES) return null
        decodeSafePluginIconBytes(file.readBytes())
    } catch (_: Exception) {
        null
    }
}

private fun decodeSafePluginIconBytes(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty() || bytes.size > MAX_PLUGIN_ICON_BYTES) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0 || w > 4096 || h > 4096) return null

        var sample = 1
        while ((w / sample) > MAX_PLUGIN_ICON_DECODE_PX * 2 || (h / sample) > MAX_PLUGIN_ICON_DECODE_PX * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inMutable = false
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

fun resolvePluginIcon(iconName: String, type: PluginType): ImageVector {
    return when (iconName.trim().lowercase()) {
        "notes", "note", "description", "doc" -> Icons.Rounded.Description
        "speed", "stress", "bolt" -> Icons.Rounded.Speed
        "monitor", "telemetry", "chart", "heart" -> Icons.Rounded.MonitorHeart
        "alert", "alerts", "notifications", "bell" -> Icons.Rounded.NotificationsActive
        "language", "translate", "i18n", "globe" -> Icons.Rounded.Language
        "dashboard", "overview" -> Icons.Rounded.Dashboard
        "tune", "settings", "sliders" -> Icons.Rounded.Tune
        "code", "terminal", "dev" -> Icons.Rounded.Code
        "power", "flash" -> Icons.Rounded.Bolt
        "check", "done" -> Icons.Rounded.CheckCircle
        else -> if (type == PluginType.I18N) Icons.Rounded.Translate else Icons.Rounded.Extension
    }
}

fun permissionLabel(perm: PluginPermission, s: AppStrings): String = when (perm) {
    PluginPermission.STORAGE -> s.l("本地存储", "Storage")
    PluginPermission.TOAST -> s.l("消息提示", "Toast")
    PluginPermission.STATUS -> s.l("实时状态", "Live Status")
    PluginPermission.MONITOR -> s.l("性能曲线", "Monitor Data")
    PluginPermission.LOGS -> s.l("审计日志", "Audit Logs")
    PluginPermission.CONTROL -> s.l("远程控制", "Remote Control")
}
