# Kế hoạch Chiến lược: Thêm Cài đặt Tìm kiếm (Bật/Tắt Tìm kiếm theo Từng Addon)

> **Mã kế hoạch**: `PLAN-search-addon-settings`  
> **Trạng thái**: SẴN SÀNG THỰC THI (Chờ phê duyệt)  
> **Người lập**: Agent mon  
> **Ngày lập**: 03/12/2026  
> **Phạm vi**: `composeApp` (`commonMain`, `androidMain`, `iosMain`, `commonTest`, `androidHostTest`) + `values` / `values-vi`

---

## 🎯 1. Mục tiêu & Nguyên tắc Thiết kế

### Mục tiêu
1. Xây dựng màn hình **Cài đặt Tìm kiếm** (`SettingsPage.Search`) hiển thị danh sách **các Addon hỗ trợ tìm kiếm** kèm **công tắc bật/tắt** riêng cho từng addon.
2. **Độc lập tuyệt đối (Zero Side-Effects)**:
   - Công tắc chỉ bật/tắt việc gửi truy vấn tìm kiếm từ khóa của addon đó trong `SearchRepository.search(...)`.
   - **KHÔNG** tắt trạng thái `enabled` của addon trong `AddonRepository`.
   - **KHÔNG** tắt hay ảnh hưởng đến **Trang chủ (`Home`)**, **Khám phá (`Discover`)**, **Chi tiết phim (`Meta`)**, **Nguồn phát (`Streams`)**, hay **Phụ đề (`Subtitles`)** của addon đó.
3. Dữ liệu cấu hình được **lưu bền vững theo từng Profile** trên cả **Android** (`SharedPreferences` + `ProfileScopedKey`) và **iOS** (`NSUserDefaults` + `ProfileScopedKey`).
4. Trải nghiệm truy cập thuận tiện ở cả 3 điểm:
   - Đường dẫn chuẩn: **Cài đặt ➔ Nội dung & Khám phá (`ContentDiscovery`) ➔ Tìm kiếm** (`SettingsPage.Search`).
   - Lối tắt nhanh 1 chạm: biểu tượng bánh răng ⚙️ trên tiêu đề `SearchScreen` nhảy thẳng vào `SettingsPage.Search`.
   - Hỗ trợ tìm kiếm ngay trong **Tìm kiếm Cài đặt (`SettingsSearch`)**.

### Nguyên tắc cốt lõi
- **Opt-out (Mặc định BẬT)**: Lưu tập hợp `disabledSearchAddonUrls: Set<String>` thay vì lưu danh sách được bật. Nhờ đó mọi addon hiện có và addon mới cài thêm trong tương lai đều tự động hỗ trợ tìm kiếm ngay lập tức, đồng thời người dùng chỉ cần gạt tắt những addon không muốn xuất hiện khi tìm kiếm.
- **Định danh theo `ManagedAddon.manifestUrl`**: Khớp 100% với khóa định danh duy nhất của `AddonRepository` (an toàn ngay cả khi có nhiều instance cùng một loại addon với cấu hình URL khác nhau).
- **Điều kiện nhận diện Addon hỗ trợ tìm kiếm**: Tái sử dụng đúng rule chuẩn của `SearchRepository.kt`:
  - Addon đang bật và đã có manifest (`addon.enabled && addon.manifest != null`), và
  - Có ít nhất 1 catalog thỏa `AddonCatalog.supportsSearch()`: chứa `extra` tên `"search"` và không có `extra` `isRequired` nào khác ngoài `"search"`.

> [!IMPORTANT]
> **Ràng buộc Phạm vi ("Chỉ bật tắt tìm kiếm")**:
> - `SearchRepository.refreshDiscover(...)` (chế độ **Khám phá / Discover** khi ô tìm kiếm trống) **KHÔNG** được lọc bởi `SearchSettingsRepository`, để đúng tinh thần chỉ bật/tắt chức năng tìm kiếm theo từ khóa của addon chứ không tắt catalog khám phá hay các chức năng khác.
> - Media Server cá nhân (`ServerCatalog.searchTargets()`) vẫn tìm kiếm bình thường như hiện tại (không trộn vào danh sách addon trừ khi bạn yêu cầu thêm).

