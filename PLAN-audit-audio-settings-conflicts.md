# Kế Hoạch Xử Lý Xung Đột Âm Thanh TTS (Bảo Toàn 100% Cài Đặt Gốc) & Đổi Tên Menu "Cài đặt Player" (`AUDIO-AUDIT`)

> [!IMPORTANT]
> **Nguyên tắc tối thượng — Bảo Toàn 100% Cài Đặt Gốc Của Nhà Phát Triển (Zero Upstream Impact)**:
> 1. **KHÔNG sửa, KHÔNG ẩn, KHÔNG đổi hành vi** bất kỳ cài đặt âm thanh gốc nào của nhà phát triển (`decoderPriority`, `downmixEnabled`, `audioOutputChannels`, `maintainOriginalAudioOnDownmix`, `downmixLfeLevel`, `tunnelingEnabled`, `surroundFormatMode`, `surroundTvArcSoundbar`, `allowAc3/Eac3/Truehd/Dts/DtsHd`, `deniedCodecHandling`, `surroundChannelTarget`, `useSystemPassthrough`, `resetIecPassthroughProbe`, `forceOpticalPassthrough`, `skipSilence`, `nightMode`, `rememberAudioDelayPerDevice`).
> 2. **Khi TTS đang TẮT (`ttsEnabled == false`)**: Toàn bộ pipeline âm thanh, Tunneling, SurroundResolve, PassthroughReturn, AudioSink và FFmpeg chạy **y hệt 100% như mã gốc của nhà phát triển**, không bị ảnh hưởng dù chỉ 1 nhánh điều kiện.
> 3. **Khi TTS đang BẬT (`ttsEnabled == true`)**: Các cơ chế bảo vệ chỉ hoạt động tạm thời và **tôn trọng cài đặt gốc** (ví dụ: nếu người dùng tắt AC-3 trong Manual Surround thì TTS 5.1 AC-3 không ép vượt qua; khi tắt TTS thì lập tức khôi phục đầy đủ cài đặt gốc và làm mới `SurroundResolve`).
> 4. **Đúng 2 yêu cầu trực tiếp**:
>    - Bật **Giữ âm thanh 5.1 (Trộn AC-3 5.1)** (`ttsSurroundAc3MixEnabled = true`) → **tự động tắt** **Tự động chuyển âm thanh về 2.0** (`ttsAutoStereoDownmix = false`), và ngược lại.
>    - Đổi tên menu cài đặt chính Tiếng Việt **"Phát lại"** → **`"Cài đặt Player"`**.

> [!WARNING]
> **Phạm vi bước `/plan`**: Chưa chỉnh sửa bất kỳ file mã nguồn hay `strings.xml` nào cho tới khi bạn xác nhận thực thi.

---

## 1. Phân Tách Ranh Giới: Cái Gì Sửa vs Cái Gì GIỮ NGUYÊN 100%

### ✅ PHẦN GIỮ NGUYÊN 100% (Cài đặt gốc của nhà phát triển — KHÔNG ĐỤNG TỚI)
- **Không sửa** `SurroundFormatResolver.kt` (giữ nguyên toàn bộ logic Auto / Manual / ARC / Force Optical gốc).
- **Không sửa** nút `downmixEnabled` (giữ nguyên logic gốc ở `PlaybackAudioSettings.kt:311-317`).
- **Không ẩn, không sửa** `useSystemPassthrough` và `resetIecPassthroughProbe` (giữ nguyên 100% như bản gốc).
- **Không sửa** các nút `allowAc3..allowDtshd`, `audio_surround_transcode_denied`, `forceOpticalPassthrough`, `tunnelingEnabled`, `skipSilence`, `nightMode` trong `PlaybackAudioSettings.kt`.
- **Không thay đổi** bất kỳ đường dẫn audio nào khi `ttsEnabled == false`.

*(Lưu ý thông tin từ đợt kiểm toán trước: các quan sát riêng thuộc cài đặt gốc như `downmixEnabled` ở `decoderPriority == 1` hay `useSystemPassthrough` chưa nối IEC được ghi nhận chỉ để tham khảo, **loại hoàn toàn khỏi phạm vi chỉnh sửa** nhằm đảm bảo không chạm vào cài đặt gốc của nhà phát triển.)*

