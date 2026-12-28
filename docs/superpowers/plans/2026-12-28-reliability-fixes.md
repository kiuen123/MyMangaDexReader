# Kế hoạch sửa độ tin cậy (Reliability Fixes)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Kiểm tra chapter mới, gọi API và khởi động app hoạt động đúng khi mạng lỗi, bị giới hạn tốc độ hoặc dữ liệu lớn.

**Architecture:** Giữ nguyên kiến trúc `object` hiện tại, chỉ sửa tại lớp chịu trách nhiệm. Quyết định logic tách thành hàm `internal` thuần để test bằng JUnit, theo mẫu `shouldRetryDownload` đã có.

**Tech Stack:** Kotlin 2.2.10, Coroutines, WorkManager, OkHttp 4.12, Room 2.7.1, JUnit 4, MockWebServer.

**Spec:** Không có file riêng; căn cứ là phần phân tích cấu trúc dự án ngày 2026-12-28.

## Global Constraints

- minSdk 26, targetSdk 36; không thêm thư viện mới.
- Thông báo cho người dùng viết bằng tiếng Việt.
- Không đổi dữ liệu đã lưu: Room vẫn version 1.
- `S/` = `app/src/main/java/com/example/mymangadexreader/`, `T/` = `app/src/test/java/com/example/mymangadexreader/`.
- Test mới đặt trong `T/ReliabilityRegressionTest.kt`. Lệnh chạy: `./gradlew testDebugUnitTest --tests "*ReliabilityRegressionTest"`.
- Sau mỗi task: toàn bộ `./gradlew testDebugUnitTest` phải đạt.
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
- Produces: `internal class RateLimitInterceptor(private val sleep: (Long) -> Unit = Thread::sleep) : Interceptor`

Quy tắc: chỉ thử lại request GET, đúng 1 lần. Thời gian chờ lấy từ `Retry-After` (giây), mặc định 1 giây nếu thiếu hoặc không đọc được. Nếu phải chờ hơn 5 giây thì trả nguyên phản hồi 429. Trước khi viết, đọc tài liệu API MangaDex về giới hạn tốc độ: nếu họ dùng header khác, đọc header đó trước.

- [ ] **Step 1:** Viết test với MockWebServer và `sleep` giả ghi lại số mili giây:

```kotlin
// `GET is sent again after the wait the server asks for`
//   429 + Retry-After: 2, rồi 200 -> code 200, requestCount 2, sleeps == listOf(2000L)
// `POST is not sent again`                  -> code 429, requestCount 1
// `a long wait is reported at once`         -> Retry-After: 60 -> code 429, requestCount 1, sleeps rỗng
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
- [ ] **Step 4:** Đọc chỗ dùng ở `LibraryViewModel.kt:48`: khi nhận `Error`, giữ số chưa đọc cũ. Nếu hiện chưa vậy thì sửa trong task này.
- [ ] **Step 5:** Chạy test, phải đạt. Commit `fix(library): report a batch request that failed completely`.

### Task 4: Chuẩn bị cho migration Room

**Files:**
- Modify: `S/data/local/AppDatabase.kt`, `S/data/secret/SecretCatalogDatabase.kt` (`exportSchema = true`), `app/build.gradle.kts`
- Create: `app/schemas/**/1.json` (Room tự sinh)

- [ ] **Step 1:** Thêm khối `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`.
- [ ] **Step 2:** Chạy `./gradlew assembleDebug`; phải có `1.json` cho cả hai database.
- [ ] **Step 3:** Commit cả schema: `build(room): export database schemas`.

### Task 5: Dọn cache ngoại tuyến cũ

`cached_manga` và `cached_chapters` có `cachedAt` nhưng không bao giờ bị xóa.

**Files:**
- Modify: `S/data/local/Daos.kt`, `S/data/OfflineCacheManager.kt`
- Test: `app/src/androidTest/java/com/example/mymangadexreader/OfflineCacheDaoTest.kt` (tạo mới, Room in-memory)

**Interfaces:**
- Produces: `OfflineCacheDao.deleteMangaBefore(cutoff: Long)` và `deleteChaptersBefore(cutoff: Long)`; cả hai bỏ qua truyện có chapter trong `downloaded_chapters`

- [ ] **Step 1:** Viết test: dòng cũ bị xóa; dòng mới còn; dòng cũ của truyện đã tải còn.
- [ ] **Step 2:** Viết hai `@Query`. `OfflineCacheManager.init` gọi chúng trên `Dispatchers.IO`, không chặn, với hạn 60 ngày.
- [ ] **Step 3:** Chạy `./gradlew connectedDebugAndroidTest` trên hai máy LDPlayer, phải đạt.
- [ ] **Step 4:** Commit `fix(cache): drop offline cache older than 60 days`.

### Task 6: Khởi động nhanh hơn

**Files:**
- Modify: `S/MainActivity.kt:80-95`, `S/MyMangaDexApplication.kt`

- [ ] **Step 1:** Đo trước: `adb shell am start -W` 5 lần khởi động nguội trên mỗi máy ảo, ghi trung vị `TotalTime`. Đo riêng thời gian migration và từng `init` bằng `measureTimeMillis` tạm thời.
- [ ] **Step 2:** Xóa danh sách `init` lặp lại trong `MainActivity`: `Application.onCreate` luôn chạy trước và đã gọi đủ.
- [ ] **Step 3:** Chỉ với `init` nào đo được trên 50 ms: chuyển phần nạp sang coroutine nền. Riêng `ReadingHistoryManager` phải giữ `getSavedPage` đúng khi mở trình đọc ngay sau khởi động; nếu không đảm bảo được thì giữ nguyên.
- [ ] **Step 4:** Đo lại như Step 1, xóa mã đo tạm, chạy toàn bộ unit test.
- [ ] **Step 5:** Commit `perf(startup): remove duplicate initialisation`.

### Task 7: Không băm mật khẩu Secret Mode trên luồng giao diện

**Files:**
- Modify: `S/ui/screens/secret/SecretUnlockDialog.kt:143-181`

- [ ] **Step 1:** Chạy tạo/kiểm tra mật khẩu trong `withContext(Dispatchers.Default)`; khóa nút gửi trong lúc chờ để không gửi hai lần.
- [ ] **Step 2:** Trên hai máy ảo: đặt mật khẩu, mở khóa đúng, mở khóa sai 5 lần (phải bị khóa 30 giây).
- [ ] **Step 3:** Commit `fix(secret): hash the password off the main thread`.

---

## Để sau, mỗi việc một kế hoạch riêng

- Thêm ViewModel cho `GroupDetailScreen` và `PublicMdListScreen`.
- Chia `MangaRepository.kt` và `MangaDetailScreen.kt` theo chức năng, khi có tính năng mới chạm vào chúng.
- Chọn một: dùng Hilt thật sự hoặc gỡ bỏ Hilt.

## Đã xét và không đưa vào

- **Repository bắt `Exception` gồm cả `CancellationException`:** các hàm chạy trong `withContext`, vốn thường tự ném lại việc hủy khi trả về, nên ảnh hưởng thực tế nhỏ.
- **Kiểm tra checksum APK cập nhật:** Android đã từ chối bản cập nhật có chữ ký khác bản đang cài.
