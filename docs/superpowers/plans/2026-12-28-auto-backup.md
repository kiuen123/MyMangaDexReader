# Kế hoạch: Tự động sao lưu

> **For agentic workers:** Antigravity làm từng task theo thứ tự; Claude kiểm tra diff và chạy lại test sau mỗi task trước khi giao task kế. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** App tự ghi bản sao lưu JSON định kỳ vào thư mục người dùng chọn và chỉ giữ 5 bản tự động mới nhất.

**Architecture:** `AutoBackupManager` chứa toàn bộ logic, làm việc qua interface `BackupFolder` để test được trên JVM. `SafBackupFolder` là bản thật, dùng `DocumentsContract`. `AutoBackupWorker` chạy định kỳ, còn nút "Sao lưu ngay" gọi thẳng cùng hàm đó. Nội dung file dùng lại `BackupManager.exportToJson`, nên khôi phục bằng nút "Nhập JSON" sẵn có.

**Tech Stack:** Kotlin 2.2.10, WorkManager 2.10.1, Storage Access Framework, Compose Material 3, JUnit 4.

**Spec:** Yêu cầu trong chat ngày 2026-12-28; các quyết định ghi ở mục dưới.

## Quyết định thiết kế

- Mặc định **tắt**. Bật lần đầu thì mở hộp chọn thư mục; hủy chọn thì vẫn tắt.
- Chu kỳ: **Hằng ngày** (24 giờ, mặc định) hoặc **Hằng tuần** (168 giờ). Không cần mạng.
- Tên file: `mangadex_auto_yyyyMMdd_HHmmss.json`, theo giờ của máy.
- Giữ 5 bản mới nhất. Chỉ xóa file khớp đúng mẫu tên trên, và chỉ sau khi ghi bản mới thành công.
- Các cài đặt tự động sao lưu **không** nằm trong file sao lưu, vì quyền thư mục gắn với từng máy.
- Ngoài phạm vi: Google Drive, mã hóa file, sao lưu dữ liệu Secret Mode, sao lưu chapter đã tải.

## Global Constraints

- minSdk 26, targetSdk 36; không thêm thư viện, kể cả `androidx.documentfile`.
- Chuỗi giao diện bằng tiếng Việt, viết cùng kiểu với `SettingsScreen.kt`.
- Không đổi định dạng `BackupPayload` (vẫn version 2). Không sửa Room.
- Không sửa các lỗi trong `2026-12-28-reliability-fixes.md` trong kế hoạch này.
- `S/` = `app/src/main/java/com/example/mymangadexreader/`, `T/` = `app/src/test/java/com/example/mymangadexreader/`.
- Test: `./gradlew testDebugUnitTest --tests "*AutoBackupTest"`. Cuối mỗi task chạy toàn bộ `./gradlew testDebugUnitTest`.

## Review Focus

- Thư mục bị xóa hoặc mất quyền: báo "chọn lại thư mục", không thử lại vô ích (Task 1, 3).
- Ghi hỏng giữa chừng (hết bộ nhớ): xóa file dở, không xóa bản cũ (Task 1).
- Thư mục có file khác, gồm `mangadex_backup.json` xuất tay: không bao giờ xóa (Task 1).
- Bấm "Sao lưu ngay" khi worker đang chạy: hai lần ghi không chồng nhau (Task 1).
- Android khôi phục app sang máy mới: có URI nhưng không có quyền (Task 2, 4).

---

### Task 1: Logic sao lưu và xoay vòng

**Files:**
- Create: `S/data/AutoBackupManager.kt`
- Test: `T/AutoBackupTest.kt` (tạo mới)

**Interfaces:**
- Produces:

```kotlin
data class BackupFile(val id: String, val name: String)

interface BackupFolder {
    fun list(): List<BackupFile>
    /** Ném ngoại lệ khi thất bại và không để lại file dở. */
    fun write(name: String, content: String)
    fun delete(file: BackupFile)
}

sealed interface AutoBackupResult {
    data class Success(val at: Long) : AutoBackupResult
    data object FolderUnavailable : AutoBackupResult
    data class Failed(val message: String) : AutoBackupResult
}

internal fun autoBackupFileName(now: Long, zone: ZoneId = ZoneId.systemDefault()): String
internal fun backupsToDelete(files: List<BackupFile>, keep: Int = 5): List<BackupFile>

object AutoBackupManager {
    internal suspend fun runBackup(folder: BackupFolder, content: () -> String, now: Long): AutoBackupResult
}
```

