# PLAN: Kiểm thử độ mượt UI & hiệu năng nhánh `tet1` bằng `box-adb`

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh đích cần test**: `tet1` (`2923aca4f`, `versionCode = 1249`, `versionName = "1.9.15"`, working tree sạch)  
> **Công cụ**: `f:\MyGithub\box-adb` (`v0.2.0`, Rust edition 2024, 30 MCP tools) kết hợp ADB Platform Tools  
> **Trả lời ngắn gọn**: **Có — dùng `box-adb` để test nhánh `tet1` rất hợp và nhanh hơn `adb` thường rất nhiều** (nhất là điều khiển D-pad, chụp ảnh kiểm chứng, `dump-ui` xác định đúng màn hình và `record/replay` kịch bản test lặp lại). Chỉ cần **cài `box-adb.exe` trước** (hiện chưa cài trên máy) và lưu ý **không mở `box-mirror` trong lúc đang đo FPS/CPU**.

---

## 1. Kết quả khảo sát thực tế (Discovery)

### A. Trạng thái `f:\MyGithub\box-adb` trên máy
- **Mã nguồn**: có đủ 8 crate Rust (`box-adb`, `box-device-agent`, `box-device-client`, `box-device-cli`, `box-device-mcp`, `box-mirror`, `box-ui-tree`, `box-device-proto`), kèm [install.ps1](file:///f:/MyGithub/box-adb/install.ps1) và [README.md](file:///f:/MyGithub/box-adb/README.md).
- **Trạng thái cài đặt hiện tại**:
  - `box-adb.exe`: **chưa cài** (không có trong `PATH`, chưa có ở `%LOCALAPPDATA%\Programs\box-adb`, chưa build `target\`, và `cargo` chưa có trong `PATH`).
  - `adb.exe` (Platform Tools): **đã có sẵn** tại `C:\Users\NongTuan\AppData\Local\Android\Sdk\platform-tools\adb.exe` (`v37.0.3`), hiện chưa có trong `PATH` và **chưa có thiết bị kết nối**.
- **Lưu ý kiến trúc `box-adb`**:
  - `box-adb` **không thay thế ADB server** — nó dùng chung ADB server `127.0.0.1:5037` của Platform Tools. Cần đặt biến môi trường `BOX_ADB_ADB_PATH` trỏ tới `C:\Users\NongTuan\AppData\Local\Android\Sdk\platform-tools\adb.exe` (hoặc thêm thư mục `platform-tools` vào `PATH`).
  - On-device agent nhúng sẵn của `box-adb` là **ARM64**. Nếu TV Box là 64-bit (`arm64-v8a`), `dump-ui`/`screenshot`/`key` chạy siêu nhanh (vài ms). Nếu TV Box là **32-bit (`armeabi-v7a`)**, `box-adb` vẫn hoạt động đầy đủ nhờ fallback ADB/`uiautomator` tự động.
  - Theo [FEATURES.vi.md](file:///f:/MyGithub/box-adb/docs/vi/FEATURES.vi.md), `box-adb` hỗ trợ tốt `connect`/`pair`, `key`, `dump-ui`, `find-text`, `screenshot`, `record`/`replay`, `shell`, `logcat`, `install`/`launch`/`force-stop` và **30 MCP tools** (`box-adb mcp`). Một số lệnh phụ như `tcpip`, `wait-for-*`, `get-state` chưa có — khi cần vẫn gọi thẳng `adb.exe` gốc.

### B. Package ID & Telemetry thực tế của nhánh `tet1`
> [!IMPORTANT]
> **Package ID trên `tet1` khác nhánh `tet2`** (cấu hình trong [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts#L370-L373) và [app/fork-custom.gradle](file:///f:/MyGithub/NuvioTV-Fast/app/fork-custom.gradle#L44-L160)):
> - `fullRelease`: **`com.nuvio.tv.fast`** *(bản người dùng thật, R8 + ART profile, `IS_DEBUG_BUILD = false`)*
> - `fullBenchmark`: **`com.nuvio.tv.fast.debug`** *(R8 + `IS_DEBUG_BUILD = true`, **bật sẵn `JankStats` + `composeHighlighter`** — chuẩn vàng để đo mượt/soi jank)*
> - `fullDebug`: **`com.nuviodebug.com`** *(không minify, `isDebuggable = false` trừ khi truyền `-Pdebuggable=true` — **KHÔNG** dùng để kết luận FPS/Cold Start)*
> - `playstoreDebug`: **`com.nuvio.appdebug`**
> - `playstoreRelease`: **`com.nuvio.app`**

- `JankStats` trên `tet1`: [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1603-L1610) (`[CUSTOM-HOOK: M13-Perf] Debug-only JankStats`).
- `composeHighlighterEnabled` trên `tet1`: [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L743) (chỉ bật khi `BuildConfig.IS_DEBUG_BUILD && mainUiPrefs.composeHighlighterEnabled`).

---

## 2. Mục tiêu

1. Thiết lập môi trường **`box-adb` + Platform Tools** chạy ổn định trên Windows và kết nối được TV / TV Box (alias riêng, ví dụ `tvbox`).
2. Đo đầy đủ **6 trụ cột độ mượt & hiệu năng** trên nhánh **`tet1`** (`fullRelease` `com.nuvio.tv.fast` hoặc `fullBenchmark` `com.nuvio.tv.fast.debug`):
   - **Cold / Warm Start** (median 5 lần + trạng thái ART `dexopt`).
   - **FPS / Jank từng màn hình** (`dumpsys gfxinfo <pkg> framestats`: `Janky %`, `P50/P90/P95/P99`, 5 bộ đếm nguyên nhân).
   - **Nhịp D-pad & Focus Stability** (dùng `box-adb key` / `box-adb record` + `replay` lặp lại giống hệt nhau trên Leanback Home, Sidebar native, Discover grid, Library, Details/Episodes, Search, Player).
   - **Xác minh đúng màn hình** tức thời bằng `box-adb dump-ui` + `box-adb screenshot` (lưu vào thư mục scratch ngoài repo).
   - **RAM & Memory Leak** (`dumpsys meminfo <pkg>` trước/sau 5–10 vòng mở/đóng Details & Player, kèm quét `ANR`/`OOM`/`Choreographer`).
   - **CPU & Player Overlay** (`top` + độ mượt overlay controls / phụ đề libass / TTS / Live TV khi video đang phát).
3. Xuất báo cáo xếp hạng điểm nghẽn cụ thể trên `tet1` (`REPORT-tet1-perf-<device>-<date>.md`) kèm đề xuất tối ưu P0/P1/P2.

---

## 3. Lợi ích & Giới hạn khi dùng `box-adb` để đo hiệu năng

| Khía cạnh | `box-adb` | `adb.exe` gốc | Cách dùng tối ưu trong Plan này |
| :--- | :--- | :--- | :--- |
| Gửi chuỗi phím D-pad (`DPAD_*`, `BACK`) | **Rất nhanh (~1.2 ms/phím khi có agent)** | ~170 ms/lệnh (spawn process) | Dùng **`box-adb key`** để mô phỏng bấm nhanh liên tục như người thật. |
| Xác định đang ở màn hình nào | **`dump-ui` (~4 ms trên ARM64)** | ~2.4 s | Dùng **`box-adb dump-ui` / `find-text`** để tránh test nhầm màn hình. |
| Chụp ảnh bằng chứng màn hình bị giật | **`screenshot` (vài ms–68 ms)** | ~1.2 s | Dùng **`box-adb screenshot`** lưu vào scratch. |
| Lưu & lặp lại kịch bản test trước/sau | **`record` / `replay` ngữ nghĩa** | Phải viết script tay | Ghi 1 lần kịch bản D-pad chuẩn trên `tet1` để tái đo sau mỗi commit. |
| Telemetry cốt lõi (`gfxinfo`, `meminfo`, `am start -W`, `dexopt`, `top`) | Gọi qua `box-adb shell` | Gọi qua `adb.exe shell` | **Cả hai cho cùng 1 số liệu kernel**; dùng `box-adb shell` cho đồng nhất (fallback `adb.exe` nếu lệnh nào chưa hỗ trợ). |
| Chiếu màn hình (`box-mirror`) | Có | Không | **Chỉ dùng lúc kiểm tra bằng mắt**, **TẮT khi đang đo FPS/CPU** để không tranh CPU/GPU TV. |

> [!WARNING]
> **Rủi ro nhiễu số liệu khi đo bằng `box-adb`**:
> 1. **Tắt `box-mirror`** trong suốt Phase 2–4 (bộ mã hóa H.264 trên TV Box làm tăng mạnh `Slow UI thread` / CPU / nhiệt).
> 2. **RAM box yếu (1–1.5 GB)**: On-device agent của `box-adb` chiếm một phần RAM nhỏ khi chạy nền; ghi nhận `totalMem` + `MemAvailable` trước khi đo, và nếu nghi agent ảnh hưởng trên box siêu yếu thì có thể đối chứng 1 lượt cuối bằng `adb.exe` thuần.
> 3. **Không dùng `pm clear` / `uninstall`**: Kịch bản chỉ gửi phím điều hướng và đọc telemetry, **bảo toàn 100% tài khoản/addon/cài đặt trên TV**.
> 4. **Thứ tự bắt buộc**: Luôn kiểm tra `dexopt` (`speed-profile`) trước khi đo Cold Start, và **không** đo `fullDebug` (`com.nuviodebug.com`) để đánh giá FPS thực tế.

---

## 4. Chuỗi phụ thuộc & Lộ trình thực thi (Phase-by-Phase)

```text
Phase 1 [BOX-01]: Cài box-adb.exe (từ install.ps1) + cấu hình BOX_ADB_ADB_PATH → verify box-adb --box-version
   └── Phase 2 [BOX-02]: Kết nối TV qua ADB (USB hoặc Wi-Fi <IP>:5555) + đặt alias tvbox + khảo sát RAM/ABI/Hz/dexopt/package
          ├── Phase 3 [BOX-03]: Đo Cold Start & Warm Start trên tet1 (5 lần lấy median, trước/sau speed-profile nếu cần)
          ├── Phase 4 [BOX-04]: Chạy bộ kịch bản D-pad trên 7 màn hình (gfxinfo reset → box-adb key → framestats + JankStats + screenshot)
          │      ├── 4.1 Home (FastModernHomeRowsList / Leanback rows + Hero)
          │      ├── 4.2 Sidebar (FastNativeSidebarScaffold mở/đóng/chuyển mục)
          │      ├── 4.3 Discover (LeanbackDiscoverGrid + filter + sticky header)
          │      ├── 4.4 Library (grid + sort + Cloud tab + mở/back)
          │      ├── 4.5 Details (đổi Season + cuộn ngang Episodes/Cast/MoreLikeThis)
          │      ├── 4.6 Search (nhập chữ + cuộn kết quả)
          │      └── 4.7 Player (controls + seek bar + Audio/Subtitles/TTS + Back về Details)
          ├── Phase 5 [BOX-05]: Stress test RAM / Memory Leak (5–10 vòng Home → Details → Player → Back) + CPU/ANR/Logcat
          └── Phase 6 [BOX-06]: Phân tích bottleneck & xuất báo cáo REPORT-tet1-perf-<device>-<date>.md (kèm gợi ý sửa P0/P1/P2)
```

*(Tùy chọn mở rộng)*:
- **`BOX-07`**: Nếu user muốn dùng `box-adb` lâu dài cho các phiên agent sau, đăng ký `box-adb mcp` (stdio) để gọi trực tiếp 30 tool `box_*`.
- **`BOX-08`**: Nếu muốn số liệu chuẩn Google Macrobenchmark (Perfetto trace), build `fullBenchmark` (`com.nuvio.tv.fast.debug`) và chạy `:baselineprofile:connectedBenchmarkReleaseAndroidTest` (truyền rõ `targetPackageName=com.nuvio.tv.fast.debug`).

---

## 5. Phân công nhiệm vụ (Surgical Task Distribution)

| Task ID | Nhóm | Hành động cụ thể | Tiêu chí hoàn thành |
| :--- | :--- | :--- | :--- |
| **`BOX-01`** | Tool Setup | Chạy `f:\MyGithub\box-adb\install.ps1` (hoặc truyền `-FromFile` nếu có zip sẵn; thêm `-NoAliases` nếu muốn giữ nguyên lệnh `adb` gốc), đặt `$env:BOX_ADB_ADB_PATH = "C:\Users\NongTuan\AppData\Local\Android\Sdk\platform-tools\adb.exe"`. | `box-adb --box-version` trả về phiên bản hợp lệ. |
| **`BOX-02`** | Device Scout | Kết nối thiết bị (`box-adb device connect <ip>:5555` hoặc USB), đặt alias `box-adb device alias set tvbox <serial>`, kiểm tra ABI (`ro.product.cpu.abi`), RAM (`MemTotal`), Android SDK, refresh rate, `pm list packages com.nuvio`, `dumpsys package dexopt`. | Xác nhận đúng package của `tet1` (`com.nuvio.tv.fast` hoặc `com.nuvio.tv.fast.debug`) & trạng thái ART. |
| **`BOX-03`** | Startup Bench | `am force-stop` + `am start -W` lặp **5 lần** cho Cold Start (HOME + launch cho Warm Start); tính `min / median / max` (`TotalTime`, `WaitTime`). | Bảng số liệu Cold/Warm Start sạch. |
| **`BOX-04`** | UI Smoothness | Chạy tuần tự 7 kịch bản D-pad bằng `box-adb key` (hoặc `replay`), mỗi màn: `gfxinfo reset` → thao tác → `gfxinfo framestats` → `logcat -d -s JankStats Choreographer` → `box-adb screenshot` lưu vào scratch. | Bảng `Total frames`, `Janky %`, `P50/P90/P95/P99`, 5 bộ đếm nguyên nhân jank cho từng màn. |
| **`BOX-05`** | Memory & ANR | `dumpsys meminfo <pkg>` baseline → lặp 5–10 vòng mở/đóng Details & Player → `meminfo` sau lặp + `top` + lọc `logcat` tìm `ANR`, `FATAL`, `OutOfMemory`, `Skipped`. | Kết luận có/không dấu hiệu leak + danh sách lỗi runtime nếu có. |
| **`BOX-06`** | Perf Report | Tổng hợp toàn bộ số liệu + ảnh vào báo cáo markdown tiếng Việt (không lộ API key/token/URL stream cá nhân) và xếp hạng các chỗ nên tối ưu trước trên `tet1`. | File báo cáo hoàn chỉnh sẵn sàng để user duyệt và sửa code. |

---

## 6. Ngưỡng đánh giá độ mượt chuẩn (60 Hz Android TV)

- **Cold Start**: `< 1200 ms` tốt · `1200–2000 ms` chấp nhận · `> 2000 ms` chậm.
- **Janky Frames**: `< 5%` rất mượt · `5–10%` chấp nhận · `> 10%` thấy rõ khựng/giật.
- **Frame Time**: `P50 < 8 ms`, `P95 < 16.6 ms`, `P99 < 24 ms` (60 Hz = `16.67 ms`/frame).
- **RAM sau lặp 5–10 vòng**: Chênh lệch `Total PSS < 15%`, `Activities <= 2`, không có tăng tuyến tính `Native` / `Graphics`.
- **Stability**: `0` ANR, `0` FATAL/OOM, không mất focus D-pad, không bị đơ Sidebar/Back.

---

## 7. Cần bạn xác nhận để bắt đầu ngay

> [!NOTE]
> 1. **Cài `box-adb`**: Cho phép mình chạy `f:\MyGithub\box-adb\install.ps1` (khuyến nghị thêm `-NoAliases` để không ghi đè alias `adb`/`scrcpy` PowerShell của bạn) — hay bạn đã có sẵn file zip/binary ở nơi khác?
> 2. **Kết nối TV**: Bạn cắm USB hay gửi địa chỉ **`<IP>:<port>`** (ADB Wi-Fi)?
> 3. **Bản APK trên `tet1` cần test**:
>    - Test bản **đang cài sẵn** (`com.nuvio.tv.fast`), hay muốn mình build mới **`fullBenchmark` (`com.nuvio.tv.fast.debug`)** (R8 + bật `JankStats`) để soi chi tiết từng frame giật?
> 4. **MCP**: Sau khi cài `box-adb`, bạn có muốn đăng ký thêm `box-adb mcp` hay chỉ dùng CLI tạm cho đợt test này?
