# Kế Hoạch Chiến Lược: Đồng Bộ `dev` → `tet2` (08-12-2026 → 21-12-2026)

> **Mã nhiệm vụ**: `SYNC1221`
> **Nhánh hiện tại (đích)**: `tet2` (`25b3be4d4` — `chore: remove empty file`)
> **Nhánh nguồn**: `upstream/dev` == `origin/dev` (`7a344a8fb` — `2026-12-20`, `bump version` `1.2.0-beta.9`)
> **Điểm gốc chung (`merge-base`)**: `638f24ad0` (`2026-12-08`, trùng khớp lần đồng bộ `1082705fe`)
> **Quy mô khảo sát thực tế (`git merge-tree` mô phỏng không ghi đĩa)**:
> - **453 commits** (**125 first-parent PRs/commits**) mới trên `dev` chạm **511 tệp**
> - **683 tệp** tùy chỉnh trên `tet2` so với điểm gốc `638f24ad0`
> - **149 tệp giao cắt** giữa 2 nhánh: **71 tệp `CONFLICT`** (`67` xung đột nội dung, `1` xung đột nhị phân `.aar`, `3` xung đột `modify/delete`) và **78 tệp `Auto-merge`** cần kiểm toán ngữ nghĩa.

---

> [!CAUTION]
> **Rủi ro mất tính năng độc quyền `tet2` nếu xử lý máy móc**:
> 1. **`app/libs/lib-decoder-ffmpeg-release.aar` (Xung đột nhị phân)**: Bản `tet2` chứa lõi native **TTS 5.1 AC-3 Realtime Mixer** (`ffmpeg_jni.cc`, `FfmpegAudioDecoder`, `FfmpegAudioRenderer`). Bản `dev` (PR `#5124`) chỉ thêm 1 cờ `--disable-armv5te` trong `build_ffmpeg.sh` để vá SIGSEGV TrueHD trên `armeabi-v7a`. **TUYỆT ĐỐI KHÔNG** lấy đè file `.aar` của `dev` — phải giữ `.aar` của `tet2`, hợp nhất dòng `--disable-armv5te` vào `build_ffmpeg.sh`, và rebuild lại `.aar` local (Docker + NDK) để có đồng thời cả hai.
> 2. **Kiến trúc Leanback Native & Hệ sinh thái `tet2`**: Nhánh `dev` vừa đổ bộ loạt PR tối ưu Compose lớn (`#5145`, `#5146`, `#5147`, `#5300`, `#5337`, `#5343`, `#5363`). Khi giải quyết xung đột Home/Detail/Components, **bắt buộc bảo toàn** kiến trúc `LeanbackNativeRow`/`LeanbackNativeGrid`, `NativeSidebarView`, `PictureDiet`/`ArtworkMemoryCache`, `Live TV`, `TorrServer`, `TTS + 5.1 AC-3 Mix`, `AudioPassthroughPolicy`/`SurroundFormatResolver`, `BufferSizing`, `NextEpisodeAutoPlaySelector`, `NuvioTheme.animationsEnabled`, và nhãn menu `"Cài đặt Player"`.

> [!IMPORTANT]
> **Nguyên tắc "Báo cáo chi tiết mọi điểm thay thế hoặc sửa đổi"**:
> - Mọi tùy chỉnh người dùng đã thêm trên `tet2` được **giữ nguyên mặc định**.
> - Chỉ thay thế hoặc điều chỉnh tùy chỉnh cũ bằng code mới của `dev` khi code mới chứng minh **công dụng/hiệu năng/độ ổn định vượt trội hơn** (liệt kê sẵn ở Mục 3 bên dưới).
> - Sau khi hoàn tất thực thi và pass build/test, Agent phải xuất **Báo cáo Đối chiếu Chi tiết** ghi rõ từng tệp/tính năng: *Giữ nguyên `tet2`*, *Hòa trộn Hybrid*, hay *Thay thế bằng `dev` (kèm lý do kỹ thuật)*.

> [!WARNING]
> **Cạm bẫy xung đột ngữ nghĩa ẩn trong 78 tệp Auto-merge**:
> Dù `git` tự gộp sạch 78 tệp giao cắt (như `PlayerSettingsDataStore.kt`, `NuvioNavHost.kt`, `Screen.kt`, `FrameRateUtils.kt`, `PlayerUiState.kt`, `PlayerViewModel.kt`, `SettingsScreen.kt`, `TrackingSettingsScreen.kt`, `DetailSeasonSelectionTest.kt`, `values*/strings.xml`), thay đổi chữ ký hàm, constructor DI, hoặc luồng focus/playback có thể gây lỗi biên dịch hoặc hồi quy ngầm. Mọi tệp trong danh sách ưu tiên đều phải được kiểm toán thủ công ở Phase 7.

---

## 1. Mục Tiêu Rõ Ràng (Clear Goals)

