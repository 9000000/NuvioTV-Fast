# PLAN: Đồng bộ `upstream/dev` (08/12/2026 → 13/12/2026) sang nhánh `tet1`

> **Ngày lập kế hoạch**: 2026-12-13  
> **Nhánh hiện tại**: `tet1` (`11cd593ad`)  
> **Nhánh đích đồng bộ**: `upstream/dev` (`8cee08ad9`) *(Lưu ý: `origin/dev` hiện dừng ở `385f1c2d6`, chậm hơn `upstream/dev` 2 PR `#5200` và `#5198`; kế hoạch dùng `upstream/dev` để lấy đủ 100% commit tới hôm nay)*  
> **Merge-base**: `638f24ad0` (2026-12-08, `Merge pull request #5078`)  
> **Quy mô thay đổi từ upstream**: **211 commits / 61 PRs**, **335 files changed**, `+29,596 / -6,939` dòng.  
> **Kết quả mô phỏng `git merge-tree --write-tree HEAD upstream/dev`**: **38 file xung đột** (0 xung đột trong toàn bộ module tùy chỉnh độc lập `custom/`, `SettingsScreen.kt`, `PlayerSettingsDataStore.kt`, `ProfileSettingsSyncService.kt`, `ModernHomeRows*.kt`, `strings.xml`, `values-vi/strings.xml`).

---

## 1. Tóm tắt thay đổi mới từ `upstream/dev` (08/12 → 13/12/2026)

| Nhóm tính năng | PRs tiêu biểu | Giá trị mang lại |
| :--- | :--- | :--- |
| **Hiệu năng Home & UI Primitives (PR1–PR3)** | `#5145`, `#5153`, `#5146`, `#5147`, `#5164`, `#5166`, `#5172`, `#5139`, `#5120` | Tối ưu cold-start pipeline Home, giảm scroll fan-out, nhẹ hóa `LightweightCard` / `PlaceholderShimmer`, sửa focus ring, tối ưu `BlurTransformation` (giảm ~16x RAM bitmap cache), không block startup bởi Library. |
| **Cô lập Profile & DataStore** | `#5184`, `#5137` | Sửa rò rỉ dữ liệu Home giữa các Profile, sửa crash *multiple active DataStore* khi xóa/chuyển Profile bằng `NonCancellable` + giữ cache đến khi `job.join()` xong. |
| **Màn hình Splash động (Lottie)** | `385f1c2d6` (`LaunchAnimation.kt`) | Thêm màn hình Splash động (`compottie-lite:2.2.4`) theo đúng biểu tượng launcher đang chọn (6 theme màu). |
| **Player, Phụ đề & AudioSync** | `#5150`, `#5025`, `#5148`, `#5052`, `#5142`, `#5116`, `#5117`, `#5168`, `#5159`, `#5119`, `#5115`, `#5114`, `#5108`, `#5124` | Bảng đồng bộ phụ đề mới (`SubtitleSyncPanel`), dò frame-rate HLS cho AFR, sửa resume theo phần trăm ở khung hình đầu, sửa DRM chỉ có video, sửa crash Regex loại trừ AutoPlay, sửa chiều cao dòng & BiDi RTL phụ đề, sửa lặp phím menu Audio/Sub, nâng cấp `nuvio-libass` lên `v0.0.17`, sửa outro sau cuối file, sửa FFmpeg TrueHD SIGSEGV trên `armeabi-v7a`. |
| **Torrent Engine & Usenet** | `f9314f664`, `#5030`, `#5073`, `#5129` | Nâng cấp `lib-nuvio-engine-android` từ `0.1.7` → `0.1.8`; hỗ trợ override Usenet indexer & định dạng stream Usenet. |
| **Trakt / Library / Content Discovery** | `#5132`, `#5125`, `#5144`, `#5089`, `#5138`, `#5175`, `#5162`, `#5107`, `#5122` | Trakt Sync Engine mới + Disk Cache cho Trakt Library, biểu tượng Library trên thẻ Home, mô tả premiere trên Continue Watching, Catalogs trong Content Discovery, sửa badge Simkl dropped & thư mục collection. |
| **Detail, Search & Localization** | `#5123`, `#5200`, `#5198`, `#5167`, `#5135`, `#5141`, `#5105`–`#5186` | Giữ từ khóa tìm kiếm khi quay lại Search, sửa lỗi mất focus Cast portrait, focus tập Next-Up, sửa skip dying IME trên CCwGTV, sửa OOB HeroCarousel, cập nhật bản dịch FR/AR/SR. |

---

