# Kế Hoạch Kiểm Tra & Sửa Lỗi Di Chuyển, Focus Trong Chi Tiết Phim Bộ (`fix-series-detail-focus-navigation`)

> [!IMPORTANT]
> **Mục tiêu chiến lược:** Khắc phục triệt để lỗi **"Đang xem phim thoát về trang Chi tiết phim bộ thì focus không trỏ vào tập phim mà nhảy xuống Diễn viên"** và chuẩn hóa toàn bộ thao tác di chuyển D-pad trong chi tiết phim bộ (Hero ↔ Thanh Mùa `SeasonTabs` ↔ Hàng Tập `EpisodesRow` ↔ Tab/Hàng `Diễn viên` & các mục bên dưới, di chuyển trái/phải qua từng tập và tự động chuyển mùa ở biên).
>
> **Nguyên tắc `/plan`:** Tài liệu này chỉ lập kế hoạch chiến lược và phân tích nguyên nhân gốc rễ — chưa chỉnh sửa mã nguồn cho tới khi bạn duyệt và yêu cầu thực thi.

---

## 1. Phân Tích Nguyên Nhân Gốc Rễ (Phase 1 — Root Cause Analysis)

> [!WARNING]
> Triệu chứng **"Đang xem phim thoát về không trỏ vào tập mà trỏ về Diễn viên"** không phải do một dòng code đơn lẻ, mà do **4 mắt xích cộng hưởng** giữa `MetaDetailsScreen.kt`, `EpisodesSection.kt`, `LeanbackNativeRow.kt` và `CastSection.kt`:

### A. Chuỗi Nguyên Nhân Gây Nhảy Focus Về "Diễn Viên" Khi Thoát Từ Trình Phát Về Chi Tiết
1. **Race condition hủy `LaunchedEffect` trong `MetaDetailsScreen.kt` (dòng 1901–1985):**
   - Khi thoát từ `PlayerScreen` / `StreamScreen` về `MetaDetailsScreen`, `NuvioNavHost` ghi `returnFocusSeason` / `returnFocusEpisode` vào `savedStateHandle`, đồng thời `WatchProgressRepository` cập nhật tiến độ xem mới khiến `nextToWatch?.nextVideoId`, `nextToWatch?.nextSeason` và `episodeProgressMap` thay đổi ngay lúc màn hình vừa resume.
   - Trong `ReturnFocusStep.RestoreEpisode` (dòng 1955–1964), `lastReturnFocusRestoreId = step.episodeId` được gán **trước** `listState.scrollToItem(1)` (là `suspend fun`). Nếu `nextToWatch` emit giá trị mới đúng lúc `scrollToItem(1)` đang suspend, `LaunchedEffect` bị **cancel giữa chừng** trước khi kịp chạy `restoreFocusToken += 1`; lần chạy kế tiếp thấy `restoreEpisodeId == alreadyRestoredId` nên trả về `ReturnFocusStep.Idle` → **không bao giờ kích hoạt phục hồi focus tập phim**!
2. **Xung đột kép giữa `ON_RESUME` (`launchPendingFocusRestore`) và `LaunchedEffect(detailReturnEpisodeFocusRequest)` (dòng 1788–1834 & 1954–1964):**
   - `episodeClick` đặt `restoreOnNextResume = true`; khi quay lại, cả `ON_RESUME` và `detailReturnEpisodeFocusRequest` cùng tranh chạy `markEpisodeRestore` (reset `restoreFocusToken = 0`) và `scrollToItem(1)`.
