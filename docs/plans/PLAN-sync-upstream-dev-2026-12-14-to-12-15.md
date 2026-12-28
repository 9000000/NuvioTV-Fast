# PLAN: Đồng bộ `upstream/dev` (14/12/2026 → 15/12/2026) sang nhánh `tet1`

> **Ngày lập kế hoạch**: 2026-12-15  
> **Nhánh hiện tại**: `tet1` (`f7b142e32` — *chore(build): use app/build.gradle.kts as single version source*)  
> **Nhánh đích đồng bộ**: `upstream/dev` (`7834d9328` — đã `git fetch` đồng bộ; hiện đồng nhất 100% với `origin/dev`, `git diff upstream/dev..origin/dev` rỗng)  
> **Mốc thời gian commit**: `c817f3fcb` (`2026-12-14 10:12 +0100`, tức `16:12 14/12/2026 +0700`) → `7834d9328` (`2026-12-14 21:27 +0100`, tức **`03:27 sáng 15/12/2026 +0700`**)  
> **Merge-base**: `e4e217839e5e208d989760db4714f687728b6f69` (điểm đồng bộ lần trước trong [PLAN-sync-upstream-dev-2026-12-13-to-12-14.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-sync-upstream-dev-2026-12-13-to-12-14.md))  
> **Quy mô thay đổi**: **7 PRs / 18 commits** (7 PR merge + 11 commits tính năng/sửa lỗi/i18n), **38 files changed**, **`+4,532 / -1,051` dòng**  
> **Kết quả mô phỏng `git merge-tree --write-tree --name-only HEAD upstream/dev`** (tree `498cf08627a9c35a05a7928b67294a974406918b`):
> - **5 file xung đột** (tổng cộng **17 conflict blocks**), toàn bộ đều thuộc cụm AutoSync / Sidecar Subtitles.
> - **7 file auto-merge có chồng lấn** (cả 2 nhánh đều sửa, không có conflict marker, cần rà soát ngữ nghĩa sau merge).
> - **3 điểm đồng bộ chéo ngoài conflict** (nguy cơ lỗi biên dịch hoặc lệch hành vi TTS/Revert nếu bỏ sót).
> - **Baseline diff budget hiện tại**: `PASSED` (`app/build.gradle.kts` `6/10`, `PlayerSettingsDataStore.kt` `32/40`, non-VI locale `0/0`, deleted src `0/0`).

---

## 1. Mục tiêu

1. Cập nhật đầy đủ **7 PRs / 18 commits** mới nhất từ `upstream/dev` (`e4e217839` → `7834d9328`) sang nhánh `tet1` bằng `git merge --no-commit --no-ff upstream/dev`.
2. Giải quyết sạch **5 file xung đột (17 hunks)** theo nguyên tắc **ưu tiên kiến trúc mới tốt hơn của upstream** (`AutoSyncProgressiveSession`, `AutoSyncLocalAlignment`, `ResolvedCacheKey` có content digest, `sidecarOriginal*`, `startPreparedSidecarSubtitle`, `invalidateAutomaticSubtitleSync*`) **nhưng giữ trọn 100% tối ưu riêng của fork** (worker nền 1 luồng `NuvioAutoSyncWorker`, giảm parallelism `2/1/1`, `skipTailProbe` cho TorrServer/LAN, `passesTvSanityGuard()`, `AutoSyncExtractorsFactory.markObservationComplete()`, `AUTOSYNC_PREFETCH_INITIAL_DELAY_MS`, O(log N) `sidecarCuePrefixMaxEndUs`, AC-3 5.1 TTS lookahead `lastSidecarTtsCueSignature`, mặc định AutoSync tắt).
3. Báo cáo chi tiết mọi hạng mục **Adopt Upstream / Thay thế**, **Keep Fork**, và **Hybrid**.
4. Kiểm chứng biên dịch đa flavor (`compilePlaystoreDebugKotlin`, `assembleFullDebug`), chạy bộ unit test AutoSync (cả mới và cũ), và đảm bảo `check-upstream-diff-budget.ps1` vẫn `PASSED`.

---

## 2. Tổng hợp 7 PR từ `upstream/dev` & Đánh giá Quyết định

