# PLAN: Kiểm Toán & Đồng Bộ "Viền Sáng" (Focus Glow / Focus Border / Card Depth) Trên Toàn Bộ Ứng Dụng

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh mục tiêu**: `tet1` (`NuvioTV-Fast`)  
> **Trạng thái**: Chờ duyệt phương án (chưa chỉnh sửa mã nguồn)

---

## 1. Mục tiêu (Clear Goals)

1. Giải thích chính xác **tại sao hiệu ứng "viền sáng" hiển thị rõ trên màn Home nhưng không đồng nhất hoặc biến mất ở các mục khác** (Library, Continue Watching, Calendar, Stream Picker, Detail, Live TV, v.v.).
2. Thiết kế kiến trúc đồng bộ **hiệu ứng viền focus + hào quang phát sáng (Focus Bloom Glow)** và **Viền sáng độ sâu thẻ (`CardDepthEffect`)** nhất quán giữa **Native Leanback** và **Compose TV**.
3. Đảm bảo **hiệu năng mượt 60 FPS trên TV Box 2 GB RAM (Mi Box 4)** (không gây rớt khung / tăng Native Heap / GC storm) và **tuân thủ 100% Upstream Diff Budget Gate** (`ModernHomeRows.kt = 0`, `ModernHomeRowsList.kt = 0`, không sửa strings ngôn ngữ ngoài EN/VI).

---

## 2. Kết quả Kiểm toán Toàn bộ Codebase (Phase 1 Discovery)

Qua rà soát toàn bộ 17 thư mục màn hình (`ui/screens/*`, `features/livetv/*`, `ui/components/*`, `ui/leanback/*`), tồn tại **3 nguyên nhân gốc rễ** khiến viền sáng không đồng nhất:

### Nguyên nhân A — Hai hệ thống vẽ thẻ song song (Native Leanback có Bloom Glow vs Compose TV không có)
- **Màn Home (`FastModernHomeRows` → `LeanbackModernRow`)** dùng [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt): vẽ đồng thời **viền focus (`borderPaint`)** theo `PosterBorderStyle` (`POSTER_COLOR` / `RAINBOW` / `THEME` / `SOLID_*`) **và** **hào quang tỏa sáng 2 lớp (`16dp` Skia `BlurMaskFilter`)** quanh thẻ đang focus.
- **Các màn Leanback khác** (`LeanbackDiscoverGrid`, `LeanbackCatalogSeeAllScreen`, `LeanbackFolderDetailScreen`, `LeanbackCastSection`, `LeanbackEpisodesRow`, `LeanbackMoreLikeThisSection`, `LeanbackTrailerSection`, `LeanbackCollectionSection`, `FastLeanbackCatalogRowSection`) dùng [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt) + [PlayStoreGlowView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/PlayStoreGlowView.kt) (`18dp` 3-tier Skia bloom), nhưng **ẩn hoàn toàn hào quang nếu `animationsEnabled == false`**.
- **Tất cả các màn hình / thẻ viết bằng Compose TV** (`GridContentCard`, `ContentCard`, `FastExpandedContinueWatchingCard`, `ContinueWatchingSection`, `CalendarDayPanel`, `CalendarMonthView`, `StreamScreen`, nút trên `MetaDetailsScreen`) dùng `LightweightCard` hoặc `androidx.tv.material3.Card`:
  - `LightweightCard` **có sẵn tham số `focusedGlow: Glow = Glow.None`** (đã hỗ trợ vẽ `setShadowLayer` tại [LightweightCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LightweightCard.kt#L151-L185)), **nhưng `GridContentCard`, `FastExpandedContinueWatchingCard`, `CalendarDayPanel`, `CalendarMonthView` đều KHÔNG truyền `focusedGlow`**, nên mặc định là `Glow.None` (chỉ còn viền phẳng, hoàn toàn không phát sáng!).

### Nguyên nhân B — Nhiều thẻ Compose bỏ qua `PosterBorderStyle` (chỉ dùng `NuvioTheme.focusRing`)
- Cài đặt kiểu viền poster (`PosterBorderStyle`: Màu poster / Cầu vồng / Theo chủ đề / Trắng / Đỏ / Xanh / Vàng / Không viền) chỉ được áp dụng ở các nơi gọi `rememberPosterFocusRingStyle(...)` hoặc `rememberLeanbackThemeStyle()`.
- Các nơi vẫn hardcode `NuvioTheme.focusRing.border(...)` (viền mỏng `2dp` theo màu theme, không theo `PosterBorderStyle`, không glow):
  - [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt#L752) (chế độ CW tiêu chuẩn)
  - [ContentCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContentCard.kt#L397) & [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt#L581) (khi fallback Compose)
  - [CalendarDayPanel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/calendar/CalendarDayPanel.kt#L239) & [CalendarMonthView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/calendar/CalendarMonthView.kt#L418)
  - [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt#L1183)
  - [LiveTvGuidePanels.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvGuidePanels.kt#L450) (có `PlayStoreGlowView` nhưng luôn lấy màu logo kênh, không tôn trọng `PosterBorderStyle` / `NONE`)

### Nguyên nhân C — Tùy chọn "Viền sáng" (`CardDepthEffect`) trong *Cài đặt → Bố cục → Độ sâu thẻ* chỉ hoạt động trên Compose, KHÔNG hoạt động trên Leanback
- [CardDepthEffect.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CardDepthEffect.kt) cung cấp hiệu ứng **viền sáng cạnh trên + bóng sheen (`nuvioCardDepth`)**.
- Hiện tại chỉ các thẻ Compose (`GridContentCard`, `ContentCard`, `ContinueWatchingSection`, `FastExpandedContinueWatchingCard`, `CollectionRowSection`, `ModernHomeRows`) gắn `Modifier.nuvioCardDepth(...)`.
- Toàn bộ thẻ **Native Leanback** (`LeanbackModernRowAdapter`, `LeanbackPosterViewHolder`, `LeanbackEpisodeViewHolder`, `LeanbackAvatarViewHolder`) **chưa đọc `LocalCardDepthStyle`**, nên bật *"Viền sáng"* trong mục Độ sâu thẻ sẽ không thấy tác dụng trên Home Modern, Discover hay Detail Leanback.

### Ma trận hiện trạng theo từng mục

| Mục / Màn hình | Thành phần thực tế | Viền theo `PosterBorderStyle` | Hào quang tỏa sáng (Bloom Glow) | Viền sáng cạnh trên (`CardDepth`) |
|---|---|:---:|:---:|:---:|
| **Home — Catalog (Modern)** | `LeanbackModernRow` + `ModernRowFloatingFocusRingView` | ✅ | ✅ (`16dp` bloom) | ❌ |
| **Home — Continue Watching (Mở rộng)** | `FastExpandedContinueWatchingCard` (`LightweightCard`) | ✅ (`4dp`) | ❌ (`Glow.None`) | ✅ |
| **Home — Continue Watching (Chuẩn)** | `ContinueWatchingSection` (`Card`) | ❌ (`focusRing`) | ❌ | ✅ |
| **Home — Collections** | `CollectionRowSection` (`Card`) | ✅ | ⚠️ Chỉ khi bật riêng `focusGlowEnabled` | ✅ |
| **Library (Thư viện)** | `LibraryScreen` → `GridContentCard` (`LightweightCard`) | ✅ (viền phẳng) | ❌ (`Glow.None`) | ✅ |
| **Discover (Khám phá)** | `LeanbackDiscoverGrid` → `LeanbackNativeGrid` | ✅ | ✅ (`18dp` bloom, khi bật anim) | ❌ |
| **Search (Tìm kiếm)** | `FastLeanbackCatalogRowSection` → `LeanbackNativeRow` | ✅ | ✅ (`18dp` bloom, khi bật anim) | ❌ |
| **Catalog See All / Folder Detail** | `LeanbackCatalogSeeAllScreen` / `LeanbackFolderDetailScreen` | ✅ | ✅ (`18dp` bloom, khi bật anim) | ❌ |
| **Detail — Episodes / Cast / Similar / Trailers** | `Leanback*Section` → `LeanbackNativeRow` | ✅ | ✅ (`18dp` bloom, khi bật anim) | ❌ |
| **Calendar (Lịch chiếu)** | `CalendarDayPanel` / `CalendarMonthView` (`LightweightCard`) | ❌ (`focusRing`) | ❌ (`Glow.None`) | ❌ |
| **Live TV** | `LiveTvGuidePanels` (`PlayStoreGlowView`) | ⚠️ Không đọc `PosterBorderStyle` | ✅ (`18dp` bloom) | ❌ |
| **Stream Picker (Chọn nguồn phát)** | `StreamScreen` (`Card`) | ❌ (`focusRing`) | ❌ | ❌ |
| **Settings / Sidebar** | `SettingsDesignSystem` / `NativeSidebarView` | Theo Theme | ❌ (thiết kế phẳng) | ❌ |

---

## 3. Rủi ro & Lưu ý Kiến trúc

> [!IMPORTANT]
> **Rủi ro hiệu năng trên TV Box 2 GB RAM (Mi Box 4, Android 9)**:
> Hiệu ứng `BlurMaskFilter` / `setShadowLayer` trên Compose (`LightweightCard`) hoặc Android View (`PlayStoreGlowView`) cấp phát software layer tạm thời khi vẽ. Để giữ `P50 = 14 ms` và tránh `NativeAlloc GC`:
> - **CHỈ** bật glow trên **đúng 1 thẻ đang `isFocused == true`** (tuyệt đối không tạo glow khi chưa focus).
> - Tái sử dụng màu dominant đã cache từ `LeanbackColorEngine.getCachedColor(url)` (không decode lại bitmap full-size).
> - Trên `LightweightCard`, đảm bảo `clipToBounds` của `LazyVerticalGrid` / `LazyRow` không cắt cụt phần hào quang (`12–16dp` padding hoặc `zIndex(1f)`).

> [!WARNING]
> **Rủi ro Upstream Diff Budget**:
> - Không sửa `ModernHomeRows.kt` (budget `0`) và `ModernHomeRowsList.kt` (budget `0`).
> - Tận dụng tối đa các helper riêng (`PosterFocusRingStyle.kt`, `LightweightCard.kt`, `FastExpandedContinueWatchingCard.kt`, `GridContentCard.kt`, `LeanbackThemeStyle.kt`, `LeanbackBaseViewHolder.kt`) để giữ diff cực nhỏ và dễ rebase với upstream `dev`.

---

## 4. Kế hoạch Triển khai theo Giai đoạn (Phase-by-Phase Breakdown)

### Phase 1 — Tạo Helper Chung Giải Quyết Focus Glow cho Compose TV (`PosterFocusRingStyle.kt`)
- **Mục tiêu**: Tạo 1 hàm dùng chung `rememberPosterFocusGlow(focusRingStyle, isFocused, enabled)` trả về `androidx.tv.material3.Glow`:
  - Trả về `Glow.None` ngay khi `!isFocused`, `!enabled`, hoặc `PosterBorderStyle.NONE`.
  - Khi focus: dùng chính màu đã tính của `posterFocusRing` (đồng bộ 100% với `POSTER_COLOR`, `RAINBOW`, `THEME`, `SOLID_WHITE/RED/BLUE/GOLD`) với độ tỏa `12.dp–14.dp` (tương xứng thị giác với `ModernRowFloatingFocusRingView` trên Home nhưng nhẹ RAM trên Compose).
- **Phụ thuộc**: `PosterFocusRingStyle.kt`, `LightweightCard.kt` (đã hỗ trợ sẵn `focusedGlow`).

### Phase 2 — Đồng bộ Viền Sáng Focus Glow lên Tất cả Thẻ Poster/Media Compose
Áp dụng `rememberPosterFocusGlow(...)` + `rememberPosterFocusRingStyle(...)` cho các mục hiện đang bị mất hào quang:
1. **Library (Thư viện) & mọi nơi dùng `GridContentCard`**:
   - Cập nhật [GridContentCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/GridContentCard.kt) truyền `focusedGlow = posterFocusGlow` vào `LightweightCard`. Tự động phủ đồng loạt **Library**, **Grid Home**, và mọi màn fallback của Discover/Detail!
2. **Home — Continue Watching (Mở rộng & Tiêu chuẩn)**:
   - Cập nhật [FastExpandedContinueWatchingCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/FastExpandedContinueWatchingCard.kt) truyền `focusedGlow = posterFocusGlow` vào `LightweightCard`.
   - Cập nhật [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt) dùng `rememberPosterFocusRingStyle` + `CardDefaults.glow(focusedGlow = ...)` cho thẻ CW tiêu chuẩn.
3. **Calendar (Lịch chiếu)**:
   - Cập nhật [CalendarDayPanel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/calendar/CalendarDayPanel.kt) & [CalendarMonthView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/calendar/CalendarMonthView.kt) dùng `rememberPosterFocusRingStyle` + `focusedGlow` trên `LightweightCard`.
4. **Collections Row & ContentCard fallback**:
   - Cập nhật [ContentCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContentCard.kt) dùng `rememberPosterFocusRingStyle` + `CardDefaults.glow(...)` để chế độ Classic Home cũng đồng nhất.
5. **Live TV (`LiveTvGuidePanels.kt`)**:
   - Tôn trọng `LocalPosterBorderStyle` (khi người dùng chọn `SOLID_*` hoặc `NONE` thì Live TV đổi màu/ẩn glow theo đúng cài đặt, thay vì luôn cứng màu logo kênh).

### Phase 3 — Đồng bộ "Viền sáng cạnh trên" (`CardDepthEffect`) vào Native Leanback *(Tùy chọn theo xác nhận của bạn)*
- Mở rộng `LeanbackThemeStyle` nhận thêm `cardDepthStyle: CardDepthStyle = LocalCardDepthStyle.current`.
- Tạo 1 `Drawable` siêu nhẹ tái sử dụng (0 allocation/frame, vẽ 1 đường `LinearGradient` 1dp + sheen 22% trên cùng) gắn lên `mediaClipContainer.foreground` trong `LeanbackModernRowAdapter` và `LeanbackPosterViewHolder` / `LeanbackEpisodeViewHolder` **chỉ khi `cardDepthStyle.isEnabledFor(surface) == true`**.
- Khi bật **Cài đặt → Bố cục → Độ sâu thẻ → Viền sáng**, hiệu ứng sẽ hiển thị đồng bộ trên **cả Home Modern, Discover, Search, Detail Leanback lẫn Library/CW**.

### Phase 4 — Mở rộng sang Stream Picker & Nút hành động Detail *(Tùy chọn)*
- Nếu người dùng muốn viền sáng glow xuất hiện cả trên **danh sách nguồn phát (`StreamScreen`)** và **nút Play / Library ở màn Chi tiết phim (`HeroSection`)**, áp dụng `CardDefaults.glow` nhẹ (`8.dp`) theo màu accent/focusRing cho các thẻ này.

---

## 5. Kế hoạch Kiểm chứng (Verification Plan)

### Kiểm thử Tự động (Automated)
1. Chạy `scripts/check-upstream-diff-budget.ps1` → bắt buộc **DIFF BUDGET GATE PASSED!**.
2. Bổ sung unit test kiểm tra logic ánh xạ `PosterBorderStyle` → `Glow` (đảm bảo `NONE` → `Glow.None`, `SOLID_*` → đúng màu solid, `POSTER_COLOR` → dùng dominant color, `!isFocused` → `Glow.None`).
3. Chạy `:app:testFullDebugUnitTest` (toàn bộ bộ test liên quan UI/theme/home) + `:app:compilePlaystoreDebugKotlin` + `:app:assembleFullRelease` (tuần tự).

### Kiểm thử Trực quan & Hiệu năng trên Mi Box 4 (`192.168.7.142:5555`)
1. Cài đè APK release (`adb install -r`, giữ nguyên dữ liệu).
2. Chụp `screencap` so sánh trực tiếp viền sáng trên 6 màn hình:
   - **Home** (Catalog row + Continue Watching)
   - **Library (Thư viện)**
   - **Discover (Khám phá)**
   - **Calendar (Lịch chiếu)**
   - **Detail (Chi tiết phim)**
   - **Live TV**
3. Kiểm tra `dumpsys gfxinfo` (cuộn nhanh trên Library & Home: giữ `P50 ≤ 16 ms`) và `dumpsys meminfo` (`Native Heap` không tăng đột biến), `0` Crash / `0` ANR.