3. **`LeanbackNativeRow.kt` (dòng 243–304) hủy khóa quá sớm khi chưa thực sự giữ được focus trên thẻ tập:**
   - Vòng thử lại chỉ chạy `repeat(15)` frames (~250ms) — trong khi `NavHost` đóng Player/Stream, `LazyColumn` vừa cuộn tới `episodes_row`, `AnimatedContent` đổi mùa (250–300ms) và `LeanbackUniversalAdapter` bind `ViewHolder` của tập mục tiêu (đặc biệt tập 10, 15, 20+) có thể tốn lâu hơn 15 frames.
   - Dòng 294 kiểm tra `if (vh.itemView.hasFocus() || gridView.hasFocus())` — chỉ cần container `gridView` tạm có focus (chưa phải `vh.itemView`) hoặc hết 15 frames ở dòng 303 dù **chưa hề có focus**, nó vẫn gọi **`latestOnClearPendingFocus()` → `clearPendingRestore()`**!
   - Tương tự, `EpisodesSection.kt` (dòng 612–621) tự gọi `onRestoreFocusHandled()` sau `EPISODE_RESTORE_FALLBACK_MS = 250ms` nếu `dedupedEpisodes` tạm chưa cập nhật xong.
4. **Hiệu ứng đổ focus sang "Diễn viên" ngay khi `clearPendingRestore()` chạy (`MetaDetailsScreen.kt:3086, 3248, 3321`):**
   - Vì `listState.scrollToItem(1)` đã cuộn `Hero` (index 0) ra khỏi màn hình, trên viewport lúc đó có `season_tabs`, `episodes_row` (`AndroidView` — outer node Compose `canFocus = false`), `cast_more_like_tabs` (nút **"Diễn viên"**) và `cast_or_more_like` (**`CastSection`**).
   - Ngay khoảnh khắc `clearPendingRestore()` đặt `pendingRestoreType = null`, `PeopleSectionTabs` bật `tabsCanFocus = true` và `CastSection` chuyển từ `FOCUS_BLOCK_DESCENDANTS` → `FOCUS_AFTER_DESCENDANTS` + `isFocusable = true`. Khi `EpisodesRow` chưa thực sự khóa focus trên thẻ tập (hoặc mất focus thoáng qua khi `submitItems` cập nhật tiến độ xem), hệ thống focus của Compose/Android lập tức đáp xuống **"Diễn viên"**!

### B. Các Lỗi Di Chuyển Khác Trong Chi Tiết Phim Bộ & Hàng Tập Phim
5. **Di chuyển từ Tab/Hàng Diễn viên (`PeopleSectionTabs` / `CastSection`) bấm `DPAD_UP` quay lại Hàng Tập (`EpisodesRow`):**
   - `MetaDetailsScreen.kt:3252` chỉ truyền `upFocusRequester = seasonDownFocusRequester` qua Compose `focusProperties { up = ... }` mà **không có `onNavigateUp`** (không cuộn `episodes_row` vào khung hình, không kích hoạt `episodesRowEntryFocusNonce`). Vì `EpisodesRow` là `AndroidView` (`LeanbackNativeRow`), focus từ dưới đi lên dễ trượt thẳng lên `SeasonTabs`/`Hero` hoặc không vào đúng tập phim đang đứng trước đó (`lastFocusedEpisodeIdBySeason`).
6. **Nuốt phím `DPAD_UP`/`DPAD_DOWN` hoặc crash tiềm ẩn trên `EpisodesRow` & `CastSection`:**
   - `EpisodesSection.kt:718-737`: `downFocusRequester.requestFocus()` không bọc `runCatching` và cả hai nhánh `upFocusRequester` / `downFocusRequester` đều luôn trả `true` kể cả khi `requestFocus()` thất bại.
   - `CastSection.kt:125-132`: `upFocusRequester?.requestFocus(); upFocusRequester != null` tương tự, có thể nuốt phím gây kẹt focus theo chiều dọc.
7. **Di chuyển ngang qua biên giữa các mùa (`onSeasonEdgeReached` — `MetaDetailsScreen.kt:1862-1881`):**
   - Khi đang ở tập cuối mùa 1 bấm `DPAD_RIGHT` (hoặc tập 1 mùa 2 bấm `DPAD_LEFT`), `AnimatedContent` chạy hiệu ứng trượt đổi mùa trong lúc `LeanbackNativeRow` chỉ thử 15 frames → dễ hụt focus và rơi xuống Diễn viên.
