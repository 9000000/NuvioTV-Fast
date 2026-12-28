# PLAN (Chi tiết): Giảm chờ Modern Home xuống `550 ms`, chặn request enrichment/TMDB thừa & Tăng tốc tải ảnh Home (học từ Nuvio Arc / `NuvioTV-Fork`)

> [!IMPORTANT]
> **Trả lời câu hỏi về bộ nhớ đệm poster & cài đặt "Cập nhật poster" trong Nuvio Arc (`NuvioTV-Fork`)**:
> **Đúng!** Nuvio Arc lưu ảnh poster ở **cả 2 tầng**:
> 1. **Bộ nhớ đệm ổ đĩa (Disk cache)** — `imageDiskCacheBytes` (`ImageDiskCacheSize.kt`):
>    - Trống `> 10 GB` → **`1 GB`**
>    - Trống `>= 4 GB` → **`500 MB`**
>    - Còn lại: **`300 MB`** (máy `>= 3.3 GB` RAM) hoặc **`200 MB`** (máy `< 3.3 GB` RAM, ví dụ Sony BRAVIA 1.90 GB).
> 2. **Bộ nhớ đệm RAM (Memory cache 2 ngăn)** — `ArtworkMemoryCache` (`small` cho poster `<= 1 MB`, `large` cho hero backdrop `> 1 MB`). Trên máy `< 2.3 GB` RAM, Nuvio Arc giới hạn `40 MB`; **`NuvioTV-Fast` đang giới hạn an toàn `28 MB`** để tránh OOM trên box `0 MB` swap.
> 3. **Cài đặt "Cập nhật poster" (*Poster updates*) trong Cài đặt nâng cao** (`NetworkSettingsScreen.kt` + `strings_poster_updates.xml` + `ImageFreshness.kt`):
>    - **Không** phải tải lại mỗi lần mở app cho tất cả ảnh. Các trang lớn đổi URL khi ảnh đổi (**TMDB**, **metahub**, **fanart.tv**, **thetvdb**, **m.media-amazon.com**) **luôn giữ cache tối thiểu 7 ngày (`WEEKLY`)** bất kể bạn chọn gì.
>    - Cài đặt này chỉ điều khiển **tần suất kiểm tra nền** đối với **ảnh từ addon hoặc dịch vụ rating (RPDB/TopPosters) có thể thay đổi ảnh mà giữ nguyên URL**, gồm 4 mức:
>      1. `Every time Arc starts` (Mỗi lần mở app — coi là lần mới nếu rời app `>= 60 phút`)
>      2. `Daily` (Hằng ngày — kiểm tra tối đa 1 lần/ngày)
>      3. `Weekly` (**Mặc định** — tối đa 1 lần/tuần, mượt nhất cho trang Home lớn)
>      4. `Monthly` (Hằng tháng — ít request nhất, ảnh rating có thể cũ tới 1 tháng)
>    - **Nguyên tắc "hiển thị trước, kiểm tra sau" (`SavedCopyOnErrorFetcher`)**: ảnh đã lưu trong disk cache luôn **hiện ngay lập tức**; nếu quá hạn, app mới gửi request điều kiện (`If-None-Match` / `If-Modified-Since`) **chạy ngầm**, và chỉ thay ảnh trên màn hình khi thực sự có ảnh mới (Nuvio Arc so SHA-256 `savedFingerprint`, `NuvioTV-Fast` so `size + lastModified`). Nếu mất mạng/timeout thì vẫn giữ nguyên ảnh cũ đã lưu.
>    - **Đối chiếu với `NuvioTV-Fast` hiện tại**: chúng ta **đã có sẵn** tầng Disk cache (`200 MB–1 GB`), `FreshnessFloorCacheStrategy` (cố định **7 ngày / Weekly**), và `SavedCopyOnErrorFetcher` — chỉ **chưa có** UI chọn 4 mức `PosterUpdateInterval` trong Cài đặt nâng cao (xem **Phase 4 tùy chọn** bên dưới).

---

## 1. Mục tiêu (Goals)

