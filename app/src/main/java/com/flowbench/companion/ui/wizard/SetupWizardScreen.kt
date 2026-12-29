package com.flowbench.companion.ui.wizard

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowbench.companion.R
import com.flowbench.companion.ui.components.SectionCard
import com.flowbench.companion.ui.components.StatusPill
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalIsDarkTheme
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.WizardPairState
import kotlinx.coroutines.CancellationException

private enum class WizardStep {
    WELCOME,
    SCANNER,
    MANUAL,
    CONNECTING,
}

@Composable
fun SetupWizardScreen(
    isVisible: Boolean = true,
    canCancel: Boolean,
    pairState: WizardPairState,
    onPairQr: (String) -> Unit,
    onPairManual: (host: String, port: Int, code: String) -> Unit,
    onResetPairState: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
) {
    val s = LocalAppStrings.current
    var step by remember { mutableStateOf(WizardStep.WELCOME) }
    var hostText by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("18765") }
    var codeText by remember { mutableStateOf("") }
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            backProgress = 0f
        }
    }

    PredictiveBackHandler(enabled = isVisible && (step != WizardStep.WELCOME || canCancel)) { progress ->
        try {
            progress.collect { backEvent ->
                backProgress = backEvent.progress
                backEdge = backEvent.swipeEdge
            }
            if (step != WizardStep.WELCOME) {
                backProgress = 0f
                onResetPairState()
                step = WizardStep.WELCOME
            } else if (canCancel) {
                onCancel()
            }
        } catch (_: CancellationException) {
            backProgress = 0f
        }
    }

    val isClosingWizardBack = step == WizardStep.WELCOME && canCancel
    val containerBackground = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (backProgress > 0f && isClosingWizardBack) {
                    val scale = 1f - (backProgress * 0.06f)
                    scaleX = scale
                    scaleY = scale
                    val direction = if (backEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                    translationX = direction * backProgress * 36.dp.toPx()
                    shape = RoundedCornerShape((backProgress * 24f).dp)
                    clip = true
                }
            }
            .background(containerBackground)
            .clipToBounds()
            .pointerInput(Unit) {},
    ) {
        AnimatedContent(
            targetState = step,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (backProgress > 0f && !isClosingWizardBack) {
                        val scale = 1f - (backProgress * 0.04f)
                        scaleX = scale
                        scaleY = scale
                        val direction = if (backEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                        translationX = direction * backProgress * 28.dp.toPx()
                        alpha = 1f - (backProgress * 0.12f)
                    }
                },
            transitionSpec = {
                val isBack = targetState.ordinal < initialState.ordinal
                val enter = if (isBack) {
                    slideInHorizontally(
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    ) { -it / 4 }
                } else {
                    slideInHorizontally(
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    ) { it }
                }
                val exit = if (isBack) {
                    slideOutHorizontally(
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                    ) { it }
                } else {
                    slideOutHorizontally(
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    ) { -it / 4 }
                }
                ContentTransform(
                    targetContentEnter = enter,
                    initialContentExit = exit,
                    targetContentZIndex = targetState.ordinal.toFloat(),
                )
            },
            label = "wizard_step_transition",
        ) { currentStep ->
            if (currentStep == WizardStep.SCANNER) {
                QrScannerScreen(
                    onQrScanned = { qr ->
                        step = WizardStep.CONNECTING
                        onPairQr(qr)
                    },
                    onManualEntry = {
                        onResetPairState()
                        step = WizardStep.MANUAL
                    },
                    onBack = {
                        step = WizardStep.WELCOME
                    },
                )
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .imePadding()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
                    ) {
                        // Top bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (currentStep != WizardStep.WELCOME) {
                                IconButton(onClick = {
                                    onResetPairState()
                                    step = WizardStep.WELCOME
                                }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = s.l("返回", "Back"))
                                }
                            } else {
                                Spacer(Modifier.size(48.dp))
                            }

                            // Step indicator pill
                            val stepNum = when (currentStep) {
                                WizardStep.WELCOME -> 1
                                WizardStep.SCANNER, WizardStep.MANUAL -> 2
                                WizardStep.CONNECTING -> 3
                            }
                            StatusPill(
                                text = s.l("设置向导 · 第 $stepNum / 3 步", "Setup Wizard · Step $stepNum of 3"),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )

                            if (canCancel) {
                                IconButton(onClick = onCancel) {
                                    Icon(Icons.Rounded.Close, contentDescription = s.l("关闭", "Close"))
                                }
                            } else {
                                Spacer(Modifier.size(48.dp))
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        when (currentStep) {
                            WizardStep.WELCOME -> {
                                WelcomeStepContent(
                                    onStartScan = {
                                        onResetPairState()
                                        step = WizardStep.SCANNER
                                    },
                                    onStartManual = {
                                        onResetPairState()
                                        step = WizardStep.MANUAL
                                    },
                                )
                            }

                            WizardStep.MANUAL -> {
                                ManualStepContent(
                                    hostText = hostText,
                                    portText = portText,
                                    codeText = codeText,
                                    onHostChange = { hostText = it },
                                    onPortChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                                    onCodeChange = { codeText = it.uppercase() },
                                    onConnect = {
                                        step = WizardStep.CONNECTING
                                        onPairManual(hostText, portText.toIntOrNull() ?: 18765, codeText)
                                    },
                                    onSwitchToScan = {
                                        onResetPairState()
                                        step = WizardStep.SCANNER
                                    },
                                )
                            }

                            WizardStep.CONNECTING -> {
                                ConnectingStepContent(
                                    state = pairState,
                                    onRetryScan = {
                                        onResetPairState()
                                        step = WizardStep.SCANNER
                                    },
                                    onSwitchManual = {
                                        onResetPairState()
                                        step = WizardStep.MANUAL
                                    },
                                    onFinish = onFinish,
                                )
                            }

                            WizardStep.SCANNER -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStepContent(
    onStartScan: () -> Unit,
    onStartManual: () -> Unit,
) {
    val s = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (isDark) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            },
            modifier = Modifier.size(92.dp),
        ) {
            Image(
                painter = painterResource(
                    id = if (isDark) R.drawable.flowbench_logo_dark else R.drawable.flowbench_logo
                ),
                contentDescription = "FlowBench",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = s.l("连接你的 FlowBench 电脑", "Connect your FlowBench PC"),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.l(
                "手机端随时查看电脑及服务器节点状态、资源占用与任务进度，并远程暂停、恢复或停止任务。",
                "Monitor your PC and server agents, check CPU/RAM/network usage, and pause, resume, or stop tasks remotely.",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(24.dp))

        WizardFeatureRow(
            icon = Icons.Rounded.Lan,
            title = s.l("局域网 / Tailscale 直连", "LAN & Tailscale Direct"),
            desc = s.l(
                "两台设备需在同一个局域网，或通过 Tailscale、ZeroTier 等工具组成虚拟局域网。本软件不提供内网穿透服务。",
                "Both devices must be on the same LAN or virtual LAN (such as Tailscale or ZeroTier). No built-in tunneling service is included.",
            ),
        )
        Spacer(Modifier.height(12.dp))
        WizardFeatureRow(
            icon = Icons.Rounded.Visibility,
            title = s.l("纯监控与远程控制", "Monitor & Remote Control Only"),
            desc = s.l(
                "安卓版不包含本地压测引擎，所有测试任务均在电脑端或电脑连接的服务器节点上执行。",
                "No local load-testing engine runs on Android; tests execute exclusively on your PC or its connected server agents.",
            ),
        )
        Spacer(Modifier.height(12.dp))
        WizardFeatureRow(
            icon = Icons.Rounded.Shield,
            title = s.l("在电脑端准备配对二维码", "Prepare QR Code on PC"),
            desc = s.l(
                "在电脑端打开 FlowBench → 左侧「手机互联」→ 开启手机互联服务，屏幕上将展示配对二维码。",
                "Open FlowBench on your PC → Mobile Companion in the sidebar → enable the service to display the pairing QR code.",
            ),
        )

        Spacer(Modifier.height(28.dp))

        Button(
            onClick = onStartScan,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(
                text = s.l("扫描电脑二维码连接", "Scan PC QR Code"),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(
            onClick = onStartManual,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Rounded.Keyboard, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(s.l("手动输入 IP 与配对码", "Enter IP & Pairing Code Manually"))
        }
    }
}

@Composable
private fun WizardFeatureRow(
    icon: ImageVector,
    title: String,
    desc: String,
) {
    SectionCard {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.padding(10.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ManualStepContent(
    hostText: String,
    portText: String,
    codeText: String,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onConnect: () -> Unit,
    onSwitchToScan: () -> Unit,
) {
    val s = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = s.l("手动连接电脑", "Manual PC Connection"),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = s.l(
                "填写电脑端 FlowBench「手机互联」页面显示的局域网 IP（或 Tailscale 100.x IP）、端口和一次性配对码。",
                "Enter the LAN or Tailscale IP, port, and one-time pairing code shown in FlowBench Desktop → Mobile Companion.",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))

        SectionCard {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = hostText,
                    onValueChange = onHostChange,
                    label = { Text(s.l("电脑局域网 / Tailscale IP", "PC LAN / Tailscale IP")) },
                    placeholder = { Text("192.168.1.100 / 100.x.y.z") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = onPortChange,
                    label = { Text(s.l("端口", "Port")) },
                    placeholder = { Text("18765") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
                OutlinedTextField(
                    value = codeText,
                    onValueChange = onCodeChange,
                    label = { Text(s.l("配对码", "Pairing Code")) },
                    placeholder = { Text("ABCD-2345") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onConnect,
            enabled = hostText.isNotBlank() && codeText.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text(s.l("验证并配对连接", "Verify & Pair"), style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onSwitchToScan,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(s.l("改为扫描二维码", "Scan QR Code Instead"))
        }
    }
}

@Composable
private fun ConnectingStepContent(
    state: WizardPairState,
    onRetryScan: () -> Unit,
    onSwitchManual: () -> Unit,
    onFinish: () -> Unit,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        when {
            state.busy -> {
                CircularProgressIndicator(modifier = Modifier.size(56.dp), strokeWidth = 4.dp)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = s.l("正在连接并配对电脑…", "Connecting & pairing…"),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            state.pairedPc != null -> {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                    tint = sem.success,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = s.l("已成功连接电脑！", "Connected to PC!"),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(16.dp))
                SectionCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = state.pairedPc.pcName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(
                                text = "${state.pairedPc.activeHost}:${state.pairedPc.port}",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            StatusPill(
                                text = s.hostKindLabel(state.pairedPc.activeHostKind),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        val metaParts = buildList {
                            if (state.pairedPc.appVersion.isNotBlank()) add("FlowBench v${state.pairedPc.appVersion}")
                            if (state.latencyMs != null) add(s.l("延迟 ${state.latencyMs} ms", "${state.latencyMs} ms latency"))
                            if (state.pairedPc.candidateHosts.size > 1) {
                                add(s.l("已记住 ${state.pairedPc.candidateHosts.size} 个备用网络地址",
                                    "${state.pairedPc.candidateHosts.size} fallback addresses saved"))
                            }
                        }
                        if (metaParts.isNotEmpty()) {
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onFinish,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(s.l("进入控制台", "Open Dashboard"), style = MaterialTheme.typography.titleMedium)
                }
            }

            state.error != null -> {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(60.dp),
                    tint = sem.danger,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = s.l("连接未成功", "Connection Failed"),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(14.dp))
                SectionCard(containerColor = sem.dangerContainer.copy(alpha = 0.65f)) {
                    Text(
                        text = if (state.errorCode != null && state.errorCode in setOf(
                                "invalid_pairing_code", "pairing_code_expired", "too_many_attempts"
                            )
                        ) {
                            s.errorCodeLabel(state.errorCode)
                        } else {
                            state.error
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = sem.onDangerContainer,
                    )
                }
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = onRetryScan,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.l("重新扫描二维码", "Scan QR Again"))
                }
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onSwitchManual,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text(s.l("手动输入地址与配对码", "Try Manual Entry"))
                }
            }
        }

        if (state.statusLog.isNotEmpty() && state.pairedPc == null) {
            Spacer(Modifier.height(20.dp))
            SectionCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = s.l("连接进度", "Connection Log"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    state.statusLog.forEach { line ->
                        Text(
                            text = "• $line",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
