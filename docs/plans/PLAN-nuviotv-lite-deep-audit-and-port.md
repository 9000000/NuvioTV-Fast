# PLAN: Kiểm tra sâu `NuvioTV-Lite` & Chiến lược Port chọn lọc sang `NuvioTV-Fast` (`tet1`)

> **Ngày lập kế hoạch**: 2026-12-21  
> **Nguồn khảo sát**: `lite/dev` (`https://github.com/hackerslash/NuvioTV-Lite.git`, commit `257496d9b` — `v2.5.1-lite`, gốc upstream `7834d9328`)  
> **Nhánh đích**: `tet1` (`NuvioTV-Fast` `v1.9.13`, đã đồng bộ `upstream/dev` tới `7a344a8fb` ngày 20/12/2026 — mới hơn `lite/dev` **188 commits**)  
> **Phạm vi phân tích**: Toàn bộ **207 files thay đổi** (`+3,761 / -1,675` dòng) và ~80 commit tùy biến của `NuvioTV-Lite` ngoài các đợt merge upstream.

---

## 1. Mục tiêu

1. Bóc tách toàn bộ **tính năng, bản vá lỗi, bản vá bảo mật và tối ưu RAM/CPU** độc quyền của `NuvioTV-Lite`, đối chiếu trực tiếp với trạng thái hiện tại của `NuvioTV-Fast` (`tet1`).
2. Phân loại rõ ràng thành 4 nhóm hành động:
   - **P0 — Bắt buộc / Nên port ngay** (vá bảo mật, sửa treo mạng 30s, sửa bão exception player, sửa lỗi artwork/coroutine).
   - **P1 — Hiệu năng & Chống tràn RAM (LMK) trên TV Box 1–2 GB** (tăng tốc tìm stream song song Debrid, phân tầng RAM vật lý thực tế, chặn leak RAM cache ảnh/mutation queue/UTF-8 ASS).
   - **P2 — Tùy chọn UX & Chẩn đoán** (`PosterPlaceholderPainter`, `MemoryDiagnostics`, tối ưu vi mô Compose).
   - **SKIP — Không port** (những phần cắt giảm tính năng trái triết lý Fast, hoặc đã có sẵn / đã tốt hơn trên `tet1`).
3. Đề xuất lộ trình thực thi theo từng Phase độc lập, đảm bảo **giữ nguyên 100% tính năng fork** và **vượt qua `scripts/check-upstream-diff-budget.ps1`**.

---

## 2. Ma trận Kiểm toán Toàn bộ Tính năng & Tối ưu của `NuvioTV-Lite`

### Nhóm P0 — Bảo mật & Sửa lỗi nghiêm trọng (Giá trị cực cao, rủi ro cực thấp)

| ID | Commit `lite/dev` | File tác động | Cơ chế của `NuvioTV-Lite` | Hiện trạng trên `tet1` | Đánh giá |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`LITE-01`** | `668ba02a1` | `PlayerRuntimeControllerSubtitleTiming.kt` | Sửa `isSameOrSubdomain`: chỉ cho phép chính host hoặc subdomain trực tiếp (`a == b \|\| a.endsWith(".$b") \|\| b.endsWith(".$a")`), **thay vì so sánh 2 label cuối** (vốn coi mọi `*.co.uk` / `*.com.vn` là cùng domain → **lộ `Cookie` và `Authorization` / token Debrid** sang site phụ đề lạ). | **Chưa có** (vẫn dính lỗ hổng 2-label của upstream). | 🔴 **PORT NGAY** (10 dòng, vá lỗ hổng bảo mật thực tế). |
| **`LITE-02`** | `64b3d22a7` | `AddonRepositoryImpl.kt` (+ test `AddonManifestPlaceholderTest.kt`) | Khi resolve danh sách addon, nếu có manifest chưa cache thì **trả placeholder ngay và warm manifest ngầm** thay vì `awaitAll()` toàn bộ. Ngăn **1 addon chết/chặn tường lửa làm treo 30s connect timeout ở mọi lượt tìm stream** (vì manifest fail không bao giờ được cache). | **Chưa có** (vẫn `awaitAll()` khi cache miss). | 🔴 **PORT NGAY** (cải thiện mạnh độ mượt tìm stream khi dùng nhiều addon). |
| **`LITE-03`** | `05df93121` | `ParallelRangeDataSource.kt` | Đặt `byteBufferReader = null` ngay ở lần `catch` đầu tiên khi `ByteBufferDataReader.read(ByteBuffer)` thất bại, thay vì giữ `val byteBufferReader` và **ném Exception trên từng slice `READ_BUFFER_SIZE`** cho mọi chunk của cả bộ phim. | **Chưa có** (vẫn là `val` trong vòng lặp đọc). | 🔴 **PORT NGAY** (4 dòng, xóa sạch exception storm trên TV box không hỗ trợ off-heap read). |
| **`LITE-04`** | `8d418403e` | `ContinueWatchingSection.kt` | Thay `brokenImageUrls` (`MutableSet` vĩnh viễn suốt phiên chạy) bằng `ExpiringUrlSet(ttlMs = 60_000)` để ảnh lỗi do rớt mạng thoáng qua tự thử tải lại sau 1 phút thay vì đen thẻ tới khi restart app. | **Chưa có** (vẫn là `synchronizedSet` vĩnh viễn). | 🔴 **PORT NGAY** (12 dòng, UX rõ rệt). |
| **`LITE-05`** | `c9314033c` | `TraktProgressService.kt` | Bắt riêng `CancellationException` trong `refreshRemoteSnapshot()`, xóa `lastKnownActivityFingerprint = null` rồi `throw e` (thay vì nuốt thành `Exception` rồi ném `IOException` từ coroutine đã hủy). | **Chưa có** (cần kiểm tra nhanh file hiện tại trước khi áp). | 🔴 **PORT NGAY** (3 dòng, chuẩn structured concurrency). |