### 🔧 PHẦN SỬA (100% gói gọn trong phạm vi TTS & nhãn menu "Cài đặt Player")

| Mã | Mức độ | Vấn đề cần xử lý | Ảnh hưởng khi TTS TẮT? |
| :--- | :---: | :--- | :---: |
| **M-01** | 🟠 Yêu cầu chính | **Loại trừ lẫn nhau 2 chiều `ttsSurroundAc3MixEnabled` ↔ `ttsAutoStereoDownmix`** tại `PlayerSettingsDataStore` (bật 5.1 AC-3 tự tắt 2.0 và ngược lại) + chuẩn hóa dữ liệu cũ đang bật cả 2. | **Không** (chỉ 2 key TTS) |
| **C-01** | 🔴 Nghiêm trọng | **Tránh treo phim do Tunneling + FFmpeg khi bật TTS 5.1 AC-3**: Startup (`Initialization.kt:827, 831, 1274`) chỉ kiểm tra `!forceStereoForTts`, bỏ sót `ttsAc3SurroundMix`. Khi bật 5.1 AC-3 (và tự tắt 2.0) trên máy đang bật `Tunneling` + `decoderPriority = 1`, ExoPlayer chạy Tunneling song song FFmpeg PREFER → treo phát. Sửa bằng `!effectiveStereoConfig.disableTunneling`. | **Không** (`disableTunneling == false` khi TTS tắt) |
| **C-02** | 🔴 Nghiêm trọng | **Bảo vệ TTS 5.1 AC-3 không bị `SurroundResolve` / `PassthroughReturn` ghi đè khi đổi route HDMI**: Mở rộng guard `isTtsStereoForceActive()` thành `isTtsAudioRouteOverrideActive()` (= Stereo TTS hoặc AC-3 Mix TTS) tại `SurroundResolve.kt:96, 131` và `AudioDelayRoutes.kt:117, 220, 263`. Khi **tắt TTS**, chủ động gọi lại `applySurroundResolutionInPlace("tts_disabled")` để khôi phục 100% cấu hình Surround gốc! | **Không** (chỉ guard khi TTS active; tắt TTS khôi phục gốc ngay) |
| **C-03** | 🔴 Nghiêm trọng | **TTS 5.1 AC-3 tôn trọng cấu hình AC-3 gốc của nhà phát triển**: Trong `PlaybackSpeedAwareAudioSink.supportsAc3DirectOutput()` và startup `deviceSupportsAc3Output` (chỉ dùng cho quyết định TTS 5.1 AC-3), kiểm tra `passthroughPolicy` / `allowAc3Passthrough`. Nếu người dùng tắt AC-3 trong Manual Surround (và không bật Force Optical), TTS 5.1 AC-3 sẽ **tôn trọng cài đặt gốc đó** và không tự ép vào nhánh AC-3 Mix gây lỗi sink. | **Không** (chỉ đọc bởi nhánh TTS AC-3 Mix) |
| **C-04** | 🔴 Nghiêm trọng | **Tránh `sinkDesynced` lặp thừa trong `observeSubtitleTts()`**: Khi bật 5.1 AC-3 nhưng đang phát phim 2.0 / tốc độ ≠ 1x / Bluetooth / không hỗ trợ AC-3, so sánh sink theo cấu hình hiệu lực thực tế từ `TtsAudioStereoPolicy` thay vì cờ raw `config.shouldUseSurroundAc3Mix`. | **Không** (chỉ trong observer TTS) |
| **M-02** | 🟠 Trung bình | **Ẩn mục 5.1 AC-3 Mix & thanh trượt kênh vòm trên `SubtitleTtsOverlay` khi dùng MPV**: Tránh việc người dùng MPV bấm bật 5.1 AC-3 (làm tắt 2.0) trong khi MPV không có FFmpeg AC-3 Mix. | **Không** (chỉ UI overlay TTS) |
| **M-03** | 🟠 Trung bình | **Đồng bộ `updateAudioControlAvailability()` khi TTS 5.1 AC-3 đang chạy**: Chỉ thêm `&& !isTtsAc3MixActive()` cho `isCenterMixAvailable` và gọi lại sau khi đổi mode TTS in-place. | **Không** (`isTtsAc3MixActive() == false` khi TTS tắt) |
| **M-04** | 🟠 UX | **Ghi chú ngữ cảnh ngắn (EN/VI) ngay trong mục TTS** khi `ttsEnabled && ttsSurroundAc3MixEnabled`: chỉ hiện thông báo nhẹ khi người dùng đang bật kèm cài đặt nâng cao có xung đột mềm (hoặc cảnh báo nếu Manual Surround đang tắt AC-3), **không khóa hay sửa bất kỳ nút gốc nào**. | **Không** (ẩn hoàn toàn khi TTS tắt) |
| **L-01** | 🟡 Nhỏ | **Dọn cảnh báo biên dịch** `Condition is always 'true'` tại `PlayerRuntimeControllerAudioDelayRoutes.kt:369` (trong hàm của TTS). | **Không** |
| **UI-LABEL-01** | 🔵 Yêu cầu chính | **Đổi tên menu cài đặt chính Tiếng Việt `"Phát lại"` → `"Cài đặt Player"`** trong `values-vi/strings.xml` (`settings_playback`, `essential_playback_header_title`, `playback_title`). | Chỉ đổi nhãn hiển thị Tiếng Việt |

