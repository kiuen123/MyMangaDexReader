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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymangadexreader.data.model.AuthorData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.ui.viewmodel.shouldAutoLoadMore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class AuthorMangaUiState(
    val authorDetail: AuthorData? = null,
    val mangaList: List<MangaData> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val error: String? = null,
    val hasMore: Boolean = false,
    val offset: Int = 0
)

internal class AuthorMangaViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(AuthorMangaUiState())
    val uiState: StateFlow<AuthorMangaUiState> = _uiState.asStateFlow()

    private var loadedAuthorId: String? = null
    private var loadJob: Job? = null

    fun ensureLoaded(authorId: String) {
        if (loadedAuthorId == authorId) return
        loadedAuthorId = authorId
        _uiState.value = AuthorMangaUiState(isLoading = true)
        load(authorId, reset = true)
        viewModelScope.launch {
            val authRes = MangaRepository.getAuthor(authorId)
            if (authRes is Result.Success && loadedAuthorId == authorId) {
                _uiState.value = _uiState.value.copy(authorDetail = authRes.data)
            }
        }
    }

    fun retry(authorId: String) {
        if (_uiState.value.authorDetail == null) {
            viewModelScope.launch {
                val authRes = MangaRepository.getAuthor(authorId)
                if (authRes is Result.Success && loadedAuthorId == authorId) {
                    _uiState.value = _uiState.value.copy(authorDetail = authRes.data)
                }
            }
        }
        load(authorId, reset = true)
    }

    fun loadMore(authorId: String) {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore || state.loadMoreFailed) return
        load(authorId, reset = false)
    }

    fun retryLoadMore(authorId: String) {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.hasMore) return
        load(authorId, reset = false)
    }

    private fun load(authorId: String, reset: Boolean) {
        if (reset) {
            loadJob?.cancel()
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                isLoadingMore = false,
                loadMoreFailed = false,
                error = null,
                mangaList = emptyList(),
                offset = 0,
                hasMore = false
            )
        } else {
            _uiState.value = _uiState.value.copy(
                isLoadingMore = true,
                loadMoreFailed = false,
                error = null
            )
        }
        val currentOffset = if (reset) 0 else _uiState.value.offset
        loadJob = viewModelScope.launch {
            when (val res = MangaRepository.getMangaByAuthorOrArtist(authorId, currentOffset)) {
                is Result.Success -> {
                    if (loadedAuthorId != authorId) return@launch
                    val merged = if (reset) res.data.data else (_uiState.value.mangaList + res.data.data).distinctBy { it.id }
                    val newOffset = currentOffset + res.data.data.size
                    _uiState.value = _uiState.value.copy(
                        mangaList = merged,
                        offset = newOffset,
                        hasMore = newOffset < res.data.total,
                        isLoading = false,
                        isLoadingMore = false,
                        loadMoreFailed = false,
                        error = null
                    )
                }
                is Result.Error -> {
                    if (loadedAuthorId != authorId) return@launch
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        loadMoreFailed = !reset,
                        error = res.message
                    )
                }
                else -> {}
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthorMangaScreen(
    authorId: String,
    authorName: String,
    onMangaClick: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: AuthorMangaViewModel = viewModel(key = authorId)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    LaunchedEffect(authorId) {
        viewModel.ensureLoaded(authorId)
    }

    val shouldLoadMore by remember(uiState.mangaList.size, uiState.hasMore, uiState.isLoadingMore, uiState.loadMoreFailed) {
        derivedStateOf {
            val total = uiState.mangaList.size
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            shouldAutoLoadMore(total, lastVisible, uiState.hasMore, uiState.isLoadingMore, uiState.loadMoreFailed)
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadMore(authorId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = uiState.authorDetail?.attributes?.name ?: authorName,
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
                uiState.isLoading && uiState.mangaList.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.error != null && uiState.mangaList.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(uiState.error ?: "Lỗi", color = MaterialTheme.colorScheme.error)
                        Button(onClick = { viewModel.retry(authorId) }) { Text("Thử lại") }
                    }
                }
                uiState.mangaList.isEmpty() -> {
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
                        val attrs = uiState.authorDetail?.attributes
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

                        items(uiState.mangaList, key = { it.id }) { manga ->
                            MangaCard(manga = manga, onClick = { onMangaClick(manga.id) })
                        }
                        if (uiState.isLoadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                }
                            }
                        } else if (uiState.loadMoreFailed) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = uiState.error ?: "Không thể tải thêm tác phẩm",
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Button(onClick = { viewModel.retryLoadMore(authorId) }) {
                                        Text("Thử lại")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
