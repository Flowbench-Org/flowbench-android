package com.flowbench.companion.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToInt

val CompanionJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    encodeDefaults = true
}

@Serializable
data class CandidateHost(
    val ip: String,
    val kind: String = "lan",
    val label: String = "",
)

@Serializable
data class PairingQrPayload(
    val app: String = "",
    val v: Int = 1,
    val name: String = "",
    val port: Int = 18765,
    val hosts: List<CandidateHost> = emptyList(),
    val code: String = "",
    val exp: Long = 0L,
)

@Serializable
data class PairedComputer(
    val id: String,
    val pcName: String,
    val activeHost: String,
    val activeHostKind: String = "lan",
    val port: Int = 18765,
    val candidateHosts: List<CandidateHost> = emptyList(),
    val token: String,
    val deviceId: String,
    val appVersion: String = "",
    val pairedAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class PingResponse(
    val ok: Boolean = false,
    val app: String = "",
    @SerialName("protocol_version") val protocolVersion: Int = 1,
    @SerialName("pc_name") val pcName: String = "",
    val platform: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("pairing_active") val pairingActive: Boolean = false,
    @SerialName("allow_control") val allowControl: Boolean = true,
    @SerialName("allow_power") val allowPower: Boolean = true,
)

@Serializable
data class PairRequest(
    val code: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String,
    @SerialName("device_model") val deviceModel: String,
    @SerialName("app_version") val appVersion: String,
)

@Serializable
data class PairResponse(
    val ok: Boolean = false,
    val token: String = "",
    @SerialName("device_id") val deviceId: String = "",
    @SerialName("pc_name") val pcName: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("allow_control") val allowControl: Boolean = true,
    val code: String = "",
    val error: String = "",
)

@Serializable
data class ApiErrorBody(
    val ok: Boolean = false,
    val code: String = "",
    val error: String = "",
    val rate: Double? = null,
    @SerialName("node_count") val nodeCount: Int? = null,
    val targets: List<String> = emptyList(),
    @SerialName("unauthorized_targets") val unauthorizedTargets: List<String> = emptyList(),
)

@Serializable
data class PcInfo(
    val hostname: String = "",
    val platform: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("active_page") val activePage: String = "",
    @SerialName("allow_control") val allowControl: Boolean = true,
    @SerialName("allow_power") val allowPower: Boolean = true,
    @SerialName("engine_mode") val engineMode: String = "auto",
    @SerialName("paired_devices_count") val pairedDevicesCount: Int = 0,
)

@Serializable
data class SystemSample(
    val timestamp: String = "",
    @SerialName("cpu_percent") val cpuPercent: Double = 0.0,
    @SerialName("memory_percent") val memoryPercent: Double = 0.0,
    @SerialName("memory_used_gb") val memoryUsedGb: Double = 0.0,
    @SerialName("memory_total_gb") val memoryTotalGb: Double = 0.0,
    @SerialName("download_kbs") val downloadKbs: Double = 0.0,
    @SerialName("upload_kbs") val uploadKbs: Double = 0.0,
    @SerialName("tcp_connections") val tcpConnections: Int = -1,
    @SerialName("process_count") val processCount: Int = -1,
)

@Serializable
data class TargetLiveStat(
    val host: String = "",
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val qps: Double = 0.0,
    @SerialName("avg_ms") val avgMs: Double = 0.0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
)

@Serializable
data class StressPlanInfo(
    val targets: List<String> = emptyList(),
    val protocol: String = "HTTP",
    val port: Int = 80,
    val threads: Int = 8,
    val rate: Int = 100,
    @SerialName("duration_seconds") val durationSeconds: Int = 30,
    @SerialName("authorized_count") val authorizedCount: Int = 0,
    @SerialName("total_count") val totalCount: Int = 0,
    @SerialName("all_authorized") val allAuthorized: Boolean = false,
)

@Serializable
data class StressReportTarget(
    val target: String = "",
    val protocol: String = "",
    val duration: Double = 0.0,
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val avg: Double = 0.0,
    val p50: Double = 0.0,
    val p90: Double = 0.0,
    val p99: Double = 0.0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
    @SerialName("rate_limit") val rateLimit: Double = 0.0,
    val errors: Map<String, Long> = emptyMap(),
)

@Serializable
data class StressReport(
    val target: String = "",
    val protocol: String = "",
    val duration: Double = 0.0,
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val avg: Double = 0.0,
    val p50: Double = 0.0,
    val p90: Double = 0.0,
    val p99: Double = 0.0,
    @SerialName("traffic_mb") val trafficMb: Double = 0.0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
    @SerialName("rate_limit") val rateLimit: Double = 0.0,
    val errors: Map<String, Long> = emptyMap(),
    val targets: List<StressReportTarget> = emptyList(),
)

@Serializable
data class StressStatus(
    val state: String = "idle",
    val running: Boolean = false,
    val paused: Boolean = false,
    val progress: Double = 0.0,
    @SerialName("elapsed_seconds") val elapsedSeconds: Double = 0.0,
    @SerialName("duration_seconds") val durationSeconds: Double = 0.0,
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val qps: Double = 0.0,
    @SerialName("avg_ms") val avgMs: Double = 0.0,
    @SerialName("active_threads") val activeThreads: Int = 0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
    @SerialName("last_error") val lastError: String = "",
    val targets: List<TargetLiveStat> = emptyList(),
    val plan: StressPlanInfo = StressPlanInfo(),
    @SerialName("last_report") val lastReport: StressReport? = null,
)

@Serializable
data class AgentLimitsInfo(
    @SerialName("max_rate") val maxRate: Double = 0.0,
    @SerialName("max_duration") val maxDuration: Int = 0,
    @SerialName("max_threads") val maxThreads: Int = 0,
    @SerialName("max_packet_size") val maxPacketSize: Int = 0,
    val protocols: List<String> = emptyList(),
)

@Serializable
data class AgentJobInfo(
    val state: String = "idle",
    @SerialName("job_id") val jobId: String = "",
    val target: String = "",
    val protocol: String = "",
    val progress: Double = 0.0,
    @SerialName("elapsed_seconds") val elapsedSeconds: Double = 0.0,
    @SerialName("duration_seconds") val durationSeconds: Double = 0.0,
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val qps: Double = 0.0,
    @SerialName("avg_ms") val avgMs: Double = 0.0,
    val active: Int = 0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
    val error: String = "",
)

@Serializable
data class AgentItem(
    @SerialName("agent_id") val agentId: String = "",
    val name: String = "",
    val os: String = "",
    val hostname: String = "",
    val platform: String = "",
    val online: Boolean = false,
    @SerialName("clock_skew") val clockSkew: Double? = null,
    val limits: AgentLimitsInfo? = null,
    val job: AgentJobInfo = AgentJobInfo(),
    @SerialName("metrics_status") val metricsStatus: String = "waiting",
    val metrics: SystemSample? = null,
)

@Serializable
data class AgentsStatus(
    val configured: Boolean = false,
    val connection: String = "unconfigured",
    @SerialName("connection_error") val connectionError: String = "",
    @SerialName("online_count") val onlineCount: Int = 0,
    @SerialName("running_count") val runningCount: Int = 0,
    @SerialName("paused_count") val pausedCount: Int = 0,
    @SerialName("total_qps") val totalQps: Double = 0.0,
    @SerialName("total_requests") val totalRequests: Long = 0L,
    @SerialName("total_success") val totalSuccess: Long = 0L,
    @SerialName("total_fail") val totalFail: Long = 0L,
    @SerialName("total_tx") val totalTx: Long = 0L,
    @SerialName("total_active") val totalActive: Int = 0,
    @SerialName("avg_ms") val avgMs: Double = 0.0,
    val progress: Double = 0.0,
    @SerialName("total_upload_kbs") val totalUploadKbs: Double = 0.0,
    @SerialName("total_download_kbs") val totalDownloadKbs: Double = 0.0,
    val items: List<AgentItem> = emptyList(),
)

@Serializable
data class CollabNodeItem(
    val name: String = "",
    val state: String = "waiting",
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val qps: Double = 0.0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
)

@Serializable
data class CollabStatus(
    val role: String = "idle",
    val active: Boolean = false,
    val mode: String = "relay",
    @SerialName("invite_code") val inviteCode: String = "",
    @SerialName("invite_remaining_seconds") val inviteRemainingSeconds: Int = -1,
    @SerialName("max_nodes") val maxNodes: Int = 0,
    @SerialName("relay_connected") val relayConnected: Boolean = false,
    @SerialName("relay_addr") val relayAddr: String = "",
    @SerialName("lan_address") val lanAddress: String = "",
    @SerialName("node_name") val nodeName: String = "",
    @SerialName("node_count") val nodeCount: Int = 0,
    val total: Long = 0L,
    val success: Long = 0L,
    val fail: Long = 0L,
    val qps: Double = 0.0,
    @SerialName("bytes_tx") val bytesTx: Long = 0L,
    val nodes: List<CollabNodeItem> = emptyList(),
    val logs: List<String> = emptyList(),
)

@Serializable
data class StatusResponse(
    val ok: Boolean = false,
    @SerialName("server_time") val serverTime: Double = 0.0,
    val pc: PcInfo = PcInfo(),
    val system: SystemSample = SystemSample(),
    val stress: StressStatus = StressStatus(),
    val agents: AgentsStatus = AgentsStatus(),
    val collab: CollabStatus = CollabStatus(),
)

@Serializable
data class MonitorSourceItem(
    val id: String = "",
    val name: String = "",
    val kind: String = "pc",
    val online: Boolean = true,
)

@Serializable
data class MonitorResponse(
    val ok: Boolean = false,
    val source: String = "",
    @SerialName("source_name") val sourceName: String = "",
    val status: String = "ok",
    val error: String = "",
    val window: Int = 60,
    val sources: List<MonitorSourceItem> = emptyList(),
    val latest: SystemSample? = null,
    val samples: List<SystemSample> = emptyList(),
)

@Serializable
data class LogsResponse(
    val ok: Boolean = false,
    val count: Int = 0,
    val lines: List<String> = emptyList(),
)

@Serializable
data class SimpleActionResponse(
    val ok: Boolean = false,
    val state: String = "",
    val command: String = "",
    val action: String = "",
    @SerialName("delay_seconds") val delaySeconds: Int = 0,
    @SerialName("invite_code") val inviteCode: String = "",
    val mode: String = "",
    val count: Int = 0,
    val results: List<BatchItemResult> = emptyList(),
)

@Serializable
data class BatchItemResult(
    @SerialName("agent_id") val agentId: String = "",
    val ok: Boolean = false,
    val error: String = "",
)

class CompanionApiException(
    val httpStatus: Int,
    val code: String,
    override val message: String,
    val rate: Double? = null,
    val targets: List<String> = emptyList(),
    val nodeCount: Int? = null,
) : Exception(message)

fun parsePairingQr(raw: String): PairingQrPayload? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("{")) return null
    return try {
        val parsed = CompanionJson.decodeFromString<PairingQrPayload>(trimmed)
        if (parsed.app.equals("flowbench", ignoreCase = true) && parsed.code.isNotBlank()) {
            parsed
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }
}