---

## 2. Chi Tiết Thiết Kế Từng Hạng Mục

### 1. Mutual Exclusion 2 chiều chỉ giữa 2 key TTS (`M-01`)
- Trong `PlayerSettingsDataStore.kt`:
  ```kotlin
  suspend fun setTtsSurroundAc3MixEnabled(enabled: Boolean) {
      store().edit { prefs ->
          prefs[ttsSurroundAc3MixEnabledKey] = enabled
          if (enabled) {
              prefs[ttsAutoStereoDownmixKey] = false
          }
      }
  }

  suspend fun setTtsAutoStereoDownmix(enabled: Boolean) {
      store().edit { prefs ->
          prefs[ttsAutoStereoDownmixKey] = enabled
          if (enabled) {
              prefs[ttsSurroundAc3MixEnabledKey] = false
          }
      }
  }
  ```
- Chuẩn hóa khi đọc `playerSettings` Flow: nếu dữ liệu cũ từng bật đồng thời cả 2 key TTS → đọc ra `ttsAutoStereoDownmix = if (surroundAc3Mix) false else storedAutoStereoDownmix`.
- **Fallback an toàn khi `ttsAutoStereoDownmix == false`**: Bluetooth (`isBluetooth`), tốc độ ≠ 1x, và phim Stereo 2.0 vẫn chạy PCM 2.0 an toàn mà không cần đụng vào cài đặt gốc.

### 2. Bảo vệ Startup Tunneling & Khôi Phục Gốc Khi Tắt TTS (`C-01`, `C-02`, `C-03`, `C-04`)
- **`PlayerRuntimeControllerInitialization.kt`**:
  - Đưa bước tính `effectiveStereoConfig` lên trước khối `trackSelector`.
  - Dùng `effectiveStereoConfig.disableTunneling` thay cho `forceStereoForTts` ở `L827`, `L831`, `L1274`.
  - Khi `ttsEnabled == false`, `effectiveStereoConfig.disableTunneling == false` → `tunnelingActive` giữ nguyên 100% logic gốc.
  - Khi tính `deviceSupportsAc3Output` cho TTS 5.1 AC-3: nếu `!playerSettings.forceOpticalPassthrough && playerSettings.surroundFormatMode == SurroundFormatMode.MANUAL && !playerSettings.allowAc3Passthrough` → `false` (tôn trọng lựa chọn tắt AC-3 của người dùng).
- **`PlaybackSpeedAwareAudioSink.kt`**:
  - Trong `supportsAc3DirectOutput()` (chỉ dùng cho nhánh TTS AC-3 Mix): nếu `!forceAc3Support && isPolicyDeniedPassthrough(probe)` → trả `false`. **Không sửa** `getFormatSupport()`, `shouldRejectDirectPlayback()`, hay `setPassthroughPolicy()` gốc.