## 2. Báo cáo chi tiết: Code Upstream TỐT HƠN (Đề xuất thay thế / tái cấu trúc) vs Tùy chỉnh Fork GIỮ NGUYÊN

### A. 🟢 Nên THAY THẾ hoàn toàn bằng code Upstream (Tốt hơn & giảm diff fork)

| File | Code Fork hiện tại | Code Upstream mới | Lý do nên thay thế bằng Upstream |
| :--- | :--- | :--- | :--- |
| [BlurTransformation.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/util/BlurTransformation.kt) | Downscale 2x/4x → blur → **upscale ngược lại kích thước gốc** (vẫn tốn RAM lớn trong Coil memory cache). | PR `#5139` (`perf/lighter-blur`): Downscale → blur → **trả về trực tiếp bitmap nhỏ** để GPU tự scale khi vẽ + cache bảng tra `ConcurrentHashMap`. | **Tốt hơn rõ rệt**: Tiết kiệm ~16x bộ nhớ bitmap cache, mượt hơn trên TV box RAM yếu, giảm 41 dòng diff fork. |
| [ImagePerformancePreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ImagePerformancePreferences.kt) | Cache eager `@Volatile` ngay trong constructor (đọc `SharedPreferences` trên luồng khởi tạo). | Cache lazy double-checked `synchronized(cacheLock)` (`Boolean? = null`), chỉ đọc đĩa lần đầu khi cần. | **Tốt hơn rõ rệt**: Tránh đọc disk đồng bộ lúc inject constructor, an toàn đa luồng hơn, giảm 28 dòng diff fork. |
| [RuntimeFormat.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/util/RuntimeFormat.kt) | Thêm `[CUSTOM-HOOK: JVM-Test-Fallback]` chặn `MeasureFormat.getInstance` null trong JVM unit test. | Upstream đã triển khai chính xác logic fallback null-safe gọn hơn (`format?.formatMeasures(...) ?: listOfNotNull(...)`). | **Tương đương 100% và gọn hơn**: Loại bỏ hoàn toàn diff fork trên file này. |
| [HeroCarousel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/HeroCarousel.kt) | Tối ưu nhỏ + guard cơ bản. | PR `#5135` (sửa crash OOB index) + `#5146` (giảm recomposition khi cuộn). | **An toàn và mượt hơn**: Nhận toàn bộ code upstream, chỉ giữ lại guard `NuvioTheme.animationsEnabled` nếu có. |

---

### B. 🟡 Cần QUYẾT ĐỊNH từ bạn (Trade-off kỹ thuật quan trọng)

> [!IMPORTANT]
> **Quyết định 1 — Binary `app/libs/lib-decoder-ffmpeg-release.aar`**
> - **Bản Fork hiện tại (`4,309,988 bytes`)**: Chứa **bộ trộn TTS 5.1 AC-3 realtime & AC-3 encoder native** trong `FfmpegAudioRenderer` (được gọi qua [FfmpegTtsPcmSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/FfmpegTtsPcmSink.kt)).
> - **Bản Upstream mới (`3,828,742 bytes`, PR `#5124`)**: Tắt `armv5te` asm để sửa lỗi crash TrueHD SIGSEGV trên thiết bị 32-bit `armeabi-v7a`, **KHÔNG có** native 5.1 AC-3 TTS mixer.
> - **Đề xuất mặc định (1A)**: **GIỮ BẢN FORK `.aar`** để không làm hỏng tính năng đọc phụ đề TTS trộn 5.1 AC-3. *(Nếu sau này bạn cần vá TrueHD trên máy 32-bit `armeabi-v7a`, ta sẽ build lại bản `.aar` custom với cờ `--disable-armv5te`.)*

> [!IMPORTANT]
> **Quyết định 2 — Màn hình Splash trong `MainActivity.kt`**
> - **Bản Fork hiện tại**: Tối ưu bỏ/rút ngắn splash (`M13-Splash`) để vào Home nhanh nhất có thể (chế độ Fast UI).
> - **Bản Upstream mới (`385f1c2d6`)**: Thêm animation Lottie (`LaunchAnimation.kt` + `compottie-lite:2.2.4`) theo launcher icon.
> - **Đề xuất mặc định (2A — Hybrid)**: **Tích hợp Splash động của Upstream**, NHƯNG **tự động bỏ qua (skip animation)** khi người dùng bật **Fast Mode / Tắt hiệu ứng (`!animationsEnabled`)** — vừa có tính năng đẹp mới của upstream, vừa giữ nguyên tốc độ vào app tức thì cho TV yếu.

