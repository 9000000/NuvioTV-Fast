# PLAN: Kiểm Thử Toàn Diện Hiệu Năng & UI trên Thiết Bị `192.168.7.139`

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh & phiên bản đích**: `tet1` (`b4a82571f`, `versionName = "1.9.16"`, `versionCode = 1250`)  
> **Thiết bị mục tiêu**: `192.168.7.139:5555`  
> **Trạng thái**: Sẵn sàng thực thi — **chỉ chờ cấp quyền ADB trên màn hình thiết bị**

---

## 1. Kết quả Khảo sát Thực tế (Phase 1 Discovery)

### A. Trạng thái kết nối `192.168.7.139:5555`
- Thiết bị **đang online và phản hồi cổng ADB `5555`**, nhưng trạng thái hiện tại là:
  `192.168.7.139:5555     unauthorized`
- **Cần thao tác tay 1 bước**: Mở màn hình thiết bị `192.168.7.139`, tích **"Luôn cho phép từ máy tính này" (Always allow from this computer)** và bấm **Cho phép (Allow)** trên hộp thoại *Allow USB/Network debugging*.

### B. Trạng thái công cụ & APK cục bộ
- **`box-adb.exe`**: **Đã cài sẵn** tại `C:\Users\NongTuan\AppData\Local\Android\Sdk\platform-tools\adb.exe` + `C:\Users\NongTuan\AppData\Local\Programs\box-adb\box-adb.exe` (không cần cài lại).
- **Bản build `fullRelease` mới nhất (`1.9.16`, bao gồm toàn bộ tối ưu hiệu năng + `SkiaFocusBloomPainter` + giữ nguyên Live TV)**: đã build sẵn lúc **13:15** tại `app/build/outputs/apk/full/release/`:
  - `NuvioTV-1.9.16-arm64-v8a.apk` (`74.96 MB`)
  - `NuvioTV-1.9.16-armeabi-v7a.apk` (`71.98 MB`)
  - `NuvioTV-1.9.16-x86.apk` (`78.17 MB`)
  - `NuvioTV-1.9.16-x86_64.apk` (`78.19 MB`)
  - `NuvioTV-1.9.16-universal.apk` (`206.63 MB`)
- **Các commit mới nhất đã nằm trong `1.9.16`**:
  - `ebb685a14` — Cold start, stream picker coalescing, home scroll prefetch, `DeviceMemoryTier`
  - `1add1d62b` — Đồng bộ `StartupSyncService` & lazy `ExternalPlaybackTracker`
  - `c4928df5f` — `CatalogRepositoryImpl.getCatalog()` chạy `.flowOn(ioDispatcher)`, giới hạn image cache/parallelism trên máy `<= 2560 MB`, sửa `ParentalGuideApi` & `EpgDatabase` `CursorWindow`
  - `6bba77a45` + `691081c1e` + `0e4c877fd` — Hợp nhất `SkiaFocusBloomPainter` (hào quang 2 lớp tỏa đều ngoài + trong giống hệt màn Home), khôi phục nguyên trạng `LiveTvGuidePanels.kt`
  - `b4a82571f` — Bump `versionCode = 1250`, `versionName = "1.9.16"`

---

## 2. Mục tiêu Kiểm thử (Clear Goals)

1. **Khảo sát phần cứng & phân tầng bộ nhớ** trên `192.168.7.139` (ABI, RAM tổng, `low_ram`, Android SDK, HWUI renderer, độ phân giải/tần số quét, dung lượng `/data`, trạng thái `DeviceMemoryTier`).
2. **Đo đầy đủ hiệu năng thực tế** (so sánh trực tiếp với baseline Mi Box 4 `192.168.7.142`):
   - **Cold Start & Warm Start** (`am start -W`, median 5 lần sau `speed-profile`).
   - **Độ mượt cuộn & chuyển cảnh (`gfxinfo framestats`)** trên **8 màn hình**: Home, Sidebar, Discover, Library, Calendar, Detail (Episodes/Cast/Similar), Stream Picker, và Live TV.
   - **Kiểm chứng luồng nền & GC**: xác nhận `CatalogRepository` **0% trên Main Thread**, thống kê `NativeAlloc GC` / `Background GC`, `TOTAL PSS`, `Native Heap`, `Dalvik Heap`.
   - **Ổn định & Logcat**: `0` Crash / `0` ANR / `0` OOM / `0` `CursorWindow: Window is full` / `0` `JsonDataException` / `0` `FocusRelatedWarning`.
