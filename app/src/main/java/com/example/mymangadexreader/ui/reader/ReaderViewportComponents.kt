package com.example.mymangadexreader.ui.reader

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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import coil.request.ImageRequest
import com.example.mymangadexreader.data.NetworkMonitor
import com.example.mymangadexreader.ui.viewmodel.ReadingDirection
import com.example.mymangadexreader.ui.viewmodel.ReadingMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlin.math.absoluteValue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsBottomSheet(
    readingMode: ReadingMode,
    readingDirection: ReadingDirection,
    doublePageSpread: Boolean,
    autoCropBorders: Boolean,
    hasMangaId: Boolean,
    perMangaSettingsEnabled: Boolean,
    dataSaver: Boolean,
    keepScreenOn: Boolean,
    volumeKeyNavigation: Boolean,
    blueLightFilter: Boolean,
    readerBrightness: Float,
    autoScrollSpeed: Float,
    onTogglePerMangaSettings: () -> Unit,
    onToggleReadingMode: () -> Unit,
    onToggleReadingDirection: () -> Unit,
    onToggleDoublePageSpread: () -> Unit,
    onToggleAutoCropBorders: () -> Unit,
    onToggleDataSaver: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleVolumeKeyNav: () -> Unit,
    onToggleBlueLightFilter: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onAutoScrollSpeedChange: (Float) -> Unit,
    onOpenReport: () -> Unit = {},
    onDismiss: () -> Unit,
    showDataSaverOption: Boolean = true,
    showReportOption: Boolean = true,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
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

            if (hasMangaId) {
                ReaderSettingSwitchRow(
                    title = "Lưu cấu hình riêng cho truyện này",
                    subtitle = "Ghi nhớ chế độ đọc, hướng lật, trang đôi & cắt viền cho riêng bộ này",
                    checked = perMangaSettingsEnabled,
                    onCheckedChange = { onTogglePerMangaSettings() }
                )
                HorizontalDivider()
            }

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
                title = "Tự cắt viền trắng",
                subtitle = "Loại bỏ khoảng trắng dư ở mép trang truyện",
                checked = autoCropBorders,
                onCheckedChange = { onToggleAutoCropBorders() }
            )

            ReaderSettingSwitchRow(
                title = "Bộ lọc ánh sáng xanh",
                subtitle = "Phủ lớp màu ấm giúp dịu mắt khi đọc ban đêm",
                checked = blueLightFilter,
                onCheckedChange = { onToggleBlueLightFilter() }
            )

            if (showDataSaverOption) {
                ReaderSettingSwitchRow(
                    title = "Tiết kiệm dữ liệu (Data Saver)",
                    subtitle = "Tải ảnh dung lượng nhẹ hơn từ MangaDex",
                    checked = dataSaver,
                    onCheckedChange = { onToggleDataSaver() }
                )
            }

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

            extraContent?.invoke(this)

            if (showReportOption) {
                HorizontalDivider()

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenReport()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Báo lỗi chương")
                }
            }
        }
    }
}

