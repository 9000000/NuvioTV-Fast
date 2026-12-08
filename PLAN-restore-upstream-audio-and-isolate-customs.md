# PLAN: Khôi Phục Mã Âm Thanh Về Dự Án Gốc (`upstream/dev`) & Cô Lập Hoàn Toàn Các Tùy Chỉnh Mới

> [!IMPORTANT]
> **Mục tiêu cốt lõi ("Zero-Impact When Off"):** Khôi phục toàn bộ đường dẫn âm thanh lõi về **đúng 100% nguyên bản dự án gốc (`upstream/dev` — `NuvioMedia/NuvioTV`)**, sau đó áp dụng lại các tùy chỉnh của bạn theo **kiến trúc Decorator / Bridge tách biệt hoàn toàn** sao cho:
> 1. Khi tắt tùy chỉnh → luồng âm thanh chạy **y hệt 100% mã gốc**, không thể xảy ra xung đột hay hồi quy (regression).
> 2. Khi bật tùy chỉnh → tùy chỉnh hoạt động độc lập trong lớp bọc riêng, không sửa phá logic bên trong các lớp gốc (`PlaybackSpeedAwareAudioSink`, `PlaybackSpeedAwareAudioRenderer`, `PlayerRuntimeControllerAudioDelayRoutes`, `PlaybackAudioSettings`).
> 3. Khi đồng bộ `upstream/dev` về sau → gần như **0 xung đột merge** ở các tệp âm thanh lõi.

---

## 1. Phân Tích Hiện Trạng & Phân Tách 3 Lớp Mã Âm Thanh Trên Nhánh `tet2`

Qua đối chiếu Git trực tiếp giữa `upstream/dev` (`NuvioMedia/NuvioTV`) và `HEAD` (`tet2`), toàn bộ mã âm thanh hiện tại đang trộn lẫn **3 nguồn khác nhau** vào chung các tệp lõi:

| Lớp | Nguồn gốc | Thành phần hiện có | Mức độ xâm lấn vào mã gốc hiện tại |
| :--- | :--- | :--- | :--- |
| **Lớp A (Gốc)** | `upstream/dev` (`NuvioMedia/NuvioTV`) | `PlaybackAudioSettings` (Ngôn ngữ, Skip Silence, Night Mode, Delay theo thiết bị, Decoder Priority, FFmpeg Downmix + Channels/MaintainOriginal/LFE, Tunneling + USB guard, Force AC-3 Optical), `AudioSelectionOverlay`, `GainAudioProcessor`, `NightModeAudioProcessor`, `PlaybackSpeedAwareAudioSink` (~150 dòng: chỉ Bluetooth + Speed != 1x + PCM recovery), `PlaybackSpeedAwareAudioRenderer`, `PlayerRuntimeControllerAudioDelayRoutes`, `AudioDelayMediaSource`, `AudioOutputRouteDetector`, `PlayerAudioFallbackPolicy`, `audiosync/`, `ffmpeg-decoder-downmix` gốc. | Là **chuẩn tham chiếu** cần khôi phục nguyên bản. |
| **Lớp B (Fork)** | Fork `ysosrs123` (commit `bc78e5fa5`) | **IEC 61937 HBR Passthrough** (`iec/*` — 9 tệp), **Auto/Manual Surround** (`SurroundFormatResolver`, `AudioPassthroughPolicy`, `DeniedTranscodePlanner`, `AudioChainProbe`, `AudioRejectionReverifier`, `SurroundRecheckGuard`, `PlayerRuntimeControllerSurroundResolve`), **Tunneling AV Sync Watchdog** (`PlayerTunnelAvSyncPolicy`), **Audio Monitor & Pacer** (`PlaybackAudioSinkMonitor`, `PassthroughWaterLevelPacer`, `PassthroughOutputReturn`, `PlayerAudioBitrateMeter`). | Xâm lấn **rất sâu** vào `PlaybackSpeedAwareAudioSink` (+380 dòng), `PlaybackSpeedAwareAudioRenderer`, `PlayerRuntimeControllerInitialization`, `PlayerRuntimeControllerAudioDelayRoutes`, `PlaybackAudioSettings`, `FfmpegAudioRenderer`, `PlayerSettingsDataStore`. |
| **Lớp C (Tùy chỉnh của bạn)** | Commits `88276be2f`, `2864588ec`, `a7a757b2a` | **Offline TTS Subtitle** (`core/tts/*` — 9 tệp, `SubtitleTtsOverlay`, `PlayerTtsVolumeDuckingPolicy`, `PlayerSubtitleVisibilityPolicy`), **TTS 2.0 Auto-Stereo** (`TtsAudioStereoPolicy`, `TtsStereoDownmixAudioProcessor`), **TTS 5.1 AC-3 Realtime Mix** (`FfmpegTtsPcmSink` + native `TtsMixState` trong `ffmpeg-decoder-downmix/src/main/jni/ffmpeg_jni.cc`). | Đang chèn thẳng vào `PlaybackSpeedAwareAudioSink`, `PlaybackSpeedAwareAudioRenderer`, `PlayerRuntimeControllerInitialization`, `PlayerRuntimeControllerAudioDelayRoutes`, `PlaybackAudioSettings`, `FfmpegAudioRenderer`. |