---

## 🗺️ 2. Kiến trúc & Chuỗi Phụ thuộc

```mermaid
flowchart TD
    S["SearchSettingsStorage<br/>(expect/actual: Android SharedPrefs & iOS NSUserDefaults)"] --> R["SearchSettingsRepository<br/>(disabledAddonUrls, toggle/set, onProfileChanged)"]
    R --> SR["SearchRepository.search()<br/>(Lọc buildSearchRequests & cập nhật requestKey)"]
    R --> SS["SearchScreen.kt<br/>(Thu thập state -> tự tìm lại khi bật/tắt addon)"]
    R --> UI["SearchSettingsPage.kt<br/>(SettingsPage.Search: Hiện addon hỗ trợ tìm kiếm + Switch)"]
    UI --> CD["ContentDiscoverySettingsPage.kt<br/>(Hàng điều hướng sang SettingsPage.Search)"]
    UI --> SET["SettingsScreen.kt & SettingsSearch.kt<br/>(Mobile + Tablet + Search Index)"]
    SS --> NAV["MainAppContent.kt & AppShellComponents.kt<br/>(Nút ⚙️ trên SearchScreen -> SettingsPage.Search)"]
    P["ProfileRepository.kt"] --> R
    MA["MainActivity.kt"] --> S
```

---

## 📋 3. Đặc tả Chi tiết Từng Thành phần

### 3.1. Tầng Lưu trữ & State (`features/search/`)
1. **`SearchSettingsStorage.kt`** (`commonMain`, `androidMain`, `iosMain`):
   - `internal expect object SearchSettingsStorage` với `loadDisabledAddonUrls(): String?` và `saveDisabledAddonUrls(payload: String)`.
   - `androidMain`: Dùng `SharedPreferences` (`"nuvio_search_settings"`) + `ProfileScopedKey.of("disabled_search_addon_urls")`; hàm `initialize(context: Context)` gọi từ `MainActivity.kt` ngay cạnh `SearchHistoryStorage.initialize(applicationContext)`.
   - `iosMain`: Dùng `NSUserDefaults.standardUserDefaults` + `ProfileScopedKey.of("disabled_search_addon_urls")`.
2. **`SearchSettingsRepository.kt`** (`commonMain`):
   - `data class SearchSettingsUiState(val disabledAddonUrls: Set<String> = emptySet())`
   - `StateFlow<SearchSettingsUiState>` (`uiState`), nạp lười an toàn với `ensureLoaded()`, và reload khi `onProfileChanged()` (đăng ký trong `ProfileRepository.kt`).
   - API chính:
     - `isAddonSearchEnabled(manifestUrl: String): Boolean` (mặc định `true` nếu URL chuẩn hóa không nằm trong `disabledAddonUrls`).
     - `setAddonSearchEnabled(manifestUrl: String, enabled: Boolean)`
     - `setAllSearchAddonsEnabled(manifestUrls: List<String>, enabled: Boolean)` (tiện ích bật/tắt nhanh tất cả khi có $\ge 2$ addon hỗ trợ tìm kiếm).
   - Hàm pure KMP dễ test: `internal fun List<ManagedAddon>.searchableAddons(): List<SearchableAddonEntry>` trích xuất danh sách addon đang hoạt động có catalog `supportsSearch()`, kèm tên hiển thị (`displayTitle`), loại nội dung hỗ trợ (`movie`, `series`, `anime`...), và số lượng catalog tìm kiếm.

