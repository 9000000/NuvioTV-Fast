# PLAN: Sửa lỗi chuyển tập tiếp theo TorrServer theo luồng đi tắt (Extensions -> TorrServer)

> [!IMPORTANT]
> Bám đúng luồng **Cài đặt → Tiện ích mở rộng → TorrServer** → chọn torrent phim bộ (hiện đủ danh sách tập trong `TorrentFilePickerDialog`) → phát Tập N → bấm **Next tập**.
> Đối chiếu trực tiếp mã nguồn Go thực tế `YouROK/TorrServer` MatriX (`stream.go`, `torrents.go`, `preload.go`, `torrent.go`) và commit `ff5ec3568` (`NuvioTV-2.0.3`).
> 7 file hotspot của Diff Budget Gate: **0 diff**.

---

## 1. 5 nút thắt khiến đường tắt trên `2.0.3` vẫn bị lỗi

1. **[Mất cache danh sách tập từ `TorrentFilePickerDialog` + Mất trackers]**: `StreamTorrServerDelegate` đã có đầy đủ `files`, `magnet` (đủ trackers), `hash`, `serverUrl` nhưng không lưu cache sang Player; khi vào Tập 1 `currentPlayingStream == null` nên lúc bấm Next phải dựng magnet rỗng tracker và poll mạng lại với timeout chỉ 6s.
2. **[Xung đột Preload cùng hash trên TorrServer thật (`R1`)]**: Trong `YouROK/TorrServer` (`torrent.go:258`), `PreloadedBytes = cache.GetState().Filled` là bộ đệm **toàn torrent**, còn `torr.Preload(tor, index)` (`preload.go`) chạy đồng bộ không nghe `req.Context()`. Khi chuyển `index=1 -> index=2` cùng hash với `preload=true`, `awaitRemoteTorrServerPreload` đọc nhầm cache cũ Tập 1 ≥95%, hủy `preloadCall` ngay ở poll #1 và mở `&index=2&play` đè lên `torr.Preload(2)` đang chạy trên server. Thêm nữa `TorrServerRemoteApi.client` chỉ có `readTimeout = 15s`.
3. **[Phá hủy `mpvView` & Mất Basic Auth (`R6`, `R3`)]**: `switchToTorrServerStream` gọi `releasePlayer(flushPlaybackState = false)` -> gọi `mpvView.releasePlayer()` (`destroy()` context libmpv trong khi surface đang gắn), khác hẳn HTTP `switchToEpisodeStream`; đồng thời xóa `currentHeaders = emptyMap()` làm mất Basic Auth và thiếu `persistStreamRouteState`.
4. **[Lỗi `TorrentEpisodeMatcher` & Thiếu fallback file kế tiếp trong cùng pack (`R7`)]**: `1A` chạy trước `1B` (và `1C` trước `1D`) biến range `S01E01-E02` thành dead code; `1E` dùng `\s*` nên trượt `Season.02.Episode.05` / `Phan.2.Tap.05`; thiếu bước tắt chọn file video kế tiếp ngay sau `currentFileId` khi pack dùng tên file đánh số anime/riêng không chuẩn `SxxExx`.
5. **[Lỗi Fallback khi torrent chỉ có 1 tập lẻ / sang mùa mới (`R2`, `R4`, `R5`, `R8`, `R9`, `R10`)]**: `StreamTorrServerDelegate` ghi đè `addonName = "TorrServer"` làm hỏng `bingeGroupOnlyManualMode` và gây treo 5 phút khi `!allowCrossAddonFallback`; bỏ sót `/stream/<fname>?link=`, reverse-proxy subpath, `.torrent` URL / `torrs://`; stream TorrServer đã có sẵn HTTP URL bị lỗi thiếu magnet; `StreamAutoPlaySelector.isPlayable` loại torrent `NOT_CACHED` khi bật song song Debrid; `loadStreamsForEpisode` chưa dùng đường tắt pack; `fastPlayNextEpisode` nuốt exception không log.

---

