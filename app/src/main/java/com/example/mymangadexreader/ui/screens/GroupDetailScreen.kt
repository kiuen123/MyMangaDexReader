package com.example.mymangadexreader.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.data.api.TokenManager
import com.example.mymangadexreader.data.model.ChapterData
import com.example.mymangadexreader.data.model.ScanlationGroupData
import com.example.mymangadexreader.data.repository.MangaRepository
import com.example.mymangadexreader.data.repository.Result
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(
    groupId: String,
    groupName: String,
    onMangaClick: (String) -> Unit,
    onLoginClick: () -> Unit,
    onBack: () -> Unit
) {
    var group by remember { mutableStateOf<ScanlationGroupData?>(null) }
    var chapters by remember { mutableStateOf<List<ChapterData>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isChaptersLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var chaptersError by remember { mutableStateOf<String?>(null) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var isFollowing by remember { mutableStateOf(false) }
    var isTogglingFollow by remember { mutableStateOf(false) }
    var showAuthDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val retryChapters: () -> Unit = {
        scope.launch {
            isChaptersLoading = true
            chaptersError = null
            when (val chRes = MangaRepository.getLatestChapters(limit = 40, groupId = groupId)) {
                is Result.Success -> chapters = chRes.data.data
                is Result.Error -> chaptersError = chRes.message
                else -> {}
            }
            isChaptersLoading = false
        }
    }

    LaunchedEffect(groupId, reloadTrigger) {
        isLoading = true
        error = null
        chaptersError = null
        val groupRes = MangaRepository.getScanlationGroup(groupId)
        val chRes = MangaRepository.getLatestChapters(limit = 40, groupId = groupId)
        if (groupRes is Result.Success) {
            group = groupRes.data
        } else if (groupRes is Result.Error) {
            error = groupRes.message
        }
        if (chRes is Result.Success) {
            chapters = chRes.data.data
        } else if (chRes is Result.Error) {
            chaptersError = chRes.message
        }
        if (TokenManager.isLoggedIn()) {
            val fRes = MangaRepository.isFollowingGroup(groupId)
            if (fRes is Result.Success) {
                isFollowing = fRes.data
            }
        }
        isLoading = false
    }

    if (showAuthDialog) {
        AlertDialog(
            onDismissRequest = { showAuthDialog = false },
            title = { Text("Yêu cầu đăng nhập") },
            text = { Text("Bạn cần đăng nhập MangaDex để theo dõi nhóm dịch.") },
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
                    Text(
                        text = group?.attributes?.name ?: groupName,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                error != null && group == null -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = error ?: "Lỗi",
                            color = MaterialTheme.colorScheme.error
                        )
                        Button(onClick = { reloadTrigger++ }) {
                            Text("Thử lại")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = group?.attributes?.name ?: groupName,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (group?.attributes?.verified == true || group?.attributes?.official == true) {
                                            Icon(
                                                Icons.Default.Verified,
                                                contentDescription = "Đã xác minh",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    group?.attributes?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                        Text(
                                            text = desc,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 6,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    val links = listOfNotNull(
                                        group?.attributes?.website?.takeIf { it.isNotBlank() }?.let { "Web: $it" },
                                        group?.attributes?.discord?.takeIf { it.isNotBlank() }?.let { "Discord: $it" }
                                    )
                                    if (links.isNotEmpty()) {
                                        Text(
                                            text = links.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    FilledTonalButton(
                                        onClick = {
                                            if (!TokenManager.isLoggedIn()) {
                                                showAuthDialog = true
                                                return@FilledTonalButton
                                            }
                                            scope.launch {
                                                isTogglingFollow = true
                                                val target = !isFollowing
                                                val res = if (target) MangaRepository.followGroup(groupId)
                                                else MangaRepository.unfollowGroup(groupId)
                                                isTogglingFollow = false
                                                if (res is Result.Success) {
                                                    isFollowing = target
                                                    snackbarHostState.showSnackbar(
                                                        if (target) "Đã theo dõi nhóm dịch" else "Đã bỏ theo dõi nhóm dịch"
                                                    )
                                                } else if (res is Result.Error) {
                                                    snackbarHostState.showSnackbar(res.message)
                                                }
                                            }
                                        },
                                        enabled = !isTogglingFollow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            if (isFollowing) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            contentDescription = null
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isFollowing) "Đang theo dõi nhóm" else "Theo dõi nhóm dịch")
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                text = "Chương mới phát hành (${chapters.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        when {
                            isChaptersLoading -> {
                                item {
                                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                    }
                                }
                            }
                            chaptersError != null && chapters.isEmpty() -> {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = chaptersError ?: "Không thể tải danh sách chương",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Button(onClick = retryChapters) {
                                            Text("Thử lại")
                                        }
                                    }
                                }
                            }
                            chapters.isEmpty() -> {
                                item {
                                    Text(
                                        text = "Chưa có chương nào ở ngôn ngữ đã chọn.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            else -> {
                                items(chapters, key = { it.id }) { ch ->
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
