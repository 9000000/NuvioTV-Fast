# Kế Hoạch Đồng Bộ `upstream/dev` (bao gồm `origin/dev`) → `tet2` (06-12-2026 – 08-12-2026)

> **Mã kế hoạch**: `SYNC1208`
> **Nhánh đích**: `tet2` (`b097e3df8`, sạch, dựa trên merge gần nhất `67aabdb75` từ `94ed4ce87`)
> **Mốc nguồn đề xuất**: `upstream/dev` tại `638f24ad0` (**35 commit / 15 PR**, 46 tệp thay đổi, `+3432 / -186` dòng)
> **Mốc thay thế**: `origin/dev` tại `35c340214` (tập con **30 commit / 13 PR** của `upstream/dev`, chưa kéo 2 PR mới nhất sáng 08-12-2026: `#5104` và `#5078`)
> **Merge-base chung**: `94ed4ce87` (06-12-2026)

---

## 🎯 1. Mục Tiêu & Nguyên Tắc Tối Thượng

1. **Cập nhật đầy đủ** toàn bộ **35 commit (15 PR)** mới nhất từ nhánh `dev` (`94ed4ce87..638f24ad0`, từ 06-12-2026 đến 08-12-2026) sang nhánh `tet2` thông qua 1 merge commit có sao lưu nhánh backup trước khi thực hiện.
2. **Bảo toàn 100% các tùy chỉnh riêng của `tet2`**:
   - Kiến trúc `LeanbackNativeRow` / `LeanbackModernRow` / `LeanbackModernRowAdapter` (Android Native Leanback thay thế Compose row trên Home & Detail).
   - Hệ thống khóa focus thoát trình phát `hasPendingEpisodeFocusLock` / `shouldBlockSecondarySectionRestore` / `onPeopleNavigateUp` / `episodesRowEntryFocusNonce` trên `MetaDetailsScreen.kt`.
   - Công tắc tắt/bật hiệu ứng toàn cục `NuvioTheme.animationsEnabled` trên `ModernHomeHero.kt`, `EpisodesSection.kt` và toàn UI.
   - Cấu hình build, version, Live TV, TTS, TorrServer, MPV, IEC passthrough, tối ưu khởi động & cache ảnh trên `tet2`.
3. **Nâng cấp có kiểm soát & báo cáo minh bạch**: Ở những vùng code mới từ `dev` có cơ chế tốt hơn (như hiệu ứng giữ khung hình trailer khi rời Hero ở PR `#5104`, hay chống lỗi focus sau khi thoát tập cuối mùa ở PR `#5102`), thực hiện **hòa trộn lấy phần ưu việt mới đồng thời giữ nguyên cấu hình/guard tùy chỉnh của `tet2`**, và ghi báo cáo đối chiếu chi tiết từng điểm.

> [!IMPORTANT]
> **So sánh `origin/dev` (`35c340214`) và `upstream/dev` (`638f24ad0`)**:
> Kiểm tra `git log upstream/dev..origin/dev` xác nhận kết quả **rỗng** — `origin/dev` hoàn toàn là mirror của `upstream/dev`, chỉ đang trễ hơn 2 PR mới merge rạng sáng 08-12-2026 (`#5104` và `#5078`). Kế hoạch này mặc định đồng bộ trọn **`upstream/dev` (`638f24ad0`)** để đủ 100% commit đến hôm nay 08-12-2026 (đồng thời fast-forward nhánh `dev` cục bộ). Nếu bạn chỉ muốn dừng ở `origin/dev` (`35c340214`), chỉ cần bỏ qua mục `ModernHomeHero.kt` và `PauseOverlay.kt`.

---

## 📦 2. Danh Mục 15 PR / 35 Commit Mới (`94ed4ce87..638f24ad0`)

