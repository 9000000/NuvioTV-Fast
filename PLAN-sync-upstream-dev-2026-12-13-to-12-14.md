# PLAN: Đồng bộ `upstream/dev` (13/12/2026 → 14/12/2026) sang nhánh `tet1`

> **Ngày lập kế hoạch**: 2026-12-14  
> **Nhánh hiện tại**: `tet1` (`52880f0f8`)  
> **Nhánh đích đồng bộ**: `upstream/dev` (`e4e217839`) *(đồng nhất với `origin/dev` hiện cũng ở `e4e217839`)*  
> **Merge-base**: `8cee08ad9` (2026-12-13, điểm đồng bộ lần trước)  
> **Quy mô thay đổi**: **36 commits / 4 PRs**, **31 files changed**, `+3,794 / -342` dòng.  
> **Kết quả mô phỏng `git merge-tree --write-tree --name-only HEAD upstream/dev`**: **Chỉ 1 file xung đột** ([HeroSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt)). Toàn bộ 30 file còn lại (bao gồm `MetaDetailsViewModel.kt`, `HomeStartupReviewFixesTest.kt`, toàn bộ module `custom/`, `FastModernHomeRowsList.kt`, `ModernInteropHorizontalGridView.kt`, `MainActivity.kt`, `FastNativeSidebarScaffold.kt`, `NativeSidebarView.kt`, `app/build.gradle.kts`) **0 xung đột**.

---

## 1. Mục tiêu
1. Cập nhật đầy đủ **36 commits / 4 PRs** mới nhất từ `upstream/dev` (`8cee08ad9` → `e4e217839`) sang nhánh `tet1`.
2. Giải quyết xung đột duy nhất ở [HeroSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt) theo hướng kết hợp tối ưu giữa cải tiến mới của upstream và tùy chỉnh Fast Mode / D-pad của fork.
3. Bảo toàn 100% các tùy chỉnh hiện có của fork (đặc biệt là cụm sửa lỗi nút Back Leanback & xác nhận thoát app 2 giây vừa commit tại `52880f0f8`, `6a38ce31a`, `63f0bf851`, FFmpeg 5.1 AC-3 TTS mixer, Cloud Sync không đồng bộ phần cứng, Live TV, TorrServer, Search filter, Custom Subtitle Fonts).
4. Kiểm chứng biên dịch đa flavor (`FullDebug`, `PlaystoreDebug`), chạy bộ test bị tác động + test tùy chỉnh, kiểm tra `check-upstream-diff-budget.ps1` (không build `FullRelease`, không stage `log.txt`).

---

## 2. Chi tiết 4 PR mới từ `upstream/dev` & Đánh giá Thay thế / Giữ nguyên