- **`PlayerRuntimeControllerSurroundResolve.kt` & `PlayerRuntimeControllerAudioDelayRoutes.kt`**:
  - Thêm `isTtsAc3MixActive()` và `isTtsAudioRouteOverrideActive() = isTtsStereoForceActive() || isTtsAc3MixActive()`.
  - Bảo vệ tại `SurroundResolve.kt:96, 131` và `AudioDelayRoutes.kt:117, 220, 263`.
  - Trong `applyEffectiveAudioStereoModeInPlace`: khi vừa tắt TTS (`!config.forceStereoForTts && !config.ttsAc3SurroundMix` sau khi trước đó có bật TTS override), khôi phục đúng `lastAppliedSurroundResolve` và kích hoạt làm mới `applySurroundResolutionInPlace("tts_disabled")` bất đồng bộ để cài đặt gốc của nhà phát triển luôn đúng với thiết bị HDMI hiện tại.
  - Dọn cảnh báo `Condition is always 'true'` ở `L369`.
- **`PlayerRuntimeControllerObservers.kt`**:
  - Trong `observeSubtitleTts()`: dùng chung helper `resolveEffectiveStereoAudioConfig(config)` để so sánh `sinkDesynced` với trạng thái hiệu lực thực tế, tránh re-apply thừa khi kéo slider lúc fallback.
- **`PlayerRuntimeControllerPlaybackEvents.kt`**:
  - Trong `updateAudioControlAvailability()`: thêm `&& !isTtsAc3MixActive()` vào `isCenterMixAvailable`, và gọi lại ở cuối `applyEffectiveAudioStereoModeInPlace()`.

### 3. UI Chỉ Trong Phạm Vi TTS & Đổi Tên Menu Tiếng Việt (`M-02`, `M-04`, `UI-LABEL-01`)
- **`SubtitleTtsOverlay.kt` & `PlayerScreen.kt`**: Thêm `supportsSurroundAc3Mix: Boolean = true` (truyền `!uiState.isUsingMpvEngine` hoặc kiểm tra engine ExoPlayer) để ẩn mục 5.1 AC-3 Mix và thanh trượt kênh vòm khi dùng MPV.
- **`PlaybackAudioSettings.kt`**: Chỉ trong khối `if (settings.ttsEnabled)` (ngay dưới nút `tts_surround_ac3_mix_title`), hiển thị 1 `SettingsNote` ngắn khi `isExoEngine && settings.ttsSurroundAc3MixEnabled` và có xung đột mềm với cài đặt nâng cao (hoặc cảnh báo nếu Manual Surround đang tắt AC-3). **Không chạm vào bất kỳ dòng cài đặt gốc nào khác trong file.**
- **`app/src/main/res/values-vi/strings.xml`**:
  - `settings_playback` (dòng 538): `"Phát lại"` → **`"Cài đặt Player"`**
  - `essential_playback_header_title` (dòng 609): `"Phát lại"` → **`"Cài đặt Player"`**
  - `playback_title` (dòng 739): `"Cài đặt phát lại"` → **`"Cài đặt Player"`**
  - Giữ nguyên bản tiếng Anh `values/strings.xml` và toàn bộ chuỗi kỹ thuật khác.

---

## 3. Sơ Đồ Phụ Thuộc Thực Thi (Dependency Chain)

```mermaid
flowchart TD
    P1["Phase 1: DataStore TTS Mutual Exclusion & Read Normalization (M-01)"]
    P2["Phase 2: TTS AC-3 Policy & Sink Compatibility (C-03)"]
    P3["Phase 3: TTS Runtime Guards — Tunneling, SurroundResolve, Observers, AudioControl (C-01, C-02, C-04, M-03, L-01)"]
    P4["Phase 4: TTS Overlay MPV Guard, TTS Context Note & Rename Menu 'Cài đặt Player' (M-02, M-04, UI-LABEL-01)"]
    P5["Phase 5: Unit Tests (bao gồm test chứng minh TTS=OFF giữ nguyên 100% gốc) & Build"]

    P1 --> P3
    P2 --> P3
    P3 --> P4
    P1 --> P4
    P4 --> P5
```

---

## 4. Phân Rã Nhiệm Vụ Thực Thi (Phase Breakdown)

### Phase 1: DataStore Mutual Exclusion Chỉ Cho TTS (`AUDIO-AUDIT-01`)
- **File**: `app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt`
- `setTtsSurroundAc3MixEnabled(true)` tự tắt `ttsAutoStereoDownmix`; `setTtsAutoStereoDownmix(true)` tự tắt `ttsSurroundAc3MixEnabled`; chuẩn hóa read flow nếu dữ liệu cũ bật cả 2.