## 2. Giai đoạn triển khai

### Phase 1 — `TorrServerPackSessionCache` + `TorrentEpisodeMatcher`
- Tạo `app/src/main/java/com/nuvio/tv/core/torrent/TorrServerPackSessionCache.kt` (LRU 4 hash: `hash`, `serverUrl`, `magnetLink`, `files`), cập nhật từ `StreamTorrServerDelegate` & `PlayerRuntimeControllerTorrServerStreams`.
- Sửa `TorrentEpisodeMatcher.kt`: đảo `1B` trước `1A` và `1D` trước `1C`; sửa `1E` dùng `[._\s-]*`; thêm `selectNextEpisodeInPack(...)` (ưu tiên `selectStrictMatchingFile`, sau đó fallback an toàn sang file video kế tiếp sau `currentFileId` khi cùng mùa & `targetEpisode == currentEpisode + 1` hoặc anime đánh số liên tục không xung đột nhãn S/E).

### Phase 2 — Giao thức Preload, URL/Auth & Vòng đời MPV/ExoPlayer
- `TorrServerRemoteApi.kt`: tách `preloadClient` `readTimeout = 60s`, thêm `buildAuthHeaders(serverUrl, config)` và `getTorrentDetailsByLink(rawLink, serverUrlOverride)` (`/stream?link=...&stat`).
- `PlayerRuntimeControllerTorrServer.kt`: thêm `isSameHashFileSwitch` cho `awaitRemoteTorrServerPreload` — không thoát giả bằng `cache.Filled` cũ của Tập 1; chờ `preloadHttpCompleted` (HTTP 200) hoặc phát `&play` trực tiếp theo tùy chọn người dùng.
- `PlayerRuntimeControllerTorrServerStreams.kt` & `PlayerRuntimeControllerStartup.kt`: nhận diện URL qua `PlayerStreamUrlPolicy.isTorrServerUrl`, bảo toàn subpath & `link=` gốc & trackers, tăng `SAME_PACK_POLL_TIMEOUT_MS = 15_000L`, **giữ `mpvView` sống khi chuyển tập trên MPV**, gắn Basic Auth headers, gọi `persistStreamRouteState`, giữ nguyên toàn bộ cơ chế chống lẫn phụ đề tập cũ.

### Phase 3 — Giữ nguyên `addonName` gốc, Fallback Addon & Bảng Tập phim
- `StreamScreenUiState.kt`, `StreamTorrServerDelegate.kt`, `StreamScreen.kt`: thêm `isTorrServer: Boolean = false` trên `StreamPlaybackInfo` để giữ nguyên `addonName` gốc (`Torrentio`, `MediaFusion`...) và gắn Basic Auth headers.
- `PlayerRuntimeControllerNextEpisodeMatcher.kt`, `StreamAutoPlaySelector.kt`, `PlayerRuntimeControllerStreams.kt`: sửa `bingeGroupOnlyManualMode`, bỏ treo 5 phút khi `!allowCrossAddonFallback`, thêm `allowUncachedTorrents = torrServerConfigData.enabled`, ghi `Log.e`, phát thẳng stream TorrServer có sẵn HTTP URL, và thêm đường tắt same-pack trong `loadStreamsForEpisode` (nếu chọn 2A).

### Phase 4 — Verification Plan
- Unit tests cho `TorrServerPackSessionCache`, `selectNextEpisodeInPack` (`S01E01-E02`, `Phan.2.Tap.05`, sequential `01 -> 02` / `24 -> 25`), same-hash preload wait, MPV không bị `destroy()`, Basic Auth, và `addonName` gốc.
- Chạy tuần tự `:app:testFullDebugUnitTest`, `:app:compileFullDebugKotlin`, `:app:compilePlaystoreDebugKotlin`, `scripts/check-upstream-diff-budget.ps1`.
- Nếu cần, cài thử trực tiếp lên Mi Box 4 và soi `adb logcat` (`PlayerViewModel`, `PlayerTorrServer`, `TorrServerRemoteApi`).
