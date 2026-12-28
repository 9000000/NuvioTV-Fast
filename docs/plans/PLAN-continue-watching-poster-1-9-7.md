# PLAN (Tối giản): Thay ảnh & Xóa toàn bộ Logo hàng "Tiếp tục xem"

> [!IMPORTANT]
> **Nguyên tắc thực hiện (theo yêu cầu người dùng)**:
> - **Giữ nguyên 100%** kích thước, tỉ lệ 16:9, bo góc, thanh tiến trình (progress bar) và viền sáng focus hiện tại của hàng Tiếp tục xem.
> - **Xóa sạch logo (Clearlogo + lớp phủ chữ/gradient)** trên tất cả các thẻ hàng Tiếp tục xem (áp dụng đồng nhất cho Modern Home, Classic Home và Grid Home).
> - **Sửa tối giản** — chỉ khôi phục đúng nguồn ảnh poster ngang của bản `v1.9.7`, không đụng vào layout, không sửa `ModernHomeContent.kt`, `LeanbackModernRowAdapter.kt` hay các màn hình khác.

---

## 1. Mục tiêu & Phạm vi tối giản

### A. Xóa hết logo trên thẻ hàng Tiếp tục xem (chỉ 2 dòng code)
1. **Modern Home (Leanback)** — `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeModels.kt`:
   - Trong `buildContinueWatchingItem(...)`, đổi `showClearlogoOverlay = expandedArtwork.showOverlay` thành **`showClearlogoOverlay = false`**.
   - Hiệu quả: `LeanbackModernRowAdapter` nhận `showOverlay = false` → ẩn hoàn toàn `expandedLogoImage`, `expandedTitleFallback` và `expandedGradientView` trên mọi thẻ Tiếp tục xem / Sắp chiếu. Thanh `progressBar` giữ nguyên.
2. **Classic Home & Grid Home** — `app/src/main/java/com/nuvio/tv/ui/components/FastExpandedContinueWatchingCard.kt`:
   - Đổi `val showExpandedOverlay = expandedArtwork.showOverlay || usesFallbackImage` thành **`val showExpandedOverlay = false`**.
   - Hiệu quả: không vẽ gradient đáy và không gọi `ExpandedBackdropLogoOverlay` trên bất kỳ thẻ Tiếp tục xem nào. Thanh tiến trình & viền sáng giữ nguyên.

### B. Thay nguồn ảnh thẻ hàng Tiếp tục xem (đúng bản `v1.9.7`)
Có **2 phương án nguồn ảnh** để bạn chọn trước khi sửa:

- **Phương án 1 (Đúng 100% bản `v1.9.7` — Khuyến nghị)**:
  Ưu tiên **`customLandscapePoster` → `landscapePoster` → `backdrop` → `poster`**:
  1. Khôi phục `withHomeLandscapePosters(catalogRows, pattern, screens)` trong `HomeViewModelPresentationPipeline.kt` (tự lấy bản ngang `{shape}=landscape` từ Custom Poster của Home/CW + kế thừa `landscapePoster` từ `catalogRows`).
  2. Khôi phục truyền trường `landscapePoster` trong `HomeViewModelContinueWatching.kt` (để `landscapePoster` từ addon/meta/cache không bị `null`).
  - *Ưu điểm*: Nếu phim có bản poster ngang (RPDB/TopPosters/addon `landscapePoster`) sẽ hiện đúng poster ngang sắc nét không bị cắt đầu/chân; phim nào không có sẽ hiện `backdrop` 16:9 sạch (không còn logo đè lên).

- **Phương án 2 (Cực tối giản — chỉ sửa đúng 3 file, lấy thẳng ảnh `poster` dọc crop vào khung 16:9)**:
  Ưu tiên **`customLandscapePoster` → `landscapePoster` → `poster` → `backdrop`**:
  - Giống Phương án 1 nhưng nếu phim không có `landscapePoster`, dùng thẳng ảnh `poster` dọc (`ContentScale.Crop` / `CENTER_CROP`) tự cắt ngang vừa khít khung 16:9 thay vì dùng `backdrop`.
  - *Lưu ý*: Vì `poster` là ảnh dọc `2:3` mà khung là ngang `16:9`, `CENTER_CROP` sẽ tự cắt bớt phần trên & dưới của poster dọc (đúng kiểu "tự hiện ngang của poster dọc").

---

## 2. Danh sách file tác động (Rất gọn)

| File | Thay đổi | Ảnh hưởng ngoài Home? |
|---|---|---|
| `ModernHomeModels.kt` | 1 dòng: `showClearlogoOverlay = false` | **Không** (chỉ Modern Home CW) |
| `FastExpandedContinueWatchingCard.kt` | 1 dòng: `showExpandedOverlay = false` | **Không** (chỉ Classic/Grid Home CW) |
| `HomeViewModelPresentationPipeline.kt` | Khôi phục `withHomeLandscapePosters` trong `posterOverlay` (giữ nguyên toàn bộ tối ưu cold-start) | **Không** (chỉ Modern Home CW) |
| `HomeViewModelContinueWatching.kt` | Khôi phục giữ `landscapePoster` ở cache/meta/enrichment (chỉ cần khi chọn Phương án 1 hoặc kế thừa từ addon) | **Không** (chỉ CW metadata) |
| `HomeUiState.kt` *(chỉ nếu chọn Phương án 2)* | Đổi thứ tự fallback ưu tiên `poster` trước `backdrop` riêng cho `ContinueWatchingItem` | **Không** (chỉ CW) |

> [!WARNING]
> **Không chạm vào**:
> - Kích thước/tỉ lệ thẻ hàng Tiếp tục xem (`continueWatchingCardWidth`, `continueWatchingCardHeight`)
> - `ModernHomeContent.kt`, `ModernHomeHero.kt`, `HeroCarousel.kt` (giữ nguyên tính năng chờ 1 giây hình nền & tiêu đề)
> - `LeanbackModernRowAdapter.kt`, `SkiaFocusBloomPainter.kt`, Live TV, Player, Sidebar
> - Toàn bộ file trong Diff Budget Gate (`ModernHomeRows.kt`, `ModernHomeRowsList.kt`, `app/build.gradle.kts`, ...)

---

## 3. Kế hoạch kiểm chứng (Verification Plan)

1. **Diff Budget Gate**: `scripts\check-upstream-diff-budget.ps1` → `DIFF BUDGET GATE PASSED!`
2. **Unit Tests**: `:app:testFullDebugUnitTest` (`ContinueWatchingImageModelTest`, `LeanbackCardExpandSpecTest`, `ModernHeroBackdropSettleTest`) → **PASS**.
3. **Compile & Build tuần tự**: `:app:compilePlaystoreDebugKotlin` → `:app:assembleFullRelease`.
4. **Kiểm chứng thực tế trên Sony BRAVIA (`192.168.7.139:5555`)**:
   - Cài đè `adb install -r` (không `pm clear`), chạy `speed-profile`.
   - Chụp ảnh hàng **Tiếp tục xem**: xác nhận **không còn bất kỳ logo nào** trên thẻ, tỉ lệ thẻ 16:9 giữ nguyên, ảnh hiển thị đúng phương án đã chọn, `0` lỗi logcat.
