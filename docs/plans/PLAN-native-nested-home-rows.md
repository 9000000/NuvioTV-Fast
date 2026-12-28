# PLAN: Chuyển Danh Sách Hàng Màn Home (Modern + Classic) Sang Native `VerticalGridView` Lồng Hàng Ngang (Dùng Chung `RecycledViewPool` Cả 2 Tầng)

> [!IMPORTANT]
> **Quyết định kiến trúc đã chốt với người dùng**:
> - **Engine**: Dùng **AndroidX Leanback `VerticalGridView`** lồng `ModernInteropHorizontalGridView` (Modern Home) và `InteropHorizontalGridView` (Classic Home) — **không thêm dependency mới**, giữ nguyên 100% vòng sáng halo (`ModernRowFloatingFocusRingView` / `SkiaFocusBloomPainter`), tốc độ giữ phím ngang `115 ms / 140 ms`, Back 1x về đầu hàng, và expand card + trailer.
> - **Chiến lược triển khai**: **Thay trực tiếp** `FastModernHomeRowsList` (bỏ hẳn `LazyColumn` dọc + `VerticalRingOverlayHost` phức tạp), đồng thời giữ nguyên 0-diff cho `ModernHomeRows.kt` và `ModernHomeRowsList.kt` của upstream.
> - **Phạm vi**: Áp dụng cho **cả Modern Home và Classic Home** (giữ nguyên Hero phía trên của Modern Home, `HeroCarousel` của Classic Home, Grid Home, Live TV, và toàn bộ màn phụ).

---

## 1. Mục tiêu (Goals)

1. **Loại bỏ hoàn toàn mô hình lai `LazyColumn` bọc nhiều `AndroidView`** trên cả **Modern Home** và **Classic Home**, thu gọn toàn bộ danh sách hàng về **đúng 1 `AndroidView` duy nhất** chứa `VerticalGridView` native.
2. **Tái chế View ở cả 2 tầng (`RecycledViewPool`)**:
   - **Tầng hàng (Row)**: Chỉ khởi tạo ~4–6 khung hàng (`ModernHomeRowViewHolder` / `ClassicHomeRowViewHolder`), xoay vòng cho toàn bộ 30–50 danh mục — không còn `onRelease` hủy `HorizontalGridView` rồi tạo lại khi cuộn dọc.
   - **Tầng thẻ (Card)**: Mọi hàng ngang con dùng chung **1 `RecycledViewPool`** (`LeanbackPoolManager`), tái sử dụng ngay thẻ poster vừa trôi khuất ở hàng khác.
3. **Ổn định focus D-pad hoàn toàn trong Android View**:
   - Xóa bỏ cầu nối rườm rà `VerticalRingOverlayHost`, `handoffOverlayToGrid`, `pendingRowFocusNonce` và ranh giới Compose↔View ở từng hàng; chỉ còn **1 ranh giới focus ngoài cùng** (Sidebar ↔ `VerticalGridView` ↔ Update Banner).
4. **Giữ trọn 100% tính năng & tối ưu hiện có**:
   - Hero settle delay **`550 ms`** (Modern) / **`1_000 ms`** (Classic), chặn request TMDB/enrichment thừa.
   - `HomeStartCalm`, `HomePosterLoadingInterceptor` (`hero` + `visible` + `prefetch` lanes), `HomePosterScroll` (đồng bộ cả dọc & ngang), `FastHomePosterWarmup` (`BlackholeDecoder`), và cài đặt `PosterUpdates`.
   - Continue Watching ảnh ngang v1.9.7 không logo, expand card + inline trailer, Back 1x về đầu hàng, Left ở vị trí 0 mở Sidebar, lưu/khôi phục vị trí cuộn ngang của từng hàng, watched badge sync.
5. **Tuân thủ tuyệt đối Diff Budget Gate**:
   - `ModernHomeRows.kt`: `0 / 0` dòng.
   - `ModernHomeRowsList.kt`: `0 / 0` dòng.
   - Không xóa bất kỳ file nguồn upstream nào (`Deleted files under app/src/: 0`).
   - Không sửa `strings.xml` của locale ngoài `vi`.

---

## 2. Sơ đồ Kiến trúc & Chuỗi phụ thuộc

