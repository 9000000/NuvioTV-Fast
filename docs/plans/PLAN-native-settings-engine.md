# PLAN: Cấp 3 — Viết Lại Engine Cài Đặt Bằng Native Leanback `VerticalGridView` (60fps)

> [!IMPORTANT]
> **Nguyên tắc kiến trúc (Zero-Duplication & Diff-Budget-Safe)**:
> - **Giữ nguyên 100% logic nghiệp vụ**: dùng lại toàn bộ `ViewModel`, `DataStore`, `Repository`, `StateFlow`, các Dialog phức tạp (`CustomThemeEditor`, `SubtitleAppearanceEditor`, `QrCodeOverlay`, `PlaybackSettingsDialogs`, `TrackingProviderDialogs`…) — chỉ thay thế **tầng hiển thị danh sách & điều hướng D-pad** từ Compose `LazyColumn` + `tv.material3.Card` sang **1 engine native Leanback `VerticalGridView` duy nhất**.
> - **Không xóa bất kỳ file upstream nào** trong `app/src/` (giữ Diff Budget Gate `PASSED`). Toàn bộ engine mới đặt trong package fork-only `com.nuvio.tv.ui.screens.settings.nativeengine`, gắn vào `SettingsScreen.kt` qua 1 hook tối giản (tương tự mô hình `FastModernHomeRowsList` trên màn Home).
> - **Chia 4 Milestone độc lập**: sau mỗi Milestone app đều build sạch, chạy ổn định và kiểm chứng được ngay trên Mi Box 4 & MuMuPlayer.

---

## 1. Mục tiêu (Goals)

1. **Đạt 60fps cứng khi di chuyển Lên/Xuống/Trái/Phải trong toàn bộ menu Cài đặt** (kể cả trên Mi Box 4 2GB RAM ARMv7 và các màn rất nặng như `Playback`, `Layout`, `Debrid` 77 KB, `LiveTV` 52 KB, `Network` 48 KB, `Tracking` 48 KB).
2. **0 Compose recomposition khi di chuyển focus D-pad**: trạng thái focus vẽ trực tiếp bằng Drawable/View native, bỏ hoàn toàn `tv.material3.Card` + `mutableStateOf(isFocused)` trên từng dòng.
3. **Chuyển mục (Category) trên Rail tức thì (< 2 ms)**: bỏ `AnimatedContent` chạy song song 2 màn hình + bỏ vòng lặp retry `FocusRequester` 140/120/200 ms; dùng 1 `VerticalGridView` bền vững bên phải kết hợp `DiffUtil` + 1 `RecycledViewPool` dùng chung.
4. **Phẳng hóa 100% các mục gập/mở (`SettingsCollapsibleSection`)**: mỗi dòng con bên trong là 1 item riêng được tái chế độc lập thay vì nhét cả khối 15–20 dòng vào 1 `Column` duy nhất.
5. **Giữ trọn vẹn trải nghiệm & giao diện**: hỗ trợ đủ 3 phong cách (`CLASSIC`, `ZEN`, `HORIZON`), RTL, nhớ vị trí focus theo từng mục, điều khiển Slider bằng Trái/Phải mượt mà, và tuân thủ **Diff Budget Gate `PASSED`**.

---

## 2. Kiến trúc Tổng thể Engine Cài đặt Native

