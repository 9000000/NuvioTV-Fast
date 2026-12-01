# Kế Hoạch Khôi Phục Commit `7fef66a25` & Sửa An Toàn Các Kênh Live TV Lỗi

> [!IMPORTANT]
> **Mục tiêu**: Khôi phục toàn bộ hành vi ổn định của `LiveTvRepository` và `LiveTvPlaybackController` trước commit `7fef66a252a0f6ddfa600624dc0eec3b37216576` để các kênh Live TV khác không còn bị lỗi, đồng thời chỉ vá đúng nguyên nhân gây kẹt vĩnh viễn ở 2 kênh lỗi (`Error.mp4` / 404) mà không ảnh hưởng các kênh hoạt động bình thường.

---

## 1. Phân Tích Nguyên Nhân Gây Lỗi Hàng Loạt Từ Commit `7fef66a25`

Qua đối chiếu diff của commit `7fef66a252a0f6ddfa600624dc0eec3b37216576` trên 2 file:
- `app/src/main/java/com/nuvio/tv/features/livetv/LiveTvRepository.kt`
- `app/src/main/java/com/nuvio/tv/features/livetv/LiveTvPlaybackController.kt`

Có **3 thay đổi trong commit `7fef66a25`** đã gây regression cho các kênh Live TV khác:

1. **Dừng sớm vòng lặp redirect khi gặp `.m3u8` / `.mpd` (`break` ở hop 1)**
   - Nhiều kênh IPTV đi qua proxy nhiều bước (hop 1 đã chứa `.m3u8` nhưng vẫn tiếp tục `302` sang CDN đích hoặc chuyển giao thức HTTPS/HTTP). Việc `break` sớm khiến URL chưa đi hết chuỗi redirect, gây lỗi phát trên ExoPlayer.
2. **Tắt hoàn toàn `streamResolutionCache` cho mọi `isDynamicGateway`**
   - Khi mở Live TV Guide (preview) rồi mở toàn màn hình (hoặc chuyển qua lại kênh), app gọi `resolveStreamMetadata()` lặp lại liên tục lên cùng proxy IPTV.
   - Các proxy có giới hạn tần suất (rate-limit) hoặc token ngắn hạn lập tức chặn / trả `Error.mp4` ở lần gọi thứ 2. Đồng thời làm chậm thời gian mở kênh do phải probe lại mỗi lần.
3. **Fallback sang `GET` khi nhận `403` & tăng timeout lên `2500ms`**
   - Trước commit `7fef66a25`, gặp `403` trên `HEAD` sẽ thoát vòng lặp và giao thẳng cho ExoPlayer (dùng OkHttp với đầy đủ cấu hình) tự xử lý. Việc tự gửi thêm `GET` bằng `HttpURLConnection` vừa tốn thêm 1 request (dễ dính rate-limit), vừa có thể làm mất token dùng 1 lần.

> [!WARNING]
> **Rủi ro cần tránh**: Không được bỏ cache hoàn toàn cho các kênh dynamic hợp lệ và không được cắt ngắn chuỗi redirect nhiều hop của các kênh bình thường.

---

## 2. Chiến Lược Khôi Phục & Vá Chính Xác (Surgical Fix)

### Phase 1: Khôi phục `LiveTvRepository.kt` về nền ổn định trước `7fef66a25`
- Khôi phục toàn bộ cơ chế `resolveStreamMetadata()` nguyên bản trước commit `7fef66a25`:
  - Giữ nguyên timeout `1000ms` (`connectTimeout = 1000`, `readTimeout = 1000`).
  - Giữ nguyên điều kiện retry `GET` chỉ khi `code == 405` (không gọi thêm `GET` khi `403`).
  - Giữ nguyên vòng lặp đi hết tối đa 5 hop redirect (bỏ đoạn `break` sớm khi thấy `.m3u8` / `.mpd`).
  - **Khôi phục `streamResolutionCache[initialUrl] = result` cho các kênh resolve thành công** (kể cả dynamic gateway) để luồng preview → fullscreen không gọi đúp request.