1. **Hợp nhất đầy đủ 100% commit mới nhất** từ `upstream/dev` (`638f24ad0..7a344a8fb`, ngày 08-12-2026 → 20-12-2026) sang nhánh `tet2` bằng một merge commit sạch (`--no-ff`) kèm nhánh backup an toàn trước khi thao tác.
2. **Giải quyết chính xác toàn bộ 71 tệp `CONFLICT`** theo phân nhóm phụ thuộc từ lõi (Build/Core/Data) → Giao diện (Components/Home/Detail/Secondary) → Trình phát (Player/Subtitles/AutoSync) → Tài nguyên (`strings.xml`).
3. **Bảo toàn tuyệt đối các tùy chỉnh đã có của `tet2`** và chỉ thay thế/cải tiến có kiểm soát ở những chỗ code mới của `dev` thực sự ưu việt hơn.
4. **Kiểm toán 78 tệp auto-merge**, vá toàn bộ lỗi biên dịch / test fail / hồi quy ngữ nghĩa, xác minh biên dịch thành công đa biến thể (`FullDebug`, `PlaystoreDebug`, Native Libs) và chạy bộ Unit Test.
5. **Bàn giao Báo cáo Chi tiết** đối chiếu từng nhóm PR mới, từng xung đột đã xử lý và mọi điểm thay thế/cải tiến.

---

## 2. Bản Đồ Các Thay Đổi Lớn Từ `dev` (08-12 → 20-12-2026)

| Miền | PR / Commit tiêu biểu | Nội dung chính |
| :--- | :--- | :--- |
| **Home / Detail / Launch Perf** | `#5145`, `#5146`, `#5147`, `#5153`, `#5164`, `#5166`, `#5172`, `#5294`, `#5300`, `#5337`, `#5343`, `#5363`, `385f1c2d6`, `#5278`, `#5139` | Tối ưu `LightweightCard`, cold-start `HomeViewModel` pipeline, giảm recomposition Details, mở trực tiếp hàng tập khi quay về từ Player, Splash Screen Lottie + fallback GPU cũ, `BlurTransformation` nhẹ hơn, regen Baseline Profile (`#5262`, `#5352`). |
| **Trakt & MDBList & Library** | `#5132`, `#5125`, `#5144`, `#5089`, `#5162`, `#5307`, `#5175`, `#5265`, `#5271`, `#5287`, `#5329`, `#5353`, `5192f2433` | **Trakt Snapshot Sync Engine** mới (thay thế hoàn toàn `TraktProgressService.kt`), disk cache Trakt Library, Home Library Marker (`#5089`), sửa race badge đã xem series (`#5307`), MDBList scrobble v2 + ngưỡng hoàn tất + xử lý nền, Catalogs trong Content Discovery (`#5175`). |
| **Player / Subtitles / AutoSync / Libass** | `#5108`, `#5114`, `#5302`, `#5348`, `#5150`, `#5201`, `#5222`, `#5345`, `#5117`, `#5168`, `#5346`, `#5116`, `#5025`, `#5052`, `#5148`, `#5141`, `#5159`, `#5119`, `#5124` | `nuvio-libass` v0.0.17 + sửa external ASS + giữ libass sau post-play; **Subtitle Sync Side Panel** (`#5150`); nâng cấp lớn **Progressive Embedded Subtitle Sync** (`#5222`), **Audio Sync Speech Alignment** (`#5201`), **Cross-Language Cuts** (`#5345`); sửa toàn diện RTL/BiDi/Arabic; AFR HLS probe (`#5025`); sửa DRM audio video-only (`#5052`); PGS passthrough; RedirectPinningDataSource; vá FFmpeg TrueHD ARMv7 (`#5124`). |
| **Usenet / Torrent / Engine / DataStore** | `f9314f664`, `bf0a516a9`, `#5030`, `#5073`, `#5284`, `#5137`, `#5142`, `#5184`, `#5338` | Nâng `lib-nuvio-engine-android` `0.1.7 → 0.1.9`; Usenet indexer overrides + HUD memory; **vá crash multiple-active DataStore khi xóa profile** (`#5137`); cách ly profile Home (`#5184`); vá crash regex exclude AutoPlay (`#5142`); dọn plugin scraper mồ côi (`#5338`). |
| **UX / Focus / RTL / i18n** | `#5123`, `#5135`, `#5138`, `#5167`, `#5198`, `#5200`, `#5217`, `#5221`, `#5285`, `#5293`, `#5306`, `#5319`, `#5320`, `#5321`, `#5326`, `#5330`, `#5331`, `#5334` + ~20 PR i18n | Hoàn thiện RTL (alignment, visual mirroring, slide direction, mic button); sửa focus Sidebar/Home/Library/Cast/Search/CW reorder sau autoplay; CW premiere descriptions; CCWGTV IME fix; cập nhật đa ngôn ngữ (FR, ES, ES-419, PT-BR, JA, IT, NL, AR, PL, DE, EL, SR). |

