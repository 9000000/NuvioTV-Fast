# Kế Hoạch Đồng Bộ `upstream/dev` Vào Nhánh `tet2` (02/12/2026 — Đợt 2: `b1ee225d5` → `f03b74c75`)

> [!IMPORTANT]
> **Phạm vi đồng bộ**:
> - Đợt sync sáng ngày 02/12/2026 (`426f3c8ec`) đã hợp nhất `upstream/dev` đến mốc `b1ee225d5`.
> - Từ `b1ee225d5` đến hiện tại (`22:06 02/12/2026`), `upstream/dev` (`NuvioMedia/NuvioTV`) và `origin/dev` đều đã tiến thêm **31 commit (11 Pull Request)** mới tới `f03b74c75`, tác động lên **46 tệp** (`+2293 / -222` dòng).
> - Lưu ý: Nhánh `dev` cục bộ hiện đang dừng ở `47a35629b` (tụt 60 commit sau `upstream/dev`, 0 commit riêng). Kế hoạch này sẽ fast-forward `dev` cục bộ lên `f03b74c75` và hợp nhất `upstream/dev` (`f03b74c75`) vào `tet2`.
>
> **Nguyên tắc bất di bất dịch**:
> 1. **Giữ nguyên 100%** mọi tính năng và tùy chỉnh riêng của nhánh `tet2` (Live TV & ClearKey DRM, `LeanbackNativeRow`, `NuvioExoPlayerPerformanceHelper`, `IptvHeaderProvider`, TTS Anh → Việt offline & Auto Stereo 2.0, `NuvioTheme.animationsEnabled`, Playback Stats HUD, TorrServer, `posterFocusRing`, `nuvioCardDepth`, `nuvioOffscreenStrategy`, TV-safe single-thread `AutomaticSubtitleSync` + `skipTailProbe`).
> 2. **Nâng cấp/thay thế có kiểm soát** ở những điểm code mới của `upstream/dev` tối ưu hơn hoặc sửa lỗi gốc rễ tốt hơn (`LightweightCard` cho `GridContentCard`, `User-Agent` fallback 428/403 cho ExoPlayer/MPV/Subtitles, hỗ trợ phụ đề đóng gói `.zip` theo mùa/tập, `c2.mtk.*` placeholder surface gate, xử lý pause khi ExoPlayer đang buffering, lọc `NextUp` khi có tập cũ dở dang).
> 3. **Báo cáo chi tiết** từng tệp xung đột, từng điểm thay thế/hòa trộn và bằng chứng build/test đầy đủ.

---

## 1. Hiện Trạng Khảo Sát (Discovery & Terrain Analysis)

- **Nhánh hiện tại**: `tet2` tại `cbb846250` (tag `v1.8.5`, đồng bộ `origin/tet2`, working tree sạch).
- **Merge-base hiện tại**: `b1ee225d5` — *Merge pull request #4700 from kernexshadow/perf/mkv-cues-read* (02/12/2026 02:49 +0100).
- **HEAD mới của `upstream/dev` & `origin/dev`**: `f03b74c75` — *Merge pull request #4996 from scheperr/dev* (02/12/2026 15:49 +0100).
- **Nhánh `backup-tet2-before-merge-20261202`**: Đã tồn tại ở `6568a8b2f` (từ đợt trước), nên đợt này **phải** tạo nhánh backup tên mới là `backup-tet2-before-merge-20261202-r2` tại `cbb846250`.
- **Kết quả mô phỏng hợp nhất read-only (`git merge-tree --write-tree HEAD upstream/dev`)**:
  - **10 tệp `CONFLICT` trực tiếp**: `1` `modify/delete` (`ContentCard.kt`) + `9` `content` (`GridContentCard.kt`, `LightweightCard.kt`, `HomeViewModel.kt`, `NuvioMpvSurfaceView.kt`, `PlayerPlaybackNetworking.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`, `PlayerScreen.kt`, `AutomaticSubtitleSync.kt`, `values-vi/strings.xml`).
  - **18 tệp auto-merge có giao cắt với tùy chỉnh `tet2`**: Cần kiểm toán thủ công từng tệp để bảo đảm không mất logic `tet2` hoặc phát sinh lỗi ngầm.
  - **18 tệp thuần `upstream/dev`** (giống hệt nhau giữa `tet2` và `b1ee225d5`, bao gồm 8 bộ unit test mới/cập nhật): Nhận sạch 100%.

