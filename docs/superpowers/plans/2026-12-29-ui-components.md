# Kế hoạch tách giao diện thành component dùng lại

> **For agentic workers:** Antigravity làm từng task theo thứ tự; Claude soát diff, chạy lại test và so ảnh trên máy ảo. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Gom các phần giao diện đang bị chép lại vào `ui/components/` để dùng ở nhiều màn hình, giao diện và hành vi giữ nguyên.

**Architecture:** Component chỉ nhận dữ liệu và callback, không gọi ViewModel, Repository hay Manager. Chỗ nào các màn hình khác nhau (khoảng cách, cỡ ảnh, màu chữ) thì thành tham số hoặc slot, không ép về một kiểu. Màn hình giữ phần lấy state và điều hướng.

**Tech Stack:** Kotlin, Jetpack Compose (BOM 2026.02.01), Material 3, Coil 2.7.0, JUnit 4, Compose UI Test (đã có sẵn).

**Spec:** Không có file riêng; căn cứ là khảo sát `ui/` tại commit `9f79310` (v0.1.6).

## Global Constraints

- Không đổi giao diện, chữ hiển thị, `contentDescription`, điều hướng, ViewModel, Repository hay dữ liệu đã lưu.
- Không thêm thư viện, không thêm module Gradle.
- Không sửa lỗi hay "làm đẹp" kèm theo. Thấy lỗi thì ghi lại, xử lý riêng.
- `U/` = `app/src/main/java/com/example/mymangadexreader/ui/`, `T/` = `app/src/test/java/com/example/mymangadexreader/`, `A/` = `app/src/androidTest/java/com/example/mymangadexreader/`.
- Nhánh `refactor/ui-components`, mỗi task một commit. Không commit `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.properties`, `.claude/`, `.mcp.json` (đang có thay đổi sẵn, không thuộc việc này).
- Sau mỗi task: `./gradlew testDebugUnitTest assembleDebug` phải đạt. Chỉ được bỏ qua `UncaughtExceptionsBeforeTest` do `Dispatchers.Main`, và test đó phải đạt khi chạy riêng.
- Kiểm tra trên thiết bị: LDPlayer "Sub 9" và "Sub 14".

## Review Focus

- **Ảnh của khu vực riêng tư phải đi qua `NhentaiImageLoader`.** Vì vậy `imageLoader` là tham số bắt buộc ở mọi component có ảnh, không có giá trị mặc định. Thiếu nó thì ảnh lọt vào cache chung.
- **Callback cũ trong effect:** effect tách ra phải dùng `rememberUpdatedState`, nếu không phím âm lượng hoặc tải thêm sẽ gọi callback đã cũ.
- **Hiệu ứng chạm:** `Card(onClick = ...)` và `Card(Modifier.clickable)` cho gợn chạm khác nhau, nên mỗi thẻ giữ vỏ `Card` hiện có; chỉ phần ruột được dùng chung.
- **Tự khóa chế độ riêng tư:** chia sẻ ảnh vẫn phải gọi `SecretModeManager.suppressNextAutoLock()` trước.
- **Khóa danh sách:** giữ nguyên `key` của `items(...)` và `key(...)` quanh hai chế độ đọc.

## Hiện trạng

