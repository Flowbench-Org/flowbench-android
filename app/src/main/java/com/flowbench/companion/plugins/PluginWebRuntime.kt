package com.flowbench.companion.plugins

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.flowbench.companion.data.CompanionJson
import com.flowbench.companion.data.LogsResponse
import com.flowbench.companion.data.MonitorResponse
import com.flowbench.companion.data.StatusResponse
import com.flowbench.companion.ui.theme.SemanticColors
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

const val PLUGIN_VIRTUAL_HOST = "plugin.flowbench.local"
const val PLUGIN_SDK_PATH = "/__sdk__/flowbench-plugin-sdk.js"
const val PLUGIN_BRIDGE_OBJECT_NAME = "_FlowBenchNative"

fun pluginEntryUrl(pluginId: String, entryRelativePath: String): String {
    val cleanEntry = entryRelativePath.trim().trimStart('/')
    return "https://$PLUGIN_VIRTUAL_HOST/$pluginId/$cleanEntry"
}

sealed interface VirtualPluginRoute {
    data object SdkScript : VirtualPluginRoute
    data class PluginAsset(val relativePath: String) : VirtualPluginRoute
    data object Blocked : VirtualPluginRoute
}

/**
 * Strictly restricts all WebView requests to the sandboxed local virtual host and
 * only permits access to the SDK script or files belonging to [activePluginId].
 */
fun resolveVirtualPluginRoute(rawUrl: String, activePluginId: String): VirtualPluginRoute {
    val parsed = rawUrl.toHttpUrlOrNull() ?: return VirtualPluginRoute.Blocked
    if (!parsed.isHttps || !parsed.host.equals(PLUGIN_VIRTUAL_HOST, ignoreCase = true)) {
        return VirtualPluginRoute.Blocked
    }
    val path = parsed.encodedPath
    if (path == PLUGIN_SDK_PATH) {
        return VirtualPluginRoute.SdkScript
    }
    val prefix = "/$activePluginId/"
    if (!path.startsWith(prefix)) {
        return VirtualPluginRoute.Blocked
    }
    val rawRel = path.removePrefix(prefix)
    val decodedRel = try {
        java.net.URLDecoder.decode(rawRel, "UTF-8")
    } catch (_: Exception) {
        return VirtualPluginRoute.Blocked
    }
    val safeRel = normalizeSafeRelativePath(decodedRel) ?: return VirtualPluginRoute.Blocked
    return VirtualPluginRoute.PluginAsset(safeRel)
}

fun guessMimeType(path: String): String {
    return when (path.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "text/html"
        "js", "mjs" -> "application/javascript"
        "css" -> "text/css"
        "json" -> "application/json"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "ico" -> "image/x-icon"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        "ttf" -> "font/ttf"
        "txt", "md", "csv" -> "text/plain"
        else -> "application/octet-stream"
    }
}

@Serializable
data class PluginThemeSnapshot(
    val dark: Boolean = false,
    val primary: String = "#0B57D0",
    val onPrimary: String = "#FFFFFF",
    val primaryContainer: String = "#D3E3FD",
    val onPrimaryContainer: String = "#041E49",
    val secondary: String = "#00677D",
    val onSecondary: String = "#FFFFFF",
    val secondaryContainer: String = "#B5EBFF",
    val onSecondaryContainer: String = "#001F27",
    val background: String = "#F8F9FC",
    val onBackground: String = "#191C20",
    val surface: String = "#F8F9FC",
    val onSurface: String = "#191C20",
    val surfaceVariant: String = "#E1E5EE",
    val onSurfaceVariant: String = "#44474F",
    val surfaceContainerLowest: String = "#FFFFFF",
    val surfaceContainerLow: String = "#F2F5FA",
    val surfaceContainer: String = "#ECEFF6",
    val surfaceContainerHigh: String = "#E6EAF2",
    val surfaceContainerHighest: String = "#E0E4EC",
    val outline: String = "#74777F",
    val outlineVariant: String = "#C4C6D0",
    val success: String = "#137333",
    val successContainer: String = "#E6F4EA",
    val onSuccessContainer: String = "#0D5224",
    val warning: String = "#B06000",
    val warningContainer: String = "#FEF7E0",
    val onWarningContainer: String = "#7A4100",
    val danger: String = "#C5221F",
    val dangerContainer: String = "#FCE8E6",
    val onDangerContainer: String = "#8C1815",
    val info: String = "#0B57D0",
    val infoContainer: String = "#E8F0FE",
    val onInfoContainer: String = "#0B57D0",
)