> [!WARNING]
> **Nguyên nhân gốc rễ gây xung đột liên hoàn:** Cả **Lớp B (Fork IEC/Surround)** và **Lớp C (Offline TTS)** đều sửa trực tiếp vào cùng một lớp `PlaybackSpeedAwareAudioSink` (phình từ 150 → 536 dòng) và cùng một hàm `initializePlayer()`. Bất kỳ thay đổi nào ở 1 lớp đều làm vỡ điều kiện của 2 lớp còn lại (ví dụ: Surround Manual AC-3 chặn Force Optical, TTS AC-3 Mix làm kẹt `ffmpegTtsPcmSink` khi đổi speed/track, Force Optical + Tunneling gây race, v.v.).

---

## 2. Kiến Trúc Đích: Cô Lập Bằng Decorator & Bridge (Zero-Conflict)

Thay vì chèn logic tùy chỉnh vào bên trong các tệp gốc của `upstream/dev`, ta tách rạch ròi theo **mô hình lớp bọc (Decorator Chain)** và **cầu nối (Bridge/Extension)**:

```mermaid
flowchart TD
    subgraph UPSTREAM_CORE ["Lớp A: 100% Mã Gốc upstream/dev (KHÔNG CHÈN LOGIC TÙY CHỈNH)"]
        DAS["DefaultAudioSink (upstream: Gain + NightMode)"]
        AST["AudioSyncTaps (upstream)"]
        PSAS["PlaybackSpeedAwareAudioSink (upstream nguyên bản ~150 dòng: Speed + BT)"]
        PSAR["PlaybackSpeedAwareAudioRenderer (upstream nguyên bản)"]
        FFM_UP["FfmpegAudioRenderer (upstream: Downmix + CenterMix + LFE + Optical)"]
        DAS --> AST --> PSAS
    end

    subgraph OPTIONAL_FORK ["Lớp B (Tùy chọn): Cô lập riêng nếu bạn muốn giữ IEC/Surround"]
        IEC_DEC["IecPassthroughAudioSink (chỉ bọc khi bật & !useSystemPassthrough)"]
        SURR_DEC["SurroundPolicyAudioSinkDecorator (ForwardingAudioSink độc lập)"]
        IEC_DEC -.-> SURR_DEC
    end

    subgraph CUSTOM_TTS ["Lớp C (Tùy chỉnh của bạn): Module Cô Lập Hoàn Toàn"]
        TTS_DEC["TtsAudioSinkDecorator (ForwardingAudioSink độc lập)"]
        TTS_REN["TtsAudioRoutingRenderer (bọc/kế thừa mỏng, OFF = pass-through 100%)"]
        TTS_CTRL["PlayerRuntimeControllerTtsAudio.kt (file riêng)"]
        TTS_UI["PlaybackTtsSettingsSection.kt (file UI riêng)"]
        TTS_FFM["FfmpegTtsMixBridge (JNI/Java tách riêng trong ffmpeg-decoder-downmix)"]
    end

    PSAS --> |"Nếu giữ Lớp B"| SURR_DEC
    PSAS --> |"Nếu bỏ Lớp B (Khuyến nghị)"| TTS_DEC
    SURR_DEC --> TTS_DEC
    TTS_DEC --> |"ttsEnabled == false: 100% no-op"| PSAR
    TTS_DEC --> |"ttsEnabled == true: Stereo PCM hoặc 5.1 AC-3 Mix"| TTS_REN
    TTS_CTRL --> TTS_DEC
    TTS_CTRL --> TTS_FFM
```