| PR | Nội dung & Quy mô | Quyết định | Lý do chi tiết |
| :--- | :--- | :--- | :--- |
| **`#5185`** (`e4e217839`)<br>*fix/home-watched-series-holder*<br>(30 commits) | Tái cấu trúc [WatchedSeriesStateHolder.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/WatchedSeriesStateHolder.kt) (+561/-?), thêm [SeriesWatchedBadgeSync.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/SeriesWatchedBadgeSync.kt), [DetailEpisodeSources.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/DetailEpisodeSources.kt); sửa cô lập profile & retry Simkl/Trakt trên `TrackingSourceController`, `TraktSettingsDataStore`, `WatchProgressRepositoryImpl`, `SimklSyncRepository`, `SimklTrackingProgressProvider`, `PosterOptionsController`, [MetaDetailsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsViewModel.kt) (+82) và thêm 8 file unit test mới. | 🟢 **Adopt Upstream 100%** *(auto-merge)* | **Tốt hơn rõ rệt**: Khắc phục triệt để tình trạng badge *đã xem* bị sai/mất khi chuyển Profile, giữ liveness khi store bị cancel/lỗi tải, chờ Simkl sync đầu tiên thành công trước khi báo đã load xong, rollback đúng `id` khi toggle lỗi ở Poster Options. Không đụng tới bất kỳ tùy chỉnh nào của fork. |
| **`#5201`** (`f35a83f70`)<br>*fix/audio-sync-speech-alignment*<br>(3 commits) | Cải tiến lớn thuật toán đồng bộ phụ đề theo giọng nói trong [AudioSyncTracker.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/audiosync/AudioSyncTracker.kt) (+471), [SubtitleAudioAligner.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/audiosync/SubtitleAudioAligner.kt) (+460), [SubtitleCandidatePool.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/audiosync/SubtitleCandidatePool.kt) (+156), [AudioSubtitleSyncController.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/audiosync/AudioSubtitleSyncController.kt) (+2) và 4 file test mới. | 🟢 **Adopt Upstream 100%** *(auto-merge)* | **Tốt hơn rõ rệt**: Tổng quát hóa căn chỉnh thoại qua đoạn mở đầu im lặng, đối chiếu chéo nhiều cảnh/file phụ đề khi thời điểm mơ hồ, và tinh chỉnh có giới hạn biên — tăng mạnh độ tin cậy Audio Sync mà không ảnh hưởng TTS hay 5.1 AC-3 Mixer của fork. |
| **`#5217`** (`38080758b`)<br>*fix/trailer-hero-slide-pop*<br>(1 commit) | [HeroSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt) (+28): Giữ logo trong layout khi phát trailer và dùng `graphicsLayer` (`translationY = hideSlideOffset`, `alpha = logoHideAlpha`) để trượt cả khối nội dung xuống & mờ dần đồng bộ, thoát trailer snap lại tức thì — hết hiện tượng giật cục (pop). | 🔵 **HYBRID** *(Xung đột duy nhất)* | **Cải tiến UI tốt hơn** của upstream cần được nhận, nhưng **phải giữ** các hook của fork (`playButtonDownFocusRequester`, `onNavigateDown` trên `onPreviewKeyEvent`) **và** bổ sung lựa chọn `NuvioTheme.animationsEnabled` (xem Điểm cần chốt bên dưới). |
| **`#5189`** (`e4e217839`←`45391e6d`)<br>*localization/update-fr-strings*<br>(1 commit) | Thêm 3 chuỗi tiếng Pháp cho phần Content & Discovery trong [values-fr/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-fr/strings.xml). | 🟢 **Adopt Upstream 100%** *(auto-merge)* | Không xung đột, không làm tăng diff budget của fork (so với `upstream/dev...HEAD` diff = 0). |

### Điểm cần bạn chốt trước khi thực thi (1 quyết định nhỏ)
> [!NOTE]
> **Quyết định — Hiệu ứng trượt Hero khi phát trailer trong [HeroSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt) (`#5217`)**:
> - **1A (Đề xuất — Hybrid)**: Nhận toàn bộ cơ chế giữ layout + `graphicsLayer` của upstream (giữ cả hook D-pad `onNavigateDown` của fork), nhưng **dùng `snap()` khi người dùng tắt hiệu ứng (`!NuvioTheme.animationsEnabled`)** — vừa mượt trên máy mạnh, vừa không tốn animation khi bật Fast Mode.
> - **1B**: Nhận nguyên bản animation `tween(600)` của upstream bất kể cài đặt Fast Mode.

---

## 3. Kế hoạch thực thi (Phase-by-Phase)

> **Chiến lược Git**: Dùng `git merge --no-commit --no-ff upstream/dev` trên nhánh `tet1` để giữ lịch sử merge sạch sẽ, dễ đồng bộ tiếp về sau.

### Phase 1: Khởi tạo Merge & Kiểm tra phạm vi tự động (30 file auto-merge)
- Thực thi `git merge --no-commit --no-ff upstream/dev`.
- Xác nhận danh sách file xung đột chỉ gồm duy nhất `app/src/main/java/com/nuvio/tv/ui/screens/detail/HeroSection.kt`.
- Rà soát nhanh phần auto-merge của [MetaDetailsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsViewModel.kt) (xác nhận hook `seasonSelectionMode` / `MANUAL` của fork còn nguyên) và [HomeStartupReviewFixesTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/home/HomeStartupReviewFixesTest.kt) (giữ `customUiPreferencesDataStore`).