private fun Color.toCssHex(): String {
    val argb = this.toArgb()
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    return String.format("#%02X%02X%02X", r, g, b)
}

fun buildPluginThemeSnapshot(
    colorScheme: ColorScheme,
    semantic: SemanticColors,
    isDark: Boolean,
): PluginThemeSnapshot = PluginThemeSnapshot(
    dark = isDark,
    primary = colorScheme.primary.toCssHex(),
    onPrimary = colorScheme.onPrimary.toCssHex(),
    primaryContainer = colorScheme.primaryContainer.toCssHex(),
    onPrimaryContainer = colorScheme.onPrimaryContainer.toCssHex(),
    secondary = colorScheme.secondary.toCssHex(),
    onSecondary = colorScheme.onSecondary.toCssHex(),
    secondaryContainer = colorScheme.secondaryContainer.toCssHex(),
    onSecondaryContainer = colorScheme.onSecondaryContainer.toCssHex(),
    background = colorScheme.background.toCssHex(),
    onBackground = colorScheme.onBackground.toCssHex(),
    surface = colorScheme.surface.toCssHex(),
    onSurface = colorScheme.onSurface.toCssHex(),
    surfaceVariant = colorScheme.surfaceVariant.toCssHex(),
    onSurfaceVariant = colorScheme.onSurfaceVariant.toCssHex(),
    surfaceContainerLowest = colorScheme.surfaceContainerLowest.toCssHex(),
    surfaceContainerLow = colorScheme.surfaceContainerLow.toCssHex(),
    surfaceContainer = colorScheme.surfaceContainer.toCssHex(),
    surfaceContainerHigh = colorScheme.surfaceContainerHigh.toCssHex(),
    surfaceContainerHighest = colorScheme.surfaceContainerHighest.toCssHex(),
    outline = colorScheme.outline.toCssHex(),
    outlineVariant = colorScheme.outlineVariant.toCssHex(),
    success = semantic.success.toCssHex(),
    successContainer = semantic.successContainer.toCssHex(),
    onSuccessContainer = semantic.onSuccessContainer.toCssHex(),
    warning = semantic.warning.toCssHex(),
    warningContainer = semantic.warningContainer.toCssHex(),
    onWarningContainer = semantic.onWarningContainer.toCssHex(),
    danger = semantic.danger.toCssHex(),
    dangerContainer = semantic.dangerContainer.toCssHex(),
    onDangerContainer = semantic.onDangerContainer.toCssHex(),
    info = semantic.info.toCssHex(),
    infoContainer = semantic.infoContainer.toCssHex(),
    onInfoContainer = semantic.onInfoContainer.toCssHex(),
)

