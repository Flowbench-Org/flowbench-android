package com.flowbench.companion.notifications

import com.flowbench.companion.data.StatusResponse
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.ui.i18n.AppStrings
import com.flowbench.companion.viewmodel.ConnectionState
import kotlin.math.roundToInt

data class NotificationPreferences(
    val enabled: Boolean = true,
    val liveStatusEnabled: Boolean = true,
    val taskAlertsEnabled: Boolean = true,
    val connectionAlertsEnabled: Boolean = true,
)

enum class NotificationDestination(val key: String) {
    OVERVIEW("overview"),
    TASKS("tasks"),
    SERVERS("servers"),
    UPDATES("updates");

    companion object {
        fun fromKey(raw: String?): NotificationDestination? =
            entries.firstOrNull { it.key == raw }
    }
}

enum class CompanionAlertKind {
    PC_DISCONNECTED,
    PC_RECONNECTED,
    DEVICE_REVOKED,
    STRESS_STARTED,
    STRESS_PAUSED,
    STRESS_COMPLETED,
    STRESS_ERROR,
    SERVERS_STARTED,
    SERVERS_COMPLETED,
    SERVER_AGENT_OFFLINE,
    COLLAB_STARTED,
    COLLAB_ENDED,
    UPDATE_AVAILABLE,
}

data class CompanionAlert(
    val notificationId: Int,
    val kind: CompanionAlertKind,
    val title: String,
    val body: String,
    val destination: NotificationDestination,
)

data class LiveStatusNotificationContent(
    val title: String,
    val body: String,
    val progressPercent: Int? = null,
    val destination: NotificationDestination = NotificationDestination.OVERVIEW,
)

object CompanionNotificationIds {
    const val LIVE_STATUS = 1001
    const val ALERT_CONNECTION = 2001
    const val ALERT_STRESS = 2002
    const val ALERT_SERVERS = 2003
    const val ALERT_SERVER_OFFLINE = 2004
    const val ALERT_COLLAB = 2005
    const val ALERT_UPDATE = 2006
    const val ALERT_TEST = 2007
}

fun buildLiveStatusNotificationContent(
    pcName: String,
    connectionState: ConnectionState,
    latencyMs: Long?,
    status: StatusResponse?,
    strings: AppStrings,
): LiveStatusNotificationContent {
    val label = pcName.ifBlank { "FlowBench PC" }
    return when (connectionState) {
        ConnectionState.REVOKED -> LiveStatusNotificationContent(
            title = strings.l("$label · 设备配对已失效", "$label · Device pairing revoked"),
            body = strings.l("请打开应用重新扫码配对", "Open the app to scan the QR code again"),
            destination = NotificationDestination.OVERVIEW,
        )

        ConnectionState.OFFLINE -> LiveStatusNotificationContent(
            title = strings.l("$label · 未连接到电脑", "$label · Not connected to PC"),
            body = strings.l(
                "请检查电脑端 FlowBench 是否运行及网络连接",
                "Check that FlowBench is running on your PC and your network",
            ),
            destination = NotificationDestination.OVERVIEW,
        )

        ConnectionState.CONNECTING -> LiveStatusNotificationContent(
            title = strings.l("$label · 正在连接电脑…", "$label · Connecting to PC…"),
            body = strings.l("正在同步电脑与服务器状态", "Syncing PC and server status"),
            destination = NotificationDestination.OVERVIEW,
        )

        ConnectionState.ONLINE -> {
            val stress = status?.stress
            val sys = status?.system
            val agents = status?.agents
            val collab = status?.collab
            val cpuStr = String.format("%.0f%%", (sys?.cpuPercent ?: 0.0).coerceIn(0.0, 100.0))
            val memStr = String.format("%.0f%%", (sys?.memoryPercent ?: 0.0).coerceIn(0.0, 100.0))

            when {
                stress != null && stress.running -> {
                    val pct = (stress.progress * 100.0).roundToInt().coerceIn(0, 100)
                    val qpsStr = String.format("%.1f", stress.qps)
                    val title = if (stress.paused) {
                        strings.l("$label · 压测已暂停 $pct%", "$label · Stress test paused $pct%")
                    } else {
                        strings.l("$label · 压测运行中 $pct%", "$label · Stress test running $pct%")
                    }
                    val body = strings.l(
                        "QPS $qpsStr · 成功 ${stress.success} / 失败 ${stress.fail} · CPU $cpuStr",
                        "QPS $qpsStr · OK ${stress.success} / Fail ${stress.fail} · CPU $cpuStr",
                    )
                    LiveStatusNotificationContent(
                        title = title,
                        body = body,
                        progressPercent = pct,
                        destination = NotificationDestination.TASKS,
                    )
                }

                agents != null && agents.runningCount > 0 -> {
                    val pct = (agents.progress * 100.0).roundToInt().coerceIn(0, 100)
                    val qpsStr = String.format("%.1f", agents.totalQps)
                    val txStr = formatBytes(agents.totalTx)
                    val totalAgents = agents.items.size.coerceAtLeast(agents.onlineCount)
                    LiveStatusNotificationContent(
                        title = strings.l(
                            "$label · ${agents.runningCount} 台服务器运行中 $pct%",
                            "$label · ${agents.runningCount} server(s) running $pct%",
                        ),
                        body = strings.l(
                            "合计 QPS $qpsStr · 在线 ${agents.onlineCount}/$totalAgents · 发送 $txStr",
                            "Total QPS $qpsStr · Online ${agents.onlineCount}/$totalAgents · Sent $txStr",
                        ),
                        progressPercent = pct,
                        destination = NotificationDestination.SERVERS,
                    )
                }

                collab != null && collab.active -> {
                    val qpsStr = String.format("%.1f", collab.qps)
                    LiveStatusNotificationContent(
                        title = strings.l(
                            "$label · 协同测试进行中 (${collab.nodeCount})",
                            "$label · Collab active (${collab.nodeCount})",
                        ),
                        body = strings.l(
                            "协同 QPS $qpsStr · CPU $cpuStr · 内存 $memStr",
                            "Collab QPS $qpsStr · CPU $cpuStr · RAM $memStr",
                        ),
                        destination = NotificationDestination.TASKS,
                    )
                }

                else -> {
                    val title = if (latencyMs != null) {
                        strings.l("$label · 已连接 (${latencyMs}ms)", "$label · Connected (${latencyMs}ms)")
                    } else {
                        strings.l("$label · 已连接", "$label · Connected")
                    }
                    val body = if (agents != null && agents.configured && agents.items.isNotEmpty()) {
                        strings.l(
                            "CPU $cpuStr · 内存 $memStr · 在线服务器 ${agents.onlineCount}/${agents.items.size}",
                            "CPU $cpuStr · RAM $memStr · Servers ${agents.onlineCount}/${agents.items.size}",
                        )
                    } else {
                        strings.l(
                            "CPU $cpuStr · 内存 $memStr · 空闲",
                            "CPU $cpuStr · RAM $memStr · Idle",
                        )
                    }
                    LiveStatusNotificationContent(
                        title = title,
                        body = body,
                        destination = NotificationDestination.OVERVIEW,
                    )
                }
            }
        }
    }
}

