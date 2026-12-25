# PLAN: Kiểm Toán Toàn Bộ Menu Cài Đặt & Sửa Triệt Để Lỗi Hiển Thị + Focus

> **Mục tiêu**: Kiểm tra toàn bộ 14 danh mục Cài đặt trên cả 3 phong cách (`Classic`, `Zen`, `Horizon`), sửa triệt để toàn bộ lỗi tự nhảy focus / mất focus / đè giao diện / kẹt phím, đồng thời vẫn giữ độ mượt 60fps khi di chuyển D-pad.

---

## 1. Báo Cáo Kiểm Toán Toàn Bộ 14 Lỗi Thực Tế Trong Code Hiện Tại

Qua kiểm tra chi tiết từng file trong `app/src/main/java/com/nuvio/tv/ui/screens/settings/` và `nativeengine/`, nguyên nhân khiến **nhiều mục bị lỗi và tự focus sai vị trí** đến từ **14 lỗi cụ thể** sau:

### A. Nhóm Lỗi Tự Focus Sai Vị Trí / Cướp Focus / Mất Focus (8 lỗi nghiêm trọng)

| # | Mức độ | Vị trí code | Nguyên nhân gốc & Triệu chứng thực tế |
|---|---|---|---|
| **1** | **CRITICAL** | [FastSettingsRailViews.kt:60-76](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsRailViews.kt#L60-L76), [FastSettingsRowHolders.kt:808-827](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsRowHolders.kt#L808-L827), [FastSettingsChoiceDialog.kt:37-43](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsChoiceDialog.kt#L37-L43) | **`notifyDataSetChanged()` chạy ngay khi đang di chuyển / chọn mục**: Mỗi lần di chuyển trên Rail/TopBar (`selectedCategory` đổi), `FastSettingsRailAdapter.submit()` gọi `notifyDataSetChanged()` → phá trạng thái focus của Leanback `GridLayoutManager`, làm focus giật/nhảy sai mục. Tương tự khi chọn chip Theme/Style (`ChoiceChipAdapter`) hoặc tick item trong hộp thoại chọn nhiều mục (`FastSettingsChoiceAdapter`) làm focus văng mất. |
| **2** | **CRITICAL** | [FastSettingsBuilders.kt:319-325](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L319-L325), [FastSettingsBuilders.kt:412-418](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L412-L418) | **Tự động cướp focus khỏi Rail khi lướt ngang qua `Content Discovery` & `Integration`**: `LaunchedEffect(serverPage)` và `LaunchedEffect(selectedSection)` chạy ngay lần compose đầu (`serverPage == null` / `selectedSection == HUB`) và gọi thẳng `focusController.focusSavedOrFirst("cd_servers" / "int_debrid")` → chưa hề bấm Sang Phải nhưng focus tự bay vào bảng chi tiết (và ở `Content Discovery` còn nhảy vào dòng thứ 2 `cd_servers` thay vì dòng 1 `cd_addons`!). |
| **3** | **CRITICAL** | [FastSettingsRowHolders.kt:1022-1056](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsRowHolders.kt#L1022-L1056), [FastSettingsBuilders.kt:956-995](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L956-L995), [FastSettingsBuilders.kt:1203-1244](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L1203-L1244) | **Mất/nhảy focus mỗi khi bật/tắt 1 tùy chọn trong `Layout` & `Playback`**: `ComposeSlot` truyền `contentKey = arrayOf(..., uiState / playerSettings).contentHashCode()`. Cứ bật/tắt 1 công tắc hoặc chỉnh 1 tùy chọn → `contentKey` đổi → `ComposeSlotViewHolder.bind()` gọi lại **`composeView.setContent { ... }`** → hủy và tạo lại toàn bộ cây Compose con → **đánh bay focus đang đứng**! Ngoài ra, 1 `ComposeSlot` cao 600–1200px là 1 item đơn trong `VerticalGridView` nên Leanback không cuộn theo từng dòng con bên trong được (bị cắt phần dưới / cuộn giật cả mảng). |
| **4** | **CRITICAL** | [FastSettingsScreen.kt:550-555](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L550-L555) | **Mục `Tiện ích mở rộng (Extensions)` bị khóa `autoFocusEnabled = false`**: Khi bấm mở bất kỳ mục con nào (LiveTV, TorrServer, TTS, Surround, Tìm kiếm, DNS, Ambient Trailer, Tối ưu giao diện) hoặc bấm Back quay lại Hub, `ExtensionsSettingsContent` bỏ qua hoàn toàn lệnh chuyển focus → **mất focus hoặc nhảy sai vị trí**. |
| **5** | **CRITICAL** | [FastSettingsBuilders.kt:238-262](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L238-L262), [FastSettingsModels.kt:183-190](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsModels.kt#L183-L190) | **Mục `Giới thiệu (About)` focus vào Logo không focus được**: Item #0 là `ComposeSlot("about_brand_header")` chỉ chứa logo + chữ phiên bản (không focus được), nhưng `ComposeSlot.isFocusableRow` lại hardcode `true` → bấm Sang Phải vào About gọi `requestFocus()` vào logo và thất bại. |
| **6** | **HIGH** | [FastSettingsScreen.kt:190-217](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L190-L217), [FastSettingsScreen.kt:556-565](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L556-L565) | **Handoff Rail → Detail hay rơi vào tìm kiếm hình học (nhảy vào giữa bảng)**: (a) Khi bấm giữ Rail chưa hết debounce 180ms rồi bấm Phải, `focusDetail(selectedCategory)` truyền category cũ; (b) `controller.focusSavedOrFirst()` trả về `false` khi pane mới chưa attach → rơi vào `focusManager.moveFocus(Right)` nhảy vào dòng đối diện giữa bảng thay vì dòng đầu; (c) `DebugSettingsContent()` không nhận `FocusRequester`; (d) Quay về từ màn con (Addons/Plugins/Profiles/Collections/Watch Party) luôn bị đá về Rail thay vì nhớ vị trí Detail. |
| **7** | **HIGH** | [FastSettingsScreen.kt:175-188](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L175-L188), [FastSettingsScreen.kt:428-441](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L428-L441), [FastSettingsDetailGridView.kt:71-75](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsDetailGridView.kt#L71-L75) | **Bấm Trái / Lên / Back quay về Rail không ổn định**: (a) Trong `Content Discovery → Media Servers`, `usesNativeDetailGrid()` vẫn trả `true` nên phím Trái không quay về Rail; (b) Trong `Horizon`, bấm Lên từ màn Compose có thể nhảy về tab #0 thay vì tab đang chọn; (c) `FastSettingsDetailGridView.clearChildFocus` nuốt sự kiện mà không gán focus mới khi đang giữ phím dọc; (d) `BackHandler` + `KEYCODE_BACK ACTION_DOWN` chồng chéo; (e) Đóng Dialog gọi `focusSavedOrFirst()` ngay trong `onDismiss` trước khi Dialog window kịp tách → hay mất focus sau đóng dialog. |
| **8** | **HIGH** | [FastSettingsScreen.kt:219-258](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L219-L258) | **Đổi Phong cách giao diện (`Classic ↔ Zen ↔ Horizon`) làm mất focus & hỏng ViewHolder Rail/TopBar**: `railAdapter` được `remember` không có key `isHorizon` nên khi chuyển giữa Rail dọc và TopBar ngang bị dùng lẫn ViewHolder layout dọc/ngang; đồng thời `LaunchedEffect(isHorizon)` đá focus lên Rail/TopBar thay vì giữ focus ở mục chọn Style vừa bấm. |

### B. Nhóm Lỗi Hiển Thị / Đè Chữ / Thiếu Tính Năng (6 lỗi rõ ràng)

| # | Mức độ | Vị trí code | Nguyên nhân gốc & Triệu chứng thực tế |
|---|---|---|---|
| **9** | **CRITICAL** | [FastSettingsBuilders.kt:264-268](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L264-L268) vs [UpdateChannelSettings.kt:35-105](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/UpdateChannelSettings.kt#L35-L105) | **Mục `Giới thiệu (About)` bị ĐÈ CHỒNG 5–6 DÒNG CẬP NHẬT LÊN NHAU**: `UpdateChannelSettings()` phát ra 5–6 `SettingsActionRow`/`SettingsToggleRow` rời mà không có `Column` bọc ngoài. Khi đặt trực tiếp vào `ComposeSlot { UpdateChannelSettings(...) }`, root của `ComposeView` xếp đè toàn bộ 6 dòng cập nhật lên cùng 1 chỗ! |
| **10** | **HIGH** | [SettingsDesignSystem.kt:990-1085](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsDesignSystem.kt#L990-L1085), [FastSettingsChoiceDialog.kt:129-239](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsChoiceDialog.kt#L129-L239) | **Hộp thoại Chọn Font mất preview font & MultiChoice mất focus khi tick**: `SettingsSingleChoiceDialog` bỏ rơi thuộc tính `titleFontFamily` nên danh sách font hiện cùng 1 kiểu chữ; `FastSettingsNativeChoiceList` chỉ `post { requestFocus() }` 1 lần duy nhất nên đôi khi mở dialog không có dòng nào focus; và `SettingsMultiChoiceDialog` mất focus mỗi lần tick do `notifyDataSetChanged()`. |
| **11** | **MEDIUM-HIGH** | [FastSettingsBuilders.kt:692-725](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L692-L725) | **Mục `Giao diện (Appearance)` mất mô tả Style, card lồng card, thiếu báo lỗi Icon**: 3 kiểu `Classic / Zen / Horizon` bị thu thành chip chữ nhỏ (mất card mô tả); `AmbientModeSettingsCard()` bị bọc trong `SettingsGroupCard` lần 2 gây card lồng card lệch màu; mất preview 2 màu gradient của Custom Theme; thiếu hiển thị lỗi đổi App Icon. |
| **12** | **MEDIUM** | [SettingsDesignSystem.kt:930-935](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsDesignSystem.kt#L930-L935) | **Icon đầu dòng trong `SettingsActionRow` không đổi màu khi focus**: Line 931 hardcode `focused = false` nên icon luôn mờ dù hàng đang có focus; `SettingsToggleRow` mất padding dọc `xxs` so với `SettingsActionRow`. |
| **13** | **MEDIUM** | [FastSettingsScreen.kt:279-286](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsScreen.kt#L279-L286), [FastSettingsNativeDetailHost.kt:85-133](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsNativeDetailHost.kt#L85-L133) | **Mất chỉ báo cuộn (Scroll Indicators) & bỏ qua `showBuiltInHeader`**: Mất mũi tên chỉ báo còn nội dung phía trên/dưới ở Rail, TopBar và Detail; `FastSettingsScreen` bỏ qua tham số `showBuiltInHeader` (lệch lề trên khi ẩn header). |
| **14** | **MEDIUM** | [FastSettingsRowHolders.kt:1022-1056](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsRowHolders.kt#L1022-L1056), [FastSettingsBuilders.kt:430-465](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsBuilders.kt#L430-L465) | **`ComposeSlot` dùng chung `sharedSettingsPool` rò rỉ state & mất icon SVG gốc**: `ComposeView` bị recycle giữa `About`, `Appearance`, `Layout`, `Playback` giữ composition cũ; mục `Integration` mất logo SVG gốc của `TMDB` và `MDBList`, nhiều icon vẽ trùng nhau (3 gạch ngang). |

---

## 2. Bản Đồ Kiểm Tra Từng Danh Mục Trong 14 Mục Cài Đặt

| # | Danh mục | Hiện đang chạy bằng | Trạng thái & Lỗi cụ thể |
|---|---|---|---|
| 1 | **Tài khoản (Account)** | Compose (`FastAccountInlineHost`) | Lỗi #1 (Rail), #6 (handoff), #7 (Horizon UP / Back) |
| 2 | **Hồ sơ (Profiles)** | Native | Lỗi #1 (Rail), #6 (quay lại từ Manage Profiles bị đá về Rail) |
| 3 | **Xem chung (Watch Party)** | Native | Lỗi #1 (Rail), #6 (quay lại bị đá về Rail) |
| 4 | **Giao diện (Appearance)** | Native + `ComposeSlot` (`AmbientMode`) | Lỗi #1 (chip `notifyDataSetChanged`), #8 (đổi Style vỡ Rail/TopBar + mất focus), #10 (dialog Font mất preview font), #11 (card lồng card + mất mô tả Style) |
| 5 | **Bố cục (Layout)** | Native + 9 `ComposeSlot` | Lỗi #3 (bật/tắt 1 mục trong 9 section con là **mất/nhảy focus ngay** + không cuộn mượt theo dòng con!), #7 (đóng QR overlay mất focus) |
| 6 | **Khám phá nội dung (Content Discovery)** | Native + Compose (`MediaServers`) | Lỗi #2 (**tự cướp focus** vào dòng 2 `cd_servers` ngay khi lướt Rail!), #7 (trong Media Servers bấm Trái kẹt không về Rail) |
| 7 | **Phát lại (Playback)** | Native + 9 `ComposeSlot` | Lỗi #3 (bật/tắt 1 mục trong 9 section con là **mất/nhảy focus ngay** + không cuộn mượt theo dòng con!), #10 (dialog MultiChoice mất focus khi tick) |
| 8 | **Tích hợp (Integration)** | Native Hub + 5 màn Compose | Lỗi #2 (**tự cướp focus** vào `int_debrid` ngay khi lướt Rail!), #14 (mất icon SVG TMDB/MDBList) |
| 9 | **Tiện ích mở rộng (Extensions)** | Compose (`ExtensionsSettingsContent`) | Lỗi #4 (**`autoFocusEnabled = false`** → mở bất kỳ mục con nào hoặc Back về Hub đều **mất focus hoàn toàn**!), #12 |
| 10 | **Theo dõi (Tracking)** | Compose (`TrackingSettingsContent`) | Lỗi #1 (Rail), #6 (handoff), #10 (dialog), #12 |
| 11 | **Nâng cao (Advanced)** | Compose (`AdvancedSettingsContent`) | Lỗi #1 (Rail), #6 (handoff), #7 (Horizon UP), #12 |
| 12 | **Giới thiệu (About)** | Native + 2 `ComposeSlot` | Lỗi #5 (focus vào logo không focus được), **#9 (6 dòng `UpdateChannelSettings` đè chồng lên nhau!)** |
| 13 | **Gỡ lỗi (Debug — chỉ bản Debug)** | Compose (`DebugSettingsContent`) | Lỗi #6 (không nhận `initialFocusRequester` → nhảy hình học sai vị trí) |
| 14 | **Chế độ trải nghiệm (Essential Mode)** | Native + `EssentialPlayback` (Compose) | Lỗi #1 (Rail), #6 (handoff) |

---

## 3. Phân Tích Kiến Trúc & Lựa Chọn Hướng Sửa

> [!IMPORTANT]
> **Nguyên nhân cốt lõi của gần như toàn bộ 14 lỗi trên**: Mô hình lai 3 lớp **`Compose (SettingsScreen) → AndroidView (VerticalGridView) → ComposeView (ComposeSlot)`** buộc Android View Focus và Compose `FocusManager` phải tranh chấp nhau ở 8 ranh giới khác nhau, đồng thời `ComposeSlot` phải gọi lại `setContent {}` mỗi khi state đổi.

Có **2 phương án** giải quyết dứt điểm — cần bạn chọn trước khi sửa code:

### Phương Án 1 (KHUYẾN NGHỊ MẠNH) — Kiến Trúc 1 Cây Focus Thống Nhất 60fps (*Zero-Recomposition Unified Settings*)
Quay về **1 cây Focus duy nhất** (kế thừa 100% logic focus đã được kiểm chứng của `SettingsScreen.kt` + 14 màn con nguyên bản) **và loại bỏ tận gốc 5 nguyên nhân gây lag trước đây**:
1. **Gỡ bỏ hoàn toàn `AnimatedContent`** trong `SettingsScreen.kt` (chuyển tab tức thì `0ms`, không còn compose 2 màn hình cùng lúc + animation trượt 200ms) và bỏ độ trễ `SETTINGS_DETAIL_FOCUS_DELAY_MS = 120L` → chuyển focus vào Detail ngay trong frame kế tiếp (`0ms`).
2. **Nâng cấp 100% thành phần Settings lên Zero-Recomposition (`drawBehind` / `graphicsLayer`)**:
   - `SettingsRailButton`, `SettingsTopBarTab`, `SettingsChoiceChip`, `SettingsResetButton` chuyển sang vẽ nền/viền focus trực tiếp trong `drawBehind` (0 recompose khi di chuyển Lên/Xuống/Trái/Phải trên Rail, TopBar và Chip!).
   - Hoàn thiện `SettingsToggleRow` & `SettingsActionRow` (sửa màu icon khi focus, đồng nhất padding, đảm bảo chuẩn phím `DPAD_CENTER`/`ENTER`).
   - Trên `Horizon TopBar`, thay 5 `animateFloatAsState` song song bằng chuyển trạng thái tức thì mượt 60fps (`graphicsLayer`).
   - Giữ `SettingsVerticalScrollIndicators` / `SettingsHorizontalScrollIndicators` bản `derivedStateOf` + `graphicsLayer`.
3. **Sửa triệt để Hộp thoại chọn dài (`SettingsSingleChoiceDialog` & `SettingsMultiChoiceDialog`)**:
   - Dùng `FastSettingsNativeChoiceList` đã sửa sạch lỗi: thay `notifyDataSetChanged()` bằng payload in-place (`notifyItemChanged(pos, PAYLOAD_CHECK)`), hỗ trợ preview `titleFontFamily` cho dialog chọn Font chữ, và retry `requestFocus()` an toàn theo frame khi Dialog window sẵn sàng (hoặc dùng `LazyColumn` zero-recomposition cùng 1 cây Focus nếu cần chuyển focus mượt giữa danh sách và 2 nút `Xóa`/`Lưu` trong `MultiChoiceDialog`).
4. **Thêm `initialFocusRequester` cho `DebugSettingsContent`**, kiểm tra toàn bộ 14 mục (bao gồm `Extensions`, `About`, `Appearance`, `Layout`, `Playback`, `Integration`, `Content Discovery`, `Tracking`, `Advanced`, `Account`, `Profiles`, `Watch Party`, `Essential Mode`).
5. **Dọn dẹp `nativeengine/` dư thừa** (chỉ giữ lại phần thực sự dùng hoặc gỡ sạch code chết sau khi kiểm tra test).

- **Ưu điểm**:
  - **Focus chuẩn 100%** trên cả 14 danh mục, mọi mục con, mọi dialog, mọi `LazyRow` chip, nút Back, Sidebar, quay về từ màn ngoài, và chuyển đổi mượt cả 3 style `Classic / Zen / Horizon`.
  - **0 lỗi đè chữ / 0 mất tính năng** (`About`, `Appearance`, `Layout`, `Playback`, `Integration`, `Extensions` chuẩn 100% thiết kế).
  - **Mượt 60fps thực tế** vì triệt tiêu đúng các nguồn gây lag (không còn `AnimatedContent`, không còn recompose `Card` khi di chuyển focus, không còn delay 120ms, không còn recompose scroll indicator).
  - **Diff gọn, dễ bảo trì & merge upstream về sau**.

### Phương Án 2 — Giữ `FastSettingsScreen` Native Leanback & Viết Lại 100% Thuần Native (Xóa Sạch `ComposeSlot`)
- Viết lại toàn bộ 9 section của `Layout`, 9 section của `Playback`, `AmbientModeSettings`, `UpdateChannelSettings`, `About` thành native View thuần (bỏ 100% `ComposeSlot`, ~1,800–2,200 dòng code mới).
- Sửa `notifyDataSetChanged()` → payload update trên 3 adapter native; sửa toàn bộ 8 lỗi focus handoff giữa `AndroidView` và 6 màn Compose còn lại (`Account`, `Advanced`, `Extensions`, `Tracking`, `Debug`, `Integration` sub-screens, `MediaServers`); khôi phục card Style, icon SVG, scroll indicators.
- **Nhược điểm**: Rất lớn và phức tạp, vẫn còn 6 ranh giới `AndroidView ↔ Compose` dễ phát sinh lỗi focus mới, và khó đồng bộ khi upstream cập nhật menu Cài đặt.

> [!WARNING]
> **Rủi ro Diff Budget Gate**: Cả 2 phương án đều không chạm vào bất kỳ file hotspot giới hạn dòng nào trong `scripts/check-upstream-diff-budget.ps1` (`ModernHomeRows.kt: 0/0`, `ModernHomeRowsList.kt: 0/0`, `PlayerSettingsDataStore.kt <= 40`, 0 file upstream bị xóa, 0 `strings.xml` ngoài `vi` bị sửa).

---

## 4. Kế Hoạch Triển Khai Chi Tiết (Theo Phương Án 1 — Khuyến Nghị)

### Phase 1: Gỡ Điểm Nghẽn & Hợp Nhất 1 Cây Focus Trong `SettingsScreen.kt`
- **File**: [SettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScreen.kt), [DebugSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DebugSettingsScreen.kt)
- **Công việc**:
  1. Bỏ ủy quyền sớm sang `FastSettingsScreen` ở đầu `SettingsScreen.kt` (để 1 cây Focus thống nhất xử lý toàn bộ 14 mục).
  2. Gỡ bỏ `AnimatedContent` khi chuyển `selectedCategory` (render trực tiếp `SettingsDetailPane` → 0ms chuyển tab, không compose 2 màn song song).
  3. Giảm `SETTINGS_DETAIL_FOCUS_DELAY_MS` từ `120L` → `0L` và giữ nguyên retry theo frame `withFrameNanos` an toàn; thêm `SettingsCategory.DEBUG` vào `contentFocusRequesters` và nối `initialFocusRequester` vào `DebugSettingsContent`.
  4. Tối ưu `Horizon TopBar`: thay 5 `animateFloatAsState` (pill glide animation gây tốn CPU mỗi lần di chuyển tab) bằng highlight tức thì 60fps trên tab đang focus, đồng thời giữ `SettingsHorizontalScrollIndicators` & `SettingsVerticalScrollIndicators`.
  5. Giữ cơ chế `allowDetailAutofocus`, `railFocusCategory`, `focusRestorer`, `BackHandler` và debounce nhẹ (`140ms`) khi bấm giữ Lên/Xuống trên Rail để không tạo áp lực compose khi lướt nhanh qua các tab.

### Phase 2: Nâng Cấp Zero-Recomposition Cho Toàn Bộ Thành Phần Dùng Chung (`SettingsDesignSystem.kt` & `SettingsSectionComponents.kt`)
- **File**: [SettingsDesignSystem.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsDesignSystem.kt), [SettingsSectionComponents.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsSectionComponents.kt)
- **Công việc**:
  1. **Sửa `SettingsToggleRow` & `SettingsActionRow`**:
     - Đồng nhất padding dọc, sửa màu icon đầu dòng đổi mượt khi focus (dùng `drawWithContent` / tint phản hồi focus không recompose cả hàng), đảm bảo `DPAD_CENTER` / `ENTER` phản hồi 100% trên TV.
  2. **Nâng cấp `SettingsRailButton`, `SettingsTopBarTab`, `SettingsChoiceChip`, `SettingsResetButton`**:
     - Thay `androidx.tv.material3.Card` + `var isFocused by remember` bằng `Row/Box` vẽ nền + viền focus trong `drawBehind` (hỗ trợ đầy đủ 3 style `Classic` pill + focusRing, `Zen` thanh chỉ báo dọc + fill nhẹ, `Horizon` pill tab nền `Secondary`) → **0 recomposition khi di chuyển focus trên Rail, TopBar và Chip**!
     - Riêng `FocusMarqueeText` chỉ bật marquee cho tiêu đề khi cần, không làm recompose nguyên Card.

### Phase 3: Sửa Triệt Để Dialog Chọn Đơn & Chọn Nhiều (`SettingsSingleChoiceDialog` & `SettingsMultiChoiceDialog`)
- **File**: [SettingsDesignSystem.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsDesignSystem.kt), [FastSettingsChoiceDialog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsChoiceDialog.kt)
- **Công việc**:
  1. Sửa `SettingsSingleChoiceDialog` & `SettingsMultiChoiceDialog`:
     - Hỗ trợ đầy đủ `titleFontFamily` (preview đúng từng font trong `Appearance → Font chữ`).
     - Không bao giờ gọi `notifyDataSetChanged()` khi tick chọn trong `MultiChoiceDialog` (cập nhật in-place → không mất focus khỏi dòng đang tick).
     - Focus ổn định vào đúng mục đang chọn khi mở dialog (dùng `requestFocusAfterFrames` trong cùng cây Compose Focus để nút `Xóa` / `Lưu` bên dưới `MultiChoiceDialog` di chuyển Lên/Xuống 100% mượt, không bao giờ kẹt ranh giới `AndroidView ↔ Compose`).
     - Sau khi đóng dialog, focus quay lại đúng hàng gốc đã mở dialog.

### Phase 4: Dọn Dẹp Code Dư Thừa & Cập Nhật Unit Tests
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/settings/nativeengine/*`, [FastSettingsEnginePolicyTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/ui/screens/settings/nativeengine/FastSettingsEnginePolicyTest.kt)
- **Công việc**:
  1. Xóa các file `nativeengine/*` không còn dùng (đều là file fork mới thêm ở commit `007ae3147`, không phải file upstream → 0 vi phạm Diff Budget Gate).
  2. Cập nhật `FastSettingsEnginePolicyTest.kt` để khóa cứng các bất biến mới:
     - `SettingsScreen` không dùng `AnimatedContent`, có `Debug` trong `contentFocusRequesters`, `Extensions` truyền `autoFocusEnabled = allowDetailAutofocus`.
     - `SettingsRailButton`, `SettingsTopBarTab`, `SettingsToggleRow`, `SettingsActionRow`, `SettingsChoiceChip` dùng `drawBehind` zero-recomposition.
     - `SettingsSingleChoiceDialog` giữ `titleFontFamily`, `SettingsMultiChoiceDialog` không dùng `notifyDataSetChanged()`.

---

## 5. Kế Hoạch Kiểm Chứng (Verification Plan)

### A. Kiểm Tra Tự Động
1. `powershell -ExecutionPolicy Bypass -File .\scripts\check-upstream-diff-budget.ps1` → **PASSED**.
2. `.\gradlew.bat :app:testFullDebugUnitTest` (toàn bộ test Settings + Leanback) → **PASSED**.
3. `.\gradlew.bat :app:compilePlaystoreDebugKotlin` → **PASSED**.
4. `.\gradlew.bat :app:assembleFullDebug` → cài đè (`adb install -r`) lên MuMuPlayer (`127.0.0.1:16416`).

### B. Kiểm Tra Thực Tế Trên MuMuPlayer (Đủ 14 Mục × 3 Style `Classic / Zen / Horizon`)
1. **Lướt Rail / TopBar nhanh & chậm**: Di chuyển qua tất cả 14 mục (đặc biệt đi qua `Khám phá nội dung` và `Tích hợp`) → focus **TUYỆT ĐỐI KHÔNG tự nhảy** vào bảng bên phải.
2. **Vào & ra Detail Pane ở từng mục**:
   - Bấm Phải / OK (Classic/Zen) hoặc Xuống / OK (Horizon) → focus luôn rơi đúng **dòng đầu tiên** (không bao giờ rơi vào giữa bảng hoặc vào Logo ở `About`).
   - Bấm Trái (Classic/Zen), Lên ở dòng đầu (Horizon), hoặc Back → luôn quay về **đúng mục đang chọn** trên Rail/TopBar.
3. **Kiểm tra từng mục từng bị lỗi nặng**:
   - **About**: 6 dòng cập nhật xếp dọc rõ ràng không đè chữ; focus vào dòng đầu tiên (`Kênh cập nhật`), không focus vào logo.
   - **Appearance**: 3 card Style có đầy đủ tiêu đề + mô tả; đổi qua lại `Classic ↔ Zen ↔ Horizon` giữ nguyên focus trên đúng card Style; hộp thoại Font hiện đúng từng font preview; hộp thoại Ngôn ngữ (38 mục) cuộn mượt 60fps; Ambient Mode không bị card lồng card.
   - **Layout & Playback**: Mở từng section con, bật/tắt công tắc, chỉnh slider, chọn chip ngang → **focus đứng yên tại chỗ**, cuộn dọc mượt theo từng dòng con, đóng dialog / QR overlay focus quay về đúng nút vừa bấm.
   - **Content Discovery → Media Servers**: Mở/đóng Media Servers, bấm Trái/Back quay về mượt.
   - **Integration → 5 mục con**: Không tự cướp focus, có đủ icon TMDB/MDBList, bấm vào mục con và Back về đúng dòng cũ trên Hub.
   - **Extensions → 8 mục con**: Bấm vào bất kỳ mục con nào focus tự rơi đúng dòng đầu mục con; bấm Back về đúng mục cũ trên Hub.
   - **Account, Profiles, Watch Party, Tracking, Advanced, Debug**: Focus vào/ra chuẩn, hộp thoại MultiChoice tick nhiều mục không mất focus, xuống nút `Xóa`/`Lưu` mượt.
4. **Đo hiệu năng**: `adb shell dumpsys gfxinfo com.nuvio.tv.debug` sau khi lướt toàn bộ menu Cài đặt kiểm tra khung hình jank thấp và thời gian frame `<= 16ms`.