```mermaid
flowchart LR
    subgraph ComposeShell["FastSettingsScreen (1 AndroidView + Compose Dialog Overlays)"]
        VM["ViewModels / StateFlows hien co\n(Layout, Playback, Theme, Debrid, ...)"]
        Mappers["Pure Spec Builders\nList<FastSettingsRowItem>"]
        Dialogs["Compose Dialogs & QR Overlays hien co\n(ColorPicker, SubtitleEditor, QR, Confirm)"]
    end

    subgraph NativeEngine["Native Leanback 2-Pane Host (Zero Compose Recomposition on D-pad)"]
        Rail["FastSettingsRailView\n(VerticalGridView cho Classic/Zen\nhoac HorizontalGridView cho Horizon)"]
        Detail["FastSettingsDetailGridView\n(1 VerticalGridView duy nhat\n+ symmetric UP/DOWN speedFactor\n+ clearChildFocus hold guard)"]
        Pool["Shared Settings RecycledViewPool\n(8 Native ViewTypes + 1 ComposeSlot)"]
    end

    VM --> Mappers
    Mappers -->|"submitItems (DiffUtil)"| Detail
    Rail -->|"DPAD_RIGHT / ENTER (native)"| Detail
    Detail -->|"DPAD_LEFT / BACK (native)"| Rail
    Detail -.->|"Recycle ViewHolders"| Pool
    Detail -->|"onClick -> open dialog state"| Dialogs
    Dialogs -->|"onDismiss -> focusSavedKey()"| Detail
```

### Bảng 8 Native ViewType + 1 Escape-Hatch Slot

| ViewType | Model (`FastSettingsRowItem`) | Thành phần Native View | Hành vi D-pad & Ghi chú |
|---|---|---|---|
| `VIEW_TYPE_SECTION_HEADER` (`300`) | `SectionHeader(id, title, description)` | `LinearLayout` + 2 `TextView` | Không nhận focus (`isFocusable = false`) |
| `VIEW_TYPE_COLLAPSIBLE_HEADER` (`301`) | `CollapsibleHeader(id, title, subtitle, value, icon, expanded, onToggle)` | `LinearLayout` + Icon + 2 `TextView` + Value + Chevron | Bấm OK bung/thu các dòng con phẳng ngay bên dưới qua `DiffUtil` |
| `VIEW_TYPE_TOGGLE` (`302`) | `Toggle(id, title, subtitle, checked, enabled, indentLevel, onToggle)` | `LinearLayout` + 2 `TextView` + custom `SettingsNativeTogglePillView` | Vẽ pill gạt bằng Canvas/Drawable native, 0 allocation |
| `VIEW_TYPE_ACTION` (`303`) | `Action(id, title, subtitle, value, valueColor, leadingIcon, trailingKind, enabled, indentLevel, onClick)` | `LinearLayout` + Icon + 2 `TextView` + Value + Trailing Icon | Hỗ trợ cả vector icon lẫn raw SVG bitmap cache |
| `VIEW_TYPE_SLIDER` (`304`) | `Slider(id, title, subtitle, valueText, progress, enabled, indentLevel, onDecrease, onIncrease)` | `LinearLayout` + Header + custom `SettingsNativeSliderBarView` + `−`/`+` | Chặn `DPAD_LEFT`/`DPAD_RIGHT` trực tiếp trong `onKeyDown` (không làm văng focus sang Rail!) |
| `VIEW_TYPE_CHOICE_STRIP` (`305`) | `ChoiceStrip(id, title, subtitle, chips, selectedId, enabled, indentLevel, onSelect)` | `LinearLayout` + `HorizontalGridView` nhỏ các pill chọn nhanh | Dùng cho chọn Style (`Classic`/`Zen`/`Horizon`), Home Layout, Theme preset |
| `VIEW_TYPE_NOTE` (`306`) | `Note(id, text, tone, indentLevel)` | `TextView` (`Info` / `Warning` / `Danger`) | Không nhận focus |
| `VIEW_TYPE_BUTTON` (`307`) | `ButtonRow(id, text, style, enabled, onClick)` | Native pill `FrameLayout` + Icon + `TextView` | Dùng cho Reset, Xóa cache, Đăng xuất |
| `VIEW_TYPE_COMPOSE_SLOT` (`308`) | `ComposeSlot(id, content)` | Single-slot `ComposeView` (`DisposeOnViewTreeLifecycleDestroyed`) | **Chỉ dùng tạm** cho các màn chưa migrate ở M1 hoặc widget đồ họa đặc thù (`DiagnosticsCard`, `UsenetStatsCard`, `MemberBrandWordmark`) |

---

