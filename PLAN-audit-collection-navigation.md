# Kế Hoạch Kiểm Tra & Tối Ưu Toàn Bộ Thao Tác Di Chuyển Trong Bộ Sưu Tập (`audit-collection-navigation`)

> [!IMPORTANT]
> **Mục tiêu chiến lược:** Rà soát toàn diện, phát hiện và khắc phục triệt để mọi lỗi/điểm gãy về thao tác di chuyển D-pad (trái/phải/lên/xuống, phím Back, phím OK/Long-press, cuộn nhanh, phục hồi focus và chế độ sắp xếp/di chuyển thứ tự `TvReorderList`) trên **tất cả 5 khu vực Bộ sưu tập** của NuvioTV-Fast, đồng thời bảo toàn 100% tối ưu hiệu năng Leanback & tùy chỉnh `tet2`.
>
> **Nguyên tắc `/plan`:** Đây là tài liệu chiến lược — chưa chỉnh sửa mã nguồn cho tới khi bạn duyệt và yêu cầu thực thi.

---

## 1. Bản Đồ 5 Khu Vực Thao Tác Di Chuyển Trong Bộ Sưu Tập

| # | Khu vực | Tệp mã nguồn chính | Luồng di chuyển cần kiểm toán |
|---|---|---|---|
| 1 | **Hàng Bộ sưu tập trên Trang chủ** | `CollectionRowSection.kt` (Classic), `ModernHomeRows.kt` & `LeanbackModernRow` (Modern) | D-pad trái/phải qua từng thư mục, lên/xuống giữa các hàng, biên trái mở Sidebar, RTL, tốc độ cuộn theo `animationsEnabled`, phục hồi đúng thư mục khi Back từ `FolderDetailScreen`. |
| 2 | **Chi tiết Thư mục Bộ sưu tập** | `FolderDetailScreen.kt` (`TabbedGridContent`, `RowsContent`, `FollowLayoutContent`), `FolderDetailViewModel.kt` | Chuyển đổi TabRow ↔ `LeanbackNativeGrid`, Back về TabRow / về đầu hàng / thoát màn hình, cuộn nhanh `dpadVerticalFastScroll`, phục hồi vị trí khi quay lại từ `MetaDetailsScreen`, hành vi cả 3 chế độ `TABBED_GRID`, `ROWS`, `FOLLOW_LAYOUT` (Classic/Grid/Modern). |
| 3 | **Quản lý Bộ sưu tập** | `CollectionManagementScreen.kt`, `CollectionManagementViewModel.kt`, `TvReorderList.kt` | Di chuyển giữa Header (`Export`/`Import`/`New`) ↔ danh sách, cụm nút `Reorder`/`Edit`/`Delete`, vào/thoát chế độ di chuyển thứ tự (`isMoving`), phục hồi focus sau khi xóa/nhập/sửa. |
| 4 | **Trình chỉnh sửa Bộ sưu tập, Thư mục & Bộ chọn nguồn** | `CollectionEditorScreen.kt`, `CollectionEditorFolderContent.kt`, `CollectionEditorControls.kt`, `CollectionEditorCatalogPicker.kt`, `CollectionEditorTmdbPicker.kt`, `CollectionEditorTraktPicker.kt`, `CollectionEditorGenreEmojiPickers.kt` | Di chuyển qua `NuvioTextField` (vào/thoát gõ phím), công tắc `Switch`, danh sách Thư mục & Nguồn (`TvReorderList`), 4 nút hành động nguồn, và di chuyển trong 4 màn hình Picker (Catalog, TMDB, Trakt, Genre/Emoji). |
| 5 | **Bộ sưu tập phim TMDB trong Trang Chi tiết** | `app/src/main/java/com/nuvio/tv/ui/screens/detail/CollectionSection.kt` | Di chuyển trái/phải trên `LeanbackNativeRow`, chuyển lên/xuống qua `upFocusRequester`/`downFocusRequester`, và phục hồi focus khi quay lại từ một phim khác trong cùng bộ sưu tập. |

---

## 2. Các Điểm Nóng & Lỗ Hổng Đã Phát Hiện Qua Khảo Sát (Phase 1)

> [!WARNING]
> Các vấn đề dưới đây được xác định trực tiếp từ mã nguồn hiện tại và cần kiểm chứng + xử lý dứt điểm trong quá trình thực thi:

