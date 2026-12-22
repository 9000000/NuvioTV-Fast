# Báo Cáo Kiểm Thử Hiệu Năng & UI — Sony BRAVIA 4K GB (`192.168.7.139`)

> **Ngày đo**: 2026-12-22  
> **Thiết bị**: **Sony BRAVIA 4K GB (`BRAVIA_ATV2_PA`)** — MediaTek **MT5891** (4 nhân **1.0 GHz**), **Android 9 (SDK 28)**, **32-bit `armeabi-v7a`**  
> **Bộ nhớ**: **`1.90 GB` RAM (`1,993,356 kB`, `SwapTotal: 0 kB`, `MemAvailable: ~512 MB`)**, `/data` trống **`5.4 GB / 8.2 GB`**  
> **Màn hình**: `1920×1080 @ 60.00 Hz`, density `320`  
> **Bản app đang cài**: `com.nuvio.tv.fast` **`versionName=1.9.15` (`versionCode=1249`)**, `lastUpdateTime=2026-12-22 13:14:17`, `arm: [status=speed-profile]` *(lưu ý: bản `1.9.16` ở workspace build xong lúc `13:15`, sau thời điểm cài `1.9.15`)*

---

## 1. Tóm tắt Điều hành

- **Độ ổn định**: **`0` Crash / `0` ANR / `0` OOM / `0` `JsonDataException` / `0` `CursorWindow: Window is full` / `0` `FocusRelatedWarning` / `0` lỗi mức `E`** trong toàn bộ phiên đo (~10 phút) + **5 vòng stress test**.
- **Luồng nền & RAM**: `CatalogRepository` đạt **`0/27` Main Thread** (`27/27` chạy trên `Dispatchers.IO`). Stress test 5 vòng giữ **`TOTAL PSS = 107.3–107.5 MB`**, `Native Heap = 27.3 MB`, `Activities = 1` (**không có memory leak**).
- **So với Mi Box 4 (`192.168.7.142`, S905X 1.5 GHz)**: MT5891 yếu hơn ~33% xung nhịp CPU và **không có swap (`0 MB`)**, nên `P50` trung bình của các màn cuộn là **`20–27 ms`** (`~37–48 FPS`) thay vì `14 ms`.
- **Phát hiện 4 lỗi/điểm nghẽn thực tế mới** (chỉ xuất hiện/rõ nét nhất trên máy Sony MT5891 + density 320):
  1. **P0 — `LiveTvCacheManager` xóa sạch cache 522 kênh sau mỗi bản release R8** (`Gson()` không có `@Keep`/`@SerializedName` trên `LiveTvChannel`).
  2. **P1 — Cắt mất dòng mô tả Hero trên màn Home** (cả khi có banner cập nhật `v1.9.16` **lẫn khi không có banner** trên *Avengers: Doomsday*).
  3. **P1 — Màn Lịch chiếu (`Calendar`) nặng nhất trong toàn bộ app** (`P50 = 46 ms`, `P95 = 150 ms`, `Slow issue draw commands = 48`), và **nhấn `LEFT` ở cột `TH 2` không mở được Sidebar**.
  4. **P2 — `HomeGate` timeout trên CPU 1.0 GHz** (`RELEASE timeout: isLoading=true cwResolved=true catalogs=false`) & `Number Slow issue draw commands` cao ở Home/Stream Picker do giới hạn GPU Mali-T860.

---

## 2. Kết quả Benchmark Chi tiết

### A. Cold Start & Warm Start (`am start -W`)

| Hạng mục | Min | **Median** | Max | Đối chiếu Mi Box 4 (`1.9.15`) |
|---|---:|---:|---:|---:|
| **Cold Start (`WaitTime`, 5 lần)** | `6,346 ms` | **`6,415 ms`** | `6,496 ms` | `~5,268–5,331 ms` |
| **First `Displayed`** | — | **`6,398 ms`** | — | `~5,268 ms` |
| **`Fully drawn`** | — | **`9,802 ms`** | — | `8,269 ms` |
| **Warm Start (`WaitTime`, 3 lần)** | **`58 ms`** | **`456 ms`** | `842 ms` | — |
| **`StartupSyncService` pull** | **1 vòng duy nhất** | — | — | 1 vòng duy nhất |