```mermaid
flowchart TD
    subgraph Modern["Modern Home (ModernHomeContent.kt)"]
        MH["ModernHeroScene + HeroTitleBlock (Compose - giu nguyen)"]
        MV["1 AndroidView duy nhat: ModernHomeVerticalGridView"]
        MA["ModernHomeRowsAdapter (rowPool: max 6 RowViewHolders)"]
        MR["ModernHomeRowViewHolder (TextView + ModernRowContainerLayout)"]
        MG["ModernInteropHorizontalGridView + ModernRowFloatingFocusRingView"]
        MC["LeanbackRowAdapter + shared cardPool (max 48 LeanbackCardViewHolders)"]
        MV --> MA --> MR --> MG --> MC
    end

    subgraph Classic["Classic Home (ClassicHomeContent.kt)"]
        CB["ClassicImmersiveHeroBackdrop + ClassicFocusGradientBackdrop (Compose)"]
        CV["1 AndroidView duy nhat: ClassicHomeVerticalGridView"]
        CA["ClassicHomeRowsAdapter (2 viewTypes)"]
        CH["VIEW_TYPE_HERO: ComposeView (HeroCarousel - max 1)"]
        CR["VIEW_TYPE_ROW: ClassicHomeRowViewHolder (rowPool: max 6)"]
        CG["InteropHorizontalGridView + LeanbackUniversalAdapter + shared cardPool"]
        CV --> CA
        CA --> CH
        CA --> CR --> CG
    end

    VS["HomeVerticalScrollState (firstRow, offsetPx, visibleRows, isScrolling)"]
    MV -. "cap nhat truc tiep" .-> VS
    CV -. "cap nhat truc tiep" .-> VS
    VS --> Warmup["FastHomePosterWarmup + LazyCatalogPrefetch + HeroFreeze + ImmersiveAlpha"]
```

### Bảng phân tích ràng buộc hiện tại đã kiểm tra

| Vị trí hiện tại | Phụ thuộc cần gỡ / giữ | Hướng xử lý trong kiến trúc mới |
|---|---|---|
| `ModernHomeContent.kt` (10 chỗ đọc `verticalRowListState`) | `isScrollInProgress`, `firstVisibleItemIndex`, `firstVisibleItemScrollOffset`, `layoutInfo.visibleItemsInfo`, `scrollToItem(idx, offset)` | Thay bằng **`HomeVerticalScrollState`** (lightweight Compose state holder gắn trực tiếp vào `ModernHomeVerticalGridView`) — giữ nguyên toàn bộ logic Hero freeze, trailer, `PerformanceMetricsState`, save/restore focus khi dispose. |
| `FastHomePosterWarmup.kt` | Đọc `verticalRowListState.isScrollInProgress` và `rowGrids: Map<String, HorizontalGridView>` | Nhận `isVerticalScrolling: () -> Boolean` (từ `HomeVerticalScrollState`) và map `activeRowGrids` do `ModernHomeRowsAdapter` duy trì cho các hàng đang gắn trên màn hình. |
| `FastModernHomeRowsList.kt` (~2.275 dòng) | Chứa các pure helper đang được `ClassicHomeContent.kt`, `HomePrefetchTriggerTest.kt`, `ModernHomeFocusRecoveryTest.kt` gọi | Tách các pure helper ra **`HomePrefetchHelpers.kt`** (giữ nguyên chữ ký hàm để không vỡ bất kỳ test nào), sau đó thay toàn bộ phần UI `LazyColumn` + `VerticalRingOverlayHost` bằng `ModernHomeVerticalGridView` + `ModernHomeRowsAdapter`. |
| `LeanbackModernRow.kt`, `FastModernHomeRows.kt` | Chỉ có 1 caller duy nhất là `FastModernHomeRowsList.kt`; cả 2 là **file fork-only** (không tồn tại trên `upstream/dev`) | An toàn để gỡ bỏ sau khi `ModernHomeRowsAdapter` thay thế hoàn toàn (0 vi phạm Diff Budget Gate). |
| `ModernRowFloatingFocusRingView.kt` | Đọc `(parentView as? ModernRowContainerLayout)?.gridView` | `ModernHomeRowViewHolder` **vẫn bọc bằng `ModernRowContainerLayout`** (`gridView` + `floatingRingView`), nên `ModernRowFloatingFocusRingView` chạy **nguyên vẹn không cần viết lại**! |
| `ClassicHomeContent.kt` | `LazyColumn` chứa `HeroCarousel` + `ContinueWatchingSection` + `Upcoming` + `CatalogRowSection` (`FastLeanbackCatalogRowSection`) + `CollectionRowSection`; `immersiveBackdropAlpha` đọc pixel scroll của item 0 | Dùng 1 `ClassicHomeVerticalGridView` với 2 `viewType`: `VIEW_TYPE_HERO` (`ComposeView` giữ nguyên `HeroCarousel` 0-rewrite) và `VIEW_TYPE_ROW` (native `InteropHorizontalGridView` + `LeanbackUniversalAdapter` dùng chung `cardPool` cho Catalog, Continue Watching, Upcoming, Collection). Đọc `top` của child 0 để tính `immersiveBackdropAlpha` mượt 60fps. |

