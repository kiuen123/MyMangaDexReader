package com.example.mymangadexreader.ui.screens.settings

import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.AutoBackupManager
import com.example.mymangadexreader.ui.components.SettingSwitchRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupSection(
    autoBackupEnabled: Boolean,
    autoBackupIntervalHours: Long,
    autoBackupFolderUri: String?,
    hasAutoBackupAccess: Boolean,
    lastAutoBackupAt: Long,
    lastAutoBackupError: String?,
    isAutoBackingUp: Boolean,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onAutoBackupEnabledChange: (Boolean) -> Unit,
    onAutoBackupIntervalHoursChange: (Long) -> Unit,
    onChangeFolderClick: () -> Unit,
    onBackupNowClick: () -> Unit
) {
    Text(
        "Xuất hoặc nhập lịch sử đọc, danh sách chương đã đọc và toàn bộ cài đặt.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = onExportClick,
            modifier = Modifier.weight(1f)
        ) {
            Text("Xuất JSON")
        }
        Button(
            onClick = onImportClick,
            modifier = Modifier.weight(1f)
        ) {
            Text("Nhập JSON")
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

    SettingSwitchRow(
        title = "Tự động sao lưu",
        subtitle = "Lưu định kỳ vào thư mục bạn chọn, giữ 5 bản mới nhất",
        checked = autoBackupEnabled,
        onCheckedChange = onAutoBackupEnabledChange
    )

    if (autoBackupEnabled) {
        Spacer(modifier = Modifier.height(6.dp))
        Text("Chu kỳ sao lưu", style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(24L to "Hằng ngày", 168L to "Hằng tuần").forEach { (hours, label) ->
                FilterChip(
                    selected = autoBackupIntervalHours == hours,
                    onClick = { onAutoBackupIntervalHoursChange(hours) },
                    label = { Text(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("Thư mục sao lưu", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = formatBackupFolderLabel(autoBackupFolderUri),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onChangeFolderClick) {
                Text("Đổi thư mục")
            }
        }

        val statusText = when {
            !hasAutoBackupAccess -> AutoBackupManager.FOLDER_UNAVAILABLE_MESSAGE
            !lastAutoBackupError.isNullOrBlank() -> lastAutoBackupError
            lastAutoBackupAt > 0L -> "Lần gần nhất: ${formatBackupTimestamp(lastAutoBackupAt)}"
            else -> "Chưa sao lưu lần nào"
        }
        val isStatusError = !hasAutoBackupAccess || !lastAutoBackupError.isNullOrBlank()
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.bodySmall,
            color = if (isStatusError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onBackupNowClick,
            enabled = !isAutoBackingUp,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isAutoBackingUp) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đang sao lưu...")
            } else {
                Text("Sao lưu ngay")
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))
    Text(
        "File sao lưu không được mã hóa và chứa lịch sử đọc của bạn.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun formatBackupFolderLabel(uriString: String?): String {
    if (uriString.isNullOrBlank()) return "Chưa chọn thư mục"
    return runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(uriString))
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uriString
}

private fun formatBackupTimestamp(timestamp: Long): String {
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))
}
