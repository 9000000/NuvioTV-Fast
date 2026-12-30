# PLAN: Đồng bộ `upstream/dev` (2026-12-28 → 2026-12-30) vào `tet1`

> **Status**: Draft — Ready for Review  
> **Scope**: `f:\MyGithub\NuvioTV-Fast` (nhánh hiện tại `tet1` @ `574e36433` ← `upstream/dev` @ `3fddb1848`, tag `1.2.0-beta.11`)  
> **Created**: 2026-12-30  
> **Merge-Base đã xác định**: `d76604283` (mốc sync gần nhất trong `5f0e36900`, ngày 28/12/2026)  
> **Phạm vi cập nhật**: **24 commit mới**, **45 tệp thay đổi**, dự báo **7 tệp conflict nội dung** + **8 tệp hai nhánh cùng sửa (auto-merge)** + **2 tệp fork cần cập nhật theo API mới (`SidebarGlass`)**.

---

## 1. Mục tiêu rõ ràng (Clear Goals)

1. **Gộp trọn bộ 24 commit mới nhất từ `upstream/dev` (`d76604283..3fddb1848`) vào `tet1`** bằng merge commit giữ nguyên lịch sử (không rebase, không reset, không tự ý push).
2. **Bảo toàn 100% các tùy chỉnh của fork `NuvioTV-Fast`**, bao gồm:
   - Toàn bộ hệ thống 3 hiệu ứng Splash 3D (`Crystal`, `Golden Crystal`, `Gold Eclipse`), hệ thống Donate Ed25519 + VietQR (`com.nuvio.tv.core.donate`), Startup Splash mặc định ON, và cấu hình `fork-custom.gradle` (`versionCode = 1257`, `versionName = "2.0.4"`).
   - Toàn bộ tối ưu tốc độ TV: Unified 60fps Sidebar (`drawBehind`, không `Card`, không `animateColorAsState`, `FastSidebarPolicyTest`), `LegacySidebarBlurSnapshot` (API < 31), Fast Settings (`350 ms` debounce, `FastUiTweaksPane`), `M12-Leanback` detail rows, `M03-LiveTv`, `StartupTab`, `TrailerPlayer` SurfaceView / >1080p guard / background sampler, `TTS` / `Surround` / `TorrServer`.
3. **Chủ động tiếp nhận & thay thế có báo cáo chi tiết** ở những chỗ code mới của upstream tốt hơn rõ rệt:
   - **Sidebar Glass (Dark / Light Glass)** + `HazeInputScale.Fixed(0.33f)` nhẹ GPU hơn (ghép vào kiến trúc `drawBehind` 0-recomposition của fork).
   - **Tối ưu hiệu năng Details & Artwork**: `ArtworkBackgroundPainter.smoothed()` (pre-dither nền mượt), `DetailBackground` `blendsWithArtwork` / `coveringArtworkAlpha`, `EpisodesSection` pre-rendered `1×H` `ImageBitmap` scrim + `NuvioFastText` + cache runtime/date, `TrailerPlayer` idle-scroll guard `isIdleFor(700L)`.
   - **Sửa lỗi thực tế**: `TraktSyncRepository` serialize profile loading (`Mutex`), `MatroskaChapterLoader` nullable `res.body`, `LocalhostZeroCopyDataSourceTest` helper ổn định hơn, `testRuntimeOnly("org.json:json:20250517")`, và xóa submodule thừa `libmpv-android`.
4. **Xuất báo cáo chi tiết cuối đợt sync** phân nhóm rõ: (a) Đã nhận từ upstream, (b) Đã giữ nguyên của fork, (c) Đã ghép/thay thế code cũ bằng code mới tốt hơn kèm lý do.

---

## 2. Cảnh báo Rủi ro & Biện pháp Phòng ngừa (Guardrails)

