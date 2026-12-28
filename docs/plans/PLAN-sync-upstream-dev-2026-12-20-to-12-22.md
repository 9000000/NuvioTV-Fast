# PLAN: Đồng bộ `upstream/dev` (20/12/2026 → 22/12/2026) sang nhánh `tet1`

> **Ngày lập kế hoạch**: 2026-12-22  
> **Nhánh hiện tại**: `tet1` (`2da24531a` — *fix(home): restore v1.9.7 Continue Watching landscape posters and remove card logos*, đang ahead `origin/tet1` 5 commits)  
> **Trạng thái working tree hiện tại (chưa sạch)**:
> - Modified (chưa commit): `app/build.gradle.kts` (`versionCode: 1250 → 1251`, `versionName: "1.9.16" → "1.9.17"`).
> - Untracked: `ERRORS.md`, `PLAN-continue-watching-poster-1-9-7.md`.
> **Nhánh đích đồng bộ**: `upstream/dev` = `origin/dev` (`d2c20ea60f65d9683c3c6df7118f036424543005`, đã `git fetch` đồng bộ 2 remote — diff giữa `upstream/dev` và `origin/dev` hoàn toàn rỗng)  
> **Mốc thời gian commit**: sau `7a344a8fb` (`2026-12-20 22:29:36 +0530`, mốc cuối của lần đồng bộ trước) → `d2c20ea60` (`2026-12-22 13:35:05 +0530`, tức **`15:05 ngày 22/12/2026 +0700`**)  
> **Merge-base**: `7a344a8fba3ab136e3afb1d7795bf1bfbf189de7`  
> **Quy mô thay đổi**: **21 first-parent entries** (**16 PR merges + 5 direct commits**), tổng **41 commits**, **63 files changed**, **`+4,295 / -723` dòng** *(hơn 2,580 dòng thêm đến từ bản dịch tiếng Slovenia `values-sl/`)*  
> **Kết quả mô phỏng read-only `git merge-tree --write-tree --name-only HEAD upstream/dev`** (tree `96fb3219667f9b81d21ba7ef768ce6951c5df371`):
> - **2 file xung đột nội dung** (tổng cộng **4 conflict hunks**): `EpisodesSection.kt` (3 hunks) và `MetaDetailsScreen.kt` (1 hunk).
> - **15 file auto-merge có chồng lấn** (cả 2 nhánh cùng sửa, không có conflict marker — đã kiểm toán trực tiếp output merge-tree).
> - **1 lỗi biên dịch ngầm nghiêm trọng trong file auto-merge (`NuvioNavHost.kt`)** + **3 điểm tác động chéo quan trọng** đã được phát hiện trước khi thực thi.
> - **Baseline Diff Budget hiện tại**: `PASSED` (`app/build.gradle.kts` `6/10`, `PlayerSettingsDataStore.kt` `32/40`, non-VI locale `0/0`, deleted src `0/0`, `ModernHomeRows*.kt` `0/0`).

---

## 1. Mục tiêu

1. Hợp nhất đầy đủ toàn bộ **16 PRs + 5 direct commits** mới nhất từ `upstream/dev` (`7a344a8fb` → `d2c20ea60`) sang nhánh `tet1` bằng `git merge --no-commit --no-ff upstream/dev` (giữ nguyên lịch sử merge, không rebase/reset/push).
2. Giải quyết sạch **2 file xung đột (4 hunks)** và **4 điểm tác động chéo ngoài conflict** theo nguyên tắc:
   - **Giữ nguyên 100% các tùy chỉnh riêng của fork**:
     - Toàn bộ tùy chỉnh mới ngày 22/12 trên `tet1`: Continue Watching `landscapePoster` (`2da24531a`), Skia Gaussian focus glow & `PosterBorderStyle` (`6bba77a45`, `691081c1e`, `0e4c877fd`), hero backdrop settle delay & `ClassicFocusGradientBackdrop` (`869772cd8`, `16ec79e2d`, `899e473ff`), tối ưu RAM/cold-start cho TV Box 2GB (`ebb685a14`, `1add1d62b`, `c4928df5f` gồm `NetworkModule` Dispatcher `32/12`, `AudioSyncFallback` trì hoãn `prepareRecognizer()` đến `takeOver()`, `Skeletons` dùng `SolidColor`), `CalendarMonthView` & `UpdateBannerHost` (`79af78db5`).
     - Các custom hooks nền tảng: `[CUSTOM-HOOK: M12-Leanback]` (`onNavigateUp`/`onNavigateDown` trên `SeasonTabs`, `LeanbackFolderDetailScreen`, `LeanbackNativeRow`), `[CUSTOM-HOOK: M17-Animations]` (`!NuvioMotion.animationsEnabled` & `durations.fast`), `[CUSTOM-HOOK: M13-CustomNavGraph]`, `[CUSTOM-HOOK: M17-CustomUiPrefs]` (`modernSingleRowEnabled`), `[CUSTOM-HOOK: M02-Surround]` (`lastSwitchRequestedAtElapsed`, Surround/TTS/FFmpeg pipeline), `ArcDns` / `IPv4FirstDns`, `versionCode`/`versionName` fork.
   - **Thay thế / nâng cấp bằng code upstream tốt hơn (kèm báo cáo chi tiết)**:
     - **Kiến trúc focus của `SeasonTabs`** (`EpisodesSection.kt` + `MetaDetailsScreen.kt` — PR `#5404` + commit `6fc8a2ff3`): thay cơ chế `lastFocusedSeason` + `.focusRestorer` + gắn `selectedTabFocusRequester` lên `LazyRow` bằng `.focusProperties { onEnter = ... }` + gắn `selectedTabFocusRequester` trực tiếp lên `SeasonTab` đang chọn + khóa `pendingSeason` khi `!isFocusEnabled` — chấm dứt lỗi nhảy sai season khi bấm Lên từ hàng tập và lỗi đổi season ngoài ý muốn lúc màn hình chưa cho phép focus.
     - **Chống chớp màn hình khi mở/thoát Details & Folder** (`0512fdd9a`, `2b72db229`): bỏ `BackdropLoadingScrim` trong `Skeletons.kt`, dùng chung `rememberLeftGradientBitmap` + `drawLeftGradient` từ trạng thái loading sang nội dung thật, và giữ nguyên nền màn hình trước (`coversPreviousScreen`) trong `NuvioNavHost.kt`.