### Phase 2: Vá hẹp (Surgical Patch) chỉ cho các kênh trả lỗi `Error.mp4` / HTTP 4xx–5xx
- Trong `LiveTvRepository.kt`:
  - Giữ hàm `invalidateStreamResolution(url: String?)` để xóa cache của riêng 1 kênh khi kênh đó thực sự gặp lỗi playback.
  - Theo dõi `lastResponseCode` trong vòng lặp redirect; **chỉ bỏ qua việc ghi cache** khi phát hiện kết quả lỗi rõ ràng:
    - `lastResponseCode >= 400`, **hoặc**
    - URL đích là placeholder lỗi (`/error.mp4`, `/error.m3u8`, `/offline.mp4`, `/404.mp4`).
  - Khi gặp lỗi rõ ràng như trên, giữ `streamResolutionCache` sạch (không lưu `Error.mp4` vĩnh viễn).
- Trong `LiveTvPlaybackController.kt`:
  - Giữ cơ chế lưu `sourceChannel` + `currentOverrideUrl` để:
    - Phát bình thường / preview → fullscreen: giữ nguyên behavior cũ (dùng `streamResolutionCache` như trước `7fef66a25`).
    - Chỉ khi người dùng bấm **Retry** hoặc **tự động reconnect sau lỗi (`onPlayerError`)**: gọi `LiveTvRepository.invalidateStreamResolution(ch.streamUrl)` rồi gọi lại `play(ch, currentOverrideUrl, ...)` bằng URL gốc của kênh thay vì URL `Error.mp4` đã lỗi.

### Phase 3: Kiểm chứng & Đối chiếu
1. **Kiểm tra tự động (Automated)**:
   - Chạy `.\gradlew.bat :app:compileFullDebugKotlin` đảm bảo biên dịch sạch.
   - Thêm/chạy unit test cho logic phân loại lỗi redirect (`isLikelyErrorRedirectUrl`) và điều kiện cache.
2. **Kiểm tra thủ công trên giả lập MuMu (Manual)**:
   - Mở lại toàn bộ các kênh bình thường (VTV1, SCTV1, HBO, Cinemax, Cartoon Network, các kênh trong playlist `tt`, `trể thao`) → xác nhận phát lại ổn định như trước commit `7fef66a25`.
   - Test 2 kênh hay gặp `Error.mp4` (`VTV3`, `VTV6` trên `vmttv.dpdns.org/tv360/`): xác nhận khi proxy trả `Error.mp4` sẽ không bị cache chết vĩnh viễn và bấm Retry / auto-reconnect sẽ resolve lại URL gốc.

---

## 3. Phân Công & Danh Sách Tác Vụ

| ID | Tác vụ | File tác động | Phụ thuộc |
|---|---|---|---|
| `T1` | Khôi phục `resolveStreamMetadata()` về bản trước `7fef66a25` (giữ timeout 1000ms, đi hết redirect, bật lại cache thành công) | `app/src/main/java/com/nuvio/tv/features/livetv/LiveTvRepository.kt` | Không |
| `T2` | Chỉ chặn cache khi `lastResponseCode >= 400` hoặc redirect sang `Error.mp4`/error placeholder, giữ `invalidateStreamResolution()` | `app/src/main/java/com/nuvio/tv/features/livetv/LiveTvRepository.kt` | `T1` |
| `T3` | Giữ `sourceChannel` gốc cho `retry()` và `scheduleReconnect()` trong `LiveTvPlaybackController.kt` (đảm bảo không ảnh hưởng luồng `preview` → `play`) | `app/src/main/java/com/nuvio/tv/features/livetv/LiveTvPlaybackController.kt` | `T2` |
| `T4` | Biên dịch `:app:compileFullDebugKotlin` và kiểm tra diff sạch sẽ với `git diff` | Gradle / Git | `T1`, `T2`, `T3` |
