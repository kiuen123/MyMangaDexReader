# Kế hoạch sửa độ tin cậy (Reliability Fixes)

> **For agentic workers:** Antigravity làm từng task theo thứ tự; Claude soát diff, chạy lại test và thử trên máy ảo. Bản cập nhật sau v0.1.5. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Kiểm tra chapter mới, gọi API và khởi động app hoạt động đúng khi mạng lỗi, bị giới hạn tốc độ hoặc dữ liệu lớn.

**Architecture:** Giữ nguyên kiến trúc `object` hiện tại, chỉ sửa tại lớp chịu trách nhiệm. Quyết định logic tách thành hàm `internal` thuần để test bằng JUnit, theo mẫu `shouldRetryDownload` đã có.

**Tech Stack:** Kotlin 2.2.10, Coroutines, WorkManager, OkHttp 4.12, Room 2.7.1, JUnit 4, MockWebServer.

**Spec:** Không có file riêng; căn cứ là phần phân tích cấu trúc dự án ngày 2026-12-28.

## Global Constraints

- minSdk 26, targetSdk 36; không thêm thư viện mới.
- Thông báo cho người dùng viết bằng tiếng Việt.
- Không đổi dữ liệu đã lưu: `AppDatabase` vẫn version 2, `SecretCatalogDatabase` vẫn version 1. Không sửa `app/schemas/**/AppDatabase/*.json`.
- `S/` = `app/src/main/java/com/example/mymangadexreader/`, `T/` = `app/src/test/java/com/example/mymangadexreader/`.
- Test mới đặt trong `T/ReliabilityRegressionTest.kt`. Lệnh chạy: `./gradlew testDebugUnitTest --tests "*ReliabilityRegressionTest"`.
- Sau mỗi task chạy toàn bộ `./gradlew testDebugUnitTest`. Chỉ được bỏ qua `UncaughtExceptionsBeforeTest` do `Dispatchers.Main`, và test đó phải đạt khi chạy riêng.
- Kiểm tra trên thiết bị: LDPlayer "Sub 9" và "Sub 14".

## Review Focus

- Khách chưa đăng nhập: worker không được thử lại liên tục (Task 1).
- Tài khoản không lưu mật khẩu: worker nền không thể đăng nhập, nên cũng không thử lại (Task 1).
- 429 yêu cầu chờ rất lâu: trả lỗi ngay, không treo màn hình (Task 2).
- 429 cho lệnh ghi (POST/DELETE): không tự gửi lại (Task 2).
- Một phần lô bị lỗi: vẫn hiển thị phần đã tải được (Task 3).

---

### Task 1: Worker thử lại khi kiểm tra chapter mới thất bại

Hiện `checkForUpdates` nuốt lỗi và `ChapterUpdateWorker` luôn trả `Result.success()`, nên một lần mất mạng làm lỡ cả chu kỳ. `checkForUpdates` đã có callback `onLoaded`, dùng lại nó và không đổi chữ ký.

**Files:**
- Modify: `S/data/worker/ChapterUpdateWorker.kt`
- Test: `T/ReliabilityRegressionTest.kt` (tạo mới)

**Interfaces:**
- Consumes: `UpdateNotificationManager.checkForUpdates(context, onLoaded)`, `TokenManager.hasSavedCredentials()`
- Produces: `internal fun shouldRetryUpdateCheck(failed: Boolean, canLogIn: Boolean, attempt: Int): Boolean`; `attempt` bắt đầu từ 0, tối đa 3 lần chạy

- [ ] **Step 1: Viết test**

```kotlin
@Test
fun `failed update check is retried only when a login is possible`() {
    assertTrue(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 0))
    assertTrue(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 1))
    assertFalse(shouldRetryUpdateCheck(failed = true, canLogIn = true, attempt = 2))
    assertFalse(shouldRetryUpdateCheck(failed = true, canLogIn = false, attempt = 0))
    assertFalse(shouldRetryUpdateCheck(failed = false, canLogIn = true, attempt = 0))
}
```

- [ ] **Step 2:** Chạy test, phải lỗi biên dịch vì chưa có hàm.
- [ ] **Step 3:** Viết hàm ở đầu `ChapterUpdateWorker.kt`. `doWork` ghi lại kết quả từ `onLoaded` (là `Error` thì `failed = true`), với `canLogIn = TokenManager.isLoggedIn() || TokenManager.hasSavedCredentials()` và `attempt = runAttemptCount`. Khối `catch` ném lại `CancellationException`; ngoại lệ khác tính là `failed` và đi qua cùng hàm này.
- [ ] **Step 4:** Chạy test, phải đạt.
- [ ] **Step 5:** Commit `fix(updates): retry a failed background update check`.

