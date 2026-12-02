# Kế Hoạch Đồng Bộ `upstream/dev` Vào Nhánh `tet2` (01/12/2026 – 02/12/2026)

> [!IMPORTANT]
> **Phạm vi đồng bộ**: Cập nhật toàn bộ **29 commit (12 Pull Request)** mới nhất trên `upstream/dev` (`NuvioMedia/NuvioTV`) kể từ mốc merge gần nhất `47a35629b` (01/12/2026) đến `b1ee225d5` (02/12/2026) vào nhánh `tet2`.
> **Nguyên tắc bất di bất dịch**:
> 1. **Giữ nguyên 100%** mọi tính năng và tùy chỉnh riêng của nhánh `tet2` (Live TV, Leanback Native Row, Subtitle TTS & Font tùy chỉnh, Playback Stats HUD kiểu Nuvio Arc, ClearKey Base64URL, Discover observer, Updater focus...).
> 2. **Tích hợp đầy đủ các cải tiến ưu việt từ `upstream/dev`** (MKV Cues đọc 1 lần, Discover cursor pagination, Subtitle preferred-only guard, chuyển mùa tự động ở rìa hàng tập phim trên Leanback, MPV startup pause & content warnings, Trakt cleanup, Usenet prefix fix).
> 3. **Mọi điểm thay thế / hòa trộn code đều được ghi nhận và báo cáo chi tiết từng file.**

---

## 1. Hiện Trạng Khảo Sát (Discovery & Terrain Analysis)

- **Nhánh hiện tại**: `tet2` (đồng bộ `origin/tet2`, working tree sạch).
- **Merge-base hiện tại**: `47a35629b` — *Merge pull request #4946 from SK-Gits/localization/update-fr-strings* (01/12/2026).
- **HEAD mới của `upstream/dev`**: `b1ee225d5` — *Merge pull request #4700 from kernexshadow/perf/mkv-cues-read* (02/12/2026).
- **Tổng thay đổi từ `upstream/dev`**: **29 commit**, **76 file** (`+2040 / -261` dòng).
- **Kết quả mô phỏng merge read-only (`git merge-tree --write-tree HEAD upstream/dev`)**:
  - **5 file CONFLICT trực tiếp** (cần giải quyết thủ công cẩn trọng).
  - **11 file code auto-merge** có giao cắt với tùy chỉnh của `tet2` (bắt buộc rà soát lại sau merge để chắc chắn không mất tùy chỉnh hoặc gãy logic).
  - **32 file `res/values-*/strings.xml`** tự động merge (cần dịch bổ sung Tiếng Việt cho các chuỗi mới ở `values-vi/strings.xml`).

---

## 2. Danh Sách 12 PR Mới Từ `upstream/dev` & Đánh Giá Thay Thế / Hòa Trộn