### Quy tắc bất biến của kiến trúc mới
1. **Các tệp gốc `upstream/dev` giữ nguyên cấu trúc và logic gốc:**
   - `PlaybackSpeedAwareAudioSink.kt` — **chỉ 150 dòng nguyên bản** (Bluetooth + PlaybackSpeed + initialForcePcm), KHÔNG chứa bất kỳ biến `tts*`, `passthroughPolicy`, `iecSink`, `pacer` nào!
   - `PlaybackSpeedAwareAudioRenderer.kt` — giữ nguyên bản, chỉ chấp nhận tối đa 1 callback predicate duy nhất `private val shouldDeferToExtensionDecoder: (Format) -> Boolean = { false }` (mặc định luôn `false`, 0 phụ thuộc ngược vào TTS hay Surround!).
   - `PlayerRuntimeControllerAudioDelayRoutes.kt` — giữ nguyên bản `upstream/dev` (chỉ Audio Delay theo route + Bluetooth switch), chỉ phát sự kiện `onAudioOutputRouteChangedHook()` cho các module ngoài đăng ký.
   - `PlaybackAudioSettings.kt` — giữ nguyên bản `upstream/dev`, chỉ chèn đúng **1 lời gọi** `PlaybackTtsSettingsSection(...)` (và nếu giữ Lớp B thì 1 lời gọi `SurroundForkSettingsSection(...)`) ở vị trí cố định.
2. **Mọi tùy chỉnh TTS nằm gọn trong các tệp riêng (`*Tts*.kt`):**
   - `TtsAudioSinkDecorator.kt`: kế thừa `ForwardingAudioSink(delegate)`. Khi `!ttsStereoForce && !ttsAc3MixMode`: mọi hàm `getFormatSupport`, `getFormatOffloadSupport`, `configure`, `handleBuffer` **gọi thẳng `super.*` không can thiệp bất cứ gì**.
   - `PlayerRuntimeControllerTtsAudio.kt`: tập trung toàn bộ vòng đời TTS audio (khởi tạo config, phản hồi bật/tắt TTS, đổi tốc độ phát, đổi track 5.1 ↔ 2.0, kết nối/ngắt Bluetooth, gắn/gỡ `ffmpegTtsPcmSink`, ducking âm lượng phim, và xử lý riêng MPV).
   - `TtsStereoDownmixAudioProcessor.kt`: chỉ đặt vào chuỗi `AudioProcessor` khi `ttsEnabled` có thể dùng, ở trạng thái `enabled = false` luôn trả `AudioFormat.NOT_SET` (zero overhead).
   - **Tách biệt trạng thái DataStore**: Các khóa `tts_*` tuyệt đối không ghi đè bất kỳ khóa gốc nào (`decoder_priority`, `downmix_enabled`, `tunneling_enabled`, `force_optical_passthrough`) — và khi `ttsEnabled == false`, `TtsAudioStereoPolicy` luôn trả trạng thái `INACTIVE` (không sửa đổi bất kỳ tham số nào truyền vào `SubtitleOffsetRenderersFactory` gốc!).
3. **Cách ly với `PlaybackStatsOverlay` & `PlayerPlaybackAnalyticsDiagnostics`:**
   - Các trường `audioRoute`, `audioJitter`, `nativeAudioUnderruns`, `PlayerAudioBitrateMeter` đều đã thiết kế nullable (`?`). Nếu gỡ Lớp B, stats HUD vẫn chạy bình thường (chỉ không hiển thị 3 chỉ số monitor của fork) mà không lỗi biên dịch.

---

## 3. Kế Hoạch Triển Khai Theo Từng Phase (Phase-by-Phase Breakdown)

### Phase 1: Khôi Phục 100% Lõi Âm Thanh Về Nguyên Bản `upstream/dev`
> [!CAUTION]
> **Nguyên tắc an toàn:** Chỉ khôi phục các tệp/đoạn mã **âm thanh**, tuyệt đối **KHÔNG** đụng tới các tùy chỉnh ngoài âm thanh của nhánh `tet2` (Leanback Native, Home/Detail UI, LiveTV, TorrServer, Usenet, DV7/libdovi, Buffer/Network/Parallel, v.v.).