@Composable
fun ReaderSettingSwitchRow(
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

/** Left page of [spread], except that the last spread reports the last page so the chapter can be finished. */
internal fun pageOfSpread(spread: Int, pageCount: Int, doublePageSpread: Boolean): Int {
    val lastPage = (pageCount - 1).coerceAtLeast(0)
    if (!doublePageSpread) return spread.coerceAtMost(lastPage)
    return if (spread * 2 + 1 >= lastPage) lastPage else spread * 2
}

/**
 * Page to report while scrolling, or null past the last page. A last page shorter than the screen never becomes
 * the first visible item, so it also counts once its bottom was scrolled into view. It has to be loaded: pages
 * without an image yet are so small that all of them fit on the screen. [resumedAtEnd] keeps the saved last page
 * after a rotation, until the reader scrolls.
 */
internal fun pageOfScroll(
    firstVisible: Int,
    pageCount: Int,
    lastPageLoaded: Boolean,
    scrolled: Boolean,
    lastPageBottom: Int?,
    viewportEnd: Int,
    resumedAtEnd: Boolean = false
): Int? {
    if (resumedAtEnd) return pageCount - 1
    val finished = lastPageLoaded && scrolled && lastPageBottom != null && lastPageBottom <= viewportEnd
    return if (finished) pageCount - 1 else firstVisible.takeIf { it < pageCount }
}

/**
 * Page to scroll to when [currentPage] was changed by a button or the slider, or null to stay. One page back from a
 * last page that was reached by scrolling is often on screen already, so step back from the first visible page.
 */
internal fun scrollTarget(
    currentPage: Int,
    reportedPage: Int?,
    firstVisible: Int,
    firstVisibleOffset: Int,
    pageCount: Int
): Int? {
    if (currentPage == reportedPage || currentPage !in 0 until pageCount) return null
    val backFromEnd = reportedPage == pageCount - 1 && currentPage == pageCount - 2
    if (backFromEnd && firstVisible <= currentPage) {
        return if (firstVisibleOffset > 0) firstVisible else (firstVisible - 1).coerceAtLeast(0)
    }
    return currentPage.takeIf { it != firstVisible }
}

/**
 * Keeps the page number and the viewport from chasing each other. The viewport only reports pages the reader
 * scrolled to; a page it reported itself never scrolls it back, and a jump by a button or the slider is not reported.
 */
internal class PageSync(private var followsViewport: Boolean = false) {
    private var sentPage: Int? = null

    fun onScrolledByReader() {
        followsViewport = true
    }

    fun pageToReport(visiblePage: Int?): Int? {
        if (!followsViewport || visiblePage == null) return null
        sentPage = visiblePage
        return visiblePage
    }

    fun cameFromViewport(page: Int): Boolean = page == sentPage

    fun onJump() {
        followsViewport = false
        sentPage = null
    }
}

@Composable
fun ScrollReadingMode(
    pages: List<String>,
    currentPage: Int,
    autoScrollEnabled: Boolean,
    autoScrollSpeed: Float,
    autoCropBorders: Boolean,
    hasNextChapter: Boolean,
    nextChapterTitle: String,
    commentThreadId: Int?,
    commentRepliesCount: Int,
    onOpenComments: () -> Unit,
    onPageChange: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onLongPressPage: (Int, String) -> Unit,
    onNextChapter: () -> Unit,
    onRetryPage: () -> Unit = {},
    imageLoader: ImageLoader = LocalContext.current.imageLoader
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    )

    var lastPageLoaded by remember(pages) { mutableStateOf(false) }
    val resumedAtEnd = remember(pages) { currentPage == pages.lastIndex }
    // Not lastScrolledForward: Compose resets that when a swipe at the very end cannot scroll any further.
    var scrolled by remember(pages) { mutableStateOf(false) }
    val reportedPage by remember(pages) {
        derivedStateOf {
            val layout = listState.layoutInfo
            pageOfScroll(
                firstVisible = listState.firstVisibleItemIndex,
                pageCount = pages.size,
                lastPageLoaded = lastPageLoaded,
                scrolled = scrolled,
                lastPageBottom = layout.visibleItemsInfo.lastOrNull { it.index == pages.lastIndex }
                    ?.let { it.offset + it.size },
                viewportEnd = layout.viewportEndOffset,
                resumedAtEnd = resumedAtEnd && !scrolled
            )
        }
    }

    val sync = remember(pages) { PageSync() }
    var jumps by remember { mutableIntStateOf(0) }
    val reportPage by rememberUpdatedState(onPageChange)

    LaunchedEffect(pages) {
        snapshotFlow { (listState.isScrollInProgress && jumps == 0) to reportedPage }.collect { (scrolling, page) ->
            if (scrolling) {
                scrolled = true
                sync.onScrolledByReader()
            }
            sync.pageToReport(page)?.let(reportPage)
        }
    }

    LaunchedEffect(currentPage) {
        if (sync.cameFromViewport(currentPage)) return@LaunchedEffect
        scrollTarget(
            currentPage = currentPage,
            reportedPage = reportedPage,
            firstVisible = listState.firstVisibleItemIndex,
            firstVisibleOffset = listState.firstVisibleItemScrollOffset,
            pageCount = pages.size
        )?.let {
            sync.onJump()
            jumps++
            try {
                scrolled = true
                listState.scrollToItem(it)
            } finally {
                jumps--
            }
            if (it != currentPage) reportPage(it)
        }
    }

    LaunchedEffect(autoScrollEnabled, autoScrollSpeed) {
        if (!autoScrollEnabled) return@LaunchedEffect
        while (isActive) {
            // Wait for the reader's own swipe to end; it would cancel this scroll.
            snapshotFlow { listState.isScrollInProgress }.first { !it }
            try {
                listState.scrollBy(3.5f * autoScrollSpeed)
            } catch (_: CancellationException) {
                ensureActive()
            }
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
                autoCropBorders = autoCropBorders,
                imageLoader = imageLoader,
                onTap = onToggleControls,
                onLongPress = { onLongPressPage(index + 1, pageUrl) },
                onRetry = onRetryPage,
                onLoaded = { if (index == pages.lastIndex) lastPageLoaded = true }
            )
        }
        if (hasNextChapter) {
            item {
                NextChapterCard(
                    nextChapterTitle = nextChapterTitle,
                    commentThreadId = commentThreadId,
                    commentRepliesCount = commentRepliesCount,
                    onOpenComments = onOpenComments,
                    onNavigate = onNextChapter,
                    modifier = Modifier.navigationBarsPadding().padding(bottom = READER_CONTROLS_HEIGHT)
                )
            }
        } else if (commentThreadId != null) {
            item {
                OutlinedButton(
                    onClick = onOpenComments,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = READER_CONTROLS_HEIGHT)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thảo luận chương ($commentRepliesCount bình luận)", color = Color.White)
                }
            }
        }
    }
}

