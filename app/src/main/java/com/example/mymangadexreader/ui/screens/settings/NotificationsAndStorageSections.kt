package com.example.mymangadexreader.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.example.mymangadexreader.ui.components.SettingSwitchRow
import com.example.mymangadexreader.ui.util.formatBytes

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotificationsSection(
    bgUpdatesEnabled: Boolean,
    bgIntervalHours: Long,
    onBgUpdatesEnabledChange: (Boolean) -> Unit,
    onBgIntervalHoursChange: (Long) -> Unit
) {
    SettingSwitchRow(
        title = "Tự động kiểm tra nền",
        subtitle = "Kiểm tra truyện theo dõi định kỳ bằng WorkManager",
        checked = bgUpdatesEnabled,
        onCheckedChange = onBgUpdatesEnabledChange
    )
    if (bgUpdatesEnabled) {
        Spacer(modifier = Modifier.height(6.dp))
        Text("Chu kỳ kiểm tra", style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(6L, 12L, 24L).forEach { hours ->
                FilterChip(
                    selected = bgIntervalHours == hours,
                    onClick = { onBgIntervalHoursChange(hours) },
                    label = { Text("${hours} giờ") }
                )
            }
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
@Composable
internal fun StorageSection(
    autoDeleteOffline: Boolean,
    autoDownloadNew: Boolean,
    downloadWifiOnly: Boolean,
    downloadChargingOnly: Boolean,
    onDownloadsClick: () -> Unit,
    onAutoDeleteOfflineChange: (Boolean) -> Unit,
    onAutoDownloadNewChange: (Boolean) -> Unit,
    onDownloadWifiOnlyChange: (Boolean) -> Unit,
    onDownloadChargingOnlyChange: (Boolean) -> Unit,
    onCacheCleared: () -> Unit
) {
    val context = LocalContext.current
    var cacheSizeBytes by remember { mutableLongStateOf(getCoilCacheSizeBytes(context)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onDownloadsClick() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("Quản lý truyện đã tải", fontWeight = FontWeight.Medium)
            Text(
                "Xem và xóa các chương đã lưu offline",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onDownloadsClick) {
            Text("Mở")
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    SettingSwitchRow(
        title = "Tự động xóa chương offline khi đọc xong",
        subtitle = "Xóa file tải về sau khi đọc tới trang cuối và thoát",
        checked = autoDeleteOffline,
        onCheckedChange = onAutoDeleteOfflineChange
    )
    SettingSwitchRow(
        title = "Tự tải chương mới (Thư viện / MDList)",
        subtitle = "Tự động tải chương mới nhất khi kiểm tra nền phát hiện cập nhật",
        checked = autoDownloadNew,
        onCheckedChange = onAutoDownloadNewChange
    )
    SettingSwitchRow(
        title = "Chỉ tải khi dùng Wi-Fi",
        subtitle = "Tiết kiệm dữ liệu di động khi tải chương",
        checked = downloadWifiOnly,
        onCheckedChange = onDownloadWifiOnlyChange
    )
    SettingSwitchRow(
        title = "Chỉ tải khi đang sạc",
        subtitle = "Hạn chế hao pin khi tải hàng loạt chương",
        checked = downloadChargingOnly,
        onCheckedChange = onDownloadChargingOnlyChange
    )

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Bộ nhớ đệm ảnh (Coil)", fontWeight = FontWeight.Medium)
            Text(
                formatBytes(cacheSizeBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(
            onClick = {
                context.imageLoader.memoryCache?.clear()
                context.imageLoader.diskCache?.clear()
                cacheSizeBytes = getCoilCacheSizeBytes(context)
                onCacheCleared()
            }
        ) {
            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Xóa cache")
        }
    }
}

@OptIn(ExperimentalCoilApi::class)
private fun getCoilCacheSizeBytes(context: Context): Long {
    return context.imageLoader.diskCache?.size ?: 0L
}