| # | PR / Commit | Ngày | Phạm vi & Nội dung chính | Tác động lên `tet2` |
| :-: | :--- | :---: | :--- | :--- |
| 1 | `#5086` (`b16b67ca5`) | 07-12 | Cập nhật bản dịch tiếng Slovak (`values-sk/strings.xml`) | Auto-merge (kiểm tra ký tự/key) |
| 2 | `#5085` (`b912ae620`) | 07-12 | Bổ sung bản dịch tiếng Do Thái (`values-iw/strings.xml`) | Auto-merge |
| 3 | `#5081` (`54b3410fd`) | 07-12 | Bổ sung bản dịch tiếng Hungary (`values-hu/strings.xml`) | Sạch (không giao cắt) |
| 4 | `#5048` (`100632ba5`) | 07-12 | `fix(debrid)`: Chặn báo nhầm `"link expired"` khi hint không khớp & khớp hint không đuôi file (`DebridFileSelection.kt` + test) | Sạch, giá trị cao |
| 5 | `#5096` (`07165936f`) | 07-12 | `fix(home)`: Giảm giật khi mở rộng thẻ Collection Folder trong `ModernHomeRows.kt` | **CONFLICT** (kiến trúc `tet2` đã chuyển sang Leanback Native) |
| 6 | `#5094` (`358a6b63e`) | 07-12 | `feat(player)`: Đọc metadata **Dolby Vision RPU** (MEL/FEL, CMv2.9/CMv4.0) trong `dovi_bridge.cpp`, `DoviBridge`, `MatroskaExtractor`, hiển thị trên `StreamInfoOverlay` & `DiagnosticsCard` (16 tệp, +2030 dòng + 2 bộ test mới) | **CONFLICT** (`DiagnosticsCard.kt`) + 5 tệp auto-merge + kiểm tra NDK/CMake |
| 7 | `#5092` (`1f1e78301`) | 07-12 | Cập nhật chuỗi tiếng Việt (`values-vi/strings.xml`) cho trailer autoplay, ẩn Lịch, Ra mắt trong CW | Auto-merge (kiểm toán đè chuỗi custom) |
| 8 | `#5090` (`97fe55040`) | 07-12 | `fix(player)`: Tách `lastPlaybackDiagnostics` sang DataStore riêng `playback_diagnostics` để tránh ghi đè/tải nặng `player_settings` (`PlayerSettingsDataStore`, `ProfileDataStoreFactory` + test mới) | Auto-merge nhạy cảm (kiểm toán tích hợp `tet2`) |
| 9 | `#5076` (`0adf7fca4`) | 07-12 | `fix(home)`: Truyền `imdb_id` cho tra cứu điểm MDBList trên Hero (`MetaPreviewEnricher.kt` + test mới) | Auto-merge |
| 10 | `#5066` (`622c6b0f2`) | 07-12 | Cập nhật bản dịch tiếng Pháp (`values-fr/strings.xml`, `usenet_sources.xml`) | Auto-merge (giữ `app_name` / format custom nếu có) |
| 11 | `#5099` (`8105e7d3d`) | 07-12 | `fix(autosync)`: Không loại bỏ phụ đề khớp chính xác trên MKV dày đặc thiếu cue duration (`AutoSyncTimelineRetime.kt` + test) | Sạch, giá trị cao |
| 12 | `#5101` (`33663721d`) | 07-12 | `fix(meta)`: Tự fallback lấy danh sách tập phim bộ từ addon kế tiếp nếu addon đầu không có tập (`MetaRepositoryImpl.kt` + test mới) | Sạch, giá trị cao |
| 13 | `#5102` (`35c340214`) | 08-12 | `fix(detail)`: Chống lỗi focus khi đổi mùa sau lúc quay về từ tập cuối mùa (`SeasonTabs`, `EpisodesSection`, `MetaDetailsScreen`, `NuvioNavHost`, `DetailChildHost`, `Screen` + test) | **CONFLICT** (3 tệp Detail + 2 tệp Nav auto-merge; **có bẫy logic ẩn với `hasPendingEpisodeFocusLock`**) |
| 14 | `#5104` (`076e695e5`) | 08-12 | `fix(ui)`: Giữ khung hình trailer tạm dừng dưới backdrop mới khi rời Hero để hết chớp (`BackgroundTrailerController`, `BackgroundTrailerLayer`, `ModernHomeHero`) & đo trước trạng thái Read More ở `Synopsis.kt` *(chỉ trên `upstream/dev`)* | **CONFLICT** (`ModernHomeHero.kt` giao cắt với `NuvioTheme.animationsEnabled`) |
| 15 | `#5078` (`638f24ad0`) | 08-12 | `PauseOverlay`: Khử trùng lặp tên diễn viên trong hàng Cast trên màn hình Pause (`PauseOverlay.kt` + `PauseCastMergeTest.kt`) *(chỉ trên `upstream/dev`)* | Auto-merge sạch |

---

## ⚔️ 3. Phân Tích Chuyên Sâu 6 Tệp Xung Đột Trực Tiếp (`CONFLICT`)