| PR / Commit | Nội dung cải tiến từ `upstream/dev` | Mức độ tác động lên `tet2` | Quyết định xử lý |
|---|---|---|---|
| **#4700** (`b1ee225d5`) | Đọc toàn bộ MKV Cues 1 lần (tối đa 4 MiB, giới hạn độ sâu walk) giúp mở & tua phim MKV nhanh hơn rõ rệt | Merge sạch 100% (`MatroskaExtractor.java` đang khớp upstream) | **Nhận 100%** (tối ưu hiệu năng rõ rệt) |
| **#4933 + #4978** (`ecf9385e6`, `435deac0e`) | Tự động chuyển sang mùa tiếp theo/trước đó khi bấm D-pad vượt rìa hàng tập phim + tôn trọng RTL + hiệu ứng màu `SeasonTab` | **CONFLICT** tại `EpisodesSection.kt` & `MetaDetailsScreen.kt` (do `tet2` dùng `LeanbackNativeRow` thay Compose `LazyRow`) | **Hòa trộn nâng cấp**: Giữ nguyên `LeanbackNativeRow` của `tet2`, bổ sung callback `onNavigateRightOnLastItem` đối xứng `onNavigateLeftOnFirstItem` (hỗ trợ RTL) và nối vào tính năng chuyển mùa + `AnimatedContent` của upstream |
| **#4976** (`fee38ebb8`) | Dùng catalog cursor (`discoverNextSkip`) thay vì tự tính `discoverPage * skipStep` khi phân trang Discover | **CONFLICT** tại `SearchViewModel.kt` (do `tet2` thêm `applyDiscoverAddons`, `startObservingDiscoverAddons`, tối ưu `submitSearch`) | **Thay thế cơ chế phân trang + giữ nguyên tùy chỉnh `tet2`**: Chuyển sang `discoverNextSkip` (tốt hơn hẳn, hết lỗi mất trang/lặp trang), đồng bộ luôn 2 chỗ `discoverPage = 1` trong `applyDiscoverAddons` của `tet2` |
| **#4958** (`5c4271590`) | Chặn tùy chọn "Chỉ hiển thị ngôn ngữ phụ đề ưu tiên" làm ẩn sạch phụ đề khi chưa chọn ngôn ngữ chính/phụ; luôn giữ phụ đề `unknown` | **CONFLICT** tại `PlayerSettingsDataStore.kt` + auto-merge tại 4 file player/settings | **Giữ cả hai**: Giữ nguyên `SubtitleFontOption` (PhimMoi/Custom font) & TTS của `tet2`, lấy toàn bộ guard `isSubtitleLanguageChoice` / `filtersToPreferredLanguages` mới của upstream |
| **#4959** (`a64f5d130`) | Chuyển cài đặt tối ưu DEX khi update sang mặc định tắt (`opt-in`) & hiện dialog xác nhận lần đầu trước khi app đóng | **CONFLICT** tại `MainActivity.kt` + auto-merge `UpdateViewModel.kt` & `UpdateBannerHost.kt` | **Giữ cả hai**: Giữ `CompositionLocalProvider` + focus requesters của `tet2` trong `MainActivity.kt` và logic custom updater của `tet2`, thêm 3 callback xác nhận mới của upstream |
| **#4977** (`884cc6cfd`) | Bảo toàn trạng thái pause khi app đang ở nền hoặc người dùng pause lúc MPV khởi động | Auto-merge `PlayerRuntimeControllerMpv.kt` | **Nhận 100%** (sửa lỗi MPV tự phát khi đang nền/pause) + rà soát giữ tùy chỉnh MPV của `tet2` |
| **#4969** (`941104b15`) | Hiển thị cảnh báo nội dung (Parental Guide) sau khi MPV bắt đầu phát | Auto-merge `PlayerRuntimeControllerMetadata.kt` & `PlaybackEvents.kt` | **Nhận 100%** (fix bug #4653) |
| **#4975** (`b6e2bf612`) | Hoàn tất/dọn shared Trakt episode request trên mọi nhánh thoát | Merge sạch `TraktEpisodeMappingService.kt` | **Nhận 100%** (fix leak/treo request) |
| **#4957** (`8fd947c58`) | Lọc bỏ series tên dài bị match nhầm vào series tên 1 từ trên Usenet | Merge sạch `NewznabProtocol.kt` | **Nhận 100%** |
| **#4925** (`7f7af4cce`) | Cho phép auto-play các stream là link `nuvio://` | Auto-merge `StreamAutoPlaySelector.kt` | **Nhận 100%** + rà soát giữ tùy chỉnh auto-play của `tet2` |
| **#4956 + #4961** | Bản dịch Hungary (Usenet), Spanish (es-419), đổi key `subtitle_no_addon` → `subtitle_no_subtitles_found` | Auto-merge `res/values-*/strings.xml` | **Nhận 100%** + bổ sung dịch Tiếng Việt cho 6 chuỗi mới trong `values-vi/strings.xml` |
| **`98559a8cc`** | Cập nhật `baseline-prof.txt` / CI retry | Merge sạch | **Nhận 100%** |

---

## 3. Phân Tích Rủi Ro & Chiến Lược Xử Lý Chi Tiết 5 File Conflict

> [!WARNING]
> **Rủi ro #1 (Cao — `EpisodesSection.kt` & `MetaDetailsScreen.kt`)**:
> Nhánh `tet2` đã thay hàng tập phim Compose `LazyRow` bằng **`LeanbackNativeRow`** để cuộn mượt 60fps trên Android TV. Nếu chấp nhận code `upstream/dev` nguyên xi sẽ **mất hoàn toàn `LeanbackNativeRow`**!
> **Cách xử lý**:
> - Giữ nguyên `LeanbackNativeRow` trong `EpisodesSection.kt` (giữ `isFocusEnabled`, `localizeEpisodeTitle`, `LeanbackCardItem.Episode`).
> - Bổ sung tham số `onNavigateRightOnLastItem: () -> Boolean = { false }` vào `LeanbackNativeRow` (đối xứng với `onNavigateLeftOnFirstItem` có sẵn, xử lý đảo hướng khi `isRtlLayout()`), và nối với `onEdgeAdvance: (Int) -> Unit` + `isInteractive: Boolean` từ PR #4933/#4978.
> - Giữ nguyên `seasonTabOrder(...)` và hiệu ứng `animateColorAsState` mới cho `SeasonTab` của upstream.
> - Trong `MetaDetailsScreen.kt`: kết hợp logic khôi phục focus an toàn của `tet2` (`resolveVisibleEpisodeRestoreId`, `isStaleEpisodeRestore`) với `AnimatedContent` chuyển mùa + `onEdgeAdvance` của upstream.

