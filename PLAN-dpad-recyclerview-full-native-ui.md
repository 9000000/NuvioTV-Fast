# PLAN: Thay thế Toàn bộ Giao diện NuvioTV-Fast sang 100% Android View + Fragment + `DpadRecyclerView` (Zero Compose, Zero Leanback)

> **Ngày lập kế hoạch**: 2026-12-25  
> **Nhánh làm việc**: `feat/dpad-recyclerview-ui` *(đã tách mới từ `tet1` @ `04fba12d2`)*  
> **Chiến lược Fork**: Hard-fork UI hoàn toàn trên nhánh mới — thay trực tiếp, xóa sạch Jetpack Compose, `androidx.leanback`, `Haze`, `material-icons-extended`, và `markdown-renderer-m3` sau khi chuyển đổi xong.  
> **Thư viện lõi TV**: `com.rubensousa.dpadrecyclerview:dpadrecyclerview:1.5.0-beta01` *(100% Native Android `ViewHolder`, KHÔNG dùng `dpadrecyclerview-compose`)*  
> **Bản gốc đối chứng hiệu năng**: [Mi Box 4 Report](file:///f:/MyGithub/NuvioTV-Fast/REPORT-tet1-perf-mibox4-2026-12-22.md) & [Sony BRAVIA MT5891 Report](file:///f:/MyGithub/NuvioTV-Fast/REPORT-tet1-perf-bravia-mt5891-2026-12-22.md)

---

## 1. Mục tiêu & Chỉ số Thành công (Clear Goals & KPIs)

1. **Gỡ bỏ 100% Jetpack Compose & Leanback**:
   - Chuyển toàn bộ **360 file** trong `app/src/main` (+ **4 file** flavor `full`/`playstore` + **1 file** `debug`) từ Jetpack Compose sang **100% Android View + `androidx.fragment` + `DpadRecyclerView 1.5.0-beta01` + 100% Native `ViewHolder`**.
   - Xóa hoàn toàn plugin `kotlin.compose`, `compose-bom`, `tv-material`, `material3`, `material-icons-extended`, `navigation-compose`, `hilt-navigation-compose`, `coil-compose`, `haze-android`, `multiplatform-markdown-renderer-m3`, và `androidx.leanback:leanback`.
2. **Giữ nguyên 100% tầng nghiệp vụ (`domain/`, `data/`, `core/`, Media3/libmpv/libass/Usenet/TorrServer/LiveTV/Sync)**:
   - Toàn bộ **1,003 file non-Compose** và hầu hết các `@HiltViewModel` được giữ nguyên logic.
   - Bảo toàn **100% tính năng & thẩm mỹ** hiện có của `NuvioTV-Fast`: 3 bố cục Home (Modern / Classic / Grid), Prism glint border, Skia focus bloom, floating focus ring, expanded backdrop card + inline trailer, RTL, đa ngôn ngữ (bao gồm đầy đủ tiếng Việt), Live TV 522+ kênh, Watch Party, Ambient Mode, Updater (`full`), và Playstore flavor.
3. **KPI Hiệu năng & Bộ nhớ mục tiêu trên TV Box 2 GB RAM (32-bit `armeabi-v7a`)**:

| Hạng mục đo | Baseline `tet1` (Mi Box 4) | Baseline `tet1` (Sony MT5891) | Mục tiêu `feat/dpad-recyclerview-ui` |
| :--- | :---: | :---: | :---: |
| **Cold Start (`WaitTime`)** | `6,259 ms` | `6,415 ms` | **`< 2,500 ms`** *(bỏ Compose runtime + Material3 + 109 icon classload)* |
| **Home — Cuộn dọc 8–10 hàng** | `60.65%` jank · `P95=150 ms` | `78.96%` jank · `P95=150 ms` | **`< 10%` jank · `P95 < 25 ms`** *(Nested `DpadRecyclerView` thuần)* |
| **Home — Cuộn ngang Catalog** | `25.25%` jank · `P95=77 ms` | `92.00%` jank · `P95=97 ms` | **`< 8%` jank · `P95 < 20 ms`** |
| **Mở Details (Movie/Series)** | `73.8–81.8%` jank · `P95=150–450 ms` | — | **`< 15%` jank · `P95 < 40 ms`** |
| **Mở Stream Picker (24 addons)** | `96–98%` jank · `P95=200–350 ms` | `93.89%` jank · `P95=350 ms` | **`< 15%` jank · `P95 < 35 ms`, `GC <= 1`** |
| **Lịch chiếu (`Calendar`)** | — | `98.04%` jank · `P50=46 ms` | **`< 12%` jank · `P50 < 12 ms`** |
| **RAM nền Home (`TOTAL PSS`)** | `96–102 MB` | `119.6 MB` | **`< 85 MB` PSS**, `0` leak qua 5 vòng stress |
| **Biểu thức cấm sau Phase 9** | 360 Compose / 10 Leanback | — | **`0` file import `androidx.compose`, `androidx.leanback`, `haze`** |

---

## 2. Ràng buộc Kiến trúc & Cảnh báo Rủi ro (Global Constraints & Alerts)

> [!IMPORTANT]
> **Chiến lược Chuyển đổi Strangler-Fig (KHÔNG xóa Compose ở Phase 0–8!)**:
> Tuyệt đối **KHÔNG** gỡ plugin `kotlin.compose` khỏi `app/build.gradle.kts` cho đến **Phase 9**.
> Trong suốt Phase 2 → Phase 8, `MainActivity` chạy thuần `AppCompatActivity` + `FragmentContainerView` + `AppNavigator`. Các màn chưa chuyển kịp được bọc tạm bởi 1 class duy nhất `LegacyComposeBridgeFragment` (dùng `ComposeView`). Nhờ đó:
> - Mỗi Phase kết thúc đều **biên dịch được cả `FullDebug` lẫn `PlaystoreDebug`**, chạy được unit test và cài trực tiếp lên TV Box để nghiệm thu từng màn hình.
> - Sau khi màn cuối cùng ở Phase 8 xong, xóa `LegacyComposeBridgeFragment` và cắt bỏ toàn bộ toolchain Compose trong Phase 9.

> [!WARNING]
> **Bẫy `SavedStateHandle` của 8 `@HiltViewModel` hiện tại**:
> 8 ViewModel đang đọc argument theo **tên key & kiểu dữ liệu cụ thể** từ `SavedStateHandle` (nhiều trường `Int`/`Boolean` được truyền dạng `String` do `navigation-compose` cũ!). Khi tạo `Fragment.arguments: Bundle`, **BẮT BUỘC** giữ đúng chính xác key & kiểu dưới đây để không phải sửa logic ViewModel và không làm gãy 704 unit test:
> - `MetaDetailsViewModel`: `"itemId": String`, `"itemType": String`, `"addonBaseUrl": String?`
> - `StreamScreenViewModel`: `"videoId"`, `"contentType"`, `"title"`, `"poster"`, `"backdrop"`, `"logo"`, `"season": String?`, `"episode": String?`, `"episodeName"`, `"runtime": String?`, `"genres"`, `"year"`, `"contentId"`, `"contentName"`, `"contentLanguage"`, `"profileId": String?`, `"manualSelection": String?`
> - `PlayerViewModel` / `PlayerRuntimeController`: toàn bộ key trong `Screen.Player` (bao gồm `"profileId": String?`, `"season": String?`, `"episode": String?`, `"headers": String?` JSON, `"sources": String?` JSON, `"drmType"`, `"drmKey"`, `"streamType"`, `"clearKeys"`, `"audioDelayMs": String?`)
> - `CastDetailViewModel`: `"personId": String`, `"personName": String`, `"preferCrew": Boolean`
> - `TmdbEntityBrowseViewModel`: `"entityKind": String`, `"entityId": Int`, `"entityName": String`, `"sourceType": String`
> - `FolderDetailViewModel`: `"collectionId": String`, `"folderId": String`
> - `CollectionEditorViewModel`: `"collectionId": String`
> - `ServerCatalogViewModel`: `"itemId": String`, `"addonId": String`, `"catalogId": String`

> [!CAUTION]
> **Hard-Fork UI không còn tương thích `check-upstream-diff-budget.ps1`**:
> Nhánh `feat/dpad-recyclerview-ui` chủ đích xóa bỏ toàn bộ file Compose UI cũ (hard-fork UI). Không dùng `scripts/check-upstream-diff-budget.ps1` làm cổng chặn trên nhánh này; thay bằng **Zero-Compose Gate**, **Build Multi-Flavor Gate**, **Unit/Instrumented Test Gate**, và **Hardware `gfxinfo` Gate**.

> [!TIP]
> **Tái sử dụng ~5,800 dòng Native Android View/Skia sẵn có**:
> Kiểm toán thư mục `ui/leanback/` và `ui/components/` cho thấy chúng ta **đã sở hữu sẵn** 17 file thuần Android View/Canvas/Coil3 (**0% Compose, 0% Leanback**):
> `LeanbackPosterViewHolder` (1,406 LOC), `ModernRowFloatingFocusRingView` (1,314 LOC), `PrismGlintPainter` (680 LOC), `LeanbackEpisodeViewHolder` (634 LOC), `NativeSidebarView` (626 LOC), `LeanbackArtworkLoader` (352 LOC), `LeanbackAvatarViewHolder` (343 LOC), `LeanbackBaseViewHolder` (320 LOC), `LeanbackColorEngine` (296 LOC), `LeanbackCardExpandSpec` (282 LOC), `LeanbackCollapseTransitionHelper` (204 LOC), `PlayStoreGlowView` (175 LOC), `SkiaFocusBloomPainter` (89 LOC), `LeanbackUpdatePlanner` (77 LOC), `LeanbackCardItem` (70 LOC), `FocusArrivalTracker` (41 LOC), `PillProgressBarDrawable` (35 LOC), `LeanbackBlurFilterCache` (23 LOC).
> Chỉ cần nâng cấp/đổi tên sang `ui/dpad/` và gắn vào `DpadRecyclerView` là đạt ngay thẩm mỹ đỉnh cao của `tet1` mà không phải viết lại từ đầu!

---

## 3. Sơ đồ Kiến trúc & Chuỗi Phụ thuộc (Dependency Chain)

```mermaid
flowchart TD
    P0["Phase 0: Decouple Core/Domain/Data/VMs (32 files + 4 VMs)"]
    P1["Phase 1: Native Theme, Icons, Widgets & ui/dpad/ Core"]
    P2["Phase 2: AppCompatActivity Shell, Fragment AppNavigator, Sidebar & Global Overlays"]
    P3["Phase 3: Home Screen (Modern, Classic, Grid - Nested DpadRecyclerView)"]
    P4["Phase 4: Details, Library, Search, Discover, SeeAll, Folder, Cast, TMDB"]
    P5["Phase 5: Stream Picker, Live TV 3-Pane EPG, Calendar"]
    P6["Phase 6: Player Native HUD, StyledSubtitleView & Dpad Side Panels"]
    P7["Phase 7: Declarative Settings DpadRecyclerView Engine (14 categories)"]
    P8["Phase 8: Onboarding, Auth/QR, Profiles, Addons, Collections, Plugins, Party"]
    P9["Phase 9: The Great Purge (Strip Compose, Leanback, Haze, Markdown-M3)"]
    P10["Phase 10: Test Migration, BaselineProfile & Mi Box 4 / Sony BRAVIA Benchmark"]

    P0 --> P1
    P1 --> P2
    P2 --> P3
    P2 --> P4
    P2 --> P5
    P2 --> P6
    P2 --> P7
    P2 --> P8
    P3 --> P9
    P4 --> P9
    P5 --> P9
    P6 --> P9
    P7 --> P9
    P8 --> P9
    P9 --> P10
```

### Bảng Thay đổi Phụ thuộc Gradle (`gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/fork-custom.gradle`)

| Thao tác | Thư viện / Plugin | Giai đoạn | Lý do |
| :--- | :--- | :---: | :--- |
| **THÊM** | `com.rubensousa.dpadrecyclerview:dpadrecyclerview:1.5.0-beta01` | Phase 1 | Thay toàn bộ Lazy lists & Leanback GridView; có `setFocusSearchDebounceMs` & `ParentAlignment`/`ChildAlignment` chuẩn TV |
| **THÊM** | `androidx.fragment:fragment-ktx:1.8.6` | Phase 1 | Kiến trúc `Fragment` + `by viewModels()` / `by activityViewModels()` + `childFragmentManager` |
| **THÊM** | `androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7` | Phase 1 | `viewModelScope` & `repeatOnLifecycle` thuần không qua `lifecycle-viewmodel-compose` |
| **THÊM** | `androidx.constraintlayout:constraintlayout:2.2.1` | Phase 1 | Chỉ dùng cho overlay bố cục cố định (Hero, Player HUD, QR Auth) — KHÔNG dùng bên trong ViewHolder nóng |
| **THÊM (Test)** | `com.rubensousa.dpadrecyclerview:dpadrecyclerview-testing:1.5.0-beta01`, `androidx.fragment:fragment-testing:1.8.6` | Phase 1 | Test điều hướng D-pad, focus & scroll trên `DpadRecyclerView` |
| **GỠ BỎ** | `kotlin.compose` plugin, `composeCompiler`, `buildFeatures.compose`, `compose_stability_config*.conf` | Phase 9 | Loại bỏ hoàn toàn Compose compiler & runtime |
| **GỠ BỎ** | `compose-bom`, `compose-ui*`, `material3`, `foundation`, `material-icons-extended`, `tv-material`, `activity-compose`, `navigation-compose`, `hilt-navigation-compose`, `lifecycle-viewmodel-compose`, `coil-compose`, `runtime-tracing` | Phase 9 | Giảm mạnh kích thước APK, DEX count, RAM và thời gian Cold Start |
| **GỠ BỎ** | `androidx.leanback:leanback` | Phase 9 | Đã thay 100% bằng `DpadRecyclerView` |
| **GỠ BỎ** | `dev.chrisbanes.haze:haze-android` | Phase 9 | Thay bằng `RenderEffect.createBlurEffect` (API 31+) + `LegacySidebarBlurSnapshot` `PixelCopy` (API 24–30) |
| **GỠ BỎ** | `com.mikepenz:multiplatform-markdown-renderer-m3` | Phase 9 | Chỉ dùng ở `UpdateDialogs.kt`; thay bằng `TvMarkdownFormatter` (~40 dòng `SpannableStringBuilder`) |

---

## 4. Kiến trúc Cốt lõi `DpadRecyclerView` & Native TV UI

### 4.1. Quy tắc Thiết kế `DpadRecyclerView` chuẩn cho toàn ứng dụng

1. **Nested `DpadRecyclerView` (Danh sách dọc bọc hàng ngang — Home, Details, Search)**:
   - **Outer Vertical `DpadRecyclerView`**:
     - `orientation = RecyclerView.VERTICAL`, `setParentAlignment(ParentAlignment(edge = ParentAlignment.Edge.MIN, fraction = 0f, offset = topKeylinePx))`, `setChildAlignment(ChildAlignment(fraction = 0f))`.
     - `setFocusSearchDebounceMs(95L)` (ngăn nhảy focus vượt khung khi giữ phím Lên/Xuống).
     - Sở hữu **1 `RecyclerView.RecycledViewPool` dùng chung** cho mọi hàng ngang con (`DpadPoolManager`) với trần pool riêng theo `DeviceMemoryTier` (`isConstrained` box 2 GB vs máy >= 3 GB).
     - Sở hữu **1 `DpadStateRegistry`** lưu/khôi phục vị trí cuộn ngang (`Parcelable` / `selectedPosition`) theo `rowKey` khi hàng bị recycle và bind lại.
   - **Inner Horizontal `DpadRecyclerView` (`DpadRowRecyclerView`)**:
     - `orientation = RecyclerView.HORIZONTAL`, `setParentAlignment(ParentAlignment(edge = ParentAlignment.Edge.NONE, fraction = 0f, offset = startPaddingPx))`, `setChildAlignment(ChildAlignment(fraction = 0f))`.
     - `setFocusSearchDebounceMs(115L)` (khớp thông số mượt 60fps đã tinh chỉnh ở commit `ec1cff96e`).
     - `setRecycledViewPool(sharedPool)`, `itemAnimator = null` khi giữ phím để 0 frame drop.
     - Gắn `DpadSpacingDecoration` + `DpadFloatingFocusRingView` (1 ring duy nhất ở keyline cho Modern Home, `LAYER_TYPE_SOFTWARE` chỉ khi `VISIBLE`).
     - Bắt cạnh trái `selectedPosition == 0` (hoặc cạnh start theo RTL) để mở `NativeSidebarView` mượt mà — không bao giờ rò focus.
2. **2D Grid `DpadRecyclerView` (`DpadGridRecyclerView` — Grid Home, Library, Discover, SeeAll, Folder, Cast, TMDB, LiveTV Channels, Calendar Month)**:
   - `setSpanCount(adaptiveColumns)` + `DpadSpanSizeLookup` cho phép đặt **Header / Filter Chips / Continue Watching full-span** chung trong CÙNG 1 `DpadRecyclerView` với lưới poster nhiều cột (không cần bọc ScrollView hay 2 container lồng nhau!).
   - `setParentAlignment(ParentAlignment(edge = MIN_MAX, fraction = 0.25f))` + `setFocusSearchDebounceMs(95L)`.
3. **Zero-Allocation Hot Path trong ViewHolder**:
   - ViewHolder được dựng bằng **Kotlin View builders (`FrameLayout`/`LinearLayout` nhẹ)** hoặc XML phẳng (không lồng `ConstraintLayout` sâu), không cấp phát `Drawable`/`Paint`/`String` mới trong `onBindViewHolder` hay `onFocusChanged`.
   - Mọi cập nhật trạng thái (watched badge, progress bar, focus border, expanded card) dùng **`ListAdapter` + `DiffUtil` Payload** (`DpadUpdatePlanner`) để cập nhật cục bộ không nháy ảnh.
   - Toàn bộ ảnh đi qua `DpadArtworkLoader` (Coil 3 `coil-core` + `HomePosterViewport` + `HomePosterScroll` + `HomeStartCalm`).

### 4.2. Kiến trúc Navigation (`AppNavigator` + `MainSessionFragment`)

- **`MainActivity : AppCompatActivity` (`@AndroidEntryPoint`)**:
  - Giữ nguyên SplashScreen (`installSplashScreen()`), DeepLink (`nuvio://`, `stremio://`), `AppIcon*` aliases, Locale/RTL, `KeyEvent` dispatch toàn cục cho `AmbientIdleController` và `LongPressKeyTracker`.
  - Chứa 5 lớp cố định trong `activity_main.xml`:
    1. `BackgroundTrailerHostView` (surface trailer nền xuyên màn Home ↔ Detail).
    2. `FragmentContainerView` (`R.id.session_container`) → chứa `OnboardingFlowFragment` / `ProfileSelectionFragment` / **`MainSessionFragment`**.
    3. `NativeSidebarHostView` (chỉ hiện khi destination thuộc `ROOT_DESTINATIONS`: Home, Search, Discover, Library, Calendar, LiveTv, Settings).
    4. `UpdateBannerHostView` (overlay phía trên, không ép co layout như bản vá commit `79af78db5`).
    5. `GlobalOverlayContainer` (Startup Splash Lottie, Ambient Slideshow, Rewatch Prompt, Tracking Consent, Poster Options Dialog).
- **`MainSessionFragment : Fragment` (`@AndroidEntryPoint`)**:
  - Quản lý `childFragmentManager` cho tất cả màn hình chính của 1 phiên Profile.
  - Khi đổi Profile (`onSwitchProfile()`), `MainActivity` thay thế `MainSessionFragment` → Android **tự động hủy toàn bộ `ViewModelStore` của phiên cũ** (thay thế hoàn toàn `NavSessionViewModelStore.kt`) và gọi `HeroBackdropState.reset()`.
  - Root tabs (Home, Search, Discover, Library, Calendar, LiveTv, Settings) dùng chiến lược `hide()`/`show()` hoặc single-top root để chuyển tab qua Sidebar tức thì (`< 1 frame`), giữ nguyên vị trí `DpadRecyclerView`.
  - Màn chi tiết lồng nhau (`Detail → Cast → Detail → TMDB → Detail`) dùng `DetailChildFragmentHost` giới hạn tối đa **8 tầng** giống `DetailChildHost.kt`.

---

## 5. Phân rã Chi tiết Theo Từng Giai đoạn (Phase-by-Phase Breakdown)

### Phase 0: Giải耦 (Decouple) Core / Domain / Data / ViewModels khỏi Compose
**Mục tiêu**: Xóa 100% import `androidx.compose.*` khỏi mọi file KHÔNG phải UI (32 file non-UI + 4 ViewModel).

| Nhóm file | Số file | Hành động cụ thể |
| :--- | :---: | :--- |
| **Domain models (`@Immutable`)** | 12 | Gỡ `@Immutable` trong `Addon`, `CalendarModels`, `CatalogRow`, `Collection`, `LibraryModels`, `Meta`, `MetaPreview`, `PersonDetail`, `Stream`, `Subtitle`, `TraktCommentReview`, `WatchProgress`. |
| **`LibraryListTabLocalization.kt`** | 1 | Đổi `@Composable fun localizedTitle()` → `fun LibraryListTab.localizedTitle(context: Context): String` *(giữ tạm wrapper `@Composable` cho tới Phase 9 nếu màn Compose cũ còn gọi)*. |
| **Core/Data `@Immutable`** | 5 | Gỡ `@Immutable` trong `NextEpisodeSourceMatcher`, `TorrentCache`, `TorrentState`, `SearchSettingsDataStore`, `CalendarViewModel`, `SearchSettingsViewModel`. |
| **Core/Data `Color`** | 2 | Đổi `androidx.compose.ui.graphics.Color` → `Int` ARGB (`android.graphics.Color`) trong `ForkDefaults.kt` & `PlayerSettingsDataStore.kt`. |
| **Core Image & Letterbox State** | 4 | Đổi `mutableStateOf`/`mutableIntStateOf` trong `HomePosterLoadingInterceptor`, `ImageInvalidationBus`, `LetterboxRenderPolicy` → `MutableStateFlow` / `@Volatile` + `AtomicInteger`; bỏ `RememberImageRevalidationKey.kt` (đổi sang collector Flow). |
| **Core Trailer Controller/Pool** | 3 | Đổi `androidx.compose.ui.geometry.Rect` → `android.graphics.RectF`, đổi `mutableState*` → `MutableStateFlow` trong `BackgroundTrailerController` & `TrailerPlayerPool`; cung cấp qua Hilt `@Singleton` thay `staticCompositionLocalOf` (`LocalTrailerPlayerPool`). |
| **`HomeViewModel` & `RatingViewModel`** | 2 | `HomeViewModel`: đổi `mutableStateMapOf` → `MutableStateFlow<Map<...>>`. `RatingViewModel`: đổi helper `@Composable` → `StateFlow`. |

**Cổng kiểm chứng Phase 0**:
- `Select-String` trên `core/`, `data/`, `domain/`, `*ViewModel.kt` tìm `androidx.compose.` → **0 kết quả** (trừ bridge tạm nếu có, đánh dấu `// TEMP-BRIDGE`).
- `./gradlew.bat :app:testFullDebugUnitTest` → **100% PASS**.

---

### Phase 1: Nền tảng Native Design System, Vector Icons, Widgets & `ui/dpad/` Core
**Mục tiêu**: Dựng bộ khung lõi cho toàn bộ ứng dụng Native TV + `DpadRecyclerView`.

1. **Gradle Setup**: Thêm `dpadrecyclerview:1.5.0-beta01`, `fragment-ktx:1.8.6`, `lifecycle-viewmodel-ktx:2.8.7`, `constraintlayout:2.2.1`, `dpadrecyclerview-testing:1.5.0-beta01`, `fragment-testing:1.8.6` vào `gradle/libs.versions.toml` và `app/build.gradle.kts`.
2. **Native Theme Engine (`ui/theme/native/`)**:
   - `NuvioNativeThemeTokens` (`data class` chứa toàn bộ màu `background`, `backgroundElevated`, `backgroundCard`, `surface`, `primary`, `secondary`, `focusRing`, `focusGradientColors`, `textPrimary`, `textSecondary`, `textTertiary`, `border`, `posterBorderStyle`, `cardDepthStyle`, `animationsEnabled`, `appFont`, `typeface`).
   - `NativeThemeController` (`@Singleton`, inject `ThemeDataStore` + `LayoutPreferenceDataStore` + `MemberAccessRepository`) phát `StateFlow<NuvioNativeThemeTokens>` và chuyển đổi trực tiếp sang `DpadThemeStyle` (nâng cấp từ `LeanbackThemeStyle.kt` bỏ `@Composable`).
   - Bổ sung extension `View.applyTvTheme(tokens)` và `TextView.applyTvTypography(tokens, style)`.
3. **Curated Vector Drawable Pack (`res/drawable/ic_tv_*.xml`)**:
   - Quét tự động danh sách chính xác tất cả `Icons.*.*` đang được import trong 109 file (ước lượng ~55–75 icon duy nhất).
   - Tạo vector XML chuẩn 24dp (`android:tint` động theo theme) + ánh xạ `TvIcons` object.
4. **Nâng cấp `ui/leanback/` → `ui/dpad/`**:
   - Di chuyển & đổi tên 17 file thuần View/Skia (`LeanbackPosterViewHolder` → `DpadPosterViewHolder`, `LeanbackEpisodeViewHolder` → `DpadEpisodeViewHolder`, `LeanbackAvatarViewHolder` → `DpadAvatarViewHolder`, `LeanbackBaseViewHolder` → `DpadBaseViewHolder`, `ModernRowFloatingFocusRingView` → `DpadFloatingFocusRingView`, `PrismGlintPainter`, `SkiaFocusBloomPainter`, `PlayStoreGlowView`, `DpadArtworkLoader`, `DpadColorEngine`, `DpadCardExpandSpec`, `DpadCollapseTransitionHelper`, `DpadBlurFilterCache`, `PillProgressBarDrawable`, `FocusArrivalTracker`, `DpadUpdatePlanner`, `DpadCardItem`).
   - Xây 3 container `DpadRecyclerView` chuẩn hóa:
     - `DpadRowRecyclerView : DpadRecyclerView` (horizontal row, `setFocusSearchDebounceMs(115L)`, edge callbacks, RTL, floating ring support, expanded card auto-scroll).
     - `DpadVerticalRecyclerView : DpadRecyclerView` (vertical nested host, `DpadStateRegistry` per-row scroll state, shared `RecycledViewPool`, `setFocusSearchDebounceMs(95L)`).
     - `DpadGridRecyclerView : DpadRecyclerView` (adaptive `spanCount`, `DpadSpanSizeLookup`, 2D row-ahead Coil prefetch, load-more trigger).
   - `DpadPoolManager` (tầng pool theo `DeviceMemoryTier`: riêng pool cho Poster/Episode/Avatar/ModernCard/StreamCard/SettingsItem).
   - `DpadExpandedTrailerHost` (bỏ `@Composable remember...`, gắn trực tiếp với `LifecycleOwner` của Fragment).
5. **Native TV Widget Kit (`ui/dpad/widgets/`)**:
   - `TvDialog` (DialogFragment/Overlay chuẩn D-pad trap focus, Back dismiss, tối mờ nền — thay `NuvioDialog`).
   - `TvActionButtonView`, `TvFilterChipView`, `TvFocusMarqueeTextView`, `TvEmptyStateView`, `TvErrorStateView`, `TvLoadingIndicatorView`, `TvShimmerDrawable`, `TvAvatarCircleView`, `TvQrCodeView` (ZXing), `TvMarkdownFormatter` (`SpannableStringBuilder` thay `markdown-renderer-m3`), `TvChoiceListDialog` (hộp chọn danh sách dùng `DpadRecyclerView`).

**Cổng kiểm chứng Phase 1**:
- Unit tests cho `NuvioNativeThemeTokens`, `DpadPoolManager`, `DpadUpdatePlanner`, `TvMarkdownFormatter`, `DpadCardExpandSpec`.
- Build `assembleFullDebug` + `compilePlaystoreDebugKotlin` PASS.

---

### Phase 2: Native `MainActivity` Shell, `AppNavigator`, `NativeSidebarHost` & Global Overlays
**Mục tiêu**: Thay thế toàn bộ khung vỏ `MainActivity.kt` (2,996 LOC) + `FastNativeSidebarScaffold.kt` + `NuvioNavHost.kt` sang kiến trúc Activity + Fragment thuần.

1. **Native Root Layout (`res/layout/activity_main.xml`) & `MainActivity : AppCompatActivity`**:
   - Chuyển `MainActivity` từ `ComponentActivity` → `AppCompatActivity` (`@AndroidEntryPoint`), xóa `setContent { ... }`.
   - Khởi tạo `NativeThemeController`, `BackgroundTrailerHostView`, `AppNavigator`, `NativeSidebarHostView`, `UpdateBannerHostView` (`full` & `playstore` implementations), `StartupSplashOverlayView` (Lottie `LottieAnimationView`), `AmbientModeHostView` (Slideshow + Trailer Slideshow thuần View), `PartyEffectsController`.
   - Xử lý Global Dialogs: `RewatchPromptDialog`, `TrackingAddonConsentDialog`, `P2pConsentDialog`, `PosterOptionsDialog` + `PosterListPickerDialog` (dùng `DpadRecyclerView`).
   - Bảo toàn 100% logic: DeepLink (`nuvio://`, `stremio://`, `LiveTvChannelDeepLinkRequest`), `LaunchIntentReplay`, `StartupSyncService`, `ProfileManager` auto-select, `confirmExitEnabled`, và `Back` mở Sidebar / thoát app.
2. **Native Sidebar Blur (Xóa `Haze`)**:
   - `NativeSidebarHostView` bọc trực tiếp `NativeSidebarView` (626 LOC đã có!).
   - API 31+ (Android 12+): áp dụng `RenderEffect.createBlurEffect(...)` trên container nền khi Sidebar mở.
   - API 24–30 (Mi Box 4, Sony BRAVIA Android 9): tái sử dụng `LegacySidebarBlurSnapshot.kt` (`PixelCopy` + blur bitmap cache).
   - Hỗ trợ đầy đủ cả chế độ **Modern Floating Sidebar** (pill thu gọn tự động 3s) lẫn **Classic Full-Height Drawer** + **RTL**.
3. **`AppNavigator` & Strangler-Fig Bridge**:
   - Định nghĩa `NavDestination` cho đủ **38 route** trong `Screen.kt` + hàm `toBundle()` khớp 100% key `SavedStateHandle`.
   - `MainSessionFragment` quản lý root tabs + back stack; `LegacyComposeBridgeFragment` bọc tạm những màn ở Phase 3–8 chưa chuyển xong.

**Cổng kiểm chứng Phase 2**:
- Cài `FullDebug` lên TV Box: kiểm tra Cold Start, Splash, Sidebar mở/đóng/blur/chuyển tab, chuyển Profile xóa sạch session cũ, DeepLink mở đúng màn, Back button không rò focus.

---

### Phase 3: Màn hình Home — 100% Nested `DpadRecyclerView` (Cả 3 Bố cục)
**Mục tiêu**: Xóa hoàn toàn `LazyColumn` bọc `AndroidView` (nguyên nhân gây jank `60.65–78.96%` khi cuộn dọc Home!).

1. **`HomeFragment : Fragment` (`@AndroidEntryPoint`)**:
   - Thu thập `HomeViewModel.uiState` qua `viewLifecycleOwner.lifecycleScope` + `repeatOnLifecycle(STARTED)`.
   - Chuyển đổi động giữa 3 child View/Controller theo `HomeLayout`:
     - **`ModernHomeView` (Nested `DpadRecyclerView`)**:
       - Lớp nền: `HeroBackdropView` (2 `ImageView` crossfade mượt + gradient overlay + `BackgroundTrailer` slot) + `ModernHeroMetadataView` (Logo `ImageView` / Title + `HeroMetaBadgesView` + Ratings + Synopsis **được đo chiều cao an toàn, không cắt chữ**).
       - Lớp cuộn dưới: **`DpadVerticalRecyclerView`** chứa các `ModernHomeRowViewHolder` — mỗi ViewHolder là một `LinearLayout` gồm `TextView` tiêu đề hàng + **`DpadRowRecyclerView`** dùng chung `sharedPool` + `DpadFloatingFocusRingView` (1 ring duy nhất ở keyline!).
       - Bảo toàn toàn bộ tối ưu `tet1`: `HomeStartCalm`, `HomePosterViewport`, `HomePosterScroll`, 550ms TMDB enrichment settle gate, `FastHomePosterWarmup`, `ContinueWatching` landscape 1.9.7 style, expanded backdrop card + inline trailer, long-press `PosterOptionsDialog`, và `DpadStateRegistry` lưu vị trí từng hàng!
       - **Loại bỏ hoàn toàn** `VerticalRingOverlayHost` & hàng trăm dòng hack đồng bộ Compose↔Leanback!
     - **`ClassicHomeView` (Single Vertical `DpadRecyclerView` Multi-Type)**:
       - `ClassicFocusGradientBackdropView` nền.
       - 1 `DpadVerticalRecyclerView` gồm các ViewHolder: `HeroCarouselRowViewHolder` (horizontal `DpadRecyclerView` tự động chuyển slide), `ContinueWatchingRowViewHolder`, `CatalogRowViewHolder`, `CollectionRowViewHolder`.
     - **`GridHomeView` (Single `DpadGridRecyclerView` với `DpadSpanSizeLookup`)**:
       - Hero full-span + Continue Watching full-span horizontal `DpadRecyclerView` + Catalog Header full-span + Poster Grid items 1-span.
2. **Xóa ngay Compose Home cũ**: `HomeScreen.kt`, `FastModernHomeRowsList.kt`, `ModernHomeRowsList.kt`, `ModernHomeRows.kt`, `ModernHomeContent.kt`, `LeanbackModernRow.kt`, `ModernInteropHorizontalGridView.kt`, `ClassicHomeContent.kt`, `GridHomeContent.kt`, `FastLeanbackCatalogRowSection.kt`, `CatalogRowSection.kt`, `ContinueWatchingSection.kt`, `GridContinueWatchingSection.kt`, `CollectionRowSection.kt`, `HeroCarousel.kt`.

**Cổng kiểm chứng Phase 3**:
- Đo `adb dumpsys gfxinfo framestats` cuộn dọc & cuộn ngang trên Mi Box 4 / Sony BRAVIA: xác minh jank cuộn dọc giảm mạnh từ `60–79%` xuống `< 15%`.
- Kiểm thử đủ 3 layout (Modern / Classic / Grid), nút `LEFT` ở cột 0 mở Sidebar, nhấn giữ `RIGHT`/`DOWN`, expanded card + trailer, back từ Details giữ nguyên focus đúng thẻ.

---

### Phase 4: Màn hình Chi tiết, Thư viện, Tìm kiếm, Khám phá & Lưới Duyệt Media
**Mục tiêu**: Chuyển toàn bộ **8 màn media** cốt lõi sang `DpadRecyclerView` thuần.

1. **`MetaDetailsFragment` (Thay `MetaDetailsScreen.kt` 4,587 LOC + 5 file `Leanback*Section`)**:
   - Bố cục: Backdrop + `BackgroundTrailerHost` + **`DpadVerticalRecyclerView`** gồm các ViewHolder sạch, độc lập:
     - `DetailHeroViewHolder`: Poster/Logo, Title, Year/Runtime/Age/Genres, Ratings (`MDBListRatingsView` + IMDb/RT/MC), Synopsis (`TvSynopsisView`), Action Row (Play/Resume, Watchlist, Watched, Trailer, Rate, Shuffle, Sources — horizontal `DpadRecyclerView` hoặc `LinearLayout`).
     - `SeasonSelectorViewHolder`: Horizontal `DpadRecyclerView` các tab Season.
     - `EpisodesRowViewHolder`: Horizontal `DpadRecyclerView` dùng `DpadEpisodeViewHolder` (hỗ trợ blur tập chưa xem, progress bar, long-press `EpisodeOptionsDialog`, restore focus chính xác theo `returnFocusSeason`/`returnFocusEpisode` khi quay lại từ Player!).
     - `CastRowViewHolder` (`DpadAvatarViewHolder`), `CollectionRowViewHolder`, `MoreLikeThisRowViewHolder`, `TrailerRowViewHolder`, `CompanyLogosRowViewHolder`, `EpisodeRatingsViewHolder`, `CommentsSectionViewHolder`.
   - `DetailChildFragmentHost`: `childFragmentManager` chồng `CastDetailFragment` / `TmdbEntityBrowseFragment` / nested `MetaDetailsFragment` tối đa 8 tầng.
   - Native dialogs: `EpisodeOptionsDialog`, `EpisodeShuffleDialog`, `RatingPanelDialog`.
2. **`LibraryFragment` (Thay `LibraryScreen.kt` 1,633 LOC)**:
   - Top bar: Source/List Tabs (`DpadRowRecyclerView`), Filter/Sort Chips (`DpadRowRecyclerView`), Search field + `LibraryServerContent`.
   - Body: `DpadGridRecyclerView` thích ứng số cột (adaptive columns), shared `DpadPoolManager`, `LEFT` ở cột 0 mở Sidebar.
   - Native dialogs: `LibraryListDialogs`, `PlayerChoiceDialog`.
3. **`SearchFragment` & `DiscoverFragment`**:
   - `SearchFragment`: Thanh tìm kiếm TV (`EditText` + nút Voice `SpeechRecognizer` + xử lý `ImeTeardownKeyBypass`) + kết quả tìm kiếm bằng Nested `DpadVerticalRecyclerView` (mỗi nguồn/loại là 1 `DpadRowRecyclerView`) + nút "Xem tất cả".
   - `DiscoverFragment`: Hàng bộ lọc Type/Catalog/Genre (`DpadRowRecyclerView`) + lưới kết quả `DpadGridRecyclerView` (thay `LeanbackDiscoverGrid`).
4. **4 Màn hình Lưới duyệt (Nâng cấp trực tiếp từ Leanback sang `DpadGridRecyclerView`)**:
   - `CatalogSeeAllFragment` (thay `CatalogSeeAllScreen` + `LeanbackCatalogSeeAllScreen`)
   - `FolderDetailFragment` (thay `FolderDetailScreen` + `LeanbackFolderDetailScreen` — thanh Tab ngang `DpadRowRecyclerView` + lưới dọc `DpadGridRecyclerView`)
   - `CastDetailFragment` (thay `CastDetailScreen` + `LeanbackCastDetailScreen` — header tiểu sử diễn viên + lưới phim `DpadGridRecyclerView`)
   - `TmdbEntityBrowseFragment` (thay `TmdbEntityBrowseScreen` + `LeanbackTmdbEntityBrowseScreen`)

**Cổng kiểm chứng Phase 4**:
- Kiểm tra luồng: Home → Details (Movie & Series) → Cast → Nested Detail → Back về đúng tập/thẻ; Library đổi tab không drop frame; Discover đổi filter tái sử dụng ViewHolder pool; Search nhập phím + giọng nói; `BaselineProfile` `DETAIL_MARKERS` khớp 100%.

---

### Phase 5: Stream Picker, Live TV EPG & Lịch chiếu (Calendar)
**Mục tiêu**: Xử lý triệt để các màn hình jank cao nhất còn lại (`Stream Picker 96–98%`, `Calendar 98%`, `LiveTV 522 kênh`).

1. **`StreamFragment` (Thay `StreamScreen.kt` 1,800 LOC)**:
   - Backdrop mờ nhẹ (cached bitmap, 0 re-blur mỗi frame) + Media Header (Logo/Title/Episode/Resume badge).
   - **Addon Filter Bar**: `DpadRowRecyclerView` chứa `SourceStatusFilterChipViewHolder` (`All` + từng addon kèm trạng thái loading/error/count).
   - **Stream List**: `DpadVerticalRecyclerView` chứa `StreamItemViewHolder` (tên nguồn, addon badge, pre-computed resolution/HDR/DV/Audio/Cache chips bằng `Flexbox`/`FlowLayout` nhẹ hoặc `Spannable` pill drawables — **0 object allocation khi cuộn**!).
   - Native `LoadingOverlayView`, `TorrentFilePickerDialog` (`DpadVerticalRecyclerView`), `PlayManualOverrideDialog`, `P2pConsentDialog`, `RewatchPromptDialog`.
2. **`LiveTvGuideFragment` (Thay `LiveTvGuideScreen.kt`, `LiveTvGuidePanels.kt`, `LiveTvComponents.kt`, `LiveTvStates.kt`)**:
   - Bố cục 3 cột chuẩn TV sử dụng **3 `DpadRecyclerView` đồng bộ**:
     - Cột 1 (Trái): **Danh mục / Playlist** (`DpadVerticalRecyclerView`) — `LEFT` mở Sidebar, `RIGHT` chuyển sang lưới kênh.
     - Cột 2 (Giữa): **Lưới Kênh Live TV** (`DpadGridRecyclerView` 2 cột hoặc danh sách) — `LiveTvChannelViewHolder` (logo Coil3 + tên kênh + tên chương trình hiện tại + thanh tiến độ `PillProgressBarDrawable` + icon Favorite).
     - Cột 3 (Phải): **Lịch phát sóng EPG & Catchup** (`DpadVerticalRecyclerView`) — giờ phát, badge Live/Catchup, nút phát lại chương trình cũ (`CatchupUrlBuilder`).
   - Hỗ trợ phím nhanh (tìm kênh, lọc yêu thích, chuyển playlist, mở `LiveTvSettings`).
3. **`CalendarFragment` (Thay `CalendarScreen.kt`, `CalendarMonthView.kt`, `CalendarAgendaView.kt`, `CalendarDayPanel.kt`)**:
   - Thanh điều hướng tháng + nút chuyển chế độ Month / Agenda (`LinearLayout` / `DpadRowRecyclerView`).
   - Chế độ Month: **`DpadGridRecyclerView` với `spanCount = 7`** (42 ô ngày cực nhẹ — không vẽ 84 RenderNode thừa; `LEFT` tại `col == 0` mở Sidebar trực tiếp!).
   - Chế độ Agenda: `DpadVerticalRecyclerView` danh sách theo ngày.
   - Panel phải (`CalendarDayPanel`): `DpadVerticalRecyclerView` các tập/phim phát sóng trong ngày được chọn.

**Cổng kiểm chứng Phase 5**:
- Đo `gfxinfo` Stream Picker (24 addons) & Calendar trên Mi Box 4 / Sony BRAVIA: Stream Picker jank `< 15%`, Calendar `P50 < 12 ms` và `LEFT` ở cột `TH 2` mở Sidebar chuẩn.
- Live TV 522 kênh: `0 CursorWindow`, mở lần 2 tải ngay từ `LiveTvCacheManager`, phát kênh + catchup mượt.

---

### Phase 6: Video Player Screen, Native Subtitle Overlay & Các Side Panel `DpadRecyclerView`
**Mục tiêu**: Chuyển toàn bộ 41 file Compose trong `ui/screens/player/` sang Android View + `DpadRecyclerView` để luồng phát 4K/DV/HDR không bao giờ phải khởi chạy Compose runtime!

1. **`PlayerFragment` (Thay `PlayerScreen.kt`)**:
   - Gắn trực tiếp `exo_player_view.xml` / `NuvioMpvSurfaceView` + `PlayerLetterboxMaskView` + `StyledSubtitleOverlayView` vào `FrameLayout` gốc (không còn `AndroidView` bọc ngược!).
   - **Native `StyledSubtitleOverlayView`**: thay `StyledSubtitleOverlay`, `StyledSubtitle`, `StyledSubtitlePresenter`, `MpvSubtitleText` — vẽ text có viền (`Stroke` + `Fill` + `Shadow` + hộp nền + vị trí Top/Middle/Bottom + nâng `liftPx` khi mở HUD + RTL fix + font tùy chọn từ `SubtitleFontOptions`) trực tiếp bằng `Canvas`/`StaticLayout` siêu nhẹ, 0 GC mỗi cue.
   - **Transport HUD & Overlays (`PlayerOverlayView`)**:
     - Header (Title, Episode, Clock, Badges HDR/DV/Atmos/Codec) + Seekbar (`PlayerProgressBarView` với chapter ticks, preview time, scrub rate).
     - Hàng nút điều khiển dưới (Play/Pause, Restart, Prev/Next, Audio, Subtitles, Sources, Episodes, Chapters, Speed, Aspect/Display, Stats, Party) — giữ nguyên chính xác `contentDescription` (`"Pause"`, `"Sources"`, `"Subtitles"`) khớp `BaselineProfile`.
     - Các overlay độc lập: `LoadingOverlayView`, `PauseOverlayView`, `SkipIntroButtonView`, `ParentalGuideOverlayView`, `TorrentOverlayView`, `PlaybackStatsOverlayView` & `PlayerDebugStatsOverlayView`, `StreamInfoOverlayView`, `NextEpisodeEndPromptView`, `PostPlayOverlayView` & `PostPlayRecommendationOverlayView` (chứa `DpadRowRecyclerView` phim gợi ý).
   - **Side Panels & Picker Overlays (toàn bộ dùng `DpadRecyclerView` bên trong drawer trượt phải)**:
     - `StreamSourcesSidePanelView` (chips lọc addon `DpadRowRecyclerView` + danh sách stream `DpadVerticalRecyclerView`)
     - `EpisodesSidePanelView` (tabs mùa `DpadRowRecyclerView` + danh sách tập `DpadVerticalRecyclerView`)
     - `ChaptersSidePanelView` (`DpadVerticalRecyclerView`)
     - `AudioSelectionOverlayView` (`DpadVerticalRecyclerView` track + audio delay/passthrough/surround controls)
     - `SubtitleSelectionOverlayView` (tabs Embedded / Addons / Style / Sync / TTS + `DpadVerticalRecyclerView`)
     - `SubtitleStyleSidePanelView` (các rail thẻ xem trước `DpadRowRecyclerView` + màu/cỡ/viền/offset)
     - `SubtitleSyncSidePanelView` (AutoSync / AudioSync status + offset step controls)
     - `SubtitleTtsOverlayView` & `DisplayModeOverlayView` & `SubtitleTimingDialog`.

**Cổng kiểm chứng Phase 6**:
- Phát thử: ExoPlayer (HLS/MKV/DV/ASS libass), MPV fallback, Live TV, Torrent/TorrServer, Usenet.
- Kiểm tra toàn bộ phím tắt remote trong Player (OK, Left/Right tua, Up/Down mở panel, Back đóng panel/thoát), hiển thị phụ đề `StyledSubtitleOverlayView` không drop frame, `PostPlay` tự chuyển tập.

---

### Phase 7: Hệ thống Cài đặt (Declarative Settings Engine trên `DpadRecyclerView`)
**Mục tiêu**: Chuyển toàn bộ **76 file Compose** trong `ui/screens/settings/` bằng một **Data-Driven `SettingsDpadAdapter` Engine** tái sử dụng cao (tránh phình code!).

1. **Bộ Engine `ui/screens/settings/dpad/`**:
   - Sealed model `SettingsRowItem`: `Header`, `Toggle`, `ValuePicker`, `Slider`, `Action`, `Navigation`, `InfoCard`, `ColorSwatchRow`, `AppIconRow`, `ReorderableRow`, `BannerWarning`, `Divider`.
   - **`SettingsDpadAdapter`** (`ListAdapter<SettingsRowItem, DpadSettingsViewHolder>`) chỉ cần **10–12 Native ViewHolder** chuẩn TV, tự động áp `NuvioNativeThemeTokens`, focus highlight, description footer và `DpadRecyclerView` keyline alignment!
   - `TvChoiceListDialog`, `TvHexColorDialog`, `TvTextInputDialog` dùng chung cho mọi màn cài đặt.
2. **`SettingsFragment` (2-Pane Native TV Settings)**:
   - Cột trái: Category Rail (`DpadVerticalRecyclerView`, 14 danh mục: Account, Profiles, Watch Party, Appearance, Layout, Content Discovery, Playback, Integration, Extensions, Tracking, Advanced, About, Debug, Experience).
   - Cột phải: Content Pane (`DpadVerticalRecyclerView` dùng `SettingsDpadAdapter`, hỗ trợ chuyển tiếp sub-screen trong Integration & Extensions mà vẫn giữ tiêu đề + Back quay về Hub).
3. **Phủ trọn 14 nhóm cài đặt**:
   - **Playback** (Video, Audio, Surround Fork, Subtitle + `SubtitleAppearancePreviewView` + `SubtitleFontPicker`, AutoPlay, Buffer/Network, P2P, TTS, AudioSync/AutoSync, Player, Essential mode).
   - **Appearance & Layout** (`ThemeSettings` + `CustomThemeEditor` + `ThemeColorPicker`, `AppIconPicker`, `LayoutSettings` Home/Card/Detail + `StartupTabRow` + `LayoutPreviewView`).
   - **Integration & Extensions**: Debrid, Usenet (Settings/Sources/Stats/Diagnostics/FilterDialogs/ProviderTune/Notice), TMDB, MDBList (Account/LibraryLists dialogs), AnimeSkip, MediaServers (Plex/Silo/Server sign-in multi-step dialogs), **LiveTvSettings**, **TorrServerSettings**, **SearchSettings**, **FastUI Tweaks**.
   - **Account / Profiles / Tracking / Advanced / About / Debug / Experience**: `AccountSettings`, `ProfileSettings` (`AvatarPickerGrid` `DpadGridRecyclerView` + `ProfileBackgroundPicker` + copy settings dialogs), `TrackingSettings` (Trakt/Simkl), `NetworkSettings` (DNS), `AmbientModeSettings`, `UpdateChannelSettings`, `SentrySettingsDialog`, `About` / `SupportersContributors` / `LicensesAttributions`, `DebugSettings`, `ExperienceModeConfirmationDialog`.

**Cổng kiểm chứng Phase 7**:
- Duyệt hết 14 danh mục trong `SettingsFragment` trên TV: kiểm tra chuyển focus Rail ↔ Content, Back từ Content về Rail, đổi Theme/Font/PosterBorder cập nhật toàn bộ UI ngay lập tức không cần restart!

---

### Phase 8: Onboarding, Auth/QR, Profiles, Addons, Collections, Plugins & Watch Party
**Mục tiêu**: Hoàn tất nốt **~38 file Compose** của các màn phụ trợ & tiện ích.

1. **Onboarding & Profile Selection**:
   - `ExperienceModeSelectionFragment` (2 thẻ lớn Essential / Advanced — giữ đúng label khớp `BaselineProfile` `ONBOARDING_ESSENTIAL` / `ONBOARDING_ADVANCED`).
   - `LayoutSelectionFragment` (3 thẻ Modern / Classic / Grid + nút `Continue`).
   - `ProfileSelectionFragment` (`DpadRowRecyclerView` các avatar profile + đổi background theo profile đang focus + nút quản lý profile).
   - `EssentialAddonSetupFragment` (`DpadVerticalRecyclerView`).
2. **Account & Authentication**:
   - `AccountFragment`, `AuthSignInFragment` (form Email/Password TV), `AuthQrSignInFragment` (mã QR ZXing + countdown + nút `Continue without account`), `SyncCodeGenerateFragment`, `SyncCodeClaimFragment`.
3. **Addons, Catalog Order & Plugins**:
   - `AddonManagerFragment` (`DpadVerticalRecyclerView` danh sách addon + nút cài URL / NanoHTTPD QR code dialog + kéo sắp xếp).
   - `CatalogOrderFragment` (`DpadVerticalRecyclerView` chế độ reorder D-pad Up/Down).
   - `PluginFragment` (`full` flavor — `DpadVerticalRecyclerView` quản lý repo & JS plugins).
4. **Collections & Watch Party**:
   - `CollectionManagementFragment` (`DpadVerticalRecyclerView` quản lý bộ sưu tập).
   - `CollectionEditorFragment` (chỉnh tên, folder, cover + các picker Catalog/TMDB/Trakt/Genre/Emoji bằng `DpadRecyclerView`).
   - `PartyFragment` (`DpadVerticalRecyclerView` danh sách thành viên/phòng + nhập mã phòng + `PartySettingsContent`).

**Cổng kiểm chứng Phase 8**:
- Hoàn thành luồng First-Run Onboarding từ bản cài sạch (không cần đăng nhập → chọn Advanced → chọn Layout → chọn Profile → vào Home).
- Thử cài Addon qua QR/URL, sắp xếp CatalogOrder, tạo/sửa Collection, tạo/vào Watch Party.

---

### Phase 9: The Great Purge — Cắt bỏ Hoàn toàn Compose, Leanback, Haze & Markdown-M3
**Mục tiêu**: Đưa ứng dụng về trạng thái **100% thuần Android View + Fragment + `DpadRecyclerView`**.

1. Xóa `LegacyComposeBridgeFragment` và toàn bộ file Compose UI cũ còn sót lại (bao gồm `ui/leanback/` cũ, `FastUiConfig.kt`, `FastShellLocals.kt`, `ModernSidebarBlurPanel.kt`, `FastNativeSidebarScaffold.kt`, `app/src/debug/.../CustomThemePreviews.kt`, `compose_stability_config.conf`, `compose_stability_config_custom.conf`).
2. Gỡ sạch khỏi `build.gradle.kts`, `app/build.gradle.kts`, `app/fork-custom.gradle`, `gradle/libs.versions.toml`:
   - Plugin `kotlin.compose`, khối `composeCompiler { ... }`, `buildFeatures { compose = true }`.
   - Toàn bộ dependency Compose, TV Material, Material3, `material-icons-extended`, `navigation-compose`, `hilt-navigation-compose`, `coil-compose`, `androidx.leanback`, `dev.chrisbanes.haze`, `multiplatform-markdown-renderer-m3`.
3. Dọn dẹp `app/proguard-rules.pro` & `app/proguard-rules-custom.pro` (xóa rule Compose thừa, giữ chặt `@Keep` cho Gson/LiveTV/DiskCache và giữ rule `DpadRecyclerView`/Fragment).
4. Chạy **Zero-Compose Gate**:
   ```powershell
   Get-ChildItem -Path app/src/main,app/src/full,app/src/playstore,app/src/debug -Recurse -Filter *.kt |
     Select-String -Pattern "androidx\.compose\.|androidx\.leanback\.|dev\.chrisbanes\.haze|com\.mikepenz\.markdown"
   ```
   **Bắt buộc trả về 0 dòng!**

---

### Phase 10: Di chuyển Test Suite, Tái tạo BaselineProfile & Benchmark Thực tế trên TV Box
**Mục tiêu**: Xác minh chất lượng production-grade bằng tự động hóa + đo đạc phần cứng thực tế.

1. **Di chuyển 16 Unit Tests đang import Compose** (`app/src/test/`):
   - Chuyển sang test trực tiếp `NuvioNativeThemeTokens`, `DpadFocusRingStyle`, `DpadModernRowLayout`, `StyledSubtitlePlacement`, `MpvSubtitleText`, `TextDirectionUtils`, `DpadCoreOptimization` bằng JUnit4 + MockK (0 Compose).
2. **Di chuyển 20 Instrumented Tests đang import Compose** (`app/src/androidTest/`):
   - Viết lại bằng `dpadrecyclerview-testing` (`DpadRecyclerViewAssertions`, `DpadRecyclerViewActions`) + `FragmentScenario` + Espresso cho Home smoothness, Focus restoration, Collection scroll, Addon focus, Profile editor, Episode shuffle, Settings navigation.
3. **Biên dịch đa Flavor & Kiểm toán APK Release**:
   - `./gradlew.bat :app:assembleFullDebug --console=plain`
   - `./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain`
   - `./gradlew.bat :app:assembleFullRelease --console=plain` *(kiểm tra R8 shrink không lỗi, so sánh dung lượng APK & số lượng file DEX so với `tet1` `v1.9.17`)*.
4. **Tái tạo BaselineProfile** (`:baselineprofile`) trên nhánh mới để ART dexopt `speed-profile` tối ưu đúng các class `DpadRecyclerView` & Native `ViewHolder`.
5. **Benchmark Phần cứng Thực tế** (qua `box-adb` + `adb dumpsys gfxinfo framestats`, `meminfo`, `am start -W`, `screencap`):
   - **Xiaomi Mi Box 4 (`192.168.7.142`)** — Android 9, 32-bit, 1.94 GB RAM.
   - **Sony BRAVIA MT5891 (`192.168.7.139`)** — Android 9, 4×1.0 GHz, 1.90 GB RAM, 0 swap.
   - Xuất báo cáo đối chiếu trước/sau: `REPORT-dpad-ui-perf-comparison.md`.

---

## 6. Review Focus — 6 Lớp Lỗi Nguy hiểm Nhất Cần Khóa Bằng Test

1. **Mất focus hoặc nhảy focus về item 0 khi `popBackStack()` từ Details/Stream/Player về Home/Library**:
   - *Kỳ vọng*: `DpadStateRegistry` + `Fragment` view state khôi phục chính xác hàng dọc (`selectedPosition`) lẫn thẻ ngang (`childSelectedPosition`) và gọi `requestFocus()` sau layout pass đầu tiên mà không nháy focus sang Sidebar hay hàng 0.
2. **Nhiễm chéo `RecycledViewPool` giữa các `viewType` không tương thích**:
   - *Kỳ vọng*: `DpadPoolManager` cấp `viewType` ID duy nhất toàn cục (`R.id.vt_dpad_*` trong `ids_custom.xml`) cho Poster / ModernCard / Episode / Avatar / Stream / SettingsRow; không bao giờ `ClassCastException` khi chia sẻ pool.
3. **Đảo hướng RTL (Arabic / Hebrew) trên `DpadRecyclerView` & `DpadFloatingFocusRingView`**:
   - *Kỳ vọng*: Keyline neo bên phải trong RTL, phím `RIGHT` ở item 0 mở Sidebar bên phải, và mở rộng thẻ backdrop không tràn mép trái viewport.
4. **Lệch key/kiểu `Bundle` → `SavedStateHandle` khiến ViewModel nhận `null` hoặc crash**:
   - *Kỳ vọng*: Unit test hợp đồng (`NavDestinationBundleContractTest`) kiểm tra 100% key & kiểu cho cả 8 ViewModel dùng `SavedStateHandle` (nhất là các trường `Int`/`Boolean` bị đọc dưới dạng `String`).
5. **Kẹt focus ở cạnh lưới / danh sách (Sidebar unreachable hoặc Focus trap trong Dialog)**:
   - *Kỳ vọng*: Mọi màn root (`Home`, `Search`, `Discover`, `Library`, `Calendar` cột `TH 2`, `LiveTV` cột danh mục, `Settings` cột rail) nhấn `LEFT` ở mép start đều mở `NativeSidebarHostView`; khi `TvDialog` mở, D-pad tuyệt đối không lọt ra màn phía sau.
6. **Rò rỉ `ViewHolder` / Bitmap / Trailer Surface khi đổi Profile hoặc nhấn Back liên tục**:
   - *Kỳ vọng*: `onDestroyView()` luôn đặt `recyclerView.adapter = null` (trả ViewHolder về pool và hủy request Coil3), giải phóng `DpadExpandedTrailerHost`, và Stress test 5 vòng Home ↔ Details ↔ Stream giữ `TOTAL PSS` ổn định (`< +10%`, `Activities = 1`, `0` OOM).

---

## 7. Kế hoạch Kiểm chứng Tổng thể (Verification Plan)

### A. Tự động hóa (Automated Gates — chạy sau mỗi Phase)
```powershell
# 1. Build đa flavor (tuần tự để tránh tràn heap Kotlin daemon)
./gradlew.bat :app:assembleFullDebug --console=plain
./gradlew.bat :app:compilePlaystoreDebugKotlin --console=plain

# 2. Toàn bộ Unit Tests (JVM)
./gradlew.bat :app:testFullDebugUnitTest --console=plain

# 3. Instrumented TV Focus & DpadRecyclerView Tests (trên TV Box/Emulator)
./gradlew.bat :app:connectedFullDebugAndroidTest --console=plain

# 4. Zero-Compose & Zero-Leanback Gate (sau Phase 9)
Get-ChildItem -Path app/src/main,app/src/full,app/src/playstore,app/src/debug -Recurse -Filter *.kt |
  Select-String -Pattern "androidx\.compose\.|androidx\.leanback\.|dev\.chrisbanes\.haze|com\.mikepenz\.markdown"

# 5. Release R8 Verification (sau Phase 9)
./gradlew.bat :app:assembleFullRelease --console=plain
```

### B. Kiểm thử Thủ công & Đo Hiệu năng Phần cứng (Manual TV Hardware Gate)
- Thiết bị đích: **Mi Box 4 (`192.168.7.142`)** và **Sony BRAVIA MT5891 (`192.168.7.139`)** qua `box-adb`.
- Quy trình kiểm tra:
  1. `am start -W` Cold Start (5 lần) + Warm Start (3 lần).
  2. `dumpsys gfxinfo com.nuvio.tv.fast framestats` cho từng kịch bản: Home dọc/ngang (3 layout), Sidebar blur, Discover, Library, Calendar, Live TV 522 kênh, Details Movie/Series, Stream Picker 24 addons, Player HUD + Side Panels, Settings.
  3. `dumpsys meminfo com.nuvio.tv.fast` qua 5 chu kỳ stress test Home → Details → Stream → Player → Back.
  4. Xác minh pixel bằng `screencap` (Prism glint, Skia bloom, tiếng Việt, không cắt chữ Hero, không lệch RTL).
  5. Quét `logcat` xác nhận **`0` Fatal / `0` ANR / `0` OOM / `0` CursorWindow**.
