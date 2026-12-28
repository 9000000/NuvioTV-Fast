# PLAN: Hỗ trợ Deep Link / Intent mở Live TV & Stream ngoài app (Issue #2)

> **Nguồn yêu cầu**: [9000000/NuvioTV-Fast#2](https://github.com/9000000/NuvioTV-Fast/issues/2) (*Feature request: deep link / intent to open a Live TV channel from another app*)  
> **Ngày đánh giá**: 2026-12-15  
> **Nhánh hiện tại**: `tet1` (`52412246e`)

---

## 1. Kết luận Khả thi (Feasibility Verdict)

**CÓ — Hoàn toàn khả thi 100%** để triển khai gọn nhẹ, an toàn và giữ nguyên minimal-touch diff budget của fork.

### Lý do hiện tại bị đưa về màn hình Home
1. [AndroidManifest.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/AndroidManifest.xml#L90-L112) chỉ khai báo `MainActivity` nhận scheme `nuvio://` và `stremio://` (không có `http`/`https`/`video/*`/`application/x-mpegURL`).
2. [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1182-L1220) chuyển mọi URI sang [DeepLinkParser.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/deeplink/DeepLinkParser.kt#L29-L50).
3. `DeepLinkParser.parse(...)` hiện **chỉ xử lý** `meta`, `detail`/`details`/`open`/`watch`, `movie`/`series`/`tv`, `imdb`/`tmdb`, `party`, và URL cài addon. Các host `livetv` và `player` rơi vào nhánh `else -> null` nên app giữ nguyên ở Home.

### Đánh giá chi tiết 3 phương án trong Issue #2

| Phương án trong Issue #2 | Khả thi | Khuyến nghị | Đánh giá kỹ thuật & Bảo mật |
| :--- | :--- | :--- | :--- |
| **#1: `nuvio://livetv` & `nuvio://livetv/channel/...`** *(mở Live TV / nhảy thẳng tới kênh trong playlist)* | **Cao (Rất sạch)** | 🟢 **Khuyến nghị làm chính** | **An toàn nhất & đúng UX Live TV nhất**: Chỉ phát kênh có sẵn trong playlist của user (không nhận URL/header tùy ý từ app lạ), tự chạy `LiveTvRepository.prepareForPlayback` (DynamicHostFallback, headers IPTV, DRM), và mở đúng `LiveTvGuideScreen` chế độ fullscreen kèm EPG/chuyển kênh D-pad. Giải quyết triệt để bài toán **dynamic M3U** bằng cơ chế khớp ưu tiên `id` → `tvgId` → `tvgName`/`name` → `streamUrl`. |
| **#2: `nuvio://player/<encodedUrl>/<title>?headers=...`** *(mở trực tiếp `Screen.Player` bằng URL ngoài)* | **Cao** | 🟡 **Tùy chọn (Cần rào bảo mật)** | `DeepLinkParser` dùng `rawPath` nên giữ được `%2F`, và [Screen.Player](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/Screen.kt#L89-L167) đã có sẵn tham số `streamUrl`, `title`, `headers` (JSON), `contentType`, `drmType`, `drmKey`. **Tuy nhiên**: `MainActivity` có `BROWSABLE`, nên cho phép website/app bất kỳ truyền URL + headers tùy ý có thể gây rủi ro SSRF/quét LAN (`127.0.0.1:8090` TorrServer, LiveTvConfigServer) hoặc `file://` nếu không kiểm soát chặt. |
| **#3: `ACTION_VIEW` cho `http(s)` / `video/*` / `application/x-mpegURL`** *(như VLC)* | **Trung bình** | 🔴 **Không khuyến nghị mặc định** | Gây hộp thoại *"Mở bằng NuvioTV"* khó chịu khi bấm link video thông thường ở trình duyệt; `<data android:pathPattern=".*\\.m3u8">` dễ trượt URL IPTV có query string hoặc không có đuôi `.m3u8` (như Xtream); chuẩn truyền `headers` giữa các launcher không thống nhất; chạm sâu [AndroidManifest.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/AndroidManifest.xml). Nếu làm chỉ nên là `<activity-alias enabled="false">` opt-in trong Settings. |

---

## 2. Phát hiện kiến trúc quan trọng trong codebase (tránh sai thiết kế)

1. **`LiveTvGuideScreen` tự phát trực tiếp, KHÔNG đi qua `Screen.Player`**:
   - Dù [CustomNavGraph.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/navigation/CustomNavGraph.kt#L22-L58) truyền `onChannelSelected` dẫn tới `Screen.Player`, bên trong [LiveTvGuideScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvGuideScreen.kt#L122-L169) hiện gọi `viewModel.play(ch, selectedGroupId)` dùng `LiveTvPlaybackController` nội bộ (`isFullscreen`, thanh OSD, danh sách kênh nhanh, EPG).
   - **Hệ quả**: Deep link Live TV nên điều hướng vào `Screen.LiveTv` và kích hoạt phát kênh ngay trên `LiveTvGuideScreen` ở chế độ fullscreen (`isFullscreen = true`) — hỗ trợ luôn đổi kênh từ ngoài app kể cả khi đang mở Live TV (`onNewIntent`). *(Có thể kèm `?mode=standalone` để nhảy thẳng `Screen.Player` nếu muốn trình phát phim chuẩn.)*

2. **Vấn đề "Stable Channel IDs" cho Dynamic M3U (`Bacbenny` nêu trong issue)**:
   - Tại [M3uStreamParser.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/M3uStreamParser.kt#L545-L548):
     ```kotlin
     private fun stableChannelId(playlistId: String?, url: String): String {
         val prefix = playlistId?.takeIf(String::isNotBlank) ?: "m3u"
         return "channel_${prefix}_${url.hashCode()}"
     }
     ```
   - Vì `stableChannelId` băm theo **`url`** (nên khi M3U động đổi token/URL mỗi lần refresh thì `id` đổi theo!), ta **KHÔNG nên đổi công thức `stableChannelId`** để tránh làm gãy danh sách Kênh yêu thích / Gần đây đã lưu của người dùng cũ. Thay vào đó:
     - Cho phép tìm kênh theo **thứ tự ưu tiên ổn định**:
       1. `channel.id` khớp chính xác
       2. `channel.tvgId` khớp (không phân biệt hoa/thường — ổn định qua mọi lần refresh M3U nếu nguồn có `tvg-id`)
       3. `channel.tvgName` / `channel.name` khớp chính xác (rồi normalize khoảng trắng/hoa thường)
       4. `channel.streamUrl` khớp chính xác
     - Hỗ trợ cả path lẫn query:
       - `nuvio://livetv` → Mở Live TV bình thường
       - `nuvio://livetv/channel/<idOrName>`
       - `nuvio://livetv?id=...&tvgId=...&name=...&url=...&fullscreen=true`

3. **Cold-start Async Loading**:
   - Ở [FastAppRuntimeHooks.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/runtime/FastAppRuntimeHooks.kt#L36), `LiveTvStorage.init(app)` chạy lúc khởi động app, nhưng [LiveTvRepository.ensureLoaded()](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvRepository.kt#L129-L179) chỉ tải cache kênh bất đồng bộ trên `Dispatchers.IO` khi vào Live TV.
   - Khi cold-start từ launcher bằng deep link `nuvio://livetv/channel/...`, cần đưa yêu cầu vào `LiveTvRepository` (`pendingDeepLinkChannel`) để `LiveTvGuideScreen` đợi `channels` load xong (`!ui.isLoading` hoặc có channel match) rồi tự chuyển sang `ChannelGroup.ALL`, chọn đúng `channelIndex`, gọi `viewModel.play(channel, ChannelGroup.ALL)` và bật `isFullscreen = true`.

---

## 3. Kế hoạch triển khai đề xuất (Phase-by-Phase)

### Chuỗi phụ thuộc
```text
Phase 1: Mô hình & Parser (AppDeepLink.kt + DeepLinkParser.kt)
   ├── Phase 2A: Live TV Deep Link Resolver (LiveTvRepository.kt + LiveTvGuideScreen.kt) [Phương án #1]
   ├── Phase 2B: External Player Deep Link có Guardrail (MainActivity.kt + CustomDeepLinkHandler.kt) [Phương án #2 - tùy chọn]
   └── Phase 3: Unit Tests + ADB Smoke Test + Diff Budget Gate
```

### Phase 1: Mở rộng `AppDeepLink` & `DeepLinkParser` (Minimal-Touch)
- [AppDeepLink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/domain/deeplink/AppDeepLink.kt):
  - Thêm `data class LiveTv(val id: String? = null, val tvgId: String? = null, val name: String? = null, val streamUrl: String? = null, val fullscreen: Boolean = true) : AppDeepLink`.
  - *(Nếu bật Phương án #2)*: Thêm `data class Player(val streamUrl: String, val title: String, val headers: Map<String, String> = emptyMap(), val contentType: String? = null) : AppDeepLink`.
- [DeepLinkParser.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/deeplink/DeepLinkParser.kt):
  - Trong `when (host)`:
    - `"livetv"` → Parse `nuvio://livetv`, `nuvio://livetv/channel/<value>`, và query params (`id`, `channel`, `tvgId`, `tvg_id`, `name`, `url`, `fullscreen`).
    - *(Nếu bật Phương án #2)*: `"player"` → Parse `nuvio://player/<encodedStreamUrl>/<encodedTitle>?headers=...&contentType=...` (hỗ trợ `headers` dạng JSON URL-encoded; **từ chối** nếu scheme sau decode không phải `http`/`https`).

### Phase 2A: Thực thi Phương án #1 — Live TV Channel Deep Link
- [LiveTvRepository.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvRepository.kt):
  - Thêm cấu trúc `LiveTvChannelLookupRequest` + `pendingChannelLaunch: StateFlow<LiveTvChannelLookupRequest?>` và hàm `requestChannelDeepLink(...)` / `consumeChannelDeepLink()` / `findChannelForDeepLink(channels, request)`.
  - Logic khớp kênh: `id` (exact) → `tvgId` (case-insensitive) → `tvgName` / `name` (exact → case-insensitive trimmed) → `streamUrl` (exact).
- [LiveTvGuideScreen.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/features/livetv/LiveTvGuideScreen.kt):
  - Thu thập `pendingChannelLaunch` trong `LiveTvGuideContent`.
  - Khi `rawChannels.isNotEmpty()` và tìm thấy kênh khớp:
    - Đặt `selectedPlaylistId = null`, `selectedGroupId = ChannelGroup.ALL` (đảm bảo kênh không bị ẩn trong Favorites/Recent), cập nhật `channelIndex`, gọi `viewModel.play(channel, ChannelGroup.ALL)` và đặt `isFullscreen = request.fullscreen`, rồi consume request.
  - Nếu `!ui.isLoading` mà vẫn không tìm thấy kênh (hoặc chưa cấu hình playlist): consume request và hiển thị `Toast` thông báo rõ ràng.
- [MainActivity.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/MainActivity.kt#L1185-L1220):
  - Trong `when (deepLink)`: nhánh `is AppDeepLink.LiveTv` gọi `LiveTvRepository.requestChannelDeepLink(...)` (nếu có target) và `navController.navigate(Screen.LiveTv.route) { launchSingleTop = true }`.
  - Đảm bảo hoạt động cả khi mở app lần đầu (`onCreate`) lẫn khi app đang chạy nền (`onNewIntent`).

### Phase 2B *(Tùy chọn)*: Thực thi Phương án #2 — `nuvio://player/...` kèm Guardrail bảo mật
- Chỉ cho phép URL đích `http://` hoặc `https://` (chặn `file://`, `content://`, `javascript:` và chặn IP loopback/LAN nhạy cảm `localhost`, `127.0.0.1`, `::1`, dải private trừ khi có cài đặt cho phép).
- Không nhận `drmKey` / `clearKeys` tùy ý qua URI `BROWSABLE`; chỉ mở `Screen.Player.createRoute(streamUrl, title, headers, contentType = contentType ?: "livetv", returnToHomeOnBack = true)` và `launchSingleTop = true`.
- *(Hoặc bổ sung toggle "Allow external player deep links" trong Settings, mặc định tắt/hỏi xác nhận).*

### Phase 3: Kế hoạch Kiểm chứng (Verification Plan)
1. **Unit Tests tự động**:
   - Mở rộng [DeepLinkParserTest.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/test/java/com/nuvio/tv/core/deeplink/DeepLinkParserTest.kt): test `nuvio://livetv`, `nuvio://livetv/channel/...`, ký tự tiếng Việt/khoảng trắng URL-encoded, query params `tvgId`/`name`, và test từ chối scheme nguy hiểm cho `nuvio://player/...` (nếu bật 2B).
   - Thêm unit test mới cho `LiveTvRepository.findChannelForDeepLink(...)` (khớp theo `id`, `tvgId`, `name`, `streamUrl`, và case không tìm thấy).
   - Chạy: `./gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.core.deeplink.*" --tests "com.nuvio.tv.features.livetv.*" --console=plain`.
2. **Biên dịch đa flavor**:
   - `./gradlew.bat :app:compilePlaystoreDebugKotlin :app:assembleFullDebug --console=plain`.
3. **Diff Budget Gate**:
   - `powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1` → bắt buộc `PASSED`.
4. **Kiểm thử thủ công qua ADB trên thiết bị / emulator** *(tái lập đúng kịch bản trong Issue #2)*:
   - Cold-start & warm-start (`onNewIntent`):
     - `adb shell am start -a android.intent.action.VIEW -d "nuvio://livetv" com.nuvio.tv.fast` → mở thẳng màn hình Live TV.
     - `adb shell am start -a android.intent.action.VIEW -d "nuvio://livetv/channel/<id_or_tvgId>" com.nuvio.tv.fast` → mở Live TV và phát fullscreen ngay kênh đó.
     - `adb shell am start -a android.intent.action.VIEW -d "nuvio://livetv?name=VTV1" com.nuvio.tv.fast` → khớp đúng kênh khi M3U động vừa đổi token URL.
   - Bấm `Back` trên remote TV từ fullscreen → quay lại Guide / thoát gọn không kẹt vòng lặp.

---

## 4. Điểm cần bạn chốt trước khi triển khai

> [!NOTE]
> 1. **Phạm vi tính năng**:
>    - **1A (Khuyến nghị)**: Chỉ triển khai **Phương án #1** (`nuvio://livetv` + `nuvio://livetv/channel/...` + query `tvgId`/`name`/`id`/`url`). Gọn, an toàn, không sửa `AndroidManifest.xml`, giải quyết trực tiếp bài toán launcher + dynamic M3U của tác giả issue.
>    - **1B**: Triển khai **Phương án #1 + #2** (`nuvio://player/...` kèm whitelist `http/https` và chặn loopback/LAN).
>    - **1C**: Cả **#1 + #2 + #3** (`ACTION_VIEW` opt-in qua `<activity-alias>`).
> 2. **Kiểu phát khi deep link tới kênh (`nuvio://livetv/channel/...`)**:
>    - **2A (Khuyến nghị)**: Mở `LiveTvGuideScreen` ở chế độ **fullscreen** (hỗ trợ chuyển kênh lên/xuống, mở nhanh EPG, đồng bộ với Live TV hiện tại).
>    - **2B**: Nhảy thẳng sang trình phát đơn `Screen.Player` (như xem phim lẻ, không có EPG/zapping Live TV).

---

## 5. Rủi ro & Lưu ý quan trọng

> [!WARNING]
> 1. **Không sửa công thức `stableChannelId` trong `M3uStreamParser.kt`**: Sửa hash ID sang `tvgId` sẽ làm mất tương thích ngược với `favoriteChannelIds` / `recentChannelIds` của người dùng cũ. Hỗ trợ tìm theo `tvgId` & `name` trong resolver an toàn hơn hẳn.
> 2. **Rủi ro bảo mật với `BROWSABLE` trên `MainActivity`**: Không cho phép `nuvio://player/...` mở `file://`, `content://` hay gọi thẳng dịch vụ cục bộ (`127.0.0.1:8090` TorrServer / server cấu hình LAN) mà không có lớp kiểm tra/xác nhận.
> 3. **Kịch bản Live TV đang tắt navigation**: Nếu người dùng ẩn mục Live TV khỏi thanh điều hướng (`isNavigationEnabled == false`), `Screen.LiveTv` vẫn có route đăng ký sẵn trong `CustomNavGraph` nhưng nên kiểm tra luồng Back để không bị kẹt focus trên sidebar.

> [!IMPORTANT]
> Trong lượt `/plan` này, **chưa có bất kỳ thay đổi mã nguồn nào** được thực hiện. Chờ bạn chọn phương án (`1A`/`1B`/`1C` và `2A`/`2B`) để tiến hành code hoặc trả lời lại tác giả Issue #2.
