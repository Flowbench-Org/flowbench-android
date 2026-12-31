package com.flowbench.companion.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.PairedComputer
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalIsDarkTheme
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.ConnectionState
import com.flowbench.companion.viewmodel.PendingHighRateAction
import kotlinx.coroutines.launch
import kotlin.math.hypot

@Composable
fun usageColor(percent: Double): Color {
    val sem = LocalSemanticColors.current
    return when {
        percent < 60.0 -> sem.success
        percent < 85.0 -> sem.warning
        else -> sem.danger
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    dotColor: Color? = null,
    border: BorderStroke? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
        border = border,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun NewVersionBadge(
    versionText: String,
    modifier: Modifier = Modifier,
) {
    val sem = LocalSemanticColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = sem.infoContainer.copy(alpha = 0.6f),
        contentColor = sem.info,
        border = BorderStroke(1.2.dp, sem.info.copy(alpha = 0.8f)),
    ) {
        Text(
            text = versionText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = sem.info,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.5.dp),
        )
    }
}

@Composable
fun stateBadgeColors(state: String): Triple<Color, Color, Color> {
    val sem = LocalSemanticColors.current
    val cs = MaterialTheme.colorScheme
    return when (state.lowercase()) {
        "running", "starting" -> Triple(cs.primaryContainer, cs.onPrimaryContainer, cs.primary)
        "paused" -> Triple(sem.warningContainer, sem.onWarningContainer, sem.warning)
        "completed" -> Triple(sem.successContainer, sem.onSuccessContainer, sem.success)
        "error" -> Triple(sem.dangerContainer, sem.onDangerContainer, sem.danger)
        "stopping" -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, cs.secondary)
        else -> Triple(cs.surfaceContainerHighest, cs.onSurfaceVariant, cs.outline)
    }
}

@Composable
fun UsageMeterRow(
    title: String,
    percent: Double,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val clamped = percent.coerceIn(0.0, 100.0)
    val barColor = usageColor(clamped)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = String.format("%.1f%%", clamped),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = barColor,
            )
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (clamped / 100.0).toFloat() },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun MetricStatTile(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 14.dp,
                vertical = if (compact) 10.dp else 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            content()
        }
    }
}