| PR / Merge | Commits | Thời điểm (+0700) | Nội dung & Quy mô | Quyết định | Lý do chi tiết |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`#5222`**<br>`e7cad3792` | `823368ff8`, `6bef9fe63` | 14/12 16:41 | **Progressive embedded subtitle sync & local cut alignment**: Thêm [AutoSyncLocalAlignment.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncLocalAlignment.kt) (+541), [AutoSyncProgressivePolicy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncProgressivePolicy.kt) (+377), [AutoSyncProgressiveSession.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncProgressiveSession.kt) (+485); nâng cấp lớn `AutomaticSubtitleSync.kt`, `PlayerRuntimeControllerAutomaticSubtitleSync.kt`, `PlayerSidecarSubtitles.kt`, `AutoSyncSidecarBridge.kt`, `AutoSyncSyncedLabel.kt` (thêm trạng thái `PARTIAL`); **xóa toggle `aggressiveMode` / Thorough search**; thêm 4 file test mới + cập nhật 3 test cũ. | 🔵 **HYBRID** *(Xung đột chính)* | **Kiến trúc vượt trội**: áp dụng ngay bản match tự tin đầu tiên thay vì bắt chờ quét hết, tự nâng cấp ngầm nếu có bản tốt hơn (không ghi đè khi đang hiện cue), phát hiện cắt cảnh cục bộ (tối đa 4 đoạn, bán kính ±90s, thử lại tỷ lệ FPS chuẩn) và cache theo nội dung (`bodyDigest`). Cần **giữ và ghép** các chốt an toàn TV/TorrServer/TTS của fork vào pipeline progressive mới. |
| **`#5228`**<br>`9c7a9f2db` | `d83f482f0`, `4e7cf526e`, `fe7c89bce`, `9faf8ae43` | 14/12 19:00 | **Fix autosync compile & PR #4775 features**: Sửa import `SubtitleEpisode`, khôi phục stub `warmIndexedReferences()`, di chuyển tham số `episode`, sửa race dispatch sidecar (`CoroutineStart.LAZY` + `replaceLoadJob`), sửa bug mpv/scheduler/spinner/panel (`activeLibassAutoSyncTrackId`, `invalidateAutomaticSubtitleSyncUserIntent`/`Playback`, `AutoSyncState.PARTIAL`). | 🔵 **HYBRID** *(Đi kèm #5222)* | Sửa toàn bộ lỗi biên dịch và race condition thực tế của #5222, cần tích hợp đồng bộ cùng #5222. |
| **`#5221`**<br>`32b3eabe2` | `ffe25f5d9` *(author 13/12)* | 14/12 23:30 | **Animate sidebar sliding out** trong [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) (+26/-4): thêm `legacySidebarPresence` và `sidebarPresence` (`tween(520)`) cho `LegacySidebarScaffold` và `ModernSidebarScaffold` khi điều hướng từ root sang details. | 🟢 **Adopt Upstream** *(hoặc Hybrid 3A)* | Auto-merge sạch, **không chạm `FastNativeSidebarScaffold`**. Xem Quyết định #3 để tôn trọng `NuvioTheme.animationsEnabled` (Fast Mode). |
| **`#5227`**<br>`c817f3fcb` | `db29ec4a2` | 14/12 16:12 | Bản dịch tiếng Hà Lan (`values-nl/strings.xml` +73, `strings_ratings.xml` +1, `usenet_sources.xml` +87). | 🟢 **Adopt Upstream** *(auto-merge)* | Không xung đột, không tăng diff budget non-VI. |
| **`#5209`**<br>`61c89c1d4` | `1c8a8bc51` *(author 13/12)* | 14/12 17:25 | Bản dịch tiếng Ba Lan (`values-pl/strings.xml` +61, `usenet.xml` +124, `usenet_ranking.xml` +107, `usenet_sources.xml` +303). | 🟢 **Adopt Upstream** *(auto-merge)* | Không xung đột, không tăng diff budget non-VI (không đụng `values-pl/strings_dns.xml` của fork). |
| **`#5234`**<br>`f5e25d79c` | `ef76d23b0` | 15/12 03:27 | Thêm chuỗi FR `autosync_status_partial` trong `values-fr/strings.xml` (+1). | 🟢 **Adopt Upstream** *(auto-merge)* | Không xung đột, diff non-VI vẫn bằng 0. |
| **`#5230`**<br>`7834d9328` | `f169da803` | 15/12 03:27 | Thêm chuỗi `autosync_status_partial` cho EN (`values/strings.xml`: `"Partially synced"`) và VI (`values-vi/strings.xml`: `"Đã đồng bộ một phần"`). | 🟢 **Adopt Upstream** *(auto-merge)* | Auto-merge sạch, cả EN và VI đã khớp sẵn nhãn mới của #5222. |

