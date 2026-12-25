# PLAN: Kiểm Toán Toàn Bộ Thanh Điều Hướng (Navigation Bar / Sidebar) & Tối Ưu Mượt 60fps Như Menu Cài Đặt

- **Ngày kiểm toán:** `2026-12-25`
- **Chuẩn đối chiếu hiệu năng:** Menu Cài đặt sau commit `464ef2261` (*Unified 60fps Compose Focus Tree + Zero-Recomposition `drawBehind` + `0ms` focus handoff*)
- **Phạm vi `/plan`:** Chỉ phân tích chiến lược và lập kế hoạch; **chưa sửa code nguồn, chưa commit**.

> [!IMPORTANT]
> **Kết luận cốt lõi sau khi soi toàn bộ mã nguồn thanh điều hướng:**
> Hiện tại hệ thống thanh điều hướng đang tồn tại **song song 3 kiến trúc tách rời** (`FastNativeSidebarScaffold` [mặc định luôn bật], `ModernSidebarScaffold`, `LegacySidebarScaffold`) cộng thêm `CollapsedSidebarPill` và `LegacySidebarBlurSnapshot`.
> Chính kiến trúc lai mặc định **`Compose (FastNativeSidebarScaffold) ↔ AndroidView (NativeSidebarView)`** lại đang mắc **bão recomposition toàn scaffold 60 lần/giây khi mở/đóng**, **hủy và dựng mới toàn bộ 25+ View con mỗi lần mở**, **nhấp nháy biến mất 150–200ms khi bật blur Android < 12**, **3 vòng lặp tranh chấp focus**, và **vô hiệu hóa hoàn toàn nút gạt Thanh bên hiện đại/cổ điển trong Cài đặt**.
> Đồng thời, bản thuần Compose upstream (`ModernSidebarBlurPanel` & `LegacySidebarButton`) cũng chạy **8 animation đồng thời + recompose `Card` mỗi nhịp D-pad**, khiến cả 2 nhánh đều chưa đạt độ mượt tức thì 60fps như Menu Cài đặt hiện tại.

---

## 1. Báo Cáo Kiểm Toán Toàn Bộ 13 Vấn Đề Thực Tế Trong Code Hiện Tại

### A. Nhóm Lỗi Gây Giật Khựng & Tụt FPS Trên Nhánh Mặc Định (`FastNativeSidebarScaffold`)