---

## 2. Đánh Giá Toàn Bộ 11 PR Mới Từ `upstream/dev` (`b1ee225d5..f03b74c75`)

| PR / Commit | Nội dung cải tiến từ `upstream/dev` | Tác động lên `tet2` | Quyết định xử lý (Giữ / Thay thế / Hòa trộn) |
|---|---|---|---|
| **#4984** (`6e2d28407`) | Giữ ý định tạm dừng khi nhấn Pause lúc ExoPlayer đang rebuffering (`OnSetPlaybackPaused`, `isExoBufferingWithPlayIntent`) | Conflict tại `PlayerScreen.kt`; auto-merge tại `PlayerUiState.kt`, `Initialization.kt`, `Lifecycle.kt`, `PlaybackEvents.kt` | **Nhận 100% + Hòa trộn `PlayerScreen.kt`**: Giữ `label` nút Play/Pause của `tet2`, cập nhật `label` theo `canPause` cho khớp icon; giữ `publishPartyPlayback` & `showTtsOverlay` |
| **#4980** (`9481456ad`) | Cập nhật 6 chuỗi Tiếng Việt mới & bỏ dấu chấm cuối câu ở `layout_blur_unwatched` / `layout_expand_poster` | **CONFLICT** tại `values-vi/strings.xml` (do `tet2` đã tự thêm 6 key này ở vị trí khác trong đợt trước) | **Hòa trộn chống trùng key**: Chỉ giữ **1 bản duy nhất** cho mỗi key (tránh lỗi AAPT2 duplicate resource), nhận chuẩn bỏ dấu `.` của upstream |
| **#4979** (`f0a14f412`) | Cập nhật chuỗi tiếng Pháp (`values-fr/strings.xml`) | Auto-merge sạch | **Nhận 100%** |
| **#4990** (`2e41d5be7`) | Tắt collection hero video sau khi phát xong | Auto-merge tại `ModernHomeContent.kt` | **Nhận 100%** + rà soát tương tác với `Hero` / `Trailer` của `tet2` |
| **#4992** (`191e1850b`) | Giảm tải khởi động trong `MetaMapper.kt` và `MdbListRatingsClient.kt` | Thuần upstream, merge sạch 100% | **Nhận 100%** (tối ưu hiệu năng khởi động) |
| **#4994** (`08e810df4`) | Dùng `LightweightCard` thay `tv-material Card` cho Classic & Grid cards, thêm `focusedScale` | **CONFLICT** tại `ContentCard.kt` (đã xóa ở `tet2`), `GridContentCard.kt`, `LightweightCard.kt` | **Thay thế có kiểm soát & Hòa trộn**: Giữ xóa `ContentCard.kt` (do `tet2` dùng `LeanbackNativeRow` trong `CatalogRowSection`); nâng cấp `GridContentCard` dùng `LightweightCard` + giữ `posterFocusRing`, `nuvioCardDepth`, `nuvioOffscreenStrategy`, `LocalAlwaysBackdropWithLogo`, `NuvioTheme.animationsEnabled` |
| **#4854** (`9d88be550`) | Không để tiến độ xem dở cũ (stale resume) che khuất Next Up mới hơn (`nextUpFromFurthestEpisode`) | **CONFLICT** tại `HomeViewModel.kt`; auto-merge tại `HomeViewModelContinueWatching.kt`; thuần upstream `ContinueWatchingNextUpReconciliation.kt` | **Nhận 100% + Hòa trộn `HomeViewModel.kt`**: Truyền `nextUpFromFurthestEpisode` từ `layoutPreferenceDataStore` (đã có sẵn trong `HomeViewModel`) |
| **#4928** (`01959fd5a`) | Tự động fallback `User-Agent` (`NuvioPlayer/1.0`) khi bị HTTP `428`/`403` với UA trình duyệt trên ExoPlayer, MPV, Subtitle & Chapters | **CONFLICT** tại `PlayerPlaybackNetworking.kt`, `NuvioMpvSurfaceView.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`; auto-merge `MatroskaChapterLoader.kt`, `Mpv.kt`, `MpvEvents.kt`, `PlaybackEvents.kt` | **Hòa trộn bảo vệ IPTV + Perf**: Tích hợp `UserAgentFallbackInterceptor` & `extractMpvUserAgentAndHeaders`, đồng thời giữ trọn `IptvHeaderProvider.mergeWithDefaults`, `NuvioExoPlayerPerformanceHelper`, S3/R2 `Authorization` guard & `canReusePrewarmFor` |
| **#4963** (`1f039d5f2`) | Giải nén & chọn đúng phụ đề theo mùa/tập khi addon trả về file `.zip` (`SubtitleDownloadBody`, `SubtitleEpisode`) | **CONFLICT** tại `AutomaticSubtitleSync.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`; auto-merge 6 tệp khác | **Hòa trộn TV-safe**: Nối `episode: SubtitleEpisode?` xuyên suốt `AutomaticSubtitleSync` nhưng giữ nguyên single-thread `autoSyncDispatcher` + `skipTailProbe` của `tet2`; dùng `SubtitleDownloadBody.decode(...)` tốt hơn |
| **#4919** (`32ac846ec`) | Chặn bộ giải mã `c2.mtk.*` khởi tạo codec trên placeholder/detached surface khi chưa có `SurfaceView` thật (`HardwareVideoStartupGate`) | Auto-merge tại `HardwareVideoDecoderSelector.kt`, `Initialization.kt`, `Observers.kt`, `RuntimeController.kt` | **Nhận 100%** + rà soát tương tác với `isInBackground` & `NuvioExoPlayerPerformanceHelper` của `tet2` |
| **#4996** (`f03b74c75`) | Cập nhật chuỗi tiếng Hà Lan (`values-nl/strings.xml`) | Auto-merge sạch | **Nhận 100%** |