@Composable
fun PageReadingMode(
    pages: List<String>,
    currentPage: Int,
    readingDirection: ReadingDirection,
    doublePageSpread: Boolean,
    autoCropBorders: Boolean,
    hasNextChapter: Boolean,
    nextChapterTitle: String,
    commentThreadId: Int?,
    commentRepliesCount: Int,
    onOpenComments: () -> Unit,
    onPageChange: (Int) -> Unit,
    onToggleControls: () -> Unit,
    onLongPressPage: (Int, String) -> Unit,
    onNextChapter: () -> Unit,
    onRetryPage: () -> Unit = {},
    imageLoader: ImageLoader = LocalContext.current.imageLoader
) {
    val spreadCount = if (doublePageSpread) (pages.size + 1) / 2 else pages.size
    val totalPageCount = if (hasNextChapter) spreadCount + 1 else spreadCount
    val initialSpreadIdx = if (doublePageSpread) currentPage / 2 else currentPage

    val pagerState = rememberPagerState(
        initialPage = initialSpreadIdx.coerceIn(0, (totalPageCount - 1).coerceAtLeast(0)),
        pageCount = { totalPageCount }
    )

    val sync = remember(pages) { PageSync(followsViewport = true) }
    var jumps by remember { mutableIntStateOf(0) }
    val reportPage by rememberUpdatedState(onPageChange)

    LaunchedEffect(pages) {
        snapshotFlow { (pagerState.isScrollInProgress && jumps == 0) to pagerState.currentPage }
            .collect { (scrolling, spread) ->
                if (scrolling) sync.onScrolledByReader()
                if (spread < spreadCount) {
                    sync.pageToReport(pageOfSpread(spread, pages.size, doublePageSpread))?.let(reportPage)
                }
            }
    }

    LaunchedEffect(currentPage, doublePageSpread) {
        if (sync.cameFromViewport(currentPage)) return@LaunchedEffect
        val targetSpread = if (doublePageSpread) currentPage / 2 else currentPage
        if (pagerState.currentPage != targetSpread && targetSpread < spreadCount) {
            sync.onJump()
            jumps++
            try {
                pagerState.animateScrollToPage(targetSpread)
            } finally {
                jumps--
            }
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
                                        autoCropBorders = autoCropBorders,
                                        imageLoader = imageLoader,
                                        onTap = onToggleControls,
                                        onLongPress = { onLongPressPage(secondIdx + 1, secondUrl) },
                                        onRetry = onRetryPage
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PageImage(
                                    url = firstUrl,
                                    pageNumber = firstIdx + 1,
                                    fillHeight = true,
                                    autoCropBorders = autoCropBorders,
                                    imageLoader = imageLoader,
                                    onTap = onToggleControls,
                                    onLongPress = { onLongPressPage(firstIdx + 1, firstUrl) },
                                    onRetry = onRetryPage
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                PageImage(
                                    url = firstUrl,
                                    pageNumber = firstIdx + 1,
                                    fillHeight = true,
                                    autoCropBorders = autoCropBorders,
                                    imageLoader = imageLoader,
                                    onTap = onToggleControls,
                                    onLongPress = { onLongPressPage(firstIdx + 1, firstUrl) },
                                    onRetry = onRetryPage
                                )
                            }
                            if (secondUrl != null) {
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    PageImage(
                                        url = secondUrl,
                                        pageNumber = secondIdx + 1,
                                        fillHeight = true,
                                        autoCropBorders = autoCropBorders,
                                        imageLoader = imageLoader,
                                        onTap = onToggleControls,
                                        onLongPress = { onLongPressPage(secondIdx + 1, secondUrl) },
                                        onRetry = onRetryPage
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val pageUrl = pages[spreadIdx]
                    PageImage(
                        url = pageUrl,
                        pageNumber = spreadIdx + 1,
                        fillHeight = true,
                        autoCropBorders = autoCropBorders,
                        imageLoader = imageLoader,
                        onTap = onToggleControls,
                        onLongPress = { onLongPressPage(spreadIdx + 1, pageUrl) },
                        onRetry = onRetryPage
                    )
                }
            } else {
                ChapterEndPage(
                    nextChapterTitle = nextChapterTitle,
                    commentThreadId = commentThreadId,
                    commentRepliesCount = commentRepliesCount,
                    onOpenComments = onOpenComments,
                    onNavigate = onNextChapter
                )
            }
        }
    }
}

