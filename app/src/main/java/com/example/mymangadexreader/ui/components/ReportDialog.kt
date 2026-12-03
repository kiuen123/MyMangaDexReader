package com.example.mymangadexreader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.ReportReasonData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.launch

@Composable
fun ReportDialog(
    category: String,
    objectId: String,
    targetLabel: String,
    onLoginClick: () -> Unit = {},
    onResultMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val isLoggedIn = TokenManager.isLoggedIn()
    if (!isLoggedIn) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Yêu cầu đăng nhập") },
            text = { Text("Bạn cần đăng nhập MangaDex để gửi báo cáo lỗi.") },
            confirmButton = {
                Button(onClick = {
                    onDismiss()
                    onLoginClick()
                }) { Text("Đăng nhập") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Hủy") }
            }
        )
        return
    }

    var reasons by remember { mutableStateOf<List<ReportReasonData>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedReason by remember { mutableStateOf<ReportReasonData?>(null) }
    var details by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(category) {
        isLoading = true
        loadError = null
        when (val res = MangaRepository.getReportReasons(category)) {
            is Result.Success -> {
                reasons = res.data
                selectedReason = res.data.firstOrNull()
                isLoading = false
            }
            is Result.Error -> {
                loadError = res.message
                isLoading = false
            }
            else -> isLoading = false
        }
    }

    val requiresDetails = selectedReason?.attributes?.detailsRequired == true
    val canSubmit = !isLoading && !isSubmitting && selectedReason != null &&
        (!requiresDetails || details.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Báo lỗi: $targetLabel", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    }
                    loadError != null -> {
                        Text(loadError ?: "Lỗi", color = MaterialTheme.colorScheme.error)
                    }
                    else -> {
                        Text("Chọn lý do:", style = MaterialTheme.typography.labelLarge)
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
                            items(reasons, key = { it.id }) { reason ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedReason = reason }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedReason?.id == reason.id,
                                        onClick = { selectedReason = reason }
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = reason.attributes.getReasonText(),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = details,
                            onValueChange = { details = it },
                            label = {
                                Text(if (requiresDetails) "Mô tả chi tiết (bắt buộc)" else "Mô tả chi tiết (tùy chọn)")
                            },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = {
                    val reason = selectedReason ?: return@Button
                    scope.launch {
                        isSubmitting = true
                        val res = MangaRepository.submitReport(
                            category = category,
                            reasonId = reason.id,
                            objectId = objectId,
                            details = details
                        )
                        isSubmitting = false
                        when (res) {
                            is Result.Success -> {
                                onResultMessage("Đã gửi báo cáo lên MangaDex")
                                onDismiss()
                            }
                            is Result.Error -> onResultMessage(res.message)
                            else -> {}
                        }
                    }
                }
            ) {
                Text(if (isSubmitting) "Đang gửi..." else "Gửi báo cáo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
