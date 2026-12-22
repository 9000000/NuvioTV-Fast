# PLAN: Kiểm thử toàn diện độ mượt giao diện (UI Smoothness) & hiệu năng qua ADB

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh hiện tại**: `tet2` (`58adaa37f`, working tree sạch)  
> **Trả lời ngắn gọn**: **Có — mình có thể trực tiếp test qua ADB cho bạn** (tự động điều khiển D-pad, đo FPS/Jank, Cold Start, RAM/leak, CPU, đọc `JankStats`, chụp ảnh màn hình đối chiếu và xuất báo cáo chỉ rõ màn hình/thao tác nào gây giật).  
> **Trạng thái công cụ trên máy hiện tại**:
> - `adb.exe`: **Đã cài sẵn** tại `C:\Users\NongTuan\AppData\Local\Android\Sdk\platform-tools\adb.exe` (version `37.0.3`), hiện **chưa có trong `PATH`** và **chưa có thiết bị kết nối**.
> - Module benchmark sẵn có: `:baselineprofile` ([NuvioFrameMetricsBenchmark.kt](file:///f:/MyGithub/NuvioTV-Fast/baselineprofile/src/main/java/com/nuvio/tv/baselineprofile/NuvioFrameMetricsBenchmark.kt), [NuvioStartupBenchmark.kt](file:///f:/MyGithub/NuvioTV-Fast/baselineprofile/src/main/java/com/nuvio/tv/baselineprofile/NuvioStartupBenchmark.kt), [scripts/perf_baseline.sh](file:///f:/MyGithub/NuvioTV-Fast/scripts/perf_baseline.sh), [scripts/adb-optimize.sh](file:///f:/MyGithub/NuvioTV-Fast/scripts/adb-optimize.sh)).
> - Telemetry tích hợp sẵn trong app: `JankStats` trong [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1523-L1532) (chạy khi `BuildConfig.IS_DEBUG_BUILD == true`, gồm cả **`fullDebug`** lẫn **`fullBenchmark`**) và [RecompositionHighlighter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/util/RecompositionHighlighter.kt).

---

## 1. Mục tiêu

1. Thiết lập quy trình **đo định lượng đầy đủ 6 trụ cột hiệu năng Android TV** trực tiếp trên thiết bị thật (hoặc emulator) qua ADB — không đánh giá cảm tính.
2. Xác định chính xác **màn hình, thao tác D-pad hoặc thành phần nào** gây rớt frame (jank > 16.67 ms ở 60 Hz), khựng khung hình, giật khi cuộn, tăng RAM không giải phóng (memory leak) hoặc ANR.
3. Tạo **bảng baseline chuẩn trên cùng một thiết bị** để so sánh trước/sau mỗi lần tối ưu code hoặc đồng bộ `upstream/dev`.

---

## 2. Phân biệt biến thể APK & Package ID trước khi đo

| Build Variant | Package ID (nhánh `tet2`) | R8 / Minified | `JankStats` (`IS_DEBUG_BUILD`) | Nên dùng để test gì? |
| :--- | :--- | :---: | :---: | :--- |
| **`fullRelease`** | `com.nuvio.tv.fast` | ✅ Có | ❌ Tắt | **Đo trải nghiệm người dùng thật** (Cold Start, `gfxinfo framestats`, RAM, CPU, Player). |
| **`fullBenchmark`** | `com.nuvio.tv.fast.debug` | ✅ Có | ✅ Bật | **Chuẩn vàng để soi Jank**: chạy mượt gần hệt Release nhưng vẫn xuất log `JankStats` + chạy được Macrobenchmark `:baselineprofile`. |
| **`fullDebug`** | `com.nuvio.tv.debug` | ❌ Không | ✅ Bật | **KHÔNG dùng kết luận FPS/Cold Start** (chậm hơn Release 2–3×). Chỉ dùng debug chức năng và soi `RecompositionHighlighter` / stack trace. |
| **`playstoreRelease`** | `com.nuvio.app` | ✅ Có | ❌ Tắt | Kiểm tra đối chiếu nếu phát hành kênh Playstore. |

> [!IMPORTANT]
> **Nguyên tắc vàng khi đo hiệu năng Android TV**:
> - Luôn kiểm tra trạng thái **ART dexopt** (`adb shell dumpsys package dexopt`) trước khi đo Cold Start: APK sideload mới cài thường ở chế độ `verify` (chưa AOT), chậm hơn 2–3×. Chạy `cmd package compile -m speed-profile -f <pkg>` (hoặc `scripts/adb-optimize.sh <pkg>`) để đo công bằng như bản cài từ Play Store.
> - **Chỉ so sánh trước/sau trên cùng 1 thiết bị** (cùng độ phân giải 1080p/4K, cùng tần số quét 60 Hz/50 Hz, cùng bản build `release` hoặc `benchmark`).
> - Không kết luận app giật từ bản `fullDebug` (Compose + ART không tối ưu trên bản debug sẽ luôn rớt frame nhiều hơn bản release).

> [!WARNING]
> **Lưu ý cấu hình sẵn có trong `:baselineprofile`**:
> - Trong [NuvioUi.kt](file:///f:/MyGithub/NuvioTV-Fast/baselineprofile/src/main/java/com/nuvio/tv/baselineprofile/NuvioUi.kt#L67-L70), hằng mặc định vẫn ghi `com.nuvio.tv` / `com.nuvio.tv.debug`, trong khi nhánh `tet2` build `fullRelease` là `com.nuvio.tv.fast` và `fullBenchmark` là `com.nuvio.tv.fast.debug`. Khi chạy Macrobenchmark cần truyền rõ `-Pandroid.testInstrumentationRunnerArguments.androidx.benchmark.targetPackageName=<pkg>` (hoặc dựa vào fallback `pm list packages com.nuvio`).
> - Macrobenchmark `NuvioJourneys` tìm text **tiếng Anh**; app sẽ tạm đổi locale về `en-US` trong lúc đo rồi khôi phục lại.

---

## 3. Sáu trụ cột kiểm thử & Ngưỡng đạt chuẩn (60 Hz TV)

| Trụ cột | Chỉ số đo qua ADB | Ngưỡng Tốt | Cảnh báo / Cần sửa |
| :--- | :--- | :--- | :--- |
| **1. Khởi động (Startup)** | `am start -W` (`TotalTime`, median 5 lần), `timeToInitialDisplayMs` | Cold start `< 1200 ms` (Warm `< 400 ms`) | Cold start `> 2000 ms` hoặc chớp màn đen |
| **2. Độ mượt Frame (Jank / FPS)** | `dumpsys gfxinfo <pkg> framestats` (`Janky frames %`, `P50 / P90 / P95 / P99`) + `JankStats` | `Janky < 5%`, `P50 < 8 ms`, `P95 < 16.6 ms` | `Janky > 10%` hoặc `P95 > 24 ms` / `P99 > 33 ms` |
| **3. Phân loại nguyên nhân Jank** | `Missed Vsync`, `High input latency`, `Slow UI thread`, `Slow bitmap uploads`, `Slow issue draw commands` | Tỷ lệ thấp, không dồn 1 cột | `Slow UI thread` → chặn main thread/recompose; `Slow bitmap uploads` → ảnh quá lớn; `Slow draw` → blur/offscreen layer |
| **4. Ổn định D-pad & Cuộn nhanh** | Kịch bản nhấn giữ/lặp `KEYCODE_DPAD_*` + `KEYCODE_BACK`, đếm `Choreographer` skipped frames & ANR | 0 ANR, 0 freeze, focus không nhảy sai | `Skipped > 10 frames` hoặc mất focus / ANR |
| **5. Bộ nhớ RAM & Memory Leak** | `dumpsys meminfo <pkg>` (`Total PSS`, `Java Heap`, `Native Heap`, `Graphics`, `Views`, `Activities`) trước & sau 5–10 vòng mở/đóng màn | PSS ổn định sau GC, `Activities <= 2`, chênh lệch sau lặp `< 15%` | PSS/Native/Graphics tăng tuyến tính qua từng vòng → leak |
| **6. CPU, Nhiệt & Video Player** | `top -b -n 1`, `dumpsys media.player` / `SurfaceFlinger --latency`, UI overlay khi phát video (Controls / Phụ đề / TTS / Live TV) | UI overlay mượt, không drop frame video, CPU idle thấp | Giật khi kéo thanh tua / bật phụ đề libass / AutoSync chạy nền |

---

## 4. Chuỗi phụ thuộc & Lộ trình thực thi (Phase-by-Phase)

```text
Phase 1 [PERF-01]: Kết nối ADB & Khảo sát thiết bị (model, RAM, Android API, refresh rate, dexopt, package)
   ├── Phase 2 [PERF-02]: Đo Cold Start & Warm Start (5 lần lấy median, trước/sau speed-profile nếu mới cài)
   ├── Phase 3 [PERF-03]: Bộ kịch bản D-pad tự động + thu thập gfxinfo framestats & JankStats theo từng màn
   │      ├── Home (Modern / Leanback rows + Hero + cuộn dọc/ngang nhanh)
   │      ├── Sidebar (Mở/đóng nhanh + chuyển tab)
   │      ├── Discover & Library (Cuộn lưới + đổi bộ lọc/sort + mở/back)
   │      ├── Details (Mở phim/series + đổi Season + cuộn ngang Episodes/Cast/MoreLikeThis)
   │      ├── Search (Gõ phím + cuộn kết quả)
   │      └── Player (Hiện/ẩn controls + thanh tua + bảng Audio/Subtitles/TTS + Back về Details)
   ├── Phase 4 [PERF-04]: Stress test RAM / Memory Leak (lặp mở-đóng Home → Details → Player 5–10 vòng) + CPU/Logcat ANR
   ├── Phase 5 [PERF-05]: (Tùy chọn) Macrobenchmark :baselineprofile trên bản fullBenchmark + đối chiếu Profile vs None
   └── Phase 6 [PERF-06]: Phân tích bottleneck, chụp screenshot điểm nghẽn & xuất Báo cáo tổng hợp kèm đề xuất tối ưu
```

---

## 5. Bảng phân công nhiệm vụ (Surgical Task Distribution)

| Task ID | Phụ trách | Thao tác thực hiện qua ADB | Đầu ra (Evidence) |
| :--- | :--- | :--- | :--- |
| **`PERF-01`** | Device Scout | `adb devices -l`, `getprop ro.product.model`, `ro.build.version.release`, `ro.build.version.sdk`, `MemTotal`, `wm size`, `wm density`, `dumpsys display` (refresh rate), `pm list packages com.nuvio`, `dumpsys package dexopt`. | Bảng thông số thiết bị + xác nhận đúng package (`com.nuvio.tv.fast` / `.debug`). |
| **`PERF-02`** | Startup Tester | `am force-stop` + `am start -W` lặp **5 lần** (bỏ lần đầu nhiễu hoặc báo cả 5 giá trị + **median**) cho Cold Start và `input keyevent HOME` + mở lại cho Warm Start. | Bảng min / median / max (`TotalTime`, `WaitTime`) + trạng thái `dexopt`. |
| **`PERF-03`** | UI Jank Runner | Trước **mỗi** màn: `dumpsys gfxinfo <pkg> reset` + xóa logcat ring; chạy chuỗi D-pad tự động (`input keyevent`) đúng nhịp; thu `dumpsys gfxinfo <pkg> framestats`, `logcat -d -s JankStats Choreographer`, và chụp `screencap` xác nhận đang đúng màn. | Bảng FPS/Jank (`Total frames`, `Janky %`, `P50/P90/P95/P99`, 5 bộ đếm nguyên nhân jank) cho **từng màn hình riêng biệt**. |
| **`PERF-04`** | Memory & Stability | Chụp `dumpsys meminfo <pkg>` baseline (Home) → lặp 5–10 vòng Home → Details → Back (và Player → Back nếu có nguồn phát) → `am send-trim-memory <pkg> RUNNING_LOW` hoặc chờ GC → chụp lại `meminfo`, `top`, và quét `logcat` tìm `ANR`, `FATAL`, `OutOfMemory`, `StrictMode`, `Skipped`. | Biểu đồ/bảng tăng giảm PSS / Java / Native / Graphics / Views / Activities + danh sách lỗi/ANR nếu có. |
| **`PERF-05`** | Macrobenchmark *(Tùy chọn)* | Khi user muốn số liệu Trace chuẩn Google (Perfetto/Macrobenchmark): build/chạy `:baselineprofile:connectedBenchmarkReleaseAndroidTest` (cần xác nhận build `fullBenchmark` và không ảnh hưởng dữ liệu cá nhân vì test có thể thao tác UI). | `baselineprofile/build/outputs/perf-metrics.md` (cặp `WithBaselineProfile` vs `WithoutCompilation`). |
| **`PERF-06`** | Perf Analyst | Tổng hợp số liệu vào báo cáo markdown tiếng Việt: xếp hạng Top màn hình/thao tác giật nhất, chỉ ra nguyên nhân gốc (CPU/UI thread, bitmap, blur/layer, recomposition, GC, RAM), và đề xuất kế hoạch sửa ưu tiên P0/P1/P2. | File báo cáo `REPORT-perf-benchmark-<device>-<date>.md` (lưu cục bộ hoặc trong artifact). |

---

## 6. Kế hoạch Kiểm chứng & Điều kiện An toàn

### Bạn cần chuẩn bị gì để mình bắt đầu test?
1. **Kết nối thiết bị ADB** (1 trong 2 cách):
   - **Qua USB**: cắm cáp → bật *Gỡ lỗi USB (USB Debugging)* → bấm *Cho phép / Always allow* trên màn TV.
   - **Qua Wi-Fi/LAN**: bật *ADB / Network Debugging* trên TV → gửi cho mình **`<IP>:<port>`** (thường là `192.168.x.x:5555`) để mình chạy `adb connect`.
2. **Xác nhận thông tin test**:
   - Đang muốn test **bản nào đang cài sẵn** (`com.nuvio.tv.fast` / `com.nuvio.tv.debug` / `com.nuvio.app`) hay muốn mình build mới bản `fullBenchmark` để có cả `JankStats`?
   - Có **dữ liệu đăng nhập / addon sẵn** trên TV để test cả Details, Episodes, Stream Picker, Player (Live TV / phim / phụ đề) không?
   - Có cho phép chạy **Macrobenchmark tự động** (nếu muốn thêm `PERF-05`), hay chỉ đo không xâm lấn qua `adb dumpsys` (an toàn 100%, không xóa/sửa dữ liệu app)?

### Lưu ý an toàn & giới hạn khi test qua ADB
> [!WARNING]
> - **Không dùng `pm clear` hoặc `uninstall`** nếu bạn muốn giữ nguyên tài khoản/addon/cài đặt trên TV. Kịch bản mặc định (`PERF-01` → `PERF-04`) **chỉ đọc telemetry và gửi phím D-pad điều hướng**, hoàn toàn không xóa dữ liệu app.
> - **Đánh thức & mở khóa TV** trước khi test (màn hình tắt/sleep sẽ làm `gfxinfo` và `input keyevent` không phản ánh đúng thực tế).
> - **Bảo vệ thông tin nhạy cảm**: Khi trích xuất logcat/screenshot để đưa vào báo cáo, tránh ghi lại API key, token, URL stream cá nhân hoặc thông tin tài khoản.
> - **Môi trường PowerShell trên Windows**: Lệnh `adb` sẽ gọi qua `& "C:\Users\NongTuan\AppData\Local\Android\Sdk\platform-tools\adb.exe"` (hoặc gán biến `$ADB`). Output thô tạm thời (logcat, framestats, screenshot) sẽ lưu trong thư mục scratch của hội thoại để **không làm bẩn git working tree**.

### Khác biệt giữa đo trên Máy thật vs Emulator
- **TV Box / Android TV thật (khuyến nghị số 1)**: Phản ánh chính xác chip đồ họa (Mali/PowerVR/Adreno), eMMC, giải mã phần cứng MediaCodec và trần RAM thực tế (1.5–4 GB).
- **Emulator**: Vẫn test được luồng D-pad, rò rỉ RAM, số lượng recomposition và so sánh trước/sau tương đối, nhưng thời gian render khung hình 4K bị chi phối bởi GPU máy tính nên không thay thế hoàn toàn số liệu TV thật.

---

## 7. Tài liệu kỹ thuật tham khảo trong repo
- [scripts/perf_baseline.sh](file:///f:/MyGithub/NuvioTV-Fast/scripts/perf_baseline.sh) — Runner chạy Macrobenchmark + trích bảng metrics.
- [scripts/adb-optimize.sh](file:///f:/MyGithub/NuvioTV-Fast/scripts/adb-optimize.sh) — Ép `speed-profile` ART AOT và đo median Cold Start trước/sau.
- [baselineprofile/README.md](file:///f:/MyGithub/NuvioTV-Fast/baselineprofile/README.md) — Hướng dẫn chi tiết đọc bảng Macrobenchmark & baseline profile.
- [RecompositionHighlighter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/util/RecompositionHighlighter.kt) — Tô viền xanh/vàng/đỏ phát hiện vùng Compose recompose quá nhiều.