| # | Mức độ | Vị trí code | Nguyên nhân gốc & Triệu chứng thực tế | So sánh với Menu Cài Đặt (`464ef2261`) |
|---|---|---|---|---|
| **1** | **CRITICAL** | [FastNativeSidebarScaffold.kt:234-259](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L234-L259), [L508](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L508), [L521](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L521), [L567](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L567) | **Bão Recomposition toàn bộ Scaffold 60 lần/giây khi mở/đóng:** `sidebarSurfaceAlpha by animateFloatAsState(...)` và `sidebarExpandProgress by sidebarTransition.animateFloat(...)` dùng `by` đọc thẳng `.value` trong thân Composable gốc → **mỗi frame** trong suốt 220ms mở (~14 frame) và 180ms đóng (~11 frame), Compose recompose toàn bộ `FastNativeSidebarScaffold`, đánh giá lại `Box` bọc `NuvioNavHost`, tạo mới `Modifier.hazeEffect`, và gọi lại toàn bộ **`AndroidView(update = { ... })`** 14 lần liên tiếp (`setHeader`, `setItems`, `setSelectedRoute`, gán lại 5 lambda, `resetClosingState`, `hasFocus`). *(Upstream đã sửa bằng `State<Float>` ở commit `670948ac6`, nhưng `FastNativeSidebarScaffold` chưa có.)* | `SettingsScreen` giữ state ở `State<T>` / `derivedStateOf` và chỉ đọc ở pha Draw (`drawBehind` / `graphicsLayer`), **0 recompose theo frame**. |
| **2** | **CRITICAL** | [FastNativeSidebarScaffold.kt:513](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L513), [L599-665](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L599-L665) | **Hủy sạch và inflate lại toàn bộ `NativeSidebarView` mỗi lần đóng/mở:** Khi đóng, `if (showExpandedPanel)` tháo `AndroidView` → `onRelease` hủy toàn bộ 25+ View con. Khi mở lại, khung hình đầu tiên phải cấp phát & inflate lại `LinearLayout`, `FrameLayout`, 7×(`LinearLayout` + `ImageView` + `TextView` + `GradientDrawable`) + nạp vector drawable trên Main Thread → tụt frame ngay khung mở đầu và làm `openSidebarNow()` trượt focus ở frame 0 (`nativeSidebarRef == null`). | `SettingsScreen` dùng 1 cây Compose thống nhất, **0 `AndroidView`**, **0 inflate View**. |
| **3** | **HIGH** | [FastNativeSidebarScaffold.kt:278](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L278), [L508](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L508), [L690](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L690), [LegacySidebarBlurSnapshot.kt:68-131](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LegacySidebarBlurSnapshot.kt#L68-L131) | **Nhấp nháy biến mất 150–200ms khi bật Blur trên Android < 12:** `awaitingLegacyBlurSnapshot` ẩn cả Panel lẫn `CollapsedSidebarPill` (`alpha = 0f`) trong lúc đợi 2 frame `withFrameNanos` + `PixelCopy` (timeout `140ms`) + `StackBlur`. Riêng API 24–25 gọi `decorView.draw(canvas)` **đồng bộ trên Main Thread** gây khựng hẳn khung hình. | Không bao giờ ẩn UI chờ nền vẽ phụ; phản hồi thị giác ngay frame 0 (`0ms`). |
| **4** | **HIGH** | [FastNativeSidebarScaffold.kt:449-457](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L449-L457), [MainActivity.kt:2763-2865](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2763-L2865) | **`CollapsedSidebarPill` gây re-layout & recompose root Scaffold khi đang cuộn Home:** Bấm Lên/Xuống ở Home lọt ra `onKeyEvent` làm đổi `isFloatingPillIconOnly` và `pillExpandRequestCount++` ngay trong thân root Scaffold → recompose scope bọc `NuvioNavHost` + kích hoạt `AnimatedVisibility(expandHorizontally / shrinkHorizontally)` đo & dàn trang lại pill từng frame đúng lúc đang cuộn. Khi bật blur Android 12+, pill còn giữ `hazeEffect(24.dp)` chạy GPU blur thường trực trên nền Home. | `SettingsScrollIndicators` dùng `derivedStateOf` + `graphicsLayer` thuần GPU, **cấm `AnimatedVisibility`** để không bao giờ re-layout. |

### B. Nhóm Lỗi Cây Focus Kép, Trễ Nhịp & Mất Focus Khi Trả Về Nội Dung

| # | Mức độ | Vị trí code | Nguyên nhân gốc & Triệu chứng thực tế |
|---|---|---|---|
| **5** | **CRITICAL** | [FastNativeSidebarScaffold.kt:139](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L139), [L344-377](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L344-L377), [L652](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L652), [NativeSidebarView.kt:454-469](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L454-L469) | **3 vòng lặp tranh chấp focus song song khi mở & mất focus khi đóng ở 6/7 màn gốc:** Khi mở, `onAttachedToWindow` (4 runnable `0/45/100/200ms`), `AndroidView.update`, và `LaunchedEffect` (loop `16ms/120ms` trong 3 giây) cùng bắn `requestFocus()`. Khi bấm Phải đóng sidebar trên **6 màn gốc không gắn `LocalContentFocusRequester`** (`Settings`, `Library`, `Discover`, `Search`, `Calendar`, `LiveTV`), `prepareForDetach()` xóa sạch focus rồi `contentFocusRequester.requestFocus()` ném `IllegalStateException` bị nuốt → mất focus hoặc rơi ngẫu nhiên vào phần tử đầu màn hình! |
| **6** | **HIGH** | [FastNativeSidebarScaffold.kt:215](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L215), [MainActivity.kt:2407](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2407), [L2675](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2675) | **Độ trễ nhân tạo `delay(95L)` khi đóng Sidebar:** Cơ chế `sidebarCollapsePending` chèn chờ cứng `95ms` trước khi bắt đầu đóng sidebar khi chuyển route hoặc bấm Phải (trong `ModernSidebarScaffold`) → tạo cảm giác trễ nhịp rõ rệt so với phản hồi `0ms` ở Menu Cài đặt. |

### C. Nhóm Lỗi Tính Năng, Tương Thích Cài Đặt, Giao Diện & RTL

| # | Mức độ | Vị trí code | Nguyên nhân gốc & Triệu chứng thực tế |
|---|---|---|---|
| **7** | **CRITICAL** | [MainActivity.kt:1056](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1056), [L1485-1545](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1485-L1545), [FastUiConfig.kt:13](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/fast/FastUiConfig.kt#L13) | **Nút gạt `Thanh bên hiện đại (Modern Sidebar)` trong Cài đặt → Bố cục bị vô hiệu hóa 100%:** `FastUiConfig.useNativeSidebar = true` luôn ép chạy `FastNativeSidebarScaffold`, bỏ qua hoàn toàn `modernSidebarEnabled`. Người dùng tắt Modern Sidebar để dùng Legacy Rail nhưng giao diện không hề thay đổi. |
| **8** | **HIGH** | [NativeSidebarView.kt:71-84](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L71-L84), [L130-154](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L130-L154), [L260-355](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L260-L355), [L493-504](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L493-L504), [L579-625](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L579-L625) | **Thiếu tính năng & lỗi UI trong `NativeSidebarView`:** (a) Bỏ rơi `activeProfileAvatarImageUrl` (mất ảnh đại diện profile thật); (b) Hardcode màu `#E0E0E0`/`#B0B3B8`/`#E65100` lệch theme; (c) Hardcode `KEYCODE_DPAD_RIGHT`/`LEFT` → **hỏng hoàn toàn trên ngôn ngữ RTL**; (d) Cấp phát `GradientDrawable` mới mỗi lần focus Profile; (e) `paint.isFakeBoldText` không gọi `invalidate()`; (f) Không có cuộn dọc → có thể cắt mất mục `Cài đặt` ở TV 720p / cỡ chữ lớn; (g) Hardcode icon theo chuỗi route thay vì dùng `DrawerItem.icon`/`iconRes`. |
| **9** | **HIGH** | [MainActivity.kt:1508-1545](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1508-L1545), [L2167](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2167), [L2604](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2604), [CustomNavGraph.kt:21](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt#L21) | **`ModernSidebarScaffold` & `LegacySidebarScaffold` thiếu kết nối với các màn hình fork:** Cả 2 scaffold thuần Compose đều **chưa cung cấp `LocalOpenSidebar`**, dùng `contentFocusRequester` riêng lệch với `UpdateBannerHost`, và `ModernSidebarScaffold` quên truyền `discoverIsRoot` vào `NuvioNavHost`. Đồng thời `Screen.LiveTv.route` trong `CustomNavGraph.kt` thiếu `LocalRootContentInset.current` nên bị Legacy Rail đè lên khi ở chế độ cổ điển. |

### D. Nhóm Lỗi Hiệu Năng Trong Chính `ModernSidebarBlurPanel` & `LegacySidebarButton`

| # | Mức độ | Vị trí code | Nguyên nhân gốc & Triệu chứng thực tế |
|---|---|---|---|
| **10** | **CRITICAL** | [ModernSidebarBlurPanel.kt:233-454](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ModernSidebarBlurPanel.kt#L233-L454) | **`SidebarNavigationItem` chạy 8 animation song song + recompose `Card` mỗi nhịp D-pad:** Mỗi item dùng `androidx.tv.material3.Card` + `var isFocused by remember` + **4 animation chạy cùng lúc** (`animateColorAsState` × 3 + `animateFloatAsState(1.1f)` × 1). Mỗi lần nhấn Lên/Xuống, item cũ và item mới tạo ra **8 animation song song + recompose `Card` + `AutoResizeText` + `CompositingStrategy.Offscreen`** → giật khung hình trên TV Box RAM 2GB (đây là nguyên nhân gốc ban đầu khiến fork phải viết `NativeSidebarView`). |
| **11** | **HIGH** | [MainActivity.kt:1966-2285](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1966-L2285) | **`LegacySidebarButton` & `LegacySidebarScaffold` mắc lỗi y hệt + `animateDpAsState` re-layout:** `LegacySidebarButton` cũng dùng `Card` + 3 `animateColorAsState` + 1 `animateFloatAsState`; `itemWidth` và `rootContentInset` dùng `animateDpAsState` gây re-measure & re-layout từng frame. |
| **12** | **MEDIUM** | [FastNativeSidebarScaffold.kt:116-129](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L116-L129), [MainActivity.kt:2344-2353](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L2344-L2353) | **State nội bộ của Sidebar đặt chung scope với `NuvioNavHost`:** `sidebarHasFocus`, `isFloatingPillIconOnly`, `pillExpandRequestCount`, `focusedDrawerIndex`, `legacyBlurImageBitmap` nằm ngay trong thân hàm bọc `NuvioNavHost` → thay đổi trạng thái phụ của thanh điều hướng đánh dấu dirty cả scope chứa màn hình chính. |
| **13** | **LOW** | [SidebarNavigation.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/SidebarNavigation.kt), [NuvioTopBar.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NuvioTopBar.kt) | **Code thừa từ upstream (0 nơi gọi):** Ghi nhận để không tốn công sửa và **tuyệt đối không xóa** (tuân thủ Diff Budget Gate: `0 deleted upstream files`). |

---

## 2. Bản Đồ Kiểm Tra Thanh Điều Hướng Trên Toàn Bộ 7 Màn Hình Gốc

| # | Màn hình gốc | Cách mở Sidebar hiện tại | Vấn đề khi mở / đóng hiện tại | Yêu cầu sau tối ưu |
|---|---|---|---|---|
| 1 | **Trang chủ (`Home`: Modern / Classic / Grid)** | `LocalOpenSidebar` (từ Leanback/Grid/Hero) + `Back` / Long-press `Back` | Recomposition storm 14 frame khi mở; pill re-layout mỗi khi bấm Lên/Xuống; `Modern/Legacy` thiếu `LocalOpenSidebar` | Mở/đóng tức thì 60fps, trả focus chính xác về đúng poster/row cũ qua `contentFocusRequester` + `restoreFocusToActiveRow()` |
| 2 | **Khám phá (`Discover`)** | `LocalOpenSidebar` (trong `LeanbackDiscoverGrid` & `SearchDiscoverSection`) + `Back` | `ModernSidebarScaffold` thiếu `discoverIsRoot` & `LocalOpenSidebar`; đóng sidebar mất `contentFocusRequester` | Hỗ trợ đủ `LocalOpenSidebar`, `discoverIsRoot`, `focusRestorer()` giữ đúng thẻ đang đứng |
| 3 | **Live TV (`LiveTv`)** | `LocalOpenSidebar` (`LiveTvGuideScreen:892`) + `Back` | `CustomNavGraph` thiếu `LocalRootContentInset` cho Legacy Rail; đóng sidebar không gắn `contentFocusRequester` | Tự dịch `LocalRootContentInset` ở chế độ Legacy; mở/đóng trả đúng focus về kênh/nhóm đang chọn |
| 4 | **Tìm kiếm (`Search`)** | Bubble `Key.DirectionLeft` lên root `onKeyEvent` + `Back` (pill tự ẩn) | Đóng sidebar không gắn `contentFocusRequester`; ẩn bàn phím mềm khi chuyển route | Gọi `keyboardController?.hide()`, trả focus mượt về ô tìm kiếm/kết quả khi bấm Phải đóng |
| 5 | **Thư viện (`Library`)** | `LocalOpenSidebar` (`LibraryScreen:522, 567, 653`) + `Back` | Thiếu `LocalOpenSidebar` ở Modern/Legacy; đóng sidebar rơi focus ngẫu nhiên | Mở/đóng tức thì, trả đúng focus về tab/poster đang chọn qua `focusRestorer` |
| 6 | **Lịch phát sóng (`Calendar`)** | `LocalOpenSidebar` (`CalendarMonthView:455`) + `Back` | Thiếu `LocalOpenSidebar` ở Modern/Legacy; đóng sidebar mất vị trí ngày đang chọn | Trả focus chính xác về ô ngày / danh sách đang đứng |
| 7 | **Cài đặt (`Settings`: Classic / Zen / Horizon)** | Bubble `Key.DirectionLeft` từ Rail / TopBar tab đầu + `Back` | Mở/đóng hiện tạo 2 cây Focus đánh nhau với cây Focus thống nhất mới tối ưu của Settings | Chung **1 cây Focus Compose duy nhất** với `SettingsScreen` → bấm Trái mở Sidebar và bấm Phải quay lại đúng mục Rail/TopBar trong 1 frame (`0ms`)! |

---

## 3. Phân Tích Kiến Trúc & Lựa Chọn Hướng Triển Khai

> [!IMPORTANT]
> **Bài học trực tiếp từ Menu Cài Đặt (`464ef2261`):**
> Lý do Menu Cài đặt đạt 60fps mượt mà và 0 lỗi focus là nhờ **1 cây Focus Compose thống nhất** kết hợp **vẽ nền/viền trong `drawBehind` (0 recomposition, 0 `Card`, 0 animation chồng chéo)** và **0ms artificial delay**.
> Áp dụng **chính xác công thức đó** cho Thanh Điều Hướng sẽ giải quyết triệt để cả **12/12 vấn đề thực tế** mà vẫn tôn trọng 100% thiết kế Modern & Legacy Sidebar.

### Phương Án 1 (KHUYẾN NGHỊ MẠNH) — Kiến Trúc 1 Cây Focus Compose Thống Nhất 60fps (*Zero-Recomposition Unified Sidebar*)
Thay thế nhánh hybrid `AndroidView` (`FastNativeSidebarScaffold` + `NativeSidebarView`) bằng **1 cây Focus Compose thống nhất tối ưu 60fps** dùng chung cho cả 2 chế độ **Modern Floating Sidebar** và **Legacy Full-Height Sidebar**:

1. **Cô lập State hoàn toàn khỏi `NuvioNavHost` (`SidebarScaffoldState` / tách Composable Overlay):**
   - Toàn bộ state động của thanh điều hướng (`sidebarExpandProgressState`, `sidebarSurfaceAlphaState`, `isFloatingPillIconOnly`, `focusedDrawerIndex`, `legacyBlurBitmap`) nằm trong lớp overlay độc lập và **chỉ đọc trong `graphicsLayer { }` / `drawBehind { }`** → **0 recomposition lên `NuvioNavHost`** khi mở/đóng sidebar hay cuộn Home!
2. **Nâng cấp `ModernSidebarBlurPanel` & `LegacySidebarButton` chuẩn Zero-Recomposition (`SettingsDesignSystem` pattern):**
   - Bỏ hoàn toàn `androidx.tv.material3.Card`, bỏ hoàn toàn 4 animation song song (`animateColorAsState` × 3 + `animateFloatAsState` scale `1.1f`) trên `SidebarNavigationItem`, `SidebarProfileItem`, `LegacySidebarButton` và nút Profile Legacy.
   - Chuyển sang `Box`/`Row` nhẹ + **`drawBehind { ... }`** đọc `focusState.value` ở pha Draw + `clickable(interactionSource = null, indication = null)` → **0 recomposition, 0 animation chồng chéo, 0ms trễ khi giữ phím Lên/Xuống**!
   - Dùng `focusState` để đổi màu icon/chữ sắc nét, hỗ trợ đầy đủ `ProfileAvatarCircle` (có ảnh avatar thật), `BrandWordmark`, `NuvioTheme.palette` / `focusRing`, RTL 100%, và bọc danh sách bằng `Column` có `verticalScroll` để không bao giờ bị cắt mục `Cài đặt` ở độ phân giải thấp.
3. **Mở/Đóng `0ms` & Trả Focus Chuẩn Trên Cả 7 Màn Gốc:**
   - Gỡ bỏ hoàn toàn `delay(95L)` của `sidebarCollapsePending` khi bấm Phải đóng sidebar (đóng ngay lập tức, trả focus ngay frame kế tiếp).
   - Dùng `Modifier.focusGroup().focusRestorer()` trên lớp bọc nội dung `NuvioNavHost` + kết hợp `contentFocusRequester` chung với `UpdateBannerHost` → khi bấm Phải đóng sidebar trên **bất kỳ màn nào trong 7 màn gốc** (`Home`, `Discover`, `LiveTV`, `Search`, `Library`, `Calendar`, `Settings`), focus quay về **đúng 100% vị trí cũ** thay vì rơi ngẫu nhiên!
   - Nối đầy đủ `LocalOpenSidebar`, `LocalContentFocusRequester`, `LocalSidebarExpanded`, `discoverIsRoot` cho CẢ `ModernSidebarScaffold` và `LegacySidebarScaffold`; thêm `LocalRootContentInset` cho `Screen.LiveTv.route` trong `CustomNavGraph.kt`.
   - Khôi phục hoạt động thật cho nút gạt `Thanh bên hiện đại (Modern Sidebar)` trong `Cài đặt → Bố cục → Thanh bên`, đồng thời tối ưu `LegacySidebarScaffold` (bỏ `animateDpAsState` re-layout) để **cả 2 kiểu thanh điều hướng đều mượt 60fps**.
   - Giữ an toàn `isBlockedContentKey`: nếu sidebar đang mở mà focus lạc ra ngoài, tự kéo ngay focus về `drawerItemFocusRequesters[targetRoute]` thay vì nuốt phím im lặng.
   - Bảo toàn `Decision 5A` (*Back khi đóng → mở sidebar; Back khi mở → 2 lần trong 2s để thoát app; Long-press Back → mở thẳng sidebar*).
4. **Sửa Triệt Để Blur (Android 12+ & Android < 12) & `CollapsedSidebarPill`:**
   - Giữ `LegacySidebarBlurSnapshot.kt` cho người dùng bật blur trên Android `< 12`, nhưng **bỏ `awaitingLegacyBlurSnapshot` (`alpha = 0f`)** → panel hiện ngay lập tức ở frame 0 với nền bán trong suốt `0.88f`, ảnh blur `PixelCopy` (API 26+) vẽ đè mượt sau khi xong (API 24–25 bỏ `decorView.draw` đồng bộ trên Main Thread để không bao giờ khựng).
   - Tối ưu `CollapsedSidebarPill`: cô lập `isFloatingPillIconOnly` thành sub-composable riêng, bỏ `AnimatedVisibility(expandHorizontally/shrinkHorizontally)` gây re-layout khi đang cuộn Home (thay bằng chuyển đổi nhẹ không re-layout toàn scaffold), giữ `hazeSource` ổn định (`showSidebar && useRealtimeHazeBlur`).
5. **Dọn dẹp code hybrid `FastNativeSidebarScaffold.kt` & `NativeSidebarView.kt`:**
   - Cả 2 file đều là file fork mới thêm (không có trên `upstream/dev`) → xóa sạch (tương tự `464ef2261` xóa `settings/nativeengine/*`) không vi phạm Diff Budget Gate (`Deleted upstream files: 0`), hoặc tắt cờ `FastUiConfig.useNativeSidebar = false` theo lựa chọn của bạn.

### Phương Án 2 (Dự Phòng) — Giữ `FastNativeSidebarScaffold` Hybrid & Vá Từng Lỗi
- Vá `State<Float>` trong `FastNativeSidebarScaffold` để chặn bão recomposition 14 lần/open; giữ `NativeSidebarView` luôn attach (`View.GONE`) thay vì hủy/tạo mới; viết lại RTL, Coil avatar, ScrollView, theme colors trong `NativeSidebarView`; sửa `awaitingLegacyBlurSnapshot`; thêm nhánh `if (!modernSidebarEnabled) LegacySidebarScaffold(...)` và vẫn phải tối ưu riêng `LegacySidebarScaffold` + `CollapsedSidebarPill`.
- **Nhược điểm:** Vẫn duy trì **2 cây focus `Compose ↔ AndroidView`**, vẫn giữ phức tạp `ViewTreeObserver` + retry loop + nguy cơ `ComposeRuntimeError` khi detach, và phải bảo trì song song 2 bộ UI cho cùng một thanh điều hướng.

> [!WARNING]
> **Kiểm tra Diff Budget Gate (`scripts/check-upstream-diff-budget.ps1`):**
> Cả 2 phương án đều **KHÔNG chạm** vào bất kỳ file hotspot bị giới hạn dòng nào (`ModernHomeRows.kt: 0/0`, `ModernHomeRowsList.kt: 0/0`, `PlayerSettingsDataStore.kt`, `app/build.gradle.kts`, `proguard-rules.pro`, `compose_stability_config.conf`, `ids.xml`), **KHÔNG xóa file upstream** (`SidebarNavigation.kt` và `NuvioTopBar.kt` giữ nguyên), và **KHÔNG sửa `strings.xml` ngoài `values-vi`**.

---

## 4. Chuỗi Phụ Thuộc Triển Khai (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Zero-Recomposition Panel & Items\n(ModernSidebarBlurPanel + LegacySidebarButton)"] --> P2["Phase 2: Unified 1-Tree Focus & State Isolation\n(MainActivity Modern/Legacy Scaffolds + LiveTV Inset)"]
    P2 --> P3["Phase 3: CollapsedSidebarPill & Legacy Blur 0ms\n(No Re-Layout Pill + No Blank-Flash Blur)"]
    P3 --> P4["Phase 4: Cleanup Hybrid Code & Lock Policy Tests\n(FastUiConfig + FastSidebarPolicyTest)"]
    P4 --> P5["Phase 5: Verification\n(Diff Budget + Unit Tests + MuMuPlayer gfxinfo)"]
```

---

## 5. Phân Rã Nhiệm Vụ Kỹ Thuật Theo Phase (Surgical Task Distribution)

### Phase 1 — Nâng Cấp Zero-Recomposition Cho Nút & Panel Thanh Điều Hướng
- **Phụ trách:** `mobile-developer` (Compose TV UI / Performance)
- **Tác động file:** [ModernSidebarBlurPanel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ModernSidebarBlurPanel.kt), [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) (`LegacySidebarButton` & Legacy Profile Item)
- **Đầu việc:**
  - `NAV-1.1`: Viết lại `SidebarNavigationItem` trong `ModernSidebarBlurPanel.kt` theo chuẩn `SettingsRailButton`: thay `Card` + 4 `animate*AsState` bằng `Row` + `focusState = remember { mutableStateOf(false) }` + `drawBehind` (pill bo tròn `NuvioRadii.tokens.full`, fill focus/selected + focusRing nhất quán theme, `clickable(interactionSource = null, indication = null)`, 0 animation scale `1.1f`, 0 `CompositingStrategy.Offscreen` mỗi nhịp focus).
  - `NAV-1.2`: Viết lại `SidebarProfileItem` trong `ModernSidebarBlurPanel.kt` cùng mẫu `drawBehind` zero-recomposition, giữ nguyên `ProfileAvatarCircle(avatarImageUrl = ...)` và hỗ trợ `FocusRequester` cho điều hướng từ mục đầu lên Profile.
  - `NAV-1.3`: Thêm `verticalScroll(rememberScrollState())` an toàn cho cột danh sách mục trong `ModernSidebarBlurPanel` để không cắt mục `Cài đặt` ở màn hình 720p / cỡ chữ lớn; đọc `sidebarExpandProgressState` thuần trong `graphicsLayer` và `hazeEffect` (không đọc ở thân Composition).
  - `NAV-1.4`: Nâng cấp `LegacySidebarButton` và nút Profile trong `LegacySidebarScaffold` (`MainActivity.kt`) lên cùng chuẩn `Box`/`Row` + `drawBehind` (xóa `Card` + 3 `animateColorAsState` + 1 `animateFloatAsState` + `animateDpAsState` re-layout `itemWidth`).

### Phase 2 — Hợp Nhất 1 Cây Focus Compose, Cô Lập State & Sửa Đủ 7 Màn Gốc
- **Phụ trách:** `mobile-developer` (Navigation & Focus Architecture)
- **Tác động file:** [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt), [CustomNavGraph.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt), [LayoutPreferenceDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/LayoutPreferenceDataStore.kt) *(nếu đổi default `modernSidebarEnabled`)*
- **Đầu việc:**
  - `NAV-2.1`: Chuyển nhánh mặc định tại `MainActivity.kt:1485` sang kiến trúc Unified Compose 60fps tôn trọng `modernSidebarEnabled` (`ModernSidebarScaffold` khi bật, `LegacySidebarScaffold` khi tắt), đồng bộ lại `hideBuiltInHeadersForFloatingPill = modernSidebarEnabled && !sidebarCollapsed`.
  - `NAV-2.2`: Truyền chung `contentFocusRequester` (từ `UpdateBannerHost`) vào cả `ModernSidebarScaffold` & `LegacySidebarScaffold`; cung cấp đầy đủ `LocalOpenSidebar`, `LocalSidebarExpanded`, `LocalContentFocusRequester`, và truyền `discoverIsRoot = Screen.Discover.route in rootRoutes` vào `NuvioNavHost`.
  - `NAV-2.3`: Cô lập state nội bộ của sidebar/pill (`sidebarExpandProgressState`, `sidebarSurfaceAlphaState`, `isFloatingPillIconOnly`, `focusedDrawerIndex`, `sidebarHasFocus`, `legacyBlurImageBitmap`) ra khỏi scope chứa `NuvioNavHost` bằng composable tách lớp (truyền `content: @Composable () -> Unit` ổn định) → **0 recomposition thừa lên màn hình chính**.
  - `NAV-2.4`: Xóa độ trễ `delay(95L)` ở `sidebarCollapsePending` khi bấm Phải đóng sidebar; chuyển sang đóng ngay frame 0 + trả focus tức thì về nội dung qua `Modifier.focusGroup().focusRestorer()` bọc `NuvioNavHost` + fallback `contentFocusRequester` (nhớ đúng vị trí focus trên cả 7 màn gốc: `Home`, `Discover`, `LiveTV`, `Search`, `Library`, `Calendar`, `Settings`).
  - `NAV-2.5`: Chuyển request focus khi mở sidebar từ `repeat(2) { withFrameNanos { } }` sang thử `requester.requestFocus()` đồng bộ trước rồi retry theo `withFrameNanos` (tối đa `200ms`, giống `SettingsScreen.kt`); nâng cấp `isBlockedContentKey` tự gọi `requestFocus()` về sidebar nếu focus lỡ còn ở nội dung thay vì nuốt phím im lặng; bảo toàn `Decision 5A` (`Back` mở / `Back` × 2 thoát / Long-press `Back` mở thẳng) và hỗ trợ đầy đủ `isRtl`.
  - `NAV-2.6`: Bổ sung `LocalRootContentInset.current` cho `Screen.LiveTv.route` trong [CustomNavGraph.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt#L21) để không bị Legacy Rail đè khi tắt Modern Sidebar.

### Phase 3 — Tối Ưu `CollapsedSidebarPill` & Legacy Blur `0ms` (Android < 12)
- **Phụ trách:** `mobile-developer` (Graphics & Rendering)
- **Tác động file:** [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt), [ModernSidebarBlurPanel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ModernSidebarBlurPanel.kt), [LegacySidebarBlurSnapshot.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LegacySidebarBlurSnapshot.kt)
- **Đầu việc:**
  - `NAV-3.1`: Tách `CollapsedSidebarPill` thành slot độc lập giữ riêng state `isFloatingPillIconOnly` & auto-collapse timer; bỏ `AnimatedVisibility(expandHorizontally / shrinkHorizontally)` gây re-layout khi đang cuộn Home (thay bằng ẩn/hiện text tức thì gọn nhẹ hoặc chỉ cập nhật khi idle, tôn trọng `NuvioTheme.animationsEnabled`).
  - `NAV-3.2`: Tích hợp `LegacySidebarBlurSnapshot` (Android `< 12` khi bật blur) vào `ModernSidebarScaffold` **không dùng `awaitingLegacyBlurSnapshot` (`alpha = 0f`)** — panel hiện tức thì với nền bán trong suốt `0.88f` ở frame 0, ảnh `PixelCopy` + `StackBlur` (API 26+) gắn mượt khi sẵn sàng; trên API 24–25 bỏ qua `captureWithSoftwareCanvas` (`decorView.draw` đồng bộ trên Main Thread) để tránh khựng.
  - `NAV-3.3`: Giữ `shouldApplySidebarHaze = showSidebar && useRealtimeHazeBlur` ổn định (không đổi modifier chain của `NuvioNavHost` mỗi lần đóng/mở), tôn trọng hoàn toàn `NuvioTheme.animationsEnabled` trên mọi `animateFloatAsState` / `updateTransition` của cả `ModernSidebarScaffold` và `LegacySidebarScaffold`.

### Phase 4 — Dọn Dẹp Code Hybrid & Khóa Cứng Policy Unit Tests
- **Phụ trách:** `quality-inspector` / `mobile-developer`
- **Tác động file:** [FastUiConfig.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/fast/FastUiConfig.kt), [FastNativeSidebarScaffold.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt), [NativeSidebarView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt), `app/src/test/java/com/nuvio/tv/ui/components/FastSidebarPolicyTest.kt`
- **Đầu việc:**
  - `NAV-4.1`: Tắt `FastUiConfig.useNativeSidebar = false` và xóa code chết hybrid fork (`FastNativeSidebarScaffold.kt`, `NativeSidebarView.kt`, `NativeSidebarFocusPolicyTest.kt`) nếu bạn xác nhận dọn sạch như `settings/nativeengine/*`.
  - `NAV-4.2`: Tạo `FastSidebarPolicyTest.kt` (tương tự `FastSettingsEnginePolicyTest.kt`) khóa cứng toàn bộ bất biến 60fps:
    - `ModernSidebarBlurPanel` & `LegacySidebarButton` không dùng `androidx.tv.material3.Card`, không dùng `animateColorAsState` / `animateFloatAsState` scale trên từng item, dùng `drawBehind`.
    - `ModernSidebarScaffold` & `LegacySidebarScaffold` đều cung cấp `LocalOpenSidebar`, dùng `contentFocusRequester` chung, không có `delay(95L)` khi bấm Phải đóng, không có `AnimatedVisibility(expandHorizontally)` trong `CollapsedSidebarPill`.
    - `CustomNavGraph` áp dụng `LocalRootContentInset` cho `Screen.LiveTv.route`.
    - `LegacySidebarBlurSnapshot` không chạy `decorView.draw` đồng bộ trên Main Thread và không chặn hiển thị bằng `awaitingLegacyBlurSnapshot`.

### Phase 5 — Kiểm Chứng Toàn Diện (Verification Plan)
- **Phụ trách:** `quality-inspector`

#### A. Kiểm Tra Tự Động (Bắt buộc 100% PASS)
1. **Diff Budget Gate:**
   - `powershell -ExecutionPolicy Bypass -File .\scripts\check-upstream-diff-budget.ps1` → `DIFF BUDGET GATE PASSED!`
2. **Unit Tests (Sidebar + Settings + Navigation + Home):**
   - `.\gradlew.bat :app:testFullDebugUnitTest` → `BUILD SUCCESSFUL`
3. **Compile đa flavor & Build cài đặt:**
   - `.\gradlew.bat :app:compilePlaystoreDebugKotlin :app:assembleFullDebug` → `BUILD SUCCESSFUL`

#### B. Kiểm Tra Thực Tế Trên Thiết Bị TV / MuMuPlayer (Đủ 7 Màn Gốc × 2 Kiểu Thanh Điều Hướng)
1. **Độ mượt khi giữ D-pad Lên/Xuống trên Thanh Điều Hướng:**
   - Mở sidebar, giữ chặt `Up` / `Down` liên tục qua tất cả mục + nút Profile (bật cả chế độ **Modern** lẫn **Legacy**) → chuyển highlight tức thì 0ms, mượt ngang Menu Cài đặt, không giật, không lọt focus ra màn hình sau.
2. **Mở/Đóng liên tục 20 lần (Stress Test):**
   - Bấm `Left` / `Back` mở → `Right` đóng liên tục trên `Home` (đang cuộn / đang tải poster) → 0ms trễ đóng, 0 lần kẹt phím, 0 lần crash `ComposeRuntimeError`, 0 nhấp nháy trắng khi bật blur Android `< 12` & `12+`.
3. **Kiểm tra đủ 7 màn gốc (`Home`, `Discover`, `LiveTV`, `Search`, `Library`, `Calendar`, `Settings`):**
   - Từ mỗi màn gốc, bấm `Left` ở cột đầu mở được sidebar; bấm `Right` đóng sidebar trả focus về **đúng vị trí cũ**; bấm chọn chuyển sang màn khác mượt, không có trễ `95ms`.
   - Kiểm tra riêng `LiveTV` ở chế độ Legacy Sidebar: không bị thanh icon bên trái đè nội dung.
4. **Kiểm tra đủ cài đặt người dùng:**
   - Vào `Cài đặt → Bố cục → Thanh bên`: bật/tắt `Thanh bên hiện đại` chuyển ngay giữa Modern Floating Panel và Legacy Rail; bật/tắt `Ẩn thanh nổi / Thu gọn thanh bên mặc định`; bật/tắt `Làm mờ thanh bên`; bật/tắt `Tắt hiệu ứng động`; bật/tắt `Hiển thị Lịch`, `Khám phá trong thanh bên`, `Live TV`; kiểm tra Profile có ảnh đại diện hiển thị đúng ảnh.
5. **Kiểm tra `Back` (`Decision 5A`):**
   - Sidebar đóng + bấm `Back` (ở đầu hàng) → mở sidebar; Long-press `Back` giữa hàng → mở thẳng sidebar; Sidebar mở + bấm `Back` → hiện toast xác nhận, bấm lần 2 trong 2 giây → thoát app.
6. **Đo khung hình thực tế (`gfxinfo`):**
   - `adb shell dumpsys gfxinfo com.nuvio.tv.fast.debug reset` → mở/đóng và lướt thanh điều hướng 30 nhịp → `dumpsys gfxinfo` xác nhận `95th percentile <= 16ms` và tỷ lệ jank tối thiểu tương đương Menu Cài đặt.

---

## 6. Điểm Cần Bạn Xác Nhận Trước Khi Triển Khai

1. **Kiến trúc thực hiện:** Xác nhận triển khai theo **Phương Án 1 (Khuyến nghị mạnh — 1 cây Focus Compose thống nhất 60fps + `drawBehind` giống hệt Menu Cài Đặt)**?
2. **Mặc định của `Thanh bên hiện đại (Modern Sidebar)`:** Trước đây `useNativeSidebar = true` nên mọi máy đều đang thấy giao diện thanh nổi hiện đại, trong khi `LayoutPreferenceDataStore.modernSidebarEnabled` mặc định là `false`. Khi khôi phục nút gạt này, bạn muốn:
   - **(Khuyến nghị)** Đổi mặc định `modernSidebarEnabled = true` để người dùng không bị đột ngột đổi sang thanh cổ điển (và vẫn tắt được trong Cài đặt → Bố cục → Thanh bên), **hay**
   - Giữ mặc định `false` theo upstream (Legacy Rail mặc định, bật lên nếu muốn Modern)?
3. **Blur trên `CollapsedSidebarPill` (viên thuốc nhỏ góc trên trái khi đóng sidebar, Android 12+):** Dùng **nền bán trong suốt nhẹ `0.78f` không chạy GPU Haze liên tục khi cuộn Home (Khuyến nghị để Home mượt nhất)**, hay vẫn giữ `hazeEffect` live blur trên pill?
4. **Dọn dẹp code hybrid:** Xóa sạch `FastNativeSidebarScaffold.kt` + `NativeSidebarView.kt` (giống commit `464ef2261` xóa `settings/nativeengine/*`, 0 vi phạm Diff Budget Gate), hay chỉ tắt `FastUiConfig.useNativeSidebar = false`?
