# PLAN: Đồng bộ `upstream/dev` (22/12/2026 → 26/12/2026) sang nhánh `tet1`

> **Ngày lập kế hoạch**: 2026-12-26  
> **Nhánh hiện tại**: `tet1` (`0df12a75c` — *feat: initialize modern TV navigation bar, blur panel, and baseline profile support*)  
> **Trạng thái working tree hiện tại (chưa sạch — 0 file trùng với `upstream/dev`)**:
> - Modified (chưa commit): `MainActivity.kt`, `ModernSidebarBlurPanel.kt`, `SettingsScreen.kt`, `FastSidebarPolicyTest.kt`, `FastSettingsEnginePolicyTest.kt`, `ERRORS.md` *(sửa khoảng cách thanh điều hướng + debounce `550ms` Cài đặt)*.
> **Nhánh đích đồng bộ**: `upstream/dev` = `origin/dev` (`6e98d46d8eb6b6ab3b857574a066866f67b7d6d4`, đã `git fetch` đồng bộ 2 remote — diff giữa `upstream/dev` và `origin/dev` = **0 dòng**, bao gồm tag **`1.2.0-beta.10`** tại `29184842c`).  
> **Mốc thời gian commit**: sau merge-base `d2c20ea60` (`2026-12-22 13:35:05 +0530`, tức `15:05 ngày 22/12/2026 +0700` — đã đồng bộ ở `e79a9db31`, mọi commit ngày 22/12 trước mốc này đã có trên `tet1`) → `6e98d46d8` (`2026-12-25 23:31:28 +0100`, tức **`05:31 ngày 26/12/2026 +0700`**).  
> **Merge-base**: `d2c20ea60f65d9683c3c6df7118f036424543005`  
> **Quy mô thay đổi**: **11 PR merges + 2 direct commits** (**15 non-merge commits**, tổng **29 commits** gồm merge commits), **95 files changed**, **`+2,206 / -506` dòng** *(35 file là xóa key `contributor_role_maintainer` ở `values*/strings.xml`)*.  
> **Kết quả mô phỏng read-only `git merge-tree --write-tree --name-only --messages HEAD upstream/dev`** (tree `1ed7696a30ae848ae5cec5c92566b09e33912549`):
> - **1 file xung đột duy nhất (1 conflict hunk)**: `app/build.gradle.kts` (`versionCode` / `versionName`).
> - **15 file auto-merge có chồng lấn** (cả 2 nhánh cùng sửa, không có conflict marker — đã kiểm toán từng dòng output `merge-tree`, **0 lỗi biên dịch ngầm**).
> - **1 điểm lệch tính năng Leanback ngoài conflict (`LeanbackTrailerSection.kt`)** cần đồng bộ parity cho PR `#5415` + `#5445`.
> - **Baseline Diff Budget hiện tại**: `PASSED` (`app/build.gradle.kts` `6/10`, `PlayerSettingsDataStore.kt` `36/40`, non-VI locale `0/0`, deleted src `0/0`, `ModernHomeRows*.kt` `0/0`).

---

## 1. Mục tiêu

1. Hợp nhất đầy đủ toàn bộ **11 PRs + 2 direct commits** mới nhất từ `upstream/dev` (`d2c20ea60` → `6e98d46d8`, bao gồm `1.2.0-beta.10`) sang nhánh `tet1` bằng `git merge --no-commit --no-ff upstream/dev` (giữ nguyên lịch sử merge, không rebase/reset/push).
2. Giải quyết **1 conflict duy nhất** (`app/build.gradle.kts`), kiểm toán toàn bộ **15 file auto-merge có chồng lấn**, và xử lý **1 điểm parity Leanback** theo đúng nguyên tắc:
   - **Giữ nguyên 100% các tùy chỉnh riêng của fork**:
     - Toàn bộ cải tiến từ 22/12 → 26/12 trên `tet1`: Modern & Legacy Navigation Bar 60fps (`0df12a75c` + 6 file đang sửa ở working tree), Unified 60fps Compose Settings (`464ef2261`), Native `VerticalGridView` Home rows & 2-tier `RecycledViewPool` (`6bb34f033`, `72442104b`, `bcc0d8cb7`, `8616bfd05`, `bb104a38a`, `905cf579e`), Prism border / glint & horizontal hold-scroll (`04fba12d2`, `ec1cff96e`), 550ms hero enrichment gate & image priority lanes (`28b16b90d`, `0bc5e7b4c`).
     - Các custom hooks nền tảng trên các file chạm merge: `[CUSTOM-HOOK: M22-BUILD]` (`app/fork-custom.gradle` + version fork), `AuthManager` cold-start optimistic session, `NetworkModule` (`IPv4FirstDns`, `ArcDns`, `Dispatcher(32/12)`, `DEBUG`-only logger), `NuvioNavHost` (`[CUSTOM-HOOK: M17-Animations]`, `[CUSTOM-HOOK: M13-CustomNavGraph]`, `[CUSTOM-HOOK: M04-TorrServer]`, `[CUSTOM-HOOK: M03-LiveTv]`, `[CUSTOM-HOOK: M19-SearchFilter]`), `TrailerSection` (`[CUSTOM-HOOK: M12-Leanback]`), `PlayerRuntimeController*` (`[CUSTOM-HOOK: surround-tts]`, `[CUSTOM-HOOK: livetv-drm]`, `[CUSTOM-HOOK: tts]`, `buildForkAudioSinkChain`, TorrServer & MPV).
   - **Thay thế / nâng cấp bằng code upstream tốt hơn (kèm báo cáo chi tiết)**:
     - **API Contributors & Membership Checkout (`06b9245d3`)**: Thay `UniqueContributionsApi` + `GitHubReleaseApi.getContributors` cũ bằng `SupportersApi.getContributors()` + `MembershipCheckoutRepository` (QR checkout ngắn hạn xoay vòng an toàn hơn; không ảnh hưởng In-App Updater `GitHubReleaseApi.getReleases` của fork).
     - **Player Stall Watchdog full-buffer rebuild (`#5413`) + Dolby Vision 8.03 OMX IDR priming (`#5422`) + Subtitle choice across rebuild (`#5430`) + Error Back current episode (`#5434`)**: Cải thiện trực tiếp độ ổn định phát lại cho cả ExoPlayer thường và TorrServer (nhờ `keepTorrentStream = true` và `currentVideoId` trong `switchToEpisodeStreamCommon`).
     - **Addon trailer description & localized trailer label (`#5415`, `#5445`)**: Nâng cấp thẻ trailer & `SharedTrailerOverlay`, đồng thời khuyến nghị đồng bộ sang `LeanbackTrailerSection.kt` để chế độ Leanback mặc định của fork có đủ tính năng.
