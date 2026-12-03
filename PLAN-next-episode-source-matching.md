# Kế hoạch: Khóa đúng Addon & Khớp thông số luồng khi chuyển Tập tiếp theo

> **Mã kế hoạch**: `PLAN-next-episode-source-matching`
> **Trạng thái**: ĐÃ TRIỂN KHAI; HẬU KIỂM SAU REVIEW CHƯA ĐƯỢC KIỂM CHỨNG — Kết quả 42/42 test mục tiêu và compile/build bên dưới được ghi nhận trước các chỉnh sửa hậu review ngày 03/12/2026; không chạy test hoặc build sau các chỉnh sửa này trong lượt hiện tại. Full suite lịch sử có 4.627 test, 6 fail, 2 skip; nguyên nhân đã phân loại trong `ERRORS.md` và nằm ngoài diff next-episode. Kiểm chứng thủ công trên thiết bị TV còn chờ.
> **Người lập**: Agent mon
> **Ngày lập**: 03/12/2026
> **Dự án**: `f:\MyGithub\NuvioTV-Fast` (Android / Kotlin, package `com.nuvio.tv`)
> **Phạm vi**: Chuyển tập tiếp theo **bên trong trình phát** (`PlayerRuntimeController`) — gồm tự động phát khi hết tập, bấm nút *Tập tiếp theo*, và fallback nguồn khi luồng lỗi.

---

## 1. Kết quả Kiểm tra Hiện trạng (Root-Cause Audit)

Rà soát luồng phát tập tiếp theo trong repo Android, phát hiện **5 nguyên nhân gốc rễ** khiến tập tiếp theo chọn nhầm addon hoặc nhầm thông số luồng:

1. **Không lưu lại luồng đang phát**: `PlayerRuntimeController` chỉ giữ `currentStreamBingeGroup`, không có tham chiếu tới `Stream` đang phát (addon, tên, mô tả, filename, infoHash, kích thước, plugin source). Vì vậy không có dữ liệu để so khớp.
2. **Addon nhanh chen ngang addon đang phát**: `StreamRepositoryImpl.fetchStreamsFromAllSources` phát `NetworkResult.Success(accumulatedResults)` sau **mỗi** addon trả về. Vòng `collect` trong `playNextEpisode` chốt ngay ứng viên đầu tiên khớp `bingeGroup` — nếu addon khác trả về trước, nó thắng.
3. **`bingeGroup` không ràng buộc addon**: `StreamAutoPlaySelector` chỉ so `stream.behaviorHints.bingeGroup == targetBingeGroup`, không kiểm tra addon. Nhiều addon dùng chung chuỗi `bingeGroup` (hoặc cùng addon trả 1080p và 4K chung group) → chốt đại ứng viên đầu tiên.
4. **`MANUAL` rơi về `FIRST_STREAM` toàn cục**: Khi link hiện tại không có `bingeGroup` (rất phổ biến ở addon Việt / HTTP / plugin), sang tập tiếp theo máy lấy link đầu tiên của **bất kỳ** addon nào.
5. **Fallback nguồn lỗi không biết luồng cũ**: `nextSourceFallbackCandidate(...)` gọi `selectAutoPlayStream(...)` mà không có thông tin addon/thông số luồng cũ → nhảy sang addon/chất lượng ngẫu nhiên khi luồng vừa chọn bị lỗi giải mã.

Ngoài ra, các bộ phân tích đã có sẵn nhưng **chưa được dùng** trong luồng next-episode:
- `DirectDebridStreamFilter.facts(...)` — độ phân giải, quality, HDR/DV, codec, audio, channels, languages, release group, size.
- `FilenameEpisodeMatcher` — dựng và so khớp tên file tập kế tiếp.
- `playbackMatchText(...)` — văn bản thông số từ `PlayerMediaInfo` (dùng lấp thông số khi nhãn luồng quá ngắn).

---

