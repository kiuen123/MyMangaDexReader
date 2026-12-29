package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MdListData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import com.example.mymangadexreader.data.repository.withinContentFilter
import com.example.mymangadexreader.ui.components.ErrorState
import kotlinx.coroutines.launch

object MdListLinkParser {
    private val uuidRegex = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

    fun extractListId(input: String): String? = uuidRegex.find(input.trim())?.value
}

internal data class ListTabState<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

/** A failed load must not look like an empty list. */
internal fun <R, T> listTabState(result: Result<R>, items: (R) -> List<T>): ListTabState<T> = when (result) {
    is Result.Success -> ListTabState(items = items(result.data))
    is Result.Error -> ListTabState(error = result.message)
    is Result.Loading -> ListTabState(isLoading = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicMdListScreen(
    listId: String,
    onMangaClick: (String) -> Unit,
    onLoginClick: () -> Unit = {},
    onBack: () -> Unit
) {
    var listData by remember { mutableStateOf<MdListData?>(null) }
    var mangaTab by remember { mutableStateOf(ListTabState<MangaData>(isLoading = true)) }
    var feedTab by remember { mutableStateOf(ListTabState<ChapterData>(isLoading = true)) }
    var listReload by remember { mutableIntStateOf(0) }
    var mangaReload by remember { mutableIntStateOf(0) }
    var feedReload by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var isFollowed by remember { mutableStateOf(false) }
    var isTogglingFollow by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(listId) {
        if (TokenManager.isLoggedIn()) {
            val fRes = MangaRepository.getFollowedLists()
            if (fRes is Result.Success) {
                isFollowed = fRes.data.any { it.id == listId }
            }
        }
    }

    LaunchedEffect(listId, listReload) {
        isLoading = true
        error = null
        when (val listRes = MangaRepository.getPublicMdList(listId)) {
            is Result.Success -> listData = listRes.data
            is Result.Error -> error = listRes.message
            else -> {}
        }
        isLoading = false
    }

    LaunchedEffect(listData, mangaReload) {
        val ids = listData?.getMangaIds() ?: return@LaunchedEffect
        mangaTab = ListTabState(isLoading = true)
        mangaTab = listTabState(MangaRepository.getMangaByIds(ids)) { it.data.withinContentFilter() }
    }

    LaunchedEffect(listData, feedReload) {
        val id = listData?.id ?: return@LaunchedEffect
        feedTab = ListTabState(isLoading = true)
        feedTab = listTabState(MangaRepository.getMdListFeed(id)) { it.data }
    }

    if (showAuthDialog) {
        AlertDialog(
            onDismissRequest = { showAuthDialog = false },
            title = { Text("Yêu cầu đăng nhập") },
            text = { Text("Bạn cần đăng nhập MangaDex để theo dõi danh sách này.") },
            confirmButton = {
                Button(onClick = {
                    showAuthDialog = false
                    onLoginClick()
                }) { Text("Đăng nhập") }
            },
            dismissButton = {
                TextButton(onClick = { showAuthDialog = false }) { Text("Để sau") }
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = listData?.attributes?.name ?: "MDList công khai",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        listData?.let {
                            Text(
                                text = "${it.getMangaCount()} truyện • ${if (it.attributes.visibility == "public") "Công khai" else "Riêng tư"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                actions = {
                    IconButton(
                        enabled = !isTogglingFollow,
                        onClick = {
                            if (!TokenManager.isLoggedIn()) {
                                showAuthDialog = true
                                return@IconButton
                            }
                            scope.launch {
                                isTogglingFollow = true
                                val target = !isFollowed
                                val res = if (target) MangaRepository.followList(listId)
                                else MangaRepository.unfollowList(listId)
                                isTogglingFollow = false
                                if (res is Result.Success) {
                                    isFollowed = target
                                    snackbarHostState.showSnackbar(
                                        if (target) "Đã theo dõi MDList" else "Đã bỏ theo dõi MDList"
                                    )
                                } else if (res is Result.Error) {
                                    snackbarHostState.showSnackbar(res.message)
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isFollowed) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Theo dõi danh sách"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Danh sách truyện (${mangaTab.items.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Chương mới (${feedTab.items.size})") }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    error != null -> ErrorState(
                        message = error ?: "Lỗi",
                        onRetry = { listReload++ },
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                        spacing = 16.dp
                    )
                    selectedTab == 0 -> {
                        if (mangaTab.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else if (mangaTab.error != null) {
                            ErrorState(
                                message = mangaTab.error ?: "Lỗi",
                                onRetry = { mangaReload++ },
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                                spacing = 16.dp
                            )
                        } else if (mangaTab.items.isEmpty()) {
                            Text(
                                "Danh sách trống.",
                                modifier = Modifier.align(Alignment.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 150.dp),
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(mangaTab.items, key = { it.id }) { manga ->
                                    MangaCard(manga = manga, onClick = { onMangaClick(manga.id) })
                                }
                            }
                        }
                    }
                    else -> {
                        if (feedTab.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        } else if (feedTab.error != null) {
                            ErrorState(
                                message = feedTab.error ?: "Lỗi",
                                onRetry = { feedReload++ },
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                                spacing = 16.dp
                            )
                        } else if (feedTab.items.isEmpty()) {
                            Text(
                                "Chưa có chương mới ở ngôn ngữ đã chọn.",
                                modifier = Modifier.align(Alignment.Center),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(feedTab.items, key = { it.id }) { ch ->
                                    val mangaRel = ch.relationships.firstOrNull { it.type == "manga" }
                                    val mangaTitle = mangaRel?.attributes?.getMangaTitle()
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (mangaRel != null) onMangaClick(mangaRel.id)
                                            },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (!mangaTitle.isNullOrBlank()) {
                                                Text(
                                                    text = mangaTitle,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = ch.attributes.getDisplayTitle(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            ch.attributes.publishAt?.take(10)?.let { date ->
                                                Text(
                                                    text = "${ch.attributes.translatedLanguage?.uppercase().orEmpty()} • $date",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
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
    }
}