### Task 2: Xử lý HTTP 429 của MangaDex

**Files:**
- Create: `S/data/api/RateLimitInterceptor.kt`
- Modify: `S/data/api/RetrofitInstance.kt` (`apiOkHttpClient`)
- Test: `T/ReliabilityRegressionTest.kt`

**Interfaces:**
- Produces: `internal class RateLimitInterceptor(private val now: () -> Long = System::currentTimeMillis, private val sleep: (Long) -> Unit = Thread::sleep) : Interceptor`

Quy tắc (theo tài liệu giới hạn tốc độ của MangaDex): `X-RateLimit-Retry-After` là **mốc thời gian UNIX tính bằng giây**, không phải số giây phải chờ. Gửi tiếp khi đang bị 429 có thể khiến IP bị chặn, nên:

- chỉ thử lại request GET, đúng 1 lần;
- thời gian chờ là `X-RateLimit-Retry-After` trừ giờ hiện tại, tối thiểu 1 giây; thiếu header đó thì dùng `Retry-After` (số giây); thiếu cả hai hoặc không đọc được thì 1 giây;
- phải chờ hơn 5 giây thì trả nguyên phản hồi 429, không gửi lại.

- [ ] **Step 1:** Viết test với MockWebServer, `now = { 1_000_000L }` và `sleep` giả ghi lại số mili giây:

```kotlin
// `GET is sent again after the wait the server asks for`
//   429 + X-RateLimit-Retry-After: 1003, rồi 200 -> code 200, requestCount 2, sleeps == listOf(3000L)
// `Retry-After is used when the MangaDex header is missing`
//   429 + Retry-After: 2, rồi 200 -> code 200, sleeps == listOf(2000L)
// `a missing or past time waits one second` -> sleeps == listOf(1000L)
// `POST is not sent again`                  -> code 429, requestCount 1
// `a long wait is reported at once`         -> X-RateLimit-Retry-After: 1060 -> code 429, requestCount 1, sleeps rỗng
// `second 429 is returned`                  -> 429, 429 -> code 429, requestCount 2
```

- [ ] **Step 2:** Chạy test, phải lỗi biên dịch.
- [ ] **Step 3:** Viết interceptor; đóng phản hồi 429 trước khi gọi `chain.proceed` lần hai. Thêm vào `apiOkHttpClient` ngay trước `loggingInterceptor`; không thêm vào `authOkHttpClient`.
- [ ] **Step 4:** Chạy test, phải đạt.
- [ ] **Step 5:** Commit `fix(api): wait and retry once when MangaDex rate limits a GET`.

### Task 3: Lỗi cả lô không còn bị coi là thành công

`getBatchMangaStatistics` và `getBatchMangaReadMarkers` trả `Success` rỗng kể cả khi mọi phần đều lỗi.

**Files:**
- Modify: `S/data/repository/MangaRepository.kt` (hai hàm trên)
- Test: `T/LibraryAndSyncRegressionTest.kt` (dùng lại `withApi`)

- [ ] **Step 1:** Viết test với 150 ID (2 phần) cho mỗi hàm:
  - mọi phần trả 500 -> `Result.Error` với `code == 500`
  - phần đầu 200, phần sau 500 -> `Result.Success` chứa dữ liệu phần đầu
- [ ] **Step 2:** Chạy `--tests "*LibraryAndSyncRegressionTest"`, trường hợp đầu phải thất bại.
- [ ] **Step 3:** Ghi mã lỗi cuối và số phần thành công. Không phần nào thành công thì trả `Result.Error("Error: $code", code)`.
- [ ] **Step 4:** Đọc chỗ dùng: `LibraryViewModel` (đồng bộ dấu đã đọc) đã có nhánh `Result.Error`; `HomeViewModel.fetchBatchStatistics` bỏ qua lỗi và giữ dữ liệu cũ. Không cần sửa hai nơi này trừ khi test cho thấy khác.
- [ ] **Step 5:** Chạy test, phải đạt. Commit `fix(library): report a batch request that failed completely`.

### Task 4: Xuất schema cho database Secret Mode

`AppDatabase` đã xuất schema từ v0.1.5; chỉ còn `SecretCatalogDatabase`.

**Files:**
- Modify: `S/data/secret/SecretCatalogDatabase.kt` (`exportSchema = true`)
- Create: `app/schemas/com.example.mymangadexreader.data.secret.SecretCatalogDatabase/1.json` (Room tự sinh)

- [ ] **Step 1:** Đổi cờ, chạy `./gradlew assembleDebug`; phải có `1.json` mới, các schema khác không đổi.
- [ ] **Step 2:** Commit cả schema: `build(room): export the secret catalog schema`.

