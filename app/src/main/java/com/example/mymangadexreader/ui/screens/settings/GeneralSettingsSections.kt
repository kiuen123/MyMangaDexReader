package com.example.mymangadexreader.ui.screens.settings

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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.AppThemeMode
import com.example.mymangadexreader.ui.components.SettingSwitchRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceSection(
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit
) {
    Text(
        "Chế độ màu",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val options = listOf(
            AppThemeMode.SYSTEM to "Hệ thống",
            AppThemeMode.LIGHT to "Sáng",
            AppThemeMode.DARK to "Tối",
            AppThemeMode.AMOLED to "AMOLED Đen"
        )
        options.forEach { (mode, label) ->
            FilterChip(
                selected = themeMode == mode,
                onClick = { onThemeModeChange(mode) },
                label = { Text(label) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LanguageContentSection(
    languageFlag: String,
    languageDisplayName: String,
    selectedRatings: Set<String>,
    onOpenLanguagePicker: () -> Unit,
    onRatingsChange: (Set<String>) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenLanguagePicker() }
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("Ngôn ngữ dịch mặc định", fontWeight = FontWeight.Medium)
            Text(
                "$languageFlag $languageDisplayName",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        TextButton(onClick = onOpenLanguagePicker) {
            Text("Thay đổi")
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    Text("Phân loại nội dung hiển thị", fontWeight = FontWeight.Medium)
    Spacer(modifier = Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val ratingOptions = listOf(
            "safe" to "An toàn (Safe)",
            "suggestive" to "Nhạy cảm nhẹ",
            "erotica" to "18+ (Erotica)"
        )
        ratingOptions.forEach { (key, label) ->
            val selected = key in selectedRatings
            FilterChip(
                selected = selected,
                onClick = {
                    val next = if (selected) selectedRatings - key else selectedRatings + key
                    val finalSet = if (next.isEmpty()) setOf("safe") else next
                    onRatingsChange(finalSet)
                },
                label = { Text(label) }
            )
        }
    }
}

@Composable
internal fun ReaderDefaultsSection(
    readingMode: String,
    readingDirection: String,
    dataSaver: Boolean,
    volumeKeyNav: Boolean,
    keepScreenOn: Boolean,
    autoCropBorders: Boolean,
    syncReadingMarkers: Boolean,
    onReadingModeChange: (String) -> Unit,
    onReadingDirectionChange: (String) -> Unit,
    onDataSaverChange: (Boolean) -> Unit,
    onVolumeKeyNavChange: (Boolean) -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onAutoCropBordersChange: (Boolean) -> Unit,
    onSyncReadingMarkersChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Chế độ đọc", fontWeight = FontWeight.Medium)
        FilledTonalButton(onClick = {
            onReadingModeChange(if (readingMode == "SCROLL") "PAGE" else "SCROLL")
        }) {
            Text(if (readingMode == "SCROLL") "Cuộn dọc" else "Lật trang")
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Hướng lật trang", fontWeight = FontWeight.Medium)
        FilledTonalButton(onClick = {
            onReadingDirectionChange(if (readingDirection == "LTR") "RTL" else "LTR")
        }) {
            Text(if (readingDirection == "LTR") "Trái → Phải" else "Phải → Trái")
        }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    SettingSwitchRow(
        title = "Tiết kiệm dữ liệu (Data Saver)",
        subtitle = "Tải ảnh chất lượng nhẹ hơn",
        checked = dataSaver,
        onCheckedChange = onDataSaverChange
    )
    SettingSwitchRow(
        title = "Chuyển trang bằng nút âm lượng",
        subtitle = "Dùng phím +/- để sang trang khi đọc",
        checked = volumeKeyNav,
        onCheckedChange = onVolumeKeyNavChange
    )
    SettingSwitchRow(
        title = "Giữ màn hình luôn sáng",
        subtitle = "Không tự tắt màn hình trong trình đọc",
        checked = keepScreenOn,
        onCheckedChange = onKeepScreenOnChange
    )
    SettingSwitchRow(
        title = "Tự cắt viền trắng",
        subtitle = "Loại bỏ khoảng trắng dư ở mép trang truyện",
        checked = autoCropBorders,
        onCheckedChange = onAutoCropBordersChange
    )
    SettingSwitchRow(
        title = "Đồng bộ đã đọc lên MangaDex",
        subtitle = "Tự động đánh dấu chương đã đọc trên tài khoản",
        checked = syncReadingMarkers,
        onCheckedChange = onSyncReadingMarkersChange
    )
}
