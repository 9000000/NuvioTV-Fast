# Danh Sách Task - So Sánh `tet1` vs `tet2` & Port Bản Vá Quan Trọng (`PORT-T1`)

> **Kế hoạch tương ứng**: [PLAN-compare-tet1-tet2.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-compare-tet1-tet2.md)
> **Mục tiêu**: Giữ `tet2` làm nhánh chính (đi trước `tet1` 133 commits `upstream/dev`), port phẫu thuật các bản vá crash/ANR/focus và cải tiến TTS còn thiếu từ `tet1` (không merge đè kiến trúc).

- [ ] **PORT-T1-01**: Port streaming SHA-256 signature & cap Live TV blob (`72572b952`) vào `ProfileSettingsSyncService.kt` + thêm `ProfileSettingsSignatureTest.kt` (**P0 OOM**)
- [ ] **PORT-T1-02**: Port `clearFocus()` khi detach `AndroidView` trong `LeanbackNativeRow.kt` & `LeanbackNativeGrid.kt` (`783614a59`) (**P0 ComposeRuntimeError**)
- [ ] **PORT-T1-03**: Port fix double-fire Back `NativeSidebarView.kt` (`1928356a0`, `63f0bf851`), timeout giải cứu focus `3s` (`356b123a5`) & double-back exit `2s` trong `MainActivity.kt` (**P0 Sidebar**)
- [ ] **PORT-T1-04**: Port `MpvObservedPlaybackState` bất đồng bộ vào `NuvioMpvSurfaceView.kt` (`29c578120`) + `MpvObservedPlaybackStateTest.kt` (**P1 ANR**)
- [ ] **PORT-T1-05**: Port reconcile/clamp `TextFieldValue` ngoài composition vào `SearchScreen.kt` (`7832dc196`) + `SearchFieldValueTest.kt` (**P1 Search**)
- [ ] **PORT-T1-06**: Port thanh trượt TTS 5.1 Lead-Time & harden `GoogleOfflineTtsEngine.kt` (`8f7d81522`) (**P1 TTS**)
- [ ] **PORT-T1-07**: *(Tùy chọn)* Port Live TV Deep Link (`c4ab476ca`) & `CustomCloudSyncBridge` (`b921c0156`, `0ee061621`) (**P2**)
- [ ] **PORT-T1-08**: Verify build `FullDebug` / `PlaystoreDebug` / `AndroidTest` và chạy bộ unit test mục tiêu

---

# Danh Sách Task - Đồng Bộ `upstream/dev` → `tet2` (08-12-2026 → 21-12-2026) (`sync-dev-2026-12-21`)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-12-21.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-12-21.md)
> **Phạm vi**: Hợp nhất **453 commits / 125 first-parent PRs** (`638f24ad0..7a344a8fb`, 511 tệp) từ `upstream/dev` (trùng `origin/dev`) sang `tet2`; giải quyết **71 tệp `CONFLICT`** (`67` content + `1` binary `.aar` + `3` modify/delete), kiểm toán **78 tệp auto-merge**, bảo toàn 100% tùy chỉnh `tet2` (TTS + TTS 5.1 AC-3 Mix, Live TV, TorrServer, Leanback Native, NativeSidebarView, PictureDiet, AudioPassthroughPolicy, SurroundFormatResolver, BufferSizing, `"Cài đặt Player"`), thay thế có kiểm soát các module mà code mới tốt hơn (`TraktProgressService`, `ImagePerformancePreferences`, `BlurTransformation`) và xuất **Báo cáo Đối chiếu Chi tiết**.

---

## 📋 Task Breakdown (`SYNC1221`)

### Phase 0: Sao Lưu An Toàn & Khởi Tạo Merge
- [x] **SYNC1221-01**: Tạo nhánh backup `tet2-backup-pre-merge-20261221` tại `25b3be4d4`, khởi tạo `git merge --no-commit --no-ff upstream/dev` (`7a344a8fb`) và xác minh đúng 71 tệp xung đột
  - **Vai trò**: Git Release Architect

### Phase 1: Build, Native AAR, App Entry & Core (7 tệp)
- [x] **SYNC1221-02**: Giải quyết xung đột `app/build.gradle.kts`, bảo toàn `app/libs/lib-decoder-ffmpeg-release.aar` (TTS 5.1 AC-3) + giữ `--disable-armv5te` trong `build_ffmpeg.sh`, và cập nhật `StreamAutoPlaySelector.kt` (`#5142`)
  - **Vai trò**: Build & Native Toolchain Engineer
  - **Phụ thuộc**: `SYNC1221-01`
  - **File**: [build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts), [StreamAutoPlaySelector.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/StreamAutoPlaySelector.kt)

- [x] **SYNC1221-03**: Giải quyết xung đột `MainActivity.kt`, `NuvioApplication.kt`, xử lý xóa `ModernSidebarBlurPanel.kt` (port fix RTL/blur sang `NativeSidebarView.kt` nếu có) và thay thế `BlurTransformation.kt` bằng bản tối ưu mới của `dev` (`#5139`)
  - **Vai trò**: Android App Entry & Graphics Engineer
  - **Phụ thuộc**: `SYNC1221-02`
  - **File**: [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt), [NuvioApplication.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/NuvioApplication.kt), [BlurTransformation.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/util/BlurTransformation.kt)

### Phase 2: DataStore, Cache, Repositories & Trakt Sync Engine (10 tệp)
- [x] **SYNC1221-04**: Thay thế `ImagePerformancePreferences.kt` bằng bản lazy thread-safe của `dev`, hòa trộn `ProfileDataStoreFactory.kt` (`#5137`), `ContinueWatchingEnrichmentCache.kt`, `LibraryPreferences.kt` và chấp nhận xóa `TraktProgressService.kt` theo Trakt Snapshot Sync Engine (`#5132`)
  - **Vai trò**: Storage & Tracking Sync Engineer
  - **Phụ thuộc**: `SYNC1221-02`
  - **File**: [ImagePerformancePreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ImagePerformancePreferences.kt), [ProfileDataStoreFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ProfileDataStoreFactory.kt), [ContinueWatchingEnrichmentCache.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ContinueWatchingEnrichmentCache.kt), [LibraryPreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/LibraryPreferences.kt)

- [x] **SYNC1221-05**: Giải quyết xung đột `AddonRepositoryImpl.kt`, `CatalogRepositoryImpl.kt`, `StreamRepositoryImpl.kt`, `CatalogDescriptorExtensions.kt` và `AddonManifestPlaceholderTest.kt` (giữ `CatalogDiskStore`, `TorrServerStreamProvider`, `OpenFilesGuard`)
  - **Vai trò**: Data & Repository Engineer
  - **Phụ thuộc**: `SYNC1221-04`
  - **File**: [AddonRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/AddonRepositoryImpl.kt), [CatalogRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/CatalogRepositoryImpl.kt), [StreamRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/StreamRepositoryImpl.kt), [CatalogDescriptorExtensions.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/domain/model/CatalogDescriptorExtensions.kt)

### Phase 3: Shared UI Components & Cards (6 tệp)
- [x] **SYNC1221-06**: Giữ xóa `ContentCard.kt` (port `LibraryMarker`/RTL sang `GridContentCard`/`LeanbackUniversalAdapter` nếu cần) và hòa trộn `LightweightCard.kt`, `PlaceholderShimmer.kt`, `CatalogRowSection.kt`, `ContinueWatchingSection.kt`, `HeroCarousel.kt`
  - **Vai trò**: TV UI Components & Leanback Engineer
  - **Phụ thuộc**: `SYNC1221-05`
  - **File**: [LightweightCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LightweightCard.kt), [PlaceholderShimmer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/PlaceholderShimmer.kt), [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt), [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt), [HeroCarousel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/HeroCarousel.kt)

### Phase 4: Home Screen & HomeViewModel Pipelines (12 tệp)
- [x] **SYNC1221-07**: Hòa trộn 5 tệp `HomeViewModel*` (`HomeViewModel.kt`, `CatalogPipeline`, `ContinueWatching`, `MdbListBatchPrefetch`, `PresentationPipeline`) tích hợp cold-start pipeline (`#5147`/`#5300`), `LibraryMarker` (`#5089`), profile isolation (`#5184`), watched series holder (`#5185`/`#5307`)
  - **Vai trò**: Home State & Performance Engineer
  - **Phụ thuộc**: `SYNC1221-05`

- [x] **SYNC1221-08**: Hòa trộn 7 tệp UI Home (`HomeScreen`, `ClassicFocusGradientBackdrop`, `ClassicHomeContent`, `ModernHomeContent`, `ModernHomeHero`, `ModernHomeRows`, `ModernHomeRowsList`) bảo toàn 100% Leanback Native Rows & `animationsEnabled`, tích hợp fix backdrop/focus/RTL của `dev`
  - **Vai trò**: Home UI & Motion Engineer
  - **Phụ thuộc**: `SYNC1221-06`, `SYNC1221-07`

### Phase 5: Detail Screen & Các Màn Hình Phụ (17 tệp)
- [x] **SYNC1221-09**: Hòa trộn 8 tệp Detail (`MetaDetailsScreen`, `MetaDetailsViewModel`, `HeroSection`, `EpisodesSection`, `CastSection`, `CollectionSection`, `MoreLikeThisSection`, `TrailerSection`) bảo toàn Leanback Native & khóa focus tập phim `tet2`, tích hợp mở trực tiếp hàng tập (`#5343`/`#5363`), giảm recomposition (`#5337`) và `SeriesWatchedBadgeSync` (`#5307`)
  - **Vai trò**: Detail Focus & Leanback Engineer
  - **Phụ thuộc**: `SYNC1221-06`, `SYNC1221-08`

- [x] **SYNC1221-10**: Hòa trộn 9 tệp màn hình phụ (`CatalogSeeAllScreen`, `AddonManagerScreen`, `CastDetailScreen`, `LibraryScreen`, `DiscoverScreen`, `SearchDiscoverSection`, `SearchScreen`, `ContentDiscoverySettingsContent`, `ProfileSettingsViewModel`)
  - **Vai trò**: Secondary Screens & Settings Engineer
  - **Phụ thuộc**: `SYNC1221-06`

### Phase 6: Player, Subtitles, Libass, AutoSync & AudioSync (16 tệp)
- [x] **SYNC1221-11**: Hòa trộn 8 tệp lõi Player (`PlayerRuntimeController`, `Initialization`, `Observers`, `PlaybackEvents`, `Streams`, `TrackSelection`, `PlayerMediaSourceFactory`, `NuvioMpvSurfaceView`) bảo toàn 100% TTS + TTS 5.1 AC-3 Mix, Live TV, Surround/Passthrough, BufferSizing, NextEpisode, TorrServer; tích hợp SubtitleSyncSidePanel (`#5150`), libass post-play (`#5348`), AFR HLS (`#5025`), DRM audio (`#5052`), PGS passthrough
  - **Vai trò**: Player Runtime & Audio Engineer
  - **Phụ thuộc**: `SYNC1221-05`

- [x] **SYNC1221-12**: Hòa trộn 4 tệp UI Player/Subtitles (`PlayerScreen`, `PlayerSidecarSubtitles`, `StyledSubtitle`, `SubtitleSelectionOverlay`) và 4 tệp AutoSync/AudioSync (`PlayerRuntimeControllerAutomaticSubtitleSync`, `AutoSyncPreferences`, `AutomaticSubtitleSync`, `AudioSyncFallback` — giữ trì hoãn load ONNX/Sherpa đến `takeOver()`)
  - **Vai trò**: Subtitles, Libass & AutoSync Engineer
  - **Phụ thuộc**: `SYNC1221-11`

### Phase 7: Tài Nguyên XML & Kiểm Toán 78 Tệp Auto-Merge
- [x] **SYNC1221-13**: Giải quyết xung đột 3 tệp `strings.xml` (`values`, `values-vi`, `values-b+sr+Latn`), dịch đầy đủ key mới sang tiếng Việt, giữ `"Cài đặt Player"` + toàn bộ chuỗi TTS/LiveTV/TorrServer, và kiểm toán ngữ nghĩa nhóm 78 tệp auto-merge trọng yếu (`PlayerSettingsDataStore`, `NuvioNavHost`, `Screen`, `FrameRateUtils`, `PlayerUiState`, `PlayerViewModel`, `SettingsScreen`, `TrackingSettings*`, v.v.)
  - **Vai trò**: Localization & Semantic Auditor
  - **Phụ thuộc**: `SYNC1221-09`, `SYNC1221-10`, `SYNC1221-12`

### Phase 8: Kiểm Chứng Tự Động, Hoàn Tất Merge & Báo Cáo Chi Tiết
- [x] **SYNC1221-14**: Xác minh 0 conflict marker / 0 lỗi XML / 0 tham chiếu mồ côi; biên dịch đa biến thể (`compileFullDebugKotlin`, `compileFullDebugJavaWithJavac`, `hiltJavaCompileFullDebug`, `compilePlaystoreDebugKotlin`, `mergeFullDebugNativeLibs`); chạy kiểm chứng toàn bộ Unit Test và vá 100% lỗi hồi quy sau merge
  - **Vai trò**: QA & Build Verification Engineer
  - **Phụ thuộc**: `SYNC1221-13`

- [x] **SYNC1221-15**: Tạo merge commit hoàn chỉnh trên `tet2` và lập **Báo cáo Đối chiếu Chi tiết** (liệt kê đầy đủ từng nhóm PR, các tùy chỉnh giữ nguyên, các điểm hòa trộn và mọi điểm thay thế bằng code mới của `dev`)
  - **Vai trò**: Release Coordinator
  - **Phụ thuộc**: `SYNC1221-14`

---

# Danh Sách Task - Xử Lý Xung Đột Âm Thanh TTS (Bảo Toàn 100% Cài Đặt Gốc) & Đổi Tên Menu "Cài đặt Player" (`audit-audio-settings-conflicts`)

> **Kế hoạch tương ứng**: [PLAN-audit-audio-settings-conflicts.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-audit-audio-settings-conflicts.md)
> **Nguyên tắc**: Bảo toàn **100% cài đặt & logic âm thanh gốc của nhà phát triển** (không sửa `SurroundFormatResolver`, `downmixEnabled`, `useSystemPassthrough`, `forceOpticalPassthrough`, `tunnelingEnabled` gốc; khi `ttsEnabled == false` mọi đường dẫn giữ nguyên 100%). Chỉ xử lý các xung đột thuộc nhánh TTS (`C-01..C-04`, `M-01..M-04`, `L-01`) và đổi tên menu chính `"Phát lại"` → **`"Cài đặt Player"`** (`UI-LABEL-01`).

---

## 📋 Task Breakdown (`AUDIO-AUDIT`)

- [x] **AUDIO-AUDIT-01**: Thực thi Mutual Exclusion 2 chiều nguyên tử chỉ giữa 2 cài đặt TTS (`ttsSurroundAc3MixEnabled` ↔ `ttsAutoStereoDownmix`) và chuẩn hóa dữ liệu cũ khi đọc trong `PlayerSettingsDataStore.kt` (`M-01`)
  - **File**: [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt)

- [x] **AUDIO-AUDIT-02**: Cho nhánh TTS 5.1 AC-3 tôn trọng chính sách AC-3 gốc của nhà phát triển: đồng bộ `supportsAc3DirectOutput()` với `passthroughPolicy` trong `PlaybackSpeedAwareAudioSink.kt` và thêm `isAc3AllowedBySettings()` trong `TtsAudioStereoPolicy.kt` (`C-03`) — không sửa logic passthrough gốc
  - **File**: [PlaybackSpeedAwareAudioSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioSink.kt), [TtsAudioStereoPolicy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/TtsAudioStereoPolicy.kt)

- [x] **AUDIO-AUDIT-03**: Vá 4 lỗi runtime chỉ thuộc nhánh TTS & dọn cảnh báo compiler: tắt tạm Tunneling khi `disableTunneling == true` lúc startup (`C-01`), bảo vệ `SurroundResolve` & `PassthroughReturn` khi `isTtsAc3MixActive()` và khôi phục `SurroundResolve` khi tắt TTS (`C-02`), dùng chung cấu hình hiệu lực trong `observeSubtitleTts()` (`C-04`), đồng bộ `isCenterMixAvailable` khi TTS 5.1 AC-3 chạy (`M-03`) và dọn cảnh báo dòng 369 (`L-01`)
  - **Phụ thuộc**: `AUDIO-AUDIT-01`, `AUDIO-AUDIT-02`
  - **File**: [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt), [PlayerRuntimeControllerSurroundResolve.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerSurroundResolve.kt), [PlayerRuntimeControllerAudioDelayRoutes.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerAudioDelayRoutes.kt), [PlayerRuntimeControllerObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt), [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt)

