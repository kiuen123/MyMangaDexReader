package com.example.mymangadexreader.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.BuildConfig
import com.example.mymangadexreader.ui.components.SettingSwitchRow

@Composable
internal fun SecuritySection(
    appLockEnabled: Boolean,
    hideInRecents: Boolean,
    onAppLockEnabledChange: (Boolean) -> Unit,
    onHideInRecentsChange: (Boolean) -> Unit
) {
    SettingSwitchRow(
        title = "Khóa ứng dụng (Vân tay / PIN)",
        subtitle = "Yêu cầu xác thực thiết bị khi mở ứng dụng",
        checked = appLockEnabled,
        onCheckedChange = onAppLockEnabledChange
    )
    SettingSwitchRow(
        title = "Ẩn nội dung trong đa nhiệm",
        subtitle = "Che màn hình xem trước và chặn chụp ảnh màn hình (FLAG_SECURE)",
        checked = hideInRecents,
        onCheckedChange = onHideInRecentsChange
    )
}

@Composable
internal fun PrivateModeSection(
    autoLockOnBg: Boolean,
    onAutoLockOnBgChange: (Boolean) -> Unit,
    onOpenSecretMode: () -> Unit,
    onChangePasswordClick: () -> Unit,
    onLockNowClick: () -> Unit
) {
    SettingSwitchRow(
        title = "Tự khóa khi thu nhỏ ứng dụng",
        subtitle = "Tự động quay về chế độ bình thường khi chuyển sang app khác",
        checked = autoLockOnBg,
        onCheckedChange = onAutoLockOnBgChange
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onOpenSecretMode,
            modifier = Modifier.weight(1f)
        ) {
            Text("Mở kho")
        }
        OutlinedButton(
            onClick = onChangePasswordClick,
            modifier = Modifier.weight(1f)
        ) {
            Text("Đổi mật khẩu")
        }
    }
    Spacer(modifier = Modifier.height(6.dp))
    OutlinedButton(
        onClick = onLockNowClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Khóa & Về bình thường ngay")
    }
}

@Composable
internal fun AppUpdateSection(
    autoCheckAppUpdate: Boolean,
    isCheckingAppUpdate: Boolean,
    onVersionClick: () -> Unit,
    onAutoCheckAppUpdateChange: (Boolean) -> Unit,
    onCheckUpdateNowClick: () -> Unit
) {
    Text(
        text = "Phiên bản hiện tại: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onVersionClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp)
    )
    Spacer(modifier = Modifier.height(6.dp))
    SettingSwitchRow(
        title = "Tự kiểm tra khi mở ứng dụng",
        subtitle = "Thông báo khi có bản phát hành mới trên GitHub",
        checked = autoCheckAppUpdate,
        onCheckedChange = onAutoCheckAppUpdateChange
    )
    Spacer(modifier = Modifier.height(10.dp))
    Button(
        onClick = onCheckUpdateNowClick,
        enabled = !isCheckingAppUpdate,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (isCheckingAppUpdate) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Đang kiểm tra...")
        } else {
            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Kiểm tra cập nhật ngay")
        }
    }
}