---

## 3. Ma Trận Quyết Định Chiến Lược (Giữ `tet2` vs Hybrid vs Thay Thế Bằng `dev`)

| Nhóm / Tệp | Chiến lược đề xuất | Phân tích kỹ thuật & Lý do |
| :--- | :--- | :--- |
| **`TraktProgressService.kt`** | **Thay thế hoàn toàn bằng `dev` (Xóa file cũ)** | `dev` (PR `#5132`) thay thế toàn bộ 2.961 dòng cũ bằng **Trakt Snapshot Sync Engine** (`com.nuvio.tv.data.trakt.*`) ổn định, có receipt chống race và disk cache. `tet2` chỉ từng xóa 2 dòng import thừa trong file này. |
| **`ImagePerformancePreferences.kt`** | **Thay thế hoàn toàn bằng `dev`** | `tet2` cache `@Volatile` bằng cách đọc disk ngay trong constructor DI. Bản `dev` dùng **lazy `@Volatile` + `synchronized(cacheLock)`** — vừa không chặn luồng khởi động lạnh, vừa đảm bảo nguyên tử khi đọc/ghi. **Tốt hơn rõ rệt.** |
| **`BlurTransformation.kt`** | **Thay thế hoàn toàn bằng `dev`** | `tet2` tự thêm downscale cứng 2x/4x. Bản `dev` (PR `#5139`) hỗ trợ tham số `downscale` linh hoạt, tách `StackBlur` dùng chung, `cacheKey` v2 và gọi `scaled.recycle()` giải phóng RAM sạch hơn. **Tốt hơn rõ rệt.** |
| **`ProfileDataStoreFactory.kt`** | **Hòa trộn (Hybrid)** | Nhận toàn bộ fix crash multiple-active DataStore khi `clearProfile` (`#5137`) + trì hoãn khởi tạo (`6c1b2c35a`); giữ tính tương thích với toàn bộ DataStore custom của `tet2` (`SearchSettingsDataStore`, `LiveTvStorage`, v.v.) và rà soát `Mutex` của `tet2` xem có dư thừa hay cần giữ bổ trợ. |
| **`AutoSyncPreferences.kt`, `AutomaticSubtitleSync.kt`, `AudioSyncFallback.kt`, `PlayerRuntimeControllerAutomaticSubtitleSync.kt`** | **Hòa trộn (Hybrid)** | Nhận trọn bộ nâng cấp thuật toán đồng bộ phụ đề mới của `dev` (`#5201`, `#5222`, `#5345`), **nhưng giữ nguyên tùy chỉnh `tet2` trong `AudioSyncFallback.kt`** về việc trì hoãn load ONNX/Sherpa recognizer đến tận lúc `takeOver()` để không tốn RAM/CPU TV lúc mở phim. |
| **`ModernSidebarBlurPanel.kt` & `ContentCard.kt`** | **Giữ nguyên việc xóa của `tet2`** | `tet2` đã thay bằng `NativeSidebarView.kt` / `LegacySidebarBlurSnapshot.kt` và `LeanbackNativeRow` / `LightweightCard`. Chỉ đối chiếu diff nhỏ của `dev` để port các fix RTL / LibraryMarker sang component tương ứng của `tet2`, đảm bảo 0 lỗi compile ở các test/caller mới. |
| **Nhóm Home / Detail / Leanback (`ModernHome*`, `ClassicHome*`, `CatalogRowSection`, `ContinueWatchingSection`, `MetaDetailsScreen`, `EpisodesSection`, `CastSection`, ...)** | **Hòa trộn (Hybrid — Ưu tiên kiến trúc Leanback `tet2`)** | Giữ 100% khung `LeanbackNativeRow` / `LeanbackNativeGrid`, `PictureDiet` / `HomePosterLoading`, `NuvioTheme.animationsEnabled`, và hệ thống khóa focus tập phim `hasPendingEpisodeFocusLock` của `tet2`. Ghép vào: `LibraryMarker` (`#5089`), `SeriesWatchedBadgeSync` (`#5307`), CW premiere descriptions (`#5138`), CW focus reorder (`#5293`), Details direct episode entry (`#5343`/`#5363`), RTL alignment/mirroring, và `HomeViewModel` cold-start batching (`#5147`/`#5300`). |
| **Nhóm Player (`PlayerRuntimeController*`, `PlayerScreen`, `PlayerMediaSourceFactory`, `PlayerSidecarSubtitles`, `StyledSubtitle`, `SubtitleSelectionOverlay`, `NuvioMpvSurfaceView`)** | **Hòa trộn (Hybrid — Bảo toàn 100% TTS/AC-3/LiveTV/Surround/Buffer)** | Giữ trọn vẹn TTS + TTS 5.1 AC-3 Mix + `FfmpegTtsPcmSink`, `AudioPassthroughPolicy`, `SurroundFormatResolver`, `LiveTvPlaybackController`, `BitrateAwareLoadControl` / `BufferSizing`, `NextEpisodeAutoPlaySelector`, `TorrServer`, Thumbnail Lanes. Tích hợp mới từ `dev`: `SubtitleSyncSidePanel` (`#5150`), libass v0.0.17 + external ASS (`#5302`) + postplay overlay (`#5348`), RTL/Arabic BiDi, AFR HLS probe (`#5025`), DRM audio (`#5052`), percent-resume (`#5148`), `RedirectPinningDataSource`. |
| **`app/build.gradle.kts` & `app/libs/lib-decoder-ffmpeg-release.aar`** | **Hòa trộn có bảo vệ** | Giữ `applicationId = "com.nuvio.tv.fast"`, `versionCode`/`versionName` của `tet2`, cấu hình `officialSupabase*`, và giữ nguyên `.aar` FFmpeg TTS 5.1 của `tet2`. Hợp nhất từ `dev`: `com.airbnb.android:lottie:6.7.1`, `lib-nuvio-engine-android-0.1.9.aar`, và dòng `--disable-armv5te` trong `ffmpeg-decoder-downmix/src/main/jni/build_ffmpeg.sh`. |
| **`values/strings.xml`, `values-vi/strings.xml`, `values-b+sr+Latn/strings.xml`** | **Hòa trộn đầy đủ** | Nhận toàn bộ key mới từ `dev` (Subtitle Sync Panel, Splash/LibraryMarker/ContentDiscovery/Usenet/MDBList/RTL), giữ 100% key custom của `tet2` (TTS, TTS 5.1 AC-3, Live TV, TorrServer, `"Cài đặt Player"`), và bổ sung bản dịch tiếng Việt cho các key mới trong `values-vi/strings.xml`. |

