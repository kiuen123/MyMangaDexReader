# Kế hoạch: Đánh dấu trang

> **For agentic workers:** Antigravity làm từng task theo thứ tự; Claude kiểm tra diff và chạy lại test sau mỗi task trước khi giao task kế. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Người đọc đánh dấu một trang kèm ghi chú, xem lại trong một danh sách và chạm để mở đúng trang đó.

**Architecture:** Thêm bảng Room `page_bookmarks` (database version 1 → 2, dùng AutoMigration). `PageBookmarkManager` theo mẫu các manager hiện có nhưng nạp dữ liệu không chặn. Mở dấu trang bằng cách đặt trang đã lưu của chapter rồi dùng lại `RecentlyReadViewModel.continueReading`, nên không phải đổi route của trình đọc.

**Tech Stack:** Kotlin 2.2.10, Room 2.7.1, Compose Material 3, JUnit 4, `androidx.room:room-testing`.

**Spec:** Yêu cầu trong chat ngày 2026-12-28; các quyết định ghi ở mục dưới.

## Quyết định thiết kế

- Thao tác đánh dấu nằm trong hộp thoại **nhấn giữ trang** sẵn có, vì thanh trên đã có tới 5 nút. Cách này cũng lấy đúng trang được nhấn trong chế độ hai trang.
- Mỗi trang có tối đa một dấu, khóa là `chapterId + pageIndex`. Ghi chú không bắt buộc, tối đa 200 ký tự.
- `pageIndex` tính từ 0. `longPressedPage` trong `ReaderScreen` tính từ **1**, nên phải trừ 1 khi lưu.
- Danh sách mở từ tab **Cá nhân**, dùng được cả khi chưa đăng nhập; sắp xếp mới nhất trước.
- Dấu trang có trong file sao lưu JSON. Khi nhập, dấu đang có trên máy được giữ nguyên, chỉ thêm dấu còn thiếu.
- Mở dấu trang sẽ chuyển tiến độ của chapter đó về trang được đánh dấu.
- Ngoài phạm vi: ảnh thu nhỏ của trang (link ảnh MangaDex hết hạn sau 15 phút), Secret Mode, đồng bộ lên MangaDex.

## Global Constraints

- minSdk 26, targetSdk 36. Thư viện mới duy nhất: `room-testing`, chỉ trong `androidTestImplementation`, cùng phiên bản Room 2.7.1.
- Không dùng `fallbackToDestructiveMigration`: dữ liệu người dùng phải còn nguyên.
- Không sửa `ui/reader/*`, vì trình đọc Secret Mode dùng chung.
- Không sửa các lỗi trong `2026-12-28-reliability-fixes.md`. Task 1 ở đây bao gồm phần `AppDatabase` của Task 4 trong file đó, nên khi làm file đó chỉ còn `SecretCatalogDatabase`.
- Chuỗi giao diện bằng tiếng Việt.
- `S/` = `app/src/main/java/com/example/mymangadexreader/`, `T/` = `app/src/test/java/com/example/mymangadexreader/`, `A/` = `app/src/androidTest/java/com/example/mymangadexreader/`.
- Cuối mỗi task chạy toàn bộ `./gradlew testDebugUnitTest`.

## Review Focus

- Cập nhật từ bản 0.1.4: lịch sử, thống kê và chapter đã tải còn nguyên (Task 1).
- Nhấn giữ trang phải trong chế độ hai trang: lưu đúng trang đó (Task 3, 5).
- Nhập bản sao lưu cũ không có `pageBookmarks`: vẫn thành công (Task 2).
- Mở dấu trang khi mất mạng, chapter đã tải: mở đúng trang (Task 5).
- Chapter đã bị gỡ khỏi MangaDex: trình đọc báo lỗi, dấu trang vẫn còn và xóa được (Task 5).

---

### Task 1: Bảng Room và migration

**Files:**
- Modify: `app/build.gradle.kts`, `gradle/libs.versions.toml`, `S/data/local/AppDatabase.kt`, `S/data/local/Entities.kt`, `S/data/local/Daos.kt`
- Create: `app/schemas/com.example.mymangadexreader.data.local.AppDatabase/1.json` và `2.json` (Room sinh ra)
- Test: `A/PageBookmarkDatabaseTest.kt`

**Interfaces:**
- Produces:

```kotlin
@Entity(tableName = "page_bookmarks", primaryKeys = ["chapterId", "pageIndex"])
data class PageBookmarkEntity(
    val chapterId: String,
    val pageIndex: Int,
    val mangaId: String,
    val mangaTitle: String,
    val chapterTitle: String,
    val coverUrl: String? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface PageBookmarkDao {
    fun observeAll(): Flow<List<PageBookmarkEntity>>          // createdAt DESC
    suspend fun getAll(): List<PageBookmarkEntity>
    suspend fun upsert(entity: PageBookmarkEntity)            // REPLACE
    suspend fun insertMissing(entities: List<PageBookmarkEntity>)  // IGNORE
    suspend fun delete(chapterId: String, pageIndex: Int)
}
// AppDatabase
abstract fun pageBookmarkDao(): PageBookmarkDao
```