## 2. Mục tiêu & Nguyên tắc Thiết kế

1. **Chỉ áp dụng trong Player**: tự động hết tập, nút *Tập tiếp theo*, và fallback nguồn. Không đổi luồng mở từ Chi tiết / Tiếp tục xem.
2. **Khóa đúng addon đang phát trước (Phase 1)**: chờ riêng nhóm stream của addon đang phát tải xong — kể cả khi addon khác trả về nhanh hơn — và kể cả khi các torrent trong chính nhóm đó còn đang `StreamDebridCacheState.CHECKING`.
3. **Trong cùng addon → chấm điểm tương đồng, chọn giống nhất (Phase 2)**: `bingeGroup` + filename tập kế + `infoHash` + `serverConnectionId` + `pluginSourceName` + `sourceName` + mẫu tên/mô tả bỏ số tập + thông số kỹ thuật + tag tiếng Việt + badges + kích thước.
4. **Khi addon đang phát không có luồng nào**:
   - **Bật Dự phòng** → xếp hạng luồng của addon khác theo **độ giống thông số luồng cũ** (không lấy đại `FIRST_STREAM`).
   - **Tắt Dự phòng** → mở trình chọn nguồn để người dùng tự chọn.
5. **Không phá vỡ hành vi cũ**: khi chưa biết luồng đang phát (`currentPlayingStream == null`) hoặc ở nhánh `MANUAL` + chỉ bật ưu tiên `bingeGroup`, giữ nguyên logic cũ.

```mermaid
flowchart TD
    A["Chuyển tập tiếp theo trong Player"] --> B["Tạo NextEpisodeSourceReference<br/>từ currentPlayingStream + PlayerMediaInfo"]
    B --> C{"Addon đang phát<br/>đã tải xong?"}
    C -- "Chưa (còn trong timeout)" --> D["Chờ, poll mỗi 150 ms<br/>KHÔNG cho addon khác chen ngang"]
    D --> C
    C -- "Xong / không tồn tại / hết timeout" --> E{"Addon đang phát<br/>có luồng khả dụng?"}
    E -- "Có" --> F["Xếp hạng bằng NextEpisodeSourceMatcher<br/>chọn luồng giống nhất"]
    F --> G["Resolve theo thứ tự<br/>ứng viên #1, #2, #3... trong addon đó"]
    G -- "Thành công" --> H["Phát tập tiếp theo (countdown 3s)"]
    G -- "Thất bại hết" --> I{"Bật Dự phòng?"}
    E -- "Không có" --> I
    I -- "Bật" --> J["Xếp hạng addon khác theo<br/>độ giống thông số luồng cũ"]
    J -- "Thành công" --> H
    J -- "Không có" --> K["Mở trình chọn nguồn"]
    I -- "Tắt" --> K
```

---

## 3. Đặc tả Kỹ thuật đã Triển khai

