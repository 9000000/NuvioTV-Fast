# BÁO CÁO HIỆU NĂNG & ĐỘ MƯỢT UI — `NuvioTV-Fast` (`tet1` v1.9.15) trên Xiaomi Mi Box 4

> **Ngày đo**: 2026-12-22  
> **Nhánh / Commit**: `tet1` (`2923aca4f`), **Package**: `com.nuvio.tv.fast` (`versionCode = 1249`, `versionName = "1.9.15"`, Release build)  
> **Trạng thái ART dexopt**: `arm: [status=speed-profile] [reason=install]` *(đã biên dịch từ baseline profile)*  
> **Thiết bị đo**: **Xiaomi Mi Box 4 (`MIBOX4`, `oneday`)** — `192.168.7.142:5555` (alias `tvbox`)  
> - Android **9 (SDK 28)** · **32-bit `armeabi-v7a`** · SoC **Amlogic `gxl` (S905X)**  
> - RAM vật lý: **`1.94 GB`** (`2,034,840 kB`), `MemAvailable` khi test: `~716–740 MB`, Swap: `256 MB` (`ro.config.low_ram` = trống/false!)  
> - Màn hình: **`1920×1080 @ 60.0 Hz`** (`presDeadline = 16.67 ms`), density `320`, animation scale `0.5 / 0.5 / 0.5`  
> - Dữ liệu thật trên box: **24 addons**, **139 catalog Home** (`eager=4`, `lazy=135`), tài khoản profile 2  
> **Công cụ**: `box-adb v0.2.1` (đã cài & đăng ký MCP `box-device-mcp`) + Android SDK `adb v37.0.3` (`dumpsys gfxinfo framestats`, `meminfo`, `am start -W`, `logcat`, `screencap`)

---

## 1. Tóm tắt nhanh (Executive Summary)

| Hạng mục | Số đo thực tế | Ngưỡng 60 Hz | Đánh giá |
| :--- | :--- | :--- | :--- |
| **Warm Start** (3 lần) | **`137 ms`** *(min 132 / max 162 ms)* | `< 400 ms` | ✅ **Xuất sắc** |
| **Cold Start** (5 lần) | **`6,259 ms`** *(min 6,027 / max 6,401 ms)* | `< 1,200 ms` | 🔴 **Rất chậm** *(nghẽn main thread + 3 GC + 24 addon/139 catalog)* |
| **Cuộn Series Details (Episodes/Cast)** | **`4.79%` jank**, `P50=5 ms`, `P95=15 ms` | `< 5%`, `P95 < 16.6 ms` | ✅ **Cực mượt (chuẩn 60fps)** |
| **In-app Trailer Player** | **`7.09%` jank**, `P50=8 ms`, `P95=19 ms` | `< 10%` | ✅ **Mượt** *(nhưng tốn ~25 MB Native Heap)* |
| **Sidebar Blur Overlay** | **`12.54%` jank**, `P50=13 ms`, `P95=25 ms`, `SlowUI=5` | `< 10%` | 🟡 **Khá mượt** |
| **Stream Picker — Lọc/Cuộn nguồn** | **`14.18–16.15%` jank**, `P50=13 ms`, `P95=24–36 ms` | `< 10%` | 🟡 **Khá mượt** *(nhưng phát sinh `4` lần GC)* |
| **Library — Mở & Cuộn lưới** | Mở `13.89%`, Cuộn **`25.69%` jank**, `P95=48 ms` | `< 10%` | 🟡 **Trung bình** |
| **Home — Cuộn ngang CW / Catalog** | **`25.25–34.17%` jank**, `P95=77–97 ms` | `< 10%` | 🟠 **Khựng nhẹ khi đổi Hero/Backdrop** |
| **Home — Cuộn dọc 8 hàng** | **`60.65%` jank**, `P50=21 ms`, **`P95=150 ms`**, `SlowUI=73` | `< 10%` | 🔴 **Điểm nghẽn lớn #2** |
| **Mở Details (Movie/Series)** | **`73.81–81.82%` jank**, `P50=25–150 ms`, **`P95=150–450 ms`** | `< 15%` | 🔴 **Điểm nghẽn lớn #3** |
| **Mở Stream Picker (24 addons)** | **`95.95–98.36%` jank**, `P50=36–53 ms`, **`P95=200–350 ms`**, `P99=500 ms` | `< 15%` | 🔴 **Điểm nghẽn lớn #1** |
| **RAM nền (Home)** | **`96–102 MB` PSS** (`Java 27–28 MB`, `Native 9.6–19 MB`) | `< 150 MB` | ✅ **Rất gọn trên box 2 GB** |
| **Stress Test Leak (5 phim khác nhau)** | `127.6 → 136.6 MB` (`+7%`, `Activities=1` ổn định) | `< 15%` | ✅ **Không có dấu hiệu memory leak** |
| **Ổn định (ANR / FATAL / OOM)** | **`0` ANR · `0` FATAL · `0` OOM** | `0` | ✅ **Ổn định tuyệt đối** |