1. **Modern Home chờ đúng `550 ms`** (giảm từ `1.000 ms`) khi dừng phím rồi mới chuyển đồng bộ **ảnh nền + logo/tiêu đề/mô tả** (poster đầu khi khởi động lạnh vẫn hiện ngay lập tức).
2. **Không gửi request enrichment / TMDB / `prefetchDetailMeta` / trailer preview thừa lúc đang bấm hoặc giữ phím**: mọi request chỉ được phép bắn **sau khi dừng yên đủ `550 ms`** trên cùng 1 poster (khớp chính xác mốc UI đổi hình nền).
3. **Tăng tốc độ hiện ảnh ngay khi mở app trên TV 2GB RAM** (Sony BRAVIA MT5891, `1.90 GB`, `4` nhân): loại bỏ nghẽn cổ chai ở hàng đợi decode/download, tách làn disk-hit khỏi làn network, chặn prefetch nền tranh băng thông lúc mới vào Home, và bổ sung warm-up thông minh không làm tràn `28 MB` RAM cache.
4. **Giữ nguyên an toàn Diff Budget Gate (`PASSED`)**: không chạm vào `ModernHomeRows.kt`, `ModernHomeRowsList.kt`, `app/build.gradle.kts`, `PlayerSettingsDataStore.kt`, và không làm thay đổi Live TV, Collection (`140 ms`), viền sáng `SkiaFocusBloomPainter`, hay hàng Tiếp tục xem `v1.9.7` vừa hoàn thiện.

---

## 2. Bản đồ phụ thuộc & Điểm nghẽn thực tế đã xác minh

```mermaid
flowchart LR
    Key["Bấm/giữ D-pad"] --> Row["FastModernHomeRows.kt:190\n(hiện gọi onItemFocus NGAY)"]
    Row --> HeroKey["activeHeroItemKeyState\n(đổi frame 0)"]
    HeroKey --> Settle["LaunchedEffect(currentHeroFocusKey)\ndelay(550ms) -> settledHeroItemKey"]
    Settle --> HeroUI["ModernHeroSection + HeroTitleBlock\n(đóng băng bằng isHeroFocusSettling)"]
    Settle --> Enrich["onItemFocus(item, skipDebounce=true)\n-> TMDB / ExternalMeta / DetailMeta"]
    Settle --> Trailer["onRequestTrailerPreview\n(đồng bộ 550ms thay vì 150ms)"]
```

### Bảng đối chiếu điểm nghẽn hiện tại (`NuvioTV-Fast` vs `Nuvio Arc`)

| Thành phần | `NuvioTV-Fast` (`tet1`) hiện tại | `Nuvio Arc` (`ac8eced`) | Ảnh hưởng trên Sony BRAVIA (`1.90 GB`, 4 nhân) |
|---|---|---|---|
| Thời gian chờ Modern Home | `MODERN_HERO_FOCUS_SETTLE_DELAY_MS = 1_000L` (`ModernHomeModels.kt:35`) | `300 ms` bình thường / `550 ms` khi bấm nhanh | Người dùng muốn **`550 ms`** cho Modern Home |
| `onItemFocus` khi lướt nhanh | Gọi ngay tại `FastModernHomeRows.kt:190`, `ViewModel` chỉ debounce **`220 ms`** (`HomeViewModel.kt:130`) | Chỉ gọi `onItemFocus` sau khi `settledModernHeroSelections` phát | Lướt/giữ phím dễ vượt `220 ms` → bắn request TMDB + meta thừa |
| `prefetchDetailMeta(item)` | Gọi ngay trong `onItemFocusPipeline` kể cả item đã cache (`HomeViewModelPresentationPipeline.kt:683`) | Chỉ gọi khi đã settle | Tốn IO + CPU + mạng khi bấm nhanh |
| `onRequestTrailerPreview` | `delay(150)` (`ModernHomeContent.kt:365`) | Chờ settle | Bắn request trailer thừa khi đang bấm |
| Số luồng giải mã ảnh (`bitmapFactoryMaxParallelism`) | Ép cứng **`2`** cho mọi máy `<= 2.560 MB` (`FastImageLoaderFactory.kt:61`) | **`3`** làn decode disk-hit độc lập cho máy `>= 1.5 GB` & `>= 4` nhân (`HomePosterLoading.kt:125`) | Nghẽn cổ chai rõ rệt khi mở Home có 10–15 ảnh cần hiện cùng lúc |
| Tách làn Disk vs Network | **Không có** — chung hàng đợi, prefetch có thể chen ngang ảnh hiển thị | **`HomePosterLoadingInterceptor`**: `cached` (`3` slot) tách khỏi `downloads` (`8` slot, nền tối đa `2` slot) | Khi cuộn hoặc mới mở, ảnh đã lưu disk vẫn phải chờ ảnh mạng chậm |
| Chống trùng + nâng hạng ưu tiên | **Không có** | **`PosterRequestLocks`**: nếu người dùng cuộn trúng ảnh đang prefetch nền, nâng hạng ngay lên **visible** | Tránh chờ 2 lần hoặc chờ sau ảnh ngoài màn hình |
| Tĩnh lúc mới mở Home | **Không có** — `verticalPrefetch` & `scheduleInitialEdgePrefetch` chạy ngay | **`HomeStartCalm`**: chặn prefetch nền `3s` đầu (trần `8s` nếu ảnh màn hình còn đang tải) | Băng thông/CPU ban đầu bị chia nhỏ cho các hàng chưa nhìn thấy |
| Warm-up hàng ẩn | Prefetch thẳng vào MemoryCache (dễ đẩy ảnh đang xem ra khỏi `28 MB`) | **`ProgressiveHomePosterWarmup`**: visible → `1` hàng kế vào RAM (`<= 1/3 posterMaxSize`) → hàng xa chỉ ghi Disk bằng `BlackholeDecoder` (`35 ms`/ảnh) | Mở rộng phạm vi có ảnh sẵn trên ổ đĩa mà **không tốn RAM** |
| Cài đặt "Cập nhật poster" | Cố định **7 ngày (`Weekly`)** (`ImageFreshness.kt:15`) | 4 mức: `Every start` / `Daily` / `Weekly` / `Monthly` | Chỉ ảnh hưởng addon/rating hay đổi ảnh cùng URL |