Quy tắc: `runBackup` chạy trong một `Mutex` trên `Dispatchers.IO`. `SecurityException` và `FileNotFoundException` cho ra `FolderUnavailable`; `CancellationException` ném lại; lỗi khác cho ra `Failed`. Lỗi khi xóa bản cũ không làm sao lưu thất bại.

- [ ] **Step 1: Viết test** với `FakeFolder` lưu trong bộ nhớ:

```kotlin
// `file name uses local time`
assertEquals("mangadex_auto_20261228_070000.json",
    autoBackupFileName(Instant.parse("2026-12-28T00:00:00Z").toEpochMilli(), ZoneId.of("Asia/Ho_Chi_Minh")))
```

  - `only the oldest automatic backups are deleted`: 7 file tự động trộn thứ tự, cùng `mangadex_backup.json`, `mangadex_auto_note.txt` và `mangadex_auto_20261228_070000 (1).json` → trả đúng 2 file tự động cũ nhất
  - `a successful backup keeps five`: sẵn 5 bản, chạy `runBackup` → còn 5, có bản mới, mất bản cũ nhất
  - `a failed write deletes nothing`: `write` ném `IOException("hết chỗ")` → `Failed("hết chỗ")`, danh sách không đổi
  - `a lost folder is reported`: `write` ném `SecurityException` → `FolderUnavailable`
  - `a failed cleanup still counts as success`: `delete` ném lỗi → `Success`
  - `two runs do not overlap`: hai `runBackup` song song, fake đếm số `write` đồng thời → tối đa 1

- [ ] **Step 2:** Chạy test, phải lỗi biên dịch.
- [ ] **Step 3:** Viết `AutoBackupManager.kt` theo interface trên. Mẫu tên file tự động: `^mangadex_auto_\d{8}_\d{6}\.json$`; sắp xếp theo tên.
- [ ] **Step 4:** Chạy test, phải đạt.
- [ ] **Step 5:** Commit `feat(backup): add rotating automatic backup logic`.

### Task 2: Cài đặt và thư mục SAF

**Files:**
- Modify: `S/data/AppPreferences.kt`, `S/data/AutoBackupManager.kt`
- Create: `S/data/SafBackupFolder.kt`

**Interfaces:**
- Consumes: Task 1
- Produces:

```kotlin
// AppPreferences, theo mẫu backgroundUpdateIntervalHours và skippedUpdateVersion
var autoBackupEnabled: Boolean          // mặc định false
var autoBackupIntervalHours: Long       // mặc định 24L
var autoBackupFolderUri: String?        // mặc định null
var lastAutoBackupAt: Long              // mặc định 0L
var lastAutoBackupError: String?        // mặc định null

class SafBackupFolder(private val resolver: ContentResolver, private val treeUri: Uri) : BackupFolder

// AutoBackupManager
fun hasFolderAccess(context: Context): Boolean
fun selectFolder(context: Context, treeUri: Uri)
suspend fun backUpNow(context: Context): AutoBackupResult
```

- [ ] **Step 1:** Thêm 5 thuộc tính vào `AppPreferences`. Không thêm vào `BackupPreferencesData`.
- [ ] **Step 2:** Viết `SafBackupFolder` bằng `DocumentsContract`:
  - `list`: query `buildChildDocumentsUriUsingTree`, chỉ lấy ID và tên; cursor `null` thì ném `FileNotFoundException`.
  - `write`: `createDocument` kiểu `application/json`, rồi `openOutputStream(uri, "w")`, ghi UTF-8. Kết quả `null` thì ném `FileNotFoundException`. Ghi lỗi thì xóa document vừa tạo rồi ném lại lỗi gốc.
- [ ] **Step 3:** `hasFolderAccess`: `persistedUriPermissions` có URI đã lưu với cả quyền đọc và ghi.
- [ ] **Step 4:** `selectFolder`: `takePersistableUriPermission` (đọc và ghi) cho URI mới, lưu URI, xóa `lastAutoBackupError`, rồi nhả quyền của thư mục cũ nếu khác.
- [ ] **Step 5:** `backUpNow`: gọi `init` của `AppPreferences`, `ReadingHistoryManager` và `SearchFilterManager` (nếu thiếu, các phần này xuất ra rỗng mà không báo lỗi). Không có quyền thì trả `FolderUnavailable`. Sau đó gọi `runBackup` với `BackupManager.exportToJson(context)`. Thành công thì ghi `lastAutoBackupAt` và xóa lỗi; thất bại thì ghi `lastAutoBackupError`: `"Không truy cập được thư mục, hãy chọn lại"` hoặc thông báo của `Failed`.
- [ ] **Step 6:** Thêm test vào `T/AutoBackupTest.kt`: JSON của `BackupManager.exportToJson()` không chứa chuỗi `autoBackup`. Chạy toàn bộ unit test, phải đạt.
- [ ] **Step 7:** Commit `feat(backup): write automatic backups to a chosen folder`.

