package com.flowbench.companion

import com.flowbench.companion.data.AgentItem
import com.flowbench.companion.data.AgentsStatus
import com.flowbench.companion.data.CollabStatus
import com.flowbench.companion.data.CompanionApiException
import com.flowbench.companion.data.PcInfo
import com.flowbench.companion.data.StatusResponse
import com.flowbench.companion.data.StressPlanInfo
import com.flowbench.companion.data.StressReport
import com.flowbench.companion.data.StressStatus
import com.flowbench.companion.data.SystemSample
import com.flowbench.companion.data.isPcConnectionException
import com.flowbench.companion.data.partitionAgentsByOnline
import com.flowbench.companion.notifications.CompanionAlertKind
import com.flowbench.companion.notifications.NotificationDestination
import com.flowbench.companion.notifications.NotificationPreferences
import com.flowbench.companion.notifications.NotificationStateTracker
import com.flowbench.companion.notifications.buildLiveStatusNotificationContent
import com.flowbench.companion.plugins.PluginManager
import com.flowbench.companion.ui.i18n.AppStrings
import com.flowbench.companion.viewmodel.ConnectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.file.Files

class NotificationAndConnectionTest {

    @Test
    fun isPcConnectionException_identifiesNetworkErrorsAndExcludesApiErrors() {
        assertTrue(isPcConnectionException(ConnectException("failed to connect to /192.168.1.50 (port 18765) after 3500ms")))
        assertTrue(isPcConnectionException(SocketTimeoutException("connect timed out")))
        assertTrue(isPcConnectionException(UnknownHostException("Unable to resolve host")))
        assertTrue(isPcConnectionException(NoRouteToHostException("No route to host")))
        assertTrue(isPcConnectionException(IOException("unexpected end of stream")))
        assertTrue(isPcConnectionException(RuntimeException("wrapper", ConnectException("ECONNREFUSED"))))

        assertFalse(isPcConnectionException(CompanionApiException(403, "control_disabled", "View-only mode")))
        assertFalse(isPcConnectionException(IllegalArgumentException("bad argument")))
        assertFalse(isPcConnectionException(null))
    }

    @Test
    fun liveStatusNotificationContent_formatsAllStatesInChineseAndEnglish() {
        val zh = AppStrings(isZh = true)
        val en = AppStrings(isZh = false)

        // Offline
        val offZh = buildLiveStatusNotificationContent("WORKSTATION", ConnectionState.OFFLINE, null, null, zh)
        assertEquals("WORKSTATION · 未连接到电脑", offZh.title)
        assertTrue(offZh.body.contains("FlowBench"))
        assertNull(offZh.progressPercent)

        val offEn = buildLiveStatusNotificationContent("WORKSTATION", ConnectionState.OFFLINE, null, null, en)
        assertEquals("WORKSTATION · Not connected to PC", offEn.title)
        assertFalse(offEn.title.contains("failed", ignoreCase = true))

        // Running stress test
        val runningStatus = StatusResponse(
            ok = true,
            pc = PcInfo(hostname = "WORKSTATION"),
            system = SystemSample(cpuPercent = 42.3, memoryPercent = 61.2),
            stress = StressStatus(
                state = "running",
                running = true,
                paused = false,
                progress = 0.65,
                total = 1200,
                success = 1190,
                fail = 10,
                qps = 180.5,
            ),
        )
        val runZh = buildLiveStatusNotificationContent("WORKSTATION", ConnectionState.ONLINE, 8L, runningStatus, zh)
        assertEquals("WORKSTATION · 压测运行中 65%", runZh.title)
        assertEquals("QPS 180.5 · 成功 1190 / 失败 10 · CPU 42%", runZh.body)
        assertEquals(65, runZh.progressPercent)
        assertEquals(NotificationDestination.TASKS, runZh.destination)

        val runEn = buildLiveStatusNotificationContent("WORKSTATION", ConnectionState.ONLINE, 8L, runningStatus, en)
        assertEquals("WORKSTATION · Stress test running 65%", runEn.title)
        assertEquals("QPS 180.5 · OK 1190 / Fail 10 · CPU 42%", runEn.body)
        assertEquals(65, runEn.progressPercent)

        // Server agents running
        val serverStatus = StatusResponse(
            ok = true,
            pc = PcInfo(hostname = "WORKSTATION"),
            system = SystemSample(cpuPercent = 20.0, memoryPercent = 50.0),
            agents = AgentsStatus(
                configured = true,
                connection = "ok",
                onlineCount = 3,
                runningCount = 2,
                totalQps = 450.0,
                totalTx = 2 * 1024 * 1024L,
                progress = 0.5,
                items = listOf(AgentItem("a1", online = true), AgentItem("a2", online = true), AgentItem("a3", online = true)),
            ),
        )
        val srvZh = buildLiveStatusNotificationContent("WORKSTATION", ConnectionState.ONLINE, 5L, serverStatus, zh)
        assertEquals("WORKSTATION · 2 台服务器运行中 50%", srvZh.title)
        assertEquals(50, srvZh.progressPercent)
        assertEquals(NotificationDestination.SERVERS, srvZh.destination)

        val srvEn = buildLiveStatusNotificationContent("WORKSTATION", ConnectionState.ONLINE, 5L, serverStatus, en)
        assertEquals("WORKSTATION · 2 server(s) running 50%", srvEn.title)
    }