### 3.2. Tích hợp Bộ lọc Tìm kiếm (`SearchRepository.kt` & `SearchScreen.kt`)
1. **`SearchRepository.kt`**:
   - Cho `AddonCatalog.supportsSearch()` thành `internal` để dùng chung thống nhất giữa `SearchRepository` và `SearchSettingsRepository` (không nhân đôi logic).
   - Trong `search(query, addons, forceRefresh)`:
     - Gọi `SearchSettingsRepository.ensureLoaded()` và lấy `disabledSearchAddonUrls = SearchSettingsRepository.uiState.value.disabledAddonUrls`.
     - Chỉ truyền vào `buildSearchRequests` những addon có `!disabledSearchAddonUrls.contains(addon.manifestUrl.trim())`.
     - Đưa chữ ký `disabledSearchAddonUrls.sorted().joinToString(",")` vào `requestKey` để thay đổi cài đặt là tự làm mới tìm kiếm, không dính kết quả cache cũ.
     - **Kiểm tra trạng thái rỗng (`Empty State`)**: Nếu `requests.isEmpty() && serverSearches.isEmpty()` sau khi lọc theo cài đặt tìm kiếm, giữ `SearchEmptyStateReason.NoSearchCatalogs` (không nhầm sang `NoActiveAddons`) để UI thông báo rõ *"Không có nguồn tìm kiếm nào được bật/hỗ trợ"* thay vì *"Chưa cài addon"*.
2. **`SearchScreen.kt`**:
   - Quan sát `SearchSettingsRepository.uiState` (ensureLoaded + collectAsStateWithLifecycle).
   - Truyền `searchSettingsUiState.disabledAddonUrls` làm key của `ScreenActivityEffect(...)`: khi người dùng sửa cài đặt addon tìm kiếm rồi quay lại màn hình Search đang có sẵn từ khóa, hệ thống tự động gọi lại `SearchRepository.search(...)` với bộ addon mới.
   - Bổ sung tham số tùy chọn `onSearchSettingsClick: (() -> Unit)? = null` vào `SearchScreen(...)`: khi khác `null`, hiển thị 1 `IconButton` bánh răng `Icons.Outlined.Settings` (hoặc `Icons.Rounded.Settings`) trong `actions` của `NuvioScreenHeader`.

### 3.3. Giao diện Cài đặt Tìm kiếm & Điều hướng (`features/settings/` & `AppShell`)
1. **`SettingsModels.kt`**:
   - Thêm `SettingsPage.Search(titleRes = Res.string.compose_settings_page_search, category = SettingsCategory.Watch, parentPage = ContentDiscovery)`.
   - Gắn `SettingsPage.Search -> Icons.Default.Search`.
2. **`SearchSettingsPage.kt`** (`LazyListScope.searchSettingsContent(...)`):
   - **Nhóm 1 — Lịch sử tìm kiếm**: Tái sử dụng công tắc *"Các tìm kiếm gần đây"* (`SearchHistoryRepository.enabled` / `SearchHistoryRepository::setEnabled`) để người dùng quản lý mọi thứ liên quan tới tìm kiếm tại một chỗ.
   - **Nhóm 2 — Addon hỗ trợ tìm kiếm**:
     - Hiển thị tiêu đề nhóm + trạng thái tóm tắt (`X / Y đang bật`) và nút hành động phụ bật tất cả / tắt tất cả (khi có nhiều hơn 1 addon, nếu phù hợp & gọn gàng).
     - Khi đang tải manifest (`addonManifestsLoading` & chưa có addon nào xong): hiển thị trạng thái đang tải gọn gàng.
     - Khi không có addon nào cài đặt hỗ trợ tìm kiếm: hiển thị thẻ thông báo ngắn rõ ràng (gợi ý kiểm tra ở *Tiện ích / Addons*, và giải thích rằng không cần bật/tắt addon chính).
     - Với mỗi `SearchableAddonEntry`: hiển thị `SettingsSwitchRow` gồm:
       - `title`: `entry.displayTitle` (tên addon).
       - `description`: mô tả ngắn gọn các loại nội dung & số catalog tìm kiếm của addon đó (ví dụ: `"Phim, Phim bộ • 2 danh mục tìm kiếm"`), kèm chú thích rằng tắt chỉ ẩn khỏi tìm kiếm.
       - `checked`: `entry.manifestUrl !in settings.disabledAddonUrls`.
       - `onCheckedChange`: `{ enabled -> SearchSettingsRepository.setAddonSearchEnabled(entry.manifestUrl, enabled) }`.
3. **`ContentDiscoverySettingsPage.kt`**:
   - Trong section `TÌM KIẾM`, giữ nút bật/tắt *"Các tìm kiếm gần đây"* và thêm `SettingsNavigationRow` **"Cài đặt nguồn tìm kiếm"** (hiển thị tóm tắt `"X/Y addon đang bật"` ở phần mô tả/trailing) để mở `SettingsPage.Search`.
