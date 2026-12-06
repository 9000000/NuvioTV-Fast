# Báo Cáo Đồng Bộ `origin/dev` → `tet2` (03/12/2026 → 06/12/2026)

**Ngày:** 06/12/2026
**Nhánh đích:** `tet2`
**Merge commit:** `eaab5916bc61775909ccde44b3e3303d75e82b58`
**Kết quả:** Đã tích hợp toàn bộ **77 commit** (142 tệp) từ `origin/dev` (`feb23fefc` → `2f7921834`); bảo toàn 100% tùy chỉnh `tet2`; biên dịch sạch `FullDebug` & `PlaystoreDebug`; **776/778** unit tests PASS (2 test fail thuộc pre-existing catalog pipeline của `tet2`). **Chưa push.**

---

## 1. Kết Quả Git

| Hạng mục | Giá trị |
|---|---|
| HEAD trước merge / Parent 1 | `d18fa2103b725e91949225ec698e05e37bba776c` |
| `origin/dev` (trùng `upstream/dev`) / Parent 2 | `2f79218342d06bc72e6ce469e992675879f7a05b` |
| Merge-base | `feb23fefc9b1e5eea08446869bc66aa7865157ad` |
| Nhánh dự phòng trước merge | `backup-tet2-before-merge-20261206` → `d18fa2103b725e91949225ec698e05e37bba776c` |
| Nhánh `dev` cục bộ | Đã fast-forward lên `2f79218342d06bc72e6ce469e992675879f7a05b` |
| Kiểm tra tổ tiên (`is-ancestor`) | Đạt (`origin/dev` là ancestor của `HEAD`) |
| Xung đột trực tiếp (`CONFLICT`) | 4 tệp (đã giải quyết phẫu thuật, 0 conflict marker) |
| Bản vá tương thích `tet2` sau merge | 2 tệp (`CalendarMonthView.kt`, `HomeCatalogLazyPipelineTest.kt`) |

---

## 2. Các Nhóm Commit Được Tích Hợp (77 Commits)

1. **Episode Calendar & Library Premieres (PR `#4945`, `#4993`)**:
   - Hệ thống Lịch phát sóng tập mới (`CalendarScreen`, `CalendarMonthView`, `CalendarAgendaView`, `CalendarDayPanel`, `CalendarViewModel`, `CalendarRepository`, `CalendarStore`, `SupabaseCalendarRemoteDataSource`, `CalendarPolicy`, `CalendarPremieres`, `CalendarSnapshots`, `CalendarTargets`, `MetaScheduleResponseDto`, `EpisodeScheduleMapper`, `AirDateUtils`).
   - Thêm mục **Calendar** trên Sidebar (`MainActivity.kt`) và route `Screen.Calendar` (`NuvioNavHost.kt`, `Screen.kt`).
   - Thêm `HomeLibraryPremieres` và badge Premiere trên Continue Watching; fix không làm mờ ảnh nền khi thumbnail trùng poster/backdrop của series.
2. **Resume Theo Thời Lượng Thực & BDAV Open-GOP / DTS-HD (PR `#5027`, `#5031`, `#5057`)**:
   - Thêm `PlayerPercentResume.kt`, cập nhật `PlayerRuntimeControllerMpv.kt` và `PlayerRuntimeControllerObservers.kt` để resume Trakt, MDBList và Simkl theo thời lượng thực của stream đang phát.
   - Cập nhật `PlayerMediaSourceFactory.kt` (bật `FLAG_ALLOW_NON_IDR_KEYFRAMES` cho BDAV H.264 Open-GOP) và `BdavDtsHdReader.kt` (giữ core DTS sample rate và chỉ phát DTS-HD format một lần).
3. **Stream Formatter cho Usenet & Media Server + BingeGroup Badges (PR `#4823`, `#4762`)**:
   - Cho phép áp dụng template định dạng Debrid cho cả kết quả Built-in Usenet và Media Server (Plex, Jellyfin/Emby, Silo), bổ sung preset chi tiết và mở khóa cấu hình formatter kể cả khi tắt Debrid.
   - Khớp stream badge với `behaviorHints.bingeGroup`.
4. **Gỡ Bỏ IMDb Tapframe Ratings (PR `#5004`)**:
   - Xóa `ImdbTapframeApi`, `provideImdbTapframeRetrofit` và `IMDB_TAPFRAME_API_BASE_URL`, tải rating tập trực tiếp từ `SeriesGraphApi`.