1. **`FolderDetailScreen.kt` — `TabbedGridContent` (chuyển Tab ↔ Lưới & phục hồi focus):**
   - `TabRow` chưa chỉ định `focusProperties { down = ... }` tường minh xuống `LeanbackNativeGrid`; khi chuyển tab hoặc lưới vừa nạp xong, bấm **DPAD_DOWN** phụ thuộc spatial search giữa Compose và AndroidView nên dễ kẹt focus trên `TabRow` hoặc rơi sai cột.
   - `focusedIndex` khởi tạo bằng `remember(uiState.selectedTabIndex)` có thể lệch về `0` nếu `items` chưa sẵn sàng hoặc bị thay đổi khi quay lại từ `MetaDetailsScreen`, và `onSaveFocusState` luôn ghi `verticalScrollOffset = 0`.
   - Khi chỉ có **1 tab** (`tabs.size <= 1`), hành vi **Back** và focus lần đầu sau trạng thái `isLoading` cần được kiểm tra để tránh mất focus hoặc thoát đột ngột khi đang cuộn sâu.
2. **`FolderDetailScreen.kt` — `RowsContent` (cuộn nhanh & hàng lỗi/đang tải):**
   - Trong `dpadVerticalFastScroll` (`resolveVerticalLanding`), các hàng đang `isLoading` hoặc `tab.error != null` không có `rowEntryFocusRequesters`; nếu hàng đầu tiên rỗng/đang tải, focus khởi đầu (`index == 0`) có thể bị lạc.
3. **`CollectionRowSection.kt` (Classic Home):**
   - `horizontalBringIntoViewSpec` dùng `defaultBringIntoViewSpec.scrollAnimationSpec` thay vì tôn trọng `NuvioTheme.animationsEnabled` (không đồng bộ với `ContinueWatchingSection` của `tet2`).
   - `focusRestorer` rơi về `visibleIndices.firstOrNull()` nếu `lastFocusedItemIndex` tạm nằm ngoài vùng hiển thị.
4. **`CollectionManagementScreen.kt` (Header → List & Reorder):**
   - `singleCollectionDownModifier` chỉ áp dụng khi `collections.size == 1`; khi có `>= 2` bộ sưu tập, bấm **DPAD_DOWN** từ nút `Export` hoặc `Import` không định tuyến về nút `Edit` đầu tiên mà nhảy tự do theo tọa độ X.
   - Cần kiểm tra hành vi focus trên nút `Reorder` khi bị disable (`collections.size == 1`), hành vi giữ focus khi di chuyển quá mép màn hình trong `TvReorderList`, và phục hồi focus sau khi xóa mục cuối cùng.
5. **`CollectionEditor*` & 4 màn hình Picker:**
   - Các Picker (`CatalogPicker`, `GenreEmojiPickers`) đặt `canFocus = listState.firstVisibleItemIndex == 0` cho điều khiển đầu trang — cần kiểm tra nguy cơ **kẹt focus không quay ngược lên header/ô tìm kiếm** khi người dùng đã cuộn danh sách xuống sâu (`firstVisibleItemIndex > 0`).
   - Cần kiểm tra luồng thoát `NuvioTextField` bằng **DPAD_UP/DOWN/Back** và luồng di chuyển qua 4 nút hành động nguồn trong `CollectionEditorFolderContent.kt` khi thêm/sửa/xóa/reorder nguồn.
6. **`CollectionSection.kt` (Bộ sưu tập TMDB trong `MetaDetailsScreen`):**
   - `onNavigateUp` và `onNavigateDown` đang gọi `upFocusRequester?.requestFocus()` rồi luôn trả về `upFocusRequester != null`. Nếu `requestFocus()` thất bại (target chưa attach/không focusable), sự kiện phím vẫn bị nuốt (`true`) gây **kẹt focus cứng** theo chiều dọc.

---

## 3. Lộ Trình Thực Thi (Phase-by-Phase Breakdown)