- **`ISO-01` — Khôi phục 4 tệp âm thanh lõi về đúng `upstream/dev`:**
  - `PlaybackSpeedAwareAudioSink.kt` ← khôi phục 100% từ `upstream/dev`.
  - `PlaybackSpeedAwareAudioRenderer.kt` ← khôi phục từ `upstream/dev` + thêm đúng 1 tham số mặc định `shouldDeferToExtensionDecoder: (Format) -> Boolean = { false }`.
  - `PlayerRuntimeControllerAudioDelayRoutes.kt` ← khôi phục từ `upstream/dev` + thêm đúng 1 hook gọi `onTtsAudioRouteChanged()` khi đổi route.
  - `PlaybackAudioSettings.kt` ← khôi phục từ `upstream/dev` (về đúng cấu trúc gốc gọn gàng, giữ đúng `enabled = enabled && settings.isPreferAppDecoder` nguyên bản của upstream!).
- **`ISO-02` — Làm sạch phần âm thanh trong `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerObservers.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerRuntimeControllerTracks.kt`:**
  - Khôi phục phần khởi tạo Audio (`buildAudioSink`, `buildAudioRenderers`, `trackSelector` tunneling/audio, `applyAudioAmplification`, `applyNightMode`, `applyCenterMixLevel`, `updateAudioControlAvailability`, `buildStableAudioCapabilities`) về đúng nguyên bản `upstream/dev`.
  - Chỉ giữ lại **2 điểm cắm (extension points)** siêu mỏng:
    1. `buildAudioSink()` cho phép bọc thêm `audioSinkDecorator: (AudioSink) -> AudioSink = { it }`.
    2. Các hook sự kiện nhỏ (1 dòng gọi hàm trong `PlayerRuntimeControllerTtsAudio.kt`) tại: init, tracks changed, speed changed, route changed, release.
- **`ISO-03` — Xử lý Lớp B (Cụm Fork `ysosrs123`: IEC 61937 + Auto/Manual Surround + Tunnel Watchdog):**
  - **Phương án 1 (Khuyến nghị — Sạch tuyệt đối):** Gỡ bỏ hoàn toàn các tệp và cài đặt Lớp B (`iec/*`, `SurroundFormatResolver`, `AudioPassthroughPolicy`, `DeniedTranscodePlanner`, `AudioChainProbe`, `AudioRejectionReverifier`, `SurroundRecheckGuard`, `PlayerRuntimeControllerSurroundResolve`, `PlayerTunnelAvSyncPolicy`, `PlaybackAudioSinkMonitor`, `PassthroughWaterLevelPacer`, `PassthroughOutputReturn`, `PlayerAudioBitrateMeter`, và các key/UI tương ứng trong `PlayerSettingsDataStore` / `PlaybackSettingsViewModel` / `PlaybackSettingsModel`), giữ lại `PlaybackStatsOverlay` hoạt động an toàn với các giá trị audio monitor = `null`.
  - **Phương án 2 (Nếu bạn vẫn muốn giữ IEC + Auto Surround):** Giữ nguyên các tệp Lớp B nhưng tách toàn bộ phần nối của chúng ra 2 lớp decorator độc lập (`SurroundIecAudioSinkDecorator.kt` + `PlayerRuntimeControllerSurroundBridge.kt`), hoàn toàn tách rời khỏi `PlaybackSpeedAwareAudioSink.kt` gốc và tách rời khỏi `TtsAudioSinkDecorator.kt`.

---

### Phase 2: Đóng Gói & Áp Dụng Lại Toàn Bộ Tùy Chỉnh Offline TTS Độc Lập Hoàn Toàn
- **`ISO-04` — Tạo `TtsAudioSinkDecorator.kt` (thay thế hoàn toàn code TTS từng chèn vào `PlaybackSpeedAwareAudioSink.kt`):**
  - Kế thừa `ForwardingAudioSink(delegate)`.
  - Chịu trách nhiệm riêng cho:
    - `ttsForceStereoPcm` (ép decode sang PCM 2.0 để trộn với Google TTS khi `ttsEnabled && ttsAutoStereoDownmix`).
    - `ttsAc3MixMode` + `supportsAc3DirectOutput()` + `shouldRouteToFfmpegForTtsAc3Mix(format)` (chuyển hướng đa kênh sang FFmpeg để mix TTS vào kênh Center và encode AC-3 5.1).
    - `pendingPcmReconfigure` (tái cấu hình PCM 5.1 ↔ 2.0 tại chỗ cho `TtsStereoDownmixAudioProcessor` không cần restart video).
    - Theo dõi trạng thái `isDirectBitstreamActive()` phục vụ ducking âm lượng phim (không cần đụng vào `PlaybackSpeedAwareAudioSink` gốc).
  - **Đảm bảo Zero-Impact:** Khi `!ttsForceStereoPcm && !ttsAc3MixMode`, mọi phương thức chuyển tiếp thẳng sang `delegate` (`PlaybackSpeedAwareAudioSink` gốc).