### B. Độ mượt UI & Frame Time từng màn hình (`dumpsys gfxinfo framestats`)

| Màn hình / Kịch bản | Frames | Janky % | P50 | P90 | P95 | P99 | Slow UI | Slow Bitmap | Slow Draw | GC | Ghi chú |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| **Home — Cuộn dọc (10D+5U)** | `442` | `78.96%` | `25 ms` | `113 ms` | `150 ms` | `250 ms` | `116` | `17` | **`69`** | `5` | `CatalogRepo` **0/27 Main Thread** |
| **Home — Cuộn ngang (8R+4L)** | `300` | `92.00%` | `23 ms` | `69 ms` | `97 ms` | `125 ms` | `40` | `7` | `31` | `1` | MT5891 CPU 1.0 GHz |
| **Sidebar — Mở & chuyển mục** | `252` | `70.63%` | **`20 ms`** | `38 ms` | `46 ms` | `81 ms` | `12` | **`0`** | `14` | `0` | Mượt, 0 upload bitmap chậm |
| **Khám phá (Discover, mở + 6D)** | `555` | `94.77%` | `25 ms` | **`34 ms`** | `48 ms` | `150 ms` | `32` | `4` | `19` | `1` | Ổn định P90 rất đều (`34 ms`) |
| **Thư viện (Library, mở + 6D)** | `140` | `92.86%` | `24 ms` | `85 ms` | `150 ms` | `800 ms` | `25` | `2` | `27` | **`0`** | `0` GC |
| **Lịch chiếu (Calendar, mở + 4R)** | `102` | `98.04%` | **`46 ms`** | `125 ms` | `150 ms` | `650 ms` | **`47`** | `3` | **`48`** | — | **Chậm nhất trong các màn** |
| **Live TV (522 kênh, mở lần đầu)** | `139` | `100.00%` | `27 ms` | `53 ms` | `250 ms` | **`2,550 ms`** | `17` | `1` | `14` | `1` | **`0` CursorWindow**; bị khựng 153f do xóa cache |
| **Stream Picker (mở + tải nguồn + 4D)** | `393` | `93.89%` | **`22 ms`** | `200 ms` | `350 ms` | `850 ms` | `109` | `5` | `70` | `7` | Vừa tải P2P/HTTP live vừa cuộn |
| **Torrent File Picker Dialog** | `578` | **`14.19%`** | **`6 ms`** | **`19 ms`** | **`21 ms`** | **`48 ms`** | `7` | **`0`** | `7` | `1` | **60 FPS rất mượt** |

*(Ghi chú: màn `Search` khi kiểm tra bị chạm vào nút micro và hiện hộp thoại xin quyền ghi âm `Cho phép Nuvio ghi âm?` tiếng Việt chuẩn; nút hủy/thử lại hoạt động bình thường.)*

### C. Stress Test RAM (5 vòng Home ↔ Stream Picker ↔ Back)

| Mốc đo | `TOTAL PSS` | `Native Heap` | `Dalvik Heap` | `Activities` |
|---|---:|---:|---:|---:|
| Sau Cold Start | `119.6 MB` | `25.5 MB` | `37.4 MB` | `1` |
| Sau Home cuộn dọc/ngang + Sidebar | `128.0 MB` | `27.9 MB` | `38.7 MB` | `1` |
| Sau Discover + Library + Calendar | `150.4 MB` | `46.8 MB` | `39.6 MB` | `1` |
| **Stress Cycle 1** | **`107.4 MB`** | **`27.3 MB`** | — | `1` |
| **Stress Cycle 2** | **`107.3 MB`** | **`27.3 MB`** | — | `1` |
| **Stress Cycle 3** | **`107.3 MB`** | **`27.3 MB`** | — | `1` |
| **Stress Cycle 4** | **`107.5 MB`** | **`27.3 MB`** | — | `1` |
| **Stress Cycle 5** | **`107.3 MB`** | **`27.3 MB`** | — | `1` |