---

## 3. Kế hoạch triển khai chi tiết theo từng giai đoạn (Phase-by-Phase)

### Phase 1: Giảm Modern Home xuống `550 ms` & Khóa sạch request enrichment/TMDB thừa
> **Mục tiêu**: Đúng **1 mốc thời gian `550 ms`** duy nhất cho cả hình nền, tiêu đề, TMDB/external meta enrichment, `prefetchDetailMeta` và trailer preview trên Modern Home.

| Bước | File | Thay đổi chính xác | Ghi chú an toàn |
|---|---|---|---|
| 1.1 | `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeModels.kt` | Đổi `MODERN_HERO_FOCUS_SETTLE_DELAY_MS` từ `1_000L` → **`550L`** | Poster đầu tiên vẫn hiển thị ngay (`settledHeroItemKey == null`). |
| 1.2 | `app/src/main/java/com/nuvio/tv/ui/screens/home/ClassicHomeContent.kt` | Dòng `752`: truyền tường minh `debounceMs = 1_000L` (thay vì dùng chung `MODERN_HERO_FOCUS_SETTLE_DELAY_MS`) | Giữ nguyên hành vi 1s của Classic Home và `140 ms` của 2 màn Collection (không ảnh hưởng ngoài Modern Home). *Có thể đổi sang `550L` sau nếu bạn muốn.* |
| 1.3 | `app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRows.kt` | Dòng `190`: **xóa** dòng `item.metaPreview?.let { latestOnItemFocus.value(it) }` trong `stableOnItemFocused` | Viền sáng, focus ring, `activeRowKey`, `activeItemIndex`, `focusedCatalogSelection` vẫn phản hồi **frame 0**. |
| 1.4 | `app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModel.kt` | - Tăng `EXTERNAL_META_PREFETCH_FOCUS_DEBOUNCE_MS` từ `220L` → **`550L`** (bảo vệ luôn cả Classic/Grid Home & `HeroCarousel`).<br>- Mở rộng `fun onItemFocus(item: MetaPreview, skipDebounce: Boolean = false) = onItemFocusPipeline(item, skipDebounce)`.<br>- Thêm `fun cancelPendingItemFocusEnrichment()` để hủy `tmdbEnrichFocusJob` & clear `pendingTmdbEnrichItemId` / `enrichingItemId` khi người dùng bắt đầu di chuyển sang poster khác. | Tương thích ngược 100% (`skipDebounce` mặc định `false`). |
| 1.5 | `app/src/main/java/com/nuvio/tv/ui/screens/home/HomeViewModelPresentationPipeline.kt` | - `onItemFocusPipeline(item: MetaPreview, skipDebounce: Boolean = false)`: chỉ gọi `delay(EXTERNAL_META_PREFETCH_FOCUS_DEBOUNCE_MS)` khi `!skipDebounce` (**tránh cộng dồn `550 + 550 = 1.100 ms`**!).<br>- Kiểm tra `if (item.id in prefetchedTmdbIds \|\| ...)`: giữ `addEnrichedPreview` ngay (chỉ đọc RAM), nhưng chỉ gọi `prefetchDetailMeta(item)` **sau khi** đã qua debounce (không gọi sớm khi lướt qua).<br>- Khi đang `cancelPendingItemFocusEnrichment()` mà `tmdbEnrichFocusJob` bị hủy, đảm bảo không ghi đè `_enrichingItemId` của item mới. | Loại bỏ hoàn toàn request TMDB, external meta và detail meta trung gian. |
| 1.6 | `app/src/main/java/com/nuvio/tv/ui/screens/home/HomeScreen.kt` | Truyền `onCancelPendingItemFocus` (hoặc callback nhẹ) xuống `ModernHomeContent` và cập nhật `onItemFocus` gọi `viewModel.onItemFocus(item, skipDebounce = true)` (chỉ cho Modern Home). | Classic/Grid Home vẫn đi qua debounce `550L` của ViewModel. |
| 1.7 | `app/src/main/java/com/nuvio/tv/ui/screens/home/ModernHomeContent.kt` | - Trong `IsolatedReadScope`: thêm `LaunchedEffect(settledHeroItemKey.value)` → resolve item từ `activeRowState.value` theo `settledHeroItemKey.value` và gọi `onItemFocus(metaPreview)` **duy nhất khi item đã settled**.<br>- Trong `LaunchedEffect(currentHeroFocusKey)`: khi `currentHeroFocusKey != currentSettled`, gọi `onCancelPendingItemFocus()` ngay trước `delay(MODERN_HERO_FOCUS_SETTLE_DELAY_MS)`.<br>- Trong `LaunchedEffect` của `onRequestTrailerPreview` (dòng `365`): đổi `delay(150)` → `delay(MODERN_HERO_FOCUS_SETTLE_DELAY_MS)` (và kiểm tra `settledHeroItemKey.value` khớp trước khi gọi) để giữ phím không bắn request trailer thừa. | Đảm bảo **cold start**: poster đầu tiên (`currentSettled == null`) gán `settledHeroItemKey` ngay frame đầu → `onItemFocus` chạy ngay, không chờ `550 ms`! |