| Phần bị chép lại | Nơi dùng | Khác nhau ở đâu |
|---|---|---|
| Khối lỗi + "Thử lại" | Home ×3, MdList ×2, PublicMdList, Reader, Author, GroupDetail, Updates ×2, MangaDetail, Library | Khoảng cách 16 hoặc 12dp; Library dùng nút có icon |
| Chân lưới tải thêm | Home, Author, SecretHome, SecretTagged, SecretFavorites | Vòng xoay 32 hoặc 28dp; khu vực riêng tư không có nút thử lại |
| Lưới truyện | Home, Author, MdList, PublicMdList, Library và 4 màn hình riêng tư | Hai kiểu: 150/8/8 và 160/12/10dp |
| Tự tải thêm khi cuộn | 5 màn hình có chân lưới ở trên | Hai cách đếm số phần tử |
| Thanh tiêu đề có nút quay lại | 11 màn hình | Tiêu đề phụ, độ đậm, nút bên phải |
| Hộp thoại "Yêu cầu đăng nhập" | MangaDetail, GroupDetail, PublicMdList, ReportDialog | Nội dung; nút "Để sau" hoặc "Hủy" |
| Dòng bật/tắt | Settings và Reader giống hệt; khu vực riêng tư ×5 | Bản riêng tư: lề 8dp, không có đệm dọc, chạm vào dòng không đổi |
| Thẻ bìa dọc | `MangaCard`, `LibraryMangaCard`, `SecretGalleryCard` | Bo góc, cỡ chữ, lớp phủ blacklist |
| Dòng có bìa bên trái | Lịch sử, dấu trang, Updates, lịch sử và dấu trang riêng tư | Cỡ bìa, lề, nút bên phải |
| Trình đọc | `ReaderScreen` và `SecretReaderScreen` | Nút trên thanh, chuyển chương, cách lưu dấu trang |
| Hàm định dạng | `formatBytes` = `formatSize`; `formatCompactFollows` = `formatCompactCount` | Không khác |

Đã dùng chung tốt, không động tới: `GuestLoginPrompt`, `LanguagePickerDialog`, `ReportDialog`, `SecretErrorState`, `ScrollReadingMode`, `PageReadingMode`, `ReaderSettingsBottomSheet`, `ReaderWindowEffect`.

## Cấu trúc đích

```
ui/
  components/
    StateViews.kt        ErrorState, loadMoreFooter
    AppTopBar.kt         AppTopBar, TopBarTitle
    LoginRequiredDialog.kt
    SettingRows.kt       SettingSwitchRow, SettingsSectionCard
    CoverGrid.kt         CoverGrid, CoverGridStyle, LoadMoreEffect
    Covers.kt            CoverCardBody, CoverThumbnail, CoverListRow
    MangaCard.kt         MangaCard
  reader/
    ReaderEffects.kt     ImmersiveBarsEffect, VolumeKeyEffect, PreloadPagesEffect
    ReaderOverlays.kt    ReaderTopBar, ReaderBottomBar, BlueLightOverlay
    PageActionsDialog.kt
  util/Formatters.kt
  screens/detail/        các phần của MangaDetailScreen
  screens/settings/      các phần của SettingsScreen
```

---

### Task 1: Ảnh gốc và công cụ so ảnh

**Files:**
- Create: `A/ComponentParityTest.kt`

- [x] **Step 1:** Tạo nhánh `refactor/ui-components` từ `main`. Build bản debug, cài lên hai máy ảo.
- [x] **Step 2:** Chụp ảnh gốc trên cả hai máy bằng `adb -s <serial> exec-out screencap -p`: Trang chủ (truyện, tác giả, nhóm), Thư viện, MDList, MDList công khai, Lịch sử, Dấu trang, Tải xuống, Updates, Tác giả, Nhóm dịch, Chi tiết truyện, Cài đặt (cuộn hết), Thống kê, Hồ sơ, trình đọc (cuộn, từng trang, thanh công cụ, hộp thoại nhấn giữ), các tab riêng tư. Chụp thêm sáng/tối, mất mạng (khối lỗi), chưa đăng nhập. Lưu ngoài repo.
- [x] **Step 3:** Viết hàm so ảnh. Trước khi thay một component, chép bản cũ vào file test này với tên `Legacy...`, vẽ hai bản cùng dữ liệu cố định rồi so từng điểm ảnh:

> Lưu ý: So ảnh phải vẽ hai bản lần lượt tại cùng một vị trí trên màn hình (ví dụ đổi cờ `showNew` trong cùng một `Box`), vì Android vẽ bóng đổ phụ thuộc vị trí nên xếp chồng dọc sẽ luôn lệch điểm ảnh.

