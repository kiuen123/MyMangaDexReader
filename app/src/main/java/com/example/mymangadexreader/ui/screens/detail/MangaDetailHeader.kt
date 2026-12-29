package com.example.mymangadexreader.ui.screens.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.Relationship
import com.example.mymangadexreader.data.model.Tag

@Composable
internal fun MangaDetailCoverSection(
    manga: MangaData,
    coverUrl: String?,
    creators: List<Relationship>,
    statistics: MangaStatisticsData?,
    onOpenCoverGallery: () -> Unit,
    onAuthorClick: (authorId: String, authorName: String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .width(130.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onOpenCoverGallery() }
        ) {
            AsyncImage(
                model = coverUrl,
                contentDescription = manga.attributes.getTitle(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
                shape = RoundedCornerShape(topStart = 8.dp),
                modifier = Modifier.align(Alignment.BottomEnd)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "Thư viện ảnh bìa",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Bìa",
                        style = MaterialTheme.typography.labelSmall,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(manga.attributes.getTitle(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            if (creators.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(creators, key = { it.id }) { creator ->
                        val creatorName = creator.attributes?.name ?: return@items
                        AssistChip(
                            onClick = { onAuthorClick(creator.id, creatorName) },
                            label = {
                                Text(
                                    text = creatorName,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
            manga.attributes.status?.let {
                AssistChip(onClick = {}, label = { Text(it.replaceFirstChar { c -> c.uppercase() }) })
            }
            manga.attributes.year?.let {
                Text("Năm: $it", style = MaterialTheme.typography.labelSmall)
            }
            statistics?.let { stats ->
                val score = stats.rating?.bayesian ?: stats.rating?.average
                val scoreText = score?.let { String.format(java.util.Locale.US, "%.2f", it) }
                if (scoreText != null || stats.follows > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            if (scoreText != null) append("⭐ $scoreText")
                            if (scoreText != null && stats.follows > 0) append(" • ")
                            if (stats.follows > 0) append("${stats.follows} theo dõi")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
internal fun MangaDetailActionsRow(
    isFollowing: Boolean,
    isTogglingFollow: Boolean,
    userRating: Int?,
    isSettingRating: Boolean,
    onToggleFollow: () -> Unit,
    onRateClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        FilledTonalButton(
            onClick = onToggleFollow,
            enabled = !isTogglingFollow,
            modifier = Modifier.weight(1f),
            colors = if (isFollowing) {
                ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                )
            } else {
                ButtonDefaults.filledTonalButtonColors()
            }
        ) {
            if (isTogglingFollow) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = if (isFollowing) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isFollowing) "Đang theo dõi" else "Theo dõi")
        }

        OutlinedButton(
            onClick = onRateClick,
            enabled = !isSettingRating,
            modifier = Modifier.weight(1f)
        ) {
            if (isSettingRating) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = if (userRating != null) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (userRating != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (userRating != null) "Đã chấm: $userRating/10" else "Chấm điểm")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MangaDetailTagsSection(tags: List<Tag>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tags.take(5).forEach { tag ->
            SuggestionChip(onClick = {}, label = {
                Text(
                    text = tag.attributes!!.getName(),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            })
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
internal fun MangaDetailDescriptionSection(description: String) {
    Text(
        text = description,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 16.dp),
        maxLines = 5,
        overflow = TextOverflow.Ellipsis
    )
    Spacer(modifier = Modifier.height(16.dp))
}