- [ ] **Step 1: Xuất schema version 1 TRƯỚC khi đổi entity.** Thêm `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`, đặt `exportSchema = true` cho `AppDatabase`, chạy `./gradlew assembleDebug`. Phải có `1.json` với 10 bảng. Commit riêng: `build(room): export the version 1 schema`.
- [ ] **Step 2:** Thêm `room-testing` vào catalog và `androidTestImplementation`; thêm `app/schemas` vào assets của source set `androidTest`.
- [ ] **Step 3: Viết test** `PageBookmarkDatabaseTest`:
  - `migration1To2KeepsReadingHistory`: `MigrationTestHelper` tạo database version 1, chèn một dòng `reading_history`, migrate lên 2 có kiểm tra schema → dòng cũ còn nguyên, `page_bookmarks` rỗng
  - `upsertReplacesTheNoteOfTheSamePage`: lưu cùng trang hai lần → một dòng, ghi chú mới
  - `insertMissingKeepsTheExistingNote`: chèn bản có ghi chú khác → ghi chú cũ còn
- [ ] **Step 4:** Thêm entity, DAO, `version = 2`, `autoMigrations = [AutoMigration(from = 1, to = 2)]`. Build để sinh `2.json`. `1.json` không được thay đổi: `git diff` trên file này phải trống.
- [ ] **Step 5:** Chạy `./gradlew connectedDebugAndroidTest` trên hai máy ảo, phải đạt. Commit `feat(bookmarks): add the page bookmark table`.

### Task 2: Manager và sao lưu

**Files:**
- Create: `S/data/PageBookmarkManager.kt`
- Modify: `S/MyMangaDexApplication.kt`, `S/data/BackupManager.kt`, `S/data/ReadingHistoryManager.kt`
- Test: `T/PageBookmarkTest.kt` (tạo mới)

**Interfaces:**
- Consumes: Task 1
- Produces:

```kotlin
object PageBookmarkManager {
    val bookmarksFlow: StateFlow<List<PageBookmarkEntity>>
    fun init(context: Context)                    // không runBlocking; quan sát observeAll()
    fun find(chapterId: String, pageIndex: Int): PageBookmarkEntity?
    fun save(bookmark: PageBookmarkEntity)
    fun delete(bookmark: PageBookmarkEntity)
}
internal fun normalizeNote(note: String): String  // trim, tối đa 200 ký tự
// ReadingHistoryManager
fun setSavedPage(chapterId: String, page: Int)    // chỉ đổi chapterPages trong bộ nhớ
// BackupPayload, trường cuối
val pageBookmarks: List<PageBookmarkEntity> = emptyList()
```

- [ ] **Step 1: Viết test:**
  - `saved bookmark can be found and deleted`: không gọi `init`, `save` rồi `find`, `delete` rồi `find` trả `null`
  - `saving the same page again replaces its note`: danh sách có một phần tử
  - `note is trimmed and limited`: `"  abc "` → `"abc"`; 250 ký tự → 200
  - `setSavedPage changes only that chapter`: `getSavedPage("c1") == 7`, chapter khác vẫn 0
  - `a backup without bookmarks still imports`: JSON version 1 trong `backupManager_importsLegacyVersion1Backup` → `isSuccess`
- [ ] **Step 2:** Chạy `--tests "*PageBookmarkTest"`, phải lỗi biên dịch.
- [ ] **Step 3:** Viết manager: cập nhật flow ngay rồi ghi Room lần lượt theo thứ tự gọi, cùng cách `historyWrites` trong `ReadingHistoryManager`. Gọi `init` trong `MyMangaDexApplication`, sau `LegacyDataMigration`.
- [ ] **Step 4:** `exportToJson` đọc `pageBookmarkDao().getAll()`; `importFromJson` gọi `insertMissing`. Cả hai đặt cạnh phần thống kê. Giữ `version = 2`, vì trường mới có giá trị mặc định.
- [ ] **Step 5:** Chạy test, phải đạt. Commit `feat(bookmarks): store bookmarks and include them in backups`.

### Task 3: Đánh dấu trong trình đọc

**Files:**
- Modify: `S/ui/viewmodel/ReaderViewModel.kt`, `S/ui/screens/ReaderScreen.kt` (hộp thoại nhấn giữ, dòng 174-229)
- Test: `T/PageBookmarkTest.kt`

**Interfaces:**
- Consumes: `PageBookmarkManager`, `ChapterNavigationManager.Snapshot` (`mangaId`, `mangaTitle`)
- Produces: `ReaderViewModel.saveBookmark(pageIndex: Int, note: String)`, `ReaderViewModel.deleteBookmark(pageIndex: Int)`

