# Kế Hoạch Đồng Bộ `origin/dev` → `tet2` (03/12/2026 – 06/12/2026)

> [!IMPORTANT]
> **Phạm vi đã chốt:** Hợp nhất toàn bộ **77 commit** mới nhất từ `origin/dev` (đồng bộ 100% với `upstream/dev` tại `2f79218342d06bc72e6ce469e992675879f7a05b`, giai đoạn 03/12/2026 – 06/12/2026) sang nhánh `tet2` bằng merge commit (`--no-ff`), có nhánh backup trước khi merge. Bảo toàn toàn bộ tùy chỉnh riêng của `tet2`; chỉ thay thế hoặc hòa trộn logic mới khi cải tiến tốt hơn và **báo cáo chi tiết quyết định theo từng tệp/nhóm thay đổi**.

> [!WARNING]
> **Cảnh báo rủi ro kỹ thuật trọng yếu đã phát hiện trước khi merge:**
> 1. **4 tệp xung đột trực tiếp (`CONFLICT`)** được xác nhận bởi mô phỏng `git merge-tree`: `app/build.gradle.kts`, `ContinueWatchingSection.kt`, `HomeViewModelContinueWatching.kt`, và `values-fr/strings.xml`.
> 2. **Lỗi biên dịch ẩn ngoài vùng conflict (`HomeCatalogLazyPipelineTest.kt`)**: `origin/dev` thêm tham số `calendarRepository` vào constructor `HomeViewModel`, đã cập nhật 3 test upstream nhưng chưa cập nhật test riêng của `tet2` (`HomeCatalogLazyPipelineTest.kt`). Ngoài ra `MetaRepository` có thêm hàm `suspend fun getEpisodeSchedule(...)` — cần kiểm tra toàn bộ fake/stub `: MetaRepository` trong test của `tet2`.
> 3. **23 tệp auto-merge giao cắt** (bao gồm `MainActivity.kt`, `NetworkModule.kt`, `LayoutPreferenceDataStore.kt`, `StreamRepositoryImpl.kt`, `NuvioNavHost.kt`, `Screen.kt`, nhóm Home/Player/Search/Settings và 6 tệp `strings.xml`): bắt buộc audit ngữ nghĩa sau merge để không mất tùy chỉnh `tet2` (Native Sidebar, Live TV, Leanback 60fps, TTS, TorrServer, cold-start optimizations) và không phát sinh trùng khóa XML AAPT2.
> 4. **Đợt này không thay đổi `native/usenet/prebuilt/manifest.json`**, nên không cần tải lại `.so` prebuilt, nhưng có cập nhật lớn `baseline-prof.txt` / `startup-prof.txt` (+13.124 dòng) từ PR #5006 cần ghi nhận rõ.

---

## 1. Mục tiêu và tiêu chí nghiệm thu

1. Đồng bộ đầy đủ 77 commit từ `origin/dev` (`feb23fefc..2f7921834`) sang `tet2`, đồng thời fast-forward nhánh cục bộ `dev` lên `2f7921834` (nếu cần đồng bộ tham chiếu).
2. Giải quyết triệt để 4 tệp conflict và vá mọi vỡ signature ở test/tầng tùy chỉnh `tet2`.
3. Giữ nguyên 100% tùy chỉnh cốt lõi của `tet2`: phiên bản `versionCode = 1234` / `versionName = "1.8.10"`, cấu hình build/signing/MPV/FFmpeg/Libdovi, tên app `Nuvio TV`, Native Sidebar, Live TV/IPTV, Leanback Native rows, Ambient Mode, Offline Google TTS & phiên âm EN→VI, TorrServer, tối ưu cold-start (`debounce = 0L` cho lượt CW đầu).
4. Áp dụng chọn lọc các cải tiến chất lượng cao từ `origin/dev` (Episode Calendar, Continue Watching Library Premieres, Usenet/Media Server Formatter Templates, gỡ IMDb Tapframe dùng thẳng SeriesGraph, BDAV Open-GOP non-IDR keyframes + DTS-HD, Trakt/MDBList/Simkl resume theo thời lượng thực của stream, sửa con trỏ ô tìm kiếm, sửa badge `bingeGroup`, đa ngôn ngữ i18n) và ghi báo cáo chi tiết từng hạng mục giữ / hòa trộn / thay thế.
5. Không tự động `git push` trước khi người dùng duyệt kết quả.

