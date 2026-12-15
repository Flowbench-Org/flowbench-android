package com.flowbench.companion.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.flowbench.companion.data.AppLanguage
import java.util.Locale

class AppStrings(val isZh: Boolean) {
    fun l(zh: String, en: String): String = if (isZh) zh else en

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
        "pause_not_supported" -> l("该服务器节点的引擎版本较旧，不支持暂停；请重新生成并更新节点包", "This server node's engine binary is outdated and does not support pause; regenerate and redeploy the node bundle.")
        else -> code
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings(isZh = true) }

@Composable
fun rememberAppStrings(language: AppLanguage): AppStrings {
    val isZh = when (language) {
        AppLanguage.ZH -> true
        AppLanguage.EN -> false
        AppLanguage.AUTO -> Locale.getDefault().language.lowercase().startsWith("zh")
    }
    return AppStrings(isZh = isZh)
}