3. Kiểm chứng biên dịch đa flavor (`compilePlaystoreDebugKotlin`, `assembleFullDebug`), chạy xanh toàn bộ **14 unit tests mới/cập nhật của upstream** cùng bộ test hồi quy của fork, và vượt qua `scripts/check-upstream-diff-budget.ps1`.

---

## 2. Tổng hợp 11 PRs + 2 Direct Commits từ `upstream/dev` & Phân loại Quyết định

### A. Nhóm Player, Dolby Vision, Watchdog, Phụ đề & Điều hướng lỗi

| PR / Commit | Ngày (+01/+03/+05) | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5422`** `3896ce945` (`de4cdb241`) | 22/12 | **fix(player): prime Dolby OMX with a same-track IDR on DV8.03 MKV seeks**: Thêm `OmxDvPrimingAdapter.kt`, cập nhật `DolbyVisionMatroskaTransformer.kt`, `MatroskaExtractor.java`, `HardwareVideoDecoderSelector.kt`, bọc `OmxDvPrimingAdapter.factory(getCodecAdapterFactory())` trong `PlayerRuntimeControllerInitialization.kt` + 2 unit tests. Chống kẹt khung hình khi seek/resume MKV `dvhe.08.03` trên decoder `OMX.dolby.vision.dvhe.st.decoder` (TV Philips/Amlogic). | 🟢 **Adopt Upstream** *(auto-merge)* | Chỉ sửa đúng 1 dòng trong `SubtitleOffsetRenderersFactory.buildVideoRenderers`, **hoàn toàn không chạm** `buildAudioSink` / `buildForkAudioSinkChain` / Surround / TTS của fork. |
| **`#5413`** `822bb293a` (`de22ff830`) | 22/12 | **fix(player): rebuild the player when playback stalls with a full buffer**: Cập nhật `PlayerStallWatchdogPolicy.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerObservers.kt` + test. Khi buffer đầy (`!isLoading`) nhưng vẫn kẹt `STATE_BUFFERING` ≥ 15s, tự rebuild player tại chỗ (tối đa 1 lần trong vùng 10s), giữ `startPaused = userPausedManually` và `keepTorrentStream = true`; bảo vệ lần load đầu (`isInitialLoad`) và stream không rõ thời lượng (`SkipUnknownDuration`). | 🟢 **Adopt Upstream** *(auto-merge)* | An toàn cho toàn bộ custom player của fork: Live TV không duration được bảo vệ bởi `SkipUnknownDuration`; MPV có `_exoPlayer == null` nên thoát sớm; TorrServer giữ stream nhờ `keepTorrentStream = true`; chữ ký `reinitializeCurrentStream(startPaused: Boolean = false)` đã khớp sẵn ở L188. |
| **`#5430`** `d96970ca7` (`e0d811f73`) | 23/12 | **fix(player): keep the chosen subtitle when the player is rebuilt**: Xóa `subtitleTracks = emptyList()` trong `resetAddonSubtitleStateForNewStream()` (`PlayerRuntimeControllerInitialization.kt`) và sửa `releasePlayer()` (`PlayerRuntimeControllerLifecycle.kt`) từ `if (persistedTrackPreference == null)` → `if (persistedTrackPreference?.subtitle == null)` dùng `basePreference.copy(...)` + `SubtitleChoiceAcrossRebuildTest.kt`. Khắc phục mất phụ đề người dùng chọn khi player rebuild (ASS Video Effect / stall rebuild). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch, **giữ nguyên 100%** block `[CUSTOM-HOOK: surround-tts]` cuối `releasePlayer()` (`subtitleTtsCoordinator`, `surroundIecAudioSink`, `ttsAudioSink`, `subtitleCueTracker`). |
| **`#5434`** `6e98d46d8` (`b2ba4790a` + `67d932c18`) | 24–25/12 | **fix(player): open the current episode's streams on Back from a playback error (+ keep `contentLanguage`)**: Cập nhật `NuvioNavHost.kt`, `PlayerScreen.kt`, `PlayerRuntimeControllerStreams.kt`, `PlayerBackPressTest.kt`. Nếu người dùng binge-watch chuyển sang tập mới tại chỗ rồi gặp lỗi phát, bấm Back sẽ mở màn hình Stream của **đúng tập đang phát** (giữ `contentLanguage`, manual selection) và gỡ màn hình Stream của tập cũ khỏi back stack; đồng thời gán `currentVideoId = currentVideoId` trong `switchToEpisodeStreamCommon`. | 🟢 **Adopt Upstream** *(auto-merge)* | **Cải thiện thêm cho TorrServer của fork**: `switchToTorrentEpisodeStream` gọi `switchToEpisodeStreamCommon`, nên torrent chuyển tập nay cũng cập nhật đúng `currentVideoId`. Với Live TV (`season/episode == null`), `playerEpisodeChangedInPlace` trả `false` → không ảnh hưởng hành vi Back của Live TV. |