8. **Tính nhất quán chuyển động & cuộn nhanh:**
   - `SeasonTabs` (`EpisodesSection.kt:246-258`) chưa tôn trọng `NuvioTheme.animationsEnabled` trong `seasonBringIntoViewSpec`.
   - `dpadVerticalFastScroll` (`MetaDetailsScreen.kt:2931-2940`) khi hạ cánh trên `episodes_row` hoặc `cast_or_more_like` chỉ gọi `FocusRequester` thô mà không kích hoạt `entryFocusNonce` cho `LeanbackNativeRow`.

---

## 2. Lộ Trình Thực Thi (Phase-by-Phase Breakdown)

```mermaid
flowchart TD
    A["Phase 1: Kiem toan dong bo state restore giua NuvioNavHost va MetaDetailsScreen"] --> B["Phase 2: Sua triet de race condition restore tap phim & chong roi focus sang Dien vien"]
    B --> C["Phase 3: Tang do tin cay focus trong LeanbackNativeRow & InteropHorizontalGridView"]
    C --> D["Phase 4: Chuan hoa di chuyen doc/ngang giua Hero, SeasonTabs, EpisodesRow, PeopleSectionTabs va CastSection"]
    D --> E["Phase 5: Bo sung Unit Tests cho ReturnFocus/Restore & chay bo test Detail"]
    E --> F["Phase 6: Bien dich da bien the (FullDebug, PlaystoreDebug) & bao cao nghiem thu"]
```

### Phase 1 — Chốt Luồng Return-Focus Giữa `NuvioNavHost` & `MetaDetailsScreen`
1. Rà soát toàn bộ các đường thoát từ `PlayerScreen` / `StreamScreen` về `MetaDetailsScreen` trong `NuvioNavHost.kt` (thoát giữa chừng khi đang xem, xem hết tập chuyển sang tập kế, xem từ Continue Watching trên Home, xem từ Hero Play button, xem từ thẻ Tập phim).
2. Xác định rõ nguyên tắc ưu tiên duy nhất: khi có `detailReturnEpisodeFocusRequest` hợp lệ (từ Player/Stream thoát về), đây là nguồn sự thật cao nhất để tránh xung đột với `ON_RESUME` cũ.

### Phase 2 — Vá Triệt Để Lỗi Thoát Phim Nhảy Về "Diễn Viên" Trong `MetaDetailsScreen.kt`
1. **Chống hủy giữa chừng `LaunchedEffect(detailReturnEpisodeFocusRequest)`:**
   - Chỉ gán `lastReturnFocusRestoreId = step.episodeId` **sau khi** đã hoàn tất chuẩn bị cuộn và kích hoạt `restoreFocusToken += 1` (hoặc tách phần thực thi cuộn + bump token vào coroutine được bảo vệ không bị cancel bởi cập nhật phụ của `nextToWatch` khi cùng `episodeId`).
   - Đảm bảo trước khi tăng `restoreFocusToken`, `episodes_row` thực sự đã nằm trong `listState.layoutInfo.visibleItemsInfo` (cuộn đúng chỉ số `season_tabs` nếu có + kiểm tra `episodes_row` đã visible, chờ 1–2 frame để `AndroidView` gắn xong).
