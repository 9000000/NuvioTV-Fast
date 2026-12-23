# PLAN: Đồng bộ hiệu ứng viền kính Lấp lánh lăng kính (Prism Glint) trên Home giống hệt Lịch & Nuvio Arc

## 1. Phân tích hiện trạng & Nguyên nhân (Phase 1 Discovery)

So sánh trực tiếp giữa **Lịch** (`CalendarMonthView.kt` + `CalendarDayPanel.kt` → `LightweightCard.kt`, nơi hiệu ứng đã giống Nuvio Arc), **Modern Home** (ảnh chụp thực tế từ MuMu `nuvio_home_prism.png` + `ModernRowFloatingFocusRingView.kt`), **Classic Home** (`LeanbackThemeStyle.kt`), và mã nguồn gốc **Nuvio Arc** (`ObsidianPrismRing.kt` + `NuvioFocusSurface.kt`):

> [!IMPORTANT]
> Cả Lịch và Home đều dùng chung 1 engine `PrismGlintPainter.kt`. Lý do **chỉ Lịch trông giống Nuvio Arc còn Home thì không** đến từ 5 sai khác cụ thể ở lớp host `ModernRowFloatingFocusRingView.kt`, `LeanbackFocusBorderDrawable`, và `EpisodesSection.kt`:

### 5 nguyên nhân gốc đã cô lập

1. **Fade-in `alpha 0 → 1` trong 120ms nuốt trọn đỉnh lóe sáng (`flash = 1.9×`, `grow = 1.8×`)** (`ModernRowFloatingFocusRingView.kt:755`):
   - Trong `ObsidianPrismRing`, cú lướt lăng kính sáng nhất và dày nhất (`flash = 1.9×`, `grow = 1.8×`) nằm đúng ở **0–150ms đầu tiên** (`ease(t) = 1 - (1-t)²`).
   - Trên **Lịch (`LightweightCard`)**: ring hiện ngay ở `alpha = 1f` từ `t = 0ms` nên thấy rõ tia xanh/vàng lóe bùng lên rồi lướt quanh viền.
   - Trên **Modern Home**: `moveToTarget` đặt `alpha = 0f` rồi `animate().alpha(1f).setDuration(120)` — làm mờ đúng pha đẹp nhất **và** ép Android HWUI tạo offscreen layer khiến `PorterDuff.Mode.ADD` mất tác dụng cộng sáng vào poster!

2. **4 kịch bản trên Modern Home triệt tiêu hoàn toàn hiệu ứng lướt sáng (`startPrismArrival`)**:
   - **Chuyển hàng Lên/Xuống**: `FastModernHomeRowsList` gọi `showFixedOverlayAt()` → gọi `PrismGlintPainter.registerArrival()` tại `T0`; ~100ms sau `handoffOverlayToGrid` gọi `moveToTarget()` → `registerArrival()` thấy `Δt < HELD_MS (250ms)` → tưởng đang giữ phím nên ép `prismArrived = 1f` (tắt hẳn sweep!).
   - **Rời poster đang mở rộng (mặc định bật 2 giây!)**: `animateMorphToCollapsedCardSize()` chạy 220ms; `moveToTarget()` rơi vào nhánh `if (keepRunningMorph) return` (line 685) → **không bao giờ gọi `startPrismArrival()`** cả khi rời đi lẫn khi morph kết thúc!
   - **Dừng lại sau khi giữ phím Trái/Phải**: trong lúc giữ, `keepColorIfVisible == true` bỏ qua sweep; đến lúc nhả phím (`onScrollSettled`) thì `targetChanged == false` → không sweep khi đáp xuống poster cuối.
   - **Khi poster mở rộng tại chỗ (sau 2 giây)**: `syncToTargetBounds(isAnimatingWidth = true)` bật `isAnimatingTargetSize = true` khiến `onDraw` vẽ nét trắng bệt `prismMorphPaint` (mất sạch 3 lớp viền kính xanh/trắng/vàng) và không sweep lại khi mở rộng xong.

3. **`offsetDp` chưa khớp chuẩn Nuvio Arc & Classic Home bị thụt vào trong poster**:
   - **Nuvio Arc** (`NuvioFocusSurface.kt:85`): dùng `offsetDp = 1.0f` (`prismRing(shape, 1f, richRing)`), giúp viền tối `3.2dp` + đường xanh ngoài `+1.3dp` + lõi trắng + đường vàng trong `-1.3dp` nằm nổi gọn ngoài mép poster, tương phản cao kể cả trên poster sáng màu (như Octonauts trong ảnh chụp MuMu).
   - Hiện tại: `DEFAULT_OFFSET_DP = 0.5f` (chỉ bằng một nửa Nuvio Arc), còn **Classic Home** (`LeanbackFocusBorderDrawable`) dùng `CARD_EDGE_OFFSET_DP = -1.3f` (thụt hẳn vào trong poster nên bị hình ảnh poster che mất).