### B. Nhóm Trailers & Details (Phát hiện điểm lệch Leanback Parity)

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5415`** `5c7b6165f` (`6f3fdde9d`) & **`#5445`** `697a23929` (`40c50a1f3`) | 22 & 25/12 | **Addon trailer descriptions & localized `"Trailer"` label**:<br>• `#5415`: Thêm `MetaTrailer.description` (`Meta.kt`, `MetadataFieldMappers.kt`) và ưu tiên hiển thị `description` làm phụ đề thẻ trailer (`TrailerSection.kt`).<br>• `#5445`: Thêm helper `localizedTrailerType(type, trailerLabel)` để dịch nhãn `"Trailer"` sang ngôn ngữ hiện tại cả trên thẻ (`TrailerSection.kt`) và trong `SharedTrailerOverlay` (`MetaDetailsScreen.kt` dùng `strTabTrailer`). | 🔵 **HYBRID (Adopt Upstream + Đồng bộ Parity sang `LeanbackTrailerSection.kt`)** | `TrailerSection.kt` có `[CUSTOM-HOOK: M12-Leanback]` rẽ nhánh sang **`LeanbackTrailerSection.kt`** khi bật `useNativeLeanbackDetailRows` (mặc định của NuvioTV-Fast). Cần áp cùng logic `description` + `localizedTrailerType` sang `LeanbackTrailerSection.kt` *(xác nhận ở Quyết định #1)*. Đã xác minh `strTabTrailer` (L2288) cùng scope với `SharedTrailerOverlay` (L4080) trong `MetaDetailsScreen.kt`. |

### C. Nhóm Trackers, Trakt Library, Watch Progress & Plugins

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5410`** `ef860c309` (`a8ee766ab`) | 22/12 | **fix(trackers): send only missing episodes when marking a whole show watched**: Cập nhật `MdbListHistoryService.kt`, `MdbListTrackingProvider.kt`, `SimklRewatchMode.kt`, `SimklTrackingHistoryWriter.kt`, `TraktHistoryService.kt`, `TraktSyncModels.kt` + 3 tests. Chỉ gửi các tập chưa đánh dấu khi mark-watched cả series, tránh ghi trùng lịch sử rewatch. | 🟢 **Adopt Upstream** *(0 fork diff)* | Giảm request trùng lặp và tránh sai lịch sử Trakt/Simkl/MDBList. |
| **`#5412`** `310873077` (`401ed015f`) | 22/12 | **fix(trakt): download only changed lists and open the list picker at once**: Cập nhật `TraktLibraryStorage.kt`, `TraktLibraryService.kt`, `TraktTrackingLibraryProvider.kt`, `MetaDetailsViewModel.kt` + 2 tests. Cache chữ ký thay đổi từng list Trakt; mở ngay hộp thoại `ListPicker` ở trạng thái loading và hủy `listPickerLoadJob` khi dismiss. | 🟢 **Adopt Upstream** *(auto-merge)* | Giữ nguyên guard chống reload mùa trùng của fork trong `MetaDetailsViewModel.selectSeason`. Giảm độ trễ rõ rệt khi nhấn giữ nút Thư viện. |
| **`#5394`** `20b9e7544` (`4c0363e3a` + `c3ebc1733`) | 21–22/12 | **fix(plugin): prune removed manifest providers & keep replaced scrapers disabled**: Cập nhật `PluginManager.kt` + `PluginManagerRefreshTest.kt`. Tự dọn scraper đã bị xóa khỏi manifest repo và giữ trạng thái disabled khi repo bị tắt. | 🟢 **Adopt Upstream** *(0 fork diff)* | Sửa lỗi scraper rác tồn dư sau khi repo cập nhật manifest. |
| **`#5446`** `ee999ac5f` (`c2ce0a6dc`) | 25/12 | **fix(progress): read back the completion bar saved with a progress row**: Cập nhật `WatchProgressPreferences.kt` đọc lại và bảo toàn `completionThresholdOverride` khi đọc/merge progress. | 🟢 **Adopt Upstream** *(0 fork diff)* | Tránh phim dừng giữa 90% và ngưỡng nguồn (vd 95%) bị chuyển sai thành đã xem xong ở lần mở sau. |