3. **Kiểm chứng toàn diện UI & Viền sáng (`SkiaFocusBloomPainter`)** bằng ảnh chụp thực tế (`screencap`):
   - Xác nhận hào quang **tỏa mềm đều cả ra ngoài lẫn vào trong mép poster** giống hệt Home trên: **Home (Catalog + Continue Watching)**, **Thư viện (Library)**, **Khám phá (Discover)**, **Lịch chiếu (Calendar)**, **Chi tiết phim (Detail: Episodes/Cast/Similar)**, và **Search**.
   - Xác nhận **Live TV giữ nguyên 100% viền cũ** (`drawCore = true`, không bị thay đổi).
   - Xác nhận không bị cắt cụt glow ở mép trái/phải/trên/dưới (`clipToPadding`/`zIndex`), không mất focus D-pad, không vỡ layout tiếng Việt.
4. **Xuất báo cáo đầy đủ** `REPORT-tet1-perf-<device>-2026-12-22.md` kèm ảnh đối chiếu (lưu ảnh/log tạm ngoài repo trong thư mục `scratch/`).

---

## 3. Rủi ro & Biện pháp Bảo vệ

> [!WARNING]
> **Bảo toàn dữ liệu người dùng trên `192.168.7.139`**:
> - **TUYỆT ĐỐI KHÔNG** chạy `pm clear` hoặc `adb uninstall com.nuvio.tv.fast`.
> - Nếu thiết bị đã cài sẵn bản cũ, chỉ nâng cấp tại chỗ bằng `adb install -r` với đúng APK theo ABI phần cứng (`arm64-v8a` hoặc `armeabi-v7a`).
> - Nếu chữ ký APK khác bản đang cài (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), **dừng ngay và báo user** trước khi làm gì tiếp.

> [!IMPORTANT]
> **Đảm bảo số liệu đo không bị nhiễu**:
> - Chạy `cmd package compile -m speed-profile -f com.nuvio.tv.fast` sau khi cài đè trước khi đo Cold Start & FPS.
> - **Không bật `box-mirror`** trong suốt quá trình đo `gfxinfo` / `meminfo` / `logcat`.
> - `box-adb` sẽ dùng agent ARM64 nếu thiết bị là `arm64-v8a` (rất nhanh) hoặc tự fallback ADB chuẩn nếu là `armeabi-v7a`.

---

## 4. Chuỗi Phụ thuộc & Lộ trình Thực thi (Phase-by-Phase)

```text
Phase 1 [DEV-01]: Xác thực ADB 192.168.7.139:5555 + thu thập thông số phần cứng & trạng thái app hiện tại
   └── Phase 2 [DEV-02]: Chọn đúng APK theo ABI → adb install -r (nếu được phép) → speed-profile dexopt
          ├── Phase 3 [DEV-03]: Benchmark Cold Start (5 lần median) & Warm Start + kiểm tra StartupSyncService 1 vòng duy nhất
          ├── Phase 4 [DEV-04]: Audit Hiệu năng 8 màn hình (gfxinfo framestats + CatalogRepository thread check + GC + logcat)
          │      ├── 4.1 Home (cuộn dọc 10 hàng xuống + 5 hàng lên + cuộn ngang + Hero/CW)
          │      ├── 4.2 Sidebar (mở/đóng/chuyển tab)
          │      ├── 4.3 Library (cuộn lưới poster + vào/ra)
          │      ├── 4.4 Discover (cuộn lưới + đổi filter)
          │      ├── 4.5 Calendar (chuyển ô ngày + đổi Tháng/Danh sách)
          │      ├── 4.6 Search (tìm kiếm + cuộn kết quả)
          │      ├── 4.7 Detail & Stream Picker (mở chi tiết, cuộn Episodes/Cast, mở Stream Picker)
          │      └── 4.8 Live TV (mở guide, kiểm tra EPG & 0 CursorWindow overflow)
          ├── Phase 5 [DEV-05]: Audit UI & Viền sáng bằng screencap trên tất cả 8 màn hình
          │      ├── Đối chiếu bloom tỏa đều ngoài + trong: Home vs Library vs Discover vs Calendar vs Detail
          │      ├── Kiểm tra Live TV giữ nguyên viền cũ
          │      └── Kiểm tra các chế độ PosterBorderStyle (nếu user cho phép đổi tạm và trả lại mặc định)
          ├── Phase 6 [DEV-06]: Stress Test RAM & độ ổn định (5 vòng Home → Detail → Stream Picker → Back + meminfo trước/sau)
          └── Phase 7 [DEV-07]: Tổng hợp REPORT-tet1-perf-<device>-2026-12-22.md & đề xuất tối ưu nếu có
```

---

## 5. Bảng Phân công Nhiệm vụ (Surgical Task List)

