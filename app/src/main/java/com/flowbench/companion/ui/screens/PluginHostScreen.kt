package com.flowbench.companion.ui.screens

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.flowbench.companion.BuildConfig
import com.flowbench.companion.data.CompanionJson
import com.flowbench.companion.plugins.InstalledPlugin
import com.flowbench.companion.plugins.PLUGIN_API_VERSION
import com.flowbench.companion.plugins.PLUGIN_BRIDGE_OBJECT_NAME
import com.flowbench.companion.plugins.PluginBootstrapConfig
import com.flowbench.companion.plugins.PluginBridgeDispatcher
import com.flowbench.companion.plugins.PluginHostDelegate
import com.flowbench.companion.plugins.PluginManager
import com.flowbench.companion.plugins.PluginPermission
import com.flowbench.companion.plugins.PluginStatusSnapshot
import com.flowbench.companion.plugins.PluginThemeSnapshot
import com.flowbench.companion.plugins.VirtualPluginRoute
import com.flowbench.companion.plugins.buildPluginSdkJs
import com.flowbench.companion.plugins.buildPluginThemeSnapshot
import com.flowbench.companion.plugins.guessMimeType
import com.flowbench.companion.plugins.injectPluginBootstrapIntoHtml
import com.flowbench.companion.plugins.pluginEntryUrl
import com.flowbench.companion.plugins.resolveVirtualPluginRoute
import com.flowbench.companion.ui.components.FlowBenchSnackbarHost
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalIsDarkTheme
import com.flowbench.companion.ui.theme.LocalSemanticColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonPrimitive
import java.io.ByteArrayInputStream
import java.io.FileInputStream

private const val PLUGIN_CSP_HEADER =
    "default-src 'self' 'unsafe-inline' data: blob:; connect-src 'none'; form-action 'none'; frame-ancestors 'none';"