---

### Nhóm P1 — Tăng tốc Stream & Kỷ luật RAM trên TV Box yếu (Giá trị cao)

| ID | Commit `lite/dev` | File tác động | Cơ chế của `NuvioTV-Lite` | Hiện trạng trên `tet1` | Đánh giá |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`LITE-06`** | `3e1a12775` | `StreamRepositoryImpl.kt`, `LocalDebridAvailabilityService.kt` | Di chuyển bước `markChecking` + `annotateCachedAvailability` từ consumer tuần tự sang **song song ngay tại producer (`sendAnnotated`)**, giới hạn tối đa 4 lookup đồng thời. Giảm mạnh tổng thời gian hiện danh sách nguồn Debrid. | **Chưa có** (vẫn chạy tuần tự trong `for (result in resultChannel)`). | 🟠 **NÊN PORT** (tăng tốc hiển thị stream thấy rõ; lưu ý giữ hook TorrServer/Plugin của fork). |
| **`LITE-07`** | `e0178f894` + `2490b4aa1` + `3b6a27030` | Thêm `DeviceMemoryTier.kt` (+ test), `NuvioApplication.kt`, `StreamRepositoryImpl.kt` | Tạo `DeviceMemoryTier` phân tầng theo **RAM vật lý thực tế** (`totalMem` / `/proc/meminfo`: `<=1.6GB` `isLowRam`, `<=2.5GB` `isConstrained`) thay vì `Runtime.maxMemory()` (vốn bị `largeHeap` báo giả ~512MB giống nhau trên máy 2GB lẫn 8GB). Giới hạn `streamFetchConcurrency` = **`3 / 6 / 8`** addon chạy cùng lúc để không nổ RAM khi cài 15–20 addon. | **Chưa có** (`tet1` chưa có `DeviceMemoryTier`, chưa giới hạn concurrency fetch addon). | 🟠 **NÊN PORT** (nền tảng cực tốt cho box 1.5–2GB RAM; **không** cắt tính năng, chỉ điều chỉnh trần bộ nhớ & concurrency). |
| **`LITE-08`** | `a5ee1c259` | `NuvioMp4Extractor.kt` | Giới hạn `MAX_MOOV_CACHE_SIZE` ở **8 MB** trên thiết bị `isConstrained` (thay vì mảng 32 MB dễ gây LMK kill trên box 2 GB RAM; máy >= 3 GB vẫn giữ 32 MB). | **Chưa có** (đang cố định `32 MB`). | 🟠 **NÊN PORT** (phụ thuộc `LITE-07`, 5 dòng). |
| **`LITE-09`** | `8e06213fd` | `StaleWhileRevalidateCacheStrategy.kt`, thêm `LruCacheMap.kt` (+ test) | (1) Chỉ xóa disk cache ảnh khi request revalidation thực sự mang header `If-None-Match` hoặc `If-Modified-Since` (tránh tải lại vô ích mọi ảnh từ host không gửi ETag mỗi 10 phút). (2) Giới hạn `revalidatedAt` bằng `lruCacheMap(512)` thay vì `ConcurrentHashMap` phình vô hạn khi duyệt hàng nghìn poster. | **Chưa có** (`ConcurrentHashMap` không giới hạn + evict mọi 200). | 🟠 **NÊN PORT** (giảm băng thông + tránh leak RAM dài hạn). |
| **`LITE-10`** | `7219e09d9` | `WatchStateMutationStore.kt` | Giới hạn `MAX_PENDING_UPSERTS = 500` (giữ 500 mục mới nhất theo timestamp) để profile không đăng nhập cloud không phình DataStore vô hạn và không phải parse/serialize lại toàn bộ lịch sử mỗi lần xem xong 1 tập. | **Chưa có** (không giới hạn). | 🟠 **NÊN PORT** (15 dòng, an toàn tuyệt đối). |
| **`LITE-11`** | `a3111f77e` | `SubtitleCharsetDetector.kt` | Tối ưu `normalizeToUtf8()` (gọi trên **từng dòng thoại ASS Matroska**): nếu byte đã là UTF-8 hợp lệ và `repairDoubleEncodedUtf8IfNeeded` không sửa gì (`===`), trả lại thẳng `ByteArray` gốc thay vì cấp phát mảng mới liên tục. | **Chưa có** (luôn `decode().toByteArray(UTF_8)`). | 🟠 **NÊN PORT** (14 dòng, giảm GC pause khi xem anime ASS). |
| **`LITE-12`** | `a91073eb3` | `NetworkModule.kt` | Chỉ gắn `HttpLoggingInterceptor` khi `BuildConfig.DEBUG == true` (bản Release không đi qua thêm 1 tầng interceptor rỗng trên mọi request HTTP). | **Chưa có** (vẫn gắn interceptor với `Level.NONE` trên Release). | 🟠 **NÊN PORT** (6 dòng, 0 rủi ro). |

