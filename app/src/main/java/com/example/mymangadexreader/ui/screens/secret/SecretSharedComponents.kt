package com.example.mymangadexreader.ui.screens.secret

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.SecretAuthManager
import com.example.mymangadexreader.data.secret.SecretGallerySummary
import java.util.Locale

@Composable
fun SecretAmoledTheme(content: @Composable () -> Unit) {
    val amoled by SecretAuthManager.secretAmoledThemeFlow.collectAsStateWithLifecycle()
    if (!amoled) {
        content()
        return
    }
    val current = MaterialTheme.colorScheme
    val amoledScheme = current.copy(
        background = Color.Black,
        surface = Color(0xFF080808),
        surfaceVariant = Color(0xFF141414),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0A),
        surfaceContainer = Color(0xFF101010),
        surfaceContainerHigh = Color(0xFF161616),
        surfaceContainerHighest = Color(0xFF1C1C1C),
        primaryContainer = Color(0xFF121212),
        secondaryContainer = Color(0xFF1A1A1A)
    )
    MaterialTheme(
        colorScheme = amoledScheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SecretGalleryCard(
    item: SecretGallerySummary,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isBlacklisted: Boolean = false
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { NhentaiImageLoader.get(context) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            ) {
                val imageModifier = if (isBlacklisted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.fillMaxSize().blur(18.dp)
                } else {
                    Modifier.fillMaxSize()
                }
                AsyncImage(
                    model = item.coverUrl,
                    imageLoader = imageLoader,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier
                )
                if (isBlacklisted) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Tag bị chặn\nChạm để xem",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (item.numPages > 0) {
                        Text(
                            text = "${item.numPages} trang",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    item.language?.takeIf { it.isNotBlank() }?.let { lang ->
                        Text(
                            text = languageFlagOrCode(lang),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (item.numFavorites > 0) {
                    Text(
                        text = "♥ ${formatCompactCount(item.numFavorites)} • #${item.id}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = "#${item.id}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun SecretErrorState(
    message: String,
    isCloudflareBlocked: Boolean,
    onRetry: () -> Unit,
    onOpenCloudflare: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Thử lại")
            }
            if (isCloudflareBlocked) {
                Button(onClick = onOpenCloudflare) {
                    Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xác thực WebView")
                }
            }
        }
    }
}

fun languageFlagOrCode(lang: String): String = when (lang.lowercase()) {
    "english" -> "🇬🇧 EN"
    "japanese" -> "🇯🇵 JP"
    "chinese" -> "🇨🇳 ZH"
    "vietnamese" -> "🇻🇳 VI"
    "korean" -> "🇰🇷 KO"
    else -> lang.take(4).uppercase()
}

fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}