- [ ] **Step 1: Viết test** cho hàm thuần `internal fun bookmarkFor(state: ReaderUiState, navigation: ChapterNavigationManager.Snapshot, coverUrl: String?, pageIndex: Int, note: String): PageBookmarkEntity?`:
  - có `mangaId` → đúng chapter, trang, tên truyện, ghi chú đã chuẩn hóa
  - `mangaId == null` → `null`
  - `pageIndex` ngoài `state.pages` → `null`
- [ ] **Step 2:** Viết hàm và hai hàm của ViewModel. Lấy `coverUrl` từ mục lịch sử của truyện, không có thì `null`.
- [ ] **Step 3:** Trong hộp thoại, thêm phía trên hai nút hiện có, chỉ khi `uiState.hasMangaId`:
  - Chưa đánh dấu: ô "Ghi chú (không bắt buộc)" và nút "Đánh dấu trang".
  - Đã đánh dấu: ô có sẵn ghi chú, nút "Lưu ghi chú" và "Bỏ đánh dấu".
  - Lưu bằng `pageNum - 1`. Snackbar: "Đã đánh dấu trang N", "Đã lưu ghi chú" hoặc "Đã bỏ đánh dấu trang N".
- [ ] **Step 4:** `./gradlew testDebugUnitTest assembleDebug`, phải đạt. Commit `feat(reader): bookmark a page from the long-press dialog`.

### Task 4: Màn hình danh sách

**Files:**
- Create: `S/ui/screens/BookmarksScreen.kt`
- Modify: `S/navigation/AppNavGraph.kt`, `S/ui/screens/MainScreen.kt`, `S/ui/screens/ProfileScreen.kt`
- Test: `T/PageBookmarkTest.kt`

**Interfaces:**
- Consumes: `PageBookmarkManager`, `ReadingHistoryManager.setSavedPage`, `RecentlyReadViewModel.continueReading`
- Produces: `Routes.BOOKMARKS = "bookmarks"`; `BookmarksScreen(onOpen: (PageBookmarkEntity) -> Unit, onBack: () -> Unit)`; `internal fun PageBookmarkEntity.toHistoryEntry(): ReadingHistoryEntry`

- [ ] **Step 1: Viết test:** `toHistoryEntry` giữ đúng `mangaId`, `mangaTitle`, `coverUrl`, `chapterId`, `chapterTitle`, và `currentPage == pageIndex`.
- [ ] **Step 2:** Viết màn hình: mỗi dòng có ảnh bìa, tên truyện, "chapter · Trang N" (N = `pageIndex + 1`), ghi chú nếu có, và nút xóa. Xóa xong hiện Snackbar "Đã xóa dấu trang" với "Hoàn tác". Khi trống: "Chưa có dấu trang. Nhấn giữ một trang khi đọc để đánh dấu."
- [ ] **Step 3:** Thêm route theo mẫu `Routes.STATS`. `onOpen` dùng biến `recentlyRead` có sẵn trong `AppNavGraph`: gọi `continueReading(bookmark.toHistoryEntry())`, và trong callback gọi `setSavedPage(chapterId, pageIndex)` ngay trước `navigate(Routes.reader(...))`.
- [ ] **Step 4:** Thêm `onBookmarksClick` từ `AppNavGraph` qua `MainScreen` đến `ProfileTab`, theo đường của `onStatsClick`. Thẻ "Dấu trang (N)" đặt ngay dưới thẻ "Thống kê đọc", ngoài mọi khối `if (uiState.isLoggedIn)`.
- [ ] **Step 5:** `./gradlew testDebugUnitTest assembleDebug`, phải đạt. Commit `feat(bookmarks): add the bookmark list`.

### Task 5: Kiểm tra trên thiết bị và tài liệu

Claude làm task này trên LDPlayer "Sub 9" (Android 9) và "Sub 14" (Android 14).

- [ ] Cài bản 0.1.4, đọc vài chapter và tải một chapter; cài đè bản mới cùng chữ ký: lịch sử, thống kê, chapter đã tải còn nguyên.
- [ ] Đánh dấu ở chế độ cuộn, lật trang và hai trang (nhấn trang bên phải): số trang trong danh sách đúng.
- [ ] Đọc tiếp vài trang rồi mở dấu trang từ danh sách: vào đúng trang ở cả ba chế độ.
- [ ] Tắt mạng, mở dấu trang của chapter đã tải: vào đúng trang.
- [ ] Mở dấu trang của chapter không còn tồn tại: hiện lỗi, không crash, xóa được dấu.
- [ ] Xuất JSON, xóa dữ liệu app, nhập lại: dấu trang và ghi chú trở lại. Làm với bản release, vì bản này có rút gọn mã.
- [ ] Đọc một truyện trong Secret Mode: hộp thoại nhấn giữ không đổi.
- [ ] Thêm một dòng vào mục "Trình đọc (Reader)" trong `README.md`. Commit `docs: describe page bookmarks`.