4. **`elevation = 30f` trên `ModernRowFloatingFocusRingView` tách RenderNode riêng**:
   - Khi `themeStyle.isPrismBorder == true`, giữ `elevation = 30f` (và `alpha` animation) tách `ModernRowFloatingFocusRingView` khỏi luồng blend trực tiếp lên bề mặt hàng poster, làm hiệu ứng cộng sáng `PorterDuff.Mode.ADD` của 2 tia glint xanh (`#468CFF`) + vàng (`#FF963C`) + halo trắng `5dp` nhạt hơn hẳn so với `LightweightCard` trên Lịch.

5. **Thiếu độ phủ ở màn hình Chi tiết (`EpisodesSection.kt`)**:
   - `EpisodesSection.kt:1131` dùng `LightweightCard` nhưng chưa truyền `prismBorderEnabled`.

> [!WARNING]
> **Ràng buộc an toàn & Diff Budget Gate:**
> - Giữ nguyên `ModernHomeRows.kt = 0`, `ModernHomeRowsList.kt = 0`, `PlayerSettingsDataStore.kt ≤ 40`, `Deleted files = 0`.
> - Không dùng `LAYER_TYPE_SOFTWARE` hay Skia Bloom cho `PRISM` (đúng lựa chọn 2a đã chốt với người dùng).
> - Không gây `requestLayout()` trong lúc cuộn ngang (bảo toàn 100% bản vá mượt cuộn ngang vừa hoàn thành).

---

## 2. Mục tiêu (Goals)

1. **Modern Home** có hiệu ứng Prism Glint sắc nét, nổi khối viền kính 3 lớp xanh/trắng/vàng và lướt tia lăng kính 850ms mượt, rõ ràng **giống hệt Lịch & Nuvio Arc** trong mọi thao tác: bấm đơn Trái/Phải, chuyển hàng Lên/Xuống, rời poster đang mở rộng 2s, và khi đáp sau lúc giữ phím.
2. **Classic Home** (`LeanbackFocusBorderDrawable`) không bị thụt sâu vào trong poster (`-1.3f`), hiển thị đầy đủ viền cắt kính và lướt sáng rõ nét.
3. **Episodes (`EpisodesSection.kt`)** đồng bộ bật `prismBorderEnabled` giống Calendar và các thẻ Compose khác.

---

## 3. Chuỗi phụ thuộc (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Chuẩn hóa offsetDp = 1.0f & drawStaticHairlines trong PrismGlintPainter"] --> P2["Phase 2: Sửa 4 lỗi trigger sweep + bỏ alpha fade + bỏ elevation riêng trên ModernRowFloatingFocusRingView"]
    P1 --> P3["Phase 3: Căn chỉnh Classic Home (LeanbackBaseViewHolder/Drawable) & bật Prism cho EpisodesSection"]
    P2 --> P4["Phase 4: Chụp ảnh & verify trực tiếp trên MuMu + Unit Tests + Diff Budget"]
    P3 --> P4
```

---

## 4. Kế hoạch thực hiện chi tiết (Phase-by-Phase)

### Phase 1 — Chuẩn hóa hình học Prism theo đúng Nuvio Arc (`PrismGlintPainter.kt`)
- **File**: `app/src/main/java/com/nuvio/tv/ui/leanback/core/PrismGlintPainter.kt`
- **Thay đổi**:
  1. Đổi `DEFAULT_OFFSET_DP` từ `0.5f` → **`1.0f`** (khớp chính xác `NuvioFocusSurface.kt:85`: `prismRing(shape, 1f, richRing)`).
  2. Giữ `CARD_EDGE_OFFSET_DP` an toàn cho Classic Home (kiểm tra `clipChildren`/`clipToPadding` ở `LeanbackBaseViewHolder`: nếu container có padding đủ, dùng `0.5f`–`1.0f` thay vì `-1.3f` để không bị cắt mép mà vẫn nổi rõ ngoài poster).
  3. Thêm helper `registerArrival(nowMs, ignoreHeldCheck)` hoặc giữ `registerArrival()` sạch cho landing thật — **không** gọi `registerArrival()` trong `showFixedOverlayAt()` (overlay trung gian khi lướt dọc) để không vô tình kích hoạt `HELD_MS` khi bàn giao focus sang hàng đích!

### Phase 2 — Đại tu hiển thị & trigger sweep trên Modern Home (`ModernRowFloatingFocusRingView.kt`)
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt`
- **Thay đổi**:
  1. **Hiển thị tức thì `alpha = 1f` cho `PRISM`** (bỏ `animate().alpha(1f).setDuration(120)` khi `themeStyle.isPrismBorder`): giữ trọn 100% pha lóe sáng `flash = 1.9×` + `grow = 1.8×` ở 0–150ms đầu tiên và tránh HWUI offscreen alpha layer phá hỏng `PorterDuff.Mode.ADD`.
  2. **Không tạo elevation/shadow layer riêng cho `PRISM`**: trong `syncSoftwareLayer()` / `themeStyle` setter, đặt `elevation = if (themeStyle.isPrismBorder) 0f else defaultElevationPx` (vì ring đã được `addView` **sau** `gridView` trong `ModernRowContainerLayout` nên luôn nằm trên poster nhờ thứ tự vẽ mà không cần `elevation = 30f`!).
  3. **Sửa triệt để cả 4 lỗ hổng mất sweep**:
     - **`showFixedOverlayAt()`**: đặt `prismArrived = 1f` (tĩnh trong lúc trượt dọc, **không** gọi `registerArrival()`), để ngay khi bàn giao sang hàng đích, `moveToTarget()` chạy trọn vẹn cú sweep 850ms!
     - **Khi rời poster đang mở rộng (`keepRunningMorph`)**: đánh dấu `pendingPrismSweepAfterMorph = true` → ngay khi `ringSizeAnimator.onAnimationEnd` kết thúc, gọi `startPrismArrival(forceSweep = true)`!
     - **Trong lúc morph mở rộng/thu gọn (`isAnimatingTargetSize`)**: thay vì vẽ nét trắng bệt `prismMorphPaint`, vẽ khung viền cắt kính 3 lớp tĩnh (xanh/trắng/vàng) theo kích thước đang morph (dùng 3 `Paint` tĩnh nhẹ không rebuild `RadialGradient` mỗi frame) để giữ chất "viền kính" liên tục không bị đứt gãy!
     - **Khi thả phím sau lúc giữ Trái/Phải**: thêm cờ `skippedPrismSweepWhileHolding = true` khi `keepColorIfVisible == true` bỏ qua sweep; khi `onScrollSettled()` chạy sau khi dừng giữ phím, gọi `startPrismArrival(forceSweep = true)` 1 lần duy nhất để chốt cú lướt sáng đẹp mắt ngay khi dừng trên poster đích!

