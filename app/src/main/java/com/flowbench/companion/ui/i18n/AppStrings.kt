package com.flowbench.companion.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.flowbench.companion.data.AppLanguage
import com.flowbench.companion.plugins.I18nPackData
import java.util.Locale

class AppStrings(
    val isZh: Boolean,
    val i18nPack: I18nPackData? = null,
) {
    fun l(zh: String, en: String): String {
        val pack = i18nPack
        if (pack != null && !pack.isEmpty) {
            return pack.translate(zh = zh, en = en, baseIsZh = isZh)
        }
        return if (isZh) zh else en
    }

    fun pcNotConnectedShort(): String = l("未连接到电脑", "Not connected to PC")

    fun pcNotConnectedMessage(): String = l(
        "未连接到电脑，请检查电脑端 FlowBench 是否运行及网络连接",
        "Not connected to PC. Check that FlowBench is running on your PC and your network connection.",
    )

    fun pcNotConnectedBannerBody(): String = l(
        "请确认电脑端 FlowBench 正在运行，且手机与电脑处于同一局域网或 Tailscale 网络。",
        "Make sure FlowBench is running on your PC and both devices share the same LAN or Tailscale network.",
    )

    fun hostKindLabel(kind: String): String = when (kind.lowercase()) {
        "tailscale" -> "Tailscale"
        "vpn" -> l("虚拟组网", "Virtual LAN")
        "lan" -> l("局域网", "LAN")
        "custom" -> l("手动", "Manual")
        else -> l("网络", "Network")
    }

    fun stressStateLabel(state: String): String = when (state.lowercase()) {
        "starting" -> l("启动中", "Starting")
        "running" -> l("运行中", "Running")
        "paused" -> l("已暂停", "Paused")
        "stopping" -> l("正在停止", "Stopping")
        "completed" -> l("已完成", "Completed")
        "waiting" -> l("等待中", "Waiting")
        "ready" -> l("就绪", "Ready")
        "error" -> l("错误", "Error")
        "offline" -> l("离线", "Offline")
        else -> l("空闲", "Idle")
    }

    fun errorCodeLabel(code: String): String = when (code.lowercase()) {
        "timeout" -> l("请求超时", "Timeout")
        "refused" -> l("连接被拒绝", "Connection refused")
        "reset" -> l("连接被重置", "Connection reset")
        "unreachable" -> l("网络不可达", "Network unreachable")
        "dns" -> l("DNS 解析失败", "DNS resolution failed")
        "tls" -> l("TLS 握手失败", "TLS handshake failed")
        "cert" -> l("证书错误", "Certificate error")
        "closed" -> l("连接已关闭", "Connection closed")
        "conn" -> l("连接错误", "Connection error")
        "icmp_dead" -> l("ICMP 无响应", "ICMP no reply")
        "device_revoked" -> l("当前设备已被电脑移除，请重新扫码配对", "This device was revoked on the PC. Pair again.")
        "control_disabled" -> l("电脑端已开启只读模式，不允许手机控制任务", "PC is in view-only mode; remote control is disabled.")
        "power_disabled" -> l("电脑端已关闭远程关机权限，请在电脑 FlowBench「手机互联」中开启", "Remote PC shutdown is disabled on the PC. Enable it in FlowBench Desktop → Mobile Companion.")
        "shutdown_failed" -> l("远程关机指令执行失败", "Failed to execute PC shutdown command.")
        "invalid_pairing_code" -> l("配对码不正确，请检查或刷新电脑二维码", "Invalid pairing code. Check or refresh the PC QR code.")
        "pairing_code_expired" -> l("配对码已过期，请在电脑端点击“刷新配对码”", "Pairing code expired. Refresh the QR code on PC.")
        "too_many_attempts" -> l("配对失败次数过多，请稍后再试", "Too many failed pairing attempts. Try again later.")
        "target_not_authorized" -> l("目标尚未在电脑端授权，请先在电脑 FlowBench 确认授权", "Target not authorized yet. Authorize it on the PC first.")
        "already_running" -> l("已有压测任务正在运行中", "A stress test is already running.")
        "not_running" -> l("当前没有正在运行的压测任务", "No stress test is currently running.")
        "no_targets" -> l("请先在电脑端压力测试页填写目标", "Configure a target on the desktop Stress Test page first.")
        "agents_unconfigured" -> l("电脑端尚未配置服务器节点控制通道", "Server agent control channel is not configured on the PC.")
        "no_agents_selected" -> l("请先选择至少一台服务器节点", "Select at least one server agent first.")
        "incompatible_agents" -> l("所选服务器节点均不支持当前测试配置", "None of the selected server agents can run this job configuration.")
        "collab_not_hosting" -> l("当前电脑未处于协同测试主控模式", "This PC is not currently hosting a collaborative session.")
        "collab_no_nodes" -> l("暂无在线协同节点，请等待至少 1 个节点加入后再广播开始", "No online collab nodes yet; wait for at least 1 node to join first.")
        "collab_host_failed" -> l("无法开启协同主机端口，请检查端口是否被占用", "Failed to start collaborative host; check whether the port is in use.")
        "pause_not_supported" -> l("该服务器节点的引擎版本较旧，不支持暂停；请重新生成并更新节点包", "This server node's engine binary is outdated and does not support pause; regenerate and redeploy the node bundle.")
        "not_connected", "pc_offline" -> pcNotConnectedMessage()
        else -> code
    }

    fun localizeCollabRelayAddr(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hostPart = Regex("""\(([^)]+)\)""").find(trimmed)?.groupValues?.getOrNull(1).orEmpty()
        return when {
            trimmed.startsWith("公共 MQTT 中继") || trimmed.startsWith("Public MQTT relay", ignoreCase = true) -> {
                val base = l("公共 MQTT 中继", "Public MQTT relay")
                if (hostPart.isNotEmpty()) "$base ($hostPart)" else base
            }

            else -> trimmed
        }
    }

    private fun localizeCollabErrDetail(raw: String): String = when (raw.trim()) {
        "房间已满", "Room full" -> l("房间已满", "Room full")
        "邀请码已过期", "Invite code expired" -> l("邀请码已过期", "Invite code expired")
        "邀请码无效", "Invalid invite code" -> l("邀请码无效", "Invalid invite code")
        "邀请码无效或房间已满", "Invalid code or room full" -> l("邀请码无效或房间已满", "Invalid code or room full")
        "加入失败", "Join failed" -> l("加入失败", "Join failed")
        else -> raw
    }

    /**
     * Localizes collaborative session log entries emitted by Desktop FlowBench regardless of
     * whether Desktop is running in Chinese or English.
     */
    fun localizeCollabLogLine(rawLine: String): String {
        val tsMatch = COLLAB_LOG_TS_REGEX.matchEntire(rawLine)
        val prefix = tsMatch?.groupValues?.getOrNull(1).orEmpty()
        val body = (tsMatch?.groupValues?.getOrNull(2) ?: rawLine).trim()
        if (body.isEmpty()) return rawLine

        val translated = translateCollabLogBody(body)
        return if (prefix.isNotEmpty()) "$prefix$translated" else translated
    }

    private fun translateCollabLogBody(body: String): String {
        // Exact static messages
        when (body) {
            "已生成邀请码（局域网直连模式）", "Invite generated (LAN direct mode)" ->
                return l("已生成邀请码（局域网直连模式）", "Invite generated (LAN direct mode)")
            "正在连接公共中继服务器...", "Connecting to public relay server..." ->
                return l("正在连接公共中继服务器...", "Connecting to public relay server...")
            "与中继服务器断开连接", "Disconnected from relay server" ->
                return l("与中继服务器断开连接", "Disconnected from relay server")
            "连接中继服务器超时，请检查网络后重试", "Relay connection timed out; check your network and retry" ->
                return l("连接中继服务器超时，请检查网络后重试", "Relay connection timed out; check your network and retry")
            "已广播停止", "Stop broadcast" ->
                return l("已广播停止", "Stop broadcast")
            "手机端已广播停止", "Stop broadcast from mobile" ->
                return l("手机端已广播停止", "Stop broadcast from mobile")
            "手机端已关闭协同房间", "Collab room closed from mobile" ->
                return l("手机端已关闭协同房间", "Collab room closed from mobile")
            "正在连接...", "Connecting..." ->
                return l("正在连接...", "Connecting...")
            "已加入（公共中继模式）", "Joined (public relay mode)" ->
                return l("已加入（公共中继模式）", "Joined (public relay mode)")
            "已退出", "Left" ->
                return l("已退出", "Left")
            "收到主控指令，开始压测", "Received host command; starting" ->
                return l("收到主控指令，开始压测", "Received host command; starting")
            "收到主控指令，停止压测", "Received host command; stopping" ->
                return l("收到主控指令，停止压测", "Received host command; stopping")
            "主控已关闭房间", "Host closed the room" ->
                return l("主控已关闭房间", "Host closed the room")
            "与主控断开连接", "Disconnected from host" ->
                return l("与主控断开连接", "Disconnected from host")
            "压测引擎拒绝了远程启动请求", "The stress engine rejected the remote start request" ->
                return l("压测引擎拒绝了远程启动请求", "The stress engine rejected the remote start request")
            "错误：缺少 paho-mqtt 库，请运行 pip install paho-mqtt", "Error: paho-mqtt missing, run: pip install paho-mqtt" ->
                return l("错误：缺少 paho-mqtt 库，请运行 pip install paho-mqtt", "Error: paho-mqtt missing, run: pip install paho-mqtt")
            "连接模式已切换为中继，正在按新模式自动重新生成邀请码…", "Connection mode switched to relay; regenerating invite automatically..." ->
                return l("连接模式已切换为中继，正在按新模式自动重新生成邀请码…", "Connection mode switched to relay; regenerating invite automatically...")
            "连接模式已切换为直连，正在按新模式自动重新生成邀请码…", "Connection mode switched to direct; regenerating invite automatically..." ->
                return l("连接模式已切换为直连，正在按新模式自动重新生成邀请码…", "Connection mode switched to direct; regenerating invite automatically...")
        }

        // Parameterized patterns (both ZH and EN sources supported)
        COLLAB_INVITE_RELAY_ZH.matchEntire(body)?.let { m ->
            val code = m.groupValues[1]
            val relay = localizeCollabRelayAddr(m.groupValues[2])
            return l("已生成邀请码 $code（中继模式，通过 $relay 中转）", "Invite generated: $code (relay via $relay)")
        }
        COLLAB_INVITE_RELAY_EN.matchEntire(body)?.let { m ->
            val code = m.groupValues[1]
            val relay = localizeCollabRelayAddr(m.groupValues[2])
            return l("已生成邀请码 $code（中继模式，通过 $relay 中转）", "Invite generated: $code (relay via $relay)")
        }

        COLLAB_RELAY_READY_ZH.matchEntire(body)?.let { m ->
            val code = m.groupValues[1]
            val relay = localizeCollabRelayAddr(m.groupValues[2])
            return l("中继模式已就绪，邀请码 $code（通过 $relay）", "Relay ready, invite code $code (via $relay)")
        }
        COLLAB_RELAY_READY_EN.matchEntire(body)?.let { m ->
            val code = m.groupValues[1]
            val relay = localizeCollabRelayAddr(m.groupValues[2])
            return l("中继模式已就绪，邀请码 $code（通过 $relay）", "Relay ready, invite code $code (via $relay)")
        }

        COLLAB_NODE_JOINED_ZH.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return l("节点 $name 已加入", "Node $name joined")
        }
        COLLAB_NODE_JOINED_EN.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return l("节点 $name 已加入", "Node $name joined")
        }

        COLLAB_NODE_LEFT_ZH.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return l("节点 $name 已退出", "Node $name left")
        }
        COLLAB_NODE_LEFT_EN.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return l("节点 $name 已退出", "Node $name left")
        }

        COLLAB_NODE_DISCONNECTED_ZH.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return l("节点 $name 已断开", "Node $name disconnected")
        }
        COLLAB_NODE_DISCONNECTED_EN.matchEntire(body)?.let { m ->
            val name = m.groupValues[1]
            return l("节点 $name 已断开", "Node $name disconnected")
        }

        COLLAB_MOBILE_START_ZH.matchEntire(body)?.let { m ->
            val target = m.groupValues[1]
            return l("手机端已广播开始: $target", "Start broadcast from mobile: $target")
        }
        COLLAB_MOBILE_START_EN.matchEntire(body)?.let { m ->
            val target = m.groupValues[1]
            return l("手机端已广播开始: $target", "Start broadcast from mobile: $target")
        }

        COLLAB_START_ZH.matchEntire(body)?.let { m ->
            val target = m.groupValues[1]
            return l("已广播开始: $target", "Start broadcast: $target")
        }
        COLLAB_START_EN.matchEntire(body)?.let { m ->
            val target = m.groupValues[1]
            return l("已广播开始: $target", "Start broadcast: $target")
        }

        COLLAB_NODE_FINISHED_ZH.matchEntire(body)?.let { m ->
            val (name, total, ok, fail, tx) = m.destructured
            return l(
                "节点 $name 压测完成：总请求 $total  成功 $ok  失败 $fail  发送 $tx",
                "Node $name finished: total $total  success $ok  failed $fail  sent $tx",
            )
        }
        COLLAB_NODE_FINISHED_EN.matchEntire(body)?.let { m ->
            val (name, total, ok, fail, tx) = m.destructured
            return l(
                "节点 $name 压测完成：总请求 $total  成功 $ok  失败 $fail  发送 $tx",
                "Node $name finished: total $total  success $ok  failed $fail  sent $tx",
            )
        }

        COLLAB_LOCAL_FINISHED_ZH.matchEntire(body)?.let { m ->
            val (total, ok, fail, tx) = m.destructured
            return l(
                "压测完成：总请求 $total  成功 $ok  失败 $fail  发送 $tx",
                "Test completed: total $total  success $ok  failed $fail  sent $tx",
            )
        }
        COLLAB_LOCAL_FINISHED_EN.matchEntire(body)?.let { m ->
            val (total, ok, fail, tx) = m.destructured
            return l(
                "压测完成：总请求 $total  成功 $ok  失败 $fail  发送 $tx",
                "Test completed: total $total  success $ok  failed $fail  sent $tx",
            )
        }

        COLLAB_JOINED_CODE_ZH.matchEntire(body)?.let { m ->
            val code = m.groupValues[1]
            return l("已加入，邀请码 $code", "Joined with code $code")
        }
        COLLAB_JOINED_CODE_EN.matchEntire(body)?.let { m ->
            val code = m.groupValues[1]
            return l("已加入，邀请码 $code", "Joined with code $code")
        }

        COLLAB_RELAY_FAIL_ZH.matchEntire(body)?.let { m ->
            return l("中继连接失败: ${m.groupValues[1]}", "Relay connection failed: ${m.groupValues[1]}")
        }
        COLLAB_RELAY_FAIL_EN.matchEntire(body)?.let { m ->
            return l("中继连接失败: ${m.groupValues[1]}", "Relay connection failed: ${m.groupValues[1]}")
        }

        COLLAB_LISTEN_FAIL_ZH.matchEntire(body)?.let { m ->
            return l("监听失败: ${m.groupValues[1]}", "Listen failed: ${m.groupValues[1]}")
        }
        COLLAB_LISTEN_FAIL_EN.matchEntire(body)?.let { m ->
            return l("监听失败: ${m.groupValues[1]}", "Listen failed: ${m.groupValues[1]}")
        }

        COLLAB_JOIN_FAIL_ZH.matchEntire(body)?.let { m ->
            val detail = localizeCollabErrDetail(m.groupValues[1])
            return l("加入失败: $detail", "Join failed: $detail")
        }
        COLLAB_JOIN_FAIL_EN.matchEntire(body)?.let { m ->
            val detail = localizeCollabErrDetail(m.groupValues[1])
            return l("加入失败: $detail", "Join failed: $detail")
        }

        COLLAB_REJECTED_ZH.matchEntire(body)?.let { m ->
            val detail = localizeCollabErrDetail(m.groupValues[1])
            return l("连接被拒绝: $detail", "Connection rejected: $detail")
        }
        COLLAB_REJECTED_EN.matchEntire(body)?.let { m ->
            val detail = localizeCollabErrDetail(m.groupValues[1])
            return l("连接被拒绝: $detail", "Connection rejected: $detail")
        }

        COLLAB_INVALID_CFG_ZH.matchEntire(body)?.let { m ->
            return l("已拒绝无效的主控配置：${m.groupValues[1]}", "Rejected invalid host configuration: ${m.groupValues[1]}")
        }
        COLLAB_INVALID_CFG_EN.matchEntire(body)?.let { m ->
            return l("已拒绝无效的主控配置：${m.groupValues[1]}", "Rejected invalid host configuration: ${m.groupValues[1]}")
        }

        return body
    }

    companion object {
        private val COLLAB_LOG_TS_REGEX = Regex("""^(\[\d{2}:\d{2}:\d{2}\]\s*)(.*)$""")
        private val COLLAB_INVITE_RELAY_ZH = Regex("""^已生成邀请码\s+(\S+)（中继模式，通过\s+(.+?)\s+中转）$""")
        private val COLLAB_INVITE_RELAY_EN = Regex("""^Invite generated:\s+(\S+)\s+\(relay via\s+(.+)\)$""")
        private val COLLAB_RELAY_READY_ZH = Regex("""^中继模式已就绪，邀请码\s+(\S+)（通过\s+(.+)）$""")
        private val COLLAB_RELAY_READY_EN = Regex("""^Relay ready,\s+invite code\s+(\S+)\s+\(via\s+(.+)\)$""")
        private val COLLAB_NODE_JOINED_ZH = Regex("""^节点\s+(.+?)\s+已加入$""")
        private val COLLAB_NODE_JOINED_EN = Regex("""^Node\s+(.+?)\s+joined$""")
        private val COLLAB_NODE_LEFT_ZH = Regex("""^节点\s+(.+?)\s+已退出$""")
        private val COLLAB_NODE_LEFT_EN = Regex("""^Node\s+(.+?)\s+left$""")
        private val COLLAB_NODE_DISCONNECTED_ZH = Regex("""^节点\s+(.+?)\s+已断开$""")
        private val COLLAB_NODE_DISCONNECTED_EN = Regex("""^Node\s+(.+?)\s+disconnected$""")
        private val COLLAB_MOBILE_START_ZH = Regex("""^手机端已广播开始[:：]\s*(.+)$""")
        private val COLLAB_MOBILE_START_EN = Regex("""^Start broadcast from mobile[:：]\s*(.+)$""")
        private val COLLAB_START_ZH = Regex("""^已广播开始[:：]\s*(.+)$""")
        private val COLLAB_START_EN = Regex("""^Start broadcast[:：]\s*(.+)$""")
        private val COLLAB_NODE_FINISHED_ZH = Regex("""^节点\s+(.+?)\s+压测完成：总请求\s+(\S+)\s+成功\s+(\S+)\s+失败\s+(\S+)\s+发送\s+(.+)$""")
        private val COLLAB_NODE_FINISHED_EN = Regex("""^Node\s+(.+?)\s+finished:\s+total\s+(\S+)\s+success\s+(\S+)\s+failed\s+(\S+)\s+sent\s+(.+)$""")
        private val COLLAB_LOCAL_FINISHED_ZH = Regex("""^压测完成：总请求\s+(\S+)\s+成功\s+(\S+)\s+失败\s+(\S+)\s+发送\s+(.+)$""")
        private val COLLAB_LOCAL_FINISHED_EN = Regex("""^Test completed:\s+total\s+(\S+)\s+success\s+(\S+)\s+failed\s+(\S+)\s+sent\s+(.+)$""")
        private val COLLAB_JOINED_CODE_ZH = Regex("""^已加入，邀请码\s+(\S+)$""")
        private val COLLAB_JOINED_CODE_EN = Regex("""^Joined with code\s+(\S+)$""")
        private val COLLAB_RELAY_FAIL_ZH = Regex("""^中继连接失败[:：]\s*(.+)$""")
        private val COLLAB_RELAY_FAIL_EN = Regex("""^Relay connection failed[:：]\s*(.+)$""")
        private val COLLAB_LISTEN_FAIL_ZH = Regex("""^监听失败[:：]\s*(.+)$""")
        private val COLLAB_LISTEN_FAIL_EN = Regex("""^Listen failed[:：]\s*(.+)$""")
        private val COLLAB_JOIN_FAIL_ZH = Regex("""^加入失败[:：]\s*(.+)$""")
        private val COLLAB_JOIN_FAIL_EN = Regex("""^Join failed[:：]\s*(.+)$""")
        private val COLLAB_REJECTED_ZH = Regex("""^连接被拒绝[:：]\s*(.+)$""")
        private val COLLAB_REJECTED_EN = Regex("""^Connection rejected[:：]\s*(.+)$""")
        private val COLLAB_INVALID_CFG_ZH = Regex("""^已拒绝无效的主控配置[:：]\s*(.+)$""")
        private val COLLAB_INVALID_CFG_EN = Regex("""^Rejected invalid host configuration[:：]\s*(.+)$""")
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings(isZh = true) }

@Composable
fun rememberAppStrings(
    language: AppLanguage,
    i18nPack: I18nPackData? = null,
): AppStrings {
    val isZh = when (language) {
        AppLanguage.ZH -> true
        AppLanguage.EN -> false
        AppLanguage.AUTO -> Locale.getDefault().language.lowercase().startsWith("zh")
    }
    return androidx.compose.runtime.remember(isZh, i18nPack) {
        AppStrings(isZh = isZh, i18nPack = i18nPack)
    }
}
