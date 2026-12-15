# PLAN — Tạo tài liệu `SETTINGS_GUIDE.md` chi tiết toàn bộ cài đặt & đường dẫn cài đặt cho Bot hỗ trợ người dùng

- **Ngày lập kế hoạch:** `2026-12-15`
- **File mục tiêu sẽ tạo khi thực thi:** [SETTINGS_GUIDE.md](file:///f:/MyGithub/NuvioTV-Fast/SETTINGS_GUIDE.md)
- **Phạm vi `/plan`:** Chỉ lập kế hoạch chiến lược; **chưa tạo/sửa `SETTINGS_GUIDE.md` hay code nguồn**.

> [!IMPORTANT]
> **Yêu cầu đã chốt với người dùng:**
> 1. **Mục đích sử dụng:** Dùng làm nguồn tri thức (RAG / System Prompt / Knowledge Base) cho **Bot hỗ trợ người dùng cuối (QA / CSKH)** trên ứng dụng Android TV NuvioTV-Fast.
> 2. **Ngôn ngữ:** **Tiếng Việt là chính**, kèm tên mục **Tiếng Anh trong ngoặc** (khớp chính xác string của app trong `values-vi/*.xml` và `values/*.xml`).
> 3. **Phạm vi:** **Toàn bộ tất cả, càng chi tiết càng tốt** — bao gồm luồng Onboarding lần đầu mở app, Sidebar điều hướng, toàn bộ 5 nhóm / 14 mục trong Settings Rail (cả 2 chế độ `Essential` và `Advanced`, cả `Modern` và `Horizon`), toàn bộ hub con (Content Discovery, Integration, Extensions của fork), các màn hình ngoài Settings Rail (Add-ons, Plugins, Catalog Order, Collections, Live TV Settings), và menu cài đặt nhanh ngay trong Trình phát (Player).
> 4. **Vị trí file kết quả:** [SETTINGS_GUIDE.md](file:///f:/MyGithub/NuvioTV-Fast/SETTINGS_GUIDE.md) tại thư mục gốc repo.

> [!WARNING]
> **Rủi ro lớn nhất khi viết tài liệu cho Bot CSKH là "ảo giác tên mục" hoặc sai giá trị mặc định:**
> Tuyệt đối **không tự bịa** tên hiển thị tiếng Việt/tiếng Anh, danh sách lựa chọn, phạm vi số, hay giá trị mặc định. Mọi mục cài đặt trong `SETTINGS_GUIDE.md` phải được đối chiếu trực tiếp từ mã nguồn màn hình (`*Settings*.kt`), lớp lưu trữ mặc định (`*DataStore.kt`, `*Settings.kt`), và cặp file ngôn ngữ `app/src/main/res/values-vi/*.xml` ↔ `app/src/main/res/values/*.xml`.

---

## 1. Mục tiêu (Goals)

1. Tạo 1 file Markdown chuẩn hóa cao ([SETTINGS_GUIDE.md](file:///f:/MyGithub/NuvioTV-Fast/SETTINGS_GUIDE.md)) giúp Bot trả lời chính xác câu hỏi *"Cài đặt X nằm ở đâu?"*, *"Làm sao bật/tắt tính năng Y?"*, *"Tại sao tôi không thấy mục Z?"*, và *"Nên chọn giá trị nào cho TV/mạng của tôi?"*.
2. Cung cấp **đường dẫn điều hướng từng bước theo thao tác trên TV** (Breadcrumb dạng `Màn hình / Sidebar → Nhóm → Mục → Mục con → Tùy chọn`) cho cả hai giao diện:
   - **Cài đặt Modern (`Modern`):** Thanh danh mục dọc bên trái (*Settings Rail*).
   - **Cài đặt Horizon (`Horizon`):** Thanh tab ngang phía trên.
3. Ghi rõ **Ma trận điều kiện hiển thị (Visibility Matrix)** cho từng màn hình/tùy chọn:
   - Chế độ trải nghiệm: **Cơ bản (`Essential`)** vs **Nâng cao (`Advanced`)** (xem [docs/essential-mode.md](file:///f:/MyGithub/NuvioTV-Fast/docs/essential-mode.md) và [SettingsCatalog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsCatalog.kt)).
   - Hồ sơ: **Profile chính (`isPrimaryProfile`)** vs **Profile phụ**.
   - Phiên bản build: **`full` flavor** vs **`playstore` flavor** (`AppFeaturePolicy`), **`Debug` build** vs **`Release` build**.
   - Trình phát đang chọn: **ExoPlayer (Media3)** vs **libmpv** vs **Trình phát ngoài (External)**, và phiên bản Android TV (`Android < 12` vs `12+`).
4. Bao phủ đầy đủ cả **tính năng đặc thù của bản fork `NuvioTV-Fast`** nằm trong tab **Tiện ích mở rộng (`Extensions`)** ([ExtensionsSettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/fork/ExtensionsSettingsContent.kt)) và các route mở rộng ([CustomNavGraph.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt)).

---

## 2. Chuỗi phụ thuộc triển khai (Dependency Chain)

```mermaid
flowchart LR
    P1["Phase 1: Bản đồ điều hướng gốc\n& Ma trận điều kiện hiển thị"] --> P2["Phase 2: Trích xuất chi tiết\nSettings Rail (4 Batch song song)"]
    P1 --> P3["Phase 3: Trích xuất đường dẫn\nngoài Settings Rail & trong Player"]
    P2 --> P4["Phase 4: Thiết kế cấu trúc Bot-ready\n& Biên soạn SETTINGS_GUIDE.md"]
    P3 --> P4
    P4 --> P5["Phase 5: Kiểm chứng chéo\n(100% Coverage & String Match)"]
```

---

## 3. Phân rã chi tiết theo Phase

### Phase 1 — Bản đồ điều hướng gốc, Onboarding & Ma trận hiển thị
**Mục tiêu:** Chốt toàn bộ "cửa vào" các cài đặt trước khi đi vào từng mục con.

1. **Luồng cài đặt lần đầu (First-Launch Onboarding):**
   - Đối chiếu [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) và [NuvioNavHost.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/NuvioNavHost.kt):
     - Đăng nhập tài khoản Nuvio (`AuthQrSignIn` / `AuthSignIn`)
     - Chọn Profile (`ProfileSelection`)
     - Chọn chế độ trải nghiệm (`ExperienceModeSelection`: `Essential` vs `Advanced`)
     - Chọn bố cục Home (`LayoutSelection`: `Modern` vs `Classic` / `Grid`, bỏ qua nếu chọn `Essential`)
2. **Thanh điều hướng Sidebar & phím tắt mở Cài đặt:**
   - Đối chiếu [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt) (`drawerItems`), [SidebarNavigation.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/components/SidebarNavigation.kt), và [Screen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/Screen.kt):
     - Liệt kê các mục gốc trên Sidebar (`Home`, `Search`, `Discover`, `Library`, `Calendar`, `LiveTv`, `AddonManager`, `Settings`, `ProfileSelection`, v.v.) và điều kiện ẩn/hiện từng mục.
3. **Cấu trúc 5 nhóm của Settings Rail:**
   - Đối chiếu [SettingsCatalog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsCatalog.kt) và [SettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScreen.kt):
     - **Nhóm `YOU`:** `ACCOUNT`, `PROFILES`, `WATCH_PARTY`
     - **Nhóm `LOOK`:** `APPEARANCE`, `LAYOUT`
     - **Nhóm `WATCH`:** `CONTENT_DISCOVERY`, `PLAYBACK`
     - **Nhóm `SERVICES`:** `INTEGRATION`, `EXTENSIONS` (Fork), `TRACKING`
     - **Nhóm `SYSTEM`:** `ADVANCED`, `ABOUT`, `DEBUG` (`EXPERIENCE` bị ẩn khỏi rail chính và đặt bên trong `ADVANCED` / Essential Advanced)
4. **Quy tắc kiểm tra cờ tính năng build & chuỗi tiếng Việt:**
   - Đối chiếu [AppFeaturePolicy](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScreen.kt#L100) và toàn bộ 15 file trong `app/src/main/res/values-vi/` (`strings.xml`, `strings_custom_ui.xml`, `strings_dns.xml`, `strings_livetv.xml`, `strings_party.xml`, `strings_ratings.xml`, `strings_search_filter.xml`, `strings_servers.xml`, `strings_surround.xml`, `strings_torrserver.xml`, `strings_tts.xml`, `audio_sync_strings.xml`, `usenet.xml`, `usenet_ranking.xml`, `usenet_sources.xml`).

---

### Phase 2 — Trích xuất toàn bộ tùy chọn trong Settings Rail (4 luồng song song)
Mỗi tùy chọn thu thập đủ 6 trường: **Tên hiển thị (VI + EN)** · **Loại điều khiển** · **Tùy chọn / Phạm vi** · **Giá trị mặc định** · **Điều kiện hiển thị** · **Mô tả tác dụng thực tế cho người dùng**.

#### Batch 2A — Nhóm `YOU` & `LOOK`
- **Tài khoản (`ACCOUNT`):** [AccountSettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/account/AccountSettingsContent.kt), `AuthQrSignIn`, `SyncCodeGenerate`, `SyncCodeClaim`.
- **Hồ sơ (`PROFILES`):** [ProfileSettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/ProfileSettingsContent.kt), [ProfileSettingsCopyDialogs.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/profile/ProfileSettingsCopyDialogs.kt), `ManageProfiles` (tạo/sửa/xóa profile, mã PIN, sao chép cài đặt giữa các profile).
- **Xem chung (`WATCH_PARTY`):** [PartySettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/party/PartySettingsContent.kt) (điều kiện hiển thị `isWatchPartyAvailable`, `WatchParty` route).
- **Giao diện (`APPEARANCE`):** [ThemeSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/ThemeSettingsScreen.kt), [CustomThemeEditor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/CustomThemeEditor.kt), [HexColorDialog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/HexColorDialog.kt), [AppIconPicker.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AppIconPicker.kt), [AmbientModeSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AmbientModeSettings.kt), [ThemeDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/ThemeDataStore.kt).
- **Bố cục (`LAYOUT`):** [LayoutSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LayoutSettingsScreen.kt), [LayoutHomeSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LayoutHomeSettings.kt), [LayoutCardSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LayoutCardSettings.kt), [LayoutDetailSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LayoutDetailSettings.kt), [LayoutPreferenceDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/LayoutPreferenceDataStore.kt) (phân biệt bản rút gọn ở `Essential` mode vs đầy đủ ở `Advanced` mode).

#### Batch 2B — Nhóm `WATCH` (`CONTENT_DISCOVERY` & `PLAYBACK`)
- **Khám phá nội dung (`CONTENT_DISCOVERY`):** [ContentDiscoverySettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/ContentDiscoverySettingsContent.kt)
  - Add-ons (`AddonManager` — cài từ URL/QR, bật/tắt, xóa, chế độ chỉ đọc với profile phụ)
  - Máy chủ đa phương tiện (`MediaServersSettingsScreen` / `MediaServerSettingsScreen` — Plex, Jellyfin, Emby, Silo, `PlexSignInDialog`, `SiloSignInDialog`)
  - Plugins (`Plugins` — repo scraper, bật/tắt khi `AppFeaturePolicy.pluginsEnabled && !isEssentialMode`)
  - Thứ tự danh mục (`CatalogOrder` — ẩn ở `Essential` hoặc profile phụ)
  - Bộ sưu tập (`Collections` / `CollectionEditor` / `FolderDetail` — ẩn ở `Essential`)
- **Phát lại (`PLAYBACK`):**
  - Chế độ Cơ bản: [EssentialPlaybackSettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/EssentialPlaybackSettingsContent.kt)
  - Chế độ Nâng cao: [PlaybackSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsScreen.kt), [PlaybackSettingsSections.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsSections.kt), [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt)
    - Trình phát & Video: [PlaybackPlayerSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackPlayerSettings.kt), [PlaybackVideoSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackVideoSettings.kt) (ExoPlayer/libmpv/External, HW/SW decoding, AFR, HDR/DV, libmpv presets/shaders/interpolation, tunnel mode, v.v.)
    - Âm thanh: [PlaybackAudioSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAudioSettings.kt), [AudioSyncSettingsItems.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AudioSyncSettingsItems.kt), [AutoSyncSettingsItems.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AutoSyncSettingsItems.kt)
    - Phụ đề: [PlaybackSubtitleSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSubtitleSettings.kt), [SubtitleAppearanceEditor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SubtitleAppearanceEditor.kt), [SubtitleFontPicker.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SubtitleFontPicker.kt)
    - Bộ đệm & Mạng: [PlaybackBufferNetworkSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackBufferNetworkSettings.kt)
    - Tự động phát: [PlaybackAutoPlaySettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAutoPlaySettings.kt)
    - P2P / Torrent: [PlaybackP2pSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackP2pSettings.kt), [TorrentSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/torrent/TorrentSettings.kt)

#### Batch 2C — Nhóm `SERVICES` (`INTEGRATION`, `EXTENSIONS`, `TRACKING`)
- **Tích hợp (`INTEGRATION`):**
  - Debrid: [DebridSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DebridSettingsScreen.kt), [DebridSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/DebridSettingsDataStore.kt) (nhà cung cấp Debrid, lọc/sắp xếp stream, cache check, v.v.)
  - Usenet: [UsenetSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/UsenetSettingsScreen.kt), [UsenetFilterDialogs.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/UsenetFilterDialogs.kt), [UsenetSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/usenet/UsenetSettings.kt), [UsenetSourceSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/usenet/UsenetSourceSettings.kt)
  - TMDB: [TmdbSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/TmdbSettingsScreen.kt), [TmdbSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/TmdbSettingsDataStore.kt)
  - MDBList: [MDBListSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/MDBListSettingsScreen.kt), [MdbListAccountDialog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/MdbListAccountDialog.kt), [MdbListLibraryListsDialog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/MdbListLibraryListsDialog.kt)
  - Anime-Skip: [AnimeSkipSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AnimeSkipSettingsScreen.kt), [AnimeSkipSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/AnimeSkipSettingsDataStore.kt)
- **Tiện ích mở rộng (`EXTENSIONS` — Fork `NuvioTV-Fast`):** [ExtensionsSettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/fork/ExtensionsSettingsContent.kt)
  1. Truyền hình trực tiếp (`LiveTv`): [LiveTvSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LiveTvSettingsScreen.kt) (M3U/IPTV, EPG, cấu hình kênh)
  2. TorrServer (`TorrServer`): [TorrServerSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/TorrServerSettingsScreen.kt) (URL máy chủ, xác thực, pre-buffer, v.v.)
  3. Đọc phụ đề / TTS (`Tts`): [PlaybackTtsSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackTtsSettings.kt), [TtsSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/custom/TtsSettingsDataStore.kt)
  4. Âm thanh vòm (`Surround`): [PlaybackSurroundForkSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSurroundForkSettings.kt), [SurroundForkDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/custom/SurroundForkDataStore.kt) (passthrough, IEC probe, downmix, v.v.)
  5. Nguồn tìm kiếm (`SearchSources`): [SearchSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SearchSettingsScreen.kt), [SearchSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/SearchSettingsDataStore.kt)
  6. DNS tùy chỉnh (`Dns`): [DnsSettingsGroup.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DnsSettingsGroup.kt)
  7. Trailer nền (`AmbientTrailer`): [TrailerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/TrailerSettingsDataStore.kt), `AmbientTrailerSettingsPane`
  8. Tinh chỉnh giao diện Fast UI (`FastUiTweaks`): [CustomUiPreferencesDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/custom/CustomUiPreferencesDataStore.kt), `FastUiTweaksPane` (tab khởi động, hiệu ứng, sidebar blur, poster border, v.v.)
- **Theo dõi (`TRACKING`):** [TrackingSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/TrackingSettingsScreen.kt), [TraktSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/TraktSettingsDataStore.kt) (Trakt, Simkl, đồng bộ tiến độ xem, scrobble, đánh dấu đã xem).

#### Batch 2D — Nhóm `SYSTEM` (`ADVANCED`, `ABOUT`, `DEBUG`)
- **Nâng cao (`ADVANCED`):** [NetworkSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/NetworkSettingsScreen.kt) (`AdvancedSettingsContent`), [SettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScreen.kt#L1034-L1070) (`EssentialAdvancedSettingsContent`), [SentrySettingsDialog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SentrySettingsDialog.kt), [MemoryBudget.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/MemoryBudget.kt), [StreamBadgeSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/StreamBadgeSettingsDataStore.kt)
  - Chuyển đổi Experience Mode (`Essential` ↔ `Advanced`)
  - Network test (Latency / Download test), DNS / Proxy / Cache / Memory Budget / Image cache, Sentry crash reporting, Stream badges, Reset / Clear cache.
- **Giới thiệu (`ABOUT`):** [AboutScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/AboutScreen.kt), [SupportersContributorsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SupportersContributorsScreen.kt), [LicensesAttributionsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/LicensesAttributionsScreen.kt) (kiểm tra cập nhật, phiên bản, chẩn đoán, nhà tài trợ, giấy phép).
- **Gỡ lỗi (`DEBUG`):** [DebugSettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DebugSettingsScreen.kt), [DebugMemberTierCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DebugMemberTierCard.kt), [DiagnosticsCard.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/DiagnosticsCard.kt) (chỉ hiện ở `Debug` build và không ở `Essential` mode).

---

### Phase 3 — Các đường dẫn cài đặt ngoài Settings Rail & Menu trong Player
**Mục tiêu:** Đảm bảo Bot hướng dẫn được những chỗ người dùng hay chỉnh ngay lúc sử dụng mà không cần vào Settings Rail.

1. **Menu nhanh trong Trình phát (Player In-Playback Controls & Side Panels):**
   - Đối chiếu `app/src/main/java/com/nuvio/tv/ui/screens/player/`:
     - Nguồn phát (`StreamSourcesSidePanel.kt`)
     - Kiểu & Đồng bộ phụ đề nhanh (`SubtitleStyleSidePanel.kt`, `SubtitleSyncSidePanel.kt`, `SubtitleTimingDialog.kt`)
     - Âm thanh & Audio Sync (`AudioSelectionOverlay.kt`, `AudioSyncSettings.kt`)
     - Tỉ lệ khung hình / Display Mode (`DisplayModeOverlay.kt`)
     - Tập phim & Chương (`EpisodesSidePanel.kt`, `ChaptersSidePanel.kt`)
     - Thống kê phát (`PlaybackStatsOverlay.kt`, `PlayerDebugStatsOverlay.kt`)
     - Cài đặt/chuyển Engine nhanh (`ExoPlayer` ↔ `libmpv`), tốc độ phát, khóa/bộ lọc phụ huynh (`ParentalGuideOverlay.kt`).
2. **Đường dẫn đi thẳng từ màn hình khác:**
   - Từ `LiveTvGuideScreen` → nút Cài đặt → `Screen.LiveTvSettings` ([CustomNavGraph.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt#L54-L63)).
   - Từ Sidebar → `Add-ons` (`Screen.AddonManager`), `Watch Party` (`Screen.WatchParty`), `Profiles` (`Screen.ProfileSelection`).

---

### Phase 4 — Thiết kế cấu trúc `SETTINGS_GUIDE.md` tối ưu cho Bot (RAG / LLM)
**Mục tiêu:** Viết file dễ tìm kiếm theo ngữ nghĩa (semantic chunking) lẫn theo từ khóa cho Bot.

Cấu trúc đề xuất cho [SETTINGS_GUIDE.md](file:///f:/MyGithub/NuvioTV-Fast/SETTINGS_GUIDE.md):
1. **Phần 0 — Cách đọc tài liệu & Khái niệm cốt lõi cho Bot:** Giải thích ngắn gọn về `Modern` vs `Horizon` Settings UI, `Essential` vs `Advanced` Mode, `Primary` vs `Secondary` Profile, `Full` vs `Playstore` Flavor.
2. **Phần 1 — Sơ đồ cây đường dẫn tổng thể (Quick Path Index):** Toàn bộ cây đường dẫn từ Sidebar/Onboarding đến từng trang/mục con dạng bullet phẳng để Bot định vị nhanh trong 1 lần quét.
3. **Phần 2 — Bảng điều kiện ẩn/hiện (Why Can't User See Setting X?):** Bảng tra cứu nhanh các nguyên nhân phổ biến khiến người dùng không thấy một mục cài đặt (vd: đang ở `Essential` mode, dùng Profile phụ, đang dùng bản `Playstore`/`Release`, hoặc đang chọn `libmpv`/`External Player`).
4. **Phần 3 — Luồng thiết lập lần đầu (Onboarding) & Các đường dẫn ngoài Settings Rail.**
5. **Phần 4 — Chi tiết toàn bộ Cài đặt theo 5 nhóm trong Settings Rail (`YOU`, `LOOK`, `WATCH`, `SERVICES`, `SYSTEM`) + Hub `Extensions` (Fork):**
   - Mỗi mục có tiêu đề H2/H3 rõ ràng chứa **Cả Tên Tiếng Việt + (English Name)** và **Đường dẫn đầy đủ (`Breadcrumb`)**.
   - Bảng chuẩn hóa gồm cột: `Tên cài đặt (VI / EN)` | `Loại & Giá trị` | `Mặc định` | `Điều kiện hiện` | `Tác dụng & Tư vấn CSKH`.
6. **Phần 5 — Cài đặt nhanh ngay trong trình phát (Player Quick Settings).**
7. **Phần 6 — Bảng ánh xạ Tình huống thường gặp → Đường dẫn cài đặt (Troubleshooting & FAQ Cheat Sheet cho Bot):** VD: giật lag khi xem 4K/DV, lệch tiếng/phụ đề, không tìm thấy kênh IPTV/TorrServer, muốn đổi font phụ đề tiếng Việt, muốn ẩn nội dung/tối ưu RAM TV yếu, muốn chuyển về chế độ Đầy đủ (`Advanced`).

> [!TIP]
> **Tối ưu token & chất lượng khi biên soạn:** Vì khối lượng file cài đặt lớn (~100+ file UI/DataStore và 15 file `values-vi/*.xml`), khi thực thi nên chia trích xuất theo **4 subagent/batch song song** (2A, 2B, 2C, 2D + Phase 3), mỗi batch trả về bảng dữ liệu thô đã đối chiếu `values-vi` + `values` + mặc định từ `DataStore`, sau đó tổng hợp thành 1 file [SETTINGS_GUIDE.md](file:///f:/MyGithub/NuvioTV-Fast/SETTINGS_GUIDE.md) thống nhất văn phong và format.

---

## 4. Kế hoạch kiểm chứng (Verification Plan)

1. **Kiểm tra độ phủ tự động (Automated Coverage Audit):**
   - Chạy kiểm tra đối chiếu đảm bảo `SETTINGS_GUIDE.md` có mặt đủ:
     - 14/14 giá trị `SettingsCategory` trong [SettingsCatalog.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsCatalog.kt) (kể cả ghi chú rõ `EXPERIENCE` ẩn khỏi rail và nằm trong `ADVANCED`).
     - 8/8 mục con `ExtensionsSection` trong [ExtensionsSettingsContent.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/fork/ExtensionsSettingsContent.kt).
     - 5/5 mục con `IntegrationSettingsSection` trong [SettingsScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/SettingsScreen.kt#L109-L116).
     - Các route cấu hình trong [Screen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/Screen.kt) & [CustomNavGraph.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt).
     - Các `*DataStore.kt` lưu tùy chọn người dùng trong `app/src/main/java/com/nuvio/tv/data/local/`.
2. **Kiểm tra tính nhất quán & chuẩn Markdown:**
   - Kiểm tra mọi tên mục tiếng Việt khớp với `app/src/main/res/values-vi/*.xml`, tên tiếng Anh khớp `app/src/main/res/values/*.xml`.
   - Không có placeholder (`TODO`, `TBD`, `...`), không có bảng vỡ cột Markdown, và không chứa thông tin nhạy cảm/key thật.
3. **Kiểm tra Git Working Tree:**
   - Vì đây là tài liệu hướng dẫn mới (`SETTINGS_GUIDE.md`), xác nhận `git status` chỉ thêm đúng file tài liệu dự kiến, không làm bẩn code Kotlin/Gradle hay ảnh hưởng `scripts/check-upstream-diff-budget.ps1`.

---

## 5. Next Steps

1. Rà soát nhanh kế hoạch trong [PLAN-settings-bot-guide.md](file:///f:/MyGithub/NuvioTV-Fast/PLAN-settings-bot-guide.md).
2. Nếu đồng ý, hãy xác nhận triển khai (ví dụ: *"OK, thực hiện tạo SETTINGS_GUIDE.md theo plan"*), tôi sẽ tiến hành trích xuất song song toàn bộ cài đặt từ code + XML và tạo [SETTINGS_GUIDE.md](file:///f:/MyGithub/NuvioTV-Fast/SETTINGS_GUIDE.md).