### Phase 2: Tôn Trọng Cài Đặt AC-3 Gốc Trong Nhánh TTS (`AUDIO-AUDIT-02`)
- **File**: `PlaybackSpeedAwareAudioSink.kt`, `TtsAudioStereoPolicy.kt`
- `supportsAc3DirectOutput()` tôn trọng `isPolicyDeniedPassthrough(probe)` khi `!forceAc3Support`; thêm hàm thuần `isAc3AllowedBySettings(settings)` dùng riêng cho quyết định kích hoạt TTS 5.1 AC-3.

### Phase 3: Vá Xung Đột Runtime Chỉ Trong Nhánh TTS (`AUDIO-AUDIT-03`)
- **File**: `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerSurroundResolve.kt`, `PlayerRuntimeControllerAudioDelayRoutes.kt`, `PlayerRuntimeControllerObservers.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`
- Vá `C-01`, `C-02` (kèm khôi phục `applySurroundResolutionInPlace` khi tắt TTS), `C-04`, `M-03`, `L-01`.

### Phase 4: UI TTS & Đổi Tên Menu "Cài đặt Player" (`AUDIO-AUDIT-04`)
- **File**: `PlaybackAudioSettings.kt` (chỉ trong khối TTS), `SubtitleTtsOverlay.kt`, `PlayerScreen.kt`, `values/strings.xml`, `values-vi/strings.xml`
- Vá `M-02`, `M-04`, `UI-LABEL-01`.

### Phase 5: Kiểm Thử Tự Động & Biên Dịch Đa Biến Thể (`AUDIO-AUDIT-05`)
- Viết mới `PlayerSettingsDataStoreTtsMutualExclusionTest.kt`, mở rộng `TtsAudioStereoPolicyTest.kt` (có riêng nhóm test chứng minh **`ttsEnabled == false` giữ nguyên 100% mọi cờ gốc**: `tunneling`, `downmix`, `forceOptical`, `deniedTranscodeMimes`), và mở rộng `PlaybackSpeedAwareAudioSinkTest.kt`.
- Chạy unit tests + compile cả `FullDebug` và `PlaystoreDebug`.

---

## 5. Kế Hoạch Xác Minh (Verification Plan)

### Kiểm thử tự động
```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests "com.nuvio.tv.data.local.PlayerSettingsDataStoreTtsMutualExclusionTest" --tests "com.nuvio.tv.ui.screens.player.TtsAudioStereoPolicyTest" --tests "com.nuvio.tv.ui.screens.player.PlaybackSpeedAwareAudioSinkTest" --tests "com.nuvio.tv.core.tts.*"
.\gradlew.bat :app:compileFullDebugKotlin :app:compilePlaystoreDebugKotlin
```

### Kiểm thử thủ công trên Android TV
1. **Xác nhận không ảnh hưởng cài đặt gốc khi TTS TẮT**: Tắt TTS → kiểm tra Passthrough (TrueHD/DTS/EAC-3/AC-3), Tunneling, Downmix, Force Optical, Manual Surround hoạt động y hệt bản gốc.
2. **Menu Cài đặt chính**: Mở Cài đặt (Tiếng Việt) → mục menu chính và tiêu đề trang hiển thị **`Cài đặt Player`**.
3. **Bật/Tắt 2 chiều TTS**: Bật 2.0 → bật 5.1 AC-3 (nút 2.0 tự tắt ngay trên cả Settings & Overlay) → bật lại 2.0 (nút 5.1 AC-3 tự tắt).
4. **Tunneling + TTS 5.1 AC-3 (`C-01`)**: `Decoder = 1` + `Tunneling = Bật` + `TTS 5.1 AC-3 = Bật` → phim 5.1 khởi phát mượt, không treo; tắt TTS → Tunneling & Surround gốc khôi phục lại bình thường.
5. **Manual Surround tắt AC-3 (`C-03`)**: Tắt AC-3 ở Manual Surround → TTS 5.1 AC-3 tôn trọng cài đặt gốc, không gây lỗi sink, và Settings hiện cảnh báo rõ ngay dưới mục TTS.
6. **MPV Overlay (`M-02`)**: Đang phát bằng MPV → mở TTS Overlay không hiện nút 5.1 AC-3 và thanh trượt kênh vòm.
