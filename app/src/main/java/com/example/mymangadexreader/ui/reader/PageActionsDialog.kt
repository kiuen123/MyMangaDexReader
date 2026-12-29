package com.example.mymangadexreader.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PageActionsDialog(
    pageNumber: Int,
    canBookmark: Boolean,
    isBookmarked: Boolean,
    initialNote: String,
    onSaveBookmark: (note: String) -> Unit,
    onDeleteBookmark: () -> Unit,
    onSaveImage: (() -> Unit)?,
    savingDisabledText: String = "",
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember { mutableStateOf(initialNote) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trang $pageNumber") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canBookmark) {
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it.take(200) },
                        label = { Text("Ghi chú (không bắt buộc)") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!isBookmarked) {
                        Button(
                            onClick = { onSaveBookmark(noteText) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Đánh dấu trang")
                        }
                    } else {
                        Button(
                            onClick = { onSaveBookmark(noteText) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Lưu ghi chú")
                        }
                        OutlinedButton(
                            onClick = onDeleteBookmark,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.BookmarkRemove, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Bỏ đánh dấu")
                        }
                    }
                    HorizontalDivider()
                }
                if (onSaveImage != null) {
                    FilledTonalButton(
                        onClick = onSaveImage,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lưu ảnh vào thư viện")
                    }
                } else {
                    Text(
                        text = savingDisabledText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Chia sẻ ảnh")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
