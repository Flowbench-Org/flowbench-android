package com.flowbench.companion.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Returns true when [exc] indicates the phone could not reach the paired PC over LAN / Tailscale
 * (as opposed to an application-level HTTP API error returned by a reachable PC).
 */
fun isPcConnectionException(exc: Throwable?): Boolean {
    var cur: Throwable? = exc
    var depth = 0
    while (cur != null && depth < 8) {
        if (cur is CompanionApiException) return false
        if (cur is ConnectException ||
            cur is SocketTimeoutException ||
            cur is UnknownHostException ||
            cur is NoRouteToHostException ||
            cur is SocketException ||
            cur is IOException
        ) {
            return true
        }
        val msg = cur.message?.lowercase().orEmpty()
        if (msg.contains("failed to connect") ||
            msg.contains("connection refused") ||
            msg.contains("econnrefused") ||
            msg.contains("enetunreach") ||
            msg.contains("ehostunreach") ||
            msg.contains("network is unreachable") ||
            msg.contains("no route to host") ||
            msg.contains("timed out") ||
            msg.contains("timeout") ||
            msg.contains("connection reset") ||
            msg.contains("socket closed") ||
            msg.contains("unexpected end of stream") ||
            msg.contains("broken pipe")
        ) {
            return true
        }
        cur = cur.cause
        depth++
    }
    return false
}

data class ProbeResult(
    val host: CandidateHost,
    val port: Int,
    val latencyMs: Long,
    val ping: PingResponse,
)

class CompanionApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(8000, TimeUnit.MILLISECONDS)
        .writeTimeout(5000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build(),
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(host: String, port: Int): String {
        val clean = host.trim().trim('[', ']')
        val formatted = if (clean.contains(":")) "[$clean]" else clean
        return "http://$formatted:$port"
    }

    suspend fun ping(host: String, port: Int): Pair<PingResponse, Long> = withContext(Dispatchers.IO) {
        val t0 = System.nanoTime()
        val req = Request.Builder()
            .url("${baseUrl(host, port)}/api/v1/ping")
            .header("Accept", "application/json")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            val latencyMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            if (!resp.isSuccessful) {
                throw parseError(resp.code, raw)
            }
            val parsed = CompanionJson.decodeFromString<PingResponse>(raw)
            if (!parsed.ok || !parsed.app.equals("flowbench", ignoreCase = true)) {
                throw CompanionApiException(resp.code, "not_flowbench", "Target is not a FlowBench PC")
            }
            parsed to latencyMs
        }
    }

    /**
     * Probes all candidate LAN / Tailscale addresses and returns the highest-priority
     * reachable host (preserving preferred host ordering when reachable).
     */
    suspend fun probeBestHost(hosts: List<CandidateHost>, port: Int): ProbeResult? = coroutineScope {
        if (hosts.isEmpty()) return@coroutineScope null
        val checks = hosts.mapIndexed { idx, candidate ->
            async(Dispatchers.IO) {
                try {
                    val (pingResp, latency) = ping(candidate.ip, port)
                    idx to ProbeResult(candidate, port, latency, pingResp)
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()

        checks.minByOrNull { it.first }?.second
    }

    suspend fun pair(
        host: String,
        port: Int,
        code: String,
        deviceId: String,
        deviceName: String,
        deviceModel: String,
        appVersion: String,
    ): PairResponse = withContext(Dispatchers.IO) {
        val payload = PairRequest(
            code = code.trim(),
            deviceId = deviceId,
            deviceName = deviceName,
            deviceModel = deviceModel,
            appVersion = appVersion,
        )
        val rawBody = CompanionJson.encodeToString(payload)
        val req = Request.Builder()
            .url("${baseUrl(host, port)}/api/v1/pair")
            .header("Accept", "application/json")
            .post(rawBody.toRequestBody(jsonMediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw parseError(resp.code, raw)
            }
            CompanionJson.decodeFromString<PairResponse>(raw)
        }
    }

    suspend fun getStatus(pc: PairedComputer): Pair<StatusResponse, Long> = withContext(Dispatchers.IO) {
        val t0 = System.nanoTime()
        val raw = executeAuthed(pc, "GET", "/api/v1/status", null)
        val latencyMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
        CompanionJson.decodeFromString<StatusResponse>(raw) to latencyMs
    }

    suspend fun getMonitor(pc: PairedComputer, source: String, window: Int): MonitorResponse =
        withContext(Dispatchers.IO) {
            val encSrc = URLEncoder.encode(source, "UTF-8")
            val raw = executeAuthed(pc, "GET", "/api/v1/monitor?source=$encSrc&window=$window", null)
            CompanionJson.decodeFromString<MonitorResponse>(raw)
        }

    suspend fun getLogs(pc: PairedComputer, limit: Int = 80): LogsResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "GET", "/api/v1/logs?limit=$limit", null)
        CompanionJson.decodeFromString<LogsResponse>(raw)
    }

    suspend fun startStress(pc: PairedComputer, confirmHighRate: Boolean = false): SimpleActionResponse =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("confirm_high_rate", JsonPrimitive(confirmHighRate))
            }.toString()
            val raw = executeAuthed(pc, "POST", "/api/v1/stress/start", body)
            CompanionJson.decodeFromString<SimpleActionResponse>(raw)
        }

    suspend fun pauseStress(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/stress/pause", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun resumeStress(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/stress/resume", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun stopStress(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/stress/stop", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun refreshAgents(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/agents/refresh", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun startAgents(
        pc: PairedComputer,
        agentIds: List<String>,
        confirmHighRate: Boolean = false,
        fitToLimits: Boolean = true,
    ): SimpleActionResponse = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("agent_ids", JsonArray(agentIds.map { JsonPrimitive(it) }))
            put("confirm_high_rate", JsonPrimitive(confirmHighRate))
            put("fit_to_limits", JsonPrimitive(fitToLimits))
        }.toString()
        val raw = executeAuthed(pc, "POST", "/api/v1/agents/start", body)
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun commandAgents(
        pc: PairedComputer,
        command: String,
        agentIds: List<String>,
    ): SimpleActionResponse = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("agent_ids", JsonArray(agentIds.map { JsonPrimitive(it) }))
        }.toString()
        val raw = executeAuthed(pc, "POST", "/api/v1/agents/$command", body)
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun hostCollab(
        pc: PairedComputer,
        mode: String = "relay",
        maxNodes: Int = 8,
    ): SimpleActionResponse = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("mode", JsonPrimitive(mode))
            put("max_nodes", JsonPrimitive(maxNodes))
        }.toString()
        val raw = executeAuthed(pc, "POST", "/api/v1/collab/host", body)
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun startCollab(
        pc: PairedComputer,
        confirmHighRate: Boolean = false,
    ): SimpleActionResponse = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("confirm_high_rate", JsonPrimitive(confirmHighRate))
        }.toString()
        val raw = executeAuthed(pc, "POST", "/api/v1/collab/start", body)
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun stopCollab(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/collab/stop", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun closeCollab(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/collab/close", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun showDesktopWindow(pc: PairedComputer): SimpleActionResponse = withContext(Dispatchers.IO) {
        val raw = executeAuthed(pc, "POST", "/api/v1/gui/show", "{}")
        CompanionJson.decodeFromString<SimpleActionResponse>(raw)
    }

    suspend fun navigateDesktop(pc: PairedComputer, page: String): SimpleActionResponse =
        withContext(Dispatchers.IO) {
            val body = JsonObject(mapOf("page" to JsonPrimitive(page))).toString()
            val raw = executeAuthed(pc, "POST", "/api/v1/gui/navigate", body)
            CompanionJson.decodeFromString<SimpleActionResponse>(raw)
        }

    suspend fun shutdownPc(pc: PairedComputer, delaySeconds: Int = 10): SimpleActionResponse =
        withContext(Dispatchers.IO) {
            val body = buildJsonObject {
                put("delay_seconds", JsonPrimitive(delaySeconds))
            }.toString()
            val raw = executeAuthed(pc, "POST", "/api/v1/system/shutdown", body)
            CompanionJson.decodeFromString<SimpleActionResponse>(raw)
        }

    suspend fun cancelShutdownPc(pc: PairedComputer): SimpleActionResponse =
        withContext(Dispatchers.IO) {
            val raw = executeAuthed(pc, "POST", "/api/v1/system/cancel-shutdown", "{}")
            CompanionJson.decodeFromString<SimpleActionResponse>(raw)
        }

    suspend fun unpair(pc: PairedComputer) = withContext(Dispatchers.IO) {
        try {
            executeAuthed(pc, "POST", "/api/v1/unpair", "{}")
        } catch (_: Exception) {
            // Even if PC is currently offline, allow local unpair cleanly.
        }
    }

    private fun executeAuthed(pc: PairedComputer, method: String, path: String, jsonBody: String?): String {
        val builder = Request.Builder()
            .url("${baseUrl(pc.activeHost, pc.port)}$path")
            .header("Accept", "application/json")
            .header("Authorization", "Bearer ${pc.token}")
        if (method == "POST") {
            builder.post((jsonBody ?: "{}").toRequestBody(jsonMediaType))
        } else {
            builder.get()
        }
        client.newCall(builder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw parseError(resp.code, raw)
            }
            return raw
        }
    }

    private fun parseError(httpStatus: Int, raw: String): CompanionApiException {
        return try {
            val err = CompanionJson.decodeFromString<ApiErrorBody>(raw)
            CompanionApiException(
                httpStatus = httpStatus,
                code = err.code.ifBlank { "http_$httpStatus" },
                message = err.error.ifBlank { "HTTP $httpStatus" },
                rate = err.rate,
                targets = if (err.targets.isNotEmpty()) err.targets else err.unauthorizedTargets,
                nodeCount = err.nodeCount,
            )
        } catch (_: Exception) {
            CompanionApiException(httpStatus, "http_$httpStatus", "HTTP $httpStatus")
        }
    }
}
