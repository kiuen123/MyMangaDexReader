package com.example.mymangadexreader.ui.screens.secret

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.mymangadexreader.data.secret.PasswordVerifyResult
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SecretAuthDialogMode {
    SETUP,
    UNLOCK,
    CHANGE_PASSWORD
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}

private fun canUseBiometricOrCredential(context: Context): Int? {
    val manager = BiometricManager.from(context)
    val bio = BiometricManager.Authenticators.BIOMETRIC_STRONG or
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    if (manager.canAuthenticate(bio) == BiometricManager.BIOMETRIC_SUCCESS) {
        return bio
    }
    val deviceCred = BiometricManager.Authenticators.DEVICE_CREDENTIAL
    if (manager.canAuthenticate(deviceCred) == BiometricManager.BIOMETRIC_SUCCESS) {
        return deviceCred
    }
    return null
}

private fun launchSecretBiometricPrompt(
    activity: FragmentActivity,
    allowedAuthenticators: Int,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    SecretModeManager.suppressNextAutoLock()
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    onError(errString.toString())
                }
            }
        }
    )

    val builder = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Xác thực khu vực riêng tư")
        .setSubtitle("Dùng sinh trắc học hoặc nhập mật khẩu riêng")
        .setAllowedAuthenticators(allowedAuthenticators)

    if ((allowedAuthenticators and BiometricManager.Authenticators.DEVICE_CREDENTIAL) == 0) {
        builder.setNegativeButtonText("Dùng mật khẩu")
    }

    runCatching {
        prompt.authenticate(builder.build())
    }.onFailure { err ->
        onError(err.localizedMessage ?: "Không thể mở xác thực sinh trắc học")
    }
}