### 3.1. `NextEpisodeSourceMatcher.kt` (MỚI)
**Đường dẫn**: [`app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt) (~685 dòng)

Thành phần:
- `enum class StreamVariantTag` — `VIETSUB`, `THUYET_MINH`, `LONG_TIENG`, `ENGSUB`, `DUAL_AUDIO`, `MULTISUB`, `RAW`. Chuẩn hóa cả có dấu / không dấu / viết tắt để không lẫn bản Vietsub sang Thuyết minh.
- `@Immutable data class NextEpisodeSourceReference` — addon name, `Stream`, tên/mô tả luồng, filename nguồn, `bingeGroup`, `infoHash`, `fileIdx`, `videoSize`, `pluginSourceName`, mùa/tập hiện tại & kế tiếp, `playbackTechnicalHints`.
- `data class StreamSpecFingerprint` — dấu vân tay thông số của một luồng.
- `object NextEpisodeSourceMatcher` với các hàm thuần:
  - `matchesReferenceAddon(group: AddonStreams, reference)` / `matchesReferenceAddon(stream: Stream, reference)`
  - `referenceFingerprint(reference)` / `fingerprintOf(stream, expectedNextFilename)`
  - `scoreSimilarity(candidate, reference, referenceFingerprint)`
  - `rankSameAddonCandidates(streams, reference, regexPattern)` — regex strict, chỉ giữ ứng viên khớp; loại torrent cùng `infoHash` nếu filename tập kế chính xác chưa khớp.
  - `rankFallbackCandidates(...)` — áp dụng cùng guard torrent pack trước khi xếp hạng addon khác.`
  - `rankAllCandidates(...)`

**Thang điểm tương đồng** (deterministic):

| Nhóm tín hiệu | Điểm |
|---|---|
| Trùng `bingeGroup` (khác rỗng) | +1000 |
| Trùng `bingeGroup` một phần | +950 |
| Khớp `expectedNextFilename` (`FilenameEpisodeMatcher`) | +600 |
| Trùng `infoHash` (torrent pack mùa) | +450 |
| Trùng `serverConnectionId` (Media Server) | +400 |
| Trùng `pluginSourceName` (scraper trong repo) | +400 |
| Trùng `sourceName` (server con) | +350 |
| Trùng mẫu tên luồng (bỏ số tập) | +300 |
| Trùng mẫu mô tả luồng | tối đa +180 |
| **Độ phân giải** khớp / lệch 1 bậc / lệch nhiều bậc | +260 / −60 / −180 |
| **Bản dịch** (`VIETSUB`/`THUYET_MINH`/`LONG_TIENG`) khớp / giao nhau / xung đột | +240 / +120 / −260 |
| **Ngôn ngữ** khớp / giao nhau / xung đột | +150 / +90 / −180 |
| **Chuẩn nguồn** (Remux/BluRay/WEB-DL...) khớp / xung đột | +140 / −80 |
| **HDR / Dolby Vision** khớp / một phần / xung đột | +130 / +90 / −90 |
| **Codec video** (HEVC/AVC/AV1) khớp / xung đột | +110 / −60 |
| **Audio codec** khớp / xung đột | +80 / −30 |
| **Số kênh** khớp / xung đột | +50 / −20 |
| **Release group** trùng | +90 |
| **Badges** giao nhau | tối đa +60 |
| **Debrid service** trùng | +40 |
| **Kích thước** tương đương | +0..30 |

Tie-break: điểm giảm dần → thứ tự xuất hiện ban đầu trong danh sách addon.

### 3.2. `NextEpisodeAutoPlaySelector.kt` (MỚI)
**Đường dẫn**: [`app/src/main/java/com/nuvio/tv/core/player/NextEpisodeAutoPlaySelector.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/NextEpisodeAutoPlaySelector.kt) (133 dòng)

Hàm thuần, không side-effect, dễ unit-test:
- `sealed interface NextEpisodeSelectionDecision` — `Waiting`, `Selected(orderedCandidates)`, `ManualSelectionRequired`.
- `Stream.isPendingDebridCheck()` — nhận diện torrent đang `CHECKING` cache.
- `evaluateNextEpisodeSelection(groups, reference, searchCompleted, waitElapsedForTargetAddon, waitElapsedOverall, mode, regexPattern, source, installedAddonNames, selectedAddons, selectedPlugins, allowCrossAddonFallback)`.

Logic:
- Addon mục tiêu còn tải **và** chưa hết thời gian chờ → `Waiting`.
- Addon mục tiêu xong **và** có ứng viên → `Selected` (danh sách đã xếp hạng, cùng addon trước).
- Addon mục tiêu không có gì **và** `allowCrossAddonFallback == false` → `ManualSelectionRequired`.
- Addon mục tiêu không có gì **và** `allowCrossAddonFallback == true` → `Selected` (xếp hạng toàn bộ addon khác theo độ giống).

### 3.3. Tái sử dụng helper có sẵn (không nhân đôi logic)
**File**: [`app/src/main/java/com/nuvio/tv/core/player/StreamAutoPlaySelector.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/player/StreamAutoPlaySelector.kt)

- `isPlayable` đổi thành `internal`.
- Tách `internal fun filterCandidateStreams(...)` và `internal fun filterRegexMatchingStreams(...)` ra khỏi `selectAutoPlayStream` — **hành vi không đổi**, chứng minh bằng 21 test `StreamAutoPlaySelectorTest` vẫn PASS.

### 3.4. `PlayerRuntimeControllerStreams.kt` — `playNextEpisode` viết lại
**Đường dẫn**: [`app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerStreams.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerStreams.kt)

Hằng số mới (dòng ~40–47):

| Hằng số | Giá trị | Ý nghĩa |
|---|---|---|
| `NEXT_EPISODE_HARD_TIMEOUT_MS` | `120_000L` | Chặn trên tuyệt đối cho toàn bộ pha chờ |
| `INSTANT_TARGET_ADDON_WAIT_MS` | `15_000L` | Khi timeout = 0 ("Tức thì") vẫn chờ addon đang phát tối đa 15 s |
| `TARGET_ADDON_POLL_MS` | `150L` | Nhịp poll trạng thái trong Phase 1 |

Luồng:
1. Dựng `NextEpisodeSourceReference` từ `currentPlayingStream` + `_uiState` + `playbackMatchText(playerMediaInfo(), emptyList())` (bọc `runCatching`).
2. `allowCrossAddonFallback = playerSettings.streamAutoPlayNextEpisodeFallbackEnabled`.
3. **Phase 1**: `withTimeoutOrNull(targetAddonWaitMs) { while (...) { evaluateSelection() → Waiting → delay(150) } }`. Khi `Selected` → ghi nhận ngay; khi `ManualSelectionRequired` → đặt cờ.
4. **Phase 2**: nếu chưa chốt, fallback theo filename chỉ chạy khi thiếu source reference và bật Dự phòng; khi có matcher, mỗi batch Success được đánh giá lại, rồi chờ `searchSettled` trong phần ngân sách còn lại của deadline monotonic tổng `NEXT_EPISODE_HARD_TIMEOUT_MS = 120_000L` trước khi đánh giá lần cuối.
5. Fallback cuối: `tryFilenameOnly` và legacy `trySelectStream` chỉ dùng khi không có source reference; khi đã có reference, matcher quyết định hoặc mở picker nếu không tìm thấy ứng viên an toàn.
6. `resolveNextEpisodeStream(..., sourceReference = reference)` → truyền vào `nextSourceFallbackCandidate`.

### 3.5. `PlayerRuntimeControllerSourceFallback.kt` — fallback nguồn biết luồng cũ
**Đường dẫn**: [`app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerSourceFallback.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerSourceFallback.kt)

- `nextSourceFallbackCandidate(...)` nhận thêm `sourceReference: NextEpisodeSourceReference? = null`.
- Khi `sourceReference != null`, `nextSourceFallbackCandidate(...)` trả trực tiếp kết quả `rankAllCandidates(...)`; không rơi về selector cũ khi matcher không có ứng viên an toàn. Handoff giữ `sourceReference` và `allowCrossAddonFallback` cho fallback khi playback startup lỗi.

### 3.6. `PlayerRuntimeController.kt` — lưu luồng đang phát
**Đường dẫn**: [`app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt)

```kotlin
internal var currentPlayingStream: Stream? = null
```

Được gán trong `applyStreamMetadata(...)` và cập nhật khi redirect, ngay cạnh `currentStreamBingeGroup`.

### 3.7. `PlaybackAutoPlaySettings.kt` — hiện công tắc Dự phòng ở mọi chế độ
**Đường dẫn**: [`app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAutoPlaySettings.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAutoPlaySettings.kt)

Điều kiện hiển thị đổi từ:
```kotlin
settings.streamAutoPlayNextEpisodeEnabled && settings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL
```
thành:
```kotlin
settings.streamAutoPlayNextEpisodeEnabled
```

> [!NOTE]
> **Không thêm cài đặt mới.** Công tắc tái sử dụng `streamAutoPlayNextEpisodeFallbackEnabled` có sẵn (mặc định `true`), khai báo tại [`PlayerSettingsDataStore.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt#L422-L427).

### 3.8. Chuỗi ngôn ngữ EN/VI
**File**: [`values/strings.xml`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml) và [`values-vi/strings.xml`](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml)

| Key | EN | VI |
|---|---|---|
| `autoplay_next_episode_fallback` | Fall back to another add-on | Dự phòng sang addon khác |
| `autoplay_next_episode_fallback_sub` | Next episode stays on the add-on you are watching and its closest matching stream profile. When that add-on has no matching stream, pick the closest match from another add-on. When off, the stream picker opens instead. | Tập tiếp theo giữ đúng addon đang xem và luồng có thông số giống nhất. Khi addon đó không có luồng phù hợp, chọn luồng giống nhất từ addon khác. Khi tắt, trình chọn luồng sẽ mở ra. |

---

## 4. Kiểm thử

### 4.1. Unit test (MỚI)

| File | Số test | Kết quả |
|---|---|---|
| [`NextEpisodeSourceMatcherTest.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcherTest.kt) | 7 | ✅ 7/7 PASS |
| [`NextEpisodeAutoPlaySelectionTest.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/player/NextEpisodeAutoPlaySelectionTest.kt) | 4 | ✅ 4/4 PASS |

### 4.2. Unit test bổ sung (SỬA)

| File | Số test | Kết quả |
|---|---|---|
| [`SourceFallbackTest.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/player/SourceFallbackTest.kt) | 8 (thêm `sourceReferencePrefersMatchingAddonAndSpecsBeforeSwitchingAddons`) | ✅ 8/8 PASS |
| [`StreamAutoPlaySelectorTest.kt`](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/player/StreamAutoPlaySelectorTest.kt) | 21 (không đổi — chứng minh refactor an toàn) | ✅ 21/21 PASS |

### 4.3. Lệnh kiểm định đã chạy

> Các kết quả ở phần này là lịch sử trước lần phát hiện regex tái xuất hiện. Trạng thái kiểm chứng gần nhất được ghi tại mục 4.4; chưa dùng các lần build trước để kết luận source hiện tại đã đạt.

```powershell
.\gradlew.bat :app:compileFullDebugKotlin --console=plain
# → exit 0

.\gradlew.bat :app:compileFullDebugUnitTestKotlin --console=plain
# → BUILD SUCCESSFUL in 1m 22s

.\gradlew.bat :app:testFullDebugUnitTest `
  --tests "com.nuvio.tv.core.player.NextEpisodeSourceMatcherTest" `
  --tests "com.nuvio.tv.core.player.NextEpisodeAutoPlaySelectionTest" `
  --tests "com.nuvio.tv.ui.screens.player.SourceFallbackTest" `
  --tests "com.nuvio.tv.core.player.StreamAutoPlaySelectorTest" --console=plain
# → BUILD SUCCESSFUL in 52s
```

Kết quả XML (`app/build/test-results/testFullDebugUnitTest/`):
- `NextEpisodeAutoPlaySelectionTest`: `tests=4 failures=0 errors=0`
- `NextEpisodeSourceMatcherTest`: `tests=7 failures=0 errors=0`
- `StreamAutoPlaySelectorTest`: `tests=21 failures=0 errors=0`
- `SourceFallbackTest`: `tests=8 failures=0 errors=0`

> [!NOTE]
> Kết quả full-suite mới nhất, nguyên nhân từng ca lỗi và mức liên quan với diff next-episode được ghi tại mục 4.4 và `ERRORS.md`.
---

### 4.4. Kết quả kiểm chứng trước hậu review (03/12/2026)

- Quét toàn bộ `app/src/main/java`: **0** regex block property Android cấm; `NextEpisodeSourceMatcher.kt:78` dùng `Regex("\\p{M}+")`.
- Suite mục tiêu chạy lại với `--rerun-tasks`: **42 test, 0 fail** — `NextEpisodeSourceMatcherTest` 7/7, `NextEpisodeAutoPlaySelectionTest` 4/4, `SourceFallbackTest` 8/8, `StreamAutoPlaySelectorTest` 21/21 và `AndroidRegexCompatibilityTest` 2/2. XML được ghi lúc `2026-12-03T09:36:06Z` (16:36 +07).
- Compile/build: `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:assembleFullDebug --console=plain` → **BUILD SUCCESSFUL** (1m 11s).
- Full suite: `.\gradlew.bat :app:testFullDebugUnitTest --console=plain` → **BUILD FAILED** sau 3m 1s; 585 suites, **4.627 test hoàn tất: 6 fail, 0 error, 2 skip**. XML/log được ghi lúc 16:41 +07.

| Suite / test fail | Kết quả quan sát | Nguyên nhân đã xác minh | Liên quan với next-episode |
|---|---|---|---|
| `StartupLoadingPolicyTest` — `direct launches do not wait for home` | Assertion tại dòng 43 | Policy hiện hiển thị splash cho `Content`, trong khi test yêu cầu tắt splash cho route mở trực tiếp. | Không; policy/test không đổi trong diff hiện tại. |
| `NuvioExoPlayerPerformanceHelperTest` — back buffer trên target nhỏ | Expected `1,200,000` µs, actual `12,000,000` µs | Helper truyền nguyên 12.000 ms; merge `3cc119421` đã bỏ bước fit theo target. Đã có mục trong `ERRORS.md`. | Không; helper/test không đổi. |
| `SearchViewModelSuggestionsTest` — submit và clear query (2 test) | Suggestions còn `[The Wolf of Wall Street]` | Submit có nhánh return sớm trước bước xóa suggestions; clear query bị heuristic `isRecompositionArtifact` bỏ qua. | Không; ViewModel/test không đổi trong diff hiện tại. |
| `HeroMetadataFormatterTest` — format giờ/phút và giờ tròn (2 test) | NPE tại `RuntimeFormat.kt:25` | `MeasureFormat.getInstance()` trả `null` trong Android mockable jar trên local JVM; cùng lỗi đã có trong full-suite trước task này. | Không; formatter/test không đổi. |

Các lỗi trên đều đã được ghi hoặc cập nhật trong [`ERRORS.md`](file:///f:/MyGithub/NuvioTV-Fast/ERRORS.md). Không sửa chúng trong task next-episode vì các nguyên nhân nằm ngoài diff của tính năng này; trạng thái build và test được báo riêng, không xem full-suite là pass.

---
## 5. Kiểm chứng Thủ công (trên thiết bị)

> **Trạng thái:** Chưa thực hiện kiểm chứng trên thiết bị TV. Các bước dưới đây vẫn là phần nghiệm thu thủ công còn lại; kết quả unit test/build không thay thế các bước này.

1. Xem tập 1 từ **Addon A** (ví dụ `1080p HEVC Vietsub`), trong khi **Addon B** có `4K` hoặc `720p Thuyết minh`.
   → Bấm **Tập tiếp theo** (hoặc để tự chuyển cuối tập): tập 2 phải mở đúng **Addon A**, đúng bản `1080p HEVC Vietsub`.
2. **Addon A không có tập 2**:
   - **Bật Dự phòng**: tập 2 chuyển sang addon khác nhưng vẫn giữ bản `1080p Vietsub` giống tập 1 nhất.
   - **Tắt Dự phòng**: mở trình chọn nguồn để tự chọn.
3. **Luồng tập 2 bị lỗi giải mã**: hệ thống phải thử luồng #2, #3… **trong cùng Addon A** trước khi nhảy sang addon khác.
4. **Đặt Timeout = "Tức thì" (0 s)**: vẫn phải chờ Addon A tối đa 15 s thay vì chốt ngay addon trả về trước.
5. **Addon dạng torrent pack (chung `infoHash`)**: chỉ tự động chọn khi filename ứng viên khớp chính xác filename tập kế dự kiến; nếu thiếu bằng chứng filename an toàn thì mở trình chọn nguồn. Không suy luận tập kế từ `fileIdx + 1`.

---

## 6. Rủi ro & Biện pháp Kiểm soát

| Rủi ro | Biện pháp |
|---|---|
| Hai instance của cùng 1 addon (2 Torrentio, 2 AIOStreams) | So khớp theo `addonName` + `pluginSourceName` + `serverConnectionId` + `sourceName` + mẫu tên/mô tả; không chỉ dựa vào tên addon |
| Plugin gộp theo Repository (`groupStreamsByRepository = true`) | Phân biệt scraper bên trong repo bằng `pluginSourceName` + `normalizedTitleTemplate` |
| Luồng P2P / TorrServer / Usenet / Media Server | Giữ nguyên passthrough của `DirectDebridPlaybackResolver.resolveToPlayableStream`; không đánh dấu nhầm `Failed` |
| Timeout "Tức thì" gây treo khi addon chết | `INSTANT_TARGET_ADDON_WAIT_MS = 15_000L` + `NEXT_EPISODE_HARD_TIMEOUT_MS = 120_000L` |
| Torrent còn `CHECKING` cache bị coi là "hết luồng" | `Stream.isPendingDebridCheck()` chặn kết luận sớm |
| Hồi quy hành vi cũ | `useMatcher = reference != null && !bingeGroupOnlyManualMode`; nhánh cũ `trySelectStream` vẫn giữ |

---

## 7. Danh sách File Thay đổi

**Tạo mới (4)**
- `app/src/main/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcher.kt`
- `app/src/main/java/com/nuvio/tv/core/player/NextEpisodeAutoPlaySelector.kt`
- `app/src/test/java/com/nuvio/tv/core/player/NextEpisodeSourceMatcherTest.kt`
- `app/src/test/java/com/nuvio/tv/core/player/NextEpisodeAutoPlaySelectionTest.kt`

**Chỉnh sửa (8)**
- `app/src/main/java/com/nuvio/tv/core/player/StreamAutoPlaySelector.kt`
- `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeController.kt`
- `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerStreams.kt`
- `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerSourceFallback.kt`
- `app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAutoPlaySettings.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-vi/strings.xml`
- `app/src/test/java/com/nuvio/tv/ui/screens/player/SourceFallbackTest.kt`


---

## 8. Hậu kiểm tĩnh còn lại

- Fixture `matches pack infoHash and badges strongly within addon` trong `NextEpisodeSourceMatcherTest.kt` tạo reference và candidate cùng `infoHash` nhưng không đặt filename, dù mô tả có mã tập `S01E01`/`S01E02`.
- Guard `isSafePackEpisodeCandidate` chỉ cho qua torrent cùng `infoHash` khi có filename tập kế dự kiến và filename hiệu lực của candidate khớp chính xác. Vì fixture không có filename, rà soát tĩnh cho thấy `samePack` bị loại trước xếp hạng trong khi assertion cũ kỳ vọng nó đứng đầu.
- Đây là mismatch giữa fixture hiện có và guard, chưa phải kết quả test vì lượt này không chạy test/build/compile. Giữ nguyên code và test theo ràng buộc hiện tại; cần xem lại hợp đồng của fixture và nguồn filename trước lần kiểm chứng được cho phép tiếp theo.