> [!WARNING]
> **Rủi ro #2 (Trung bình — `SearchViewModel.kt`)**:
> `tet2` có các hàm tùy chỉnh riêng (`startObservingDiscoverAddons`, `applyDiscoverAddons`, `submitSearch` chống refetch, `LIVE_SEARCH_DEBOUNCE_MS = 250L`, `delay(450)`). Trong `applyDiscoverAddons()` có 2 chỗ gán `discoverPage = 1` sẽ gây lỗi biên dịch khi `SearchUiState` đổi sang `discoverNextSkip`.
> **Cách xử lý**:
> - Giữ nguyên toàn bộ logic tùy chỉnh của `tet2`.
> - Đổi đồng bộ tất cả `discoverPage = 1` → `discoverNextSkip = 0` (bao gồm 2 chỗ trong `applyDiscoverAddons`) và áp dụng `skip = if (reset) 0 else state.discoverNextSkip` + `result.data.nextCatalogSkip()` của upstream.

> [!IMPORTANT]
> **Các conflict còn lại (Thấp — Dễ hòa trộn sạch)**:
> - **`MainActivity.kt`**: Giữ nguyên `CompositionLocalProvider(LocalRequestUpdateBannerFocus, LocalContentFocusRequester)` của `tet2`, bổ sung 3 callback `onConfirmOptimizedInstall`, `onUseSystemInstaller`, `onDismissOptimizedInstallNotice` vào `UpdateBannerHost(...)`.
> - **`PlayerSettingsDataStore.kt`**: Giữ nguyên `object SubtitleFontOption` (`DEFAULT`, `PHIMMOI`, `DMSANS`, `OSWALD`, `CUSTOM`) của `tet2` và đặt `private fun isSubtitleLanguageChoice(...)` ngay bên dưới; nhận toàn bộ guard `hasPreferredSubtitleLanguage` / `filtersToPreferredLanguages` / `clearShowOnlyPreferredWithoutLanguage`.

---

## 4. Lộ Trình Thực Thi Theo Từng Phase & Chuỗi Phụ Thuộc

```mermaid
flowchart LR
    P1["Phase 1: Backup & Merge<br/>backup-tet2-before-merge-20261202"] --> P2["Phase 2: Giải 5 File Conflict<br/>MainActivity, DataStore, Detail, Search"]
    P2 --> P3["Phase 3: Kiểm tra 11 File Auto-Merge<br/>& Dịch values-vi/strings.xml"]
    P3 --> P4["Phase 4: Build & Unit Tests<br/>FullDebug + PlaystoreDebug + Tests"]
    P4 --> P5["Phase 5: Báo Cáo Chi Tiết<br/>Báo cáo từng thay đổi & Commit"]
```

### Phase 1: Tạo nhánh dự phòng & khởi tạo Merge
- Tạo nhánh backup an toàn `backup-tet2-before-merge-20261202` tại commit hiện tại (`6568a8b2f`) để có thể quay lui 1 giây nếu cần.
- Chạy `git merge --no-commit --no-ff upstream/dev` để xử lý toàn bộ conflict và rà soát trước khi commit.

### Phase 2: Giải quyết 5 file Conflict + Tích hợp `LeanbackNativeRow` Edge-Advance
- Giải conflict cho `MainActivity.kt` và `PlayerSettingsDataStore.kt`.
- Giải conflict cho `SearchViewModel.kt` (đồng bộ `discoverNextSkip` trong cả `applyDiscoverAddons`).
- Nâng cấp nhẹ `LeanbackNativeRow.kt` (thêm `onNavigateRightOnLastItem`) để giải conflict `EpisodesSection.kt` và `MetaDetailsScreen.kt` — giữ trọn hiệu năng Leanback của `tet2` + có đủ tính năng chuyển mùa tự động của upstream.

### Phase 3: Rà soát 11 file Auto-Merge & Bản dịch Tiếng Việt
- Kiểm tra diff sau merge của từng file trong 11 file auto-merge (`UpdateViewModel.kt`, `UpdateBannerHost.kt`, `StreamAutoPlaySelector.kt`, `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerObservers.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerSubtitleUtils.kt`, `SubtitleSelectionOverlay.kt`, `PlaybackSubtitleSettings.kt`) — đặc biệt đảm bảo các tính năng tùy chỉnh `tet2` (TTS, Playback Stats HUD, ClearKey, Custom Fonts, Live TV, Updater) còn nguyên vẹn 100%.
- Dịch 6 chuỗi mới sang Tiếng Việt trong `app/src/main/res/values-vi/strings.xml`:
  - `sub_show_only_preferred_languages_needs_language`
  - `subtitle_no_subtitles_found`
  - `update_optimized_install_title`
  - `update_optimized_install_message`
  - `update_optimized_install_message_reopens`
  - `update_use_system_installer`