> [!NOTE]
> **Quyết định 3 — Version trong `app/build.gradle.kts`**
> - **Fork**: `versionCode = 1085`, `versionName = "1.9.8"` (bạn vừa bump ở commit `11cd593ad`).
> - **Upstream**: `versionCode = 1085`, `versionName = "1.2.0-beta.6"`.
> - **Đề xuất mặc định (3A)**: **Giữ `versionCode = 1085`, `versionName = "1.9.8"`** của fork + giữ `apply(from = file("fork-custom.gradle"))`, đồng thời **nhận đầy đủ** `lib-nuvio-engine-android-0.1.8.aar` và `compottie-lite:2.2.4` từ upstream.

---

### C. 🔵 HYBRID — Nhận cải tiến Upstream + Bảo toàn 100% Tùy chỉnh Fork

| Cụm file | Tính năng Fork BẮT BUỘC giữ nguyên | Cải tiến Upstream được hợp nhất vào |
| :--- | :--- | :--- |
| **Card & Shimmer** (`LightweightCard.kt`, `PlaceholderShimmer.kt`, `ClassicFocusGradientBackdrop.kt`) | Guard `NuvioTheme.animationsEnabled` (tắt scale/shimmer/hiệu ứng khi bật Fast Mode). | PR `#5145`, `#5153`, `#5166`: Giảm allocation, tối ưu vẽ focus ring và nền gradient. |
| **Home Pipeline** (`HomeScreen.kt`, `HomeViewModel*.kt` ×5, `ClassicHomeContent.kt`, `ModernHomeContent.kt`, `ModernHomeHero.kt`) | Leanback/Fast UI hooks, `CustomUiPreferences`, bỏ hiệu ứng nặng khi Fast Mode bật, nút/trạng thái tùy chỉnh, `CatalogDiskStore`. | PR `#5147` (cold-start pipeline), `#5184` (profile isolation), `#5120` (không block startup), `#5089` (library badge), `#5138` (CW premiere), `#5164` & `#5172` (hero backdrop & smoothness). *Các tối ưu trùng lặp của fork nếu upstream đã làm tốt hơn sẽ ưu tiên code upstream.* |
| **Profile & Cache** (`ProfileDataStoreFactory.kt`, `ContinueWatchingEnrichmentCache.kt`) | Đăng ký đầy đủ các custom DataStore theo profile (`custom_tts_settings`, `custom_surround_fork`, `custom_ui_prefs`, `custom_extra_settings`, `search_settings`, `torrserver_addon_config`) và tương thích Cloud Sync (đã tách cài đặt phần cứng khỏi cloud). | PR `#5137` (`NonCancellable` + giữ cache tới khi `job.join()` xong, chống crash multiple active DataStore) + `#5184` (profile isolation cho CW cache). |
| **Repositories** (`AddonRepositoryImpl.kt`, `CatalogRepositoryImpl.kt`, `StreamRepositoryImpl.kt`) | `CatalogDiskStore` (cache catalog nhanh), `TorrServerStreamProvider` (nguồn TorrServer), custom timeout/DNS hooks. | Cải tiến upstream cho catalog discovery (`#5175`), Usenet indexer overrides (`#5030`), Trakt sync/cache (`#5125`, `#5132`). |
| **App Shell** (`MainActivity.kt`, `NuvioApplication.kt`) | `NativeSidebar`, route `LiveTV` & `CustomNavGraph`, `CustomUiPreferences`, ArcDNS / FastImageLoader / LiveTvStorage. | Splash động (bỏ qua khi `!animationsEnabled`), tối ưu khởi động `NuvioApplication`. |
| **Player, Subtitle & AudioSync** (`PlayerScreen.kt`, `PlayerRuntimeControllerObservers.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerMediaSourceFactory.kt`, `NuvioMpvSurfaceView.kt`, `StyledSubtitle.kt`, `SubtitleSelectionOverlay.kt`, `AudioSyncFallback.kt`, `StreamAutoPlaySelector.kt`) | Toàn bộ hệ thống **Offline TTS + 5.1 AC-3 Mixer**, **Surround/IEC passthrough & format resolver**, **Stats HUD**, **Custom Subtitle Fonts**, **AutoPlay custom preferences**. | PR `#5150` (Subtitle Sync Panel), `#5025` (HLS AFR probe), `#5148` (percent resume first frame), `#5052` (DRM audio video-only), `#5142` (fix crash regex exclude), `#5116`/`#5117`/`#5168` (line-height & RTL BiDi), `#5159` (subtitle key repeat), `#5115` (outro fix). |
| **Detail, Library & Search** (`MetaDetailsScreen.kt`, `MetaDetailsViewModel.kt`, `LibraryScreen.kt`, `SearchViewModel.kt`) | `SearchSettingsDataStore` (lọc tìm kiếm tùy chỉnh), Fast UI/ambient hooks trên Detail & Library. | PR `#5198` (giữ query Search khi refocus), `#5167` (skip dying IME), `#5123` (focus Next-Up), `#5200` (fix cast portrait focus steal), `#5089`/`#5107`/`#5125`/`#5162` (Library badge, grid folders, Simkl dropped). |

