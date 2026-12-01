# PLAN: Đồng Bộ Nhánh `upstream/dev` → `tet2` (Từ 26-11-2026 Đến 01-12-2026: `9eb83996f` → `47a35629b`)

> [!IMPORTANT]
> **Trạng thái**: **ĐÃ HOÀN TẤT** (Commit merge `5fe975cee` trên `tet2`, nhánh dự phòng `backup-tet2-before-merge-20261201` tại `94c31f416`; biên dịch sạch `fullDebug` + `playstoreDebug` + `unitTest` + `androidTest` + `resources` + `nativeLibs`, **91 test suites / 812 unit tests PASS 100%**).  
> **Nguyên tắc**: Bảo toàn **100%** mọi tùy chỉnh riêng đã xây dựng trên `tet2` (bao gồm 6 commit mới nhất từ 26-11 đến 30-11-2026 về phiên âm EN→VI Offline TTS, sửa focus/điều hướng Bộ sưu tập `FolderDetailScreen`/`CollectionManagementScreen`, tự nhận diện poster ngang Modern Home, script release giữ 10 bản, cùng toàn bộ nền tảng Leanback 60fps, Google TTS + Auto Stereo 2.0, Live TV + Widevine/PlayReady/ClearKey DRM, TorrServer, Native Sidebar + Legacy Blur Android <12, Ambient Mode & Trailer 1080p, AutoSync V2 TV-safe); tiếp nhận trọn vẹn **56 Pull Requests + 1 commit trực tiếp (57 mốc chính / 135 commit)** từ `upstream/dev`; báo cáo minh bạch mọi điểm thay thế bằng code mới tốt hơn, vá lỗi ẩn auto-merge hoặc port nâng cấp lên tầng Leanback của `tet2`.

---

## 1. Tóm Tắt Điều Hành (Executive Summary)