fun formatBytes(bytes: Long): String {
    var v = bytes.coerceAtLeast(0L).toDouble()
    val units = arrayOf("B", "KB", "MB", "GB", "TB", "PB")
    for (u in units) {
        if (v < 1024.0 || u == units.last()) {
            return if (u == "B") "${v.toLong()} B" else String.format("%.2f %s", v, u)
        }
        v /= 1024.0
    }
    return "${bytes} B"
}

fun formatSpeedKbs(kbs: Double): String {
    val safe = kbs.coerceAtLeast(0.0)
    return when {
        safe >= 1024.0 * 1024.0 -> String.format("%.2f GB/s", safe / (1024.0 * 1024.0))
        safe >= 1024.0 -> String.format("%.2f MB/s", safe / 1024.0)
        else -> String.format("%.1f KB/s", safe)
    }
}

fun formatDuration(seconds: Double, isZh: Boolean): String {
    val s = seconds.coerceAtLeast(0.0)
    return when {
        s < 60.0 -> if (isZh) String.format("%.0f 秒", s) else String.format("%.0fs", s)
        s < 3600.0 -> {
            val mins = (s / 60.0).toInt()
            val rem = (s % 60.0).roundToInt()
            if (isZh) "${mins}分${rem}秒" else "${mins}m ${rem}s"
        }
        else -> {
            val hrs = (s / 3600.0).toInt()
            val mins = ((s % 3600.0) / 60.0).toInt()
            if (isZh) "${hrs}时${mins}分" else "${hrs}h ${mins}m"
        }
    }
}

