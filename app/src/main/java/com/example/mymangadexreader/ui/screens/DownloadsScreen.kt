package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mymangadexreader.data.AppPreferences
import com.example.mymangadexreader.data.DownloadManager
import com.example.mymangadexreader.data.DownloadQueueItem
import com.example.mymangadexreader.data.DownloadStatus
import com.example.mymangadexreader.data.DownloadedChapterInfo
import com.example.mymangadexreader.data.worker.ChapterDownloadWorker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onChapterClick: (chapterId: String, chapterTitle: String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val downloadedMap by DownloadManager.downloadedChaptersFlow.collectAsStateWithLifecycle()
    val queueItems by DownloadManager.queueItemsFlow.collectAsStateWithLifecycle()
    val downloadedList = remember(downloadedMap) {
        downloadedMap.values.sortedByDescending { it.downloadedAt }
    }
    val totalBytes = remember(downloadedList) {
        downloadedList.sumOf { it.totalBytes }
    }
    var showClearAllDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var openJob by remember { mutableStateOf<Job?>(null) }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("Xóa tất cả truyện đã tải?") },
            text = { Text("Hành động này sẽ xóa toàn bộ ${downloadedList.size} chương offline khỏi máy.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        queueItems.forEach { ChapterDownloadWorker.cancel(context, it.chapterId) }
                        DownloadManager.deleteAll()
                        showClearAllDialog = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Xóa tất cả")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("Hủy")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Truyện đã tải & Hàng đợi", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${downloadedList.size} chương • ${formatSize(totalBytes)}" +
                                if (queueItems.isNotEmpty()) " • ${queueItems.size} trong hàng đợi" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    if (downloadedList.isNotEmpty()) {
                        IconButton(onClick = { showClearAllDialog = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Xóa tất cả")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { paddingValues ->
        if (downloadedList.isEmpty() && queueItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DownloadDone,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Text(
                        text = "Chưa có chương nào được tải offline",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Nhấn nút tải ở danh sách chương trong trang chi tiết truyện để đọc khi không có mạng.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (queueItems.isNotEmpty()) {
                    item {
                        Text(
                            text = "Hàng đợi tải (${queueItems.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(queueItems, key = { "q_${it.chapterId}" }) { qItem ->
                        DownloadQueueCard(
                            item = qItem,
                            onPause = {
                                ChapterDownloadWorker.pause(
                                    context = context,
                                    chapterId = qItem.chapterId,
                                    mangaId = qItem.mangaId,
                                    mangaTitle = qItem.mangaTitle,
                                    chapterTitle = qItem.chapterTitle,
                                    downloadedPages = qItem.downloadedPages,
                                    totalPages = qItem.totalPages
                                )
                            },
                            onResumeOrRetry = {
                                ChapterDownloadWorker.enqueue(
                                    context = context,
                                    chapterId = qItem.chapterId,
                                    chapterTitle = qItem.chapterTitle,
                                    mangaId = qItem.mangaId,
                                    mangaTitle = qItem.mangaTitle,
                                    dataSaver = AppPreferences.dataSaver,
                                    replaceExisting = true
                                )
                            },
                            onCancel = {
                                ChapterDownloadWorker.cancel(context, qItem.chapterId)
                            }
                        )
                    }
                }

                if (downloadedList.isNotEmpty()) {
                    item {
                        Text(
                            text = "Đã tải xong (${downloadedList.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(downloadedList, key = { it.chapterId }) { item ->
                        DownloadedChapterCard(
                            info = item,
                            onOpen = {
                                if (openJob?.isActive != true) {
                                    openJob = scope.launch {
                                        DownloadManager.prepareToRead(item)
                                        onChapterClick(item.chapterId, item.chapterTitle)
                                    }
                                }
                            },
                            onDelete = { DownloadManager.deleteChapter(item.chapterId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadQueueCard(
    item: DownloadQueueItem,
    onPause: () -> Unit,
    onResumeOrRetry: () -> Unit,
    onCancel: () -> Unit
) {
    val statusText = when (item.status) {
        DownloadStatus.QUEUED -> "Đang chờ..."
        DownloadStatus.DOWNLOADING -> if (item.totalPages > 0) "Đang tải ${item.downloadedPages}/${item.totalPages} trang" else "Đang tải..."
        DownloadStatus.PAUSED -> "Đã tạm dừng (${item.downloadedPages}/${item.totalPages})"
        DownloadStatus.FAILED -> item.errorMessage ?: "Tải thất bại"
        DownloadStatus.COMPLETED -> "Hoàn tất"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.mangaTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.chapterTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (item.status) {
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Default.Pause, contentDescription = "Tạm dừng")
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        IconButton(onClick = onResumeOrRetry) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Tiếp tục")
                        }
                    }
                    DownloadStatus.FAILED -> {
                        IconButton(onClick = onResumeOrRetry) {
                            Icon(Icons.Default.Refresh, contentDescription = "Thử lại")
                        }
                    }
                    DownloadStatus.COMPLETED -> {}
                }

                IconButton(onClick = onCancel) {
                    Icon(Icons.Default.Close, contentDescription = "Hủy", tint = MaterialTheme.colorScheme.error)
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED) {
                if (item.totalPages > 0) {
                    LinearProgressIndicator(
                        progress = { (item.downloadedPages.toFloat() / item.totalPages.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun DownloadedChapterCard(
    info: DownloadedChapterInfo,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = info.mangaTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = info.chapterTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${info.pageCount} trang • ${formatSize(info.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Xóa chương đã tải",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
    else String.format(Locale.US, "%.0f KB", kb)
}
