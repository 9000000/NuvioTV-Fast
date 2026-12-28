# PLAN — Audit 11 lỗi Sentry 14 ngày gần nhất (`nuviotv-fast`)

- **Ngày kiểm tra:** `2026-12-15`
- **Nguồn Sentry:** `https://9000000-os.sentry.io/issues/?project=4512552407924816&statsPeriod=14d` (`is:unresolved`, **11/11 issues**)
- **Trạng thái repo đối chiếu:** nhánh `tet1`, HEAD `c4ab476ca` (`feat: add Live TV deep linking support and guide screen`), sau merge `upstream/dev` (`52412246e`) và sau tag `v1.9.9` (`6becc11ec`). Working tree sạch.
- **Phạm vi `/plan`:** Chỉ phân tích và lập kế hoạch khắc phục; **chưa sửa code nguồn, chưa commit**.

> [!IMPORTANT]
> **`NUVIOTV-FAST-R` (`OutOfMemoryError`) ĐÃ XẢY RA TRÊN BẢN MỚI NHẤT `1.9.9 (1243)`** (3 events, last seen 8 giờ trước khi chụp snapshot) và dòng code gây lỗi vẫn y nguyên ở `HEAD` (`c4ab476ca`). Đây là lỗi ưu tiên số 1.

> [!WARNING]
> **`NUVIOTV-FAST-P` (`NullPointerException`) đang Escalating với 12 events** trên `1.9.7 (1242)` nhưng stack trace chỉ dừng trong `kotlinx.coroutines.flow.internal.ChannelFlowTransformLatest$flowCollect$3` trên `Dispatchers.IO` (`LimitedDispatcher$Worker`). Chưa thể loại trừ khỏi bản mới nhất vì không có commit nào sau `v1.9.7` xử lý lỗi này.

> [!NOTE]
> Dữ liệu nhạy cảm trong Sentry breadcrumbs (URL addon có token/config, email, device ID) đã được lược bỏ hoàn toàn khỏi tài liệu này.

---

## 1. Bảng tổng hợp 11 lỗi unresolved (14d)