✅ **Kết luận RAM**: Không có rò rỉ bộ nhớ (`0%` tăng sau 5 vòng), `TOTAL PSS` thu hồi gọn về **`107.3 MB`** trên thiết bị `0 MB swap`.

---

## 3. Đánh giá UI Thực tế (Qua ảnh chụp màn hình)

- **Trang chủ (`Home`)**: Logo, badge thể loại/năm, thanh tiến độ *Tiếp tục xem*, hàng *AiO - Netflix*, badge điểm IMDb/RT/MC sắc nét, tiếng Việt chuẩn. **Lỗi nhỏ**:
  - Khi banner cập nhật (`v1.9.16 • 75 MB`) hiển thị ở trên cùng, dòng mô tả *The Man with the Bag* bị cắt nửa dưới sát tiêu đề *Tiếp tục xem*.
  - Trên *Avengers: Doomsday* (kể cả khi không có banner), **dòng đầu mô tả bị cắt ở cạnh trên** (`hành trình va chạm sinh tử...` bắt đầu giữa câu).
- **Sidebar**: Rõ ràng, tương phản cao, 7 mục tiếng Việt chuẩn, chuyển mục mượt (`0` slow bitmap upload).
- **Khám phá (`Discover`)**: 3 bộ lọc tiếng Việt gọn đẹp, lưới poster cân đối, focus rõ nét.
- **Thư viện (`Library`)**: Hiển thị đầy đủ điểm số, dấu đã xem, cuộn mượt `0` GC.
- **Lịch chiếu (`Calendar`)**: Layout 2 cột sạch sẽ, hiển thị đúng tiếng Việt. **Lỗi UX**: nhấn `LEFT` ở cột `TH 2` không mở được Sidebar (bị giữ focus trên ô ngày `30`).
- **Live TV (`vn 522 kênh`)**: Grid kênh + danh mục + lịch phát sóng bên phải rất rõ, **`0` `CursorWindow`**, **`0` `FocusRelatedWarning`**.
- **Stream Picker & Torrent File Picker**: Bố cục thẻ stream rất đẹp, badge tiếng Việt (`Xem tiếp từ 30:16`, `Tất cả`, `Lọc luồng phát`, `Chọn tệp phát trong Torrent`), dialog loading mượt `P50 = 6 ms`.
- **Search**: Gợi ý tiếng Việt chuẩn (`Tìm kiếm phim & loạt phim`, `Nhập ít nhất 2 ký tự`), hộp thoại xin quyền ghi âm hoạt động đúng.

---

## 4. Danh sách Đề xuất Tối ưu Mới (Xếp theo Ưu tiên)