---

## 3. Phân Tích Rủi Ro & Chiến Lược Phẫu Thuật 10 Tệp Xung Đột

> [!WARNING]
> **Rủi ro #1 (Cao — `PlayerPlaybackNetworking.kt` & `NuvioMpvSurfaceView.kt`)**:
> Cả `tet2` và PR #4928 đều can thiệp sâu vào pipeline HTTP/Header:
> - `tet2` dùng `IptvHeaderProvider.mergeWithDefaults(...)` cho luồng Live TV/IPTV có headers rỗng, lọc header `Authorization` cho URL S3/R2 presigned, và áp dụng `NuvioExoPlayerPerformanceHelper.applyNetworkOptimizations(...)`.
> - PR #4928 thêm `UserAgentFallbackInterceptor` và bắt buộc qua test `UserAgentFallbackTest` (trong đó có case `proxyHeaders network interceptor does not overwrite fallback user agent on retry`) và `PlaybackNetworkingSslVerificationTest` (lọc bỏ `UserAgentFallbackInterceptor` khi tìm SSL fallback interceptor).
> **Cách xử lý**:
> 1. Trong `PlayerPlaybackNetworking.kt`:
>    - Giữ `userAgentFallbackInterceptor` trên `playbackHttpClient` (đứng trước SSL fallback interceptor) và loại bỏ nó trong `withHttp2On403Fallback`.
>    - Trong network interceptor của `createHttpClient`: giữ nguyên S3/R2 presigned sanitizer + `NuvioExoPlayerPerformanceHelper.applyNetworkOptimizations(it)` + `IptvHeaderProvider.mergeWithDefaults` + `LoggingDataSourceFactory` + `canReusePrewarmFor`; đồng thời thêm kiểm tra `val usingFallbackUa = request.tag(FallbackUserAgentTag::class.java) != null` để không bao giờ ghi đè `User-Agent` khi đang retry fallback UA.
> 2. Trong `NuvioMpvSurfaceView.kt`:
>    - Trong `applyHeaders(headers)`: tính `effectiveHeaders = if (headers.isEmpty()) IptvHeaderProvider.mergeWithDefaults(requestedMediaUrl ?: "", headers) else headers` trước, sau đó mới truyền `effectiveHeaders` vào `extractMpvUserAgentAndHeaders(effectiveHeaders)` của upstream. Như vậy cả IPTV auto-headers (`Dalvik/2.1.0` + `Referer`) lẫn cơ chế retry UA của PR #4928 đều hoạt động không trùng lặp `User-Agent`.