fun formatClockSkew(skew: Double?, isZh: Boolean): String? {
    if (skew == null || !skew.isFinite() || abs(skew) < 60.0) return null
    val mins = (abs(skew) / 60.0).roundToInt().coerceAtLeast(1)
    return if (skew > 0) {
        if (isZh) "服务器时钟快约 $mins 分钟" else "Clock ~$mins min ahead"
    } else {
        if (isZh) "服务器时钟慢约 $mins 分钟" else "Clock ~$mins min behind"
    }
}

fun matchesMonitorSourceQuery(
    source: MonitorSourceItem,
    query: String,
    agentMeta: AgentItem? = null,
): Boolean {
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return true
    val haystack = buildList {
        add(source.name)
        add(source.id)
        add(source.kind)
        if (source.kind == "pc") {
            add("pc")
            add("电脑")
            add("本机")
        } else {
            add("server")
            add("服务器")
        }
        add(if (source.online) "online 在线" else "offline 离线")
        if (agentMeta != null) {
            add(agentMeta.hostname)
            add(agentMeta.os)
            add(agentMeta.platform)
        }
    }.joinToString(" ").lowercase()
    return terms.all { it in haystack }
}

fun matchesAgentQuery(agent: AgentItem, query: String): Boolean {
    val terms = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return true
    val stateZh = when (agent.job.state.lowercase()) {
        "running", "starting" -> "运行中 启动中"
        "paused" -> "已暂停 暂停"
        "completed" -> "已完成 完成"
        "error" -> "错误 失败"
        "offline" -> "离线"
        else -> "空闲"
    }
    val haystack = listOf(
        agent.name,
        agent.agentId,
        agent.hostname,
        agent.os,
        agent.platform,
        if (agent.online) "online 在线" else "offline 离线",
        agent.job.state,
        stateZh,
        agent.job.target,
        agent.job.protocol,
    ).filter { it.isNotBlank() }.joinToString(" ").lowercase()
    return terms.all { it in haystack }
}

data class AgentCommandSelection(
    val onlineIds: List<String>,
    val offlineAgents: List<AgentItem>,
)

fun partitionAgentsByOnline(
    agentIds: List<String>,
    knownAgents: List<AgentItem>,
): AgentCommandSelection {
    val byId = knownAgents.associateBy { it.agentId }
    val onlineIds = mutableListOf<String>()
    val offlineAgents = mutableListOf<AgentItem>()
    for (id in agentIds.distinct()) {
        val item = byId[id]
        when {
            item == null || item.online -> onlineIds.add(id)
            else -> offlineAgents.add(item)
        }
    }
    return AgentCommandSelection(onlineIds = onlineIds, offlineAgents = offlineAgents)
}
