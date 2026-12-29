package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.secret.NhentaiApiKeyDto
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.NhentaiSessionDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountSecurityManagementDialog(
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tabIndex by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var keys by remember { mutableStateOf<List<NhentaiApiKeyDto>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<NhentaiSessionDto>>(emptyList()) }
    var newKeyName by remember { mutableStateOf("") }
    var createdKeySecret by remember { mutableStateOf<String?>(null) }

    fun reload() {
        isLoading = true
        error = null
        scope.launch {
            if (tabIndex == 0) {
                when (val res = NhentaiRepository.getApiKeys()) {
                    is NhentaiResult.Success -> keys = res.data
                    is NhentaiResult.Error -> error = res.message
                }
            } else {
                when (val res = NhentaiRepository.getAuthSessions()) {
                    is NhentaiResult.Success -> sessions = res.data
                    is NhentaiResult.Error -> error = res.message
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(tabIndex) {
        reload()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("API Key & Phiên đăng nhập", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryTabRow(selectedTabIndex = tabIndex) {
                    Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("API Keys") })
                    Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Phiên") })
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                } else if (error != null) {
                    Text(error ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                } else if (tabIndex == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newKeyName,
                            onValueChange = { newKeyName = it },
                            label = { Text("Tên Key mới") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = newKeyName.isNotBlank(),
                            onClick = {
                                val label = newKeyName.trim()
                                newKeyName = ""
                                scope.launch {
                                    when (val res = NhentaiRepository.createApiKey(label)) {
                                        is NhentaiResult.Success -> {
                                            createdKeySecret = res.data.key
                                            reload()
                                        }
                                        is NhentaiResult.Error -> onMessage(res.message)
                                    }
                                }
                            }
                        ) { Text("Tạo") }
                    }

                    createdKeySecret?.let { sec ->
                        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Key mới: $sec",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(keys, key = { it.id }) { k ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(k.name.ifBlank { k.id }, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                        k.prefix?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                    }
                                    IconButton(onClick = {
                                        scope.launch {
                                            when (val res = NhentaiRepository.revokeApiKey(k.id)) {
                                                is NhentaiResult.Success -> {
                                                    onMessage("Đã thu hồi API Key")
                                                    reload()
                                                }
                                                is NhentaiResult.Error -> onMessage(res.message)
                                            }
                                        }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Thu hồi", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                when (val res = NhentaiRepository.logoutAllSessions()) {
                                    is NhentaiResult.Success -> {
                                        onMessage("Đã đăng xuất tất cả phiên")
                                        reload()
                                    }
                                    is NhentaiResult.Error -> onMessage(res.message)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Đăng xuất tất cả thiết bị khác")
                    }

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sessions, key = { it.id }) { s ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = (s.userAgent ?: s.id).take(48),
                                            fontWeight = if (s.current) FontWeight.Bold else FontWeight.Medium,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = buildString {
                                                s.ipAddress?.let { append(it) }
                                                if (s.current) append(" • Hiện tại")
                                            }.ifBlank { s.id },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!s.current) {
                                        IconButton(onClick = {
                                            scope.launch {
                                                when (val res = NhentaiRepository.revokeSession(s.id)) {
                                                    is NhentaiResult.Success -> {
                                                        onMessage("Đã thu hồi phiên")
                                                        reload()
                                                    }
                                                    is NhentaiResult.Error -> onMessage(res.message)
                                                }
                                            }
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Thu hồi", tint = MaterialTheme.colorScheme.error)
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

@Composable
internal fun EnableEncryptedBackupDialog(
    onDismiss: () -> Unit,
    onConfirm: suspend (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    val tooShort = password.length < 8
    val mismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val canConfirm = !isSaving && !tooShort && password == confirmPassword

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Bật sao lưu mã hóa", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Quên mật khẩu này thì không thể khôi phục. Không nên trùng với mật khẩu mở khóa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Mật khẩu sao lưu (tối thiểu 8 ký tự)") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Nhập lại mật khẩu sao lưu") },
                    singleLine = true,
                    enabled = !isSaving,
                    isError = mismatch,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                if (mismatch) {
                    Text(
                        text = "Hai mật khẩu chưa khớp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canConfirm,
                onClick = {
                    isSaving = true
                    scope.launch {
                        try {
                            onConfirm(password)
                        } finally {
                            isSaving = false
                        }
                    }
                }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đang bật...")
                } else {
                    Text("Bật")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}

@Composable
internal fun RestoreEncryptedBackupDialog(
    isRestoring: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Khôi phục từ file mã hóa", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Mật khẩu sao lưu") },
                singleLine = true,
                enabled = !isRestoring,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = !isRestoring && password.isNotEmpty(),
                onClick = { onConfirm(password) }
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Đang khôi phục...")
                } else {
                    Text("Khôi phục")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isRestoring, onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
