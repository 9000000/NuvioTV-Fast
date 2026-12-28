# PLAN: Đồng bộ `upstream/dev` (16/12/2026 → 21/12/2026) sang nhánh `tet1`

> **Ngày lập kế hoạch**: 2026-12-21  
> **Nhánh hiện tại**: `tet1` (`2c4889284` — *fix: update version code and name to 1.9.12*, working tree sạch)  
> **Nhánh đích đồng bộ**: `upstream/dev` (`7a344a8fb` — đã `git fetch` đồng bộ; hiện đồng nhất 100% với `origin/dev`, `git diff upstream/dev..origin/dev` rỗng)  
> **Mốc thời gian commit**: sau `63adfb03a` (16/12/2026, mốc merge lần trước `b164056af`) → `7a344a8fb` (`2026-12-20 22:29:36 +0530`, tức **`23:59 ngày 20/12/2026 +0700`**; không có commit mới hơn trong ngày 21/12)  
> **Merge-base**: `63adfb03a148e5374a14c1d760e661b9cb987772`  
> **Quy mô thay đổi**: **51 first-parent entries** (**46 PR merges + 5 direct commits**), tổng **133 commits**, **161 files changed**, **`+19,165 / -1,023` dòng** *(phần lớn dòng thêm đến từ regen `baseline-prof.txt` và các bản dịch i18n)*  
> **Kết quả mô phỏng read-only `git merge-tree --write-tree --name-only HEAD upstream/dev`** (tree `2246d2134c3efd8e9db28d1650e96e73cdcc4196`):
> - **9 file xung đột nội dung** (tổng cộng **37 conflict hunks**).
> - **38 file auto-merge có chồng lấn** (cả 2 nhánh cùng sửa, không có conflict marker, đã rà soát ngữ nghĩa).
> - **5 điểm tác động chéo ngoài conflict** (nguy cơ lỗi biên dịch hoặc lệch hành vi/test nếu bỏ sót).
> - **Baseline Diff Budget hiện tại**: `PASSED` (`app/build.gradle.kts` `6/10`, `PlayerSettingsDataStore.kt` `32/40`, non-VI locale `0/0`, deleted src `0/0`, `ModernHomeRows*.kt` `0/0`).

---

## 1. Mục tiêu

1. Hợp nhất đầy đủ toàn bộ **46 PRs + 5 direct commits** mới nhất từ `upstream/dev` (`63adfb03a` → `7a344a8fb`) sang nhánh `tet1` bằng `git merge --no-commit --no-ff upstream/dev` (giữ nguyên lịch sử, không rebase/reset/push).
2. Giải quyết sạch **9 file xung đột (37 hunks)** theo đúng nguyên tắc:
   - **Giữ nguyên 100% tùy chỉnh riêng của fork**: phiên bản `1.9.12` (`1246`), các DataStore riêng (`custom_surround_fork`, `torrserver_addon_config`, `custom_tts_settings`, `custom_ui_prefs`, `custom_extra_settings`, `search_settings`), TTS ẩn phụ đề & lookahead 5.1 (`PlayerSubtitleVisibilityPolicy`, `lastSidecarTtsCueSignature`, `subtitleTtsCoordinator`), Leanback native UI (`LeanbackDiscoverGrid`, `LeanbackNativeRow` trong Details, `FastNativeSidebarScaffold`, `LocalOpenSidebar` phím trái), nhãn nút `ControlButton` trong Player, Live TV / deep link, TorrServer, M19 SearchFilter (`isSearchable()`), và bộ lọc ngày Việt/non-ISO (`EpisodeReleaseDateParser`).
   - **Thay thế / nâng cấp bằng code upstream tốt hơn** ở các chỗ upstream đã giải quyết triệt để hơn hoặc tối ưu hơn bản cũ của fork, kèm báo cáo chi tiết từng hạng mục (`ProfileDataStoreFactory.syncShadowCopy` + `awaitShadowWrite`, `DiscoverScreen` dùng `rememberSaveable { mutableIntStateOf(0) }` + `focusedItemIndexProvider`, `LibraryScreen` lazy `posterFocusRequesters` theo `visibleItemKeys` + `restoreGridFocus` + `requestLibraryFocus`, `PlayerScreen` bỏ `setAssOverlayVisibility` + dùng `skipClearancePx: FloatState`, `MetaDetailsScreen` dùng `ModulateAlpha` + lambda `lastFocused*` + `returnEpisodeRowPending` + `lastFocusedEpisodeIdBySeason` non-snapshot map).
3. Xử lý trọn vẹn **5 điểm đồng bộ chéo ngoài conflict** để cả unit test cũ của fork lẫn **6 file test mới của upstream** đều biên dịch và pass 100%.
4. Kiểm chứng build đa flavor (`compilePlaystoreDebugKotlin`, `assembleFullDebug`), chạy bộ unit test mục tiêu và vượt qua `scripts/check-upstream-diff-budget.ps1`.

---

## 2. Tổng hợp 46 PRs + 5 Direct Commits từ `upstream/dev` & Phân loại Quyết định

### A. Nhóm Hiệu năng TV & Kiến trúc lõi (Performance & Storage)

| PR / Commit | Ngày (+01/+07) | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5300`** `db97ed16b` *(7 commits)* | 17–19/12 | **TV Performance Mega-PR** (`Niklaus1911`):<br>1. `6c1b2c35a` `perf(storage)`: dời tạo dir/file vào `produceFile`, thêm `syncShadowCopy` (bỏ qua backup giống hệt lúc khởi động, dọn `.bak.tmp`, `awaitShadowWrite()` khi đăng xuất, bỏ qua edit không đổi).<br>2. `670948ac6` `perf(sidebar)`: đọc `sidebarPresence`/`sidebarExpandProgress` trong `graphicsLayer` (`MainActivity.kt`).<br>3. `bb647c8c0` `perf(browse)`: `DiscoverScreen`, `SearchDiscoverSection`, `CatalogSeeAllScreen` dùng `focusedItemIndexProvider`, `restoreGridFocus`, `snapshotFlow`.<br>4. `831449cc2` `perf(details)`: cache gradient scrim `drawWithCache` thay `CompositingStrategy.Offscreen` trong `EpisodesSection.kt`.<br>5. `870cac18d` `perf(player)`: `remember` `ImageRequest` trong `EpisodesSidePanel.kt`.<br>6. `f19be800e` `perf(library)`: `posterFocusRequesters` cấp phát theo nhu cầu + `restoreGridFocus` + `requestLibraryFocus` (`LibraryScreen.kt`).<br>7. `9827eb37a` `perf(player)`: cô lập `SubtitleLiftEffect`, `StyledSubtitleOverlayHost`, `skipClearancePx: FloatState`, `isLive` trên `uiState`, `remember` gradient brush (`PlayerScreen.kt`). | 🔵 **HYBRID / THAY THẾ CÓ CHỌN LỌC** *(Nguồn xung đột chính ở 5 file)* | **Nhiều tối ưu upstream trùng mục tiêu nhưng sạch & chặt hơn bản fork**: thay `DiscoverScreen` (`AtomicInteger` → `mutableIntStateOf` + lambda), thay `LibraryScreen` focus map/restorer, nhận `syncShadowCopy` + `awaitShadowWrite` ở `ProfileDataStoreFactory` (xem Quyết định #1), nhận `skipClearancePx: FloatState` + `drawWithCache` + sidebar `graphicsLayer`, **nhưng giữ** Leanback grid/row, sticky header Discover, TTS visibility & `measureSubtitleBlockPxCached` (xem Quyết định #2). |
| **`#5343`** `fae6d3fbe` *(7 commits)* | 18–19/12 | **Perf Details recompositions & direct episode entry** (`skoruppa`): đổi `lastFocusedEpisodeIdBySeason` sang `mutableMapOf` (bỏ snapshot tracking), đổi `lastFocused*` ở `Cast/MoreLikeThis/Collection/Trailer/CompanyLogos` sang lambda `() -> String?`, `ModulateAlpha` cho `BackdropLayer`, `scrollToEpisodeRow()`, mở trực tiếp hàng tập khi vào từ Calendar/Player, thêm `resolveSeasonEpisodeFocusId` + `SeasonEpisodeFocusTest`. | 🔵 **HYBRID** *(Xung đột `MetaDetailsScreen.kt`)* | **Hiệu năng vượt trội**: bỏ hẳn recompose cả màn Details khi cuộn ngang tập/diễn viên. Ghép với `LeanbackNativeRow` + `hasPendingEpisodeFocusLock` + key `"episodes_row"` của fork. |
| **`#5337`** `e6481b024` *(3 commits)* | 18/12 | **Details open performance**: trì hoãn loading skeleton 300ms (không chớp skeleton với phim đã cache), cache LRU `releaseInstantCache` (4096 mục) trong `EpisodeReleaseDateParser.kt`, tái sử dụng danh sách tập đã chiếu đến mốc chiếu tập kế tiếp. | 🟢 **Adopt Upstream** *(auto-merge)* | Cả 2 sửa `EpisodeReleaseDateParser.kt` ở vùng không đè nhau: nhận LRU cache upstream + giữ đủ parser ngày Việt/non-ISO/epoch của fork. |
| **`#5363`** `310eb342d` | 20/12 | **fix(details)**: mở thẳng hàng tập khi quay lại từ Player (`returnEpisodeRowPending`, `initialFirstVisibleItemIndex = 1`, ẩn khung chớp bằng `.drawWithContent`). | 🔵 **HYBRID** *(Xung đột `MetaDetailsScreen.kt`)* | Loại bỏ hoàn toàn hiện tượng nhảy Hero → Episodes khi thoát Player; cần ghép với `resolvedReturnFocusTarget` & key `"episodes_row"` của fork. |
| **`#5294`** `fe4680a7f` & **`#5278`** `3699d78fa` | 16–17/12 | **Launch animation**: vẽ in-window trên GPU cũ/Android 9 (`#5278`) và fade launch surface không dùng offscreen layer (`#5294`). | 🟢 **Adopt Upstream** *(auto-merge)* | Sửa lỗi đen/crash GPU cũ và giảm VRAM lúc khởi động, không đụng cấu hình khởi động riêng của fork. |