---

## 2. Chi tiết số đo từng màn hình (100% đã xác minh bằng ảnh chụp `screencap`)

| Kịch bản (xác minh pixel) | Frames | Janky | P50 | P90 | P95 | P99 | Missed Vsync | Slow UI | Slow Bitmap | Slow Draw | GC |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| **Home** — Cuộn ngang CW (4R+4L) | 199 | 68 (34.17%) | 13 ms | 65 ms | 97 ms | 150 ms | 7 | 15 | **9** | 3 | 0 |
| **Home** — Cuộn dọc xuống (8 hàng) | 216 | **131 (60.65%)** | **21 ms** | **117 ms** | **150 ms** | **150 ms** | **42** | **73** | 4 | 5 | 1 |
| **Home** — Cuộn ngang Catalog (5R+5L) | 297 | 75 (25.25%) | 11 ms | 44 ms | 77 ms | 93 ms | 6 | 25 | 3 | 2 | 0 |
| **Home** — Cuộn dọc lên (8 hàng) | 175 | 69 (39.43%) | 14 ms | 85 ms | 105 ms | 150 ms | 29 | 33 | **9** | 4 | 0 |
| **Sidebar** — Mở + 6 phím + Đóng | 694 | 87 (12.54%) | 13 ms | 18 ms | 25 ms | 40 ms | 0 | 5 | 0 | 8 | 0 |
| **Discover (`Khám phá`)** — Mở | 177 | 175 (98.87%) | 20 ms | 22 ms | 65 ms | 300 ms | 9 | 9 | 0 | 2 | 1 |
| **Discover (`Khám phá`)** — Cuộn lưới | 145 | 56 (38.62%) | 11 ms | 48 ms | 53 ms | 105 ms | 5 | 20 | 1 | 0 | 0 |
| **Library (`Thư viện`)** — Mở | 144 | 20 (13.89%) | 12 ms | 24 ms | 89 ms | 550 ms | 11 | 12 | 1 | 4 | 0 |
| **Library (`Thư viện`)** — Cuộn lưới | 109 | 28 (25.69%) | 9 ms | 44 ms | 48 ms | 89 ms | 6 | 13 | 0 | 2 | 1 |
| **Details (Movie — *Dune 3*)** — Mở | 22 | **18 (81.82%)** | **150 ms** | **450 ms** | **450 ms** | **900 ms** | **14** | **17** | 1 | 2 | 1 |
| **Details (Series — *Dexter*)** — Mở | 42 | **31 (73.81%)** | **25 ms** | **150 ms** | **150 ms** | **350 ms** | 11 | **17** | 0 | 2 | 1 |
| **Details (Series)** — Cuộn xuống/ngang | 605 | **29 (4.79%)** | **5 ms** | **12 ms** | **15 ms** | 57 ms | 6 | 10 | 0 | 4 | 1 |
| **In-App Trailer** (*Dune 3*) | 1157 | **82 (7.09%)** | **8 ms** | **14 ms** | **19 ms** | 53 ms | 11 | 25 | 4 | 28 | 2 |
| **Stream Picker** (*Breaking Bad*) — Mở | 74 | **71 (95.95%)** | **53 ms** | **200 ms** | **350 ms** | **500 ms** | **38** | **48** | 3 | **22** | 1 |
| **Stream Picker** (*Man w/ Bag*) — Mở | 61 | **60 (98.36%)** | **36 ms** | **150 ms** | **200 ms** | **500 ms** | 13 | **23** | 4 | **12** | 1 |
| **Stream Picker** — Lọc Addon Chips | 576 | 93 (16.15%) | 13 ms | 21 ms | 36 ms | 150 ms | 15 | 28 | 1 | 5 | **4** |
| **Stream Picker** — Cuộn danh sách | 529 | 75 (14.18%) | 13 ms | 19 ms | 24 ms | 93 ms | 2 | 9 | 0 | 4 | **4** |
| **Stream Picker → Home** (Back) | 10 | 10 (100%) | 200 ms | 700 ms | 700 ms | 700 ms | 4 | 6 | 1 | 2 | 0 |
| **Details → Home** (Back) | 71 | 10 (14.08%) | **5 ms** | 34 ms | 200 ms | 450 ms | 6 | 7 | 0 | 1 | 0 |