> [!WARNING]
> **Rủi ro kỹ thuật lớn nhất cần kiểm soát chặt (5 điểm sống còn)**:
> 1. **Giữ đúng vị trí cuộn ngang khi `RowViewHolder` bị tái chế**: Khi hàng 0 trôi khỏi màn hình và `RowViewHolder` được tái sử dụng cho hàng 6, `onViewRecycled` / `onBindViewHolder` **phải** lưu `selectedPosition` của hàng cũ vào `focusedItemByRow[oldRowKey]`, reset `expandedCard` / `trailerHost` / `floatingRingView`, hủy `pendingTargetPosition`, rồi `setSelectedPosition(savedIdx)` của hàng mới **trước** khi focus chạm vào.
> 2. **Ranh giới Focus 1 điểm với Sidebar & Update Banner**: `ModernHomeVerticalGridView` và `ClassicHomeVerticalGridView` phải chặn `focusSearch` thoát ngang/dọc ngoài ý muốn; chỉ cho thoát Trái khi đang ở thẻ đầu tiên (`onNavigateLeftOnFirstItem -> openSidebar`), và chỉ cho thoát Lên khi đang ở hàng đầu tiên (`requestUpdateBannerFocus`). Khi Sidebar đóng lại, gọi trực tiếp `verticalGrid.restoreFocusToActiveRow()`.
> 3. **Dữ liệu hàng cập nhật động (Placeholder → Real data, CW đổi thứ tự, Watched badge, Enriched previews)**: `ModernHomeRowsAdapter` cần dùng `DiffUtil` (theo `row.key`) + payload nhẹ (`PAYLOAD_ITEMS`, `PAYLOAD_CONFIG`, `PAYLOAD_EXPANDED`, `PAYLOAD_WATCHED`) để cập nhật tại chỗ `RowViewHolder` đang hiển thị mà **không rebind hủy `HorizontalGridView`** hay làm mất focus đang giữ.
> 4. **Inline Expanded Card & Trailer trong `RowViewHolder`**: Khi hàng đang có card mở rộng hoặc phát trailer mà người dùng bấm Lên/Xuống rời hàng (hoặc `RowViewHolder` bị recycle), bắt buộc gọi `adapter.collapseExpandedCardImmediate()` & `expandedTrailerHost?.detach(...)` ngay lập tức để không bao giờ rò rỉ Surface/MediaPlayer sang hàng tái chế.
> 5. **Đảm bảo Classic Home không làm hỏng `CatalogRowSection` / `CollectionRowSection` / `ContinueWatchingSection` ở màn khác**: Các composable đó vẫn được dùng ở `GridHomeContent` / Search / Library — tuyệt đối không xóa chúng, chỉ chuyển riêng `ClassicHomeContent.kt` sang gọi `ClassicHomeVerticalGridView`.

---

## 3. Kế hoạch Triển khai Chi tiết theo Từng Giai đoạn (Phase-by-Phase)

### Phase 0: Tách nền & Hợp đồng cuộn dọc dùng chung (An toàn biên dịch trước)
> **Mục tiêu**: Chuẩn bị state holder, pure helper và pool tái chế cho cả 2 tầng mà chưa thay đổi hành vi UI.