    @Test
    fun notificationStateTracker_emitsExpectedConnectionAndTaskTransitionsWithoutDuplicates() {
        val tracker = NotificationStateTracker()
        val prefs = NotificationPreferences(enabled = true, liveStatusEnabled = true, taskAlertsEnabled = true, connectionAlertsEnabled = true)
        val zh = AppStrings(isZh = true)
        val en = AppStrings(isZh = false)

        // Initial CONNECTING -> OFFLINE (never online yet) does not falsely fire disconnect alert
        assertTrue(tracker.onConnectionChanged("PC-1", ConnectionState.CONNECTING, null, prefs, zh).isEmpty())
        assertTrue(tracker.onConnectionChanged("PC-1", ConnectionState.OFFLINE, null, prefs, zh).isEmpty())

        // Coming ONLINE after being OFFLINE notifies that PC connection is restored
        val firstOnline = tracker.onConnectionChanged("PC-1", ConnectionState.ONLINE, 12L, prefs, zh)
        assertEquals(1, firstOnline.size)
        assertEquals(CompanionAlertKind.PC_RECONNECTED, firstOnline.first().kind)

        // ONLINE -> OFFLINE emits PC_DISCONNECTED with friendly "未连接到电脑"
        val disconnected = tracker.onConnectionChanged("PC-1", ConnectionState.OFFLINE, null, prefs, zh)
        assertEquals(1, disconnected.size)
        assertEquals(CompanionAlertKind.PC_DISCONNECTED, disconnected.first().kind)
        assertEquals("未连接到电脑", disconnected.first().title)

        // Repeated OFFLINE does NOT spam
        assertTrue(tracker.onConnectionChanged("PC-1", ConnectionState.OFFLINE, null, prefs, zh).isEmpty())

        // OFFLINE -> ONLINE emits PC_RECONNECTED in English when language switched
        val reconnected = tracker.onConnectionChanged("PC-1", ConnectionState.ONLINE, 9L, prefs, en)
        assertEquals(1, reconnected.size)
        assertEquals(CompanionAlertKind.PC_RECONNECTED, reconnected.first().kind)
        assertEquals("Reconnected to PC", reconnected.first().title)
        assertTrue(reconnected.first().body.contains("9 ms"))

        // Initial status snapshot seeds baseline (no alert)
        val idleStatus = StatusResponse(
            ok = true,
            pc = PcInfo(hostname = "PC-1"),
            stress = StressStatus(state = "idle", running = false, plan = StressPlanInfo(targets = listOf("127.0.0.1"), protocol = "HTTP")),
            agents = AgentsStatus(configured = true, connection = "ok", onlineCount = 2, runningCount = 0, items = listOf(AgentItem("a1", online = true), AgentItem("a2", online = true))),
        )
        assertTrue(tracker.onStatusUpdated("PC-1", idleStatus, appInForeground = false, prefs = prefs, strings = zh).isEmpty())

        // Stress starts in background -> emits STRESS_STARTED
        val runningStatus = idleStatus.copy(
            stress = idleStatus.stress.copy(state = "running", running = true, progress = 0.2, total = 200, success = 200, fail = 0),
        )
        val startedAlerts = tracker.onStatusUpdated("PC-1", runningStatus, appInForeground = false, prefs = prefs, strings = zh)
        assertEquals(1, startedAlerts.size)
        assertEquals(CompanionAlertKind.STRESS_STARTED, startedAlerts.first().kind)
        assertEquals("电脑压测已开始", startedAlerts.first().title)

        // Stress completes (even in foreground) -> emits STRESS_COMPLETED with report metrics
        val doneStatus = idleStatus.copy(
            stress = idleStatus.stress.copy(
                state = "completed",
                running = false,
                progress = 1.0,
                total = 1000,
                success = 995,
                fail = 5,
                bytesTx = 1024 * 1024L,
                lastReport = StressReport(total = 1000, success = 995, fail = 5, bytesTx = 1024 * 1024L),
            ),
        )
        val doneAlerts = tracker.onStatusUpdated("PC-1", doneStatus, appInForeground = true, prefs = prefs, strings = en)
        assertEquals(1, doneAlerts.size)
        assertEquals(CompanionAlertKind.STRESS_COMPLETED, doneAlerts.first().kind)
        assertEquals("PC stress test completed", doneAlerts.first().title)
        assertTrue(doneAlerts.first().body.contains("Total 1000"))

        // Server agent running -> finished + 1 agent went offline
        val srvRunning = doneStatus.copy(
            agents = doneStatus.agents.copy(runningCount = 2, totalRequests = 500, totalSuccess = 500, totalTx = 4096),
        )
        tracker.onStatusUpdated("PC-1", srvRunning, appInForeground = true, prefs = prefs, strings = zh)
        val srvDoneAndDrop = srvRunning.copy(
            agents = srvRunning.agents.copy(onlineCount = 1, runningCount = 0, totalRequests = 800, totalSuccess = 798, totalFail = 2, totalTx = 8192),
        )
        val srvAlerts = tracker.onStatusUpdated("PC-1", srvDoneAndDrop, appInForeground = true, prefs = prefs, strings = zh)
        assertEquals(2, srvAlerts.size)
        assertTrue(srvAlerts.any { it.kind == CompanionAlertKind.SERVERS_COMPLETED })
        assertTrue(srvAlerts.any { it.kind == CompanionAlertKind.SERVER_AGENT_OFFLINE })

        // Collab started in background -> ended
        val collabActive = srvDoneAndDrop.copy(
            collab = CollabStatus(active = true, role = "host", inviteCode = "ABCD1234", nodeCount = 2, total = 300, success = 299, fail = 1),
        )
        val collabStart = tracker.onStatusUpdated("PC-1", collabActive, appInForeground = false, prefs = prefs, strings = zh)
        assertEquals(1, collabStart.size)
        assertEquals(CompanionAlertKind.COLLAB_STARTED, collabStart.first().kind)

        val collabEnded = tracker.onStatusUpdated("PC-1", srvDoneAndDrop, appInForeground = true, prefs = prefs, strings = en)
        assertEquals(1, collabEnded.size)
        assertEquals(CompanionAlertKind.COLLAB_ENDED, collabEnded.first().kind)

        // Disabled prefs suppress alerts cleanly
        val disabledPrefs = prefs.copy(enabled = false)
        assertTrue(tracker.onConnectionChanged("PC-1", ConnectionState.REVOKED, null, disabledPrefs, zh).isEmpty())
    }

