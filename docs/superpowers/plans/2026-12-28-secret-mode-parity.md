# Kế hoạch: Dấu trang và sao lưu cho Secret Mode

> **For agentic workers:** Antigravity làm từng task theo thứ tự; Claude kiểm tra diff và chạy lại test. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Secret Mode có đánh dấu trang và tự động sao lưu như phần chính, nhưng dữ liệu không bao giờ ra khỏi kho riêng ở dạng đọc được.

**Architecture:** Dấu trang lưu JSON trong kho mã hóa của `SecretAuthManager`, theo mẫu `SecretReadingHistoryManager`. Sao lưu ghi một file mã hóa AES-256-GCM, khóa sinh từ mật khẩu sao lưu riêng; dùng chung thư mục, lịch và cơ chế xoay vòng của `AutoBackupManager`.

**Tech Stack:** Kotlin 2.2.10, `javax.crypto`, Compose Material 3, JUnit 4.

**Spec:** Yêu cầu trong chat ngày 2026-12-28.

## Global Constraints

- minSdk 26; không thêm thư viện; không đổi Room.
- Không ghi dữ liệu Secret Mode vào `BackupPayload`, `page_bookmarks`, Room chính, log hay widget.
- File sao lưu **không** chứa: mật khẩu mở khóa (salt, hash), token, API key, tên đăng nhập, cookie Cloudflare, khóa sao lưu.
- Mọi màn hình mới của Secret Mode chỉ mở được khi `SecretModeManager.isUnlocked`.
- Chuỗi giao diện bằng tiếng Việt.
- `S/` = `app/src/main/java/com/example/mymangadexreader/`, `T/` = `app/src/test/java/com/example/mymangadexreader/`.
- Test mới trong `T/SecretBackupTest.kt` và `T/SecretBookmarkTest.kt`. Cuối mỗi task chạy toàn bộ unit test.

## Review Focus

- Sai mật khẩu hoặc file bị sửa: báo lỗi rõ, không thay đổi dữ liệu đang có (Task 2, 3).
- Hai lần sao lưu không dùng lại IV (Task 2).
- Xoay vòng file bí mật không xóa file sao lưu chính, và ngược lại (Task 3).
- Kho mã hóa không dùng được trên máy: không lưu khóa, tính năng tự tắt (Task 3).
- Tự khóa khi mở hộp chọn file: dùng `SecretModeManager.suppressNextAutoLock()` (Task 4).

---

### Task 1: Dấu trang Secret Mode

**Files:**
- Create: `S/data/secret/SecretBookmarkManager.kt`
- Modify: `S/MyMangaDexApplication.kt`, `S/ui/screens/secret/SecretReaderScreen.kt`, `S/ui/screens/secret/SecretFavoritesAndHistoryTabs.kt` (`SecretHistoryTab`), chỗ xóa toàn bộ dữ liệu trong `S/ui/screens/secret/SecretCollectionsAndProfileTabs.kt`
- Test: `T/SecretBookmarkTest.kt`

**Interfaces:**
- Produces:

```kotlin
data class SecretBookmark(
    val galleryId: Long, val pageIndex: Int, val title: String, val coverUrl: String,
    val note: String = "", val createdAt: Long = System.currentTimeMillis()
)
object SecretBookmarkManager {
    val bookmarksFlow: StateFlow<List<SecretBookmark>>   // mới nhất trước
    fun init()
    fun find(galleryId: Long, pageIndex: Int): SecretBookmark?
    fun save(bookmark: SecretBookmark)     // ghi chú qua normalizeNote
    fun delete(bookmark: SecretBookmark)
    fun clearAll()
}
```