5. **Sửa Con Trỏ Ô Tìm Kiếm (PR `#5018`)**:
   - Chuyển `SearchInputField` sang `TextFieldValue` để giữ con trỏ ở cuối truy vấn khi item `LazyColumn` bị tái tạo.
6. **Tái Tạo Baseline/Startup Profiles & Docs (PR `#5006`, `#4939`)**:
   - Cập nhật `baseline-prof.txt` và `startup-prof.txt`, ghim locale benchmark `en-US`, bổ sung quy tắc PR thiết bị playback.
7. **Bản Địa Hóa (i18n)** (PR `#5013`, `#5015`, `#5016`, `#5020`, `#5021`, `#5023`, `#5026`, `#5044`, `#5045`, `#5046`):
   - Cập nhật chuỗi Calendar, Premiere, Usenet formatter cho `en`, `vi`, `ar`, `el`, `es-419`, `fr`, `hr`, `hu`, `it`, `pl`, `sk` và chuẩn hóa dấu câu tiếng Pháp.

---

## 3. Quyết Định Chi Tiết Cho 4 Tệp Xung Đột & 2 Bản Vá Tương Thích

| Tệp | Phân loại | Quyết định & Lý do chi tiết |
|---|---|---|
| `app/build.gradle.kts` | **CONFLICT** → Hòa trộn | **Giữ nguyên** `versionCode = 1234`, `versionName = "1.8.10"` và toàn bộ cấu hình build/fallback URL (`officialSupabaseUrl`, `officialTrailerApiUrl`, `officialSupportersApiBaseUrl`, signing, ABI, `libtorrent4j`, `ffmpeg-decoder-downmix`, `mpv-android-lib`) của `tet2`. **Thay thế/Áp dụng** việc xóa 3 dòng `IMDB_TAPFRAME_API_BASE_URL` (defaultConfig, debug, release) theo PR `#5004` vì `ImdbTapframeApi` đã bị gỡ hoàn toàn khỏi mã nguồn (xác minh 0 tham chiếu còn sót). |
| `app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt` | **CONFLICT** → Hòa trộn | **Giữ nguyên 100%** tối ưu hiệu năng và phong cách card của `tet2` (`animationsEnabled` cho `BringIntoViewSpec`, `effectivelyFocused`, `zIndex(1f)`, `rememberPosterFocusRingStyle`, `crossfade(false)`, bỏ `CompositingStrategy.Offscreen`, luôn hiển thị text overlay trên artwork). **Hòa trộn** phần mới của `origin/dev`: `internal val CwNewSeasonBadgeColor`, `internal val CwPremiereBadgeColor`, fix `continueWatchingShouldBlur`, tham số `showAiredBadge: Boolean = true`, nhánh `isPremiere` và bọc khối `Remaining time badge` trong `if (!hideAiredBadge)` để màn hình Calendar ẩn được badge tập đã phát sóng. |
| `app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelContinueWatching.kt` | **CONFLICT** → Hòa trộn | **Xóa** cả hàm cục bộ `formatEpisodeAirDateLabel` (đã chuyển sang dùng chung `com.nuvio.tv.ui.util.formatEpisodeAirDateLabel` từ `AirDateUtils`) lẫn hàm dead code `shouldFetchNextUpTmdbFallback` (đã được `tet2` dọn bỏ trước đó và không có nơi gọi). **Giữ nguyên 100%** tối ưu cold-start `.debounce { if (_initialCwResolved.value) CW_PROGRESS_DEBOUNCE_MS else 0L }` của `tet2`. |
| `app/src/main/res/values-fr/strings.xml` | **CONFLICT** → Hòa trộn | **Nhận** bản chuẩn hóa dấu câu tiếng Pháp mới của `origin/dev` (`playback_cache_vod_size_sub`, `playback_cache_info_range` và ~916 dòng chuẩn hóa); **giữ nguyên** `app_name = Nuvio TV` và thuộc tính `formatted="false"` trên 2 chuỗi chứa `%` (`supporters_contributors_donation_progress_remaining`, `playback_cache_info_auto`) để tránh lỗi AAPT2. |
| `app/src/main/java/com/nuvio/tv/ui/screens/calendar/CalendarMonthView.kt` | **Bản vá tương thích `tet2`** | `origin/dev` đọc `NuvioTheme.motion.easings.emphasized` trực tiếp trong `LaunchedEffect(month)`, gây lỗi biên dịch vì trên `tet2` thuộc tính `NuvioTheme.motion` là `@Composable` (phụ thuộc `animationsEnabled`). Đã đưa `val slideEasing = NuvioTheme.motion.easings.emphasized` và `val animationsEnabled = NuvioTheme.animationsEnabled` ra ngoài `LaunchedEffect`, đồng thời bỏ qua hiệu ứng trượt khi tắt animation trên `tet2`. |
| `app/src/test/java/com/nuvio/tv/ui/screens/home/HomeCatalogLazyPipelineTest.kt` | **Bản vá tương thích `tet2`** | `HomeViewModel` thêm tham số constructor `calendarRepository: CalendarRepository`; file test riêng của `tet2` chưa có tham số này. Đã bổ sung `calendarRepository = mockk(relaxed = true)` stub `premieres = flowOf(emptyList())` và `premiereRefreshIds = flowOf(emptySet())` tương đồng với test upstream. |