fun buildThemeCssVariables(theme: PluginThemeSnapshot): String = buildString {
    append(":root{")
    append("color-scheme:").append(if (theme.dark) "dark" else "light").append(';')
    append("--fb-is-dark:").append(if (theme.dark) "1" else "0").append(';')
    append("--fb-primary:").append(theme.primary).append(';')
    append("--fb-on-primary:").append(theme.onPrimary).append(';')
    append("--fb-primary-container:").append(theme.primaryContainer).append(';')
    append("--fb-on-primary-container:").append(theme.onPrimaryContainer).append(';')
    append("--fb-secondary:").append(theme.secondary).append(';')
    append("--fb-on-secondary:").append(theme.onSecondary).append(';')
    append("--fb-secondary-container:").append(theme.secondaryContainer).append(';')
    append("--fb-on-secondary-container:").append(theme.onSecondaryContainer).append(';')
    append("--fb-background:").append(theme.background).append(';')
    append("--fb-on-background:").append(theme.onBackground).append(';')
    append("--fb-surface:").append(theme.surface).append(';')
    append("--fb-on-surface:").append(theme.onSurface).append(';')
    append("--fb-surface-variant:").append(theme.surfaceVariant).append(';')
    append("--fb-on-surface-variant:").append(theme.onSurfaceVariant).append(';')
    append("--fb-surface-container-lowest:").append(theme.surfaceContainerLowest).append(';')
    append("--fb-surface-container-low:").append(theme.surfaceContainerLow).append(';')
    append("--fb-surface-container:").append(theme.surfaceContainer).append(';')
    append("--fb-surface-container-high:").append(theme.surfaceContainerHigh).append(';')
    append("--fb-surface-container-highest:").append(theme.surfaceContainerHighest).append(';')
    append("--fb-outline:").append(theme.outline).append(';')
    append("--fb-outline-variant:").append(theme.outlineVariant).append(';')
    append("--fb-success:").append(theme.success).append(';')
    append("--fb-success-container:").append(theme.successContainer).append(';')
    append("--fb-on-success-container:").append(theme.onSuccessContainer).append(';')
    append("--fb-warning:").append(theme.warning).append(';')
    append("--fb-warning-container:").append(theme.warningContainer).append(';')
    append("--fb-on-warning-container:").append(theme.onWarningContainer).append(';')
    append("--fb-danger:").append(theme.danger).append(';')
    append("--fb-danger-container:").append(theme.dangerContainer).append(';')
    append("--fb-on-danger-container:").append(theme.onDangerContainer).append(';')
    append("--fb-info:").append(theme.info).append(';')
    append("--fb-info-container:").append(theme.infoContainer).append(';')
    append("--fb-on-info-container:").append(theme.onInfoContainer).append(';')
    append('}')
}

@Serializable
data class PluginBootstrapConfig(
    val apiVersion: Int = PLUGIN_API_VERSION,
    val pluginId: String,
    val pluginVersion: String,
    val appVersion: String,
    val isZh: Boolean,
    val language: String,
    val permissions: List<String>,
    val theme: PluginThemeSnapshot,
)

fun escapeJsonForHtmlScript(json: String): String = json
    .replace("</", "<\\/")
    .replace("<!--", "<\\!--")
    .replace("\u2028", "\\u2028")
    .replace("\u2029", "\\u2029")

fun injectPluginBootstrapIntoHtml(
    html: String,
    bootstrap: PluginBootstrapConfig,
): String {
    val css = buildThemeCssVariables(bootstrap.theme)
    val cfgJson = escapeJsonForHtmlScript(CompanionJson.encodeToString(bootstrap))
    val injection = buildString {
        append("<style id=\"flowbench-theme-vars\">").append(css).append("</style>")
        append("<script id=\"flowbench-bootstrap\">window.__FB_BOOTSTRAP__=").append(cfgJson).append(";</script>")
        append("<script src=\"https://").append(PLUGIN_VIRTUAL_HOST).append(PLUGIN_SDK_PATH).append("\"></script>")
    }

    val headOpenRegex = Regex("<head\\b[^>]*>", RegexOption.IGNORE_CASE)
    val headMatch = headOpenRegex.find(html)
    if (headMatch != null) {
        val pos = headMatch.range.last + 1
        return html.substring(0, pos) + "\n" + injection + "\n" + html.substring(pos)
    }

    val htmlOpenRegex = Regex("<html\\b[^>]*>", RegexOption.IGNORE_CASE)
    val htmlMatch = htmlOpenRegex.find(html)
    if (htmlMatch != null) {
        val pos = htmlMatch.range.last + 1
        return html.substring(0, pos) + "\n<head>" + injection + "</head>\n" + html.substring(pos)
    }

    return injection + "\n" + html
}

