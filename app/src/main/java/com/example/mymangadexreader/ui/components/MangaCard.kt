package com.example.mymangadexreader.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.model.buildCoverUrl
import com.example.mymangadexreader.ui.util.formatCompactCount

@Composable
internal fun MangaCard(
    manga: MangaData,
    statistics: MangaStatisticsData? = null,
    onClick: () -> Unit
) {
    val coverRel = manga.relationships.firstOrNull { it.type == "cover_art" }
    val coverUrl = coverRel?.attributes?.fileName?.let { buildCoverUrl(manga.id, it) }
    val selectedLang = LanguagePreference.selectedLanguage
    val availableLangs = manga.attributes.availableTranslatedLanguages
        ?.filterNotNull() ?: emptyList()
    val lastChapter = manga.attributes.lastChapter

    // When a specific language is selected the list is already API-filtered by that
    // language, so we can always show its flag. Only "all" uses availableTranslatedLanguages.
    val langFlag: String? = if (selectedLang.code == "all") null else selectedLang.flag

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        CoverCardBody(
            coverUrl = coverUrl,
            title = manga.attributes.getTitle(),
            imageLoader = LocalContext.current.imageLoader
        ) {
            // Chapter + language row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                if (!lastChapter.isNullOrBlank()) {
                    Text(
                        text = "Ch.$lastChapter",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (selectedLang.code == "all") {
                    // Show up to 4 flag emojis of available languages
                    val flags = availableLangs.take(4).mapNotNull { code ->
                        LanguagePreference.supportedLanguages
                            .firstOrNull { it.code == code }?.flag
                    }
                    if (flags.isNotEmpty()) {
                        Text(
                            text = flags.joinToString(""),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                } else if (langFlag != null) {
                    Text(
                        text = langFlag,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                manga.attributes.status?.let { status ->
                    if (lastChapter.isNullOrBlank() && langFlag == null) {
                        Text(
                            text = status.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            // Show status only when chapter info is present
            if (!lastChapter.isNullOrBlank() || langFlag != null) {
                manga.attributes.status?.let { status ->
                    Text(
                        text = status.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            statistics?.let { stats ->
                val score = stats.rating?.bayesian ?: stats.rating?.average
                val scoreText = score?.let { String.format(java.util.Locale.US, "%.1f", it) }
                val followsText = formatCompactCount(stats.follows)
                if (scoreText != null || stats.follows > 0) {
                    Text(
                        text = buildString {
                            if (scoreText != null) append("⭐ $scoreText")
                            if (scoreText != null && stats.follows > 0) append(" • ")
                            if (stats.follows > 0) append(followsText)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
