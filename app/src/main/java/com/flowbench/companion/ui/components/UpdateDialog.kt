package com.flowbench.companion.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowbench.companion.BuildConfig
import com.flowbench.companion.data.formatBytes
import com.flowbench.companion.ui.i18n.LocalAppStrings
import com.flowbench.companion.ui.theme.LocalSemanticColors
import com.flowbench.companion.viewmodel.UpdateStatus
import com.flowbench.companion.viewmodel.UpdateUiState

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

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) onDismiss()
        },
        icon = {
            Icon(
                imageVector = when (update.status) {
                    UpdateStatus.READY_TO_INSTALL -> Icons.Rounded.InstallMobile
                    UpdateStatus.NEED_INSTALL_PERMISSION -> Icons.Rounded.Security
                    else -> Icons.Rounded.SystemUpdate
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = when (update.status) {
                    UpdateStatus.DOWNLOADING -> s.l("正在下载更新", "Downloading Update")
                    UpdateStatus.READY_TO_INSTALL -> s.l("更新已下载完成", "Update Ready to Install")
                    UpdateStatus.NEED_INSTALL_PERMISSION -> s.l("需要开启安装权限", "Install Permission Required")
                    else -> s.l("发现新版本 ${release.tagName}", "Update Available (${release.tagName})")
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Version & size summary pill row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}  →  v${release.version}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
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
                                    text = s.l("请通过浏览器打开 GitHub Releases 下载安装包", "Download the APK from GitHub Releases in your browser"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Release notes
                if (release.notes.isNotBlank() && !isDownloading) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = s.l("更新说明", "Release Notes"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = release.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Progress bar during download
                if (isDownloading) {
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
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Error banner
                if (update.status == UpdateStatus.ERROR && !update.error.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = sem.dangerContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = update.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = sem.onDangerContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Secondary actions row (Browser download & Skip version)
                if (!isDownloading) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = onOpenInBrowser) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.l("用浏览器下载", "Browser"))
                        }
                        if (update.status == UpdateStatus.AVAILABLE) {
                            TextButton(onClick = onIgnoreVersion) {
                                Text(s.l("忽略此版本", "Skip"))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (update.status) {
                UpdateStatus.DOWNLOADING -> {
                    OutlinedButton(onClick = onCancelDownload) {
                        Text(s.l("取消下载", "Cancel"))
                    }
                }

                UpdateStatus.NEED_INSTALL_PERMISSION -> {
                    Button(onClick = onOpenPermissionSettings) {
                        Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.l("去开启权限", "Allow Permission"))
                    }
                }

                UpdateStatus.READY_TO_INSTALL -> {
                    Button(onClick = onInstallNow) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.l("立即安装", "Install Now"))
                    }
                }

                else -> {
                    if (hasDirectApk) {
                        Button(onClick = onStartDownload) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (update.status == UpdateStatus.ERROR) {
                                    s.l("重试下载", "Retry")
                                } else {
                                    s.l("立即更新", "Update Now")
                                }
                            )
                        }
                    } else {
                        FilledTonalButton(onClick = onOpenInBrowser) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.l("前往下载页", "Open Releases"))
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = onDismiss) {
                    Text(s.l("稍后再说", "Later"))
                }
            }
        },
    )
}
