# PLAN: Đồng bộ viền Prism Glint (Home = Lịch / Nuvio Arc) & Xoay vòng tròn 360° khi nhấn giữ / bấm liên tục

## 1. Phân tích hiện trạng (Phase 1 Discovery)

### A. Tại sao hiện tại hiệu ứng đứng im khi nhấn giữ hoặc bấm liên tục?
1. **`PrismGlintPainter.registerArrival()`** (`PrismGlintPainter.kt:489`): khi 2 lần chuyển focus cách nhau `< HELD_MS (250ms)`, hàm trả về `true` và ép `arrived = 1f` → tia lăng kính **đứng im hoàn toàn**.
2. **`ModernRowFloatingFocusRingView.moveToTarget()`** (`line 708`): khi giữ phím ngang (`keepColorIfVisible == true`), hàm `return` sớm và **không chạy bất kỳ animation nào**; tương tự `showFixedOverlayAt()` khi giữ lên/xuống cũng đứng yên.
3. **`LightweightCard.kt`, `PrismFocusRing.kt`, `LeanbackFocusBorderDrawable`**: tất cả đều cắt sweep về `arrived = 1f` ngay khi người dùng bấm liên tục `< 250ms`.

### B. Tại sao trên Home chưa giống Lịch & Nuvio Arc (từ ảnh chụp MuMu & mã gốc `ObsidianPrismRing.kt`)?
1. **Fade-in `alpha 0 → 1` (120ms)** trong `ModernRowFloatingFocusRingView` nuốt mất pha lóe sáng mạnh nhất (`flash = 1.9×`, `grow = 1.8×` ở 0–150ms đầu) và tạo offscreen layer làm giảm cộng sáng `PorterDuff.Mode.ADD`.
2. **`elevation = 30f`** trên `ModernRowFloatingFocusRingView` tách RenderNode riêng so với hàng poster phía dưới.
3. **4 lỗ hổng mất sweep trên Modern Home**: chuyển hàng Lên/Xuống bị double-`registerArrival()`, rời poster mở rộng 2s bị `keepRunningMorph` `return` sớm, dừng sau khi giữ phím có `targetChanged == false`, và lúc morph mở rộng/thu gọn vẽ nét trắng bệt `prismMorphPaint` thay vì viền cắt kính 3 lớp.
4. **`offsetDp`**: Nuvio Arc dùng **`1.0f`** (`NuvioFocusSurface.kt:85`), hiện tại Modern Home là `0.5f` và Classic Home (`LeanbackFocusBorderDrawable`) đang thụt vào `-1.3f` bị poster che mất.
5. **Thiếu độ phủ**: `EpisodesSection.kt` (`LightweightCard` line 1131) chưa bật `prismBorderEnabled`.

> [!IMPORTANT]
> **Thiết kế xoay vòng tròn 360° (Continuous Orbit) — Không giật, không tốn CPU khi đứng yên:**
> `PrismGlintPainter.Perimeter.at(u, point)` đã hỗ trợ quấn chu vi liên tục (`u mod 1.0f`) cho cả bo góc lẫn hình tròn/oval. Chỉ cần thêm **1 đồng hồ pha liên tục toàn cục** (0 allocation mỗi frame):
> - **Bấm đơn rời rạc (`Δt ≥ 250ms`)**: giữ nguyên cú lướt lăng kính chuẩn Nuvio Arc `850ms` (`flash = 1.9× → 1.0×`, `TRAVEL = 0.34f`) từ phía phím vừa bấm.
> - **Nhấn giữ hoặc bấm liên tục (`Δt < 250ms` / `isHoldingHorizontalKey` / vertical glide)**: chuyển mượt sang **chế độ xoay vòng tròn liên tục** quanh toàn bộ chu vi viền (**`ORBIT_PERIOD_MS = 1400ms`/vòng**), xoay cùng chiều di chuyển (thuận chiều kim đồng hồ `+1` khi đi Phải/Xuống, ngược chiều `-1` khi đi Trái/Lên), độ sáng nhỉnh nhẹ `1.25×` để dễ thấy khi lướt nhanh.
> - **Đồng bộ pha xuyên thẻ (Seamless Phase Continuity)**: trên Lịch/Grid/Classic Home khi bấm liên tục nhảy qua nhiều thẻ khác nhau, pha xoay đọc từ đồng hồ chung nên 2 tia xanh/vàng **tiếp nối mượt không bị giật về 0** giữa các thẻ!
> - **Giảm tốc êm khi dừng (`SETTLE_MS = 450ms`)**: ngay khi nhả phím hoặc hết bấm liên tục (`ORBIT_HOLD_TAIL_MS = 320ms`), tia sáng trượt chậm dần thêm `0.16` chu vi theo `easeOutQuad` rồi **dừng hẳn (0% CPU / 0 redraw khi đứng yên)**.