private class PluginNativeJsBridge(
    private val dispatcher: PluginBridgeDispatcher,
    private val scope: CoroutineScope,
    private val deliverJs: (String) -> Unit,
) {
    @JavascriptInterface
    fun postMessage(rawJson: String) {
        try {
            scope.launch(Dispatchers.IO) {
                try {
                    val resp = dispatcher.handleRawRequest(rawJson)
                    val payloadJson = if (resp.ok) {
                        CompanionJson.encodeToString(resp.data)
                    } else {
                        CompanionJson.encodeToString(JsonPrimitive(resp.error ?: "Bridge error"))
                    }
                    val script = "window.__fbDeliver && window.__fbDeliver(${resp.id}, ${resp.ok}, $payloadJson);"
                    deliverJs(script)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginHostScreen(
    plugin: InstalledPlugin,
    pluginManager: PluginManager,
    statusSnapshot: PluginStatusSnapshot,
    hostDelegate: PluginHostDelegate,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
) {
    val s = LocalAppStrings.current
    val cs = MaterialTheme.colorScheme
    val sem = LocalSemanticColors.current
    val isDark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()

    val themeSnapshot = remember(cs, sem, isDark) {
        buildPluginThemeSnapshot(cs, sem, isDark)
    }
    val languageCode = remember(s.isZh, s.i18nPack) {
        s.i18nPack?.locale?.takeIf { it.isNotBlank() } ?: if (s.isZh) "zh" else "en"
    }
    val bootstrapConfig = remember(plugin.id, plugin.manifest.version, s.isZh, languageCode, themeSnapshot) {
        PluginBootstrapConfig(
            apiVersion = PLUGIN_API_VERSION,
            pluginId = plugin.id,
            pluginVersion = plugin.manifest.version,
            appVersion = BuildConfig.VERSION_NAME,
            isZh = s.isZh,
            language = languageCode,
            permissions = plugin.manifest.parsedPermissions.map { it.key }.sorted(),
            theme = themeSnapshot,
        )
    }

    var webViewRef by remember(plugin.id) { mutableStateOf<WebView?>(null) }
    var webViewKey by remember(plugin.id) { mutableIntStateOf(0) }
    var pageReady by remember(plugin.id) { mutableStateOf(false) }
    var renderCrashDidCrash by remember(plugin.id) { mutableStateOf<Boolean?>(null) }
    var showConsoleDialog by remember(plugin.id) { mutableStateOf(false) }
    val consoleLogs = remember(plugin.id) { mutableStateListOf<String>() }

    var backProgress by remember { mutableFloatStateOf(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    PredictiveBackHandler { progress ->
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

    // Keep latest bootstrap config accessible from WebViewClient without recreating WebView
    var latestBootstrap by remember { mutableStateOf(bootstrapConfig) }
    latestBootstrap = bootstrapConfig

    val dispatcher = remember(plugin.id, plugin.manifest) {
        PluginBridgeDispatcher(
            manifest = plugin.manifest,
            pluginManager = pluginManager,
            delegate = hostDelegate,
        )
    }

    val entryUrl = remember(plugin.id, plugin.manifest.entry) {
        pluginEntryUrl(plugin.id, plugin.manifest.entry)
    }

    // Push live telemetry updates when plugin declares "status" permission
    val hasStatusPerm = PluginPermission.STATUS in plugin.manifest.parsedPermissions
    LaunchedEffect(pageReady, renderCrashDidCrash, statusSnapshot, hasStatusPerm) {
        if (!pageReady || renderCrashDidCrash != null || !hasStatusPerm) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        try {
            val json = CompanionJson.encodeToString(PluginStatusSnapshot.serializer(), statusSnapshot)
            wv.evaluateJavascript("window.__fbDispatchEvent && window.__fbDispatchEvent('status', $json);", null)
        } catch (_: Exception) {
        }
    }

    // Push live Material You theme updates
    LaunchedEffect(pageReady, renderCrashDidCrash, themeSnapshot) {
        if (!pageReady || renderCrashDidCrash != null) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        try {
            val json = CompanionJson.encodeToString(PluginThemeSnapshot.serializer(), themeSnapshot)
            wv.evaluateJavascript("window.__fbDispatchEvent && window.__fbDispatchEvent('theme', $json);", null)
        } catch (_: Exception) {
        }
    }

    DisposableEffect(plugin.id, webViewKey) {
        onDispose {
            webViewRef?.let(::safelyDestroyWebView)
            webViewRef = null
        }
    }

    val bgArgb = cs.background.toArgb()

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
                title = {
                    Column {
                        Text(
                            text = plugin.manifest.displayName(s.isZh),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "v${plugin.manifest.version}" +
                                if (plugin.manifest.author.isNotBlank()) " · ${plugin.manifest.author}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.l("返回", "Back"))
                    }
                },
                actions = {
                    IconButton(onClick = { showConsoleDialog = true }) {
                        Icon(Icons.Rounded.Terminal, contentDescription = s.l("调试日志与权限", "Console & Info"))
                    }
                    IconButton(
                        onClick = {
                            pageReady = false
                            if (renderCrashDidCrash != null) {
                                renderCrashDidCrash = null
                                webViewKey += 1
                            } else {
                                try {
                                    webViewRef?.loadUrl(entryUrl)
                                } catch (_: Exception) {
                                    webViewKey += 1
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = s.l("重新加载", "Reload"))
                    }
                },
            )
        },
        snackbarHost = { FlowBenchSnackbarHost(snackbarHostState) },
        containerColor = cs.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val crashedFlag = renderCrashDidCrash
            if (crashedFlag != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SectionCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = sem.warning,
                            )
                            Text(
                                text = s.l("插件渲染进程已异常终止", "Plugin Renderer Stopped"),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (crashedFlag) {
                                    s.l(
                                        "该插件的 WebView 渲染进程发生异常崩溃，已被沙箱隔离，FlowBench 本体未受影响。",
                                        "The plugin's WebView renderer crashed and was isolated by the sandbox. FlowBench itself was unaffected.",
                                    )
                                } else {
                                    s.l(
                                        "该插件占用内存过高或被系统回收，渲染进程已终止，FlowBench 本体未受影响。",
                                        "The plugin's WebView renderer was killed by Android (e.g. out of memory). FlowBench itself was unaffected.",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onBack,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text(s.l("返回", "Back"))
                                }
                                Button(
                                    onClick = {
                                        renderCrashDidCrash = null
                                        pageReady = false
                                        webViewKey += 1
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.l("重新启动插件", "Restart Plugin"))
                                }
                            }
                        }
                    }
                }
            } else {
                key(plugin.id, webViewKey) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(bgArgb)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = false
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    setSupportMultipleWindows(false)
                                    builtInZoomControls = false
                                    displayZoomControls = false
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    cacheMode = WebSettings.LOAD_NO_CACHE
                                }

                                val bridge = PluginNativeJsBridge(
                                    dispatcher = dispatcher,
                                    scope = scope,
                                    deliverJs = { script ->
                                        post {
                                            if (renderCrashDidCrash != null) return@post
                                            try {
                                                evaluateJavascript(script, null)
                                            } catch (_: Exception) {
                                            }
                                        }
                                    },
                                )
                                addJavascriptInterface(bridge, PLUGIN_BRIDGE_OBJECT_NAME)

                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(cm: ConsoleMessage?): Boolean {
                                        if (cm != null) {
                                            val level = cm.messageLevel()?.name ?: "LOG"
                                            val line = "[$level] ${cm.message()} (L${cm.lineNumber()})"
                                            post {
                                                if (consoleLogs.size >= 100) {
                                                    consoleLogs.removeAt(0)
                                                }
                                                consoleLogs.add(line)
                                            }
                                        }
                                        return true
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val target = request?.url?.toString().orEmpty()
                                        return resolveVirtualPluginRoute(target, plugin.id) !is VirtualPluginRoute.PluginAsset
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): WebResourceResponse {
                                        return try {
                                            val target = request?.url?.toString().orEmpty()
                                            when (val route = resolveVirtualPluginRoute(target, plugin.id)) {
                                                VirtualPluginRoute.SdkScript -> {
                                                    val jsBytes = buildPluginSdkJs().toByteArray(Charsets.UTF_8)
                                                    WebResourceResponse(
                                                        "application/javascript",
                                                        "UTF-8",
                                                        200,
                                                        "OK",
                                                        mapOf("Cache-Control" to "no-store"),
                                                        ByteArrayInputStream(jsBytes),
                                                    )
                                                }

                                                is VirtualPluginRoute.PluginAsset -> {
                                                    val file = pluginManager.resolvePluginAsset(plugin.id, route.relativePath)
                                                    if (file == null) {
                                                        emptyResponse(404, "Not Found")
                                                    } else {
                                                        val mime = guessMimeType(route.relativePath)
                                                        if (mime == "text/html") {
                                                            val rawHtml = file.readText(Charsets.UTF_8)
                                                            val injected = injectPluginBootstrapIntoHtml(rawHtml, latestBootstrap)
                                                            val bytes = injected.toByteArray(Charsets.UTF_8)
                                                            WebResourceResponse(
                                                                "text/html",
                                                                "UTF-8",
                                                                200,
                                                                "OK",
                                                                mapOf(
                                                                    "Content-Security-Policy" to PLUGIN_CSP_HEADER,
                                                                    "Cache-Control" to "no-store",
                                                                ),
                                                                ByteArrayInputStream(bytes),
                                                            )
                                                        } else {
                                                            val encoding = if (mime.startsWith("text/") || mime == "application/javascript" || mime == "application/json" || mime == "image/svg+xml") {
                                                                "UTF-8"
                                                            } else {
                                                                null
                                                            }
                                                            WebResourceResponse(
                                                                mime,
                                                                encoding,
                                                                200,
                                                                "OK",
                                                                mapOf("Cache-Control" to "no-store"),
                                                                FileInputStream(file),
                                                            )
                                                        }
                                                    }
                                                }

                                                VirtualPluginRoute.Blocked -> emptyResponse(403, "Blocked by Sandbox")
                                            }
                                        } catch (exc: Exception) {
                                            val msg = "[ERROR] Asset read failed: ${exc.message}"
                                            view?.post {
                                                if (consoleLogs.size >= 100) consoleLogs.removeAt(0)
                                                consoleLogs.add(msg)
                                            }
                                            emptyResponse(500, "Plugin Asset Error")
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (renderCrashDidCrash == null) {
                                            pageReady = true
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?,
                                    ): Boolean {
                                        val didCrash = detail?.didCrash() == true
                                        if (consoleLogs.size >= 100) {
                                            consoleLogs.removeAt(0)
                                        }
                                        consoleLogs.add(
                                            if (didCrash) "[CRASH] WebView renderer process crashed"
                                            else "[CRASH] WebView renderer process killed (OOM)"
                                        )
                                        pageReady = false
                                        renderCrashDidCrash = didCrash
                                        val dead = view ?: webViewRef
                                        if (dead != null) {
                                            safelyDestroyWebView(dead)
                                        }
                                        if (webViewRef === dead) {
                                            webViewRef = null
                                        }
                                        // Return true so Android isolates the dead renderer and keeps the host app alive.
                                        return true
                                    }
                                }

                                webViewRef = this
                                loadUrl(entryUrl)
                            }
                        },
                        update = { wv ->
                            try {
                                wv.setBackgroundColor(bgArgb)
                            } catch (_: Exception) {
                            }
                        },
                    )
                }
            }
        }
    }

    if (showConsoleDialog) {
        AlertDialog(
            onDismissRequest = { showConsoleDialog = false },
            title = { Text(s.l("插件控制台与权限", "Plugin Console & Info")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val perms = plugin.manifest.parsedPermissions
                    Text(
                        text = s.l("已授权能力：", "Granted permissions: ") +
                            if (perms.isEmpty()) s.l("无", "None")
                            else perms.joinToString("、") { permissionLabel(it, s) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (consoleLogs.isEmpty()) {
                        Text(
                            text = s.l("暂无控制台输出（可使用 console.log 调试插件）。", "No console output yet (use console.log to debug)."),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            consoleLogs.asReversed().forEach { line ->
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            },
            dismissButton = {
                if (consoleLogs.isNotEmpty()) {
                    TextButton(onClick = { consoleLogs.clear() }) {
                        Text(s.l("清空日志", "Clear"))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showConsoleDialog = false }) {
                    Text(s.l("关闭", "Close"))
                }
            },
        )
    }
}

private fun safelyDestroyWebView(wv: WebView) {
    try {
        wv.stopLoading()
    } catch (_: Exception) {
    }
    try {
        wv.removeJavascriptInterface(PLUGIN_BRIDGE_OBJECT_NAME)
    } catch (_: Exception) {
    }
    try {
        (wv.parent as? ViewGroup)?.removeView(wv)
    } catch (_: Exception) {
    }
    try {
        wv.destroy()
    } catch (_: Exception) {
    }
}

private fun emptyResponse(statusCode: Int, reason: String): WebResourceResponse =
    WebResourceResponse(
        "text/plain",
        "UTF-8",
        statusCode,
        reason,
        mapOf("Cache-Control" to "no-store"),
        ByteArrayInputStream(ByteArray(0)),
    )
