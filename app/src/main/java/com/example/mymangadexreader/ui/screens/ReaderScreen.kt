package com.example.mymangadexreader.ui.screens

import android.app.Activity
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import coil.request.ImageRequest
import com.example.mymangadexreader.data.ChapterNavigationManager
import com.example.mymangadexreader.ui.viewmodel.ReaderViewModel
import com.example.mymangadexreader.ui.viewmodel.ReadingDirection
import com.example.mymangadexreader.ui.viewmodel.ReadingMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    chapterId: String,
    chapterTitle: String,
    onBack: () -> Unit,
    onNavigateToChapter: (chapterId: String, chapterTitle: String) -> Unit = { _, _ -> },
    viewModel: ReaderViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    var showSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(chapterId) {
        viewModel.loadChapter(chapterId, chapterTitle)
    }

    // Keep screen on
    DisposableEffect(uiState.keepScreenOn, view) {
        view.keepScreenOn = uiState.keepScreenOn
        onDispose {
            view.keepScreenOn = false
        }
    }

    // Custom reader brightness
    DisposableEffect(uiState.readerBrightness, context) {
        val window = (context as? Activity)?.window
        val originalBrightness = window?.attributes?.screenBrightness ?: -1f
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = uiState.readerBrightness
            window.attributes = lp
        }
        onDispose {
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = originalBrightness
                window.attributes = lp
            }
        }
    }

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

    if (showSettingsSheet) {
        ReaderSettingsBottomSheet(
            readingMode = uiState.readingMode,
            readingDirection = uiState.readingDirection,
            doublePageSpread = uiState.doublePageSpread,
            dataSaver = uiState.dataSaver,
            keepScreenOn = uiState.keepScreenOn,
            volumeKeyNavigation = uiState.volumeKeyNavigation,
            blueLightFilter = uiState.blueLightFilter,
            readerBrightness = uiState.readerBrightness,
            autoScrollSpeed = uiState.autoScrollSpeed,
            onToggleReadingMode = viewModel::toggleReadingMode,
            onToggleReadingDirection = viewModel::toggleReadingDirection,
            onToggleDoublePageSpread = viewModel::toggleDoublePageSpread,
            onToggleDataSaver = viewModel::toggleDataSaver,
            onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
            onToggleVolumeKeyNav = viewModel::toggleVolumeKeyNavigation,
            onToggleBlueLightFilter = viewModel::toggleBlueLightFilter,
            onBrightnessChange = viewModel::setReaderBrightness,
            onAutoScrollSpeedChange = viewModel::setAutoScrollSpeed,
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
                        hasNextChapter = uiState.hasNextChapter,
                        nextChapterTitle = uiState.nextChapterTitle,
                        onPageChange = { viewModel.setCurrentPage(it) },
                        onToggleControls = { viewModel.toggleControls() },
                        onNextChapter = {
                            val next = ChapterNavigationManager.nextChapter ?: return@ScrollReadingMode
                            onNavigateToChapter(next.id, next.title)
                        }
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
                        hasNextChapter = uiState.hasNextChapter,
                        nextChapterTitle = uiState.nextChapterTitle,
                        onPageChange = { viewModel.setCurrentPage(it) },
                        onToggleControls = { viewModel.toggleControls() },
                        onNextChapter = {
                            val next = ChapterNavigationManager.nextChapter ?: return@PageReadingMode
                            onNavigateToChapter(next.id, next.title)
                        }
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
                                    .height(28.dp)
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
                }
            }
        }
    }
}