- [ ] **Step 1: Viết test:** lưu rồi tìm; lưu lại cùng trang thì thay ghi chú; xóa; `clearAll`; ghi chú cắt còn 200 ký tự.
- [ ] **Step 2:** Viết manager theo mẫu `SecretReadingHistoryManager`, khóa `secret_bookmarks_json`. Gọi `init()` trong `MyMangaDexApplication` sau `SecretAuthManager.init`.
- [ ] **Step 3:** Hộp thoại nhấn giữ của `SecretReaderScreen`: thêm ô ghi chú và nút giống `ReaderScreen` ("Đánh dấu trang", "Lưu ghi chú", "Bỏ đánh dấu"). `pageIndex = pageNum - 1`. Chỉ hiện khi `uiState.galleryId > 0`.
- [ ] **Step 4:** `SecretHistoryTab`: thêm hai `FilterChip` "Lịch sử" và "Dấu trang (N)" dưới tiêu đề. Danh sách dấu trang: bìa tải bằng `NhentaiImageLoader`, tên, "Trang N", ghi chú, nút xóa có "Hoàn tác". Chạm gọi `onOpenReader(galleryId, pageIndex)`. Nút xóa hết ở tiêu đề chỉ xóa mục đang xem và hỏi lại.
- [ ] **Step 5:** Nơi nào đang gọi `SecretReadingHistoryManager.clearAll()` để xóa toàn bộ dữ liệu Secret thì gọi thêm `SecretBookmarkManager.clearAll()`.
- [ ] **Step 6:** Chạy test, build. Commit `feat(secret): bookmark pages in secret mode`.

### Task 2: Mã hóa file sao lưu

**Files:**
- Create: `S/data/secret/SecretBackupCrypto.kt`
- Test: `T/SecretBackupTest.kt`

**Interfaces:**
- Produces:

```kotlin
class SecretBackupKey(val salt: ByteArray, val key: ByteArray)
object SecretBackupCrypto {
    fun deriveKey(password: String, salt: ByteArray = randomSalt()): SecretBackupKey
    fun encrypt(plain: String, key: SecretBackupKey): String        // trả về JSON
    /** Ném [SecretBackupException] khi sai mật khẩu, sai định dạng hoặc file bị sửa. */
    fun decrypt(file: String, password: String): String
}
class SecretBackupException(message: String) : Exception(message)
```

Định dạng: `{"format":"mdx-vault","v":1,"salt":"…","iv":"…","data":"…"}`, base64 bằng `java.util.Base64`. PBKDF2WithHmacSHA256, 210 000 vòng, 256 bit, salt 16 byte. AES/GCM/NoPadding, IV 12 byte từ `SecureRandom` mới cho mỗi lần mã hóa, tag 128 bit, AAD là `"mdx-vault:1"`.

- [ ] **Step 1: Viết test:** mã hóa rồi giải mã ra đúng chuỗi tiếng Việt; hai lần mã hóa cùng nội dung cho `iv` và `data` khác nhau; sai mật khẩu ném `SecretBackupException`; đổi một byte của `data` ném `SecretBackupException`; JSON thường và `v = 2` ném `SecretBackupException`; file mã hóa không chứa nội dung gốc.
- [ ] **Step 2:** Viết theo định dạng trên. Thông báo lỗi: "Sai mật khẩu hoặc file bị hỏng" và "File này không phải bản sao lưu mã hóa".
- [ ] **Step 3:** Chạy test. Commit `feat(secret): encrypt secret mode backups`.

### Task 3: Xuất, nhập và tự động sao lưu

**Files:**
- Create: `S/data/secret/SecretBackupManager.kt`
- Modify: `S/data/AutoBackupManager.kt`, `S/data/secret/SecretFavoritesManager.kt`, `S/data/secret/SecretReadingHistoryManager.kt`, `S/data/secret/SecretBookmarkManager.kt`, `S/data/secret/SecretAuthManager.kt`
- Test: `T/SecretBackupTest.kt`, `T/AutoBackupTest.kt`

**Interfaces:**
- Consumes: Task 1, Task 2, `BackupFolder`, `AutoBackupManager.runBackup`
- Produces:

```kotlin
data class SecretBackupPayload(
    val version: Int = 1,
    val history: List<SecretHistoryEntry> = emptyList(),
    val favorites: List<SecretGallerySummary> = emptyList(),
    val statuses: List<SecretStatusEntry> = emptyList(),
    val collections: List<SecretCollection> = emptyList(),
    val artists: List<SecretFavoriteArtist> = emptyList(),
    val bookmarks: List<SecretBookmark> = emptyList()
)
object SecretBackupManager {
    val isEnabled: Boolean                                  // có khóa trong kho mã hóa
    fun enable(password: String): Boolean                   // false khi kho chỉ nằm trong RAM
    fun disable()
    internal fun exportJson(): String
    internal fun mergeJson(json: String): Int               // số mục đã thêm hoặc cập nhật
    fun encryptedExport(): String?                          // null khi chưa bật
    suspend fun restore(context: Context, uri: Uri, password: String): Result<Int>
}
// AutoBackupManager
internal enum class BackupKind(val prefix: String, val extension: String) { MAIN("mangadex_auto", "json"), VAULT("mangadex_vault", "bin") }
```

