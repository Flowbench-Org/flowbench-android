package com.flowbench.companion

import com.flowbench.companion.data.LogsResponse
import com.flowbench.companion.data.MonitorResponse
import com.flowbench.companion.data.PcInfo
import com.flowbench.companion.data.StatusResponse
import com.flowbench.companion.plugins.PLUGIN_SDK_PATH
import com.flowbench.companion.plugins.PLUGIN_VIRTUAL_HOST
import com.flowbench.companion.plugins.PluginBootstrapConfig
import com.flowbench.companion.plugins.PluginBridgeDispatcher
import com.flowbench.companion.plugins.PluginHostDelegate
import com.flowbench.companion.plugins.PluginManager
import com.flowbench.companion.plugins.PluginManifest
import com.flowbench.companion.plugins.PluginStatusSnapshot
import com.flowbench.companion.plugins.PluginThemeSnapshot
import com.flowbench.companion.plugins.VirtualPluginRoute
import com.flowbench.companion.plugins.buildThemeCssVariables
import com.flowbench.companion.plugins.guessMimeType
import com.flowbench.companion.plugins.injectPluginBootstrapIntoHtml
import com.flowbench.companion.plugins.resolveVirtualPluginRoute
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PluginWebRuntimeTest {
    private lateinit var tempDir: File
    private lateinit var manager: PluginManager

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("flowbench-webruntime-test").toFile()
        manager = PluginManager(tempDir)
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun virtualRouting_blocksExternalHostsAndCrossPluginReads() {
        assertEquals(
            VirtualPluginRoute.SdkScript,
            resolveVirtualPluginRoute("https://$PLUGIN_VIRTUAL_HOST$PLUGIN_SDK_PATH", "alpha"),
        )
        assertEquals(
            VirtualPluginRoute.PluginAsset("index.html"),
            resolveVirtualPluginRoute("https://$PLUGIN_VIRTUAL_HOST/alpha/index.html", "alpha"),
        )
        assertEquals(
            VirtualPluginRoute.PluginAsset("assets/app.js"),
            resolveVirtualPluginRoute("https://$PLUGIN_VIRTUAL_HOST/alpha/assets/app.js?v=1", "alpha"),
        )
        // Cross-plugin access must be blocked
        assertEquals(
            VirtualPluginRoute.Blocked,
            resolveVirtualPluginRoute("https://$PLUGIN_VIRTUAL_HOST/beta/index.html", "alpha"),
        )
        // Path traversal must be blocked
        assertEquals(
            VirtualPluginRoute.Blocked,
            resolveVirtualPluginRoute("https://$PLUGIN_VIRTUAL_HOST/alpha/%2e%2e/beta/index.html", "alpha"),
        )
        // External origins and cleartext HTTP must be blocked
        assertEquals(
            VirtualPluginRoute.Blocked,
            resolveVirtualPluginRoute("https://evil.example.com/steal", "alpha"),
        )
        assertEquals(
            VirtualPluginRoute.Blocked,
            resolveVirtualPluginRoute("http://$PLUGIN_VIRTUAL_HOST/alpha/index.html", "alpha"),
        )
        assertEquals("text/html", guessMimeType("index.html"))
        assertEquals("application/javascript", guessMimeType("app.mjs"))
        assertEquals("image/svg+xml", guessMimeType("logo.svg"))
    }

    @Test
    fun htmlInjection_addsThemeCssBootstrapAndSdkSafely() {
        val cfg = PluginBootstrapConfig(
            pluginId = "demo",
            pluginVersion = "1.0.0",
            appVersion = "1.0.3",
            isZh = true,
            language = "zh",
            permissions = listOf("storage", "status"),
            theme = PluginThemeSnapshot(dark = true, primary = "#A8C7FA"),
        )
        val css = buildThemeCssVariables(cfg.theme)
        assertTrue(css.contains("color-scheme:dark;"))
        assertTrue(css.contains("--fb-primary:#A8C7FA;"))

        val injected = injectPluginBootstrapIntoHtml(
            "<html><head><title>Hi</title></head><body>Hello</body></html>",
            cfg,
        )
        assertTrue(injected.contains("id=\"flowbench-theme-vars\""))
        assertTrue(injected.contains("window.__FB_BOOTSTRAP__="))
        assertTrue(injected.contains("https://$PLUGIN_VIRTUAL_HOST$PLUGIN_SDK_PATH"))
    }

    @Test
    fun bridgeDispatcher_enforcesDeclaredPermissionsStrictly() = runTest {
        val toasts = mutableListOf<String>()
        var started = false
        var stoppedAgents = emptyList<String>()

        val delegate = object : PluginHostDelegate {
            override fun showToast(message: String) {
                toasts.add(message)
            }

            override fun currentStatusSnapshot(): PluginStatusSnapshot = PluginStatusSnapshot(
                connectionState = "online",
                latencyMs = 12L,
                pcName = "WORKSTATION",
                hostKind = "lan",
                status = StatusResponse(ok = true, pc = PcInfo(hostname = "WORKSTATION")),
            )

            override suspend fun fetchMonitor(source: String, windowSeconds: Int): MonitorResponse =
                MonitorResponse(ok = true, source = source, window = windowSeconds)

            override suspend fun fetchLogs(limit: Int): LogsResponse =
                LogsResponse(ok = true, count = 1, lines = listOf("ok"))

            override fun controlStartStress() {
                started = true
            }

            override fun controlPauseStress() {}
            override fun controlResumeStress() {}
            override fun controlStopStress() {}
            override fun controlRefreshAgents() {}
            override fun controlCommandAgents(command: String, agentIds: List<String>) {
                if (command == "stop") stoppedAgents = agentIds
            }
        }

        // Read-only plugin (storage + status + toast only; NO control, NO logs)
        val readOnlyManifest = PluginManifest(
            id = "readonly_demo",
            permissions = listOf("storage", "status", "toast"),
        )
        val roDispatcher = PluginBridgeDispatcher(readOnlyManifest, manager, delegate)

        val setRes = roDispatcher.handleRawRequest("""{"id":1,"method":"storage.set","params":{"key":"k","value":"v"}}""")
        assertTrue(setRes.ok)
        val getRes = roDispatcher.handleRawRequest("""{"id":2,"method":"storage.get","params":{"key":"k"}}""")
        assertTrue(getRes.ok)
        assertEquals(JsonPrimitive("v"), getRes.data)

        val statusRes = roDispatcher.handleRawRequest("""{"id":3,"method":"pc.getStatus","params":{}}""")
        assertTrue(statusRes.ok)
        assertEquals("WORKSTATION", statusRes.data.jsonObject["pcName"]?.jsonPrimitive?.content)

        val toastRes = roDispatcher.handleRawRequest("""{"id":4,"method":"ui.toast","params":{"message":"Hello"}}""")
        assertTrue(toastRes.ok)
        assertEquals(listOf("Hello"), toasts)

        // Undeclared permissions MUST be denied
        val deniedControl = roDispatcher.handleRawRequest("""{"id":5,"method":"control.startStress","params":{}}""")
        assertFalse(deniedControl.ok)
        assertFalse(started)
        assertTrue(deniedControl.error.orEmpty().contains("Permission 'control'"))

        val deniedLogs = roDispatcher.handleRawRequest("""{"id":6,"method":"pc.getLogs","params":{"limit":10}}""")
        assertFalse(deniedLogs.ok)
        assertTrue(deniedLogs.error.orEmpty().contains("Permission 'logs'"))

        // Plugin WITH control permission can invoke allowed commands, but invalid commands are still blocked
        val controlManifest = PluginManifest(
            id = "control_demo",
            permissions = listOf("control"),
        )
        val ctrlDispatcher = PluginBridgeDispatcher(controlManifest, manager, delegate)
        assertTrue(ctrlDispatcher.handleRawRequest("""{"id":7,"method":"control.startStress","params":{}}""").ok)
        assertTrue(started)

        assertTrue(
            ctrlDispatcher.handleRawRequest(
                """{"id":8,"method":"control.commandAgents","params":{"command":"stop","agent_ids":["a1","a2"]}}"""
            ).ok
        )
        assertEquals(listOf("a1", "a2"), stoppedAgents)

        // Dangerous or unknown commands (like shutdown) must NEVER be callable
        assertFalse(
            ctrlDispatcher.handleRawRequest(
                """{"id":9,"method":"control.commandAgents","params":{"command":"shutdown","agent_ids":["a1"]}}"""
            ).ok
        )
        assertFalse(
            ctrlDispatcher.handleRawRequest(
                """{"id":10,"method":"system.shutdown","params":{}}"""
            ).ok
        )
    }
}