Kết quả mô phỏng an toàn bằng `git merge-tree --write-tree HEAD upstream/dev` xác nhận chính xác **6 tệp CONFLICT**:

### 1. [ModernHomeRows.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeRows.kt) — PR `#5096`
- **Thay đổi từ `dev`**: Tối ưu `animateDpAsState` bên trong `ModernCarouselCard` (Compose) để chỉ chạy animation khi thẻ đang focus hoặc đang expand, sửa giật khi mở rộng thẻ Collection Folder.
- **Hiện trạng trên `tet2`**: Trong commit `dc5ae5511`, `tet2` đã tái cấu trúc hoàn toàn `ModernHomeRows.kt` (chỉ còn 341 dòng) và thay toàn bộ hàng Compose `ModernCarouselCard` bằng **Android Native Leanback (`LeanbackModernRow.kt` + `LeanbackModernRowAdapter.kt`)** sử dụng `ValueAnimator` trực tiếp cho đúng view đang mở rộng.
- **Chiến lược giải quyết**: **Giữ nguyên 100% kiến trúc `tet2` (`ours`)** trong `ModernHomeRows.kt` (không phục hồi `ModernCarouselCard` cũ của Compose); đồng thời rà soát nhanh `LeanbackModernRowAdapter.kt` để xác nhận thẻ `CollectionFolder` không chạy `ValueAnimator` dư thừa cho các view không focus.
- **Báo cáo**: Ghi rõ lý do bỏ hunk Compose của `#5096` vì kiến trúc Leanback Native trên `tet2` đã giải quyết triệt để vấn đề hiệu năng ở tầng View gốc.

### 2. [ModernHomeHero.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeHero.kt) — PR `#5104` *(có nếu sync tới `upstream/dev`)*
- **Thay đổi từ `dev`**: Đổi `animateFloatAsState` sang `Animatable(0f)`, thêm trạng thái `releasingTrailer` + `retainedRequest` (`it.paused()`) + `HERO_TRAILER_HOLD_MS = 700L` / `HERO_TRAILER_RELEASE_DELAY_MS = 1000L` và `onSuccess = { loadedImageModel = target }` để giữ frame trailer tạm dừng cho tới khi backdrop mới tải xong rồi mới fade ra, triệt tiêu hiện tượng chớp nền cũ khi rời trailer.
- **Hiện trạng trên `tet2`**: `tet2` tùy chỉnh `val animationsEnabled = NuvioTheme.animationsEnabled` — khi tắt animation thì bỏ `Crossfade` (render thẳng `AsyncImage`) và dùng `snap<Float>()` thay vì `tween(480)`, đồng thời dùng `tween(280)` cho backdrop crossfade khi bật animation.
- **Chiến lược giải quyết**: **Hòa trộn nâng cấp (Lấy cơ chế mới tốt hơn của `#5104` + giữ nguyên công tắc `NuvioTheme.animationsEnabled` của `tet2`)**:
  - Áp dụng toàn bộ cơ chế `Animatable(0f)`, `releasingTrailer`, `retainedRequest`, `loadedImageModel` của PR `#5104` (tốt hơn rõ rệt khi bật hiệu ứng).
  - Bọc `animateTo(...)` với `if (animationsEnabled) tween(...) else snap()`, và giữ nhánh `if (animationsEnabled) Crossfade(...) else AsyncImage(...)` (có gắn `onSuccess = { loadedImageModel = target }` ở cả 2 nhánh để `snapshotFlow` không bao giờ bị timeout 700ms khi tắt animation!).
- **Báo cáo**: Liệt kê rõ phần nâng cấp giữ khung hình trailer từ `#5104` và phần bảo toàn chế độ tắt animation của `tet2`.

### 3. [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt) — PR `#5102`
- **Thay đổi từ `dev`**:
  - Thêm `allowSeasonAdvance: Boolean = true` vào `DetailReturnEpisodeFocusRequest`, `resolveReturnFocusStep(...)`, `MetaDetailsScreen(...)`.
  - Thêm trạng thái `returnEpisodeFocusDismissed` + hàm `dismissReturnEpisodeFocus()`, gọi khi người dùng chủ động đổi mùa ở `SeasonTabs` hoặc `onSeasonEdgeReached`.
  - Cô lập `rowEpisodeFocusRequesters` theo từng mùa trong `AnimatedContent` khi hàng mùa cũ đang animate-out.