> [!CAUTION]
> **Rủi ro #1 — Lỗi biên dịch ẩn sau auto-merge do đổi API `modernSidebarBlurEnabled` → `modernSidebarGlass`**  
> Commit `611e638c1` của upstream **xóa** `LayoutPreferenceDataStore.modernSidebarBlurEnabled` và `setModernSidebarBlurEnabled(Boolean)`, thay bằng `modernSidebarGlass: Flow<SidebarGlass>` (`NONE`/`DARK`/`LIGHT`) và `setModernSidebarGlass(SidebarGlass)`.  
> Các tệp riêng của fork (`FastUiTweaksViewModel.kt`, `ExtensionsSettingsContent.kt`) sẽ **không hiện conflict khi merge nhưng sẽ gãy biên dịch ngay**!  
> **Biện pháp**: Nâng cấp `FastUiTweaksViewModel.kt` đọc `modernSidebarGlass.map { it != SidebarGlass.NONE }` và ghi `setModernSidebarGlass(if (enabled) SidebarGlass.DARK else SidebarGlass.NONE)` (giữ nguyên tương thích ngược cho toggle blur trên Android TV < 12).

> [!WARNING]
> **Rủi ro #2 — Vi phạm `FastSidebarPolicyTest` nếu nhận nguyên khối upstream trong `MainActivity.kt` và `ModernSidebarBlurPanel.kt`**  
> Upstream đưa `Modifier.hazeEffect(...)` vào `CollapsedSidebarPill` trong `MainActivity.kt` và vẫn dùng `Card(` + `animateColorAsState(` trong `ModernSidebarBlurPanel.kt`. Cả 3 thứ này đều bị **cấm tuyệt đối** bởi [FastSidebarPolicyTest.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/components/FastSidebarPolicyTest.kt) vì gây giật khi cuộn Home trên TV Box yếu!  
> **Biện pháp**:
> - Trong `MainActivity.kt`: **KHÔNG** đưa `Modifier.hazeEffect(` vào `CollapsedSidebarPill` — chỉ dùng `sidebarGlassColor(glass, ...)` làm màu nền tĩnh gọn.
> - Trong `ModernSidebarBlurPanel.kt`: giữ nguyên kiến trúc `drawBehind` + `verticalScroll` + `LegacySidebarBlurSnapshot` của fork, chỉ ghép thêm tham số `glass: SidebarGlass`, `applySidebarGlass`, `sidebarPanelBlur`, `inputScale = 0.33f`, và `accentWhenSelected = glass != SidebarGlass.LIGHT`.

> [!WARNING]
> **Rủi ro #3 — Tương tác `downFocusRequester.takeIf { isSelected }` với `M12-Leanback` trong `EpisodesSection.kt`**  
> Upstream đổi `SeasonTabs` sang chỉ gán `downFocusRequester` cho tab đang chọn (`isSelected`), còn fork có thêm `onNavigateDown` / `handleSeasonTabDpadDownKey` (`[CUSTOM-HOOK: M12-Leanback]`).  
> **Biện pháp**: Giữ nguyên cơ chế điều hướng D-pad của `M12-Leanback` (`onNavigateUp` / `onNavigateDown`) và kiểm tra kỹ tương thích với `downFocusRequester.takeIf { isSelected }` để nhấn D-pad Down từ mọi Season Tab đều xuống đúng `LeanbackEpisodesRow`.

> [!IMPORTANT]
> **Rủi ro #4 — Version fork & Bản dịch Tiếng Việt & Submodule `libmpv-android`**  
> - **Version**: Tuyệt đối giữ `versionCode = 1257` / `versionName = "2.0.4"` trong `app/build.gradle.kts`, **không** hạ xuống `1090` / `1.2.0-beta.11` của upstream.
> - **Bản dịch VI**: Upstream chỉ thêm 6 chuỗi `SidebarGlass` cho EN (`values/strings.xml`) & PL (`values-pl/strings.xml`) — phải bổ sung đủ 6 chuỗi tiếng Việt vào `app/src/main/res/values-vi/strings.xml`.
> - **Backup trước merge**: Tạo nhánh an toàn `tet1-backup-pre-merge-20261230` tại `574e36433` trước khi chạy `git merge --no-ff --no-commit upstream/dev`.

---

## 3. Phân tích Nhóm Commit & Ma trận Quyết định Xung đột