4. **`SettingsScreen.kt` & `SettingsSearch.kt`**:
   - Thêm nhánh `SettingsPage.Search` vào cả `MobileSettingsScreen` (dòng ~777) và `TabletSettingsScreen` (dòng ~1246).
   - Đăng ký `SettingsPage.Search` và mục *"Nguồn tìm kiếm Addon"* vào `SettingsSearch.kt` để tìm kiếm trong Cài đặt có thể nhảy thẳng tới trang này.
5. **`MainAppContent.kt` & `AppShellComponents.kt`**:
   - Truyền `onSearchSettingsClick` vào `SearchScreen`:
     - Nếu `useNativeNavigation && !isTabletLayout`: `navController.navigate(SettingsPageRoute(SettingsPage.Search.name, searchSettingsTitle))`.
     - Ngược lại: `requestedSettingsPageName = SettingsPage.Search.name` và `activateTab(AppScreenTab.Settings)`.

> [!WARNING]
> **Các rủi ro cần kiểm soát**:
> 1. **Điều hướng `requestedSettingsPageName` trên `SettingsScreen`**: Cần kiểm tra chắc chắn khi đang mở tab `Search` rồi chuyển sang tab `Settings` với `requestedSettingsPageName = "Search"`, `SettingsScreen` mở đúng `SettingsPage.Search` và tiêu thụ `onRequestedPageConsumed()` bình thường (kể cả khi `SettingsScreen` trước đó đã mở một trang khác hoặc đang ở `Root`).
> 2. **Tránh trùng lặp & giữ clean-code**: Không tự viết lại logic check `extra.any { it.name == "search" }` ở 2 nơi — dùng chung `AddonCatalog.supportsSearch()`.
> 3. **KMP Multi-platform**: Phải tạo đủ cả `androidMain` (`SearchSettingsStorage.android.kt`) và `iosMain` (`SearchSettingsStorage.ios.kt`) để đảm bảo KMP `expect/actual` không bị lỗi thiếu implementation trên iOS.

---

## 🗺️ 4. Chia Giai đoạn & Phân công Tác vụ

```mermaid
flowchart LR
    T1["TASK-01: Storage & Repository<br/>(SearchSettingsStorage + Repo)"] --> T2["TASK-02: Tích hợp lọc SearchRepository<br/>& Profile/MainActivity hooks"]
    T2 --> T3["TASK-03: UI SettingsPage.Search<br/>& ContentDiscovery/SettingsSearch"]
    T3 --> T4["TASK-04: Lối tắt ⚙️ SearchScreen<br/>& Dịch EN/VI + Test"]
    T4 --> T5["TASK-05: Chạy Unit Test & Build APK<br/>Nghiệm thu toàn diện"]
```

### 🔹 Task 1 (`TASK-SEARCHSET-01`): Lớp Lưu trữ & Repository Cài đặt Tìm kiếm
**Phụ trách**: `backend-specialist`
- [ ] Tạo `SearchSettingsStorage.kt` (`commonMain`), `SearchSettingsStorage.android.kt` (`androidMain`), `SearchSettingsStorage.ios.kt` (`iosMain`).
- [ ] Tạo `SearchSettingsRepository.kt` (`commonMain`) với `SearchSettingsUiState`, `SearchableAddonEntry`, `searchableAddons()`, `setAddonSearchEnabled()`, `setAllSearchAddonsEnabled()`, `onProfileChanged()`.
- [ ] Đăng ký `SearchSettingsStorage.initialize(applicationContext)` trong `MainActivity.kt` và `SearchSettingsRepository.onProfileChanged()` trong `ProfileRepository.kt`.

### 🔹 Task 2 (`TASK-SEARCHSET-02`): Tích hợp Lọc Độc lập vào `SearchRepository`
**Phụ trách**: `backend-specialist`
- [ ] Mở rộng `AddonCatalog.supportsSearch()` thành `internal` trong `SearchRepository.kt`.
- [ ] Cập nhật `SearchRepository.search(...)` lọc `buildSearchRequests` theo `SearchSettingsRepository.uiState.value.disabledAddonUrls`, đưa vào `requestKey`, và giữ nguyên hoàn toàn `refreshDiscover(...)`.

