# Báo Cáo Đồng Bộ `origin/dev` → `tet2` (06/12/2026 — Đợt 2)

**Ngày:** 06/12/2026
**Nhánh đích:** `tet2`
**Merge commit:** `67aabdb7549ca0cb16891efa613aa3baa649b38e`
**Kết quả:** Đã tích hợp toàn bộ **18 commit** (12 non-merge commits, 40 tệp) từ `origin/dev` (`2f7921834` → `94ed4ce87`); giải quyết sạch **6 tệp xung đột**; bảo toàn 100% tùy chỉnh của `tet2`; biên dịch sạch `FullDebug` & `PlaystoreDebug`; toàn bộ bộ test thuộc phạm vi đồng bộ đạt **100% PASS** (`BUILD SUCCESSFUL`). **Chưa push.**

---

## 1. Kết Quả Git

| Hạng mục | Giá trị |
|---|---|
| HEAD trước merge / Parent 1 | `85e8537bc` (`feat: add app build configuration with build.gradle.kts`) |
| `origin/dev` (trùng `upstream/dev`) / Parent 2 | `94ed4ce8750953ec0f14190cb1b46d1a7f6e7b4c` |
| Merge-base | `2f79218342d06bc72e6ce469e992675879f7a05b` |
| Nhánh dự phòng trước merge | `backup-tet2-before-merge-20261206-r2` → `85e8537bc` |
| Nhánh `dev` cục bộ | Đã fast-forward lên `94ed4ce8750953ec0f14190cb1b46d1a7f6e7b4c` |
| Kiểm tra tổ tiên (`is-ancestor`) | Đạt (`origin/dev` là ancestor của `HEAD`) |
| Xung đột trực tiếp (`CONFLICT`) | 6 tệp (đã giải quyết, 0 conflict marker) |
| Tệp auto-merge giao cắt đã kiểm toán | 11 tệp |

---

## 2. Các Nhóm Commit Mới Từ `origin/dev` (18 Commits)

1. **Direct URL Trailer Streams & Play Store Build Support (PR `#4815` — 7 commits)**:
   - Cho phép phát trực tiếp các trailer stream có URL trực tiếp (`meta.trailers` / `meta.trailerUrls`) từ addon ngay trong ứng dụng, kể cả trên biến thể `Playstore` (tách `AppFeaturePolicy.youTubeTrailerPlaybackEnabled` khỏi `AppFeaturePolicy.inAppTrailerPlaybackEnabled`).
   - Ưu tiên liệt kê direct URL trailers lên đầu ở bản Play Store, đặt tên legacy trailer từ stream khớp, đồng bộ thứ tự trailer list với hero và cập nhật mô tả trong cài đặt trailer.
   - Tệp chính: `AppFeaturePolicy.kt` (`full` & `playstore`), `Meta.kt`, `MetaPreview.kt`, `MetaResponseDto.kt`, `CatalogMapper.kt`, `MetaMapper.kt`, `MetadataFieldMappers.kt`, `TrailerService.kt`, `YouTubeStreamResolver.kt`, `StreamAutoPlaySelector.kt`, `MetaDetailsScreen.kt`, `MetaDetailsViewModel.kt`, `TrailerSection.kt`, `HomeViewModelPresentationPipeline.kt`, `PostPlayRecommendationController.kt`, `PostPlayRecommendationOverlay.kt`, `LayoutCardSettings.kt`, `LayoutDetailSettings.kt`.
2. **Siết Khớp Library Premieres & Thêm Nút Bật/Tắt Premiere và Ẩn Calendar (PR `#5062`)**:
   - Siết logic khớp tập premiere trong `CalendarPremieres.kt`, `CalendarTargets.kt`, `CalendarRepository.kt`, `HomeLibraryPremieres.kt`.
   - Thêm 2 tùy chọn mới trong `LayoutPreferenceDataStore` / `LayoutSettingsViewModel`: `showPremieresInCw` (hiển thị premieres trên Continue Watching) và `hideCalendar` (ẩn mục Calendar trên Sidebar & tự quay về Home nếu đang mở Calendar).
3. **Sửa Media3 Extractor cho Out-of-Band TX3G Cue Rỗng (PR `#5069`)**:
   - Cập nhật thư viện `app/libs/lib-extractor-release.aar`.