```mermaid
flowchart TD
    A["Phase 1: Kiem toan & chot ma tran hanh vi D-pad cho 5 khu vuc"] --> B["Phase 2: Sua di chuyen trong FolderDetailScreen (Grid, Rows, FollowLayout)"]
    A --> C["Phase 3: Sua di chuyen Home CollectionRowSection & TMDB CollectionSection"]
    A --> D["Phase 4: Sua di chuyen & Reorder trong CollectionManagement & CollectionEditor + Pickers"]
    B --> E["Phase 5: Bo sung Unit/State Tests cho focus & reorder"]
    C --> E
    D --> E
    E --> F["Phase 6: Bien dich da flavor, chay Unit Tests & nghiem thu D-pad"]
```

### Phase 1 — Kiểm Toán Sâu Chi Tiết Toàn Bộ Ma Trận Điều Hướng
1. Đọc chi tiết các phần chưa khảo sát hết trong `TvReorderList.kt`, `CollectionEditorFolderContent.kt`, `CollectionEditorCatalogPicker.kt`, `CollectionEditorTmdbPicker.kt`, `CollectionEditorTraktPicker.kt`, `CollectionEditorGenreEmojiPickers.kt`, và `ModernHomeRows.kt` (nhánh `ModernPayload.CollectionFolder`).
2. Lập bảng ma trận đầy đủ các thao tác: `DPAD_LEFT`, `DPAD_RIGHT`, `DPAD_UP`, `DPAD_DOWN`, `DPAD_CENTER/OK`, `LONG_PRESS`, `BACK`, `REORDER_UP/DOWN` cho từng màn hình để không bỏ sót bất kỳ edge case nào (danh sách rỗng, 1 phần tử, nhiều phần tử, RTL, tắt animation).

### Phase 2 — Chuẩn Hóa Di Chuyển Trong `FolderDetailScreen`
1. **`TabbedGridContent`**:
   - Nối chuyển focus tường minh giữa `TabRow` và `LeanbackNativeGrid` (xuống từ Tab vào đúng vị trí lưới; lên từ hàng đầu lưới về đúng tab đang chọn; tránh mất focus khi tab chuyển từ `isLoading` sang có dữ liệu).
   - Chuẩn hóa lưu & khôi phục `focusedIndex` khi quay lại từ `MetaDetailsScreen` (kể cả khi danh sách đã phân trang hoặc reload).
   - Rà soát hành vi nút **Back** cho cả trường hợp `tabs.size > 1` và `tabs.size == 1`.
2. **`RowsContent` & `FollowLayoutContent`**:
   - Xử lý an toàn `dpadVerticalFastScroll` và focus khởi đầu khi hàng đầu đang tải/lỗi/rỗng.
   - Đảm bảo `FollowLayoutContent` (Classic / Grid / Modern) nhất quán về phím **Back**, **DPAD_LEFT** ở biên trái (không kẹt, không mở nhầm sidebar khi đang ở màn hình con) và phục hồi focus khi trở về Home.

### Phase 3 — Chuẩn Hóa Di Chuyển Hàng Bộ Sưu Tập Trên Home & Trang Chi Tiết
1. **`CollectionRowSection.kt` (Classic Home)**:
   - Đồng bộ `horizontalBringIntoViewSpec` tôn trọng `NuvioTheme.animationsEnabled` (`tween(110ms)` / `snap()`).
   - Kiểm tra `focusRestorer` khi `lastFocusedItemIndex` nằm ngoài `visibleIndices` và biên trái/RTL.
2. **`ModernHomeRows.kt` (Modern Home)**:
   - Xác minh `LeanbackModernRow` với `ModernPayload.CollectionFolder` bảo toàn mở Sidebar ở cột 0 và phục hồi đúng folder khi Back từ `FolderDetailScreen`.
3. **`CollectionSection.kt` (TMDB Collection trong `MetaDetailsScreen`)**:
   - Sửa `onNavigateUp` / `onNavigateDown` trả về kết quả thực tế của `runCatching { requester?.requestFocus() }.getOrDefault(false)` (tránh nuốt phím gây kẹt focus).

### Phase 4 — Chuẩn Hóa Di Chuyển & Sắp Xếp (`TvReorderList`) Trong Quản Lý & Chỉnh Sửa Bộ Sưu Tập
1. **`CollectionManagementScreen.kt`**:
   - Định tuyến nhất quán `DPAD_DOWN` từ cả 3 nút header (`Export`, `Import`, `New`) xuống mục đầu tiên kể cả khi có `>= 2` bộ sưu tập.
   - Xác minh focus khi `collections.size == 1` (nút `Reorder` disabled), khi xóa mục đầu/giữa/cuối, và khi thoát `Import` / `Editor`.