// ─── Reader Quick Settings Sheet ─────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsBottomSheet(
    readingMode: ReadingMode,
    readingDirection: ReadingDirection,
    doublePageSpread: Boolean,
    dataSaver: Boolean,
    keepScreenOn: Boolean,
    volumeKeyNavigation: Boolean,
    blueLightFilter: Boolean,
    readerBrightness: Float,
    autoScrollSpeed: Float,
    onToggleReadingMode: () -> Unit,
    onToggleReadingDirection: () -> Unit,
    onToggleDoublePageSpread: () -> Unit,
    onToggleDataSaver: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleVolumeKeyNav: () -> Unit,
    onToggleBlueLightFilter: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Cài đặt trình đọc",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Chế độ đọc", fontWeight = FontWeight.Medium)
                    Text(
                        if (readingMode == ReadingMode.SCROLL) "Cuộn dọc liên tục" else "Lật từng trang",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onToggleReadingMode) {
                    Text(if (readingMode == ReadingMode.SCROLL) "Cuộn dọc" else "Lật trang")
                }
            }

            if (readingMode == ReadingMode.PAGE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Hướng lật trang", fontWeight = FontWeight.Medium)
                        Text(
                            if (readingDirection == ReadingDirection.LTR) "Trái → Phải (Webtoon/Comic)"
                            else "Phải → Trái (Manga Nhật)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(onClick = onToggleReadingDirection) {
                        Text(if (readingDirection == ReadingDirection.LTR) "Trái → Phải" else "Phải → Trái")
                    }
                }

                ReaderSettingSwitchRow(
                    title = "Đọc 2 trang cạnh nhau",
                    subtitle = "Hiển thị 2 trang cùng lúc trên màn hình rộng/tablet",
                    checked = doublePageSpread,
                    onCheckedChange = { onToggleDoublePageSpread() }
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Tốc độ tự cuộn", fontWeight = FontWeight.Medium)
                        Text(
                            "${String.format(java.util.Locale.US, "%.1f", autoScrollSpeed)}x",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = autoScrollSpeed,
                        onValueChange = onAutoScrollSpeedChange,
                        valueRange = 0.5f..3.0f
                    )
                }
            }

            // Custom brightness
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Độ sáng màn hình", fontWeight = FontWeight.Medium)
                    TextButton(onClick = { onBrightnessChange(-1f) }) {
                        Text(if (readerBrightness < 0f) "Theo hệ thống" else "Đặt lại mặc định")
                    }
                }
                Slider(
                    value = if (readerBrightness < 0f) 0.5f else readerBrightness,
                    onValueChange = onBrightnessChange,
                    valueRange = 0.05f..1.0f
                )
            }

            ReaderSettingSwitchRow(
                title = "Bộ lọc ánh sáng xanh",
                subtitle = "Phủ lớp màu ấm giúp dịu mắt khi đọc ban đêm",
                checked = blueLightFilter,
                onCheckedChange = { onToggleBlueLightFilter() }
            )

            ReaderSettingSwitchRow(
                title = "Tiết kiệm dữ liệu (Data Saver)",
                subtitle = "Tải ảnh dung lượng nhẹ hơn từ MangaDex",
                checked = dataSaver,
                onCheckedChange = { onToggleDataSaver() }
            )

            ReaderSettingSwitchRow(
                title = "Chuyển trang bằng nút âm lượng",
                subtitle = "Âm lượng (-) sang trang sau, (+) về trang trước",
                checked = volumeKeyNavigation,
                onCheckedChange = { onToggleVolumeKeyNav() }
            )

            ReaderSettingSwitchRow(
                title = "Giữ màn hình luôn sáng",
                subtitle = "Không tự tắt màn hình khi đang đọc",
                checked = keepScreenOn,
                onCheckedChange = { onToggleKeepScreenOn() }
            )
        }
    }
}

@Composable
private fun ReaderSettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

// ─── Mode 1: Vertical Scroll ─────────────────────────────────────────────────
@Composable
private fun ScrollReadingMode(
    pages: List<String>,
    currentPage: Int,
    autoScrollEnabled: Boolean,
    autoScrollSpeed: Float,
    hasNextChapter: Boolean,
    nextChapterTitle: String,
    onPageChange: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onNextChapter: () -> Unit
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    )

    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (listState.firstVisibleItemIndex < pages.size) {
            onPageChange(listState.firstVisibleItemIndex)
        }
    }

    LaunchedEffect(currentPage) {
        if (listState.firstVisibleItemIndex != currentPage && currentPage in pages.indices) {
            listState.scrollToItem(currentPage)
        }
    }

    LaunchedEffect(autoScrollEnabled, autoScrollSpeed) {
        if (!autoScrollEnabled) return@LaunchedEffect
        while (isActive) {
            listState.scrollBy(3.5f * autoScrollSpeed)
            delay(16L)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(pages) { index, pageUrl ->
            PageImage(
                url = pageUrl,
                pageNumber = index + 1,
                fillHeight = false,
                onTap = onToggleControls
            )
        }
        if (hasNextChapter) {
            item {
                NextChapterCard(nextChapterTitle = nextChapterTitle, onNavigate = onNextChapter)
            }
        }
    }
}

