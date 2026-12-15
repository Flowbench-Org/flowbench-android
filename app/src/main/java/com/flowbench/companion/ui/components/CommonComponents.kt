package com.flowbench.companion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.data.PairedComputer
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.PendingHighRateAction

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
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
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
    val (rate, targets, isServer) = when (action) {
        is PendingHighRateAction.LocalStress -> Triple(action.rate, action.targets, false)
        is PendingHighRateAction.ServerAgents -> Triple(action.rate, action.targets, true)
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
                if (isServer) {
                    s.l(
                        "所选服务器节点将以最高 $rateStr QPS 向 $targetText 发起测试。\n请再次确认目标已获得合法授权且能够承受该速率。",
                        "Selected server agent(s) will send up to $rateStr QPS to $targetText.\nConfirm that the target is authorized and can handle this rate.",
                    )
                } else {
                    s.l(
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
