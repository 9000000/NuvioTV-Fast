# PLAN: Chẩn đoán ADB & Sửa triệt để lỗi bấm Back trên Home bị quay về poster cũ

> [!IMPORTANT]
> **Trạng thái môi trường thực tế đã xác nhận qua ADB:**
> - Thiết bị MuMu `127.0.0.1:16416` đã kết nối.
> - Đang có 2 package cài trên máy:
>   - `com.nuvio.tv.debug` (`versionCode=1242`, `versionName=1.9.7`, `lastUpdateTime=2026-12-14 09:18:43`) — **đang được người dùng mở để test** (đã chứa commit `52880f0f8`).
>   - `com.nuvio.tv.fast` (`versionCode=1242`, `versionName=1.9.7`, `lastUpdateTime=2026-12-14 08:26:46`) — bản release cũ, **chưa có** các commit sửa Back (`f6bf1e060`, `63f0bf851`, `6a38ce31a`, `52880f0f8`).
> - Phiên ghi `adb logcat` nền đã được khởi động và đang ghi vào:
>   `C:\Users\NongTuan\.gemini\antigravity\brain\23bb3f33-3c13-466c-a6d4-aff1cccafba1\scratch\back_bug_logcat.txt`

> [!WARNING]
> **Giới hạn của log hiện tại:**
> Trong `ModernInteropHorizontalGridView.kt` và `FastModernHomeRowsList.kt` hiện **chưa có `Log.d` nào** cho sự kiện `KEYCODE_BACK`, `onNavigateBack`, `returnToFirstItem`, `onChildViewHolderSelected`, `restoredPosition` hay `focusedItemByRowMap`. Vì vậy logcat hiện tại chỉ bắt được `HomeGate`, `InputDispatcher`, `WindowManager` và crash `AndroidRuntime` — cần thêm log `BackTrace` tạm thời (ở Phase 1 sau khi duyệt kế hoạch) để xác định chính xác nhánh race condition nào đang xảy ra trước khi sửa code.

---

## 1. Mục tiêu rõ ràng
1. Thu thập chính xác chuỗi sự kiện `ACTION_DOWN`/`ACTION_UP` phím `Back`, trạng thái `holderPos`, `selectedPosition`, `restoredPosition`, `pendingTargetPosition`, `focusedItemByRowMap[rowKey]`, `navTargetRowKey` và `activeRowKey` khi tái hiện lỗi trên `com.nuvio.tv.debug`.
2. Sửa đúng nguyên nhân gốc để:
   - Bấm **Back 1 lần** khi đang ở poster `index > 0` luôn cuộn & focus chắc chắn về **poster đầu tiên (`index = 0`) của đúng hàng hiện tại** và **không bao giờ bật ngược về poster cũ** (kể cả khi item `0` đã bị recycle khỏi màn hình, khi cuộn nhanh, hoặc sau khi đóng/mở Sidebar).
   - Bấm **Back khi đang ở poster `index = 0`** mở Sidebar đúng 1 lần (không double-fire).
   - Bấm **Back lần 2 nhanh** trong `2000ms` mới thoát app.
3. Gỡ sạch toàn bộ log tạm `BackTrace`, tuân thủ `scripts/check-upstream-diff-budget.ps1` (`ModernHomeRows*.kt = 0`).

---

## 2. Các nghi phạm chính đã khoanh vùng trong mã nguồn (`HEAD`)