// ─── Mode 2: Swipe page-by-page (Single or Double-Page Spread) ────────────────
@Composable
private fun PageReadingMode(
    pages: List<String>,
    currentPage: Int,
    readingDirection: ReadingDirection,
    doublePageSpread: Boolean,
    hasNextChapter: Boolean,
    nextChapterTitle: String,
    onPageChange: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onNextChapter: () -> Unit
) {
    val spreadCount = if (doublePageSpread) (pages.size + 1) / 2 else pages.size
    val totalPageCount = if (hasNextChapter) spreadCount + 1 else spreadCount
    val initialSpreadIdx = if (doublePageSpread) currentPage / 2 else currentPage

    val pagerState = rememberPagerState(
        initialPage = initialSpreadIdx.coerceIn(0, (totalPageCount - 1).coerceAtLeast(0)),
        pageCount = { totalPageCount }
    )

    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage < spreadCount) {
            val mappedPage = if (doublePageSpread) pagerState.currentPage * 2 else pagerState.currentPage
            onPageChange(mappedPage.coerceAtMost((pages.size - 1).coerceAtLeast(0)))
        }
    }

    LaunchedEffect(currentPage, doublePageSpread) {
        val targetSpread = if (doublePageSpread) currentPage / 2 else currentPage
        if (pagerState.currentPage != targetSpread && targetSpread < spreadCount) {
            pagerState.animateScrollToPage(targetSpread)
        }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        pageSpacing = 16.dp,
        beyondViewportPageCount = 1,
        reverseLayout = readingDirection == ReadingDirection.RTL
    ) { spreadIdx ->
        val pageOffset = (pagerState.currentPage - spreadIdx) +
            pagerState.currentPageOffsetFraction
        val scale = 1f - (pageOffset.absoluteValue * 0.12f).coerceIn(0f, 0.12f)
        val alpha = 1f - (pageOffset.absoluteValue * 0.4f).coerceIn(0f, 0.4f)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha },
            contentAlignment = Alignment.Center
        ) {
            if (spreadIdx < spreadCount) {
                if (doublePageSpread) {
                    val firstIdx = spreadIdx * 2
                    val secondIdx = firstIdx + 1
                    val firstUrl = pages[firstIdx]
                    val secondUrl = pages.getOrNull(secondIdx)
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (readingDirection == ReadingDirection.RTL) {
                            if (secondUrl != null) {
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    PageImage(
                                        url = secondUrl,
                                        pageNumber = secondIdx + 1,
                                        fillHeight = true,
                                        onTap = onToggleControls
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PageImage(
                                    url = firstUrl,
                                    pageNumber = firstIdx + 1,
                                    fillHeight = true,
                                    onTap = onToggleControls
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PageImage(
                                    url = firstUrl,
                                    pageNumber = firstIdx + 1,
                                    fillHeight = true,
                                    onTap = onToggleControls
                                )
                            }
                            if (secondUrl != null) {
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    PageImage(
                                        url = secondUrl,
                                        pageNumber = secondIdx + 1,
                                        fillHeight = true,
                                        onTap = onToggleControls
                                    )
                                }
                            }
                        }
                    }
                } else {
                    PageImage(
                        url = pages[spreadIdx],
                        pageNumber = spreadIdx + 1,
                        fillHeight = true,
                        onTap = onToggleControls
                    )
                }
            } else {
                ChapterEndPage(
                    nextChapterTitle = nextChapterTitle,
                    onNavigate = onNextChapter
                )
            }
        }
    }
}

// ─── Trang kết thúc chương (PAGE mode) ───────────────────────────────────────
@Composable
private fun ChapterEndPage(
    nextChapterTitle: String,
    onNavigate: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            )
            .clickable { onNavigate() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Đã đọc xong chương này!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                text = "Chương tiếp theo",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = nextChapterTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            FilledTonalButton(
                onClick = onNavigate,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đọc chương tiếp theo", fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = "hoặc nhấn vào bất kỳ đâu để tiếp tục",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
    }
}

// ─── Card chương tiếp theo (SCROLL mode) ─────────────────────────────────────
@Composable
private fun NextChapterCard(
    nextChapterTitle: String,
    onNavigate: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Đã đọc xong chương này!",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = nextChapterTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Button(onClick = onNavigate, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Đọc chương tiếp theo")
            }
        }
    }
}

// ─── Ảnh trang hỗ trợ Pinch-to-Zoom, Double-tap Zoom & Single-tap ───────────
@Composable
private fun PageImage(
    url: String,
    pageNumber: Int,
    fillHeight: Boolean,
    onTap: () -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(target: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (targetScale - 1f)) / 2f
        val maxY = (containerSize.height * (targetScale - 1f)) / 2f
        return Offset(
            x = target.x.coerceIn(-maxX, maxX),
            y = target.y.coerceIn(-maxY, maxY)
        )
    }

    Box(
        modifier = (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pointerCount >= 2 || scale > 1.01f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            val newOffset = if (newScale > 1.01f) {
                                clampOffset(offset + panChange, newScale)
                            } else {
                                Offset.Zero
                            }
                            scale = newScale
                            offset = newOffset
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = url,
            contentDescription = "Trang $pageNumber",
            contentScale = if (fillHeight) ContentScale.Fit else ContentScale.FillWidth,
            onState = { state -> isLoading = state is AsyncImagePainter.State.Loading },
            modifier = (if (fillHeight) Modifier.fillMaxSize()
                        else Modifier.fillMaxWidth().wrapContentHeight())
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.padding(32.dp).size(40.dp)
            )
        }
    }
}