/**
 * Pure state-transition tracker that inspects consecutive PC telemetry snapshots and emits
 * localized user-facing status alerts without duplicate spam.
 */
class NotificationStateTracker {
    private var lastConnectionState: ConnectionState? = null
    private var lastStatus: StatusResponse? = null

    fun reset() {
        lastConnectionState = null
        lastStatus = null
    }

    fun onConnectionChanged(
        pcName: String,
        newState: ConnectionState,
        latencyMs: Long?,
        prefs: NotificationPreferences,
        strings: AppStrings,
    ): List<CompanionAlert> {
        val prev = lastConnectionState
        lastConnectionState = newState
        if (!prefs.enabled || !prefs.connectionAlertsEnabled) {
            return emptyList()
        }
        val label = pcName.ifBlank { "FlowBench PC" }
        val alerts = mutableListOf<CompanionAlert>()

        when {
            newState == ConnectionState.REVOKED && prev != ConnectionState.REVOKED -> {
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_CONNECTION,
                        kind = CompanionAlertKind.DEVICE_REVOKED,
                        title = strings.l("设备配对已失效", "Device pairing revoked"),
                        body = strings.l(
                            "「$label」已移除本机授权，请重新扫码配对。",
                            "“$label” revoked this device. Scan the QR code to pair again.",
                        ),
                        destination = NotificationDestination.OVERVIEW,
                    )
                )
            }