**Tiêu chí nghiệm thu:**
- Có backup branch `backup-tet2-before-merge-20261206` trỏ đúng `HEAD` trước merge (`d18fa2103`).
- `0` conflict marker, `0` tệp unmerged, `0` khóa XML trùng lặp trên toàn bộ `app/src/main/res/values*/*.xml`.
- Biên dịch thành công cả 2 flavor: `:app:compileFullDebugKotlin`, `:app:compilePlaystoreDebugKotlin`, `:app:compileFullDebugUnitTestKotlin`, `:app:mergeFullDebugResources`.
- Toàn bộ unit test mới (Calendar, Premieres, Usenet/Server Formatter, BDAV, Percent Resume, Badge Rules) và bộ test cốt lõi của `tet2` (Home/CW, TTS, Live TV, Leanback) đều PASS.
- Xuất báo cáo chi tiết tại `docs/merges/2026-12-06-origin-dev-sync-report.md` liệt kê từng PR/nhóm commit, từng tệp conflict/auto-merge, quyết định giữ/hòa trộn/thay thế, lý do và bằng chứng kiểm chứng.

---

## 2. Hiện trạng khảo sát (Discovery & Terrain Analysis)

| Hạng mục | Giá trị tại thời điểm lập kế hoạch (06/12/2026) |
|---|---|
| Nhánh hiện tại | `tet2` tại `d18fa2103b725e91949225ec698e05e37bba776c` (`test` — nâng `versionCode` 1233→1234, `versionName` 1.8.9→1.8.10) |
| Working tree | Sạch (`git status --short` rỗng) |
| Nhánh nguồn | `origin/dev` và `upstream/dev` trùng khớp tại `2f79218342d06bc72e6ce469e992675879f7a05b` (PR #5057) |
| Nhánh cục bộ `dev` | Đang dừng ở `47ab676ed4bbd1066ddc4eaa02aaa7c1ca26b951` (cũ hơn `origin/dev`) |
| Merge-base (`tet2` ↔ `origin/dev`) | `feb23fefc9b1e5eea08446869bc66aa7865157ad` (PR #5003 — đúng điểm đồng bộ đợt 2 ngày 03/12/2026) |
| Tổng delta | **77 commits**, **142 files changed** (`+21.150 / -759` dòng) |
| Mô phỏng `git merge-tree` | Tree `be4af12a2256d5987c097e819d2c020cb70a8663`, exit `1` — **4 tệp `CONFLICT (content)`** |
| Tổng tệp giao nhau (`ours` ∩ `theirs`) | **27 tệp** (4 conflict + 23 auto-merge cần audit ngữ nghĩa) |

---

## 3. Phân nhóm 77 commit từ `origin/dev` (`feb23fefc..2f7921834`)

| Nhóm tính năng | PR / Commit tiêu biểu | Phạm vi tệp chính | Đánh giá tích hợp |
|---|---|---|---|
| **1. Episode Calendar (Lịch phát sóng tập phim)** | PR `#4945` (`4ea044dfb` và chuỗi commit `9056c26e9`..`d46ee2c64`) | `core/calendar/*`, `data/local/CalendarStore.kt`, `SupabaseCalendarRemoteDataSource.kt`, `ui/screens/calendar/*`, `MainActivity.kt`, `Screen.kt`, `NuvioNavHost.kt`, `LayoutPreferenceDataStore.kt`, `MetaRepository*`, `NetworkSettingsScreen.kt` | **Nhận đầy đủ** — tính năng mới độc lập, kiểm toán kỹ vị trí tab `Calendar` trong Native Sidebar của `tet2` và cập nhật fake `MetaRepository` trong test. |
| **2. Continue Watching Library Premieres & Blur Fix** | PR `#4993` (`21aafa3ec`, `6ecf6c654`, `d3e3349b5`) | `HomeLibraryPremieres.kt`, `HomeScreen.kt`, `HomeUiState.kt`, `HomeViewModel.kt`, `ModernHomeModels.kt`, `ContinueWatchingSection.kt`, `AirDateUtils.kt` | **Hòa trộn** — nhận logic premieres + fix không làm mờ series artwork, bảo toàn tùy chỉnh UI/card của `tet2`, cập nhật `HomeCatalogLazyPipelineTest.kt`. |
| **3. Usenet & Media Server Formatter Templates** | PR `#4823` (`399ea1175`, `6774a62e1`, `5faa3f23e`, `d07346871`, `a5d94c43a`) | `DebridStreamFormatter*.kt`, `DebridFormatterConfigServer/WebPage.kt`, `ReleaseNameValues.kt`, `BuiltInUsenetService.kt`, `UsenetResultValues.kt`, `ServerModels/Streams.kt`, `StreamRepositoryImpl.kt`, `DebridSettings*`, `UsenetSourcesCard.kt` | **Nhận đầy đủ** — cho phép định dạng kết quả Usenet/Media Server bằng template Debrid ngay cả khi tắt Debrid; kiểm tra không phá tùy chỉnh stream của `tet2`. |
| **4. Gỡ IMDb Tapframe → Dùng thẳng SeriesGraph** | PR `#5004` (`e659a1155`, `5af009b47`) | `app/build.gradle.kts`, `NetworkModule.kt`, `SeriesGraphApi.kt`, `ImdbEpisodeRatingsRepository.kt` | **Thay thế (báo cáo rõ)** — gọn hơn, bỏ endpoint Tapframe chết/dư thừa; kiểm tra 0 tham chiếu dead-code còn sót trong `tet2`. |
| **5. Playback: BDAV Open-GOP + DTS-HD & Percent Resume** | PR `#5057` (`2f7921834`), PR `#5031` (`68ef2905c`), PR `#5027` (`3cfcb154f`) | `BdavDtsHdReader.kt`, `PlayerMediaSourceFactory.kt`, `PlayerPercentResume.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerObservers.kt` | **Hòa trộn / Nhận đầy đủ** — sửa lỗi seek/audio switch trên Blu-ray H.264 Open-GOP & DTS-HD và sửa resume Trakt/MDBList/Simkl theo thời lượng thực của stream; bảo toàn toàn bộ tùy chỉnh DRM/IPTV/TTS/MPV của `tet2`. |
| **6. Stream Badge `bingeGroup` & Search Cursor Fix** | PR `#4762` (`93a011ad3`), PR `#5018` (`fe7dcc03a`) | `StreamBadgeRules.kt`, `SearchScreen.kt` | **Nhận đầy đủ** — sửa nhận diện badge theo `behaviorHints.bingeGroup` và giữ con trỏ cuối ô tìm kiếm khi `LazyColumn` tái tạo item. |
| **7. Baseline & Startup Profiles + Benchmark Locale** | PR `#5006` (`581b361ba`), `39b968bfb`, `0d829dc03` | `baseline-prof.txt`, `startup-prof.txt`, `baselineprofile/*` | **Nhận có đánh giá** — chấp nhận profile mới cho các đường dẫn lõi của app (hợp lệ trên ART, không crash), ghi nhận trong báo cáo rằng các class riêng của `tet2` chưa có trong profile này. |
| **8. Tài liệu & Bản địa hóa i18n (10+ ngôn ngữ)** | PR `#4939`, `#5013`, `#5015`, `#5016`, `#5020`, `#5021`, `#5023`, `#5026`, `#5044`, `#5045`, `#5046`, `9ba270d60` | `.github/*`, `CONTRIBUTING.md`, `BUILT_IN_USENET.md`, `values-{ar,b+es+419,el,fr,hr,hu,it,pl,sk,vi}/*`, `values/*` | **Hòa trộn** — nhận toàn bộ bản dịch mới, giữ `app_name = Nuvio TV`, giữ `formatted="false"` chống lỗi AAPT2 ở `values-fr`, giữ chuỗi tùy chỉnh `tet2` ở `values`/`values-vi`. |

---

## 4. Chiến lược xử lý chi tiết 4 tệp xung đột trực tiếp (`CONFLICT`)

| # | Tệp xung đột | Nguyên nhân conflict | Quyết định & hướng xử lý chính xác |
|---|---|---|---|
| 1 | [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts) | `origin/dev` nâng `versionCode` `1083→1084` (`1.2.0-beta.5`) và xóa 3 dòng `IMDB_TAPFRAME_API_BASE_URL` (PR #5004); `tet2` đang ở `versionCode = 1234` / `versionName = "1.8.10"` (commit `d18fa2103`) cùng nhiều cấu hình build/signing/MPV/native riêng. | **Hòa trộn:** Giữ nguyên `versionCode = 1234`, `versionName = "1.8.10"` và 100% cấu hình build riêng của `tet2`. **Áp dụng** việc gỡ 3 dòng `IMDB_TAPFRAME_API_BASE_URL` (defaultConfig, debug, release) khớp với PR #5004 sau khi xác nhận 0 tham chiếu còn lại. |
| 2 | [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt) | `origin/dev` thêm `CwPremiereBadgeColor`, kiểm tra không blur series artwork trong `continueWatchingShouldBlur`, tham số `showAiredBadge: Boolean = true`, và nhánh `info.isPremiere` trong `ContinueWatchingCard`; `tet2` có tùy chỉnh layout/style/card hiệu năng riêng trên file này. | **Hòa trộn cẩn trọng:** Giữ nguyên cấu trúc card, tối ưu render và style riêng của `tet2` (đồng thời kiểm tra tương thích với `GridContinueWatchingSection.kt`); cấy đầy đủ 4 bổ sung mới từ `origin/dev` (`CwPremiereBadgeColor`, `CwNewSeasonBadgeColor` `internal`, guard `seriesArtwork` trong `continueWatchingShouldBlur`, `showAiredBadge` & nhánh `isPremiere`). |
| 3 | [HomeViewModelContinueWatching.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelContinueWatching.kt) | `origin/dev` chuyển `formatEpisodeAirDateLabel` sang `com.nuvio.tv.ui.util.AirDateUtils` và thêm import tương ứng; `tet2` đã xóa import `Video` thừa ngay sát vị trí đó và giữ tối ưu cold-start `debounce { if (_initialCwResolved.value) CW_PROGRESS_DEBOUNCE_MS else 0L }`. | **Hòa trộn sạch:** Nhận import `formatEpisodeAirDateLabel` từ `AirDateUtils` và xóa hàm private trùng lặp; giữ nguyên tối ưu cold-start `debounce = 0L` và dọn import thừa của `tet2`. |
| 4 | [values-fr/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-fr/strings.xml) | PR #5045 sửa dấu câu tiếng Pháp trên ~916 dòng; `tet2` tùy chỉnh `app_name` = `Nuvio TV` và thêm `formatted="false"` cho 2 chuỗi có ký tự `%` (`supporters_contributors_donation_progress_remaining`, `playback_cache_info_auto`) để vượt AAPT2. | **Hòa trộn:** Nhận toàn bộ cập nhật dịch thuật/dấu câu tiếng Pháp của PR #5045, nhưng **giữ `app_name = Nuvio TV`** và **giữ `formatted="false"`** trên các chuỗi chứa `%` không phải format specifier (xác minh bằng `mergeFullDebugResources`). |

---

## 5. Danh mục kiểm toán 23 tệp auto-merge giao cắt & điểm vỡ ngữ nghĩa ẩn

### A. 23 tệp auto-merge giao cắt cần audit sau merge
1. **Shell & Navigation (`MainActivity.kt`, `NuvioNavHost.kt`, `Screen.kt`, `LayoutPreferenceDataStore.kt`)**:
   - Kiểm tra `Screen.Calendar` được chèn đúng vào Native Sidebar của `tet2` (không đè lên Live TV / Ambient / focus order và giữ nguyên `isRtlLayout()` + Legacy Blur của `tet2`).
   - Kiểm tra `calendarViewMode` trong `LayoutPreferenceDataStore.kt` không ảnh hưởng các preference tùy chỉnh của `tet2`.
2. **DI & Repository (`NetworkModule.kt`, `StreamRepositoryImpl.kt`)**:
   - Xác nhận `NetworkModule.kt` gỡ `ImdbTapframeApi` sạch nhưng vẫn giữ `Dispatcher(32/12)`, `ArcDns`, và mọi provider riêng của `tet2`.
   - Xác nhận `StreamRepositoryImpl.kt` truyền `debridSettings` vào `serverStreams.sources(...)` & `builtInUsenetService.search(...)` mà vẫn bảo toàn logic nguồn phát/plugin/TorrServer của `tet2`.
3. **Home & Continue Watching (`HomeScreen.kt`, `HomeUiState.kt`, `HomeViewModel.kt`, `ModernHomeModels.kt`)**:
   - Xác nhận `refreshLibraryPremieresIfStale()`, `observeLibraryPremiereRefresh()`, `calendarRepository`, `isPremiere` được nối đúng mà không ảnh hưởng tối ưu khởi động, Leanback rows, hay trailer tự động của `tet2`.
4. **Player (`PlayerMediaSourceFactory.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerObservers.kt`)**:
   - Kiểm tra `BDAV_TS_PAYLOAD_READER_FLAGS` không làm mất cấu hình Live TV/DRM/ClearKey/PerformanceHelper trong `PlayerMediaSourceFactory.kt`.
   - Kiểm tra `isPercentOnlyResume()` không xung đột với luồng MPV headers/TTS/stats/failover của `tet2`.
5. **Search & Settings (`SearchScreen.kt`, `DebridSettingsScreen.kt`, `NetworkSettingsScreen.kt`)**:
   - Xác nhận fix `TextFieldValue` con trỏ ô tìm kiếm trong `SearchScreen.kt` tương thích với search addon settings (`a2ab8959e`) và D-pad/Leanback của `tet2`.
   - Xác nhận `DebridSettingsScreen.kt` (bật cấu hình formatter kể cả khi tắt Debrid + toggle `debrid_format_server_results`) và `NetworkSettingsScreen.kt` (`calendarRepository().expireAll()`) giữ nguyên các mục cài đặt riêng của `tet2`.
6. **Resources (`values/strings.xml`, `values-vi/strings.xml`, `values-it/strings.xml`, `values-pl/strings.xml`, `values-sk/strings.xml`)**:
   - Quét 0 khóa XML trùng, 0 lỗi AAPT2 format specifier, giữ `app_name = Nuvio TV` và 100% chuỗi tùy chỉnh của `tet2`.
7. **Tests (`StreamRepositoryPluginIsolationTest.kt`, `HomeEnrichmentRetryTest.kt`)**:
   - Xác minh không mất test case nào của `tet2`.

### B. Điểm vỡ ngữ nghĩa ẩn ngoài danh sách giao cắt (bắt buộc xử lý)
- **`app/src/test/java/com/nuvio/tv/ui/screens/home/HomeCatalogLazyPipelineTest.kt`**: Tệp test riêng của `tet2` khởi tạo `HomeViewModel(...)` trực tiếp → phải truyền thêm `calendarRepository = mockk(relaxed = true)` để biên dịch unit test thành công.
- **Các fake/stub `: MetaRepository` trong `app/src/test`** (`MetaRepositoryAddonCacheTest.kt`, `MetaRepositoryCandidateTypeTest.kt`, `MetaRepositoryNotFoundClassificationTest.kt`, `MetaRepositoryPreferredAddonTypeTest.kt`, v.v.): kiểm tra và bổ sung `override suspend fun getEpisodeSchedule(...)` nếu có class nào chưa implement.
- **`GridContinueWatchingSection.kt` và các Leanback CW adapter (nếu có)**: kiểm tra xem có cần truyền/hiển thị badge `isPremiere` hay gọi `continueWatchingShouldBlur` đồng bộ với `ContinueWatchingSection.kt` hay không; ghi nhận rõ nếu cần port nhẹ hoặc giữ nguyên.

---

## 6. Lộ trình thực thi (Phase-by-Phase Breakdown)

```mermaid
flowchart TD
    A["Phase 1: Xác nhận ref, tạo backup & khởi tạo merge"] --> B["Phase 2: Giải quyết 4 tệp CONFLICT trực tiếp"]
    B --> C["Phase 3: Audit 23 tệp auto-merge & vá lỗi ngữ nghĩa ẩn"]
    C --> D["Phase 4: Quét XML AAPT2 & biên dịch đa flavor"]
    D --> E["Phase 5: Chạy Unit Tests upstream + cốt lõi tet2"]
    E --> F["Phase 6: Smoke test (nếu có thiết bị) & chốt merge commit"]
    F --> G["Phase 7: Cập nhật task.md & xuất báo cáo chi tiết"]
```

### Phase 1 — Xác nhận nguồn, sao lưu và khởi tạo merge
1. Xác nhận đang đứng ở `tet2`, `git status --short` sạch và fetch lại `origin/dev` để chắc chắn không có commit mới hơn `2f7921834` (nếu có thì cập nhật lại phạm vi trước khi tiếp tục).
2. Tạo nhánh dự phòng `backup-tet2-before-merge-20261206` tại `d18fa2103`.
3. Fast-forward nhánh cục bộ `dev` lên `origin/dev` (không checkout nếu không cần, dùng `git branch -f dev origin/dev`) để đồng bộ tham chiếu cục bộ.
4. Chạy `git merge --no-commit --no-ff origin/dev` và đối chiếu khớp đúng 4 tệp conflict.

### Phase 2 — Phẫu thuật giải quyết 4 tệp xung đột trực tiếp
1. Xử lý `app/build.gradle.kts` (giữ version `1234` / `1.8.10` + cấu hình `tet2`, gỡ 3 dòng `IMDB_TAPFRAME_API_BASE_URL`).
2. Xử lý `ContinueWatchingSection.kt` (hòa trộn `isPremiere`, `CwPremiereBadgeColor`, `continueWatchingShouldBlur`, `showAiredBadge` vào cấu trúc card tối ưu của `tet2`).
3. Xử lý `HomeViewModelContinueWatching.kt` (nhận `formatEpisodeAirDateLabel` từ `AirDateUtils`, giữ cold-start `debounce = 0L` của `tet2`).
4. Xử lý `values-fr/strings.xml` (nhận bản dịch PR #5045, giữ `app_name = Nuvio TV` và `formatted="false"`).

### Phase 3 — Kiểm toán 23 tệp auto-merge & vá lỗi ngữ nghĩa ẩn
1. Rà diff sau merge của toàn bộ 23 tệp auto-merge giao cắt (đặc biệt `MainActivity.kt`, `NetworkModule.kt`, `PlayerMediaSourceFactory.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerObservers.kt`, `SearchScreen.kt`, `StreamRepositoryImpl.kt`, `values-vi/strings.xml`, `values/strings.xml`).
2. Cập nhật `HomeCatalogLazyPipelineTest.kt` (thêm `calendarRepository`) và kiểm tra mọi fake `: MetaRepository`, `BuiltInUsenetService`, `ServerStreams` trong `app/src/test`.
3. Kiểm tra 0 tham chiếu dead-code tới `IMDB_TAPFRAME_API_BASE_URL` / `ImdbTapframeApi`.
4. Kiểm tra tính đồng bộ của `GridContinueWatchingSection.kt` với `ContinueWatchingCard`.

### Phase 4 — Quét tài nguyên XML & biên dịch đa flavor
1. Chạy script kiểm tra toàn bộ `app/src/main/res/values*/*.xml`: 0 conflict marker, 0 trùng khóa XML, 0 lỗi cú pháp.
2. Chạy biên dịch đa flavor:
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:mergeFullDebugResources`
3. Ghi nhận và sửa ngay nếu có lỗi biên dịch hoặc cảnh báo nghiêm trọng.

### Phase 5 — Kiểm thử tự động (Unit Tests)
Chạy `:app:testFullDebugUnitTest` bao phủ toàn bộ nhóm chịu ảnh hưởng:
- **Upstream mới**: `com.nuvio.tv.core.calendar.*`, `com.nuvio.tv.data.local.CalendarStoreTest`, `com.nuvio.tv.ui.screens.calendar.*`, `com.nuvio.tv.ui.screens.home.HomeLibraryPremieresTest`, `com.nuvio.tv.ui.components.ContinueWatchingImageModelTest`, `com.nuvio.tv.core.debrid.*`, `com.nuvio.tv.core.usenet.*`, `com.nuvio.tv.data.mediaserver.*`, `com.nuvio.tv.data.remote.dto.MetaScheduleResponseDtoTest`, `com.nuvio.tv.data.remote.supabase.CalendarSyncContractTest`, `com.nuvio.tv.data.repository.MetaRepositoryEpisodeScheduleTest`, `com.nuvio.tv.data.repository.StreamRepositoryPluginIsolationTest`, `com.nuvio.tv.ui.screens.player.BdavDtsHdReaderTest`, `com.nuvio.tv.ui.screens.player.PlayerPercentResumeTest`.
- **Cốt lõi `tet2`**: `com.nuvio.tv.ui.screens.home.HomeCatalogLazyPipelineTest`, `com.nuvio.tv.ui.screens.home.HomeEnrichment*`, `com.nuvio.tv.ui.screens.home.HomePosterWatchedTest`, `com.nuvio.tv.core.tts.*`, `com.nuvio.tv.features.livetv.*`.

### Phase 6 — Smoke test thủ công (khi có thiết bị Android TV)
- Kiểm tra mở app `tet2`: Native Sidebar hiển thị mục **Calendar** hài hòa cùng Live TV / Settings, điều hướng D-pad mượt, mở được cả Agenda view & Month view.
- Kiểm tra hàng Continue Watching: hiển thị badge **Premiere** đúng màu, không blur series artwork, vẫn giữ style card của `tet2`.
- Kiểm tra tìm kiếm: gõ từ khóa, cuộn xuống kết quả rồi cuộn ngược lên ô tìm kiếm → con trỏ ở cuối từ khóa.
- Kiểm tra phát phim Blu-ray/TS (BDAV) hoặc stream có Trakt/Simkl resume theo % và kiểm tra Live TV/TTS không hồi quy.
- Nếu môi trường không kết nối thiết bị (`adb devices` trống), ghi rõ trạng thái pending trong báo cáo.

### Phase 7 — Chốt merge commit & báo cáo chi tiết
1. Xác minh `git diff --cached --check`, 0 conflict marker, giữ các tài liệu kế hoạch/báo cáo ngoài merge commit.
2. Tạo merge commit chuẩn trên `tet2` (parent 1 = `d18fa2103`, parent 2 = `2f7921834`).
3. Xuất báo cáo chi tiết bằng Tiếng Việt tại `docs/merges/2026-12-06-origin-dev-sync-report.md`, cập nhật `task.md`, `PLAN-sync-origin-dev-2026-12-06.md` (và `ERRORS.md` nếu gặp lỗi cần học). Tạo commit `docs:` riêng; **không tự push**.

---

## 7. Phân bổ tác vụ (Surgical Task Distribution)

| ID | Tác vụ | Vai trò chuyên môn | Phụ thuộc |
|---|---|---|---|
| `SYNC1206-01` | Xác nhận ref `origin/dev`, tạo nhánh `backup-tet2-before-merge-20261206`, đồng bộ `dev` cục bộ và khởi tạo `git merge --no-commit --no-ff origin/dev` | Git Release Architect | — |
| `SYNC1206-02` | Giải quyết xung đột `app/build.gradle.kts` & `values-fr/strings.xml` (giữ version `1234`/`1.8.10`, `Nuvio TV`, `formatted="false"`; gỡ `IMDB_TAPFRAME_API_BASE_URL`) | Build & Localization Specialist | `01` |
| `SYNC1206-03` | Giải quyết xung đột `ContinueWatchingSection.kt` & `HomeViewModelContinueWatching.kt` (hòa trộn Premieres/blur/AirDateUtils với tối ưu card & cold-start `tet2`) | Home & TV UI Engineer | `01` |
| `SYNC1206-04` | Kiểm toán toàn bộ 23 tệp auto-merge giao cắt (Sidebar/Calendar, DI/Network, Player BDAV/Resume, Search, Settings, `strings.xml`) & kiểm tra 0 dead-code Tapframe | Architecture & Merge Audit Inspector | `02`, `03` |
| `SYNC1206-05` | Vá lỗi ngữ nghĩa ẩn trên test/call-site của `tet2` (`HomeCatalogLazyPipelineTest.kt`, fake `: MetaRepository`, đối chiếu `GridContinueWatchingSection.kt`) | Test & Integration Engineer | `03`, `04` |
| `SYNC1206-06` | Quét 0 trùng khóa XML toàn cục & biên dịch đa flavor (`FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`, `mergeFullDebugResources`) | Build Verification Engineer | `05` |
| `SYNC1206-07` | Chạy bộ Unit Tests cho toàn bộ tính năng mới từ `origin/dev` và nhóm test cốt lõi của `tet2` | QA & Verification Engineer | `06` |
| `SYNC1206-08` | Kiểm tra thiết bị smoke test, đóng gói merge commit sạch trên `tet2`, cập nhật `task.md` và xuất báo cáo chi tiết `docs/merges/2026-12-06-origin-dev-sync-report.md` (không push) | Release Coordinator | `07` |
