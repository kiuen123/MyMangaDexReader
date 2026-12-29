package com.example.mymangadexreader.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

@Composable
fun LoginRequiredDialog(
    message: String,
    onLogin: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "Để sau"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yêu cầu đăng nhập") },
        text = { Text(message) },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                onLogin()
            }) { Text("Đăng nhập") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
        }
    )
}