> [!WARNING]
> **Rủi ro #2 (Cao — `ContentCard.kt`, `GridContentCard.kt` & `LightweightCard.kt`)**:
> - `ContentCard.kt` đã bị xóa chủ đích trên `tet2` (`d3ea5350b`) vì các hàng ngang Home/Search dùng `LeanbackNativeRow` (`LeanbackCardView`) trong `CatalogRowSection.kt`. Không khôi phục `ContentCard.kt` (`git rm`).
> - `GridContentCard.kt` (đang dùng ở `GridHomeContent.kt` và `LibraryScreen.kt`) sẽ được nâng cấp thay `androidx.tv.material3.Card` bằng `LightweightCard` của PR #4994 để giảm recomposition khi di chuyển focus trên TV.
> **Cách xử lý**:
> - Trong `LightweightCard.kt`: giữ tối ưu của `tet2` (`zIndex` không dùng `animateFloatAsState`, guard cho `CardGlowElement`, bỏ `Box(graphicsLayer { alpha = 1f })` thừa), bổ sung tham số `focusedScale: Float = 1f` từ PR #4994; chỉ tạo `animateFloatAsState` và `.graphicsLayer { scaleX = ...; scaleY = ... }` khi `focusedScale != 1f && NuvioTheme.animationsEnabled` (với `ContinueWatchingSection` giữ nguyên 0 chi phí vì `focusedScale == 1f`, còn khi tắt animation toàn cục thì không scale giật khung).
> - Trong `GridContentCard.kt`: đổi `Card(...)` → `LightweightCard(...)`, giữ nguyên toàn bộ `posterFocusRing`, `nuvioCardDepth`, `nuvioOffscreenStrategy`, `LocalAlwaysBackdropWithLogo`, `imageCrossfade: Boolean = false`, và truyền `focusedScale = if (animationsEnabled) posterCardStyle.focusedScale else 1f` (gỡ block `animatedCardScale` / `graphicsLayer` dư thừa ở ngoài vì `LightweightCard` đã xử lý).

> [!CAUTION]
> **Rủi ro #3 (Cao — `app/src/main/res/values-vi/strings.xml`)**:
> 6 chuỗi mới của PR #4980 (`sub_show_only_preferred_languages_needs_language`, `subtitle_no_subtitles_found`, `update_optimized_install_title`, `update_optimized_install_message`, `update_optimized_install_message_reopens`, `update_use_system_installer`) đã được thêm sẵn ở vị trí khác trong `tet2` (`lines 990, 2145, 2729-2732`). Nếu chấp nhận thêm hunks của upstream ở vị trí cũ mà không xóa bản trùng, **AAPT2 sẽ báo lỗi build ngay lập tức vì trùng `<string name="...">`**.
> **Cách xử lý**: Giải conflict chỉ giữ đúng **1 bản dịch Tiếng Việt tự nhiên và chính xác nhất** cho mỗi key, áp dụng xóa dấu `.` ở `layout_blur_unwatched` & `layout_expand_poster`, và chạy script quét 0 khóa XML trùng trên toàn bộ `app/src/main/res/values*/strings*.xml`.

> [!IMPORTANT]
> **Rủi ro #4 (Trung bình — `AutomaticSubtitleSync.kt` & `PlayerRuntimeControllerAutomaticSubtitleSync.kt`)**:
> `tet2` tách `findTimelineRetime` → `findTimelineRetimeOnWorker` chạy trên `autoSyncDispatcher` đơn luồng nền kèm `skipTailProbe: Boolean = false`, đồng thời `PlayerRuntimeControllerAutomaticSubtitleSync.kt` (auto-merge) truyền `episode = playingSubtitleEpisode()` vào `findTimelineRetime`.
> **Cách xử lý**:
> - Giữ nguyên `autoSyncDispatcher` đơn luồng ưu tiên thấp và `skipTailProbe` của `tet2`.
> - Thêm `episode: SubtitleEpisode? = null` vào `findTimelineRetime`, chuyển tiếp `episode = episode` vào `findTimelineRetimeOnWorker` và tất cả các lời gọi `loadSelectedSubtitle`, `downloadSubtitleBody`, `downloadSubtitleTextWithSingle429Retry`, `requestSubtitle`, `ParsedSubtitleCacheKey`.
> - Trong `validatedSubtitleBody`, bỏ nhánh kiểm tra `"\n...[truncated]"` đã lỗi thời theo PR #4963 vì `SubtitleDownloadBody` đã kiểm soát kích thước và giải nén ZIP chuẩn.