---

### Phase 2: Tách làn ưu tiên tải ảnh, `HomeStartCalm` & Mở khóa làn decode Disk-hit (học từ `Nuvio Arc`)
> **Mục tiêu**: Khi khởi động vào Home, **100% băng thông & CPU** đổ vào các poster đang nhìn thấy (`Tiếp tục xem` + các hàng catalog đầu), ảnh có sẵn trên disk không bao giờ xếp hàng chờ ảnh mạng.

| Bước | File | Thay đổi chính xác | Chi tiết kỹ thuật & An toàn RAM |
|---|---|---|---|
| 2.1 | **[MỚI]** `app/src/main/java/com/nuvio/tv/core/image/HomeStartCalm.kt` | Port trực tiếp từ `NuvioTV-Fork` (~36 dòng) | `HOME_START_CALM_MIN_MS = 3_000L`, `HOME_START_CALM_MAX_MS = 8_000L`. Chặn prefetch nền trong 3s đầu (tối đa 8s nếu `visibleRequests > 0`). Reset an toàn khi rời/vào lại app; không bao giờ chặn ảnh đang hiện trên màn hình. |
| 2.2 | **[MỚI]** `app/src/main/java/com/nuvio/tv/core/image/HomePosterLoadingInterceptor.kt` | Tách từ phần lõi `HomePosterLoading.kt` của `NuvioTV-Fork` (giữ `HomePosterLoading.kt` hiện tại gọn gàng) | - `HomePosterViewport` (chứa `firstRow`, `lastRow`, `scrolling`, `visibleRequests`, `lastFocusMoveAtMs`, `progressiveLock`).<br>- `HomePosterPriority(viewport, row, prefetch, progressive)` với hàm `rank()`.<br>- `KnownDiskKeys` (cap `4.000` entry, thread-safe) — phân loại disk-hit tức thì không gọi `openSnapshot()` lặp lại.<br>- `PosterRequestLocks` — khóa gộp request trùng URL/size và **nâng hạng ưu tiên** lên `visible` nếu người dùng cuộn trúng ảnh đang prefetch nền.<br>- `ImagePriorityQueue` 2 làn độc lập:<br>  • `cached` (disk-hit decode): `homePosterDiskDecodeSlots(totalRam, lowRam, cores)` → **`3` làn** trên máy 4 nhân `>= 1.5 GB` (Sony BRAVIA `1.90 GB` / 4 nhân), `2` làn trên máy `< 1.5 GB` hoặc `< 4` nhân.<br>  • `downloads` (network): **`8` luồng** (visible), nền (`prefetch`/`progressive`) tối đa **`2` luồng** (khi đang cuộn giảm còn **`1` luồng**). |
| 2.3 | `app/src/main/java/com/nuvio/tv/core/image/FastImageLoaderFactory.kt` | - Gắn `add(HomePosterLoadingInterceptor(diskDecodeSlots))` vào `components { ... }` (ngay sau `CustomPosterFallbackInterceptor`, trước `Mapper`/`Fetcher`).<br>- Dòng `61`: đổi trần `decodeParallelism` cho box `<= 2560L` từ `2` → **`homePosterDiskDecodeSlots(memoryInfo.totalMem, isLowRamDevice, cores)`** (`3` trên box 4 nhân `>= 1.5 GB`, `2` trên box yếu hơn).<br>- Giữ nguyên `effectiveCacheBytes` trần **`28 MB`** cho `1601..2560 MB` và `20 MB` cho `<= 1600 MB`. | Tăng 50% thông lượng giải mã trên Sony BRAVIA MT5891 (4 nhân) mà **không tăng 1 byte trần memory cache**. |
| 2.4 | `app/src/main/java/com/nuvio/tv/ui/leanback/core/LeanbackArtworkLoader.kt` | - Thêm tham số tùy chọn `priority: HomePosterPriority? = null` vào `loadIntoImageView(...)` và `prefetch(...)`, gắn `.homePosterPriority(priority)` vào `ImageRequest.Builder`.<br>- Nếu `isHoldScrolling == true` vẫn giữ cơ chế bỏ qua tải ảnh mới khi đang giữ cuộn dọc tốc độ cao. | Tương thích ngược 100% với mọi màn Leanback khác (Detail, Cast, Search, Collection). |
| 2.5 | `app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt` + `FastModernHomeRows.kt` + `LeanbackModernRow.kt` + `LeanbackModernRowAdapter.kt` | - Khởi tạo `imageViewport = remember { HomeStartCalm.begin(); HomePosterViewport() }` tại `FastModernHomeRowsList.kt`.<br>- Cập nhật `imageViewport.firstRow`, `lastRow`, `scrolling`, `lastFocusMoveAtMs` theo `verticalRowListState` và focus.<br>- Gắn `HomePosterPriority(imageViewport, rowIndex, prefetch = false)` khi `LeanbackModernRowAdapter` gọi `loadIntoImageView` cho card đang hiện, và `prefetch = true` cho `prefetchItemAt`.<br>- Trong `LaunchedEffect` vertical prefetch (`FastModernHomeRowsList.kt:795`): chờ `HomeStartCalm.awaitEnd { imageViewport.visibleRequests.get() > 0 }` trước khi bắn prefetch hàng ẩn.<br>- Trong `scheduleInitialEdgePrefetch` (`LeanbackModernRowAdapter.kt:2004`): hoãn nhẹ tới khi `HomeStartCalm` kết thúc (trừ khi hàng đang có focus). | Đảm bảo **hàng `Tiếp tục xem` + hàng catalog đầu tiên** chiếm trọn 100% làn mạng + decode trong 3s đầu khởi động. |