| ID | File | Công việc cụ thể |
|---|---|---|
| `T0.1` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/HomePrefetchHelpers.kt` | Di chuyển các pure helper từ `FastModernHomeRowsList.kt` sang file riêng (cùng package `com.nuvio.tv.ui.screens.home` để 100% test & `ClassicHomeContent.kt` không cần đổi import): `computeLazyCatalogPrefetchWindow`, `computeVerticalImagePrefetchWindow`, `computeRowCardPrefetchIndices`, `encodeVerticalPrefetchWindowSignature`, `buildVerticalImagePrefetchSignature`, `tryMarkPrefetchedBounded`, `collectThrottledLeadingTrailing`, và `findNearestNonEmptyRowIndex` (thêm overload nhận `visibleRowIndices: List<Int>`). |
| `T0.2` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/HomeVerticalScrollState.kt` | Tạo Compose state holder gọn nhẹ thay cho `LazyListState` ở tầng gọi Home: `firstVisibleRowIndex`, `lastVisibleRowIndex`, `firstVisibleRowOffsetPx`, `visibleRowIndices`, `isScrollInProgress`, `isHoldScrolling`, cùng cầu lệnh `scrollToRow(index, offsetPx, smooth)` và `restoreFocusToActiveRow()`. |
| `T0.3` | `app/src/main/java/com/nuvio/tv/ui/leanback/pool/LeanbackPoolManager.kt` | Bổ sung hằng số `VIEW_TYPE_MODERN_ROW = 200`, `VIEW_TYPE_CLASSIC_HERO = 201`, `VIEW_TYPE_CLASSIC_ROW = 202` và factory `createHomeRowPool(maxRows = 6)` (tầng hàng) cạnh `createModernHomePool(48)` & `createSharedPool(...)` (tầng thẻ). |

---

### Phase 1: Modern Home — Native `VerticalGridView` lồng `ModernInteropHorizontalGridView` (Thay trực tiếp `FastModernHomeRowsList`)
> **Mục tiêu**: Thay toàn bộ `LazyColumn` + `VerticalRingOverlayHost` + `LeanbackModernRow` bằng 1 `AndroidView` duy nhất chạy `ModernHomeVerticalGridView` + `ModernHomeRowsAdapter`.