---

## 4. Sơ Đồ Chuỗi Phụ Thuộc (Dependency Chain)

```mermaid
flowchart TD
    P0["Phase 0: Backup tet2 & Merge --no-commit"] --> P1["Phase 1: Build, Native AAR, Core & Entry (7 files)"]
    P1 --> P2["Phase 2: DataStore, Cache, Repos & Trakt Engine (10 files)"]
    P2 --> P3["Phase 3: Shared UI Components & Cards (6 files)"]
    P2 --> P4["Phase 4: Home Screen & ViewModel Pipelines (12 files)"]
    P3 --> P4
    P3 --> P5["Phase 5: Detail Screen & Secondary Screens (17 files)"]
    P4 --> P5
    P2 --> P6["Phase 6: Player, Subtitles, Libass & AutoSync (16 files)"]
    P5 --> P7["Phase 7: Localization XML (3 files) & Audit 78 Auto-Merge Files"]
    P6 --> P7
    P7 --> P8["Phase 8: Unit Tests, Multi-Variant Build & Báo Cáo Chi Tiết"]
```

---

## 5. Phân Rã Chi Tiết Theo Giai Đoạn (71 Tệp CONFLICT + 78 Tệp Auto-Merge)

### Phase 0: Sao Lưu An Toàn & Khởi Tạo Phiên Merge
- **Mục tiêu**: Đảm bảo có điểm khôi phục tức thì nếu cần rollback.
- **Hành động**:
  1. Xác nhận `git status --short` sạch.
  2. Tạo nhánh sao lưu `tet2-backup-pre-merge-20261221` tại `25b3be4d4`.
  3. Khởi chạy `git merge --no-commit --no-ff upstream/dev` (`7a344a8fb`).
  4. Đối chiếu danh sách `git diff --name-only --diff-filter=U` khớp chính xác **71 tệp**.