- **`ISO-05` — Tạo `PlayerRuntimeControllerTtsAudio.kt` (tập trung 100% logic TTS audio ra khỏi các file controller gốc):**
  - Tách toàn bộ hàm `resolveEffectiveTtsAudioConfig()`, `applyTtsAudioModeInPlace(reason)`, `observeSubtitleTts()`, `syncTtsPlaybackActive()`, `applyMpvTtsAudioModeInPlace()` về 1 tệp duy nhất.
  - Khi `ttsEnabled == false`: **không can thiệp** vào `decoderPriority`, `downmixEnabled`, `tunneling`, `forceOpticalPassthrough`, `volume` của mã gốc.
  - Xử lý gọn tất cả edge cases đã kiểm chứng:
    - Đổi tốc độ phát (`!= 1.0x`) → tự hạ TTS AC-3 Mix về PCM và gỡ `ffmpegTtsPcmSink`, trả về `1.0x` tự nối lại.
    - Đổi track âm thanh (`5.1 ↔ 2.0`) → tự đồng bộ `ffmpegTtsPcmSink` không bị mất tiếng TTS.
    - Bluetooth kết nối/ngắt → tự nhường Bluetooth PCM 2.0, không xung đột với Bluetooth route gốc của `upstream/dev`.
    - MPV (cả `AUTO` và `MVP_PLAYER`) → dùng `shouldForceStereoPcmForMpv()` để không bị mất stereo TTS khi bật `ttsSurroundAc3MixEnabled`.
- **`ISO-06` — Cô lập UI & DataStore cho TTS:**
  - Tách toàn bộ UI TTS khỏi `PlaybackAudioSettings.kt` sang tệp mới `PlaybackTtsSettingsSection.kt` (gồm cả `PlaybackTtsSettingsRows` và `TtsVoiceDialog`). `PlaybackAudioSettings.kt` gốc chỉ gọi 1 dòng `PlaybackTtsSettingsSection(settings, onUpdate, onOpenDialog)`.
  - Giữ toàn bộ khóa `tts_*` thành 1 block độc lập cuối `PlayerSettings` / `PlayerSettingsDataStore.kt` và đưa `tts_auto_stereo_downmix`, `tts_surround_ac3_mix_enabled` vào `localOnlyPlayerProfileSettingsKeys` của `ProfileSettingsSyncService.kt`.
- **`ISO-07` — Cô lập `ffmpeg-decoder-downmix` (nếu giữ TTS 5.1 AC-3 Mix):**
  - Khôi phục `FfmpegAudioRenderer.java`, `FfmpegAudioDecoder.java`, `ffmpeg_jni.cc` về sát `upstream/dev` (loại bỏ `deniedTranscodeMimes` nếu chọn Phương án 1 gỡ Lớp B).
  - Giữ phần `TtsMixState` và `setTtsMixConfig` được kiểm soát chặt bằng cờ `if (ttsAc3MixEnabled)` ở đầu hàm — khi `ttsAc3MixEnabled == false`, đường giải mã/downmix/optical của FFmpeg chạy **100% y hệt nguyên bản `upstream/dev`**.
  - Lưu ý: giữ bản sửa an toàn nhỏ `sinkSupportsFormat(ac3OutputFormat(format))` hoặc xử lý trong lớp bọc riêng để TTS 5.1 AC-3 Mix không ảnh hưởng đường Optical gốc.

---

