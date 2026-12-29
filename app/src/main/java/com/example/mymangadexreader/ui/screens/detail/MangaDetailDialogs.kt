package com.example.mymangadexreader.ui.screens.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.model.CoverData
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.model.buildCoverUrl

@Composable
internal fun MdListSelectionDialog(
    mangaId: String,
    userLists: List<MdListData>,
    isLoading: Boolean,
    error: String?,
    onToggleList: (String) -> Unit,
    onCreateList: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateInline by remember { mutableStateOf(false) }
    var newListName by remember { mutableStateOf("") }
    var isPublic by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thêm vào danh sách") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    when {
                        isLoading && userLists.isEmpty() -> {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        }
                        error != null -> {
                            Text(error, color = MaterialTheme.colorScheme.error)
                        }
                        userLists.isEmpty() -> {
                            Text("Bạn chưa có danh sách nào.")
                        }
                        else -> {
                            LazyColumn {
                                items(userLists) { list ->
                                    val isInList = list.relationships
                                        .any { it.type == "manga" && it.id == mangaId }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleList(list.id) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isInList,
                                            onCheckedChange = { onToggleList(list.id) }
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = list.attributes.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))

                if (showCreateInline) {
                    OutlinedTextField(
                        value = newListName,
                        onValueChange = { newListName = it },
                        label = { Text("Tên danh sách mới") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = isPublic, onCheckedChange = { isPublic = it })
                            Text("Công khai", style = MaterialTheme.typography.bodySmall)
                        }
                        Row {
                            TextButton(onClick = { showCreateInline = false }) { Text("Hủy") }
                            Button(
                                onClick = {
                                    onCreateList(newListName, if (isPublic) "public" else "private")
                                    newListName = ""
                                    isPublic = false
                                    showCreateInline = false
                                },
                                enabled = newListName.isNotBlank()
                            ) {
                                Text("Tạo")
                            }
                        }
                    }
                } else {
                    TextButton(onClick = { showCreateInline = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tạo danh sách mới")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Xong") }
        }
    )
}

@Composable
internal fun RatingPickerDialog(
    currentRating: Int?,
    onSelectRating: (Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var selected by remember { mutableIntStateOf(currentRating ?: 8) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chấm điểm truyện") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "$selected / 10 ⭐",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = selected.toFloat(),
                    onValueChange = { selected = it.toInt().coerceIn(1, 10) },
                    valueRange = 1f..10f,
                    steps = 8
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("1 (Rất tệ)", style = MaterialTheme.typography.labelSmall)
                    Text("10 (Tuyệt vời)", style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSelectRating(selected) }) {
                Text("Gửi đánh giá")
            }
        },
        dismissButton = {
            Row {
                if (currentRating != null) {
                    TextButton(
                        onClick = { onSelectRating(null) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Xóa")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        }
    )
}

@Composable
internal fun CoverGalleryDialog(
    mangaId: String,
    mangaTitle: String,
    covers: List<CoverData>,
    isLoading: Boolean,
    onSaveCover: (url: String, volLabel: String) -> Unit,
    onShareCover: (url: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCover by remember { mutableStateOf<CoverData?>(null) }

    if (selectedCover != null) {
        val cover = selectedCover!!
        val fullUrl = "https://uploads.mangadex.org/covers/$mangaId/${cover.attributes.fileName}"
        val volLabel = cover.attributes.volume?.let { "Vol.$it" } ?: "Bìa"
        AlertDialog(
            onDismissRequest = { selectedCover = null },
            title = { Text("$mangaTitle • $volLabel", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = fullUrl,
                        contentDescription = volLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    if (!cover.attributes.description.isNullOrBlank()) {
                        Text(
                            text = cover.attributes.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { onSaveCover(fullUrl, volLabel) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Lưu ảnh")
                        }
                        OutlinedButton(
                            onClick = { onShareCover(fullUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Chia sẻ")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedCover = null }) { Text("Đóng") }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Thư viện ảnh bìa") },
        text = {
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 440.dp)) {
                when {
                    isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    covers.isEmpty() -> Text(
                        "Không có ảnh bìa nào.",
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(covers, key = { it.id }) { cover ->
                                val thumbUrl = buildCoverUrl(mangaId, cover.attributes.fileName, 256)
                                val volLabel = cover.attributes.volume?.let { "Vol.$it" } ?: "Không rõ tập"
                                Card(
                                    onClick = { selectedCover = cover },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Box {
                                        AsyncImage(
                                            model = thumbUrl,
                                            contentDescription = volLabel,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(2f / 3f)
                                        )
                                        Surface(
                                            color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.65f),
                                            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                                        ) {
                                            Text(
                                                text = volLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = androidx.compose.ui.graphics.Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                            )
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
