package com.example.mymangadexreader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.mymangadexreader.ui.components.AppTopBar
import com.example.mymangadexreader.ui.components.CoverGrid
import com.example.mymangadexreader.ui.components.CoverGridStyle
import com.example.mymangadexreader.ui.components.ErrorState
import com.example.mymangadexreader.ui.components.LoadMoreEffect
import com.example.mymangadexreader.ui.components.LoginRequiredDialog
import com.example.mymangadexreader.ui.components.SettingSwitchRow
import com.example.mymangadexreader.ui.components.SettingsSectionCard
import com.example.mymangadexreader.ui.components.TopBarTitle
import com.example.mymangadexreader.ui.components.loadMoreFooter
import com.example.mymangadexreader.ui.theme.MyMangaDexReaderTheme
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
        new: @Composable () -> Unit
    ) {
        rule.setContent {
            MyMangaDexReaderTheme {
                val bg = MaterialTheme.colorScheme.background
                Column(Modifier.background(bg)) {
                    Box(Modifier.testTag("old").width(320.dp).background(bg)) { old() }
                    Box(Modifier.testTag("new").width(320.dp).background(bg)) { new() }
                }
            }
        }
        val a = rule.onNodeWithTag("old").captureToImage().asAndroidBitmap()
        val b = rule.onNodeWithTag("new").captureToImage().asAndroidBitmap()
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
}