2. **Bảo vệ chống `PeopleSectionTabs` & `CastSection` cướp focus:**
   - Giữ `pendingRestoreType == RestoreTarget.EPISODE` (khóa `SeasonTabs`, `PeopleSectionTabs`, `CastSection`, `MoreLikeThis`, `Collection`) cho tới khi **chính `vh.itemView` của thẻ tập mục tiêu** trong `EpisodesRow` thực sự giữ focus (hoặc chỉ nhả khóa sau timeout an toàn dài hơn thời lượng transition NavHost + AnimatedContent, kèm fallback chủ động trả focus về `EpisodesRow` hoặc `SeasonTabs`, tuyệt đối không để rơi tự do xuống `CastSection`).
   - Kiểm tra trường hợp thoát khi **tập đã xem hết và chuyển sang tập kế tiếp / mùa kế tiếp**: vẫn khóa `CastSection` trong suốt pha `WaitForSeasonAdvance` (400ms) và `SelectSeason` → `RestoreEpisode`!
   - Đảm bảo `shouldAllowPeopleTabsFocus` và `CastSection.blockDefaultRestore` cũng khóa khi đang có `detailReturnEpisodeFocusRequest != null` (chưa consume) hoặc `pendingSeasonEdgeFocus != null`!

### Phase 3 — Củng Cố Cơ Chế Focus Của `LeanbackNativeRow.kt` & `EpisodesSection.kt`
1. **`LeanbackNativeRow.kt` (dòng 243–304):**
   - Chỉ coi là đã nhận focus thành công khi **`vh.itemView.hasFocus()`** (không coi `gridView.hasFocus()` mơ hồ khi container tạm nhận focus nhưng chưa có item con focused!).
   - Tăng số lượt retry thông minh (ví dụ tối đa ~36 frames / ~600ms, bỏ qua không tính hoặc giãn khi `gridView` chưa attach hoặc `isBusyLayout`), đồng bộ chắc chắn với `entryFocusRequester` và `gridView.requestFocus()` / `vh.itemView.requestFocus()`.
   - Bảo vệ không bị mất focus khi `adapter.submitItems(items)` chạy ngay sau khi thoát Player (do progress bar của tập vừa xem cập nhật!).
2. **`EpisodesSection.kt`:**
   - Tăng thời gian fallback hợp lý hoặc chỉ hủy khi thực sự không tồn tại tập trong mùa đã ổn định (không hủy sớm khi `AnimatedContent` đang chuyển mùa).
   - Đồng bộ `seasonBringIntoViewSpec` với `NuvioTheme.animationsEnabled`.

### Phase 4 — Chuẩn Hóa Toàn Bộ Thao Tác Di Chuyển Trong Chi Tiết Phim Bộ
1. **Di chuyển dọc 2 chiều đầy đủ (`Hero` ↔ `SeasonTabs` ↔ `EpisodesRow` ↔ `PeopleSectionTabs` ↔ `CastSection`):**
   - Thêm `onNavigateUp` cho `PeopleSectionTabs` (và `CastSection` khi `!hasVisiblePeopleTabs`) quay ngược lên `EpisodesRow`: cuộn `episodes_row` (và `season_tabs` nếu có) về khung nhìn đẹp và kích hoạt `episodesRowEntryFocusNonce.intValue++` để đáp chính xác vào tập đang đứng trước đó (`lastFocusedEpisodeIdBySeason[selectedSeason]`).
   - Sửa `EpisodesSection.kt` (`onNavigateUp`/`onNavigateDown`) và `CastSection.kt` (`onNavigateUp`/`onNavigateDown`) bọc `runCatching` đầy đủ và trả về kết quả thực tế của `requestFocus()` (tránh crash và tránh nuốt phím gây kẹt).
2. **Di chuyển ngang qua các tập & chuyển mùa ở biên (`onSeasonEdgeReached`):**
   - Giữ khóa `PeopleSectionTabs`/`CastSection` trong suốt quá trình `pendingSeasonEdgeFocus != null` để khi chuyển từ tập cuối Mùa 1 sang tập 1 Mùa 2 (hoặc ngược lại) qua `AnimatedContent`, focus không bao giờ bị rơi sang Diễn viên.
   - Đảm bảo `dpadVerticalFastScroll` hạ cánh trên `episodes_row` / `cast_or_more_like` kích hoạt đúng `entryFocusNonce` của `LeanbackNativeRow`.