| # | Vị trí mã nguồn | Kịch bản lỗi có thể xảy ra |
| :--- | :--- | :--- |
| **1** | `ModernInteropHorizontalGridView.kt:340-361` (`returnToFirstItem`) | Khi item `0` nằm ngoài màn hình (`findViewHolderForAdapterPosition(0) == null`), `setSelectedPosition(0)` chạy bất đồng bộ nhưng `dispatchItemFocused(0, ...)` lại cập nhật sớm `activeItemIndex = 0` trong khi focus thực tế của `HorizontalGridView` vẫn nằm ở poster cũ. |
| **2** | `ModernInteropHorizontalGridView.kt:100`, `471`, `728` + `495-508` | `globalFocusListener`, `onScrollStateChanged(IDLE)` hoặc `onFocusChanged(gainFocus = false)` có thể xóa `pendingTargetPosition = NO_POSITION` trước khi item `0` layout/focus xong. Khi đó `onChildViewHolderSelected` coi `isIntermediateWhilePending == false`, ghi đè ngược `restoredPosition` về poster cũ (`N`) và đẩy lại `focusedItemByRowMap[rowKey] = N`. |
| **3** | `ModernInteropHorizontalGridView.kt:557-610` (`requestFocus`) | Nếu `pendingTargetPosition` bị xóa sớm khi `selectedPosition` vẫn là `N`, `requestFocus()` chọn lại `selectedPosition` (poster cũ) thay vì `0`. |
| **4** | `LeanbackModernRow.kt:431-441` + `FastModernHomeRows.kt:304` | Mỗi lần `LeanbackModernRow` recompose, `gridView.restoredPosition = initialFocusPosition` ghi đè trực tiếp lên `gridView.restoredPosition`. Nếu `focusedItemByRow[rowKey]` vừa bị callback cũ ghi lại `N`, nó kéo `restoredPosition` về poster cũ. |
| **5** | `ModernInteropHorizontalGridView.kt:320-334` + `1085-1091` | Nếu người dùng bấm Back trong lúc `returnToFirstItem()` đang chạy dở (`pendingTargetPosition == 0`, `holderPos == N`), `resolveCurrentFocusedPosition()` trả `0` khiến `onNavigateBack()` trả `false` và mở Sidebar khi hàng chưa thực sự về `0`. |
| **6** | `FastModernHomeRowsList.kt:1822-1841` (`LaunchedEffect(isSidebarExpanded)`) | Khi đóng Sidebar, code đọc `focusedItemByRowMap[targetKey]` để `setSelectedPosition(savedIndex)`. Nếu Nghi phạm #2 đã ghi ngược `focusedItemByRowMap` về `N`, đóng Sidebar sẽ nhảy về poster cũ. |
| **7** | `FastModernHomeRowsList.kt:200-203` (`onEscapeKey`) | Nếu đang glide dọc khi bấm Back, `onEscapeKey` clone `KEYCODE_BACK` và post trễ lên `landedGrid`, có thể đánh vào grid cũ/mới lệch nhịp. |

*Kiểm tra bổ sung*: Xác nhận người dùng đang dùng bố cục **Modern** (`FastModernHomeRowsList`) hay **Classic** (`ClassicHomeContent.kt:282-300`) hoặc **Grid** (`GridHomeContent.kt:152-170`).

---

## 3. Chuỗi phụ thuộc (Dependency Chain)

```text
Phase 1: Thu log ADB (BackTrace tạm thời trên com.nuvio.tv.debug)
   │
   ▼
Phase 2: Phân tích chuỗi sự kiện thực tế -> chốt đúng 1..N nguyên nhân gốc
   │
   ▼
Phase 3: Áp dụng bản vá tối giản + Unit test + gỡ bỏ log BackTrace
   │
   ▼
Phase 4: Check diff-budget + build FullDebug + cài lên MuMu + nghiệm thu
```

---

## 4. Kế hoạch triển khai theo từng pha

### Phase 1: Ghi log chẩn đoán `BackTrace` tạm thời (chỉ trên `FullDebug`)
- **File dự kiến gắn log tạm (sau khi người dùng duyệt kế hoạch):**
  - `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt`: log tại `dispatchKeyEvent(KEYCODE_BACK)`, `resolveCurrentFocusedPosition()`, `returnToFirstItem()`, `onChildViewHolderSelected()`, `onScrollStateChanged(IDLE)`, `onFocusChanged()`, `globalFocusListener`, `requestFocus()`.
  - `app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt`: log tại `onNavigateBack`, `stableOnRowItemFocused`, `LaunchedEffect(isSidebarExpanded)`, `onEscapeKey`.
  - `app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt`: log tại `update { gridView.restoredPosition = initialFocusPosition }` (chỉ khi khác giá trị cũ) và `LaunchedEffect(initialFocusPosition)`.
- **Build & cài:** `:app:assembleFullDebug` → `adb install -r` lên `127.0.0.1:16416` (`com.nuvio.tv.debug`).
- **Ghi log:** `adb logcat -v threadtime -s BackTrace:V HomeGate:V AndroidRuntime:E` vào `scratch\back_bug_logcat.txt`.
- **Thao tác tái hiện (người dùng làm đúng 1 lần trên MuMu):**
  1. Ở một hàng poster dài (≥ 10 phim), cuộn sang phải để poster `0` khuất khỏi màn hình (vd poster `8–12`).
  2. Bấm **Back 1 lần** (và mô tả đúng hành vi thấy trên màn hình).
  3. Nếu lỗi xảy ra sau khi vào trang Detail rồi quay lại, hoặc mở/đóng Sidebar, lặp lại đúng thao tác đó và báo **"xong"**.

