package com.example.mymangadexreader.ui.screens.secret

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.data.secret.NhentaiErrorKind
import com.example.mymangadexreader.data.secret.NhentaiRepository
import com.example.mymangadexreader.data.secret.NhentaiResult
import com.example.mymangadexreader.data.secret.SecretAuthManager
import kotlinx.coroutines.launch

@Composable
fun NhentaiAuthDialog(
    onDismiss: () -> Unit,
    onAuthenticated: (username: String?) -> Unit,
    onOpenCloudflareWebView: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tokenInput by remember { mutableStateOf(SecretAuthManager.getNhentaiToken().orEmpty()) }
    var refreshInput by remember { mutableStateOf(SecretAuthManager.getNhentaiRefreshToken().orEmpty()) }
    var cfInput by remember { mutableStateOf(SecretAuthManager.getCfClearance().orEmpty()) }
    var showAdvanced by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var needsCloudflare by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        icon = { Icon(Icons.Default.Key, contentDescription = null) },
        title = { Text("Đồng bộ Auth Token", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Dán API Key (nhk_...) hoặc Auth Token từ tài khoản để đồng bộ Hồ sơ, Yêu thích, Blacklist và Bình luận.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it; errorMessage = null; needsCloudflare = false },
                    label = { Text("Auth Token / API Key") },
                    placeholder = { Text("nhk_...") },
                    singleLine = true,
                    enabled = !isVerifying,
                    modifier = Modifier.fillMaxWidth()
                )

                if (BuildConfig.DEBUG && BuildConfig.NHENTAI_TEST_API_KEY.isNotBlank()) {
                    AssistChip(
                        onClick = {
                            tokenInput = BuildConfig.NHENTAI_TEST_API_KEY
                            errorMessage = null
                        },
                        label = { Text("Điền nhanh Test Key (Debug)") },
                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tùy chọn nâng cao (Refresh Token / cf_clearance)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = refreshInput,
                            onValueChange = { refreshInput = it },
                            label = { Text("Refresh Token (tùy chọn)") },
                            singleLine = true,
                            enabled = !isVerifying,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = cfInput,
                            onValueChange = { cfInput = it },
                            label = { Text("Cookie cf_clearance (tùy chọn)") },
                            singleLine = true,
                            enabled = !isVerifying,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (needsCloudflare) {
                    OutlinedButton(
                        onClick = onOpenCloudflareWebView,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Xác thực Cloudflare qua WebView")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isVerifying,
                onClick = {
                    val clean = SecretAuthManager.sanitizeTokenInput(tokenInput)
                    if (clean.isBlank()) {
                        errorMessage = "Vui lòng nhập Auth Token"
                        return@Button
                    }
                    if (cfInput.isNotBlank()) {
                        SecretAuthManager.saveCloudflareSession(cfInput, null)
                    }
                    isVerifying = true
                    errorMessage = null
                    needsCloudflare = false
                    scope.launch {
                        when (val res = NhentaiRepository.verifyAndSaveToken(clean, refreshInput)) {
                            is NhentaiResult.Success -> {
                                isVerifying = false
                                onAuthenticated(res.data.username ?: res.data.slug)
                            }
                            is NhentaiResult.Error -> {
                                isVerifying = false
                                errorMessage = res.message
                                needsCloudflare = res.kind == NhentaiErrorKind.CLOUDFLARE
                            }
                        }
                    }
                }
            ) {
                if (isVerifying) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (isVerifying) "Đang kiểm tra..." else "Lưu & Đồng bộ")
            }
        },
        dismissButton = {
            TextButton(enabled = !isVerifying, onClick = onDismiss) {
                Text("Đóng")
            }
        }
    )
}
