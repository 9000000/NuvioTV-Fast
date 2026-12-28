# PLAN: Chống Nháy Hình Nền Màn Home — Giữ Nguyên Khi Di Chuyển, Chỉ Đổi Sau 1 Giây Dừng Lại

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh mục tiêu**: `tet1` (`NuvioTV-Fast`, `v1.9.16`)  
> **Trạng thái**: Chờ duyệt phương án (chưa chỉnh sửa mã nguồn)

---

## 1. Kết quả Khảo sát Thực tế — Tại sao hình nền hiện bị chuyển ngay & nháy?

Qua kiểm tra luồng cập nhật Hero trên **Modern Home (Native Leanback)**, phát hiện **4 nguyên nhân gốc rễ**:

1. **`isRapidHorizontalNav` KHÔNG BAO GIỜ được kích hoạt trên Modern Home Leanback**:
   - Trong [FastModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt), callback `onRapidHorizontalNavChange` hoàn toàn **chưa được gọi** (chỉ gọi trong fallback Compose [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt#L412)).
   - Do đó `isRapidHorizontalNav.value` **luôn bằng `false`**, khiến `heroSceneStateLambda()` truyền thẳng URL hình nền mới vào `ModernHeroMediaLayer` ở **mỗi lần bấm phím D-pad**.
2. **Độ trễ cũ chỉ `400–450 ms` và bỏ sót di chuyển thường / di chuyển dọc**:
   - `MODERN_HERO_FOCUS_DEBOUNCE_MS = 450L` trong [ModernHomeModels.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeModels.kt#L34) chỉ áp dụng khi nhấn cực nhanh (2 phím liên tiếp `< 130 ms` trong cùng 1 hàng).
   - Khi bấm phím `LEFT / RIGHT / UP / DOWN` nhịp bình thường (`200–700 ms`/phím), hình nền đổi ngay lập tức theo từng poster.
3. **Crossfade chạy TRƯỚC khi ảnh mới tải xong (gây nháy tối / flash)**:
   - Tại [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt#L380-L398), `LaunchedEffect(imageModel)` lập tức gọi `slotController.applyTransition(...)` và animate `backdropBlend` sang slot mới **ngay cả khi ảnh mới chưa giải mã xong**. Nếu ảnh chưa có trong cache RAM, hình nền cũ mờ đi trước → lộ nền tối → ảnh mới bật lên (**nháy**).
4. **Nháy kép do `enrichmentActive` / `activeRowFallbackBackdrop`**:
   - Khi chuyển sang poster mới đang chờ lấy metadata đầy đủ (`enrichmentActive == true`), `resolvedHeroState` trong [ModernHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeContent.kt#L793-L809) có thể tạm rơi về `poster` hoặc `activeRowFallbackBackdrop`, rồi lại đổi lần 2 sang `backdropUrl` thật.

```mermaid
flowchart LR
    K["Bấm phím DPAD Trái/Phải/Lên/Xuống"] --> A["Hủy timer cũ ngay lập tức (giữ nguyên hình nền hiện tại)"]
    A --> B{"Đang tiếp tục bấm?"}
    B -- "Có" --> A
    B -- "Không — dừng đủ 1.000 ms" --> C["Chờ ảnh mới decode xong ngầm (không làm mờ ảnh cũ)"]
    C -- "Tải lỗi / hủy do bấm tiếp" --> D["Giữ nguyên hình nền hiện tại (0 nháy)"]
    C -- "Ảnh mới sẵn sàng" --> E["Crossfade mượt 350–400 ms sang hình nền mới"]
```

---

## 2. Mục tiêu (Clear Goals)

1. **Giữ nguyên hình nền hiện tại** suốt thời gian người dùng đang bấm/giữ phím `LEFT`, `RIGHT`, `UP`, `DOWN` (không đổi, không mờ, không nháy).
2. **Đếm đúng `1.000 ms` kể từ lần di chuyển cuối cùng** — nếu đang dừng ở poster A, sang B (`0.3s`), sang C (`0.6s`) thì timer reset về `1.000 ms` tính từ lúc focus tới C; chỉ sau `1.000 ms` đứng yên tại C mới chuyển sang hình nền của C.
3. **Cold Start mượt**: poster đầu tiên khi mới mở app (`settledBackdrop == null`) **hiện ngay**, không bị chờ 1 giây màn hình đen.
4. **Không nháy khi mạng chậm**: nếu hết `1.000 ms` nhưng ảnh nền mới chưa tải xong, **giữ nguyên ảnh cũ** cho đến khi ảnh mới sẵn sàng trong bộ nhớ rồi mới crossfade mượt (0 flash tối, 0 nháy kép).
5. **Tối ưu GPU/RAM cho TV Box yếu (Mi Box 4 & Sony BRAVIA MT5891)**: khi cuộn nhanh qua 10 poster sẽ **không tốn bandwidth/CPU decode 9 ảnh nền trung gian**, giảm mạnh `NativeAlloc GC` và `Slow bitmap uploads`.
6. **Tuân thủ 100% Diff Budget Gate** (`ModernHomeRows.kt = 0/0`, `ModernHomeRowsList.kt = 0/0`).

---

## 3. Thiết kế Kỹ thuật & Chuỗi Phụ thuộc

### Tầng 1 — Pure Debounce + Settle State (`ModernHomeHero.kt`)
- Hằng số: `internal const val HERO_BACKDROP_SETTLE_DELAY_MS = 1_000L`.
- Trong `ModernHeroMediaLayer`:
  - Theo dõi `candidateBackdrop = if (rawBackdrop != null && !enriching) rawBackdrop else null`.
  - Lưu `settledBackdrop` (khởi tạo từ `HeroBackdropState.lastDisplayedUrl ?: candidateBackdrop` để giữ mượt khi quay lại từ màn Chi tiết).
  - Trong `LaunchedEffect(candidateBackdrop)`:
    - Nếu `candidateBackdrop == null`: giữ nguyên `settledBackdrop` (đang enrich hoặc đang chuyển hàng — không nháy sang fallback).
    - Nếu `settledBackdrop == null`: gán ngay `settledBackdrop = candidateBackdrop` (lần render đầu khi mở Home).
    - Nếu `candidateBackdrop == settledBackdrop`: không làm gì (trường hợp user bấm sang B rồi quay lại A trước 1 giây → hủy timer, ảnh A đứng yên tuyệt đối!).
    - Ngược lại: `delay(HERO_BACKDROP_SETTLE_DELAY_MS)` → chỉ khi vẫn chưa bị hủy mới gán `settledBackdrop = candidateBackdrop`.
  - *(Xử lý edge case enrichment)*: nếu người dùng dừng trên poster B mà metadata enrich xong sau `0.2s` (tổng thời gian từ lúc dừng mới `0.2s`), nếu reset lại full `1.0s` thì thành `1.2s`. Để chuẩn xác đúng `1.0s`, có thể tính dựa trên `lastFocusChangedAtMs` (hoặc dùng `remaining = (1_000L - elapsed).coerceAtLeast(0L)`). **Ưu tiên dùng `remaining` nếu theo dõi `focusChangeNonce`, hoặc giữ `LaunchedEffect(candidateBackdrop)` thuần nếu user chọn chỉ sửa gọn 1 file `ModernHomeHero.kt`.**

### Tầng 2 — Chờ Ảnh Mới Load Xong Rồi Mới Crossfade (`ModernHomeHero.kt`)
- Hiện tại `slotController.applyTransition` gọi `animateBlend(...)` ngay lập tức sau khi gán `newModel` vào slot ẩn.
- Thay đổi: khi `plan.writeSlot != null` (ảnh mới chưa có sẵn ở 2 slot A/B), **tải ngầm vào slot ẩn với `alpha = 0f`** (giữ slot cũ ở **`alpha = 1f`**), chờ `onSuccess` của slot ẩn (hoặc `isLoaded`) qua `snapshotFlow`, **rồi mới chạy `animateBlend(...)` (`tween(overlay)` ~350–400 ms)**.
  - Nếu người dùng bấm phím khác giữa lúc đang tải ngầm → `LaunchedEffect` tự hủy, slot cũ vẫn nguyên `100%` độ sáng.
  - Nếu ảnh mới lỗi (`onError`) → dừng transition, giữ nguyên slot cũ (không nháy đen).
- **Quan trọng**: giữ nguyên chữ ký & hành vi của `planHeroBackdropSlotTransition(...)` và `HeroBackdropSlotController` hiện có để **100% test trong [ModernHomeHeroBackdropSlotTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/ModernHomeHeroBackdropSlotTest.kt) giữ nguyên GREEN**.

### Tầng 3 — Giữ nguyên `HeroBackdropState` khi Back vào Chi tiết
- `HeroBackdropState.update(settledBackdrop)` chỉ cập nhật khi `settledBackdrop` thực sự hiển thị (hoặc giữ nguyên URL hiện tại nếu chưa hết 1 giây), đảm bảo chuyển cảnh sang màn Chi tiết không bị lệch.

---

## 4. Rủi ro & Lưu ý

> [!IMPORTANT]
> **Không chạm `FastModernHomeRowsList.kt` hay `ModernHomeRows*.kt`**:
> Toàn bộ logic debounce + preload gate đặt gọn trong **`ModernHomeHero.kt`** (và unit test mới), nên hoạt động đồng thời cho **cả Modern Home Native Leanback lẫn Compose fallback**, không xung đột với `ModernHomeRows.kt` (`0/0` budget) hay `ModernHomeRowsList.kt` (`0/0` budget).

> [!WARNING]
> **Tương tác với Trailer nền Hero**:
> Nếu người dùng bật trailer tự phát trên Hero (`shouldPlayHeroTrailer`), khi dừng 1 giây hình nền chuyển mượt, trailer nền vẫn giữ cơ chế chờ `isReadyForRelease` hiện có (không bị kẹt hoặc mất đồng bộ).

---

## 5. Phân công & Lộ trình Triển khai

| Task ID | File | Nội dung |
| :--- | :--- | :--- |
| **`HERO-01`** | `ModernHomeHero.kt` | Tách pure helper `resolveBackdropSettleDelayMs(...)` + thêm debounce `1_000L` ms cho `candidateBackdrop` (hiện ngay nếu `settledBackdrop == null`, giữ nguyên khi `enriching == true` hoặc đang di chuyển). |
| **`HERO-02`** | `ModernHomeHero.kt` | Thêm cổng chờ `slotLoaded` trước khi gọi `animateBlend(...)` trong `ModernHeroMediaLayer` (chỉ crossfade sau khi ảnh mới decode xong; lỗi/hủy → giữ ảnh cũ). |
| **`HERO-03`** | `ModernHeroBackdropSettleTest.kt` | Unit test kiểm tra: cold start (`0 ms`), bấm liên tiếp reset timer (`1_000 ms`), quay lại ảnh cũ trước 1s (no-op), đang `enriching` (giữ ảnh cũ), và chờ load xong mới crossfade. |
| **`HERO-04`** | Build & Verify | Chạy Diff Budget Gate → `testFullDebugUnitTest` (`ModernHero*`, `ModernHomeHeroBackdropSlotTest`) → `compilePlaystoreDebugKotlin` → `assembleFullRelease`. |
| **`HERO-05`** | Live Test trên TV | Cài đè lên **Sony BRAVIA 4K GB (`192.168.7.139`)** / **Mi Box 4**, bấm `RIGHT` 6 lần liên tiếp kiểm chứng hình nền **đứng yên không nháy**, dừng 1 giây kiểm chứng **chuyển mượt** + đo giảm `NativeAlloc GC` và `Slow bitmap uploads`. |

---

## 6. Tiêu chí Nghiệm thu (Verification Plan)
- Bấm `LEFT`/`RIGHT`/`UP`/`DOWN` liên tiếp mỗi `300–600 ms`: hình nền **đứng yên 100%**, không nháy, không mờ, không đổi sang fallback.
- Dừng tay trên poster mới: **đúng `1 giây` sau** mới bắt đầu crossfade mượt sang hình nền poster đó (không nháy đen kể cả khi mạng chậm).
- Quay lại poster đang hiển thị trước khi đủ 1 giây: hình nền **không nháy, không tải lại**.
- Cold Start mở Home: hình nền đầu tiên hiện ngay, không phải chờ 1 giây trống đen.
- Unit test + `playstoreDebug` + `fullRelease` + Diff Budget Gate: **TẤT CẢ PASSED**.

---

## 7. Cần bạn xác nhận trước khi sửa code
1. **Tiêu đề & mô tả phim (Hero text)** trên màn Home: Bạn muốn **chỉ hình nền chờ 1 giây** (tiêu đề/mô tả đổi ngay khi bấm), hay **cả hình nền lẫn tiêu đề/mô tả đều chờ 1 giây**?
2. **Phạm vi màn Home**: Bạn đang dùng **Modern Home** — có muốn áp dụng tương tự `1 giây` cho **Classic Home / Grid Home** (nền gradient/backdrop) luôn không?
