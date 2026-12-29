package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.secret.NhentaiCommentDto
import com.example.mymangadexreader.data.secret.NhentaiPublicUserProfileDto
import com.example.mymangadexreader.data.secret.NhentaiSuggestionDto
import com.example.mymangadexreader.data.secret.SecretCollection
import com.example.mymangadexreader.ui.util.formatRelativeTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun AddToCollectionDialog(
    galleryId: Long,
    collections: List<SecretCollection>,
    onToggleCollection: (String) -> Unit,
    onCreateAndAdd: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm vào bộ sưu tập", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                collections.forEach { col ->
                    val checked = col.items.any { it.id == galleryId }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleCollection(col.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleCollection(col.id) })
                        Text("${col.name} (${col.items.size})", modifier = Modifier.weight(1f))
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Tạo bộ sưu tập mới") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = newName.isNotBlank(),
                        onClick = {
                            onCreateAndAdd(newName)
                            newName = ""
                        }
                    ) { Text("Tạo") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentsBottomSheet(
    comments: List<NhentaiCommentDto>,
    isLoggedIn: Boolean,
    currentUsername: String?,
    isPosting: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onPostComment: (String) -> Unit,
    onDeleteComment: (Long) -> Unit,
    onFlagComment: (commentId: Long, category: String, reason: String) -> Unit,
    onUserClick: (userId: Long, slug: String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var flaggingCommentId by remember { mutableStateOf<Long?>(null) }

    flaggingCommentId?.let { targetId ->
        var selectedCategory by remember { mutableStateOf("spam") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { flaggingCommentId = null },
            title = { Text("Báo cáo bình luận", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("spam" to "Spam", "threats" to "Đe dọa", "doxxing" to "Lộ thông tin", "other" to "Khác").forEach { (key, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { selectedCategory = key }
                        ) {
                            RadioButton(selected = selectedCategory == key, onClick = { selectedCategory = key })
                            Text(label)
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Lý do chi tiết (tùy chọn)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onFlagComment(targetId, selectedCategory, reason.ifBlank { selectedCategory })
                    flaggingCommentId = null
                }) { Text("Gửi báo cáo") }
            },
            dismissButton = {
                TextButton(onClick = { flaggingCommentId = null }) { Text("Hủy") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Bình luận (${comments.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            if (isLoggedIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Viết bình luận...") },
                        maxLines = 3,
                        enabled = !isPosting,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        enabled = draft.isNotBlank() && !isPosting,
                        onClick = {
                            onPostComment(draft)
                            draft = ""
                        }
                    ) {
                        if (isPosting) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi")
                    }
                }
            } else {
                Text(
                    "Nhập Auth Token ở Hồ sơ để gửi bình luận.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            if (comments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Chưa có bình luận nào", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(comments, key = { it.id }) { comment ->
                        val poster = comment.poster
                        val isMine = isLoggedIn && !currentUsername.isNullOrBlank() &&
                            poster?.username.equals(currentUsername, ignoreCase = true)
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = poster?.username ?: "Ẩn danh",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.clickable(enabled = poster?.id != null) {
                                            val uid = poster?.id ?: return@clickable
                                            onUserClick(uid, poster.slug ?: poster.username ?: "user")
                                        }
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        comment.postDate?.let { ts ->
                                            Text(
                                                text = formatRelativeTime(ts * 1000L),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isMine) {
                                            IconButton(
                                                onClick = { onDeleteComment(comment.id) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Xóa bình luận",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        } else if (isLoggedIn) {
                                            IconButton(
                                                onClick = { flaggingCommentId = comment.id },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Flag,
                                                    contentDescription = "Báo cáo",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(comment.body, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (hasMore) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                } else {
                                    TextButton(onClick = onLoadMore) {
                                        Text("Tải thêm bình luận")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PublicUserProfileDialog(
    profile: NhentaiPublicUserProfileDto?,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = profile?.username ?: "Hồ sơ người dùng",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (profile != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("User ID: #${profile.id}", style = MaterialTheme.typography.bodySmall)
                    profile.dateJoined?.let { ts ->
                        val joined = remember(ts) {
                            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(ts * 1000L))
                        }
                        Text("Tham gia: $joined", style = MaterialTheme.typography.bodySmall)
                    }
                    profile.about?.takeIf { it.isNotBlank() }?.let { about ->
                        Text("Giới thiệu: $about", style = MaterialTheme.typography.bodySmall)
                    }
                    profile.favoriteTags?.takeIf { it.isNotBlank() }?.let { fav ->
                        Text("Tag yêu thích: $fav", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}

@Composable
internal fun SuggestionsDialog(
    suggestions: List<NhentaiSuggestionDto>,
    isLoading: Boolean,
    isLoggedIn: Boolean,
    onVote: (suggestionId: String, vote: Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đề xuất sửa Tag (GTS)", fontWeight = FontWeight.Bold) },
        text = {
            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (suggestions.isEmpty()) {
                Text("Chưa có đề xuất sửa tag nào cho truyện này.")
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(suggestions, key = { it.id }) { s ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${if (s.action == "remove") "− Bỏ" else "+ Thêm"}: ${s.tag?.name ?: "?"}",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = "Trạng thái: ${s.status} • Điểm: ${s.score}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isLoggedIn) {
                                    Row {
                                        IconButton(onClick = { onVote(s.id, 1) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.ThumbUp, contentDescription = "Ủng hộ", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onVote(s.id, -1) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.ThumbDown, contentDescription = "Phản đối", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng") }
        }
    )
}