### 3.1. Tổng quan 24 Commit mới từ `upstream/dev` (`d76604283..3fddb1848`)
1. **Hiệu ứng & Hiệu năng UI (`PR #5501`)**:
   - `a261daf1d`: Smooth scrolling trên Details khi bật Background Mode + Trailer (`ArtworkBackgroundPainter.smoothed()`, `DetailBackground.blendsWithArtwork`, `TrailerPlayer` chờ `isIdleFor(700L)` trước khi sample letterbox).
   - `611e638c1`: Chọn kính tối / kính sáng (`SidebarGlass`: `NONE`, `DARK`, `LIGHT`) cho Modern Sidebar (`SidebarGlassEffect.kt`, `SidebarGlassRow.kt`, `HazeInputScale.Fixed(0.33f)`).
   - `5ddc18831`: Giảm rebuild khi chuyển mùa trên Details (`EpisodesSection`: pre-rendered `1×H` `ImageBitmap` scrim, `NuvioFastText`, cache runtime/date formatters, `rememberUpdatedState`).
2. **Sửa lỗi thực tế & Ổn định Test (`fix-test-failures` + `283d0e822`)**:
   - `88a9b5cf7`: `TraktSyncRepository` tuần tự hóa load profile bằng `Mutex` và phát state trước khi trả về.
   - `b12bcd723`: Xử lý `res.body` nullable trên bản Play Store trong `MatroskaChapterLoader.kt`.
   - `283d0e822`: Ổn định `LocalhostZeroCopyDataSourceTest` (bind `InetAddress.getLoopbackAddress()` + helper `ServerSocket.respond`).
   - `8315da990`, `59359bc78`, `1aab51ad6`, `b2b1ed524`, `cd4b8716f`, `25cc3ba20`, `71d481817`, `d51661e6f`, `c0c74b5eb`: tách `testFull`/`testPlaystore`, thêm `testRuntimeOnly("org.json:json:20250517")`, sửa hàng loạt test flaky.
3. **CI & Dọn dẹp Repo (`pr-ci` + `9d4714d87` + `5b460e79c`)**:
   - `4878b6644`, `1ccfccb44`, `b20d9334b`, `3fddb1848`: nâng cấp GitHub Actions PR CI, thêm `app/lint-baseline.xml` (chỉ kích hoạt khi `-PprCi=true`).
   - `9d4714d87`: xóa submodule thừa `libmpv-android` (app đã dùng `io.github.abdallahmehiz:mpv-android-lib:0.2.2`).
   - `5b460e79c`: bump version upstream `1.2.0-beta.11` (`1090`) → **bỏ qua version**, giữ `2.0.4` (`1257`) của fork.

### 3.2. Ma trận Giải quyết 7 Tệp Conflict Nội dung

