# So Sánh Chi Tiết Nhánh `tet1` vs `tet2` & Kế Hoạch Tối Ưu Hợp Nhất (`PORT-T1`)

> **Ngày lập báo cáo**: `2026-12-21`
> **Nhánh `tet1`**: `2c4889284` (`2026-12-16` — `1.9.12` / `versionCode 1246`, gốc `upstream/dev` @ `63adfb03a`)
> **Nhánh `tet2`**: `eb410632a` (`2026-12-21` — `1.9.13` / `versionCode 1243`, đang có thay đổi local chưa commit `versionCode = 1248` trong `app/build.gradle.kts`, gốc `upstream/dev` @ `7a344a8fb`)
> **Điểm gốc chung (`merge-base`)**: `63adfb03a` (`2026-12-16`)

---

> [!IMPORTANT]
> **Kết luận tổng quan**:
> - **`tet2` vượt trội về độ mới upstream & tính năng gốc**: Đi trước `tet1` đúng **133 commits từ `upstream/dev`** (`2026-12-16 → 2026-12-20`, PR `#5262..#5363`), gồm tối ưu hiệu năng Home/Details (`#5300`, `#5337`, `#5343`, `#5363`), `ReadAheadReserve` + Thumbnail Lanes, `StartupWatchdogDecision`, `GridFocusRestorer`, sửa libass/external ASS/RTL/MDBList v2 và giữ bản `Live TV` đầy đủ (29 tệp). **Đặc biệt**: `tet2` đã vừa được vá lỗi **Back trên Modern Home** (`eb410632a`) từ `tet1`.
> - **`tet1` vượt trội về độ sạch kiến trúc & các bản vá crash production từ Sentry**: Được tái cấu trúc theo hướng **cô lập fork khỏi upstream** (chỉ sửa `190` tệp Kotlin/Java upstream so với `263` trên `tet2`, tách `custom/` DataStores, `fork-custom.gradle`, `strings_*.xml`), và **đang nắm giữ ít nhất 7 bản vá lỗi thực tế (OOM, ANR, ComposeRuntimeError, sidebar freeze/key-trap, Search crash, TTS lead-time slider, Live TV deep link)** mà `tet2` **chưa có**.