> [!WARNING]
> **Lưu ý kiểm tra `HomePosterPriority` + `CustomPosterFallbackInterceptor` + `diskCacheKey`**:
> Khi tính `diskKey` trong `HomePosterLoadingInterceptor`, phải dùng **đúng** `request.diskCacheKey ?: sizedHomeArtworkUrl(url, width, height)` (khớp 100% `Mapper<String, String>` trong `FastImageLoaderFactory.kt:103`) để tránh đánh trượt cache hoặc gán sai làn `cached` vs `downloads`.

---

### Phase 3: Warm-up nền từng ảnh khi đứng yên (`ProgressiveHomePosterWarmup`)
> **Mục tiêu**: Lấp đầy trước các poster ngoài màn hình của hàng đang xem và các hàng bên dưới (như trải nghiệm "load hết ảnh" ở Nuvio Arc) mà **không gây giật hay đầy RAM `28 MB`**.

| Bước | File | Thay đổi chính xác | Ghi chú an toàn RAM |
|---|---|---|---|
| 3.1 | **[MỚI]** `app/src/main/java/com/nuvio/tv/ui/screens/home/FastHomePosterWarmup.kt` | Phiên bản tối giản của `ProgressiveHomePosterWarmup.kt` thiết kế riêng cho `FastModernHomeRowsList` (`rowGrids` / `HorizontalGridView` thay vì `LazyListState`):<br>- Chờ `HomeStartCalm.awaitEnd(...)` + `idle()` + `1.200 ms` sau lần bấm phím cuối.<br>- **Pha 1**: Poster ngoài màn hình của các **hàng đang nhìn thấy**.<br>- **Pha 2**: `1` hàng kế tiếp (box `<= 2.3 GB`) hoặc `3` hàng kế tiếp (box `> 2.3 GB`) nạp vào **MemoryCache** với trần **`<= 1/3` `posterMaxSize`** (tối đa `~7 MB` trên box 2GB).<br>- **Pha 3 (chỉ lưu Disk)**: các poster xa hơn nạp xuống **disk cache** bằng `memoryCachePolicy(CachePolicy.DISABLED)` + `decoderFactory(BlackholeDecoder.Factory())` (`35 ms`/ảnh, `1` request mỗi lần, dừng ngay khi người dùng bấm/cuộn). | `BlackholeDecoder` lưu file gốc xuống disk mà **không cấp phát Bitmap**, giúp cuộn xuống là giải mã từ disk siêu nhanh và **0 nguy cơ OOM**. Kiểm tra `coil3.decode.BlackholeDecoder` có sẵn trong Coil 3 hiện tại trước khi code. |
| 3.2 | `app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt` | Gắn `FastHomePosterWarmup(...)` ngay bên cạnh `LaunchedEffect` vertical prefetch; truyền `imageViewport`, `carouselRows`, `rowGrids`, `focusedItemByRow`, `verticalRowListState`. | Tự hủy & khởi động lại an toàn khi cuộn/đổi catalog. |