| # | Tệp conflict | Hướng xử lý | Chi tiết giải quyết |
|---|---|---|---|
| 1 | [app/build.gradle.kts](file:///F:/MyGithub/NuvioTV-Fast/app/build.gradle.kts) | **GHÉP** | Giữ `versionCode = 1257`, `versionName = "2.0.4"` và `apply(from = file("fork-custom.gradle"))`. Nhận `prCi`, `if (prCi) { lint ... }`, và `testRuntimeOnly("org.json:json:20250517")`. |
| 2 | [MainActivity.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) | **GHÉP** | Nhận `modernSidebarGlass: SidebarGlass` (`MainUiPrefs` → `ModernSidebarScaffold` → `ModernSidebarBlurPanel`). Giữ toàn bộ fork (`M03-LiveTv`, `StartupTab`, `M13-UnifiedSidebar`, `LegacySidebarBlurSnapshot` chạy khi `glass != NONE && API < 31`, `CollapsedSidebarPill` KHÔNG dùng `Modifier.hazeEffect` để giữ 60fps & pass `FastSidebarPolicyTest` — dùng `sidebarGlassColor`). |
| 3 | [ModernSidebarBlurPanel.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ModernSidebarBlurPanel.kt) | **GHÉP CẢI TIẾN** | Giữ kiến trúc `drawBehind` 0-recomposition + `verticalScroll` + `LegacySidebarBlurSnapshot` của fork. Tích hợp `glass: SidebarGlass`, `sidebarPanelBlur`, `applySidebarGlass` với **`inputScale = 0.33f`** (thay thế `0.66f` cũ vì nhẹ GPU gấp ~4x!), `sidebarGlassColor`, và `accentWhenSelected = glass != SidebarGlass.LIGHT`. |
| 4 | [TrailerPlayer.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/TrailerPlayer.kt) | **GHÉP** | Giữ nguyên tối ưu fork (`!useSurfaceView`, bỏ qua >1080p, `captureFrame` + `withContext(Dispatchers.Default) { analyzeCapturedFrame() }`). Bổ sung `LocalAmbientIdleController` + `isIdleFor(LETTERBOX_SAMPLE_IDLE_MS)` của upstream để không sample khi người dùng đang cuộn. |
| 5 | [EpisodesSection.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt) | **GHÉP CẢI TIẾN** | Giữ nguyên `[CUSTOM-HOOK: M12-Leanback]` (`LeanbackEpisodesRow`, `handleSeasonTabDpadUpKey`/`DownKey`, `onNavigateUp`/`onNavigateDown`), `EPISODE_RESTORE_FALLBACK_MS = 650L`, `prismBorderEnabled`, `internal` visibility. Nhận toàn bộ tối ưu hiệu năng upstream (`createEpisodeCardScrim` `1×H`, `NuvioFastText`, cache runtime/date, `rememberUpdatedState`, `artworkTabColor`). |
| 6 | [MatroskaChapterLoader.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/MatroskaChapterLoader.kt) | **THAY THẾ BẰNG UPSTREAM** | Thay thế biến tạm `val responseBody: ResponseBody? = res.body` của fork bằng cách viết gọn 1 dòng của upstream (`res.body?.byteStream()?.use { ... }`) — tương thích cả `full` & `playstore` và giảm diff về sau. |
| 7 | [LocalhostZeroCopyDataSourceTest.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/test/java/androidx/media3/datasource/LocalhostZeroCopyDataSourceTest.kt) | **THAY THẾ BẰNG UPSTREAM** | Thay thế hoàn toàn bản vá cũ của fork bằng helper `ServerSocket.respond(...)` + `InetAddress.getLoopbackAddress()` của upstream (đọc hết header HTTP cho mọi test và ổn định hơn trên IPv4/IPv6). |

### 3.3. Chuỗi phụ thuộc triển khai (Dependency Chain)

```mermaid
flowchart TD
    P1["Phase 1: Backup & Dry Merge<br/>(tet1-backup-pre-merge-20261230 + git merge --no-ff --no-commit upstream/dev)"] --> P2["Phase 2: Resolve 7 Content Conflicts<br/>(build.gradle, MainActivity, ModernSidebarBlurPanel, TrailerPlayer,<br/>EpisodesSection, MatroskaChapterLoader, LocalhostZeroCopyDataSourceTest)"]
    P2 --> P3["Phase 3: Audit Auto-Merged Files & Fix Fork Consumers<br/>(FastUiTweaksViewModel, LayoutPreferenceDataStore, MetaDetailsScreen,<br/>values-vi/strings.xml, libmpv-android cleanup)"]
    P3 --> P4["Phase 4: Compile & Unit Test Matrix<br/>(Full + Playstore Debug Compile, FastSidebarPolicyTest,<br/>Donate/Crystal/Settings/Trakt/Localhost/Trailer Tests)"]
    P4 --> P5["Phase 5: Commit Merge & Detailed Change Report<br/>(Zero conflict markers, Merge Commit, Báo cáo chi tiết)"]
```

---

## 4. Phân rã triển khai theo từng Phase (Phase-by-Phase Breakdown)

### Phase 1 — Tạo Backup & Mở Merge (Giữ nguyên Lịch sử)
- **Owner**: `git-sync-specialist`
- **`T1.1`**: Xác nhận `git status` sạch, `HEAD == 574e36433`, `upstream/dev == 3fddb1848`.
- **`T1.2`**: Tạo nhánh backup an toàn `git branch tet1-backup-pre-merge-20261230`.
- **`T1.3`**: Chạy `git merge --no-ff --no-commit upstream/dev` để nạp toàn bộ 24 commit và dừng lại giải quyết 7 conflict một cách có kiểm soát.

### Phase 2 — Giải quyết Phẫu thuật 7 Tệp Conflict
- **Owner**: `android-core-ui-specialist`
- **`T2.1`**: `app/build.gradle.kts` — giữ `2.0.4`/`1257` & `fork-custom.gradle`, nhận `prCi` + `org.json` testRuntimeOnly.
- **`T2.2`**: `MatroskaChapterLoader.kt` & `LocalhostZeroCopyDataSourceTest.kt` — nhận bản upstream sạch hơn (ghi rõ vào báo cáo thay thế).
- **`T2.3`**: `TrailerPlayer.kt` — ghép `LocalAmbientIdleController` + `isIdleFor(700L)` vào pipeline `useSurfaceView` + `MAX_SAMPLE_VIDEO_HEIGHT` + `Dispatchers.Default` của fork.
- **`T2.4`**: `EpisodesSection.kt` — ghép `createEpisodeCardScrim`, `NuvioFastText`, cache runtime/date, `rememberUpdatedState` cùng toàn bộ `[CUSTOM-HOOK: M12-Leanback]`, `EPISODE_RESTORE_FALLBACK_MS = 650L`, `prismBorderEnabled`.
- **`T2.5`**: `MainActivity.kt` & `ModernSidebarBlurPanel.kt` — chuyển sang `SidebarGlass` (`NONE`/`DARK`/`LIGHT`), nhận `inputScale = 0.33f` & `applySidebarGlass` / `sidebarGlassColor`, giữ trọn `drawBehind` 0-recomposition, `verticalScroll`, `LegacySidebarBlurSnapshot` (API < 31), và giữ `CollapsedSidebarPill` không dùng `Modifier.hazeEffect`.

### Phase 3 — Rà soát 8 Tệp Auto-Merge & Đồng bộ Fork Consumers
- **Owner**: `android-fork-integrator`
- **`T3.1`**: Cập nhật [FastUiTweaksViewModel.kt](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/fork/FastUiTweaksViewModel.kt) chuyển từ `modernSidebarBlurEnabled` (đã xóa) sang `modernSidebarGlass.map { it != SidebarGlass.NONE }` và `setModernSidebarGlass(...)`.
- **`T3.2`**: Rà soát thủ công `LayoutPreferenceDataStore.kt` (đảm bảo giữ `ForkDefaults`, `modernSidebarEnabled = true`, `startupSplashEnabled = true`), `LayoutSettingsViewModel.kt`, `MetaDetailsScreen.kt` (kiểm tra `BackdropLayer` + `blendsWithArtwork` không xung đột với Ambient/Leanback), `CastSection.kt`, `AmbientIdleController.kt`, và `values/strings.xml` (đảm bảo không mất chuỗi `crystal*`/`gold_eclipse`/`donate_*`).
- **`T3.3`**: Bổ sung đủ 6 chuỗi tiếng Việt cho `SidebarGlassRow` vào [app/src/main/res/values-vi/strings.xml](file:///F:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml).
- **`T3.4`**: Xác nhận xóa sạch gitlink `libmpv-android` không còn thư mục thừa bẩn `git status` và kiểm tra 0 dấu `<<<<<<<` / `=======` / `>>>>>>>` trên toàn repo.

### Phase 4 — Kiểm chứng Tự động (Multi-Flavor Compile + Policy & Unit Tests)
- **Owner**: `qa-verification-specialist`
- **`T4.1`**: Chạy biên dịch cả 2 flavor: `.\gradlew.bat :app:processFullDebugResources :app:processPlaystoreDebugResources :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin`.
- **`T4.2`**: Chạy bộ test trọng yếu:
  - `FastSidebarPolicyTest`, `FastSettingsEnginePolicyTest`, `CrystalSplashAndIconTest`, `com.nuvio.tv.core.donate.*`
  - `TraktSyncRepositoryTest`, `LocalhostZeroCopyDataSourceTest`, `PlaybackAvailabilityViewModelTest`, `PlayerSettingsDiagnosticsIsolationTest`, `SimklLibraryServiceTest`, `TrailerServicePlaybackPolicyTest` (Playstore & Full!).
- **`T4.3`**: Xác nhận mọi lỗi phát sinh (nếu có) đều được sửa dứt điểm & ghi nhận theo `error-logging.md`.

### Phase 5 — Tạo Merge Commit Cục bộ & Xuất Báo cáo Chi tiết
- **Owner**: `git-sync-specialist`
- **`T5.1`**: Tạo merge commit cục bộ chuẩn: `merge: sync upstream/dev (2026-12-28..2026-12-30, 3fddb1848 / 1.2.0-beta.11) into tet1` (không push lên remote).
- **`T5.2`**: Trình bày **Báo cáo chi tiết** gửi người dùng gồm 4 bảng: (1) Các cải tiến nhận mới từ upstream, (2) Các tùy chỉnh fork giữ nguyên, (3) Các chỗ đã thay thế/nâng cấp code cũ bằng code upstream tốt hơn, (4) Danh sách 7 conflict + kết quả kiểm chứng.

---

## 5. Phân công Chuyên gia (Surgical Task Distribution)

| Phase | Specialist Role | Tệp trọng tâm | Task IDs |
|---|---|---|---|
| Phase 1 | Git Sync Specialist | `tet1-backup-pre-merge-20261230`, merge state | `T1.1`–`T1.3` |
| Phase 2 | Android Core/UI Specialist | 7 tệp conflict (`build.gradle.kts`, `MainActivity.kt`, `ModernSidebarBlurPanel.kt`, `TrailerPlayer.kt`, `EpisodesSection.kt`, `MatroskaChapterLoader.kt`, `LocalhostZeroCopyDataSourceTest.kt`) | `T2.1`–`T2.5` |
| Phase 3 | Fork Integrator | `FastUiTweaksViewModel.kt`, `LayoutPreferenceDataStore.kt`, `MetaDetailsScreen.kt`, `values-vi/strings.xml`, `libmpv-android` | `T3.1`–`T3.4` |
| Phase 4 | QA Verification Specialist | Full & Playstore compile + Policy/Donate/Trakt/Localhost/Trailer unit tests | `T4.1`–`T4.3` |
| Phase 5 | Git Sync Specialist | Local merge commit + Báo cáo thay đổi chi tiết | `T5.1`–`T5.2` |

---

## 6. Kế hoạch Kiểm chứng (Verification Plan)

### A. Kiểm chứng tự động (Automated)
1. Quét conflict marker: `Select-String -Pattern "^(<<<<<<<|=======|>>>>>>>)"` → `0` kết quả.
2. Biên dịch 2 flavor:
   - `.\gradlew.bat :app:processFullDebugResources :app:processPlaystoreDebugResources :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin`
3. Unit test mục tiêu (Full + Playstore):
   - `.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.ui.components.FastSidebarPolicyTest" --tests "com.nuvio.tv.ui.screens.settings.FastSettingsEnginePolicyTest" --tests "com.nuvio.tv.ui.components.CrystalSplashAndIconTest" --tests "com.nuvio.tv.core.donate.*" --tests "com.nuvio.tv.data.trakt.TraktSyncRepositoryTest" --tests "androidx.media3.datasource.LocalhostZeroCopyDataSourceTest" --tests "com.nuvio.tv.data.simkl.SimklLibraryServiceTest" --tests "com.nuvio.tv.data.local.PlayerSettingsDiagnosticsIsolationTest" --tests "com.nuvio.tv.ui.screens.detail.PlaybackAvailabilityViewModelTest"`
   - `.\gradlew.bat :app:testPlaystoreDebugUnitTest --tests "com.nuvio.tv.data.trailer.TrailerServicePlaybackPolicyTest"`

### B. Kiểm chứng thủ công trên Android TV (Manual Checklist)
1. Mở **Cài đặt → Bố cục → Làm mờ thanh bên hiện đại** (Android 12+): thử cả 3 chế độ **Không / Kính tối / Kính sáng**; trên Android < 12 mở **Tiện ích mở rộng → Tinh chỉnh giao diện nhanh** kiểm tra công tắc làm mờ thanh bên cũ vẫn hoạt động bình thường.
2. Mở trang **Chi tiết phim (Details)** có trailer nền + chế độ nền Cinematic/Artwork: cuộn dọc giữa Hero, Season Tabs, Episodes, Cast → xác nhận cuộn mượt, nền không giật, chuyển mùa mượt, bấm D-pad Down từ Season Tab xuống đúng hàng tập.
3. Mở **Cài đặt → Giao diện → Biểu tượng & Biểu ngữ**: xác nhận đủ 9 kiểu (gồm 3 kiểu Donate `Pha lê`, `Pha lê Hoàng Kim`, `Nhật thực Hoàng Kim` + hộp thoại VietQR hoạt động nguyên vẹn), độ trễ menu cài đặt vẫn giữ `350 ms`, và mục tắt hiệu ứng chuyển động vẫn nằm dưới cùng.
