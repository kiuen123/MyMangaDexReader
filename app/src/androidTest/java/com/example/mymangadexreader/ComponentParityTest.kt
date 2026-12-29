package com.example.mymangadexreader

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowBackIos
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import com.example.mymangadexreader.data.LanguagePreference
import com.example.mymangadexreader.data.ReadingHistoryEntry
import com.example.mymangadexreader.data.local.PageBookmarkEntity
import com.example.mymangadexreader.data.model.MangaAttributes
import com.example.mymangadexreader.data.model.MangaData
import com.example.mymangadexreader.data.model.MangaRatingStats
import com.example.mymangadexreader.data.model.MangaStatisticsData
import com.example.mymangadexreader.data.secret.NhentaiImageLoader
import com.example.mymangadexreader.data.secret.SecretBookmark
import com.example.mymangadexreader.data.secret.SecretGallerySummary
import com.example.mymangadexreader.data.secret.SecretHistoryEntry
import com.example.mymangadexreader.ui.components.AppTopBar
import com.example.mymangadexreader.ui.components.CoverCardBody
import com.example.mymangadexreader.ui.components.CoverGrid
import com.example.mymangadexreader.ui.components.CoverGridStyle
import com.example.mymangadexreader.ui.components.CoverListRow
import com.example.mymangadexreader.ui.components.CoverThumbnail
import com.example.mymangadexreader.ui.components.ErrorState
import com.example.mymangadexreader.ui.components.LoadMoreEffect
import com.example.mymangadexreader.ui.components.LoginRequiredDialog
import com.example.mymangadexreader.ui.components.MangaCard
import com.example.mymangadexreader.ui.components.SettingSwitchRow
import com.example.mymangadexreader.ui.components.SettingsSectionCard
import com.example.mymangadexreader.ui.components.TopBarTitle
import com.example.mymangadexreader.ui.components.loadMoreFooter
import com.example.mymangadexreader.ui.reader.PageActionsDialog
import com.example.mymangadexreader.ui.reader.ReaderBottomBar
import com.example.mymangadexreader.ui.reader.ReaderTopBar
import com.example.mymangadexreader.ui.screens.secret.SecretGalleryCard
import com.example.mymangadexreader.ui.screens.secret.languageFlagOrCode
import com.example.mymangadexreader.ui.theme.MyMangaDexReaderTheme
import com.example.mymangadexreader.ui.util.formatCompactCount
import com.example.mymangadexreader.ui.util.formatRelativeTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ComponentParityTest {
    @get:Rule
    val rule = createComposeRule()

    private fun assertSamePixels(
        old: @Composable () -> Unit,
        new: @Composable () -> Unit,
        boxWidth: Dp = 320.dp
    ) {
        var showNew by mutableStateOf(false)
        rule.setContent {
            MyMangaDexReaderTheme {
                val bg = MaterialTheme.colorScheme.background
                Box(Modifier.testTag("box").width(boxWidth).background(bg)) {
                    if (showNew) new() else old()
                }
            }
        }
        rule.waitForIdle()
        val a = rule.onNodeWithTag("box").captureToImage().asAndroidBitmap()
        rule.runOnIdle { showNew = true }
        rule.waitForIdle()
        val b = rule.onNodeWithTag("box").captureToImage().asAndroidBitmap()
        assertTrue("Giao diện khác bản cũ", a.sameAs(b))
    }

    @Composable
    private fun LegacyErrorA(
        message: String,
        onRetry: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(16.dp)
            )
            Button(onClick = onRetry) { Text("Thử lại") }
        }
    }

    @Composable
    private fun LegacyErrorB(
        message: String,
        onRetry: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        Column(
            modifier = modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )
            Button(onClick = onRetry) { Text("Thử lại") }
        }
    }

    private fun LazyGridScope.legacyLoadMoreError(message: String, onRetry: () -> Unit) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onRetry) {
                    Text("Thử lại")
                }
            }
        }
    }

    private val longErrorMessage =
        "Không thể kết nối đến máy chủ MangaDex lúc này. Vui lòng kiểm tra kết nối mạng hoặc thử lại sau ít phút."

    @Test
    fun sameTextHasIdenticalPixels() {
        assertSamePixels(
            old = { Text("Xin chào MangaDex") },
            new = { Text("Xin chào MangaDex") }
        )
    }

    @Test
    fun extraOneDpPaddingIsDetectedAsDifferent() {
        assertThrows(AssertionError::class.java) {
            assertSamePixels(
                old = { Text("Xin chào MangaDex") },
                new = { Text("Xin chào MangaDex", Modifier.padding(1.dp)) }
            )
        }
    }

    @Test
    fun errorStateGroupAShortMatchesLegacy() {
        assertSamePixels(
            old = {
                Box(Modifier.fillMaxWidth()) {
                    LegacyErrorA("Lỗi", {}, Modifier.align(Alignment.Center))
                }
            },
            new = {
                Box(Modifier.fillMaxWidth()) {
                    ErrorState(
                        message = "Lỗi",
                        onRetry = {},
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                        spacing = 16.dp
                    )
                }
            }
        )
    }

    @Test
    fun errorStateGroupALongMatchesLegacy() {
        assertSamePixels(
            old = {
                Box(Modifier.fillMaxWidth()) {
                    LegacyErrorA(longErrorMessage, {}, Modifier.align(Alignment.Center))
                }
            },
            new = {
                Box(Modifier.fillMaxWidth()) {
                    ErrorState(
                        message = longErrorMessage,
                        onRetry = {},
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(start = 16.dp, top = 16.dp, end = 16.dp),
                        spacing = 16.dp
                    )
                }
            }
        )
    }

    @Test
    fun errorStateGroupBShortMatchesLegacy() {
        assertSamePixels(
            old = {
                Box(Modifier.fillMaxWidth()) {
                    LegacyErrorB("Lỗi", {}, Modifier.align(Alignment.Center))
                }
            },
            new = {
                Box(Modifier.fillMaxWidth()) {
                    ErrorState(
                        message = "Lỗi",
                        onRetry = {},
                        modifier = Modifier.align(Alignment.Center).padding(16.dp)
                    )
                }
            }
        )
    }

    @Test
    fun errorStateGroupBLongMatchesLegacy() {
        assertSamePixels(
            old = {
                Box(Modifier.fillMaxWidth()) {
                    LegacyErrorB(longErrorMessage, {}, Modifier.align(Alignment.Center))
                }
            },
            new = {
                Box(Modifier.fillMaxWidth()) {
                    ErrorState(
                        message = longErrorMessage,
                        onRetry = {},
                        modifier = Modifier.align(Alignment.Center).padding(16.dp)
                    )
                }
            }
        )
    }

    @Test
    fun loadMoreFooterErrorMatchesLegacy() {
        assertSamePixels(
            old = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                ) {
                    legacyLoadMoreError("Không thể tải thêm truyện", {})
                }
            },
            new = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                ) {
                    loadMoreFooter(
                        isLoading = false,
                        error = "Không thể tải thêm truyện",
                        onRetry = {}
                    )
                }
            }
        )
    }

    @Test
    fun loadMoreFooterDefaultIndicatorIs32Dp() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MyMangaDexReaderTheme {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.width(320.dp).height(120.dp)
                ) {
                    loadMoreFooter(isLoading = true)
                }
            }
        }
        rule.mainClock.advanceTimeByFrame()
        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertWidthIsEqualTo(32.dp)
            .assertHeightIsEqualTo(32.dp)
    }

    @Test
    fun loadMoreFooterSecretIndicatorIs28Dp() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MyMangaDexReaderTheme {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.width(320.dp).height(120.dp)
                ) {
                    loadMoreFooter(isLoading = true, indicatorSize = 28.dp)
                }
            }
        }
        rule.mainClock.advanceTimeByFrame()
        rule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate))
            .assertWidthIsEqualTo(28.dp)
            .assertHeightIsEqualTo(28.dp)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun LegacyTopBar(
        onBack: () -> Unit,
        text: String,
        subtitle: String? = null,
        subtitleColor: Color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
        maxLines: Int = 1,
        actions: @Composable RowScope.() -> Unit = {}
    ) {
        TopAppBar(
            title = {
                if (subtitle == null) {
                    Text(
                        text = text,
                        fontWeight = FontWeight.Bold,
                        maxLines = maxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Column {
                        Text(
                            text = text,
                            fontWeight = FontWeight.Bold,
                            maxLines = maxLines,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = subtitleColor
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        )
    }

    @Test
    fun appTopBarTitleOnlyMatchesLegacy() {
        assertSamePixels(
            old = { LegacyTopBar(onBack = {}, text = "Dấu trang", maxLines = Int.MAX_VALUE) },
            new = {
                AppTopBar(onBack = {}) {
                    TopBarTitle(text = "Dấu trang", maxLines = Int.MAX_VALUE)
                }
            }
        )
    }

    @Test
    fun appTopBarTitleWithSubtitleMatchesLegacy() {
        assertSamePixels(
            old = {
                LegacyTopBar(
                    onBack = {},
                    text = "Truyện mới cập nhật",
                    subtitle = "Từ Thư viện & MDList",
                    subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            new = {
                AppTopBar(onBack = {}) {
                    TopBarTitle(
                        text = "Truyện mới cập nhật",
                        subtitle = "Từ Thư viện & MDList",
                        subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    @Test
    fun appTopBarLongTruncatedTitleMatchesLegacy() {
        val longTitle = "Một tiêu đề truyện hoặc danh sách cực kỳ dài phải bị cắt bớt"
        assertSamePixels(
            old = { LegacyTopBar(onBack = {}, text = longTitle) },
            new = {
                AppTopBar(onBack = {}) {
                    TopBarTitle(text = longTitle)
                }
            }
        )
    }

    @Test
    fun appTopBarWithActionsMatchesLegacy() {
        val actions: @Composable RowScope.() -> Unit = {
            IconButton(onClick = {}) {
                Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
            }
        }
        assertSamePixels(
            old = {
                LegacyTopBar(
                    onBack = {},
                    text = "Cập nhật",
                    subtitle = "Toàn MangaDex",
                    actions = actions
                )
            },
            new = {
                AppTopBar(onBack = {}, actions = actions) {
                    TopBarTitle(text = "Cập nhật", subtitle = "Toàn MangaDex")
                }
            }
        )
    }

    @Composable
    private fun LegacySettingsSectionCard(
        title: String,
        icon: ImageVector? = null,
        content: @Composable ColumnScope.() -> Unit
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                content()
            }
        }
    }

    @Composable
    private fun LegacySettingSwitchRow(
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

    @Test
    fun settingSwitchRowCheckedMatchesLegacy() {
        assertSamePixels(
            old = {
                LegacySettingSwitchRow(
                    title = "Giữ màn hình luôn sáng",
                    subtitle = "Không tự tắt màn hình khi đang đọc",
                    checked = true,
                    onCheckedChange = {}
                )
            },
            new = {
                SettingSwitchRow(
                    title = "Giữ màn hình luôn sáng",
                    subtitle = "Không tự tắt màn hình khi đang đọc",
                    checked = true,
                    onCheckedChange = {}
                )
            }
        )
    }

    @Test
    fun settingSwitchRowUncheckedMatchesLegacy() {
        assertSamePixels(
            old = {
                LegacySettingSwitchRow(
                    title = "Tự cắt viền trắng",
                    subtitle = "Loại bỏ khoảng trắng dư ở mép trang truyện",
                    checked = false,
                    onCheckedChange = {}
                )
            },
            new = {
                SettingSwitchRow(
                    title = "Tự cắt viền trắng",
                    subtitle = "Loại bỏ khoảng trắng dư ở mép trang truyện",
                    checked = false,
                    onCheckedChange = {}
                )
            }
        )
    }

    @Test
    fun settingsSectionCardWithIconMatchesLegacy() {
        assertSamePixels(
            old = {
                LegacySettingsSectionCard(title = "Giao diện", icon = Icons.Default.Palette) {
                    Text("Nội dung mẫu")
                }
            },
            new = {
                SettingsSectionCard(title = "Giao diện", icon = Icons.Default.Palette) {
                    Text("Nội dung mẫu")
                }
            }
        )
    }

    @Test
    fun settingsSectionCardWithoutIconMatchesLegacy() {
        assertSamePixels(
            old = {
                LegacySettingsSectionCard(title = "Trình đọc mặc định") {
                    Text("Nội dung mẫu")
                }
            },
            new = {
                SettingsSectionCard(title = "Trình đọc mặc định") {
                    Text("Nội dung mẫu")
                }
            }
        )
    }

    @Test
    fun loginRequiredDialogDisplaysExpectedTexts() {
        rule.setContent {
            MyMangaDexReaderTheme {
                LoginRequiredDialog(
                    message = "Bạn cần đăng nhập để tiếp tục.",
                    onLogin = {},
                    onDismiss = {},
                    dismissLabel = "Hủy"
                )
            }
        }
        rule.onNodeWithText("Yêu cầu đăng nhập").assertIsDisplayed()
        rule.onNodeWithText("Bạn cần đăng nhập để tiếp tục.").assertIsDisplayed()
        rule.onNodeWithText("Đăng nhập").assertIsDisplayed()
        rule.onNodeWithText("Hủy").assertIsDisplayed()
    }

    @Test
    fun loginRequiredDialogConfirmCallsDismissBeforeLogin() {
        val events = mutableListOf<String>()
        rule.setContent {
            MyMangaDexReaderTheme {
                LoginRequiredDialog(
                    message = "Nội dung",
                    onLogin = { events.add("login") },
                    onDismiss = { events.add("dismiss") }
                )
            }
        }
        rule.onNodeWithText("Đăng nhập").performClick()
        assertEquals(listOf("dismiss", "login"), events)
    }

    @Test
    fun loginRequiredDialogDismissCallsOnlyDismiss() {
        val events = mutableListOf<String>()
        rule.setContent {
            MyMangaDexReaderTheme {
                LoginRequiredDialog(
                    message = "Nội dung",
                    onLogin = { events.add("login") },
                    onDismiss = { events.add("dismiss") }
                )
            }
        }
        rule.onNodeWithText("Để sau").performClick()
        assertEquals(listOf("dismiss"), events)
    }

    @Test
    fun coverGridCompactMatchesLegacy() {
        val sampleItems = (1..4).toList()
        assertSamePixels(
            old = {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 150.dp),
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sampleItems, key = { it }) {
                        Card(Modifier.height(60.dp)) { Text("Truyện $it", Modifier.padding(8.dp)) }
                    }
                }
            },
            new = {
                CoverGrid(
                    style = CoverGridStyle.Compact,
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                ) {
                    items(sampleItems, key = { it }) {
                        Card(Modifier.height(60.dp)) { Text("Truyện $it", Modifier.padding(8.dp)) }
                    }
                }
            }
        )
    }

    @Test
    fun coverGridComfortableMatchesLegacy() {
        val sampleItems = (1..4).toList()
        assertSamePixels(
            old = {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(sampleItems, key = { it }) {
                        Card(Modifier.height(60.dp)) { Text("Truyện $it", Modifier.padding(8.dp)) }
                    }
                }
            },
            new = {
                CoverGrid(
                    style = CoverGridStyle.Comfortable,
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                ) {
                    items(sampleItems, key = { it }) {
                        Card(Modifier.height(60.dp)) { Text("Truyện $it", Modifier.padding(8.dp)) }
                    }
                }
            }
        )
    }

    @Test
    fun loadMoreEffectCallsOnceWhenScrolledToEnd() {
        var calls = 0
        lateinit var gridState: LazyGridState
        lateinit var scope: CoroutineScope
        val sampleItems = (0 until 20).toList()
        rule.setContent {
            gridState = rememberLazyGridState()
            scope = rememberCoroutineScope()
            MyMangaDexReaderTheme {
                LoadMoreEffect(
                    state = gridState,
                    shouldLoad = { lastVisible, total -> total > 0 && lastVisible >= total - 2 },
                    onLoadMore = { calls++ }
                )
                CoverGrid(
                    style = CoverGridStyle.Compact,
                    modifier = Modifier.width(320.dp).height(200.dp),
                    state = gridState
                ) {
                    items(sampleItems, key = { it }) {
                        Box(Modifier.height(80.dp)) { Text("Mục $it") }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(0, calls)

        rule.runOnIdle { scope.launch { gridState.scrollToItem(19) } }
        rule.waitForIdle()
        assertEquals(1, calls)

        rule.runOnIdle { scope.launch { gridState.scrollToItem(18) } }
        rule.waitForIdle()
        assertEquals(1, calls)
    }

    @Test
    fun loadMoreEffectDoesNotCallWhenShouldLoadIsFalse() {
        var calls = 0
        lateinit var gridState: LazyGridState
        lateinit var scope: CoroutineScope
        val sampleItems = (0 until 20).toList()
        rule.setContent {
            gridState = rememberLazyGridState()
            scope = rememberCoroutineScope()
            MyMangaDexReaderTheme {
                LoadMoreEffect(
                    state = gridState,
                    shouldLoad = { _, _ -> false },
                    onLoadMore = { calls++ }
                )
                CoverGrid(
                    style = CoverGridStyle.Compact,
                    modifier = Modifier.width(320.dp).height(200.dp),
                    state = gridState
                ) {
                    items(sampleItems, key = { it }) {
                        Box(Modifier.height(80.dp)) { Text("Mục $it") }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle { scope.launch { gridState.scrollToItem(19) } }
        rule.waitForIdle()
        assertEquals(0, calls)
    }

    @Test
    fun loadMoreEffectCallsLatestCallbackAfterRecompose() {
        var version by mutableIntStateOf(1)
        val calledVersions = mutableListOf<Int>()
        lateinit var gridState: LazyGridState
        lateinit var scope: CoroutineScope
        val sampleItems = (0 until 20).toList()
        rule.setContent {
            gridState = rememberLazyGridState()
            scope = rememberCoroutineScope()
            val capturedVersion = version
            MyMangaDexReaderTheme {
                LoadMoreEffect(
                    state = gridState,
                    shouldLoad = { lastVisible, total -> total > 0 && lastVisible >= total - 2 },
                    onLoadMore = { calledVersions.add(capturedVersion) }
                )
                CoverGrid(
                    style = CoverGridStyle.Compact,
                    modifier = Modifier.width(320.dp).height(200.dp),
                    state = gridState
                ) {
                    items(sampleItems, key = { it }) {
                        Box(Modifier.height(80.dp)) { Text("Mục $it") }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertTrue(calledVersions.isEmpty())

        rule.runOnIdle { version = 2 }
        rule.waitForIdle()
        rule.runOnIdle { scope.launch { gridState.scrollToItem(19) } }
        rule.waitForIdle()
        assertEquals(listOf(2), calledVersions)
    }

    @Composable
    private fun LegacyMangaCard(
        manga: MangaData,
        statistics: MangaStatisticsData? = null,
        onClick: () -> Unit
    ) {
        val selectedLang = LanguagePreference.selectedLanguage
        val availableLangs = manga.attributes.availableTranslatedLanguages?.filterNotNull() ?: emptyList()
        val lastChapter = manga.attributes.lastChapter
        val langFlag: String? = if (selectedLang.code == "all") null else selectedLang.flag

        Card(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column {
                AsyncImage(
                    model = null,
                    contentDescription = manga.attributes.getTitle(),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                )
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = manga.attributes.getTitle(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            val flags = availableLangs.take(4).mapNotNull { code ->
                                LanguagePreference.supportedLanguages.firstOrNull { it.code == code }?.flag
                            }
                            if (flags.isNotEmpty()) {
                                Text(text = flags.joinToString(""), style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (langFlag != null) {
                            Text(text = langFlag, style = MaterialTheme.typography.labelSmall)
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
    }

    @Composable
    private fun LegacyLibraryMangaCard(manga: MangaData, onClick: () -> Unit) {
        Card(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column {
                AsyncImage(
                    model = null,
                    contentDescription = manga.attributes.getTitle(),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                )
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Text(
                        text = manga.attributes.getTitle(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    manga.attributes.status?.let {
                        Text(
                            text = it.replaceFirstChar { c -> c.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun LegacySecretGalleryCard(
        item: SecretGallerySummary,
        onClick: () -> Unit,
        onLongClick: (() -> Unit)? = null,
        isBlacklisted: Boolean = false
    ) {
        val context = LocalContext.current
        val imageLoader = remember(context) { NhentaiImageLoader.get(context) }

        Card(
            modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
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
                            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)),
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

    private fun sampleManga(
        title: String,
        status: String? = "ongoing",
        lastChapter: String? = null,
        langs: List<String>? = null
    ) = MangaData(
        id = "m1",
        type = "manga",
        attributes = MangaAttributes(
            title = mapOf("en" to title),
            description = null,
            status = status,
            contentRating = "safe",
            tags = emptyList(),
            year = 2024,
            state = "published",
            lastChapter = lastChapter,
            availableTranslatedLanguages = langs
        ),
        relationships = emptyList()
    )

    @Test
    fun mangaCardShortWithoutStatsMatchesLegacy() {
        val manga = sampleManga("One Piece", status = "ongoing", lastChapter = null, langs = emptyList())
        assertSamePixels(
            old = { LegacyMangaCard(manga = manga, statistics = null, onClick = {}) },
            new = { MangaCard(manga = manga, statistics = null, onClick = {}) },
            boxWidth = 140.dp
        )
    }

    @Test
    fun mangaCardLongWithStatsAndChapterMatchesLegacy() {
        val manga = sampleManga(
            "Một tên truyện rất dài để kiểm tra cắt hai dòng",
            status = "completed",
            lastChapter = "120",
            langs = listOf("vi", "en")
        )
        val stats = MangaStatisticsData(rating = MangaRatingStats(bayesian = 8.9), follows = 12_300)
        assertSamePixels(
            old = { LegacyMangaCard(manga = manga, statistics = stats, onClick = {}) },
            new = { MangaCard(manga = manga, statistics = stats, onClick = {}) },
            boxWidth = 140.dp
        )
    }

    @Test
    fun legacyLibraryMangaCardMatchesItself() {
        val manga = sampleManga("Naruto", status = "completed")
        assertSamePixels(
            old = { LegacyLibraryMangaCard(manga = manga, onClick = {}) },
            new = { LegacyLibraryMangaCard(manga = manga, onClick = {}) },
            boxWidth = 140.dp
        )
    }

    @Test
    fun libraryMangaCardShortMatchesLegacy() {
        val manga = sampleManga("Naruto", status = "completed")
        assertSamePixels(
            old = { LegacyLibraryMangaCard(manga = manga, onClick = {}) },
            new = {
                Card(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    CoverCardBody(
                        coverUrl = null,
                        title = manga.attributes.getTitle(),
                        imageLoader = LocalContext.current.imageLoader,
                        cornerRadius = 10.dp,
                        titleStyle = MaterialTheme.typography.bodySmall,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        manga.attributes.status?.let {
                            Text(
                                text = it.replaceFirstChar { c -> c.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            boxWidth = 140.dp
        )
    }

    @Test
    fun libraryMangaCardLongMatchesLegacy() {
        val manga = sampleManga("Một tên truyện dài trong thư viện để xuống hai dòng", status = "ongoing")
        assertSamePixels(
            old = { LegacyLibraryMangaCard(manga = manga, onClick = {}) },
            new = {
                Card(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    CoverCardBody(
                        coverUrl = null,
                        title = manga.attributes.getTitle(),
                        imageLoader = LocalContext.current.imageLoader,
                        cornerRadius = 10.dp,
                        titleStyle = MaterialTheme.typography.bodySmall,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        manga.attributes.status?.let {
                            Text(
                                text = it.replaceFirstChar { c -> c.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            boxWidth = 140.dp
        )
    }

    @Test
    fun secretGalleryCardNormalMatchesLegacy() {
        val item = SecretGallerySummary(
            id = 12345L,
            title = "Truyện mẫu dài để kiểm tra xuống hai dòng",
            coverUrl = "",
            numPages = 24,
            numFavorites = 1_200,
            language = "english"
        )
        assertSamePixels(
            old = { LegacySecretGalleryCard(item = item, onClick = {}, isBlacklisted = false) },
            new = { SecretGalleryCard(item = item, onClick = {}, isBlacklisted = false) },
            boxWidth = 140.dp
        )
    }

    @Test
    fun secretGalleryCardBlacklistedMatchesLegacy() {
        val item = SecretGallerySummary(
            id = 67890L,
            title = "Truyện bị chặn",
            coverUrl = "",
            numPages = 16,
            numFavorites = 0,
            language = "japanese"
        )
        assertSamePixels(
            old = { LegacySecretGalleryCard(item = item, onClick = {}, isBlacklisted = true) },
            new = { SecretGalleryCard(item = item, onClick = {}, isBlacklisted = true) },
            boxWidth = 140.dp
        )
    }

    private val oldTimestamp = 1_700_000_000_000L

    @Test
    fun recentlyReadItemMatchesLegacy() {
        val entry = ReadingHistoryEntry(
            mangaId = "m1",
            mangaTitle = "Một tên truyện rất dài trong lịch sử đọc để kiểm tra xuống hai dòng",
            coverUrl = null,
            chapterId = "c1",
            chapterTitle = "Ch.12 - Chương dài để kiểm tra cắt dòng",
            currentPage = 4,
            totalPages = 24,
            lastReadAt = oldTimestamp
        )
        assertSamePixels(
            old = {
                Surface(modifier = Modifier.fillMaxWidth(), onClick = {}) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = entry.coverUrl,
                            contentDescription = entry.mangaTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.width(64.dp).height(90.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.mangaTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(entry.chapterTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(
                                    progress = { 5f / 24f },
                                    modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Text("5/24", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(formatRelativeTime(entry.lastReadAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalIconButton(onClick = {}) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Tiếp tục đọc", modifier = Modifier.size(22.dp))
                            }
                            IconButton(onClick = {}) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa khỏi lịch sử", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            new = {
                Surface(modifier = Modifier.fillMaxWidth(), onClick = {}) {
                    CoverListRow(
                        cover = { CoverThumbnail(entry.coverUrl, entry.mangaTitle, 64.dp, 90.dp, LocalContext.current.imageLoader) },
                        contentPadding = 12.dp,
                        textSpacing = 4.dp,
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalIconButton(onClick = {}) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Tiếp tục đọc", modifier = Modifier.size(22.dp))
                                }
                                IconButton(onClick = {}) {
                                    Icon(Icons.Default.Delete, contentDescription = "Xóa khỏi lịch sử", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    ) {
                        Text(entry.mangaTitle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(entry.chapterTitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { 5f / 24f },
                                modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text("5/24", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatRelativeTime(entry.lastReadAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        )
    }

    @Test
    fun bookmarkItemCardWithNoteMatchesLegacy() {
        val bookmark = PageBookmarkEntity(
            mangaId = "m1",
            mangaTitle = "Tên truyện dấu trang dài để kiểm tra hai dòng",
            coverUrl = null,
            chapterId = "c1",
            chapterTitle = "Ch.10 - Đoạn hay",
            pageIndex = 7,
            note = "Cảnh chiến đấu rất đẹp",
            createdAt = oldTimestamp
        )
        assertSamePixels(
            old = {
                Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(width = 56.dp, height = 80.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(bookmark.mangaTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Trang ${bookmark.pageIndex + 1} · ${bookmark.chapterTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bookmark.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = {}) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa dấu trang", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            new = {
                Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    CoverListRow(
                        cover = {
                            Box(
                                modifier = Modifier.size(width = 56.dp, height = 80.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        contentPadding = 12.dp,
                        textSpacing = 4.dp,
                        trailing = {
                            IconButton(onClick = {}) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa dấu trang", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    ) {
                        Text(bookmark.mangaTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Trang ${bookmark.pageIndex + 1} · ${bookmark.chapterTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(bookmark.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }

    @Test
    fun bookmarkItemCardWithoutNoteMatchesLegacy() {
        val bookmark = PageBookmarkEntity(
            mangaId = "m1",
            mangaTitle = "Tên truyện dấu trang ngắn",
            coverUrl = null,
            chapterId = "c1",
            chapterTitle = "Ch.2",
            pageIndex = 0,
            note = "",
            createdAt = oldTimestamp
        )
        assertSamePixels(
            old = {
                Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(width = 56.dp, height = 80.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(bookmark.mangaTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Trang ${bookmark.pageIndex + 1} · ${bookmark.chapterTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = {}) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa dấu trang", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            new = {
                Card(onClick = {}, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    CoverListRow(
                        cover = {
                            Box(
                                modifier = Modifier.size(width = 56.dp, height = 80.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        contentPadding = 12.dp,
                        textSpacing = 4.dp,
                        trailing = {
                            IconButton(onClick = {}) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa dấu trang", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    ) {
                        Text(bookmark.mangaTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Trang ${bookmark.pageIndex + 1} · ${bookmark.chapterTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }

    @Test
    fun trackedMangaUpdateCardMatchesLegacy() {
        val manga = sampleManga("Tên truyện theo dõi dài để kiểm tra cập nhật", status = "ongoing", lastChapter = "42")
        assertSamePixels(
            old = {
                Card(modifier = Modifier.fillMaxWidth().clickable {}, shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(model = null, contentDescription = manga.attributes.getTitle(), contentScale = ContentScale.Crop, modifier = Modifier.width(64.dp).height(92.dp).clip(RoundedCornerShape(8.dp)))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(manga.attributes.getTitle(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Badge(containerColor = MaterialTheme.colorScheme.error) { Text("MỚI", color = MaterialTheme.colorScheme.onError) }
                            }
                            Text("Ch.42", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            SuggestionChip(onClick = {}, label = { Text("Thư viện", style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
            },
            new = {
                Card(modifier = Modifier.fillMaxWidth().clickable {}, shape = RoundedCornerShape(12.dp), elevation = CardDefaults.cardElevation(defaultElevation = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    CoverListRow(
                        cover = { CoverThumbnail(null, manga.attributes.getTitle(), 64.dp, 92.dp, LocalContext.current.imageLoader) },
                        contentPadding = 10.dp,
                        textSpacing = 4.dp
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(manga.attributes.getTitle(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Badge(containerColor = MaterialTheme.colorScheme.error) { Text("MỚI", color = MaterialTheme.colorScheme.onError) }
                        }
                        Text("Ch.42", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        SuggestionChip(onClick = {}, label = { Text("Thư viện", style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        )
    }

    @Test
    fun secretBookmarkRowMatchesLegacy() {
        val bookmark = SecretBookmark(
            galleryId = 999L,
            title = "Tiêu đề dấu trang riêng tư rất dài để xuống dòng",
            coverUrl = "",
            pageIndex = 5,
            note = "Ghi chú mẫu",
            createdAt = oldTimestamp
        )
        assertSamePixels(
            old = {
                val loader = NhentaiImageLoader.get(LocalContext.current)
                Card(modifier = Modifier.fillMaxWidth().clickable {}, shape = RoundedCornerShape(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(model = bookmark.coverUrl, imageLoader = loader, contentDescription = bookmark.title, contentScale = ContentScale.Crop, modifier = Modifier.width(64.dp).height(92.dp).clip(RoundedCornerShape(8.dp)).clickable {})
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(bookmark.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Trang ${bookmark.pageIndex + 1}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                            Text(bookmark.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = {}) { Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa") }
                    }
                }
            },
            new = {
                val loader = NhentaiImageLoader.get(LocalContext.current)
                Card(modifier = Modifier.fillMaxWidth().clickable {}, shape = RoundedCornerShape(12.dp)) {
                    CoverListRow(
                        cover = { CoverThumbnail(bookmark.coverUrl, bookmark.title, 64.dp, 92.dp, loader, Modifier.clickable {}) },
                        contentPadding = 10.dp,
                        textSpacing = 2.dp,
                        trailing = { IconButton(onClick = {}) { Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa") } }
                    ) {
                        Text(bookmark.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("Trang ${bookmark.pageIndex + 1}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        Text(bookmark.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        )
    }

    @Test
    fun secretHistoryRowMatchesLegacy() {
        val entry = SecretHistoryEntry(
            galleryId = 888L,
            title = "Tiêu đề lịch sử riêng tư rất dài để xuống hai dòng",
            coverUrl = "",
            currentPage = 2,
            numPages = 30,
            lastReadAt = oldTimestamp
        )
        assertSamePixels(
            old = {
                val loader = NhentaiImageLoader.get(LocalContext.current)
                Card(modifier = Modifier.fillMaxWidth().clickable {}, shape = RoundedCornerShape(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(model = entry.coverUrl, imageLoader = loader, contentDescription = entry.title, contentScale = ContentScale.Crop, modifier = Modifier.width(64.dp).height(92.dp).clip(RoundedCornerShape(8.dp)).clickable {})
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("#${entry.galleryId} • Trang ${entry.currentPage + 1}/${entry.numPages.coerceAtLeast(1)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            Text(formatRelativeTime(entry.lastReadAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = {}) { Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa") }
                    }
                }
            },
            new = {
                val loader = NhentaiImageLoader.get(LocalContext.current)
                Card(modifier = Modifier.fillMaxWidth().clickable {}, shape = RoundedCornerShape(12.dp)) {
                    CoverListRow(
                        cover = { CoverThumbnail(entry.coverUrl, entry.title, 64.dp, 92.dp, loader, Modifier.clickable {}) },
                        contentPadding = 10.dp,
                        trailing = { IconButton(onClick = {}) { Icon(Icons.Default.DeleteOutline, contentDescription = "Xóa") } }
                    ) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("#${entry.galleryId} • Trang ${entry.currentPage + 1}/${entry.numPages.coerceAtLeast(1)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        Text(formatRelativeTime(entry.lastReadAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        )
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun LegacyReaderTopBar(
        title: String,
        subtitle: String?,
        actions: @Composable RowScope.() -> Unit = {}
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = {}) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
                }
            },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Black.copy(alpha = 0.82f),
                titleContentColor = Color.White
            )
        )
    }

    @Composable
    private fun LegacyReaderBottomBar(
        currentPage: Int,
        pageCount: Int,
        leading: @Composable RowScope.() -> Unit = {},
        trailing: @Composable RowScope.() -> Unit = {}
    ) {
        Surface(color = Color.Black.copy(alpha = 0.85f), modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                leading()
                IconButton(onClick = {}, enabled = currentPage > 0) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBackIos,
                        contentDescription = "Trang trước",
                        tint = if (currentPage > 0) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Trang ${currentPage + 1} / $pageCount",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (pageCount > 1) {
                        Slider(
                            value = currentPage.toFloat(),
                            onValueChange = {},
                            valueRange = 0f..(pageCount - 1).toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        )
                    }
                }
                IconButton(onClick = {}, enabled = currentPage < pageCount - 1) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = "Trang sau",
                        tint = if (currentPage < pageCount - 1) Color.White else Color.White.copy(alpha = 0.3f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                trailing()
            }
        }
    }

    @Test
    fun readerTopBarWithoutSubtitleMatchesLegacy() {
        assertSamePixels(
            old = { LegacyReaderTopBar(title = "Ch.12", subtitle = null) },
            new = {
                ReaderTopBar(
                    visible = true,
                    title = "Ch.12",
                    subtitle = null,
                    onBack = {},
                    actions = {}
                )
            }
        )
    }

    @Test
    fun readerTopBarWithSubtitleMatchesLegacy() {
        assertSamePixels(
            old = { LegacyReaderTopBar(title = "Ch.12", subtitle = "Trang 5 / 24 • Offline") },
            new = {
                ReaderTopBar(
                    visible = true,
                    title = "Ch.12",
                    subtitle = "Trang 5 / 24 • Offline",
                    onBack = {},
                    actions = {}
                )
            }
        )
    }

    @Test
    fun readerBottomBarFirstPageMatchesLegacy() {
        assertSamePixels(
            old = { LegacyReaderBottomBar(currentPage = 0, pageCount = 10) },
            new = {
                ReaderBottomBar(
                    visible = true,
                    currentPage = 0,
                    pageCount = 10,
                    onPrevPage = {},
                    onNextPage = {},
                    onPageChange = {}
                )
            }
        )
    }

    @Test
    fun readerBottomBarMiddlePageWithLeadingTrailingMatchesLegacy() {
        val leading: @Composable RowScope.() -> Unit = {
            IconButton(onClick = {}) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Chương trước", tint = Color.White)
            }
        }
        val trailing: @Composable RowScope.() -> Unit = {
            IconButton(onClick = {}) {
                Icon(Icons.Default.SkipNext, contentDescription = "Chương sau", tint = Color.White)
            }
        }
        assertSamePixels(
            old = { LegacyReaderBottomBar(currentPage = 4, pageCount = 10, leading = leading, trailing = trailing) },
            new = {
                ReaderBottomBar(
                    visible = true,
                    currentPage = 4,
                    pageCount = 10,
                    onPrevPage = {},
                    onNextPage = {},
                    onPageChange = {},
                    leading = leading,
                    trailing = trailing
                )
            }
        )
    }

    @Test
    fun readerBottomBarSinglePageMatchesLegacy() {
        assertSamePixels(
            old = { LegacyReaderBottomBar(currentPage = 0, pageCount = 1) },
            new = {
                ReaderBottomBar(
                    visible = true,
                    currentPage = 0,
                    pageCount = 1,
                    onPrevPage = {},
                    onNextPage = {},
                    onPageChange = {}
                )
            }
        )
    }

    @Test
    fun pageActionsDialogUnbookmarkedSavesNote() {
        var savedNote: String? = null
        rule.setContent {
            MyMangaDexReaderTheme {
                PageActionsDialog(
                    pageNumber = 5,
                    canBookmark = true,
                    isBookmarked = false,
                    initialNote = "",
                    onSaveBookmark = { savedNote = it },
                    onDeleteBookmark = {},
                    onSaveImage = {},
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        rule.onNodeWithText("Ghi chú (không bắt buộc)").performTextInput("Cảnh đẹp")
        rule.onNodeWithText("Đánh dấu trang").assertIsDisplayed().performClick()
        assertEquals("Cảnh đẹp", savedNote)
    }

    @Test
    fun pageActionsDialogBookmarkedShowsUpdateAndDelete() {
        rule.setContent {
            MyMangaDexReaderTheme {
                PageActionsDialog(
                    pageNumber = 5,
                    canBookmark = true,
                    isBookmarked = true,
                    initialNote = "Đã lưu",
                    onSaveBookmark = {},
                    onDeleteBookmark = {},
                    onSaveImage = {},
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        rule.onNodeWithText("Lưu ghi chú").assertIsDisplayed()
        rule.onNodeWithText("Bỏ đánh dấu").assertIsDisplayed()
    }

    @Test
    fun pageActionsDialogCannotBookmarkHidesNoteField() {
        rule.setContent {
            MyMangaDexReaderTheme {
                PageActionsDialog(
                    pageNumber = 5,
                    canBookmark = false,
                    isBookmarked = false,
                    initialNote = "",
                    onSaveBookmark = {},
                    onDeleteBookmark = {},
                    onSaveImage = {},
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        rule.onNodeWithText("Ghi chú (không bắt buộc)").assertDoesNotExist()
    }

    @Test
    fun pageActionsDialogNullSaveShowsDisabledText() {
        val disabled = "Lưu ảnh về máy đang tắt"
        rule.setContent {
            MyMangaDexReaderTheme {
                PageActionsDialog(
                    pageNumber = 5,
                    canBookmark = true,
                    isBookmarked = false,
                    initialNote = "",
                    onSaveBookmark = {},
                    onDeleteBookmark = {},
                    onSaveImage = null,
                    savingDisabledText = disabled,
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        rule.onNodeWithText(disabled).assertIsDisplayed()
        rule.onNodeWithText("Lưu ảnh vào thư viện").assertDoesNotExist()
    }

    @Test
    fun pageActionsDialogTruncatesNoteTo200Chars() {
        var savedNote: String? = null
        val tooLong = "a".repeat(250)
        rule.setContent {
            MyMangaDexReaderTheme {
                PageActionsDialog(
                    pageNumber = 5,
                    canBookmark = true,
                    isBookmarked = false,
                    initialNote = "",
                    onSaveBookmark = { savedNote = it },
                    onDeleteBookmark = {},
                    onSaveImage = {},
                    onShare = {},
                    onDismiss = {}
                )
            }
        }
        rule.onNodeWithText("Ghi chú (không bắt buộc)").performTextReplacement(tooLong)
        rule.onNodeWithText("Đánh dấu trang").performClick()
        assertEquals(200, savedNote?.length)
    }
}
