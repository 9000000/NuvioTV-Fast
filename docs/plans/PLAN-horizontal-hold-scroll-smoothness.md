# PLAN: Triệt tiêu hoàn toàn lỗi giật/khựng khi giữ phím Trái/Phải trên Home

## 1. Bối cảnh & Bằng chứng điều tra (Phase 1 Discovery)

Qua 3 vòng trace `HScrollTrace` trực tiếp trên MuMu (`127.0.0.1:16416`, lưu tại `log.txt`) kết hợp phân tích bytecode `androidx.leanback.widget.GridLayoutManager`, toàn bộ chuỗi nguyên nhân đã được cô lập với bằng chứng 100%:

### Các lỗi đã bắt được & đã vá trong working tree
1. **Regression commit `0bc5e7b4c`** (`ModernInteropHorizontalGridView.kt`): khối dọn dẹp `SCROLL_STATE_IDLE` bị bọc nhầm thêm 1 lớp `if (isReturningToFirstActive())`, khiến `isHoldingHorizontalKey`, `pendingTargetPosition`, `onScrollSettled()` không bao giờ chạy khi cuộn thường. → **Đã vá**.
2. **Stale `requestChildFocus` posted lambda** (`ModernInteropHorizontalGridView.kt` & `InteropHorizontalGridView.kt`): khi `isBusyLayout == true`, `requestChildFocus(card_cũ)` bị `post` sang message sau; lúc chạy người dùng đã sang `card_mới`, khiến `GridLayoutManager.onRequestChildFocus(card_cũ)` gọi `smoothScrollBy(-189, 0)` kéo cả hàng **cuộn ngược đúng 1 poster** (`dx = -14..-23px` × 8 frame = `-170..-189px`). → **Đã vá**, kết quả vòng FIX3 xác nhận:
   - `CALL_REVERSE_SMOOTH_BY = 0`
   - `REVERSE_DX = 0`
   - `SKIP_BACKWARD_GLITCH = 0`
   - `SKIP_STALE_REQUEST_CHILD_FOCUS = 7` (chặn được cả 7 lần).
3. **Stale Compose `initialFocusPosition`** (`LeanbackModernRow.kt:444`): khi row mất focus, state Compose bị trễ gọi `setSelectedPosition(9)` kéo ngược row đang ở `11` về `9` rồi nhảy lại `11`. → **Đã vá** bằng guard `!initialScrollApplied`.

### Nguyên nhân gốc còn lại trong vòng FIX3 (tái hiện đúng 7/7 lần)
> [!IMPORTANT]
> Trong bytecode `androidx.leanback.widget.GridLayoutManager.scrollToSelection(pos, sub, smooth=true, extra)` (`leanback-grid-1.0.0`):
> - **Line 36**: chỉ vào fast-path mượt `scrollToView(view, true)` khi `!isSmoothScrolling() && !mBaseGridView.isLayoutRequested()`.
> - **Line 136**: chỉ vào `startPositionSmoothScroller(pos)` khi `smooth && !mBaseGridView.isLayoutRequested()`.
> - **Line 278–308**: BẤT KỲ khi nào `mBaseGridView.isLayoutRequested() == true`, Leanback **bỏ qua hoàn toàn smooth scroll**, đặt `mFocusPositionOffset = Integer.MIN_VALUE`, bật cờ `PF_FORCE_FULL_LAYOUT (256)` và gọi `requestLayout()`.

Trên thực tế khi giữ phím Trái/Phải trong `log.txt` (`09:00:11.057`, `11.360`, `12.976`, `38.808`, `39.112`, `41.041`, `41.345`):
- Coil decode xong poster ở mép hàng gọi `posterImage.setImageDrawable(...)` (plain `ImageView` gọi `requestLayout()` mỗi khi intrinsic size đổi từ `-1` sang bitmap thật) và các overlay trong card đổi `View.VISIBLE ↔ View.GONE` (`fallbackTitleText`, `watchedBadgeView`, `progressBar`).
- Mọi `requestLayout()` này dội ngược lên `ModernInteropHorizontalGridView` làm `isLayoutRequested() == true` liên tục cứ mỗi 2–3 poster (càng nặng hơn khi `backdropExpandEnabled = true` đặt `setHasFixedSize(false)`).
- Đúng lúc đó key repeat gọi `setSelectedPositionSmooth(target)` → rơi thẳng vào **line 278 (`PF_FORCE_FULL_LAYOUT`)** → cắt ngang `ViewFlinger` (`scrollState = 0`), relayout/teleport toàn bộ hàng trong 1 frame, đóng băng 145ms không cuộn (`scrollState = 0`), rồi nhịp kế tiếp giật vọt 2 card cùng lúc — mắt nhìn thấy hàng bị khựng/giật lùi nhịp liên tục!