@Composable
fun HighRateConfirmDialog(
    action: PendingHighRateAction,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val s = LocalAppStrings.current
    val rate = when (action) {
        is PendingHighRateAction.LocalStress -> action.rate
        is PendingHighRateAction.ServerAgents -> action.rate
        is PendingHighRateAction.CollabBroadcast -> action.rate
    }
    val targets = when (action) {
        is PendingHighRateAction.LocalStress -> action.targets
        is PendingHighRateAction.ServerAgents -> action.targets
        is PendingHighRateAction.CollabBroadcast -> action.targets
    }
    val targetText = targets.joinToString(", ").ifBlank { "-" }
    val rateStr = if (rate % 1.0 == 0.0) rate.toLong().toString() else String.format("%.1f", rate)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = LocalSemanticColors.current.warning,
            )
        },
        title = {
            Text(s.l("高速率二次确认", "High Rate Confirmation"))
        },
        text = {
            Text(
                when (action) {
                    is PendingHighRateAction.ServerAgents -> s.l(
                        "所选服务器节点将以最高 $rateStr QPS 向 $targetText 发起测试。\n请再次确认目标已获得合法授权且能够承受该速率。",
                        "Selected server agent(s) will send up to $rateStr QPS to $targetText.\nConfirm that the target is authorized and can handle this rate.",
                    )

                    is PendingHighRateAction.CollabBroadcast -> {
                        val nodes = action.nodeCount.coerceAtLeast(1)
                        val combined = rate * nodes
                        val combinedStr = if (combined % 1.0 == 0.0) {
                            combined.toLong().toString()
                        } else {
                            String.format("%.1f", combined)
                        }
                        s.l(
                            "协同测试将广播开始：每个节点速率上限 $rateStr QPS，当前在线 $nodes 个节点（合计约 $combinedStr QPS 同时压向 $targetText）。\n请再次确认目标已获得合法授权且能够承受该速率。",
                            "Collab test will broadcast: rate cap $rateStr QPS per node across $nodes online node(s) (~$combinedStr QPS combined against $targetText).\nConfirm that the target is authorized and can handle this rate.",
                        )
                    }

                    is PendingHighRateAction.LocalStress -> s.l(
                        "电脑端将以最高 $rateStr QPS 向 $targetText 发起测试。\n请再次确认目标已获得合法授权且能够承受该速率。",
                        "The PC will send up to $rateStr QPS to $targetText.\nConfirm that the target is authorized and can handle this rate.",
                    )
                }
            )
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(s.l("确认启动", "Confirm & Start"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.l("取消", "Cancel"))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComputerSwitcherSheet(
    computers: List<PairedComputer>,
    activeId: String?,
    onSelect: (String) -> Unit,
    onAddNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    val s = LocalAppStrings.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = s.l("选择已连接的电脑", "Switch Connected PC"),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            computers.forEach { pc ->
                val isSelected = pc.id == activeId
                ListItem(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelect(pc.id)
                            onDismiss()
                        },
                    headlineContent = {
                        Text(pc.pcName, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
                    },
                    supportingContent = {
                        Text("${pc.activeHost}:${pc.port} · ${s.hostKindLabel(pc.activeHostKind)}")
                    },
                    leadingContent = {
                        Icon(Icons.Rounded.Computer, contentDescription = null)
                    },
                    trailingContent = {
                        if (isSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onAddNew()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.l("通过二维码连接新电脑", "Pair New PC via QR Code"))
                }
            }
        }
    }
}

@Composable
fun <T> ExpressiveSegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    if (options.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val uncheckedBg = if (isDark) {
        cs.surfaceContainerHigh
    } else {
        cs.primaryContainer.copy(alpha = 0.52f)
    }
    val uncheckedFg = if (isDark) {
        cs.onSurface
    } else {
        cs.onPrimaryContainer
    }

    val fullRadius = 22.dp
    val connectedRadius = 8.dp
    val pressedInnerRadius = 8.dp
    val pressedOuterRadius = 14.dp

    Row(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, (value, label) ->
            val isSelected = value == selected
            val isFirst = index == 0
            val isLast = index == options.lastIndex
            val interactionSource = remember(index, options.size) { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()

            val targetStart = when {
                isPressed -> if (isFirst) pressedOuterRadius else pressedInnerRadius
                isSelected -> fullRadius
                isFirst -> fullRadius
                else -> connectedRadius
            }
            val targetEnd = when {
                isPressed -> if (isLast) pressedOuterRadius else pressedInnerRadius
                isSelected -> fullRadius
                isLast -> fullRadius
                else -> connectedRadius
            }

            val startRadius by animateDpAsState(
                targetValue = targetStart,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "segStartRadius",
            )
            val endRadius by animateDpAsState(
                targetValue = targetEnd,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "segEndRadius",
            )
            val itemWeight by animateFloatAsState(
                targetValue = if (isPressed) 1.15f else 1f,
                animationSpec = spring(
                    dampingRatio = 0.70f,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "segWeight",
            )
            val containerColor by animateColorAsState(
                targetValue = if (isSelected) cs.primary else uncheckedBg,
                animationSpec = tween(durationMillis = 200),
                label = "segContainerColor",
            )
            val contentColor by animateColorAsState(
                targetValue = if (isSelected) cs.onPrimary else uncheckedFg,
                animationSpec = tween(durationMillis = 200),
                label = "segContentColor",
            )

            // Draw pill geometry & touch wave directly on Skia Canvas instead of Modifier.clip(shape) +
            // ripple(color = animatedColor), avoiding Android HWUI RenderNode.setOutline(Path) /
            // RippleHostView bugs on real 120Hz devices.
            val pillPath = remember { Path() }
            var pressOffset by remember { mutableStateOf(Offset.Unspecified) }
            val rippleProgress = remember { Animatable(0f) }
            val rippleAlpha = remember { Animatable(0f) }

            LaunchedEffect(interactionSource) {
                interactionSource.interactions.collect { interaction ->
                    when (interaction) {
                        is PressInteraction.Press -> {
                            pressOffset = interaction.pressPosition
                            launch {
                                rippleProgress.snapTo(0.15f)
                                rippleProgress.animateTo(1f, tween(durationMillis = 260))
                            }
                            launch {
                                rippleAlpha.snapTo(0.14f)
                            }
                        }

                        is PressInteraction.Release, is PressInteraction.Cancel -> {
                            launch {
                                rippleAlpha.animateTo(0f, tween(durationMillis = 220))
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(itemWeight.coerceIn(0.85f, 1.25f))
                    .height(44.dp)
                    .drawBehind {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@drawBehind
                        val maxR = minOf(w, h) / 2f
                        val sr = startRadius.toPx().coerceIn(0f, maxR)
                        val er = endRadius.toPx().coerceIn(0f, maxR)
                        val isRtl = layoutDirection == LayoutDirection.Rtl
                        val tl = if (isRtl) er else sr
                        val tr = if (isRtl) sr else er

                        pillPath.rewind()
                        pillPath.addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = w,
                                bottom = h,
                                topLeftCornerRadius = CornerRadius(tl, tl),
                                topRightCornerRadius = CornerRadius(tr, tr),
                                bottomRightCornerRadius = CornerRadius(tr, tr),
                                bottomLeftCornerRadius = CornerRadius(tl, tl),
                            )
                        )
                        drawPath(path = pillPath, color = containerColor)

                        val alpha = rippleAlpha.value
                        if (alpha > 0.001f) {
                            val origin = if (pressOffset != Offset.Unspecified) {
                                pressOffset
                            } else {
                                Offset(w / 2f, h / 2f)
                            }
                            val maxDist = hypot(
                                maxOf(origin.x, w - origin.x),
                                maxOf(origin.y, h - origin.y),
                            )
                            clipPath(pillPath) {
                                drawCircle(
                                    color = contentColor.copy(alpha = alpha),
                                    radius = maxDist * rippleProgress.value,
                                    center = origin,
                                )
                            }
                        }
                    }
                    .selectable(
                        selected = isSelected,
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(value) },
                    )
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PcConnectionBanner(
    connectionState: ConnectionState,
    onRetryConnect: () -> Unit,
    onRepairQr: () -> Unit,
    isRetrying: Boolean = false,
) {
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    when (connectionState) {
        ConnectionState.REVOKED -> {
            SectionCard(containerColor = sem.dangerContainer) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = s.l("设备配对已失效", "Device Pairing Revoked"),
                        style = MaterialTheme.typography.titleMedium,
                        color = sem.onDangerContainer,
                    )
                    Text(
                        text = s.l(
                            "电脑端已移除本机授权。请打开电脑端 FlowBench「手机互联」重新扫码配对。",
                            "This device was removed on the PC. Open FlowBench Desktop → Mobile Companion and scan again.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = sem.onDangerContainer,
                    )
                    Button(onClick = onRepairQr) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.l("重新扫码配对", "Scan QR to Re-pair"))
                    }
                }
            }
        }

        ConnectionState.OFFLINE -> {
            SectionCard(containerColor = sem.warningContainer) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = null,
                        tint = sem.onWarningContainer,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.pcNotConnectedShort(),
                            style = MaterialTheme.typography.titleSmall,
                            color = sem.onWarningContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = s.pcNotConnectedBannerBody(),
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.onWarningContainer,
                        )
                    }
                    IconButton(
                        onClick = onRetryConnect,
                        enabled = !isRetrying,
                    ) {
                        if (isRetrying) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = s.l("重试连接", "Retry connection"),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        ConnectionState.CONNECTING, ConnectionState.ONLINE -> Unit
    }
}

@Composable
fun FlowBenchSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(14.dp),
        )
    }
}