## 3. Phân tích Rủi ro & Biện pháp Phòng ngừa

> [!WARNING]
> **Các cạm bẫy cần tránh (rút kinh nghiệm trực tiếp từ tối ưu màn Home)**:
> 1. **Không thêm `extraLayoutSpace` thừa hay pre-warm nặng** làm phình số View/RAM trên Mi Box 4 — 8 loại ViewHolder cài đặt chỉ gồm `TextView` + `ImageView` + Drawable cực nhẹ (< 0.3 ms/create), chỉ cần `RecycledViewPool` tiêu chuẩn (`max 24` cho Toggle/Action) + `setItemViewCacheSize(4)`.
> 2. **Áp dụng sẵn 3 bản vá chống đơ phím giữ đã kiểm chứng trên MuMuPlayer**:
>    - `setSmoothScrollSpeedFactor(2.8f)` bước đơn / `1.75f` giữ phím cho cả `FastSettingsDetailGridView` và `FastSettingsRailGridView` để tốc độ bấm **LÊN == XUỐNG**.
>    - Khóa focus bằng `!isFocused` + `clearChildFocus` guard khi giữ phím dọc để không bao giờ tuột focus khi cuộn nhanh.
>    - Chặn spam callback về Compose trong lúc đang giữ phím trên Rail (debounce đổi category `180 ms` khi `repeatCount > 0`, đổi ngay `0 ms` khi bấm đơn hoặc nhấn OK/Phải).
> 3. **Bảo toàn tuyệt đối Focus khi đóng/mở Compose Dialog**: khi mở Dialog (`PlaybackSettingsDialogs`, `SettingsSingleChoiceDialog`, `QrCodeOverlay`…), lưu `lastFocusedItemId` trong `FastSettingsDetailGridView`; khi Dialog đóng (`onDismiss`), gọi `detailGrid.focusItemById(lastFocusedItemId)` sau 1 frame (`postOnAnimation`).
> 4. **An toàn Diff Budget Gate**: giữ nguyên toàn bộ các file upstream gốc (`SettingsScreen.kt` chỉ thêm 1 nhánh chuyển hướng ~5–10 dòng sang `FastSettingsScreen`), `0` file upstream bị xóa, chỉ chỉnh `values-vi/strings.xml` nếu cần chuỗi mới.

---

## 4. Kế hoạch Triển khai Theo Giai đoạn (4 Milestones)

### Milestone 1: Nền tảng Engine Native + Rail / TopBar + Các Màn Nhẹ + Bridge Tương Thích
Mục tiêu: Toàn bộ vỏ Cài đặt & thanh Rail chạy native 60fps ngay lập tức; các màn nhẹ chạy 100% native, các màn nặng tạm nhúng qua slot an toàn để app luôn hoạt động đầy đủ 100%.