    @Test
    fun languagePacks_translateNotificationAndDisconnectedPcStrings() {
        val repoRoot = listOf(File(".."), File(".")).firstOrNull {
            File(it, "marketplace/plugins-index.json").isFile
        }
        assertTrue("Repository marketplace directory should exist", repoRoot != null)
        val marketDir = File(repoRoot!!, "marketplace")
        val tempDir = Files.createTempDirectory("flowbench-i18n-notif-test").toFile()
        try {
            val mgr = PluginManager(tempDir)
            for (fileName in listOf("zh_tw.json", "japanese.json", "russian.json", "korean.json")) {
                val f = File(marketDir, fileName)
                val installed = mgr.importFromBytes(fileName, f.readBytes(), source = "market")
                assertTrue("$fileName should load cleanly", installed.isReady)
            }

            // Traditional Chinese
            val tw = AppStrings(isZh = true, i18nPack = mgr.getPlugin("zh_tw")!!.i18nData)
            assertEquals("未連線到電腦", tw.pcNotConnectedShort())
            assertEquals("即時狀態常駐通知", tw.l("实时状态常驻通知", "Live Status Notification"))
            assertEquals("電腦斷線與重新連線提醒", tw.l("电脑断连与重连提醒", "Connection Alerts"))
            val twLive = buildLiveStatusNotificationContent("PC-1", ConnectionState.OFFLINE, null, null, tw)
            assertEquals("PC-1 · 未連線到電腦", twLive.title)

            // Japanese
            val ja = AppStrings(isZh = true, i18nPack = mgr.getPlugin("japanese")!!.i18nData)
            assertEquals("PC に未接続", ja.pcNotConnectedShort())
            assertEquals("通知", ja.l("通知提醒", "Notifications"))
            assertEquals("常駐ステータス通知", ja.l("实时状态常驻通知", "Live Status Notification"))
            assertEquals("PC テスト完了", ja.l("电脑压测已完成", "PC stress test completed"))
            val jaLiveOff = buildLiveStatusNotificationContent("PC-1", ConnectionState.OFFLINE, null, null, ja)
            assertEquals("PC-1 · PC に未接続", jaLiveOff.title)
            val jaLiveConn = buildLiveStatusNotificationContent("PC-1", ConnectionState.ONLINE, 10L, StatusResponse(ok = true), ja)
            assertEquals("PC-1 · 接続済み (10ms)", jaLiveConn.title)
            assertTrue("Expected Japanese body, got: ${jaLiveConn.body}", jaLiveConn.body.contains("メモリ") && jaLiveConn.body.contains("待機中"))

            // Russian
            val ru = AppStrings(isZh = true, i18nPack = mgr.getPlugin("russian")!!.i18nData)
            assertEquals("Нет подключения к ПК", ru.pcNotConnectedShort())
            assertEquals("Уведомления", ru.l("通知提醒", "Notifications"))
            assertEquals("Постоянное уведомление статуса", ru.l("实时状态常驻通知", "Live Status Notification"))
            assertEquals("Тест на ПК завершён", ru.l("电脑压测已完成", "PC stress test completed"))
            val ruLiveOff = buildLiveStatusNotificationContent("PC-1", ConnectionState.OFFLINE, null, null, ru)
            assertEquals("PC-1 · Нет связи с ПК", ruLiveOff.title)
            val ruLiveConn = buildLiveStatusNotificationContent("PC-1", ConnectionState.ONLINE, 10L, StatusResponse(ok = true), ru)
            assertEquals("PC-1 · Подключено (10ms)", ruLiveConn.title)
            assertTrue("Expected Russian body, got: ${ruLiveConn.body}", ruLiveConn.body.contains("ОЗУ") && ruLiveConn.body.contains("Ожидание"))
            assertEquals("Пакетно", ru.l("批量操作", "Batch"))
            assertEquals("Пакетные действия", ru.l("批量操作", "Batch Actions"))
            assertEquals("一括操作", ja.l("批量操作", "Batch"))
            assertEquals("批次操作", tw.l("批量操作", "Batch"))
            assertEquals(
                "サーバー「Node-2」はオフラインのためコマンドを送信できません",
                ja.l("服务器「Node-2」未在线，无法发送指令", "Server “Node-2” is offline; cannot send command"),
            )
            assertEquals(
                "Сервер «Node-2» не в сети; отправка команды невозможна",
                ru.l("服务器「Node-2」未在线，无法发送指令", "Server “Node-2” is offline; cannot send command"),
            )
            assertEquals(
                "2 台のオンラインサーバーを選択中",
                ja.l("已选择 2 台在线服务器", "2 online server(s) selected"),
            )

            // Korean
            val ko = AppStrings(isZh = true, i18nPack = mgr.getPlugin("korean")!!.i18nData)
            assertEquals("PC에 연결되지 않음", ko.pcNotConnectedShort())
            assertEquals("알림", ko.l("通知提醒", "Notifications"))
            assertEquals("실시간 상시 상태 알림", ko.l("实时状态常驻通知", "Live Status Notification"))
            assertEquals("PC 테스트 완료", ko.l("电脑压测已完成", "PC stress test completed"))
            val koLiveOff = buildLiveStatusNotificationContent("PC-1", ConnectionState.OFFLINE, null, null, ko)
            assertEquals("PC-1 · PC에 연결되지 않음", koLiveOff.title)
            val koLiveConn = buildLiveStatusNotificationContent("PC-1", ConnectionState.ONLINE, 10L, StatusResponse(ok = true), ko)
            assertEquals("PC-1 · 연결됨 (10ms)", koLiveConn.title)
            assertTrue("Expected Korean body, got: ${koLiveConn.body}", koLiveConn.body.contains("메모리") && koLiveConn.body.contains("대기 중"))
            assertEquals("일괄 작업", ko.l("批量操作", "Batch"))
            assertEquals(
                "서버 'Node-2'은(는) 오프라인 상태이므로 명령을 보낼 수 없습니다",
                ko.l("服务器「Node-2」未在线，无法发送指令", "Server “Node-2” is offline; cannot send command"),
            )
            assertEquals(
                "2개 온라인 서버 선택됨",
                ko.l("已选择 2 台在线服务器", "2 online server(s) selected"),
            )
            assertEquals(
                "2 онлайн-серв. выбрано",
                ru.l("已选择 2 台在线服务器", "2 online server(s) selected"),
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun partitionAgentsByOnline_separatesOfflineAndOnlineServersCleanly() {
        val agents = listOf(
            AgentItem(agentId = "srv-1", name = "Node-1", online = true),
            AgentItem(agentId = "srv-2", name = "Node-2", online = false),
            AgentItem(agentId = "srv-3", name = "Node-3", online = false),
        )

        val onlyOffline = partitionAgentsByOnline(listOf("srv-2"), agents)
        assertTrue(onlyOffline.onlineIds.isEmpty())
        assertEquals(listOf("srv-2"), onlyOffline.offlineAgents.map { it.agentId })

        val mixed = partitionAgentsByOnline(listOf("srv-1", "srv-2", "srv-3", "srv-1"), agents)
        assertEquals(listOf("srv-1"), mixed.onlineIds)
        assertEquals(listOf("srv-2", "srv-3"), mixed.offlineAgents.map { it.agentId })
    }
}
