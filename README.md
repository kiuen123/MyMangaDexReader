# MyMangaDexReader

Ứng dụng đọc manga cho Android viết bằng **Kotlin** và **Jetpack Compose (Material 3)**, kết nối trực tiếp với **MangaDex API v5**.

> **Ghi chú:** Toàn bộ dự án được viết và phát triển bởi AI.

- **Phiên bản hiện tại:** `v0.1.6` (`versionCode = 16`)
- **Tải bản cài đặt:** [GitHub Releases](https://github.com/kiuen123/MyMangaDexReader/releases/tag/v0.1.6)
- **Yêu cầu hệ thống:** Android 8.0+ (`minSdk = 26`, `targetSdk = 36`)

---

## Tính năng chính

### Khám phá & Tìm kiếm
- **Tìm kiếm đa chế độ trên Trang chủ:** Tìm theo **Truyện**, **Tác giả** (`GET /author`) hoặc **Nhóm dịch** (`GET /group`).
- **Bộ lọc nâng cao & Preset:** Lọc theo thể loại (bao gồm / loại trừ), trạng thái phát hành, đối tượng độc giả, ngôn ngữ gốc, sắp xếp; lưu lịch sử tìm kiếm và các bộ lọc yêu thích.
- **Thống kê trực quan trên thẻ truyện:** Tải hàng loạt điểm đánh giá và lượt theo dõi (`GET /statistics/manga`).
- **Truyện ngẫu nhiên:** Gợi ý truyện ngẫu nhiên có kèm bộ lọc (`GET /manga/random`).
- **Bảng tin cập nhật:** Hỗ trợ cả **Follow Feed** (đã đăng nhập) và bảng tin chapter mới công khai cho chế độ khách (`GET /chapter`).

### Chi tiết truyện, Tác giả & Nhóm dịch
- **Thông tin & Tương tác:** Theo dõi truyện, đặt trạng thái đọc, chấm điểm 1–10, xem danh sách tác phẩm liên quan.
- **Thư viện ảnh bìa (Cover Gallery):** Xem toàn bộ ảnh bìa theo tập (`GET /cover`).
- **Phát hiện chương bị thiếu:** Tự động kiểm tra khoảng trống số chương (`GET /manga/{id}/aggregate`).
- **Tác giả & Nhóm dịch:** Xem tiểu sử, liên kết mạng xã hội của tác giả (`GET /author/{id}`), trang chi tiết nhóm dịch (`GET /group/{id}`), Follow/Unfollow nhóm dịch và xem danh sách nhóm đang theo dõi trong Hồ sơ.
- **Cộng đồng & Báo lỗi:** Mở nhanh luồng thảo luận trên **MangaDex Forum** (`comments.threadId`) và gửi báo cáo lỗi truyện/chương trực tiếp (`GET /report/reasons/{category}`, `POST /report`).

### Thư viện, MDList & Đồng bộ
- **Chế độ Khách (Guest Mode):** Đọc truyện, tìm kiếm, lưu lịch sử, tải xuống ngoại tuyến và xem thống kê đọc mà không bắt buộc đăng nhập.
- **Thư viện cá nhân:** Tab **Đang theo dõi** (`GET /user/follows/manga`) cùng các trạng thái đọc.
- **Đồng bộ đã đọc hai chiều:** Đồng bộ hàng loạt trạng thái đã đọc (`GET /manga/read?grouped=true`, `GET/POST /manga/{id}/read`), hỗ trợ đánh dấu nhiều chương hoặc "Đã đọc đến chương này".
- **MDList:** Tạo/sửa/xóa MDList cá nhân, xem MDList công khai qua ID hoặc deep link `https://mangadex.org/list/*`, và Follow/Unfollow MDList (`POST/DELETE /list/{id}/follow`).

### Trình đọc (Reader)
- **Đa chế độ đọc:** Cuộn dọc liên tục hoặc lật từng trang (trái sang phải / phải sang trái), hỗ trợ **đọc 2 trang cạnh nhau (Double-page spread)**.
- **Tiện ích đọc nâng cao:**
  - Tự động cuộn (tùy chỉnh tốc độ `0.5x–3.0x`)
  - Tự động cắt viền trắng (`AutoCropWhiteBordersTransformation`)
  - Cài đặt trình đọc **riêng cho từng truyện** (`MangaReaderSettingsManager`)
  - Tải trước các trang và chương kế tiếp (`PreloadedChapterCache`)
  - Bộ lọc ánh sáng xanh, chỉnh độ sáng riêng, giữ màn hình sáng, chuyển trang bằng nút âm lượng, chế độ Data Saver
  - Nhấn giữ trang để **lưu ảnh về thư viện** hoặc **chia sẻ ảnh**
  - **Đánh dấu trang** kèm ghi chú khi nhấn giữ, xem lại trong tab Cá nhân và mở đúng trang

### Ngoại tuyến, Thống kê, Widget & Bảo mật
- **Quản lý tải xuống:** Tải chương nền qua `WorkManager` với hàng đợi hỗ trợ tạm dừng/tiếp tục/hủy, theo dõi trạng thái mạng (`NetworkMonitor`), tự tải chương mới khi có Wi-Fi, tùy chọn tự xóa chương offline sau khi đọc xong, bộ nhớ đệm ngoại tuyến (`OfflineCacheManager`).
- **Thống kê đọc:** Màn hình thống kê chuỗi ngày đọc, thể loại hay đọc và biểu đồ 7 ngày gần nhất (`StatsScreen`).
- **Widget màn hình chính (Jetpack Glance):** Widget *Tiếp tục đọc* và *Cập nhật mới*.
- **Sao lưu & Bảo mật:** Xuất/nhập sao lưu dữ liệu dạng JSON (Storage Access Framework), mã hóa token bằng `EncryptedSharedPreferences`, khóa ứng dụng bằng **sinh trắc học (Biometric)** và tùy chọn chống chụp màn hình (`FLAG_SECURE`).
- **Tự động sao lưu:** Ghi bản sao lưu JSON hằng ngày hoặc hằng tuần vào thư mục tự chọn, giữ 5 bản mới nhất.
- **Tự động cập nhật trong ứng dụng:** Tự kiểm tra bản phát hành mới từ GitHub Releases khi mở app hoặc kiểm tra thủ công trong Cài đặt, hỗ trợ bỏ qua phiên bản, tải APK trực tiếp có thanh tiến trình và mở trình cài đặt hệ thống qua `FileProvider`.

---

## Công nghệ sử dụng

- **Ngôn ngữ & Build:** Kotlin `2.2.10`, Android Gradle Plugin `9.5.3`, KSP `2.3.6`, Java `11`
- **Giao diện:** Jetpack Compose (`Compose BOM 2026.02.01`), Material 3, Navigation Compose `2.9.0`, Coil `2.7.0`
- **Kiến trúc & Lưu trữ:** Hilt `2.59.2`, Room `2.7.1`, Coroutines `1.10.1`, Security Crypto `1.1.0-alpha06`
- **Mạng & Nền:** Retrofit `2.11.0`, OkHttp `4.12.0`, WorkManager `2.10.1`
- **Tiện ích Android:** AndroidX Biometric `1.1.0`, Jetpack Glance `1.1.1`
- **Kiểm thử:** JUnit `4.13.2`, OkHttp MockWebServer `4.12.0`

---

## Cấu trúc thư mục chính

```text
app/src/main/java/com/example/mymangadexreader/
├── MyMangaDexApplication.kt     # Khởi tạo Hilt, WorkManager & di chuyển dữ liệu Room
├── MainActivity.kt              # Entry point, xử lý Biometric lock, FLAG_SECURE & deep link
├── data/
│   ├── api/                     # ApiService, RetrofitInstance, TokenManager
│   ├── local/                   # Room AppDatabase, Entities, Daos, LegacyDataMigration
│   ├── model/                   # MangaDex API DTOs & parsers
│   ├── repository/              # MangaRepository
│   ├── worker/                  # ChapterDownloadWorker, ChapterUpdateWorker
│   └── *Manager.kt              # Download, ReadingHistory, SearchFilter, Stats, Backup, OfflineCache
├── di/                          # AppModule (Hilt bindings)
├── navigation/                  # AppNavGraph & Routes
├── ui/
│   ├── components/              # GuestLoginPrompt, ReportDialog, LanguagePicker
│   ├── reader/                  # AutoCropWhiteBordersTransformation, PageImageActionsHelper
│   ├── screens/                 # Home, Library, Updates, MangaDetail, Reader, MdList, Author, Group, Stats, Settings...
│   └── viewmodel/               # StateFlow ViewModels cho từng màn hình
└── widget/                      # ContinueReadingWidget, UpdatesWidget (Glance)
```

---

## Hướng dẫn Build & Chạy thử

1. **Clone repository:**
   ```bash
   git clone https://github.com/kiuen123/MyMangaDexReader.git
   cd MyMangaDexReader
   ```
2. **Cấu hình `local.properties` (tùy chọn cho đăng nhập Personal Client ở bản debug):**
   - Trong thư mục gốc tạo hoặc chỉnh sửa file `local.properties`:
     ```properties
     sdk.dir=C:\\Path\\To\\Android\\SDK
     MANGADEX_CLIENT_ID=your_personal_client_id
     MANGADEX_CLIENT_SECRET=your_personal_client_secret
     ```
   - Không bắt buộc nếu chỉ sử dụng **Chế độ khách (Guest Mode)**; bản `release` để trống sẵn 2 trường secret để tránh lộ thông tin nhạy cảm khi phân phối APK.
3. **Chạy Unit Test & Build APK:**
   ```bash
   ./gradlew testDebugUnitTest assembleDebug assembleRelease
   ```
   *(Nếu dùng Gradle cài sẵn trên máy Windows khi chưa có `gradle-wrapper.jar`, chạy trực tiếp qua `gradle` / `gradle.bat` với các task tương ứng.)*
4. **Ký bản Release:**
   - `buildTypes.release` tự động ưu tiên dùng `keystore/release.keystore` nằm ngay trong thư mục dự án trên ổ D (đã được `.gitignore` loại trừ khỏi Git) để tạo `app/build/outputs/apk/release/app-release.apk` giữ nguyên chữ ký qua mọi phiên bản cập nhật trong app. Khi sao chép/di chuyển dự án sang máy khác, chỉ cần mang theo thư mục `keystore/` này.

---

## Lưu ý

- Dữ liệu truyện tranh, ảnh bìa và chương truyện được lấy trực tiếp từ hệ thống API công khai của [MangaDex](https://mangadex.org/). Vui lòng tuân thủ Điều khoản sử dụng và giới hạn tốc độ (rate limit) của MangaDex API.