| ID | Tập tin mới / sửa | Nội dung công việc |
|---|---|---|
| `M1.1` | `nativeengine/FastSettingsModels.kt` | Định nghĩa `FastSettingsRowItem` (8 native types + `ComposeSlot`), `FastSettingsStyle`, `FastSettingsIconSpec`, helper phẳng hóa `CollapsibleSection` và tính chỉ số focus kế tiếp. |
| `M1.2` | `nativeengine/FastSettingsThemeStyle.kt` & `LeanbackPoolManager.kt` | Ánh xạ màu, bo góc, font, focus border/fill cho đủ 3 style (`CLASSIC`, `ZEN`, `HORIZON`); thêm `VIEW_TYPE_SETTINGS_*` (`300..308`) & `createSettingsPool()` vào [LeanbackPoolManager.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/leanback/pool/LeanbackPoolManager.kt). |
| `M1.3` | `nativeengine/FastSettingsViews.kt` & `FastSettingsRowHolders.kt` | Xây dựng các View native thuần (`SettingsNativeTogglePillView`, `SettingsNativeSliderBarView`, focus background/border Drawable không allocate khi đổi focus) và 9 `ViewHolder` tái chế. |
| `M1.4` | `nativeengine/FastSettingsDetailAdapter.kt` & `FastSettingsDetailGridView.kt` | Adapter `DiffUtil` (ổn định theo `id`, payload cập nhật giá trị/toggle/slider tại chỗ không nháy focus!) + `VerticalGridView` chuyên dụng có: `focusItemById`, nhớ vị trí theo category, `DPAD_LEFT`/`BACK` trả focus về Rail, tốc độ Lên == Xuống. |
| `M1.5` | `nativeengine/FastSettingsRailAdapter.kt` & `FastSettingsRailView.kt` | Thanh Rail dọc native (`CLASSIC`/`ZEN`) & thanh TopBar ngang native (`HORIZON`) dùng `VerticalGridView`/`HorizontalGridView`, debounce `180 ms` khi giữ phím, tự động mở Sidebar khi bấm Trái từ Rail. |
| `M1.6` | `nativeengine/FastSettingsScreen.kt` & hook tại `SettingsScreen.kt` | Ghép 2-pane native host + chuyển ngay 6 màn nhẹ sang 100% native spec: **Content Discovery Hub**, **Integration Hub**, **About**, **Profiles**, **Watch Party**, **Essential Mode**; các màn nặng tạm chạy qua bridge trong lúc chờ M2/M3. |

### Milestone 2: Migrate 4 Màn Cài Đặt Nặng & Dùng Nhiều Nhất (100% Native Rows)
Mục tiêu: Xóa sạch lag trên 4 màn người dùng thao tác nhiều nhất hàng ngày.

| ID | Màn hình đích | Chi tiết chuyển đổi |
|---|---|---|
| `M2.1` | `nativeengine/builders/FastPlaybackSettingsBuilder.kt` | Chuyển toàn bộ **10 section của Playback** (Player, Stream Selection, Up Next, Skip Segments, Player Interface, Audio, Subtitles, Video, Buffer/Network, P2P) sang danh sách phẳng `List<FastSettingsRowItem>`. Giữ nguyên 100% `PlaybackSettingsViewModel` và `PlaybackSettingsDialogs`. |
| `M2.2` | `nativeengine/builders/FastLayoutSettingsBuilder.kt` | Chuyển toàn bộ **10 section của Layout** (Home Layout, Home Content, Sidebar, Continue Watching, Focused Poster, Poster Card, Card Depth, Custom Posters, Detail Page, Streams) sang native rows phẳng. Giữ nguyên `LayoutSettingsViewModel` và 2 `QrCodeOverlay`. |
| `M2.3` | `nativeengine/builders/FastAppearanceSettingsBuilder.kt` | Chuyển **Appearance / Theme** (UI Style `ChoiceStrip`, Theme selector, Font, Language, App Icon, Custom Theme trigger) sang native rows; giữ nguyên các dialog `CustomThemeEditor`, `ThemeColorPicker`, `AppIconPicker`. |
| `M2.4` | `nativeengine/builders/FastAdvancedSettingsBuilder.kt` | Chuyển **Advanced / Network / DNS / FastUI Tweaks / Ambient Mode / Search / Poster Updates** sang native rows phẳng (tái sử dụng `AdvancedSettingsViewModel`, `FastUiTweaksViewModel`, `AmbientModeSettingsViewModel`, `SearchSettingsViewModel`). |

### Milestone 3: Migrate Cụm Services, Extensions & Hệ thống Còn Lại
Mục tiêu: Đưa 100% các danh mục còn lại lên cùng 1 engine native.

| ID | Màn hình đích | Chi tiết chuyển đổi |
|---|---|---|
| `M3.1` | `nativeengine/builders/FastIntegrationBuilders.kt` | Chuyển **Debrid** (77 KB), **Usenet** (giữ `UsenetStatsCard`/`UsenetDiagnosticsCard` qua `ComposeSlot` nếu cần), **TMDB**, **MDBList**, **Anime-Skip**, **TorrServer**, **Media Servers**. |
| `M3.2` | `nativeengine/builders/FastServicesBuilders.kt` | Chuyển **Live TV Settings** (52 KB), **Tracking** (Trakt/Simkl/MDBList — 48 KB), **Extensions Hub** (31 KB), **Account** và **Debug Settings**. |