- **Hiện trạng trên `tet2`**: Có hệ thống bảo vệ focus tùy chỉnh rất chặt (`DETAIL-NAV-02..04`): `hasUnresolvedEpisodeReturnRequest`, `hasPendingEpisodeFocusLock`, `shouldBlockSecondarySectionRestore(...)`, `onPeopleNavigateUp`, `episodesRowEntryFocusNonce`, `seasonFocusRequesters`, và `EpisodesRow` chạy trên `LeanbackNativeRow`.
- **Chiến lược giải quyết**: **Hòa trộn toàn diện + vá bẫy ngữ nghĩa ẩn**:
  - Giữ toàn bộ hệ thống tùy chỉnh của `tet2` (`hasPendingEpisodeFocusLock`, `shouldBlockSecondarySectionRestore`, `onPeopleNavigateUp`, `episodesRowEntryFocusNonce`, Leanback props).
  - Nhận đầy đủ cải tiến của PR `#5102`: `allowSeasonAdvance`, `returnEpisodeFocusDismissed`, `dismissReturnEpisodeFocus()` tại `SeasonTabs.onSeasonSelected` và `onSeasonEdgeReached`, cùng `rowEpisodeFocusRequesters` cho từng mùa.
  - **Vá bẫy tương tác ẩn quan trọng**: Cập nhật biểu thức `hasUnresolvedEpisodeReturnRequest` bổ sung điều kiện **`&& !returnEpisodeFocusDismissed`**!

> [!WARNING]
> **Rủi ro logic ẩn trên `MetaDetailsScreen.kt`**:
> Trên `tet2`, `hasUnresolvedEpisodeReturnRequest` đang kiểm tra `detailReturnEpisodeFocusRequest?.season != null && detailReturnEpisodeFocusRequest.episode != null && lastReturnFocusRestoreId == null`. Nếu nhận `dismissReturnEpisodeFocus()` từ `#5102` mà quên thêm `&& !returnEpisodeFocusDismissed`, thì khi người dùng chủ động chuyển mùa trước lúc restore xong, `hasPendingEpisodeFocusLock` có thể kẹt `true`, làm khóa toàn bộ `SeasonTabs`, `PeopleSectionTabs` và `CastSection`! Bắt buộc phải cập nhật điều kiện này và thêm unit test trong `DetailEpisodeReturnFocusPolicyTest.kt`.

### 4. [EpisodesSection.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/EpisodesSection.kt) — PR `#5102`
- **Thay đổi từ `dev`**:
  - Trong `SeasonTabs`: Khi focus lại tab đang chọn thì xóa `pendingSeason = null`; trong `LaunchedEffect(pendingSeason)` gọi `currentOnSeasonSelected(target)` thay vì closure cũ `onSeasonSelected(target)` (tránh stale lambda sau khi recompose!).
  - Trong `EpisodesRow`: Chỉ `retainAll(episodeIds)` khi `isInteractive == true`, và gọi `onRestoreFocusHandled()` cuối `LaunchedEffect(restoreFocusToken, ...)`.
- **Hiện trạng trên `tet2`**:
  - `SeasonTabs`: Giữ cấu trúc giống upstream + tùy chỉnh `animationsEnabled` cho `seasonBringIntoViewSpec` và `seasonFocusRequesters`.
  - `EpisodesRow`: Đã chuyển sang **`LeanbackNativeRow`** (không dùng Compose `LazyRow` hay map `episodeFocusRequesters` để gắn lên từng card nữa; `onRestoreFocusHandled()` đã được kích hoạt có điều kiện sau khi `vh.itemView.hasFocus()` xác nhận thật hoặc sau `EPISODE_RESTORE_FALLBACK_MS`).
- **Chiến lược giải quyết**:
  - Hunk `SeasonTabs`: **Nhận 100% bản sửa lỗi từ `#5102`** (`else if (pendingSeason != null) { pendingSeason = null }` và `currentOnSeasonSelected(target)`), giữ nguyên `seasonBringIntoViewSpec` theo `animationsEnabled` của `tet2`.
  - Hunk `EpisodesRow`: **Giữ nguyên kiến trúc `LeanbackNativeRow` của `tet2`** (không chèn `onRestoreFocusHandled()` sớm làm phá vỡ cơ chế xác nhận `vh.itemView.hasFocus()` 40 frames của `tet2`), đồng thời kiểm tra đảm bảo khi `isInteractive == false` (hàng mùa cũ đang animate-out) thì `LeanbackNativeRow` không bắn callback khôi phục/chuyển mùa nhầm.