```kotlin
class ComponentParityTest {
    @get:Rule val rule = createComposeRule()

    private fun assertSamePixels(old: @Composable () -> Unit, new: @Composable () -> Unit) {
        rule.setContent {
            MyMangaDexReaderTheme {
                Column {
                    Box(Modifier.testTag("old").width(320.dp)) { old() }
                    Box(Modifier.testTag("new").width(320.dp)) { new() }
                }
            }
        }
        val a = rule.onNodeWithTag("old").captureToImage().asAndroidBitmap()
        val b = rule.onNodeWithTag("new").captureToImage().asAndroidBitmap()
        assertTrue("Giao diện khác bản cũ", a.sameAs(b))
    }
}
```

- [x] **Step 4:** Tự kiểm tra công cụ: so một `Text` với chính nó phải đạt, so với `Text` có lề thêm 1dp phải trượt.
- [x] **Step 5:** Chạy bằng cách cài rồi gọi `am instrument` cho đúng máy. **Không dùng `connectedDebugAndroidTest`**: lệnh đó chạy trên mọi máy ảo đang mở và gỡ app khi xong, làm mất đăng nhập và dữ liệu.

```
./gradlew assembleDebug assembleDebugAndroidTest
adb -s <serial> install -r <apk debug>
adb -s <serial> install -r <apk androidTest>
adb -s <serial> shell am instrument -w -e class com.example.mymangadexreader.ComponentParityTest com.example.mymangadexreader.test/androidx.test.runner.AndroidJUnitRunner
```

- [x] **Step 6:** Commit `test(ui): add a pixel parity check for shared components`.

### Task 2: Hàm định dạng và khối trạng thái

**Files:**
- Create: `U/util/Formatters.kt`, `U/components/StateViews.kt`, `T/FormattersTest.kt`
- Modify: các màn hình ở hai dòng đầu bảng hiện trạng, `DownloadsScreen.kt`, `SettingsScreen.kt`, `RecentlyReadScreen.kt`, `SecretSharedComponents.kt`

**Interfaces:**

```kotlin
fun formatBytes(bytes: Long): String          // thay formatBytes, formatSize
fun formatCompactCount(count: Int): String    // thay formatCompactFollows
fun formatRelativeTime(timestamp: Long): String

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier, spacing: Dp = 12.dp)

fun LazyGridScope.loadMoreFooter(
    isLoading: Boolean,
    error: String? = null,        // khác null: hiện lỗi và nút thử lại
    onRetry: () -> Unit = {},
    indicatorSize: Dp = 32.dp
)
```

- [x] **Step 1:** Viết `FormattersTest` cho 0 byte, KB, MB, 999, 1.000, 1.000.000; chạy phải trượt vì chưa có hàm. Chuyển hàm sang, chạy lại phải đạt. `formatApkSize` có cách làm tròn khác nên để nguyên.
- [x] **Step 2:** Viết `ErrorState`. Nhóm 12dp truyền `Modifier.align(Center).padding(16.dp)`. Nhóm 16dp (Home, MdList, PublicMdList, Reader) truyền `padding(start = 16.dp, top = 16.dp, end = 16.dp)` và `spacing = 16.dp`, tương đương `Text` có lề 16dp hiện tại.
- [x] **Step 3:** Thêm test so ảnh cho cả hai nhóm, rồi thay ở các màn hình. Xóa `LoadError` trong `PublicMdListScreen`.
- [x] **Step 4:** Viết `loadMoreFooter` và thay ở 5 màn hình; khu vực riêng tư truyền `indicatorSize = 28.dp`, không truyền lỗi. Home và Author vẫn giữ câu báo lỗi dự phòng riêng.
- [x] **Step 5:** Để nguyên khối lỗi của Library (nút có icon), Profile, danh sách chương trong GroupDetail và mọi khối "trống": mỗi chỗ một kiểu, gom lại chỉ thêm tham số.
- [x] **Step 6:** Test, build, commit `refactor(ui): share error, load-more and formatting code`.

### Task 3: Thanh tiêu đề, hộp thoại đăng nhập, dòng cài đặt