| Hạng mục | Chi tiết |
| :--- | :--- |
| **Nhánh đích (Target)** | `tet2` (HEAD: `94c31f416`, working tree sạch trước khi lập kế hoạch, `applicationId = "com.nuvio.tv.fast"`, `versionCode = 1225`, `versionName = "1.8.1"`) |
| **Nguồn đồng bộ (Source)** | `upstream/dev` & `origin/dev` (đã fetch, cùng trỏ tới HEAD mới nhất: `47a35629b`, 2026-12-01 02:29:07 +0100) |
| **Nhánh `dev` cục bộ** | Đang ở `9eb83996f` (mốc đồng bộ ngày 26-11-2026) → Sẽ fast-forward lên `47a35629b` khi thực thi |
| **Điểm phân nhánh chung (Merge Base)** | `9eb83996f` (điểm cuối đợt đồng bộ ngày 26-11-2026 tại commit merge `6f9c6c819`) |
| **Phạm vi commit mới từ `dev`** | **57 mốc first-parent** (**56 PRs** + **1 commit trực tiếp** `3c14893c1`), tổng cộng **135 commit** |
| **Tổng số tệp upstream thay đổi** | **194 tệp** (`+10,204 / -1,323` dòng), trong đó có **69 tệp giao nhau** với `tet2` (**20 tệp xung đột trực tiếp** + **49 tệp auto-merge**) |
| **Số tệp xung đột trực tiếp (`CONFLICT`)** | **20 tệp** (**19 xung đột nội dung `content`** + **1 xung đột `modify/delete`** tại `ContentCard.kt`), đã mô phỏng chính xác từng dòng bằng `git merge-tree --write-tree` (tree `507f50cb`) |
| **Kiểm toán XML đa ngôn ngữ (42 tệp)** | **0 khóa XML trùng lặp ẩn** trong các tệp auto-merge; chỉ có 2 xung đột nhỏ ở `values-ro/strings.xml` (`app_name`) và `values-vi/strings.xml` (`audio_zero_dovi_l5_sub`); **3/3 chuỗi Tiếng Anh mới đều đã có sẵn bản dịch Tiếng Việt chính thức** từ `blueocean2308` (PR #4879) |
| **Điểm thay thế tốt hơn / Vá lỗi ẩn / Port Leanback** | **8 hạng mục** (trọng tâm: vá lỗi mất debounce prefetch ẩn do auto-merge PR #4866 trong `HomeViewModelPresentationPipeline.kt`, thống nhất 2 đường DRM trong `PlayerMediaSourceFactory.kt`, đồng bộ `modernPosterLabelsEnabled` PR #4877 & `formatRuntimeMinutes` PR #4903 & `firstGraphemeOrNull` PR #4902 lên tầng Leanback `tet2`) |
| **Nhánh dự phòng an toàn trước khi merge** | `backup-tet2-before-merge-20261201` (tạo tại `94c31f416`) |

---

## 2. Toàn Bộ Tính Năng & Sửa Lỗi Mới Từ `upstream/dev` (56 PRs + 1 Commit)

### Nhóm 1 — ClearKey DRM cho Stremio/Plugin & Watch Party (`#4868`, `#4882`)
- **PR #4868 (`e571cbb5a`)**: Hỗ trợ khóa ClearKey (`behaviorHints.clearKeys` dạng `kid:key,kid:key` hex) xuyên suốt từ `Plugin`/`Addon` → `Stream` → `StreamMapper`/`StreamResponseDto`/`StreamLinkCacheDataStore` → `Screen.Player` → `NuvioNavHost` → `PlayerNavigationArgs` → `PlayerRuntimeController` → `PlayerMediaSourceFactory` (`ClearKeyDrmSessionManager.kt` tự tổng hợp Common-PSSH cho ExoPlayer trên DASH/HLS/MP4) và `NuvioMpvSurfaceView.applyClearKeys` (`cenc_decryption_keys` / `decryption_keys` qua FFmpeg cho DASH/MP4, tự ép ExoPlayer cho ClearKey HLS qua `clearKeysNeedExoPlayer`). Bổ sung `forcesInternalPlayer` trên `StreamPlaybackInfo` và 3 bộ test mới (`StreamClearKeysTest`, `ClearKeyDrmSessionManagerTest`, `ClearKeyLavfOptionsTest`).
- **PR #4882 (`a277e58f3`)**: Đồng bộ `clearKeys` cho các phiên Watch Party (`PartyModels.kt`, `PlayerRuntimeControllerParty.kt`, `PartyStreamTest.kt`).

### Nhóm 2 — Sửa Lỗi Thiếu Chapter Khi Xem Liên Tập (Binge) (`#4824`)
- **PR #4824 (`f6b813118`)**: Nâng cấp [MatroskaChapterLoader.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/MatroskaChapterLoader.kt) và vòng đời chapter của ExoPlayer/MPV (`MPV_CHAPTER_LIST_PROPERTY = "chapter-list"`, `mpvChapterRefreshGate`, `shouldReadMpvChapters()`, `resetPlaybackTimeline()`, tự nạp lại chapter khi bật cài đặt giữa chừng, chống dính chapter của tập trước khi `loadfile replace` trên MPV). Đi kèm `MatroskaChapterLoaderTest.kt` và `PlayerChaptersTest.kt`.

### Nhóm 3 — Engine Native: P2P Memory-Only Cache, Torrent 0.1.7, LibASS & Usenet (`3c14893c1`, `#4832`, `#4871`, `#4856`, `#4883`, `#4886`, `#4926`, `#4932`)
- **Commit `3c14893c1`**: Cập nhật thư viện torrent native `lib-nuvio-engine-android-0.1.6.aar` → `lib-nuvio-engine-android-0.1.7.aar` trong `app/build.gradle.kts`.
- **PR #4832 (`e243603c9`)**: Thêm chế độ đệm P2P **Chỉ dùng RAM** (`TorrentCacheSize.MEMORY_ONLY`) trong `TorrentSettings`, `TorrentEngineConfig`, `TorrentService`, `PlaybackP2pSettings` và `TorrentEngineConfigTest` — không ghi ổ lưu trữ thiết bị TV Box.
- **PR #4871 (`0d515a6d7`)**: Cập nhật `app/libs/nuvio-libass-release.aar` bản tối ưu hiệu năng (`laskco-libass-2598476`) cùng tinh chỉnh `SubtitleCharsetDetector.kt` và `NuvioAssMatroskaExtractor.kt`.
- **PR #4856 (`d55f8b635`)**: Cập nhật Usenet native engine sửa bản ghi phục hồi (`native/usenet/engine-source.json`, `native/usenet/prebuilt/manifest.json`).
- **PR #4883 (`0689d764f`)**: Sửa lọc nhầm phim bộ trùng tên (namesakes) trên Built-in Usenet bằng `TmdbApi.searchTv`, `NewznabProtocol.kt`, `BuiltInUsenetService.kt` + unit tests.
- **PR #4926 (`21c0e2475`) & #4886 (`9222bc4e7`)**: Sửa thứ tự sắp xếp Usenet/Stream khi cùng độ ưu tiên (`StreamRanking.kt`, `StreamRankingPresets.kt`, `NewznabProtocol.kt`, `UsenetRankingPhone.kt`, `UsenetSourcesConfigServer.kt`).
- **PR #4932 (`7ae575763`)**: Sửa tràn nội dung hộp thoại thông báo Usenet (`BuiltInUsenetNoticeDialog.kt`).

### Nhóm 4 — Cải Thiện Home, Hero, Nhãn Poster Modern & Classic Auto-Scroll (`#4866`, `#4874`, `#4875`, `#4877`, `#4881`, `#4941`)
- **PR #4866 (`7da693405`)**: Sửa `MetaRepositoryImpl.kt` kiểm tra `sourceAddonBaseUrl` trước khi chờ `inFlightAddonMeta` để prefetch chi tiết không bao giờ làm trễ Hero; gom logic prefetch thành `prefetchDetailMeta` trong `HomeViewModelPresentationPipeline.kt`.
- **PR #4874 (`a148a0f6e`)**: Sửa `HeroCarousel.kt` để tự chuyển slide mượt khi đang focus.
- **PR #4875 (`dcfa36170`)**: Tải sớm (eager-load) cả các catalog nằm trong `heroCatalogSet` tại `HomeViewModelCatalogPipeline.kt` để Hero có dữ liệu ngay lập tức.
- **PR #4877 (`9ce2f22b6`)**: Bổ sung công tắc `modernPosterLabelsEnabled` (*Hiển thị nhãn Poster* riêng cho bố cục Modern Home & `FolderDetailViewModel`) trong `LayoutPreferenceDataStore`, `LayoutHomeSettings`, `LayoutSettingsViewModel`, `HomeViewModelPresentationPipeline`, `ContinueWatchingSection.posterTitleStyle()`, `ModernHomeRows`.
- **PR #4881 (`31d719d6b`)**: Tách `HeroMetaBadges.kt` (`HeroAgeRatingStatusBadges`, `HeroCombinedMetaBadge`, `HeroMetaBadge`) dùng chung cho cả `HeroCarousel` (Classic) và `ModernHomeHero`.
- **PR #4941 (`70d3bc678`)**: Cho phép tự cuộn mô tả trong thẻ Classic mở rộng (`descriptionAutoScrollEnabled`) và hiển thị công tắc tương ứng khi bật mở rộng poster ở Classic Home (`LayoutHomeSettings`, `ClassicHomeContent`, `CatalogRowSection`, `ContentCard`).

### Nhóm 5 — Hiệu Năng MDBList & Ổn Định Focus/UI Chi Tiết, Sắp Xếp, Addon (`#4860`, `#4872`, `#4873`, `#4869`, `#4895`, `#4862`, `#4931`)
- **PR #4860 (`579d5675c`), #4872 (`b1f4e493c`), #4873 (`63188c285`)**: Tối ưu lập chỉ mục thành viên thư viện, xếp hạng người dùng và hiển thị điểm MDBList ngay khung hình đầu tiên (`cachedRatingsForMeta`, `MdbListRatingsLoader`, `MDBListRepository`, `MDBListRatingsRow`, `MetaDetailsViewModel`).
- **PR #4869 (`a0beda397`)**: Cải thiện độ ổn định cuộn và chặn lệch vị trí trong `TvReorderList.kt` và `CatalogOrderScreen.kt` (hưởng lợi trực tiếp cho cả màn hình Bộ sưu tập `CollectionManagementScreen` / `CollectionEditorScreen`!), kèm `TvReorderListLayoutTest.kt` và `AddonManagerFocusRestorationTest.kt`.
- **PR #4895 (`b3f8f6d03`)**: Thêm `focusHeroFromOffscreen()` trong `MetaDetailsScreen.kt` và đổi `upFocusRequester: FocusRequester? = null` trong `EpisodesSection.kt` để nhấn Lên từ SeasonTabs / EpisodesRow khi Hero đã cuộn khỏi màn hình luôn quay về được Hero (kể cả khi tóm tắt bị rút gọn hoặc nút Phát bị vô hiệu).
- **PR #4862 (`1b0df7edd`)**: Sửa crash khi xóa Addon trong `AddonManagerScreen.kt` (chuyển sang sealed interface `AddonRow`).
- **PR #4931 (`0398a480f`)**: Sửa lỗi nút Lưu trong hộp thoại chọn danh sách (`PosterOptionsDialog.kt`).

### Nhóm 6 — Đồng Bộ Nền, Tự Làm Mới Plugin & Nhận Diện Client (`#4894`, `#4897`, `#4948`, `#4944`)
- **PR #4894 (`1c5630399`)**: Hoàn thiện cơ chế đồng bộ bảng điều khiển khi ứng dụng quay lại tiền cảnh (`foregroundPanelPullJob` / `foregroundPanelPullFreshness`) trong `StartupSyncService.kt`.
- **PR #4897 (`6e63ea187`) & #4948 (`425c53f5b`)**: Tự động làm mới toàn bộ kho plugin lúc khởi động với khóa đồng thời an toàn (`PluginManager.kt`, `ExternalExtensionLoader.kt`, `ExternalRepoParser.kt`, `StartupSyncService.kt`, `PluginManagerRefreshTest.kt`).
- **PR #4944 (`72826e8b0`)**: Bổ sung nhận diện client Nuvio cho các yêu cầu plugin/repo.

### Nhóm 7 — Chuẩn Hóa Toàn Diện RTL, Unicode, Grapheme & Định Dạng Thời Lượng ICU (`#4885`, `#4887`, `#4888`, `#4889`, `#4890`, `#4900`, `#4901`, `#4902`, `#4903`, `#4904`, `#4905`, `#4910`, `#4911`, `#4912`, `#4913`)
- Thêm bộ tiện ích chuẩn: `LayoutDirectionUtils.kt` (`isRtlLayout()`, `towardEnd()`), `RtlKeyUtils.kt`, `TextDirectionUtils.kt`, `TextNormalization.kt`, `Graphemes.kt` (`firstGraphemeOrNull()`), `RuntimeFormat.kt` (`formatRuntimeMinutes()` dùng Android ICU `MeasureFormat`), `WebPageDirection.kt` (HTML `dir="rtl"` cho các trang web cấu hình LAN).
- Đồng bộ chuẩn RTL cho scrim nền, biểu tượng có hướng, hiệu ứng trượt ngang side panel, điều hướng comment, `focusProperties` dùng `start`/`end` và sửa plural bộ lọc phim bộ trên `CastDetailScreen`.

### Nhóm 8 — Bản Địa Hóa Đa Ngôn Ngữ (`#4850`, `#4852`, `#4857`, `#4876`, `#4878`, `#4879`, `#4891`, `#4892`, `#4906`, `#4908`, `#4914`, `#4917`, `#4918`, `#4946`)
- Cập nhật **Tiếng Việt chính thức** (`#4852`, `#4879` bởi `blueocean2308`), cùng các ngôn ngữ `fr`, `el`, `ar`, `sk`, `nl`, `hu`, `iw`, `ro`, `pl`.

---

## 3. Các Tùy Chỉnh Riêng Trên `tet2` Bắt Buộc Bảo Toàn 100%

- **6 commit mới nhất ngày 26-11 → 30-11-2026 trên `tet2` (`87779a74d` → `94c31f416`)**:
  1. **Nâng cấp bộ phiên âm EN→VI cho Offline Google TTS (`94c31f416`)**: `tts_en_vi_dict.tsv`, `EnglishToVietnameseTransliterator.kt`, `EnglishToVietnameseTransliteratorTest.kt` (không bị upstream chạm tới, bảo toàn 100%).
  2. **Sửa lỗi di chuyển/focus Bộ sưu tập & tự nhận diện tỷ lệ poster (`40eb80295`)**: `FolderDetailScreen.kt` (fix focus bị giật khỏi TabRow, hỗ trợ `scrollToTopTrigger`, nhận diện `representativeShape`), `CollectionManagementScreen.kt` (fix DPAD_DOWN khi có 1 bộ sưu tập), nâng `versionCode = 1225`, `versionName = "1.8.1"`.
  3. **Tự động nhận diện poster ngang (TV/Landscape) trên Modern Home (`308879c49`)**: `ModernHomeModels.kt` (`isLandscapeRow`), `ModernHomeRows.kt`, `ModernHomeRowsList.kt`, `ModernHomeRowPosterShapeTest.kt`.
  4. **Script release giữ 10 bản gần nhất (`de0065e8e`)**: `scripts/release.py`.
- **Toàn bộ kiến trúc cốt lõi độc quyền của `tet2`**:
  - **Android Leanback Native 60fps** (`LeanbackNativeRow`, `LeanbackNativeGrid`, `LeanbackModernRow`, `ModernHomeRowsList`, `LeanbackUniversalAdapter`, `LeanbackPosterViewHolder`, `LeanbackEpisodeViewHolder`, `LeanbackAvatarViewHolder`, Floating Focus Ring, Poster Backdrop Expand + Expanded Trailer).
  - **Live TV + DRM đa chuẩn** (`drmType`, `drmKey`, `ClearKeyUtil`, Widevine/PlayReady/ClearKey JWK & HTTP URL & pipe headers, `LenientHlsPlaylistParserFactory`).
  - **Offline Google TTS + Auto Stereo 2.0 + Chống lặp & Chặn đọc sớm** (`TtsAudioStereoPolicy`, `TtsStereoDownmixAudioProcessor`, `PlaybackSpeedAwareAudioSink`, `SubtitleTtsCoordinator`, `syncTtsPlaybackActive`).
  - **TorrServer (External Client) & loại trừ lẫn nhau với Native P2P** (`TorrServerStreamProvider`, `TorrentModeCoordinator`, bỏ qua hộp thoại xác nhận P2P cho `TorrServer`).
  - **Native Sidebar + Legacy Snapshot Blur Android <12** tích hợp thẳng trong `MainActivity.kt` (đã bỏ `ModernSidebarBlurPanel.kt` và `LegacySidebarScaffold`).
  - **Thanh điều khiển Player hiển thị trực tiếp toàn bộ nút** (không ẩn trong `showMoreDialog`), **Ambient Mode & Trailer 1080p**, **Debounce chống GC storm trên Home**, **Custom Subtitle Font**, **AutoSync V2 TV-safe**, **`SyncAndRefreshAddonsNow()`** trong `StartupSyncService`.
  - **Định danh gói & phiên bản**: `applicationId = "com.nuvio.tv.fast"`, `versionCode = 1225`, `versionName = "1.8.1"`, `<string name="app_name">Nuvio TV</string>`.

---

## 4. Báo Cáo Chi Tiết Xử Lý 20 File Xung Đột & 8 Điểm Thay Thế / Vá Lỗi Chủ Động

### A. Phương Án Giải Quyết 20 Tệp Xung Đột Trực Tiếp (`CONFLICT`)

| # | Tệp Xung Đột | Loại & Nguyên Nhân | Phương Án Hợp Nhất Phẫu Thuật |
| :---: | :--- | :--- | :--- |
| **1** | [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) | **`content` (2 hunks)**: `tet2` đã bỏ `LegacySidebarScaffold` để dùng Native Sidebar + Legacy Blur; PR #4887 chỉ đổi 2 dòng `LocalLayoutDirection...Rtl` → `isRtlLayout()`. | Giữ 100% Native Sidebar + Legacy Blur của `tet2` (không khôi phục `LegacySidebarScaffold`), giữ `import com.nuvio.tv.ui.util.isRtlLayout` và đổi `val isRtl = isRtlLayout()` tại dòng 1561. |
| **2** | [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt) | **`content` (1 hunk)**: `tet2` thay `ContentCard` bằng `LeanbackCardItem.Poster` + `LeanbackNativeRow`; PR #4941 truyền `descriptionAutoScrollEnabled` vào `ContentCard`. | Giữ 100% khối `LeanbackCardItem.Poster` + `LeanbackNativeRow` của `tet2`, giữ tham số `descriptionAutoScrollEnabled: Boolean = false` (đã auto-merge ở chữ ký) để khớp lời gọi từ `ClassicHomeContent.kt`. *(Xem thêm mục 4.B.8).* |
| **3** | [ContentCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContentCard.kt) | **`modify/delete`**: `tet2` đã xóa hẳn file này khi chuyển Classic Home sang Leanback; PR #4941 sửa `ContentCard` dùng `AutoScrollingText`. | **Giữ trạng thái ĐÃ XÓA (`git rm`)** để không đưa mã Compose chết quay lại dự án. *(Báo cáo chi tiết ảnh hưởng PR #4941 tại mục 4.B.8).* |
| **4** | [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt) | **`content` (1 hunk)**: PR #4877 thêm `internal fun TextStyle.posterTitleStyle()` (và `POSTER_TITLE_BLOCK_HEIGHT`) mà `ContinueWatchingCard` ở dòng 586 đã auto-merge để gọi. | **Giữ `internal fun TextStyle.posterTitleStyle()`** để biên dịch sạch; kiểm tra tham chiếu `POSTER_TITLE_BLOCK_HEIGHT` trước khi giữ/bỏ để tránh cảnh báo hằng số không dùng. |
| **5** | [Screen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/Screen.kt) | **`content` (2 hunks)**: `tet2` có `&drmType={drmType}&drmKey={drmKey}`; PR #4868 thêm `&clearKeys={clearKeys}` vào cùng route `Screen.Player` và `createRoute(...)`. | **Hợp nhất đầy đủ cả hai**: giữ `drmType={drmType}&drmKey={drmKey}` của `tet2` và nối thêm `&clearKeys={clearKeys}` kèm tham số `clearKeys: String? = null` + `encodedClearKeys`. |
| **6** | [CastDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/cast/CastDetailScreen.kt) | **`content` (1 hunk ở imports)**: `tet2` thêm import Leanback; PR #4904 thêm `import com.nuvio.tv.ui.util.isRtlLayout`. | Gộp sạch cả 2 nhóm import (`LeanbackNativeRow`, `LeanbackCardItem`, `graphicsLayer`, `isRtlLayout`); giữ toàn bộ cải tiến đã auto-merge (`firstGraphemeOrNull` #4902, `type_series_plural` #4910, RTL scrim #4904). |
| **7** | [CastSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CastSection.kt) | **`content` (2 hunks)**: `tet2` thay `CastMemberItem` bằng `LeanbackNativeRow`; PR #4902 chỉ đổi `firstOrNull()` → `firstGraphemeOrNull()`. | Giữ 100% `LeanbackNativeRow` của `tet2` (bỏ import `firstGraphemeOrNull` thừa trong file này), đồng thời **port `firstGraphemeOrNull()` thẳng vào `LeanbackAvatarViewHolder.kt`** *(mục 4.B.6)*. |
| **8** | [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt) | **`content` (2 hunks)**: `tet2` thay `EpisodeCard` bằng `LeanbackNativeRow`; upstream sửa `isRtlLayout()` (#4887), `upFocusRequester: FocusRequester? = null` (#4895) và `formatRuntimeMinutes` (#4903). | Giữ 100% `LeanbackNativeRow` của `tet2`, tiếp nhận `isRtlLayout()` trong `SeasonTabs`, đổi `upFocusRequester: FocusRequester? = null` và cập nhật `onNavigateUp` trả `false` khi `upFocusRequester == null` để kích hoạt `focusHeroFromOffscreen()`; đồng thời **port `formatRuntimeMinutes()` vào `LeanbackEpisodeViewHolder.kt`** *(mục 4.B.5)*. |
| **9** | [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt) | **`content` (2 hunks)**: PR #4895 thêm `focusHeroFromOffscreen()` ngay cạnh chỗ `tet2` giữ `currentShowSeasonTabsForResponder` + `remember` ổn định; Hunk 2 xung đột `upFocusRequester` truyền cho `EpisodesRow`. | • Hunk 1: Không nhân đôi `lastDetailDpadKey`/`tapScroll` (đã có phía trên ở `tet2`); giữ `currentShowSeasonTabsForResponder` & `remember` ổn định của `tet2`; cấy `offscreenHeroFocusJob` + `focusHeroFromOffscreen()` (PR #4895).<br>• Hunk 2: Hợp nhất tối ưu `upFocusRequester = if (showSeasonTabs) (seasonFocusRequesters[selectedSeason] ?: selectedSeasonFocusRequester) else heroPlayFocusRequester`. |
| **10** | [HomeViewModelPresentationPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelPresentationPipeline.kt) | **`content` (3 hunks + 2 điểm auto-merge)**: `tet2` dùng debounce `detailMetaPrefetchJob` và tắt prefetch mục liền kề để tránh GC storm TV Box; PR #4866 trích `prefetchDetailMeta(item)` gọi ngay không debounce. | Giữ `modernPosterLabelsEnabled` (#4877); giữ helper `prefetchDetailMeta(item)` nhưng **bọc debounce `DETAIL_META_PREFETCH_DEBOUNCE_MS` + `detailMetaPrefetchJob?.cancel()`** của `tet2`; giữ warm-up `getAllEpisodeProgress` ở Hunk 2; **gỡ lời gọi `prefetchDetailMeta(item)` auto-merge trong `preloadAdjacentItemPipeline`** *(xem mục 4.B.1)*. |
| **11** | [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt) | **`content` (2 hunks ở imports)**: PR #4881 tách `HeroMetaBadge` sang `HeroMetaBadges.kt` nên bỏ `BorderStroke`; `tet2` có thêm `snap` và `R`. | Giữ `snap` và `R` (nếu còn dùng trong thân file), bỏ `BorderStroke` và `transitionFactory` thừa; giữ nguyên phần gọi `HeroAgeRatingStatusBadges(...)` đã auto-merge sạch từ PR #4881. |
| **12** | [ModernHomeRows.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt) | **`content` (2 hunks)**: `tet2` dùng `LeanbackModernRow` + `effectiveRowIsLandscape = row.isLandscapeRow(useLandscapePosters)` (commit `308879c49`); PR #4877 sửa `ModernCarouselCard` Compose cũ. | Giữ 100% `LeanbackModernRow` & imports gọn của `tet2` (bảo toàn hoàn toàn logic tự nhận diện poster ngang TV!); đồng thời **nâng cấp `LeanbackModernRowAdapter.kt` để hỗ trợ đầy đủ PR #4877** *(xem mục 4.B.4)*. |
| **13** | [PlayerMediaSourceFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerMediaSourceFactory.kt) | **`content` (1 hunk + trùng lặp auto-merge ở `defaultFactory`)**: `tet2` có `drmSessionManagerProvider` (Live TV Widevine/PlayReady/ClearKey); PR #4868 thêm `drmSessionManager = ClearKeyDrmSessionManager(keys)`. | Thống nhất thành MỘT `effectiveDrmSessionManagerProvider = drmSessionManagerProvider ?: clearKeyDrmSessionManager?.let { DrmSessionManagerProvider { it } }` cho cả `defaultFactory`, `HlsMediaSource.Factory` (giữ `LenientHlsPlaylistParserFactory`) và `DashMediaSource.Factory` *(mục 4.B.2)*. |
| **14** | [PlayerRuntimeController.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt) | **`content` (1 hunk)**: `tet2` khai báo `currentDrmType`/`currentDrmKey`; PR #4868 khai báo `currentClearKeys`/`clearKeysNeedExoPlayer` tại cùng dòng. | Giữ đầy đủ cả hai cặp thuộc tính và bổ sung `internal val drmNeedsExoPlayer: Boolean get() = clearKeysNeedExoPlayer || !currentDrmKey.isNullOrBlank() || !currentDrmType.isNullOrBlank()`. |
| **15** | [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt) | **`content` (1 hunk)**: `tet2` kiểm tra `hasDrm` ép ExoPlayer; PR #4868 kiểm tra `clearKeysNeedExoPlayer` ép ExoPlayer cho ClearKey HLS (cho phép ClearKey DASH/MP4 chạy MPV). | Hợp nhất bằng `if (drmNeedsExoPlayer) { effectiveInternalPlayerEngine = InternalPlayerEngine.EXOPLAYER } else if (effectiveInternalPlayerEngine == InternalPlayerEngine.AUTO) { ... }` và đồng bộ `!drmNeedsExoPlayer` tại `canSwitchToMpvOnFatal`, `EngineFailover`, `Observers` *(mục 4.B.2)*. |
| **16** | [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt) | **`content` (1 hunk)**: `tet2` bỏ `showMoreDialog` để hiển thị trực tiếp toàn bộ nút điều khiển trên thanh bar; PR #4905 sửa hướng trượt `towardEnd` bên trong khối `showMoreDialog`. | Giữ 100% thanh điều khiển hiển thị trực tiếp của `tet2` (không bọc lại trong `showMoreDialog`), đồng thời giữ nguyên toàn bộ 5 điểm RTL đã auto-merge sạch (`isRtlLayout()`, `towardEnd(isRtl)` cho 4 side panels, `start`/`end` trong `ErrorOverlay`). |
| **17** | [SearchDiscoverSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchDiscoverSection.kt) | **`content` (1 hunk)**: `tet2` thay `LazyVerticalGrid` + `DiscoverActionCard` bằng `LeanbackNativeGrid`; PR #4888 đổi `KEYCODE_DPAD_RIGHT` → `RtlKeyUtils.endDpadKey` trong `DiscoverActionCard`. | Giữ 100% `LeanbackNativeGrid` và callbacks điều hướng của `tet2` (bỏ import `RtlKeyUtils` thừa nếu không dùng). |
| **18** | [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt) | **`content` (1 hunk)**: PR #4868 đổi `isServerStream` → `forcesInternalPlayer`; `tet2` có điều kiện loại trừ `TorrServerStreamProvider.PROVIDER_NAME` khỏi hộp thoại P2P. | **Hợp nhất cả hai**: dùng `playbackInfo.forcesInternalPlayer` (tốt hơn, bao gồm `isServerStream || clearKeys != null`) VÀ giữ nguyên `&& playbackInfo.addonName != TorrServerStreamProvider.PROVIDER_NAME`. |
| **19** | [values-ro/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-ro/strings.xml) | **`content` (1 hunk)**: `tet2` đặt `app_name = Nuvio TV`; PR #4908 cập nhật `app_name = Nuvio` + thêm `tv_channel_continue_watching`. | Giữ `<string name="app_name">Nuvio TV</string>` nhất quán với `values/` & `values-vi/` của `tet2`, giữ dòng mới `tv_channel_continue_watching` và trọn vẹn bản dịch Tiếng Romania PR #4908. |
| **20** | [values-vi/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml) | **`content` (1 hunk)**: Khác câu chữ mô tả `audio_zero_dovi_l5_sub` giữa bản tự dịch ngày 26-11 trên `tet2` và bản dịch chính thức PR #4852 của `blueocean2308`. | **Thay thế bằng bản dịch chính thức PR #4852** để đồng bộ upstream; giữ trọn 3 chuỗi mới PR #4879 và 100% chuỗi tùy chỉnh độc quyền của `tet2` *(mục 4.B.7)*. |

---

### B. Báo Cáo Minh Bạch 8 Điểm Thay Thế Tốt Hơn, Vá Lỗi Ẩn Auto-Merge & Port Nâng Cấp

> [!WARNING]
> Theo yêu cầu *"giữ nguyên các tùy chỉnh mà tôi đã thêm, nếu code mới có công dụng tốt hơn thì có thể thay thế hoặc sửa nhưng phải báo cáo chi tiết"*, dưới đây là **8 hạng mục xử lý chủ động** (bao gồm **2 lỗi ẩn nghiêm trọng trong phần Git auto-merge** đã được phát hiện sớm nhờ kiểm toán cây `merge-tree`):

1. **[VÁ LỖI ẨN AUTO-MERGE — PR #4866] Bảo vệ cơ chế debounce chống bão GC TV Box trong [HomeViewModelPresentationPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelPresentationPipeline.kt)**:
   - **Phát hiện ẩn**: Khi auto-merge, Git âm thầm chèn lời gọi `prefetchDetailMeta(item)` (chạy ngay không debounce) vào cả `onItemFocusPipeline` lẫn `preloadAdjacentItemPipeline` mà không báo conflict. Điều này sẽ vô hiệu hóa tùy chỉnh chống GC churn của `tet2` khi bấm giữ D-pad trên TV Box.
   - **Giải pháp kết hợp tối ưu**: Tiếp nhận 100% bản sửa [MetaRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/MetaRepositoryImpl.kt) của PR #4866 (không để prefetch chặn Hero khi source addon đã đủ); giữ helper `prefetchDetailMeta(item)` gọn gàng nhưng **cấy `detailMetaPrefetchJob?.cancel()` + `delay(HomeViewModel.DETAIL_META_PREFETCH_DEBOUNCE_MS)` trên `Dispatchers.IO`** bên trong nó; đồng thời **gỡ lời gọi `prefetchDetailMeta(item)` trong `preloadAdjacentItemPipeline`**. Kết quả: vừa có lợi ích không trễ Hero của PR #4866, vừa giữ 100% độ mượt không khựng trên TV Box.

2. **[VÁ TRÙNG LẶP AUTO-MERGE & THỐNG NHẤT KIẾN TRÚC — PR #4868] Hợp nhất 2 đường DRM trong [PlayerMediaSourceFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerMediaSourceFactory.kt) và `drmNeedsExoPlayer` trong các `PlayerRuntimeController*`**:
   - **Phát hiện ẩn**: Trong `defaultFactory` của `PlayerMediaSourceFactory.kt`, auto-merge chèn `drmSessionManager?.let { setDrmSessionManagerProvider { it } }` ngay dưới khối `if (drmSessionManagerProvider != null)` của `tet2` (gọi lặp 2 lần). Đồng thời `PlayerRuntimeControllerEngineFailover.kt` và `PlayerRuntimeControllerObservers.kt` chỉ kiểm tra `clearKeysNeedExoPlayer` (chưa chặn chuyển sang MPV cho luồng Live TV có `currentDrmType`/`currentDrmKey`).
   - **Phân tích hai cơ chế DRM**: `ClearKeyDrmSessionManager` mới của upstream (PR #4868) rất mạnh cho Stremio/Plugin/Watch Party (`kid:key` hex — tự tiêm Common-PSSH cho mọi track audio/video và hỗ trợ cả MPV FFmpeg trên DASH/MP4); còn `ClearKeyUtil` + `drmSessionManagerProvider` của `tet2` phục vụ IPTV Live TV đa định dạng (Widevine, PlayReady, ClearKey JWK JSON, ClearKey HTTP URL `clearkey.php`, pipe headers `|User-Agent=...`). Hai cơ chế này **bổ trợ hoàn hảo cho nhau**, không nên bỏ cái nào.
   - **Giải pháp**: Gộp thành duy nhất `val effectiveDrmSessionManagerProvider = drmSessionManagerProvider ?: clearKeyDrmSessionManager?.let { manager -> DrmSessionManagerProvider { manager } }` dùng chung cho `defaultFactory`, `HlsMediaSource.Factory` và `DashMediaSource.Factory`; thêm `drmNeedsExoPlayer` trong `PlayerRuntimeController.kt` và dùng thống nhất tại `Initialization`, `EngineFailover`, `Observers` (để cả Live TV DRM lẫn Plugin ClearKey HLS đều luôn khóa an toàn ở ExoPlayer, còn Plugin ClearKey DASH/MP4 vẫn tận dụng được MPV).

3. **[THAY THẾ BẰNG CODE TỐT HƠN CỦA UPSTREAM — PR #4868] Dùng `playbackInfo.forcesInternalPlayer` thay cho `isServerStream` trong [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt)**:
   - `forcesInternalPlayer` định nghĩa là `isServerStream || clearKeys != null` — bao hàm hoàn toàn logic cũ của `tet2` đồng thời ngăn lỗi mở luồng có khóa ClearKey sang trình phát ngoài (VLC/MX/Kodi không nhận được khóa). Vẫn giữ nguyên ngoại lệ `playbackInfo.addonName != TorrServerStreamProvider.PROVIDER_NAME` ở cả 3 nhánh phát để không hiện hộp thoại P2P cho TorrServer.

4. **[PORT NÂNG CẤP UPSTREAM LÊN LEANBACK `tet2` — PR #4877] Đồng bộ đầy đủ tính năng `modernPosterLabelsEnabled` trên [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)**:
   - **Vấn đề phát hiện**: PR #4877 mở khóa công tắc *"Hiển thị nhãn Poster"* trên Modern Home (`modernPosterLabelsEnabled`). Nhánh `tet2` đã truyền `showLabels = uiState.posterLabelsEnabled` vào `ModernHomeRowsList` → `LeanbackModernRow` → `LeanbackModernRowAdapter`, **tuy nhiên** dòng 549–550 của `LeanbackModernRowAdapter.kt` hiện vẫn ẩn `titleText` khi thẻ mở rộng backdrop (`titleText.visibility = View.GONE`) — ngược với thiết kế mới của PR #4877 (`if (showLabels && item.title.isNotBlank())` giữ nguyên nhãn cả khi thẻ mở rộng để hàng không bị nhảy bố cục).
   - **Đề xuất thực thi**: Khi `adapter.showLabels == true`, giữ `titleText.visibility = View.VISIBLE` (không ẩn lúc mở rộng backdrop, trừ khi tiêu đề rỗng) để trải nghiệm công tắc *"Hiển thị nhãn Poster"* trên Modern Home Leanback khớp mượt mà với PR #4877. *(Lưu ý: `LeanbackModernRowAdapter` hiện hiển thị 1 dòng tiêu đề marquee gọn ở `rowLabelHeight = 26dp` — giữ gọn 1 dòng giúp không phải đổi chiều cao viewport Modern Home; nếu bạn muốn thêm cả dòng phụ đề năm ở dưới như Compose gốc, chỉ cần xác nhận khi duyệt kế hoạch).*

5. **[PORT NÂNG CẤP UPSTREAM LÊN LEANBACK `tet2` — PR #4903] Áp dụng `formatRuntimeMinutes()` chuẩn ICU đa ngôn ngữ cho [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt)**:
   - **Trước đây trên `tet2`**: Dòng 631 của `LeanbackEpisodeViewHolder.kt` tự viết `private fun formatRuntimeMinutes(...)` hardcode chuỗi Latin `"${hours}h ${minutes}m"`.
   - **Code mới tốt hơn của upstream (PR #4903)**: Hàm dùng chung `com.nuvio.tv.core.util.formatRuntimeMinutes(totalMinutes)` sử dụng `android.icu.text.MeasureFormat` tự bản địa hóa theo ngôn ngữ hệ thống.
   - **Quyết định**: Thay thân hàm `formatRuntimeMinutes` nội bộ trong `LeanbackEpisodeViewHolder.kt` bằng lời gọi trực tiếp `com.nuvio.tv.core.util.formatRuntimeMinutes(runtimeMinutes)` để thẻ tập phim Leanback hưởng lợi trọn vẹn từ PR #4903.

6. **[PORT NÂNG CẤP UPSTREAM LÊN LEANBACK `tet2` — PR #4902] Áp dụng `firstGraphemeOrNull()` an toàn Unicode/Emoji cho [LeanbackAvatarViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackAvatarViewHolder.kt)**:
   - **Trước đây trên `tet2`**: Hàm `computeInitials()` (dòng 329–331) cắt ký tự bằng `.first()` / `.take(2)`, có thể làm hỏng ký tự ghép/emoji surrogate pair.
   - **Code mới tốt hơn của upstream (PR #4902)**: Tiện ích `String.firstGraphemeOrNull()` dùng `BreakIterator.getCharacterInstance()` cắt đúng cụm grapheme nguyên vẹn.
   - **Quyết định**: Cập nhật `computeInitials()` trong `LeanbackAvatarViewHolder.kt` sử dụng `firstGraphemeOrNull()` cho chữ cái đầu của họ/tên để đồng bộ chuẩn Unicode với `CastDetailScreen` và các màn hình khác.

7. **[THAY THẾ BẰNG BẢN DỊCH CHÍNH THỨC — PR #4852 & #4879] Đồng bộ [values-vi/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)**:
   - Sử dụng bản dịch chính thức của `blueocean2308` cho `audio_zero_dovi_l5_sub` (PR #4852) thay cho câu tự dịch ngày 26-11 để hạn chế tối đa xung đột ở các đợt sync tương lai; đồng thời tự động tiếp nhận trọn vẹn 3 khóa Tiếng Việt mới của PR #4879 (`layout_modern_poster_labels_sub`, `settings_p2p_cache_memory_only`, `settings_p2p_cache_memory_only_description`) và bảo toàn 100% các chuỗi độc quyền `tet2` (TTS, TorrServer, Live TV, Ambient Mode, AutoSync).

8. **[BÁO CÁO MINH BẠCH PHẠM VI PR #4941 & RÀ SOÁT 49 FILE AUTO-MERGE]**:
   - **PR #4941 (`descriptionAutoScrollEnabled` trên thẻ Classic mở rộng)**: Vì `tet2` đã thay `ContentCard.kt` bằng `LeanbackPosterViewHolder.kt` (Android native `TextView`), mô tả trong thẻ mở rộng Classic hiện hiển thị tối đa 2 dòng tĩnh sắc nét để giữ 60fps trên TV Box yếu. Kế hoạch giữ nguyên `ContentCard.kt` ở trạng thái đã xóa, tiếp nhận tham số `descriptionAutoScrollEnabled` ở `CatalogRowSection` cho khớp biên dịch `ClassicHomeContent`, và **giữ mô tả 2 dòng tĩnh trên `LeanbackPosterViewHolder`** *(nếu bạn muốn bổ sung cơ chế tự cuộn dọc mô tả trên `LeanbackPosterViewHolder`, vui lòng báo khi duyệt kế hoạch)*.
   - **Kết quả kiểm toán 49 tệp auto-merge giao nhau**:
     - [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts): Sạch — chỉ nâng `lib-nuvio-engine-android-0.1.7.aar`, giữ nguyên `com.nuvio.tv.fast`, `versionCode = 1225`, `versionName = "1.8.1"`.
     - [StartupSyncService.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/StartupSyncService.kt): Sạch — giữ nguyên `syncAndRefreshAddonsNow()` + `refreshAllAddonManifests()` của `tet2`, tiếp nhận trọn vẹn `foregroundPanelPullJob` (PR #4894) & `refreshPluginRepositoriesOnce()` (PR #4897).
     - [TorrentSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/torrent/TorrentSettings.kt) & [PlaybackP2pSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackP2pSettings.kt): Sạch — `TorrentCacheSize.MEMORY_ONLY` không ảnh hưởng `TorrentModeCoordinator` / `TorrServer`.
     - [FolderDetailViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailViewModel.kt) & [TvReorderList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/TvReorderList.kt): Sạch — tương thích 100% với bản sửa focus/poster ngang `FolderDetailScreen.kt` & `CollectionManagementScreen.kt` của `tet2` (commit `40eb80295`).
     - Toàn bộ file RTL/MDBList/Usenet/Binge Chapters/HeroCarousel/AddonManager auto-merge khác đều sạch, không ghi đè tùy chỉnh `tet2` và không có xung đột chữ ký constructor với 40+ bài unit test độc quyền của `tet2`.

---

## 5. Quy Trình Thực Thi Phẫu Thuật Từng Giai Đoạn (Phase-by-Phase Breakdown)

```mermaid
flowchart TD
    P1["Giai đoạn 1: Tạo backup-tet2-before-merge-20261201 & Fast-forward local dev lên 47a35629b"] --> P2["Giai đoạn 2: Chạy git merge --no-ff upstream/dev vào tet2"]
    P2 --> P3["Giai đoạn 3: Giải quyết 20 file CONFLICT theo 4 nhóm chuyên môn"]
    P3 --> P4["Giai đoạn 4: Vá 2 lỗi ẩn auto-merge (Pipeline debounce & DRM provider) + Port 3 nâng cấp lên Leanback"]
    P4 --> P5["Giai đoạn 5: Quét 0 khóa XML trùng & Biên dịch full + playstore + androidTest + resources"]
    P5 --> P6["Giai đoạn 6: Chạy Unit Tests (Toàn bộ PR mới upstream + Toàn bộ tùy chỉnh cốt lõi tet2)"]
    P6 --> P7["Giai đoạn 7: Tạo Commit Merge sạch & Xuất báo cáo nghiệm thu chi tiết"]
```

- **Giai đoạn 1 — Sao lưu an toàn & Đồng bộ nhánh cơ sở (`SYNC1201-01`)**:
  - Tạo nhánh dự phòng `backup-tet2-before-merge-20261201` tại `94c31f416`.
  - Cập nhật nhánh `dev` cục bộ khớp với `upstream/dev` (`git branch -f dev upstream/dev` → `47a35629b`).
- **Giai đoạn 2 — Khởi chạy Merge (`SYNC1201-02`)**:
  - Chạy `git merge --no-ff upstream/dev` trên `tet2` và xác minh khớp chính xác danh sách 20 tệp `CONFLICT`.
- **Giai đoạn 3 — Giải quyết phẫu thuật 20 tệp `CONFLICT` theo 4 nhóm**:
  - **Nhóm A — Shell, Home & Search (`SYNC1201-03`)**: `MainActivity.kt`, `CatalogRowSection.kt`, `git rm ContentCard.kt`, `ContinueWatchingSection.kt`, `HomeViewModelPresentationPipeline.kt`, `ModernHomeHero.kt`, `ModernHomeRows.kt`, `SearchDiscoverSection.kt`.
  - **Nhóm B — Chi tiết & Diễn viên (`SYNC1201-04`)**: `CastDetailScreen.kt`, `CastSection.kt`, `EpisodesSection.kt`, `MetaDetailsScreen.kt`.
  - **Nhóm C — Trình phát, ClearKey DRM & Nguồn phát (`SYNC1201-05`)**: `Screen.kt`, `PlayerMediaSourceFactory.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerInitialization.kt`, `PlayerScreen.kt`, `StreamScreen.kt`.
  - **Nhóm D — Bản địa hóa (`SYNC1201-06`)**: `values-ro/strings.xml`, `values-vi/strings.xml`.
- **Giai đoạn 4 — Vá lỗi ẩn Auto-Merge & Port nâng cấp lên Leanback (`SYNC1201-07`)**:
  - Vá chống bão GC debounce `prefetchDetailMeta` & gỡ gọi ở `preloadAdjacentItemPipeline` trong `HomeViewModelPresentationPipeline.kt`.
  - Khử gọi lặp `setDrmSessionManagerProvider` trong `PlayerMediaSourceFactory.kt` và đồng bộ `drmNeedsExoPlayer` trong `PlayerRuntimeControllerEngineFailover.kt` & `PlayerRuntimeControllerObservers.kt`.
  - Port 3 cải tiến tốt hơn của upstream lên tầng Leanback `tet2`: giữ `titleText` hiển thị khi `showLabels = true` lúc mở rộng trong `LeanbackModernRowAdapter.kt` (PR #4877), dùng `formatRuntimeMinutes` ICU trong `LeanbackEpisodeViewHolder.kt` (PR #4903), dùng `firstGraphemeOrNull` trong `LeanbackAvatarViewHolder.kt` (PR #4902).
- **Giai đoạn 5 — Kiểm chứng biên dịch & tài nguyên tự động (`SYNC1201-08`)**:
  - Chạy script Python quét **0 khóa XML trùng lặp** trên toàn bộ `app/src/main/res/values*/strings*.xml` và kiểm tra không còn conflict marker `<<<<<<<` trong toàn repo.
  - Biên dịch đa biến thể, AAPT2 & AndroidTest:
    ```powershell
    .\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugAndroidTestKotlin :app:mergeFullDebugResources :app:mergeFullDebugNativeLibs
    ```
- **Giai đoạn 6 — Kiểm chứng Unit Tests tự động (`SYNC1201-09`)**:
  - Chạy toàn bộ test mới từ 56 PRs upstream + toàn bộ test tùy chỉnh cốt lõi của `tet2`:
    ```powershell
    .\gradlew.bat :app:testFullDebugUnitTest `
      --tests "com.nuvio.tv.domain.model.StreamClearKeysTest" `
      --tests "com.nuvio.tv.ui.screens.player.ClearKeyDrmSessionManagerTest" `
      --tests "com.nuvio.tv.ui.screens.player.ClearKeyLavfOptionsTest" `
      --tests "com.nuvio.tv.core.party.PartyStreamTest" `
      --tests "com.nuvio.tv.ui.screens.player.MatroskaChapterLoaderTest" `
      --tests "com.nuvio.tv.ui.screens.player.PlayerChaptersTest" `
      --tests "com.nuvio.tv.core.torrent.TorrentEngineConfigTest" `
      --tests "com.nuvio.tv.core.usenet.*" `
      --tests "com.nuvio.tv.core.streams.StreamRankingEngineTest" `
      --tests "com.nuvio.tv.core.server.UsenetSourcesConfigServerTest" `
      --tests "com.nuvio.tv.core.plugin.PluginManagerRefreshTest" `
      --tests "com.nuvio.tv.data.mdblist.*" `
      --tests "com.nuvio.tv.data.repository.MDBListRepositoryTest" `
      --tests "com.nuvio.tv.ui.components.TvReorderListLayoutTest" `
      --tests "com.nuvio.tv.ui.util.RtlKeyUtilsTest" `
      --tests "com.nuvio.tv.ui.util.TextDirectionUtilsTest" `
      --tests "com.nuvio.tv.core.util.TextNormalizationTest" `
      --tests "com.nuvio.tv.core.tts.*" `
      --tests "com.nuvio.tv.ui.leanback.*" `
      --tests "com.nuvio.tv.ui.screens.home.ModernHome*" `
      --tests "com.nuvio.tv.ui.screens.home.HomeCatalogLazyPipelineTest" `
      --tests "com.nuvio.tv.ui.screens.home.HomePrefetchTriggerTest" `
      --tests "com.nuvio.tv.features.livetv.*" `
      --tests "com.nuvio.tv.ui.screens.player.Tts*" `
      --tests "com.nuvio.tv.ui.screens.player.PlaybackSpeedAwareAudioSinkTtsTest" `
      --tests "com.nuvio.tv.ui.screens.player.SubtitleTtsLifecycleAndPlaybackGateTest" `
      --tests "com.nuvio.tv.ui.screens.settings.PlaybackSettingsTorrServerMutualExclusionTest" `
      --tests "com.nuvio.tv.ui.screens.ambient.*"
    ```
  - **Danh sách Kiểm chứng Thủ công trên Android TV sau khi hoàn tất**:
    1. **Modern Home & Classic Home**: Bật/tắt công tắc mới *"Hiển thị nhãn Poster"* trên Modern Home (xác nhận tiêu đề hiện mượt dưới poster kể cả khi mở rộng backdrop, hàng TV vẫn tự động nhận diện poster ngang); kiểm tra cuộn nhanh D-pad không khựng; kiểm tra Hero hiển thị đầy đủ badge tuổi/trạng thái/IMDb/MDBList và tự chuyển slide.
    2. **Màn hình Chi tiết Phim Bộ**: Cuộn xuống hàng Tập phim sao cho Hero khuất khỏi màn hình, nhấn Lên từ Tab Mùa hoặc hàng Tập để xác nhận quay lại Hero trơn tru (`focusHeroFromOffscreen`); kiểm tra thời lượng tập phim hiển thị bản địa hóa Tiếng Việt và avatar diễn viên không lỗi ký tự.
    3. **Trình phát, Live TV DRM & Plugin ClearKey**: Kiểm tra kênh Live TV có Widevine/ClearKey vẫn chạy ổn định trên ExoPlayer; kiểm tra luồng Plugin/Stremio có `clearKeys` (ép trình phát nội bộ); kiểm tra chuyển tập liên tiếp (binge) hiển thị đúng Chapter mới; kiểm tra toàn bộ nút thanh điều khiển vẫn hiện trực tiếp và Google TTS + phiên âm EN→VI + Auto Stereo 2.0 hoạt động bình thường.
    4. **P2P / TorrServer / Bộ sưu tập**: Kiểm tra tùy chọn mới *"Chỉ bộ nhớ"* (RAM-only) trong Cài đặt P2P và xác nhận TorrServer vẫn phát không hiện hộp thoại P2P; kiểm tra sắp xếp & di chuyển trong Bộ sưu tập (`FolderDetailScreen`, `CollectionManagementScreen`) mượt và ổn định cuộn.
- **Giai đoạn 7 — Đóng gói Commit Merge & Báo cáo Nghiệm thu (`SYNC1201-10`)**:
  - Tạo commit merge sạch với thông điệp mô tả đầy đủ 56 PRs + 1 commit, 20 tệp xung đột, 8 hạng mục vá lỗi/thay thế/port nâng cấp và xuất báo cáo bằng chứng kiểm thử chi tiết gửi người dùng.