---

### Phase 4 (Tùy chọn): Bổ sung cài đặt "Cập nhật poster" 4 mức giống Nuvio Arc
> **Không bắt buộc để tăng tốc**, chỉ thêm nếu bạn muốn chủ động chọn tần suất kiểm tra ảnh từ RPDB / TopPosters / addon.

1. `app/src/main/java/com/nuvio/tv/core/image/ImageFreshness.kt`:
   - Thêm enum `PosterUpdateInterval` (`EVERY_START`, `DAILY`, `WEEKLY` mặc định, `MONTHLY`) + `PosterUpdates` state + `savedImageDecision(...)` (TMDB/metahub/fanart/tvdb/amazon luôn giữ tối thiểu 7 ngày).
   - Cập nhật `FreshnessFloorCacheStrategy` đọc `PosterUpdates.interval`.
2. `app/src/main/java/com/nuvio/tv/data/local/ImagePerformancePreferences.kt`:
   - Lưu `poster_updates` vào `SharedPreferences("image_performance")` và đồng bộ vào `PosterUpdates.interval` khi khởi động.
3. `app/src/main/java/com/nuvio/tv/ui/screens/settings/AdvancedSettingsViewModel.kt` + `NetworkSettingsScreen.kt` + `res/values/strings.xml` + `res/values-vi/strings.xml`:
   - Thêm dòng cài đặt "Cập nhật poster" (*Poster updates*) trong Cài đặt nâng cao.
   - *(Lưu ý quy tắc Diff Budget: **chỉ thêm chuỗi ở `values/strings.xml` và `values-vi/strings.xml`**, không đụng non-VI locale nào khác!)*

---

## 4. Ràng buộc & Rủi ro đã kiểm tra