> [!NOTE]
> Commit `7834d9328` có timestamp `2026-12-14 21:27 +0100`, tức **`03:27 ngày 15/12/2026` theo giờ Việt Nam (UTC+7)**. Không có commit nào mới hơn trên cả `upstream/dev` lẫn `origin/dev` sau khi `git fetch`.

---

## 3. Phân tích chi tiết 5 file xung đột (17 hunks) & Bảng Thay thế / Giữ nguyên

### 3.1. [PlayerRuntimeController.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt) — **1 conflict** (dòng 543–552)
- **Nội dung xung đột**:
  - Fork (`HEAD`): `sidecarCuePrefixMaxEndUs`, `originalSidecarSubtitleKey`, `originalSidecarTimedCues`.
  - Upstream: `sidecarOriginalTimedCues`, `sidecarOriginalSubtitleKey` (cùng mục đích lưu cues gốc chưa retime để tránh retime chồng khi nâng cấp nhiều lần).
- **Quyết định — 🔵 HYBRID (Adopt tên biến upstream, giữ hook O(log N) của fork)**:
  - **Giữ**: `internal var sidecarCuePrefixMaxEndUs: LongArray = LongArray(0)` (và setter `sidecarTimedCues` + `lastSidecarTtsCueSignature` nằm ngoài conflict).
  - **Thay thế**: dùng `sidecarOriginalTimedCues` và `sidecarOriginalSubtitleKey` của upstream thay cho `originalSidecarTimedCues` / `originalSidecarSubtitleKey` (xóa cặp biến trùng tên) để bám sát upstream và tránh lưu 2 bản tham chiếu trùng.
  - **Cập nhật chéo bắt buộc**: sửa 2 dòng đọc biến trong [SidecarCueIndex.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SidecarCueIndex.kt#L188-L189) (`revertSidecarAutoSyncTimeline()`).

### 3.2. [PlayerSidecarSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSidecarSubtitles.kt) — **2 conflicts** (dòng 116–122, 198–204)
- **Nội dung xung đột**: Trùng đúng cặp biến `originalSidecar*` vs `sidecarOriginal*` ở `stopSidecarAddonSubtitle` và `startSidecarAddonSubtitle`.
- **Quyết định — 🔵 HYBRID**:
  - Dùng `sidecarOriginalTimedCues` và `sidecarOriginalSubtitleKey` của upstream (được upstream xóa/gán đầy đủ hơn ở mọi nhánh lỗi/rỗng).
  - **Giữ nguyên 100%** các hook fork đã auto-merge: ẩn phụ đề khi bật TTS (`shouldHideVisualSubtitles`), `lastSidecarTtsCueSignature = null`, binary search `collectActiveSidecarCues(..., prefixMaxEndUs)`, `presentExoCues(merged)`, và `dispatchSidecarTtsLookaheadIfNeeded(...)`.
  - **Bổ sung quan trọng ở hàm mới `startPreparedSidecarSubtitle`** (thêm bởi upstream): reset `lastSidecarTtsCueSignature = null` ngay cạnh `lastSidecarCueSignature = null` để tránh TTS 5.1 lookahead bỏ sót câu khi chuyển từ sidecar rỗng/libass sang sidecar đã chuẩn bị sẵn.

### 3.3. [AutoSyncPreferences.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncPreferences.kt) — **2 conflicts** (dòng 33–39, 53–56)
- **Nội dung xung đột**:
  - Upstream PR `#5222` (`6bef9fe63`) **xóa bỏ** `KEY_AGGRESSIVE_MODE`, `_aggressiveMode`, `aggressiveMode`, `setAggressiveMode()` và xóa toggle tương ứng trong [AutoSyncSettingsItems.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AutoSyncSettingsItems.kt) (phần này auto-merge sạch).
  - Đồng thời, fork có mặc định `_enabled = false`, `_enabledState = false` (upstream là `true`).
- **Quyết định (chờ chốt mục #1 & #2 ở Phần 5)**:
  - **Khuyến nghị**: **Adopt upstream** phần xóa `aggressiveMode` (vì pipeline progressive mới tự động áp dụng match đầu tiên ngay lập tức rồi tiếp tục tìm match tốt hơn ở nền — thay thế hoàn toàn đánh đổi cũ "dừng sớm vs tìm kỹ"), **và Keep Fork** mặc định `_enabled = false` để TV box không tự tải index / chạy AutoSync ngầm nếu người dùng chưa bật.

### 3.4. [AutomaticSubtitleSync.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutomaticSubtitleSync.kt) — **4 conflicts** (dòng 131–252, 276–323, 330–339, 2423–2430)
- **Các tối ưu fork nằm ngoài conflict (auto-merge, phải xác minh còn nguyên sau merge)**:
  - `autoSyncDispatcher`: worker daemon 1 luồng riêng `NuvioAutoSyncWorker` (`Process.THREAD_PRIORITY_BACKGROUND`, `Thread.MIN_PRIORITY`) thay cho `Dispatchers.Default.limitedParallelism(2)` của upstream → **Keep Fork** (bảo vệ thread UI/decode video-audio trên TV).
  - Giới hạn song song TV-friendly: `MAX_PARALLEL_ALTERNATIVE_DOWNLOADS = 2` (upstream `6`), `PARSES = 1` (`2`), `MATCHES = 1` (`2`) → **Keep Fork**.
- **Xử lý từng conflict**:
  1. **Conflict #1 (`warmIndexedReferences` / `PreparedIndexedReferences`, dòng 131–252)**:
     - Upstream PR `#5222` bỏ cơ chế `PreparedIndexedReferences` cũ và PR `#5228` (`d83f482f0`) giữ stub rỗng `internal suspend fun warmIndexedReferences(indexedTimeline: IndexedEmbeddedTimeline) {}` để tương thích [EmbeddedSubtitleTimelineLoader.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/EmbeddedSubtitleTimelineLoader.kt). Phần code cũ của fork chỉ thêm `withContext(autoSyncDispatcher)` bọc ngoài logic đã bị xóa.
     - → **Adopt Upstream** (giữ stub rỗng `warmIndexedReferences` + thêm `recordAppliedTimeline(...)` của upstream). Không giữ code chết `PreparedIndexedReferences` kẻo lỗi biên dịch.
  2. **Conflict #2 (`findTimelineRetime` / `findTimelineRetimeOnWorker`, dòng 276–323)**:
     - Chú ý **tránh lặp tham số `episode: SubtitleEpisode? = null`** (trong merge-tree `episode` xuất hiện ở cả dòng 273 lẫn 280!).
     - → **HYBRID**: giữ wrapper `withContext(autoSyncDispatcher)` → `findTimelineRetimeOnWorker(...)`, giữ đúng thứ tự tham số upstream (`episode` đặt trước `allowLiveReference`), thêm toàn bộ tham số mới của upstream (`alternativesLoading`, `runId`, `onProposal`, `cacheOnReturn`, `clockMs`, `sharedCandidateDeadlineMs`, `onDiagnostics`), và **đặt `skipTailProbe: Boolean = false` ở cuối danh sách tham số** (không phá vỡ bất kỳ caller positional/named nào, kể cả [AutoSyncReliabilityAndEdgeCasesTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncReliabilityAndEdgeCasesTest.kt)).
  3. **Conflict #3 (`indexedTimelineDeferred`, dòng 330–339)**:
     - Upstream dời block `val indexedTimelineDeferred = async { EmbeddedSubtitleTimelineLoader.load(...) }` xuống dòng 249 trong bản mới (nên hunks đầu conflict bị rỗng phía upstream).
     - → **HYBRID**: Xóa block trùng tại vị trí conflict cũ, rồi **truyền `skipTailProbe = skipTailProbe` vào đúng lệnh gọi `EmbeddedSubtitleTimelineLoader.load(...)` mới của upstream** để vẫn chặn tail-probe trên luồng TorrServer / LAN.
  4. **Conflict #4 (`ResolvedCacheKey`, dòng 2423–2430)**:
     - Upstream nâng cấp cache từ `sourceKey to subtitleUrl` sang `ResolvedCacheKey(sourceKey, subtitleKey, bodyDigest)` (FNV-1a theo nội dung, có header).
     - → **Adopt Upstream**.

### 3.5. [PlayerRuntimeControllerAutomaticSubtitleSync.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerAutomaticSubtitleSync.kt) — **8 conflicts**
- **Conflict #1 (imports, dòng 30–47)**:
  - **HYBRID**: lấy `PreparedAutoSyncSidecar`, `commitAutoSyncSidecar`, `prepareAutoSyncSidecar`, `AtomicBoolean` của upstream **và giữ** `maxAlignmentShiftMs`, `passesTvSanityGuard`, `java.net.URI` của fork (bỏ import cũ `applyAutoSyncSidecarTimeline`, `replaceAutoSyncSidecarSubtitle` đã bị upstream thay thế).
- **Conflict #2, #5, #7 (gọi `AutomaticSubtitleSync.findTimelineRetime` ở 3 luồng Exo / mpv / libass)**:
  - **HYBRID**: giữ đủ tham số mới của upstream (`runId`, `cacheOnReturn = false`, `sharedCandidateDeadlineMs`), **giữ `skipTailProbe = skipTailProbe`**, và **bọc `onProposal`** qua `passesTvSanityGuard()`:
    ```kotlin
    onProposal = { proposal ->
        if (proposal.timeline.passesTvSanityGuard()) {
            session.offer(proposal)
        } else {
            Log.w(
                PlayerRuntimeController.TAG,
                "AUTO_SYNC_V2 rejected by TV sanity guard: shiftMs=${proposal.timeline.maxAlignmentShiftMs().toLong()} " +
                    "scale=${proposal.timeline.alignmentScale} cost=${proposal.timeline.averageGroupCost} " +
                    "targetCov=${proposal.timeline.targetCoverage} refCov=${proposal.timeline.referenceCoverage}"
            )
            rejectedByTvSanityGuard.set(true)
        }
    }
    ```
    *(Ghi chú: `AutoSyncLocalAlignment` vẫn hoạt động bình thường với những cắt cảnh/dịch lớn có bằng chứng mạnh vì `passesTvSanityGuard()` vốn cho phép shift > 25s khi `targetCov >= 0.85`, `refCov >= 0.70`, `cost <= 0.25`, `residual <= 600ms`.)*
- **Conflict #3, #6, #8 (khối apply/finish ở 3 luồng Exo / mpv / libass)**:
  - **Adopt Upstream + bổ sung trạng thái sanity guard**: Toàn bộ logic apply cũ (tolerance check, chọn subtitle, update UI, `rememberAddonSubtitleSelection`, `setSubtitleDelayMs(0)`, publish/mark) đã được upstream chuyển gọn và an toàn hơn vào `AutoSyncProgressiveSession` + `AutoSyncRunUi` (`onApplied` / `onFinished`, gồm cả `PARTIAL` và `NOT_NEEDED` và tránh ghi đè khi user đổi ý).
  - Thêm kiểm tra nhỏ ở nhánh `if (finalApplied == null)`: nếu `!audioTookOver && rejectedByTvSanityGuard.get()`, đánh dấu `AutoSyncState.NO_FIT` (kiểm tra kỹ `AutoSyncProgressivePolicy.finalStatus(...)` khi thực thi để không bị ghi nhầm thành trạng thái khác).
- **Conflict #4 (`job.invokeOnCompletion` ở Exo, dòng 528–533)**:
  - **HYBRID**: giữ **cả hai** `AutoSyncExtractorsFactory.markObservationComplete(sourceUrlAtStart)` (dừng copy/decode cue trong extractor ngay khi AutoSync xong → 0 overhead khi xem tiếp) **và** `ui.endActiveInProgress()` của upstream. *(Khuyến nghị thêm `markObservationComplete(sourceUrlAtStart)` tương tự ở `invokeOnCompletion` của `runLibassAutomaticSubtitleSync` vì libass cũng chạy trên ExoPlayer; không cần cho mpv.)*
- **Các helper fork nằm ngoài conflict (kiểm tra còn nguyên)**: `AUTOSYNC_PREFETCH_INITIAL_DELAY_MS = 2_000L`, `isLocalOrTorrentAutoSyncSource(...)`, `prefetchAutoSyncIndex(...)` gọi `EmbeddedSubtitleTimelineLoader.prefetch(..., skipTailProbe, initialDelayMs = AUTOSYNC_PREFETCH_INITIAL_DELAY_MS)`.

---

## 4. Rà soát 7 file auto-merge có chồng lấn & 3 điểm tác động chéo

### 7 file auto-merge (cả 2 nhánh cùng sửa, không có conflict marker)
1. [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt): PR `#5221` thêm animation trượt sidebar trong `LegacySidebarScaffold` / `ModernSidebarScaffold` (`tween(520)`), **không đụng `FastNativeSidebarScaffold`** mặc định của fork và **không đụng** các bản sửa Back / exit 2s. Xem Quyết định #3.
2. [PlayerRuntimeControllerLifecycle.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerLifecycle.kt): đổi `cancelAutomaticSubtitleSync()` → `invalidateAutomaticSubtitleSyncPlayback()`. Không đụng khối dọn TTS / FFmpeg sink của fork.
3. [PlayerRuntimeControllerObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt): thêm `invalidateAutomaticSubtitleSyncPlayback()` trong `refreshSubtitlesForCurrentEpisode()`. Không đụng hook fork.
4. [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt): thêm `invalidateAutomaticSubtitleSyncUserIntent()` khi user chỉnh tay subtitle cue/delay. Không đụng routing `handleCustomPlayerEvent(...)`.
5. [AutoSyncSidecarBridge.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/autosync/AutoSyncSidecarBridge.kt): upstream thay `applyAutoSyncSidecarTimeline` + `replaceAutoSyncSidecarSubtitle` bằng `PreparedAutoSyncSidecar` + `prepareAutoSyncSidecar` + `commitAutoSyncSidecar`. **Xác minh** hàm fork `passesTvSanityGuard()` ở đầu file còn nguyên và cập nhật 2 chỗ đọc `sidecarOriginalSubtitleKey`/`sidecarOriginalTimedCues` khớp tên upstream (auto-merge dự kiến giữ sạch cả hai).
6. [values-vi/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml): thêm `autosync_status_partial` = `"Đã đồng bộ một phần"`.
7. [values/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml): thêm `autosync_status_partial` = `"Partially synced"`.

### 3 điểm tác động chéo ngoài conflict (phải chỉnh khi thực thi)
1. [SidecarCueIndex.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SidecarCueIndex.kt#L188-L189): đổi `originalSidecarSubtitleKey` → `sidecarOriginalSubtitleKey` và `originalSidecarTimedCues` → `sidecarOriginalTimedCues` (nếu quên sẽ lỗi biên dịch ngay).
2. [PlayerSidecarSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSidecarSubtitles.kt): trong hàm mới `startPreparedSidecarSubtitle`, bổ sung `lastSidecarTtsCueSignature = null`.
3. [PlayerRuntimeControllerCustomEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerCustomEvents.kt#L14) (`OnRevertAutoSyncSubtitle`) và [PlayerRuntimeControllerTtsObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTtsObservers.kt#L107) (tắt AutoSync live): `cancelAutomaticSubtitleSync()` vẫn tồn tại ở upstream nên không lỗi biên dịch, **nhưng khuyến nghị nâng cấp sang `invalidateAutomaticSubtitleSyncUserIntent()`** để tăng `autoSyncUserIntentGeneration` và ngăn session progressive đang chạy ghi đè lại phụ đề vừa bị user hoàn tác/tắt.

---

## 5. Điểm cần bạn chốt trước khi thực thi (3 quyết định nhỏ)

> [!NOTE]
> 1. **`aggressiveMode` / công tắc "Thorough search"** (`AutoSyncPreferences.kt` + `AutoSyncSettingsItems.kt`, PR `#5222` commit `6bef9fe63`):
>    - **1A (Khuyến nghị — Adopt Upstream)**: Xóa `aggressiveMode` và toggle tương ứng vì cơ chế Progressive mới đã vừa áp dụng nhanh vừa tiếp tục tìm bản tốt hơn ở nền.
>    - **1B**: Giữ lại `aggressiveMode` và tự nối lại vào logic checkpoint trong `AutomaticSubtitleSync.kt`.
> 2. **Giá trị mặc định `AutoSyncPreferences._enabled`**:
>    - **2A (Khuyến nghị — Keep Fork)**: Giữ mặc định `false` (nhẹ máy, tránh tự quét ngầm trên TV box / TorrServer khi user chưa bật).
>    - **2B**: Đổi theo upstream thành `true`.
> 3. **Hiệu ứng trượt sidebar PR `#5221` trong [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt)**:
>    - **3A (Khuyến nghị — Hybrid)**: Bọc `if (NuvioTheme.animationsEnabled) tween(...) else snap()` cho `legacySidebarPresence` và `sidebarPresence` để khi dùng Legacy/Modern sidebar mà tắt animation (Fast Mode) vẫn snap tức thì.
>    - **3B**: Nhận nguyên bản `tween(520)` của upstream (0 diff thêm trên `MainActivity.kt`, vì fork mặc định dùng `FastNativeSidebarScaffold` vốn không bị ảnh hưởng).

---

## 6. Chuỗi phụ thuộc & Kế hoạch thực thi (Phase-by-Phase)

```text
Phase 1: git merge --no-commit --no-ff upstream/dev
   ├── Phase 2A: Chốt tên biến sidecar (PlayerRuntimeController.kt + PlayerSidecarSubtitles.kt + SidecarCueIndex.kt)
   ├── Phase 2B: Đồng bộ AutoSyncPreferences.kt + kiểm tra AutoSyncSettingsItems.kt
   ├── Phase 2C: Hợp nhất AutomaticSubtitleSync.kt (worker + cap 2/1/1 + skipTailProbe + stub + ResolvedCacheKey)
   ├── Phase 2D: Hợp nhất PlayerRuntimeControllerAutomaticSubtitleSync.kt (3 luồng + sanity guard + markObservationComplete)
   └── Phase 2E: Rà soát 7 file auto-merge (+ MainActivity 3A, CustomEvents/TtsObservers invalidate*, libass markObservationComplete)
          └── Phase 3: Biên dịch + Unit Tests + Diff Budget Gate + Báo cáo chi tiết + Commit merge
```

### Phase 1: Khởi tạo Merge
- Chạy `git merge --no-commit --no-ff upstream/dev`.
- Xác nhận đúng 5 file conflict (`PlayerRuntimeController.kt`, `PlayerRuntimeControllerAutomaticSubtitleSync.kt`, `PlayerSidecarSubtitles.kt`, `AutoSyncPreferences.kt`, `AutomaticSubtitleSync.kt`).

### Phase 2: Giải quyết xung đột & đồng bộ chéo
- Thực thi theo đúng thứ tự **2A → 2B → 2C → 2D → 2E** ở mục 3 & 4.
- Xác minh không còn marker `<<<<<<<` / `=======` / `>>>>>>>`, không còn symbol `originalSidecarSubtitleKey` / `originalSidecarTimedCues` / `aggressiveMode` (nếu chọn 1A) / `applyAutoSyncSidecarTimeline` / `replaceAutoSyncSidecarSubtitle`.

### Phase 3: Kế hoạch kiểm chứng (Verification Plan)
1. **Biên dịch đa flavor** *(KHÔNG build `FullRelease`)*:
   - `./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain`
   - `./gradlew.bat :app:assembleFullDebug --console=plain`
2. **Unit Tests mục tiêu (toàn bộ test AutoSync mới/sửa + test fork)**:
   - `./gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.ui.screens.player.autosync.*" --console=plain`
   - Bao gồm: `AutoSyncLocalAlignmentTest`, `AutoSyncProgressivePolicyTest`, `AutoSyncProgressiveSessionTest`, `AutoSyncReferenceConsistencyTest`, `AutoSyncSubtitleCueParserTest`, `AutoSyncTimelineRetimeTest`, `AutoSyncReliabilityAndEdgeCasesTest` (và mọi test `Sidecar*` nếu tồn tại).
3. **Diff Budget Gate**:
   - `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` → bắt buộc `PASSED` (`app/build.gradle.kts <= 10`, `PlayerSettingsDataStore.kt <= 40`, non-VI locale `0`, deleted src `0`, `ModernHomeRows*.kt = 0`).
4. **Kiểm tra thủ công sau khi cài APK debug (nếu test trên thiết bị/TV)**:
   - Bật AutoSync → chọn phụ đề lệch: xác nhận áp dụng nhanh bản match đầu, trạng thái `Đang tiến hành` / `Đã đồng bộ một phần` / `Đã đồng bộ` hiển thị đúng, tự nâng cấp khi có bản tốt hơn mà không mất câu thoại.
   - Bấm **Hoàn tác AutoSync** hoặc chỉnh delay tay khi AutoSync đang chạy → phụ đề giữ đúng thời gian user chọn, không bị ghi đè ngược.
   - Bật **TTS 5.1 AC-3** kèm sidecar AutoSync → xác nhận đọc không sót câu khi AutoSync áp dụng hoặc nâng cấp.
   - Mở luồng **TorrServer / LAN** → xác nhận prefetch trễ 2s và `skipTailProbe = true` không gây đứng buffer đầu.
   - Thử chuyển sang **Modern/Legacy Sidebar** → kiểm tra trượt ra/vào mượt khi bật animation (hoặc snap ngay khi tắt animation nếu chọn 3A).
5. **Commit merge**:
   - Kiểm tra `git status` (không stage `log.txt` hay file tạm).
   - Commit trên nhánh `tet1` với message `chore(merge): sync upstream/dev (2026-12-14..2026-12-15, 7 PRs)`.

---

## 7. Cảnh báo rủi ro & Phòng ngừa

> [!WARNING]
> 1. **Trùng tham số `episode: SubtitleEpisode? = null` trong Conflict #2 của `AutomaticSubtitleSync.kt`**: Phải kiểm tra kỹ chữ ký `findTimelineRetime` và `findTimelineRetimeOnWorker` — đặt `skipTailProbe: Boolean = false` ở **cuối danh sách** để an toàn cho mọi caller.
> 2. **Tránh double-apply / bỏ qua `passesTvSanityGuard()` khi chuyển sang `AutoSyncProgressiveSession`**: Lọc ngay trong wrapper `onProposal`, kèm cờ `rejectedByTvSanityGuard` để báo đúng `AutoSyncState.NO_FIT` khi mọi proposal đều bị chặn.
> 3. **Dọn symbol cũ `originalSidecar*` ở `SidecarCueIndex.kt`** và thêm `lastSidecarTtsCueSignature = null` trong `startPreparedSidecarSubtitle` để không gãy biên dịch hay lệch tiếng TTS.
> 4. **Xác minh lại `NuvioAutoSyncWorker` + cap `2/1/1` + `AUTOSYNC_PREFETCH_INITIAL_DELAY_MS` + `skipTailProbe` + `markObservationComplete` sau merge**, vì `PlayerRuntimeControllerAutomaticSubtitleSync.kt` và `AutomaticSubtitleSync.kt` bị refactor gần 1.000 dòng mỗi file.

> [!IMPORTANT]
> Trong quá trình `/plan`, **chưa có bất kỳ thay đổi mã nguồn nào hay thao tác `git merge` nào** được thực hiện (chỉ chạy `git fetch` để lấy commit mới nhất và `git merge-tree` mô phỏng read-only). Chờ bạn xác nhận 3 lựa chọn ở Mục 5 (hoặc phê duyệt mặc định khuyến nghị `1A / 2A / 3A`) để tiến hành thực thi.