### Phase 4: Kế Hoạch Kiểm Chứng (Verification Plan)
1. **Biên dịch tự động (Automated Build)**:
   - `.\gradlew.bat :app:compileFullDebugKotlin :app:compileFullDebugJavaWithJavac`
   - `.\gradlew.bat :app:compilePlaystoreDebugKotlin` (kiểm tra luôn flavor `playstore` vì upstream có sửa `src/playstore/.../UpdateViewModel.kt` & `UpdateBannerHost.kt`!).
2. **Unit Tests tự động (Automated Tests)**:
   - Chạy toàn bộ test mới & liên quan trên `:app:testFullDebugUnitTest`:
     - `MatroskaWholeCuesTest`
     - `SubtitleStylePreferredOnlyTest`
     - `SearchViewModelPaginationTest`
     - `TraktEpisodeMappingServiceTest`
     - `MpvStartupPauseTest`
     - `PlayerParentalGuideTest`
     - `StreamAutoPlaySelectorTest`
     - `NewznabProtocolTest`
3. **Kiểm tra thủ công sau khi build APK (Manual Checklist)**:
   - Mở trang chi tiết Series → kiểm tra hàng tập phim vẫn là Leanback mượt, bấm D-pad qua rìa cuối tập cuối cùng tự chuyển sang mùa tiếp theo.
   - Mở Discover → cuộn qua nhiều trang xác nhận không lặp/mất item.
   - Mở Player → kiểm tra nút **Thống kê** (Nuvio Arc HUD), nút Phụ đề + Font PhimMoi/Custom + TTS, mở phim MKV kiểm tra seek nhanh.
   - Mở Live TV → kiểm tra các kênh ClearKey (HBO/Cinemax) và các kênh thường vẫn hoạt động bình thường.

### Phase 5: Báo Cáo Chi Tiết & Hoàn Tất Merge Commit
- Tạo báo cáo chi tiết mọi thay đổi: những tùy chỉnh `tet2` đã giữ nguyên, những chỗ đã nâng cấp bằng code upstream tốt hơn và lý do cụ thể.
- Hoàn tất merge commit sạch sẽ (không push tự động trừ khi bạn yêu cầu).

---

## 5. Bảng Phân Công Tác Vụ (Task Distribution)

| ID | Tác vụ | File / Phạm vi | Phụ thuộc |
|---|---|---|---|
| `T1` | Tạo nhánh backup `backup-tet2-before-merge-20261202` và chạy `git merge --no-commit --no-ff upstream/dev` | Git | Không |
| `T2` | Giải conflict `MainActivity.kt` (giữ `CompositionLocalProvider` focus + thêm 3 callback updater mới) | `MainActivity.kt` | `T1` |
| `T3` | Giải conflict `PlayerSettingsDataStore.kt` (giữ `SubtitleFontOption` + thêm subtitle preferred-only guard) | `PlayerSettingsDataStore.kt` | `T1` |
| `T4` | Giải conflict `SearchViewModel.kt` (giữ `applyDiscoverAddons` / `submitSearch` + chuyển toàn bộ sang `discoverNextSkip`) | `SearchViewModel.kt` | `T1` |
| `T5` | Thêm `onNavigateRightOnLastItem` vào `LeanbackNativeRow.kt` và giải conflict `EpisodesSection.kt`, `MetaDetailsScreen.kt` | `LeanbackNativeRow.kt`, `EpisodesSection.kt`, `MetaDetailsScreen.kt` | `T1` |
| `T6` | Rà soát toàn bộ 11 file auto-merge (Updater Full/Playstore, Player MPV/Observers/Events/Subtitles, StreamAutoPlaySelector) | 11 file auto-merge | `T2`–`T5` |
| `T7` | Dịch 6 chuỗi mới sang Tiếng Việt trong `values-vi/strings.xml` | `values-vi/strings.xml` | `T1` |
| `T8` | Chạy biên dịch cả 2 flavor (`FullDebug` + `PlaystoreDebug`) | Gradle | `T2`–`T7` |
| `T9` | Chạy bộ unit test cho tất cả các module vừa cập nhật | Gradle Test | `T8` |
| `T10` | Hoàn tất merge commit & xuất báo cáo chi tiết từng hạng mục cho người dùng | Git / Báo cáo | `T9` |