            newState == ConnectionState.OFFLINE && prev == ConnectionState.ONLINE -> {
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_CONNECTION,
                        kind = CompanionAlertKind.PC_DISCONNECTED,
                        title = strings.l("未连接到电脑", "Not connected to PC"),
                        body = strings.l(
                            "与「$label」的连接已断开，请检查电脑端 FlowBench 及网络。",
                            "Lost connection to “$label”. Check FlowBench Desktop and your network.",
                        ),
                        destination = NotificationDestination.OVERVIEW,
                    )
                )
            }

            newState == ConnectionState.ONLINE && prev == ConnectionState.OFFLINE -> {
                val body = if (latencyMs != null) {
                    strings.l(
                        "已恢复连接「$label」（延迟 ${latencyMs} ms）",
                        "Connection to “$label” restored (${latencyMs} ms latency)",
                    )
                } else {
                    strings.l("已恢复连接「$label」", "Connection to “$label” restored")
                }
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_CONNECTION,
                        kind = CompanionAlertKind.PC_RECONNECTED,
                        title = strings.l("已重新连接电脑", "Reconnected to PC"),
                        body = body,
                        destination = NotificationDestination.OVERVIEW,
                    )
                )
            }
        }
        return alerts
    }

    fun onStatusUpdated(
        pcName: String,
        status: StatusResponse,
        appInForeground: Boolean,
        prefs: NotificationPreferences,
        strings: AppStrings,
    ): List<CompanionAlert> {
        val prev = lastStatus
        lastStatus = status
        if (prev == null || !prefs.enabled || !prefs.taskAlertsEnabled) {
            return emptyList()
        }

        val label = status.pc.hostname.ifBlank { pcName }.ifBlank { "FlowBench PC" }
        val alerts = mutableListOf<CompanionAlert>()

        // 1. Local PC stress test transitions
        val prevStress = prev.stress
        val currStress = status.stress
        val prevStressState = prevStress.state.lowercase()
        val currStressState = currStress.state.lowercase()

        val wasStressActive = prevStress.running || prevStressState in setOf("running", "starting", "stopping")
        val stressCompleted = wasStressActive && (
            currStressState == "completed" ||
                (!currStress.running && currStressState != "error" && (currStress.total > 0L || currStress.lastReport != null))
            )

        when {
            currStressState == "error" && prevStressState != "error" -> {
                val errText = if (currStress.lastError.isNotBlank()) {
                    strings.errorCodeLabel(currStress.lastError)
                } else {
                    strings.l("任务执行异常", "Task execution error")
                }
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_STRESS,
                        kind = CompanionAlertKind.STRESS_ERROR,
                        title = strings.l("电脑压测出错", "PC stress test error"),
                        body = "$label · $errText",
                        destination = NotificationDestination.TASKS,
                    )
                )
            }

            currStress.lastError.isNotBlank() && currStress.lastError != prevStress.lastError -> {
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_STRESS,
                        kind = CompanionAlertKind.STRESS_ERROR,
                        title = strings.l("电脑压测出错", "PC stress test error"),
                        body = "$label · ${strings.errorCodeLabel(currStress.lastError)}",
                        destination = NotificationDestination.TASKS,
                    )
                )
            }

            stressCompleted -> {
                val report = currStress.lastReport
                val total = if (currStress.total > 0L) currStress.total else (report?.total ?: prevStress.total)
                val success = if (currStress.total > 0L) currStress.success else (report?.success ?: prevStress.success)
                val fail = if (currStress.total > 0L) currStress.fail else (report?.fail ?: prevStress.fail)
                val txBytes = when {
                    currStress.bytesTx > 0L -> currStress.bytesTx
                    (report?.bytesTx ?: 0L) > 0L -> report!!.bytesTx
                    else -> prevStress.bytesTx
                }
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_STRESS,
                        kind = CompanionAlertKind.STRESS_COMPLETED,
                        title = strings.l("电脑压测已完成", "PC stress test completed"),
                        body = strings.l(
                            "$label · 总请求 $total · 成功 $success · 失败 $fail · 发送 ${formatBytes(txBytes)}",
                            "$label · Total $total · OK $success · Fail $fail · Sent ${formatBytes(txBytes)}",
                        ),
                        destination = NotificationDestination.TASKS,
                    )
                )
            }

            !appInForeground && !prevStress.running && currStress.running && !currStress.paused -> {
                val targetSummary = currStress.plan.targets.firstOrNull().orEmpty()
                val detail = if (targetSummary.isNotBlank()) {
                    "$label · ${currStress.plan.protocol} · $targetSummary"
                } else {
                    "$label · ${currStress.plan.protocol}"
                }
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_STRESS,
                        kind = CompanionAlertKind.STRESS_STARTED,
                        title = strings.l("电脑压测已开始", "PC stress test started"),
                        body = detail,
                        destination = NotificationDestination.TASKS,
                    )
                )
            }

            !appInForeground && prevStress.running && !prevStress.paused && currStress.running && currStress.paused -> {
                val pct = (currStress.progress * 100.0).roundToInt().coerceIn(0, 100)
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_STRESS,
                        kind = CompanionAlertKind.STRESS_PAUSED,
                        title = strings.l("电脑压测已暂停", "PC stress test paused"),
                        body = strings.l(
                            "$label · 进度 $pct% · 已发送 ${currStress.total} 次请求",
                            "$label · $pct% · ${currStress.total} requests sent",
                        ),
                        destination = NotificationDestination.TASKS,
                    )
                )
            }
        }

        // 2. Server agent batch transitions
        val prevAgents = prev.agents
        val currAgents = status.agents
        if (currAgents.configured && currAgents.connection != "error") {
            if (prevAgents.runningCount > 0 && currAgents.runningCount == 0) {
                val totalReq = currAgents.totalRequests.takeIf { it > 0L }
                    ?: currAgents.items.sumOf { it.job.total }.takeIf { it > 0L }
                    ?: prevAgents.totalRequests
                val totalOk = currAgents.totalSuccess.takeIf { it > 0L }
                    ?: currAgents.items.sumOf { it.job.success }.takeIf { it > 0L }
                    ?: prevAgents.totalSuccess
                val totalFail = currAgents.totalFail.takeIf { it > 0L }
                    ?: currAgents.items.sumOf { it.job.fail }.takeIf { it > 0L }
                    ?: prevAgents.totalFail
                val totalTx = currAgents.totalTx.takeIf { it > 0L }
                    ?: currAgents.items.sumOf { it.job.bytesTx }.takeIf { it > 0L }
                    ?: prevAgents.totalTx
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_SERVERS,
                        kind = CompanionAlertKind.SERVERS_COMPLETED,
                        title = strings.l("服务器任务已完成", "Server tasks completed"),
                        body = strings.l(
                            "总请求 $totalReq · 成功 $totalOk · 失败 $totalFail · 发送 ${formatBytes(totalTx)}",
                            "Total $totalReq · OK $totalOk · Fail $totalFail · Sent ${formatBytes(totalTx)}",
                        ),
                        destination = NotificationDestination.SERVERS,
                    )
                )
            } else if (!appInForeground && prevAgents.runningCount == 0 && currAgents.runningCount > 0) {
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_SERVERS,
                        kind = CompanionAlertKind.SERVERS_STARTED,
                        title = strings.l("服务器任务已开始", "Server tasks started"),
                        body = strings.l(
                            "${currAgents.runningCount} 台服务器正在运行压测任务",
                            "${currAgents.runningCount} server(s) running stress tasks",
                        ),
                        destination = NotificationDestination.SERVERS,
                    )
                )
            }

            if (prevAgents.onlineCount > currAgents.onlineCount && currAgents.items.isNotEmpty()) {
                alerts.add(
                    CompanionAlert(
                        notificationId = CompanionNotificationIds.ALERT_SERVER_OFFLINE,
                        kind = CompanionAlertKind.SERVER_AGENT_OFFLINE,
                        title = strings.l("服务器节点离线", "Server agent went offline"),
                        body = strings.l(
                            "当前在线 ${currAgents.onlineCount}/${currAgents.items.size} 台服务器节点",
                            "${currAgents.onlineCount}/${currAgents.items.size} server agent(s) online",
                        ),
                        destination = NotificationDestination.SERVERS,
                    )
                )
            }
        }

        // 3. Collaborative session transitions
        val prevCollab = prev.collab
        val currCollab = status.collab
        if (!appInForeground && !prevCollab.active && currCollab.active) {
            val body = if (currCollab.inviteCode.isNotBlank()) {
                strings.l(
                    "邀请码 ${currCollab.inviteCode} · 当前 ${currCollab.nodeCount} 个节点",
                    "Invite ${currCollab.inviteCode} · ${currCollab.nodeCount} node(s)",
                )
            } else {
                strings.l(
                    "当前 ${currCollab.nodeCount} 个协同节点在线",
                    "${currCollab.nodeCount} collab node(s) online",
                )
            }
            alerts.add(
                CompanionAlert(
                    notificationId = CompanionNotificationIds.ALERT_COLLAB,
                    kind = CompanionAlertKind.COLLAB_STARTED,
                    title = strings.l("协同测试已开启", "Collab session started"),
                    body = body,
                    destination = NotificationDestination.TASKS,
                )
            )
        } else if (prevCollab.active && !currCollab.active) {
            alerts.add(
                CompanionAlert(
                    notificationId = CompanionNotificationIds.ALERT_COLLAB,
                    kind = CompanionAlertKind.COLLAB_ENDED,
                    title = strings.l("协同测试已结束", "Collab session ended"),
                    body = strings.l(
                        "累计请求 ${prevCollab.total} · 成功 ${prevCollab.success} · 失败 ${prevCollab.fail}",
                        "Total ${prevCollab.total} · OK ${prevCollab.success} · Fail ${prevCollab.fail}",
                    ),
                    destination = NotificationDestination.TASKS,
                )
            )
        }

        return alerts
    }
}