### 5. [DiagnosticsCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DiagnosticsCard.kt) — PR `#5094`
- **Thay đổi từ `dev`**: Import `DolbyVisionMetadataFormatter`, bổ sung kiểm tra `diagnostics.dvEnhancementLayer != null || diagnostics.dvCmVersion != null` vào `dvContentPlayed`, và hiển thị Source Profile định dạng mới kèm MEL/FEL & CMv2.9/CMv4.0 qua `DolbyVisionMetadataFormatter.formatDiagnosticsSourceProfile(...)`.
- **Hiện trạng trên `tet2`**: Chỉ khác duy nhất 2 dòng xóa import thừa (`BorderStroke`, `DolbyVisionCodecFallback`), nằm sát ngay dòng thêm `import com.nuvio.tv.core.player.DolbyVisionMetadataFormatter`.
- **Chiến lược giải quyết**: **Nhận 100% tính năng hiển thị RPU mới từ `#5094`**, đồng thời giữ imports sạch (không đưa lại `BorderStroke` hay `DolbyVisionCodecFallback` thừa).

### 6. [DetailSeasonSelectionTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/detail/DetailSeasonSelectionTest.kt) — PR `#5102`
- **Thay đổi từ `dev`**: Thêm 2 unit test cho trường hợp `allowWaitForSeasonAdvance = false`.
- **Hiện trạng trên `tet2`**: Có các unit test bổ sung ở cuối file ngay trước `private fun step(...)`.
- **Chiến lược giải quyết**: **Gộp cả hai** — giữ nguyên toàn bộ test của `tet2` và nối thêm 2 test mới từ `#5102`.

---

## 🔍 4. Kiểm Toán 16 Tệp Auto-Merge Giao Cắt & Thành Phần Native

Dù Git không báo conflict văn bản, bắt buộc kiểm tra ngữ nghĩa toàn bộ **16 tệp giao cắt** sau ngay sau khi merge:

| Nhóm | Tệp giao cắt | Điểm bắt buộc kiểm toán |
| :--- | :--- | :--- |
| **Native C++ & DV RPU (`#5094`)** | `app/src/main/cpp/dovi_bridge.cpp`, `DolbyVisionMatroskaTransformer.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerUiState.kt` | Đã xác minh trước: `DV7/libdovi/android-*/include/libdovi/rpu_parser.h` **đã có sẵn** `dovi_rpu_get_header`, `el_type`, `dovi_rpu_get_vdr_dm_data`, `level254`. Cần xác minh thêm chữ ký constructor `DolbyVisionExtractorsFactory` trong `DolbyVisionLevel5SanitizationTest.kt` và `TrackSelectionInvestigationTest.kt` (có tham số mới có default hay cần cập nhật test), và kiểm tra `PlayerRuntimeController*` không làm mất logic TTS / MPV / LiveTV / IEC của `tet2`. |
| **DataStore Diagnostics (`#5090`)** | `PlayerSettingsDataStore.kt`, `ProfileDataStoreFactory.kt` | Xác nhận `DIAGNOSTICS_FEATURE = "playback_diagnostics"` hoạt động song song sạch sẽ với các DataStore custom trên `tet2` (TorrServer, LiveTV, TTS, StreamBadge...) và không phá vỡ backup/migration/xóa profile trong `ProfileDataStoreFactory.kt`. |
| **Navigation (`#5102`)** | `NuvioNavHost.kt`, `Screen.kt` | Kiểm tra tất cả callsite gọi `Screen.Detail.createRoute(...)` và `navArgument("returnFocusAllowSeasonAdvance")` trên `tet2` (bao gồm các luồng LiveTV/Collection/Home tùy chỉnh nếu có), tránh thiếu tham số hoặc mismatch route. |
| **Enricher & Pause (`#5076`, `#5078`)** | `MetaPreviewEnricher.kt`, `PauseOverlay.kt` | Kiểm tra `MetaPreviewEnricher` vẫn giữ tối ưu `append_to_response` / cache của `tet2`; kiểm tra `PauseOverlay` giữ gọn import sạch và `dedupeCastForPause` chạy đúng với danh sách diễn viên từ TMDB/Addon. |
| **Ngôn ngữ (`#5066`, `#5085`, `#5086`, `#5092`, `#5094`)** | `values/strings.xml`, `values-vi/strings.xml`, `values-fr/strings.xml`, `values-iw/strings.xml`, `values-sk/strings.xml` | Bảo toàn 100% chuỗi custom của `tet2` (Live TV, TTS, TorrServer, Leanback, `app_name`), không để trùng key XML gây lỗi AAPT2; bổ sung bản dịch tiếng Việt cho key mới `stream_info_dolby_vision` vào `values-vi/strings.xml` nếu thiếu. |