### Phase 1: Build, Native AAR, App Entry & Core (7 tệp)
1. [app/build.gradle.kts](file:///f:/MyGithub/NuvioTV-Fast/app/build.gradle.kts) — Giữ `com.nuvio.tv.fast`, version/signing/Supabase/deps của `tet2`; thêm `lottie:6.7.1` và `lib-nuvio-engine-android-0.1.9.aar` (xóa tham chiếu `0.1.7`).
2. [app/libs/lib-decoder-ffmpeg-release.aar](file:///f:/MyGithub/NuvioTV-Fast/app/libs/lib-decoder-ffmpeg-release.aar) — Giữ bản `ours` (`tet2` TTS 5.1 AC-3 Mix); kiểm tra `ffmpeg-decoder-downmix/src/main/jni/build_ffmpeg.sh` đã nhận `--disable-armv5te`.
3. [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) — Giữ `NativeSidebarView`, `LiveTv`, `TorrServer`, `StartupTab`, Updater; tích hợp Splash/LaunchAnimation (có tôn trọng `animationsEnabled`), RTL layout/slide direction (`#5320`/`#5321`), CCWGTV IME fix (`#5167`), launch surface memory (`#5294`).
4. [NuvioApplication.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/NuvioApplication.kt) — Giữ Coil `PictureDiet` / `ArtworkMemoryCache` / `ImageDiskCacheSize` / `SavedCopyOnErrorFetcher` / `ArcDns` / `LiveTv`; tích hợp `ImageInvalidationBus` & tối ưu cold-start mới của `dev`.
5. `ModernSidebarBlurPanel.kt` *(modify/delete)* — Giữ xóa (`git rm`), kiểm tra 17 dòng diff của `dev` để port fix RTL/blur sang `NativeSidebarView.kt` / `LegacySidebarBlurSnapshot.kt` nếu áp dụng.
6. [BlurTransformation.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/util/BlurTransformation.kt) — **Thay thế bằng bản `dev` (`#5139`)** và xác minh mọi caller trên `tet2` tương thích tham số mặc định.
7. [StreamAutoPlaySelector.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/StreamAutoPlaySelector.kt) — Giữ `internal` visibility & `filterCandidateStreams` / `NextEpisodeAutoPlaySelector` của `tet2`; tích hợp vá crash regex exclude (`#5142`).

### Phase 2: DataStore, Cache, Repositories & Trakt Sync Engine (10 tệp)
8. [ImagePerformancePreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ImagePerformancePreferences.kt) — **Thay thế bằng bản `dev`** (lazy `@Volatile` + `synchronized(cacheLock)`).
9. [ProfileDataStoreFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ProfileDataStoreFactory.kt) — Hòa trộn fix `#5137` + cold-start lazy setup với các guard/custom store của `tet2`.
10. [ContinueWatchingEnrichmentCache.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ContinueWatchingEnrichmentCache.kt) — Hòa trộn cache nâng cấp của `dev` (`#5147`/`#5300`) với các trường/TTL tối ưu của `tet2`.
11. [LibraryPreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/LibraryPreferences.kt) — Hòa trộn tùy chọn Library Marker / Simkl dropped (`#5089`, `#5162`) với custom prefs của `tet2`.
12. `TraktProgressService.kt` *(modify/delete)* — **Chấp nhận xóa theo `dev`** (`git rm`), sử dụng hoàn toàn **Trakt Snapshot Sync Engine** mới (`#5132`); rà soát đảm bảo 0 file custom nào của `tet2` còn import class cũ.
13. [AddonRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/AddonRepositoryImpl.kt) — Giữ tối ưu network/fallback của `tet2`, tích hợp vá addon manifest & isolation từ `dev`.
14. [CatalogRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/CatalogRepositoryImpl.kt) — Giữ `CatalogDiskStore` / `OpenFilesGuard` của `tet2`, tích hợp cold-start & prefetch pipeline (`#5147`, `#5306`).
15. [StreamRepositoryImpl.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/repository/StreamRepositoryImpl.kt) — Giữ `TorrServerStreamProvider` / `DirectDebridStreamFilter` / `StreamSearchSessionCache` của `tet2`, tích hợp vá orphaned plugin scrapers (`#5338`) & isolation từ `dev`.
16. [CatalogDescriptorExtensions.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/domain/model/CatalogDescriptorExtensions.kt) — Hòa trộn helper `tet2` và logic required-extra home visibility (`#5306`).
17. [AddonManifestPlaceholderTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/data/repository/AddonManifestPlaceholderTest.kt) — Gộp đầy đủ test case của cả 2 nhánh.

### Phase 3: Shared UI Components & Cards (6 tệp)
18. `ContentCard.kt` *(modify/delete)* — Giữ xóa (`git rm`); đối chiếu diff `dev` (LibraryMarker, RTL alignment) để port sang `GridContentCard.kt` / `LightweightCard.kt` / `LeanbackUniversalAdapter.kt`, đảm bảo mọi file khác không tham chiếu `ContentCard`.
19. [LightweightCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/LightweightCard.kt) — Hòa trộn bản tối ưu thẻ mới của `dev` (`#5145`, `#5166`, `#5300`, `LibraryMarker`, RTL) với `PosterBorderStyle`, `HomePosterLoading`, `NuvioTheme.animationsEnabled` của `tet2`.
20. [PlaceholderShimmer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/PlaceholderShimmer.kt) — Giữ công tắc tắt shimmer khi `animationsEnabled == false` của `tet2`, nhận tối ưu draw/allocation từ `dev`.
21. [CatalogRowSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/CatalogRowSection.kt) — Giữ `LeanbackNativeRow`, truyền bổ sung dữ liệu `LibraryMarker` / watched badge / RTL từ `dev`.
22. [ContinueWatchingSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/ContinueWatchingSection.kt) — Giữ `LeanbackNativeRow`, tích hợp CW premiere descriptions (`#5138`) và fix reorder focus sau autoplay (`#5293`).
23. [HeroCarousel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/HeroCarousel.kt) — Giữ `HomePosterLoading` & `animationsEnabled` của `tet2`, nhận vá index OOB (`#5135`) & RTL mirroring (`#5321`).

### Phase 4: Home Screen & HomeViewModel Pipelines (12 tệp)
- **Tầng ViewModel / Pipeline (5 tệp)**:
  24. [HomeViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModel.kt)
  25. [HomeViewModelCatalogPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelCatalogPipeline.kt)
  26. [HomeViewModelContinueWatching.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelContinueWatching.kt)
  27. [HomeViewModelMdbListBatchPrefetch.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelMdbListBatchPrefetch.kt)
  28. [HomeViewModelPresentationPipeline.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelPresentationPipeline.kt)
  - *Chiến lược*: Tích hợp cold-start pipeline (`#5147`), `HomeCatalogPrefetcher`, profile isolation (`#5184`), watched series holder (`#5185`, `#5307`), home startup library block fix (`#5120`), `LibraryMarker` (`#5089`), required-extra visibility (`#5306`); bảo toàn `TtffTrace`, `CatalogDiskStore`, `PictureDiet` prefetch của `tet2`.
- **Tầng UI Home (7 tệp)**:
  29. [HomeScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/HomeScreen.kt)
  30. [ClassicFocusGradientBackdrop.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicFocusGradientBackdrop.kt)
  31. [ClassicHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt)
  32. [ModernHomeContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeContent.kt)
  33. [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt)
  34. [ModernHomeRows.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt)
  35. [ModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRowsList.kt)
  - *Chiến lược*: Giữ 100% **Leanback Native Rows** (`tet2`), `NuvioTheme.animationsEnabled`, `NativeSidebarView` focus bridge; tích hợp fix stale backdrop capture (`#5164`), modern collection row backdrop (`#5334`), home focus after sidebar (`#5331`), trailer hero slide pop (`#5217`), RTL title/mirroring (`#5319`/`#5321`).

### Phase 5: Detail Screen & Các Màn Hình Phụ (17 tệp)
- **Nhóm Detail Screen (8 tệp)**:
  36. [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt)
  37. [MetaDetailsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsViewModel.kt)
  38. [HeroSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt)
  39. [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt)
  40. [CastSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CastSection.kt)
  41. [CollectionSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/CollectionSection.kt)
  42. [MoreLikeThisSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MoreLikeThisSection.kt)
  43. [TrailerSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/TrailerSection.kt)
  - *Chiến lược*: Giữ toàn bộ `LeanbackNativeRow`, hệ thống khóa focus tập phim (`hasPendingEpisodeFocusLock`, `shouldBlockSecondarySectionRestore`, `onPeopleNavigateUp`, `dpadVerticalFastScroll`), và `TorrServer` / `TorrentFilePickerDialog`; tích hợp tối ưu mở Detail & giảm recomposition (`#5337`, `#5343`), mở trực tiếp hàng tập khi quay về từ Player/Calendar (`#5363`), `SeriesWatchedBadgeSync` (`#5307`), focus next-up (`#5123`), sidebar slide to details (`#5221`).
- **Nhóm Màn Hình Phụ (9 tệp)**:
  44. [CatalogSeeAllScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/CatalogSeeAllScreen.kt)
  45. [AddonManagerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/addon/AddonManagerScreen.kt)
  46. [CastDetailScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/cast/CastDetailScreen.kt)
  47. [LibraryScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/library/LibraryScreen.kt)
  48. [DiscoverScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/DiscoverScreen.kt)
  49. [SearchDiscoverSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchDiscoverSection.kt)
  50. [SearchScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchScreen.kt)
  51. [ContentDiscoverySettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/ContentDiscoverySettingsContent.kt)
  52. [ProfileSettingsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/ProfileSettingsViewModel.kt)
  - *Chiến lược*: Giữ `LeanbackNativeGrid`, `SearchSettingsDataStore`, tùy chỉnh UI `tet2`; tích hợp `Catalogs in Content Discovery` (`#5175`), `LibraryListDialogs` focus (`#5330`), `CastDetail` portrait focus fix (`#5200`), `Search` keep query / recent submit / mic align (`#5198`, `#5285`, `#5326`), `GridFocusRestorer`, và fix profile clear (`#5137`).

### Phase 6: Player, Subtitles, Libass, AutoSync & AudioSync (16 tệp)
- **Tầng Controller & Playback (8 tệp)**:
  53. [PlayerRuntimeController.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt)
  54. [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt)
  55. [PlayerRuntimeControllerObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt)
  56. [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt)
  57. [PlayerRuntimeControllerStreams.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerStreams.kt)
  58. [PlayerRuntimeControllerTrackSelection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTrackSelection.kt)
  59. [PlayerMediaSourceFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerMediaSourceFactory.kt)
  60. [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt)
  - *Chiến lược*: Bảo toàn **100%** các đường dẫn `tet2`: TTS + TTS 5.1 AC-3 Mix + `FfmpegTtsPcmSink` + `TtsAudioStereoPolicy` + `PlaybackSpeedAwareAudioSink`, `SurroundFormatResolver`, `AudioPassthroughPolicy`, `LiveTvPlaybackController`, `BitrateAwareLoadControl` / `BufferSizing`, `NextEpisodeAutoPlaySelector`, `TorrServer`, Thumbnail Lanes; tích hợp `SubtitleSyncSidePanel` (`#5150`), libass post-play restore (`#5348`), percent-resume first-frame (`#5148`), DRM audio video-only (`#5052`), AFR HLS probe (`#5025`), `PgsPassthroughSubtitleParserFactory`, `RedirectPinningDataSource`, outro-after-file-end (`#5115`).
- **Tầng UI Player & Subtitles (4 tệp)**:
  61. [PlayerScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerScreen.kt)
  62. [PlayerSidecarSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSidecarSubtitles.kt)
  63. [StyledSubtitle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/StyledSubtitle.kt)
  64. [SubtitleSelectionOverlay.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleSelectionOverlay.kt)
  - *Chiến lược*: Giữ `SubtitleTtsOverlay` & các nút/lối tắt TTS, Live TV overlay, `AudioSync`/Delay; ghép `SubtitleSyncSidePanel` (`#5150`), external ASS libass fixes (`#5302`), styled subtitle line-height (`#5116`), RTL/BiDi/Arabic fixes (`#5117`, `#5168`, `#5346`), subtitle key repeat fix (`#5159`).
- **Tầng AutoSync & AudioSync (4 tệp)**:
  65. [PlayerRuntimeControllerAutomaticSubtitleSync.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerAutomaticSubtitleSync.kt)
  66. [AutoSyncPreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncPreferences.kt)
  67. [AutomaticSubtitleSync.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutomaticSubtitleSync.kt)
  68. [AudioSyncFallback.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/audiosync/AudioSyncFallback.kt)
  - *Chiến lược*: Nhận toàn bộ nâng cấp thuật toán của `dev` (`#5201`, `#5222`, `#5228`, `#5345`), giữ nguyên điểm trì hoãn `prepareRecognizer()` sang `takeOver()` trong `AudioSyncFallback.kt` để bảo vệ RAM Android TV.

### Phase 7: Tài Nguyên Đa Ngôn Ngữ (3 tệp) & Kiểm Toán 78 Tệp Auto-Merge
- **3 tệp `strings.xml` xung đột**:
  69. [values/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml)
  70. [values-vi/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)
  71. [values-b+sr+Latn/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-b+sr+Latn/strings.xml)
  - *Hành động*: Gộp sạch 0 trùng key, giữ nguyên toàn bộ chuỗi custom `tet2` (bao gồm `"Cài đặt Player"`, TTS, Live TV, TorrServer), bổ sung bản dịch tiếng Việt tự nhiên cho các key mới từ `dev`.
- **Kiểm toán ngữ nghĩa 78 tệp Auto-merge trọng yếu**:
  - **Nhóm Navigation & Settings**: `NuvioNavHost.kt`, `Screen.kt`, `SettingsScreen.kt`, `LayoutSettingsViewModel.kt`, `NetworkSettingsScreen.kt`, `TrackingSettingsScreen.kt`, `TrackingSettingsViewModel.kt`, `TrackingProviderDialogs.kt`, `SettingsDesignSystem.kt`.
  - **Nhóm Player & Audio**: `PlayerSettingsDataStore.kt`, `FrameRateUtils.kt`, `PlayerUiState.kt`, `PlayerViewModel.kt`, `PlayerPlaybackNetworking.kt`, `PlayerRuntimeControllerErrorRecovery.kt`, `PlayerRuntimeControllerLifecycle.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerStyledSubtitles.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`, `PlayerRuntimeControllerTracks.kt`, `PauseOverlay.kt`, `SkipIntroButton.kt`, `EpisodesSidePanel.kt`, `AutoSyncExtractorsFactory.kt`, `AutoSyncSidecarBridge.kt`.
  - **Nhóm Core/Sync/Tests**: `AndroidManifest.xml`, `StartupSyncService.kt`, `AndroidTvChannelSyncService.kt`, `LayoutPreferenceDataStore.kt`, `LibraryRepositoryImpl.kt`, `WatchProgressRepositoryImpl.kt`, `GridContentCard.kt`, `GridHomeContent.kt`, `StreamScreen.kt`, `StreamScreenViewModel.kt`, `SearchViewModel.kt`, `DetailSeasonSelectionTest.kt`, `StreamAutoPlaySelectorTest.kt`, `StreamRepositoryPluginIsolationTest.kt`.

### Phase 8: Kiểm Chứng Toàn Diện, Hoàn Tất Merge & Báo Cáo Chi Tiết
- Chạy xác minh tĩnh, unit tests, biên dịch đa biến thể, (tùy chọn) rebuild FFmpeg AAR với `--disable-armv5te`, tạo merge commit sạch và bàn giao **Báo cáo Chi tiết Đối chiếu** cho người dùng.

---

## 6. Ba Điểm Xác Nhận Nhanh Trước Khi Thực Thi (Khuyến Nghị Mặc Định)

> [!TIP]
> Nếu người dùng đồng ý với cả 3 khuyến nghị mặc định dưới đây, chỉ cần phản hồi **"Triển khai"** hoặc chạy `/orchestrate` để bắt đầu ngay:

1. **Splash Screen Lottie mới của `dev` (`385f1c2d6`, `#5278`, `#5294`)**:
   - *Khuyến nghị*: **Tích hợp** kèm hỗ trợ bỏ qua/rút gọn nếu tắt animation (`NuvioTheme.animationsEnabled == false`), để nhận đầy đủ fix bộ nhớ bề mặt khởi động (`#5294`) và GPU cũ (`#5278`).
2. **Bản vá FFmpeg ARMv7 TrueHD (`#5124` — `--disable-armv5te`) trong `lib-decoder-ffmpeg-release.aar`**:
   - *Khuyến nghị*: Trong lúc merge **giữ nguyên `.aar` TTS 5.1 AC-3 của `tet2`** + nhận dòng `--disable-armv5te` vào `build_ffmpeg.sh`; sau khi pass build toàn dự án, nếu Docker đang sẵn sàng sẽ chạy rebuild nhánh `armeabi-v7a` + `:ffmpeg-decoder-downmix:assembleRelease -PuseLocalFfmpegDecoder=true` để tích hợp luôn fix TrueHD vào `.aar`.
3. **Số phiên bản trong `app/build.gradle.kts`**:
   - *Khuyến nghị*: **Giữ nguyên** `versionCode = 1242`, `versionName = "1.9.7"` trong merge commit (hoặc tăng lên `1243` / `1.9.8` nếu người dùng yêu cầu).

---

## 7. Kế Hoạch Kiểm Chứng (Verification Plan)

### A. Kiểm Chứng Tự Động (Bắt Buộc 100% PASS)
1. **Sạch xung đột & cú pháp XML**:
   - Quét toàn bộ workspace đảm bảo **0** conflict marker (`<<<<<<<`, `=======`, `>>>>>>>`) và `git diff --check` sạch.
   - Parse kiểm tra 100% tệp `app/src/main/res/values*/strings.xml` hợp lệ XML và không trùng `<string name="...">`.
   - Xác nhận **0** tham chiếu mồ côi tới `TraktProgressService`, `ModernSidebarBlurPanel`, `ContentCard`.
2. **Biên dịch đa biến thể & Native Libs**:
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compileFullDebugJavaWithJavac :app:hiltJavaCompileFullDebug :app:compilePlaystoreDebugKotlin :app:mergeFullDebugNativeLibs`
3. **Unit Tests trọng điểm & Toàn bộ Test Suite**:
   - `.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.core.tts.*" --tests "com.nuvio.tv.ui.screens.player.*" --tests "com.nuvio.tv.data.trakt.*" --tests "com.nuvio.tv.ui.screens.detail.*" --tests "com.nuvio.tv.ui.screens.home.*" --tests "com.nuvio.tv.data.repository.*" --tests "com.nuvio.tv.core.player.*"`
   - Toàn bộ `:app:testFullDebugUnitTest` (xác nhận 0 regression trên test cũ lẫn test mới từ `dev`).

### B. Kiểm Chứng Thủ Công Trên Android TV (Smoke Test Sau Build)
- [ ] **Khởi động & Home**: Splash mượt, Leanback Native rows cuộn mượt, `NativeSidebarView` mở/đóng không mất focus, hiển thị `LibraryMarker` mới.
- [ ] **Chi tiết Phim Bộ**: Mở trực tiếp hàng tập khi quay về từ Player (`#5363`), không nhảy focus xuống Diễn viên, `SeriesWatchedBadgeSync` cập nhật đúng.
- [ ] **Player & TTS 5.1 AC-3**: Bật/tắt TTS thuyết minh, bật TTS 5.1 AC-3 Mix & 2 thanh trượt ducking hoạt động bình thường; mở **Subtitle Sync Side Panel** mới (`#5150`); kiểm tra AutoSync không làm lag lúc mới mở phim; kiểm tra phụ đề ASS/libass hiển thị lại sau Post-Play (`#5348`).
- [ ] **Live TV & TorrServer**: Mở tab Live TV phát kênh M3U/EPG và phát nguồn TorrServer bình thường.
- [ ] **Trakt / MDBList**: Đồng bộ Continue Watching & Library qua Trakt Snapshot Engine mới không crash khi chuyển/xóa Profile.
- [ ] **Cài đặt**: Nhãn menu `"Cài đặt Player"` còn nguyên vẹn, mục Content Discovery hiển thị Catalogs mới (`#5175`), các tùy chỉnh âm thanh gốc & TTS vẫn đầy đủ.