### Phase 3: Tùy Chọn Bảo Vệ Chống Xung Đột Giữa Các Cài Đặt Gốc (Tối Thiểu, Không Phá Gốc)
- **`ISO-08` — Kiểm tra các cải tiến nhỏ hoàn toàn tương thích gốc:**
  - Giữ lại sửa lỗi rõ ràng trong `ProfileSettingsSyncService.kt` (chỉ thêm các khóa phần cứng mới còn tồn tại vào `localOnlyPlayerProfileSettingsKeys`).
  - Xác nhận `Force Optical + Tunneling` ở mã gốc `upstream/dev` hành xử ra sao: nếu muốn giữ `upstream/dev` 100% nguyên bản thì giữ đúng `isTunnelingCompatible = !isPreferAppDecoder`; nếu muốn giữ bản vá an toàn `!isForceOpticalActive` thì tách thành 1 ghi chú rõ ràng trong plan.

---

### Phase 4: Kiểm Chứng Toàn Diện (Verification Plan)
- **`ISO-09` — Unit Tests Cô Lập & Hồi Quy:**
  - Cập nhật/chạy bộ test cho `TtsAudioSinkDecoratorTest` (mới): chứng minh khi `ttsEnabled == false`, mọi lời gọi (`getFormatSupport`, `getFormatOffloadSupport`, `configure`, `handleBuffer`, `setPlaybackParameters`) chuyển tiếp nguyên bản tới `PlaybackSpeedAwareAudioSink` gốc với **0 thay đổi hành vi**.
  - Chạy lại toàn bộ test gốc của `upstream/dev` (`BluetoothAudioRoutePolicyTest`, `NightModeAudioProcessorTest`, `PlayerAudioFallbackPolicyTest`, `StreamAudioDelayTest`, `UsbAudioRouteTunnelingTest`, `AudioTrackFailureClassificationTest`, `AudioSubtitleSyncTest`).
  - Chạy toàn bộ test TTS (`TtsAudioStereoPolicyTest`, `TtsStereoDownmixAudioProcessorTest`, `PlayerTtsVolumeDuckingPolicyTest`, `SubtitleTtsCoordinatorLifecycleTest`, `SubtitleTtsTimingCalculatorTest`, `PlayerSettingsDataStoreTtsMutualExclusionTest`).
  - Chạy `.\gradlew.bat :app:testFullDebugUnitTest` và `.\gradlew.bat :app:assembleFullDebug` (kiểm tra build APK thành công 100%).
- **`ISO-10` — Ma Trận Kiểm Thử Thủ Công Trên TV / Box:**
  1. **TTS = OFF**: Kiểm tra Passthrough (AC-3/E-AC-3/DTS/TrueHD), Downmix 2.0/5.1 + Center Mix + LFE, Force Optical AC-3, Tunneling, Night Mode, Gain, Bluetooth, Playback Speed `1.25x` → xác nhận **hành xử 100% giống app gốc `NuvioTV`**.
  2. **TTS = ON (2.0 Stereo)**: Bật/tắt TTS giữa phim 5.1 Passthrough và 5.1 PCM → tự hạ về 2.0 Stereo PCM để đọc + duck tiếng phim, tắt TTS khôi phục ngay passthrough/5.1 gốc.
  3. **TTS = ON (5.1 AC-3 Mix)**: Bật/tắt TTS trên phim 5.1/7.1 → trộn tiếng Việt vào kênh Center xuất AC-3 5.1; thử đổi tốc độ `1.25x` → `1.0x`, đổi track `5.1` → `2.0` → `5.1`, kết nối/ngắt Bluetooth → không mất tiếng TTS, tắt TTS trả lại nguyên trạng gốc.
  4. **MPV (`AUTO` / `MVP_PLAYER`)**: Bật TTS với cả 2 chế độ (2.0 và 5.1 AC-3) → MPV luôn ép Stereo PCM đọc mượt.

---

## 4. Phân Công Tác Vụ (Surgical Task Distribution)