> [!WARNING]
> **Rủi ro & Cách phòng ngừa**:
> 1. **Cộng dồn độ trễ (`550 + 550 = 1.100 ms`)**: giải quyết triệt để bằng `skipDebounce = true` riêng cho Modern Home khi `ModernHomeContent` đã chờ `550 ms`.
> 2. **Race condition khi hủy `onItemFocus`**: `cancelPendingItemFocusEnrichment()` chỉ clear `pendingTmdbEnrichItemId` / `_enrichingItemId` và cancel job cũ; mọi cập nhật cuối trong coroutine phải check `pendingTmdbEnrichItemId == item.id`.
> 3. **Mất đồng bộ `diskCacheKey`**: `HomePosterLoadingInterceptor` phải dùng chung `sizedHomeArtworkUrl(url, w, h)` với `FastImageLoaderFactory`'s `Mapper`.
> 4. **RAM trên Sony BRAVIA (`1.90 GB`, `0 MB` swap)**: giữ nguyên trần memory cache `28 MB`; pha 2 warm-up giới hạn `<= 1/3` `posterMaxSize`; pha 3 chỉ dùng `BlackholeDecoder` (disk-only).
> 5. **Diff Budget Gate**: không đụng `ModernHomeRows.kt`, `ModernHomeRowsList.kt`, `app/build.gradle.kts`, `PlayerSettingsDataStore.kt`, `proguard-rules.pro`, `compose_stability_config.conf`, `values/ids.xml`, và không sửa file `strings.xml` ngôn ngữ ngoài `vi`/default.

---

## 5. Kế hoạch kiểm chứng (Verification Plan)

### A. Kiểm tra tự động (Automated)
1. **Diff Budget Gate**:
   `powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-upstream-diff-budget.ps1` → **`DIFF BUDGET GATE PASSED!`**
2. **Unit Tests (`:app:testFullDebugUnitTest`)**:
   - Tạo mới `HomePosterLoadingTest.kt`: kiểm tra `HomeStartCalm`, `homePosterDiskDecodeSlots` (Sony BRAVIA 1.90 GB / 4 nhân → `3` làn), `PosterRequestLocks` nâng hạng `prefetch → visible`, `KnownDiskKeys` eviction, và `ImagePriorityQueue` (`background` giới hạn `2` / `1` khi cuộn).
   - Cập nhật/chạy `ModernHeroBackdropSettleTest`, `ModernHeroSceneStateTest`, `ContinueWatchingImageModelTest`, `LeanbackCardExpandSpecTest`.
3. **Biên dịch & Đóng gói tuần tự** (tuyệt đối không chạy song song):
   - `.\gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain`
   - `.\gradlew.bat :app:assembleFullRelease --console=plain`

### B. Đo kiểm thực tế trên Sony BRAVIA (`192.168.7.139:5555`)
1. Cài đè `adb install -r` (giữ nguyên 100% dữ liệu) + `cmd package compile -m speed-profile -f com.nuvio.tv.fast`.
2. **Test 1 — Độ trễ `550 ms` Modern Home**:
   - Chụp mốc `t=0ms` (trước bấm), bấm nhanh `RIGHT` 3 lần rồi chụp ngay (`< 400 ms` sau phím cuối) → xác nhận ảnh nền + logo/mô tả vẫn giữ nguyên phim cũ.
   - Chụp lại sau `800 ms` → xác nhận cả ảnh nền + logo/mô tả đã chuyển đồng bộ sang phim mới.
3. **Test 2 — Chặn request enrichment/TMDB thừa**:
   - Bấm nhanh `RIGHT` 10 lần (cách `220 ms`/phím), đếm log `tmdb` / `external meta` / `getMetaFromAllAddons` trong `logcat` → mục tiêu **`0` request cho 9 phim lướt qua**, chỉ **`1` request** cho phim dừng cuối sau `550 ms`.
4. **Test 3 — Tốc độ tải ảnh khi khởi động lạnh (`am force-stop` → `am start`)**:
   - Chụp màn hình tại các mốc **`3s`, `5s`, `8s`, `12s`, `16s`** và so sánh số lượng poster đã vẽ xong với bản cũ (`cw_verify.png` ở `16s` trước đó vẫn còn 2 thẻ trống).
   - Đo `dumpsys meminfo com.nuvio.tv.fast` (PSS mục tiêu không vượt ngưỡng ổn định cũ) và `dumpsys gfxinfo` + `logcat "*:E"` (`0` exception / OOM).