- [x] **AUDIO-AUDIT-04**: Ẩn AC-3 5.1 Mix & thanh trượt kênh vòm trên MPV Overlay (`M-02`), thêm ghi chú ngữ cảnh EN/VI ngay trong mục TTS của `PlaybackAudioSettings.kt` (`M-04`, không chạm các nút cài đặt gốc), và đổi tên menu chính Tiếng Việt `"Phát lại"` / `"Cài đặt phát lại"` → **`"Cài đặt Player"`** (`UI-LABEL-01`)
  - **Phụ thuộc**: `AUDIO-AUDIT-01`, `AUDIO-AUDIT-03`
  - **File**: [PlaybackAudioSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAudioSettings.kt), [SubtitleTtsOverlay.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleTtsOverlay.kt), [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt), [strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml), [strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

- [x] **AUDIO-AUDIT-05**: Viết & chạy Unit Test (DataStore mutual exclusion, `TtsAudioStereoPolicy` bao gồm test chứng minh `ttsEnabled == false` bảo toàn 100% cài đặt gốc, `PlaybackSpeedAwareAudioSink`) + biên dịch xác minh `:app:compileFullDebugKotlin` & `:app:compilePlaystoreDebugKotlin`
  - **Phụ thuộc**: `AUDIO-AUDIT-04`

---

# Danh Sách Task - Trộn TTS Thuyết Minh Vào PCM 5.1 → Encode AC-3 5.1 Realtime (`tts-51-ac3-realtime-mix`)

> **Kế hoạch tương ứng**: [PLAN-tts-51-ac3-realtime-mix.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-tts-51-ac3-realtime-mix.md)
> **Phạm vi**: Build trực tiếp trên máy Windows local (Docker 1 lần tạo FFmpeg n7.0.2 `.a` + Android NDK `29.0.14206865` / CMake `3.22.1`); thu PCM trực tiếp từ Google Offline TTS (`synthesizeToFile` + `onAudioAvailable` + WAV fallback), trộn vào kênh Center (`FC`) của luồng PCM 5.1 với **2 thanh trượt độc lập** (kênh thoại gốc `FC` và thanh trượt riêng cho mức giảm kênh vòm `FL/FR/BL/BR/LFE`) + Kodi limiter trong `ffmpeg_jni.cc`, mã hóa realtime sang **Dolby Digital AC-3 5.1 (640 kbps)**, giữ kiến trúc `float` sạch (chưa cần tối ưu riêng cho máy yếu), kèm fallback tự động về Stereo PCM.

---

## 📋 Task Breakdown (`TTS51`)

### Phase 0: Chuẩn Bị Thư Viện Tĩnh FFmpeg n7.0.2 Trên Máy Local
- [x] **TTS51-00**: Build 1 lần `libavcodec.a`, `libswresample.a`, `libavutil.a` (FFmpeg `n7.0.2`, 4 ABI) qua Docker Linux trên máy local, cấu hình `FFMPEG_SOURCE_DIR`/`FFMPEG_BUILD_DIR` trong `local.properties` và xác minh `:ffmpeg-decoder-downmix:assembleRelease -PuseLocalFfmpegDecoder=true` build thành công trên Windows
  - **Vai trò**: Native Toolchain & Build Engineer

### Phase 1: Lõi Native C++ Mixer & FFmpeg Renderer
- [x] **TTS51-01**: Triển khai Native SPSC Ring Buffer (`float` mono), `SwrContext` resample TTS, bộ trộn 5.1 Center + Smooth Ducking 2 mức độc lập (`centerDuckGain` & `surroundDuckGain`) + Kodi Limiter và 4 JNI endpoints trong `ffmpeg_jni.cc`
  - **Vai trò**: Native Audio / FFmpeg C++ Engineer
  - **Phụ thuộc**: `TTS51-00`
  - **File**: [ffmpeg_jni.cc](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/jni/ffmpeg_jni.cc)

- [x] **TTS51-02**: Cập nhật `FfmpegAudioDecoder.java` và `FfmpegAudioRenderer.java` hỗ trợ `ttsAc3MixEnabled` (cho phép decode → mix → re-encode cả nguồn `AUDIO_AC3`) và cầu nối đẩy/xóa TTS PCM + cập nhật live gain
  - **Vai trò**: Media3 FFmpeg Extension Engineer
  - **Phụ thuộc**: `TTS51-01`
  - **File**: [FfmpegAudioDecoder.java](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/java/androidx/media3/decoder/ffmpeg/FfmpegAudioDecoder.java), [FfmpegAudioRenderer.java](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/java/androidx/media3/decoder/ffmpeg/FfmpegAudioRenderer.java)

### Phase 2: Google TTS PCM Capture Engine
- [x] **TTS51-03**: Tạo `TtsPcmSink` interface và `WavPcmExtractor` (nhánh fallback đọc file WAV nếu OEM không gọi `onAudioAvailable`)
  - **Vai trò**: Core TTS Audio Engineer
  - **File**: `app/src/main/java/com/nuvio/tv/core/tts/TtsPcmSink.kt`, `app/src/main/java/com/nuvio/tv/core/tts/WavPcmExtractor.kt`

- [x] **TTS51-04**: Mở rộng `GoogleOfflineTtsEngine.kt` hỗ trợ chế độ PCM Capture (`synthesizeToFile` + `onBeginSynthesis` + `onAudioAvailable` + đồng bộ `onCompleted` theo thời điểm cạn thực tế của ring buffer)
  - **Vai trò**: Core TTS Audio Engineer
  - **Phụ thuộc**: `TTS51-03`
  - **File**: [GoogleOfflineTtsEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt)

### Phase 3: Chính Sách Định Tuyến Âm Thanh & AudioSink
- [x] **TTS51-05**: Mở rộng `TtsAudioStereoPolicy.kt` bổ sung chế độ `ttsAc3SurroundMix` (tự động chọn 5.1 AC-3 Mix khi đủ điều kiện và fallback mượt về Stereo 2.0 cho Bluetooth / Speed ≠ 1x / Stereo track / không hỗ trợ AC-3)
  - **Vai trò**: Player Audio Routing Architect
  - **File**: [TtsAudioStereoPolicy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/TtsAudioStereoPolicy.kt)

- [x] **TTS51-06**: Cập nhật `PlaybackSpeedAwareAudioSink.kt` và `PlaybackSpeedAwareAudioRenderer.kt` từ chối passthrough gốc khi `ttsAc3MixMode` bật nhưng cho phép `ENCODING_AC3` đầu ra từ `FfmpegAudioRenderer` đi thẳng ra `AudioTrack`
  - **Vai trò**: ExoPlayer Sink & Renderer Engineer
  - **Phụ thuộc**: `TTS51-02`, `TTS51-05`
  - **File**: [PlaybackSpeedAwareAudioSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioSink.kt), [PlaybackSpeedAwareAudioRenderer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioRenderer.kt)

### Phase 4: Điều Phối Runtime & Đồng Bộ Live
- [x] **TTS51-07**: Tạo `FfmpegTtsPcmSink` (có guard tương thích ngược AAR cũ), nối vào `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerAudioDelayRoutes.kt`, `PlayerRuntimeControllerObservers.kt`, `SubtitleTtsCoordinator.kt` (hỗ trợ chỉnh live cả 2 mức giảm `centerDuckGain` & `surroundDuckGain`)
  - **Vai trò**: Player Runtime Integration Engineer
  - **Phụ thuộc**: `TTS51-04`, `TTS51-06`

### Phase 5: DataStore, UI Cài Đặt & Thanh Trượt Kênh Vòm Riêng
- [x] **TTS51-08**: Thêm `ttsSurroundAc3MixEnabled` và thanh trượt riêng `ttsSurroundDuckVolume` (`0%..100%`, bước `5%`, mặc định `65%`) vào `PlayerSettingsDataStore.kt`, `SubtitleTtsModels.kt`, `PlaybackAudioSettings.kt`, `PlaybackSettingsViewModel.kt`, `SubtitleTtsOverlay.kt`, `PlayerViewModel.kt` cùng chuỗi tiếng Anh / tiếng Việt (`values/strings.xml`, `values-vi/strings.xml`)
  - **Vai trò**: Settings & TV UI Engineer
  - **Phụ thuộc**: `TTS51-05`

### Phase 6: Build AAR Local Bằng NDK Windows & Kiểm Chứng Toàn Diện
- [x] **TTS51-09**: Chạy `:ffmpeg-decoder-downmix:assembleRelease -PuseLocalFfmpegDecoder=true` trên Windows (NDK `29.0.14206865`), xác minh 4 ABI (16KB ELF alignment), cập nhật `app/libs/lib-decoder-ffmpeg-release.aar` và `app/libs/README.md`
  - **Vai trò**: Native Build & Release Engineer
  - **Phụ thuộc**: `TTS51-01`, `TTS51-02`

- [x] **TTS51-10**: Viết & chạy toàn bộ unit test (`TtsAudioStereoPolicyTest`, `WavPcmExtractorTest`, `PlaybackSpeedAwareAudioSinkTtsTest`, `SubtitleTtsLifecycleAndPlaybackGateTest`), biên dịch đa biến thể (`FullDebug`, `PlaystoreDebug`)
  - **Vai trò**: QA & Verification Engineer
  - **Phụ thuộc**: `TTS51-07`, `TTS51-08`, `TTS51-09`

---

# Danh Sách Task - Đồng Bộ `upstream/dev` → `tet2` (06-12-2026 – 08-12-2026) (`sync-dev-2026-12-08`)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-12-08.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-12-08.md)
> **Phạm vi**: Hợp nhất 35 commit / 15 PR (`94ed4ce87..638f24ad0`, 46 tệp) từ `upstream/dev` (bao trọn `origin/dev` `35c340214` + 2 PR mới nhất sáng 08-12-2026: `#5104`, `#5078`) sang `tet2`; xử lý 6 tệp `CONFLICT` (`ModernHomeRows.kt`, `ModernHomeHero.kt`, `MetaDetailsScreen.kt`, `EpisodesSection.kt`, `DiagnosticsCard.kt`, `DetailSeasonSelectionTest.kt`), kiểm toán 16 tệp auto-merge giao cắt, vá bẫy logic ẩn `hasUnresolvedEpisodeReturnRequest && !returnEpisodeFocusDismissed`, bảo toàn 100% tùy chỉnh `tet2` và xuất báo cáo chi tiết từng quyết định.

---

## 📋 Task Breakdown (`SYNC1208`)

### Phase 1: Sao Lưu An Toàn & Khởi Tạo Merge
- [x] **SYNC1208-01**: Tạo nhánh backup `backup-tet2-before-merge-20261208` tại `b097e3df8`, đồng bộ `dev` cục bộ và chạy `git merge --no-commit --no-ff upstream/dev`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đã tạo backup `backup-tet2-before-merge-20261208` tại `b097e3df8`, fast-forward `dev` lên `upstream/dev` (`638f24ad0`), khởi tạo merge và xác nhận khớp chính xác 6 tệp xung đột.

### Phase 2: Phẫu Thuật Giải Quyết 6 Tệp Xung Đột Trực Tiếp (`CONFLICT`)
- [x] **SYNC1208-02**: Giải quyết xung đột `MetaDetailsScreen.kt`, `EpisodesSection.kt` và `DetailSeasonSelectionTest.kt` (PR `#5102`)
  - **Vai trò**: Detail Focus & Leanback Engineer
  - **Phụ thuộc**: `SYNC1208-01`
  - **Mô tả**: Đã tích hợp `allowSeasonAdvance`, `returnEpisodeFocusDismissed`, `dismissReturnEpisodeFocus()`, `rowEpisodeFocusRequesters` và fix `SeasonTabs`; giữ nguyên `LeanbackNativeRow`, `hasPendingEpisodeFocusLock`, `shouldBlockSecondarySectionRestore`, `onPeopleNavigateUp`; vá 2 bẫy ngữ nghĩa ẩn (`hasUnresolvedEpisodeReturnRequest && !returnEpisodeFocusDismissed` và gỡ lời gọi `onRestoreFocusHandled()` sớm do auto-merge trong `EpisodesSection.kt`); gộp đủ toàn bộ test `tet2` + 2 test mới của `#5102`.
  - **File**: [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt), [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt), [DetailSeasonSelectionTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/detail/DetailSeasonSelectionTest.kt)

- [x] **SYNC1208-03**: Giải quyết xung đột `ModernHomeRows.kt` (PR `#5096`) và `ModernHomeHero.kt` (PR `#5104`)
  - **Vai trò**: Home UI & Motion Engineer
  - **Phụ thuộc**: `SYNC1208-01`
  - **Mô tả**: Đã giữ nguyên 100% kiến trúc Leanback Native `tet2` trong `ModernHomeRows.kt` (xác minh `LeanbackModernRowAdapter.kt` chỉ chạy `ValueAnimator` trên thẻ đang focus); trong `ModernHomeHero.kt` áp dụng cơ chế `Animatable`/`releasingTrailer`/`retainedRequest` của `#5104` kèm `NuvioMotion`, đồng thời bảo toàn công tắc `NuvioTheme.animationsEnabled` (gắn `onSuccess` ở cả 2 nhánh và đọc `transitionProgressState.value` trong `graphicsLayer`).
  - **File**: [ModernHomeRows.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt), [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt)

- [x] **SYNC1208-04**: Giải quyết xung đột `DiagnosticsCard.kt` (PR `#5094`)
  - **Vai trò**: Player Diagnostics Engineer
  - **Phụ thuộc**: `SYNC1208-01`
  - **Mô tả**: Đã nhận đầy đủ hiển thị Dolby Vision RPU (`dvEnhancementLayer`, `dvCmVersion`, `DolbyVisionMetadataFormatter.formatDiagnosticsSourceProfile`), giữ imports sạch của `tet2`.
  - **File**: [DiagnosticsCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DiagnosticsCard.kt)

### Phase 3: Kiểm Toán 16 Tệp Auto-Merge & Tài Nguyên
- [x] **SYNC1208-05**: Kiểm toán ngữ nghĩa nhóm Player/DV RPU, DataStore, Navigation, Enricher và Pause Overlay
  - **Vai trò**: Core & Native Integration Auditor
  - **Phụ thuộc**: `SYNC1208-02`, `SYNC1208-03`, `SYNC1208-04`
  - **Mô tả**: Đã xác minh toàn bộ tùy chỉnh `tet2` trong `PlayerSettingsDataStore`, `ProfileDataStoreFactory`, `NuvioNavHost`, `Screen`, `PlayerRuntimeController*`, `PlayerUiState`, `MetaPreviewEnricher` và `PauseOverlay` đều còn nguyên vẹn 100%, 0 conflict marker còn sót.

- [x] **SYNC1208-06**: Kiểm toán 5 tệp `values*/strings.xml` và đồng bộ chuỗi tiếng Việt mới
  - **Vai trò**: Localization & Resources Specialist
  - **Phụ thuộc**: `SYNC1208-01`
  - **Mô tả**: Đã xác minh cả 6 tệp `values*/strings.xml` hợp lệ XML (0 trùng key), `stream_info_dolby_vision` đã có đầy đủ trong `values/strings.xml` và `values-vi/strings.xml`, bảo toàn chuỗi custom `tet2`.

### Phase 4: Kiểm Chứng Tự Động (Unit Test + Multi-Variant & NDK Build)
- [x] **SYNC1208-07**: Chạy toàn bộ bộ unit test mới và test hồi quy liên quan trên `:app:testFullDebugUnitTest`
  - **Vai trò**: QA & Verification Engineer
  - **Phụ thuộc**: `SYNC1208-05`, `SYNC1208-06`
  - **Mô tả**: Đã chạy 12 nhóm unit test (21 test classes, **162/162 test PASS**, 0 failed, 0 skipped).

- [x] **SYNC1208-08**: Biên dịch đa biến thể (`compileFullDebugKotlin`, `compilePlaystoreDebugKotlin`) & biên dịch native C++ `dovi_bridge`
  - **Vai trò**: Build & Release Inspector
  - **Phụ thuộc**: `SYNC1208-07`
  - **Mô tả**: Đã biên dịch thành công `compileFullDebugKotlin`, `compileFullDebugJavaWithJavac`, `hiltJavaCompileFullDebug`, `compilePlaystoreDebugKotlin` và `mergeFullDebugNativeLibs` (`BUILD SUCCESSFUL`, 0 lỗi).

### Phase 5: Hoàn Tất Merge & Báo Cáo Chi Tiết
- [x] **SYNC1208-09**: Tạo merge commit hoàn chỉnh và lập báo cáo đối chiếu chi tiết cho người dùng
  - **Vai trò**: Release Coordinator
  - **Phụ thuộc**: `SYNC1208-08`
  - **Mô tả**: Đã tạo merge commit trên `tet2` và bàn giao báo cáo đối chiếu chi tiết từng PR, tùy chỉnh giữ nguyên và điểm nâng cấp.

---

# Danh Sách Task - Kiểm Tra & Sửa Lỗi Di Chuyển, Focus Trong Chi Tiết Phim Bộ (`fix-series-detail-focus-navigation`)

> **Kế hoạch tương ứng**: [PLAN-fix-series-detail-focus-navigation.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-fix-series-detail-focus-navigation.md)
> **Phạm vi**: Khắc phục triệt để lỗi thoát từ trình phát phim về trang Chi tiết phim bộ bị nhảy focus xuống **Diễn viên** thay vì trỏ đúng **Tập phim**; củng cố `LeanbackNativeRow` focus restore qua transition/progress update; chuẩn hóa toàn bộ di chuyển D-pad dọc/ngang giữa `Hero`, `SeasonTabs`, `EpisodesRow`, `PeopleSectionTabs` và `CastSection`.

---

## 📋 Task Breakdown (`DETAIL-NAV`)

### Phase 1: Xác Minh Đường Thoát & Chốt Điểm Khóa Focus
- [x] **DETAIL-NAV-01**: Rà soát toàn bộ đường thoát Player/Stream → Detail trong `NuvioNavHost.kt` & `MetaDetailsScreen.kt`
  - **Vai trò**: Navigation & Lifecycle Architect
  - **Kết quả**: Đã xác định đủ 4 mắt xích cộng hưởng gây nhảy focus sang Diễn viên khi thoát từ trình phát về trang Chi tiết phim bộ.

### Phase 2: Vá Lỗi Nhảy Focus Sang Diễn Viên & Củng Cố Leanback Focus Restore
- [x] **DETAIL-NAV-02**: Sửa race condition `detailReturnEpisodeFocusRequest` / `ON_RESUME` và khóa `PeopleSectionTabs`/`CastSection` trong suốt pha restore tập & chuyển mùa biên ở `MetaDetailsScreen.kt`
  - **Vai trò**: Detail Focus State Engineer
  - **Phụ thuộc**: `DETAIL-NAV-01`
  - **Mô tả**: Đã thêm `hasUnresolvedEpisodeReturnRequest` + `hasPendingEpisodeFocusLock` và `shouldBlockSecondarySectionRestore(...)` khóa tuyệt đối `SeasonTabs`, `PeopleSectionTabs`, `CastSection`, `MoreLikeThisSection`, `CollectionSection` xuyên suốt pha restore/chờ chuyển mùa/chuyển mùa biên; nhường quyền điều phối giữa `ON_RESUME` và `detailReturnEpisodeFocusRequest`; đảm bảo `episodes_row` thật sự visible trước khi bump `restoreFocusToken`; dời gán `lastReturnFocusRestoreId` xuống sau `scrollToItem` để tránh bị cancel giữa chừng rơi vào `Idle`.
  - **File**: [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt)

- [x] **DETAIL-NAV-03**: Củng cố `LeanbackNativeRow.kt` (yêu cầu `vh.itemView.hasFocus()` thực sự, mở rộng retry vượt qua transition NavHost/AnimatedContent & bảo vệ focus khi `submitItems` cập nhật tiến độ xem)
  - **Vai trò**: Leanback Interop Engineer
  - **Phụ thuộc**: `DETAIL-NAV-01`
  - **Mô tả**: Đã nâng retry từ 15 → 40 frames (~650ms), chủ động `scrollToPosition(safeIdx)` khi `vh == null`, chỉ gọi `latestOnClearPendingFocus()` khi `vh.itemView.hasFocus()` thực sự được xác nhận bền vững qua 1 frame bổ sung, và bảo vệ `restoredPosition = pendingFocusIndex` khi `adapter.submitItems` cập nhật tiến độ xem.
  - **File**: [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt)

### Phase 3: Chuẩn Hóa Toàn Bộ Di Chuyển D-Pad Trong Chi Tiết Phim Bộ
- [x] **DETAIL-NAV-04**: Thêm `onNavigateUp` từ `PeopleSectionTabs`/`CastSection` về đúng tập trong `EpisodesRow`, bọc an toàn `onNavigateUp`/`Down` ở `EpisodesSection.kt` & `CastSection.kt`, đồng bộ `animationsEnabled` cho `SeasonTabs` và sửa `dpadVerticalFastScroll`
  - **Vai trò**: TV D-Pad UX Engineer
  - **Phụ thuộc**: `DETAIL-NAV-02`, `DETAIL-NAV-03`
  - **Mô tả**: Đã thêm `onPeopleNavigateUp` nối `PeopleSectionTabs`/`CastSection`/`MoreLikeThisSection` ↑ thẳng về đúng tập đang chọn trong `EpisodesRow` (dedup `episodesForSeason` khi tính `seasonDownFocusIndex`); bọc `runCatching` trả kết quả thực của `requestFocus()` trên `EpisodesSection`, `CastSection`, `MoreLikeThisSection`; nâng `EPISODE_RESTORE_FALLBACK_MS` lên `650ms`; đồng bộ `seasonBringIntoViewSpec` với `animationsEnabled`; sửa `dpadVerticalFastScroll` kích hoạt `entryFocusNonce` khi dừng ở `episodes_row`/`cast_or_more_like`.
  - **File**: [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt), [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt), [CastSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CastSection.kt), [MoreLikeThisSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MoreLikeThisSection.kt)

### Phase 4: Kiểm Chứng Tự Động & Báo Cáo Nghiệm Thu
- [x] **DETAIL-NAV-05**: Bổ sung unit test cho policy restore/lock focus trong `DetailEpisodeReturnFocusPolicyTest.kt` và chạy toàn bộ bộ test `ui.screens.detail.*`
  - **Vai trò**: QA & Verification Engineer
  - **Phụ thuộc**: `DETAIL-NAV-04`
  - **Mô tả**: Đã thêm test khóa `PeopleSectionTabs` & `CastSection` khi `hasPendingEpisodeFocusLock == true`; chạy `:app:testFullDebugUnitTest --tests "com.nuvio.tv.ui.screens.detail.*"` → `BUILD SUCCESSFUL` (100% PASS).
  - **File**: [DetailEpisodeReturnFocusPolicyTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/detail/DetailEpisodeReturnFocusPolicyTest.kt)

- [x] **DETAIL-NAV-06**: Biên dịch đa biến thể (`FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`) và tổng hợp báo cáo chi tiết
  - **Vai trò**: Build & Release Inspector
  - **Phụ thuộc**: `DETAIL-NAV-05`
  - **Mô tả**: Đã biên dịch `compileFullDebugKotlin` và `compilePlaystoreDebugKotlin` đạt `BUILD SUCCESSFUL` (0 lỗi) và xuất báo cáo nghiệm thu.

---

# Danh Sách Task - Kiểm Tra & Tối Ưu Toàn Bộ Thao Tác Di Chuyển Trong Bộ Sưu Tập (`audit-collection-navigation`)

> **Kế hoạch tương ứng**: [PLAN-audit-collection-navigation.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-audit-collection-navigation.md)
> **Phạm vi**: Kiểm toán và khắc phục toàn bộ thao tác di chuyển D-pad, focus restoration, nút Back và chế độ sắp xếp (`TvReorderList`) trên cả 5 khu vực Bộ sưu tập: Hàng Bộ sưu tập trên Home (`CollectionRowSection`, `ModernHomeRows`), Chi tiết Thư mục (`FolderDetailScreen`: TabbedGrid/Rows/FollowLayout), Quản lý Bộ sưu tập (`CollectionManagementScreen`), Trình chỉnh sửa & 4 Picker (`CollectionEditor*`) và Bộ sưu tập TMDB trong Chi tiết phim (`CollectionSection`).

---

## 📋 Task Breakdown (`COL-NAV`)

### Phase 1: Kiểm Toán Sâu Ma Trận Điều Hướng
- [x] **COL-NAV-01**: Kiểm toán sâu `TvReorderList.kt`, `CollectionEditorFolderContent.kt`, 4 màn hình Picker và `ModernHomeRows.kt`; chốt danh sách lỗi D-pad cụ thể
  - **Vai trò**: TV Navigation & Focus Architect
  - **Kết quả**: Xác nhận thiết kế chủ đích chống nhảy focus của `canFocus = firstVisibleItemIndex == 0` ở Pickers và `singleCollection/FolderEditRequester` khi nút `Reorder` bị disabled; khoanh vùng chính xác 4 điểm lỗi thật cần sửa trên `FolderDetailScreen`, `CollectionRowSection` và `CollectionSection`.

### Phase 2: Khắc Phục Di Chuyển Trên Màn Hình Xem Bộ Sưu Tập
- [x] **COL-NAV-02**: Chuẩn hóa chuyển focus `TabRow` ↔ `LeanbackNativeGrid`, phục hồi `focusedIndex`, nút Back và `dpadVerticalFastScroll` trong `FolderDetailScreen.kt`
  - **Vai trò**: Leanback & Grid Navigation Engineer
  - **Phụ thuộc**: `COL-NAV-01`
  - **Mô tả**: Đã nối `onPreviewKeyEvent` (`KEYCODE_DPAD_DOWN`) từ `TabRow` trực tiếp vào `activeGridView`; thêm `BackHandler` cho lưới 1 tab (`tabs.size <= 1`) cuộn lên đầu trước khi thoát; thêm `LaunchedEffect` đồng bộ `focusedIndex` theo `focusedItemKey` khi quay lại từ Detail; sửa `RowsContent` lấy `firstReadyTabIndex` thay vì hardcode `index == 0`.
  - **File**: [FolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailScreen.kt)

- [x] **COL-NAV-03**: Đồng bộ `animationsEnabled` & `focusRestorer` trong `CollectionRowSection.kt`, kiểm tra `ModernHomeRows.kt` và sửa chống nuốt phím lên/xuống trong `CollectionSection.kt`
  - **Vai trò**: Home & Detail UI Engineer
  - **Phụ thuộc**: `COL-NAV-01`
  - **Mô tả**: Đã đồng bộ `horizontalBringIntoViewSpec` theo `NuvioTheme.animationsEnabled` (`tween(110ms)` / `snap()`) trong `CollectionRowSection.kt`; sửa `onNavigateUp`/`onNavigateDown` trong `CollectionSection.kt` trả về kết quả thực của `runCatching { it.requestFocus() }.getOrDefault(false)` để không nuốt phím gây kẹt focus.
  - **File**: [CollectionRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CollectionRowSection.kt), [CollectionSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CollectionSection.kt)

### Phase 3: Khắc Phục Di Chuyển & Sắp Xếp Trong Quản Lý & Chỉnh Sửa Bộ Sưu Tập
- [x] **COL-NAV-04**: Kiểm toán định tuyến `DPAD_DOWN` từ Header xuống List, focus khi `collections.size == 1`, xóa mục và `TvReorderList` trong `CollectionManagementScreen.kt`
  - **Vai trò**: Collection Management Engineer
  - **Phụ thuộc**: `COL-NAV-01`
  - **Mô tả**: Đã xác minh `singleCollectionDownModifier` là cơ chế có chủ đích cho nút `Reorder` bị disabled khi `size == 1`, còn khi `size >= 2` nút `Reorder` bật nên điều hướng tự nhiên theo cột là chính xác; `TvReorderList` & `CollectionManagementViewModelReorderTest` đạt 100%.
  - **File**: [CollectionManagementScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/CollectionManagementScreen.kt)

- [x] **COL-NAV-05**: Kiểm toán di chuyển trong `CollectionEditorScreen.kt`, `CollectionEditorFolderContent.kt`, `CollectionEditorControls.kt` và 4 màn hình Picker
  - **Vai trò**: Collection Editor & Picker Engineer
  - **Phụ thuộc**: `COL-NAV-01`
  - **Mô tả**: Đã xác minh `canFocus = firstVisibleItemIndex == 0` ở Pickers là thiết kế có chủ đích chống nhảy focus lên nút `Done`/`Back` khi đang cuộn nhanh trong `LazyColumn`, và tự bật lại khi cuộn tới phần tử 0; `CollectionEditorViewModelReorderTest` & `DirtyStateTest` đạt 100%.
  - **File**: [CollectionEditorScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/CollectionEditorScreen.kt), [CollectionEditorFolderContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/CollectionEditorFolderContent.kt), [CollectionEditorControls.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/CollectionEditorControls.kt)

### Phase 4: Kiểm Chứng Tự Động & Báo Cáo Nghiệm Thu
- [x] **COL-NAV-06**: Chạy toàn bộ bộ test Collection + `TvReorderList`
  - **Vai trò**: QA & Verification Engineer
  - **Phụ thuộc**: `COL-NAV-02`, `COL-NAV-03`, `COL-NAV-04`, `COL-NAV-05`
  - **Mô tả**: Chạy `:app:testFullDebugUnitTest` cho `com.nuvio.tv.ui.screens.collection.*`, `CollectionsDataStoreSourceMigrationTest`, `TmdbCollectionSourceResolverTest`, `TvReorderList*` → `BUILD SUCCESSFUL` (100% PASS).

- [x] **COL-NAV-07**: Biên dịch đa biến thể (`FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`) và tổng hợp báo cáo chi tiết từng điểm đã khắc phục
  - **Vai trò**: Build & Release Inspector
  - **Phụ thuộc**: `COL-NAV-06`
  - **Mô tả**: Đã biên dịch `compileFullDebugKotlin` và `compilePlaystoreDebugKotlin` đạt `BUILD SUCCESSFUL` (0 lỗi) và báo cáo chi tiết cho người dùng.

---

# Danh Sách Task - Đồng Bộ `origin/dev` → `tet2` (03-12-2026 – 06-12-2026) (`sync-origin-dev-2026-12-06`)

> **Kế hoạch tương ứng**: [PLAN-sync-origin-dev-2026-12-06.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-origin-dev-2026-12-06.md)
> **Phạm vi**: Hợp nhất 77 commit (`feb23fefc..2f7921834`, 142 tệp) từ `origin/dev` (trùng `upstream/dev`) sang `tet2` bằng merge commit có backup; giải quyết 4 tệp `CONFLICT` (`app/build.gradle.kts`, `ContinueWatchingSection.kt`, `HomeViewModelContinueWatching.kt`, `values-fr/strings.xml`), kiểm toán 23 tệp auto-merge giao cắt, vá lỗi ngữ nghĩa ẩn trên test `tet2` (`HomeCatalogLazyPipelineTest.kt`, fake `MetaRepository`), bảo toàn 100% tùy chỉnh `tet2` và báo cáo chi tiết từng quyết định.

---

## 📋 Task Breakdown (`SYNC1206`)

### Phase 1: Sao Lưu An Toàn & Khởi Tạo Merge
- [x] **SYNC1206-01**: Xác nhận ref `origin/dev`, tạo backup `backup-tet2-before-merge-20261206` tại `d18fa2103`, đồng bộ `dev` cục bộ và chạy `git merge --no-commit --no-ff origin/dev`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đã tạo backup `backup-tet2-before-merge-20261206` tại `d18fa2103`, fast-forward `dev` cục bộ lên `2f7921834`, khởi tạo merge và xác nhận khớp đúng 4 tệp conflict.

### Phase 2: Phẫu Thuật Giải Quyết 4 Tệp Xung Đột Trực Tiếp (`CONFLICT`)
- [x] **SYNC1206-02**: Giải quyết xung đột `app/build.gradle.kts` & `values-fr/strings.xml`
  - **Vai trò**: Build & Localization Specialist
  - **Phụ thuộc**: `SYNC1206-01`
  - **Mô tả**: Đã giữ `versionCode = 1234` / `versionName = "1.8.10"` và cấu hình build riêng của `tet2`, gỡ 3 dòng `IMDB_TAPFRAME_API_BASE_URL` theo PR #5004; trong `values-fr/strings.xml` nhận bản chuẩn hóa tiếng Pháp mới đồng thời giữ `app_name = Nuvio TV` và thuộc tính `formatted="false"` trên 2 chuỗi `%`.
  - **File**: [build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts), [strings.xml (fr)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-fr/strings.xml)

- [x] **SYNC1206-03**: Giải quyết xung đột `ContinueWatchingSection.kt` & `HomeViewModelContinueWatching.kt`
  - **Vai trò**: Home & TV UI Engineer
  - **Phụ thuộc**: `SYNC1206-01`
  - **Mô tả**: Đã hòa trộn `CwPremiereBadgeColor`, `CwNewSeasonBadgeColor`, `continueWatchingShouldBlur` (không blur series artwork), `showAiredBadge`, `hideAiredBadge` và nhánh `isPremiere` vào cấu trúc card tối ưu của `tet2`; xóa hàm `formatEpisodeAirDateLabel` trùng lặp & dead code `shouldFetchNextUpTmdbFallback` đồng thời giữ tối ưu cold-start `debounce = 0L` của `tet2`.
  - **File**: [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt), [HomeViewModelContinueWatching.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelContinueWatching.kt)

### Phase 3: Kiểm Toán Auto-Merge & Vá Lỗi Ngữ Nghĩa Ẩn
- [x] **SYNC1206-04**: Kiểm toán toàn bộ 23 tệp auto-merge giao cắt & xác minh 0 dead-code Tapframe
  - **Vai trò**: Architecture & Merge Audit Inspector
  - **Phụ thuộc**: `SYNC1206-02`, `SYNC1206-03`
  - **Mô tả**: Đã rà soát diff trên `MainActivity.kt` (giữ `Screen.LiveTv`, thêm `Screen.Calendar`), `NetworkModule.kt`, `LayoutPreferenceDataStore.kt`, `StreamRepositoryImpl.kt`, `NuvioNavHost.kt`, `Screen.kt`, nhóm Home/Player/Search/Settings và 5 tệp `strings.xml` giao cắt; xác nhận 0 conflict marker và 0 tham chiếu dead-code tới `IMDB_TAPFRAME_API_BASE_URL` / `ImdbTapframeApi`.

- [x] **SYNC1206-05**: Vá lỗi ngữ nghĩa ẩn trên test/call-site của `tet2` (`HomeCatalogLazyPipelineTest.kt`, `CalendarMonthView.kt`)
  - **Vai trò**: Test & Integration Engineer
  - **Phụ thuộc**: `SYNC1206-03`, `SYNC1206-04`
  - **Mô tả**: Đã bổ sung `calendarRepository` (stub `premieres` & `premiereRefreshIds`) vào `HomeCatalogLazyPipelineTest.kt:470`, và sửa `CalendarMonthView.kt:341` đưa `NuvioTheme.motion.easings.emphasized` ra khỏi `LaunchedEffect` (tương thích `@Composable NuvioTheme.motion` và tôn trọng `animationsEnabled` của `tet2`).

### Phase 4: Quét XML, Biên Dịch Đa Flavor & Kiểm Thử Tự Động
- [x] **SYNC1206-06**: Quét 0 khóa XML trùng toàn cục & biên dịch đa flavor (`FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`, `mergeFullDebugResources`)
  - **Vai trò**: Build Verification Engineer
  - **Phụ thuộc**: `SYNC1206-05`
  - **Mô tả**: Quét 194 tệp XML (`errors=0`, 0 conflict marker); biên dịch `compileFullDebugKotlin`, `compilePlaystoreDebugKotlin`, `compileFullDebugUnitTestKotlin`, `mergeFullDebugResources` đạt `BUILD SUCCESSFUL` (0 lỗi).

- [x] **SYNC1206-07**: Chạy Unit Tests cho các tính năng mới từ `origin/dev` và bộ test cốt lõi của `tet2`
  - **Vai trò**: QA & Verification Engineer
  - **Phụ thuộc**: `SYNC1206-06`
  - **Mô tả**: Chạy 778 unit tests → **776/778 PASS** (100% test mới từ `origin/dev` về Calendar, Library Premieres, Usenet/Server Formatter, BDAV DTS-HD, Percent Resume, Badge Rules và toàn bộ TTS/Live TV đạt; 2 test timeout trong `HomeCatalogLazyPipelineTest` là pre-existing trên `tet2`).

### Phase 5: Smoke Test, Chốt Merge Commit & Báo Cáo Chi Tiết
- [x] **SYNC1206-08**: Kiểm tra smoke test (nếu có thiết bị), đóng gói merge commit sạch trên `tet2`, cập nhật `task.md` và xuất báo cáo chi tiết (không push)
  - **Vai trò**: Release Coordinator
  - **Phụ thuộc**: `SYNC1206-07`
  - **Mô tả**: `adb devices -l` trống nên chưa chạy smoke test thực tế; đã tạo merge commit `eaab5916bc61775909ccde44b3e3303d75e82b58`, cập nhật `task.md`, `ERRORS.md`, xuất báo cáo tại `docs/merges/2026-12-06-origin-dev-sync-report.md` và commit tài liệu riêng, không push.

---

# Danh Sách Task - Đồng Bộ `origin/dev` → `tet2` (03-12-2026, đợt 2) (`sync-origin-dev-2026-12-03-r2`)

> **Kế hoạch tương ứng**: [PLAN-sync-origin-dev-2026-12-03-r2.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-origin-dev-2026-12-03-r2.md)
> **Phạm vi**: Tích hợp mọi commit reachable từ `origin/dev` mà `tet2` chưa có, bằng merge commit có backup; giữ nguyên tùy chỉnh `tet2`, chỉ nhận thay đổi upstream sau khi audit và ghi rõ quyết định. Sau fetch cuối, `origin/dev`=`feb23fefc9b1e5eea08446869bc66aa7865157ad`, HEAD cũ `tet2`=`8e3aa008ee3fdfd7b50d0057dd680b986f4c8515`; delta 7 commit. Đã tạo merge commit `b8af070d83df9e50e90d63a1ad82299339d950d8` (parent 1 là HEAD cũ, parent 2 là `origin/dev`) và xác nhận remote là ancestor. Patch tùy chỉnh `app/build.gradle.kts` SHA-256 `463A49EE7CF15C56D820BBE530A0AE28BCF12CCB072CE025DF84CB55D444BE20` đã được khôi phục nguyên trạng ngoài commit. Unit test đạt 72/72; hai variant build thành công. Không có thiết bị Android kết nối nên smoke test chưa chạy. Báo cáo: `docs/merges/2026-12-03-origin-dev-sync-r2-report.md`; chưa push.

---

## 📋 Task Breakdown (`SYNC1203-R2`)

### Phase 1: Làm Mới Nguồn, Sao Lưu và Khởi Tạo Merge
- [x] **SYNC1203-R2-01**: Fetch `origin/dev`, xác nhận delta, ghi status, tạo backup và khởi tạo merge
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đã xác nhận `tet2`=`8e3aa008ee3fdfd7b50d0057dd680b986f4c8515`, `origin/dev`=`feb23fefc9b1e5eea08446869bc66aa7865157ad`, merge-base=`47ab676ed4bbd1066ddc4eaa02aaa7c1ca26b951`; 7 commit/7 tệp source-only, merge-tree sạch. Đã lưu patch Gradle checksum `463A49EE7CF15C56D820BBE530A0AE28BCF12CCB072CE025DF84CB55D444BE20`, tạo backup branch `backup-tet2-before-merge-20261203-r2` tại HEAD, stash riêng Gradle có hash `796e6cd54ccc3afd8c0ec5617e542ec657e51f80`, rồi khởi tạo merge `--no-commit --no-ff` không conflict. Tài liệu và nhật ký lỗi vẫn ngoài index.

### Phase 2: Hòa Trộn Usenet, Native Engine và MPV
- [x] **SYNC1203-R2-02**: Hòa trộn logic phân biệt Usenet namesake/ngày tập và hai regression test
  - **Vai trò**: Usenet Domain Engineer
  - **Phụ thuộc**: `SYNC1203-R2-01`
  - **Mô tả**: Đã audit các nhánh title, ngày phát sóng, repost, thiếu metadata, timeout/cancellation/fallback. Reviewer độc lập không thấy lỗi chặn; ghi nhận tradeoff repost trong 90 ngày sau tập namesake mới. Hai test class Usenet đạt 72/72.

- [x] **SYNC1203-R2-03**: Cập nhật Usenet engine source/manifest và đánh giá nâng MPV có điều kiện
  - **Vai trò**: Native Build & Playback Engineer
  - **Phụ thuộc**: `SYNC1203-R2-01`
  - **Mô tả**: Đối chiếu revision và manifest native. HEAD `tet2` đã dùng `mpv-android-lib` `0.2.2` như upstream, nên merge không đổi `app/build.gradle.kts`; patch/stash đã giữ riêng tùy chỉnh người dùng hạ version làm việc xuống `0.2.1`. Kiểm chứng trên `0.2.2`, rồi khôi phục đúng thay đổi cục bộ sau khi chốt merge và báo cáo kết quả. Không tự tạo prebuilt ngoài quy trình dự án.

### Phase 3: Audit Và Kiểm Chứng
- [x] **SYNC1203-R2-04**: Audit toàn bộ merge diff, conflict và tùy chỉnh `tet2`
  - **Vai trò**: Quality Inspector
  - **Phụ thuộc**: `SYNC1203-R2-02`, `SYNC1203-R2-03`
  - **Mô tả**: Đã rà merge diff và xác nhận staged chỉ gồm 6 tệp dự kiến; không có conflict marker/unmerged. Native manifest khớp cả bốn prebuilt hash sau khi chạy script chính thức. `app/build.gradle.kts` không đổi trong merge, giữ cấu hình `tet2`; patch người dùng vẫn khôi phục được.

- [x] **SYNC1203-R2-05**: Chạy unit test Usenet và compile hai flavor
  - **Vai trò**: Build Verification Engineer
  - **Phụ thuộc**: `SYNC1203-R2-04`
  - **Mô tả**: Đã chạy `:app:testFullDebugUnitTest` lọc hai class (72 test, 0 failure/error/skip), `:app:assembleFullDebug` và `:app:assemblePlaystoreDebug` thành công; prebuilt checker và `git diff --cached --check` đạt. Build có warning AndroidManifest/Kotlin/dependency, không có lỗi.

- [x] **SYNC1203-R2-06**: Smoke test Usenet và MPV trên thiết bị phù hợp
  - **Vai trò**: Playback QA Engineer
  - **Phụ thuộc**: `SYNC1203-R2-05`
  - **Mô tả**: Đã kiểm tra `adb devices -l` bằng ADB từ Android SDK; danh sách trống nên không có thiết bị để cài app hoặc thao tác playback. Smoke test Usenet reconnect và MPV phát/seek/đổi stream chưa chạy; môi trường không có thiết bị.

### Phase 4: Hoàn Tất Và Báo Cáo
- [x] **SYNC1203-R2-07**: Tạo merge commit, hoàn tất task và báo cáo quyết định từng tệp
  - **Vai trò**: Release Coordinator
  - **Phụ thuộc**: `SYNC1203-R2-05`, `SYNC1203-R2-06`
  - **Mô tả**: Đã tạo merge commit `b8af070d83df9e50e90d63a1ad82299339d950d8`; parent thứ hai là `feb23fefc9b1e5eea08446869bc66aa7865157ad` và `origin/dev` là ancestor của HEAD. Đã tạo báo cáo tại `docs/merges/2026-12-03-origin-dev-sync-r2-report.md`, liệt kê đủ 7 commit, quyết định cho từng tệp, tùy chỉnh được giữ và bằng chứng kiểm chứng. Tài liệu được commit riêng; không push.

---

# Danh Sách Task - Đồng Bộ `upstream/dev` → `tet2` (02-12-2026 – 03-12-2026: `f03b74c75` → `47ab676ed`) (`sync-upstream-dev-2026-12-03`)

> **Kế hoạch tương ứng**: [PLAN-sync-upstream-dev-2026-12-03.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-upstream-dev-2026-12-03.md)
> **Phạm vi**: Hợp nhất 8 commit mới nhất (`c980194ec`, PR `#4995`, `#4997`, `#4999`) từ `upstream/dev` (`47ab676ed`) sang `tet2`; giải quyết 1 tệp `CONFLICT` ở `AuthManager.kt` (giữ nguyên tối ưu cold-start `AuthState.FullAccount` của `tet2` trong khi gỡ `AuthDiagnostics` theo upstream); kiểm toán 4 tệp auto-merge giao cắt (`NetworkModule.kt`, `PlayerSettingsDataStore.kt`, `NuvioMpvSurfaceView.kt`, `values-it/strings.xml`) và xác minh Moshi codegen (`MDBListRatingDtos.kt`) + đa flavor build/tests.

---

## 📋 Task Breakdown (`SYNC1203`)

### Phase 1: Sao Lưu, Đồng Bộ Nhánh `dev` & Khởi Tạo Merge
- [x] **SYNC1203-01**: Tạo nhánh dự phòng `backup-tet2-before-merge-20261203` tại `2a6d19bfd`, fast-forward `dev` cục bộ lên `47ab676ed` và chạy `git merge --no-commit --no-ff upstream/dev`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đã tạo điểm khôi phục `backup-tet2-before-merge-20261203` tại `2a6d19bfd`, fast-forward `dev` cục bộ lên `47ab676ed` và khởi tạo merge không tự commit.

### Phase 2: Giải Quyết Xung Đột & Kiểm Toán Auto-Merge
- [x] **SYNC1203-02**: Giải quyết xung đột `AuthManager.kt`
  - **Vai trò**: Auth & Cold-Start Engineer
  - **Mô tả**: Đã nhận đầy đủ việc gỡ bỏ `AuthDiagnostics` / `AuthDiagnosticReportRepository` + dọn tệp `auth_diagnostics_queue.jsonl` của commit `c980194ec`, đồng thời giữ nguyên khối tối ưu cold-start xuất sớm `_authState.value = AuthState.FullAccount(...)` trước `validateAuthenticatedSession(force = false)` của `tet2`.
  - **File**: [AuthManager.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/auth/AuthManager.kt)

- [x] **SYNC1203-03**: Kiểm toán 4 tệp auto-merge giao cắt (`NetworkModule.kt`, `PlayerSettingsDataStore.kt`, `NuvioMpvSurfaceView.kt`, `values-it/strings.xml`) & kiểm tra 0 tham chiếu dead-code
  - **Vai trò**: Architecture & Merge Audit Inspector
  - **Mô tả**: Đã kiểm tra `NetworkModule.kt` giữ `Dispatcher(32/12)` + `ArcDns.onChange`; `PlayerSettingsDataStore.kt` & `NuvioMpvSurfaceView.kt` nhận mặc định `HARDWARE_DIRECT` (PR #4999) đồng thời giữ nguyên `SubtitleFontOption`/TTS/Surround/`markMediaRequested` → `applyHeaders`/IPTV; `values-it/strings.xml` giữ `Nuvio TV`; `git grep` xác nhận 0 tham chiếu code chết tới `AuthDiagnostics*`/`AuthDiagnosticReport*`.
  - **File**: [NetworkModule.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/di/NetworkModule.kt), [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt), [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt), [strings.xml (it)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-it/strings.xml)

### Phase 3: Quét Tài Nguyên XML & Biên Dịch Đa Flavor
- [x] **SYNC1203-04**: Quét 0 khóa XML trùng trên toàn bộ `app/src/main/res/values*/*.xml` & biên dịch `FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`, `mergeFullDebugResources`
  - **Vai trò**: Build & Resource Verification Engineer
  - **Mô tả**: Quét 186 tệp XML trên 42 thư mục ngôn ngữ (`errors=0`, 0 conflict marker); biên dịch `FullDebug` (4m 25s) và `PlaystoreDebug` (3m 16s) bao gồm Moshi codegen trên `MDBListRatingDtos.kt` đạt `BUILD SUCCESSFUL` (0 lỗi).

### Phase 4: Kiểm Thử Tự Động
- [x] **SYNC1203-05**: Chạy các bộ Unit Test liên quan (`core.auth.*`, `data.remote.dto.mdblist.*`, `data.mdblist.*`, `data.local.*`, `UserAgentFallbackTest`, `PlaybackNetworkingSslVerificationTest`, `core.tts.*`, `features.livetv.*`)
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Chạy 59 suite / 497 unit test đạt **497/497 PASS (0 fail, 0 skip)** (`BUILD SUCCESSFUL in 1m 12s`).

### Phase 5: Hoàn Tất Merge Commit & Báo Cáo Chi Tiết
- [x] **SYNC1203-06**: Đóng gói commit merge sạch trên `tet2`, cập nhật `task.md` và xuất báo cáo chi tiết
  - **Vai trò**: Release Coordinator
  - **Mô tả**: Đã tạo commit merge chuẩn trên `tet2` + commit `docs:` cho `PLAN-sync-upstream-dev-2026-12-03.md` & `task.md` (không tự push), xuất báo cáo chi tiết bằng Tiếng Việt.

---

# Danh Sách Task - Đồng Bộ `upstream/dev` → `tet2` (02-12-2026 — Đợt 2: `b1ee225d5` → `f03b74c75`) (`sync-upstream-dev-2026-12-02-r2`)

> **Kế hoạch tương ứng**: [PLAN-sync-upstream-dev-2026-12-02-r2.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-upstream-dev-2026-12-02-r2.md)
> **Phạm vi**: Hợp nhất 31 commit (11 PRs: `#4984`, `#4980`, `#4979`, `#4990`, `#4992`, `#4994`, `#4854`, `#4928`, `#4963`, `#4919`, `#4996`) từ `upstream/dev` (`f03b74c75`) sang `tet2`; giải quyết 10 tệp `CONFLICT` (1 `modify/delete` ở `ContentCard.kt` + 9 `content`); kiểm toán 18 tệp auto-merge giao cắt với tùy chỉnh `tet2` (Live TV/IPTV headers, `NuvioExoPlayerPerformanceHelper`, `LeanbackNativeRow`, `NuvioTheme.animationsEnabled`, TTS & Auto Stereo 2.0, `AutomaticSubtitleSync` TV-safe).

---

## 📋 Task Breakdown (`SYNC1202-R2`)

### Phase 1: Sao Lưu, Đồng Bộ Nhánh `dev` & Khởi Tạo Merge
- [x] **SYNC1202-R2-01**: Tạo nhánh dự phòng `backup-tet2-before-merge-20261202-r2` tại `cbb846250`, fast-forward nhánh `dev` cục bộ lên `f03b74c75` và chạy `git merge --no-commit --no-ff upstream/dev`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đã tạo điểm khôi phục tức thì `backup-tet2-before-merge-20261202-r2` tại `cbb846250`, fast-forward nhánh `dev` cục bộ lên `f03b74c75` khớp với `upstream/dev` & `origin/dev`, khởi tạo merge không tự commit và giữ xóa `ContentCard.kt` (`git rm`).

### Phase 2: Phẫu Thuật Giải Quyết 10 Tệp Xung Đột Trực Tiếp (`CONFLICT`)
- [x] **SYNC1202-R2-02**: Giải quyết xung đột nhóm Card UI (`ContentCard.kt`, `LightweightCard.kt`, `GridContentCard.kt`) (`ui-home-specialist`)
  - **Vai trò**: TV UI & Compose Performance Engineer
  - **Mô tả**: Giữ xóa `ContentCard.kt` (`git rm` vì `tet2` dùng `LeanbackNativeRow`); giữ tối ưu `zIndex`/`CardGlowElement` của `tet2` và thêm `focusedScale` tôn trọng `NuvioTheme.animationsEnabled` trong `LightweightCard.kt`; nâng cấp `GridContentCard.kt` sang `LightweightCard` nhưng giữ trọn `posterFocusRing`, `nuvioCardDepth`, `nuvioOffscreenStrategy`, `LocalAlwaysBackdropWithLogo` và `imageCrossfade = false`.
  - **File**: [LightweightCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LightweightCard.kt), [GridContentCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/GridContentCard.kt)

- [x] **SYNC1202-R2-03**: Giải quyết xung đột `HomeViewModel.kt` (`ui-home-specialist`)
  - **Vai trò**: Home & Continue Watching Engineer
  - **Mô tả**: Truyền thêm `nextUpFromFurthestEpisode = layoutPreferenceDataStore.nextUpFromFurthestEpisode.first()` vào `mergeContinueWatchingItems(...)` và giữ nguyên toàn bộ tùy chỉnh khởi động/prefetch/cache của `tet2`.
  - **File**: [HomeViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModel.kt)

- [x] **SYNC1202-R2-04**: Giải quyết xung đột nhóm Mạng & MPV (`PlayerPlaybackNetworking.kt`, `NuvioMpvSurfaceView.kt`) (`playback-net-mpv-specialist` + vá Critical `quality-inspector`)
  - **Vai trò**: Playback Networking & MPV Engineer
  - **Mô tả**: Hòa trộn `UserAgentFallbackInterceptor` (428/403 retry `NuvioPlayer/1.0`) với `IptvHeaderProvider.mergeWithDefaults`, S3/R2 `Authorization` guard, `NuvioExoPlayerPerformanceHelper.applyNetworkOptimizations` và `canReusePrewarmFor` trong `PlayerPlaybackNetworking.kt` (thêm guard `FallbackUserAgentTag`); trong `NuvioMpvSurfaceView.kt`, áp dụng `IptvHeaderProvider.mergeWithDefaults` trước khi đưa qua `extractMpvUserAgentAndHeaders`, đồng thời sửa thứ tự gọi `markMediaRequested(url)` trước `applyHeaders(url, headers)` theo phát hiện Critical của `quality-inspector` để không mất header IPTV ở lần phát đầu và không rò URL cũ khi chuyển kênh.
  - **File**: [PlayerPlaybackNetworking.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerPlaybackNetworking.kt), [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt)

- [x] **SYNC1202-R2-05**: Giải quyết xung đột nhóm Phụ đề & Player UI (`AutomaticSubtitleSync.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`, `PlayerScreen.kt`) (`subtitle-player-i18n-specialist`)
  - **Vai trò**: Player UI & Subtitle Sync Engineer
  - **Mô tả**: Nối `episode: SubtitleEpisode?` vào `AutomaticSubtitleSync` đồng thời giữ `autoSyncDispatcher` đơn luồng nền & `skipTailProbe` của `tet2` + nhận `validatedSubtitleBody` mới; trong `SubtitleTiming.kt` giữ `showTtsOverlay = false` & import sạch đồng thời nhận `userAgentFallbackInterceptor` + `SubtitleDownloadBody.decode`; trong `PlayerScreen.kt` nhận `OnSetPlaybackPaused` & `canPause`, cập nhật `label` của `tet2` theo `canPause`.
  - **File**: [AutomaticSubtitleSync.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutomaticSubtitleSync.kt), [PlayerRuntimeControllerSubtitleTiming.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerSubtitleTiming.kt), [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt)

- [x] **SYNC1202-R2-06**: Giải quyết xung đột `values-vi/strings.xml` & kiểm tra trùng khóa XML toàn cục (`subtitle-player-i18n-specialist`)
  - **Vai trò**: Localization & Resource Specialist
  - **Mô tả**: Giữ đúng 1 bản dịch Tiếng Việt cho 6 khóa mới của PR #4980 (chống trùng khóa AAPT2), nhận bỏ dấu `.` ở `layout_blur_unwatched` & `layout_expand_poster`, và quét 130 tệp `app/src/main/res/values*/strings*.xml` xác nhận `errors=0` / 0 conflict marker.
  - **File**: [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

### Phase 3: Kiểm Toán 18 Tệp Auto-Merge & Rà Soát Độc Lập (`quality-inspector`)
- [x] **SYNC1202-R2-07**: Rà soát diff sau merge toàn bộ 18 tệp auto-merge giao cắt & kiểm tra độc lập bằng `quality-inspector`
  - **Vai trò**: Architecture Audit & Quality Inspector
  - **Mô tả**: Xác minh không mất tùy chỉnh `tet2` nào (`skipTailProbe`, `subtitleCueTracker.updateTextWithTiming`, `NuvioExoPlayerPerformanceHelper`, `IptvHeaderProvider`, `publishPartyPlayback`, TTS/Audio/Stats HUD) trên 18 tệp auto-merge; `quality-inspector` rà soát độc lập toàn bộ mã nguồn và phát hiện 1 lỗi Critical về thứ tự `applyHeaders` / `markMediaRequested` trong `NuvioMpvSurfaceView.kt`, đã được khắc phục triệt để và xác minh lại.

### Phase 4: Biên Dịch Đa Flavor & Kiểm Thử Tự Động
- [x] **SYNC1202-R2-08**: Chạy biên dịch cả 2 flavor (`FullDebug`, `PlaystoreDebug`, `FullDebugUnitTestKotlin`, `mergeFullDebugResources`)
  - **Vai trò**: Build Verification Engineer
  - **Mô tả**: Đã chạy `.\gradlew.bat :app:compileFullDebugKotlin :app:compileFullDebugJavaWithJavac :app:compilePlaystoreDebugKotlin :app:mergeFullDebugResources` sau bản vá cuối cùng → `BUILD SUCCESSFUL` (0 lỗi).

- [x] **SYNC1202-R2-09**: Chạy các bộ Unit Test mới từ upstream, TTS/Player/Home/Leanback/LiveTV/TorrServer và full suite `:app:testFullDebugUnitTest`
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Chạy lại toàn bộ cụm 43 suite / 386 unit test liên quan (11 PR mới + TTS + AutoSync + Leanback + Live TV + TorrServer) sau bản vá cuối → **386/386 PASS (0 fail, 0 skip)**. (Trên toàn bộ suite 4.600 test trước bản vá `NuvioMpvSurfaceView`, 4.593 pass / 2 skipped / 7 fail đều là test pre-existing thuộc mã cũ `tet2`, và `compilePlaystoreDebugUnitTestKotlin` fail do `PluginBinaryFetchTest` phụ thuộc `PluginRuntime` của flavor `full`).

### Phase 5: Hoàn Tất Merge Commit & Báo Cáo Chi Tiết
- [x] **SYNC1202-R2-10**: Đóng gói commit merge sạch trên `tet2`, tạo `walkthrough.md` & xuất báo cáo chi tiết từng hạng mục giữ nguyên / thay thế / hòa trộn
  - **Vai trò**: Release Coordinator
  - **Mô tả**: Tạo commit merge chuẩn trên `tet2` + commit `docs:` cho `PLAN-sync-upstream-dev-2026-12-02-r2.md` & `task.md` (không push tự động), xuất `walkthrough.md` và báo cáo chi tiết bằng Tiếng Việt.

---

# Danh Sách Task - Rà Soát & Khắc Phục Chuyên Sâu Cơ Chế Phiên Âm TTS Vòng 2 (`review-tts-transliteration-r2`)

> **Kế hoạch tương ứng**: [PLAN-review-tts-transliteration-r2.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-review-tts-transliteration-r2.md)
> **Phạm vi**: Xử lý 12 lỗ hổng vòng 2 sau kiểm toán phản biện (Số La Mã, viết tắt có dấu chấm & danh xưng, chữ Latin châu Âu, lỗi chính tả `g/gh` & `c/k` & `-inh/-ích` & dấu âm tắc, số nhiều tiếng Anh, từ rút gọn `'s`, Magic-E, `x=/ks/`, tối ưu hot-path, preload trước Preview và Linter chính tả tiếng Việt toàn diện).

---

## 📋 Task Breakdown (`TTS-PHON-R2`)

### Phase 1: Số La Mã, Cụm Viết Tắt Dấu Chấm, Danh Xưng & Bảo Vệ Rút Gọn
- [x] **TTS-PHON-R2-01**: Chặn đánh vần nhầm Số La Mã (`II`, `III`, `IV`, `VII`, `IX`, `XIV`, `XX`, `XXI`) & hỗ trợ đọc tự nhiên theo ngữ cảnh thứ tự
  - **Vai trò**: NLP / Subtitle Pattern Engineer
  - **Mô tả**: Thêm Roman Numeral guard trong `shouldSpellOutAcronym()` (tuyệt đối không đọc `"Thế chiến II"` thành `"ai ai"`, `"Chương IV"` thành `"ai vi"`, `"Thế kỷ XX"` thành `"ích ích"`), hỗ trợ đọc số đếm tiếng Việt khi đi sau danh từ chỉ thứ tự (*Thế chiến, Phần, Chương, Tập, Mùa, Thế kỷ, Vua...*).
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

- [x] **TTS-PHON-R2-02**: Hỗ trợ cụm viết tắt dấu chấm (`F.B.I.`, `U.S.A.`, `U.K.`, `D.C.`, `J.K.`, `J.R.R.`, `a.m.`, `p.m.`), danh xưng (`Mr.`, `Mrs.`, `Ms.`, `Dr.`, `Jr.`, `Sr.`, `St.`, `vs.`) & bảo vệ rút gọn `'s`
  - **Vai trò**: NLP / Subtitle Pattern Engineer
  - **Mô tả**: Gom cụm chữ cái viết tắt phân tách bằng dấu chấm để tra từ điển / đánh vần chuẩn; bảo toàn khoảng trắng/dấu câu kế tiếp khi `skipUntil` cắt ngang token non-word; khớp trọn bộ danh xưng kèm dấu chấm; chặn `stripPossessiveSuffix()` không cắt `'s` trên từ rút gọn (`she's`, `who's`, `he's`, `it's`, `that's`, `what's`, `there's`, `let's`).
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

### Phase 2: Số Nhiều Tiếng Anh, Bảo Vệ Non-ASCII & Nâng Cấp G2P V2
- [x] **TTS-PHON-R2-03**: Bổ sung tra cứu dạng số ít cho số nhiều tiếng Anh (`-s`, `-es`, `-ies`) & khóa Non-ASCII Latin khỏi G2P tiếng Anh
  - **Vai trò**: Vietnamese Phonetics / G2P Engineer
  - **Mô tả**: Khi khóa kết thúc bằng `-s`/`-es`/`-ies` trượt từ điển, tự động tra dạng số ít hợp lệ (`Files`→`phai`, `Games`→`ghêm`, `Zombies`→`dôm bi`, `Vampires`→`vam pai ơ`, `Videos`→`vi đê ô`, `Hackers`→`hách cơ`, `Skywalkers`→`Xờ cai oóc cơ`, `Cities`→`xi ti`, `Bosses`→`Bót`); giới hạn `isLikelyEnglishProperName` chỉ nhận chữ ASCII để không làm cụt/lọt ký tự trên `Müller`, `Zürich`, `François`, `Zoë`, `Naïve`, `Björk`, `Sören`.
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

- [x] **TTS-PHON-R2-04**: Nâng cấp G2P V2 (`-inh`/`-ích`/`-ênh`/`-ếch`, `x` giữa từ = `/ks/`, Magic-E + `-es`, nhánh `w+â`)
  - **Vai trò**: Vietnamese Phonetics / G2P Engineer
  - **Mô tả**: Đổi `c/ng` sau `i/ê` sang `ch/nh` (`Díc`→`Dích`, `Ríc`→`Rích`, `ling`→`linh`); tách `x` giữa từ thành `c` + `x` (`Dixon`→`Đích xơn`, `Galaxy`→`Ga lác xi`); bổ sung Magic-E (`a_e`/`i_e`/`o_e`) và xử lý `-es` sau silent `e` (`Fine`→`Phai`, `Blake`→`Bờ lếch`, `Grimes`→`Gờ ram`); bổ sung nhánh `â/ấ` trong `formatWGlideSyllable` (`way`→`uây`).
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

### Phase 3: Tối Ưu Hot Path & Coordinator Preload
- [x] **TTS-PHON-R2-05**: Loại bỏ cấp phát tạm trên hot path & preload an toàn trước "Nghe thử" khi TTS đang tắt
  - **Vai trò**: Performance & TTS Coordinator Engineer
  - **Mô tả**: Chỉ gọi `substring` khi `candidate.caseRule != CaseRule.ANY`; đưa các `setOf(...)` trong `formatVietnameseSyllable` lên `companion object`; kích hoạt `ensureDictionaryPreloaded()` 1 lần trong `SubtitleTtsCoordinator` ngay khi `transliterateEnglishNames == true` (kể cả khi `enabled == false`) để bấm Nghe thử không parse đồng bộ trên Main Thread.
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt), [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt)

### Phase 4: Chuẩn Hóa Chính Tả Tiếng Việt Tuyệt Đối Cho Từ Điển TSV
- [x] **TTS-PHON-R2-06**: Sửa 11 lỗi chính tả `g/gh`, `c/k`, thiếu dấu âm tắc, 10 lỗi `-ing`/`-ic` & bổ sung thuật ngữ phim/TV vào `tts_en_vi_dict.tsv`
  - **Vai trò**: Linguistic Data Specialist
  - **Mô tả**: Sửa `give up`→`ghíp ắp`, `game`→`ghêm`, `gate`→`ghết`, `golden gate`→`Gôn đơn Ghết`, `gimli`→`Ghim li`, `geoffrey`→`Giép phờ ri`, `campbell`→`Kem bồ`, `hercule poirot`→`Héc kiu Poa rô`, `president`→`Pờ re di đơn`, `hong kong`→`Hồng Công`; đổi toàn bộ `-ing`/`-ic` (`King`, `Ring`, `đing`, `Ha rinh tơn`, `Phờ rinh`, `xờ pích`) sang `-inh`/`-ích`; bổ sung thuật ngữ phim/TV & tên châu Âu (`X-Men`, `T-Rex`, `Sci-Fi`, `HEVC`, `AV1`, `MP3`, `MP4`, `5G`, `1080p`, `60fps`, `Dolby Vision`, `DTS-HD`, `HDR10`, `Avengers`, `Zürich`, `Müller`, `François`, `Pokémon`, `Beyoncé`, `Chloé`, `Zoë`, `naïve` — tổng `1.153` mục, `0` vi phạm chính tả).
  - **File**: [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv)

### Phase 5: Linter Chính Tả Nghiêm Ngặt & Kiểm Chứng Toàn Diện Vòng 2
- [x] **TTS-PHON-R2-07**: Nâng cấp Linter chính tả tiếng Việt đầy đủ, thêm 12 bộ Regression Test vòng 2 & chạy biên dịch đa biến thể
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Đã bổ sung 3 quy tắc kiểm tra vào `validateVietnamesePhonetics()` (dấu sắc/nặng bắt buộc trên âm tắc, luật `c/k`/`g/gh`/`ng/ngh`, cấm `i+c`/`i+ng`/`ê+c`/`ê+ng`/`ơ+ch`); viết regression test cho cả 12 phát hiện R2; chạy `:app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin` & `:app:testFullDebugUnitTest --rerun --tests "com.nuvio.tv.core.tts.*" --tests "com.nuvio.tv.ui.screens.player.*Tts*"` → **102/102 PASS (0 lỗi, 0 bỏ qua)**.
  - **File**: [EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt), [SubtitleTtsCoordinatorLifecycleTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinatorLifecycleTest.kt)

---

# Danh Sách Task - Kiểm Toán & Nâng Cấp Cơ Chế Phiên Âm TTS (Anh → Việt) (`audit-fix-tts-transliteration`)

> **Kế hoạch tương ứng**: [PLAN-audit-fix-tts-transliteration.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-audit-fix-tts-transliteration.md)
> **Phạm vi**: Khắc phục toàn bộ 15 lỗ hổng đã kiểm toán trong hệ thống phiên âm phụ đề offline (`TtsPhoneticDictionary`, `EnglishToVietnameseTransliterator`, `tts_en_vi_dict.tsv`, `SubtitleTtsCoordinator`, bộ Unit Tests), bảo vệ tuyệt đối phụ đề tiếng Việt (kể cả VIẾT HOA toàn bộ) và chuẩn hóa 100% đầu ra theo ngữ âm tiếng Việt cho Google TTS `vi-VN`.

---

## 📋 Task Breakdown (`TTS-PHON`)

### Phase 1: Nâng Cấp Bộ Nạp & Lập Chỉ Mục Từ Điển
- [x] **TTS-PHON-01**: Nâng cấp `TtsPhoneticDictionary` hỗ trợ khóa chứa `-`/`.`/`&`, cột cờ hoa/thường (`upper`/`title`) & `Locale.ROOT`
  - **Vai trò**: Android Core / Data Structures Engineer
  - **Mô tả**: Lập chỉ mục toàn bộ khóa đa thành phần (bao gồm 6 mục chết `spider-man`, `wi-fi`, `middle-earth`, `obi-wan`, `feyd-rautha`, `k.o`) vào `phrasesByFirstWord`; hỗ trợ cột thứ 3 tùy chọn (`any`/`upper`/`title`) trong TSV; sửa `.lowercase(Locale.ROOT)`; không cache từ điển rỗng khi đọc asset lỗi tạm thời và nâng priority thread preload lên `NORM_PRIORITY - 1`.
  - **File**: [TtsPhoneticDictionary.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/TtsPhoneticDictionary.kt)

### Phase 2: Vá Lỗi Lõi Tokenizer, Phrase Matching, ALL-CAPS & Bảo Vệ Tiếng Việt
- [x] **TTS-PHON-02**: Sửa `TOKEN_REGEX`, dấu nháy cong `’`, trích dẫn `'...'`, sở hữu cách `'S`/`’s`, URL/Email giữa câu & khớp cụm `regionMatches`
  - **Vai trò**: NLP / Text Processing Engineer
  - **Mô tả**: Không nuốt dấu nháy đơn biên từ (`'Tony Stark'`, `'Thanos'`); gộp đúng `'`/`’` nội từ (`John’s`, `O’Conner`, `You’re`); xử lý sở hữu cách không phân biệt hoa thường cho cả từ đơn và cụm từ; bỏ qua URL/Email ở bất kỳ vị trí nào trong câu; thay `lowerText.startsWith(...)` bằng so khớp trực tiếp an toàn chỉ số Unicode và giảm cấp phát RAM.
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

- [x] **TTS-PHON-03**: Bổ sung ALL-CAPS Acronym Guard & bảo vệ từ tiếng Việt chứa `oo` / cấu trúc âm tiết Việt
  - **Vai trò**: NLP / Text Processing Engineer
  - **Mô tả**: Chặn đánh vần nhầm các câu tiếng Việt VIẾT HOA toàn bộ (`XIN CHÀO CÁC BẠN`, `PHIM HÀNH ĐỘNG MỸ`, `ANH TRAI`) và từ tiếng Anh phát âm được (`MORGAN`, `CARL`, `RICK`, `COVID`); bảo vệ từ tiếng Việt hợp lệ chứa `oo` (`xoong`, `boong`, `soong`, `mooc`, `cooc`) và giữ nguyên kiểu chữ hoa/thường theo token gốc.
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

### Phase 3: Thiết Kế Lại Rule-Based G2P Tách Âm Tiết Chuẩn Tiếng Việt
- [x] **TTS-PHON-04**: Viết lại `applyRuleBasedPhonetics` với quy tắc ngữ cảnh & tách âm tiết hợp lệ ngữ âm Việt
  - **Vai trò**: Vietnamese Phonetics / G2P Engineer
  - **Mô tả**: Sửa lỗi intervocalic `r` (`Faraday`, `Derek`, `Fury`), bổ sung quy tắc `c/g/x/qu/-tion/-ture/-le`, bổ sung nhận diện danh từ riêng viết hoa đa âm tiết/âm cuối ngoại lai (`Derek`, `Leonard`, `Baratheon`, `Meredith`), tách âm tiết có dấu cách và chuẩn hóa phụ âm đầu/cuối đúng hệ ngữ âm tiếng Việt (không tạo chuỗi dính không đọc được như `Phitdgơald`, `Hophstadtơ`, `Uolâuitd`, `Dixuulph`).
  - **File**: [EnglishToVietnameseTransliterator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliterator.kt)

### Phase 4: Kiểm Toán & Làm Sạch Dữ Liệu Từ Điển (`tts_en_vi_dict.tsv`)
- [x] **TTS-PHON-05**: Chuẩn hóa toàn bộ 1.104 mục trong `tts_en_vi_dict.tsv` (sửa 47 lỗi ngữ âm, gắn cờ hoa/thường, đồng bộ 13 cụm từ)
  - **Vai trò**: Linguistic Data Specialist
  - **Mô tả**: Sửa 3 mục dính âm tiết, 12 mục chứa `z`, 9 phụ âm cuối ngoại lai, 23 vần phi tiếng Việt; sửa các mục sai/phản cảm (`who`, `fast food`, `congratulations`, `luke`, `brook`, `idol`, `gordon`, `london`, `marcus`, `baines`, `shanks`, `bus`, `fan`, `live`, `rna`, `eur`); gắn cờ `upper`/`title` ở cột 3 (`US`, `WHO`, `UK`, `AR`, `HR`, `ID`, `PR`, `VR`, `Chen`, `Don`, `Mia`, `Sam`, `Wu`...); xử lý các mục dịch nghĩa (`prince`, `tower`, `kiss`, `hug`, `gotham city`, `middle-earth`), đồng bộ 13 cặp cụm từ – từ đơn và chuẩn hóa 181 cụm phụ âm đầu ngoại lai (0 vi phạm ngữ âm).
  - **File**: [tts_en_vi_dict.tsv](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/assets/tts_en_vi_dict.tsv)

### Phase 5: Sửa Luồng Tích Hợp `SubtitleTtsCoordinator`
- [x] **TTS-PHON-06**: Sửa logic xác định `isVietnameseTarget` theo giọng thực tế & bổ sung `preloadAsync()` không chặn Main Thread
  - **Vai trò**: Player TTS Architecture Engineer
  - **Mô tả**: Tách hàm thuần `isVietnameseTtsTarget(config, activeVoiceName, voices)` ưu tiên giọng được chọn / đang hoạt động trước khi fallback `preferredLanguageCode` (hỗ trợ cả `vi` và `vie`); gọi `transliterator?.preloadAsync()` trong `applyConfigUpdate` để loại bỏ parse TSV đồng bộ trên Main Thread.
  - **File**: [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt)

### Phase 6: Kiểm Thử Tự Động & Nghiệm Thu
- [x] **TTS-PHON-07**: Viết Dictionary Integrity Linter Test & bộ Regression Tests cho 15 lỗ hổng đã phát hiện
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Thêm test quét 100% file `tts_en_vi_dict.tsv` (0 dead key, 0 ký tự `f/j/w/z`, 0 dính âm tiết, 0 phụ âm cuối ngoại lai, 0 trùng khóa); thay thế test rỗng `Cho`/`đi song`; phủ đầy đủ test ALL-CAPS tiếng Việt, nháy cong/trích dẫn, URL/Email giữa câu, `boong`/`xoong`, chất lượng âm tiết rule-based, benchmark `< 500ms` và test `isVietnameseTtsTarget` + `preloadAsync` trong `SubtitleTtsCoordinatorLifecycleTest`.
  - **File**: [EnglishToVietnameseTransliteratorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/EnglishToVietnameseTransliteratorTest.kt), [SubtitleTtsCoordinatorLifecycleTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinatorLifecycleTest.kt)

- [x] **TTS-PHON-08**: Chạy biên dịch đa biến thể (`full`, `playstore`), toàn bộ `com.nuvio.tv.core.tts.*` & `*Tts*` unit tests
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Đã chạy `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:testFullDebugUnitTest --tests "com.nuvio.tv.core.tts.*" --tests "com.nuvio.tv.ui.screens.player.*Tts*"` → `BUILD SUCCESSFUL` (100% PASS, 0 lỗi, 0 bỏ qua). Sẵn sàng kiểm thử nghe thực tế trên Android TV.

---

# Danh Sách Task - Đồng Bộ Nhánh `upstream/dev` → `tet2` (26-11-2026 Đến 01-12-2026) (`sync-dev-2026-12-01`)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-12-01.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-12-01.md)
> **Phạm vi**: Hợp nhất 135 commit (56 PRs + 1 commit trực tiếp: `9eb83996f` → `47a35629b`) từ `upstream/dev` sang `tet2`; giải quyết 20 file `CONFLICT` (19 `content` + 1 `modify/delete` ở `ContentCard.kt`); bảo toàn 100% tùy chỉnh riêng trên `tet2` (phiên âm EN→VI Offline TTS, sửa focus/poster ngang Bộ sưu tập & Modern Home, release script 10 bản, Leanback 60fps, Google TTS Auto Stereo 2.0, Live TV DRM, TorrServer, Native Sidebar + Legacy Blur, Ambient Mode & Trailer 1080p); vá 2 lỗi ẩn auto-merge (debounce `prefetchDetailMeta` & hợp nhất 2 đường DRM) và port 3 nâng cấp lên tầng Leanback (`modernPosterLabelsEnabled`, `formatRuntimeMinutes`, `firstGraphemeOrNull`).

---

## 📋 Task Breakdown (`SYNC1201`)

### Phase 1: Sao Lưu An Toàn & Khởi Chạy Merge
- [x] **SYNC1201-01**: Tạo nhánh dự phòng `backup-tet2-before-merge-20261201` tại `94c31f416` và fast-forward nhánh `dev` cục bộ lên `47a35629b`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đảm bảo điểm khôi phục tức thì tại `94c31f416` trước khi merge và đồng bộ nhánh `dev` cục bộ khớp 100% với `upstream/dev` & `origin/dev`.

- [x] **SYNC1201-02**: Thực thi lệnh hợp nhất `git merge --no-ff upstream/dev` vào nhánh `tet2`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Chạy merge không fast-forward và đối chiếu khớp đúng danh sách 20 tệp `CONFLICT` từ mô phỏng `git merge-tree`.

### Phase 2: Phẫu Thuật Giải Quyết 20 Tệp Xung Đột Trực Tiếp (`CONFLICT`)
- [x] **SYNC1201-03**: Giải quyết xung đột nhóm Shell, Home & Search (8 tệp: `MainActivity.kt`, `CatalogRowSection.kt`, `ContentCard.kt`, `ContinueWatchingSection.kt`, `HomeViewModelPresentationPipeline.kt`, `ModernHomeHero.kt`, `ModernHomeRows.kt`, `SearchDiscoverSection.kt`)
  - **Vai trò**: TV UI, Leanback & Home Performance Engineer
  - **Mô tả**: Giữ Native Sidebar + áp dụng `isRtlLayout()` trong `MainActivity.kt`; giữ `LeanbackNativeRow` trong `CatalogRowSection.kt` + xóa `ContentCard.kt` (`git rm`); giữ `posterTitleStyle()` trong `ContinueWatchingSection.kt`; giữ `LeanbackModernRow` + tự nhận diện poster ngang TV trong `ModernHomeRows.kt`; giữ `LeanbackNativeGrid` trong `SearchDiscoverSection.kt`; dọn imports `ModernHomeHero.kt` (giữ `snap` cho `snap<Float>()`) với `HeroAgeRatingStatusBadges`; hợp nhất `HomeViewModelPresentationPipeline.kt` giữ `modernPosterLabelsEnabled` + debounce `detailMetaPrefetchJob`.

- [x] **SYNC1201-04**: Giải quyết xung đột nhóm Chi tiết & Diễn viên (4 tệp: `CastDetailScreen.kt`, `CastSection.kt`, `EpisodesSection.kt`, `MetaDetailsScreen.kt`)
  - **Vai trò**: TV Detail Navigation & Focus Engineer
  - **Mô tả**: Gộp imports `CastDetailScreen.kt`; giữ `LeanbackNativeRow` trong `CastSection.kt` & `EpisodesSection.kt` (cập nhật `isRtlLayout()`, `upFocusRequester: FocusRequester? = null` và `onNavigateUp` trả `false` khi null); hợp nhất `MetaDetailsScreen.kt` cấy `focusHeroFromOffscreen()` không nhân đôi biến, giữ `episodeRowStayVerticalResponder` ổn định và hợp nhất `upFocusRequester` cho `EpisodesRow`.

- [x] **SYNC1201-05**: Giải quyết xung đột nhóm Trình phát, ClearKey DRM & Nguồn phát (6 tệp: `Screen.kt`, `PlayerMediaSourceFactory.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerInitialization.kt`, `PlayerScreen.kt`, `StreamScreen.kt`)
  - **Vai trò**: Media3/MPV Playback & DRM Integration Engineer
  - **Mô tả**: Giữ `drmType`/`drmKey` + thêm `clearKeys` trong `Screen.kt`; thống nhất `effectiveDrmSessionManagerProvider` (Live TV DRM + Plugin `ClearKeyDrmSessionManager`) trong `PlayerMediaSourceFactory.kt`; giữ cả 2 nhóm thuộc tính DRM + thêm `drmNeedsExoPlayer` trong `PlayerRuntimeController.kt` & `Initialization.kt`; giữ thanh điều khiển hiển thị trực tiếp nút trong `PlayerScreen.kt` (giữ toàn bộ fix RTL auto-merge); dùng `forcesInternalPlayer` + giữ ngoại lệ `TorrServer` trong `StreamScreen.kt`.

- [x] **SYNC1201-06**: Giải quyết xung đột nhóm Bản địa hóa (2 tệp: `values-ro/strings.xml`, `values-vi/strings.xml`)
  - **Vai trò**: Localization & Resource Specialist
  - **Mô tả**: Giữ `app_name = Nuvio TV` + dòng mới `tv_channel_continue_watching` trong `values-ro/strings.xml`; áp dụng bản dịch chính thức PR #4852 cho `audio_zero_dovi_l5_sub` trong `values-vi/strings.xml`, giữ trọn 3 chuỗi mới PR #4879 và 100% chuỗi tùy chỉnh `tet2`.

### Phase 3: Vá Lỗi Ẩn Auto-Merge & Port Nâng Cấp Lên Tầng Leanback `tet2`
- [x] **SYNC1201-07**: Vá 2 lỗi ẩn auto-merge, sửa tương thích OkHttp 4 (`playstore`) & port 3 nâng cấp upstream lên Leanback (`HomeViewModelPresentationPipeline.kt`, `PlayerMediaSourceFactory.kt`, `PlayerRuntimeControllerEngineFailover.kt`, `PlayerRuntimeControllerObservers.kt`, `MatroskaChapterLoader.kt`, `LeanbackModernRowAdapter.kt`, `LeanbackEpisodeViewHolder.kt`, `LeanbackAvatarViewHolder.kt`)
  - **Vai trò**: Android Leanback & Architecture Specialist
  - **Mô tả**: Gỡ gọi `prefetchDetailMeta(item)` auto-merge ở `preloadAdjacentItemPipeline` và giữ debounce cho `prefetchDetailMeta`; khử gọi lặp `setDrmSessionManagerProvider` trong `defaultFactory` và đồng bộ `drmNeedsExoPlayer` tại `EngineFailover`/`Observers`; vá nullability `res.body` cho `playstoreDebug` (OkHttp 4) tại `MatroskaChapterLoader.kt:247`; giữ `titleText` hiển thị khi `showLabels = true` lúc mở rộng trong `LeanbackModernRowAdapter.kt` (PR #4877); chuyển `LeanbackEpisodeViewHolder.kt` sang `formatRuntimeMinutes` ICU (PR #4903); chuyển `LeanbackAvatarViewHolder.kt` sang `firstGraphemeOrNull()` (PR #4902).

### Phase 4: Kiểm Chứng Toàn Diện & Đóng Gói Commit Merge
- [x] **SYNC1201-08**: Quét 0 khóa XML trùng, 0 conflict marker & biên dịch kiểm tra đa biến thể (`full`, `playstore`, `unitTest`, `androidTest`, resources, native libs)
  - **Vai trò**: Build & Resource Verification Inspector
  - **Mô tả**: Quét Python toàn bộ 181 tệp `values*/*.xml` xác nhận 0 khóa trùng & 0 conflict marker; chạy `:app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:compileFullDebugAndroidTestKotlin :app:mergeFullDebugResources :app:mergeFullDebugNativeLibs` → BUILD SUCCESSFUL (0 lỗi).

- [x] **SYNC1201-09**: Chạy bộ Unit Tests toàn diện (56 PRs mới từ upstream + toàn bộ tính năng tùy chỉnh cốt lõi của `tet2`)
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Chạy `testFullDebugUnitTest` trên **91 test suites / 812 unit tests** bao phủ ClearKey DRM, Party, Binge Chapters, Torrent Memory-Only, Usenet, Plugin Refresh, MDBList, TvReorderList, RTL/Unicode, TTS/Transliterator, Leanback, Modern Home, Live TV, TorrServer và Ambient Mode → **812/812 PASS (0 lỗi, 0 bỏ qua)**.

- [x] **SYNC1201-10**: Đóng gói Commit Merge sạch (`5fe975cee`) & xuất báo cáo nghiệm thu chi tiết
  - **Vai trò**: Release Coordinator
  - **Mô tả**: Tạo commit merge `5fe975cee` trên `tet2`, cập nhật `task.md`, `PLAN-sync-dev-2026-12-01.md`, `ERRORS.md`, và báo cáo đầy đủ từng tệp xung đột, điểm thay thế/nâng cấp và bằng chứng kiểm thử.

---

# Danh Sách Task - Đồng Bộ Nhánh `upstream/dev` → `tet2` (25-11-2026 Đến 26-11-2026) (`sync-dev-2026-11-26`)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-11-26.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-11-26.md)
> **Phạm vi**: Hợp nhất 47 commit (19 PRs: `77cc0bb5f` → `9eb83996f`) từ `upstream/dev` sang `tet2`; giải quyết 7 file `CONFLICT`; bảo toàn 100% tùy chỉnh riêng trên `tet2` (TTS Auto Stereo 2.0, chống lặp/chặn đọc sớm TTS, Modern Home Leanback 60fps, Ambient Mode, Trailer 1080p, Native Sidebar, TorrServer, Live TV DRM, AutoSync TV-safe); port fix blur sidebar PR #4833, áp dụng `SkeletonShimmer` pha Draw PR #4826, kết hợp khung gộp SeasonTabs+EpisodesRow PR #4825 và khử 28 khóa XML trùng lặp + dịch 2 chuỗi DV L5 trong `values-vi/strings.xml`.

---

## 📋 Task Breakdown (`SYNC1126`)

### Phase 1: Sao Lưu An Toàn & Khởi Chạy Merge
- [x] **SYNC1126-01**: Tạo nhánh dự phòng `backup-tet2-before-merge-20261126` và fast-forward nhánh `dev` cục bộ lên `9eb83996f`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đảm bảo điểm khôi phục tức thì tại `6fa0e9ba1` trước khi merge và đồng bộ nhánh `dev` cục bộ khớp 100% với `upstream/dev` và `origin/dev`.

- [x] **SYNC1126-02**: Thực thi lệnh hợp nhất `git merge --no-ff upstream/dev` vào nhánh `tet2`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Chạy merge không fast-forward và đối chiếu chính xác 7 file `CONFLICT` với kết quả mô phỏng `git merge-tree`.

### Phase 2: Phẫu Thuật Giải Quyết 7 File Xung Đột Trực Tiếp (`CONFLICT`)
- [x] **SYNC1126-03**: Giải quyết xung đột nhóm UI & Điều hướng (`ModernSidebarBlurPanel.kt`, `MainActivity.kt`, `Skeletons.kt`, `MetaDetailsScreen.kt`)
  - **Vai trò**: TV UI, Focus & Performance Engineer
  - **Mô tả**: Giữ `ModernSidebarBlurPanel.kt` đã xóa (`git rm`); giữ Native Sidebar + Legacy Blur Android <12 trong `MainActivity.kt` và port fix `showRealtimePanelBlur = useRealtimeHazeBlur && delayedBlurProgress > 0f` (PR #4833); nâng cấp `MetaDetailsSkeleton` dùng `SkeletonShimmer` `drawBehind` 0 recompose (PR #4826) trong khi giữ `SolidColor` tĩnh cho `rememberShimmerBrush()`; hợp nhất `MetaDetailsScreen.kt` giữ `detailRowBringIntoViewResponder = Rect.Zero` + `episodesFullyVisible` và kết hợp khung gộp `seasonTabsHeightPx`/`episodesRowHeightPx` (PR #4825).
  - **File**: [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt), [Skeletons.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/Skeletons.kt), [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt)

- [x] **SYNC1126-04**: Giải quyết xung đột nhóm Phát lại, Điều hướng & Cài đặt (`Screen.kt`, `PlayerMediaSourceFactory.kt`, `PlaybackSettingsSections.kt`)
  - **Vai trò**: Playback & Navigation Integration Engineer
  - **Mô tả**: Giữ `drmType`/`drmKey` (Live TV) và thêm `streamType` (PR #4844) trong `Screen.kt`; giữ `isTorrServerUrl` và bảo vệ `isPresignedOrR2Url` cùng `createHttpClient(defaultHeaders = effectiveHeaders)` (PR #4845) + `mimeTypeFromDeclaredType` (PR #4844) trong `PlayerMediaSourceFactory.kt`; giữ `customFontName` ở `PlaybackSubtitlesSection` và thêm `zeroDoviLevel5` ở `PlaybackVideoSection` trong `PlaybackSettingsSections.kt`.
  - **File**: [Screen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/Screen.kt), [PlayerMediaSourceFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerMediaSourceFactory.kt), [PlaybackSettingsSections.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsSections.kt)

### Phase 3: Vá Lỗi Ẩn Auto-Merge & Hoàn Thiện Bản Địa Hóa Tiếng Việt
- [x] **SYNC1126-05**: Khử 28 khóa XML trùng lặp, bổ sung 2 chuỗi Tiếng Việt Dolby Vision L5 trong `values-vi/strings.xml` và rà soát `HeroSection.kt`
  - **Vai trò**: Localization & Resource Specialist
  - **Mô tả**: Xóa khối 28 chuỗi Simkl Rewatch trùng lặp ở cuối `values-vi/strings.xml` (giữ bản dịch PR #4828 đúng vị trí và giữ 100% chuỗi tùy chỉnh `tet2`), thêm `audio_zero_dovi_l5_title` & `audio_zero_dovi_l5_sub` bằng Tiếng Việt, chạy script kiểm tra 0 khóa XML trùng trên toàn bộ tệp `values*/strings*.xml`, và chỉnh sửa khoảng trắng `val logoModel = remember(...)` trong `HeroSection.kt`.
  - **File**: [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml), [HeroSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt)

### Phase 4: Kiểm Chứng Toàn Diện & Đóng Gói Commit Merge
- [x] **SYNC1126-06**: Biên dịch kiểm tra đa biến thể (`full`, `playstore`, `androidTest`), AAPT2 resources và native CMake `dovi_bridge`
  - **Vai trò**: Build & Native Verification Inspector
  - **Mô tả**: Chạy `:app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugAndroidTestKotlin :app:mergeFullDebugResources :app:mergeFullDebugNativeLibs` và kiểm tra biên dịch C++17 `dovi_bridge.cpp` với NDK 29 `aarch64-linux-android24-clang++` (`-DDOVI_REAL_LINKED=1` + `DV7/libdovi`), xác nhận 0 lỗi.

- [x] **SYNC1126-07**: Chạy bộ Unit Tests cho 19 PRs mới từ upstream và toàn bộ tính năng tùy chỉnh cốt lõi của `tet2`
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Chạy `testFullDebugUnitTest` trên 59 test suites / 492 unit tests (DolbyVision Level 5, DeviceLocalPlayerPreferences, Usenet Release Labels, ProfileSettingsSync, PlayerMediaSourceFactory, AudioSync, TTS Stereo/Queue/Cleaner, Leanback, Trailer 1080p, Ambient Mode, TorrServer) → 492/492 PASS (0 lỗi).

- [x] **SYNC1126-08**: Tạo commit merge sạch và xuất báo cáo nghiệm thu chi tiết từng file xung đột & thay thế
  - **Vai trò**: Release Coordinator
  - **Mô tả**: Đóng gói commit merge chuẩn trên `tet2`, báo cáo đầy đủ mọi tệp đã hợp nhất, mọi thay thế bằng code tốt hơn của upstream và bằng chứng kiểm thử.

---

# Danh Sách Task - Khắc Phục Triệt Để Lỗi Đọc Thuyết Minh (TTS) Bị Lặp Lại & Đọc Trước Khi Phim Chưa Play (`fix-tts-repeated-narration`)

> **Kế hoạch tương ứng**: [PLAN-fix-tts-repeated-narration.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-fix-tts-repeated-narration.md)
> **Phạm vi**: Khắc phục toàn bộ 7 nguyên nhân gốc rễ gây lặp giọng thuyết minh và đọc phụ đề trước khi phim chạy trên ExoPlayer (Sidecar + Built-in) và MPV: chồng lấn phụ đề `A → A+B → B`, khử trùng `cueStartMs` quá chặt (SDH/ASS tách khung/AutoSync/`null ↔ non-null`/lịch sử 1 câu), thiếu kết nối vòng đời Playback & cổng chặn đọc sớm trước khung hình đầu tiên (`hasRenderedFirstFrame`/`ColdStartPrime`/`Buffering`/`pendingSeekPosition`), thiếu khử trùng nhánh `Spanned` trong `mergeOverlappingCues`, race condition `activeUtteranceStarted` & `previewVoice`, và gọi đôi `CueTrackingTextOutput`.

---

## 📋 Task Breakdown (`TTSDUP`)

### Phase 1: Lõi Làm Sạch Dòng & Máy Trạng Thái Chống Lặp Thông Minh
- [x] **TTSDUP-01**: Nâng cấp `SubtitleTtsTextCleaner.kt` thêm `cleanLines()` (khử trùng dòng trong cùng 1 cue) và `extractAppendedSuffix()` cho rolling captions
  - **Vai trò**: Core TTS Text Processing Engineer
  - **Mô tả**: Tách bước làm sạch thành danh sách dòng đã khử trùng lặp (bảo toàn thứ tự xuất hiện đầu tiên), giữ `clean(rawText)` tương thích ngược 100%, và thêm helper cắt phần nối tiếp theo ranh giới từ chuẩn xác.
  - **File**: [SubtitleTtsTextCleaner.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsTextCleaner.kt)

- [x] **TTSDUP-02**: Nâng cấp `SubtitleTtsCueQueueState.kt` theo dõi delta dòng đang hiện, cửa sổ lịch sử 12 câu gần nhất & cấp phát `playbackGen` nguyên tử
  - **Vai trò**: TTS State Machine Engineer
  - **Mô tả**: Lọc dòng đã nằm trên màn hình (`activeScreenLineKeys`) để xử lý triệt để `A → A+B → B` & bảng hiệu dài; thay `lastSpokenText` đơn bằng `recentSpokenLines` (12 mục) kèm dung sai chồng lấn/ASS tách khung/AutoSync/`null ↔ non-null`; giữ nguyên hỗ trợ lặp hợp lệ khi có khoảng nghỉ; gộp cấp phát `playbackGen` + `isSpeechActive = true` nguyên tử trong `synchronized(lock)`.
  - **File**: [SubtitleTtsCueQueueState.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCueQueueState.kt)

### Phase 2: Đồng Bộ Hóa Engine & Coordinator
- [x] **TTSDUP-03**: Vá race condition `activeUtteranceStarted` trong `GoogleOfflineTtsEngine.kt`, mặc định `startSession(initiallyPlaying = false)` & tách `previewVoice` / `preserveSpokenHistory` trong `SubtitleTtsCoordinator.kt`
  - **Vai trò**: Android TTS & Concurrency Engineer
  - **Mô tả**: Đưa toàn bộ đọc/ghi `activeUtteranceStarted` vào bên trong `synchronized(ttsLock)`; cập nhật `startSpeakingCue` nhận `playbackGen` nguyên tử từ `queueState`; tách `previewVoice` khỏi hàng đợi cue phim; mặc định `startSession(initiallyPlaying = false)` để chặn đọc sớm trước khi play và kích hoạt đọc 1 lần câu đang chờ (nếu chưa đọc) khi `setPlaybackActive` chuyển `false → true`; hỗ trợ `preserveSpokenHistory` cho rebuild tại chỗ.
  - **File**: [GoogleOfflineTtsEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt), [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt)

### Phase 3: Vá Nguồn Phát Phụ Đề ExoPlayer, Sidecar & MPV
- [x] **TTSDUP-04**: Khử trùng `Spanned` trong `PlayerSubtitleUtils`, lọc SDH/clean trước khi tính `earliestStartMs` trên Sidecar, tối ưu `SubtitleCueTracker` và đồng nhất timing MPV
  - **Vai trò**: Subtitle Pipeline Engineer
  - **Mô tả**: Thêm `distinctBy { it.toString() }` cho nhánh `hasSpanned` trong `mergeOverlappingCues`; lọc `activeTimed` chỉ giữ cue còn text đọc được trong `PlayerSidecarSubtitles`; thêm `SubtitleCueTracker.reset()`, chuẩn hóa key text và bỏ gọi đôi `onCuesShown` ở hàm deprecated `CueTrackingTextOutput.onCues(List)`; đồng nhất điều kiện `ttsConfig.enabled` trong `syncMpvStyledSubtitles` và chặn đẩy `sub-text` khi MPV chưa sang đúng luồng media mới.
  - **File**: [PlayerSubtitleUtils.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSubtitleUtils.kt), [PlayerSidecarSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSidecarSubtitles.kt), [SubtitleCueTracker.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleCueTracker.kt), [PlayerRuntimeControllerStyledSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerStyledSubtitles.kt)

### Phase 4: Nối Dây Đầy Đủ Vòng Đời Player & Cổng Chặn Đọc Sớm
- [x] **TTSDUP-05**: Tạo `syncTtsPlaybackActive()` chặn đọc trước khi phim thực sự Play, nối dây `onSeek`, `onSubtitleTrackChanged`, `subtitleCueTracker.reset()` và `preserveSpokenHistory` xuyên suốt ExoPlayer & MPV
  - **Vai trò**: Player Runtime Lifecycle Engineer
  - **Mô tả**: Tạo cổng tập trung `syncTtsPlaybackActive()` chỉ cho phép TTS chạy khi `isPlaying && hasRenderedFirstFrame && !buffering && pendingSeekPosition == null && !isInBackground` (trên cả ExoPlayer & MPV); quét cue `00:00` trước khi áp dụng resume seek; đồng bộ Pause/Resume/Buffering/Background; gọi `onSeek()` khi user tua, `onSubtitleTrackChanged()` khi đổi/tắt phụ đề; reset `subtitleCueTracker` và bảo toàn lịch sử chống lặp khi rebuild tại chỗ (`flushPlaybackState = false`).
  - **File**: [PlayerRuntimeController.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt), [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt), [PlayerRuntimeControllerLifecycle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerLifecycle.kt), [PlayerRuntimeControllerMpv.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerMpv.kt), [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt), [PlayerRuntimeControllerTrackSelection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTrackSelection.kt)

### Phase 5: Kiểm Thử Tự Động & Nghiệm Thu
- [x] **TTSDUP-06**: Bổ sung Unit Test bao phủ toàn bộ 7 kịch bản lặp & đọc sớm trước khi play, chạy test suite và xác minh biên dịch 2 flavor (`full`, `playstore`)
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Mở rộng `SubtitleTtsCueQueueStateTest`, `SubtitleTtsTextCleanerTest`, `PlayerSubtitleUtilsMergeTest` và bổ sung test cho cổng chặn trước khi play (`startSession(initiallyPlaying = false)` → `setPlaybackActive(true)`), `SubtitleCueTracker` và `PlayerSidecarSubtitles`; chạy Gradle Unit Test & compile kiểm chứng không có hồi quy.
  - **File**: [SubtitleTtsCueQueueStateTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsCueQueueStateTest.kt), [SubtitleTtsTextCleanerTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsTextCleanerTest.kt), [PlayerSubtitleUtilsMergeTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/player/PlayerSubtitleUtilsMergeTest.kt)

---

# Danh Sách Task - Tự Động Chuyển Kênh Âm Thanh Về Stereo 2.0 Khi Bật Thuyết Minh (`tts-auto-stereo-2-0`)

> **Kế hoạch tương ứng**: [PLAN-tts-auto-stereo-2-0.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-tts-auto-stereo-2-0.md)
> **Phạm vi**: Khi bật thuyết minh Google TTS (`ttsEnabled && ttsAutoStereoDownmix`), tự động tắt Passthrough và trộn âm thanh về PCM Stereo 2.0 tại chỗ trên cả **ExoPlayer** (mọi bộ giải mã MediaCodec/FFmpeg) lẫn **MPV** để nghe rõ thuyết minh + hoạt động Audio Ducking; khi tắt thuyết minh thì tự động khôi phục nguyên trạng 100% kênh âm thanh gốc mà không ghi đè cài đặt người dùng.

---

## 📋 Task Breakdown (`TTS20`)

### Phase 1: Chính Sách Hợp Nhất & Bộ Trộn DSP Stereo 2.0
- [x] **TTS20-01**: Tạo `TtsAudioStereoPolicy.kt` hợp nhất logic ép Stereo 2.0 cho TTS & Bluetooth cùng toàn bộ quy tắc khôi phục kênh gốc
  - **Vai trò**: Media3 Audio Architecture Engineer
  - **Mô tả**: Xây dựng pure-function policy tính toán cấu hình đầu ra hiệu lực (`forcePcm`, `forceStereoDownmix`, `audioOutputChannels`, `forceOpticalPassthrough`, `disableTunneling`, `requiresRebuildForSoftwareDecoder`) dựa trên trạng thái TTS, Bluetooth, `SurroundResolveResult` và `PlayerSettings`.
  - **File**: [TtsAudioStereoPolicy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/TtsAudioStereoPolicy.kt)

- [x] **TTS20-02**: Tạo `TtsStereoDownmixAudioProcessor.kt` (ITU-R BS.775 PCM 16-bit/Float → Stereo 2.0, zero-overhead khi tắt)
  - **Vai trò**: Android Audio DSP Engineer
  - **Mô tả**: Kế thừa `BaseAudioProcessor`, chỉ kích hoạt khi `enabled && channelCount > 2`; trộn chuẩn xác 3ch/4ch/5ch/5.1/7.1 xuống 2.0 có chống clipping và 0 cấp phát rác trong `queueInput`.
  - **File**: [TtsStereoDownmixAudioProcessor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/TtsStereoDownmixAudioProcessor.kt)

### Phase 2: Tích Hợp ExoPlayer Hot-Switch & Khôi Phục Kênh Gốc
- [x] **TTS20-03**: Nâng cấp `PlaybackSpeedAwareAudioSink.kt` thêm cờ `ttsForceStereoPcm` độc lập với Bluetooth & tốc độ phát
  - **Vai trò**: ExoPlayer AudioSink Engineer
  - **Mô tả**: Bổ sung `setTtsForceStereoPcm(enabled)` / `isTtsForceStereoPcm()`, chặn passthrough khi TTS yêu cầu 2.0 và mở khóa lại passthrough gốc khi tắt TTS (nếu Bluetooth tắt và speed = 1.0x).
  - **File**: [PlaybackSpeedAwareAudioSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioSink.kt)

- [x] **TTS20-04**: Nối dây `ttsStereoDownmixAudioProcessor`, `applyEffectiveAudioStereoModeInPlace`, guard Tunneling/SurroundResolve & `observeSubtitleTts` trên ExoPlayer
  - **Vai trò**: ExoPlayer Runtime Controller Engineer
  - **Mô tả**: Gắn `ttsStereoDownmixAudioProcessor` vào `SubtitleOffsetRenderersFactory.buildAudioSink`, giữ nguyên `AudioCapabilities` thật của HDMI/TV khi mở phim lúc TTS bật để khôi phục passthrough tức thì khi tắt; đồng bộ `isDirectPassthroughActive` cho ducking và chặn bộ tự dò HDMI phá ngang khi TTS đang bật.
  - **File**: [PlayerRuntimeController.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt), [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt), [PlayerRuntimeControllerAudioDelayRoutes.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerAudioDelayRoutes.kt), [PlayerRuntimeControllerSurroundResolve.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerSurroundResolve.kt), [PlayerRuntimeControllerObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt)

### Phase 3: Tích Hợp MPV Hot-Switch & Khôi Phục Kênh Gốc
- [x] **TTS20-05**: Nâng cấp `NuvioMpvSurfaceView.kt` & `PlayerRuntimeControllerMpv.kt` lưu/khôi phục `audio-channels` & `audio-spdif` cho TTS + Bluetooth
  - **Vai trò**: libmpv Playback Engineer
  - **Mô tả**: Lưu giá trị `audio-channels` và `audio-spdif` gốc trước khi ép `"stereo"` / `""`, thực hiện `ao-reload` giữ nguyên pause/delay/gain/ducking, và khôi phục chính xác kênh gốc khi tắt TTS (và không có Bluetooth).
  - **File**: [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt), [PlayerRuntimeControllerMpv.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerMpv.kt)

### Phase 4: Cài Đặt Tùy Chọn & Giao Diện Người Dùng (Mặc Định Bật)
- [x] **TTS20-06**: Thêm `ttsAutoStereoDownmix` (mặc định `true`) vào DataStore, Model, Overlay TTS, Cài đặt Phát lại và chuỗi EN/VI
  - **Vai trò**: Settings & Compose TV UI Engineer
  - **Mô tả**: Bổ sung công tắc *"Tự động chuyển âm thanh về 2.0"* trong `SubtitleTtsOverlay` và `PlaybackAudioSettings`, không làm thay đổi cài đặt 5.1/7.1 gốc đã lưu trong `PlayerSettingsDataStore`.
  - **File**: [SubtitleTtsModels.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsModels.kt), [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt), [PlayerUiState.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerUiState.kt), [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt), [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt), [SubtitleTtsOverlay.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleTtsOverlay.kt), [PlaybackAudioSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAudioSettings.kt), [PlaybackSettingsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsViewModel.kt), [strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml), [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

### Phase 5: Kiểm Thử Tự Động & Nghiệm Thu
- [x] **TTS20-07**: Viết Unit Tests (`TtsStereoDownmixAudioProcessorTest`, `TtsAudioStereoPolicyTest`, `PlaybackSpeedAwareAudioSinkTtsTest`) và xác minh biên dịch cả 2 flavor
  - **Vai trò**: QA & Verification Engineer
  - **Mô tả**: Kiểm chứng toàn bộ ma trận downmix DSP, chuyển đổi nóng TTS/Bluetooth/Tunneling/Surround, khôi phục kênh gốc khi tắt TTS, và biên dịch sạch `compileFullDebugKotlin` + `compilePlaystoreDebugKotlin`.

---

# Danh Sách Task - Đồng Bộ Nhánh `upstream/dev` → `tet2` Ngày 25-11-2026 (`sync-dev-2026-11-25`)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-11-25.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-11-25.md)
> **Phạm vi**: Hợp nhất 209 commit (9 PR + 1 version bump: `11859c5d9` → `77cc0bb5f`) từ `upstream/dev` sang `tet2`, giải quyết 8 file `CONFLICT`, bảo toàn 100% tùy chỉnh riêng trên `tet2`, nâng cấp huy hiệu Rewatch lên Leanback Episode Card, đồng bộ Rewatch Prompt cho TorrServer, sửa test độc quyền `HomeCatalogLazyPipelineTest` và bổ sung bản dịch Tiếng Việt cho Simkl Rewatch.

---

## 📋 Task Breakdown (`SYNC1125`)

### Phase 1: Sao Lưu An Toàn & Đồng Bộ Nhánh Cơ Sở
- [x] **SYNC1125-01**: Tạo nhánh dự phòng `backup-tet2-before-merge-20261125` và fast-forward nhánh `dev` cục bộ lên `upstream/dev` (`77cc0bb5f`)
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đảm bảo điểm khôi phục tức thì tại `88c11eb98` trước khi chạy `git merge --no-ff upstream/dev`, đồng thời đồng bộ nhánh `dev` local khớp 100% với `origin/dev` và `upstream/dev`.

### Phase 2: Giải Quyết Phẫu Thuật 8 Tệp Xung Đột (`CONFLICT`)
- [x] **SYNC1125-02**: Hợp nhất nhóm cấu hình Build, Activity & Luồng phát (`app/build.gradle.kts`, `MainActivity.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `StreamScreen.kt`)
  - **Vai trò**: Android Core & Playback Integration Engineer
  - **Mô tả**: Giữ `applicationId = "com.nuvio.tv.fast"` & `versionCode = 1218` (`1.7.6`); gộp import và đặt `RewatchPromptOverlay` cạnh `AmbientModeHost` (chặn Ambient bật đè khi đang hiện câu hỏi Rewatch); thay `80f` bằng `TRACKING_COMPLETION_BAR_PERCENT` kết hợp giữ `|| isLiveTv`; giữ nhánh `isTorrServerStream` cùng `progressPercent` và `RewatchPromptOverlay(isLocalHost = true)`.
  - **File**: [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts), [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt), [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt), [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt)

- [x] **SYNC1125-03**: Hợp nhất `EpisodesSection.kt` (giữ `LeanbackNativeRow` 60fps + nối dây Rewatch) và `SimklAuthRepositoryTest.kt` (giữ cả OAuth2 v2 PIN tests & Account Plan tests)
  - **Vai trò**: TV UI & Data Sync Engineer
  - **Mô tả**: Loại bỏ `EpisodeCard` Compose chết trong `EpisodesSection.kt`, giữ nguyên `LeanbackNativeRow` của `tet2`, đưa `rewatchedEpisodes` vào `remember(...)` của `leanbackEpisodes` và giữ trọn kết nối tới `EpisodeOptionsOverlay`; gộp đầy đủ 2 bộ test trong `SimklAuthRepositoryTest.kt`.
  - **File**: [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt), [SimklAuthRepositoryTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/simkl/SimklAuthRepositoryTest.kt)

- [x] **SYNC1125-04**: Hợp nhất tài nguyên ngôn ngữ `values-hu/strings.xml` (theo chuẩn hóa PR #4806) và `values-vi/strings.xml` (giữ 100% chuỗi TorrServer/TTS/LiveTV/Ambient + nhận chuỗi Usenet & Blu-ray disc titles)
  - **Vai trò**: Localization & Resource Specialist
  - **Mô tả**: Áp dụng bản chuẩn hóa Tiếng Hungary của upstream (khôi phục `p2p_consent_*` và xóa lỗi gõ nhầm từ cũ); nối đầy đủ các chuỗi mới của upstream vào `values-vi/strings.xml` mà không làm mất bất kỳ chuỗi tùy chỉnh nào của `tet2`.
  - **File**: [strings.xml (hu)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-hu/strings.xml), [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

### Phase 3: Nâng Cấp Đồng Bộ Kiến Trúc & Vá Lỗi Ngữ Nghĩa Chủ Động
- [x] **SYNC1125-05**: Nâng cấp `LeanbackCardItem.Episode` & `LeanbackEpisodeViewHolder` hiển thị huy hiệu Rewatch (`↻`) và tích hợp `preparePlaybackForStream` vào `TorrServer`
  - **Vai trò**: Android Leanback & TorrServer Engineer
  - **Mô tả**: Thêm `isRewatched: Boolean = false` vào `LeanbackCardItem.Episode` và vẽ `rewatchBadgeView` cạnh `watchedBadgeView` trong `LeanbackEpisodeViewHolder`; truyền `progressPercent` vào `StreamScreenViewModel.resolveTorrServerPlayback` để hỗ trợ câu hỏi Simkl Rewatch khi phát qua TorrServer.
  - **File**: [LeanbackCardItem.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/model/LeanbackCardItem.kt), [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt), [StreamScreenViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreenViewModel.kt)

- [x] **SYNC1125-06**: Cập nhật constructor `HomeViewModel` trong `HomeCatalogLazyPipelineTest.kt` và bổ sung bản dịch Tiếng Việt cho 28 chuỗi Simkl Rewatch & Watched Threshold mới
  - **Vai trò**: QA & Localization Engineer
  - **Mô tả**: Truyền `simklSyncRepository = mockk(relaxed = true)` và `simklRewatchWriter = mockk(relaxed = true)` vào `HomeCatalogLazyPipelineTest.kt`; dịch đầy đủ 28 chuỗi mới của PR #3653 sang Tiếng Việt trong `values-vi/strings.xml` và quét xác nhận 0 trùng lặp khóa XML.
  - **File**: [HomeCatalogLazyPipelineTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/HomeCatalogLazyPipelineTest.kt), [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

### Phase 4: Kiểm Thử Tự Động, Nghiệm Thu & Hoàn Tất Commit Merge
- [x] **SYNC1125-07**: Biên dịch xác minh toàn diện (`full`, `playstore`, `unitTest`, `androidTest`) và chạy toàn bộ Unit Test Suite mới + tùy chỉnh
  - **Vai trò**: Quality Inspector & Verification Engineer
  - **Mô tả**: Chạy `:app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:compileFullDebugAndroidTestKotlin` và `:app:testFullDebugUnitTest` cho Simkl/Rewatch, Tracking, Debrid, Usenet, Blu-ray DTS-HD, Home, Leanback, Trailer 1080p, TTS và Live TV.

- [x] **SYNC1125-08**: Tạo commit merge sạch và lập báo cáo nghiệm thu chi tiết từng file xung đột & nâng cấp
  - **Vai trò**: Release Coordinator
  - **Mô tả**: Commit kết quả hợp nhất với thông điệp chuẩn hóa và xuất báo cáo đầy đủ gửi người dùng.

---

# Danh Sách Task - Đồng Bộ Nhánh `upstream/dev` → `tet2` (24-11-2026 Đến 25-11-2026) (`sync-dev-2026-11-25`)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-11-25.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-11-25.md)
> **Phạm vi**: Hợp nhất 209 commit (9 PR + 1 version bump: `11859c5d9` → `77cc0bb5f`) từ `upstream/dev` sang `tet2`; giải quyết 8 file `CONFLICT`; bảo toàn 100% tùy chỉnh riêng trên `tet2` (Trailer 1080p, Home Loading Boost, Leanback Native 60fps, Ambient Mode, Live TV, Google TTS, TorrServer) và nâng cấp đồng bộ huy hiệu Rewatch lên Leanback + TorrServer + Tiếng Việt.

---

## 📋 Task Breakdown (`SYNC1125`)

### Phase 1: Sao Lưu An Toàn & Khởi Chạy Merge
- [ ] **SYNC1125-01**: Tạo nhánh dự phòng `backup-tet2-before-merge-20261125` và đồng bộ nhánh `dev` cục bộ lên `77cc0bb5f`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Đảm bảo có điểm khôi phục tức thì tại `88c11eb98` trước khi can thiệp và cập nhật tham chiếu nhánh `dev` cục bộ khớp với `upstream/dev` (`77cc0bb5f`).

- [ ] **SYNC1125-02**: Thực thi lệnh hợp nhất `git merge --no-ff upstream/dev` vào nhánh `tet2`
  - **Vai trò**: Git Release Architect
  - **Mô tả**: Khởi chạy merge không fast-forward và đối chiếu danh sách 8 file `CONFLICT` thực tế với kết quả mô phỏng `git merge-tree`.

### Phase 2: Phẫu Thuật Giải Quyết 8 File Xung Đột Trực Tiếp (`CONFLICT`)
- [ ] **SYNC1125-03**: Giải quyết xung đột nhóm Cấu hình, Màn hình & Trình phát (`build.gradle.kts`, `MainActivity.kt`, `EpisodesSection.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `StreamScreen.kt`)
  - **Vai trò**: Core Android & Playback Integration Engineer
  - **Mô tả**: Giữ `versionCode = 1218` / `1.7.6` cho `com.nuvio.tv.fast`; tích hợp `RewatchPromptOverlay` cùng bảo vệ `AmbientModeHost` trong `MainActivity.kt`; giữ `LeanbackNativeRow` trong `EpisodesSection.kt` kèm dữ liệu `rewatchedEpisodes`; kết hợp `TRACKING_COMPLETION_BAR_PERCENT` với cờ bảo vệ `|| isLiveTv` trong `PlayerRuntimeControllerPlaybackEvents.kt`; hợp nhất nhánh `TorrServer` với `progressPercent` trong `StreamScreen.kt`.
  - **File**: [build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts), [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt), [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt), [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt), [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt)

- [ ] **SYNC1125-04**: Giải quyết xung đột nhóm Tài nguyên Đa ngôn ngữ & Unit Test (`values-hu/strings.xml`, `values-vi/strings.xml`, `SimklAuthRepositoryTest.kt`)
  - **Vai trò**: Localization & QA Integration Engineer
  - **Mô tả**: Áp dụng trọn vẹn bản hiệu đính Tiếng Hungary PR #4806 trong `values-hu/strings.xml`; gộp đầy đủ các khối chuỗi `TorrServer`, `TTS` của `tet2` với khối `Usenet`, `Disc Titles` của upstream trong `values-vi/strings.xml`; giữ nối tiếp cả 4 bài test OAuth2 v2 của `tet2` lẫn 9 bài test Rewatch Plan của upstream trong `SimklAuthRepositoryTest.kt`.
  - **File**: [strings.xml (hu)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-hu/strings.xml), [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml), [SimklAuthRepositoryTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/simkl/SimklAuthRepositoryTest.kt)

### Phase 3: Nâng Cấp Tương Thích Kiến Trúc Tùy Chỉnh `tet2` & Bản Địa Hóa
- [ ] **SYNC1125-05**: Bổ sung huy hiệu Đã Xem Lại (`isRewatched` / Refresh Icon) cho thẻ tập phim Android Leanback Native
  - **Vai trò**: Android TV Leanback UI Engineer
  - **Mô tả**: Thêm thuộc tính `isRewatched: Boolean = false` vào `LeanbackCardItem.Episode` và dựng `rewatchBadgeView` (biểu tượng xoay tròn đặt bên trái dấu tích `watchedBadgeView`) trong `LeanbackEpisodeViewHolder.kt` để đồng bộ tính năng PR #3653 lên hàng tập phim Leanback 60fps của `tet2`.
  - **File**: [LeanbackCardItem.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/model/LeanbackCardItem.kt), [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt), [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt)

- [ ] **SYNC1125-06**: Hỗ trợ hộp thoại Simkl Rewatch khi phát qua TorrServer & Cập nhật constructor `HomeViewModel` trong `HomeCatalogLazyPipelineTest`
  - **Vai trò**: Playback & Test Architecture Engineer
  - **Mô tả**: Truyền `progressPercent` và gọi `preparePlaybackForStream(progressPercent)` trong `StreamScreenViewModel.resolveTorrServerPlayback`; bổ sung `simklSyncRepository` và `simklRewatchWriter` vào lời gọi khởi tạo `HomeViewModel` trong bài test riêng `HomeCatalogLazyPipelineTest.kt`.
  - **File**: [StreamScreenViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreenViewModel.kt), [StreamScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/stream/StreamScreen.kt), [HomeCatalogLazyPipelineTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/HomeCatalogLazyPipelineTest.kt)

- [ ] **SYNC1125-07**: Dịch bổ sung 28 chuỗi Tiếng Việt cho tính năng Simkl Rewatch & Watched Threshold và quét trùng lặp khóa XML
  - **Vai trò**: Vietnamese Localization Specialist
  - **Mô tả**: Bổ sung bản dịch Tiếng Việt tự nhiên cho 28 chuỗi mới của PR #3653 trong `values-vi/strings.xml` và xác minh không có bất kỳ khóa `<string>` / `<plurals>` nào bị trùng tên.
  - **File**: [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

### Phase 4: Kiểm Chứng Toàn Diện & Đóng Gói Commit Merge
- [ ] **SYNC1125-08**: Biên dịch kiểm tra cả `full`, `playstore`, `androidTest`, AAPT2 resources và chạy bộ Unit Tests toàn hệ thống
  - **Vai trò**: QA & Verification Inspector
  - **Mô tả**: Chạy `:app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugAndroidTestKotlin :app:mergeFullDebugResources` và chạy `testFullDebugUnitTest` cho toàn bộ suite Simkl Rewatch, Tracking, Home, Player BDAV/Scrobble, Usenet, Debrid, Trailer 1080p, Leanback, TTS, Live TV.

- [ ] **SYNC1125-09**: Hoàn tất Commit Merge sạch và xuất báo cáo nghiệm thu chi tiết
  - **Vai trò**: Release Coordinator
  - **Mô tả**: Tạo commit merge rõ ràng và báo cáo chi tiết từng file xung đột, từng điểm thay thế/nâng cấp cùng bằng chứng kiểm thử cho người dùng.

---

# Danh Sách Task - Mặc Định Phát Trailer 1080p & Khắc Phục Lỗi Tụt Độ Phân Giải Thấp (`trailer-default-1080p`)

> **Kế hoạch tương ứng**: [PLAN-trailer-default-1080p.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-trailer-default-1080p.md)
> **Phạm vi**: Khóa mặc định độ phân giải trailer ở **1080p** (giữ công tắc **Trailer 4K** mặc định **Tắt**), khắc phục triệt để các lỗi khiến trailer tụt xuống 360p/480p trong `InAppYouTubeExtractor`, gia cố `TrailerPlayerPool` & `YoutubeChunkedDataSourceFactory`, áp dụng đồng bộ cho mọi khu vực (Home, Chi tiết, Ambient Mode, Toàn màn hình).

---

## 📋 Task Breakdown (`TR1080`)

### Phase 1: Chính Sách Mặc Định 1080p, DataStore & Giao Diện Cài Đặt
- [x] **TR1080-01**: Đặt mặc định **1080p** trong `TrailerVideoPolicy`, `TrailerSettingsDataStore`, `TrailerService`, `LayoutSettingsViewModel` và cập nhật chuỗi mô tả EN/VI
  - **Vai trò**: Core Policy & Settings Engineer
  - **Mô tả**: Đổi `TrailerVideoPolicy.default4kTrailers(context)` mặc định trả về `false`, thêm helper `maxTrailerVideoWidth(maxHeight)`; đồng bộ mặc định `allow4k = false` ở `TrailerSettings`, `TrailerService.trailerHeightCap()` (`.getOrDefault(false)`) và `LayoutSettingsUiState.trailer4kEnabled = false`; cập nhật `layout_trailer_4k_sub` trong `values/strings.xml` & `values-vi/strings.xml`.
  - **File**: [TrailerVideoPolicy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/TrailerVideoPolicy.kt), [TrailerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/TrailerSettingsDataStore.kt), [TrailerService.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/trailer/TrailerService.kt), [LayoutSettingsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LayoutSettingsViewModel.kt), [strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml), [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

### Phase 2: Sửa Gốc Rễ Trích Xuất YouTube 1080p (`InAppYouTubeExtractor`)
- [x] **TR1080-02**: Sửa bug mất header `Range` trong `isUrlReachable()` và bổ sung khôi phục `visitorData` qua `/youtubei/v1/visitor_id`
  - **Vai trò**: YouTube Extractor & Networking Engineer
  - **Mô tả**: Sửa thứ tự gán header `Range` sau `.headers(buildHeaders(...))` (dùng `bytes=0-0` cho video và `bytes=0-1023` cho audio để chặn sớm audio 403 giả); tăng timeout `resolveReachableUrl()` lên `3_500ms`; gọi `POST /youtubei/v1/visitor_id` khi watch page thiếu `VISITOR_DATA` và không bao giờ cache `visitorData = null` với TTL 3 giờ.
  - **File**: [InAppYouTubeExtractor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/trailer/InAppYouTubeExtractor.kt)

- [x] **TR1080-03**: Nâng cấp chọn đa ứng viên Adaptive 1080p (chống kẹt client cũ, chống video câm) & áp trần `maxVideoHeight` cho HLS Manifest
  - **Vai trò**: YouTube Extractor & Media Selection Engineer
  - **Mô tả**: Thêm `rankAdaptiveVideos`/`rankAdaptiveAudios` theo trần `maxVideoHeight` (`1080p → 720p → 480p → 360p`), theo dõi `failedUrls` để thử lần lượt tối đa 3 ứng viên video + 2 audio mà không kẹt vào URL `visionos` đã chết; chỉ chấp nhận nguồn Adaptive khi cả video và audio đều reachable (nếu không thì ưu tiên `HLS_MANIFEST` 1080p trước `PROGRESSIVE`); truyền `maxVideoHeight` vào `pickBestManifest()` và thêm log chẩn đoán nguồn/độ phân giải.
  - **File**: [InAppYouTubeExtractor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/trailer/InAppYouTubeExtractor.kt)

### Phase 3: Khóa Track Selection 1080p Trên Trình Phát, Gia Cố DataSource & Khắc Phục Mờ Ambient Mode
- [x] **TR1080-04**: Siết chặt `DefaultTrackSelector` 1080p trong `TrailerPlayerPool`, gắn User-Agent cho `YoutubeChunkedDataSourceFactory` & thêm debug log kích thước video
  - **Vai trò**: Media3 / ExoPlayer Playback Engineer
  - **Mô tả**: Xóa `.setMaxVideoSizeSd()` thừa trong `TrailerPlayerPool`, áp dụng `clearViewportSizeConstraints()`, `setForceHighestSupportedBitrate(true)`, `setMaxVideoSize(maxWidth, maxHeight)`, `setExceedVideoConstraintsIfNecessary(true)`, `setExceedRendererCapabilitiesIfNecessary(false)` và cập nhật động khi đổi cài đặt `allow4k`; đặt User-Agent chuẩn + log lỗi HTTP trong `YoutubeChunkedDataSourceFactory`; thêm debug log `onVideoSizeChanged` trong `TrailerPlayer` (`BuildConfig.DEBUG`).
  - **File**: [TrailerPlayerPool.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/TrailerPlayerPool.kt), [YoutubeChunkedDataSourceFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/trailer/YoutubeChunkedDataSourceFactory.kt), [TrailerPlayer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/TrailerPlayer.kt)

- [x] **TR1080-05**: Khắc phục triệt để mờ trailer trong Ambient Mode (`cropToFill = false`, `autoCropLetterbox = false`, compositing ModulateAlpha)
  - **Vai trò**: TV Display & Ambient Mode Graphics Engineer
  - **Mô tả**: Vô hiệu hóa việc phóng to ảnh nội suy trên `TextureView` trong `AmbientSlideshow` bằng cách tắt `cropToFill` và `autoCropLetterbox`, giữ nguyên độ phân giải 1:1 pixel native 1080p; tách biệt lớp video với ảnh nền tĩnh bằng công thức alpha `backdropAlpha.value * (1f - videoAlpha.value)` và `CompositingStrategy.ModulateAlpha` tránh làm đục màu video.
  - **File**: [AmbientSlideshow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/ambient/AmbientSlideshow.kt)

### Phase 4: Kiểm Thử Tự Động & Xác Minh
- [x] **TR1080-06**: Viết & mở rộng bộ Unit Tests (`TrailerVideoPolicyTest`, `InAppYouTubeExtractorProbeAndVisitorTest`, `InAppYouTubeExtractorVideoCapTest`)
  - **Vai trò**: QA / Automated Test Engineer
  - **Mô tả**: Kiểm thử chính sách mặc định 1080p, xác minh `MockWebServer` gửi đúng header `Range` và gọi `/youtubei/v1/visitor_id`, xác minh chọn đa ứng viên 1080p → 720p → 480p → 360p và bỏ qua URL lỗi.
  - **File**: [TrailerVideoPolicyTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/player/TrailerVideoPolicyTest.kt), [InAppYouTubeExtractorProbeAndVisitorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/trailer/InAppYouTubeExtractorProbeAndVisitorTest.kt), [InAppYouTubeExtractorVideoCapTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/trailer/InAppYouTubeExtractorVideoCapTest.kt)

- [x] **TR1080-07**: Chạy Unit Tests toàn hệ thống trailer & xác minh biên dịch cả 2 flavor (`full` & `playstore`)
  - **Vai trò**: Release / Verification Engineer
  - **Mô tả**: Chạy `testFullDebugUnitTest` cho `data.trailer.*`, `TrailerVideoPolicyTest`, `YouTubeStreamResolverTest`, `ProfileSettingsCredentialPolicyTest`, `AmbientTrailerResolverTest` và chạy `compileFullDebugKotlin :app:compilePlaystoreDebugKotlin`.

---

# Danh Sách Task - Tối Ưu Độ Mượt Khi Bấm Giữ Di Chuyển Trái / Phải (Phạm Vi Thuần Leanback) (`home-horizontal-hold-smoothness`)

> **Kế hoạch tương ứng**: [PLAN-home-horizontal-hold-smoothness.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-home-horizontal-hold-smoothness.md)
> **Phạm vi**: **100% chỉ sửa trong tầng Android Leanback** (7 tệp Leanback + 1 tệp Unit Test). Không can thiệp các file Compose Screen hay ViewModel.

---

## 📋 Task Breakdown (`HSCROLL`)

### Phase 1: Chuẩn Hóa Động Cơ Cuộn Ngang Leanback (Core GridView)
- [x] **HSCROLL-01**: Loại bỏ xung đột `setSelectedPositionSmooth` vs `requestFocus`, kẹp `MAX_HORIZONTAL_LOOKAHEAD = 2`, áp dụng `LinearInterpolator` (65ms) khi giữ phím ngang và chặn giật ngược thẻ trung gian trong `ModernInteropHorizontalGridView` & `InteropHorizontalGridView`
  - **Vai trò**: Android TV Focus & Leanback Scroller Engineer
  - **Mô tả**: Khi `animationsEnabled == true`, chỉ gọi `setSelectedPositionSmooth(target)` mà không gọi đè `itemView.requestFocus()` ngay trong `ACTION_DOWN`; override `smoothScrollBy` dùng `LinearInterpolator` (65ms) khi `isHoldingHorizontalKey == true` để loại bỏ hiện tượng giật vận tốc `QuinticInterpolator` mỗi 55ms; kẹp khoảng cách dẫn trước `pendingTargetPosition` tối đa 2 thẻ khi đang cuộn; bỏ `requestFocus()` trên các thẻ trung gian trong `onChildViewHolderSelected`; flush trạng thái settled ngay khi nhận `ACTION_UP` hoặc khi đổi phím sang trục khác (`UP`/`DOWN`/`CENTER`/`ENTER`/`MENU`/`BACK`).
  - **File**: [ModernInteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt), [InteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt)

### Phase 2: Đóng Băng Software Glow (`LAYER_TYPE_SOFTWARE`), GPU Readback & Marquee Khi Hold Ngang
- [x] **HSCROLL-02**: Chặn vẽ lại `BlurMaskFilter` trên `ModernRowFloatingFocusRingView`, chặn copy `Hardware Bitmap` trích màu và hoãn Marquee khi `isHoldingHorizontalKey == true`
  - **Vai trò**: TV Rendering & Graphics Performance Engineer
  - **Mô tả**: Giữ nguyên màu hào quang hiện tại của `ModernRowFloatingFocusRingView` trong suốt lúc `isHoldingHorizontalKey == true` (tránh `invalidate()` software layer 18 lần/giây) và chỉ gán `translationX` trong `onParentScrolled(dx)` khi lệch `>= 0.5f`; không gọi `extractDominantColorAsync` (tránh copy Hardware Bitmap) và không bật `titleText.isSelected = true` trên thẻ trung gian; cập nhật đầy đủ màu hào quang & Marquee ngay khi dừng/nhả phím.
  - **File**: [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt), [LeanbackPosterViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt), [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt)

### Phase 3: Coalesce `onItemFocused` & Stride-Throttle Prefetch Ngay Trong Leanback Adapter
- [x] **HSCROLL-03**: Gom (coalesce) callback `onItemFocused` và áp dụng Stride Prefetch bên trong `LeanbackRowAdapter` & `LeanbackUniversalAdapter` khi `isHoldingHorizontalKey == true`
  - **Vai trò**: Leanback Adapter & Bridge Engineer
  - **Mô tả**: Khi `isHoldingHorizontalKey == true`, lưu `pendingFocusedPosition` bên trong Adapter thay vì bắn `onItemFocused` lên Compose 18 lần/giây, sau đó flush 1 lần duy nhất khi nhả phím / chuyển phím / `onScrollSettled()`; xóa lệnh gọi đôi `onFocusedPositionChanged` trong `ModernInteropHorizontalGridView` và áp dụng stride throttle (chỉ prefetch mỗi 3 thẻ khi đang giữ phím ngang).
  - **File**: [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt), [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt)

### Phase 4: Kiểm Thử Tự Động & Nghiệm Thu
- [x] **HSCROLL-04**: Viết Unit Tests kiểm chứng Horizontal Hold Smoothness thuần Leanback & chạy bộ test
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Bổ sung unit tests cho lookahead clamp, focus coalescing trong Adapter khi giữ phím ngang, chặn redraw floating ring & stride prefetch; chạy `compileFullDebugKotlin` và `testFullDebugUnitTest`.
  - **File**: [LeanbackCoreOptimizationTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt)

---

# Danh Sách Task - Rà Soát Sâu Vòng 3 — Chốt Hạ Lỗi Tầng Sâu Android Leanback (`tet2`)

> **Kế hoạch tương ứng**: [PLAN-leanback-deep-review-r3.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-leanback-deep-review-r3.md)
> **Phạm vi**: Khắc phục dứt điểm 5 lỗi tầng sâu P1 (`R3-BUG-01`..`05`) và 2 tinh chỉnh P2 (`R3-BUG-06`..`07`) phát hiện sau Vòng 2.

---

## 📋 Task Breakdown (Vòng 3)

### Phase 1: Khóa Chặt 5 Lỗi P1 Tầng Sâu
- [x] **LBR3-01**: Khắc phục skip recomposition badge Watched trên Modern Home & sửa thứ tự `setSelectedPosition` sau `submitItems` (`R3-BUG-01`, `R3-BUG-02`)
  - **Vai trò**: Compose-Leanback Lifecycle Engineer
  - **Mô tả**: Đọc `watchedMaskHash` (0 cấp phát) trong thân Composable `LeanbackModernRow` để Compose Snapshot Observer tự kích hoạt `AndroidView.update` → `syncWatchedStateChanges` khi `movieWatchedStatus` đổi; chuyển khối `setSelectedPosition(initialFocusPosition)` xuống sau `adapter.submitItems(items)` ở cả `LeanbackNativeRow` và `LeanbackModernRow`.
  - **File**: [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt), [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt)

- [x] **LBR3-02**: Sửa race condition & cướp focus của `gridScrollToTopTrigger` trong `FolderDetailScreen` (`R3-BUG-03`)
  - **Vai trò**: Folder Screen Focus Engineer
  - **Mô tả**: Bỏ gán `restoreFocusNonce = gridScrollToTopTrigger`; giữ ref `activeGridView` qua `onGridCreated` của `LeanbackNativeGrid` và chỉ cuộn mượt về 0 (`setSelectedPositionSmooth(0)`) khi click lại đúng Tab đang chọn mà không giật focus khỏi Tab.
  - **File**: [FolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailScreen.kt)

- [x] **LBR3-03**: Hoàn thiện Focus/Crash Guards trên 3 GridView, siết `InteropHorizontalGridView.mayTakeFocus` & sửa deep-item restore của `LeanbackNativeGrid` (`R3-BUG-04`, `R3-BUG-05`)
  - **Vai trò**: Android TV Focus Engine Engineer
  - **Mô tả**: Thêm `clearFocusDepth` guard & fix `focusSearch` khi `isBusyLayout` trong `InteropVerticalGridView`; bảo vệ `post { super.requestChildFocus }` bằng kiểm tra `isAttachedToWindow && isDescendant(child)` ở cả 3 GridView; siết điều kiện reclaim focus khi `canTakeFocus == null` trong `InteropHorizontalGridView` & `LeanbackUniversalAdapter`; chuyển `executeAttachedGridFocus` trong `LeanbackNativeGrid` sang `setSelectedPosition` + retry tối đa 8 frame.
  - **File**: [InteropVerticalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropVerticalGridView.kt), [InteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt), [ModernInteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt), [LeanbackNativeGrid.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeGrid.kt)

### Phase 2: Tinh Chỉnh P2, Changelog Rollback & Verification Cuối
- [x] **LBR3-04**: Khởi tạo `lastProgressAccentColor`, gỡ khóa sàn `borderWidthDp` & đồng tông hào quang cho `SOLID_*` (`R3-BUG-06`, `R3-BUG-07`)
  - **Vai trò**: TV Rendering & Design System Engineer
  - **Mô tả**: Gán `lastProgressAccentColor = themeStyle.accentColor` trong `LeanbackRowAdapter.onCreateViewHolder()`; đổi `.coerceAtLeast(2f)` cho `resolvedBorderWidthPx` ở `LeanbackBaseViewHolder`; bổ sung `LeanbackThemeStyle.resolveGlowColor(dominantColor)` áp dụng đồng tông hào quang cho `SOLID_*` ở cả `LeanbackBaseViewHolder` và `ModernRowFloatingFocusRingView`.
  - **File**: [LeanbackThemeStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackThemeStyle.kt), [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt), [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

- [x] **LBR3-05**: Cập nhật mục Vòng 3 (`R3-BUG-01`..`R3-BUG-07`) vào [LEANBACK_FIX_CHANGELOG.md](file:///f:/MyGithub/NuvioTV-Fast/LEANBACK_FIX_CHANGELOG.md)
  - **Vai trò**: Documentation & Rollback Maintainer
  - **Mô tả**: Ghi rõ từng mã sửa Vòng 3 kèm file/dòng và hướng dẫn khôi phục riêng lẻ.

- [x] **LBR3-06**: Bổ sung Unit Tests Vòng 3, chạy `testFullDebugUnitTest` & `assembleFullRelease` + xác minh trên MuMu Android TV
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Thêm test cho `resolveGlowColor`, chạy toàn bộ `LeanbackCoreOptimizationTest`, đóng gói Release APK và kiểm tra thực tế trên emulator MuMu (`0` crash).
  - **File**: [LeanbackCoreOptimizationTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt)

---

# Danh Sách Task - Rà Soát Sâu Vòng 2 & Hoàn Thiện Android Leanback (`tet2`)

> **Kế hoạch tương ứng**: [PLAN-leanback-deep-review-r2.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-leanback-deep-review-r2.md)
> **Phạm vi**: Khắc phục 6 lỗi/regression P1 (`R2-BUG-01`..`06`), 3 tinh chỉnh P2 (`R2-BUG-07`..`09`), và 3 hạng mục dọn dẹp dead code / đồng bộ `AppFont` (`R2-CLEAN-01`..`03`) sau Đợt 1.

---

## 📋 Task Breakdown (Vòng 2)

### Phase 1: Sửa Regression & Lỗi P1 (Watched, Scroll Restore, Focus Grid/Consumer)
- [x] **LBR2-01**: Khôi phục reactivity Watched trên Modern Home & `FolderDetailScreen`, đồng bộ `blurred` prefetch & màu ProgressBar (`R2-BUG-02`)
  - **Vai trò**: Modern Home & State Sync Engineer
  - **Mô tả**: Thêm cơ chế phát hiện đổi trạng thái `isCatalogItemWatched` trong `LeanbackRowAdapter` để rebind đúng thẻ thay đổi; bổ sung chữ ký watched vào `remember` của `FolderDetailScreen`; truyền `blurred` trong prefetch `ContinueWatchingItem.NextUp` ở `LeanbackRowAdapter` & `ModernHomeRowsList`; đồng bộ `themeStyle.accentColor` cho `progressBar` Modern Home.
  - **File**: [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt), [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt), [FolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailScreen.kt)

- [x] **LBR2-02**: Sửa lỗi mất khôi phục `initialFocusPosition` khi `items` nạp chậm async (`R2-BUG-03`)
  - **Vai trò**: Compose-Leanback Lifecycle Engineer
  - **Mô tả**: Khởi tạo `lastAppliedInitialPosition = -1` trong `LeanbackNativeRow` và `LeanbackModernRow`; chỉ cập nhật sau khi áp dụng `setSelectedPosition` thành công trên danh sách không rỗng kèm xử lý attach an toàn.
  - **File**: [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt), [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt)

- [x] **LBR2-03**: Chuẩn hóa `InteropVerticalGridView` (`focusSearch` & biên), Focus Guard và `unbind()` nhánh Universal (`R2-BUG-04`, `R2-BUG-06`)
  - **Vai trò**: Android TV Focus & Recycling Engineer
  - **Mô tả**: Thêm `.coerceAtMost(totalItems - 1)` vào `focusSearch(FOCUS_DOWN)` và tái sử dụng `isVerticalGridLastRow`; chuẩn hóa `handleBoundaryNavigation` + expose `onNavigateRightOnLastColumn`; thêm check `mayTake` ở `rv.post` thứ 2 của `LeanbackUniversalAdapter`; reset sạch marquee/badge/progress trong `unbind()` của `LeanbackPosterViewHolder` & `LeanbackEpisodeViewHolder` và lọc `isPlaceholder()` ở `LeanbackEpisodeViewHolder`.
  - **File**: [InteropVerticalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropVerticalGridView.kt), [LeanbackNativeGrid.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeGrid.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt), [LeanbackPosterViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt), [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt)

- [x] **LBR2-04**: Sửa 3 điểm rớt Focus ở `SearchDiscoverSection`, `FolderDetailScreen` và `CollectionSection` (`R2-BUG-05`)
  - **Vai trò**: Screen Focus Integration Engineer
  - **Mô tả**: Gắn `firstItemFocusRequester` vào `LeanbackNativeGrid` trong `DiscoverGrid`; thêm auto-focus Tab đầu khi mở `FolderDetailScreen` nhiều tab lần đầu và nối `gridScrollToTopTrigger`; nối `isFocusEnabled = !blockDefaultRestore` và `focusProperties { canFocus = false }` trong `CollectionSection`.
  - **File**: [SearchDiscoverSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchDiscoverSection.kt), [FolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailScreen.kt), [CollectionSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CollectionSection.kt)

### Phase 2: Hoàn Thiện Viền `RAINBOW`, Theme, `AppFont` & Modern UX Polish
- [x] **LBR2-05**: Khôi phục `PosterBorderStyle.RAINBOW`, tách chuẩn màu `SOLID_*`/`THEME`/`NONE`, áp dụng `borderWidthDp` & đồng bộ `AppFont` (`R2-BUG-01`, `R2-CLEAN-03`)
  - **Vai trò**: TV Design System & Canvas Graphics Engineer
  - **Mô tả**: Expose `LocalAppFont` từ `Theme.kt`; mở rộng `LeanbackThemeStyle` với `borderStyle`, `gradientColors`, `typeface` (cached); tạo `LeanbackFocusBorderDrawable` vẽ cả solid lẫn `LinearGradient` cầu vồng theo `borderWidthDp` cho `LeanbackBaseViewHolder` và tắt `glowView` khi `NONE`; nâng cấp `ModernRowFloatingFocusRingView` vẽ `LinearGradient` cho `RAINBOW`; gán `typeface` vào các `TextView` của 4 ViewHolder.
  - **File**: [Theme.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/theme/Theme.kt), [FocusRingStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/theme/FocusRingStyle.kt), [LeanbackThemeStyle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackThemeStyle.kt), [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt), [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt), [LeanbackPosterViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt), [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt), [LeanbackAvatarViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackAvatarViewHolder.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

- [x] **LBR2-06**: Hoàn thiện RTL `progressBar`, Fallback Title, A11y Modern Home, tối ưu `watchedSignature` & chặn copy Hardware Bitmap lúc hold-scroll (`R2-BUG-07`, `R2-BUG-08`, `R2-BUG-09`)
  - **Vai trò**: Native View Polish & Performance Engineer
  - **Mô tả**: Đổi `marginStart`/`marginEnd` cho `progressBar` Modern Home, bổ sung `fallbackTitleText` khi ảnh lỗi & `showLabels == false`, thêm `", Watched"` vào `contentDescription`; tối ưu `watchedSignature` trong `CatalogRowSection` tránh cấp phát List mỗi recomposition; bỏ qua trích màu trên Hardware Bitmap khi `isHoldScrolling == true` ở `LeanbackColorEngine`.
  - **File**: [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt), [LeanbackColorEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackColorEngine.kt)

### Phase 3: Dọn Dead Code Còn Sót, Changelog Rollback & Kiểm Thử
- [x] **LBR2-07**: Dọn sạch 4 callback chết trên 2 Adapter, bỏ `setItemViewCacheSize(12)` trùng, bỏ cấp phát thừa `listState` ở 4 Detail Sections & dọn `FilmographyRow` (`R2-CLEAN-01`, `R2-CLEAN-02`)
  - **Vai trò**: Refactoring & Code Hygiene Engineer
  - **Mô tả**: Xóa `onNavigateDown/Up/Left/Back` không còn dùng khỏi `LeanbackUniversalAdapter` và `LeanbackRowAdapter` (cập nhật các file gọi + unit test); xóa `setItemViewCacheSize(12)` thừa ở `LeanbackNativeGrid`; đổi `listState: LazyListState? = null` ở `CastSection`, `CollectionSection`, `MoreLikeThisSection`, `TrailerSection`; dọn tham số thừa & `rowKey` trong `CastDetailScreen`.
  - **File**: [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt), [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt), [LeanbackNativeGrid.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeGrid.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt), [CastSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CastSection.kt), [CollectionSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CollectionSection.kt), [MoreLikeThisSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MoreLikeThisSection.kt), [TrailerSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/TrailerSection.kt), [CastDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/cast/CastDetailScreen.kt)

- [x] **LBR2-08**: Cập nhật bổ sung mục Vòng 2 (`R2-BUG-01`..`R2-CLEAN-03`) vào [LEANBACK_FIX_CHANGELOG.md](file:///f:/MyGithub/NuvioTV-Fast/LEANBACK_FIX_CHANGELOG.md)
  - **Vai trò**: Documentation & Rollback Maintainer
  - **Mô tả**: Ghi rõ từng mã sửa Vòng 2 kèm vị trí file/dòng và cách khôi phục độc lập theo yêu cầu người dùng.

- [x] **LBR2-09**: Bổ sung Unit Tests Vòng 2, chạy `testFullDebugUnitTest` & `assembleFullRelease` + xác minh trên MuMu Android TV
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Thêm test cho `PosterBorderStyle` (đủ 7 chế độ), Modern Home watched reactivity, blur prefetch parity, partial last-row `focusSearch`; chạy test và kiểm thử thực tế trên emulator.
  - **File**: [LeanbackCoreOptimizationTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt)

---

# Danh Sách Task - Kiểm Toán & Tối Ưu Toàn Diện UX/UI Android Leanback (`tet2`)

> **Kế hoạch tương ứng**: [PLAN-leanback-ux-ui-audit.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-leanback-ux-ui-audit.md)
> **Phạm vi**: Khắc phục 17 lỗi (3 P0, 7 P1, 7 P2), dọn 8 hạng mục thừa/dead code, hoàn thiện 8 khoảng trống UX/UI/Theme/Accessibility trên toàn bộ hệ thống Leanback (`ui/leanback/` & `ui/screens/home/`)

---

## 📋 Task Breakdown

### Phase 1: Khắc Phục Lỗi P0 Nghiêm Trọng (Focus & Ảnh Trống)
- [x] **LB-01**: Sửa triệt để lỗi kẹt `LeanbackArtworkLoader.isHoldScrolling` và ảnh đen trống sau khi dừng cuộn nhanh (`BUG-01`)
  - **Vai trò**: Leanback Core & Image Loading Engineer
  - **Mô tả**: Reset `isHoldScrolling = false` trong `finishOverlayRingToCurrentGrid()`, refresh ảnh cho toàn bộ hàng visible khi `endVerticalHoldScroll()` kết thúc, và thêm `rebindMissingImages()` trong `onScrollSettled()` của cả `LeanbackUniversalAdapter` & `LeanbackRowAdapter`.
  - **File**: [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

- [x] **LB-02**: Sửa công thức `isLastRow` và lỗi `ACTION_UP` giật ngược focus + nuốt phím biên trong `InteropVerticalGridView` (`BUG-02`, `BUG-03`)
  - **Vai trò**: Android TV Focus Engine Engineer
  - **Mô tả**: Đổi điều kiện hàng cuối sang `(actualPos / cols) >= (totalItems - 1) / cols`; thêm cờ `isNavigatingOutOfGrid` ngăn `ACTION_UP` giật focus ngược sau khi thoát sang Filter/Tab/Sidebar; xử lý trả về đúng cho callback biên khi trả `false`.
  - **File**: [InteropVerticalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropVerticalGridView.kt)

- [x] **LB-03**: Loại bỏ double-dispatch callback điều hướng và bảo vệ `updateConfig()` khỏi crash đang layout (`BUG-09`, `BUG-10`)
  - **Vai trò**: Leanback Adapter Engineer
  - **Mô tả**: Gỡ gọi trùng `onNavigateUp/Down/Back` ở `root.setOnKeyListener` trong `LeanbackCardViewHolder` & `LeanbackBaseViewHolder`; bọc `notifyItemRangeChanged` trong `updateConfig()` bằng kiểm tra `rv.isComputingLayout || rv.isInLayout`.
  - **File**: [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

### Phase 2: Ổn Định Dữ Liệu, Grid Thích Ứng & Tắt Hiệu Ứng Đúng Cài Đặt
- [x] **LB-04**: Sửa reactivity trạng thái Watched, debounce `onLoadMore` và chống giật ngược scroll khi recompose (`BUG-04`, `BUG-12`, `BUG-16`)
  - **Vai trò**: Compose-Leanback Interop Engineer
  - **Mô tả**: Đưa trạng thái `isWatched` / `searchWatched*` vào key `remember(...)` ở `CatalogRowSection` và `CatalogSeeAllScreen`; thêm debounce `250ms` cho `onLoadMore` ở `LeanbackUniversalAdapter`; chỉ gọi `setSelectedPosition` trong `update` khi `initialFocusPosition` thực sự thay đổi.
  - **File**: [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt), [CatalogSeeAllScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/CatalogSeeAllScreen.kt), [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt), [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt)

- [x] **LB-05**: Kiểm soát auto-focus và tính số cột thích ứng (adaptive columns) cho `LeanbackNativeGrid` (`BUG-06`, `BUG-07`)
  - **Vai trò**: TV Layout & Focus Engineer
  - **Mô tả**: Thêm `requestInitialFocus: Boolean` cho `LeanbackNativeGrid` để không giật focus khỏi thanh Filter/Tab; tạo helper `computeAdaptiveGridColumns` áp dụng cho `CatalogSeeAllScreen`, `SearchDiscoverSection`, `FolderDetailScreen`.
  - **File**: [LeanbackNativeGrid.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeGrid.kt), [CatalogSeeAllScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/CatalogSeeAllScreen.kt), [SearchDiscoverSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchDiscoverSection.kt), [FolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailScreen.kt)

- [x] **LB-06**: Tắt software blur glow của `ModernRowFloatingFocusRingView` khi `animationsEnabled == false` (`BUG-08`)
  - **Vai trò**: Rendering & Performance Engineer
  - **Mô tả**: Truyền `animationsEnabled` xuống `ModernRowFloatingFocusRingView` và `VerticalRingOverlayHost`, vô hiệu hóa `LAYER_TYPE_SOFTWARE` + `BlurMaskFilter` khi người dùng tắt hiệu ứng.
  - **File**: [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt), [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt), [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt)

### Phase 3: Hoàn Thiện UX/UI, Đồng Bộ `NuvioTheme` & Parity Tính Năng
- [x] **LB-07**: Đồng bộ `NuvioTheme`, `PosterBorderStyle`, `AppFont` và co giãn vùng nhãn theo `fontScale` (`BUG-14`)
  - **Vai trò**: TV Design System Engineer
  - **Mô tả**: Xây dựng `LeanbackThemeStyle` kết nối token màu, `PosterBorderStyle` (`THEME`/`RAINBOW`/`SOLID_*`/`NONE`), font chữ và độ dày viền nhất quán tới toàn bộ ViewHolder & Floating Ring; tính `labelHeightDp` động theo `fontScale` và loại thẻ.
  - **File**: `app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackThemeStyle.kt` (mới), [LeanbackBaseViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackBaseViewHolder.kt), [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt), [LeanbackModernRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRow.kt), [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt)

- [x] **LB-08**: Sửa bo góc Episode gradient, RTL margins, thẻ `See All`, Fallback Avatar/Poster, Marquee, phím `MENU` & `contentDescription` (`BUG-11`, `BUG-13`, `BUG-15`)
  - **Vai trò**: Native View UX Polish Engineer
  - **Mô tả**: Bo góc `gradientView` ở `LeanbackEpisodeViewHolder`; chuyển sang `marginStart`/`marginEnd`; bổ sung giao diện thẻ `See All` có icon mũi tên; thêm initials/icon fallback cho Avatar & tiêu đề fallback khi Poster lỗi ảnh; bật marquee khi focus; lắng nghe `KEYCODE_MENU`; gán `contentDescription` cho TalkBack.
  - **File**: [LeanbackEpisodeViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackEpisodeViewHolder.kt), [LeanbackPosterViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt), [LeanbackAvatarViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackAvatarViewHolder.kt), [LeanbackCardItem.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/model/LeanbackCardItem.kt), [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt)

- [x] **LB-09**: Khôi phục Parity hiển thị trên Modern Home (`Watched`, `Blur Unwatched CW`, `CoverEmoji`, `IMDb/AirDate Badge`) (`BUG-05`)
  - **Vai trò**: Modern Home UI Engineer
  - **Mô tả**: Nối `isCatalogItemWatched`, `blurUnwatchedEpisodes` và `coverEmoji` (CollectionFolder) xuống `LeanbackCardViewHolder`, đồng bộ các badge còn thiếu với trải nghiệm chuẩn của ứng dụng.
  - **File**: [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt), [ModernHomeRows.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

### Phase 4: Tinh Gọn Kiến Trúc, Dọn Code Thừa & Tối Ưu RAM Ảnh
- [x] **LB-10**: Hợp nhất tiện ích lõi (`BlurFilterCache`, `PrefetchController`), rút gọn `LeanbackColorEngine` và xóa toàn bộ Dead Code
  - **Vai trò**: Architecture & Refactoring Engineer
  - **Mô tả**: Gộp 2 cache `BlurMaskFilter` & logic prefetch giữa Universal và Modern; xóa `dominantColorCache` trùng lặp + unused import `LruCache` trong `LeanbackColorEngine`; dọn `isLandscape` unused, `borderWidthPx`/`glowMarginPx` thừa, `onNavigateRight` chết, `listState` thừa ở 4 Detail Sections, bỏ gọi trùng `setItemViewCacheSize`, sửa side-effect trong setter `canTakeFocus`.
  - **File**: [LeanbackColorEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackColorEngine.kt), [PlayStoreGlowView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/PlayStoreGlowView.kt), [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt), [ModernInteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt), [InteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/container/InteropHorizontalGridView.kt), [CastSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CastSection.kt), [CollectionSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CollectionSection.kt), [MoreLikeThisSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MoreLikeThisSection.kt), [TrailerSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/TrailerSection.kt)

- [x] **LB-11**: Hỗ trợ an toàn `Hardware Bitmaps` trong `LeanbackArtworkLoader` & `LeanbackColorEngine` (`BUG-17`)
  - **Vai trò**: Performance & Graphics Engineer
  - **Mô tả**: Bảo vệ `LeanbackColorEngine` khỏi `IllegalStateException` khi gặp `Bitmap.Config.HARDWARE`; gỡ ép cứng `.allowHardware(false)` (chỉ giữ khi `blurred == true`) để `HardwareBitmapSettingInterceptor` hoạt động đúng trên toàn bộ poster Leanback.
  - **File**: [LeanbackArtworkLoader.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackArtworkLoader.kt), [LeanbackColorEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackColorEngine.kt)

### Phase 5: Mở Rộng Độ Phủ (Tùy Chọn) & Kiểm Thử Toàn Diện
- [ ] **LB-12**: *(Tùy chọn)* Chuyển lưới poster Tab Saved của `LibraryScreen` sang `LeanbackNativeGrid` với adaptive columns
  - **Vai trò**: Library Screen Engineer
  - **Mô tả**: Chỉ triển khai sau khi Phase 1–2 ổn định và được xác nhận phạm vi; đảm bảo giữ trọn điều hướng lên bộ lọc `LibrarySelectorsRow`, mở Sidebar ở cột 0 và khôi phục focus khi quay về từ Detail.
  - **File**: [LibraryScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/library/LibraryScreen.kt)

- [x] **LB-13**: Bổ sung bộ Unit Tests (`InteropVerticalGridView`, `HoldScrollRecovery`, `AdaptiveColumns`, `HardwareBitmapColor`, `LoadMoreDebounce`) & Nghiệm thu trên Android TV
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Viết unit tests khóa chặt toàn bộ lỗi P0/P1 đã sửa, chạy `./gradlew :app:compileFullDebugKotlin :app:testFullDebugUnitTest` và xác minh checklist thủ công trên thiết bị/emulator Android TV.
  - **File**: [LeanbackCoreOptimizationTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt)

---

# Danh Sách Task - Đồng Bộ Commit Mới Từ Nhánh `dev` Sang `tet2` (19/11/2026 – 21/11/2026)

> **Kế hoạch tương ứng**: [PLAN-sync-dev-2026-11-21.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-dev-2026-11-21.md)
> **Phạm vi**: 155 commits (22 PR/Merge từ `15286b68c..d2eeb3d0e`) · **Xung đột trực tiếp**: 22 files · **Bảo toàn 100% tùy chỉnh `tet2`**

---

## 📋 Task Breakdown

### Phase 1: Sao Lưu & Khởi Chạy Merge An Toàn
- [x] **SYNC21-01**: Tạo nhánh sao lưu `backup-tet2-before-merge-20261121`, cập nhật local `dev` lên `d2eeb3d0e` và khởi chạy `git merge --no-ff origin/dev`
  - **Vai trò**: Git / Release Engineer
  - **Mô tả**: Kiểm tra working tree sạch, tạo backup branch, fast-forward local `dev`, chạy merge để liệt kê đúng 22 tệp xung đột.

### Phase 2: Giải Quyết Xung Đột Build, Image Performance, Home & Player Networking
- [x] **SYNC21-02**: Hòa giải `app/build.gradle.kts`, `NuvioApplication.kt`, `AdvancedSettingsViewModel.kt` và xử lý modify/delete `ContentCard.kt`
  - **Vai trò**: Core / Build & Performance Engineer
  - **Mô tả**:
    1. Giữ nguyên toàn bộ official URLs, APK naming, applicationId, version, dependencies của `tet2` trong `build.gradle.kts`; bổ sung `downloadAudioSyncRuntime` (`sherpa-onnx-1.13.8.aar`), `jniLibs.excludes` và `kotlin("test")` từ `dev`.
    2. Gắn `HardwareBitmapSettingInterceptor` từ `dev` vào `NuvioApplication.kt` trong khi giữ trọn kiến trúc `HomeImageLoadingProfile`, `ArtworkMemoryCache`, `sizedHomeArtworkUrl`, `ArcDns`, `LiveTvStorage` của `tet2`.
    3. Gộp `hardwareBitmapsEnabled` với `animationsEnabled` & `gpuOffscreenCompositingEnabled` trong `AdvancedSettingsViewModel.kt`.
    4. Xác nhận xóa `ContentCard.kt` (`git rm`).
  - **File**: [build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts), [NuvioApplication.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/NuvioApplication.kt), [AdvancedSettingsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AdvancedSettingsViewModel.kt)

- [x] **SYNC21-03**: Hòa giải `ModernHomeRows.kt` & `ModernHomeRowsList.kt`
  - **Vai trò**: Home Leanback UI Engineer
  - **Mô tả**: Giữ trọn kiến trúc Leanback (`LeanbackModernRow`, `ModernInteropHorizontalGridView`, `HomeImageLoadingProfile`, throttle lazy catalog) của `tet2`; đồng bộ chữ ký `resolveCatalogCardMetrics` và `cardImageMemoryCacheKey` với `ModernHomeModels.kt` từ `dev`.
  - **File**: [ModernHomeRows.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt), [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt)

- [x] **SYNC21-04**: Hòa giải `TrailerPlayer.kt` & `PlayerPlaybackNetworking.kt`
  - **Vai trò**: Player & Networking Engineer
  - **Mô tả**:
    1. Tích hợp Trailer Subtitles (`buildTrailerMediaItem`, `subtitleTrack`, `subtitleStyle`, `SubtitleView`) từ `dev` vào `TrailerPlayer.kt`, giữ nguyên tối ưu bỏ `AnimatedVisibility` và dùng `playerAlpha` trực tiếp của `tet2`.
    2. Tích hợp `http2Hosts` + `Http2On403Interceptor` từ `dev` vào `PlayerPlaybackNetworking.kt`, giữ nguyên `IptvHeaderProvider`, tối ưu header interceptor, tham số `streamUrl` và `canReusePrewarmFor` của `tet2`.
  - **File**: [TrailerPlayer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/TrailerPlayer.kt), [PlayerPlaybackNetworking.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerPlaybackNetworking.kt)

### Phase 3: Giải Quyết Xung Đột TV Drag Reorder, Cast/Folder Leanback & Đa Ngôn Ngữ
- [x] **SYNC21-05**: Tiếp nhận `TvReorderList` từ `origin/dev` cho 9 tệp không có logic custom (`CatalogOrderScreen`, `MDBListSettingsScreen`, 7 tệp `CollectionManagement/Editor*`) & hòa giải `AddonManagerScreen`, `SettingsScrollIndicators`
  - **Vai trò**: Compose TV UI Engineer
  - **Mô tả**:
    1. Tiếp nhận bản `origin/dev` cho 9 tệp chỉ xóa unused imports trên `tet2`.
    2. Hòa giải `AddonManagerScreen.kt`: nhận `TvReorderList` + ẩn URL + focus restore từ `dev`, giữ nguyên animation xoay icon `RefreshAddonsEntryCard` của `tet2`.
    3. Hòa giải `SettingsScrollIndicators.kt`: nhận 4 tham số `suppress/force` từ `dev`, giữ bỏ `AnimatedVisibility` của `tet2`.
  - **File**: [AddonManagerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/addon/AddonManagerScreen.kt), [CatalogOrderScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/addon/CatalogOrderScreen.kt), [MDBListSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/MDBListSettingsScreen.kt), [SettingsScrollIndicators.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScrollIndicators.kt) và 7 tệp `ui/screens/collection/Collection*.kt`

- [x] **SYNC21-06**: Hòa giải `CastDetailScreen.kt` & `FolderDetailScreen.kt`
  - **Vai trò**: Detail & Leanback Navigation Engineer
  - **Mô tả**:
    1. Trong `CastDetailScreen.kt`: tích hợp `FilmographyFilterTabs` (Tất cả / Phim lẻ / Phim bộ) từ `dev`, giữ `LeanbackNativeRow` + điều hướng D-Pad mượt giữa Hero, Filter Tabs và Filmography của `tet2`.
    2. Trong `FolderDetailScreen.kt`: tích hợp trailer handoff và `tabFocusState`/`onSaveTabFocusState` từ `dev`, giữ `LeanbackNativeGrid` của `tet2`.
  - **File**: [CastDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/cast/CastDetailScreen.kt), [FolderDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/collection/FolderDetailScreen.kt)

- [x] **SYNC21-07**: Hòa giải `values/strings.xml` & đồng bộ bản dịch `values-vi/strings.xml`
  - **Vai trò**: Localization Engineer
  - **Mô tả**: Gộp 100% keys của `tet2` (TTS, Live TV, TorrServer, Fonts...) và `dev` (Reorder, Audio Sync, Hardware Bitmaps, Trailer Subtitles, Cast Filter, Plugin Delete Confirm), dịch bổ sung đầy đủ tiếng Việt trong `values-vi/strings.xml` và `values-vi/audio_sync_strings.xml`.
  - **File**: [strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml), [strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml), [audio_sync_strings.xml (vi)](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/audio_sync_strings.xml)

### Phase 4: Rà Soát Semantic Conflicts, Biên Dịch & Kiểm Thử Toàn Diện
- [x] **SYNC21-08**: Rà soát các tệp auto-merged nhạy cảm, chạy `compileFullDebugKotlin` + toàn bộ Unit Tests (TTS, AudioSync, ProxyHeaders, Reorder, Settings, Trailers, RouteState) và tạo Merge Commit kèm báo cáo chi tiết
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Xác minh tương tác AudioSync vs Google TTS, `AndroidManifest.xml`, `NuvioMpvSurfaceView.kt`, `HomeViewModelCatalogPipeline.kt`; đảm bảo 100% compile & tests pass trước khi hoàn tất commit merge.

---

# Danh Sách Task - Tích Hợp Chức Năng Đọc Phụ Đề Bằng Google TTS Offline

> **Kế hoạch tương ứng**: [PLAN-subtitle-google-tts-offline.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-subtitle-google-tts-offline.md)
> **Tham khảo**: `NuvioMobile-Fast` (đã đối chiếu tới commit `802080dd2`) · **Phạm vi**: Chỉ Google TTS Offline (không Online TTS, không Piper ONNX)

---

## 📋 Task Breakdown

### Phase 1: Quyền Hệ Thống, Profile DataStore & Google TTS Offline + Bộ Căn Nhịp
- [x] **TTS-01**: Khai báo `<queries>` `TTS_SERVICE` trong `AndroidManifest.xml` & mở rộng `PlayerSettings` / `PlayerSettingsDataStore`
  - **Vai trò**: Core / Storage Engineer
  - **Mô tả**:
    1. Thêm `<intent><action android:name="android.intent.action.TTS_SERVICE" /></intent>` vào `<queries>` trong `AndroidManifest.xml` cho Android 11+.
    2. Bổ sung 11 trường cấu hình TTS (`ttsEnabled`, `ttsVoiceName`, `ttsAllowNetworkVoiceFallback`, `ttsMovieVolume`, `ttsVoiceVolume`, `ttsBaseSpeed` [mặc định `1.0f`, dải `0.8f..2.0f`], `ttsPitch`, `ttsAutoSpeedEnabled`, `ttsMaxAutoSpeed` [mặc định `2.1f`, dải `1.4f..3.0f`], `ttsWaitForCueCompletion`, `ttsHideSubtitlesWhenEnabled`) cùng Preferences keys & setters theo Profile vào `PlayerSettingsDataStore.kt`.
  - **File**: [AndroidManifest.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/AndroidManifest.xml), [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt)
  - **Trạng thái**: Completed

- [x] **TTS-02**: Xây dựng Core TTS (`SubtitleTtsModels`, `SubtitleTtsTextCleaner`, `SubtitleTtsTimingCalculator`, `GoogleOfflineTtsVoiceSelector`, `GoogleOfflineTtsEngine`, `SubtitleTtsCueQueueState`, `SubtitleTtsCoordinator`)
  - **Vai trò**: Audio / TTS Core Engineer
  - **Mô tả**:
    1. Port `SubtitleTtsTextCleaner` (lọc ASS/HTML/SDH/nhạc + `ensureSentenceEndingPunctuation`) và `SubtitleTtsTimingCalculator` (tính `budgetMs`, ước lượng tốc độ theo từ/dấu câu, dải `maxAutoSpeed` tới `3.0f`).
    2. Xây dựng `GoogleOfflineTtsVoiceSelector` lọc giọng Offline (`!isNetworkConnectionRequired`), ưu tiên `vi-VN`/`vi`.
    3. Xây dựng `GoogleOfflineTtsEngine` (`@Singleton`) dùng `TextToSpeech(..., "com.google.android.tts")`, `AudioAttributes(USAGE_MEDIA, CONTENT_TYPE_SPEECH)`, `UtteranceProgressListener` theo `utteranceId` (phân biệt `onDone` vs `onStop`), hỗ trợ tốc độ tới `3.0f`, mở cài đặt tải giọng Offline (`ACTION_INSTALL_TTS_DATA` / `TTS_SETTINGS`).
    4. Xây dựng `SubtitleTtsCueQueueState` & `SubtitleTtsCoordinator` (`@Singleton`) hỗ trợ `waitForCueCompletion` (carry-over `1500ms`, stale `2500ms`), lọc trùng `(cleanText, cueStartMs)`, `previewVoice`, `onPlaybackPaused`, `onSeek`, `stopSession`.
  - **File**: `app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsModels.kt`, `SubtitleTtsTextCleaner.kt`, `SubtitleTtsTimingCalculator.kt`, `GoogleOfflineTtsVoiceSelector.kt`, `GoogleOfflineTtsEngine.kt`, `SubtitleTtsCueQueueState.kt`, `SubtitleTtsCoordinator.kt`
  - **Trạng thái**: Completed

### Phase 2: Tích Hợp PlayerRuntimeController (ExoPlayer, Libass, MPV, Timeline & Ducking)
- [x] **TTS-03**: Mở rộng `PlayerUiState` / `PlayerEvent` & cơ chế Ducking âm lượng 2 kênh (tương thích `audioAmplificationDb`)
  - **Vai trò**: Player Engine Engineer
  - **Mô tả**:
    1. Thêm `ttsConfig`, `ttsAvailability`, `ttsVoices`, `showTtsOverlay`, `isDirectPassthroughActive`, `shouldHideVisualSubtitles` và đầy đủ `PlayerEvent.On...Tts...` (gồm `ttsMaxAutoSpeed`, `ttsWaitForCueCompletion`, `ttsAllowNetworkFallback`) vào `PlayerUiState.kt`.
    2. Nâng cấp `NuvioMpvSurfaceView.applyAudioOutputLevel(amplificationDb, volumeScale)` và tạo `PlayerRuntimeController.applyEffectiveMovieVolume()` để kết hợp `movieVolume` với `audioAmplificationDb` trên cả ExoPlayer và MPV, đồng thời phát hiện trạng thái HDMI Passthrough.
  - **File**: [PlayerUiState.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerUiState.kt), [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt), [PlayerRuntimeControllerObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt), [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt)
  - **Trạng thái**: Completed

- [x] **TTS-04**: Trích xuất Timeline Phụ đề cho `SubtitleCueTracker` & ẩn phụ đề hiển thị trên cả ExoPlayer, StyledOverlay, Libass, MPV
  - **Vai trò**: Subtitle & Rendering Engineer
  - **Mô tả**:
    1. Mở rộng `SubtitleCueState` mang thêm `SubtitleCuePlaybackContext?` từ: Sidecar (`PlayerSidecarSubtitles.kt`), Embedded/ASS timeline (`EmbeddedSubtitleTimelineLoader` / `PlayerSubtitleCueParser`), và MPV (`sub-start`, `sub-end`, `time-pos`, `sub-delay`, `speed`) ngay trong `syncMpvStyledSubtitles()`.
    2. Quan sát `subtitleCueTracker.state` trong `PlayerRuntimeController` để đẩy cue + timingContext sang `SubtitleTtsCoordinator`.
    3. Ẩn hiển thị phụ đề (`SubtitleView`, `StyledSubtitleOverlay`, `AssSubtitleSurfaceView` / `AssVideoEffectAsync`, `mpv sub-visibility`) khi `shouldHideVisualSubtitles == true` mà vẫn giữ nguyên luồng text cho TTS.
    4. Gắn hook dừng TTS khi Pause, Seek, đổi phụ đề và `releasePlayer()`.
  - **File**: [SubtitleCueTracker.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleCueTracker.kt), [PlayerSidecarSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSidecarSubtitles.kt), [PlayerRuntimeControllerStyledSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerStyledSubtitles.kt), [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt), [PlayerRuntimeControllerMpv.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerMpv.kt), [PlayerRuntimeControllerLifecycle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerLifecycle.kt), [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt)
  - **Trạng thái**: Completed

### Phase 3: Giao Diện Android TV (Player Overlay & Cài Đặt Âm Thanh)
- [x] **TTS-05**: Tạo `SubtitleTtsOverlay.kt` (D-Pad 2 cột) & thêm nút Thuyết minh trên `PlayerControlsOverlay`
  - **Vai trò**: Compose TV / Focus Engineer
  - **Mô tả**:
    1. Thêm `ControlButton` **Thuyết minh** (`RecordVoiceOver`) trên thanh điều khiển `PlayerScreen.kt` cạnh nút Phụ đề/Âm thanh, đổi màu nhấn mạnh khi đang bật.
    2. Xây dựng `SubtitleTtsOverlay.kt` dùng `PlayerOverlayScaffold`: cột trái (Bật/Tắt, Nghe thử, Banner trạng thái + nút tải giọng, Danh sách giọng Offline) và cột phải (các stepper `- / +` D-Pad cho Âm lượng phim, Âm lượng giọng đọc, Tốc độ `0.8x–2.0x`, Cao độ `0.6x–1.5x`, Tự động căn nhịp, Tốc độ tối đa `1.4x–3.0x`, Chờ đọc hết câu, Ẩn phụ đề), thiết lập `focusProperties` rõ ràng giữa 2 cột.
  - **File**: `app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleTtsOverlay.kt`, [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt)
  - **Trạng thái**: Completed

- [x] **TTS-06**: Tích hợp cấu hình TTS vào `Cài đặt ➔ Phát lại ➔ Âm thanh` (`PlaybackAudioSettings`) & Đa ngôn ngữ (`strings.xml`)
  - **Vai trò**: Settings UI & Localization Engineer
  - **Mô tả**:
    1. Đặt mục **Thuyết minh phụ đề (Google TTS Offline)** TRƯỚC dòng `if (!isExoEngine) return` trong `PlaybackAudioSettings.kt` (giữ nguyên `PlaybackSection` để pass `SettingsStructureTest`).
    2. Dùng `SettingsSectionLabel`, `SettingsToggleRow`, `SettingsActionRow`, `SliderSettingsItem` và `SettingsSingleChoiceDialog` (`PlaybackDialog.TTS_VOICE`) cho toàn bộ 11 cài đặt mới khớp với Mobile.
    3. Bổ sung đầy đủ chuỗi tài nguyên ở `res/values/strings.xml` và `res/values-vi/strings.xml`.
  - **File**: [PlaybackSettingsModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsModel.kt), [PlaybackSettingsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsViewModel.kt), [PlaybackAudioSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAudioSettings.kt), [PlaybackSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsScreen.kt), [PlaybackSettingsSections.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsSections.kt), `res/values/strings.xml`, `res/values-vi/strings.xml`
  - **Trạng thái**: Completed

### Phase 4: Kiểm Chứng Tự Động & Thủ Công
- [x] **TTS-07**: Viết Unit Tests (`SubtitleTtsTextCleanerTest`, `SubtitleTtsTimingCalculatorTest`, `SubtitleTtsCueQueueStateTest`, `GoogleOfflineTtsVoiceSelectorTest`, `PlayerTtsVolumeDuckingPolicyTest`) & kiểm tra build/test toàn dự án
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**:
    1. Viết unit tests cho bộ lọc + dấu câu kết thúc, bộ tính ngân sách thời gian, hàng đợi `waitForCueCompletion`, bộ chọn giọng Google Offline (`vi-VN` priority), và công thức âm lượng kết hợp `audioAmplificationDb`.
    2. Chạy `.\gradlew :app:compileFullDebugKotlin :app:testFullDebugUnitTest` và thực hiện checklist test thủ công trên Android TV (ExoPlayer + MPV + Libass + chế độ Offline không Wi-Fi).
  - **File**: `app/src/test/java/com/nuvio/tv/core/tts/SubtitleTtsTextCleanerTest.kt`, `SubtitleTtsTimingCalculatorTest.kt`, `SubtitleTtsCueQueueStateTest.kt`, `GoogleOfflineTtsVoiceSelectorTest.kt`, `app/src/test/java/com/nuvio/tv/ui/screens/player/PlayerTtsVolumeDuckingPolicyTest.kt`
  - **Trạng thái**: Completed

---

# Danh Sách Task - Tối Ưu Cơ Chế Tải Catalog & Prefetch Poster Màn Hình Home

> **Kế hoạch tương ứng**: [PLAN-poster-loading-optimization.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-poster-loading-optimization.md)

---

## 📋 Task Breakdown

### Phase 1: Tầng Catalog & Sửa Bug Giam Hàng Lazy
- [x] **TASK-01**: Tạo cấu hình phân hạng phần cứng `HomeImageLoadingProfile` theo RAM thiết bị
  - **Vai trò**: Core / Performance Engineer
  - **Mô tả**: Định nghĩa `HomeImageLoadingProfile` (Low-RAM `<= 2.3GB` vs Standard `> 2.3GB`) chứa toàn bộ hằng số không magic-number cho `okHttpMaxRequests`, `okHttpMaxRequestsPerHost`, `connectionPoolMaxIdle`, `bitmapDecodeParallelism`, `catalogConcurrency`, `eagerCatalogRows`, `dripAheadRows`, `verticalPrefetchRows`, `verticalPrefetchItems`, `horizontalPrefetchAhead`, `horizontalPrefetchBehind`.
  - **File**: [HomePosterLoading.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/image/HomePosterLoading.kt)
  - **Trạng thái**: Completed (`fe327fb1e`)

- [x] **TASK-02**: Sửa bug giam hàng lazy, nâng concurrency và bổ sung Background Drip-Load cho Catalog
  - **Vai trò**: ViewModel / Data Pipeline Engineer
  - **Mô tả**:
    1. Sửa `loadCatalogPipeline` để mỗi hàng lazy tải xong đều flush UI ngay (không chờ `pendingCatalogLoads == 0`).
    2. Điều chỉnh `catalogLoadSemaphore`, `eagerCatalogLoadCount`, và rút ngắn debounce sau lần render đầu ở `scheduleUpdateCatalogRows` & `observeModernHomePresentationPipeline`.
    3. Thêm `scheduleBackgroundDripLazyCatalogs()` tự động nạp cuốn chiếu các hàng lazy tiếp theo sau khi hàng eager hoàn tất (có giới hạn cửa sổ + kiểm tra `OpenFilesGuard`).
    4. Cache in-memory `customPosterUrlPattern` & `customPosterEnabledScreens` trong `CatalogRepositoryImpl` thay vì gọi `.first()` mỗi catalog.
  - **File**: [HomeViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModel.kt), [HomeViewModelCatalogPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelCatalogPipeline.kt), [HomeViewModelPresentationPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelPresentationPipeline.kt), [CatalogRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/CatalogRepositoryImpl.kt)
  - **Trạng thái**: Completed (`4bcd3a384`)

### Phase 2: Tầng Kích Hoạt Lazy Catalog Ở UI
- [x] **TASK-03**: Thay `collectLatest + delay(240)` bằng Throttle chủ động & mở rộng cửa sổ nhìn trước Lazy Catalog
  - **Vai trò**: UI / TV Navigation Engineer
  - **Mô tả**:
    1. Trong `ModernHomeRowsList.kt`: nâng `prefetchAheadForLazy` lên theo profile (`3–4` hàng), thay `collectLatest + delay(240)` bằng cơ chế throttle không bị hủy liên tục khi cuộn nhanh, đồng thời gọi kích hoạt sớm trong `stepVerticalRow` / hold-scroll.
    2. Trong `ClassicHomeContent.kt`: nâng `prefetchAhead` lên `2–3` hàng và áp dụng cơ chế throttle tương tự.
  - **File**: [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt), [ClassicHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt)
  - **Trạng thái**: Completed (`2b9d6c81e`)

### Phase 3: Tầng Prefetch Poster & Lọc Rác Placeholder
- [x] **TASK-04**: Chặn hoàn toàn URL `placeholder://empty` đi vào Coil Pipeline
  - **Vai trò**: Image / Leanback Engineer
  - **Mô tả**: Kiểm tra `isPlaceholder()` ngay đầu `LeanbackArtworkLoader.loadIntoImageView`, `LeanbackArtworkLoader.prefetch`, `LeanbackArtworkLoader.resolveNormalizedFallbackUrl`, `LeanbackCardViewHolder.bind` và `LeanbackPosterViewHolder.bind` để loại bỏ request rác vào Coil.
  - **File**: [LeanbackArtworkLoader.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackArtworkLoader.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackPosterViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt)
  - **Trạng thái**: Completed (`1101a6d0f`)

- [x] **TASK-05**: Sửa lỗi "chết đứng" & mở rộng Vertical Poster Prefetch (Modern + Classic)
  - **Vai trò**: UI / Image Prefetch Engineer
  - **Mô tả**:
    1. Trong `ModernHomeRowsList.kt`: theo dõi cả `lastVisibleRowIndex` lẫn trạng thái dữ liệu của các hàng kế tiếp để tự prefetch ngay khi hàng lazy/eager vừa load xong JSON; nâng phạm vi lên `2–3` hàng × `6–8` poster tính từ `focusedItemByRow[row.key] ?: 0`.
    2. Trong `ClassicHomeContent.kt`: bổ sung Vertical Poster Prefetch sử dụng chung `LeanbackArtworkLoader.prefetch` với kích thước card chuẩn của Classic Home.
  - **File**: [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt), [ClassicHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt)
  - **Trạng thái**: Completed (`2b9d6c81e`)

- [x] **TASK-06**: Sửa điểm neo Horizontal Poster Prefetch theo mép phải hiển thị
  - **Vai trò**: Leanback Engineer
  - **Mô tả**: Trong `LeanbackRowAdapter` và `LeanbackUniversalAdapter`, tính điểm neo từ `lastVisibleAdapterPosition` (hoặc vị trí bound xa nhất về phía phải) thay vì `focusedPosition`, tải trước `4–6` poster ngoài màn hình về phía phải (và `2` poster khi cuộn ngược trái) theo `HomeImageLoadingProfile` + kích hoạt prefetch ban đầu khi hàng active nhận dữ liệu.
  - **File**: [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackUniversalAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/adapter/LeanbackUniversalAdapter.kt)
  - **Trạng thái**: Completed (`1101a6d0f`, `f61e18e12`)

### Phase 4: Mạng OkHttp, Decode Parallelism, Fallback & Color Engine
- [x] **TASK-07**: Áp dụng Tiered OkHttp/Decode config, Negative Cache cho Custom Poster Fallback và tối ưu thời điểm trích màu
  - **Vai trò**: Core / Performance Engineer
  - **Mô tả**:
    1. Kết nối `HomeImageLoadingProfile` vào `NuvioApplication.newImageLoader()` (`Dispatcher`, `ConnectionPool`, `bitmapFactoryMaxParallelism`).
    2. Thêm negative cache TTL ngắn hạn trong `CustomPosterFallbackInterceptor` cho custom poster URL lỗi để fallback ngay sang `rawPosterUrl`.
    3. Giới hạn `LeanbackColorEngine.extractDominantColorAsync` chỉ chạy tự động cho card đang focus hoặc vị trí đầu hàng; các card khác trích on-demand khi focus.
  - **File**: [NuvioApplication.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/NuvioApplication.kt), [CustomPosterFallbackInterceptor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/image/CustomPosterFallbackInterceptor.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt), [LeanbackPosterViewHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/holder/LeanbackPosterViewHolder.kt)
  - **Trạng thái**: Completed (`fe327fb1e`, `1101a6d0f`)

### Phase 5: Kiểm Chứng & Nghiệm Thu
- [x] **TASK-08**: Viết Unit Tests & Chạy Kiểm Thử Xác Minh (Automated Verified; ADB Profiling sẵn sàng đo trên TV thật)
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Bổ sung unit test cho `HomePosterLoading`, `CustomPosterFallbackInterceptor`, `LeanbackArtworkLoader`, `HomeViewModelCatalogPipeline` (lazy flush + drip-load) và `HomePrefetchTriggerTest`; chạy `:app:compileFullDebugKotlin` & `:app:testFullDebugUnitTest` (135/136 passed, 1 lỗi pre-existing trên HEAD ở `HomeEnrichmentRetryTest.kt:115`).
  - **File**: [HomePosterLoadingTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/image/HomePosterLoadingTest.kt), [CustomPosterFallbackInterceptorTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/image/CustomPosterFallbackInterceptorTest.kt), [LeanbackCoreOptimizationTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt), [HomeCatalogLazyPipelineTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/HomeCatalogLazyPipelineTest.kt), [HomePrefetchTriggerTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/HomePrefetchTriggerTest.kt)
  - **Trạng thái**: Automated Tests Verified (`d22fee2ca`) | Manual ADB Profiling on TV Box pending device run


---

# Danh Sách Task - Sidebar bo tròn + Blur như bản gốc

> **Kế hoạch tương ứng**: [PLAN-sidebar-rounded-blur.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sidebar-rounded-blur.md)

- [x] **SIDEBAR-01**: `NativeSidebarView` chế độ floating dùng nền trong suốt + `outlineProvider` bo tròn (`panelCornerRadiusPx`) + `clipToOutline`
  - **Vai trò**: Android View / UI Engineer
  - **File**: [NativeSidebarView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt)
- [x] **SIDEBAR-02**: Thêm cờ `sidebarTranslucent = modernSidebarBlurEnabled || SDK_INT < S`; bọc `AndroidView` trong Box Compose: `clip(RoundedCornerShape(panelRadius))` → `hazeEffect` (chỉ khi blur, 26dp, noise 0.04, delayed progress) → tint `#161618` (0.65 khi translucent / 0.97 / AMOLED 1.0) → border AMOLED
  - **Vai trò**: Compose / UI Engineer
  - **File**: [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) (`ModernSidebarScaffold`, ≈ L1787-L1887)
- [x] **SIDEBAR-03**: `CollapsedSidebarPill` thêm tham số `translucent` → alpha 0.65/0.96 theo `sidebarTranslucent` (blur vẫn theo `blurEnabled`)
  - **Vai trò**: Compose / UI Engineer
  - **File**: [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) (`CollapsedSidebarPill`, ≈ L1923)
- [x] **SIDEBAR-04**: Build `compileFullDebugKotlin` + kiểm thử thủ công 10 kịch bản trong plan (không thêm hiệu ứng scale)
  - **Vai trò**: QA


---

# Danh Sách Task - Tối Ưu Tải Ảnh Khi Cuộn Dọc & Nạp Trước Poster Khi Di Chuyển Ngang

> **Kế hoạch tương ứng**: [PLAN-scroll-image-load-optimization.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-scroll-image-load-optimization.md)

- [x] **SCROLL-LOAD-01**: Bổ sung cơ chế `isHoldScrolling` trong `LeanbackArtworkLoader` để tạm dừng request mạng/giải mã ngoài RAM và bỏ qua prefetch khi cuộn lướt tốc độ cao
  - **Vai trò**: Image / Performance Engineer
  - **Mô tả**: Thêm cờ `@Volatile var isHoldScrolling: Boolean`. Trong `prefetch()`: nếu đang hold thì return ngay. Trong `loadIntoImageView()`: nếu có trong `findInMemoryCache` thì gán ngay lập tức (0ms); nếu chưa có trong RAM và `isHoldScrolling == true` thì hoãn request và ghi nhận trạng thái deferred để nạp lại khi dừng.
  - **File**: [LeanbackArtworkLoader.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackArtworkLoader.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

- [x] **SCROLL-LOAD-02**: Tích hợp cờ hold scroll vào `ModernHomeRowsList` và phục hồi nạp ảnh tức thì khi nhả phím
  - **Vai trò**: UI / TV Navigation Engineer
  - **Mô tả**: Trong `startOrExtendVerticalHoldScroll`, kích hoạt `LeanbackArtworkLoader.isHoldScrolling = true` và bỏ qua vòng lặp coroutine `VerticalPrefetchSnapshot`. Trong `endVerticalHoldScroll`, trả cờ về `false` và kích hoạt tải/prefetch lại toàn bộ card đang hiển thị trên hàng dừng lại. Đảm bảo `stepVerticalRow` (bấm từng nấc nhanh) giữ nguyên `isHoldScrolling = false` và tải bình thường.
  - **File**: [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt)

- [x] **SCROLL-LOAD-03**: Kích hoạt tải thêm danh mục sớm (Eager Pagination) và mở rộng nạp trước ảnh poster ngang (Deep Horizontal Prefetch)
  - **Vai trò**: Leanback Grid / Catalog Pipeline Engineer
  - **Mô tả**:
    1. Trong `ModernInteropHorizontalGridView`: Nâng ngưỡng kích hoạt `onLoadMore` lên `target >= totalCount - 12` và gọi ngay trong `dispatchKeyEvent` khi bấm phím sang phải (`towardEndKey`) để tải trang tiếp theo ngầm từ sớm thay vì chờ cuộn tới cuối hàng.
    2. Trong `HomePosterLoading.kt`: Nâng `horizontalPrefetchAhead` lên 8 (Low RAM) và 12 (Standard).
    3. Trong `dispatchKeyEvent` khi di chuyển sang phải: gọi ngay lệnh prefetch ngang cho các poster tiếp theo (`target + 1 .. target + aheadCount`).
  - **File**: [ModernInteropHorizontalGridView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernInteropHorizontalGridView.kt), [HomePosterLoading.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/image/HomePosterLoading.kt), [LeanbackModernRowAdapter.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/LeanbackModernRowAdapter.kt)

- [x] **SCROLL-LOAD-04**: Kiểm chứng tự động (Unit Tests) & kiểm tra build
  - **Vai trò**: QA / Verification Engineer
  - **Mô tả**: Viết unit test xác thực cờ `isHoldScrolling`, kiểm tra ngưỡng horizontal prefetch/loadMore và chạy `:app:compileFullDebugKotlin` + `:app:testFullDebugUnitTest`.
  - **File**: [LeanbackCoreOptimizationTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/leanback/LeanbackCoreOptimizationTest.kt), [HomePrefetchTriggerTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/HomePrefetchTriggerTest.kt)