@Composable
fun SecretUnlockDialog(
    mode: SecretAuthDialogMode,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val supportedAuth = remember(context) { canUseBiometricOrCredential(context) }

    var currentPassword by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var allowBiometric by remember { mutableStateOf(SecretAuthManager.biometricEnabled) }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val triggerBiometric: () -> Unit = {
        if (!isSubmitting && activity != null && supportedAuth != null) {
            launchSecretBiometricPrompt(
                activity = activity,
                allowedAuthenticators = supportedAuth,
                onSuccess = {
                    SecretModeManager.unlockWithBiometricSucceeded()
                    onSuccess()
                },
                onError = { msg -> errorMessage = msg }
            )
        }
    }

    LaunchedEffect(mode) {
        if (mode == SecretAuthDialogMode.UNLOCK &&
            SecretAuthManager.biometricEnabled &&
            supportedAuth != null &&
            activity != null
        ) {
            triggerBiometric()
        }
    }

    val submitAction: () -> Unit = submit@{
        if (isSubmitting) return@submit
        errorMessage = null
        val pwd = password
        val confirmPwd = confirmPassword
        val curPwd = currentPassword
        val bio = allowBiometric
        when (mode) {
            SecretAuthDialogMode.SETUP -> {
                when {
                    pwd.length < 4 -> errorMessage = "Mật khẩu phải có ít nhất 4 ký tự"
                    pwd != confirmPwd -> errorMessage = "Mật khẩu xác nhận không khớp"
                    else -> {
                        isSubmitting = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.Default) {
                                    SecretAuthManager.setPassword(pwd)
                                }
                                coroutineContext.ensureActive()
                                SecretAuthManager.biometricEnabled = bio
                                SecretModeManager.markUnlocked()
                                onSuccess()
                            } finally {
                                isSubmitting = false
                            }
                        }
                    }
                }
            }

            SecretAuthDialogMode.UNLOCK -> {
                if (pwd.isBlank()) {
                    errorMessage = "Vui lòng nhập mật khẩu"
                } else {
                    isSubmitting = true
                    scope.launch {
                        try {
                            val res = withContext(Dispatchers.Default) {
                                SecretAuthManager.verifyPassword(pwd)
                            }
                            coroutineContext.ensureActive()
                            when (res) {
                                PasswordVerifyResult.Success -> {
                                    SecretModeManager.markUnlocked()
                                    onSuccess()
                                }
                                is PasswordVerifyResult.WrongPassword ->
                                    errorMessage = "Sai mật khẩu (còn ${res.attemptsRemaining} lần thử)"
                                is PasswordVerifyResult.LockedOut ->
                                    errorMessage = "Nhập sai quá nhiều lần. Thử lại sau ${res.remainingSeconds} giây"
                                PasswordVerifyResult.NotConfigured ->
                                    errorMessage = "Chưa thiết lập mật khẩu"
                            }
                        } finally {
                            isSubmitting = false
                        }
                    }
                }
            }

            SecretAuthDialogMode.CHANGE_PASSWORD -> {
                if (curPwd.isBlank()) {
                    errorMessage = "Vui lòng nhập mật khẩu hiện tại"
                } else {
                    isSubmitting = true
                    scope.launch {
                        try {
                            val currentOk = withContext(Dispatchers.Default) {
                                SecretAuthManager.verifyPassword(curPwd) is PasswordVerifyResult.Success
                            }
                            coroutineContext.ensureActive()
                            when {
                                !currentOk -> errorMessage = "Mật khẩu hiện tại không đúng"
                                pwd.length < 4 -> errorMessage = "Mật khẩu mới phải có ít nhất 4 ký tự"
                                pwd != confirmPwd -> errorMessage = "Mật khẩu xác nhận không khớp"
                                else -> {
                                    withContext(Dispatchers.Default) {
                                        SecretAuthManager.setPassword(pwd)
                                    }
                                    coroutineContext.ensureActive()
                                    SecretAuthManager.biometricEnabled = bio
                                    onSuccess()
                                }
                            }
                        } finally {
                            isSubmitting = false
                        }
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (mode == SecretAuthDialogMode.UNLOCK) Icons.Default.Lock else Icons.Default.Key,
                contentDescription = null
            )
        },
        title = {
            Text(
                text = when (mode) {
                    SecretAuthDialogMode.SETUP -> "Thiết lập mật khẩu riêng tư"
                    SecretAuthDialogMode.UNLOCK -> "Xác thực mở khóa"
                    SecretAuthDialogMode.CHANGE_PASSWORD -> "Đổi mật khẩu riêng tư"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when (mode) {
                        SecretAuthDialogMode.SETUP ->
                            "Tạo mật khẩu riêng để mở khu vực ẩn. Khi tắt ứng dụng sẽ tự động quay về chế độ bình thường."
                        SecretAuthDialogMode.UNLOCK ->
                            "Nhập mật khẩu riêng hoặc xác thực sinh trắc học để tiếp tục."
                        SecretAuthDialogMode.CHANGE_PASSWORD ->
                            "Nhập mật khẩu hiện tại và đặt mật khẩu mới."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!SecretAuthManager.isSecureStorageAvailable) {
                    Text(
                        text = "Thiết bị không mở được kho mã hóa. Đăng nhập, lịch sử và cài đặt riêng tư mới sẽ mất khi đóng ứng dụng.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (mode == SecretAuthDialogMode.CHANGE_PASSWORD) {
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it; errorMessage = null },
                        label = { Text("Mật khẩu hiện tại") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorMessage = null },
                    label = {
                        Text(
                            if (mode == SecretAuthDialogMode.UNLOCK) "Mật khẩu"
                            else "Mật khẩu mới (tối thiểu 4 ký tự)"
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Ẩn mật khẩu" else "Hiện mật khẩu"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (mode == SecretAuthDialogMode.UNLOCK) ImeAction.Done else ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!isSubmitting && mode == SecretAuthDialogMode.UNLOCK) submitAction() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (mode == SecretAuthDialogMode.SETUP || mode == SecretAuthDialogMode.CHANGE_PASSWORD) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; errorMessage = null },
                        label = { Text("Xác nhận mật khẩu") },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { if (!isSubmitting) submitAction() }),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (supportedAuth != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Cho phép mở bằng sinh trắc học",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = allowBiometric,
                                onCheckedChange = { allowBiometric = it }
                            )
                        }
                    }
                }

                if (mode == SecretAuthDialogMode.UNLOCK && SecretAuthManager.biometricEnabled && supportedAuth != null) {
                    OutlinedButton(
                        onClick = triggerBiometric,
                        enabled = !isSubmitting,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Xác thực sinh trắc học")
                    }
                }

                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = submitAction, enabled = !isSubmitting) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    when (mode) {
                        SecretAuthDialogMode.SETUP -> "Lưu & Mở"
                        SecretAuthDialogMode.UNLOCK -> "Mở khóa"
                        SecretAuthDialogMode.CHANGE_PASSWORD -> "Cập nhật"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        }
    )
}