3. Kiểm chứng biên dịch đa flavor (`compilePlaystoreDebugKotlin`, `assembleFullDebug`), chạy xanh toàn bộ unit tests mới/sửa của upstream cùng bộ test hồi quy của fork, và vượt qua `scripts/check-upstream-diff-budget.ps1`.

---

## 2. Tổng hợp 16 PRs + 5 Direct Commits từ `upstream/dev` & Phân loại Quyết định

### A. Nhóm Details, Collections & TV Focus / Transition

| PR / Commit | Ngày (+01/+07) | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5404`** `877da97ac` + direct **`6fc8a2ff3`** | 21–22/12 | **Details SeasonTabs focus (`EpisodesSection.kt`, `MetaDetailsScreen.kt`)**:<br>1. `#5404` (`d93c1593d`): bỏ qua `onTabFocused` khi `!isFocusEnabled`, reset `pendingSeason = null`, chặn focus `SeasonTabs` khi `awaitingEntryEpisodeFocus \|\| returnEpisodeRowPending`.<br>2. `6fc8a2ff3`: bỏ `lastAppliedSeason`/`lastFocusedSeason`/`restorerRequester`/`.focusRestorer`, đổi sang `.focusProperties { onEnter = { if (pendingSeason != null) cancelFocusChange() else selectedTabFocusRequester.requestFocus() } }` để bấm Lên từ tập luôn rơi đúng tab season đang chọn. | 🔵 **HYBRID / THAY THẾ CÓ CHỌN LỌC** *(Nguồn 2 file conflict)* | **Code upstream giải quyết triệt để hơn cơ chế `lastFocusedSeason` cũ của fork**: nhận trọn `.focusProperties { onEnter }` + guard `currentFocusEnabled` + điều kiện `!awaitingEntryEpisodeFocus && !returnEpisodeRowPending`, **đồng thời giữ nguyên** `onNavigateUp`/`onNavigateDown` + `handleSeasonTabDpadUpKey`/`DownKey` + `hasPendingEpisodeFocusLock` của fork *(chi tiết ở Mục 3 & Quyết định #1)*. |
| Direct **`0512fdd9a`** & **`2b72db229`** | 22/12 | **Chống chớp màn hình Details & Collection Folder**:<br>• `0512fdd9a`: tách `rememberLeftGradientBitmap`/`drawLeftGradient` dùng chung cho loading backdrop trong `MetaDetailsScreen.kt`, xóa `BackdropLoadingScrim` trong `Skeletons.kt`, thêm `coversPreviousScreen("detail/")` trong `NuvioNavHost.kt`.<br>• `2b72db229`: mở rộng `coversPreviousScreen("folder_detail/")`, vẽ nền đặc `drawRect(backgroundColor)` khi sẵn sàng và trì hoãn `FolderLoadingIndicator()` 500ms trong `FolderDetailScreen.kt`. | 🔵 **HYBRID + SỬA LỖI AUTO-MERGE** *(Tác động `NuvioNavHost.kt`, `LeanbackFolderDetailScreen.kt`)* | **UX mượt hơn rõ rệt**, không đụng `SolidColor` shimmer của fork trong `Skeletons.kt`. **Bắt buộc sửa lỗi auto-merge ở `NuvioNavHost.kt`** (biến `to`/`from` bị đặt sai scope gây lỗi biên dịch!) và cân nhắc đồng bộ sang `LeanbackFolderDetailScreen.kt` *(Quyết định #2)*. |
| **`#5399`** `b6aadc071` | 21/12 | **fix(details)**: cho tập Next Up mới hơn thắng tập in-progress cũ hơn trên Details (đồng nhất hành vi với Continue Watching) trong `MetaDetailsViewModel.kt`, `NextToWatchProgress.kt`, `HomeViewModelContinueWatching.kt`, `NextToWatchProgressTest.kt`. | 🟢 **Adopt Upstream** *(auto-merge)* | Sửa lệch giữa thẻ Continue Watching và nút Play ở Details, không đụng custom hooks. |
| **`#5374`** `88279a670` | 21/12 | **fix(collections)**: phát được addon trailer stream trong Collection Folder theo Modern Home (`FolderDetailViewModel.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch, giữ nguyên `customUiPreferencesDataStore` & `modernSingleRowEnabled` của fork. |
| **`#5400`** `ea8c3e3c5` + direct **`fdfcc3e23`** | 21–22/12 | **fix(library)**: điều hướng D-pad trong hộp thoại chọn danh sách `PosterListPickerDialog.kt` (Xuống từ item cuối → Save, Trái → nguồn đang chọn, Lên từ Save → đúng cột trước đó, chống cắt item đầu/cuối). | 🟢 **Adopt Upstream** *(0 fork diff)* | Cải thiện thuần túy D-pad TV, không có tùy chỉnh fork ở file này. |

### B. Nhóm Continue Watching, Home & Trakt

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5391`** `ca19613ee` | 22/12 | **fix(cw)**: tôn trọng chính xác giờ phát sóng (airtime) của tập Next Up khi tắt hiển thị tập chưa chiếu (`HomeViewModel.kt`, `HomeViewModelContinueWatching.kt`, `ContinueWatchingReleaseRefresh.kt`, `RewatchRunEpisodeSelection.kt` + 3 file test). Đổi `cwNoNextUpSeeds` từ `ConcurrentHashMap` sang `MutableStateFlow<Map<String, Long>>` và bổ sung lọc `showUnaired` trên snapshot cache. | 🟢 **Adopt Upstream** *(auto-merge)* | Đã kiểm chứng toàn bộ 5 vị trí `landscapePoster` (từ commit `2da24531a` hôm nay) trên `HomeViewModelContinueWatching.kt` và mock `modernSingleRowEnabled` trong `HomeProfileSwitchIsolationTest.kt` đều **auto-merge an toàn 100%, không mất dòng nào**. |
| Direct **`9334ffaab`** | 22/12 | **fix(home)**: giữ khoảng trống tiêu đề/phụ đề cho poster đang loading trong `ModernHomeRows.kt` (`reservesLabelSpace = item.imageUrl.isPlaceholder()`) để hàng không bị nhảy chiều cao khi ảnh tải xong. | 🟢 **Adopt Upstream** *(0 fork diff)* | Giữ nguyên diff budget `ModernHomeRows.kt: 0/0`. |
| **`#5371`** `b16ebfb9d` | 21/12 | **fix(trakt)**: tôn trọng header `Retry-After` khi gọi `last_activities` để tránh lặp 429 (`TraktAuthService.kt`, `TraktSyncRemote.kt`, `TraktSyncRepository.kt` + 2 file test). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch, không chạm custom hooks auth/sync của fork. |

### C. Nhóm Player, AFR (Auto Frame Rate), AudioSync & Launch Surface

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5378`** `74383b417` | 21/12 | **AFR interlaced field rate**: phát hiện video interlaced (từ đầu MKV & MediaFormat/Format track) để chuyển màn hình sang tần số field (50/60 Hz thay vì 25/30 Hz, tránh rớt nửa số khung hình). Thêm `VideoInterlace.kt`, `VideoInterlaceTest.kt`; sửa `FrameRateUtils.kt`, `MatroskaAfrProbe.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerAfrPreflight.kt`, `PlayerRuntimeControllerTracks.kt`. | 🟢 **Adopt Upstream** *(auto-merge)* | Giữ nguyên `lastSwitchRequestedAtElapsed` (`[CUSTOM-HOOK: M02-Surround]`) trong `FrameRateUtils.kt` và toàn bộ hook player của fork. |
| **`#5398`** `e9b3c51ed` | 21/12 | **fix(player)**: truyền frame rate khai báo của MKV (`DefaultDuration`) xuống MediaCodec trong `MatroskaExtractor.java`. | 🟢 **Adopt Upstream** *(0 fork diff)* | Sửa tốc độ khung hình chuẩn cho MediaCodec trên các file MKV. |
| **`#5358`** `7fda6c835` | 22/12 | **fix(player)**: dùng decoder Amlogic VC-1 (`OMX.amlogic.vc1.decoder.awesome` / `c2.amlogic.vc1.decoder`) trên Xiaomi TV Box S (2nd Gen). Thêm `AmlogicVc1Fallback.kt`, `AmlogicVc1FallbackTest.kt`, nối `.withAmlogicVc1Fallback(Build.DEVICE)` vào `codecSelector` trong `PlayerRuntimeControllerInitialization.kt`. | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch đúng sau `createDolbyVisionFallbackCodecSelector(...)`, hoàn toàn tách biệt với block `[CUSTOM-HOOK: surround-tts]` phía dưới. |
| **`#5373`** `4defafb86` | 21/12 | **fix(audiosync)**: giữ sync đã lưu xuyên qua các lần đổi URL stream (debrid rotation) nhờ `stablePersistenceKey(videoId, filename, sourceUrl)`, hỗ trợ wide-shift resume & multi-cut ASR, giảm `UNMATCHED_REPORT_MS` từ 5 phút → 90 giây (`AudioSyncFallback.kt`, `AudioSubtitleSyncController.kt`, `AsrSyncEngine.kt`, `WordAnchorMatcher.kt`, `AsrMatchingTest.kt`). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch, giữ nguyên tối ưu của fork (`ebb685a14`: trì hoãn `controller.prepareRecognizer()` đến tận `takeOver()` để không tốn RAM/CPU trên TV Box 2GB). |
| **`#5397`** `3750c50bf` | 21/12 | **fix(player)**: nhận diện chương Opening/Ending có đánh số kèm tên bài hát và end credits dài hơn (`ChapterSkipIntervals.kt` + test). | 🟢 **Adopt Upstream** *(0 fork diff)* | Tăng độ chính xác nút Skip Intro/Outro. |
| **`#5407`** `9b654aa58` | 22/12 | **fix(player)**: hiển thị thẻ Next Episode sau đoạn credits đuôi ngắn (`PlayerNextEpisodeRules.kt` + test). | 🟢 **Adopt Upstream** *(0 fork diff)* | Sửa lỗi không hiện thẻ tập tiếp theo ở các tập có outro ngắn. |
| **`#5405`** `2331864d6` | 22/12 | **fix(tv)**: giải phóng launch splash surface trước khi hệ thống ngắt kết nối (`LaunchAnimation.kt`, `LaunchAnimationGpu.kt`, `LaunchAnimationPlayer.kt` + `LaunchAnimationGpuTest.kt`). | 🟢 **Adopt Upstream** *(0 fork diff)* | Giảm lỗi log/crash SurfaceTexture khi khởi động app trên Android TV. |

### D. Nhóm Mạng (User-Agent) & Bản địa hóa (i18n)

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5408`** `d2c20ea60` | 22/12 | **chore**: đổi chuỗi `User-Agent` từ `Nuvio/<ver>` sang `NuvioTV/<ver>` trên `NetworkModule.kt`, `UsenetSettings.kt`, `PluginManager.kt`, `PluginRuntime.kt`, `ExternalExtensionLoader.kt`, `ExternalRepoParser.kt`, `NewznabClientTest.kt`. | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch vào `NetworkModule.kt` mà vẫn giữ nguyên `Dispatcher(maxRequests=32, maxRequestsPerHost=12)`, `IPv4FirstDns`, `ArcDns.onChange`, và `DEBUG`-only `HttpLoggingInterceptor` của fork. Riêng file custom `XtreamPortalService.kt` giữ nguyên `"Nuvio/1.0"` để tránh ảnh hưởng tương thích IPTV portal. |
| **`#5385`** `ae87a8d1f` & **`#5396`** `0b5b06742` | 21/12 | Cập nhật bản dịch tiếng Slovenia (`values-sl/*`, thêm 6 file XML mới) và chỉnh dấu câu cuối tiếng Pháp (`values-fr/strings.xml`). | 🟢 **Adopt Upstream** *(0 fork diff)* | Không đụng `values-vi`, giữ diff budget non-VI ở `0/0`. |

---

## 3. Phân tích chi tiết 2 File Xung đột (4 Hunks) & Báo cáo Thay thế / Giữ nguyên

### 3.1. [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt) — **3 conflict hunks** + **Tác động biên dịch/focus với `MetaDetailsScreen.kt`**

- **Tóm tắt xung đột**:
  - **Hunk #1** (`SeasonTabs` state): Fork giữ `lastAppliedSeason` & `lastFocusedSeason`; Upstream (`6fc8a2ff3`) **xóa bỏ** cả 2 biến này.
  - **Hunk #2** (`restorerRequester`): Fork tính `restorerRequester` từ `lastFocusedSeason`/`seasonFocusRequesters`; Upstream **xóa bỏ** `restorerRequester` vì chuyển sang `.focusProperties { onEnter = { if (pendingSeason != null) cancelFocusChange() else selectedTabFocusRequester.requestFocus() } }`.
  - **Hunk #3** (`items(sortedSeasons)`): Fork dùng `remember(season) { resolveSeasonTabFocusRequester(season, seasonFocusRequesters) }`; Upstream dùng `if (isSelected) selectedTabFocusRequester else remember(season) { FocusRequester() }`.
- **Phân tích lỗi ngầm cực kỳ quan trọng nếu merge máy móc**:
  1. **Lỗi biên dịch kiểu nullable**: Chữ ký `SeasonTabs` của fork khai báo `selectedTabFocusRequester: FocusRequester? = null` (nullable!), trong khi đoạn `.focusProperties { onEnter = ... }` của upstream gọi thẳng `selectedTabFocusRequester.requestFocus()` → **lỗi biên dịch** nếu không dùng biến non-null hoặc safe-call.
  2. **Nguy cơ vòng lặp / tranh chấp `FocusRequester`**: Ở dòng 283 (ngoài conflict hunk), bản fork hiện vẫn có `.then(if (selectedTabFocusRequester != null) Modifier.focusRequester(selectedTabFocusRequester) else Modifier)` gắn **lên chính `LazyRow`**! Nếu giữ dòng này đồng thời gắn `selectedTabFocusRequester` lên `SeasonTab` (hoặc gọi `selectedTabFocusRequester.requestFocus()` trong `onEnter` của chính `LazyRow`), `FocusRequester` bị gắn trùng 2 node hoặc tự gọi đệ quy vào container thay vì tab đang chọn!
  3. **Nguy cơ `FocusRequester` cũ bị detach trong `MetaDetailsScreen.kt`**: Hiện `MetaDetailsScreen.kt` có 8 vị trí đọc `seasonFocusRequesters[selectedSeason] ?: selectedSeasonFocusRequester`. Nếu `SeasonTab` đang chọn gắn `selectedTabFocusRequester` còn các tab chưa chọn mới ghi vào `seasonFocusRequesters`, thì khi user chuyển từ Season 1 sang Season 2, `seasonFocusRequesters[2]` vẫn giữ `FocusRequester` cũ (đã bị detach khỏi `SeasonTab(2)`) → `requestFocus()` từ Hero/EpisodesRow sẽ gọi vào requester chết!
- **Báo cáo so sánh & Quyết định — 🔵 HYBRID / THAY THẾ PHẦN FOCUS `SeasonTabs` BẰNG CODE UPSTREAM TỐT HƠN** *(xác nhận ở Quyết định #1)*:
  - **Phương án 1A (Khuyến nghị — Chuẩn hóa hoàn toàn theo Upstream + Giữ Custom Hooks D-pad của Fork)**:
    1. Trong `EpisodesSection.kt`:
       - Nhận 100% logic focus mới của upstream (`#5404` + `6fc8a2ff3`): xóa `lastAppliedSeason`, `lastFocusedSeason`, `restorerRequester`, xóa dòng `.then(if (selectedTabFocusRequester != null) Modifier.focusRequester(selectedTabFocusRequester) else Modifier)` trên `LazyRow`, dùng `.focusProperties { onEnter = { if (pendingSeason != null) cancelFocusChange() else targetSelectedRequester.requestFocus() } }`, và giữ `currentFocusEnabled` guard + `LaunchedEffect(isFocusEnabled)`.
       - Gắn `val targetSelectedRequester = selectedTabFocusRequester ?: remember { FocusRequester() }`, và trong `items(sortedSeasons)`: `val seasonFocusRequester = if (isSelected) targetSelectedRequester else remember(season) { FocusRequester() }`.
       - **Giữ nguyên 100% custom hooks của fork**: `onNavigateUp`, `onNavigateDown`, `handleSeasonTabDpadUpKey`, `handleSeasonTabDpadDownKey`, `EPISODE_RESTORE_FALLBACK_MS = 650L`, `animationsEnabled` trong `seasonBringIntoViewSpec`, và toàn bộ phần `EpisodesRow` / `LeanbackNativeRow`.
       - Bỏ tham số thừa `seasonFocusRequesters` khỏi `SeasonTabs` và dọn `resolveSeasonTabFocusRequester` (đã xác nhận bằng `git grep`: không có test hay màn hình nào khác gọi 2 biểu tượng này).
    2. Trong `MetaDetailsScreen.kt`:
       - Thay 8 chỗ `seasonFocusRequesters[selectedSeason] ?: selectedSeasonFocusRequester` (và `seasonFocusRequesters[rowSeason] ?: selectedSeasonFocusRequester`) thành `selectedSeasonFocusRequester` trực tiếp và xóa `val seasonFocusRequesters = remember { mutableMapOf<Int, FocusRequester>() }` (vì `selectedSeasonFocusRequester` luôn gắn trực tiếp vào tab của `selectedSeason`, không bao giờ bị stale hay lệch mùa!).
  - **Phương án 1B (Giữ map `seasonFocusRequesters` như cũ + chỉ ghép guard `#5404`)**:
    - Giữ `seasonFocusRequesters` ở cả 2 file, bỏ `Modifier.focusRequester(selectedTabFocusRequester)` trên `LazyRow`, gắn `resolveSeasonTabFocusRequester(season, seasonFocusRequesters)` cho mỗi tab và gọi `resolveSeasonTabFocusRequester(selectedSeason, seasonFocusRequesters).requestFocus()` trong `onEnter`. *(Hoạt động đúng, nhưng giữ thêm ~25 dòng diff thừa so với upstream và sẽ tiếp tục gây conflict ở các đợt sync Details sau.)*

---

### 3.2. [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt) — **1 conflict hunk** (vùng gọi `SeasonTabs(...)`)

- **Nội dung xung đột**:
  - **Fork (`HEAD`)**:
    ```kotlin
    onNavigateUp = onSeasonTabsNavigateUp,
    onNavigateDown = onSeasonTabsNavigateDown,
    isFocusEnabled = (initialHeroFocusRequested || pendingRestoreType != null) && !hasPendingEpisodeFocusLock,
    ```
  - **Upstream (`#5404`)**:
    ```kotlin
    isFocusEnabled = pendingRestoreType != RestoreTarget.EPISODE &&
        !awaitingEntryEpisodeFocus && !returnEpisodeRowPending,
    ```
- **Phân tích kỹ thuật**:
  - `hasPendingEpisodeFocusLock` của fork được định nghĩa là `pendingRestoreType == RestoreTarget.EPISODE || hasUnresolvedEpisodeReturnRequest || pendingSeasonEdgeFocus != null`, tức là **chưa bao gồm** `awaitingEntryEpisodeFocus` và `returnEpisodeRowPending`!
- **Quyết định — 🔵 HYBRID (Gộp chặt cả 2 điều kiện + giữ callbacks của fork)**:
  ```kotlin
  onNavigateUp = onSeasonTabsNavigateUp,
  onNavigateDown = onSeasonTabsNavigateDown,
  isFocusEnabled = (initialHeroFocusRequested || pendingRestoreType != null) &&
      !hasPendingEpisodeFocusLock &&
      !awaitingEntryEpisodeFocus &&
      !returnEpisodeRowPending,
  ```
  *(Đồng thời giữ sạch toàn bộ phần auto-merge của commit `0512fdd9a`: `loadingGradientAlpha`, `rememberLeftGradientBitmap`, `drawLeftGradient`.)*

---

## 4. Kiểm toán 15 File Auto-Merge Có Chồng Lấn & 4 Điểm Tác Động Chéo Ngoài Conflict

### 4.1. Danh sách kiểm toán 15 file auto-merge (đã đọc trực tiếp output từ `git merge-tree`)

| # | File | Tùy chỉnh Fork có sẵn | Thay đổi Upstream | Trạng thái & Hành động |
| :-: | :--- | :--- | :--- | :--- |
| 1 | `NuvioNavHost.kt` | `[CUSTOM-HOOK: M17-Animations]` (`!NuvioMotion.animationsEnabled`, `durations.fast`), `[CUSTOM-HOOK: M13-CustomNavGraph]` | `0512fdd9a` + `2b72db229`: `coversPreviousScreen(route)` trong `exitTransition` & `popEnterTransition` | **⚠️ LỖI BIÊN DỊCH NGẦM** — phải sửa thủ công sau merge *(xem Mục 4.2 #1)*. |
| 2 | `FolderDetailScreen.kt` | `[CUSTOM-HOOK: M12-Leanback]` rẽ nhánh sang `LeanbackFolderDetailScreen` | `2b72db229`: vẽ nền đặc `drawRect(backgroundColor)` + `FolderLoadingIndicator()` trễ 500ms | Auto-merge sạch; cần cân nhắc đồng bộ sang `LeanbackFolderDetailScreen.kt` *(xem Mục 4.2 #3)*. |
| 3 | `FolderDetailViewModel.kt` | `customUiPreferencesDataStore`, `modernSingleRowEnabled` | `#5374`: `findItemById`, phát addon trailer URL/YT trong folder | ✅ Auto-merge sạch, không mất hook fork. |
| 4 | `Skeletons.kt` | `rememberShimmerBrush` dùng `SolidColor` nhẹ GPU | `0512fdd9a`: xóa `BackdropLoadingScrim` (đã chuyển sang `loadingLeftGradient` ở `MetaDetailsScreen`) | ✅ Auto-merge sạch, giữ nguyên `SolidColor` shimmer. |
| 5 | `MetaDetailsViewModel.kt` | Hook nhỏ trên state/progress | `#5399`: `nextUpFromFurthestEpisode = !isRewatchMode` | ✅ Auto-merge sạch. |
| 6 | `NetworkModule.kt` | `IPv4FirstDns`, `ArcDns.onChange`, `Dispatcher(32/12)`, `DEBUG`-only `HttpLoggingInterceptor` | `#5408`: `User-Agent` `Nuvio/$version` → `NuvioTV/$version` | ✅ Auto-merge sạch, giữ 100% tối ưu mạng fork. |
| 7 | `FrameRateUtils.kt` | `[CUSTOM-HOOK: M02-Surround]` `lastSwitchRequestedAtElapsed` | `#5378`: `interlaced`, `displayRateFor`, `isFrameRateNotFieldRate`, `localFileInterlaced`, `mediaFormatInterlaced` | ✅ Auto-merge sạch, giữ nguyên `lastSwitchRequestedAtElapsed`. |
| 8 | `TraktAuthService.kt` | Hook nhỏ auth/retry fork | `#5371`: overload `executeAuthorizedRequest(retryRateLimit: Boolean, ...)` | ✅ Auto-merge sạch. |
| 9 | `HomeViewModel.kt` | Các hook fork (`modernSingleRowEnabled`, `landscapePoster`...) | `#5391`: `cwNoNextUpSeeds` → `MutableStateFlow`, lọc `showUnaired` lúc restore snapshot | ✅ Auto-merge sạch, không chạm hook fork. |
| 10 | `HomeViewModelContinueWatching.kt` | Commit `2da24531a` (`landscapePoster` ở 5 chỗ: `buildNextUpItem`, `enrichInProgressItem`, `enrichNextUpItem`, `persistLocalContinueWatchingMetadata` x2) | `#5391` + `#5399`: `isNextUpEpisodeUnaired(released, clock)`, `isInProgressSupersededByNewerCompletion`, `cwNoNextUpSeeds` flow, `enrichNextUpItem` chọn đúng tập | ✅ Auto-merge sạch, đã kiểm tra đủ cả 5 chỗ `landscapePoster` còn nguyên vẹn. |
| 11 | `PlayerRuntimeController.kt` | Các trường TTS/Surround/TorrServer/MPV fork | `#5378`: thêm `internal var fieldRateSwitchJob: Job? = null` | ✅ Auto-merge sạch. |
| 12 | `PlayerRuntimeControllerInitialization.kt` | `[CUSTOM-HOOK: surround-tts]`, FFmpeg/IEC61937/DRM fork | `#5358`: `.withAmlogicVc1Fallback(Build.DEVICE)` nối ngay sau `createDolbyVisionFallbackCodecSelector(...)` | ✅ Auto-merge sạch, không chạm block surround/TTS. |
| 13 | `PlayerRuntimeControllerTracks.kt` | Hook nhỏ track selection fork | `#5378`: gọi `matchFieldRateForInterlacedTrack(format)` | ✅ Auto-merge sạch. |
| 14 | `AudioSyncFallback.kt` | `ebb685a14`: trì hoãn `controller.prepareRecognizer()` đến `takeOver()` | `#5373`: truyền `newPersistenceKey = stablePersistenceKey(...)`, hạ `UNMATCHED_REPORT_MS = 90_000L` | ✅ Auto-merge sạch, giữ trọn tối ưu RAM 2GB của fork. |
| 15 | `HomeProfileSwitchIsolationTest.kt` | Mock `modernSingleRowEnabled` cho `HomeViewModel` | `#5391`: thêm 2 test mới + tham số mặc định `showUnaired: Boolean = true` | ✅ Auto-merge sạch, tương thích constructor fork. |

### 4.2. 4 Điểm Tác Động Chéo & Lỗi Ngầm BẮT BUỘC xử lý khi thực thi

1. **🔴 [CRITICAL — Lỗi biên dịch ngầm] [NuvioNavHost.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/NuvioNavHost.kt) (L175–L218)**:
   - Do fork từng dời `val from = ...` và `val to = ...` vào trong nhánh `else` của `exitTransition` và `popEnterTransition`, khi git auto-merge nhánh `else if (isLeavingFramedHeroTrailer() || coversPreviousScreen(to))` và `else if (coversPreviousScreen(from))`, **biến `to` và `from` bị sử dụng trước khi khai báo → chắc chắn lỗi biên dịch!**
   - **Cách sửa chuẩn**:
     - Giữ guard đầu `if (!NuvioMotion.animationsEnabled) ExitTransition.None` / `EnterTransition.None`.
     - Trong nhánh `else`, khai báo `val from`, `val to`, `val isAutoPlayNav` **ngay đầu block**, kiểm tra `isStreamToPlayer && isAutoPlayNav` / `isPlayerToStream && isAutoPlayNav` trước, rồi mới tới `isLeavingFramedHeroTrailer() || coversPreviousScreen(to)` / `coversPreviousScreen(from)`.
     - Đổi thời lượng hold-alpha của `coversPreviousScreen` sang `NuvioMotion.tokens.durations.fast` (160ms) để **khớp đồng bộ** với `enterTransition`/`popExitTransition` (`durations.fast` của fork), tránh màn hình cũ bị giữ lại 240ms sau khi màn hình mới đã fade xong trong 160ms (riêng `isLeavingFramedHeroTrailer()` giữ `durations.medium` như cũ).
2. **🟠 [CRITICAL — Focus & Compile] [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt) ↔ [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt)**:
   - Bắt buộc xử lý đồng bộ theo **Phương án 1A** (hoặc 1B) ở Mục 3.1 để loại bỏ lỗi nullable `selectedTabFocusRequester.requestFocus()`, lỗi gắn trùng `FocusRequester` lên `LazyRow`, và lỗi `seasonFocusRequesters` trả về `FocusRequester` cũ đã detach sau khi đổi season.
3. **🟡 [UX Parity] [LeanbackFolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/LeanbackFolderDetailScreen.kt) ↔ `NuvioNavHost.kt` (`2b72db229`)**:
   - Vì `NuvioNavHost.kt` giờ áp dụng `coversPreviousScreen("folder_detail/")` cho cả chế độ Leanback, nhưng `FolderDetailScreen.kt` rẽ nhánh sang `LeanbackFolderDetailScreen` **trước** khi vẽ `Box.drawBehind { drawRect(backgroundColor) }`, nếu không bổ sung nền đặc + `FolderLoadingIndicator()` (trễ 500ms) vào `LeanbackFolderDetailScreen.kt`, người dùng bật `useNativeLeanbackGrids` có thể vẫn thấy chớp/xuyên nền lúc mở và đóng thư mục Collection *(xác nhận ở Quyết định #2)*.
4. **🟢 [Kiểm tra đồng nhất] Working tree chưa sạch (`app/build.gradle.kts`) & `XtreamPortalService.kt`**:
   - Upstream lần này **không sửa `app/build.gradle.kts`**, nên thay đổi chưa commit (`1250/1.9.16 → 1251/1.9.17`) sẽ không gây xung đột với `git merge`, nhưng cần quyết định có giữ nguyên thay đổi này riêng sau khi merge hay tách/stash trước khi merge để commit merge thật sạch *(xác nhận ở Quyết định #3)*.
   - `XtreamPortalService.kt` giữ nguyên `"User-Agent" to "Nuvio/1.0"` (không đổi theo PR `#5408` vì đây là module Live TV riêng của fork).

---

## 5. Điểm cần bạn chốt trước khi thực thi (3 quyết định ngắn)

> [!NOTE]
> 1. **Đồng bộ kiến trúc focus `SeasonTabs` (`EpisodesSection.kt` + `MetaDetailsScreen.kt` — PR `#5404` & `6fc8a2ff3`)**:
>    - **1A (Khuyến nghị — Chuẩn hóa theo Upstream + Giữ Custom Hooks D-pad Fork)**: Nhận trọn `.focusProperties { onEnter }` + gắn `selectedTabFocusRequester` trực tiếp lên `SeasonTab` đang chọn + bỏ `seasonFocusRequesters`/`lastFocusedSeason`/`restorerRequester` và đổi 8 chỗ ở `MetaDetailsScreen.kt` sang dùng thẳng `selectedSeasonFocusRequester`; vẫn giữ nguyên `onNavigateUp`/`onNavigateDown` và `hasPendingEpisodeFocusLock`. *(Sạch nhất, 0 nguy cơ stale FocusRequester, giảm diff conflict cho các đợt sync sau.)*
>    - **1B (Giữ map `seasonFocusRequesters` của Fork)**: Giữ nguyên map `seasonFocusRequesters` trên cả 2 file, chỉ gỡ `Modifier.focusRequester` khỏi `LazyRow` và nối `onEnter` + guard `isFocusEnabled`.
> 2. **Đồng bộ chống chớp màn hình Collection Folder (`2b72db229`) sang `LeanbackFolderDetailScreen.kt`**:
>    - **2A (Khuyến nghị — Có đồng bộ)**: Bổ sung nền đặc `drawRect(backgroundColor)` khi sẵn sàng + `FolderLoadingIndicator()` trễ 500ms vào `LeanbackFolderDetailScreen.kt` để chế độ Leanback cũng hết chớp hoàn toàn như chế độ Compose.
>    - **2B (Chỉ giữ nguyên trong `FolderDetailScreen.kt`)**: Không đụng `LeanbackFolderDetailScreen.kt`.
> 3. **Xử lý thay đổi chưa commit ở `app/build.gradle.kts` (`1.9.16 → 1.9.17`) trước khi chạy `git merge`**:
>    - **3A (Khuyến nghị — `git stash` tạm rồi `git stash pop` sau khi commit merge)**: Giúp commit merge thuần túy chỉ chứa nội dung sync `upstream/dev`, còn bump `1.9.17` vẫn giữ nguyên ở working tree để bạn build/commit riêng.
>    - **3B (Giữ nguyên / gộp chung vào lần làm việc hiện tại)**: Commit luôn bump `1.9.17` trước (hoặc gộp) khi merge.

---

## 6. Phân rã Thực thi (Surgical Task Distribution) & Kế hoạch Kiểm chứng

### Chuỗi phụ thuộc (Dependency Chain)

```text
Phase 0 [SYNC-01]: Chuẩn bị nhánh (stash/xử lý app/build.gradle.kts theo 3A/3B) → git merge --no-commit --no-ff upstream/dev
   ├── Phase 1A [SYNC-02]: Giải quyết 2 file conflict (EpisodesSection.kt + MetaDetailsScreen.kt theo 1A/1B)
   ├── Phase 1B [SYNC-03]: Sửa lỗi biên dịch ngầm ở NuvioNavHost.kt (hoist from/to + đồng bộ durations.fast)
   ├── Phase 1C [SYNC-04]: Đồng bộ zero-flicker vào LeanbackFolderDetailScreen.kt (nếu chọn 2A)
   └── Phase 1D [SYNC-05]: Kiểm tra lại 15 file auto-merge (đảm bảo 0 mất hook fork, 0 conflict marker)
          └── Phase 2 [SYNC-06..09]: Build đa flavor → Unit Tests (Upstream + Fork) → Diff Budget Gate → Báo cáo chi tiết & Commit merge
```

### Bảng phân rã nhiệm vụ chi tiết (Task Distribution)

| Task ID | Nhóm phụ trách | Phạm vi file | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| **`SYNC-01`** | Git Orchestrator | Repo `tet1` | Xử lý `app/build.gradle.kts` theo 3A/3B, chạy `git merge --no-commit --no-ff upstream/dev`, khớp chính xác 2 file conflict (`EpisodesSection.kt`, `MetaDetailsScreen.kt`). |
| **`SYNC-02`** | Details & Focus Specialist | `EpisodesSection.kt`, `MetaDetailsScreen.kt` | Giải quyết 4 conflict hunks theo 1A/1B: nhận `.focusProperties { onEnter }`, `currentFocusEnabled` guard, `!awaitingEntryEpisodeFocus && !returnEpisodeRowPending`, `rememberLeftGradientBitmap`/`drawLeftGradient`; giữ `onNavigateUp`/`onNavigateDown`, `hasPendingEpisodeFocusLock`, `LeanbackNativeRow`. |
| **`SYNC-03`** | Navigation Specialist | `NuvioNavHost.kt` | Khai báo `from`/`to`/`isAutoPlayNav` trước nhánh `coversPreviousScreen`, giữ thứ tự `isAutoPlayNav` ưu tiên cao hơn, giữ `[CUSTOM-HOOK: M17-Animations]` và đồng bộ `durations.fast` (160ms) cho `coversPreviousScreen`. |
| **`SYNC-04`** | Leanback UI Specialist | `LeanbackFolderDetailScreen.kt` | *(Nếu chọn 2A)* Thêm `drawRect(backgroundColor)` khi `isContentReady` và `FolderLoadingIndicator()` trễ 500ms khớp `FolderDetailScreen.kt`. |
| **`SYNC-05`** | Auto-Merge Auditor | 15 file auto-merge | Kiểm tra không mất hook fork ở `HomeViewModelContinueWatching.kt` (5 chỗ `landscapePoster`), `NetworkModule.kt` (`Dispatcher`, `ArcDns`), `AudioSyncFallback.kt` (deferred `prepareRecognizer`), `FrameRateUtils.kt` (`lastSwitchRequestedAtElapsed`), `PlayerRuntimeControllerInitialization.kt` (`surround-tts`), `Skeletons.kt` (`SolidColor`), và không còn marker `<<<<<<<`/`=======`/`>>>>>>>`. |
| **`SYNC-06`** | Build Verifier | `:app` (Playstore + Full) | `./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain` và `./gradlew.bat :app:assembleFullDebug --console=plain` biên dịch thành công *(KHÔNG build `FullRelease`)*. |
| **`SYNC-07`** | Test Runner | Unit tests (Upstream + Fork) | Chạy xanh toàn bộ 13 test mới/cập nhật của upstream + bộ test hồi quy của fork. |
| **`SYNC-08`** | Quality Gate | `check-upstream-diff-budget.ps1` | `DIFF BUDGET GATE PASSED!` (0 non-VI locale diff, 0 deleted src, `ModernHomeRows.kt` 0/0). |
| **`SYNC-09`** | Reporting & Commit | Git commit + Báo cáo cuối | Commit merge sạch trên `tet1` (`chore(merge): sync upstream/dev (2026-12-20..2026-12-22, 16 PRs)`), khôi phục stash `1.9.17` (nếu 3A), và xuất báo cáo chi tiết mọi mục **Adopt/Thay thế**, **Keep Fork**, **Hybrid**. |

### Kế hoạch Kiểm chứng (Verification Plan)

1. **Biên dịch đa flavor** *(KHÔNG chạy `FullRelease`)*:
   ```powershell
   ./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain
   ./gradlew.bat :app:assembleFullDebug --console=plain
   ```
2. **Unit Tests mục tiêu (bao phủ đủ 3 test mới + 10 test cập nhật của upstream + test hồi quy fork)**:
   ```powershell
   ./gradlew.bat :app:testFullDebugUnitTest `
     --tests "com.nuvio.tv.core.player.VideoInterlaceTest" `
     --tests "com.nuvio.tv.core.usenet.NewznabClientTest" `
     --tests "com.nuvio.tv.data.trakt.TraktApiSyncRemoteTest" `
     --tests "com.nuvio.tv.data.trakt.TraktSyncRepositoryTest" `
     --tests "com.nuvio.tv.ui.components.LaunchAnimationGpuTest" `
     --tests "com.nuvio.tv.ui.screens.detail.NextToWatchProgressTest" `
     --tests "com.nuvio.tv.ui.screens.detail.RewatchRunEpisodeSelectionTest" `
     --tests "com.nuvio.tv.ui.screens.detail.SeasonEpisodeFocusTest" `
     --tests "com.nuvio.tv.ui.screens.home.HomeProfileSwitchIsolationTest" `
     --tests "com.nuvio.tv.ui.screens.home.NextUpEpisodeEligibilityTest" `
     --tests "com.nuvio.tv.ui.screens.home.ContinueWatchingAiringRulesTest" `
     --tests "com.nuvio.tv.ui.screens.home.ContinueWatchingExcludedSeasonsTest" `
     --tests "com.nuvio.tv.ui.screens.player.AmlogicVc1FallbackTest" `
     --tests "com.nuvio.tv.ui.screens.player.ChapterSkipIntervalsTest" `
     --tests "com.nuvio.tv.ui.screens.player.PlayerNextEpisodeRulesTest" `
     --tests "com.nuvio.tv.ui.screens.player.audiosync.AsrMatchingTest" `
     --console=plain
   ```
3. **Diff Budget Gate**:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1
   ```
4. **Kiểm tra thủ công trên Android TV sau khi cài APK debug**:
   - **Details & SeasonTabs**: Vào 1 phim bộ nhiều mùa → chuyển mùa → xuống hàng tập → bấm **Lên** xác nhận rơi đúng tab mùa đang chọn; mở tập từ Continue Watching/Calendar rồi bấm Back về Details xác nhận không chớp nền, không tự đổi mùa khi tabs chưa nhận focus; kiểm tra chuyển đổi vào/ra Details không chớp màn hình (cả khi bật và tắt animation).
   - **Collection Folder & Modern Home**: Mở và thoát một thư mục Collection (cả Leanback & Compose) xác nhận không chớp màn hình; xác nhận hàng đang loading trên Modern Home không nhảy chiều cao; kiểm tra Continue Watching vẫn hiển thị **poster ngang (`landscapePoster`) không logo** như bản sửa v1.9.7 (`2da24531a`).
   - **Player (AFR / VC-1 / AudioSync / Next Episode / Skip Chapter)**: Kiểm tra phát stream interlaced (chuyển 50/60Hz field rate), phát stream qua debrid đổi URL giữ lại offset AudioSync, kiểm tra thẻ Next Episode ở đoạn credits ngắn và nút Skip Opening/Ending có đánh số, xác nhận Surround/TTS vẫn hoạt động bình thường.
   - **Library Picker**: Mở Manage Lists trên poster → kiểm tra di chuyển Xuống tới Save, Trái sang danh sách nguồn, Lên từ Save quay đúng cột cũ.

---

## 7. Cảnh báo rủi ro & Biện pháp phòng ngừa

> [!WARNING]
> 1. **Lỗi biên dịch ngầm trong `NuvioNavHost.kt` (Auto-merge không có conflict marker)**: `git merge` tự gộp `coversPreviousScreen(to)` và `coversPreviousScreen(from)` lên trước dòng khai báo `val from` / `val to` trong nhánh `else`. **Bắt buộc sửa ngay sau khi chạy `git merge --no-commit`** và kiểm chứng đồng bộ `durations.fast`.
> 2. **Tranh chấp `FocusRequester` ở `SeasonTabs` (`EpisodesSection.kt` ↔ `MetaDetailsScreen.kt`)**: Nếu giữ đồng thời `Modifier.focusRequester(selectedTabFocusRequester)` trên `LazyRow` và `.focusProperties { onEnter = { selectedTabFocusRequester.requestFocus() } }`, vừa bị lỗi biên dịch nullable vừa gây vòng lặp/focus sai node. Cần áp dụng nhất quán theo **Phương án 1A** (hoặc 1B).
> 3. **Bảo toàn commit mới ngày 22/12 trên `tet1`**: Kiểm tra kỹ `HomeViewModelContinueWatching.kt` (5 vị trí `landscapePoster`), `AudioSyncFallback.kt` (trì hoãn `prepareRecognizer()`), `NetworkModule.kt` (`Dispatcher 32/12` + `ArcDns`) và `Skeletons.kt` (`SolidColor` shimmer) không bị ghi đè khi merge.
> 4. **Working tree đang có sửa `app/build.gradle.kts` (`1.9.16 → 1.9.17`)**: Cần chốt **3A** (`git stash`) hoặc **3B** trước khi chạy `git merge` để tránh gộp nhầm phiên bản chưa kiểm thử vào commit đồng bộ upstream.

> [!IMPORTANT]
> Trong giai đoạn `/plan`, **chưa có bất kỳ chỉnh sửa mã nguồn hay lệnh `git merge` nào** được thực hiện (chỉ chạy `git fetch` để lấy commit mới nhất đến `15:05 22/12/2026 +0700` và `git merge-tree` mô phỏng read-only). Chờ bạn xác nhận 3 lựa chọn ở Mục 5 (hoặc phê duyệt bộ khuyến nghị **`1A / 2A / 3A`**) để tiến hành thực thi.