**Files:**
- Create: `U/components/AppTopBar.kt`, `U/components/LoginRequiredDialog.kt`, `U/components/SettingRows.kt`
- Modify: các màn hình tương ứng, `U/components/ReportDialog.kt`, `U/reader/ReaderViewportComponents.kt`, `SecretCollectionsAndProfileTabs.kt`

**Interfaces:**

```kotlin
@Composable
fun AppTopBar(onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, title: @Composable () -> Unit)

@Composable
fun TopBarTitle(
    text: String,
    subtitle: String? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
    maxLines: Int = 1
)

@Composable
fun LoginRequiredDialog(message: String, onLogin: () -> Unit, onDismiss: () -> Unit, dismissLabel: String = "Để sau")

@Composable
fun SettingSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit)

@Composable
fun SettingsSectionCard(title: String, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit)
```

- [x] **Step 1:** `AppTopBar` gồm nút quay lại và nền `primaryContainer`. Trước khi thay từng màn hình, đối chiếu màu nền và tiêu đề; khác thì dùng slot `title`. MangaDetail có tiêu đề không đậm nên tự truyền `title`. Updates truyền `subtitleColor = onSurfaceVariant`. Bốn tiêu đề đang không giới hạn dòng (Dấu trang, Tải xuống, Cài đặt, Thống kê) truyền `maxLines = Int.MAX_VALUE`.
- [x] **Step 2:** Không dùng cho hai trình đọc và hộp thoại Cloudflare.
- [x] **Step 3:** `LoginRequiredDialog` gọi `onDismiss()` rồi `onLogin()`, đúng thứ tự hiện tại. `ReportDialog` truyền `dismissLabel = "Hủy"`.
- [x] **Step 4:** `SettingSwitchRow` thay `SettingsSwitchRow` và `ReaderSettingSwitchRow`. Năm dòng của khu vực riêng tư khác cả lề lẫn cách chạm, nên gom thành một hàm `private SecretSwitchRow` ngay trong file đó.
- [x] **Step 5:** So ảnh, test, build, commit `refactor(ui): share top bar, login dialog and setting rows`.

### Task 4: Lưới truyện và tự tải thêm

**Files:**
- Create: `U/components/CoverGrid.kt`
- Modify: 9 màn hình có lưới truyện

**Interfaces:**

```kotlin
enum class CoverGridStyle(val minSize: Dp, val padding: Dp, val spacing: Dp) {
    Compact(150.dp, 8.dp, 8.dp),
    Comfortable(160.dp, 12.dp, 10.dp)
}

@Composable
fun CoverGrid(
    style: CoverGridStyle,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    content: LazyGridScope.() -> Unit
)

@Composable
fun LoadMoreEffect(
    state: LazyGridState,
    shouldLoad: (lastVisible: Int, totalInLayout: Int) -> Boolean,
    onLoadMore: () -> Unit
)
```

- [x] **Step 1:** `CoverGrid` chỉ bọc `LazyVerticalGrid`. Bốn lưới Compact không truyền `modifier`; năm lưới Comfortable truyền `Modifier.fillMaxSize()`, như hiện tại.
- [x] **Step 2:** `LoadMoreEffect` dùng `rememberUpdatedState` cho hai lambda, `derivedStateOf` cho kết quả và `LaunchedEffect(kết quả)` để gọi tải.
- [x] **Step 3:** Home và Author tiếp tục gọi `shouldAutoLoadMore` với `mangaList.size`; ba màn hình riêng tư tiếp tục dùng `totalInLayout`. Không gộp hai cách đếm, vì thời điểm tải sẽ đổi.
- [ ] **Step 4:** Trên máy ảo: cuộn ba trang liên tiếp ở Home, Author, SecretHome; tắt mạng giữa chừng ở Home phải hiện nút thử lại và không tự gọi liên tục.
- [x] **Step 5:** Test, build, commit `refactor(ui): share the cover grid and load-more trigger`.

### Task 5: Thẻ bìa và dòng có bìa