### Phase 5 — Kiểm Chứng Tự Động & Thủ Công
1. **Unit Tests:**
   - Chạy và bổ sung test trong `DetailEpisodeReturnFocusPolicyTest.kt` (và các policy mới: khóa `PeopleSectionTabs` & `CastSection` trong suốt `detailReturnEpisodeFocusRequest`, `pendingSeasonEdgeFocus`, trường hợp `nextToWatch` cập nhật trong lúc restore).
   - Chạy thêm `MetaDetailsSessionStateTest` và các test `ui.screens.detail.*`.
2. **Biên dịch đa biến thể:**
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin` → `BUILD SUCCESSFUL`.
3. **Kịch bản Smoke Test D-pad trên Android TV (thủ công khi có thiết bị ADB):**
   - **Test 1 (Lỗi chính):** Vào Chi tiết phim bộ → chọn Tập 3 (và thử cả Tập 15 ở xa) → vào xem phim 10 giây → bấm Back thoát về Chi tiết → xác nhận focus đáp **đúng Tập 3 / Tập 15** trong `EpisodesRow` (tuyệt đối không nhảy xuống Diễn viên).
   - **Test 2 (Xem hết tập):** Xem hết Tập 3 (hoặc tập cuối Mùa 1) → thoát về Chi tiết → xác nhận focus đáp đúng Tập 4 (hoặc Tập 1 Mùa 2).
   - **Test 3 (Từ Continue Watching):** Bấm xem tập từ hàng Tiếp tục xem trên Home → bấm Back về Chi tiết phim bộ → xác nhận focus đáp đúng tập phim.
   - **Test 4 (Di chuyển dọc & ngang):** Hero ↓ SeasonTabs ↓ EpisodesRow → đi trái/phải qua nhiều tập → đi quá biên sang Mùa 2 → bấm ↓ xuống tab Diễn viên ↓ hàng Diễn viên → bấm ↑ quay lại đúng tập phim đang chọn → bấm ↑ về SeasonTabs → bấm ↑ về Hero Play.

---

## 3. Phân Bổ Tác Vụ (Phase 3 — Surgical Task Distribution)

| ID | Tác vụ | Chuyên gia đảm nhận | Phụ thuộc |
|---|---|---|---|
| `DETAIL-NAV-01` | Rà soát đầy đủ đường thoát Player/Stream → Detail trong `NuvioNavHost.kt` & `MetaDetailsScreen.kt` (chốt điểm khóa focus) | Navigation & Lifecycle Architect | — |
| `DETAIL-NAV-02` | Sửa race condition `detailReturnEpisodeFocusRequest` + `ON_RESUME` và khóa `PeopleSectionTabs`/`CastSection` trong suốt pha restore tập & chuyển mùa biên ở `MetaDetailsScreen.kt` | Detail Focus State Engineer | `01` |
| `DETAIL-NAV-03` | Củng cố `LeanbackNativeRow.kt` (yêu cầu `vh.itemView.hasFocus()`, tăng retry ổn định qua transition & chống rơi focus khi `submitItems`) | Leanback Interop Engineer | `01` |
| `DETAIL-NAV-04` | Chuẩn hóa di chuyển dọc/ngang 2 chiều: `PeopleSectionTabs`/`CastSection` ↑ về `EpisodesRow`, bọc an toàn `onNavigateUp`/`Down` ở `EpisodesSection.kt` & `CastSection.kt`, đồng bộ `animationsEnabled` ở `SeasonTabs`, sửa `dpadVerticalFastScroll` | TV D-Pad UX Engineer | `02`, `03` |
| `DETAIL-NAV-05` | Bổ sung unit test cho policy restore/lock focus trong `DetailEpisodeReturnFocusPolicyTest.kt` và chạy toàn bộ test `ui.screens.detail.*` | QA & Verification Engineer | `04` |
| `DETAIL-NAV-06` | Biên dịch đa biến thể (`FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`) và tổng hợp báo cáo nghiệm thu chi tiết | Build & Release Inspector | `05` |
