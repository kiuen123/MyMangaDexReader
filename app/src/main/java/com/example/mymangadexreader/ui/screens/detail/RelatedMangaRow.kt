package com.example.mymangadexreader.ui.screens.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.model.buildCoverUrl
import com.example.mymangadexreader.ui.viewmodel.RelatedMangaItem

@Composable
internal fun RelatedMangaRow(
    relatedManga: List<RelatedMangaItem>,
    onRelatedMangaClick: (String) -> Unit
) {
    Text(
        text = "Truyện liên quan",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(relatedManga, key = { it.manga.id }) { item ->
            val relCover = item.manga.relationships.firstOrNull { it.type == "cover_art" }
            val relCoverUrl = relCover?.attributes?.fileName?.let { buildCoverUrl(item.manga.id, it, 256) }
            Card(
                onClick = { onRelatedMangaClick(item.manga.id) },
                modifier = Modifier.width(116.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column {
                    AsyncImage(
                        model = relCoverUrl,
                        contentDescription = item.manga.attributes.getTitle(),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                    )
                    Column(modifier = Modifier.padding(6.dp)) {
                        Text(
                            text = item.relationLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.manga.attributes.getTitle(),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(14.dp))
}