### B. Nhóm Player, Phụ đề (Libass / External ASS / AutoSync / Arabic RTL)

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5302`** `5b765913d` *(5 commits)* | 17–18/12 | **fix(subtitles) external libass ASS bugs**: sửa race commit/cancel AutoSync libass (`synchronized(assHandler)`, `shouldCommit`/`onCommitted`), thêm `resolveSubtitleTimingRefreshAction` (`PlayerRuntimeControllerTrackSelection.kt`), không bật lại Media3 TEXT khi sidecar/external libass đang chạy, thêm `LibassExternalSubtitleTest`. | 🔵 **HYBRID** *(Xung đột 1 hunk ở `TrackSelection.kt`)* | Vá triệt để lỗi trùng phụ đề nhúng + external ASS và race huỷ AutoSync. Giữ `lastSidecarTtsCueSignature = null` trong nhánh `REPAINT_SIDECAR`. |
| **`#5348`** `94cca4059` | 19/12 | **fix(postplay-libass-overlay)**: xóa `PlayerView.setAssOverlayVisibility(GONE)`, thay bằng cờ `libassOverlayHidden` truyền vào `ExoPlayerSurface` → `syncLibassOverlay` để phụ đề libass tự hiện lại khi rời cửa sổ post-play. | 🔵 **HYBRID / THAY THẾ** *(Xung đột `PlayerScreen.kt`)* | **Cách mới tốt hơn rõ rệt**: fork đã có `hideVisualSubtitles` (gộp TTS + PostPlay) truyền vào `ExoPlayerSurface`; xóa lời gọi `setAssOverlayVisibility(GONE)` bị upstream loại bỏ để không làm mất vĩnh viễn libass sau khi thoát PostPlay hay tắt chế độ ẩn phụ đề TTS. |
| **`#5345`** `644ff6260` | 19/12 | **fix(subtitles)**: từ chối các match AutoSync sai lệch khi khác bản cắt / khác ngôn ngữ (`AutoSyncLocalAlignment.WEAK_CUT_REJECTION` trong `AutomaticSubtitleSync.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Không đụng bất kỳ tối ưu worker/`skipTailProbe`/`passesTvSanityGuard` nào của fork. |
| **`#5346`** `14aeda934` | 19/12 | **fix(subtitles)**: sửa lỗi đảo vị trí dấu ngoặc kép Ả Rập (`«»`), tatweel quotes và dòng RTL có override tag. | 🟢 **Adopt Upstream** *(auto-merge)* | Sửa lỗi thuần tuý hiển thị phụ đề RTL. |
| **`#5080`** `17c01c114` + **`#5269`** `df849f576` | 16/12 | Thêm fallback đo frame-rate cho MediaTek codec2 (`#5080`) rồi **revert hoàn toàn ngay sau đó** (`#5269`). | 🟢 **No-op** *(net diff = 0)* | Hai PR tự triệt tiêu nhau trong lịch sử. |

### C. Nhóm Home, Library, Search, Stream, Plugins, Tracking & Usenet

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5306`** `313c78d9a` *(4 commits)* | 17–18/12 | **fix(home)**: ẩn catalog có required extra chưa có `default` khỏi Home (`requiredExtraDefaults()`, `isHomeRequestEligible()` trong `CatalogDescriptorExtensions.kt` + `HomeCatalogVisibilityTest`). | 🔵 **HYBRID** *(Xung đột `CatalogDescriptorExtensions.kt`)* | Giữ trọn `[CUSTOM-HOOK: M19-SearchFilter]` (`isSearchable()`, `supportsSearch()`, `searchableAddons()`) ngay cạnh 2 hàm mới của upstream. |
| **`#5307`** `b5adb7c73` | 17–18/12 | **fix(home)**: giữ huy hiệu đã xem series khi thao tác menu poster hoặc đổi profile (`HomeProfileSwitchIsolationTest`). | 🟢 **Adopt Upstream** *(auto-merge)* | Vá race mất badge đã xem, tương thích hoàn toàn cơ chế multi-profile của fork. |
| **`#5293`** `a883c2a97` | 17/12 | **fix(home)**: giữ focus trên thẻ Continue Watching khi thẻ đó được đẩy lại lên đầu hàng sau autoplay (`ModernHomeContent.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch, không ảnh hưởng logic Back / Leanback Home của fork. |
| **`#5331`** `cc61abed8` | 18/12 | **fix(home)**: khôi phục focus hàng Home từ item focus gần nhất sau khi đóng sidebar. | 🟢 **Adopt Upstream** *(auto-merge)* | Sửa focus chuẩn cho Modern/Classic Home. |
| **`#5334`** `146d5b1cc` | 18/12 | **fix(home)**: cập nhật ngay hero backdrop trên Modern Home cho thư mục Collection (`previewFinal` trong `ModernHomeContent.kt` & `ModernHomeModels.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Cải thiện UX, không đụng custom hook Home. |
| **`#5330`** `6c002d18b` *(3 commits)* | 18/12 | **fix(library/streams)**: focus hộp thoại Manage Lists khi gắn xong, phím End nhảy tới nút Save, dùng theme focus ring trên `StreamCard` (`StreamScreen.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Cải thiện focus TV & đồng bộ theme focus ring. |
| **`#5285`** `8413a4c13` | 17/12 | **fix(search)**: gửi lại từ khóa tìm kiếm gần đây mà không cướp focus khỏi ô nhập (`SearchScreen.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch. |
| **`#5338`** `6be320cd5` & **`#5268`** `e545ca118` | 16–18/12 | **fix(plugins/streams)**: dọn scraper mồ côi & giữ repo đang tắt vẫn tắt khi refresh (`#5338`); giữ nguyên logo manifest của từng plugin provider (`#5268`, `StreamRepositoryImpl.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Không đụng bộ lọc plugin/TorrServer của fork. |
| **`#5284`** `48b83996d` | 17/12 | **feat(usenet)**: hiển thị RAM engine Usenet & provider đang hoạt động trong Stats HUD (`UsenetEngineMemoryTest`). | 🟢 **Adopt Upstream** *(auto-merge)* | Bổ sung thông tin HUD hữu ích, không đụng TorrServer HUD. |
| **`#5265`**, **`#5271`**, **`#5287`**, **`#5329`**, **`#5353`**, direct `5192f2433`, `b977868c6` | 16–19/12 | **MDBList & Calendar**: không lấy runtime show làm duration tập (`#5265`), gửi completion threshold + xử lý resume/pause (`#5271`), bỏ series dropped/paused khỏi Calendar (`#5287`), xóa playback tạm khi mark watched (`#5329`), xử lý repeated stop & dừng scrobble khi vào nền (`#5353`, `PlayerScreen.kt` + `PlayerViewModel.kt`), chuyển scrobble sang v2 API (`5192f2433`), sửa test `TrackingSettingsOverviewTest` (`b977868c6`). | 🟢 **Adopt Upstream** *(auto-merge)* | Toàn bộ cải tiến đồng bộ MDBList/Calendar sạch, tự động merge gọn. |

### D. Nhóm RTL, Bản địa hóa (i18n), Baseline Profile & Version Bumps

| PR / Commit | Số lượng | Nội dung | Quyết định | Lý do |
| :--- | :--- | :--- | :--- | :--- |
| **`#5319`**, **`#5320`**, **`#5321`**, **`#5326`** | 4 PRs | Hỗ trợ RTL toàn diện: căn lề tiêu đề theo hướng nội dung, đảo hướng điều hướng Calendar & hiệu ứng trượt (`towardEnd`), gương gradient `ClassicFocusGradientBackdrop`, căn nút mic & lọc ký tự LRM/RLM trong Voice Search (`SearchScreen.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Không ảnh hưởng layout LTR mặc định (VI/EN), cải thiện triệt để cho người dùng Ả Rập/Do Thái. |
| **`#5267`**, **`#5270`**, **`#5273`**, **`#5277`**, **`#5281`**, **`#5305`**, **`#5322`**, **`#5323`**, **`#5328`**, **`#5332`**, **`#5333`**, **`#5336`**, **`#5340`** | 13 PRs | Cập nhật chuỗi dịch cho DE, VI (`#5270`: thêm `library_added_to_status`, sửa 1 câu `settings_tracking_completion_subtitle`), HU, EL, FR, ES-419, IT, AR, ZH/PL, NL, ES, PT-BR, JA. | 🟢 **Adopt Upstream** *(auto-merge)* | **Không chạm diff budget non-VI** (`0/0`), chuỗi VI mới tự merge sạch vào `values-vi/strings.xml`. |
| **`#5262`** `d3658d507`, **`#5352`** `d3457a025` | 2 PRs | Mở rộng journey baseline profile (Settings variants + walk hàng tập) và tạo lại `app/src/main/generated/baselineProfiles/baseline-prof.txt`. | 🟢 **Adopt Upstream** *(auto-merge)* | Tăng tốc độ AOT warm-up của màn Settings & Details trên Android TV. |
| Direct **`8551120f2`**, **`e52632387`**, **`7a344a8fb`** | 3 commits | `bump version` upstream lên `1088` / `1.2.0-beta.9` trong `app/build.gradle.kts`. | 🔴 **Keep Fork** *(Xung đột `app/build.gradle.kts`)* | Giữ nguyên hệ phiên bản của fork (`versionCode = 1246`, `versionName = "1.9.12"`). |

---

## 3. Phân tích chi tiết 9 File Xung đột (37 Hunks) & Bảng Báo cáo Thay thế / Giữ nguyên

### 3.1. [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts) — **1 hunk** (L142–L148)
- **Xung đột**: `versionCode = 1246` / `versionName = "1.9.12"` (fork) vs `1088` / `"1.2.0-beta.9"` (upstream).
- **Quyết định — 🔴 Keep Fork**: Giữ `versionCode = 1246`, `versionName = "1.9.12"` (duy trì nguồn phiên bản duy nhất theo commit `f7b142e32`, diff budget vẫn `6/10` dòng).

---

### 3.2. [ProfileDataStoreFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ProfileDataStoreFactory.kt) — **5 hunks** (L193–L213, L231–L256, L362–L371, L376–L395, L406–L432)
- **Tùy chỉnh fork nằm ngoài conflict (auto-merge sạch — bắt buộc giữ)**:
  - `retainedStandaloneDataStoreNames`: giữ `"custom_surround_fork"`, `"torrserver_addon_config"`.
  - `localOnlyNonSyncedFeatureNames`: giữ `"custom_tts_settings"`, `"custom_surround_fork"`, `"custom_ui_prefs"`, `"custom_extra_settings"`, `"search_settings"`.
- **So sánh kỹ thuật giữa Fork cũ và Upstream PR `#5300` (`6c1b2c35a`)**:
  - **Điểm Upstream TỐT HƠN Fork**:
    1. `produceFile` dọn luôn file `.bak.tmp` bị ngắt giữa chừng ngay cả khi file chính rỗng hoặc đã khớp backup.
    2. `syncShadowCopy(sourceFile, backupFile, skipIfUpToDate)` so kích thước + `lastModified` + từng byte để **bỏ qua hẳn disk write khi khởi động nếu `.bak` đã trùng khớp** (giảm hao mòn eMMC/flash trên TV Box khi cold start!).
    3. Khi `renameTo` thất bại, ném `IOException` để **giữ nguyên bản `.bak` lành mạnh gần nhất** (thay vì `copyTo` ghi đè có nguy cơ làm hỏng luôn backup như bản fork cũ).
    4. Thêm `awaitShadowWrite()` trong `clearProfileScopedData()` và lọc `.bak`/`.bak.tmp` trong `isProfileScopedDataStoreFile()` — chặn triệt để race condition đăng xuất xóa file trong khi backup đang rename.
    5. Trong `updateData`: kiểm tra `changed = it != current` — nếu migration lúc khởi động gọi `edit` nhưng không đổi dữ liệu thì **không ghi disk**; đồng thời nếu lần ghi backup bị lỗi (`returns false`) thì không đánh dấu `shadowWritten = true` nên lần đọc kế tiếp sẽ tự retry.
  - **Điểm Fork có thêm**:
    - Cơ chế **debounce 2 giây** (`DEFAULT_SHADOW_DEBOUNCE_MS = 2_000L`) gom nhiều lần `updateData` liên tiếp (ví dụ cập nhật `watch_progress`) thành 1 lần ghi `.bak`, kèm constructor mở rộng có `shadowWriter`/`debounceMs`/`ioDispatcher` phục vụ [Phase3StoragePerfTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/local/Phase3StoragePerfTest.kt).
  - **Lưu ý tương thích Test**: Test mới của upstream (`ProfileDataStoreFactoryStartupIoTest.kt`) gọi `ShadowCopyDataStore(delegate, "settings", this, factory)` rồi gọi `testScheduler.runCurrent()` (KHÔNG `advanceTimeBy(2000)`) và kỳ vọng `factory.writeShadowCopy("settings", false)` được gọi ngay!
- **Quyết định — 🔵 HYBRID / ADOPT UPSTREAM** *(chờ chốt Quyết định #1 ở Mục 5)*:
  - **1A (Khuyến nghị — Adopt Upstream hoàn toàn + cập nhật `Phase3StoragePerfTest.kt`)**: Nhận 100% `produceFile`, `writeShadowCopy(fileName, skipIfUpToDate): Boolean`, `syncShadowCopy`, `ShadowCopyDataStore` (`shadowWriteLock`, `awaitShadowWrite()`) của upstream; giữ 100% danh sách DataStore riêng của fork; cập nhật/gom `Phase3StoragePerfTest.kt` khớp API mới (giữ pass 100% `ProfileDataStoreFactoryStartupIoTest`).
  - **1B (Hybrid giữ debounce 2s)**: Dùng `syncShadowCopy` + `shadowWriteLock` + `awaitShadowWrite()` (hủy `pendingShadowJob` trước khi lấy lock) + kiểm tra `changed` của upstream, đồng thời chỉ truyền `debounceMs = 2_000L` ở production (`createScopedDataStore`), còn constructor 4 tham số `(delegate, fileName, scope, factory)` mặc định `debounceMs = 0L` để pass cả `ProfileDataStoreFactoryStartupIoTest` lẫn `Phase3StoragePerfTest` (sau khi sửa nhẹ chữ ký lambda `shadowWriter` trả về `Boolean`).

---

### 3.3. [CatalogDescriptorExtensions.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/domain/model/CatalogDescriptorExtensions.kt) — **1 hunk** (L24–L68)
- **Xung đột**: Fork thêm `[CUSTOM-HOOK: M19-SearchFilter]` (`isSearchable()`, `supportsSearch()`, `searchableAddons()`); upstream PR `#5306` thêm `requiredExtraDefaults()` và `isHomeRequestEligible()` ngay cùng vị trí.
- **Quyết định — 🔵 HYBRID (Giữ cả hai)**: Đặt block `requiredExtraDefaults()` + `isHomeRequestEligible()` của upstream ngay cạnh `[CUSTOM-HOOK: M19-SearchFilter]` của fork. Không đụng chạm ngữ nghĩa nhau.

---

### 3.4. [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt) — **11 hunks**
Đây là file phức tạp nhất vì fork dùng `LeanbackNativeRow` cho hàng tập (item key `"episodes_row"`) và có lớp khóa focus chống cướp focus (`hasPendingEpisodeFocusLock`, `shouldBlockSecondarySectionRestore`), trong khi upstream PR `#5343` + `#5363` tối ưu mạnh recompose Details và vào thẳng hàng tập khi thoát Player:

| Hunk | Vị trí | Nội dung xung đột | Quyết định | Cách xử lý chính xác |
| :--- | :--- | :--- | :--- | :--- |
| **#1** | L1613–1638 | Fork: `resolvedReturnFocusTarget`, `hasUnresolvedEpisodeReturnRequest`, `hasPendingEpisodeFocusLock`.<br>Upstream: `returnEpisodeRowPending`. | 🔵 **HYBRID (Giữ cả hai)** | Giữ đầy đủ 3 biến khóa focus của fork **VÀ** thêm `returnEpisodeRowPending` của upstream (dùng cho `.drawWithContent` và `AnimatedContent` transition không chớp khi thoát Player). |
| **#2** | L1715–1719 | `episodeRowStayVerticalResponder`: Fork `remember { ... }` (đọc qua `rememberUpdatedState` `currentPendingRestoreType`) vs Upstream `remember(pendingRestoreType)`. | 🔴 **Keep Fork** | Bản fork đã đọc `currentPendingRestoreType` / `currentLastDetailDpadKey` / `currentShowSeasonTabsForResponder` qua `rememberUpdatedState`, nên `remember { ... }` không bao giờ cấp phát lại object responder mà vẫn luôn đọc state mới nhất. |
| **#3** | L2094–2115 | Nhánh `targetEpisode == null \|\| episodesForSeason.isEmpty()` trong `LaunchedEffect` return-episode focus. | 🔵 **HYBRID** | Đặt `returnEpisodeRowPending = false` ở cả 2 nhánh thoát (tránh màn hình bị che bởi `.drawWithContent`), **đồng thời giữ** gọi `onDetailReturnEpisodeFocusConsumed()` + `heroPlayButtonFocusRequester.requestFocusAfterFrames()` + `initialHeroFocusRequested = true` khi `targetEpisode == null && meta.videos.isNotEmpty()` của fork. |
| **#4** | L2158–2180 | Cuộn tới hàng tập trước khi bump `restoreFocusToken` + đặt `lastReturnFocusRestoreId`. | 🔵 **HYBRID** | **Bắt buộc sửa key `"episodes"` → `"episodes_row"` trong `scrollToEpisodeRow()` của upstream** (vì fork dùng `item(key = "episodes_row")`) + giữ fallback `if (visibleItemsInfo.none { it.key == "episodes_row" }) scrollToItem(episodesRowItemIndex)` khi SeasonTabs cao; **giữ** việc ghi `lastReturnFocusRestoreId = step.episodeId` + `restoreFocusToken += 1` sau khi cuộn xong để không bị kẹt `ReturnFocusStep.Idle`; cuối cùng đặt `returnEpisodeRowPending = false`. |
| **#5** | L2439–2491 | Fork: `targetEpisodeForCurrentSeason`, `episodesRowFocusRequester`, `seasonDownFocusRequester`, `episodesRowEntryFocusNonce`, `castSectionEntryFocusNonce`, `preferredEpisodeIdForSeason`, `seasonDownFocusIndex`.<br>Upstream: `episodeRowLandingFocusRequesters` + `resolveSeasonEpisodeFocusRequester()`. | 🔵 **HYBRID** | **Giữ trọn block của fork** vì `EpisodesRow` của fork dùng `LeanbackNativeRow` nhận `entryFocusRequester`/`entryFocusNonce`/`entryFocusIndex` và `targetEpisodeForCurrentSeason` thông minh hơn (ưu tiên nextToWatch → inProgress → nextUnwatched → default). **Đồng thời giữ** 2 hàm top-level `resolveSeasonEpisodeFocusId(...)` và `Modifier.episodeRowFocusLanding(...)` (auto-merge ở đầu file) để `SeasonEpisodeFocusTest` biên dịch & pass 100%. *(Xem thêm Mục 4.2 #4 về tác động khi `MetaDetailsViewModel.lastFocusedEpisodeIdBySeason` chuyển sang `mutableMapOf` non-snapshot!)* |
| **#6–#9** | L3683–3878 | 4 điểm gọi `CastSection`, `MoreLikeThisSection`, `CollectionSection` (2 chỗ): Fork truyền `shouldBlockSecondarySectionRestore(...)` + giá trị `String?`; Upstream truyền `pendingRestoreType != ...` + lambda `{ lastFocused* }`. | 🔵 **HYBRID** | **Giữ** `blockDefaultRestore = shouldBlockSecondarySectionRestore(...)` của fork (chặt hơn vì có `hasPendingEpisodeFocusLock` và `initialHeroFocusRequested`), **VÀ đổi** sang lambda upstream `lastFocusedPersonKey = { lastFocusedCastKey }`, `lastFocusedItemId = { lastFocusedMoreLikeItemId }`, `lastFocusedItemId = { lastFocusedCollectionItemId }` (bắt buộc khớp chữ ký mới của PR `#5343` & loại bỏ recompose thừa). |
| **#10–#11** | L4336–4360 | `BackdropLayer`: `graphicsLayer { alpha = backdropAlphaState.value }` vs thêm `compositingStrategy = CompositingStrategy.ModulateAlpha`. | 🟢 **Adopt Upstream** | **Tốt hơn rõ rệt**: `ModulateAlpha` tránh cấp phát offscreen buffer toàn màn hình 4K/1080p khi fade backdrop trên TV. |

---

### 3.5. [LibraryScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/library/LibraryScreen.kt) — **5 hunks** (L194–201, L259–263, L286–297, L346–358, L535–539)
- **Nội dung xung đột**: Cả fork và upstream PR `#5300` (`f19be800e`) đều chuyển `posterFocusRequesters` sang cấp phát lười (`mutableMapOf`).
- **Quyết định — 🟢 ADOPT UPSTREAM (Thay thế code cũ của fork ở cả 5 hunks)**:
  - **Lý do upstream tốt hơn**:
    1. `remember(visibleItemKeys) { mutableMapOf<String, FocusRequester>() }` tự giải phóng các `FocusRequester` cũ khi đổi bộ lọc / sắp xếp / profile (bản fork dùng `remember { mutableMapOf() }` không có key nên giữ tham chiếu cũ suốt vòng đời màn hình).
    2. `Modifier.restoreGridFocus { ... }` thay `.focusRestorer { ... ?: FocusRequester() }` gọn hơn và tránh cấp phát `FocusRequester` rác mỗi lần không tìm thấy key.
    3. `requestLibraryFocus(attempts = 6, retryDelayMs = 24) { ... }` tái sử dụng helper chuẩn đã có unit test `LibraryFocusTest`.
  - **Giữ nguyên 100% tùy chỉnh fork ngoài conflict (auto-merge)**: phím `DPAD_LEFT` mở Sidebar (`openSidebar()`) ở cột đầu lưới, kệ Server và thẻ Cloud, cùng thuật toán sắp xếp file thông minh theo tập/dung lượng trong `CloudFilePickerDialog`.

---

### 3.6. [PlayerRuntimeControllerTrackSelection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTrackSelection.kt) — **1 hunk** (L327–L359)
- **Xung đột**: Trong `refreshActiveSubtitleTrackAfterTimingChange()`, fork thêm 1 dòng `lastSidecarTtsCueSignature = null` trong nhánh sidecar; upstream PR `#5302` thay bằng `when (resolveSubtitleTimingRefreshAction(...))` xử lý thêm nhánh `INVALIDATE_LIBASS_OVERLAY` (tránh bật lại phụ đề nhúng khi chỉnh delay phụ đề ASS ngoài).
- **Quyết định — 🔵 HYBRID**:
  - **Nhận toàn bộ** `when (resolveSubtitleTimingRefreshAction(...))` của upstream.
  - **Giữ nguyên** `lastSidecarTtsCueSignature = null` ngay dưới `lastSidecarCueSignature = null` trong nhánh `SubtitleTimingRefreshAction.REPAINT_SIDECAR` để TTS 5.1 lookahead đọc lại đúng thời điểm sau khi user đổi delay phụ đề.
  - Xác nhận các hook auto-merge ngoài conflict còn nguyên: 5 vị trí `subtitleTtsCoordinator.onSubtitleTrackChanged()`, `lastSidecarTtsCueSignature = null` ở `selectAddonSubtitle`, và `drmType = currentDrmType` / `drmKey = currentDrmKey` ở `attachAddonSubtitleViaMediaReload`.

---

### 3.7. [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt) — **8 hunks**

| Hunk | Vị trí | Nội dung xung đột | Quyết định | Cách xử lý chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **#1, #2, #3, #5** | L1157–1289 | **Cô lập recompose SubtitleLift & StyledSubtitle + ẩn phụ đề khi TTS/PostPlay**:<br>• Fork dùng `hideVisualSubtitles = PlayerSubtitleVisibilityPolicy.shouldHideVisualSubtitles(...)`, `SubtitleLiftStateCoordinator(...)`, `StyledSubtitleLayer(...)` (tách ở `PlayerScreenSubtitleHelpers.kt`, có cache `Typeface` `measureSubtitleBlockPxCached` và early-return khi `cues.isEmpty`).<br>• Upstream PR `#5300` tạo `SubtitleLiftEffect(...)` + `StyledSubtitleOverlayHost(...)` ngay trong `PlayerScreen.kt`, đổi `skipClearancePx` thành `FloatState` (tránh recompose `PlayerScreen` khi nút Skip Intro trượt lên/xuống). | 🔵 **HYBRID** *(chờ chốt Quyết định #2 ở Mục 5)* | **Khuyến nghị (2A)**: Giữ `hideVisualSubtitles` (`PlayerSubtitleVisibilityPolicy`), giữ `SubtitleLiftStateCoordinator` + `StyledSubtitleLayer` (vốn nhanh hơn upstream nhờ `measureSubtitleBlockPxCached` + `if (isEmpty) return` + không làm phình `PlayerScreen.kt`), **nâng cấp `SubtitleLiftStateCoordinator` nhận `skipClearancePx: FloatState`** để ăn trọn tối ưu `skipButtonBottomPaddingState` + `.offset { ... }` của upstream, và **xóa cặp hàm trùng lặp `SubtitleLiftEffect` + `StyledSubtitleOverlayHost`** mà upstream vừa auto-merge xuống cuối file. |
| **#4** | L1246–1249 | `MpvPlayerSurface(..., hideVisualSubtitles = hideVisualSubtitles)` | 🔴 **Keep Fork** | Bắt buộc giữ để chế độ TTS ẩn phụ đề hoạt động trên cả engine MPV (`PlayerSubtitleVisibilityPolicyTest`). |
| **#6, #7** | L2390–2394, L2514–2536 | **Libass overlay visibility (PR `#5348` vs Fork TTS)**:<br>• Upstream xóa `PlayerView.setAssOverlayVisibility(GONE)` và truyền `libassOverlayHidden = postPlayRecommendationState.isVisible` vào `ExoPlayerSurface` → `syncLibassOverlay(enabled = useLibass && !libassOverlayHidden)`.<br>• Fork truyền `hideVisualSubtitles` (đã bao gồm `ttsHideVisualSubtitles \|\| postPlayRecommendationVisible`) vào `ExoPlayerSurface` → `syncLibassOverlay(enabled = effectiveUseLibassOverlay)`, **nhưng còn gọi thừa `playerView.setAssOverlayVisibility(View.GONE)`** trong `LaunchedEffect(playerView, hideVisualSubtitles)`. | 🔵 **HYBRID / THAY THẾ PHẦN LỖI** | **Cải tiến quan trọng từ PR `#5348`**:<br>1. Giữ tham số `hideVisualSubtitles` của fork trong `ExoPlayerSurface` (superset của `libassOverlayHidden`, vừa xử lý PostPlay vừa xử lý TTS).<br>2. Giữ `effectiveUseLibassOverlay = PlayerSubtitleVisibilityPolicy.shouldEnableLibassOverlay(useLibass, hideVisualSubtitles)` trong cả `update = {}` lẫn `LaunchedEffect(playerView, player, useLibass, libassRenderMode, hideVisualSubtitles)`.<br>3. **Xóa bỏ lời gọi `playerView.setAssOverlayVisibility(View.GONE)`** (hàm này đã bị upstream xóa trong PR `#5348` nên nếu giữ sẽ lỗi biên dịch, và `syncLibassOverlay(enabled = false)` đã tự dọn ASS surface + callback rồi tái tạo sạch khi hiện lại).<br>4. Giữ `LaunchedEffect(playerView, hideVisualSubtitles)` chỉ để cập nhật `playerView.subtitleView?.visibility` (thay thế `LaunchedEffect(postPlayRecommendationState.isVisible)` của upstream vì bao phủ cả TTS lẫn PostPlay). |
| **#8** | L3630–3685 | `ControlButton`: Fork bọc `Column` + giữ `var isFocused` để vẽ chữ `label` bên dưới nút; upstream chỉ xóa biến `isFocused` thừa vì upstream không có `label`. | 🔴 **Keep Fork** | Bắt buộc giữ nguyên `ControlButton` bản fork (hiển thị nhãn chữ rõ ràng dưới mỗi nút điều khiển Player). |

---

### 3.8. [DiscoverScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/DiscoverScreen.kt) — **4 hunks** (L50–56, L109–113, L123–127, L133–156)
- **So sánh kỹ thuật**:
  - Fork (`[CUSTOM-HOOK: M01-FastUI]`): dùng `AtomicInteger(0)` + `savedFocusedItemIndexForRestore` để tránh recompose `DiscoverScreen` mỗi khi di chuyển D-pad.
  - Upstream PR `#5300` (`bb647c8c0`): dùng `val discoverFocusedItemIndexState = rememberSaveable { mutableIntStateOf(0) }` (KHÔNG dùng `by`, nên **cũng không recompose `DiscoverScreen` khi ghi `.intValue`!**) và truyền `focusedItemIndexProvider = { discoverFocusedItemIndexState.intValue }`.
- **Quyết định — 🟢 ADOPT UPSTREAM (Thay thế code cũ của fork)**:
  - **Lý do upstream tốt hơn**:
    1. Đạt cùng hiệu quả 0-recomposition như `AtomicInteger`, **nhưng tự lưu qua process death / config change** (`rememberSaveable`).
    2. Cung cấp vị trí focus **trực tiếp thời gian thực** cho `DiscoverGrid` (giúp fast-scroll đọc đúng cột đang đứng thay vì đọc `savedFocusedItemIndexForRestore` cũ từ lần rời trang trước!).
    3. Đồng thời bỏ được dòng `savedFocusedItemIndexForRestore = currentFocusedIndexRef.get()` trong `onNavigateToDetail` (ngoài conflict — nhớ dọn sạch dòng này để không lỗi biên dịch!).

---

### 3.9. [SearchDiscoverSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchDiscoverSection.kt) — **1 hunk lớn** (L154–L287)
- **Xung đột**: Fork bọc tiêu đề + 3 dropdown lọc trong một sticky `Column` có nền gradient `Brush.verticalGradient` + `.zIndex(10f)`, bổ sung nút trái mở Sidebar (`openSidebar`) trên dropdown đầu, và truyền `filterFocusRequester` cho `DiscoverGrid`; trong khi upstream PR `#5300` đổi tham số `focusedItemIndex: Int` → `focusedItemIndexProvider: () -> Int` và dùng `.restoreGridFocus`.
- **Quyết định — 🔵 HYBRID**:
  - **Giữ trọn UX & layout của fork**: sticky header gradient `.zIndex(10f)`, `LaunchedEffect(Unit)` tự focus bộ lọc, phím trái `DPAD_LEFT` mở Sidebar trên dropdown Type, `cardModifier`, `filterFocusRequester`, và nhánh ủy quyền `if (FastUiConfig.useNativeLeanbackGrids) LeanbackDiscoverGrid(...)`.
  - **Nhận toàn bộ tối ưu PR `#5300` của upstream**: chữ ký `focusedItemIndexProvider: () -> Int` trên cả `DiscoverSection` lẫn `DiscoverGrid`, `.restoreGridFocus { itemFocusRequesters[focusedItemIndexProvider()] }`, và đọc `focusedItemIndexProvider()` khi bắt đầu fast-scroll.
  - **Cập nhật chéo bắt buộc**: Tại lời gọi `LeanbackDiscoverGrid(...)` trong `DiscoverGrid`, truyền `focusedItemIndex = focusedItemIndexProvider()` (hoặc nâng cấp `LeanbackDiscoverGrid` đọc từ lambda nếu cần — xem Mục 4.2 #1).

---

## 4. Rà soát 38 File Auto-Merge Có Chồng Lấn & 5 Điểm Tác Động Chéo Ngoài Conflict

### 4.1. Phân nhóm 38 file auto-merge (cả 2 nhánh cùng sửa, không có conflict marker)

| Nhóm | Danh sách file | Kết quả kiểm tra ngữ nghĩa |
| :--- | :--- | :--- |
| **Shell & Navigation (2)** | `MainActivity.kt`, `NuvioNavHost.kt` | • `MainActivity.kt`: PR `#5300` đổi `ModernSidebarScaffold` sang đọc animation trong `graphicsLayer` (`sidebarPresenceState`, `sidebarExpandProgressState`, `focusedDrawerIndexState`) — **không chạm `FastNativeSidebarScaffold`** và các bản sửa Back / focus recovery timeout (`356b123a5`).<br>• `NuvioNavHost.kt`: PR `#5343` đổi điều hướng từ Calendar sang `DetailEntryEpisodeFocus` — không đụng Live TV / CustomNavGraph. |
| **Home & Browse (5)** | `ContinueWatchingSection.kt`, `ClassicFocusGradientBackdrop.kt`, `ModernHomeContent.kt`, `ModernHomeModels.kt`, `CatalogSeeAllScreen.kt` | • `ModernHomeContent.kt` + `ModernHomeModels.kt`: PR `#5293` (giữ focus thẻ CW đẩy lên đầu) + PR `#5334` (`previewFinal` cho CollectionFolder) — kiểm tra `ModernHomeContent.kt` không chạm nhánh `FastModernHomeRowsList` & Back key fork.<br>• `CatalogSeeAllScreen.kt`: PR `#5300` đổi sang `restoreTargetIndex` chỉ quan sát khi `shouldRestoreFocus = true` — giữ nguyên hook fork.<br>• `ContinueWatchingSection.kt`, `ClassicFocusGradientBackdrop.kt`: thuần RTL alignment/mirroring. |
| **Details (9)** | `CastSection.kt`, `CollectionSection.kt`, `CommentsSection.kt`, `CompanyLogosSection.kt`, `EpisodeOptionsOverlay.kt`, `EpisodesSection.kt`, `MetaDetailsViewModel.kt`, `MoreLikeThisSection.kt`, `TrailerSection.kt` | • `Cast/Collection/MoreLikeThis/Trailer/CompanyLogos`: đổi `lastFocused*` sang `() -> String?` (PR `#5343`) + RTL text alignment.<br>• `EpisodesSection.kt`: PR `#5300` chuyển scrim sang `drawWithCache` (nhanh hơn, bỏ `Offscreen`) + PR `#5343` thêm `initialEpisodeScrollOffset` — **kiểm tra giữ trọn nhánh LeanbackNativeRow của fork**.<br>• `MetaDetailsViewModel.kt`: đổi `lastFocusedEpisodeIdBySeason` sang `mutableMapOf<Int, String>()` (xem Mục 4.2 #4!). |
| **Player & AutoSync (12)** | `EpisodesSidePanel.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerAutomaticSubtitleSync.kt`, `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerRuntimeControllerStyledSubtitles.kt`, `PlayerRuntimeControllerTracks.kt`, `PlayerSidecarSubtitles.kt`, `PlayerSubtitleUtils.kt`, `PlayerViewModel.kt`, `AutomaticSubtitleSync.kt`, `StreamScreen.kt` | • Toàn bộ fix libass external ASS (`#5302`), MDBList background stop scrobble (`#5353`), AutoSync weak-cut rejection (`#5345`), `remember` thumbnail request (`#5300`), StreamCard theme focus ring (`#5330`) auto-merge sạch.<br>• **Kiểm tra sau merge**: `PlayerRuntimeController.kt` giữ `@Volatile` mới + giữ `sidecarCuePrefixMaxEndUs`/`lastSidecarTtsCueSignature`; `PlayerRuntimeControllerAutomaticSubtitleSync.kt` giữ `passesTvSanityGuard()` + `skipTailProbe` + `markObservationComplete`; `PlayerRuntimeControllerInitialization.kt` giữ chuỗi audio TTS/Surround/FFmpeg + `drmNeedsExoPlayer`. |
| **Search, Calendar, Addon, Core, i18n, Tests (10)** | `SearchScreen.kt`, `AddonManagerScreen.kt`, `CalendarDayPanel.kt`, `CalendarMonthView.kt`, `EpisodeReleaseDateParser.kt`, `StreamRepositoryImpl.kt`, `values-vi/strings.xml`, `EpisodeReleaseDateParserTest.kt`, `StreamRepositoryPluginIsolationTest.kt`, `HomeProfileSwitchIsolationTest.kt` | • `EpisodeReleaseDateParser.kt`: nhận LRU `releaseInstantCache` của upstream + giữ đủ parser ngày Việt/non-ISO/epoch của fork (**chú ý kiểm tra thứ tự `parseNonIsoReleaseDate` nằm bên trong hàm đã có cache**).<br>• `values-vi/strings.xml`: thêm `library_added_to_status`, sửa 1 chuỗi tracking — giữ toàn bộ chuỗi fork.<br>• `StreamRepositoryImpl.kt`: chỉ thêm `scraper.logo` (`#5268`). |

### 4.2. 5 Điểm Tác Động Chéo Ngoài Conflict (BẮT BUỘC xử lý khi thực thi)

1. **[SearchDiscoverSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchDiscoverSection.kt) → [LeanbackDiscoverGrid.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/LeanbackDiscoverGrid.kt) & [DiscoverScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/DiscoverScreen.kt)**:
   - Khi `DiscoverGrid` đổi tham số `focusedItemIndex: Int` → `focusedItemIndexProvider: () -> Int`, dòng gọi `LeanbackDiscoverGrid(focusedItemIndex = focusedItemIndex, ...)` nằm ngoài conflict sẽ **lỗi biên dịch** nếu không đổi sang `focusedItemIndex = focusedItemIndexProvider()` (tốt hơn nữa: đọc `focusedItemIndexProvider()` trong `DiscoverGrid` khi `shouldRestoreFocusedItem` hoặc truyền luôn `focusedItemIndexProvider` vào `LeanbackDiscoverGrid` để tránh recompose `DiscoverGrid` khi focus đổi!).
   - Trong `DiscoverScreen.kt`, xóa dòng `savedFocusedItemIndexForRestore = currentFocusedIndexRef.get()` (nằm ở `onNavigateToDetail` ngoài conflict hunk) vì 2 biến đó đã được thay bằng `discoverFocusedItemIndexState`.
2. **[Phase3StoragePerfTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/local/Phase3StoragePerfTest.kt) ↔ [ProfileDataStoreFactoryStartupIoTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/local/ProfileDataStoreFactoryStartupIoTest.kt)**:
   - `Phase3StoragePerfTest.kt` gọi trực tiếp constructor `ShadowCopyDataStore(delegate, fileName, scope, shadowWriter, debounceMs, ioDispatcher)` của fork. Phải đồng bộ theo lựa chọn **1A hoặc 1B** để cả 2 bộ test đều biên dịch và xanh 100%.
3. **[PlayerScreenSubtitleHelpers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreenSubtitleHelpers.kt) ↔ [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt)**:
   - Upstream PR `#5300` đổi `skipClearancePx` từ `Float` (`by mutableFloatStateOf`) sang `FloatState` (`remember { mutableFloatStateOf(0f) }`). Nếu giữ `SubtitleLiftStateCoordinator` (khuyến nghị 2A), cần đổi tham số `skipClearancePx: Float` → `skipClearancePx: FloatState` (và đọc `skipClearancePx.floatValue` bên trong) + xóa `SubtitleLiftEffect` / `StyledSubtitleOverlayHost` trùng lặp trong `PlayerScreen.kt`.
   - Kiểm tra lời gọi `ExoPlayerSurface(...)` trong `PlayerScreen.kt`: truyền `hideVisualSubtitles = hideVisualSubtitles`, KHÔNG truyền trùng cả `libassOverlayHidden` lẫn `hideVisualSubtitles`.
4. **[MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt) ↔ [MetaDetailsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsViewModel.kt)**:
   - `MetaDetailsViewModel.kt` đổi `lastFocusedEpisodeIdBySeason` từ `mutableStateMapOf` sang `mutableMapOf` (non-snapshot!).
   - Hệ quả cần kiểm tra: trong `MetaDetailsScreen.kt`, `preferredEpisodeIdForSeason` / `seasonDownFocusIndex` đang tính trong composition; khi user cuộn ngang trên `EpisodesRow` (cập nhật `lastFocusedEpisodeIdBySeason[rowSeason]`), `MetaDetailsContent` **sẽ không recompose nữa** (rất tốt cho hiệu năng!). Tuy nhiên, khi user ấn lên SeasonTabs rồi ấn xuống lại EpisodesRow (`onSeasonTabsNavigateDown` tăng `episodesRowEntryFocusNonce`), phải đảm bảo `seasonDownFocusIndex` (hoặc provider tính index lúc `entryFocusNonce` tăng) đọc được giá trị mới nhất của `lastFocusedEpisodeIdBySeason[selectedSeason]`! Giải pháp sạch: tính `seasonDownFocusIndex` theo key `episodesRowEntryFocusNonce.intValue` hoặc truyền `resolveEntryFocusIndex: () -> Int` / `remember(episodesForSeason, preferredEpisodeIdForSeason, episodesRowEntryFocusNonce.intValue)`.
   - Đồng thời kiểm tra `scrollToEpisodeRow()` dùng đúng key `"episodes_row"` của fork thay vì `"episodes"` của upstream.
5. **[EpisodeReleaseDateParser.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/util/EpisodeReleaseDateParser.kt)**:
   - Xác minh sau auto-merge rằng `parseNonIsoReleaseDate(value)` của fork nằm **bên trong** chuỗi fallback trước khi ghi vào `releaseInstantCache[key]` trong `parseEpisodeReleaseInstant(...)`, để các ngày kiểu Việt Nam / `dd/MM/yyyy` cũng được hưởng lợi từ LRU cache mới của upstream!

---

## 5. Điểm cần bạn chốt trước khi thực thi (3 quyết định nhỏ)

> [!NOTE]
> 1. **`ProfileDataStoreFactory.kt` (`ShadowCopyDataStore` — PR `#5300` vs Fork debounce 2s)**:
>    - **1A (Khuyến nghị — Adopt Upstream hoàn toàn)**: Nhận trọn kiến trúc `syncShadowCopy` + `awaitShadowWrite()` + skip unchanged edit + retry on failure của upstream (giữ 100% các DataStore riêng của fork như `custom_surround_fork`, `torrserver_addon_config`, `custom_tts_settings`...), và cập nhật `Phase3StoragePerfTest.kt` khớp API mới. *(Ưu điểm: 0 diff thừa với upstream, pass 100% `ProfileDataStoreFactoryStartupIoTest`, không có rủi ro mất shadow copy khi app bị kill trong cửa sổ debounce 2s.)*
>    - **1B (Hybrid)**: Giữ toàn bộ `syncShadowCopy` + `awaitShadowWrite()` của upstream **kèm** debounce 2s cho các edit liên tiếp ở production (còn constructor 4 tham số mặc định `debounceMs = 0L` để pass cả 2 bộ test).
> 2. **Cô lập SubtitleLift & StyledSubtitle trong `PlayerScreen.kt` (PR `#5300` vs Fork `PlayerScreenSubtitleHelpers.kt`)**:
>    - **2A (Khuyến nghị — Hybrid giữ Helper tối ưu của Fork + nhận `FloatState` Upstream)**: Giữ `SubtitleLiftStateCoordinator` & `StyledSubtitleLayer` ở `PlayerScreenSubtitleHelpers.kt` (nhanh hơn upstream nhờ cache `Typeface` `measureSubtitleBlockPxCached` + early-return khi `cues.isEmpty`), nâng cấp nhận `skipClearancePx: FloatState` của upstream, và bỏ cặp hàm trùng `SubtitleLiftEffect` / `StyledSubtitleOverlayHost` trong `PlayerScreen.kt`.
>    - **2B (Adopt Upstream hoàn toàn)**: Dùng `SubtitleLiftEffect` + `StyledSubtitleOverlayHost` của upstream trong `PlayerScreen.kt` (vẫn bọc `if (!hideVisualSubtitles)` cho TTS) và dọn các hàm không dùng trong `PlayerScreenSubtitleHelpers.kt`.
> 3. **Phiên bản trong `app/build.gradle.kts`**:
>    - **3A (Khuyến nghị — Keep Fork hiện tại)**: Giữ `versionCode = 1246`, `versionName = "1.9.12"` trong commit merge (chỉ tăng khi build bản phát hành mới).
>    - **3B**: Tăng luôn lên `versionCode = 1247`, `versionName = "1.9.13"`.

---

## 6. Chuỗi phụ thuộc, Phân công bước thực thi & Kế hoạch Kiểm chứng

```text
Phase 1 [SYNC-01]: git merge --no-commit --no-ff upstream/dev (xác nhận đúng 9 file conflict)
   ├── Phase 2A [SYNC-02]: Build & Model (app/build.gradle.kts + CatalogDescriptorExtensions.kt)
   ├── Phase 2B [SYNC-03]: Storage Layer (ProfileDataStoreFactory.kt + Phase3StoragePerfTest.kt theo 1A/1B)
   ├── Phase 2C [SYNC-04]: Search & Library UI (DiscoverScreen.kt + SearchDiscoverSection.kt + LeanbackDiscoverGrid.kt + LibraryScreen.kt)
   ├── Phase 2D [SYNC-05]: Player & Subtitles (PlayerRuntimeControllerTrackSelection.kt + PlayerScreen.kt + PlayerScreenSubtitleHelpers.kt theo 2A/2B)
   ├── Phase 2E [SYNC-06]: Details & Focus (MetaDetailsScreen.kt + verify MetaDetailsViewModel.kt / EpisodesSection.kt)
   └── Phase 2F [SYNC-07]: Rà soát ngữ nghĩa 38 file auto-merge (MainActivity, ModernHomeContent, EpisodeReleaseDateParser, PlayerRuntimeController*, values-vi)
          └── Phase 3 [SYNC-08..11]: Build đa flavor → Unit Tests (Upstream mới + Fork) → Diff Budget Gate → Báo cáo chi tiết & Commit merge
```

### Bảng phân rã nhiệm vụ chi tiết (Task Distribution)

| Task ID | Nhóm phụ trách | Phạm vi file | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| **`SYNC-01`** | Git Orchestrator | Repo `tet1` | `git merge --no-commit --no-ff upstream/dev`, khớp chính xác 9 file conflict. |
| **`SYNC-02`** | Build & Domain | `app/build.gradle.kts`, `CatalogDescriptorExtensions.kt` | Giữ version fork (`1246`/`1.9.12`), giữ cả `M19-SearchFilter` lẫn `isHomeRequestEligible()`. |
| **`SYNC-03`** | Storage Specialist | `ProfileDataStoreFactory.kt`, `Phase3StoragePerfTest.kt` | Giữ custom DataStore names; hợp nhất `syncShadowCopy` + `awaitShadowWrite()` theo 1A/1B; xanh cả 2 bộ test storage. |
| **`SYNC-04`** | TV Browse UI | `DiscoverScreen.kt`, `SearchDiscoverSection.kt`, `LeanbackDiscoverGrid.kt`, `LibraryScreen.kt` | Nhận `focusedItemIndexProvider` + `restoreGridFocus` + `requestLibraryFocus`; giữ sticky header Discover, Leanback grid, left-edge Sidebar & Cloud sort. |
| **`SYNC-05`** | Player & Subtitle | `PlayerRuntimeControllerTrackSelection.kt`, `PlayerScreen.kt`, `PlayerScreenSubtitleHelpers.kt` | Giữ `lastSidecarTtsCueSignature = null`, `hideVisualSubtitles`, `ControlButton` label; nhận `resolveSubtitleTimingRefreshAction`, bỏ `setAssOverlayVisibility` (PR `#5348`), hợp nhất `skipClearancePx: FloatState` theo 2A/2B. |
| **`SYNC-06`** | Details Focus | `MetaDetailsScreen.kt`, `EpisodesSection.kt` | Giữ `LeanbackNativeRow` + `hasPendingEpisodeFocusLock` + `shouldBlockSecondarySectionRestore`; nhận `returnEpisodeRowPending`, `ModulateAlpha`, lambda `lastFocused*`, sửa `scrollToEpisodeRow()` dùng key `"episodes_row"`, đảm bảo `seasonDownFocusIndex` đọc mới nhất với non-snapshot `lastFocusedEpisodeIdBySeason`. |
| **`SYNC-07`** | Auto-Merge Auditor | 38 file auto-merge | Kiểm tra không mất hook fork ở `MainActivity.kt`, `ModernHomeContent.kt`, `EpisodeReleaseDateParser.kt`, `PlayerRuntimeController*.kt`, `values-vi/strings.xml`, và không còn conflict marker `<<<<<<<`/`=======`/`>>>>>>>`. |
| **`SYNC-08`** | Build Verifier | `:app` (Playstore + Full) | `./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain` và `./gradlew.bat :app:assembleFullDebug --console=plain` thành công *(KHÔNG build `FullRelease`)*. |
| **`SYNC-09`** | Test Runner | Unit tests (Mới + Cũ) | Chạy xanh toàn bộ 6 test mới của upstream + các test regression của fork (danh sách bên dưới). |
| **`SYNC-10`** | Quality Gate | `check-upstream-diff-budget.ps1` | `DIFF BUDGET GATE PASSED!` (không tăng non-VI strings, không xóa src, đúng giới hạn hotspot). |
| **`SYNC-11`** | Reporting & Commit | Git commit + Báo cáo cuối | Lập báo cáo chi tiết từng hạng mục **Adopt/Thay thế**, **Keep Fork**, **Hybrid**, và commit merge sạch trên `tet1` (`chore(merge): sync upstream/dev (2026-12-16..2026-12-20, 46 PRs)`). |

### Kế hoạch Kiểm chứng (Verification Plan)

1. **Biên dịch đa flavor** *(KHÔNG chạy `FullRelease`)*:
   ```powershell
   ./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain
   ./gradlew.bat :app:assembleFullDebug --console=plain
   ```
2. **Unit Tests mục tiêu (bao phủ cả 6 test mới của upstream lẫn test fork)**:
   ```powershell
   ./gradlew.bat :app:testFullDebugUnitTest `
     --tests "com.nuvio.tv.data.local.ProfileDataStoreFactoryStartupIoTest" `
     --tests "com.nuvio.tv.data.local.Phase3StoragePerfTest" `
     --tests "com.nuvio.tv.ui.screens.detail.SeasonEpisodeFocusTest" `
     --tests "com.nuvio.tv.ui.screens.home.HomeCatalogVisibilityTest" `
     --tests "com.nuvio.tv.ui.screens.home.HomeProfileSwitchIsolationTest" `
     --tests "com.nuvio.tv.ui.screens.library.LibraryFocusTest" `
     --tests "com.nuvio.tv.ui.screens.player.LibassExternalSubtitleTest" `
     --tests "com.nuvio.tv.ui.screens.player.PlayerSubtitleVisibilityPolicyTest" `
     --tests "com.nuvio.tv.ui.screens.player.autosync.*" `
     --tests "com.nuvio.tv.core.util.EpisodeReleaseDateParserTest" `
     --tests "com.nuvio.tv.core.usenet.UsenetEngineMemoryTest" `
     --tests "com.nuvio.tv.data.repository.StreamRepositoryPluginIsolationTest" `
     --console=plain
   ```
3. **Diff Budget Gate**:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1
   ```
4. **Kiểm tra thủ công trên Android TV sau khi cài APK debug**:
   - **Details & Return-from-Player**: Xem 1 tập phim → bấm Back về Details → xác nhận mở thẳng hàng tập đúng tập vừa xem, không chớp màn Hero; bấm Lên SeasonTabs rồi bấm Xuống lại EpisodesRow → xác nhận rơi đúng tập vừa focus gần nhất; cuộn ngang tập/Cast/MoreLikeThis mượt không giật.
   - **Player + Libass + TTS**: Mở phim có phụ đề ASS ngoài → kích hoạt PostPlay rồi thoát lại video → phụ đề libass tự hiện lại bình thường; bật chế độ **TTS ẩn phụ đề** rồi tắt → phụ đề Exo/libass/Styled/MPV ẩn và hiện lại chính xác; chỉnh delay phụ đề sidecar khi đang bật TTS 5.1 → đọc khớp thời gian mới; xác nhận các nút điều khiển Player vẫn hiển thị đủ nhãn chữ.
   - **Discover & Library**: Vào Discover (Leanback grid) → mở 1 phim rồi Back → khôi phục đúng vị trí poster; bấm Trái ở bộ lọc đầu → mở Sidebar; vào Library → đổi bộ lọc/sort, bấm Trái cột đầu → mở Sidebar, mở CloudFilePicker kiểm tra sắp xếp file.
   - **Home, Live TV, TorrServer & Profile Sync**: Kiểm tra Continue Watching giữ focus sau autoplay, Back trên Home về đầu hàng / mở Sidebar, Live TV deep link, TorrServer playback & Stats HUD, và chuyển profile không mất cấu hình riêng của fork.

---

## 7. Cảnh báo rủi ro & Biện pháp phòng ngừa

> [!WARNING]
> 1. **Key `"episodes_row"` vs `"episodes"` trong `MetaDetailsScreen.kt`**: Hàm mới `scrollToEpisodeRow()` của upstream tìm `it.key == "episodes"`, trong khi fork đặt `item(key = "episodes_row")`. Nếu merge máy móc, thao tác cuộn căn hàng tập khi vào từ Calendar/Player sẽ im lặng không cuộn đúng offset.
> 2. **`lastFocusedEpisodeIdBySeason` chuyển sang non-snapshot `mutableMapOf` trong `MetaDetailsViewModel.kt`**: Phải đảm bảo `seasonDownFocusIndex` / `onSeasonTabsNavigateDown` của `LeanbackNativeRow` đọc giá trị mới nhất khi user ấn Xuống từ SeasonTabs, tránh bị đóng băng ở tập cũ do `MetaDetailsContent` không còn recompose khi cuộn ngang tập.
> 3. **Xóa `setAssOverlayVisibility(View.GONE)` ở `PlayerScreen.kt` (PR `#5348`)**: Không được khôi phục lại hàm này; mọi trạng thái ẩn libass (cả TTS lẫn PostPlay) phải đi duy nhất qua `hideVisualSubtitles` → `PlayerSubtitleVisibilityPolicy.shouldEnableLibassOverlay` → `syncLibassOverlay`.
> 4. **Đồng bộ `LeanbackDiscoverGrid` & `DiscoverScreen` (`focusedItemIndexProvider`)**: Phải cập nhật cả `LeanbackDiscoverGrid` call site trong `SearchDiscoverSection.kt` lẫn xóa `savedFocusedItemIndexForRestore` trong `DiscoverScreen.kt` để tránh lỗi biên dịch.
> 5. **Tương thích `ShadowCopyDataStore` giữa 2 bộ test Storage**: Cần chốt rõ phương án **1A hoặc 1B** ở Mục 5 để cả `ProfileDataStoreFactoryStartupIoTest` (upstream) lẫn `Phase3StoragePerfTest` (fork) cùng pass.

> [!IMPORTANT]
> Trong quá trình `/plan`, **chưa có bất kỳ thay đổi mã nguồn nào hay thao tác `git merge` nào** được thực hiện (chỉ chạy `git fetch` để đồng bộ ref mới nhất và `git merge-tree` mô phỏng read-only). Chờ bạn xác nhận 3 lựa chọn ở Mục 5 (hoặc phê duyệt bộ khuyến nghị **`1A / 2A / 3A`**) để tiến hành thực thi.