| Task ID | Hạng mục | Hành động cụ thể | Tiêu chí Hoàn thành |
| :--- | :--- | :--- | :--- |
| **`DEV-01`** | Device Scout | Chờ user bấm Allow → đọc `ro.product.model`, `abi`, `MemTotal`, `low_ram`, `SDK`, `wm size`, `hz`, `hwui`, `df -h /data`, danh sách package `nuvio` & version hiện tại. | Xác định đúng ABI APK & phân tầng `DeviceMemoryTier`. |
| **`DEV-02`** | Deploy & Dexopt | `adb install -r NuvioTV-1.9.16-<abi>.apk` (bảo toàn 100% data) → `cmd package compile -m speed-profile -f com.nuvio.tv.fast`. | `Success`, `status=speed-profile`, đúng `versionName=1.9.16`. |
| **`DEV-03`** | Startup Bench | `am force-stop` + `am start -W` × 5 (Cold Start), HOME + relaunch × 3 (Warm Start); đọc log `Fully drawn` & `StartupSyncService`. | Có bảng `min / median / max` + xác nhận không double-pull. |
| **`DEV-04`** | Perf 8 Màn hình | Lần lượt reset `gfxinfo` + clear `logcat` → điều hướng D-pad → dump `gfxinfo framestats` + `logcat` + `meminfo` cho cả 8 màn. | Bảng `Total frames`, `Janky %`, `P50/P90/P95/P99`, `GC count`, `CatalogRepo` thread split. |
| **`DEV-05`** | UI & Bloom Audit | Chụp `screencap` (pull → đọc ảnh kiểm tra mắt → lưu ở `scratch/`) cho Home, CW, Library, Discover, Calendar, Search, Detail, Stream Picker, Live TV. | Đánh giá rõ từng màn: glow ngoài+trong, bo góc, clip, focus D-pad, tiếng Việt, Live TV nguyên trạng. |
| **`DEV-06`** | RAM & Stress Test | Đo `meminfo` baseline → lặp 5 vòng Home → Detail → Stream Picker → Back → đo `meminfo` sau + quét logcat (`FATAL`/`ANR`/`OOM`/`JsonDataException`/`CursorWindow`/`FocusRelatedWarning`). | Delta `TOTAL PSS < 15%`, `Activities <= 2`, `0` lỗi nghiêm trọng. |
| **`DEV-07`** | Final Report | Ghi báo cáo so sánh trực tiếp thiết bị `192.168.7.139` với Mi Box 4 (`192.168.7.142`) + đề xuất sửa nếu phát hiện điểm yếu riêng của thiết bị mới. | File `REPORT-tet1-perf-<device>-2026-12-22.md`. |

---

## 6. Ngưỡng Đánh giá Chuẩn (60 Hz Android TV)

| Chỉ số | Rất tốt | Chấp nhận | Cần tối ưu |
| :--- | :--- | :--- | :--- |
| **Cold Start (`ThisTime`)** | `< 1,500 ms` | `1,500 – 3,500 ms` | `> 3,500 ms` |
| **Frame P50 / P90 / P95** | `P50 ≤ 12 ms`, `P95 ≤ 16.6 ms` | `P50 ≤ 16.6 ms`, `P95 ≤ 32 ms` | `P50 > 16.6 ms` |
| **Janky frames %** | `< 5%` | `5% – 15%` | `> 15%` |
| **`CatalogRepository` trên Main Thread** | **`0`** | — | `> 0` |
| **`CursorWindow` / `JsonDataException` / `FATAL` / `ANR`** | **`0`** | — | `> 0` |
| **Tăng `TOTAL PSS` sau 5 vòng Stress** | `< 10%` | `10% – 15%` | `> 15%` |
| **Viền sáng (`SkiaFocusBloomPainter`)** | Tỏa đều cả ngoài + trong giống Home; Live TV nguyên bản | — | Bị cắt mép, mất lớp trong hoặc sai màu |

---

## 7. Cần bạn xác nhận để bắt đầu ngay

1. **Cấp quyền ADB**: Bạn bấm **"Cho phép (Allow)"** hộp thoại debugging trên màn hình `192.168.7.139` nhé.
2. **Cài đặt APK**: Bạn muốn **cài đè ngay bản `NuvioTV-1.9.16` mới build (`adb install -r`, giữ nguyên dữ liệu)** rồi test full luôn, hay muốn đo baseline bản đang có sẵn trên `192.168.7.139` trước?
3. **Kiểm tra `PosterBorderStyle`**: Có muốn test chụp nhanh cả 2–3 kiểu viền (ví dụ `THEME`, `POSTER_COLOR`, `RAINBOW`) rồi **trả lại đúng kiểu ban đầu của bạn** không, hay giữ nguyên kiểu hiện tại trên box?
