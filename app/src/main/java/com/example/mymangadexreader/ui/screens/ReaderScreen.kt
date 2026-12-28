package com.example.mymangadexreader.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.imageLoader
import coil.request.ImageRequest
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.data.PageBookmarkManager
import com.example.mymangadexreader.ui.components.ReportDialog
import com.example.mymangadexreader.ui.reader.PageImageActionsHelper
import com.example.mymangadexreader.ui.reader.PageReadingMode
import com.example.mymangadexreader.ui.reader.ReaderSettingsBottomSheet
import com.example.mymangadexreader.ui.reader.ReaderWindowEffect
import com.example.mymangadexreader.ui.reader.ScrollReadingMode
import com.example.mymangadexreader.ui.reader.rememberGalleryPermission
import com.example.mymangadexreader.ui.viewmodel.ReaderViewModel
import com.example.mymangadexreader.ui.viewmodel.ReadingMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    chapterId: String,
    chapterTitle: String,
    onBack: () -> Unit,
    onNavigateToChapter: (chapterId: String, chapterTitle: String) -> Unit = { _, _ -> },
    onLoginClick: () -> Unit = {},
    viewModel: ReaderViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var longPressedPage by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val withGalleryPermission = rememberGalleryPermission()
    var showReportDialog by remember { mutableStateOf(false) }

    val openForumThread: () -> Unit = {
        uiState.commentThreadId?.let { threadId ->
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://forums.mangadex.org/threads/$threadId"))
                )
            }
        }
    }

    LifecycleStartEffect(viewModel) {
        viewModel.onReaderVisible()
        onStopOrDispose { viewModel.onReaderHidden() }
    }

    LaunchedEffect(chapterId) {
        viewModel.loadChapter(chapterId, chapterTitle)
    }

    ReaderWindowEffect(brightness = uiState.readerBrightness, keepScreenOn = uiState.keepScreenOn)

    // Immersive system bars toggle
    DisposableEffect(uiState.showControls, view) {
        val window = (context as? Activity)?.window
        val insetsController = window?.let { WindowCompat.getInsetsController(it, view) }
        if (insetsController != null) {
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (uiState.showControls) {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Volume key navigation
    DisposableEffect(uiState.volumeKeyNavigation, view) {
        val listener = ViewCompat.OnUnhandledKeyEventListenerCompat { _, event ->
            if (!uiState.volumeKeyNavigation) return@OnUnhandledKeyEventListenerCompat false
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_VOLUME_DOWN -> {
                        viewModel.goToNextPage()
                        true
                    }
                    KeyEvent.KEYCODE_VOLUME_UP -> {
                        viewModel.goToPrevPage()
                        true
                    }
                    else -> false
                }
            } else if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
            ) {
                true
            } else {
                false
            }
        }
        ViewCompat.addOnUnhandledKeyEventListener(view, listener)
        onDispose {
            ViewCompat.removeOnUnhandledKeyEventListener(view, listener)
        }
    }

    // Preload next 3 pages into Coil cache for smooth reading
    LaunchedEffect(uiState.currentPage, uiState.pages) {
        if (uiState.pages.isEmpty()) return@LaunchedEffect
        val loader = context.imageLoader
        val start = (uiState.currentPage + 1).coerceAtMost(uiState.pages.size)
        val end = (uiState.currentPage + 3).coerceAtMost(uiState.pages.size - 1)
        for (i in start..end) {
            val request = ImageRequest.Builder(context)
                .data(uiState.pages[i])
                .build()
            loader.enqueue(request)
        }
    }

    // Preload first 3 pages of next chapter when >=80% through current chapter
    LaunchedEffect(uiState.nextChapterPreloadUrls) {
        if (uiState.nextChapterPreloadUrls.isEmpty()) return@LaunchedEffect
        val loader = context.imageLoader
        uiState.nextChapterPreloadUrls.forEach { url ->
            loader.enqueue(ImageRequest.Builder(context).data(url).build())
        }
    }

    if (longPressedPage != null) {
        val (pageNum, pageUrl) = longPressedPage!!
        val pageIndex = pageNum - 1
        val bookmarks by PageBookmarkManager.bookmarksFlow.collectAsStateWithLifecycle()
        val existingBookmark = remember(bookmarks, uiState.chapterId, pageIndex) {
            bookmarks.firstOrNull { it.chapterId == uiState.chapterId && it.pageIndex == pageIndex }
        }
        var noteText by remember(uiState.chapterId, pageIndex) {
            mutableStateOf(existingBookmark?.note.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { longPressedPage = null },
            title = { Text("Trang $pageNum") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.hasMangaId) {
                        OutlinedTextField(
                            value = noteText,
                            onValueChange = { noteText = it.take(200) },
                            label = { Text("Ghi chú (không bắt buộc)") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (existingBookmark == null) {
                            Button(
                                onClick = {
                                    viewModel.saveBookmark(pageIndex, noteText)
                                    longPressedPage = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã đánh dấu trang $pageNum")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Đánh dấu trang")
                            }
                        } else {
                            Button(
                                onClick = {
                                    viewModel.saveBookmark(pageIndex, noteText)
                                    longPressedPage = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã lưu ghi chú")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Lưu ghi chú")
                            }
                            OutlinedButton(
                                onClick = {
                                    viewModel.deleteBookmark(pageIndex)
                                    longPressedPage = null
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Đã bỏ đánh dấu trang $pageNum")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.BookmarkRemove, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Bỏ đánh dấu")
                            }
                        }
                        HorizontalDivider()
                    }
                    FilledTonalButton(
                        onClick = {
                            longPressedPage = null
                            withGalleryPermission {
                                scope.launch {
                                    val res = PageImageActionsHelper.savePageToGallery(
                                        context,
                                        pageUrl,
                                        uiState.chapterTitle,
                                        pageNum
                                    )
                                    snackbarHostState.showSnackbar(
                                        if (res.isSuccess) "Đã lưu trang $pageNum vào thư viện ảnh"
                                        else "Lưu thất bại: ${res.exceptionOrNull()?.localizedMessage}"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Lưu ảnh vào thư viện")
                    }
                    OutlinedButton(
                        onClick = {
                            longPressedPage = null
                            scope.launch {
                                val res = PageImageActionsHelper.sharePageImage(context, pageUrl, pageNum)
                                if (res.isFailure) {
                                    snackbarHostState.showSnackbar(
                                        "Chia sẻ thất bại: ${res.exceptionOrNull()?.localizedMessage}"
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Chia sẻ ảnh")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressedPage = null }) { Text("Đóng") }
            }
        )
    }

    if (showReportDialog) {
        ReportDialog(
            category = "chapter",
            objectId = uiState.chapterId,
            targetLabel = uiState.chapterTitle,
            onLoginClick = onLoginClick,
            onResultMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            onDismiss = { showReportDialog = false }
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsBottomSheet(
            readingMode = uiState.readingMode,
            readingDirection = uiState.readingDirection,
            doublePageSpread = uiState.doublePageSpread,
            autoCropBorders = uiState.autoCropBorders,
            hasMangaId = uiState.hasMangaId,
            perMangaSettingsEnabled = uiState.perMangaSettingsEnabled,
            dataSaver = uiState.dataSaver,
            keepScreenOn = uiState.keepScreenOn,
            volumeKeyNavigation = uiState.volumeKeyNavigation,
            blueLightFilter = uiState.blueLightFilter,
            readerBrightness = uiState.readerBrightness,
            autoScrollSpeed = uiState.autoScrollSpeed,
            onTogglePerMangaSettings = viewModel::togglePerMangaSettings,
            onToggleReadingMode = viewModel::toggleReadingMode,
            onToggleReadingDirection = viewModel::toggleReadingDirection,
            onToggleDoublePageSpread = viewModel::toggleDoublePageSpread,
            onToggleAutoCropBorders = viewModel::toggleAutoCropBorders,
            onToggleDataSaver = viewModel::toggleDataSaver,
            onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
            onToggleVolumeKeyNav = viewModel::toggleVolumeKeyNavigation,
            onToggleBlueLightFilter = viewModel::toggleBlueLightFilter,
            onBrightnessChange = viewModel::setReaderBrightness,
            onAutoScrollSpeedChange = viewModel::setAutoScrollSpeed,
            onOpenReport = { showReportDialog = true },
            onDismiss = { showSettingsSheet = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            uiState.isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            uiState.error != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = uiState.error ?: "Lỗi không xác định",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                    Button(onClick = { viewModel.loadChapter(chapterId, chapterTitle) }) {
                        Text("Thử lại")
                    }
                }
            }

            uiState.pages.isEmpty() -> {
                Text(
                    text = "Không tìm thấy trang nào.",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            uiState.readingMode == ReadingMode.SCROLL -> {
                key(uiState.chapterId) {
                    ScrollReadingMode(
                        pages = uiState.pages,
                        currentPage = uiState.currentPage,
                        autoScrollEnabled = uiState.autoScrollEnabled,
                        autoScrollSpeed = uiState.autoScrollSpeed,
                        autoCropBorders = uiState.autoCropBorders,
                        hasNextChapter = uiState.hasNextChapter,
                        nextChapterTitle = uiState.nextChapterTitle,
                        commentThreadId = uiState.commentThreadId,
                        commentRepliesCount = uiState.commentRepliesCount,
                        onOpenComments = openForumThread,
                        onPageChange = { viewModel.setCurrentPage(it) },
                        onToggleControls = { viewModel.toggleControls() },
                        onLongPressPage = { pageNum, url -> longPressedPage = pageNum to url },
                        onNextChapter = {
                            val next = ChapterNavigationManager.nextChapter ?: return@ScrollReadingMode
                            onNavigateToChapter(next.id, next.title)
                        },
                        onRetryPage = viewModel::refreshExpiredPageUrls
                    )
                }
            }

            else -> {
                key(uiState.chapterId, uiState.doublePageSpread) {
                    PageReadingMode(
                        pages = uiState.pages,
                        currentPage = uiState.currentPage,
                        readingDirection = uiState.readingDirection,
                        doublePageSpread = uiState.doublePageSpread,
                        autoCropBorders = uiState.autoCropBorders,
                        hasNextChapter = uiState.hasNextChapter,
                        nextChapterTitle = uiState.nextChapterTitle,
                        commentThreadId = uiState.commentThreadId,
                        commentRepliesCount = uiState.commentRepliesCount,
                        onOpenComments = openForumThread,
                        onPageChange = { viewModel.setCurrentPage(it) },
                        onToggleControls = { viewModel.toggleControls() },
                        onLongPressPage = { pageNum, url -> longPressedPage = pageNum to url },
                        onNextChapter = {
                            val next = ChapterNavigationManager.nextChapter ?: return@PageReadingMode
                            onNavigateToChapter(next.id, next.title)
                        },
                        onRetryPage = viewModel::refreshExpiredPageUrls
                    )
                }
            }
        }

        // Warm blue-light filter overlay (non-touch-blocking)
        if (uiState.blueLightFilter) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x2EFF9800))
            )
        }

        // Top Overlay Bar
        AnimatedVisibility(
            visible = uiState.showControls,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = uiState.chapterTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.pages.isNotEmpty()) {
                            val qualityTag = when {
                                uiState.isOffline -> " • Offline"
                                uiState.dataSaver -> " • Data Saver"
                                else -> ""
                            }
                            Text(
                                text = "Trang ${uiState.currentPage + 1} / ${uiState.pages.size}$qualityTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (uiState.readingMode == ReadingMode.SCROLL && uiState.pages.isNotEmpty()) {
                        IconButton(onClick = { viewModel.toggleAutoScroll() }) {
                            Icon(
                                imageVector = if (uiState.autoScrollEnabled)
                                    Icons.Default.PauseCircle
                                else
                                    Icons.Default.PlayCircle,
                                contentDescription = if (uiState.autoScrollEnabled)
                                    "Dừng tự cuộn" else "Tự động cuộn",
                                tint = if (uiState.autoScrollEnabled)
                                    MaterialTheme.colorScheme.primary else Color.White
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.toggleReadingMode() }) {
                        Icon(
                            imageVector = if (uiState.readingMode == ReadingMode.SCROLL)
                                Icons.AutoMirrored.Filled.MenuBook
                            else
                                Icons.Default.ViewStream,
                            contentDescription = if (uiState.readingMode == ReadingMode.SCROLL)
                                "Chuyển đọc từng trang" else "Chuyển cuộn dài",
                            tint = Color.White
                        )
                    }
                    if (uiState.commentThreadId != null) {
                        IconButton(onClick = openForumThread) {
                            Icon(
                                imageVector = Icons.Default.Forum,
                                contentDescription = "Thảo luận chương",
                                tint = Color.White
                            )
                        }
                    }
                    IconButton(onClick = { showReportDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = "Báo lỗi chương",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Cài đặt trình đọc",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.82f),
                    titleContentColor = Color.White
                )
            )
        }

        // Bottom Overlay Bar with Slider & Page Controls
        AnimatedVisibility(
            visible = uiState.showControls && uiState.pages.isNotEmpty(),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.85f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (uiState.hasPrevChapter) {
                        IconButton(onClick = {
                            ChapterNavigationManager.prevChapter?.let { onNavigateToChapter(it.id, it.title) }
                        }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Chương trước", tint = Color.White)
                        }
                    }
                    IconButton(
                        onClick = { viewModel.goToPrevPage() },
                        enabled = uiState.currentPage > 0
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBackIos,
                            contentDescription = "Trang trước",
                            tint = if (uiState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Trang ${uiState.currentPage + 1} / ${uiState.pages.size}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (uiState.pages.size > 1) {
                            Slider(
                                value = uiState.currentPage.toFloat(),
                                onValueChange = { value ->
                                    viewModel.setCurrentPage(value.roundToInt())
                                },
                                valueRange = 0f..(uiState.pages.size - 1).toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.goToNextPage() },
                        enabled = uiState.currentPage < uiState.pages.size - 1
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = "Trang sau",
                            tint = if (uiState.currentPage < uiState.pages.size - 1) Color.White else Color.White.copy(alpha = 0.3f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (uiState.hasNextChapter) {
                        IconButton(onClick = {
                            ChapterNavigationManager.nextChapter?.let { onNavigateToChapter(it.id, it.title) }
                        }) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Chương sau", tint = Color.White)
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp)
        )
    }
}