---

### Nhóm P2 — Tùy chọn UX, Chẩn đoán & Tối ưu vi mô (Optional)

| ID | Commit `lite/dev` | File tác động | Nội dung | Ghi chú khi cân nhắc cho `tet1` |
| :--- | :--- | :--- | :--- | :--- |
| **`LITE-13`** | `2afdcd05d` | Thêm `PosterPlaceholderPainter.kt`, `ContinueWatchingSection.kt`, `ContentCard.kt`, `GridContentCard.kt` | Viền thở nhẹ bằng Canvas (`breathing = true`) thay shimmer animation nặng khi poster đang tải. | `tet1` dùng nhiều Leanback native card nên chỉ ảnh hưởng các card Compose; đẹp & nhẹ nhưng không bắt buộc. |
| **`LITE-14`** | `307606122` | Thêm `MemoryDiagnostics.kt`, `NuvioApplication.kt` | Logger `NuvioMem` ghi PSS / Dalvik / Native / Graphics / Heap + `onTrimMemory` (throttle 2s, chỉ bật ở Debug build). | Rất hữu ích khi bạn muốn đo RAM thực tế của `NuvioTV-Fast` trên TV Box qua `adb logcat -s NuvioMem`. |
| **`LITE-15`** | `460a6d7c7` + `d491bd09e` + `9e126b55e` | `MetaDetailsScreen.kt`, `EpisodesSection.kt`, `CommentsSection.kt`, `HeroSection.kt` | `remember(playbackAvailability, meta, heroVideo)` cho `isPlayEnabled`; cache `TextStyle.copy(textDirection = ...)` ngoài recompose. | Một phần lớn recompose Details đã được upstream PR `#5343` xử lý trên `tet1`, phần còn lại là tối ưu nhỏ. |
| **`LITE-16`** | `414487e58` | Updater APK signature verification | Đọc chữ ký APK cập nhật đúng trên Android 9–10 (`GET_SIGNING_CERTIFICATES` fallback). | Cần kiểm tra đối chiếu với `CustomUpdater` riêng của `NuvioTV-Fast` trước khi quyết định. |
| **`LITE-17`** | `1debd9c14` + `a5138caa5` + `121929c7e` | `Subtitle` language aliases (PT/ES) & `Simkl` anime-movie ID cache | Bổ sung alias ngôn ngữ PT/ES và tránh giải mã lại anime-movie ID trên Simkl mỗi snapshot. | Nhỏ, ít tác động trực tiếp với người dùng VI nhưng an toàn nếu muốn gom luôn. |

---

### Nhóm SKIP — Không nên port sang `NuvioTV-Fast`