**Files:**
- Create: `U/components/Covers.kt`, `U/components/MangaCard.kt`
- Modify: `HomeScreen.kt`, `LibraryScreen.kt`, `SecretSharedComponents.kt`, `RecentlyReadScreen.kt`, `BookmarksScreen.kt`, `UpdatesScreen.kt`, `SecretFavoritesAndHistoryTabs.kt`

**Interfaces:**

```kotlin
@Composable
fun CoverCardBody(
    coverUrl: String?, title: String, imageLoader: ImageLoader,
    cornerRadius: Dp = 12.dp,
    titleStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    contentPadding: PaddingValues = PaddingValues(8.dp),
    coverModifier: Modifier = Modifier,             // làm mờ khi bị blacklist
    coverOverlay: @Composable BoxScope.() -> Unit = {},
    details: @Composable ColumnScope.() -> Unit
)

@Composable
fun CoverThumbnail(url: String?, contentDescription: String?, width: Dp, height: Dp, imageLoader: ImageLoader, modifier: Modifier = Modifier)

@Composable
fun CoverListRow(
    cover: @Composable () -> Unit,
    contentPadding: Dp,
    textSpacing: Dp = 0.dp,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
)
```

- [x] **Step 1:** Chuyển `MangaCard` sang file riêng, giữ nguyên chữ ký để nơi gọi chỉ đổi import.
- [x] **Step 2:** `MangaCard`, `LibraryMangaCard`, `SecretGalleryCard` giữ vỏ `Card` của mình, ruột dùng `CoverCardBody`. Library truyền bo góc 10dp, `bodySmall`, lề 8/6dp và vẫn lấy bìa cỡ 256.
- [x] **Step 3:** Năm dòng có bìa dùng `CoverListRow`. Cỡ bìa giữ nguyên: lịch sử 64×90, dấu trang 56×80, Updates và hai dòng riêng tư 64×92. Dấu trang giữ nền và icon thay thế qua slot `cover`. Hai dòng riêng tư giữ thao tác chạm bìa để mở chi tiết.
- [x] **Step 4:** Màn hình thường truyền `LocalContext.current.imageLoader`; khu vực riêng tư truyền `NhentaiImageLoader.get(context)`. Claude tìm mọi nơi gọi trong `screens/secret/` để xác nhận.
- [x] **Step 5:** So ảnh ba thẻ và năm dòng: tên dài hai dòng, không có bìa, có/không có thống kê, bị blacklist.
- [x] **Step 6:** Test, build, commit `refactor(ui): build cover cards and rows from shared parts`.

### Task 6: Trình đọc

**Files:**
- Create: `U/reader/ReaderEffects.kt`, `U/reader/ReaderOverlays.kt`, `U/reader/PageActionsDialog.kt`
- Modify: `ReaderScreen.kt`, `SecretReaderScreen.kt`

**Interfaces:**

```kotlin
@Composable fun ImmersiveBarsEffect(showControls: Boolean)
@Composable fun VolumeKeyEffect(enabled: Boolean, onNext: () -> Unit, onPrev: () -> Unit)
@Composable fun PreloadPagesEffect(pages: List<String>, currentPage: Int, imageLoader: ImageLoader)

@Composable fun BlueLightOverlay()
@Composable fun ReaderTopBar(
    visible: Boolean, title: String, subtitle: String?, onBack: () -> Unit,
    modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit
)
@Composable fun ReaderBottomBar(
    visible: Boolean, currentPage: Int, pageCount: Int,
    onPrevPage: () -> Unit, onNextPage: () -> Unit, onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable RowScope.() -> Unit = {},   // chương trước
    trailing: @Composable RowScope.() -> Unit = {}   // chương sau
)

@Composable fun PageActionsDialog(
    pageNumber: Int, canBookmark: Boolean, isBookmarked: Boolean, initialNote: String,
    onSaveBookmark: (note: String) -> Unit, onDeleteBookmark: () -> Unit,
    onSaveImage: (() -> Unit)?,                      // null: hiện savingDisabledText
    savingDisabledText: String = "",
    onShare: () -> Unit, onDismiss: () -> Unit
)
```