---

## 3. Kế hoạch thực thi theo 6 Giai đoạn (Ma trận 38 file xung đột)

> **Chiến lược Git**: Tạo merge commit chuẩn `git merge --no-commit --no-ff upstream/dev` trên nhánh `tet1` (không rebase/rewrite lịch sử đã push) để giữ lịch sử rõ ràng và dễ đồng bộ các đợt tiếp theo.

### Phase 1: Khởi tạo Merge, Build & Native Binary (2 file)
- Chạy `git merge --no-commit --no-ff upstream/dev`.
- [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts): Giữ `versionCode = 1085`, `versionName = "1.9.8"`, `apply(from = file("fork-custom.gradle"))`; nhận `lib-nuvio-engine-android-0.1.8.aar` và `compottie-lite:2.2.4`. (Đảm bảo diff budget `<= 10` dòng).
- [app/libs/lib-decoder-ffmpeg-release.aar](file:///f:/MyGithub/NuvioTV-Fast/app/libs/lib-decoder-ffmpeg-release.aar): Áp dụng theo Quyết định 1 (mặc định giữ bản fork `git checkout --ours`).

### Phase 2: Thay thế trực tiếp bằng Upstream tốt hơn & DataStores/Repositories (8 file)
- **Adopt Upstream 100%**:
  1. [BlurTransformation.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/util/BlurTransformation.kt)
  2. [ImagePerformancePreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ImagePerformancePreferences.kt)
  3. [RuntimeFormat.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/util/RuntimeFormat.kt)
- **Hybrid DataStores & Repositories**:
  4. [ProfileDataStoreFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ProfileDataStoreFactory.kt) — nhận `#5137` + `#5184`, giữ đủ 6 custom DataStore feature names.
  5. [ContinueWatchingEnrichmentCache.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ContinueWatchingEnrichmentCache.kt) — nhận `#5184` profile isolation.
  6. [AddonRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/AddonRepositoryImpl.kt)
  7. [CatalogRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/CatalogRepositoryImpl.kt) — giữ `CatalogDiskStore` + nhận upstream catalog discovery.
  8. [StreamRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/StreamRepositoryImpl.kt) — giữ `TorrServerStreamProvider` + nhận Usenet overrides.

### Phase 3: App Shell & Home Performance / Cards (15 file)
- **App Shell**:
  9. [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) — giữ `NativeSidebar`, `LiveTV`, `CustomNavGraph`, `CustomUiPreferences`; tích hợp Splash động theo Quyết định 2 (skip khi `!animationsEnabled`).
  10. [NuvioApplication.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/NuvioApplication.kt) — giữ ArcDNS / FastImageLoader / LiveTvStorage + nhận tối ưu khởi động upstream.
- **Card Primitives**:
  11. [HeroCarousel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/HeroCarousel.kt)
  12. [LightweightCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LightweightCard.kt)
  13. [PlaceholderShimmer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/PlaceholderShimmer.kt)
  14. [ClassicFocusGradientBackdrop.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicFocusGradientBackdrop.kt)
- **Home Screens & ViewModels**:
  15. [HomeScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeScreen.kt)
  16. [ClassicHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt)
  17. [ModernHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeContent.kt)
  18. [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt)
  19. [HomeViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModel.kt)
  20. [HomeViewModelCatalogPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelCatalogPipeline.kt)
  21. [HomeViewModelContinueWatching.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelContinueWatching.kt)
  22. [HomeViewModelMdbListBatchPrefetch.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelMdbListBatchPrefetch.kt)
  23. [HomeViewModelPresentationPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelPresentationPipeline.kt)

### Phase 4: Player, Subtitles & AudioSync (9 file)
  24. [StreamAutoPlaySelector.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/StreamAutoPlaySelector.kt) — nhận `#5142` fix crash Regex + giữ logic auto-play fork.
  25. [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt)
  26. [PlayerMediaSourceFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerMediaSourceFactory.kt) — nhận `#5025` HLS AFR probe + `#5052` DRM audio.
  27. [PlayerRuntimeControllerObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt) — giữ Surround/TTS/Stats HUD + nhận `#5150` subtitle sync & `#5148`.
  28. [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt) — nhận `#5025`, `#5115`, `#5148`.
  29. [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt) — giữ TTS/Stats HUD/Surround overlays + nhận `#5150` SubtitleSyncPanel.
  30. [StyledSubtitle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/StyledSubtitle.kt) — giữ `CustomSubtitleFont` + nhận `#5116`, `#5117`, `#5168`.
  31. [SubtitleSelectionOverlay.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleSelectionOverlay.kt) — giữ TTS/CustomSubtitleFont + nhận `#5150`, `#5159`.
  32. [AudioSyncFallback.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/audiosync/AudioSyncFallback.kt) — nhận `#5150`.

### Phase 5: Detail, Library & Search (4 file)
  33. [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt) — nhận `#5123` (Next-Up focus) & `#5200` (Cast portrait focus).
  34. [MetaDetailsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsViewModel.kt)
  35. [LibraryScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/library/LibraryScreen.kt) — nhận `#5089`, `#5107`, `#5125`, `#5162`.
  36. [SearchViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchViewModel.kt) — giữ `SearchSettingsDataStore` filter + nhận `#5198` (keep query on refocus) & `#5167`.

*(Lưu ý: tổng 2 + 8 + 15 + 9 + 4 = **38/38 file xung đột**, khớp 100% với `git merge-tree`.)*

### Phase 6: Kiểm chứng toàn diện & Đóng gói (Verification Gate)
1. **Biên dịch đa flavor**:
   - `./gradlew :app:compilePlaystoreDebugKotlin` (đảm bảo không vỡ flavor Playstore không có native/torrent).
   - `./gradlew :app:assembleFullDebug` (chỉ build `FullDebug`; KHÔNG build `FullRelease`).
2. **Unit Tests (không bỏ sót test tùy chỉnh + test upstream mới)**:
   - `./gradlew :app:testFullDebugUnitTest` — đặc biệt kiểm tra `CustomCloudSyncBridgeTest`, `ProfileSettingsPluginSyncTest`, `CustomDataStoresMigrationTest`, `SearchViewModelTest`, và các test mới của upstream (Home profile isolation, Trakt sync, Subtitle sync, AutoPlay regex).
3. **Kiểm tra Diff Budget**:
   - `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` (kiểm tra `app/build.gradle.kts <= 10`, `PlayerSettingsDataStore.kt <= 40`, `ModernHomeRows*.kt = 0`, `proguard-rules.pro = 0`).
4. **Kiểm tra Cloud Sync & Non-Hardware Settings**:
   - Xác nhận toàn bộ cài đặt tùy chỉnh (trừ nhóm phần cứng Surround/IEC, GPU offscreen, TTS 5.1/downmix) vẫn đồng bộ bình thường qua `ProfileSettingsSyncService` & `CustomCloudSyncBridge`.
5. **Smoke Test thực tế trên ADB (MuMu `127.0.0.1:16416`)**:
   - Cài `FullDebug` APK, mở app, kiểm tra: Splash (bật/tắt Fast Mode), chuyển tab thanh điều hướng (Home / Search / Library / Live TV / Settings), cuộn toàn bộ các mục trong Settings (bao gồm Playback/TorrServer không văng app), mở Detail + Player + Subtitle Sync Panel + TTS overlay.
   - Đảm bảo **KHÔNG** stage/commit file `log.txt`.

---

## 4. Cảnh báo rủi ro & Biện pháp phòng ngừa

> [!WARNING]
> 1. **Signature thay đổi trong `HomeViewModel` / `PlayerRuntimeController` / `SearchViewModel`**: Các file tùy chỉnh không xung đột (ví dụ `PlayerRuntimeControllerCustomEvents.kt`, `PlayerScreenCustomOverlays.kt`, `SettingsScreenCustomHooks`) có thể gọi constructor/hàm của file upstream vừa đổi chữ ký. Cần chạy `:app:compileFullDebugKotlin` và `:app:compilePlaystoreDebugKotlin` ngay sau khi giải quyết xung đột để bắt lỗi biên dịch ẩn.
> 2. **Ràng buộc `ProfileDataStoreFactory`**: Phải giữ đủ 6 feature names tùy chỉnh và kiểm tra lại cơ chế `clearProfile()` mới (`#5137`) không làm rò rỉ hoặc lỗi khi chuyển Profile.
> 3. **Dọn file rác `.aar` cũ**: Sau khi nhận `lib-nuvio-engine-android-0.1.8.aar`, xác nhận `lib-nuvio-engine-android-0.1.7.aar` đã được git xóa sạch để không bị trùng class khi dexing.