### D. Nhóm Auth QR, Supporters / Contributors & Version Bump

| PR / Commit | Ngày | Nội dung chính | Quyết định | Lý do & Báo cáo chi tiết |
| :--- | :--- | :--- | :--- | :--- |
| **`#5426`** `f6a5b3ba9` (`5ac9d9446`) | 22–23/12 | **fix(auth): keep QR sign-in buttons visible when translations wrap**: Cập nhật `AuthQrSignInScreen.kt` + `AuthQrLoginPaneTest.kt`. Dành trước không gian cho khu vực nút bấm, tự co mã QR theo chiều cao khả dụng, cho phép chuỗi dịch dài xuống dòng không bị cắt nút. | 🟢 **Adopt Upstream** *(0 fork diff)* | Cải thiện thuần túy UI tiếng Việt và ngôn ngữ dài trên màn hình TV. |
| Direct **`06b9245d3`** | 22/12 | **update contribution and supporters page**:<br>• Xóa `UniqueContributionsApi.kt`, `UNIQUE_CONTRIBUTIONS_BASE_URL` (3 chỗ trong `app/build.gradle.kts` + `local.example.properties` + `NetworkModule.kt`), `GitHubReleaseApi.getContributors`, và key `contributor_role_maintainer` (35 file `strings.xml`).<br>• Thêm `SupportersApi.getContributors()` + `createCheckout`, `MembershipCheckoutRepository.kt`, `MembershipDate.kt`, `AuthManager.hostedAccessToken(userId)`, cập nhật `GitHubContributorsRepository.kt`, `SupporterMembershipPanel.kt`, `SupportersContributorsScreen.kt`, `SupportersContributorsViewModel.kt` + 3 tests. | 🟢 **Adopt Upstream (Thay thế nguồn Contributors cũ)** *(auto-merge)* | **Đã kiểm toán 100% ảnh hưởng fork**:<br>1. **Không có file custom nào** tham chiếu `UniqueContributionsApi`, `UNIQUE_CONTRIBUTIONS_BASE_URL`, hay `contributor_role_maintainer`.<br>2. **In-App Updater của fork (`9000000/NuvioTV-Fast`) an toàn 100%**: `GitHubReleaseApi` chỉ bỏ hàm `getContributors`, giữ nguyên `getLatestRelease`/`getReleases`.<br>3. `NetworkModule.kt` giữ trọn `IPv4FirstDns`, `ArcDns`, `Dispatcher(32/12)`, `DEBUG`-only logger.<br>4. `AuthManager.kt` giữ trọn cold-start optimistic session (nếu phiên chết trước khi validate xong, `MembershipCheckoutRepository` tự fallback về `https://nuvio.tv/support`).<br>5. 34 locale ngoài VI đồng bộ khớp upstream → Diff Budget non-VI giữ **`0/0`**. |
| Direct **`29184842c`** *(tag `1.2.0-beta.10`)* | 24/12 | **bump version**: Đổi `versionCode = 1088 → 1089`, `versionName = "1.2.0-beta.9" → "1.2.0-beta.10"` trong `app/build.gradle.kts`. | 🟠 **KEEP FORK** *(Nguồn 1 conflict duy nhất)* | Fork quản lý chuỗi phiên bản riêng (`1252 / "1.9.18"`) qua `app/build.gradle.kts` làm nguồn duy nhất (`f7b142e32`). Giữ `1252 / "1.9.18"` (hoặc tăng lên `1253 / "1.9.19"` tùy chọn ở Quyết định #2). |

---

## 3. Phân tích chi tiết 1 File Xung đột duy nhất

### [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts) — **1 conflict hunk duy nhất (L139–L148)**

```kotlin
<<<<<<< HEAD
        versionCode = 1252
        versionName = "1.9.18"
=======
        versionCode = 1089
        versionName = "1.2.0-beta.10"
>>>>>>> upstream/dev
```

- **Các phần khác của `app/build.gradle.kts` auto-merge sạch**:
  - Xóa 3 dòng `buildConfigField("String", "UNIQUE_CONTRIBUTIONS_BASE_URL", ...)` ở `defaultConfig`, `debug`, `release` (upstream `06b9245d3`).
  - Giữ nguyên `[CUSTOM-HOOK: M22-BUILD]` + `apply(from = file("fork-custom.gradle"))` ở cuối file.
- **Cách giải quyết & Diff Budget**:
  - Giữ phiên bản fork (`1252 / "1.9.18"` theo **2A**, hoặc tăng `1253 / "1.9.19"` theo **2B**).
  - Sau merge, tổng diff `app/build.gradle.kts` so với `upstream/dev` giữ nguyên **`6 / 10` dòng** (đạt chuẩn Diff Budget Gate).

---

## 4. Kiểm toán 15 File Auto-Merge Có Chồng Lấn & Điểm Tác Động Chéo

### 4.1. Bảng kiểm toán 15 file auto-merge (đã đọc trực tiếp output `git merge-tree`)

| # | File | Tùy chỉnh Fork đang có | Thay đổi Upstream | Kết quả kiểm toán |
| :-: | :--- | :--- | :--- | :--- |
| 1 | `AuthManager.kt` | Publish `FullAccount` trước `validateAuthenticatedSession` để cold start không chặn màn hình | `06b9245d3`: thêm `hostedAccessToken(userId)` | ✅ Auto-merge sạch, an toàn với cold-start fork. |
| 2 | `NetworkModule.kt` | `IPv4FirstDns`, `ArcDns.onChange`, `Dispatcher(32/12)`, `DEBUG`-only `HttpLoggingInterceptor` | `06b9245d3`: xóa 3 provider `UniqueContributions*` | ✅ Auto-merge sạch, giữ 100% tối ưu mạng fork. |
| 3 | `NuvioNavHost.kt` | `[CUSTOM-HOOK: M17-Animations]`, `[CUSTOM-HOOK: M13-CustomNavGraph]`, `[CUSTOM-HOOK: M04-TorrServer]`, `[CUSTOM-HOOK: M03-LiveTv]`, `[CUSTOM-HOOK: M19-SearchFilter]` | `#5434`: cập nhật `onPlaybackErrorBack` (mở Stream của tập hiện tại + truyền `contentLanguage`) & dùng `playerEpisodeChangedInPlace` | ✅ Auto-merge sạch, 0 lỗi scope/biên dịch, an toàn cho Live TV & CustomNavGraph. |
| 4 | `MetaDetailsScreen.kt` | Leanback rows, Skia bloom, backdrop settle delay, SeasonTabs D-pad hooks | `#5445`: `SharedTrailerOverlay` dùng `localizedTrailerType(..., strTabTrailer) ?: strTabTrailer` | ✅ Auto-merge sạch, đã xác nhận `strTabTrailer` (L2288) cùng scope với L4080. |
| 5 | `MetaDetailsViewModel.kt` | Guard `selectSeason` không reload nếu cùng mùa & có tập sẵn | `#5412`: mở `showListPicker = true` ngay + quản lý `listPickerLoadJob` | ✅ Auto-merge sạch, tương thích `MetaDetailsViewModelProfileTest`. |
| 6 | `TrailerSection.kt` | `[CUSTOM-HOOK: M12-Leanback]` rẽ nhánh sang `LeanbackTrailerSection`, `listState: LazyListState? = null` | `#5415` + `#5445`: thêm `localizedTrailerType(...)`, ưu tiên `trailer.description` làm subtitle | ✅ Auto-merge sạch; **cần đồng bộ sang `LeanbackTrailerSection.kt`** *(Mục 4.2 #1)*. |
| 7 | `PlayerRuntimeController.kt` | Trường TorrServer, MPV, Surround/IEC61937, TTS, Stats HUD | `#5413`: thêm `stallRebuildStreamUrl`, `stallRebuildPositionMs` | ✅ Auto-merge sạch. |
| 8 | `PlayerRuntimeControllerInitialization.kt` | `buildForkAudioSinkChain`, Live TV buffer/TS flags, TorrServer, MPV, TTS | `#5413` (`maybeScheduleStallWatchdog(isInitialLoad = true)`), `#5430` (`subtitleTracks = emptyList()`), `#5422` (`OmxDvPrimingAdapter.factory(...)`) | ✅ Auto-merge sạch, giữ 100% hooks audio/DRM/LiveTV/MPV của fork. |
| 9 | `PlayerRuntimeControllerLifecycle.kt` | `[CUSTOM-HOOK: surround-tts]` cuối `releasePlayer()` | `#5430`: đổi guard `persistedTrackPreference?.subtitle == null` + `basePreference.copy(...)` | ✅ Auto-merge sạch, giữ trọn cleanup TTS/Surround. |
| 10 | `PlayerRuntimeControllerObservers.kt` | `[CUSTOM-HOOK: livetv-drm]`, `[CUSTOM-HOOK: tts]` skipSilence, tunneling safe audio guards | `#5413`: `retryCurrentStreamAfterFullBufferStall`, `isInitialLoad`/`isLoading`/`lastRebuildPositionMs`, `startPaused` | ✅ Auto-merge sạch, khớp sẵn `reinitializeCurrentStream(startPaused)` (L188). |
| 11 | `PlayerRuntimeControllerStreams.kt` | Hook TorrServer (`switchToTorrentSourceStream` / `switchToTorrentEpisodeStream`) | `#5434`: thêm `currentVideoId = currentVideoId` trong `switchToEpisodeStreamCommon` | ✅ Auto-merge sạch, giúp torrent episode switch cũng nhận bản vá `#5434`. |
| 12 | `PlayerScreen.kt` | Live TV overlay, TTS 5.1 slider, Stats HUD, MPV error action | `#5434`: thêm `playerEpisodeChangedInPlace`, `playerErrorBackOpensCurrentEpisodeStreams`, đổi chữ ký `onPlaybackErrorBack` | ✅ Auto-merge sạch; chỉ có 1 caller duy nhất là `NuvioNavHost.kt` (đã cập nhật đồng bộ). |
| 13 | `values-vi/strings.xml` | Bản dịch tiếng Việt mở rộng của fork | `06b9245d3`: xóa `<string name="contributor_role_maintainer">` | ✅ Auto-merge sạch. |
| 14 | `values/strings.xml` | Chuỗi gốc tiếng Anh | `06b9245d3`: xóa `<string name="contributor_role_maintainer">` | ✅ Auto-merge sạch. |
| 15 | `local.example.properties` | Các key ví dụ thêm của fork | `06b9245d3`: xóa `UNIQUE_CONTRIBUTIONS_BASE_URL=` | ✅ Auto-merge sạch. |

### 4.2. Điểm Tác Động Chéo Ngoài Conflict Cần Lưu Ý

1. **🟡 [UX Parity — Leanback Mặc Định] [LeanbackTrailerSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/LeanbackTrailerSection.kt) (L51–L58)**:
   - Hiện file này đang ghi cứng:
     ```kotlin
     val title = trailer.name?.takeIf { it.isNotBlank() }
         ?: trailer.type?.takeIf { it.isNotBlank() }
         ?: trailerFallbackTitle
     val subtitle = buildList {
         trailer.type?.takeIf { it.isNotBlank() }?.let(::add)
         trailer.lang?.takeIf { it.isNotBlank() }?.uppercase()?.let(::add)
     }.joinToString(" • ")
     ```
   - Vì NuvioTV-Fast mặc định bật `FastUiConfig.useNativeLeanbackDetailRows`, nếu không cập nhật 10 dòng này sang dùng `localizedTrailerType(trailer.type, trailerFallbackTitle)` và ưu tiên `trailer.description` giống `TrailerSection.kt`, người dùng sẽ **không thấy mô tả trailer addon (`#5415`) và không thấy nhãn `"Trailer"` được dịch (`#5445`)** ở chế độ Leanback *(xác nhận ở Quyết định #1)*.
2. **🟢 [Kiểm chứng MockK Test mới] `SubtitleChoiceAcrossRebuildTest.kt` (`#5430`)**:
   - Test mới của upstream dùng `mockk<PlayerRuntimeController>(relaxed = true)` rồi gọi trực tiếp `controller.releasePlayer(flushPlaybackState = false)`. Vì `releasePlayer()` của fork có thêm lời gọi `subtitleTtsCoordinator.setPcmSink(null)` và `subtitleCueTracker.reset()`, cần chạy trực tiếp test này ở bước kiểm chứng để chắc chắn MockK relaxed trả mock mượt (không NPE trên field custom).
3. **🟢 [Working tree chưa sạch — 6 file không chồng lấn]**:
   - 6 file đang sửa ở working tree (`MainActivity.kt`, `ModernSidebarBlurPanel.kt`, `SettingsScreen.kt`, `FastSidebarPolicyTest.kt`, `FastSettingsEnginePolicyTest.kt`, `ERRORS.md`) **không trùng bất kỳ file nào** trong 95 file của `upstream/dev`. Tuy nhiên nên tách sạch bằng `git stash` (hoặc commit riêng trước) để commit merge không gộp nhầm sửa đổi chưa hoàn tất *(xác nhận ở Quyết định #3)*.

---

## 5. Điểm cần bạn chốt trước khi thực thi (3 quyết định ngắn)

> [!NOTE]
> 1. **Đồng bộ tính năng Trailer mới (`#5415` mô tả trailer + `#5445` dịch nhãn Trailer) sang `LeanbackTrailerSection.kt`**:
>    - **1A (Khuyến nghị — Có đồng bộ)**: Cập nhật `LeanbackTrailerSection.kt` dùng chung `localizedTrailerType(...)` và hiển thị `trailer.description` giống `TrailerSection.kt` để chế độ Leanback mặc định của fork có đủ cải tiến.
>    - **1B (Chỉ giữ ở `TrailerSection.kt` & `MetaDetailsScreen.kt`)**: Không chỉnh `LeanbackTrailerSection.kt`.
> 2. **Giải quyết xung đột phiên bản ở `app/build.gradle.kts` (conflict duy nhất)**:
>    - **2A (Khuyến nghị — Giữ nguyên phiên bản fork hiện tại)**: Giữ `versionCode = 1252`, `versionName = "1.9.18"` (chỉ nhận phần xóa `UNIQUE_CONTRIBUTIONS_BASE_URL` của upstream).
>    - **2B (Tăng phiên bản ngay sau sync)**: Tăng lên `versionCode = 1253`, `versionName = "1.9.19"`.
> 3. **Xử lý 6 file đang sửa dở ở working tree (khoảng cách sidebar + debounce `550ms` Cài đặt + `ERRORS.md`) trước khi chạy `git merge`**:
>    - **3A (Khuyến nghị — `git stash` tạm rồi `git stash pop` sau khi commit merge)**: Commit merge thuần túy chỉ chứa sync `upstream/dev`, còn 6 file đang sửa được trả lại nguyên vẹn vào working tree sau khi merge xong.
>    - **3B (Commit 6 file đang sửa thành 1 commit riêng trước rồi mới merge `upstream/dev`)**: Khóa luôn bản sửa sidebar + `550ms` vào lịch sử `tet1` trước khi tạo commit merge.

---

## 6. Phân rã Thực thi (Surgical Task Distribution) & Kế hoạch Kiểm chứng

### Chuỗi phụ thuộc (Dependency Chain)

```text
Phase 0 [SYNC-01]: Xử lý 6 file working tree theo 3A/3B → git merge --no-commit --no-ff upstream/dev
   ├── Phase 1A [SYNC-02]: Giải quyết conflict duy nhất ở app/build.gradle.kts (theo 2A/2B)
   ├── Phase 1B [SYNC-03]: Đồng bộ PR #5415 + #5445 sang LeanbackTrailerSection.kt (nếu chọn 1A)
   └── Phase 1C [SYNC-04]: Kiểm tra lại 15 file auto-merge (0 conflict marker, 0 mất custom hook)
          └── Phase 2 [SYNC-05..08]: Compile đa flavor → Unit Tests (14 Upstream + Fork) → Diff Budget Gate → Commit merge & Báo cáo chi tiết
```

### Bảng phân rã nhiệm vụ chi tiết (Task Distribution)

| Task ID | Nhóm phụ trách | Phạm vi file | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| **`SYNC-01`** | Git Orchestrator | Repo `tet1` | Xử lý 6 file working tree theo 3A/3B, chạy `git merge --no-commit --no-ff upstream/dev`, khớp chính xác duy nhất 1 file conflict (`app/build.gradle.kts`). |
| **`SYNC-02`** | Build Specialist | `app/build.gradle.kts` | Giữ `versionCode`/`versionName` fork theo 2A/2B, nhận phần bỏ `UNIQUE_CONTRIBUTIONS_BASE_URL`, giữ `[CUSTOM-HOOK: M22-BUILD]`, diff vs `upstream/dev` ≤ `6/10` dòng. |
| **`SYNC-03`** | Leanback UI Specialist | `LeanbackTrailerSection.kt` | *(Nếu chọn 1A)* Áp `localizedTrailerType(trailer.type, trailerFallbackTitle)` và `trailer.description` khớp 100% với `TrailerSection.kt`. |
| **`SYNC-04`** | Auto-Merge Auditor | 15 file auto-merge | Xác nhận 0 conflict marker (`<<<<<<<`/`=======`/`>>>>>>>`), còn đủ toàn bộ custom hooks ở `AuthManager.kt`, `NetworkModule.kt`, `NuvioNavHost.kt`, `TrailerSection.kt`, `MetaDetailsViewModel.kt`, `PlayerRuntimeController*.kt`, `PlayerScreen.kt`. |
| **`SYNC-05`** | Build Verifier | `:app` (Playstore + Full) | `./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain` và `./gradlew.bat :app:assembleFullDebug --console=plain` biên dịch thành công *(KHÔNG chạy `FullRelease`)*. |
| **`SYNC-06`** | Test Runner | Unit tests (Upstream + Fork) | Chạy xanh toàn bộ 14 unit tests mới/cập nhật của upstream (`SubtitleChoiceAcrossRebuildTest`, `OmxDvPrimingAdapterTest`, `PlayerStallWatchdogPolicyTest`, `PlayerBackPressTest`, `MembershipCheckoutRepositoryTest`, `PluginManagerRefreshTest`, ...) + bộ test hồi quy của fork (`FastSidebarPolicyTest`, `FastSettingsEnginePolicyTest`, `WatchProgressPreferencesStorageTest`, ...). |
| **`SYNC-07`** | Quality Gate | `check-upstream-diff-budget.ps1` | `DIFF BUDGET GATE PASSED!` (non-VI locale `0/0`, deleted src `0/0`, `app/build.gradle.kts` `6/10`, `PlayerSettingsDataStore.kt` `36/40`, `ModernHomeRows*.kt` `0/0`). |
| **`SYNC-08`** | Reporting & Commit | Git commit + Báo cáo cuối | Commit merge sạch trên `tet1` (`chore(merge): sync upstream/dev (2026-12-22..2026-12-25, 11 PRs)`), khôi phục stash 6 file (nếu 3A), và xuất báo cáo chi tiết đầy đủ các mục **Adopt / Thay thế**, **Keep Fork**, **Hybrid**. |

### Kế hoạch Kiểm chứng (Verification Plan)

1. **Biên dịch đa flavor** *(KHÔNG chạy `FullRelease`)*:
   ```powershell
   .\gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain
   .\gradlew.bat :app:assembleFullDebug --console=plain
   ```
2. **Unit Tests mục tiêu (bao phủ đủ 14 unit test file mới/cập nhật của upstream + test hồi quy fork)**:
   ```powershell
   .\gradlew.bat :app:testFullDebugUnitTest `
     --tests "com.nuvio.tv.core.player.dvmkv.MatroskaDolbyVisionRpuPeekTest" `
     --tests "com.nuvio.tv.core.plugin.PluginManagerRefreshTest" `
     --tests "com.nuvio.tv.data.local.WatchProgressPreferencesStorageTest" `
     --tests "com.nuvio.tv.data.mdblist.MdbListHistoryServiceTest" `
     --tests "com.nuvio.tv.data.repository.GitHubContributorsRepositoryTest" `
     --tests "com.nuvio.tv.data.repository.MembershipCheckoutRepositoryTest" `
     --tests "com.nuvio.tv.data.repository.SupportersRepositoryTest" `
     --tests "com.nuvio.tv.data.repository.TraktLibraryServiceDiskCacheTest" `
     --tests "com.nuvio.tv.data.simkl.SimklRewatchPolicyTest" `
     --tests "com.nuvio.tv.data.trakt.TraktHistoryServiceTest" `
     --tests "com.nuvio.tv.ui.screens.detail.MetaDetailsViewModelProfileTest" `
     --tests "com.nuvio.tv.ui.screens.player.OmxDvPrimingAdapterTest" `
     --tests "com.nuvio.tv.ui.screens.player.PlayerBackPressTest" `
     --tests "com.nuvio.tv.ui.screens.player.PlayerStallWatchdogPolicyTest" `
     --tests "com.nuvio.tv.ui.screens.player.SubtitleChoiceAcrossRebuildTest" `
     --tests "com.nuvio.tv.ui.screens.settings.MembershipDateTest" `
     --tests "com.nuvio.tv.ui.components.FastSidebarPolicyTest" `
     --tests "com.nuvio.tv.ui.screens.settings.FastSettingsEnginePolicyTest" `
     --console=plain
   ```
3. **Diff Budget Gate**:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1
   ```
4. **Kiểm tra thủ công trên Android TV (Mi Box 4 / TV) sau khi cài APK debug**:
   - **Player (Error Back / Stall / Subtitle / DV8.03 / TorrServer / Live TV)**:
     - Binge-watch từ tập 1 sang tập 2 → giả lập lỗi phát ở tập 2 → bấm Back xác nhận mở danh sách stream của **tập 2** (không quay về tập 1) và giữ đúng `contentLanguage`.
     - Chọn phụ đề bất kỳ rồi kích hoạt rebuild player (ASS Video Effect hoặc đổi cấu hình) → xác nhận phụ đề đã chọn được giữ nguyên.
     - Kiểm tra phát Live TV và TorrServer hoạt động bình thường, TTS/Surround không bị ảnh hưởng.
   - **Details & Trailers (Leanback + Compose)**:
     - Mở phim có addon trailer có mô tả → xác nhận thẻ trailer hiển thị mô tả và nhãn `"Trailer"` đã dịch tiếng Việt (cả ở `LeanbackTrailerSection` và `SharedTrailerOverlay`).
     - Nhấn giữ nút Thư viện trên Details → hộp thoại `ListPicker` mở tức thì (không đứng chờ tải mạng xong mới hiện).
   - **Settings — Supporters & Contributors & QR Sign-in**:
     - Mở `About → Supporters & Contributors` → xác nhận danh sách Contributors tải qua `SupportersApi` mới và mã QR Supporters/Membership hiển thị đầy đủ.
     - Mở màn hình đăng nhập QR bằng tiếng Việt → xác nhận nút bấm phía dưới không bị cắt.
     - Xác nhận thanh điều hướng & debounce `550ms` ở Cài đặt vẫn còn nguyên vẹn sau sync.

---

## 7. Cảnh báo rủi ro & Biện pháp phòng ngừa

> [!WARNING]
> 1. **Lệch parity giữa `TrailerSection.kt` và `LeanbackTrailerSection.kt` (`#5415`, `#5445`)**: Upstream chỉ sửa phiên bản Compose; vì NuvioTV-Fast mặc định bật `useNativeLeanbackDetailRows`, nếu bỏ qua `LeanbackTrailerSection.kt`, người dùng sẽ không nhận được mô tả trailer và bản dịch nhãn `"Trailer"`. Khuyến nghị chốt **1A**.
> 2. **Xung đột phiên bản ở `app/build.gradle.kts` (`29184842c`)**: Tuyệt đối không lấy `versionCode = 1089` / `versionName = "1.2.0-beta.10"` của upstream (thấp hơn `1252`, sẽ gây lỗi hạ cấp APK khi cài đè trên thiết bị).
> 3. **Working tree hiện có 6 file đang sửa dở**: Không chạy `git merge` trực tiếp trên working tree bẩn; dùng **3A** (`git stash` trước, `git stash pop` sau) hoặc **3B** (commit riêng trước) để giữ lịch sử merge sạch tuyệt đối.
> 4. **Kiểm chứng `SubtitleChoiceAcrossRebuildTest.kt` với custom hooks `releasePlayer()`**: Chạy bắt buộc unit test này sau merge để xác nhận các field custom (`subtitleTtsCoordinator`, `subtitleCueTracker`) không gây lỗi trong test MockK của upstream.

> [!IMPORTANT]
> Trong giai đoạn `/plan`, **chưa có bất kỳ chỉnh sửa mã nguồn hay lệnh `git merge` nào** được thực hiện (chỉ chạy `git fetch` đồng bộ ref remote và `git merge-tree` mô phỏng read-only). Chờ bạn xác nhận 3 lựa chọn ở Mục 5 (hoặc phê duyệt bộ khuyến nghị **`1A / 2A / 3A`**) để tiến hành thực thi.