> [!WARNING]
> **Ràng buộc Diff Budget Gate bắt buộc tuân thủ:**
> - `ModernHomeRows.kt`: 0 dòng diff
> - `ModernHomeRowsList.kt`: 0 dòng diff
> - `PlayerSettingsDataStore.kt`: ≤ 40 dòng (hiện 36/40 — không đụng thêm)
> - `Deleted files under app/src/`: 0
> - Không sửa `strings.xml` ngoài EN/VI
> - Xóa sạch mọi log `HScrollTrace` tạm trước khi chốt (`debug.md` Rule 3).

---

## 2. Mục tiêu rõ ràng (Goals)

1. **Triệt tiêu nguồn `requestLayout()` thừa khi cuộn ngang** trong `LeanbackModernRowAdapter.kt` (và kiểm tra tương đương trên Classic nếu có).
2. **Chặn triệt để bẫy `PF_FORCE_FULL_LAYOUT` của Leanback** khi `isLayoutRequested == true` (kể cả lúc phân trang `AppendAndChange` thêm 20 mục mới) trong `ModernInteropHorizontalGridView.kt` và `InteropHorizontalGridView.kt`.
3. **Đảm bảo tốc độ & nhịp cuộn liên tục 60fps** không bị cắt ngang giữa chừng, không giật ngược, không đóng băng `scrollState=0` giữa lúc đang giữ phím, cả khi đi sang phải lẫn sang trái.
4. **Dọn sạch toàn bộ debug log `HScrollTrace`**, khóa hồi quy bằng unit test trong `LeanbackCoreOptimizationTest.kt`, pass cả `fullDebug` + `playstoreDebug` + `check-upstream-diff-budget.ps1`, và cập nhật `ERRORS.md`.

---

## 3. Chuỗi phụ thuộc (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Chặn requestLayout thừa trong Card (FixedSizeImageView + INVISIBLE)"] --> P2["Phase 2: Chặn bẫy PF_FORCE_FULL_LAYOUT trong GridView"]
    P2 --> P3["Phase 3: Verify trực tiếp trên MuMu (0 teleport, 0 reverse)"]
    P3 --> P4["Phase 4: Xóa HScrollTrace + Unit Tests + Diff Budget + Build sạch"]
```

---

## 4. Kế hoạch thực hiện chi tiết (Phase-by-Phase)

### Phase 1 — Chặn `requestLayout()` thừa từ poster & overlay khi cuộn ngang
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt`
- **Thay đổi**:
  1. Tạo lớp nội bộ nhỏ `FixedSizePosterImageView(context) : ImageView(context)` cho `posterImage`, `backdropImage`, `trailerCoverImage`:
     - Vì các view này luôn `MATCH_PARENT × MATCH_PARENT` trong `mediaClipContainer` với `scaleType = CENTER_CROP`, kích thước layout **không bao giờ phụ thuộc** vào kích thước bitmap nội tại.
     - Override `requestLayout()`: nếu view đã có kích thước (`width > 0 && height > 0`) và không đang bị `forceLayout` từ cha (cờ `suppressImageRequestLayout` khi `setImageDrawable`/`setImageBitmap`), chỉ gọi `invalidate()` thay vì đẩy `requestLayout()` lên `HorizontalGridView`.
  2. Chuyển đổi visibility của các overlay cố định bên trong `cardContainer` (`fallbackTitleText`, `watchedBadgeView`, `progressBar`, `emojiCoverView`) sang dùng `View.INVISIBLE` thay vì `View.GONE` (chỉ đặt khi giá trị thay đổi) để chuyển ẩn/hiện khi Coil tải xong chỉ gây `invalidate()`, **không bao giờ** kích hoạt `requestLayout()`.
  3. Giữ nguyên `View.GONE` cho `titleText` ngoài `cardContainer` (ảnh hưởng chiều cao `WRAP_CONTENT` của `root` khi `showLabels = false`), nhưng chỉ gán khi giá trị visibility thực sự thay đổi.

### Phase 2 — Bảo vệ `dispatchSelectedPosition` khỏi bẫy `PF_FORCE_FULL_LAYOUT`
- **Files**:
  - `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt`
  - `app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt`