### 🔹 Task 3 (`TASK-SEARCHSET-03`): Trang Cài đặt Tìm kiếm & Đăng ký Điều hướng Settings
**Phụ trách**: `frontend-specialist`
- [ ] Thêm `SettingsPage.Search` và icon vào `SettingsModels.kt`.
- [ ] Tạo `SearchSettingsPage.kt` hiển thị cài đặt Tìm kiếm gần đây + danh sách Addon hỗ trợ tìm kiếm kèm công tắc bật/tắt.
- [ ] Cập nhật `ContentDiscoverySettingsPage.kt` thêm hàng dẫn sang `SettingsPage.Search` (hiển thị số lượng addon đang bật).
- [ ] Gắn `SettingsPage.Search` vào `SettingsScreen.kt` (Mobile & Tablet) và đăng ký vào `SettingsSearch.kt`.

### 🔹 Task 4 (`TASK-SEARCHSET-04`): Nút mở nhanh trên `SearchScreen`, Đa ngôn ngữ & Unit Tests
**Phụ trách**: `frontend-specialist` / `test-engineer`
- [ ] Cập nhật `SearchScreen.kt` tự reload khi `SearchSettingsRepository.uiState` thay đổi và thêm nút bánh răng ⚙️ trong `NuvioScreenHeader` (nối qua `AppShellComponents.kt` & `MainAppContent.kt`).
- [ ] Bổ sung đầy đủ chuỗi EN/VI vào `values/strings.xml` và `values-vi/strings.xml` (xác minh `0` duplicate keys, `0` missing keys).
- [ ] Viết Unit Tests mới & mở rộng:
  - `SearchSettingsRepositoryTest.kt` (`commonTest`): test `searchableAddons()`, lọc chính xác catalog search, giữ nguyên addon không bật/đang lỗi khỏi danh sách cấu hình.
  - `SearchSettingsPreferencesTest.kt` (`androidHostTest`): test persistence `SharedPreferences` + cô lập profile `ProfileScopedKey`.
  - Mở rộng `SearchRequestStateTest.kt`: chứng minh tắt search của 1 addon chỉ tắt `SearchRepository.search(...)` cho addon đó, **không** tắt `refreshDiscover(...)`.

### 🔹 Task 5 (`TASK-SEARCHSET-05`): Kiểm thử Toàn diện & Biên dịch Android Full Debug
**Phụ trách**: `test-engineer` / `quality-inspector`
- [ ] Chạy kiểm thử unit tests tìm kiếm & toàn bộ suite Android Host:
  ```powershell
  .\gradlew.bat :composeApp:testAndroidHostTest "-Pnuvio.android.distribution=full" --console=plain
  ```
  *Tiêu chí đạt*: **100% PASS (0 failures, 0 errors)**.
- [ ] Biên dịch đóng gói Android Full Debug:
  ```powershell
  .\gradlew.bat :androidApp:assembleFullDebug "-Pnuvio.android.distribution=full" --console=plain
  ```
  *Tiêu chí đạt*: **`BUILD SUCCESSFUL`**.
- [ ] Kiểm định thủ công (khuyến nghị sau build):
  1. Vào *Cài đặt ➔ Nội dung & Khám phá ➔ Tìm kiếm* (hoặc bấm ⚙️ trên màn Tìm kiếm) ➔ kiểm tra danh sách chỉ liệt kê các addon có hỗ trợ tìm kiếm.
  2. Tắt tìm kiếm 1 addon ➔ quay lại tab *Tìm kiếm* gõ tên phim: kết quả không còn hiện hàng của addon đó; nhưng chuyển sang *Trang chủ*, mục *Khám phá (Discover)*, hoặc bấm vào một phim bất kỳ để tìm *Nguồn phát (Streams)* thì addon đó **vẫn hoạt động bình thường**.
  3. Chuyển Profile khác ➔ kiểm tra cấu hình bật/tắt tìm kiếm tách biệt giữa các profile.
