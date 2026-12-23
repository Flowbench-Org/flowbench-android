package com.flowbench.companion

import com.flowbench.companion.data.AgentItem
import com.flowbench.companion.data.AgentJobInfo
import com.flowbench.companion.data.CandidateHost
import com.flowbench.companion.data.CompanionApi
import com.flowbench.companion.data.CompanionApiException
import com.flowbench.companion.data.MonitorSourceItem
import com.flowbench.companion.data.PairedComputer
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.data.formatDuration
import com.flowbench.companion.data.formatSpeedKbs
import com.flowbench.companion.data.matchesAgentQuery
import com.flowbench.companion.data.matchesMonitorSourceQuery
import com.flowbench.companion.data.parsePairingQr
import com.flowbench.companion.ui.i18n.AppStrings
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class CompanionApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: CompanionApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = CompanionApi()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun parsePairingQr_acceptsValidPayloadAndRejectsOthers() {
        val raw = """{"app":"flowbench","v":1,"name":"WORKSTATION","port":18765,"hosts":[{"ip":"192.168.1.50","kind":"lan","label":"WLAN"},{"ip":"100.80.1.2","kind":"tailscale","label":"Tailscale"}],"code":"ABCD-2345","exp":1900000000}"""
        val parsed = parsePairingQr(raw)
        assertNotNull(parsed)
        assertEquals("WORKSTATION", parsed!!.name)
        assertEquals(18765, parsed.port)
        assertEquals("ABCD-2345", parsed.code)
        assertEquals(2, parsed.hosts.size)
        assertEquals("tailscale", parsed.hosts[1].kind)

        assertNull(parsePairingQr("https://example.com"))
        assertNull(parsePairingQr("""{"app":"other","code":"1234"}"""))
    }

    @Test
    fun formatHelpers_produceReadableUnits() {
        assertEquals("512 B", formatBytes(512))
        assertEquals("2.00 KB", formatBytes(2048))
        assertEquals("1.50 MB", formatBytes(1572864))
        assertEquals("250.5 KB/s", formatSpeedKbs(250.5))
        assertEquals("2.00 MB/s", formatSpeedKbs(2048.0))
        assertEquals("45 秒", formatDuration(45.0, true))
        assertEquals("2分5秒", formatDuration(125.0, true))
        assertEquals("2m 5s", formatDuration(125.0, false))
    }

    @Test
    fun matchesMonitorSourceQuery_filtersByNameIdOsHostnameAndStatus() {
        val pc = MonitorSourceItem(id = "", name = "DESKTOP-2HAGDRS", kind = "pc", online = true)
        val srv1 = MonitorSourceItem(id = "server-455bbf", name = "linux", kind = "agent", online = true)
        val srv2 = MonitorSourceItem(id = "server-6e446a", name = "linux2", kind = "agent", online = false)
        val meta1 = AgentItem(agentId = "server-455bbf", name = "linux", os = "linux", hostname = "kali-hk", platform = "Linux-6.8")
        val meta2 = AgentItem(agentId = "server-6e446a", name = "linux2", os = "linux", hostname = "ubuntu-us", platform = "Linux-6.5")

        assertTrue(matchesMonitorSourceQuery(pc, ""))
        assertTrue(matchesMonitorSourceQuery(pc, "desktop"))
        assertTrue(matchesMonitorSourceQuery(pc, "电脑"))
        assertTrue(matchesMonitorSourceQuery(srv1, "linux"))
        assertTrue(matchesMonitorSourceQuery(srv1, "kali online", meta1))
        assertTrue(matchesMonitorSourceQuery(srv2, "6e446a", meta2))
        assertTrue(matchesMonitorSourceQuery(srv2, "离线 ubuntu", meta2))
        assertEquals(false, matchesMonitorSourceQuery(srv1, "linux2", meta1))
        assertEquals(false, matchesMonitorSourceQuery(srv2, "online", meta2))
    }

    @Test
    fun matchesAgentQuery_filtersByNameIdOsStatusAndJobState() {
        val a1 = AgentItem(
            agentId = "server-455bbf",
            name = "linux",
            os = "linux",
            hostname = "kali-01",
            online = true,
            job = AgentJobInfo(state = "running", target = "10.0.0.5", protocol = "HTTP"),
        )
        val a2 = AgentItem(
            agentId = "server-6e446a",
            name = "win-hk",
            os = "windows",
            hostname = "WIN-SERVER",
            online = false,
            job = AgentJobInfo(state = "paused", target = "example.test", protocol = "HTTPS"),
        )

        assertTrue(matchesAgentQuery(a1, ""))
        assertTrue(matchesAgentQuery(a1, "linux 在线 运行中"))
        assertTrue(matchesAgentQuery(a1, "455bbf 10.0.0.5"))
        assertTrue(matchesAgentQuery(a2, "windows 离线 暂停"))
        assertTrue(matchesAgentQuery(a2, "hk https"))
        assertEquals(false, matchesAgentQuery(a1, "windows"))
        assertEquals(false, matchesAgentQuery(a2, "online"))
    }

    @Test
    fun pingPairStatusAndControls_roundTripCleanly() = runTest {
        // 1. Ping
        server.enqueue(
            MockResponse().setBody(
                """{"ok":true,"app":"flowbench","protocol_version":1,"pc_name":"DEV-PC","platform":"Windows","app_version":"1.2.18","pairing_active":true,"allow_control":true}"""
            )
        )
        val (ping, latency) = api.ping(server.hostName, server.port)
        assertTrue(ping.ok)
        assertEquals("DEV-PC", ping.pcName)
        assertTrue(latency >= 1L)

        // 2. Pair
        server.enqueue(
            MockResponse().setBody(
                """{"ok":true,"token":"tok_abc123","device_id":"android-1","pc_name":"DEV-PC","app_version":"1.2.18","allow_control":true}"""
            )
        )
        val pair = api.pair(server.hostName, server.port, "ABCD-2345", "android-1", "Pixel", "Google Pixel", "1.0.0")
        assertTrue(pair.ok)
        assertEquals("tok_abc123", pair.token)

        val pc = PairedComputer(
            id = "pc-1",
            pcName = pair.pcName,
            activeHost = server.hostName,
            activeHostKind = "lan",
            port = server.port,
            candidateHosts = listOf(CandidateHost(server.hostName, "lan", "LAN")),
            token = pair.token,
            deviceId = pair.deviceId,
        )

        // 3. Status decoding (including paused stress + server agent)
        server.enqueue(
            MockResponse().setBody(
                """{
                    "ok":true,"server_time":1765692000.0,
                    "pc":{"hostname":"DEV-PC","platform":"Windows","app_version":"1.2.18","active_page":"stressView","allow_control":true,"allow_power":true,"engine_mode":"auto","paired_devices_count":1},
                    "system":{"timestamp":"2026-12-14T14:00:00+08:00","cpu_percent":24.5,"memory_percent":51.0,"memory_used_gb":16.3,"memory_total_gb":32.0,"download_kbs":128.0,"upload_kbs":512.0,"tcp_connections":44,"process_count":190},
                    "stress":{"state":"paused","running":true,"paused":true,"progress":0.4,"elapsed_seconds":12.0,"duration_seconds":30.0,"total":500,"success":498,"fail":2,"qps":0.0,"avg_ms":10.5,"active_threads":0,"bytes_tx":65536,"last_error":"","targets":[],"plan":{"targets":["127.0.0.1"],"protocol":"HTTP","port":80,"threads":8,"rate":100,"duration_seconds":30,"authorized_count":1,"total_count":1,"all_authorized":true},"last_report":null},
                    "agents":{"configured":true,"connection":"ok","connection_error":"","online_count":1,"running_count":1,"paused_count":0,"total_qps":88.5,"total_requests":1000,"total_success":999,"total_fail":1,"total_tx":102400,"total_active":8,"avg_ms":8.1,"progress":0.5,"total_upload_kbs":90.0,"total_download_kbs":10.0,"items":[{"agent_id":"srv-1","name":"Node-1","os":"linux","hostname":"ubuntu","platform":"Linux","online":true,"limits":{"max_rate":100.0,"max_duration":300,"max_threads":16,"max_packet_size":65536,"protocols":["HTTP"]},"job":{"state":"running","job_id":"j1","progress":0.5,"total":1000,"success":999,"fail":1,"qps":88.5,"avg_ms":8.1,"active":8,"bytes_tx":102400,"error":""},"metrics_status":"ok","metrics":{"cpu_percent":30.0,"memory_percent":40.0,"memory_used_gb":1.6,"memory_total_gb":4.0,"download_kbs":10.0,"upload_kbs":90.0,"tcp_connections":12,"process_count":70}}]},
                    "collab":{"role":"host","active":true,"mode":"relay","invite_code":"ABCD2345","invite_remaining_seconds":210,"max_nodes":8,"relay_connected":true,"relay_addr":"Public MQTT relay (broker.hivemq.com)","lan_address":"","node_name":"","node_count":2,"total":500,"success":495,"fail":5,"qps":62.5,"bytes_tx":65536,"nodes":[{"name":"Node-Alpha","state":"running","total":500,"success":495,"fail":5,"qps":62.5,"bytes_tx":65536},{"name":"Node-Beta","state":"waiting","total":0,"success":0,"fail":0,"qps":0.0,"bytes_tx":0}],"logs":["[17:00:00] Invite generated: ABCD2345"]}
                }"""
            )
        )
        val (status, _) = api.getStatus(pc)
        assertTrue(status.ok)
        assertTrue(status.pc.allowPower)
        assertEquals("paused", status.stress.state)
        assertTrue(status.stress.paused)
        assertEquals(1, status.agents.items.size)
        assertEquals("Node-1", status.agents.items[0].name)
        assertEquals(1L, status.agents.totalFail)
        assertEquals(8, status.agents.totalActive)
        assertEquals(8.1, status.agents.avgMs, 0.01)
        assertEquals(0.5, status.agents.progress, 0.01)
        assertEquals(90.0, status.agents.totalUploadKbs, 0.01)
        assertTrue(status.collab.active)
        assertEquals("host", status.collab.role)
        assertEquals("ABCD2345", status.collab.inviteCode)
        assertEquals(210, status.collab.inviteRemainingSeconds)
        assertEquals(8, status.collab.maxNodes)
        assertTrue(status.collab.relayConnected)
        assertEquals(5L, status.collab.fail)
        assertEquals(2, status.collab.nodes.size)
        assertEquals("Node-Alpha", status.collab.nodes[0].name)
        assertEquals("waiting", status.collab.nodes[1].state)
        assertEquals(1, status.collab.logs.size)

        // 3b. Remote shutdown & cancel endpoints + power_disabled error
        server.enqueue(MockResponse().setBody("""{"ok":true,"action":"shutdown","delay_seconds":10}"""))
        val sdRes = api.shutdownPc(pc, delaySeconds = 10)
        assertTrue(sdRes.ok)
        assertEquals("shutdown", sdRes.action)
        assertEquals(10, sdRes.delaySeconds)

        server.enqueue(MockResponse().setBody("""{"ok":true,"action":"cancel_shutdown"}"""))
        val cancelRes = api.cancelShutdownPc(pc)
        assertTrue(cancelRes.ok)
        assertEquals("cancel_shutdown", cancelRes.action)

        server.enqueue(
            MockResponse().setResponseCode(403).setBody(
                """{"ok":false,"code":"power_disabled","error":"Remote PC shutdown is disabled"}"""
            )
        )
        var powerErr: CompanionApiException? = null
        try {
            api.shutdownPc(pc)
        } catch (e: CompanionApiException) {
            powerErr = e
        }
        assertNotNull(powerErr)
        assertEquals(403, powerErr!!.httpStatus)
        assertEquals("power_disabled", powerErr.code)

        // 4. High-rate confirmation error parsing
        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"ok":false,"code":"high_rate_confirmation_required","error":"Rate 1000 QPS exceeds 500","rate":1000.0,"targets":["127.0.0.1"]}"""
            )
        )
        var caught: CompanionApiException? = null
        try {
            api.startStress(pc, confirmHighRate = false)
        } catch (e: CompanionApiException) {
            caught = e
        }
        assertNotNull(caught)
        assertEquals(409, caught!!.httpStatus)
        assertEquals("high_rate_confirmation_required", caught.code)
        assertEquals(1000.0, caught.rate!!, 0.01)

        // 5. Collaborative host / start (high-rate + confirmed) / close endpoints
        server.enqueue(MockResponse().setBody("""{"ok":true,"invite_code":"RELAY999","mode":"relay"}"""))
        val hostRes = api.hostCollab(pc, mode = "relay", maxNodes = 8)
        assertTrue(hostRes.ok)
        assertEquals("RELAY999", hostRes.inviteCode)
        assertEquals("relay", hostRes.mode)

        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"ok":false,"code":"high_rate_confirmation_required","error":"High rate","rate":800.0,"node_count":3,"targets":["127.0.0.1"]}"""
            )
        )
        var collabHr: CompanionApiException? = null
        try {
            api.startCollab(pc, confirmHighRate = false)
        } catch (e: CompanionApiException) {
            collabHr = e
        }
        assertNotNull(collabHr)
        assertEquals("high_rate_confirmation_required", collabHr!!.code)
        assertEquals(800.0, collabHr.rate!!, 0.01)
        assertEquals(3, collabHr.nodeCount)

        server.enqueue(MockResponse().setBody("""{"ok":true,"count":3,"state":"running"}"""))
        val startCollabRes = api.startCollab(pc, confirmHighRate = true)
        assertTrue(startCollabRes.ok)
        assertEquals(3, startCollabRes.count)

        server.enqueue(MockResponse().setBody("""{"ok":true,"state":"idle"}"""))
        val closeCollabRes = api.closeCollab(pc)
        assertTrue(closeCollabRes.ok)
    }

    @Test
    fun appStrings_localizeCollabLogsAndRelayAddrInEnglishAndChinese() {
        val en = AppStrings(isZh = false)
        val zh = AppStrings(isZh = true)

        assertEquals(
            "Public MQTT relay (broker.hivemq.com)",
            en.localizeCollabRelayAddr("公共 MQTT 中继 (broker.hivemq.com)"),
        )
        assertEquals(
            "公共 MQTT 中继 (broker.hivemq.com)",
            zh.localizeCollabRelayAddr("Public MQTT relay (broker.hivemq.com)"),
        )

        // Desktop in Chinese -> Android in English
        assertEquals(
            "[19:10:01] Invite generated: ABCD2345 (relay via Public MQTT relay (broker.hivemq.com))",
            en.localizeCollabLogLine("[19:10:01] 已生成邀请码 ABCD2345（中继模式，通过 公共 MQTT 中继 (broker.hivemq.com) 中转）"),
        )
        assertEquals(
            "[19:10:03] Relay ready, invite code ABCD2345 (via Public MQTT relay (broker.hivemq.com))",
            en.localizeCollabLogLine("[19:10:03] 中继模式已就绪，邀请码 ABCD2345（通过 公共 MQTT 中继 (broker.hivemq.com)）"),
        )
        assertEquals(
            "[19:10:05] Node Worker-01 joined",
            en.localizeCollabLogLine("[19:10:05] 节点 Worker-01 已加入"),
        )
        assertEquals(
            "[19:10:10] Start broadcast from mobile: HTTP://127.0.0.1:80",
            en.localizeCollabLogLine("[19:10:10] 手机端已广播开始: HTTP://127.0.0.1:80"),
        )
        assertEquals(
            "[19:10:40] Node Worker-01 finished: total 1000  success 998  failed 2  sent 128 KB",
            en.localizeCollabLogLine("[19:10:40] 节点 Worker-01 压测完成：总请求 1000  成功 998  失败 2  发送 128 KB"),
        )
        assertEquals(
            "[19:10:41] Stop broadcast from mobile",
            en.localizeCollabLogLine("[19:10:41] 手机端已广播停止"),
        )
        assertEquals(
            "[19:10:42] Collab room closed from mobile",
            en.localizeCollabLogLine("[19:10:42] 手机端已关闭协同房间"),
        )
        assertEquals(
            "[19:10:45] Join failed: Invite code expired",
            en.localizeCollabLogLine("[19:10:45] 加入失败: 邀请码已过期"),
        )

        // Desktop in English -> Android in Chinese
        assertEquals(
            "[19:11:00] 节点 Worker-01 已加入",
            zh.localizeCollabLogLine("[19:11:00] Node Worker-01 joined"),
        )
        assertEquals(
            "[19:11:05] 手机端已广播开始: HTTPS://example.test:443",
            zh.localizeCollabLogLine("[19:11:05] Start broadcast from mobile: HTTPS://example.test:443"),
        )
        assertEquals(
            "[19:11:10] 已广播停止",
            zh.localizeCollabLogLine("[19:11:10] Stop broadcast"),
        )
    }

    @Test
    fun liveDesktopEndToEnd_qrDecodePairStatusAndPauseResume() = runTest {
        val qrPgmPath = System.getenv("FLOWBENCH_E2E_QR")
        val portProp = System.getenv("FLOWBENCH_E2E_PORT")?.toIntOrNull()
        assumeTrue(!qrPgmPath.isNullOrBlank() && portProp != null)

        // 1. Decode the actual grayscale QR rendered by Desktop's qrcode_gen.py using Android's ZXing PlanarYUVLuminanceSource!
        val rawBytes = File(qrPgmPath!!).readBytes()
        var idx = 0
        fun nextToken(): String {
            while (idx < rawBytes.size && rawBytes[idx].toInt().toChar().isWhitespace()) idx++
            val start = idx
            while (idx < rawBytes.size && !rawBytes[idx].toInt().toChar().isWhitespace()) idx++
            return String(rawBytes, start, idx - start)
        }
        assertEquals("P5", nextToken())
        val width = nextToken().toInt()
        val height = nextToken().toInt()
        assertEquals("255", nextToken())
        idx++ // single whitespace byte after maxval
        val yPlane = rawBytes.copyOfRange(idx, idx + width * height)

        val source = PlanarYUVLuminanceSource(yPlane, width, height, 0, 0, width, height, false)
        val reader = MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.CHARACTER_SET to "UTF-8"))
        }
        val decodedText = reader.decode(BinaryBitmap(HybridBinarizer(source))).text
        val payload = parsePairingQr(decodedText)
        assertNotNull("QR payload from Desktop should parse cleanly", payload)
        assertEquals(portProp, payload!!.port)

        // 2. Pair against live Desktop MobileCompanionService over real HTTP
        val (ping, _) = api.ping("127.0.0.1", portProp!!)
        assertTrue(ping.ok)
        assertTrue(ping.pairingActive)

        val pair = api.pair("127.0.0.1", portProp, payload.code, "e2e-android-1", "Pixel E2E", "Google Pixel", "1.0.0")
        assertTrue(pair.ok)
        assertTrue(pair.token.isNotBlank())

        val pc = PairedComputer(
            id = "e2e-pc",
            pcName = pair.pcName,
            activeHost = "127.0.0.1",
            activeHostKind = "lan",
            port = portProp,
            candidateHosts = payload.hosts,
            token = pair.token,
            deviceId = pair.deviceId,
        )

        // 3. Read live status & monitor from Desktop MainWindow
        val (status, _) = api.getStatus(pc)
        assertTrue(status.ok)
        assertTrue(status.pc.hostname.isNotBlank())
        assertTrue(status.pc.allowControl)

        val monitor = api.getMonitor(pc, "", 60)
        assertTrue(monitor.ok)
        assertTrue(monitor.samples.isNotEmpty())

        val logs = api.getLogs(pc, 20)
        assertTrue(logs.ok)

        // 4. Clean unpair
        api.unpair(pc)
    }
}
