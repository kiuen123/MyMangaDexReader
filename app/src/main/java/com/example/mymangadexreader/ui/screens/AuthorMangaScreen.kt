package com.example.mymangadexreader.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.model.AuthorData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthorMangaScreen(
    authorId: String,
    authorName: String,
    onMangaClick: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var authorDetail by remember { mutableStateOf<AuthorData?>(null) }
    var mangaList by remember { mutableStateOf<List<MangaData>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hasMore by remember { mutableStateOf(false) }
    var offset by remember { mutableIntStateOf(0) }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    fun load(reset: Boolean) {
        scope.launch {
            if (reset) {
                isLoading = true
                error = null
            } else {
                isLoadingMore = true
            }
            val currentOffset = if (reset) 0 else offset
            when (val res = MangaRepository.getMangaByAuthorOrArtist(authorId, currentOffset)) {
                is Result.Success -> {
                    mangaList = if (reset) res.data.data else (mangaList + res.data.data).distinctBy { it.id }
                    offset = currentOffset + res.data.data.size
                    hasMore = offset < res.data.total
                    isLoading = false
                    isLoadingMore = false
                }
                is Result.Error -> {
                    error = res.message
                    isLoading = false
                    isLoadingMore = false
                }
                else -> {}
            }
        }
    }

    LaunchedEffect(authorId) {
        load(reset = true)
        val authRes = MangaRepository.getAuthor(authorId)
        if (authRes is Result.Success) {
            authorDetail = authRes.data
        }
    }

    val shouldLoadMore by remember(mangaList.size, hasMore, isLoadingMore) {
        derivedStateOf {
            val total = mangaList.size
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4 && hasMore && !isLoadingMore
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) load(reset = false)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = authorDetail?.attributes?.name ?: authorName,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Tác phẩm & Hồ sơ tác giả",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                isLoading && mangaList.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                error != null && mangaList.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(error ?: "Lỗi", color = MaterialTheme.colorScheme.error)
                        Button(onClick = { load(reset = true) }) { Text("Thử lại") }
                    }
                }
                mangaList.isEmpty() -> {
                    Text(
                        text = "Không tìm thấy tác phẩm nào.",
                        modifier = Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 150.dp),
                        state = gridState,
                        contentPadding = PaddingValues(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val attrs = authorDetail?.attributes
                        val bio = attrs?.getBiographyText()
                        val links = listOfNotNull(
                            attrs?.website?.takeIf { it.isNotBlank() }?.let { "Website" to it },
                            attrs?.twitter?.takeIf { it.isNotBlank() }?.let { "Twitter/X" to it },
                            attrs?.pixiv?.takeIf { it.isNotBlank() }?.let { "Pixiv" to it },
                            attrs?.youtube?.takeIf { it.isNotBlank() }?.let { "YouTube" to it }
                        )
                        if (bio != null || links.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (bio != null) {
                                            Text(
                                                text = bio,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (links.isNotEmpty()) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                links.forEach { (label, url) ->
                                                    AssistChip(
                                                        onClick = {
                                                            runCatching {
                                                                context.startActivity(
                                                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                                )
                                                            }
                                                        },
                                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        items(mangaList, key = { it.id }) { manga ->
                            MangaCard(manga = manga, onClick = { onMangaClick(manga.id) })
                        }
                        if (isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
