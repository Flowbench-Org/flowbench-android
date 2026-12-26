package com.flowbench.companion.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowbench.companion.BuildConfig
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.UpdateStatus
import com.flowbench.companion.viewmodel.UpdateUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateDialog(
    update: UpdateUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onIgnoreVersion: () -> Unit,
    onDismiss: () -> Unit,
) {
    val release = update.release ?: return
    val s = LocalAppStrings.current
    val sem = LocalSemanticColors.current
    val isDownloading = update.status == UpdateStatus.DOWNLOADING
    val hasDirectApk = release.asset != null

    BasicAlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
    ) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
            ) {
                // Header: icon + title
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = when (update.status) {
                            UpdateStatus.READY_TO_INSTALL -> Icons.Rounded.InstallMobile
                            UpdateStatus.NEED_INSTALL_PERMISSION -> Icons.Rounded.Security
                            else -> Icons.Rounded.SystemUpdate
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = when (update.status) {
                            UpdateStatus.DOWNLOADING -> s.l("正在下载更新", "Downloading Update")
                            UpdateStatus.READY_TO_INSTALL -> s.l("更新已下载完成", "Update Ready to Install")
                            UpdateStatus.NEED_INSTALL_PERMISSION -> s.l("需要开启安装权限", "Install Permission Required")
                            else -> s.l("发现新版本", "Update Available")
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Version & size summary pill row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "→",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                NewVersionBadge(versionText = "v${release.version}")
                            }
                            val asset = release.asset
                            if (asset != null) {
                                val sizeStr = if (asset.sizeBytes > 0L) " · ${formatBytes(asset.sizeBytes)}" else ""
                                Text(
                                    text = "${asset.name}$sizeStr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Text(
                                    text = if (release.fromChinaMirror) {
                                        s.l("请通过浏览器打开 Gitee Releases 下载安装包", "Download the APK from Gitee Releases in your browser")
                                    } else {
                                        s.l("请通过浏览器打开 GitHub Releases 下载安装包", "Download the APK from GitHub Releases in your browser")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Release notes (rendered from GitHub Markdown with compact mobile typography)
                if (release.notes.isNotBlank() && !isDownloading) {
                    Spacer(Modifier.height(10.dp))
                    val notesScrollState = rememberScrollState()
                    val scrollbarColor = MaterialTheme.colorScheme.onSurfaceVariant
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = s.l("更新说明", "Release Notes"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            )
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                                    .verticalScrollbar(
                                        scrollState = notesScrollState,
                                        thumbColor = scrollbarColor,
                                    )
                                    .verticalScroll(notesScrollState)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                MarkdownText(
                                    markdown = release.notes,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                // Progress bar during download
                if (isDownloading) {
                    Spacer(Modifier.height(12.dp))
                    val total = update.totalBytes
                    val done = update.downloadedBytes
                    val frac = if (total > 0L) (done.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f) else null
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (total > 0L) {
                                    "${formatBytes(done)} / ${formatBytes(total)}"
                                } else {
                                    formatBytes(done)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = if (frac != null) "${(frac * 100f).toInt()}%" else "…",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (frac != null) {
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                strokeCap = StrokeCap.Round,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                strokeCap = StrokeCap.Round,
                            )
                        }
                    }
                }

                // Unknown sources permission guidance
                if (update.status == UpdateStatus.NEED_INSTALL_PERMISSION) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = sem.warningContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = s.l(
                                "安装包已下载并校验完成。请在系统设置中开启“允许来自此来源的应用”，返回后将自动继续安装。",
                                "The APK has been downloaded and verified. Enable \"Allow from this source\" in Android settings, then return here to install.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.onWarningContainer,
                            modifier = Modifier.padding(11.dp),
                        )
                    }
                }

                // Error banner
                if (update.status == UpdateStatus.ERROR && !update.error.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = sem.dangerContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = update.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.onDangerContainer,
                            modifier = Modifier.padding(11.dp),
                        )
                    }
                }

                // Compact secondary actions row (Browser download | Skip version)
                if (!isDownloading) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenInBrowser)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = s.l("用浏览器下载", "Browser"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (update.status == UpdateStatus.AVAILABLE) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 6.dp)
                                    .width(1.dp)
                                    .height(12.dp)
                                    .background(MaterialTheme.colorScheme.outlineVariant),
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onIgnoreVersion)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = s.l("忽略此版本", "Skip"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Primary action buttons row (balanced full-width, no awkward empty space)
                Spacer(Modifier.height(if (isDownloading) 14.dp else 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!isDownloading) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = s.l("稍后再说", "Later"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    when (update.status) {
                        UpdateStatus.DOWNLOADING -> {
                            OutlinedButton(
                                onClick = onCancelDownload,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(s.l("取消下载", "Cancel"))
                            }
                        }

                        UpdateStatus.NEED_INSTALL_PERMISSION -> {
                            Button(
                                onClick = onOpenPermissionSettings,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.l("去开启权限", "Allow Permission"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        UpdateStatus.READY_TO_INSTALL -> {
                            Button(
                                onClick = onInstallNow,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = s.l("立即安装", "Install Now"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        else -> {
                            if (hasDirectApk) {
                                Button(
                                    onClick = onStartDownload,
                                    modifier = Modifier.weight(1.3f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (update.status == UpdateStatus.ERROR) {
                                            s.l("重试下载", "Retry")
                                        } else {
                                            s.l("立即更新", "Update Now")
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = onOpenInBrowser,
                                    modifier = Modifier.weight(1.3f),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = s.l("前往下载页", "Open Releases"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.verticalScrollbar(
    scrollState: ScrollState,
    thumbColor: Color,
): Modifier = drawWithContent {
    drawContent()
    val maxScroll = scrollState.maxValue
    if (maxScroll <= 0) return@drawWithContent

    val viewportHeight = size.height
    val totalHeight = viewportHeight + maxScroll
    val verticalInset = 6.dp.toPx()
    val trackHeight = (viewportHeight - verticalInset * 2f).coerceAtLeast(1f)
    val thumbHeight = ((viewportHeight / totalHeight) * trackHeight)
        .coerceIn(22.dp.toPx().coerceAtMost(trackHeight), trackHeight)
    val scrollFraction = (scrollState.value.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
    val thumbTop = verticalInset + scrollFraction * (trackHeight - thumbHeight)
    val thumbWidth = 3.dp.toPx()
    val thumbLeft = size.width - thumbWidth - 3.dp.toPx()
    val alpha = if (scrollState.isScrollInProgress) 0.55f else 0.28f

    drawRoundRect(
        color = thumbColor.copy(alpha = alpha),
        topLeft = Offset(x = thumbLeft, y = thumbTop),
        size = Size(width = thumbWidth, height = thumbHeight),
        cornerRadius = CornerRadius(thumbWidth / 2f, thumbWidth / 2f),
    )
}