---

## 🗺️ 5. Chuỗi Phụ Thuộc & Lộ Trình Thực Thi Theo Phase

```mermaid
flowchart TD
    P1["Phase 1: Sao lưu backup-tet2-before-merge-20261208 & khởi tạo merge --no-commit"] --> P2["Phase 2: Phẫu thuật 6 tệp CONFLICT (Detail, Home, Diagnostics, Test)"]
    P2 --> P3["Phase 3: Kiểm toán 16 tệp Auto-merge + vá bẫy ngữ nghĩa (DV, DataStore, Nav, i18n)"]
    P3 --> P4["Phase 4: Biên dịch đa biến thể (Kotlin + NDK C++ dovi_bridge) & Chạy Unit Tests"]
    P4 --> P5["Phase 5: Hoàn tất Merge Commit & Xuất Báo Cáo Chi Tiết"]
```

### Phase 1: Sao Lưu An Toàn & Khởi Tạo Merge (`SYNC1208-01`)
- Tạo nhánh sao lưu `backup-tet2-before-merge-20261208` tại `HEAD` (`b097e3df8`).
- Đồng bộ nhánh `dev` cục bộ lên mốc đã chọn (`upstream/dev` `638f24ad0` — hoặc `origin/dev` `35c340214` nếu người dùng chỉ định).
- Thực thi `git merge --no-commit --no-ff upstream/dev` và xác nhận danh sách conflict khớp đúng 6 tệp đã phân tích.

### Phase 2: Phẫu Thuật Giải Quyết 6 Tệp Xung Đột Trực Tiếp (`SYNC1208-02` → `SYNC1208-04`)
- **SYNC1208-02 (Detail & Focus)**: Giải quyết `MetaDetailsScreen.kt`, `EpisodesSection.kt`, `DetailSeasonSelectionTest.kt` (tích hợp `#5102` + giữ khóa `hasPendingEpisodeFocusLock` & `LeanbackNativeRow` + thêm điều kiện `&& !returnEpisodeFocusDismissed` + bổ sung test khóa focus khi dismissed vào `DetailEpisodeReturnFocusPolicyTest.kt`).
- **SYNC1208-03 (Home UI)**: Giải quyết `ModernHomeRows.kt` (giữ kiến trúc Leanback Native `tet2` + rà soát `LeanbackModernRowAdapter.kt`) và `ModernHomeHero.kt` (áp dụng cơ chế `Animatable`/`releasingTrailer`/`retainedRequest` của `#5104` có tôn trọng `NuvioTheme.animationsEnabled` ở cả 2 nhánh).
- **SYNC1208-04 (Diagnostics)**: Giải quyết `DiagnosticsCard.kt` (nhận hiển thị RPU MEL/FEL & CMv2.9/CMv4.0 của `#5094`, giữ imports gọn).

### Phase 3: Kiểm Toán 16 Tệp Auto-Merge & Độ Tương Thích (`SYNC1208-05` → `SYNC1208-06`)
- **SYNC1208-05 (Player, DV RPU, DataStore, Nav)**: Kiểm toán `dovi_bridge.cpp`, `DolbyVision*`, `MatroskaExtractor.java`, `PlayerRuntimeController*`, `PlayerUiState.kt`, `PlayerSettingsDataStore.kt`, `ProfileDataStoreFactory.kt`, `NuvioNavHost.kt`, `Screen.kt`, `MetaPreviewEnricher.kt`, `PauseOverlay.kt`, và cập nhật callsite test nếu chữ ký thay đổi.
- **SYNC1208-06 (Resources & i18n)**: Kiểm tra toàn bộ `values*/strings.xml`, khử trùng lặp XML key, bảo toàn chuỗi custom `tet2` và bổ sung `stream_info_dolby_vision` tiếng Việt.