### Milestone 4: Native Picker Dialog + Kiểm Thử Toàn Diện & Đo Đạc Thực Tế

| ID | Hạng mục | Tiêu chí nghiệm thu |
|---|---|---|
| `M4.1` | Native Option Picker Dialog (`FastSettingsChoiceDialog.kt`) | Nâng cấp `SettingsSingleChoiceDialog` sang dùng `VerticalGridView` native bên trong `NuvioDialog` để danh sách dài (38 ngôn ngữ, font phụ đề, danh sách âm thanh/addon) cuộn 60fps không khựng. |
| `M4.2` | Unit Tests (`FastSettingsEnginePolicyTest.kt`) | Kiểm thử: phẳng hóa collapsible section, DiffUtil payload in-place update (toggle/slider không rebind toàn bộ), slider step clamping + RTL key mapping, lưu/khôi phục focus theo category, debounce giữ phím trên Rail. |
| `M4.3` | Build & Diff Budget Gate | `scripts/check-upstream-diff-budget.ps1` → **`PASSED`**; chạy tuần tự `:app:testFullDebugUnitTest` → `:app:compilePlaystoreDebugKotlin` → `:app:assembleFullRelease`. |
| `M4.4` | Kiểm chứng thực tế trên thiết bị | Đo `dumpsys gfxinfo` & `meminfo` Trước vs Sau trên **Mi Box 4 (`192.168.7.142`)** và **MuMuPlayer (`127.0.0.1:16416`)**: xác nhận 0 đơ/lag khi giữ phím dọc trên Rail & bên trong `Playback`/`Layout`/`Debrid`, focus không bao giờ bị văng, và 3 style `CLASSIC`/`ZEN`/`HORIZON` hiển thị đúng. |

---

## 5. Phân bổ Công việc (Surgical Task Distribution)

| Giai đoạn | Task IDs | Phụ trách | Phạm vi chính |
|---|---|---|---|
| **Milestone 1** | `M1.1` – `M1.6` | Leanback Engine Architect | `nativeengine/*`, `LeanbackPoolManager.kt`, hook `SettingsScreen.kt` |
| **Milestone 2** | `M2.1` – `M2.4` | Settings Migration Specialist (Core) | `FastPlayback*`, `FastLayout*`, `FastAppearance*`, `FastAdvanced*` |
| **Milestone 3** | `M3.1` – `M3.2` | Settings Migration Specialist (Services) | `FastIntegration*`, `FastServices*` (Debrid, LiveTV, Tracking, Extensions, Account) |
| **Milestone 4** | `M4.1` – `M4.4` | QA & Performance Profiler | `FastSettingsChoiceDialog`, Unit Tests, Release APK, Mi Box 4 / MuMuPlayer `gfxinfo` |

---

## 6. Xác nhận Tuân thủ (Plan Validation & Sign-off)

- [x] **Strict `/plan` (No Code)**: chưa sửa bất kỳ file mã nguồn nào.
- [x] **Tương thích ngược & Diff Budget Gate**: toàn bộ engine đặt trong package fork-only `nativeengine/`, không xóa file upstream, `SettingsScreen.kt` chỉ thêm 1 hook chuyển hướng gọn.
- [x] **Áp dụng bài học thực tế từ Mi Box 4 & MuMuPlayer**: kế thừa nguyên vẹn bộ bảo vệ focus khi giữ phím (`!isFocused` + `clearChildFocus`), tốc độ Lên == Xuống (`setSmoothScrollSpeedFactor`), và không dùng `extraLayoutSpace` thừa.
- [x] **Lộ trình cuốn chiếu an toàn**: mỗi Milestone đều chạy hoàn chỉnh, test được ngay trên thiết bị trước khi bước sang Milestone tiếp theo.
