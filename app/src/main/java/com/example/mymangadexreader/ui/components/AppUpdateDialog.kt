package com.example.mymangadexreader.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.data.ApkDownloadState
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.AppReleaseInfo
import com.example.mymangadexreader.data.AppUpdateManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun AppUpdateDialog(
    release: AppReleaseInfo,
    showSkipButton: Boolean = true,
    onDismiss: () -> Unit,
    onInstallError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloadState by remember(release.tagName) { mutableStateOf<ApkDownloadState>(ApkDownloadState.Idle) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var needsInstallPermission by remember { mutableStateOf(false) }
    var downloadedFileForPermission by remember { mutableStateOf<File?>(null) }

    val triggerInstall: (File) -> Unit = { apkFile ->
        if (AppUpdateManager.canInstallPackages(context)) {
            val res = AppUpdateManager.launchApkInstaller(context, apkFile)
            if (res.isFailure) {
                onInstallError(
                    "Không thể mở trình cài đặt: ${res.exceptionOrNull()?.localizedMessage}"
                )
            } else {
                AppPreferences.skippedUpdateVersion = null
                onDismiss()
            }
        } else {
            downloadedFileForPermission = apkFile
            needsInstallPermission = true
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val pendingFile = downloadedFileForPermission
        if (pendingFile != null && AppUpdateManager.canInstallPackages(context)) {
            needsInstallPermission = false
            triggerInstall(pendingFile)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            downloadJob?.cancel()
        }
    }

    val startDownload: () -> Unit = {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            val finalState = AppUpdateManager.downloadApk(context, release) { state ->
                downloadState = state
            }
            if (finalState is ApkDownloadState.Downloaded) {
                triggerInstall(finalState.apkFile)
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (downloadState !is ApkDownloadState.Downloading) {
                onDismiss()
            }
        },
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Có bản cập nhật mới (${release.tagName})",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val sizeLabel = formatApkSize(release.apkSizeBytes)
                Text(
                    text = "Hiện tại: v${BuildConfig.VERSION_NAME}  →  Mới: ${release.tagName}" +
                        if (sizeLabel.isNotEmpty()) " ($sizeLabel)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                if (release.releaseNotes.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 2.dp)
                    ) {
                        Text(
                            text = release.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                when (val state = downloadState) {
                    is ApkDownloadState.Downloading -> {
                        val progress = state.progress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            val pct = (progress * 100).toInt()
                            Text(
                                text = "Đang tải APK: $pct% (${formatApkSize(state.bytesDownloaded)} / ${formatApkSize(state.totalBytes)})",
                                style = MaterialTheme.typography.labelMedium
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "Đang tải APK: ${formatApkSize(state.bytesDownloaded)}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    is ApkDownloadState.Error -> {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    is ApkDownloadState.Downloaded -> {
                        if (needsInstallPermission) {
                            Text(
                                text = "Cần cấp quyền \"Cài đặt ứng dụng không xác định\" cho MyMangaDexReader để cài đặt bản cập nhật.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        } else {
                            Text(
                                text = "Đã tải xong bản cập nhật. Nhấn Cài đặt để tiếp tục.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    ApkDownloadState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            when (val state = downloadState) {
                is ApkDownloadState.Downloading -> {
                    TextButton(onClick = {
                        downloadJob?.cancel()
                        downloadState = ApkDownloadState.Idle
                    }) {
                        Text("Hủy tải")
                    }
                }

                is ApkDownloadState.Downloaded -> {
                    if (needsInstallPermission) {
                        Button(onClick = {
                            unknownSourcesLauncher.launch(
                                AppUpdateManager.createInstallPermissionIntent(context)
                            )
                        }) {
                            Text("Cấp quyền cài đặt")
                        }
                    } else {
                        Button(onClick = { triggerInstall(state.apkFile) }) {
                            Text("Cài đặt ngay")
                        }
                    }
                }

                else -> {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showSkipButton) {
                            TextButton(onClick = {
                                AppPreferences.skippedUpdateVersion = release.versionName
                                onDismiss()
                            }) {
                                Text("Bỏ qua")
                            }
                        }
                        OutlinedButton(onClick = onDismiss) {
                            Text("Để sau")
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Button(onClick = startDownload) {
                            Text("Cập nhật")
                        }
                    }
                }
            }
        }
    )
}

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}