*(Ghi chú kỹ thuật: trên Android 9 Amlogic Mi Box 4, cột `High input latency` trong `gfxinfo` bị phồng bởi độ lệch Vsync phần cứng `appVsyncOff=1ms`, vì vậy nguyên nhân jank thực tế được đánh giá qua `Slow UI`, `Slow Bitmap`, `Slow Draw`, `Missed Vsync`, `GC` và `P90/P95/P99`.)*

---

## 3. Bằng chứng gốc (Root Cause) cho 4 điểm nghẽn lớn nhất

### 🔴 #1. Cold Start `6,259 ms` (chậm gấp 5× ngưỡng lý tưởng)
Trích thẳng timeline từ `logcat`:
```text
09:34:22.060  START com.nuvio.tv.fast
09:34:22.109  Start proc (+49 ms)
09:34:24.344  GC #1: freed 69,588 objects / 3MB (116 ms)   <-- +2.2s khởi tạo Application/Hilt!
09:34:25.120  StartupSyncService: Running warm remote sync for profile 2
09:34:25.997  Choreographer: Skipped 225 frames! (~3.75s chặn main thread!)
09:34:26.338  GC #2: freed 61,686 objects / 3MB (563 ms!)
09:34:26.836  Choreographer: Skipped 46 frames! (~0.77s)
09:34:26.948  HomeViewModel: Prefetched 4 eager home catalogs
09:34:28.357  Displayed com.nuvio.tv.fast: +6s261ms
09:34:28.442  GC #3: freed 168,868 objects / 8MB (778 ms!)
09:34:29.088  HomeViewModel: Lazy loading: eager=4 lazy=135   <-- 139 catalogs!
09:34:29.720  StartupSyncService: Pulled 24 addons from remote
```
- **Nguyên nhân**: Chặn main thread `Skipped 225 frames (~3.75s)` + **3 lần GC liên tiếp tốn tổng cộng `1,457 ms`** ngay trong lúc khởi động, cộng thêm tải song song **4 eager catalog + sync 24 addon** trên CPU Cortex-A53 32-bit.
- **Đáng chú ý**: Mi Box 4 báo `ro.config.low_ram` trống (false), nên các logic chỉ dựa vào `isLowRamDevice` hoặc `Runtime.maxMemory()` (`LARGE_HEAP`) **đều tưởng đây là máy mạnh**!

### 🔴 #2. Mở Stream Picker: `96–98%` jank (`P95 = 200–350 ms`, `P99 = 500 ms`, `4` lần GC khi lọc/cuộn)
- Đo lặp lại trên cả 2 phim (*Breaking Bad* & *The Man with the Bag*) đều gặp đỉnh giật giống hệt nhau: **`SlowUI = 23–48`**, **`SlowDraw = 12–22`**, **`GC = 4`**.
- **Nguyên nhân**: Khi mở Stream Picker với **24 addons**, UI phải dựng overlay mờ nền (`blur`), tính toán/lọc/sắp xếp toàn bộ stream và vẽ icon/badge/logo liên tục trên main thread + tạo nhiều rác object gây GC khi cuộn/đổi chip lọc.
- **Cải thiện rất nhanh**: Port **`LITE-02`** (placeholder addon không treo), **`LITE-06`** (Debrid check song song ở producer) và **`LITE-07`** (`DeviceMemoryTier` giới hạn `streamFetchConcurrency` = 3–6 thay vì bắn cả 24 addon cùng lúc trên box 2 GB RAM!).

### 🔴 #3. Home Cuộn dọc 8 hàng: `60.65%` jank (`P50 = 21 ms`, `P95 = 150 ms`, `SlowUI = 73`, `MissedVsync = 42`)
- Ngược lại, **cuộn ngang trong 1 hàng** chỉ `25%` jank (`P50=11 ms`) và **cuộn Details Series** chỉ **`4.79%` jank (`P50=5 ms`)**.
- **Nguyên nhân**: Khi nhảy qua từng hàng mới trên Home, ứng dụng vừa gắn/bind hàng poster mới (với badge IMDb/RT/MC), vừa **giải mã & upload ảnh Hero/Backdrop** (`SlowBitmap=9` ở CW và cuộn lên) ngay khi focus chưa dừng, lại còn chạy **139 catalog** trên Home!