| Hạng mục trong `NuvioTV-Lite` | Lý do KHÔNG port |
| :--- | :--- |
| **Cắt JS Plugins, In-app Trailers, Android TV Launcher Channels, Sentry SDK (`sentrystub`), flavor `lite`** | Trái mục tiêu full-feature của `NuvioTV-Fast`; tăng phức tạp build flavor không cần thiết. |
| **Giới hạn trần buffer cứng 250 MB / cắt bớt catalog Home xuống 2 hàng / tắt `JankStats`?** | *(Lưu ý riêng: tắt `JankStats` ở Release build trong `MainActivity.kt` rất hợp lý — có thể gộp vào `LITE-12` nếu bạn thích, nhưng **không** nên hạ cứng buffer 250 MB hay cắt catalog trên máy RAM >= 3GB; chỉ áp dụng tự động qua `DeviceMemoryTier` cho máy <= 2GB nếu cần.)* |
| **Tắt Launch Animation mặc định (`LaunchAnimationPreference`)** | **ĐÃ THỰC HIỆN XONG** trên `tet1` ở lượt trước (qua `startupSplashEnabled = false` + `splashPrefs`). |
| **`c760295eb` (pagination `snapshotFlow` trong `StreamScreen.kt`)** | **ĐÃ CÓ SẴN** trên `tet1` nhờ đợt sync upstream PR `#5300` vừa hoàn tất. |
| **`scripts/adb-optimize.sh`** | **ĐÃ CÓ SẴN** trong repo `NuvioTV-Fast`. |
| **Catalog in-memory cache 5 phút (`CatalogRepositoryImpl.kt`)** | `NuvioTV-Fast` đã có `CatalogDiskStore` và hệ thống cache riêng; thêm thêm 1 tầng RAM cache cần kiểm tra tránh stale data khi đổi profile. |

---

## 3. Điểm cần bạn chốt trước khi triển khai (Socratic Gate)

> [!NOTE]
> Bạn muốn áp dụng gói nào cho nhánh `tet1`?
> 1. **Gói Gọn & An toàn cao nhất (Khuyến nghị — P0 + P1 không đổi UI)**: Port trọn **P0 (`LITE-01..05`) + P1 (`LITE-06..12`)** + tắt `JankStats` ở bản Release. *(Toàn bộ tập trung vào bảo mật, tốc độ tìm stream/Debrid, zero-allocation ASS, chống treo addon & chống tràn RAM trên box 2GB; 0 thay đổi giao diện người dùng.)*
> 2. **Gói Chỉ vá lỗi & bảo mật (P0 Only)**: Chỉ port 5 mục `LITE-01..05`.
> 3. **Gói Mở rộng (P0 + P1 + chọn lọc P2)**: Thêm `MemoryDiagnostics` (chỉ bật Debug) và/hoặc `PosterPlaceholderPainter` + kiểm tra `CustomUpdater` Android 9/10.

---

## 4. Chuỗi phụ thuộc & Phân rã Giai đoạn (Phase-by-Phase Breakdown)

```text
Phase 1 [PORT-01]: Nền tảng bộ nhớ (DeviceMemoryTier.kt + LruCacheMap.kt + Unit Tests)
   ├── Phase 2 [PORT-02]: Vá bảo mật & Player/Subtitles (LITE-01, LITE-03, LITE-08, LITE-11)
   ├── Phase 3 [PORT-03]: Addon, Stream & Debrid song song (LITE-02, LITE-06, LITE-07 concurrency, LITE-12)
   └── Phase 4 [PORT-04]: Image SWR, Sync Queue, Trakt & CW Artwork (LITE-04, LITE-05, LITE-09, LITE-10)
          └── Phase 5 [PORT-05]: Verification (Build Playstore + Full Debug, Unit Tests mới & cũ, Diff Budget Gate)
```

### Bảng phân công nhiệm vụ chi tiết (Task Distribution)

