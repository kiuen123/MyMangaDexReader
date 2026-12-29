package com.example.mymangadexreader.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun ChapterListHeader(
    isChaptersLoading: Boolean,
    chaptersCount: Int,
    selectedLanguageCode: String,
    selectedLanguageDisplay: String,
    hasFilteredChapters: Boolean,
    isMultiSelectMode: Boolean,
    sortDescending: Boolean,
    missingChapters: List<Int>,
    unreadNotDownloadedCount: Int,
    selectedCount: Int,
    onToggleMultiSelect: () -> Unit,
    onToggleSort: () -> Unit,
    onPickLanguage: () -> Unit,
    onSelectUnread: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onDownloadSelected: () -> Unit,
    onMarkSelectedRead: () -> Unit,
    onMarkSelectedUnread: () -> Unit,
    onMarkReadUpToSelected: () -> Unit
) {
    HorizontalDivider()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            val isAllLanguages = selectedLanguageCode == "all"
            val langFlag = selectedLanguageDisplay.trim().split(" ").firstOrNull() ?: ""
            Text(
                text = when {
                    isChaptersLoading -> "Đang tải..."
                    isAllLanguages -> "Danh sách chương"
                    else -> "$chaptersCount chương • $langFlag"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (hasFilteredChapters) {
                IconButton(onClick = onToggleMultiSelect) {
                    Icon(
                        imageVector = Icons.Default.Checklist,
                        contentDescription = "Chọn nhiều chương để tải",
                        tint = if (isMultiSelectMode) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // Sort order toggle button
            IconButton(onClick = onToggleSort) {
                Icon(
                    imageVector = if (sortDescending) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = if (sortDescending) "Mới nhất trước" else "Cũ nhất trước",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            // Per-manga language picker
            OutlinedButton(
                onClick = onPickLanguage,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(selectedLanguageDisplay, style = MaterialTheme.typography.labelSmall)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(14.dp))
            }
        }
    }
    HorizontalDivider()
    if (missingChapters.isNotEmpty()) {
        val preview = missingChapters.take(8).joinToString(", ") { "Ch.$it" }
        val suffix = if (missingChapters.size > 8) "… (+${missingChapters.size - 8})" else ""
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Thiếu ${missingChapters.size} chương ở ngôn ngữ này: $preview$suffix",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
    if (isMultiSelectMode && hasFilteredChapters) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = onSelectUnread) {
                            Text("Chưa đọc ($unreadNotDownloadedCount)", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = onSelectAll) {
                            Text("Tất cả", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = onClearSelection) {
                            Text("Bỏ chọn", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Button(
                        onClick = onDownloadSelected,
                        enabled = selectedCount > 0,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Tải ($selectedCount)", style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (selectedCount > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onMarkSelectedRead,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text("Đánh dấu đã đọc", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onMarkSelectedUnread,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                        ) {
                            Text("Chưa đọc", style = MaterialTheme.typography.labelSmall)
                        }
                        if (selectedCount == 1) {
                            OutlinedButton(
                                onClick = onMarkReadUpToSelected,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                            ) {
                                Text("Đọc đến đây", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VolumeSelectorRow(
    volumeKeys: List<String>,
    selectedVolume: String?,
    onVolumeSelect: (String?) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // "Tất cả" chip
        item {
            FilterChip(
                selected = selectedVolume == null,
                onClick = { onVolumeSelect(null) },
                label = { Text("Tất cả", style = MaterialTheme.typography.labelMedium) }
            )
        }
        items(volumeKeys) { volKey ->
            val label = if (volKey.isBlank()) "?" else "Vol.$volKey"
            FilterChip(
                selected = selectedVolume == volKey,
                onClick = { onVolumeSelect(volKey) },
                label = { Text(label, style = MaterialTheme.typography.labelMedium) }
            )
        }
    }
    HorizontalDivider()
}