> [!WARNING]
> **Ràng buộc Diff Budget Gate & hiệu năng cuộn ngang:**
> - `ModernHomeRows.kt`: 0 dòng, `ModernHomeRowsList.kt`: 0 dòng, `PlayerSettingsDataStore.kt`: ≤ 40 dòng (hiện 32/40 committed), `Deleted files`: 0.
> - Tuyệt đối không dùng `LAYER_TYPE_SOFTWARE` / `BlurMaskFilter` và **không gây `requestLayout()`** trong lúc xoay (chỉ `invalidate()` nhẹ trên RenderNode hardware của riêng vòng focus — giữ nguyên 100% độ mượt cuộn ngang đã vá).
> - Khi `animationsEnabled == false`: không chạy sweep và không xoay vòng tròn (đứng yên hoàn toàn).

---

## 2. Mục tiêu rõ ràng (Goals)

1. **Giống hệt Lịch & Nuvio Arc ở trạng thái tĩnh & bấm đơn**: `offsetDp = 1.0f`, hiện ngay `alpha = 1f` không fade che đỉnh lóe sáng, `elevation = 0f` cho `PRISM` trên Modern Home, nâng offset Classic Home khỏi `-1.3f`, giữ 3 lớp viền cắt kính khi morph mở rộng/thu gọn, và bật Prism cho `EpisodesSection.kt`.
2. **Xoay vòng tròn 360° mượt 60fps khi nhấn giữ hoặc bấm liên tục** trên **toàn bộ** app (Modern Home ngang + dọc, Classic Home, Calendar, Grid, Search, Library, Continue Watching, Episodes), và giảm tốc êm về đứng yên ngay khi thả phím.

---

## 3. Chuỗi phụ thuộc (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Thêm Orbit Engine + drawAtPhase() + offsetDp=1.0f trong PrismGlintPainter"] --> P2["Phase 2: Nâng cấp ModernRowFloatingFocusRingView (parity + orbit khi giữ/bấm nhanh + settle)"]
    P1 --> P3["Phase 3: Nâng cấp Compose (LightweightCard, PrismFocusRing) + Classic (LeanbackFocusBorderDrawable) + EpisodesSection"]
    P2 --> P4["Phase 4: Unit Tests + Diff Budget + Build & Verify trực tiếp trên MuMu"]
    P3 --> P4