| Task ID | Nhóm | Mục gồm | Phạm vi file |
| :--- | :--- | :--- | :--- |
| **`PORT-01`** | Core Memory | `LITE-07` (core), `LITE-09` (util) | Thêm `DeviceMemoryTier.kt`, `LruCacheMap.kt`, `DeviceMemoryTierTest.kt`, `LruCacheMapTest.kt`; gọi `DeviceMemoryTier.init(this)` trong `NuvioApplication.kt`. |
| **`PORT-02`** | Player & Security | `LITE-01`, `LITE-03`, `LITE-08`, `LITE-11` | `PlayerRuntimeControllerSubtitleTiming.kt`, `ParallelRangeDataSource.kt`, `NuvioMp4Extractor.kt`, `SubtitleCharsetDetector.kt`. |
| **`PORT-03`** | Addon & Stream | `LITE-02`, `LITE-06`, `LITE-07` (fetch cap), `LITE-12` | `AddonRepositoryImpl.kt`, `StreamRepositoryImpl.kt`, `LocalDebridAvailabilityService.kt`, `NetworkModule.kt`. |
| **`PORT-04`** | Sync, Cache & UI | `LITE-04`, `LITE-05`, `LITE-09`, `LITE-10` | `ContinueWatchingSection.kt`, `TraktProgressService.kt`, `StaleWhileRevalidateCacheStrategy.kt`, `WatchStateMutationStore.kt`. |
| **`PORT-05`** | QA & Gate | Verification | Compile `PlaystoreDebug` + `FullDebug`, chạy unit tests (gồm test mới `DeviceMemoryTierTest`, `LruCacheMapTest`, `AddonManifestPlaceholderTest`, `StreamRepositoryPluginIsolationTest`, `TraktProgressService*`), chạy `check-upstream-diff-budget.ps1`. |

---

## 5. Kế hoạch Kiểm chứng (Verification Plan)

1. **Biên dịch đa flavor** *(tuần tự để không tràn heap Kotlin daemon, không build `FullRelease`)*:
   ```powershell
   ./gradlew.bat :app:assembleFullDebug --console=plain
   ./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain
   ```
2. **Unit Tests mục tiêu**:
   ```powershell
   ./gradlew.bat :app:testFullDebugUnitTest `
     --tests "com.nuvio.tv.core.device.DeviceMemoryTierTest" `
     --tests "com.nuvio.tv.core.util.LruCacheMapTest" `
     --tests "com.nuvio.tv.data.repository.AddonManifestPlaceholderTest" `
     --tests "com.nuvio.tv.data.repository.StreamRepositoryPluginIsolationTest" `
     --tests "com.nuvio.tv.core.player.SubtitleCharsetDetectorTest" `
     --console=plain
   ```
3. **Diff Budget Gate**:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1
   ```
   *(Lưu ý: không đụng `app/build.gradle.kts`, `PlayerSettingsDataStore.kt`, `ModernHomeRows*.kt`, hay non-VI `strings.xml` nên **0 tăng hotspot diff budget**!)*
4. **Kiểm tra thủ công trên Android TV**:
   - Thêm 1 URL addon không tồn tại / timeout → tìm stream phim → xác nhận các addon khác vẫn trả kết quả tức thì không bị kẹt 30s.
   - Mở phim có nhiều nguồn Debrid → xác nhận badge cached hiện nhanh & song song theo từng nhóm nguồn.
   - Mở phim ASS Matroska / MP4 lớn trên TV Box 2 GB RAM → xác nhận mượt, không crash LMK.

---

## 6. Cảnh báo rủi ro & Phòng ngừa

> [!WARNING]
> 1. **`StreamRepositoryImpl.kt` (`LITE-06` & `LITE-07`)**: `NuvioTV-Fast` có thêm luồng TorrServer và custom plugin isolation trong `StreamRepositoryImpl.kt`. Khi port `sendAnnotated` + `Semaphore(DeviceMemoryTier.streamFetchConcurrency)`, tuyệt đối không làm gãy luồng TorrServer và phải giữ `scraper.logo` mới nhận từ PR `#5268`.
> 2. **`NuvioApplication.kt` (`LITE-07`)**: Phải gọi `DeviceMemoryTier.init(this)` **trước `super.onCreate()`** (trước khi Hilt khởi tạo các singleton), đồng thời không làm thay đổi `FastImageLoaderFactory` hay `ArcDNS` của fork.
> 3. **`AddonRepositoryImpl.kt` (`LITE-02`)**: Đảm bảo placeholder addon vẫn hiển thị được trong `AddonManagerScreen` để người dùng có thể xóa addon chết, và `manifestCacheLoaded` không gây deadlock khi đổi profile.

> [!IMPORTANT]
> Trong lượt `/plan` này **chưa có bất kỳ thay đổi mã nguồn nào được thực hiện** (chỉ đọc và phân tích `lite/dev` đối chiếu với `tet1`). Chờ bạn chốt gói mong muốn ở Mục 3 (**Gói 1 — P0 + P1** được khuyến nghị) để tiến hành triển khai từng Phase.