### Phase 4: Kiểm Chứng Tự Động & Thủ Công (`SYNC1208-07` → `SYNC1208-08`)
- **SYNC1208-07 (Unit Tests)**: Chạy toàn bộ test mới & test giao cắt trên `:app:testFullDebugUnitTest`:
  - `com.nuvio.tv.core.debrid.TorboxFileSelectorTest`
  - `com.nuvio.tv.core.player.DolbyVisionRpuMetadataTest`
  - `com.nuvio.tv.core.player.DolbyVisionLevel5SanitizationTest`
  - `com.nuvio.tv.core.player.dvmkv.MatroskaDolbyVisionRpuPeekTest`
  - `com.nuvio.tv.core.tmdb.MetaPreviewEnricherTest`
  - `com.nuvio.tv.data.local.PlayerSettingsDiagnosticsIsolationTest`
  - `com.nuvio.tv.data.repository.MetaRepositorySeriesEpisodeFallbackTest`
  - `com.nuvio.tv.ui.screens.detail.*` (bao gồm `DetailSeasonSelectionTest` & `DetailEpisodeReturnFocusPolicyTest`)
  - `com.nuvio.tv.ui.screens.player.PauseCastMergeTest`
  - `com.nuvio.tv.ui.screens.player.autosync.AutoSyncActivityPlateauTest`
  - `com.nuvio.tv.ui.screens.player.TrackSelectionInvestigationTest`
- **SYNC1208-08 (Build Đa Biến Thể & NDK)**:
  - Chạy `:app:compileFullDebugKotlin`, `:app:compilePlaystoreDebugKotlin` và `:app:externalNativeBuildFullDebug` (hoặc `:app:assembleFullDebug`) để xác nhận `dovi_bridge.cpp` biên dịch thành công cùng `libdovi.a` không cảnh báo lỗi và AAPT2 merge resources sạch 100%.

### Phase 5: Hoàn Tất & Báo Cáo Chi Tiết (`SYNC1208-09`)
- Tạo merge commit sạch trên `tet2`.
- Xuất **Báo cáo chi tiết sau đồng bộ** nêu rõ từng nhóm:
  1. Danh sách 15 PR đã hợp nhất.
  2. Từng tùy chỉnh `tet2` đã giữ nguyên 100%.
  3. Từng vị trí đã nâng cấp/thay thế bằng code mới tốt hơn từ `dev` (kèm lý do kỹ thuật & ảnh hưởng).
  4. Từng điểm rủi ro ẩn đã phát hiện và phòng ngừa.
  5. Kết quả kiểm thử tự động & danh sách kịch bản kiểm thử thủ công trên TV (thoát tập cuối mùa + đổi mùa; rời Hero trailer khi bật/tắt animation; mở Stream Info/Diagnostics với file DV MEL/FEL; mở Pause screen xem hàng Cast).

---

## 🧪 6. Danh Sách Kiểm Thử Thủ Công Trên Thiết Bị TV (Sau Khi Build)

- [ ] **Detail Focus (`#5102` + custom `tet2`)**: Mở phim bộ nhiều mùa → phát tập cuối mùa (hoặc từ Continue Watching) → nhấn Back về Detail → lập tức bấm lên `SeasonTabs` đổi mùa khác → xác nhận focus không bị kéo giật ngược lại mùa cũ và không bị kẹt khóa `PeopleSectionTabs`/`CastSection`.
- [ ] **Home Hero Trailer (`#5104` + custom `tet2`)**: Kiểm tra chuyển mục khi trailer Hero đang phát ở cả 2 chế độ **Bật hiệu ứng** (trailer giữ khung hình mượt tới khi backdrop mới hiện, không nháy nền cũ) và **Tắt hiệu ứng** (`animationsEnabled = false`, chuyển tức thì không khựng 700ms).
- [ ] **Dolby Vision RPU (`#5094`)**: Phát nội dung Dolby Vision (Profile 7 MEL/FEL hoặc Profile 8) → kiểm tra **Stream Info Overlay** hiện đúng dòng `Dolby Vision` kèm profile/MEL/FEL/CM và mục **Diagnostics** trong Cài đặt hiển thị đúng thông tin.
- [ ] **Pause Cast (`#5078`)**: Tạm dừng phim có diễn viên/đạo diễn kiêm nhiều vai → kiểm tra mỗi người chỉ xuất hiện 1 lần trong hàng Cast.
- [ ] **Collection Folder Expand (`tet2` Leanback Native)**: Di chuyển nhanh qua các thẻ Collection Folder trên Home Modern → xác nhận mở rộng mượt, không giật.