@Composable
private fun ChapterEndPage(
    nextChapterTitle: String,
    commentThreadId: Int?,
    commentRepliesCount: Int,
    onOpenComments: () -> Unit,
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
            if (commentThreadId != null) {
                OutlinedButton(
                    onClick = onOpenComments,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thảo luận chương ($commentRepliesCount)")
                }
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

@Composable
private fun NextChapterCard(
    nextChapterTitle: String,
    commentThreadId: Int?,
    commentRepliesCount: Int,
    onOpenComments: () -> Unit,
    onNavigate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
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
            if (commentThreadId != null) {
                OutlinedButton(onClick = onOpenComments, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thảo luận chương ($commentRepliesCount)")
                }
            }
        }
    }
}

private const val LOADING_PAGE_ASPECT_RATIO = 0.7f
private const val MAX_AUTO_RETRIES = 3

/** Room below the last item, so the page controls do not cover its buttons. */
private val READER_CONTROLS_HEIGHT = 88.dp

@Composable
fun PageImage(
    url: String,
    pageNumber: Int,
    fillHeight: Boolean,
    autoCropBorders: Boolean = false,
    imageLoader: ImageLoader = LocalContext.current.imageLoader,
    onTap: () -> Unit,
    onLongPress: () -> Unit = {},
    onRetry: () -> Unit = {},
    onLoaded: () -> Unit = {}
) {
    val context = LocalContext.current
    var isLoading by remember { mutableStateOf(true) }
    var hasFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val imageModel = remember(url, autoCropBorders) {
        ImageRequest.Builder(context)
            .data(url)
            .apply {
                if (autoCropBorders) {
                    transformations(AutoCropWhiteBordersTransformation())
                }
            }
            .build()
    }

    fun clampOffset(target: Offset, targetScale: Float): Offset {
        if (targetScale <= 1f || containerSize == IntSize.Zero) return Offset.Zero
        val maxX = (containerSize.width * (targetScale - 1f)) / 2f
        val maxY = (containerSize.height * (targetScale - 1f)) / 2f
        return Offset(
            x = target.x.coerceIn(-maxX, maxX),
            y = target.y.coerceIn(-maxY, maxY)
        )
    }

    val isOnline by NetworkMonitor.isOnlineFlow.collectAsState()
    var autoRetries by remember { mutableIntStateOf(0) }
    LaunchedEffect(isOnline) { autoRetries = 0 }
    // A network is reported before it can be used, so one retry right away would often fail again.
    LaunchedEffect(hasFailed, isOnline, attempt) {
        if (hasFailed && isOnline && autoRetries < MAX_AUTO_RETRIES) {
            delay(2_000L shl autoRetries)
            autoRetries++
            attempt++
        }
    }

    Box(
        modifier = when {
            fillHeight -> Modifier.fillMaxSize()
            // Without a page-sized placeholder the whole chapter fits on the screen until its images arrive, and
            // the list falls back to page 1 instead of the saved page. A failed page keeps its place too.
            isLoading || hasFailed -> Modifier.fillMaxWidth().aspectRatio(LOADING_PAGE_ASPECT_RATIO)
            else -> Modifier.fillMaxWidth()
        }
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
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
        key(attempt) {
            AsyncImage(
                model = imageModel,
                imageLoader = imageLoader,
                contentDescription = "Trang $pageNumber",
                contentScale = if (fillHeight) ContentScale.Fit else ContentScale.FillWidth,
                onState = { state ->
                    isLoading = state is AsyncImagePainter.State.Loading
                    hasFailed = state is AsyncImagePainter.State.Error
                    if (state is AsyncImagePainter.State.Success) onLoaded()
                },
                modifier = (if (fillHeight) Modifier.fillMaxSize()
                else Modifier.fillMaxWidth().wrapContentHeight())
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        }
        if (hasFailed) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp)
            ) {
                Text("Không tải được trang $pageNumber", color = Color.White, textAlign = TextAlign.Center)
                FilledTonalButton(onClick = { onRetry(); attempt++ }) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Thử lại")
                }
            }
        }
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.padding(32.dp).size(40.dp)
            )
        }
    }
}