| ID | File | Công việc cụ thể |
|---|---|---|
| `T1.1` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeVerticalGridView.kt` | Lớp con `androidx.leanback.widget.VerticalGridView` dành riêng cho Modern Home:<br>- Căn lề đầu trên (`WINDOW_ALIGN_LOW_EDGE` / `WINDOW_ALIGN_NO_EDGE`, `windowAlignmentOffset = 0`, `itemAlignmentOffsetPercent = 0f`) để hàng đang focus luôn neo thẳng ở mép trên giống hệt giao diện hiện tại.<br>- Chế độ `singleRowMode`: set `minHeight = viewportHeightPx` cho từng hàng để chỉ hiện 1 hàng ở đáy màn hình.<br>- Quản lý **giữ phím Lên/Xuống**: nhịp lặp chuẩn 60fps (`VERTICAL_REPEAT_INTERVAL_MS = 115L`, đồng bộ ngang), bật `LeanbackArtworkLoader.isHoldScrolling = true` + `HomePosterScroll.reportScrolling()` khi đang giữ, tắt & làm mới ảnh các hàng đang hiện khi dừng (`SCROLL_STATE_IDLE`).<br>- Chặn `focusSearch` thoát ngoài ý muốn; UP ở hàng đầu gọi `onNavigateUpOnFirstRow` (Update Banner); tự xử lý nhảy qua hàng rỗng (kèm trigger `onRequestLazyCatalogLoad`).<br>- Báo cáo `firstVisibleRowIndex`, `lastVisibleRowIndex`, `firstVisibleRowOffsetPx`, `visibleRowIndices`, `isScrollInProgress` lên `HomeVerticalScrollState` và `HomePosterViewport`. |
| `T1.2` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsAdapter.kt` | `RecyclerView.Adapter<ModernHomeRowViewHolder>` tái chế tầng hàng:<br>- Mỗi `ModernHomeRowViewHolder` gồm `LinearLayout` dọc: `TextView` (tiêu đề hàng, hỗ trợ RTL `contentTextDirection`) + `ModernRowContainerLayout` (chứa `ModernInteropHorizontalGridView` + `ModernRowFloatingFocusRingView`).<br>- **Dùng chung `sharedCardPool`** cho mọi `ModernInteropHorizontalGridView` con (`setRecycledViewPool(sharedCardPool)`, `setItemViewCacheSize(4)`).<br>- **Mỗi `RowViewHolder` giữ 1 `LeanbackRowAdapter` dùng lại**: khi rebind sang `rowKey` mới, lưu `selectedPosition` cũ, gọi `collapseExpandedCardImmediate()`, ẩn `floatingRingView`, đổi `rowIndex`/`imageViewport`/kích thước thẻ (`portrait`/`landscape`/`continueWatching`), nạp `items` mới, rồi khôi phục `setSelectedPosition(focusedItemByRow[newRowKey] ?: 0)`.<br>- Dùng `DiffUtil` theo `row.key` + payload (`PAYLOAD_ITEMS`, `PAYLOAD_WATCHED`, `PAYLOAD_EXPANDED`, `PAYLOAD_CONFIG`) để cập nhật mượt tại chỗ không giật focus.<br>- Quản lý tập `activeRowGrids: MutableMap<String, HorizontalGridView>` (thêm khi bind, xóa khi `onViewRecycled`/`onViewDetachedFromWindow`) để `FastHomePosterWarmup` và khôi phục focus hoạt động chuẩn.<br>- Đồng bộ trạng thái expand card & inline trailer: khi `expandedCatalogFocusKey` đổi, chỉ gọi `updateExpandedCardState` trên đúng `RowViewHolder` đang chứa hàng đó (không rebind hàng khác). |
| `T1.3` | `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt` | Tinh gọn giao tiếp khi chạy bên trong `ModernHomeVerticalGridView`:<br>- Loại bỏ phụ thuộc `isOverlayRingActive` khi không còn `VerticalRingOverlayHost` (hoặc giữ fallback mặc định `false`).<br>- Đảm bảo `onNavigateUp` / `onNavigateDown` ủy quyền trực tiếp cho `ModernHomeVerticalGridView` (tránh tranh chấp focus giữa hàng ngang và hàng dọc).<br>- Đảm bảo `prepareForRowChange()` ẩn `floatingRingView`, xả `pendingFocusedItem`, và đóng `expandedCard` sạch sẽ trước khi `VerticalGridView` trượt sang hàng kế. |
| `T1.4` | `app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt` | **Thay trực tiếp** ruột `FastModernHomeRowsList` (~2.275 dòng → dự kiến gọn còn ~350–450 dòng):<br>- Dựng đúng **1 `AndroidView`** chứa `ModernHomeVerticalGridView` + `ModernHomeRowsAdapter`.<br>- Kết nối `HomeVerticalScrollState`, `imageViewport`, `HomeStartCalm`, `HomePosterScroll`, `FastHomePosterWarmup`, lazy catalog load (`computeLazyCatalogPrefetchWindow`), vertical image prefetch (`computeVerticalImagePrefetchWindow`), `expandedTrailerHost`, `LocalSidebarExpanded` (khôi phục focus về hàng đang chọn khi đóng Sidebar), `LocalOpenSidebar`, `LocalRequestUpdateBannerFocus`.<br>- Gỡ bỏ hoàn toàn `VerticalRingOverlayHost`, `handoffOverlayToGrid`, `stepVerticalRow`, `startOrExtendVerticalHoldScroll`, `rowFocusRequesters` per-row. |
| `T1.5` | `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeContent.kt` & `FastHomePosterWarmup.kt` | - `ModernHomeContent.kt`: chuyển 10 điểm đọc `verticalRowListState` sang `HomeVerticalScrollState` (kể cả `scrollToTopTrigger`, restore `focusState.verticalScrollIndex/Offset`, save khi dispose, `PerformanceMetricsState`, hero freeze `isScrolling`, expand/trailer pause khi đang cuộn).<br>- `FastHomePosterWarmup.kt`: nhận `isVerticalScrolling: () -> Boolean` thay vì `LazyListState` (vẫn đọc `viewport.firstRow..lastRow` và `rowGrids` như cũ). |
| `T1.6` | Dọn file fork-only thừa | Sau khi kiểm tra 0 caller còn lại, xóa `FastModernHomeRows.kt` và `LeanbackModernRow.kt` (đã xác nhận cả 2 không nằm trên `upstream/dev` → `Deleted upstream files = 0`). |