### Phase 3 — Đồng bộ Classic Home & Detail Episodes
- **Files**:
  - `app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackThemeStyle.kt` & `app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt`: kiểm tra `clipChildren = false` + khoảng trống quanh `borderView` để nâng `offsetDp` của `LeanbackFocusBorderDrawable` từ `-1.3f` lên `0.5f`–`1.0f` mà không bị clip.
  - `app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt`: truyền `prismBorderEnabled = LocalPosterBorderStyle.current == PosterBorderStyle.PRISM` vào `LightweightCard` tại line 1131.
  - Rà soát nhanh `PrismFocusRing.kt` và `LightweightCard.kt`: đảm bảo cả hai đều dùng `PrismGlintPainter.DEFAULT_OFFSET_DP` (`1.0f`) đồng nhất.

### Phase 4 — Kiểm chứng trực quan trên MuMu & Regression Gates
- **Automated**:
  1. Cập nhật `PrismGlintPainterTest.kt` (cập nhật assertion `DEFAULT_OFFSET_DP == 1.0f` nếu có, thêm test cho `forceSweep` / `showFixedOverlayAt` không chặn landing kế tiếp).
  2. Chạy tuần tự `:app:testFullDebugUnitTest` → `:app:compilePlaystoreDebugKotlin` → `:app:assembleFullDebug`.
  3. Chạy `scripts/check-upstream-diff-budget.ps1` → phải **PASSED**.
- **Manual / Visual trên MuMu**:
  1. Cài đè APK lên MuMu (`127.0.0.1:16416`), chụp ảnh cận cảnh Modern Home + Calendar để đối chiếu trực tiếp.
  2. Kiểm tra trên MuMu: bấm đơn Trái/Phải, chuyển hàng Lên/Xuống, đợi 2s mở rộng rồi di chuyển tiếp, giữ phím rồi thả, và vào màn Detail → danh sách tập.

---

## 5. Bảng phân công (Phase 3 & 4)

| ID | Hạng mục | File chính | Trạng thái |
|---|---|---|---|
| `PR-1` | Chuẩn hóa `DEFAULT_OFFSET_DP = 1.0f` & tách `registerArrival` | `PrismGlintPainter.kt` | Pending |
| `PR-2` | Bỏ alpha fade 120ms + `elevation = 0f` cho PRISM + sửa 4 lỗi mất sweep + giữ viền kính khi morph | `ModernRowFloatingFocusRingView.kt` | Pending |
| `PR-3` | Nâng offset Classic Home + bật Prism trên `EpisodesSection.kt` | `LeanbackThemeStyle.kt`, `LeanbackBaseViewHolder.kt`, `EpisodesSection.kt` | Pending |
| `PR-4` | Test, Diff Budget, cài MuMu & chụp ảnh đối chiếu Home vs Calendar | `PrismGlintPainterTest.kt` | Pending |

### Tiêu chí nghiệm thu (Sign-off)
- Viền **Lấp lánh lăng kính** trên Modern Home, Classic Home, Detail Episodes có độ sáng, sắc xanh/vàng tách quang, độ hở viền `1.0dp` và cú lướt sáng 850ms **giống hệt Calendar & Nuvio Arc**.
- Không hồi quy lỗi cuộn ngang khi giữ Trái/Phải, không tăng allocation hay `requestLayout()` trong lúc cuộn.
- Pass toàn bộ unit tests, `compilePlaystoreDebugKotlin` và `check-upstream-diff-budget.ps1`.