```

---

## 4. Kế hoạch thực hiện chi tiết (Phase-by-Phase)

### Phase 1 — Bổ sung Orbit Engine & chuẩn hóa hình học trong `PrismGlintPainter.kt`
- **File**: `app/src/main/java/com/nuvio/tv/ui/leanback/core/PrismGlintPainter.kt`
- **Thay đổi**:
  1. Đổi `DEFAULT_OFFSET_DP = 0.5f` → **`1.0f`** (chuẩn `NuvioFocusSurface.kt:85`).
  2. Thêm API vẽ trực tiếp theo pha góc tự do (0 allocation):
     ```kotlin
     fun drawAtPhase(
         canvas: Canvas,
         phase: Float,
         flashMultiplier: Float = 1f,
         growMultiplier: Float = 1f,
         fadeAlpha: Float = 1f
     )
     ```
     (Hàm `draw(canvas, arrived, side, startPhase, fadeAlpha)` hiện tại chỉ gọi `drawAtPhase(...)` để tái sử dụng 100%, không nhân đôi code!).
  3. Thêm bộ điều phối pha xoay liên tục toàn cục ngay trong `PrismGlintPainter.Companion`:
     - Hằng số: `ORBIT_PERIOD_MS = 1400f`, `ORBIT_HOLD_TAIL_MS = 320L`, `ORBIT_SETTLE_MS = 450f`, `ORBIT_SETTLE_TRAVEL = 0.16f`, `ORBIT_FLASH = 1.25f`, `ORBIT_GROW = 1.15f`.
     - `registerArrival(nowMs)`: giữ nguyên trả về `Boolean` (`true` nếu `Δt < HELD_MS`), đồng thời khi trả về `true` tự động nối mạch pha xoay (`pulseOrbit(side, nowMs)`) thay vì đứng im.
     - `pulseOrbit(side: Int, nowMs: Long)`: cập nhật hướng xoay (`+1` hoặc `-1`), giữ liên tục pha tích lũy không nhảy góc, gia hạn `orbitUntilMs = nowMs + ORBIT_HOLD_TAIL_MS`.
     - `currentOrbitPhase(nowMs: Long): Float`: tính pha xoay liên tục `[0..1)` tại thời điểm hiện tại.
     - `isOrbitActive(nowMs: Long): Boolean`: kiểm tra xem còn trong cửa sổ nhấn giữ / bấm liên tục hay đã đến lúc giảm tốc dừng.
  4. Thêm hàm `drawCutEdgeOnly(canvas, left, top, right, bottom, cornerRadiusPx, density, fadeAlpha)` siêu nhẹ để vẽ đúng 3 lớp viền cắt kính (xanh/trắng/vàng) trong lúc poster mở rộng/thu gọn mà không rebuild `RadialGradient`.

### Phase 2 — Đồng bộ Modern Home & xoay 360° khi giữ phím (`ModernRowFloatingFocusRingView.kt` & `ModernInteropHorizontalGridView.kt`)
- **Files**:
  - `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt`
  - `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt` (chỉ gọi `floatingRingView?.setPrismHoldOrbit(true/false)` khi giữ/nhả phím ngang)
- **Thay đổi**:
  1. **Visual Parity với Lịch & Nuvio Arc**:
     - Khi `themeStyle.isPrismBorder`: hiển thị ngay `alpha = 1f` (bỏ fade 120ms che pha `flash = 1.9×`), đặt `elevation = 0f` (ring đã vẽ trên `gridView` nhờ thứ tự `addView`, tránh tách RenderNode làm nhạt `PorterDuff.Mode.ADD`).
     - Khi `isAnimatingTargetSize == true` (mở rộng / thu gọn 2s): vẽ viền cắt kính 3 lớp thay vì nét trắng bệt `prismMorphPaint`.
  2. **3 trạng thái animation rõ ràng** trong `ModernRowFloatingFocusRingView` (`IDLE`, `ARRIVE_SWEEP`, `ORBIT`, `ORBIT_SETTLE`):
     - **Bấm đơn**: chạy `ARRIVE_SWEEP` 850ms đầy đủ (kể cả sau khi rời poster mở rộng 2s — dùng cờ `pendingPrismSweepAfterMorph`).
     - **Giữ phím Trái/Phải** (`keepColorIfVisible == true` hoặc `isHoldingHorizontalKey`) **hoặc bấm liên tục `< 250ms` hoặc trượt dọc (`showFixedOverlayAt`)**:
       - Chạy `ORBIT` xoay vòng tròn 360° liên tục (`ValueAnimator` vô hạn hoặc `postOnAnimation`, chỉ gọi `invalidate()` trên ring view — 0 allocation, 0 `requestLayout`).
       - `showFixedOverlayAt()` chạy chế độ xoay nhẹ khi đang trượt dọc (và **không** gọi `registerArrival()` để không chặn cú settle/sweep khi bàn giao sang hàng đích!).
     - **Nhả phím / dừng di chuyển (`onScrollSettled` / `ACTION_UP`)**:
       - Nếu vừa từ `ORBIT` → chuyển mượt sang `ORBIT_SETTLE` (giảm tốc 450ms rồi dừng hẳn tại pha hiện tại, hủy animator về 0% CPU!).
     - Hủy sạch mọi animator trong `hideRing()` và `onDetachedFromWindow()`.

### Phase 3 — Đồng bộ xoay 360° trên Compose (`LightweightCard`, `PrismFocusRing`), Classic Home & `EpisodesSection`
- **Files**:
  - `app/src/main/java/com/nuvio/tv/ui/components/LightweightCard.kt`
  - `app/src/main/java/com/nuvio/tv/ui/theme/PrismFocusRing.kt`
  - `app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackThemeStyle.kt` (`LeanbackFocusBorderDrawable`)
  - `app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt`
  - `app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt`
- **Thay đổi**:
  1. **`LightweightCard.kt` & `PrismFocusRing.kt`**:
     - Khi `registerArrival()` báo bấm liên tục (`isRapid == true`): thay vì dừng ở `arrived = 1f`, vòng lặp `withFrameMillis` chạy pha `ORBIT` đọc `PrismGlintPainter.currentOrbitPhase(now)` cho đến khi `isOrbitActive(now)` hết hạn (`320ms` sau lần bấm cuối), rồi tự chạy `ORBIT_SETTLE` `450ms` giảm tốc êm và thoát coroutine (0 CPU khi đứng yên!).
  2. **Classic Home (`LeanbackFocusBorderDrawable` + `LeanbackBaseViewHolder`)**:
     - Nâng `offsetDp` từ `-1.3f` lên `0.5f` (hoặc `1.0f` nếu không bị clip bởi container) để viền kính nổi rõ ngoài poster.
     - Hỗ trợ `ORBIT` → `ORBIT_SETTLE` khi `registerArrival()` báo bấm liên tục/giữ phím (và hủy sạch khi mất focus / detach).
  3. **`EpisodesSection.kt`**:
     - Bật `prismBorderEnabled = LocalPosterBorderStyle.current == PosterBorderStyle.PRISM` cho `LightweightCard` tại line 1131.

### Phase 4 — Unit Tests, Diff Budget & Verify thực tế trên MuMu
- **Unit Tests** (`PrismGlintPainterTest.kt`):
  - Test `DEFAULT_OFFSET_DP == 1.0f`.
  - Test pha xoay `currentOrbitPhase` tăng liên tục theo chiều `+1` (Phải/Xuống) và giảm liên tục theo chiều `-1` (Trái/Lên), không nhảy góc khi đổi hướng hoặc nhảy qua nhiều thẻ.
  - Test `isOrbitActive` tự hết hạn sau `ORBIT_HOLD_TAIL_MS` để bảo đảm dừng hẳn khi người dùng dừng bấm.
- **Verification Gates** (chạy tuần tự):
  1. `.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.ui.leanback.*" --tests "com.nuvio.tv.ui.theme.PosterFocusGlowTest"`
  2. `.\gradlew.bat :app:compilePlaystoreDebugKotlin`
  3. `.\gradlew.bat :app:assembleFullDebug` + cài lên MuMu (`127.0.0.1:16416`)
  4. `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` → **PASSED**