- [x] **Step 1:** Tách ba effect trước, chạy thử, rồi mới tới thanh công cụ và hộp thoại.
- [x] **Step 2:** Nút trên thanh tiêu đề để từng màn hình tự truyền, vì `contentDescription` khác nhau.
- [x] **Step 3:** Ghi chú trong `PageActionsDialog` nhớ theo đúng truyện/chương và trang như hiện tại: bọc bằng `key(chapterId, pageIndex)` hoặc `key(galleryId, pageIndex)`.
- [x] **Step 4:** Lưu ảnh, chia sẻ, thông báo và dấu trang vẫn nằm ở từng màn hình. Bản riêng tư giữ thư mục `PrivateVault`, tiền tố `vault` và `suppressNextAutoLock()`.
- [ ] **Step 5:** Trên hai máy ảo, cả hai trình đọc: phím âm lượng, ẩn/hiện thanh, thanh trượt, tự cuộn, trang đôi, xoay màn hình ở trang cuối, đánh dấu/sửa/bỏ dấu, lưu ảnh, chia sẻ rồi quay lại, chuyển chương trước/sau.
- [x] **Step 6:** Test, build, commit `refactor(reader): share overlays, effects and page actions`.

### Task 7: Chia các file màn hình lớn

Chỉ chuyển code sang file mới, không sửa nội dung. Mỗi màn hình một commit.

- [x] **Step 1:** `MangaDetailScreen.kt` (1661 dòng) sang `U/screens/detail/`: hộp thoại (chấm điểm, MDList, thư viện bìa), `ChapterItem`, `ContinueReadingCard`. `MangaDetailContent` dài khoảng 780 dòng: tách theo từng `item { }` trong danh sách, giữ nguyên thứ tự và `key`.
- [x] **Step 2:** `SecretCollectionsAndProfileTabs.kt` (1316 dòng): tách thành tab bộ sưu tập, tab hồ sơ và các hộp thoại tài khoản/sao lưu.
- [x] **Step 3:** `SettingsScreen.kt` (911 dòng) sang `U/screens/settings/`: mỗi `SettingsSectionCard` một composable. Trình chọn file, thư mục và quyền vẫn đăng ký ở `SettingsScreen`, truyền xuống bằng callback.
- [x] **Step 4:** `SecretDetailScreen.kt` (983 dòng): tách bốn hộp thoại/bảng ở cuối file. `HomeScreen.kt`: tách `FilterBottomSheet`.
- [ ] **Step 5:** Sau mỗi file: test, build, mở màn hình trên máy ảo. Commit `refactor(<màn hình>): split into smaller files`.

### Task 8: Kiểm tra cuối

- [ ] **Step 1:** Chụp lại toàn bộ danh sách ở Task 1 trên hai máy ảo và so với ảnh gốc. Khác biệt chỉ được đến từ dữ liệu mạng (truyện mới, số liệu).
- [ ] **Step 2:** Xóa `ComponentParityTest.kt` cùng các bản `Legacy...`; giữ `FormattersTest`.
- [ ] **Step 3:** Chạy toàn bộ unit test và `assembleRelease`. Commit `test(ui): drop the parity check`.

---

## Đã xét và không đưa vào

- **Module `:designsystem` riêng:** chỉ có một app dùng, một package là đủ.
- **Gom ô nhập mật khẩu, khối "trống", thẻ chương mới:** các bản khác nhau nhiều, component chung sẽ có nhiều tham số hơn phần code tiết kiệm được.
- **Gộp hẳn hai màn hình trình đọc:** khác ViewModel, bộ tải ảnh và quy tắc riêng tư; dùng chung các phần nhỏ an toàn hơn.
- **Thêm ViewModel cho `GroupDetailScreen`, `PublicMdListScreen`:** là thay đổi logic, đã có trong mục "Để sau" của kế hoạch 2026-12-28.