fun buildPluginSdkJs(): String = """
(function () {
  if (window.FlowBench) return;
  var cfg = window.__FB_BOOTSTRAP__ || {
    apiVersion: 1,
    pluginId: "",
    pluginVersion: "1.0.0",
    appVersion: "",
    isZh: true,
    language: "zh",
    permissions: [],
    theme: { dark: false }
  };

  var nextCallId = 1;
  var pending = Object.create(null);
  var statusListeners = [];
  var themeListeners = [];
  var lastStatus = null;

  function invoke(method, params) {
    return new Promise(function (resolve, reject) {
      if (!window.$PLUGIN_BRIDGE_OBJECT_NAME || typeof window.$PLUGIN_BRIDGE_OBJECT_NAME.postMessage !== "function") {
        reject(new Error("FlowBench native bridge unavailable"));
        return;
      }
      var id = nextCallId++;
      pending[id] = { resolve: resolve, reject: reject };
      try {
        window.$PLUGIN_BRIDGE_OBJECT_NAME.postMessage(JSON.stringify({
          id: id,
          method: method,
          params: params || {}
        }));
      } catch (err) {
        delete pending[id];
        reject(err);
      }
    });
  }

  function applyThemeCss(theme) {
    if (!theme || typeof theme !== "object") return;
    var map = {
      primary: "--fb-primary",
      onPrimary: "--fb-on-primary",
      primaryContainer: "--fb-primary-container",
      onPrimaryContainer: "--fb-on-primary-container",
      secondary: "--fb-secondary",
      onSecondary: "--fb-on-secondary",
      secondaryContainer: "--fb-secondary-container",
      onSecondaryContainer: "--fb-on-secondary-container",
      background: "--fb-background",
      onBackground: "--fb-on-background",
      surface: "--fb-surface",
      onSurface: "--fb-on-surface",
      surfaceVariant: "--fb-surface-variant",
      onSurfaceVariant: "--fb-on-surface-variant",
      surfaceContainerLowest: "--fb-surface-container-lowest",
      surfaceContainerLow: "--fb-surface-container-low",
      surfaceContainer: "--fb-surface-container",
      surfaceContainerHigh: "--fb-surface-container-high",
      surfaceContainerHighest: "--fb-surface-container-highest",
      outline: "--fb-outline",
      outlineVariant: "--fb-outline-variant",
      success: "--fb-success",
      successContainer: "--fb-success-container",
      onSuccessContainer: "--fb-on-success-container",
      warning: "--fb-warning",
      warningContainer: "--fb-warning-container",
      onWarningContainer: "--fb-on-warning-container",
      danger: "--fb-danger",
      dangerContainer: "--fb-danger-container",
      onDangerContainer: "--fb-on-danger-container",
      info: "--fb-info",
      infoContainer: "--fb-info-container",
      onInfoContainer: "--fb-on-info-container"
    };
    var root = document.documentElement;
    if (!root) return;
    root.style.colorScheme = theme.dark ? "dark" : "light";
    root.style.setProperty("--fb-is-dark", theme.dark ? "1" : "0");
    Object.keys(map).forEach(function (k) {
      if (theme[k]) root.style.setProperty(map[k], theme[k]);
    });
  }

  window.__fbDeliver = function (id, ok, payload) {
    var entry = pending[id];
    if (!entry) return;
    delete pending[id];
    if (ok) {
      entry.resolve(payload);
    } else {
      entry.reject(new Error(typeof payload === "string" ? payload : "Plugin bridge error"));
    }
  };

  window.__fbDispatchEvent = function (type, payload) {
    if (type === "status") {
      lastStatus = payload;
      statusListeners.slice().forEach(function (fn) {
        try { fn(payload); } catch (e) { console.error(e); }
      });
    } else if (type === "theme") {
      api.theme = payload;
      applyThemeCss(payload);
      themeListeners.slice().forEach(function (fn) {
        try { fn(payload); } catch (e) { console.error(e); }
      });
    }
  };

  var api = {
    apiVersion: cfg.apiVersion,
    pluginId: cfg.pluginId,
    pluginVersion: cfg.pluginVersion,
    appVersion: cfg.appVersion,
    isZh: !!cfg.isZh,
    language: cfg.language || (cfg.isZh ? "zh" : "en"),
    permissions: Array.isArray(cfg.permissions) ? cfg.permissions.slice() : [],
    theme: cfg.theme || { dark: false },

    tr: function (zh, en) {
      return api.isZh ? zh : en;
    },

    hasPermission: function (perm) {
      return api.permissions.indexOf(perm) >= 0;
    },

    toast: function (message) {
      return invoke("ui.toast", { message: String(message == null ? "" : message) });
    },

    storage: {
      get: function (key, defaultValue) {
        return invoke("storage.get", { key: String(key) }).then(function (val) {
          return val === null || val === undefined ? defaultValue : val;
        });
      },
      set: function (key, value) {
        return invoke("storage.set", { key: String(key), value: value === undefined ? null : value });
      },
      remove: function (key) {
        return invoke("storage.remove", { key: String(key) });
      },
      keys: function () {
        return invoke("storage.keys", {});
      },
      clear: function () {
        return invoke("storage.clear", {});
      }
    },

    getStatus: function () {
      return invoke("pc.getStatus", {}).then(function (snap) {
        lastStatus = snap;
        return snap;
      });
    },

    onStatus: function (callback) {
      if (typeof callback !== "function") return function () {};
      statusListeners.push(callback);
      if (lastStatus !== null) {
        try { callback(lastStatus); } catch (e) { console.error(e); }
      }
      return function () {
        var idx = statusListeners.indexOf(callback);
        if (idx >= 0) statusListeners.splice(idx, 1);
      };
    },

    getMonitor: function (source, windowSeconds) {
      return invoke("pc.getMonitor", {
        source: source == null ? "" : String(source),
        window: typeof windowSeconds === "number" ? windowSeconds : 60
      });
    },

    getLogs: function (limit) {
      return invoke("pc.getLogs", { limit: typeof limit === "number" ? limit : 50 });
    },

    onThemeChange: function (callback) {
      if (typeof callback !== "function") return function () {};
      themeListeners.push(callback);
      return function () {
        var idx = themeListeners.indexOf(callback);
        if (idx >= 0) themeListeners.splice(idx, 1);
      };
    },

    control: {
      startStress: function () { return invoke("control.startStress", {}); },
      pauseStress: function () { return invoke("control.pauseStress", {}); },
      resumeStress: function () { return invoke("control.resumeStress", {}); },
      stopStress: function () { return invoke("control.stopStress", {}); },
      refreshAgents: function () { return invoke("control.refreshAgents", {}); },
      commandAgents: function (command, agentIds) {
        return invoke("control.commandAgents", {
          command: String(command || ""),
          agent_ids: Array.isArray(agentIds) ? agentIds.map(String) : []
        });
      }
    }
  };

  window.FlowBench = api;
  window.fb = api;
})();
""".trimIndent()