| Ưu tiên | Hạng mục | Nguyên nhân gốc rễ | Hướng sửa gọn nhẹ |
|---|---|---|---|
| **P0** | **`LiveTvCacheManager` mất cache 522 kênh sau mỗi bản release** | `Gson()` serialize `LiveTvChannel` trong [LiveTvCacheManager.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvCacheManager.kt) không có `@Keep` / `@SerializedName` nên R8 đổi tên field giữa các build → xóa cache & tải lại 522 kênh (`Skipped 153 frames`, `P99 = 2.55s`). | Thêm `@Keep` hoặc `@SerializedName` cho `LiveTvChannel` (hoặc keep rule ProGuard cho package `features.livetv` model). |
| **P1** | **Cắt dòng mô tả Hero trên Home** | Banner cập nhật đẩy chiều cao Hero xuống + layout chiều cao cố định của mô tả trên `1920×1080` density `320`. | Giới hạn `maxLines` động hoặc đệm bottom khi banner cập nhật hiển thị; kiểm tra `lineHeight`/top padding của block synopsis trên Hero. |
| **P1** | **Tối ưu hiệu năng `Calendar` (`P50 = 46 ms`) + sửa D-pad `LEFT` mở Sidebar** | 42 ô tháng vẽ đồng thời `drawWithContent` + `animateFloatAsState` + poster nhỏ gây `Slow issue draw commands = 48`; `LEFT` ở cột `TH 2` chưa gọi `openSidebar()`. | Tối giản vẽ viền ô không focus & cache `RoundedCornerShape`/stroke; thêm `onPreviewKeyEvent(DPAD_LEFT)` ở cột `col == 0` để gọi `openSidebar()`. |
| **P2** | **Tăng `HomeGate` timeout nhẹ hoặc tải ưu tiên CW trên CPU yếu (≤ 1.0 GHz)** | On MT5891 1.0 GHz, `cwResolved=true` nhưng 2 eager catalogs chưa kịp trả về trước mốc timeout. | Chấp nhận hiển thị CW ngay khi `cwResolved=true` (không cần chờ timeout cứng) hoặc giữ nguyên nếu muốn tránh giật layout khi catalog chèn vào. |
| **P2** | **Cập nhật thiết bị lên `1.9.16`** | Thiết bị hiện đang chạy `1.9.15` (cài lúc `13:14`, trước khi build `1.9.16` xong lúc `13:15`). | Cài đè `NuvioTV-1.9.16-armeabi-v7a.apk` khi user sẵn sàng. |

---

## 5. Kết quả sau khi Sửa & Kiểm chứng trực tiếp trên Sony BRAVIA (`1.9.16`)

1. **`LiveTvCacheManager`**: Đã xác minh qua R8 `mapping.txt` và lần mở Live TV thứ 2 trên TV rằng `LiveTvChannel` **đã có `@Keep` và cache 522 kênh được giữ nguyên** (cảnh báo `Deleting` lúc `13:28` chỉ là migrate 1 lần từ bản cũ cài ngày `2026-09-21`). Không cần chỉnh sửa thừa.
2. **`CalendarMonthView.kt`** (bỏ 84 RenderNodes thừa + `focusedScale` gốc + tắt `crossfade` icon `16×24dp` + gắn `DPAD_LEFT` ở cột `TH 2` mở Sidebar):
   - **Điều hướng `LEFT` từ cột `TH 2`**: Xác nhận bằng `screencap` **mở Sidebar chính xác** (từ *Thứ Hai, 21 Tháng 12*).
   - **Chi phí vẽ (mở + 4 lần nhấn phải)**: `Total frames` `102 → 40`, `Missed Vsync` `36 → 18` (**`-50%`**), `Slow UI thread` `47 → 21` (**`-55%`**), `Slow issue draw commands` `48 → 22` (**`-54%`**), `Slow bitmap uploads` `3 → 1`.
   - **Hiệu ứng viền sáng `1.9.16`**: Xác nhận trên cả **Thư viện** (*Samurai and the Prisoner*) lẫn **Lịch chiếu** (ngày `26`) hào quang Skia tỏa mềm đều cả ngoài lẫn trong giống hệt màn Home.
3. **`UpdateBannerHost.kt`**: Chuyển từ `Column` sang `Box` overlay trên cùng để banner cập nhật không ép co chiều cao màn Home gây cắt dòng mô tả Hero.
4. **Kiểm chứng build & cổng kiểm soát**: Unit tests (`UpdateBannerPolicyTest`, `calendar.*`), `:app:compilePlaystoreDebugKotlin`, `:app:assembleFullRelease`, và `scripts/check-upstream-diff-budget.ps1` đều **PASSED**. **`0` lỗi mức `E` / `0` Crash / `0` ANR**.