### Task 5: Dọn cache ngoại tuyến cũ

`cached_manga` và `cached_chapters` có `cachedAt` nhưng không bao giờ bị xóa.

**Files:**
- Modify: `S/data/local/Daos.kt`, `S/data/OfflineCacheManager.kt`
- Test: `app/src/androidTest/java/com/example/mymangadexreader/OfflineCacheDaoTest.kt` (tạo mới, Room in-memory)

**Interfaces:**
- Produces: `OfflineCacheDao.deleteMangaBefore(cutoff: Long)` và `deleteChaptersBefore(cutoff: Long)`; cả hai bỏ qua truyện có `mangaId` trong `downloaded_chapters`

- [ ] **Step 1:** Viết test: dòng cũ bị xóa; dòng mới còn; dòng cũ của truyện đã tải còn.
- [ ] **Step 2:** Viết hai `@Query`. `OfflineCacheManager.init` gọi chúng trên `Dispatchers.IO`, không chặn, với hạn 60 ngày.
- [ ] **Step 3:** Antigravity chỉ chạy `./gradlew assembleDebugAndroidTest`; Claude chạy test trên hai máy LDPlayer.
- [ ] **Step 4:** Commit `fix(cache): drop offline cache older than 60 days`.

### Task 6: Bỏ khởi tạo lặp khi mở app

Đã đo trên Android 9 (khởi động nguội, trung vị 7 lần, v0.1.5): 1137 ms khi trống, 1336 ms với 3 000 truyện và 20 000 chapter đã đọc. Chênh 0,2 giây ở mức dữ liệu cực lớn, nên **giữ** việc nạp lịch sử đồng bộ: chuyển sang nền có thể mở sai trang đang đọc.

**Files:**
- Modify: `S/MainActivity.kt` (các dòng `init` đầu `onCreate`)

- [ ] **Step 1:** Xóa 16 dòng `init` từ `TokenManager.init` đến `SecretTagCatalogManager.init` cùng import thừa. `MyMangaDexApplication.onCreate` luôn chạy trước và đã gọi đủ; đối chiếu từng dòng trước khi xóa. Giữ nguyên các dòng `schedule` và phần còn lại.
- [ ] **Step 2:** Chạy toàn bộ unit test và build.
- [ ] **Step 3:** Commit `perf(startup): remove duplicate initialisation`. Claude đo lại.

### Task 7: Không băm mật khẩu Secret Mode trên luồng giao diện

**Files:**
- Modify: `S/ui/screens/secret/SecretUnlockDialog.kt` (`submitAction`), `S/data/secret/SecretModeManager.kt` nếu cần

- [ ] **Step 1:** Ba nhánh `SETUP`, `UNLOCK`, `CHANGE_PASSWORD` chạy phần băm (`setupAndUnlock`, `unlockWithPassword`, `verifyPassword`, `setPassword`) trong `withContext(Dispatchers.Default)`; cập nhật trạng thái giao diện và gọi `onSuccess()` trên luồng chính. Các kiểm tra rẻ (độ dài, khớp mật khẩu) giữ nguyên thứ tự và thông báo.
- [ ] **Step 2:** Thêm `isSubmitting`: khóa nút gửi, nút sinh trắc học và phím Done trong lúc chờ, để không gửi hai lần và không tính hai lần nhập sai. Luôn trả về `false` trong `finally`.
- [ ] **Step 3:** Đóng hộp thoại giữa chừng không được mở khóa: sau khi băm xong mà coroutine đã bị hủy thì không đổi trạng thái mở khóa. Vì vậy việc bật `isUnlocked` phải xảy ra sau điểm kiểm tra hủy, trên luồng chính.
- [ ] **Step 4:** Chạy toàn bộ unit test và build. Commit `fix(secret): hash the password off the main thread`.

---

## Để sau, mỗi việc một kế hoạch riêng

- Thêm ViewModel cho `GroupDetailScreen` và `PublicMdListScreen`.
- Chia `MangaRepository.kt` và `MangaDetailScreen.kt` theo chức năng, khi có tính năng mới chạm vào chúng.
- Chọn một: dùng Hilt thật sự hoặc gỡ bỏ Hilt.

## Đã xét và không đưa vào

- **Repository bắt `Exception` gồm cả `CancellationException`:** các hàm chạy trong `withContext`, vốn thường tự ném lại việc hủy khi trả về, nên ảnh hưởng thực tế nhỏ.
- **Kiểm tra checksum APK cập nhật:** Android đã từ chối bản cập nhật có chữ ký khác bản đang cài.