### Task 3: Worker định kỳ

**Files:**
- Create: `S/data/worker/AutoBackupWorker.kt`
- Modify: `S/MainActivity.kt` (ngay sau `ChapterUpdateWorker.schedule` trong `onCreate`)
- Test: `T/AutoBackupTest.kt`

**Interfaces:**
- Consumes: `AutoBackupManager.backUpNow(context)`
- Produces: `internal fun shouldRetryBackup(result: AutoBackupResult, attempt: Int): Boolean`; `AutoBackupWorker.schedule(context: Context, enabled: Boolean, intervalHours: Long)`

- [ ] **Step 1: Viết test:** `Failed` với attempt 0 và 1 → `true`; attempt 2 → `false`; `FolderUnavailable` và `Success` → `false` ở mọi attempt.
- [ ] **Step 2:** Viết worker theo mẫu `ChapterUpdateWorker`:
  - Tên việc `mangadex_auto_backup`, `ExistingPeriodicWorkPolicy.UPDATE`, ràng buộc `setRequiresStorageNotLow(true)`, không yêu cầu mạng.
  - `doWork`: nếu `autoBackupEnabled` đã tắt thì trả `success` ngay. Cần thử lại thì `retry`; các trường hợp còn lại `success`, vì lỗi đã được ghi để hiện trong Cài đặt.
- [ ] **Step 3:** `MainActivity.onCreate` gọi `schedule` với giá trị từ `AppPreferences`.
- [ ] **Step 4:** Chạy test, phải đạt. Commit `feat(backup): schedule automatic backups`.

### Task 4: Giao diện Cài đặt

**Files:**
- Modify: `S/ui/screens/SettingsScreen.kt` (thẻ "Sao lưu & Khôi phục (JSON)")

Đặt dưới hai nút Xuất/Nhập:

1. `SettingsSwitchRow` "Tự động sao lưu", mô tả "Lưu định kỳ vào thư mục bạn chọn, giữ 5 bản mới nhất".
2. Khi bật: `FilterChip` "Hằng ngày" và "Hằng tuần", cùng kiểu với chip 6/12/24 giờ.
3. Dòng thư mục đang chọn và nút "Đổi thư mục".
4. Dòng trạng thái: "Lần gần nhất: dd/MM/yyyy HH:mm", "Chưa sao lưu lần nào", hoặc `lastAutoBackupError` bằng màu lỗi. Nếu `hasFolderAccess` là `false`: "Không truy cập được thư mục, hãy chọn lại".
5. Nút "Sao lưu ngay", khóa trong lúc chạy.
6. Ghi chú: "File sao lưu không được mã hóa và chứa lịch sử đọc của bạn."

- [ ] **Step 1:** Thêm launcher `ActivityResultContracts.OpenDocumentTree()`. Có URI: `selectFolder`, bật, `AutoBackupWorker.schedule`. Hủy khi chưa có thư mục: giữ công tắc tắt.
- [ ] **Step 2:** Bật khi đã có quyền thư mục thì không hỏi lại. Tắt hoặc đổi chu kỳ thì gọi lại `schedule`.
- [ ] **Step 3:** "Sao lưu ngay" chạy trong `backupScope` như xuất tay, vì khóa ứng dụng có thể gỡ màn hình này. Kết quả báo bằng Toast.
- [ ] **Step 4:** `./gradlew testDebugUnitTest assembleDebug`, phải đạt. Commit `feat(settings): add automatic backup controls`.

### Task 5: Kiểm tra trên thiết bị và tài liệu

Claude làm task này trên LDPlayer "Sub 9" (Android 9) và "Sub 14" (Android 14).

- [ ] Bật rồi hủy chọn thư mục: công tắc vẫn tắt.
- [ ] Chọn thư mục, bấm "Sao lưu ngay" 6 lần: còn 5 file; một file `mangadex_backup.json` có sẵn vẫn còn.
- [ ] Ép worker chạy bằng `adb shell cmd jobscheduler run -f com.example.mymangadexreader <job-id>` khi app đã đóng: có file mới, lịch sử đọc trong file không rỗng.
- [ ] Xóa thư mục bằng trình quản lý file, bấm "Sao lưu ngay": hiện yêu cầu chọn lại, app không crash.
- [ ] Xóa dữ liệu app, nhập file tự động bằng "Nhập JSON": lịch sử và cài đặt trở lại.
- [ ] Thêm một dòng vào mục "Sao lưu & Bảo mật" trong `README.md`. Commit `docs: describe automatic backup`.