Quy tắc gộp: lịch sử giữ mục có `lastReadAt` mới hơn, tối đa 200; trạng thái và bộ sưu tập giữ bản có `updatedAt` mới hơn; yêu thích, nghệ sĩ và dấu trang chỉ thêm mục còn thiếu.

- [ ] **Step 1: Viết test:** xuất rồi gộp vào kho trống ra đủ dữ liệu; gộp không làm mất lịch sử mới hơn đang có; JSON xuất không chứa `token`, `pwd_`, `cf_clearance`; `backupsToDelete` với `VAULT` chỉ chọn file `mangadex_vault_*.bin`, với `MAIN` chỉ chọn `mangadex_auto_*.json`; giải mã lỗi thì dữ liệu đang có không đổi.
- [ ] **Step 2:** Thêm tham số `kind: BackupKind = BackupKind.MAIN` cho `autoBackupFileName`, `backupsToDelete` và `runBackup`; các test cũ không được sửa. `SafBackupFolder.write` chọn MIME `application/octet-stream` cho `.bin`.
- [ ] **Step 3:** Khóa và salt lưu trong kho với khóa `secret_backup_key`, `secret_backup_salt`. `SecretAuthManager` cung cấp `internal val isVaultPersistent: Boolean`, là `false` khi đang dùng `InMemorySharedPreferences`. Xóa toàn bộ dữ liệu Secret thì gọi `disable()`.
- [ ] **Step 4:** `backUpNow`: sau bản chính thành công, nếu `SecretBackupManager.isEnabled` thì ghi thêm bản VAULT. Lỗi của bản VAULT trả `Failed("Không ghi được bản sao lưu mã hóa")` và không xóa bản chính.
- [ ] **Step 5:** `restore` đọc, giải mã và gộp trên `Dispatchers.IO`.
- [ ] **Step 6:** Chạy test, build. Commit `feat(secret): back up secret mode data encrypted`.

### Task 4: Giao diện

**Files:**
- Modify: `S/ui/screens/secret/SecretCollectionsAndProfileTabs.kt` (thẻ mới "Sao lưu mã hóa" ngay trên thẻ "Bảo mật & Dữ liệu")

- [ ] **Step 1:** Công tắc "Sao lưu mã hóa", mô tả "Ghi kèm mỗi lần tự động sao lưu, vào cùng thư mục". Khi tự động sao lưu của app đang tắt, hiện "Hãy bật Tự động sao lưu trong Cài đặt ứng dụng trước" và khóa công tắc.
- [ ] **Step 2:** Bật: hộp thoại nhập mật khẩu sao lưu hai lần, tối thiểu 8 ký tự, kèm cảnh báo "Quên mật khẩu này thì không thể khôi phục. Không nên trùng với mật khẩu mở khóa." `enable` chạy trên `Dispatchers.Default`, khóa nút trong lúc chờ.
- [ ] **Step 3:** Nút "Khôi phục từ file": gọi `SecretModeManager.suppressNextAutoLock()`, mở `OpenDocument`, hỏi mật khẩu, gọi `restore`, báo "Đã khôi phục N mục" hoặc lỗi.
- [ ] **Step 4:** Chạy test, build. Commit `feat(secret): add encrypted backup controls`.

### Task 5: Kiểm tra trên thiết bị

Claude làm, trên LDPlayer "Sub 9" và "Sub 14".

- [ ] Đánh dấu, mở lại và xóa dấu trang trong Secret Mode; phần chính không thấy dấu trang đó.
- [ ] Bật sao lưu mã hóa, "Sao lưu ngay": có thêm file `.bin`, mở ra không đọc được nội dung.
- [ ] Xóa dữ liệu, khôi phục đúng mật khẩu thì đủ dữ liệu; sai mật khẩu thì báo lỗi.