- **Thay đổi**:
  1. Khi `dispatchSelectedPosition(target, smooth = true)` được gọi lúc `isLayoutRequested == true` (ví dụ đúng frame vừa `AppendAndChange` sau `skip=20`/`skip=40`):
     - **Không** gọi ngay `setSelectedPositionSmooth(target)` vào nhánh `PF_FORCE_FULL_LAYOUT` (line 278).
     - Thay vào đó giữ `pendingTargetPosition = target` và lên lịch thực thi đúng 1 lần sau khi layout pass hiện tại kết thúc (`doOnNextLayout` / `OnLayoutChangeListener` một lần, có token chống stale) → lúc đó `isLayoutRequested == false` và `findViewByPosition(target) != null`, Leanback đi thẳng vào fast-path `scrollToView(view, true)` mượt 140ms!
     - Nếu trong lúc chờ 1 frame có key repeat mới nâng `pendingTargetPosition` lên `target + 1`, callback tự đọc `pendingTargetPosition` mới nhất (không bao giờ nhảy về `target` cũ).
  2. Đảm bảo `onScrollStateChanged(SCROLL_STATE_IDLE)` chỉ dọn `isHoldingHorizontalKey` / `pendingTargetPosition` / `activeHorizontalMove` khi thực sự idle (không phải lúc đang dispatch hoặc mid-hold trong cửa sổ `activeHorizontalMoveDeadlineMs`).
  3. Kiểm tra thêm `ACTION_DOWN` khi `isHoldingHorizontalKey == true`: nếu `anchorPos` và `pendingTargetPosition` trùng và `scrollState == SCROLL_STATE_SETTLING`, đảm bảo `computeNextHorizontalTargetPosition` luôn tịnh tiến đều, không bị rớt nhịp.

### Phase 3 — Kiểm chứng trực tiếp trên MuMu
- Build `:app:assembleFullDebug`, cài đè lên MuMu (`127.0.0.1:16416`), giữ tạm log gọn `HScrollTrace` (thêm 1 dòng đếm `DEFER_SMOOTH_LAYOUT_REQ` và `PF_FORCE_FULL_LAYOUT_CHECK`) để kiểm chứng:
  - Giữ **Phải** liên tục qua 30–40 poster (qua các mốc `skip=20`, `skip=40`).
  - Giữ **Trái** liên tục từ poster 20 về 0.
  - Đổi sang 3–4 hàng khác nhau, kiểm tra cả hàng Continue Watching và Catalog.
  - Kiểm tra trong `log.txt`:
    - `REVERSE_DX == 0`
    - `CALL_REVERSE_SMOOTH_BY == 0`
    - `SKIP_STALE_REQUEST_CHILD_FOCUS == 0`
    - `scrollState=0` bất thường giữa lúc giữ phím + rớt `scrollState=2` == `0`.

### Phase 4 — Dọn dẹp, Unit Test, Diff Budget & Final Build
- **Cleanup** (`debug.md` Rule 3): xóa 100% các lệnh `Log.d("HScrollTrace", ...)` trong:
  - `ModernInteropHorizontalGridView.kt`
  - `LeanbackModernRowAdapter.kt`
  - `LeanbackModernRow.kt`
- **Regression Tests** (`LeanbackCoreOptimizationTest.kt`):
  - Test `FixedSizePosterImageView` chặn `requestLayout()` khi set drawable lúc đã có kích thước.
  - Test `ModernInteropHorizontalGridView` và `InteropHorizontalGridView` hoãn `setSelectedPositionSmooth` khi `isLayoutRequested == true` và bỏ qua stale `requestChildFocus`.
- **Verification Gates** (chạy tuần tự, không chạy song song 2 flavor):
  1. `.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.ui.leanback.*"`
  2. `.\gradlew.bat :app:compilePlaystoreDebugKotlin`
  3. `.\gradlew.bat :app:assembleFullDebug` + cài bản sạch lên MuMu
  4. `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` → phải `PASSED`
  5. Cập nhật báo cáo lỗi gốc & phòng ngừa vào `ERRORS.md` và cập nhật `walkthrough.md`.

---

## 5. Phân công & Kiểm duyệt (Phase 3 & 4)

| ID | Hạng mục | File chính | Trạng thái |
|---|---|---|---|
| `HS-1` | `FixedSizePosterImageView` + `View.INVISIBLE` cho overlay trong card | `LeanbackModernRowAdapter.kt` | Done |
| `HS-2` | Hoãn `setSelectedPositionSmooth` khi `isLayoutRequested == true` (Modern + Classic) | `ModernInteropHorizontalGridView.kt`, `InteropHorizontalGridView.kt` | Done |
| `HS-3` | Verify trên MuMu với log đếm | `log.txt` | Done |
| `HS-4` | Xóa sạch `HScrollTrace` + thêm Unit Tests + chạy Diff Budget + build sạch | `LeanbackCoreOptimizationTest.kt`, `ERRORS.md` | Done |

### Tiêu chí nghiệm thu (Sign-off)
- Giữ Trái/Phải liên tục 40+ mục mượt đều, **0 lần giật ngược / khựng nhảy nhịp**, kể cả lúc `skip=20`/`skip=40` tải xong.
- Viền **Lấp lánh lăng kính** (`Cài đặt → Tiện ích mở rộng → Giao diện nhanh & Tùy biến → Kiểu viền`) hoạt động bình thường, không hồi quy mở rộng poster sau 2s và phát trailer Home.
- Toàn bộ unit test + `compilePlaystoreDebugKotlin` + `check-upstream-diff-budget.ps1` đều **PASS**.