> [!IMPORTANT]
> **Rủi ro #5 (Thấp — `HomeViewModel.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`, `PlayerScreen.kt`)**:
> - `HomeViewModel.kt`: truyền thêm `nextUpFromFurthestEpisode = layoutPreferenceDataStore.nextUpFromFurthestEpisode.first()` vào `mergeContinueWatchingItems(...)` tại `line 906`.
> - `PlayerRuntimeControllerSubtitleTiming.kt`: giữ nguyên bỏ import thừa `IPv4FirstDns` và giữ `showTtsOverlay = false` của `tet2`; nhận `.addInterceptor(PlayerPlaybackNetworking.userAgentFallbackInterceptor)`, `playingSubtitleEpisode()`, `SubtitleArchiveException`, và `SubtitleDownloadBody.decode(...)`.
> - `PlayerScreen.kt`: nhận `PlayerEvent.OnSetPlaybackPaused` ở `KEYCODE_MEDIA_PLAY`/`PAUSE` và `val canPause = uiState.isPlaying || uiState.isExoBufferingWithPlayIntent`; cập nhật cả `label` (tùy chỉnh của `tet2`) dùng `canPause` để đồng bộ với icon Play/Pause.

---

## 4. Danh Sách Kiểm Toán 18 Tệp Auto-Merge Có Giao Cắt Với `tet2`

Sau khi `git merge --no-commit --no-ff upstream/dev`, bắt buộc đọc diff từng tệp sau để xác nhận không có lỗi ẩn hoặc mất tùy chỉnh `tet2`:

1. `HomeViewModelContinueWatching.kt` — Kiểm tra `nextUpFromFurthestEpisode` + `CompletedEpisodeSeed` khớp với cache/pipeline `tet2`.
2. `ModernHomeContent.kt` — Kiểm tra `onTrailerEndedLambda` / `stopHeroTrailer` với logic hero/trailer `tet2`.
3. `HardwareVideoDecoderSelector.kt` — Kiểm tra `HardwareVideoStartupGate` (`c2.mtk.*`) và chữ ký `HardwareFirstVideoRenderer`.
4. `MatroskaChapterLoader.kt` — Kiểm tra `userAgentFallbackInterceptor` không ảnh hưởng OkHttp4 (`playstore`) hay `tet2`.
5. `PlayerRuntimeController.kt` — Kiểm tra `@Volatile isInBackground` và các biến `mpvFallbackUserAgentRetried`, `mpvLastRequestedStartPositionMs`.
6. `PlayerRuntimeControllerAutomaticSubtitleSync.kt` — Kiểm tra truyền đủ cả `episode = playingSubtitleEpisode()` lẫn `skipTailProbe = skipTailProbe` trên cả 3 nhánh ExoPlayer / MPV / Libass.
7. `PlayerRuntimeControllerInitialization.kt` — Kiểm tra `isInBackgroundProvider` cho `HardwareFirstVideoRenderer`, `onEvents` cho `isExoBufferingWithPlayIntent` và `NuvioExoPlayerPerformanceHelper`.
8. `PlayerRuntimeControllerLifecycle.kt` — Kiểm tra `isExoBufferingWithPlayIntent = false` khi release.
9. `PlayerRuntimeControllerMpv.kt` — Kiểm tra `resolvePlaybackHeadersForUrl` tương tác sạch với `IptvHeaderProvider` & TTS/Audio/Metrics của `tet2`.
10. `PlayerRuntimeControllerObservers.kt` — Kiểm tra `Decision.ResetTimer` khi `isInBackground == true`.
11. `PlayerRuntimeControllerPlaybackEvents.kt` — Kiểm tra `tryMpvFallbackUserAgentRetry()` (cẩn thận không nuốt lỗi `consumePlaybackFailure` của `tet2`), `rememberFallbackUserAgentHost`, `subtitleCueTracker.updateTextWithTiming(...)` (TTS), và `OnSetPlaybackPaused` + `publishPartyPlayback`.
12. `PlayerRuntimeControllerTrackSelection.kt` — Kiểm tra `catch (e: SubtitleArchiveException)` ở nhánh phụ đề MPV.
13. `PlayerUiState.kt` — Kiểm tra `isExoBufferingWithPlayIntent` và `OnSetPlaybackPaused` cùng các state TTS/Stats HUD của `tet2`.
14. `PlayerViewModel.kt` — Kiểm tra truyền `controller.playingSubtitleEpisode()` vào `subtitleFileCache.cacheSubtitles(...)`.
15. `AudioSyncFallback.kt` — Kiểm tra truyền `runtime.playingSubtitleEpisode()`.
16. `StreamScreenViewModel.kt` — Kiểm tra truyền `SubtitleEpisode` khi cache phụ đề external player.
17. `res/values-fr/strings.xml` — Kiểm tra 0 duplicate key.
18. `res/values-nl/strings.xml` — Kiểm tra 0 duplicate key.