2. **`CollectionEditorScreen.kt`, `CollectionEditorFolderContent.kt` & `CollectionEditorControls.kt`**:
   - Kiểm tra & vá luồng di chuyển qua `NuvioTextField`, `Switch`, danh sách Thư mục, danh sách Nguồn và cụm 4 nút hành động nguồn.
   - Kiểm tra `TvReorderList` khi giữ phím lên/xuống nhanh, cuộn qua mép màn hình, xác nhận (`OK`) và hủy (`Back`).
3. **4 màn hình Picker (`Catalog`, `Tmdb`, `Trakt`, `GenreEmoji`)**:
   - Loại bỏ nguy cơ kẹt focus không quay lên được header/ô tìm kiếm khi đã cuộn danh sách xuống sâu (`firstVisibleItemIndex > 0`).
   - Đảm bảo bấm **Back** từ Picker trả focus chính xác về nút đã mở Picker.

### Phase 5 — Kiểm Chứng Tự Động & Thủ Công
1. **Unit Tests:**
   - Chạy toàn bộ test Collection hiện có (`CollectionEditorViewModelDirtyStateTest`, `CollectionEditorViewModelReorderTest`, `CollectionManagementViewModelReorderTest`, `CollectionSourceKeyTest`, `CollectionsDataStoreSourceMigrationTest`, `TmdbCollectionSourceResolverTest`) và bổ sung unit test cho các logic focus/reorder/state mới sửa.
2. **Biên dịch đa biến thể:**
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin` → `BUILD SUCCESSFUL`.
3. **Checklist Smoke Test D-pad trên Android TV (thủ công khi có thiết bị ADB):**
   - Home (Classic & Modern) → vào FolderDetail (Grid 1 tab, Grid nhiều tab, Rows, FollowLayout) → vào MetaDetails → Back về đúng vị trí cũ.
   - Quản lý Bộ sưu tập → Export/Import/New → bấm xuống → Reorder lên/xuống/hủy/lưu → xóa mục cuối.
   - Trình chỉnh sửa Bộ sưu tập → sửa tên (`NuvioTextField`) → Reorder thư mục → vào sửa thư mục → mở từng Picker (cuộn sâu rồi quay lên header) → Reorder nguồn → Back có hỏi lưu thay đổi.
   - Trang Chi tiết phim có TMDB Collection → di chuyển lên/xuống/trái/phải qua `CollectionSection` không bị kẹt.

---

## 4. Phân Bổ Tác Vụ (Phase 3 — Surgical Task Distribution)

| ID | Tác vụ | Chuyên gia đảm nhận | Phụ thuộc |
|---|---|---|---|
| `COL-NAV-01` | Kiểm toán sâu `TvReorderList.kt`, `CollectionEditorFolderContent.kt`, 4 Picker và `ModernHomeRows.kt`; chốt ma trận lỗi D-pad | TV Navigation & Focus Architect | — |
| `COL-NAV-02` | Khắc phục di chuyển & focus restore trong `FolderDetailScreen.kt` (`TabbedGridContent`, `RowsContent`, `FollowLayoutContent`) | Leanback & Grid Navigation Engineer | `01` |
| `COL-NAV-03` | Chuẩn hóa di chuyển hàng Bộ sưu tập trên Home (`CollectionRowSection.kt`, `ModernHomeRows.kt`) và TMDB `CollectionSection.kt` | Home & Detail UI Engineer | `01` |
| `COL-NAV-04` | Khắc phục di chuyển Header/List, focus restore & `TvReorderList` trong `CollectionManagementScreen.kt` | Collection Management Engineer | `01` |
| `COL-NAV-05` | Khắc phục di chuyển `NuvioTextField`, Folder/Source editor và 4 màn hình Picker (`CollectionEditor*`) | Collection Editor & Picker Engineer | `01` |
| `COL-NAV-06` | Bổ sung unit test cho các case focus/reorder đã sửa & chạy toàn bộ bộ test Collection + Home | QA & Verification Engineer | `02`, `03`, `04`, `05` |
| `COL-NAV-07` | Biên dịch đa biến thể (`FullDebug`, `PlaystoreDebug`, `UnitTestKotlin`) & xuất báo cáo chi tiết từng lỗi đã sửa | Build & Release Inspector | `06` |
