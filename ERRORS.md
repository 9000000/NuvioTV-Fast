# ERRORS

## [2026-12-01 16:39] - Chỉnh "Âm lượng phim khi thuyết minh" không có tác dụng

- **Type**: Logic
- **Severity**: Medium
- **File**: `app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerObservers.kt:1514`
- **Agent**: mon
- **Root Cause**: Âm lượng ducking chỉ được tính lại khi `isSpeaking` đổi trạng thái; khi các câu thoại nối liền nhau, StateFlow gộp false→true nên giá trị `movieVolume` mới không bao giờ được áp dụng. Thêm vào đó, mức 0% bị kẹp lên 5%.
- **Error Message**:
  ```
  (không có exception — volume của player giữ nguyên giá trị cũ)
  ```
- **Fix Applied**: `combine(isSpeaking, movieVolume)` qua `PlayerTtsVolumeDuckingPolicy.duckingRequests`; hạ `MIN_DUCKING_VOLUME_SCALE` xuống 0.0f.
- **Prevention**: Mọi giá trị cài đặt ảnh hưởng tới runtime phải được observe trực tiếp, không đọc snapshot bên trong collector của một flow khác.
- **Status**: Fixed

---