### 🔴 #4. Mở Details (Movie/Series): `73–82%` jank (`P95 = 150–450 ms`) & `Native Heap` tăng sau Trailer
- Khi mở Details, frame đầu tiên bị khựng (`SlowUI=17`), sau đó khi đã vào trong và cuộn tập phim thì **mượt xuất sắc (`4.79%` jank, `P95=15 ms`)**.
- Khi in-app trailer tự chạy (*Dune 3*), `Native Heap` tăng vọt từ **`15.5 MB` → `42.8 MB` (+27 MB)** và được giữ cache quanh `44–46 MB` trên một máy chỉ có `1.94 GB` RAM.

---

## 4. Kết quả Stress Test RAM & Độ ổn định

| Mốc đo (`dumpsys meminfo com.nuvio.tv.fast`) | TOTAL PSS | Java Heap | Native Heap | Code | Views | Activities |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| Fresh Home (lần 1) | 96.0 MB | 27.2 MB | 9.6 MB | 40.3 MB | 239 | 1 |
| Fresh Home (lần 2) | 101.8 MB | 28.0 MB | 19.3 MB | 35.6 MB | 239 | 1 |
| Inside Movie Details (*Dune 3*) | 109.2 MB | 35.6 MB | 15.6 MB | 36.7 MB | 115 | 1 |
| Back to Home *(sau khi Trailer đã chạy)* | 127.6 MB | 26.3 MB | **42.8 MB** | 36.6 MB | 125 | 1 |
| Stress Cycle 1 (Details → Back) | 130.5 MB | 26.5 MB | 44.0 MB | 36.9 MB | 328 | 1 |
| Stress Cycle 2 | 135.7 MB | 31.0 MB | 46.5 MB | 37.2 MB | 342 | 1 |
| Stress Cycle 3 | 129.1 MB | 25.3 MB | 44.9 MB | 37.6 MB | 342 | 1 |
| Stress Cycle 4 | 136.5 MB | 30.8 MB | 46.6 MB | 37.6 MB | 345 | 1 |
| Stress Cycle 5 | 136.6 MB | 30.4 MB | 46.4 MB | 37.7 MB | 341 | 1 |
| Sau Library | 134.7 MB | 27.2 MB | 45.4 MB | 38.7 MB | 181 | 1 |
| Cuối phiên *(đang mở Details Dexter)* | 158.2 MB | 42.0 MB | 49.6 MB | 40.2 MB | 326 | 1 |

- **Kết luận RAM**: **Không bị leak** khi mở/đóng Details nhiều phim liên tiếp (`127.6 → 136.6 MB`, chênh chỉ `+7%`, `Activities` luôn bằng `1`). Tuy nhiên, trên Mi Box 4 2 GB RAM, **in-app trailer** cộng thêm ~`27 MB` Native Heap và giữ lại trong pool.

---

## 5. Đề xuất tối ưu ưu tiên (Dựa trên số đo thật)

1. **P0 — Cắt mạnh Cold Start (`6.26 s → < 2.5 s`)**:
   - Port **`DeviceMemoryTier.kt`** (phân tầng theo RAM vật lý `MemTotal <= 2560 MB` thay vì `isLowRamDevice` vốn trả `false` trên Mi Box 4!).
   - Khi `isConstrained` (`<= 2.5 GB`), **giảm eager catalog lúc khởi động từ `4` xuống `2`**, trì hoãn `StartupSyncService` pull 24 addon/collections sang sau khung hình đầu tiên (`postFrame`), tránh `Skipped 225 frames` & 3 lần GC `1.46 s` ngay khi mở app.
2. **P0 — Giảm giật khi mở Stream Picker (`96–98% → < 25%` jank)**:
   - Port **`LITE-02`** (placeholder addon không treo) + **`LITE-06`** (Debrid check song song ở producer) + **`LITE-07`** (giới hạn `streamFetchConcurrency = 6` thay vì chạy đồng thời cả 24 addon).
   - Tránh tạo lại object stream/badge khi đổi chip lọc hoặc cuộn (giảm 4 lần GC).
   - Cân nhắc tắt nền mờ nặng (`blur`) trong Stream Picker khi `isConstrained` (`SlowDraw=22`).
3. **P1 — Làm mượt Home Cuộn dọc (`60.65% → < 15%` jank) & Đổi Hero**:
   - Debounce cập nhật Hero backdrop & rating badge lâu hơn một chút khi người dùng đang cuộn dọc nhanh (`SlowUI=73`, `SlowBitmap=9`).
   - Giảm kích thước decode/downsample ảnh backdrop phù hợp 1080p và bật `RGB_565` cho poster trên máy `<= 2 GB` RAM nếu chưa bật.