/**
 * Sanitized live telemetry snapshot exposed to plugins with the "status" permission.
 * Never includes device tokens, pairing codes, or raw credentials.
 */
@Serializable
data class PluginStatusSnapshot(
    val connectionState: String,
    val connectionError: String? = null,
    val latencyMs: Long? = null,
    val pcName: String = "",
    val hostKind: String = "",
    val status: StatusResponse? = null,
)

@Serializable
data class PluginBridgeRequest(
    val id: Long = 0L,
    val method: String = "",
    val params: JsonObject = JsonObject(emptyMap()),
)

data class PluginBridgeResponse(
    val id: Long,
    val ok: Boolean,
    val data: JsonElement = JsonNull,
    val error: String? = null,
)

interface PluginHostDelegate {
    fun showToast(message: String)
    fun currentStatusSnapshot(): PluginStatusSnapshot
    suspend fun fetchMonitor(source: String, windowSeconds: Int): MonitorResponse?
    suspend fun fetchLogs(limit: Int): LogsResponse?
    fun controlStartStress()
    fun controlPauseStress()
    fun controlResumeStress()
    fun controlStopStress()
    fun controlRefreshAgents()
    fun controlCommandAgents(command: String, agentIds: List<String>)
}

/**
 * Permission-enforcing dispatcher for all JS Bridge requests coming from a plugin WebView.
 */