---

## 5. Chuỗi Phụ Thuộc & Lộ Trình Thực Thi (Phase-by-Phase Breakdown)

```mermaid
flowchart LR
    P1["Phase 1: Backup & Merge<br/>backup-tet2-before-merge-20261202-r2<br/>git merge --no-commit upstream/dev"] --> P2["Phase 2: Phẫu Thuật 10 Conflict<br/>Cards, Home, Networking, MPV,<br/>Subtitles, PlayerScreen, Vi Strings"]
    P2 --> P3["Phase 3: Kiểm Toán 18 File Auto-Merge<br/>& Quét Trùng XML / Conflict Marker"]
    P3 --> P4["Phase 4: Build Đa Flavor & Unit Tests<br/>FullDebug + PlaystoreDebug + All Tests"]
    P4 --> P5["Phase 5: Đóng Gói Commit & Báo Cáo<br/>Chi Tiết Từng Điểm Giữ / Thay Thế"]
```

### Phase 1: Tạo nhánh dự phòng, đồng bộ `dev` cục bộ & khởi tạo Merge
- Tạo nhánh `backup-tet2-before-merge-20261202-r2` tại `cbb846250`.
- Fast-forward nhánh `dev` cục bộ lên `upstream/dev` (`f03b74c75`) để `dev` cục bộ khớp hoàn toàn với `upstream/dev` & `origin/dev`.
- Chạy `git merge --no-commit --no-ff upstream/dev` trên `tet2`.

### Phase 2: Giải quyết 10 tệp Conflict theo đặc tả
- Xóa dứt điểm `ContentCard.kt` (`git rm`), nâng cấp `GridContentCard.kt` + `LightweightCard.kt` (giữ `NuvioTheme.animationsEnabled` & tối ưu `tet2`).
- Giải conflict `HomeViewModel.kt`, `NuvioMpvSurfaceView.kt`, `PlayerPlaybackNetworking.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`, `PlayerScreen.kt`, `AutomaticSubtitleSync.kt`.
- Giải conflict `app/src/main/res/values-vi/strings.xml` bảo đảm 0 khóa trùng lặp.

### Phase 3: Kiểm toán 18 tệp Auto-Merge & Vệ sinh tài nguyên
- Kiểm tra diff sau merge của tất cả 18 tệp auto-merge giao cắt (đặc biệt `PlayerRuntimeControllerAutomaticSubtitleSync.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerInitialization.kt`).
- Chạy script Python quét toàn bộ `app/src/main/res/values*/strings*.xml` kiểm tra **0 duplicate `<string>` name** và **0 conflict markers (`<<<<<<<`, `=======`, `>>>>>>>`)**.