4. **Preload Nguồn Tập Tiếp Theo Trước Nút Skip Post-Credits (PR `#5063`)**:
   - Bổ sung `PlayerNextEpisodeRules.postCreditsSkipStartMs(...)` và kích hoạt preload nguồn tập tiếp theo sớm hơn khi credits có cảnh post-credits theo sau.
5. **Bản Địa Hóa (i18n) (PR `#5037`, `#5039`)**:
   - Chuẩn hóa toàn bộ khoảng trắng (thay non-breaking space `\u00A0` và tab lệch bằng 4 dấu cách chuẩn) cho tiếng Slovenia (`values-sl/strings.xml`).
   - Hoàn thiện và hiệu đính toàn bộ bản dịch tiếng Thụy Điển (`values-sv/strings.xml`), đồng thời thêm chuỗi mới ở `values/strings.xml` và `values-pl/strings.xml`.

---

## 3. Quyết Định Chi Tiết Cho 6 Tệp Xung Đột

| Tệp | Quyết định | Chi tiết giữ nguyên tùy chỉnh `tet2` & phần thay thế/hòa trộn từ `origin/dev` |
|---|---|---|
| `app/src/main/java/com/nuvio/tv/MainActivity.kt` | **Hòa trộn** | **Giữ nguyên 100%** tùy chỉnh `tet2`: `startupTab` (`StartupTab.HOME`), tách `hasChosenLayout` trong `layoutAndFeaturesFlow`, mục `LiveTv` (`showLiveTvInDrawer`, `strNavLiveTv`) trong `rootRoutes` và `drawerItems`. **Hòa trộn** `hideCalendar` từ `origin/dev`: thêm trường vào `MainUiPrefs`, gộp `combine(discoverLocation, hideCalendar, ::Pair)` trong `sidebarPrefsFlow` (giữ đúng 5 tham số typed của `combine` cùng `startupTab`), giữ `LaunchedEffect(hideCalendar, currentRoute)` và đưa `hideCalendar` vào `remember` keys của `rootRoutes` và `drawerItems`. |
| `app/src/main/java/com/nuvio/tv/ui/screens/detail/TrailerSection.kt` | **Hòa trộn (Giữ kiến trúc `tet2`)** | **Giữ nguyên 100%** kiến trúc **`LeanbackNativeRow` / `LeanbackCardItem.Poster`** tối ưu TV của `tet2` (không quay lại Compose `LazyRow`/`TrailerListItem` của `origin/dev`). **Bổ sung đầy đủ** tính năng direct-URL trailer từ PR `#4815`: thêm tham số `fallbackThumbnail: String? = null`, import `AppFeaturePolicy`, sắp xếp `orderedTrailers` ưu tiên direct URL trên bản không bật YouTube, dùng khóa `trailer.playbackKey` (khớp với `MetaDetailsScreen.kt`), chọn ảnh `ytId -> trailer.thumbnail -> fallbackThumbnail` và truyền thêm `fallbackImageUrl = fallbackThumbnail`. |
| `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerMetadata.kt` | **Hòa trộn nâng cấp** | **Giữ nguyên 100%** cơ chế preload nâng cao của `tet2`: theo dõi bằng `nextEpisodePreloadVideoId` (thay cho cờ `nextEpisodePreloadTriggered` đã xóa trên `tet2`), preload sớm trong cửa sổ 10 phút (`NEXT_EPISODE_PRELOAD_LEAD_MS`), cùng đầy đủ điều kiện bảo vệ (`error.isNullOrBlank()`, `!postPlayDismissedForCurrentEpisode`, `preloadEpisode?.hasAired == true`, `!isPlayingDiscExtra()`). **Tích hợp thêm** điều kiện từ PR `#5063` (`shouldPreloadByCard` và `shouldPreloadByPostCreditsSkip` dùng `PlayerNextEpisodeRules.postCreditsSkipStartMs`) theo dạng short-circuit khi chưa vào cửa sổ 10 phút, và xóa khối trùng lặp phía dưới từ `origin/dev`. |
| `app/src/main/java/com/nuvio/tv/ui/screens/settings/LayoutHomeSettings.kt` | **Hòa trộn** | **Giữ nguyên** `StartupTabRow` của `tet2` và **thêm liền kề** `SettingsToggleRow` cho `layout_hide_calendar` của `origin/dev`. |
| `app/src/main/res/values-sl/strings.xml` | **Hòa trộn (Thay thế phần bản dịch/định dạng tốt hơn)** | **Giữ nguyên** `<string name="app_name">Nuvio TV</string>` của `tet2`. **Thay thế** phần khoảng trắng non-breaking space bị lệch bằng bản chuẩn hóa 4 dấu cách sạch của `origin/dev` và khôi phục các khóa chuỗi P2P (`essential_p2p_streams*`, `p2p_consent_*`, `settings_p2p_*`, `p2p_download_*`) cho khớp với `values/strings.xml` đang tồn tại trên `tet2`. |
| `app/src/main/res/values-sv/strings.xml` | **Hòa trộn (Thay thế bản dịch đầy đủ hơn)** | **Giữ nguyên** `<string name="app_name">Nuvio TV</string>` của `tet2`. **Nhận** chuỗi mới `tv_channel_continue_watching` và bộ bản dịch tiếng Thụy Điển đầy đủ, chuẩn hơn cho nhóm chuỗi P2P/torrent từ `origin/dev` (thay cho 2 dòng cũ trên `tet2` còn bị thiếu toàn bộ khóa cấu hình P2P/cache). |