| Ưu tiên | Short ID | Issue ID | Loại lỗi | Events | Release trên Sentry | Thiết bị / OS chính | Trạng thái ở `HEAD` (`c4ab476ca`) | Vị trí / Nguyên nhân gốc |
| :--- | :--- | :--- | :--- | ---: | :--- | :--- | :--- | :--- |
| **P0** | **`NUVIOTV-FAST-R`** | `167920372` | `OutOfMemoryError` | 3 | **`1.9.9 (1243)`** | TCL Smart TV, Android 14 (MT9689, 630 MiB free RAM) | **Vẫn còn (đã xác nhận)** | [ProfileSettingsSyncService.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/ProfileSettingsSyncService.kt#L684-L695) (`buildFeatureSignature` line 690 + `buildSettingsSignature` line 624): `encoded.toString()` cấp phát ~80 MB UTF-16 (`80,241,624` bytes) cho 1 preference lớn; cộng thêm [CustomCloudSyncBridge.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/custom/CustomCloudSyncBridge.kt#L136-L163) mirror `livetv_playlists_blob` không kiểm tra kích thước / không spill ra file. |
| **P0** | **`NUVIOTV-FAST-V`** | `168167844` | `ComposeRuntimeError` | 1 | `1.9.7 (1242)` | FPT Play Box +, Android 10 (1.9 GiB RAM) | **Vẫn còn (đã xác nhận)** | `pending composition has not been applied` khi remove `AndroidView` đang giữ View focus (`removeAndroidView` → `rootViewRequestFocus` → `subcompose`). [FastModernHomeRowsList.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/FastModernHomeRowsList.kt#L868-L928) chỉ guard khi `carouselRows` đổi; **thiếu** pre-detach focus evacuation ở [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt#L453-L466) (dùng trong [MetaDetailsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/detail/MetaDetailsScreen.kt#L3005)) và [FastNativeSidebarScaffold.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L525-L565). |
| **P0/P1** | **`NUVIOTV-FAST-P`** | `167753660` | `NullPointerException` *(Escalating)* | **12** | `1.9.7 (1242)` | 83% SM-S938U, Android 15 | **Chưa xác nhận / Khả năng cao vẫn còn** | `Flow.collect(...) on a null object reference` tại `ChannelFlowTransformLatest$flowCollect$3.invokeSuspend(:23)` trên `LimitedDispatcher$Worker` (sau các request `meta/series`, TMDB `/3/find`, `catalog/movie`, `nuvio.tv/api/shows/.../season-ratings` 404). Không có fix rõ ràng sau `v1.9.7`; cần rà init-order / R8 / nullable `Flow` và thêm context nếu cần. |
| **P1** | **`NUVIOTV-FAST-M`** | `166984932` | `IllegalArgumentException` | 1 | `1.9.7 (1242)` | MiTV-MOOQ0, Android 10 | **Vẫn còn (chưa xử lý triệt để)** | `offset(2) is out of bounds [0, 0)` tại `TextLayoutResult.getBoundingBox` khi focus bounce gọi `CoreTextFieldKt.startInputSession` → `notifyFocusedRect`. Commit `b99497371` sau `v1.9.7` chỉ chặn IME reset rỗng trong 500ms, nhưng [SearchScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchScreen.kt#L1397-L1403) vẫn mutate `fieldValue` ngay trong composition và chưa clamp `selection`. |
| **P1** | **`NUVIOTV-FAST-J`** | `166878579` | `ANR` | 1 | `1.9.7 (1242)` | SWTV-22AE, Android 14 | **Vẫn còn (đã xác nhận)** | Main thread kẹt trong `__futex_wait_ex` / `pthread_cond_wait` khi gọi JNI `MPV.getPropertyDouble` từ [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt#L332-L344) (`currentPositionMs()`, 4–5 lệnh JNI đồng bộ), gọi từ vòng lặp [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt#L393). |
| **P2** | **`NUVIOTV-FAST-K`** | `166947081` | `Background ANR` | 1 | `1.9.6 (1241)` | 4K Google TV Stick, Android 14 | **Vẫn còn (đã xác nhận)** | Main thread chờ `SharedPreferencesImpl.awaitLoadedLocked` trong [ServerConfigurationStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ServerConfigurationStore.kt#L15-L40), gọi đồng bộ từ Hilt `provideActiveServerConfiguration` ngay trong `NuvioApplication.onCreate()`. |
| **P2** | **`NUVIOTV-FAST-N`** | `167746131` | `SIGSEGV` *(native)* | 1 | `1.9.7 (1242)` | Android 8.0.0 | **Không đủ bằng chứng / Theo dõi** | `libandroid_runtime` `android::bitmap::createBitmap` khi burst TMDB `/images`, `/collection`, `/videos`. [FastImageLoaderFactory.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/image/FastImageLoaderFactory.kt#L119-L156) đã giới hạn RAM/cache và `maxBitmapSize`; khó kết luận nếu thiếu tombstone/memory context trên Android 8.0. |
| **Theo dõi** | **`NUVIOTV-FAST-9`** | `166392980` | `ANR` *(Regressed)* | 2 | `1.9.4 (1239)`, `1.9.7 (1242)` | Pixel 6 Pro, Android 12 (50%) | **Không đủ stack frame app** | `syscall` → `WaitHoldingLocks` → `nSyncAndDrawFrame` → `HardwareRenderer.syncAndDrawFrame` (frame sync / RenderThread stall). |
| **Theo dõi** | **`NUVIOTV-FAST-T`** | `168162119` | `ANR` | 1 | `1.9.7 (1242)` | Android 12 | **Không đủ stack frame app** | `syscall` → `WaitHoldingLocks` → `art::JNI<T>::FindClass` → `NativeDisplayEventReceiver::dispatchVsync` → `nativePollOnce`. |
| **Theo dõi** | **`NUVIOTV-FAST-S`** | `168022119` | `ANR` | 1 | `1.9.7 (1242)` | Android 11 | **Không đủ stack frame app** | `NodeCoordinator.isAttached` → `touchBoundsInRoot` → `getAllUncoveredSemanticsNodesToIntObjectMap` → `checkForSemanticsChanges` (quét semantics/accessibility tree của Compose). |
| **Theo dõi** | **`NUVIOTV-FAST-Q`** | `167783151` | `Background ANR` | 1 | `1.9.7 (1242)` | 4K Google TV Stick, Android 14 | **Không đủ stack frame app** | `syscall` → `WaitHoldingLocks` → `android::GetReferent` → `dispatchVsync` → `nativePollOnce` (GC/weak-ref stall trên TV yếu). |

### Thống kê nhanh
- **5 lỗi đã xác nhận vẫn còn trong code mới nhất (`HEAD` `c4ab476ca`):** `R`, `V`, `M`, `J`, `K`.
- **1 lỗi cần điều tra sâu (ưu tiên cao do 12 events):** `P`.
- **5 lỗi không đủ stack frame app / native hệ thống (tạm theo dõi):** `N`, `9`, `T`, `S`, `Q`.
- **Ghi nhận phụ từ breadcrumbs (`P`, `V`):** API `GET https://nuvio.tv/api/shows/<id>/season-ratings` trả `404` và TMDB `/3/tv/<id>/videos` có thể bị gọi lặp (không phải nguyên nhân crash, có thể tối ưu sau).

---

## 2. Mục tiêu & Ngoài phạm vi

### Mục tiêu
1. Chấm dứt OOM khi đồng bộ profile (`NUVIOTV-FAST-R`) trên thiết bị RAM thấp và mọi profile đang chứa blob Live TV inline cũ.
2. Loại bỏ đường gây `ComposeRuntimeError` khi tháo `AndroidView` giữ focus (`NUVIOTV-FAST-V`).
3. Tìm và khóa chặt nguồn `NullPointerException` trong `ChannelFlowTransformLatest` (`NUVIOTV-FAST-P`) mà không đoán mò.
4. Khắc phục crash `IllegalArgumentException` ở ô tìm kiếm (`NUVIOTV-FAST-M`) và ANR từ JNI mpv (`NUVIOTV-FAST-J`).
5. Giảm rủi ro Background ANR khi khởi động lạnh (`NUVIOTV-FAST-K`).
6. Tuân thủ `scripts/check-upstream-diff-budget.ps1` (`PASSED`), không chạm `strings.xml` ngôn ngữ khác ngoài `values-vi`.

### Ngoài phạm vi
- Không "fix đoán" cho 4 ANR hệ thống/syscall (`9`, `T`, `S`, `Q`) hay native segfault Android 8.0 (`N`) khi chưa có thêm telemetry hoặc reproduce thực tế.
- Không sửa các commit merge/Live TV deep link hiện có (`52412246e`, `c4ab476ca`).
- Không commit/push hoặc deploy release trong bước lập kế hoạch.

---

## 3. Chuỗi phụ thuộc triển khai

```mermaid
flowchart LR
    P1["Phase 1 (P0): R (OOM Sync) + V (Focus Evac)"] --> P2["Phase 2 (P0/P1): P (Flow NPE Audit & Guard)"]
    P2 --> P3["Phase 3 (P1): M (SearchScreen) + J (MPV ANR)"]
    P3 --> P4["Phase 4 (P2): K (ServerConfig I/O) + N/Telemetry"]
    P4 --> V["Verify: Unit Tests + Compile + Diff Budget + TV Test"]
```

---

## 4. Phân rã kỹ thuật theo Phase

### Phase 1 — P0: Chặn crash production nghiêm trọng (`R` & `V`)

#### 1A. `NUVIOTV-FAST-R` — OOM tại `ProfileSettingsSyncService.buildFeatureSignature`
- **Bằng chứng hiện tại:**
  - `ProfileSettingsSyncService.kt:684-695`: gọi `encodePreferenceValue(rawValue)?.let { key.name to encoded.toString() }`, sau đó nối toàn bộ thành 1 chuỗi lớn tại dòng `624` (`signatures += "$feature={...}"`).
  - `ProfileSettingsSyncService.kt:480-501` (`exportSettingsBlob`): vẫn serialize toàn bộ preference (gồm cả chuỗi khổng lồ nếu có).
  - `CustomCloudSyncBridge.kt:136,163`: copy trực tiếp `LiveTvStorage.loadPlaylistsBlob()` vào DataStore `custom_extra_settings.livetv_playlists_blob`, **không** đi qua `LiveTvStorage.spillOversizedLocalPlaylists` (`LOCAL_SPILL_THRESHOLD = 64 * 1024`, [LiveTvStorage.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvStorage.kt#L59-L89)) và không có giới hạn dung lượng.
- **Giải pháp đề xuất:**
  1. **Hash streaming cho signature** trong [ProfileSettingsSyncService.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/ProfileSettingsSyncService.kt#L620-L702): thay việc build `String` khổng lồ ở cả `buildFeatureSignature(Preferences, String)` lẫn `buildFeatureSignature(JsonObject, String)` bằng `MessageDigest.getInstance("SHA-256")` (encode từng chunk ký tự UTF-8 nhỏ vào `digest.update(...)`, không bao giờ gọi `encoded.toString()` trên value dài) → bộ nhớ O(1).
     - Kiểm tra trước khi sửa: `skipNextPushSignature` chỉ lưu trong RAM để so local vs remote trong cùng phiên, không persist ra server nên đổi format sang SHA-256 hex hoàn toàn tương thích.
  2. **Chặn & dọn blob quá cỡ** trong [CustomCloudSyncBridge.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/custom/CustomCloudSyncBridge.kt#L131-L170):
     - Giới hạn an toàn cho `livetv_playlists_blob` khi mirror lên cloud snapshot (ví dụ `MAX_CLOUD_BLOB_BYTES = 256 * 1024` — hoặc chạy guard tương đương `spillOversizedLocalPlaylists` nếu chứa nội dung M3U inline chưa spill).
     - Nếu DataStore `custom_extra_settings` đang còn key `livetv_playlists_blob` cũ vượt ngưỡng, xóa/không mirror để `exportSettingsBlob` cũng không OOM khi push.
  3. **Guard phòng thủ ở `exportSettingsBlob`** (`ProfileSettingsSyncService.kt:489`): bỏ qua giá trị String đơn lẻ vượt ngưỡng an toàn (log `feature`, `key`, `length` — không log nội dung) và gửi cảnh báo nhẹ qua Log/Sentry breadcrumb.
  4. **Unit test:** thêm test kiểm tra signature giống hệt nhau giữa `Preferences` và `JsonObject` (kể cả `layout_settings` normalization) và test chuỗi lớn 10–20 MB không gây cấp phát chuỗi nhân đôi.

#### 1B. `NUVIOTV-FAST-V` — `ComposeRuntimeError` khi remove `AndroidView` giữ focus
- **Bằng chứng hiện tại:**
  - `onRelease` của `AndroidView` chạy **sau** `removeAndroidView()`, nên quá muộn để tránh `ViewGroup.removeViewInternal()` → `rootViewRequestFocus()` → `AndroidComposeView.requestFocus()` → `subcompose()`.
  - `FastModernHomeRowsList.kt:868-928` đã có pre-detach evacuation cho `carouselRows` thay đổi, nhưng còn khoảng trống:
    1. [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt#L453-L466): khi `!isFocusEnabled` chỉ set `FOCUS_BLOCK_DESCENDANTS` mà không `clearFocus()` trước; và khi item rời khỏi `LazyColumn` ở `MetaDetailsScreen.kt:3005` chưa có bước evacuate focus trước `applyChanges`.
    2. [FastNativeSidebarScaffold.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/FastNativeSidebarScaffold.kt#L525-L565): `NativeSidebarView` khi thu gọn/chuyển route chưa `clearFocus()` + chuyển focus về `contentFocusRequester` đồng bộ trước khi composable bị tháo.
    3. [ModernRowFloatingFocusRingView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/home/ModernRowFloatingFocusRingView.kt#L949-L973): `clearChildFocus` chỉ check `isDetaching` khi `carouselRows` đổi, chưa phủ tình huống scroll/exit route.
- **Giải pháp đề xuất:**
  1. Ở `LeanbackNativeRow.kt:456`: gọi `if (gridView.hasFocus()) gridView.clearFocus()` trước khi đổi `descendantFocusability = FOCUS_BLOCK_DESCENDANTS`; đồng thời rà `DisposableEffect` / helper evacuate focus trước khi rời section ở `MetaDetailsScreen`.
  2. Ở `FastNativeSidebarScaffold.kt`: trong `onDrawerItemClick` / `onNavigateRight` / transition đóng sidebar, đồng bộ `nativeSidebarRef?.takeIf { it.hasFocus() }?.clearFocus()` trước khi đổi `isSidebarExpanded = false` để gỡ `AndroidView`.
  3. Rà mọi `AndroidView` bọc `HorizontalGridView`/`RecyclerView` trong `MetaDetailsScreen` để đảm bảo nếu `hasFocus()` khi đổi `isFocusEnabled` hoặc đổi tab/season/route thì clear/chuyển focus về Compose container trước `applyChanges`.
  4. Lưu ý **Diff Budget**: ưu tiên sửa gọn trong các file fork (`FastModernHomeRowsList.kt`, `FastNativeSidebarScaffold.kt`, `LeanbackNativeRow.kt`) thay vì chỉnh rộng `MetaDetailsScreen.kt`.

---

### Phase 2 — P0/P1: Điều tra & khóa `NUVIOTV-FAST-P` (`ChannelFlowTransformLatest` NPE, 12 events)

- **Sự thật đã xác nhận:**
  - Lỗi: `Attempt to invoke interface method 'Flow.collect(FlowCollector, Continuation)' on a null object reference` tại `ChannelFlowTransformLatest$flowCollect$3.invokeSuspend(:23)` trên `LimitedDispatcher$Worker` (`Dispatchers.IO`).
  - Xảy ra trên `1.9.7 (1242)` (83% `SM-S938U`, Android 15), 12 events — Escalating.
  - Ở `HEAD`, các caller phổ biến đã rà qua (`MemberAccessRepository.kt:61`, `TraktTrackingProgressProvider.kt:91`, `MdbListTrackingProgressProvider.kt:55`, `StreamRepositoryImpl.kt:583`, `LibraryRepositoryImpl.kt:102-195`, `WatchProgressRepositoryImpl.kt:467-513`, `EpisodeShuffleStore.kt:31`, `MetaDetailsViewModel.kt:530-605`) không thấy receiver nullable trực tiếp.
- **Kế hoạch điều tra trước khi sửa:**
  1. Kiểm tra bytecode / R8 mapping (`mapping.txt` của bản `1.9.7 (1242)` nếu còn lưu artifact build/Sentry ProGuard) để xác định coroutine class nào đứng ngay trên `ChannelFlow$collectToFun$1`.
  2. Rà tất cả 40+ file dùng `.flatMapLatest` / `.transformLatest` / `.mapLatest` (đặc biệt những file trong `ui/screens/home/`, `core/calendar/`, `core/party/`, `data/local/*DataStore.kt`, và `MainActivity.kt:836`) tìm **init-order hazard**: property `val x = someLaterVal.flatMapLatest { ... }` hoặc truy cập `val` chưa khởi tạo trong `init { }`.
  3. Kiểm tra thêm khả năng `kotlinx-coroutines` version mismatch hoặc bug R8 inlining trong `app/build.gradle.kts` / `proguard-rules.pro` (đối chiếu với `SM-S938U` Android 15 / ART).
  4. **Đầu ra của Phase 2:** sửa đúng root cause nếu tìm thấy init-order/R8 rule; nếu vẫn chưa tái hiện được sau bước rà, **không** bọc `try/catch` nuốt lỗi toàn cục — thay vào đó bổ sung `CoroutineExceptionHandler` / Sentry tag nhẹ ghi tên pipeline ở nghi phạm chính (và upload ProGuard mapping cho các bản build mới để đọc được đầy đủ frame).

---

### Phase 3 — P1: Sửa `NUVIOTV-FAST-M` (SearchScreen) & `NUVIOTV-FAST-J` (MPV ANR)

#### 3A. `NUVIOTV-FAST-M` — `IllegalArgumentException: offset(2) is out of bounds [0, 0)`
- **Bằng chứng hiện tại:** [SearchScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/search/SearchScreen.kt#L1397-L1414) là nơi duy nhất gọi `TextFieldValue(` trong toàn bộ `app/src/main/java`:
  - Vẫn mutate `fieldValue = TextFieldValue(text = query, selection = TextRange(query.length))` **trực tiếp trong composition** (dòng `1400-1403`).
  - Commit `b99497371` (sau `v1.9.7`) chỉ giải quyết case Leanback IME gửi chuỗi rỗng giả khi focus lại trong 500ms, chưa giải quyết lệch giữa `selection` và `TextLayoutResult` khi `focus` bounce / `clear` nhanh.
- **Giải pháp đề xuất:**
  1. Đưa việc đồng bộ `fieldValue` theo `query` ra khỏi body composition (`LaunchedEffect(query)` hoặc derived safe `TextFieldValue` có `selection` clamped vào `0..text.length`).
  2. Trong `onValueChange`: luôn coerce `newValue.selection` (`start`/`end` vào `0..newValue.text.length`) và `composition` nếu khác null trước khi gán `fieldValue`.
  3. Kiểm tra lại luồng focus-regain (commit `b99497371`) + nút clear + voice search để không hồi quy.

#### 3B. `NUVIOTV-FAST-J` — ANR tại `NuvioMpvSurfaceView.currentPositionMs()`
- **Bằng chứng hiện tại:** [NuvioMpvSurfaceView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/NuvioMpvSurfaceView.kt#L332-L344) thực hiện 4–5 lệnh JNI đồng bộ (`time-pos/full` / `time-pos`, `audio-pts`, `seeking`, `audio-delay`) mỗi vòng polling từ [PlayerRuntimeControllerPlaybackEvents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerPlaybackEvents.kt#L393). Khi libmpv giữ lock (buffering/seek/codec stall), main thread bị ANR.
- **Giải pháp đề xuất:**
  1. Cache các giá trị `time-pos`, `audio-pts`, `seeking`, `audio-delay` (và cân nhắc `duration/full`) bằng `@Volatile` / `AtomicReference` cập nhật qua **mpv property observer** (`mpv.observeProperty(...)` trên callback thread sẵn có của libmpv) — hoặc chuyển bước đọc `currentPositionMs()`/`durationMs()` khỏi main thread (dùng single-thread dispatcher có timeout/drop khi bận).
  2. Đảm bảo `mpvPlaybackPositionSec(...)` dùng snapshot nhất quán và reset cache khi load file mới / release player.
  3. Cân nhắc mở rộng cho `isPausedForCacheNow()` / `isCoreIdleNow()` nếu chúng cũng gọi JNI đồng bộ trên main thread trong cùng vòng `startProgressUpdates()`.

---

### Phase 4 — P2: `NUVIOTV-FAST-K` + Theo dõi nhóm Native/Syscall (`N`, `9`, `T`, `S`, `Q`)

#### 4A. `NUVIOTV-FAST-K` — Background ANR tại `ServerConfigurationStore.loadActive()`
- **Bằng chứng hiện tại:** [ServerConfigurationStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ServerConfigurationStore.kt#L15-L40) gọi `context.getSharedPreferences(...).getBoolean(...)` đồng bộ từ Hilt `provideActiveServerConfiguration` trong `NuvioApplication.onCreate()`.
- **Giải pháp đề xuất:**
  - Cache `ServerConfiguration` trong bộ nhớ (`@Volatile private var cached: ServerConfiguration?`) và invalidate/update trong `saveCustom()` / `useOfficial()` để mọi lần đọc sau là O(1) không chạm disk.
  - Để xử lý cả cold-start `awaitLoadedLocked` trên flash TV chậm: rà nơi gọi `provideActiveServerConfiguration` — nếu flavor không bật custom server thì đã return sớm ở dòng `16`; nếu bật custom server thì đọc snapshot nhẹ qua `StrictMode`-safe path hoặc defer khởi tạo các client chỉ cần `ServerConfiguration` sau frame đầu / trên background (hoặc giữ nguyên hành vi sync nếu provider được inject sớm bởi Retrofit/Supabase, chỉ làm lazy provider). Đánh giá chi tiết trước khi chỉnh DI graph để tránh làm chậm/rối startup.

#### 4B. Theo dõi `NUVIOTV-FAST-N`, `9`, `T`, `S`, `Q` (chưa sửa code ngay)
- **`N` (`android::bitmap::createBitmap` SIGSEGV, Android 8.0):** chỉ kiểm tra lại xem `FastImageLoaderFactory` có đường decode nào bỏ qua `maxBitmapSize` không; giữ theo dõi nếu chỉ 1 event trên Android 8.0.
- **`9` (`nSyncAndDrawFrame`), `T` (`JNI::FindClass` trong `dispatchVsync`), `Q` (`GetReferent` trong `dispatchVsync`):** đặc trưng stall GPU/GC trên runtime hệ thống; theo dõi thêm sau khi phát hành bản có fix `R`, `V`, `J`, `K` (vì giảm áp lực heap từ `R` và bỏ JNI block từ `J` có thể gián tiếp kéo giảm cả `T`/`Q`!).
- **`S` (`NodeCoordinator.isAttached` / `getAllUncoveredSemanticsNodesToIntObjectMap`):** kiểm tra riêng nếu xuất hiện lại với tần suất cao (cân nhắc `clearAndSetSemantics` cho các card lặp nếu accessibility service đang bật).
- **Cải thiện observability (khuyến nghị):** đảm bảo CI upload ProGuard mapping lên Sentry cho mỗi release để các stack frame sau (`P`, `R`, v.v.) luôn symbolicated đầy đủ, và ghi nhớ kiểm tra lại endpoint `nuvio.tv/api/shows/<id>/season-ratings` (404).

---

## 5. Kế hoạch kiểm chứng (Verification Plan)

Sau khi người dùng duyệt triển khai từng phase:
1. **Unit tests mục tiêu:**
   - `ProfileSettingsSyncService` signature parity + large-blob test (`R`).
   - `CustomCloudSyncBridge` blob size cap / cleanup test (`R`).
   - Search query/selection clamping tests (`M`), nếu tách helper thuần Kotlin.
   - `NuvioMpvSurfaceView` cached position/reset helper test (`J`).
   - `ServerConfigurationStore` cache invalidation test (`K`).
   - Test hồi quy Focus/AutoSync/LiveTV hiện có nếu chạm code chung.
2. **Build compile đa flavor:**
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin`
   - `.\gradlew.bat :app:assembleFullDebug`
3. **Upstream Diff Budget:**
   - `powershell -File scripts/check-upstream-diff-budget.ps1` → bắt buộc `PASSED`.
4. **Kiểm tra thực tế trên TV / thiết bị yếu:**
   - `R`: sync profile có Live TV M3U lớn (>1 MB / localfile) trên TV RAM ≤ 2 GB → không OOM, `logcat` không spike heap.
   - `V`: mở TV show trên `MetaDetailsScreen`, cuộn nhanh qua `LeanbackNativeRow`, đóng/mở sidebar liên tục khi đổi route → không crash `ComposeRuntimeError`.
   - `M`: mở Search, gõ nhanh, bấm Back/focus lại ô tìm kiếm, bấm Clear, thử Voice search → không crash `offset ... out of bounds`.
   - `J`: phát stream MPV, tua nhanh/mạng chậm → UI vẫn phản hồi mượt, không ANR.
5. **Đối chiếu Sentry sau release:** theo dõi `1.9.10+` trong 7–14 ngày, xác nhận `R`, `V`, `M`, `J`, `K` ngừng phát sinh event mới trước khi bấm Resolve.

---

## 6. Rủi ro & Điểm cần chốt với người dùng

1. **Ngưỡng `MAX_CLOUD_BLOB_BYTES` cho `livetv_playlists_blob` (`R`):** đề xuất `256 * 1024` (256 KB) — đủ cho hàng chục playlist URL/metadata, chặn hoàn toàn nội dung M3U inline vài chục MB; xác nhận xem bạn có muốn ngưỡng khác (ví dụ 512 KB) không?
2. **Chiến lược `NUVIOTV-FAST-P` (12 events):** bạn có còn file `mapping.txt` của bản release `1.9.7 (1242)` hoặc có thể kiểm tra ProGuard Mapping tab của issue `167753660` trên Sentry không? (Dù không có vẫn sẽ rà toàn bộ ~40 file dùng `flatMapLatest`/`transformLatest`/`mapLatest`.)
3. **Phạm vi thực hiện ngay:** đề xuất làm **Phase 1 (`R` + `V`) + Phase 2 (rà `P`)** trước, rồi sang **Phase 3 (`M` + `J`)** và **Phase 4 (`K`)**.

---

## 7. Next Steps

Trả lời xác nhận phạm vi muốn triển khai, ví dụ:
- *"Làm Phase 1 (R + V) trước"*
- *"Làm cả Phase 1 + 2 + 3 (R, V, P, M, J)"*
- *"Làm hết Phase 1–4"* (kèm xác nhận ngưỡng 256 KB cho `livetv_playlists_blob`).