---

### Phase 2: Classic Home — Native `VerticalGridView` lồng Hàng Ngang (Giữ nguyên `HeroCarousel`)
> **Mục tiêu**: Chuyển `ClassicHomeContent.kt` từ `LazyColumn` sang 1 `AndroidView` chứa `ClassicHomeVerticalGridView` + `ClassicHomeRowsAdapter` tái chế cả tầng hàng lẫn tầng thẻ.

| ID | File | Công việc cụ thể |
|---|---|---|
| `T2.1` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeRowModels.kt` | Mô hình dòng phẳng `ClassicVerticalRowItem` cho adapter dọc:<br>- `HeroItem(items, savedIndex, showImdbRatings, ...)` (`key = "hero_carousel"`, chỉ có khi `heroVisible == true`)<br>- `ContinueWatchingRow(key, title, items, cardMetrics, ...)` (dùng chung cho Tiếp tục xem & Sắp chiếu, giữ nguyên ảnh ngang v1.9.7 từ `withHomeLandscapePosters`)<br>- `CatalogRowItem(key, catalogRow, cardMetrics, ...)` (map item sang `LeanbackCardItem.Poster`, hỗ trợ badge + watched + See All + expand card + trailer)<br>- `CollectionRowItem(key, collection, cardMetrics, ...)` (map `CollectionFolder` sang `LeanbackCardItem.Poster` với `isCollectionCover = true` & emoji fallback). |
| `T2.2` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeVerticalGridView.kt` | Lớp con `androidx.leanback.widget.VerticalGridView` cho Classic Home:<br>- Căn lề phù hợp khi có Hero ở trên cùng (`WINDOW_ALIGN_BOTH_EDGE` / `WINDOW_ALIGN_LOW_EDGE` + padding top/bottom matching `ClassicHomeContent`).<br>- Đọc chính xác vị trí pixel của child 0 (`HeroItem`) trong `onScrolled` để cập nhật `HomeVerticalScrollState.firstVisibleRowOffsetPx` → nuôi `immersiveBackdropAlpha` mượt 60fps không giật!<br>- Quản lý giữ phím Lên/Xuống mượt, báo `HomePosterScroll.reportScrolling()` / `reportStopped()`, UP ở vị trí 0 thoát lên Update Banner, hỗ trợ `scrollToTopTrigger` và khôi phục `focusState` (kể cả `focusedRowIndex == -2` Hero / `-1` CW / `>= 0` Catalog). |
| `T2.3` | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeRowsAdapter.kt` | `RecyclerView.Adapter<RecyclerView.ViewHolder>` với 2 `viewType`:<br>- **`VIEW_TYPE_CLASSIC_HERO`**: `ClassicHeroViewHolder` bọc 1 `ComposeView` duy nhất (pool cap `1`, `ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed`) render `HeroCarousel` nguyên bản — không phải viết lại slider Hero!<br>- **`VIEW_TYPE_CLASSIC_ROW`**: `ClassicRowViewHolder` tái chế tầng hàng (`rowPool` cap `6`), gồm header (`TextView` tiêu đề + badge addon/type) + `InteropHorizontalGridView` + `LeanbackUniversalAdapter` **dùng chung `sharedCardPool`** (tầng thẻ).<br>- Truyền `HomePosterPriority(viewport, rowIndex, prefetch = false/true)` từ `LeanbackUniversalAdapter` / `LeanbackPosterViewHolder` vào `LeanbackArtworkLoader` để Classic Home hưởng **trọn vẹn 100%** làn ưu tiên ảnh (`cached` vs `downloads`) — vá nốt phần thẻ hiển thị của Classic trước đây chưa có priority! |
| `T2.4` | `app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt` & `LeanbackPosterViewHolder.kt` | Thêm thuộc tính tùy chọn `imageViewport: HomePosterViewport? = null` và `rowIndex: Int = 0` (mặc định `null`, tương thích ngược 100% cho mọi màn phụ dùng `LeanbackNativeRow`/`LeanbackNativeGrid`) để truyền `HomePosterPriority` khi chạy trong `ClassicHomeRowsAdapter`, đồng thời chặn `scheduleInitialEdgePrefetch` khi `HomeStartCalm.active(...)`. |
| `T2.5` | `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt` | Thay `LazyColumn` + `dpadVerticalFastScroll` bằng 1 `AndroidView` chứa `ClassicHomeVerticalGridView` + `ClassicHomeRowsAdapter`.<br>- Giữ nguyên `ClassicImmersiveHeroBackdrop`, `ClassicFocusGradientBackdrop` (`debounceMs = 1_000L`), `HomeStartCalm`, `HomePosterViewport`, vertical image prefetch (`priority = prefetch`), lazy catalog loading, `handleMetaFocus`, `handleHeroFocus`, Continue Watching options dialog, và save/restore focus.<br>- **Không xóa** `CatalogRowSection.kt`, `CollectionRowSection.kt`, `ContinueWatchingSection.kt` (vẫn phục vụ Grid Home và các màn khác). |

---

### Phase 3: Kiểm thử Tự động, Diff Budget Gate & Xác minh Trên Thiết bị Thật

| ID | Hạng mục | Tiêu chí đạt |
|---|---|---|
| `T3.1` | **Unit Tests hiện có + mới** | - Giữ xanh `HomePrefetchTriggerTest`, `ModernHomeFocusRecoveryTest`, `HomePosterLoadingInterceptorTest`, `HomePosterLoadingTest`, `ModernHeroBackdropSettleTest`, `LeanbackCoreOptimizationTest`, `ContinueWatchingImageModelTest`.<br>- Thay `ModernHomeVerticalStepHandoffPolicyTest` (của overlay cũ) bằng **`ModernHomeVerticalGridPolicyTest`** (test skip hàng rỗng, boundary UP/DOWN, restore `focusedItemByRow` khi recycle hàng, tính `immersiveBackdropAlpha` từ native offset). |
| `T3.2` | **Diff Budget Gate** | Chạy `powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-upstream-diff-budget.ps1` → **`DIFF BUDGET GATE PASSED!`** (`Deleted files under app/src/: 0`, `ModernHomeRows.kt: 0/0`, `ModernHomeRowsList.kt: 0/0`, `app/build.gradle.kts: <= 10`, `PlayerSettingsDataStore.kt: <= 40`). |
| `T3.3` | **Biên dịch tuần tự các flavor** | Chạy tuần tự (không song song):<br>1. `.\gradlew.bat :app:testFullDebugUnitTest --console=plain`<br>2. `.\gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain`<br>3. `.\gradlew.bat :app:assembleFullRelease --console=plain` |
| `T3.4` | **Manual TV QA Checklist (Sony BRAVIA MT5891 `1.90 GB` / Mi Box 4)** | 1. **Modern Home — Cuộn dọc**: Nhấn từng bước và nhấn giữ Lên/Xuống liên tục qua 15+ hàng → không khựng tạo `AndroidView`, không rớt focus, vòng sáng halo luôn đi đúng theo card.<br>2. **Modern Home — Tái chế vị trí ngang**: Cuộn hàng 1 sang poster #8 → cuộn dọc xuống hàng 12 → cuộn ngược lên hàng 1 → hàng 1 vẫn đứng đúng poster #8 và không nháy ảnh sai hàng.<br>3. **Modern Home — Cuộn ngang & Back**: Giữ Trái/Phải tốc độ `115/140 ms` mượt; bấm Back 1 lần về poster #0; ở #0 bấm Trái mở Sidebar → đóng Sidebar focus trả đúng hàng/card cũ.<br>4. **Modern Home — Hero & Enrichment**: Dừng phím `550 ms` mới đổi nền/tiêu đề/TMDB; giữ phím không bắn request thừa; poster đầu mở app hiện ngay.<br>5. **Modern Home — Expand Card & Trailer**: Bật expand + trailer, mở rộng thẻ rồi bấm Xuống nhanh → thẻ cũ thu gọn và tắt trailer sạch, không bị dính sang hàng tái chế.<br>6. **Modern Home — Single-row mode & Continue Watching**: Bật chế độ 1 hàng vẫn neo gọn đáy màn hình; CW hiện ảnh ngang v1.9.7 không logo.<br>7. **Classic Home — Toàn bộ luồng**: HeroCarousel ở đầu trang trượt mượt, `immersiveBackdropAlpha` mờ dần mượt khi cuộn xuống; CW, Upcoming, Catalog, Collection cuộn dọc mượt 60fps; `ClassicFocusGradientBackdrop` chờ 1s ổn định; nút See All mở đúng màn.<br>8. **Quay lại từ Detail & Profile switch**: Mở Detail rồi Back về Home → khôi phục đúng hàng & card; chuyển Profile → không giữ state/ảnh của profile cũ.<br>9. **Đo `dumpsys gfxinfo` (tùy chọn)**: So sánh `Janky frames %` và `95th/99th percentile` khi giữ D-pad Xuống 10 giây so với bản `LazyColumn` trước đó. |

---

## 4. Phân bổ Công việc (Surgical Task Distribution)

| Giai đoạn | Task IDs | Vai trò phụ trách | Đầu ra chính |
|---|---|---|---|
| **Phase 0** | `T0.1` – `T0.3` | Architecture / Core Refactor | `HomePrefetchHelpers.kt`, `HomeVerticalScrollState.kt`, `LeanbackPoolManager.kt` |
| **Phase 1** | `T1.1` – `T1.6` | Android TV Leanback Specialist (Modern) | `ModernHomeVerticalGridView.kt`, `ModernHomeRowsAdapter.kt`, cập nhật `FastModernHomeRowsList.kt`, `ModernHomeContent.kt`, `FastHomePosterWarmup.kt`, `ModernInteropHorizontalGridView.kt`, xóa 2 file fork-only thừa |
| **Phase 2** | `T2.1` – `T2.5` | Android TV Leanback Specialist (Classic) | `ClassicHomeRowModels.kt`, `ClassicHomeVerticalGridView.kt`, `ClassicHomeRowsAdapter.kt`, cập nhật `LeanbackUniversalAdapter.kt`, `LeanbackPosterViewHolder.kt`, `ClassicHomeContent.kt` |
| **Phase 3** | `T3.1` – `T3.4` | QA / Verification Engineer | Unit tests mới + full suite, Diff Budget Gate `PASSED`, Release APK `1.9.17`, báo cáo kiểm chứng |

> [!CAUTION]
> **Thứ tự thực thi bắt buộc (không gộp 1 lần)**:
> Khuyến nghị triển khai và verify biên dịch + unit test theo **2 mốc commit độc lập**:
> - **Mốc 1**: Hoàn tất **Phase 0 + Phase 1 (Modern Home)** → chạy test + Diff Budget Gate + `compilePlaystoreDebugKotlin` → commit cục bộ.
> - **Mốc 2**: Hoàn tất **Phase 2 (Classic Home) + Phase 3 (Tests + Release APK)** → chạy full test + Diff Budget Gate + `assembleFullRelease` → commit cục bộ.
> Cách tách 2 mốc giúp cô lập hoàn toàn rủi ro nếu cần rollback riêng Classic Home mà vẫn giữ trọn Modern Home!

---

## 5. Xác nhận tuân thủ & Ký duyệt (Plan Validation & Sign-off)

- [x] **Không vi phạm Diff Budget Gate**: không đụng `ModernHomeRows.kt`, `ModernHomeRowsList.kt`, `app/build.gradle.kts`, `PlayerSettingsDataStore.kt`, không thêm dependency mới, không xóa file nguồn upstream.
- [x] **Tuân thủ `code-quality.md`**: tách module gọn theo trách nhiệm (`VerticalGridView` / `RowsAdapter` / `ScrollState` / `PrefetchHelpers`), không magic number (dùng hằng số rõ ràng), có unit test cho toàn bộ logic phức tạp.
- [x] **Tuân thủ `error-logging.md`**: mọi lỗi build/test/runtime phát sinh trong lúc thực thi sẽ được ghi vào `ERRORS.md` theo format chuẩn.
- [x] **Khớp 100% lựa chọn của người dùng**: Leanback `VerticalGridView` lồng hàng ngang (A1), thay trực tiếp `FastModernHomeRowsList` (A2), áp dụng cho cả Modern Home và Classic Home (A3).
- [x] **Sẵn sàng thực thi**: Không sửa mã nguồn trong bước `/plan` này; chờ lệnh xác nhận của bạn để bắt đầu Mốc 1 (Phase 0 + Phase 1) và Mốc 2 (Phase 2 + Phase 3).