> [!WARNING]
> **Rủi ro thực tế trên `tet2` nếu chưa port bản vá từ `tet1`**:
> - **P0 `OutOfMemoryError` (`NUVIOTV-FAST-R`)**: [ProfileSettingsSyncService.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/sync/ProfileSettingsSyncService.kt) trên `tet2` **chưa có** cơ chế streaming SHA-256 signature (`72572b952`).
> - **P0 `ComposeRuntimeError` (`NUVIOTV-FAST-V`)**: [LeanbackNativeRow.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeRow.kt#L533-L536) và [LeanbackNativeGrid.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/LeanbackNativeGrid.kt#L283-L286) trên `tet2` **chưa gọi `gridView.clearFocus()` trong `onRelease`**.
> - **Đơ Sidebar / double-fire Back**: [NativeSidebarView.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/NativeSidebarView.kt#L73-L99) trên `tet2` **vẫn còn `onNavigateBack?.invoke()` trong `notifyClose`**, thiếu timeout giải cứu focus `3s` (`356b123a5`).

---

## 1. Bảng Số Liệu Đối Chiếu Tổng Thể

| Chỉ số | Nhánh `tet1` | Nhánh `tet2` (HEAD hiện tại) | Nhận xét |
| :--- | :--- | :--- | :--- |
| **Commit HEAD** | `2c4889284` (`2026-12-16`) | `eb410632a` (`2026-12-21`) | `tet2` mới hơn 5 ngày |
| **Gốc `upstream/dev`** | `63adfb03a` (`2026-12-16`) | `7a344a8fb` (`2026-12-20`) | `tet2` đi trước **`+133` commits upstream** |
| **Commits riêng** | `43` commits (từ `63adfb03a`) | `560` commits (kể cả lịch sử cũ + 133 upstream) | `tet1` là nhánh dựng lại sạch theo pha |
| **Version (`app/build.gradle.kts`)** | `1.9.12` (`versionCode = 1246`) | `1.9.13` (`versionCode = 1243`, local sửa `1248`) | Cần đồng nhất 1 nguồn version |
| **`applicationId` (release)** | `com.nuvio.tv` ở `defaultConfig`, override qua `fork-defaults.properties` (`FORK_APP_ID = com.nuvio.tv.fast`) trong `fork-custom.gradle` | `com.nuvio.tv.fast` trực tiếp trong `app/build.gradle.kts` | `tet1` tách gọn cấu hình fork |
| **Tổng file khác nhau (`tet2..tet1`)** | — | **527 tệp** (`108` chỉ có ở `tet1`, `42` chỉ có ở `tet2`, `376` sửa) | — |
| **Số file upstream bị sửa (`M`)** | **236 tệp** (`190` Kotlin/Java) | **350 tệp** (`263` Kotlin/Java) | **`tet1` gọn hơn ~28%** số file chạm upstream |
| **Số file upstream bị xóa (`D`)** | **0 tệp** | **21 tệp** (vd. `ModernSidebarBlurPanel`, `ContentCard`, ...) | `tet1` bảo toàn file gốc tránh `modify/delete` |
| **Số file test (`app/src/test/`)** | `688` tệp | `687` tệp | Gần tương đương (khác tập test) |
| **Thư viện nhị phân (`app/libs/`)** | Giống hệt **100%** (cùng SHA-1 cho `lib-decoder-ffmpeg-release.aar` & `lib-nuvio-engine-android-0.1.9.aar`) | Giống hệt **100%** | Không lệch nhị phân |
| **`build_ffmpeg.sh`** | Có `--disable-armv5te` (`#5124`) | Có `--disable-armv5te` (`#5124`) | Đã đồng bộ |
| **Mã nguồn native TTS mixer** | Tách module `ffmpeg_tts_mixer.cc` / `.h` (dễ bảo trì) | Viết thẳng trong `ffmpeg_jni.cc` | Chức năng giống nhau, `tet1` sạch hơn |
| **Tài nguyên chuỗi (`strings*.xml`)** | Tách **6 cặp file riêng** (`strings_tts`, `strings_livetv`, `strings_torrserver`, `strings_surround`, `strings_custom_ui`, `strings_search_filter`) | Gộp chung vào `values/strings.xml` & `values-vi/strings.xml` | `tet1` giảm hẳn conflict khi merge `dev` |
| **Rác repo** | Còn 8 file `.kotlin/errors/*.log` & entry submodule mồ côi `libmpv-android` | Đã dọn sạch `.kotlin/errors/` & `libmpv-android` | **`tet2` sạch hơn** |

---

## 2. Những Thứ CHỈ CÓ Ở `tet1` (Nên Cân Nhắc Port Sang `tet2`)

### A. Các bản vá lỗi ổn định / Crash / ANR thực tế (Ưu tiên cao)

| Commit `tet1` | Nội dung & Tệp chính | Tình trạng trên `tet2` | Đề xuất |
| :--- | :--- | :--- | :--- |
| **`72572b952`** | **Vá P0 `OutOfMemoryError` (`NUVIOTV-FAST-R`)**: streaming SHA-256 signature trong `ProfileSettingsSyncService.kt` thay cho `encoded.toString()` (~80 MB UTF-16) + giới hạn dung lượng cloud Live TV blob (`256 KB`). Kèm `ProfileSettingsSignatureTest.kt`. | **Chưa có** (đã xác nhận thiếu `MessageDigest`/`SHA-256`) | **Port ngay (P0)** |
| **`783614a59`** | **Vá P0 `ComposeRuntimeError` (`NUVIOTV-FAST-V`) & Sidebar key-trap**: gọi `clearFocus()` khi `AndroidView` detach trong `LeanbackNativeRow.kt`, `LeanbackNativeGrid.kt`, và làm cứng focus trong `NativeSidebarView.kt` / sidebar host. | **Chưa có** (`onRelease` ở cả 2 file Leanback chưa có `clearFocus()`) | **Port ngay (P0)** |
| **`356b123a5`** | **Sidebar focus recovery timeout (`3s`)**: nếu không lấy lại được focus sau 3s thì tự đóng sidebar để tránh khóa cứng D-pad. | **Chưa có** | **Port ngay (P0)** |
| **`1928356a0`** + **`63f0bf851`** | **Sửa double-fire phím Back ở `NativeSidebarView.kt`** (bỏ `onNavigateBack?.invoke()` trong `notifyClose` và yêu cầu bấm Back 2 lần trong `2s` mới thoát app). | **Chưa có** (`notifyClose` ở `tet2` vẫn gọi `onNavigateBack?.invoke()`) | **Port ngay (P0)** |
| **`29c578120`** | **Vá ANR `NuvioMpvSurfaceView.kt`**: quan sát trạng thái phát mpv bất đồng bộ qua `MpvObservedPlaybackState` + test `MpvObservedPlaybackStateTest.kt`. | **Chưa có** | **Port ngay (P1)** |
| **`7832dc196`** | **Vá crash/nhảy con trỏ `SearchScreen.kt`**: đối chiếu và clamp `TextFieldValue` ngoài composition + test `SearchFieldValueTest.kt`. | **Chưa có** | **Port ngay (P1)** |

### B. Tính năng & Cải tiến người dùng (Ưu tiên trung bình)

| Commit `tet1` | Nội dung | Tình trạng trên `tet2` | Đề xuất |
| :--- | :--- | :--- | :--- |
| **`8f7d81522`** | **TTS 5.1 Lead-Time Slider** ngay trên `SubtitleTtsOverlay.kt` + tăng độ tương thích `GoogleOfflineTtsEngine.kt` / `GoogleOfflineTtsVoiceSelector.kt`. | Model `SubtitleTtsModels.kt` đã có `surroundLeadMs`, **chưa có slider trong Overlay & phần harden engine** | **Port nên làm (P1)** |
| **`c4ab476ca`** | **Live TV Deep Link** (`nuvio://livetv/channel/...` qua `DeepLinkParser.kt`, `AppDeepLink.kt`, `MainActivity.kt`, `LiveTvRepository.kt`, `LiveTvGuideScreen.kt`) + unit test `DeepLinkParserTest.kt`. | **Chưa có** | **Port nếu cần mở kênh từ ngoài app (P2)** |
| **`b921c0156`** + **`0ee061621`** | **`CustomCloudSyncBridge`**: đồng bộ cloud Nuvio theo profile cho các cài đặt fork (lọc bỏ phần phụ thuộc phần cứng / giữ TorrServer local-only / reload Live TV sau pull / chặn echo ArcDns). | **Chưa có** | **Tùy chọn (P2 — cần cân nhắc)** |

### C. Kiến trúc cô lập Fork (Dài hạn)

- `tet1` tách: `app/fork-custom.gradle`, `fork-defaults.properties`, `app/proguard-rules-custom.pro`, `compose_stability_config_custom.conf`, `scripts/check-upstream-diff-budget.ps1`, 4 `custom/*DataStore`, `FastNativeSidebarScaffold.kt`, `FastModernHomeRowsList.kt`, `ExtensionsSettingsContent.kt`, `ffmpeg_tts_mixer.{h,cc}`, 6 cặp `strings_*.xml`.
- **Chi phí chuyển đổi**: Cao (chạm hàng trăm tệp). **Không nên bê nguyên toàn bộ `tet1` đè lên `tet2`** vì sẽ làm mất **133 commits `upstream/dev` mới nhất** mà `tet2` đã hợp nhất sạch!

---

## 3. Những Thứ CHỈ CÓ Ở `tet2` (Lợi Thế Của Nhánh Hiện Tại)

1. **Đi trước `tet1` đúng 133 commits `upstream/dev` (`2026-12-16 → 2026-12-20`)**:
   - Hiệu năng TV & giảm recomposition: `#5300`, `#5337`, `#5343`, `#5363` (mở thẳng hàng tập khi quay về từ Player), `#5294` (launch surface memory), `#5278` (GPU cũ), `#5352` (baseline profile).
   - Trình phát & phụ đề: `#5345` (autosync cross-language cuts), `#5348` (giữ libass sau post-play), `#5302` (libass external ASS), `#5346` (sửa dấu ngoặc RTL/Arabic).
   - MDBList & Library & Search: MDBList scrobble v2 (`5192f2433`), `#5353`, `#5271`, `#5287`, `#5329`, `#5307` (sửa race watched badge), `#5306` (catalog required extra), `#5330` (focus dialog library), `#5331` (home focus sau sidebar), `#5334` (collection backdrop), `#5338` (dọn scraper mồ côi), `#5285` (search recent submit), `#5293` (CW focus reorder).
   - Đầy đủ cập nhật đa ngôn ngữ RTL & các tiếng FR, ES, ES-419, PT-BR, JA, IT, NL, AR, PL, DE, EL, SR.
2. **Các module playback/cache độc quyền trên `tet2`**:
   - `ReadAheadReserve.kt`, cụm `core/player/thumbnail/*` (7 tệp: `ConnectionLedger`, `HttpRangeReader`, `MediaIndex`, `PlaybackBufferReserve`, `PlaybackYield`, `ThumbFetchLanes`, `ThumbRateLimit`), `LedgerDataSource.kt`, `PlaybackByteCounter.kt`, `PlaybackTransferSession.kt`, `PlayerNativeVideoSelection.kt`, `StartupWatchdogDecision.kt` + test.
3. **Live TV đầy đủ giao diện Grid + Guide (29 tệp)**:
   - `tet2` giữ đủ `LiveTvScreen.kt`, `LiveTvChannelGrid.kt`, `LiveTvChannelCard.kt`, `LiveTvFilterComponents.kt`, `LiveTvHeader.kt`, `GuideRowStrip.kt`. (`tet1` đã cắt xuống còn 22 tệp Guide-only).
4. **Hạ tầng chuẩn & repo sạch**:
   - Đã có `GridFocusRestorer.kt` + `GridFocusRestorerTest.kt`, `LaunchAnimationGpu.kt`, `UsenetEngineMemoryTest.kt`, `ProfileDataStoreFactoryStartupIoTest.kt`, `SeasonEpisodeFocusTest.kt`, `HomeCatalogVisibilityTest.kt`, `LibraryFocusTest.kt`, `LibassExternalSubtitleTest.kt`.
   - Không có rác `.kotlin/errors/*.log` và không có submodule mồ côi `libmpv-android`.
5. **Đã port xong bản vá Back Modern Home (`eb410632a`)**:
   - Đã có `resolveCurrentFocusedPosition()`, `returnToFirstItem()`, `consumedBackKeyDown`, `clearPendingFocusedItem()`, guard `!gridView.hasFocus()` từ `tet1`.

---

## 4. Khuyến Nghị Chiến Lược: Giữ `tet2` Làm Nhánh Chính & Cherry-Pick Chọn Lọc Từ `tet1`

> [!TIP]
> **Không merge cả nhánh `tet1` vào `tet2`** (sẽ xung đột diện rộng vì `tet1` đổi tên/tách file như `FastModernHomeRowsList`, `FastNativeSidebarScaffold`, `strings_*.xml`). Thay vào đó, **port phẫu thuật từng bản vá giá trị cao từ `tet1` sang `tet2`** theo 4 phase nhỏ, độc lập và kiểm thử từng bước.

```mermaid
flowchart LR
    A["P0: Vá Crash / Freeze (4 commits)"] --> B["P1: Vá ANR MPV, Search & TTS Lead-Time (3 commits)"]
    B --> C["P2: Live TV Deep Link & Cloud Sync (tùy chọn)"]
    C --> D["P3: Verify Build Full/Playstore & Unit Tests"]
```

### Lộ trình thực thi đề xuất (nếu bạn duyệt)

1. **Phase 1 — Vá P0 (Crash & Đơ điều khiển)**:
   - Port streaming SHA-256 signature & cap Live TV blob (`72572b952`) vào `ProfileSettingsSyncService.kt` + `ProfileSettingsSignatureTest.kt`.
   - Port `clearFocus()` trong `onRelease` ở `LeanbackNativeRow.kt` & `LeanbackNativeGrid.kt` (`783614a59`).
   - Port fix double-fire Back `NativeSidebarView.kt` (`1928356a0`, `63f0bf851`), timeout giải cứu focus `3s` (`356b123a5`), và 2s double-back exit trong `MainActivity.kt`.
2. **Phase 2 — Vá P1 (Độ ổn định Player / Search / TTS)**:
   - Port `MpvObservedPlaybackState` bất đồng bộ vào `NuvioMpvSurfaceView.kt` (`29c578120`) + unit test.
   - Port đối chiếu/clamp `TextFieldValue` ngoài composition vào `SearchScreen.kt` (`7832dc196`) + unit test.
   - Port thanh trượt **TTS 5.1 Lead-Time** & hardening `GoogleOfflineTtsEngine.kt` (`8f7d81522`).
3. **Phase 3 — Tùy chọn (P2)**:
   - Port **Live TV Deep Link** (`c4ab476ca`) nếu bạn cần mở thẳng kênh qua `nuvio://livetv/...`.
   - Cân nhắc **`CustomCloudSyncBridge`** (`b921c0156`, `0ee061621`) nếu muốn đồng bộ cài đặt custom giữa nhiều thiết bị TV.
   - *(Lưu ý)*: Giữ nguyên giao diện Live TV 29 tệp của `tet2`, giữ nguyên `app/build.gradle.kts` (`com.nuvio.tv.fast`), và chốt `versionCode` (hiện đang sửa dở thành `1248`).
4. **Phase 4 — Kiểm chứng**:
   - Biên dịch `:app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin :app:compileFullDebugAndroidTestKotlin`.
   - Chạy unit test cho toàn bộ các tệp vừa port (`ProfileSettingsSignatureTest`, `MpvObservedPlaybackStateTest`, `SearchFieldValueTest`, `GoogleOfflineTtsVoiceSelectorTest`, `com.nuvio.tv.core.tts.*`, `com.nuvio.tv.ui.screens.home.*`).
   - Smoke test thực tế trên TV: xoay nhanh sidebar bằng D-pad + bấm Back, mở Live TV, mở phim phát MPV + TTS 5.1, gõ tìm kiếm nhanh.

---

## 5. Câu Hỏi Cần Bạn Chốt Trước Khi Thực Thi

1. Bạn muốn port **chỉ Phase 1 + Phase 2** (các bản vá P0/P1 + TTS Lead-Time), hay làm **luôn cả Live TV Deep Link / Cloud Sync (`Phase 3`)**?
2. Bạn muốn giữ **Live TV đầy đủ (Grid + Guide, 29 tệp của `tet2`)** hay rút gọn về **Guide-only (22 tệp như `tet1`)**?
3. Với `app/build.gradle.kts` đang sửa local (`versionCode = 1248`, `versionName = "1.9.13"`), bạn muốn **giữ nguyên** hay đổi sang số khác?