| Task ID | Phase | Chuyên gia phụ trách | Tệp đích chính |
| :--- | :---: | :--- | :--- |
| `ISO-01` | Phase 1 | `upstream-restore-specialist` | `PlaybackSpeedAwareAudioSink.kt`, `PlaybackSpeedAwareAudioRenderer.kt`, `PlayerRuntimeControllerAudioDelayRoutes.kt`, `PlaybackAudioSettings.kt` |
| `ISO-02` | Phase 1 | `upstream-restore-specialist` | `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerObservers.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerRuntimeControllerTracks.kt` |
| `ISO-03` | Phase 1 | `fork-cleanup-specialist` | `iec/*`, `Surround*`, `AudioChainProbe.kt`, `AudioRejectionReverifier.kt`, `PlayerTunnelAvSyncPolicy.kt`, `PlayerSettingsDataStore.kt`, `PlaybackSettingsViewModel.kt`, `PlaybackStatsOverlay.kt` |
| `ISO-04` | Phase 2 | `tts-audio-specialist` | `TtsAudioSinkDecorator.kt` *(mới)*, `TtsStereoDownmixAudioProcessor.kt`, `FfmpegTtsPcmSink.kt` |
| `ISO-05` | Phase 2 | `tts-audio-specialist` | `PlayerRuntimeControllerTtsAudio.kt` *(mới)*, `TtsAudioStereoPolicy.kt`, `PlayerRuntimeControllerMpv.kt`, `NuvioMpvSurfaceView.kt` |
| `ISO-06` | Phase 2 | `ui-settings-specialist` | `PlaybackTtsSettingsSection.kt` *(mới)*, `PlaybackAudioSettings.kt`, `ProfileSettingsSyncService.kt` |
| `ISO-07` | Phase 2 | `ffmpeg-native-specialist` | `ffmpeg-decoder-downmix/src/main/java/.../FfmpegAudioRenderer.java`, `FfmpegAudioDecoder.java`, `ffmpeg_jni.cc` |
| `ISO-08` | Phase 3 | `audio-policy-specialist` | `PlayerSettingsDataStore.kt`, `strings.xml`, `values-vi/strings.xml` |
| `ISO-09` | Phase 4 | `qa-verification-specialist` | `TtsAudioSinkDecoratorTest.kt` *(mới)* + toàn bộ bộ test âm thanh & TTS |
| `ISO-10` | Phase 4 | `qa-verification-specialist` | Build `assembleFullDebug` + Checklist kiểm thử thủ công trên thiết bị |

---

## 5. Socratic Gate — 3 Câu Hỏi Cần Bạn Chốt Trước Khi Bắt Đầu

> [!WARNING]
> Để quá trình khôi phục & tách lớp diễn ra **đúng 100% ý bạn ngay từ lần đầu**, bạn vui lòng xác nhận nhanh 3 câu hỏi sau:

1. **Về cụm âm thanh từ fork `ysosrs123` (`IEC 61937 HBR Passthrough`, `Auto/Manual Surround`, `Tunneling AV Sync Watchdog`):**
   - **Chọn 1A *(Khuyến nghị)***: **Gỡ bỏ hoàn toàn** cụm fork này để lõi âm thanh sạch 100% như dự án gốc `NuvioMedia/NuvioTV` (`upstream/dev`), **chỉ giữ lại và cô lập cụm Offline TTS của riêng bạn**.
   - **Chọn 1B**: **Vẫn giữ** cụm IEC + Auto/Manual Surround của fork, nhưng tách nó ra thành 1 lớp Decorator độc lập riêng khỏi mã gốc và tách khỏi TTS.
2. **Về tính năng `TTS 5.1 AC-3 Realtime Mix`:**
   - **Chọn 2A *(Khuyến nghị)***: **Giữ cả 2 chế độ TTS** (`2.0 Stereo PCM` và `5.1 AC-3 Mix`), đặt trọn trong `TtsAudioSinkDecorator` + `PlayerRuntimeControllerTtsAudio.kt` (khi tắt TTS = 0% can thiệp mã gốc).
   - **Chọn 2B**: Chỉ giữ `TTS 2.0 Stereo PCM` (nhẹ nhất, 100% không cần đụng `ffmpeg-decoder-downmix`).
3. **Về vị trí hiển thị cài đặt TTS trong Settings:**
   - **Chọn 3A *(Khuyến nghị)***: Tách code thành tệp `PlaybackTtsSettingsSection.kt` riêng nhưng vẫn hiển thị dưới dạng 1 mục con trong **Âm thanh (Audio)** (quen thuộc, chỉ 1 dòng gọi trong `PlaybackAudioSettings.kt`).
   - **Chọn 3B**: Tách hẳn thành 1 mục độc lập **Thuyết minh (TTS)** riêng biệt ở thanh bên trái của Cài đặt Phát lại (để `PlaybackAudioSettings.kt` giống **100% từng dòng** với `upstream/dev`).