class PluginBridgeDispatcher(
    private val manifest: PluginManifest,
    private val pluginManager: PluginManager,
    private val delegate: PluginHostDelegate,
) {
    private val allowedPermissions = manifest.parsedPermissions

    private fun requirePermission(perm: PluginPermission) {
        if (perm !in allowedPermissions) {
            throw SecurityException("Permission '${perm.key}' not declared by plugin '${manifest.id}'")
        }
    }

    suspend fun handleRawRequest(rawJson: String): PluginBridgeResponse {
        val req = try {
            CompanionJson.decodeFromString<PluginBridgeRequest>(rawJson)
        } catch (exc: Exception) {
            return PluginBridgeResponse(id = 0L, ok = false, error = "Invalid bridge request JSON: ${exc.message}")
        }
        return try {
            val result = dispatch(req.method.trim(), req.params)
            PluginBridgeResponse(id = req.id, ok = true, data = result)
        } catch (exc: SecurityException) {
            PluginBridgeResponse(id = req.id, ok = false, error = exc.message ?: "Permission denied")
        } catch (exc: Exception) {
            PluginBridgeResponse(id = req.id, ok = false, error = exc.message ?: "Bridge call failed")
        }
    }

    private suspend fun dispatch(method: String, params: JsonObject): JsonElement {
        return when (method) {
            "storage.get" -> {
                requirePermission(PluginPermission.STORAGE)
                val key = params["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
                pluginManager.getStorageValue(manifest.id, key)
            }

            "storage.set" -> {
                requirePermission(PluginPermission.STORAGE)
                val key = params["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val value = params["value"] ?: JsonNull
                pluginManager.setStorageValue(manifest.id, key, value)
                JsonPrimitive(true)
            }

            "storage.remove" -> {
                requirePermission(PluginPermission.STORAGE)
                val key = params["key"]?.jsonPrimitive?.contentOrNull.orEmpty()
                pluginManager.removeStorageValue(manifest.id, key)
                JsonPrimitive(true)
            }

            "storage.keys" -> {
                requirePermission(PluginPermission.STORAGE)
                JsonArray(pluginManager.listStorageKeys(manifest.id).map { JsonPrimitive(it) })
            }

            "storage.clear" -> {
                requirePermission(PluginPermission.STORAGE)
                pluginManager.clearStorage(manifest.id)
                JsonPrimitive(true)
            }

            "ui.toast" -> {
                requirePermission(PluginPermission.TOAST)
                val msg = params["message"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(200)
                if (msg.isNotEmpty()) {
                    delegate.showToast(msg)
                }
                JsonPrimitive(true)
            }

            "pc.getStatus" -> {
                requirePermission(PluginPermission.STATUS)
                val snap = delegate.currentStatusSnapshot()
                CompanionJson.encodeToJsonElement(PluginStatusSnapshot.serializer(), snap)
            }

            "pc.getMonitor" -> {
                requirePermission(PluginPermission.MONITOR)
                val source = params["source"]?.jsonPrimitive?.contentOrNull.orEmpty().take(128)
                val window = (params["window"]?.jsonPrimitive?.intOrNull ?: 60).coerceIn(10, 900)
                val resp = delegate.fetchMonitor(source, window)
                if (resp != null) {
                    CompanionJson.encodeToJsonElement(MonitorResponse.serializer(), resp)
                } else {
                    JsonNull
                }
            }

            "pc.getLogs" -> {
                requirePermission(PluginPermission.LOGS)
                val limit = (params["limit"]?.jsonPrimitive?.intOrNull ?: 50).coerceIn(1, 150)
                val resp = delegate.fetchLogs(limit)
                if (resp != null) {
                    CompanionJson.encodeToJsonElement(LogsResponse.serializer(), resp)
                } else {
                    JsonNull
                }
            }

            "control.startStress" -> {
                requirePermission(PluginPermission.CONTROL)
                delegate.controlStartStress()
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }

            "control.pauseStress" -> {
                requirePermission(PluginPermission.CONTROL)
                delegate.controlPauseStress()
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }

            "control.resumeStress" -> {
                requirePermission(PluginPermission.CONTROL)
                delegate.controlResumeStress()
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }

            "control.stopStress" -> {
                requirePermission(PluginPermission.CONTROL)
                delegate.controlStopStress()
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }

            "control.refreshAgents" -> {
                requirePermission(PluginPermission.CONTROL)
                delegate.controlRefreshAgents()
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }

            "control.commandAgents" -> {
                requirePermission(PluginPermission.CONTROL)
                val cmd = params["command"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                if (cmd !in setOf("pause", "resume", "stop")) {
                    throw IllegalArgumentException("Unsupported agent command: $cmd")
                }
                val ids = params["agent_ids"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                if (ids.isEmpty()) {
                    throw IllegalArgumentException("agent_ids must not be empty")
                }
                delegate.controlCommandAgents(cmd, ids)
                buildJsonObject { put("ok", JsonPrimitive(true)) }
            }

            else -> throw IllegalArgumentException("Unknown bridge method: $method")
        }
    }
}