### Phase 2: Giải quyết xung đột duy nhất (`HeroSection.kt`)
- Giữ nguyên hook của fork: `playButtonDownFocusRequester`, `onNavigateDown` + `onPreviewKeyEvent` trên `Row`, và các dọn import/định dạng.
- Hợp nhất cải tiến của PR `#5217`: imports `snap` và `graphicsLayer`, `shouldShowLogo`, `hideForTrailer`, `hideSlideOffset`, `logoHideAlpha`, `logoHeight`, `logoBottomPadding`, `logoMaxWidth`, `Modifier.graphicsLayer { translationY = hideSlideOffset.toPx() }` trên `Column` và `.graphicsLayer { alpha = logoHideAlpha }` trên logo.
- Áp dụng theo Quyết định **1A** (mặc định): khi `!NuvioTheme.animationsEnabled` dùng `snap()` cho các `animateDpAsState` / `animateFloatAsState` và `tween(0)` cho `animateContentSize`.

### Phase 3: Kiểm chứng tự động & thủ công (Verification Plan)
1. **Biên dịch đa flavor**:
   - `./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain`
   - `./gradlew.bat :app:assembleFullDebug --console=plain` *(chỉ build `FullDebug`; KHÔNG build `FullRelease`)*
2. **Unit Tests mục tiêu (toàn bộ test mới của PR `#5185` & `#5201` + test fork)**:
   - `WatchedSeriesStateHolderLivenessTest`, `WatchedSeriesStateHolderProfileTest`, `WatchProgressRepositoryProfileIsolationTest`, `SimklSyncRepositoryStorageTest`, `TrackingSourceControllerCwSnapshotTest`, `PosterOptionsControllerSeriesRollbackTest`, `MetaDetailsViewModelProfileTest`, `SeriesWatchedBadgeSyncTest`, `HomeStartupReviewFixesTest`.
   - `AudioSubtitleSyncTest`, `AudioSyncLockReliabilityTest`, `SpeechStartsTest`, `SubtitleCandidatePoolTest`.
   - `CustomCloudSyncBridgeTest`, `ProfileSettingsPluginSyncTest`.
3. **Diff Budget Gate**:
   - `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` (phải `PASSED`, `app/build.gradle.kts <= 10`, `PlayerSettingsDataStore.kt <= 40`, `ModernHomeRows*.kt = 0`, `values-fr/strings.xml` = 0 diff so với `upstream/dev`).
4. **Kiểm thử thủ công (nếu bạn kết nối/cài bản mới)**:
   - Mở màn hình Chi tiết phim có trailer → xác nhận khối nội dung & logo trượt xuống đồng bộ (hoặc snap ngay khi tắt hiệu ứng), bấm D-pad Down từ nút Play vẫn xuống đúng danh sách tập/cast.
   - Đánh dấu xem/bỏ xem phim bộ & chuyển đổi Profile → badge đã xem đồng bộ chính xác.
   - Kiểm tra đồng bộ phụ đề theo giọng nói (Audio Sync) trong Player.
5. **Commit merge**:
   - Commit trên nhánh `tet1` (`chore(merge): sync upstream/dev (2026-12-13..2026-12-14, 4 PRs)`), **KHÔNG** stage/commit `log.txt`.

---

## 4. Cảnh báo rủi ro & Phòng ngừa

> [!WARNING]
> 1. **Chữ ký `WatchProgressRepository` / `WatchedSeriesStateHolder` thay đổi ở PR `#5185`**: Các file test hoặc code tùy chỉnh gọi mock/constructor cũ có thể lỗi biên dịch ở bước `compileFullDebugUnitTestKotlin`. Chạy test mục tiêu ngay ở Phase 3 để phát hiện và cập nhật mock nếu cần.
> 2. **Tránh xung đột ngược với bộ sửa nút Back vừa xong**: Đợt sync này **không chạm** vào `FastModernHomeRowsList.kt`, `ModernInteropHorizontalGridView.kt`, `LeanbackModernRowAdapter.kt`, `MainActivity.kt`, `FastNativeSidebarScaffold.kt`, `NativeSidebarView.kt`, nên 100% các bản sửa Back (`52880f0f8`, `6a38ce31a`, `63f0bf851`) được bảo toàn tuyệt đối.

> [!IMPORTANT]
> Trong quá trình `/plan`, **chưa có bất kỳ thay đổi code nguồn nào** được thực hiện. Chờ xác nhận từ bạn để tiến hành merge.