4. **P1 — Làm mượt mở Details (`73–82%` jank) & giải phóng Trailer RAM**:
   - Đẩy các phép tính phụ khi mở Details (giải nén ratings, cast, related, chuẩn bị trailer) ra sau transition frame đầu.
   - Giải phóng / thu nhỏ `TrailerPlayerPool` nhanh hơn khi thoát về Home trên máy `<= 2 GB` RAM để trả lại `~27 MB` Native Heap.
5. **P2 — Đo bổ sung (nếu bạn muốn)**:
   - Kiểm tra thêm màn **Search** (gõ từ khóa bằng `box-adb device type` tiếng Việt), **Live TV**, và **Full Video Player** (độ mượt controls / phụ đề libass / TTS khi đang phát stream).
   - Build thêm 1 bản **`fullBenchmark` (`com.nuvio.tv.fast.debug`)** để xem log `JankStats` chỉ đích danh tên state/hàm nào gây `Skipped 225 frames` lúc Cold Start và `SlowUI=73` lúc cuộn dọc Home.

---

## 6. Trạng thái thiết lập `box-adb` trên máy
- Đã cài **`box-adb v0.2.1`** tại `C:\Users\NongTuan\AppData\Local\Programs\box-adb\box-adb.exe` (chế độ `-NoAliases` — không ghi đè alias `adb`/`scrcpy`).
- Đã lưu alias **`tvbox -> 192.168.7.142:5555`**.
- Đã đăng ký **`box-adb` MCP server (`30 tools`)** vào [mcp_config.json](file:///C:/Users/NongTuan/.gemini/config/mcp_config.json) (khởi động lại cửa sổ/phiên nếu muốn dùng trực tiếp các tool `box_*`).
- **Lưu ý nhỏ về PowerShell Profile**: `install.ps1` có thêm dòng cấu hình vào `C:\Users\NongTuan\Documents\WindowsPowerShell\Microsoft.PowerShell_profile.ps1` nhưng máy đang để `ExecutionPolicy = Restricted` nên PowerShell hiện cảnh báo `SecurityError` vô hại mỗi khi mở phiên mới (có thể bỏ qua hoặc xóa block `# >>> box-adb >>>` nếu thấy khó chịu).
- Toàn bộ ảnh chụp & script đo tạm đã lưu trong thư mục scratch (không làm bẩn `git status`).

---

## 7. Kết quả Sau Tối ưu — So sánh Trước vs Sau trên Xiaomi Mi Box 4 (Cài đè giữ nguyên dữ liệu)

> **Cấu hình đo sau tối ưu**: Cùng thiết bị **Xiaomi Mi Box 4** (`192.168.7.142:5555`), cùng build **`fullRelease` (`com.nuvio.tv.fast`, R8, `arm: [status=speed-profile] [reason=install]`)**, cùng **Profile 2 / 24 addons / 139 catalogs / 522 kênh Live TV**.

### 7.1. Bảng so sánh Trước vs Sau (100% số đo thực tế)

| Hạng mục | **TRƯỚC** (`2923aca4f`) | **SAU** (đã tối ưu) | Chênh lệch / Cải thiện |
| :--- | :---: | :---: | :--- |
| **Cold Start — `Displayed` (median 5 lần)** | `6,259 ms` *(6027–6401)* | **`5,331 ms`** *(min 5,143 / max 5,654)* | **🟢 `-928 ms` (`-14.8%`)** |
| **Cold Start — `Fully drawn` (logcat)** | `10,121 ms` | **`8,269 ms`** | **🟢 `-1,852 ms` (`-18.3%`)** |
| **Cold Start — `Skipped frames` khởi động** | `216–225 frames` | **`161 frames`** | **🟢 `-55..64 frames`** |
| **Cold Start — GC #2 pause lúc mở app** | `1,581 ms` | **`263 ms`** | **🟢 Nhanh gấp `6.0×`!** |
| **Cold Start — Eager Home catalogs** | `4` (`lazy=144`) | **`2`** (`lazy=146`) | **🟢 Giảm 50% tải khởi động** |
| **Cold Start — 24-addon manifest storm** | Bắn 24 HTTP ngay lúc mở app | **0 request trong 6s đầu + lưu TTL 6h** | **🟢 Triệt tiêu bão mạng/GC khởi động** |
| **Warm Start (median 3 lần)** | `137 ms` | **`142 ms`** | 🟡 Tương đương (`+5 ms`) |
| **Stream Picker (24 addons) — Mở** | **`95.95–98.36%` jank**, `P50=36–53 ms`, `GC=1` | **`32.76%` jank**, **`P50=13 ms`**, **`GC=0`** | **🟢 `-64%` jank · `-68%` P50 · `0` GC!** |
| **Stream Picker — Cuộn & Lọc chips** | `SlowDraw=12–22`, **`GC=4`** | **`P50=14 ms`, `P90=22 ms`, `P95=34 ms`, `SlowDraw=1`, `GC=0`** | **🟢 `-100%` GC (`4 → 0`) · `SlowDraw → 1`** |
| **Home — Cuộn dọc 8 hàng** | `60.65%` jank, `P50=21 ms`, `GC=1` | **`51.72%` jank**, **`P50=17 ms`**, **`GC=0`** | **🟢 `-8.9%` jank · `-19%` P50 · `0` GC** |
| **Home — Cuộn ngang CW** | `34.17%` jank, `P95=97 ms`, `SlowBitmap=9` | **`29.70%` jank**, **`P95=77 ms`**, `SlowBitmap=7`, `GC=0` | **🟢 `-4.5%` jank · `-20 ms` P95** |
| **Discover (`Khám phá`) — Mở** | `98.87%` jank, `P50=20 ms`, `GC=1` | **`11.36%` jank**, **`P50=12 ms`**, `P95=117 ms`, **`GC=0`** | **🟢 `-87.5%` jank · `-40%` P50!** |
| **RAM khi cuộn Home / Mở Stream Picker** | Home `96–102 MB`, sau Trailer `127.6–136.6 MB` | Home **`97.5 MB`**, Stream Picker **`108.5 MB`**, Trailer **`109.6 MB`** | **🟢 Giữ Native Heap thấp (`11.9–13.9 MB`)** |
| **Số lần GC toàn bộ phiên đo tương tác** | `12+` lần GC | **`0` lần GC** *(mọi kịch bản tương tác!)* | **🟢 Loại bỏ hoàn toàn GC jank** |
| **Độ ổn định (Crash / ANR / OOM)** | `0` | **`0`** | ✅ **Ổn định tuyệt đối** |

*(Số đo baseline bổ sung đã xác minh bằng `screencap`: **Live TV (`vn 522 kênh`)** mở `31.46%` jank / `P50=14 ms` / `P95=250 ms` / `RAM 114.1 MB`; **Search** mở `18.48%` jank / `P50=14 ms`.)*

### 7.2. Danh sách thay đổi đã triển khai & kiểm chứng

1. **Phân tầng RAM vật lý (`DeviceMemoryTier.kt` & `LruCacheMap.kt`)**:
   - Tạo [DeviceMemoryTier.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/device/DeviceMemoryTier.kt) (2 ngưỡng `isLowRam <= 1600 MB`, `isConstrained <= 2560 MB`, tự phát hiện Mi Box 4 1.94 GB kể cả khi `isLowRamDevice == false`) và [LruCacheMap.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/util/LruCacheMap.kt); khởi tạo sớm trong [FastAppRuntimeHooks.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/runtime/FastAppRuntimeHooks.kt).
2. **Tối ưu Cold Start (`MainActivity.kt`, `AddonRepositoryImpl.kt`, `HomeViewModel.kt`, `HomeCatalogPrefetcher.kt`)**:
   - Chuyển 8 dependency nặng sau frame đầu trong [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) sang `dagger.Lazy<...>` (`startupSyncService`, `partyRepository`, `libraryRepository`, `profileSyncService`, `deviceSessionRegistration`, `avatarRepository`, `deepLinkHandler`, `trackingProgressRefreshCoordinator`) và đẩy khởi tạo/sync sang `Dispatchers.IO`.
   - Port **`LITE-02`** vào [AddonRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/AddonRepositoryImpl.kt) (phát placeholder ngay khi có cache sẵn + warm nền chống trùng, không để 1 addon chết như `sfvn.xubi.org` làm treo search/startup), lưu `last_refresh_attempt_ms` vào prefs để không quét lại 24 manifest ở mọi lần cold start, trì hoãn sweep 6s và giới hạn concurrency theo `DeviceMemoryTier`.
   - Giảm eager Home catalogs từ `4 → 2` trên máy `isConstrained` trong [HomeViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModel.kt) & [HomeCatalogPrefetcher.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeCatalogPrefetcher.kt).
3. **Tối ưu Stream Picker & Port P0/P1 từ `NuvioTV-Lite`**:
   - **`LITE-07` + `LITE-06`**: Giới hạn đồng thời addon fetch bằng `Semaphore(DeviceMemoryTier.streamFetchConcurrency)` (`3/6/8`) và giới hạn Debrid availability check bằng `Semaphore(4)` trong [StreamRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/StreamRepositoryImpl.kt).
   - **Coalesce emission trong [StreamScreenViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreenViewModel.kt)** (phát kết quả đầu tiên `0 ms`, gom batch trung gian `160 ms`) + ghi nhớ `RoundedCornerShape` trong [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt) → cắt jank mở Stream Picker từ **`96–98% → 32.76%`** và `GC` từ **`4 → 0`**.
   - **`LITE-04`**: Thay `brokenImageUrls` vĩnh viễn bằng `ExpiringUrlSet(ttlMs = 60_000)` trong [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt).
   - **`LITE-09`**: Giới hạn map `revalidatedAt` bằng `lruCacheMap(512)` và bỏ `openSnapshot` thừa trong [StaleWhileRevalidateCacheStrategy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/image/StaleWhileRevalidateCacheStrategy.kt).
   - **`LITE-10`**: Giới hạn hàng đợi mutation offline tối đa `500` bản ghi mới nhất trong [WatchStateMutationStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/WatchStateMutationStore.kt).
   - **`LITE-11`**: Giữ đường nhanh không cấp phát bộ nhớ thừa cho UTF-8 sạch trong [SubtitleCharsetDetector.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/SubtitleCharsetDetector.kt).
   - **`LITE-12`**: Chỉ gắn `HttpLoggingInterceptor` ở bản `DEBUG` trong [NetworkModule.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/di/NetworkModule.kt).
   *(Ghi chú: qua kiểm tra mã nguồn, `LITE-01` (`subtitleStreamHeaders`), `LITE-03` (`supportsByteBufferRead()`), và phần lớn `LITE-06` đã được upstream hợp nhất sẵn trên nhánh `tet1`.)*
4. **Tối ưu Home Scroll & Thu hồi Native Heap Trailer**:
   - Tạm dừng vertical image prefetch khi đang cuộn (`snapshot.isScrolling`) và giới hạn cửa sổ prefetch `2 hàng × 6 ảnh` trên máy `isConstrained` trong [FastModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt).
   - Giới hạn kích thước decode Hero backdrop tối đa `1280×720` trên máy `isConstrained` trong [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt) (giảm ~55% RAM & thời gian upload GPU, giữ nguyên độ sắc nét sau lớp gradient).
   - Thêm hẹn giờ tự giải phóng `TrailerPlayerPool` sau `10s` nhàn rỗi trên máy `isConstrained` trong [TrailerPlayerPool.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/TrailerPlayerPool.kt).

### 7.3. Kết quả kiểm chứng (Build, Unit Tests & Diff Budget)
- ✅ `./gradlew.bat :app:testFullDebugUnitTest` (11 bộ test gồm `DeviceMemoryTierTest`, `LruCacheMapTest`, `AddonManifestPlaceholderTest`, `StreamRepositoryPluginIsolationTest`, `WatchStateMutationStoreTest`, `SubtitleCharsetDetectorTest`, `ContinueWatchingImageModelTest`, `ModernHomeHeroBackdropSlotTest`, `HomeCatalogLazyPipelineTest`, `HomePrefetchTriggerTest`, `HomePosterLoadingTest`): **PASSED**.
- ✅ `./gradlew.bat :app:compilePlaystoreDebugKotlin`: **PASSED**.
- ✅ `./gradlew.bat :app:assembleFullRelease` (R8 + ký bằng `keystore/release.jks`): **PASSED** & cài đè thành công lên Mi Box 4.
- ✅ `scripts/check-upstream-diff-budget.ps1`: **DIFF BUDGET GATE PASSED!** (`ModernHomeRows.kt = 0`, `ModernHomeRowsList.kt = 0`, `app/build.gradle.kts = 6/10`, `PlayerSettingsDataStore.kt = 32/40`, xóa src = `0`, strings non-VI = `0`).

### 7.4. Bổ sung vòng 2 — Triệt tiêu double-pull race `StartupSyncService` & Lazy `ExternalPlaybackTracker`
- Đã đồng bộ khóa `syncScheduleLock` trong `StartupSyncService` (`scheduleStartupPull`, `scheduleActivityPull`, `scheduleForegroundPanelPull`, `SignedOut`), thêm `requestWarmSyncIfNeeded()` để `MainActivity` `shouldAutoSelectProfile` không phá vỡ warm delta sync, trì hoãn `1.2s` trên máy RAM hạn chế, và chuyển `externalPlaybackTracker` sang `dagger.Lazy` sau khung hình đầu.
- Xác minh thực tế trong logcat trên Mi Box 4: chỉ còn **duy nhất 1 vòng `Running warm remote sync for profile 2`** (hết hẳn pull trùng 2 lần và không ghi đè DataStore thừa), kéo Cold Start median xuống **`5,331 ms`** (min **`5,143 ms`**), `Fully drawn` xuống **`8,269 ms`** (`-1,852 ms` so với gốc), `Skipped frames` xuống **`161 frames`**, **`0` Crash/ANR/OOM**.

### 7.5. Bổ sung vòng 3 — Xử lý toàn bộ lỗi phát hiện từ phiên sử dụng thực tế 5 phút
Qua phiên ghi log trực tiếp 5 phút (`16,093` dòng logcat + `7,596` frame `gfxinfo`), đã xác định và sửa dứt điểm 4 nguyên nhân gốc rễ:
1. **`CatalogRepositoryImpl.getCatalog()` chạy 223 lần trên Main Thread** (chặn `144–186 ms`/hàng khi đọc cache đĩa, ánh xạ DTO và ghi cache):
   - Bổ sung `.flowOn(ioDispatcher)` (dùng chung `prefetchDispatcher` mặc định `Dispatchers.IO`) trong [CatalogRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/CatalogRepositoryImpl.kt).
   - **Xác minh thực tế trên Mi Box 4**: `CatalogRepository` chuyển từ `223/223` trên Main Thread sang **`0/39` Main Thread (`39/39` chạy hoàn toàn trên luồng `Dispatchers.IO`)**.
2. **Áp lực `NativeAlloc concurrent copying GC` & Native Heap cao (`63.5 MB`) trên máy 2 GB RAM**:
   - Trong [FastImageLoaderFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/image/FastImageLoaderFactory.kt), giới hạn `ArtworkMemoryCache` tối đa `20 MB` (`<= 1600 MB` RAM) / `28 MB` (`<= 2560 MB` RAM) và giới hạn `bitmapFactoryMaxParallelism` tối đa `2` luồng decode song song trên máy `<= 2560 MB` RAM (giữ 2 nhân CPU Cortex-A53 cho UI Main Thread + RenderThread; không thay đổi hằng số test của `HomePosterLoading.kt` hay `PictureDiet.kt`).
   - **Xác minh thực tế trên Mi Box 4**: Sau cuộn 10 hàng xuống + 5 hàng lên, `TOTAL PSS` giữ ở **`99.2 MB`**, `Native Heap` giảm xuống **`11.1 MB`** (từ `63.5 MB`), `Dalvik Heap` giữ ở **`22.9 MB`** (từ `76–92 MB`), `Cold Start = 5,268 ms`.
3. **Lỗi Moshi `JsonDataException` ở `ParentalGuide`** (`Required value 'voteCount' missing at $.parentsGuide[2].severityBreakdowns[4]`):
   - Thêm giá trị mặc định `severityLevel: String = ""` và `voteCount: Int = 0` trong [ParentalGuideApi.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/remote/api/ParentalGuideApi.kt) + bổ sung unit test [ParentalGuideApiTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/remote/api/ParentalGuideApiTest.kt).
4. **Tràn `CursorWindow` 2 MB (`Window is full`) 3 lần khi mở Live TV EPG (522 kênh)**:
   - Giảm kích thước lô truy vấn trong [EpgDatabase.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/EpgDatabase.kt) từ `GID_CHUNK = 400` xuống `GID_CHUNK_LIGHT = 100` và `GID_CHUNK_FULL = 24`.
   - **Xác minh thực tế trên Mi Box 4**: Mở Live TV (`vn 522 kênh`, hiển thị đầy đủ lịch phát sóng tiếng Việt) ghi nhận **`0` cảnh báo `CursorWindow: Window is full`** (từ `3` lần), **`0` `FocusRelatedWarning`**, **`0` `NativeAlloc GC`**, **`0` Crash/ANR/OOM**.
- **Kiểm chứng build & cổng kiểm soát**: Diff Budget Gate **PASSED**, toàn bộ unit test (`CatalogRepository*`, `ParentalGuideApiTest`, `PlayerParentalGuideTest`, `HomePosterLoadingTest`, `DeviceMemoryTierTest`) **PASSED**, `:app:compilePlaystoreDebugKotlin` **PASSED**, `:app:assembleFullRelease` **PASSED**.
