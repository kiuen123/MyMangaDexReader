package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.SavedFilterPreset
import com.example.mymangadexreader.data.model.Tag
import com.example.mymangadexreader.ui.viewmodel.MangaDemographic
import com.example.mymangadexreader.ui.viewmodel.MangaOriginalLang
import com.example.mymangadexreader.ui.viewmodel.MangaPubStatus
import com.example.mymangadexreader.ui.viewmodel.MangaSortOption

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun FilterBottomSheet(
    availableTags: List<Tag>,
    savedPresets: List<SavedFilterPreset>,
    initialStatuses: Set<MangaPubStatus>,
    initialTagIds: Set<String>,
    initialExcludedTagIds: Set<String>,
    initialOriginalLanguages: Set<MangaOriginalLang>,
    initialDemographics: Set<MangaDemographic>,
    initialSort: MangaSortOption,
    onApply: (
        Set<MangaPubStatus>,
        Set<String>,
        Set<String>,
        Set<MangaOriginalLang>,
        Set<MangaDemographic>,
        MangaSortOption
    ) -> Unit,
    onSavePreset: (
        String,
        Set<MangaPubStatus>,
        Set<String>,
        Set<String>,
        Set<MangaOriginalLang>,
        Set<MangaDemographic>,
        MangaSortOption
    ) -> Unit,
    onApplyPreset: (SavedFilterPreset) -> Unit,
    onDeletePreset: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStatuses by remember { mutableStateOf(initialStatuses) }
    var selectedTagIds by remember { mutableStateOf(initialTagIds) }
    var excludedTagIds by remember { mutableStateOf(initialExcludedTagIds) }
    var selectedOriginalLanguages by remember { mutableStateOf(initialOriginalLanguages) }
    var selectedDemographics by remember { mutableStateOf(initialDemographics) }
    var selectedSort by remember { mutableStateOf(initialSort) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Lưu bộ lọc") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Tên bộ lọc (vd: Manga Hành động)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePreset(
                            presetName,
                            selectedStatuses,
                            selectedTagIds,
                            excludedTagIds,
                            selectedOriginalLanguages,
                            selectedDemographics,
                            selectedSort
                        )
                        presetName = ""
                        showSavePresetDialog = false
                    },
                    enabled = presetName.isNotBlank()
                ) { Text("Lưu") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Hủy") }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bộ lọc & Sắp xếp",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { showSavePresetDialog = true }) {
                    Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lưu bộ lọc")
                }
            }

            if (savedPresets.isNotEmpty()) {
                Text(
                    text = "Bộ lọc đã lưu",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    savedPresets.forEach { preset ->
                        InputChip(
                            selected = false,
                            onClick = { onApplyPreset(preset) },
                            label = { Text(preset.name) },
                            trailingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "Xóa bộ lọc",
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onDeletePreset(preset.id) }
                                )
                            }
                        )
                    }
                }
            }

            Text(
                text = "Sắp xếp theo",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaSortOption.entries.forEach { option ->
                    FilterChip(
                        selected = selectedSort == option,
                        onClick = { selectedSort = option },
                        label = { Text(option.displayName) }
                    )
                }
            }

            Text(
                text = "Trạng thái phát hành",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaPubStatus.entries.forEach { status ->
                    val isSelected = status in selectedStatuses
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedStatuses = if (isSelected) selectedStatuses - status else selectedStatuses + status
                        },
                        label = { Text(status.displayName) }
                    )
                }
            }

            Text(
                text = "Quốc gia / Ngôn ngữ gốc",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaOriginalLang.entries.forEach { lang ->
                    val isSelected = lang in selectedOriginalLanguages
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedOriginalLanguages = if (isSelected) {
                                selectedOriginalLanguages - lang
                            } else {
                                selectedOriginalLanguages + lang
                            }
                        },
                        label = { Text(lang.displayName) }
                    )
                }
            }

            Text(
                text = "Nhóm độc giả",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MangaDemographic.entries.forEach { demo ->
                    val isSelected = demo in selectedDemographics
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedDemographics = if (isSelected) {
                                selectedDemographics - demo
                            } else {
                                selectedDemographics + demo
                            }
                        },
                        label = { Text(demo.displayName) }
                    )
                }
            }

            if (availableTags.isNotEmpty()) {
                Text(
                    text = "Thể loại (${selectedTagIds.size} chọn • ${excludedTagIds.size} loại trừ)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Chạm 1 lần để chọn, chạm lần 2 để loại trừ, lần 3 để bỏ",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    availableTags.forEach { tag ->
                        val tagName = tag.attributes?.getName().orEmpty()
                        if (tagName.isNotEmpty()) {
                            val isIncluded = tag.id in selectedTagIds
                            val isExcluded = tag.id in excludedTagIds
                            FilterChip(
                                selected = isIncluded || isExcluded,
                                onClick = {
                                    when {
                                        !isIncluded && !isExcluded -> selectedTagIds = selectedTagIds + tag.id
                                        isIncluded -> {
                                            selectedTagIds = selectedTagIds - tag.id
                                            excludedTagIds = excludedTagIds + tag.id
                                        }
                                        else -> excludedTagIds = excludedTagIds - tag.id
                                    }
                                },
                                label = {
                                    Text(if (isExcluded) "✕ $tagName" else tagName)
                                },
                                colors = if (isExcluded) {
                                    FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                } else {
                                    FilterChipDefaults.filterChipColors()
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Đặt lại")
                }
                Button(
                    onClick = {
                        onApply(
                            selectedStatuses,
                            selectedTagIds,
                            excludedTagIds,
                            selectedOriginalLanguages,
                            selectedDemographics,
                            selectedSort
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Áp dụng")
                }
            }
        }
    }
}