### Phase 2: Phân tích log & khoanh vùng nguyên nhân gốc
- Đọc theo dòng thời gian `BackTrace` từ thời điểm `KEYCODE_BACK ACTION_DOWN` đến `+1000ms`.
- Xác định chính xác sự kiện nào sau `returnToFirstItem()` đã đặt lại `restoredPosition`, `selectedPosition`, `focusedItemByRowMap` hoặc gọi `requestFocus()` về poster cũ.

### Phase 3: Bản vá tối giản (điều chỉnh chính xác theo log Phase 2)
Hướng sửa dự kiến cho từng cơ chế (chỉ áp dụng những mục log xác nhận):
- **Khóa bảo vệ chuyển về 0 (`returningToFirstInFlight` / atomic target guard)** trong `ModernInteropHorizontalGridView.kt`: không cho `onFocusChanged`, `globalFocusListener`, hay `onScrollStateChanged(IDLE)` xóa `pendingTargetPosition = 0` cho đến khi `findViewHolderForAdapterPosition(0)?.itemView?.hasFocus() == true` (hoặc timeout an toàn / có phím điều hướng mới `LEFT/RIGHT/UP/DOWN` hủy lệnh).
- **Lọc callback cũ trong `onChildViewHolderSelected`**: bỏ qua việc ghi đè `restoredPosition` và `onFocusedPositionChanged` khi `pendingTargetPosition == 0 && position != 0`.
- **Không cập nhật sớm `dispatchItemFocused(0)` sai trạng thái** hoặc đồng bộ chắc chắn sau khi `itemView` của vị trí `0` được gắn & focus thành công.
- **Chặn `LeanbackModernRow.kt:431-441`** ghi đè `gridView.restoredPosition` bằng `initialFocusPosition` cũ khi `gridView.hasFocus()` hoặc khi `returnToFirst` đang chạy.
- **Bổ sung unit test** cho logic `resolveCurrentFocusedPosition` / guard chuyển về `0` (nếu tách được helper thuần Kotlin nhỏ, không làm phình diff).
- **Gỡ sạch toàn bộ `Log.d("BackTrace", ...)`** trước khi commit.

### Phase 4: Kiểm chứng & Commit
- **Kiểm tra tự động:**
  - `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` (PASS; `ModernHomeRows*.kt = 0`).
  - Unit tests liên quan (`:app:testFullDebugUnitTest --tests ...`).
  - `:app:compilePlaystoreDebugKotlin` (nếu sửa file dùng chung — các file trên đều trong `app/src/main`).
  - `:app:assembleFullDebug` (tuyệt đối **không** build `FullRelease`).
- **Kiểm tra thủ công trên MuMu (`com.nuvio.tv.debug`):**
  1. Poster `0` còn trong màn hình (vd poster `2–3`) → bấm Back → về poster `0`, đứng yên không giật ngược.
  2. Poster `0` đã cuộn khuất (vd poster `10–15`) → bấm Back → cuộn mượt về poster `0`, focus đứng yên ở poster `0`.
  3. Đang ở poster `0` → bấm Back → mở Sidebar (không thoát app, không nhảy sang poster cũ).
  4. Từ Sidebar bấm Back → đóng Sidebar, focus quay lại đúng poster `0` của hàng vừa đứng (không về poster cũ).
  5. Bấm Back khi `rowKey` khác `row 0` → về poster `0` của **chính hàng đó**, không nhảy lên hàng `0`.
  6. Bấm Back 2 lần nhanh khi Sidebar mở (hoặc theo cơ chế `confirm_exit_toast` 2000ms) → thoát app đúng yêu cầu.
- Commit riêng lên nhánh `tet1` (không stage `log.txt` hay file tạm).

---

## 5. Rủi ro & Câu hỏi cần xác nhận trước khi chạy
- **Rủi ro**: Chặn `pendingTargetPosition = 0` quá chặt có thể khiến phím `RIGHT/DOWN/UP` ngay sau Back bị khựng → bắt buộc hủy cờ `returningToFirst` ngay khi người dùng bấm phím điều hướng mới (`DPAD_LEFT/RIGHT/UP/DOWN/CENTER`).
- **Cần người dùng xác nhận 2 điều (ngắn gọn):**
  1. Lỗi bạn đang thấy xảy ra ở **màn hình Home bố cục Modern**, **Classic**, hay **sau khi từ Detail/Sidebar quay về Home**?
  2. Bạn có đồng ý mình gắn log `BackTrace` tạm thời vào `FullDebug`, cài đè lên `com.nuvio.tv.debug` trên MuMu để tái hiện và bắt chính xác nguyên nhân ngay không?