- **Manual Check trên MuMu**:
  - Giữ Trái/Phải & bấm liên tục trên Modern Home + Calendar → 2 tia xanh/vàng xoay vòng tròn 360° liên tục quanh viền, nhả phím thì giảm tốc êm rồi đứng yên.
  - Bấm đơn từng cái & chuyển hàng Lên/Xuống → lóe sáng lướt 850ms sắc nét giống hệt Lịch.

---

## 5. Bảng phân công (Phase 3 & 4)

| ID | Hạng mục | File chính | Trạng thái |
|---|---|---|---|
| `PO-1` | Thêm Orbit Engine (`drawAtPhase`, `pulseOrbit`, `currentOrbitPhase`, `ORBIT_PERIOD_MS = 1400ms`) + `DEFAULT_OFFSET_DP = 1.0f` | `PrismGlintPainter.kt` | Done |
| `PO-2` | Sửa parity Modern Home (`alpha=1f`, `elevation=0f`, morph viền kính) + state machine `ARRIVE / ORBIT / ORBIT_SETTLE` | `ModernRowFloatingFocusRingView.kt`, `ModernInteropHorizontalGridView.kt` | Done |
| `PO-3` | Hỗ trợ `ORBIT → SETTLE` trên Compose (`LightweightCard`, `PrismFocusRing`) + Classic (`LeanbackFocusBorderDrawable`) + bật `EpisodesSection` | `LightweightCard.kt`, `PrismFocusRing.kt`, `LeanbackThemeStyle.kt`, `EpisodesSection.kt` | Done |
| `PO-4` | Cập nhật `PrismGlintPainterTest.kt`, chạy tests + `compilePlaystoreDebugKotlin` + Diff Budget + cài kiểm chứng trên MuMu | `PrismGlintPainterTest.kt` | Done |

### Tiêu chí nghiệm thu (Sign-off)
- Bấm đơn: viền Prism trên Home có độ nổi (`1.0dp`), ánh sáng xanh/vàng `ADD` và cú lướt 850ms **giống hệt Lịch & Nuvio Arc**.
- Nhấn giữ hoặc bấm liên tục: 2 tia lăng kính **xoay vòng tròn 360° mượt 60fps** theo chiều di chuyển, nhả tay thì giảm tốc êm rồi dừng hẳn (0 CPU khi đứng yên).
- Không phát sinh `requestLayout()`, không hồi quy lỗi cuộn ngang, pass toàn bộ unit tests & Diff Budget Gate.