### Phase 4: Kế Hoạch Kiểm Chứng (Verification Plan)
1. **Biên dịch tự động (Automated Build — cả 2 flavor)**:
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compileFullDebugJavaWithJavac :app:compilePlaystoreDebugKotlin :app:compileFullDebugUnitTestKotlin :app:mergeFullDebugResources`
2. **Unit Tests tự động (Automated Unit Tests)**:
   - Chạy bộ test cho toàn bộ các PR mới + module TTS/Player/Home:
     - `PlayerPlayPauseTest`
     - `UserAgentFallbackTest`
     - `PlaybackNetworkingSslVerificationTest`
     - `HardwareVideoDecoderSelectorTest`
     - `PlayerStallWatchdogPolicyTest`
     - `AutoSyncSubtitleHttpTest`
     - `SubtitleSeasonPackTest`
     - `ContinueWatchingNextUpReconciliationTest`
     - `com.nuvio.tv.core.tts.*` & `*Tts*`
   - Chạy toàn bộ suite `:app:testFullDebugUnitTest` để xác nhận 0 hồi quy.
3. **Kiểm tra thủ công trên Android TV (Manual Checklist)**:
   - **Grid Home & Library**: Di chuyển D-pad trên `GridContentCard` (bật & tắt Animations trong Settings) kiểm tra mượt, focus ring & card depth hiển thị đúng.
   - **Continue Watching**: Kiểm tra series có tập cũ dở dang không che mất Next Up mới hơn.
   - **ExoPlayer & MPV**: Kiểm tra nhấn Pause khi ExoPlayer đang buffering không tự chạy lại; kiểm tra stream trả 428/403 với UA trình duyệt tự fallback `NuvioPlayer/1.0`; kiểm tra Live TV IPTV (`Dalvik/2.1.0`) và ClearKey vẫn phát bình thường.
   - **Phụ đề & TTS**: Thử phụ đề addon dạng `.zip` (season pack) chọn đúng tập; kiểm tra AutoSync không làm lag video và TTS đọc phụ đề bình thường.

### Phase 5: Hoàn Tất Merge Commit & Báo Cáo Chi Tiết
- Kiểm tra `git status` & `git diff --cached` sạch sẽ.
- Đóng gói commit merge trên `tet2` (không tự động `git push` trừ khi người dùng yêu cầu).
- Xuất báo cáo chi tiết: mọi tùy chỉnh `tet2` đã giữ nguyên, mọi đoạn code mới thay thế/hòa trộn và lý do, kèm kết quả build & unit tests thực tế.

---

## 6. Bảng Phân Công Tác Vụ (Task Distribution)

| ID | Tác vụ | Phạm vi / Tệp | Phụ thuộc |
|---|---|---|---|
| `SYNC1202-R2-01` | Tạo `backup-tet2-before-merge-20261202-r2`, fast-forward `dev` cục bộ lên `f03b74c75`, chạy `git merge --no-commit --no-ff upstream/dev` | Git | Không |
| `SYNC1202-R2-02` | Giải conflict nhóm UI Card: giữ xóa `ContentCard.kt`, hòa trộn `LightweightCard.kt` & nâng cấp `GridContentCard.kt` | `ContentCard.kt`, `LightweightCard.kt`, `GridContentCard.kt` | `01` |
| `SYNC1202-R2-03` | Giải conflict nhóm Home: nhận `nextUpFromFurthestEpisode` trong `HomeViewModel.kt` | `HomeViewModel.kt` | `01` |
| `SYNC1202-R2-04` | Giải conflict nhóm Networking & MPV: hòa trộn `PlayerPlaybackNetworking.kt` & `NuvioMpvSurfaceView.kt` (giữ IPTV, S3/R2, Perf, thêm UA fallback) | `PlayerPlaybackNetworking.kt`, `NuvioMpvSurfaceView.kt` | `01` |
| `SYNC1202-R2-05` | Giải conflict nhóm Phụ đề & Player UI: `AutomaticSubtitleSync.kt`, `PlayerRuntimeControllerSubtitleTiming.kt`, `PlayerScreen.kt` | 3 tệp Player/Subtitle | `01` |
| `SYNC1202-R2-06` | Giải conflict `values-vi/strings.xml` chống trùng key & quét XML toàn bộ `res/values*` | `values-vi/strings.xml` | `01` |
| `SYNC1202-R2-07` | Kiểm toán toàn bộ 18 tệp auto-merge giao cắt với `tet2` (Home, `c2.mtk.*`, MPV, Exo buffering pause, ZIP AutoSync, TTS) | 18 tệp auto-merge | `02`–`06` |
| `SYNC1202-R2-08` | Biên dịch kiểm tra đa biến thể (`FullDebug`, `PlaystoreDebug`, `UnitTestKotlin`, `mergeFullDebugResources`) | Gradle | `07` |
| `SYNC1202-R2-09` | Chạy toàn bộ Unit Test liên quan & full suite `:app:testFullDebugUnitTest` | Gradle Test | `08` |
| `SYNC1202-R2-10` | Tạo commit merge sạch, cập nhật `task.md` và xuất báo cáo nghiệm thu chi tiết | Git / Báo cáo | `09` |