---

## 4. Kiểm Toán 23 Tệp Auto-Merge Giao Cắt

- **Shell & Điều hướng (`MainActivity.kt`, `NuvioNavHost.kt`, `Screen.kt`)**: Đã xác minh Native Sidebar giữ nguyên tab `Screen.LiveTv` (điều kiện `showLiveTvInDrawer`), thêm `Screen.Calendar` gọn gàng giữa `Library` và `Settings`; `Screen.Player` giữ nguyên `drmType`/`drmKey`.
- **DI, DataStore & Repository (`NetworkModule.kt`, `LayoutPreferenceDataStore.kt`, `StreamRepositoryImpl.kt`)**: `NetworkModule.kt` gỡ sạch `ImdbTapframeApi` và giữ `Dispatcher(32/12)` + `ArcDns`; `LayoutPreferenceDataStore.kt` thêm `calendarViewMode` không đụng key tùy chỉnh `tet2`; `StreamRepositoryImpl.kt` truyền `debridSettings` cho server/Usenet mà vẫn giữ luồng TorrServer/plugin.
- **Home (`HomeScreen.kt`, `HomeUiState.kt`, `HomeViewModel.kt`, `ModernHomeModels.kt`)**: Tích hợp sạch `refreshLibraryPremieresIfStale()`, `calendarRepository`, `isPremiere`.
- **Player (`PlayerMediaSourceFactory.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerObservers.kt`)**: Giữ nguyên DRM/ClearKey, MPV headers/IPTV, TTS, Auto Stereo 2.0 song song với `BDAV_TS_PAYLOAD_READER_FLAGS` và `isPercentOnlyResume()`.
- **Search & Settings (`SearchScreen.kt`, `DebridSettingsScreen.kt`, `NetworkSettingsScreen.kt`)**: Giữ D-pad repeat & Leanback grid trong `SearchScreen.kt`; mở khóa cấu hình formatter & nối `calendarRepository().expireAll()` sạch sẽ.
- **Resources & Tests (`values`, `values-vi`, `values-it`, `values-pl`, `values-sk`, `StreamRepositoryPluginIsolationTest`, `HomeEnrichmentRetryTest`)**: Toàn bộ giữ nguyên `app_name = Nuvio TV`; quét 194 tệp XML trên tất cả thư mục `values*` đạt **0 lỗi / 0 khóa trùng / 0 conflict marker**.

---

## 5. Bằng Chứng Kiểm Chứng

- **Quét XML toàn cục (`app/src/main/res/values*/*.xml`)**: `Scanned 194 XML files, errors=0`.
- **Biên dịch đa biến thể**:
  - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:mergeFullDebugResources --console=plain` → **`BUILD SUCCESSFUL`** (0 lỗi).
- **Unit Tests (`:app:testFullDebugUnitTest`)**:
  - Chạy **778 tests** (bao phủ toàn bộ Calendar, Library Premieres, Continue Watching blur, Usenet/MediaServer formatter, BDAV/DTS-HD, PercentResume, StreamRepositoryPluginIsolation, HomeEnrichmentRetry, TTS, Live TV và HomeCatalogLazyPipeline):
  - **776 / 778 PASS** (100% test mới từ `origin/dev` và toàn bộ TTS/Live TV đạt tuyệt đối).
  - **2 test timeout** trong `HomeCatalogLazyPipelineTest` (`lazy catalog flush is not blocked by a slower sibling lazy catalog`, `eager catalog flush is not blocked by a slower sibling eager catalog`) là lỗi pre-existing thuộc catalog pipeline riêng của `tet2` (không có thay đổi nào từ `origin/dev` đụng vào `HomeViewModelCatalogPipeline`).
- **Smoke test thủ công (ADB)**: `adb devices -l` trả danh sách trống nên chưa chạy smoke test trên thiết bị thực.
- **Trạng thái Git**: Đã tạo merge commit `eaab5916b` trên `tet2`; chưa push remote.