---

## 4. Kiểm Toán 11 Tệp Auto-Merge Giao Cắt

- `StreamAutoPlaySelector.kt` & `StreamAutoPlaySelectorTest.kt`: chỉ cập nhật `AppFeaturePolicy.inAppTrailerPlaybackEnabled` → `AppFeaturePolicy.youTubeTrailerPlaybackEnabled` cho nhánh resolve YouTube ID; bảo toàn 100% logic chọn stream tùy chỉnh của `tet2`.
- `LayoutPreferenceDataStore.kt` & `LayoutSettingsViewModel.kt`: thêm `showPremieresInCw` và `hideCalendar` sạch sẽ, không đụng các preference tùy chỉnh của `tet2` (`startupTab`, `cardDepthStyle`, `gpuOffscreenCompositingEnabled`, v.v.).
- `LayoutDetailSettings.kt`: đổi subtitle autoplay trailer cho bản direct-only và ẩn 4K/subtitles YouTube khi tắt `youTubeTrailerPlaybackEnabled`; giữ nguyên các mục detail tùy chỉnh của `tet2`.
- `TrailerService.kt`, `MetaDetailsScreen.kt`, `MetaDetailsViewModel.kt`, `HomeViewModelPresentationPipeline.kt`: nối đầy đủ `trailerUrls` / `playbackKey` / `fallbackThumbnail = meta.backdropUrl` mà vẫn giữ nguyên toàn bộ Leanback rows, focus navigation, TMDB enrichment và cold-start optimizations của `tet2`.
- `values/strings.xml` & `values-pl/strings.xml`: giữ nguyên `app_name = Nuvio TV`, thêm sạch các chuỗi mới của Calendar/Premiere/Direct Trailer.

---

## 5. Bằng Chứng Kiểm Chứng

- **Quét conflict marker (`app/`)**: **0** kết quả.
- **Quét XML toàn cục (`app/src/main/res/values*/*.xml`)**: `Scanned 194 XML files, errs=0, dups=0`.
- **Biên dịch đa biến thể**:
  - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:mergeFullDebugResources --console=plain` → **`BUILD SUCCESSFUL`** (0 lỗi).
- **Unit Tests (`:app:testFullDebugUnitTest`)**:
  - Chạy bộ test thuộc phạm vi đồng bộ (`Calendar*`, `StreamAutoPlaySelectorTest`, `NextEpisodeAutoPlaySelectorTest`, `MetaMapperTest`, `HomeLibraryPremieresTest`, `PlayerNextEpisodeRulesTest`, `AmbientTrailerResolverTest`) → **`BUILD SUCCESSFUL`** (100% PASS).
  - Chạy mở rộng gồm toàn bộ `com.nuvio.tv.core.player.*` và `com.nuvio.tv.ui.screens.detail.*`: **632 / 634 PASS** (2 test fail thuộc `NextEpisodeSourceMatcherTest` tại dòng 238 & 333 — là tệp tùy chỉnh pre-existing của `tet2` từ commit `8e3aa008e`, hoàn toàn không bị tác động bởi 40 tệp từ `origin/dev`).
- **Trạng thái Git**: Đã tạo merge commit `67aabdb75` trên nhánh `tet2`; **chưa push**.
