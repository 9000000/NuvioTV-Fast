# PLAN: Kiểm Toán & Khắc Phục Toàn Bộ Xung Đột Cài Đặt Âm Thanh

> [!CAUTION]
> **Phát hiện nghiêm trọng (P0) trên nhánh `tet2` hiện tại:** Quá trình kiểm toán toàn bộ mã nguồn âm thanh (`PlayerSettingsDataStore`, `PlaybackAudioSettings`, `PlayerRuntimeController*`, `PlaybackSpeedAwareAudioSink`, `FfmpegAudioRenderer`, `NuvioMpvSurfaceView`, `ProfileSettingsSyncService`) cho thấy **3 cụm hệ thống âm thanh lớn đang bị đứt kết nối hoàn toàn (orphaned / dead wiring)** và **9 nhóm xung đột thực tế** giữa TTS, Downmix, Force Optical, Tunneling, Audio Processors (Gain / Night Mode / Skip Silence), MPV và Cloud Sync.

---

## 1. Mục Tiêu Rõ Ràng (Clear Goals)

1. **Khôi phục hoặc làm rõ trạng thái toàn bộ các cài đặt âm thanh đang "chết" (P0)**:
   - Hệ thống **Surround Settings** (`Auto/Manual`, 5 công tắc codec, `Transcode Denied to AC-3`, `Channel Target`, `TV ARC Soundbar`, `Learned Audio Rejections`).
   - Hệ thống **IEC 61937 HBR Passthrough** (`useSystemPassthrough`, `IecPassthroughAudioSink`, `PlaybackAudioSinkMonitor`).
   - Hệ thống **Tunneling AV Sync Watchdog** (`isTunnelingActiveForCurrentPlayback`, `tunnelDeadAudioClasses`, `tunnelingDisabledStreamUrls`) và đồng bộ trạng thái UI `tunnelingEnabled`.
2. **Loại bỏ hoàn toàn các xung đột runtime (P1)**:
   - Xung đột gây treo startup: `Force Optical Passthrough` + `Tunneling` + `decoderPriority = 1`.
   - Xung đột gây mất tiếng TTS: Đổi tốc độ phát (`speed != 1x`) hoặc đổi audio track (`5.1 <-> 2.0`) khi `TTS 5.1 AC-3 Mix` đang bật.
   - Xung đột `Force Optical` / `PCM Fallback` ép `EXTENSION_RENDERER_MODE_PREFER` sang cả video renderer.
   - Xung đột UI kẹt công tắc `Enable Downmix` ở `decoderPriority = 1` (giá trị mặc định).
   - Xung đột DSP giữa `GainAudioProcessor`, `NightModeAudioProcessor`, `Skip Silence` với Passthrough / TTS AC-3 Mix và thứ tự xử lý gây méo tiếng (hard-clipping).
3. **Đồng bộ nhất quán giữa ExoPlayer, MPV, Essential Mode và Cloud Sync (P2)**:
   - Tránh `ttsSurroundAc3MixEnabled` làm vô hiệu hóa `ttsAutoStereoDownmix` trên MPV khi `InternalPlayerEngine = AUTO` hoặc `MVP_PLAYER`.
   - Đưa toàn bộ khóa cấu hình phụ thuộc phần cứng TV/AVR vào `localOnlyPlayerProfileSettingsKeys` trong `ProfileSettingsSyncService`.
   - Chuẩn hóa hành vi `Center Mix`, `Audio Delay`, `Skip Silence` live update và dọn dẹp mã chết.

---

## 2. Báo Cáo Kiểm Toán Chi Tiết Toàn Bộ Xung Đột Hiện Tại

### 2.1. Tổng Hợp Ma Trận Xung Đột (12 Phát Hiện Xác Minh Từ Mã Nguồn)

| Mã | Mức độ | Khu vực | Mô tả xung đột / lỗi thực tế | Vị trí mã nguồn bằng chứng |
| :--- | :---: | :--- | :--- | :--- |
| **C1** | 🔴 P0 | Surround Settings & Passthrough Policy | Toàn bộ 10+ cài đặt Surround (`surroundFormatMode`, 5 công tắc AC-3/E-AC-3/TrueHD/DTS/DTS-HD, `deniedCodecHandling`, `surroundChannelTarget`, `surroundTvArcSoundbar`, `audioRejectionsConfirmed`) **không bao giờ được áp dụng**. `resolveSurroundForRoute()` không được gọi lúc init; `surroundResolveInputs` luôn `null` khiến `applySurroundResolutionInPlace()` luôn `return` ngay dòng đầu; `PlaybackSpeedAwareAudioSink` luôn chạy với `AudioPassthroughPolicy.ALLOW_ALL`. | `PlayerRuntimeController.kt:812`, `PlayerRuntimeControllerInitialization.kt:953-1060,2483-2490`, `PlayerRuntimeControllerSurroundResolve.kt:95` |
| **C2** | 🔴 P0 | IEC 61937 HBR & `useSystemPassthrough` | `IecPassthroughAudioSink` **không bao giờ được khởi tạo hay bọc vào audio sink**. `playerSettings.useSystemPassthrough` không hề được đọc ở runtime; `platformSink` và `pinnedOutputEncodings` không được truyền vào `PlaybackSpeedAwareAudioSink` → công tắc *"Use System Passthrough"*, nút *"Reset IEC Probe"*, `PassthroughOutputReturn` và native stats (`iecUnderrunCount`, `audioClockJitter`) đều vô hiệu. | `PlayerRuntimeControllerInitialization.kt:2442-2494`, `PlaybackSpeedAwareAudioSink.kt:42-44,82-83`, `PlaybackAudioSettings.kt:466-478` |
| **C3** | 🔴 P0 | Tunneling Watchdog & TTS Tunneling State | (a) `isTunnelingActiveForCurrentPlayback` luôn `false`, `tunnelDeadClockSignature` luôn `null`, `maybeScheduleTunnelAvSyncWatchdog()` không bao giờ được gọi, `tunnelingDisabledStreamUrls` không được kiểm tra khi bật tunneling. (b) `tunnelingActive` không trừ `disableTunnelingForTts` khiến `_uiState.tunnelingEnabled` vẫn báo `true` dù TrackSelector đã tắt tunneling cho TTS → làm `tryAudioTrackPcmFallback()` bị chặn nhầm (`if (_uiState.value.tunnelingEnabled) return false`). | `PlayerRuntimeController.kt:810,829,838`, `PlayerRuntimeControllerInitialization.kt:273-283,334-335,843-849`, `PlayerRuntimeControllerObservers.kt:377-379,1154-1160`, `PlayerRuntimeControllerErrorRecovery.kt:379` |
| **H1** | 🟠 P1 | Force Optical + Tunneling + Video Renderer | (a) `PlayerSettings.isTunnelingCompatible` chỉ kiểm tra `decoderPriority != 2`, **quên kiểm tra `forceOpticalPassthrough`**. Khi `decoderPriority == 1` + `tunnelingEnabled == true` + `forceOpticalPassthrough == true`, dòng 961 ép `effectiveDecoderPriority = PREFER (2)` nhưng `tunnelingActive` vẫn `true` → tạo ra đúng tổ hợp cấm **FFmpeg PREFER + Tunneling ON** gây treo startup! (b) `preferSoftwareAudioOnly` không bao gồm `isForcePassthroughActive` và `hasTriedAudioPcmFallback`, nên `EXTENSION_RENDERER_MODE_PREFER` bị lan sang cả `buildVideoRenderers()`. | `PlayerSettingsDataStore.kt:501-505`, `PlayerRuntimeControllerInitialization.kt:959-967,1023-1025,2407-2411` |
| **H2** | 🟠 P1 | TTS 5.1 AC-3 Mix × Speed × Track Switch | (a) Khi đổi tốc độ phát (`OnSetPlaybackSpeed` != 1.0x), sink ngắt `shouldRouteToFfmpegForTtsAc3Mix`, nhưng controller không gọi `applyEffectiveAudioStereoModeInPlace()` → `subtitleTtsCoordinator` vẫn dính `ffmpegTtsPcmSink` → **mất tiếng TTS hoàn toàn**. (b) Khi đổi track âm thanh (`5.1 -> 2.0` hoặc `2.0 -> 5.1`), `PlayerRuntimeControllerTracks.kt` không gọi `applyEffectiveAudioStereoModeInPlace()` → trên track 2.0 FFmpeg không encode AC-3 nhưng `ffmpegTtsPcmSink` không được gỡ → **mất tiếng TTS**. (c) Bật TTS AC-3 Mix lúc `decoderPriority == 0` ép rebuild sang `PREFER (2)` nhưng khi tắt TTS không khôi phục về `0`. | `PlayerRuntimeControllerPlaybackEvents.kt:1991-2003`, `PlayerRuntimeControllerTracks.kt:306`, `PlayerRuntimeControllerAudioDelayRoutes.kt:338-458`, `FfmpegAudioRenderer.java:368-375` |
| **H3** | 🟠 P1 | Downmix Toggle Kẹt UI & Chồng Chéo 3 Lớp Downmix | (a) Tại `PlaybackAudioSettings.kt:330-336`, toggle *"Enable Downmix"* dùng `checked = settings.effectiveDownmixEnabled` (đòi `decoderPriority == 2`) nhưng `enabled = enabled && settings.decoderPriority != 0` → ở mặc định `decoderPriority == 1`, bấm toggle sẽ ghi `downmixEnabled = true` âm thầm nhưng **UI vẫn hiện OFF (kẹt cứng)**; sau này đổi sang `Prefer App (2)` Downmix bất ngờ tự bật! (b) Mặc định `audioOutputChannels = 7.1` khiến phim 5.1 không thực sự downmix (`8 >= 6`), dẫn tới `Center Mix` bị ẩn/khóa khó hiểu. (c) `TtsStereoDownmixAudioProcessor` tự downmix 2.0 ở sink, bỏ qua `downmixLfeLevel`, `maintainOriginalAudioOnDownmix` và làm mất quyền chỉnh `Center Mix`. | `PlaybackAudioSettings.kt:330-359,459-465`, `PlayerSettingsDataStore.kt:308,494-495`, `TtsStereoDownmixAudioProcessor.kt:116-151`, `FfmpegAudioRenderer.java:423-436` |
| **H4** | 🟠 P1 | Gain / Night Mode / Skip Silence × Passthrough & Thứ Tự DSP | (a) `isAudioAmplificationAvailable` và `isNightModeAvailable` luôn `true` trên ExoPlayer ngay cả khi đang **Passthrough** hoặc **TTS 5.1 AC-3 Mix** (đầu ra `ENCODING_AC3` đi qua đường bypass, bỏ qua mọi `AudioProcessor`) → UI cho chỉnh nhưng **hoàn toàn không có tác dụng**. (b) `applyAudioAmplification()`/`applyNightMode()` gọi `notifyAudioProcessingRequirementChanged()` nhưng `PlaybackSpeedAwareAudioSink.shouldRejectDirectPlayback()` không kiểm tra 2 processor này nên không có hiệu ứng. (c) Thứ tự `audioProcessors` đặt `GainAudioProcessor` **trước** `NightModeAudioProcessor` → tăng gain (+10 dB) gây **hard-clipping** trước khi vào compressor/limiter và làm sai ngưỡng `thresholdDb` của Night Mode. (d) `skipSilence` chỉ đọc lúc init, không cập nhật live trong `observeSubtitleSettings()` và xung đột nhịp với TTS. | `PlayerRuntimeControllerInitialization.kt:1217,2466-2472`, `PlayerRuntimeControllerPlaybackEvents.kt:234-303`, `PlaybackSpeedAwareAudioSink.kt:419-432`, `GainAudioProcessor.kt:67-88`, `NightModeAudioProcessor.kt:104-126` |
| **M1** | 🟡 P2 | ExoPlayer vs MPV (đặc biệt chế độ `AUTO`) | Bật `ttsSurroundAc3MixEnabled = true` tự động gán `ttsAutoStereoDownmix = false` trong DataStore. Khi engine là `AUTO` (chọn MPV cho Anime/fallback) hoặc `MVP_PLAYER`, MPV không hỗ trợ AC-3 mix mà chỉ đọc `ttsAutoStereoDownmix` → `forceStereo = false`, khiến **MPV không ép Stereo PCM khi đọc TTS**! Đồng thời `observeSubtitleTts` trên MPV hardcode `isPassthrough = false` thay vì kiểm tra `audio-spdif`. | `PlayerSettingsDataStore.kt:1540-1545,2002-2009`, `PlayerRuntimeControllerMpv.kt:44-51,173-180`, `PlayerRuntimeControllerObservers.kt:1538-1540`, `PlaybackSettingsModel.kt:44-50` |
| **M2** | 🟡 P2 | Cloud Sync (`ProfileSettingsSyncService`) Thiếu Khóa Cục Bộ | 17 khóa âm thanh phụ thuộc phần cứng/AVR của từng TV (`use_system_passthrough`, `surround_*`, `allow_*_passthrough`, `denied_codec_handling`, `audio_rejections_*`, `tunnel_dead_audio_*`, `skip_silence`, `tts_surround_ac3_mix_enabled`, `tts_auto_stereo_downmix`) **chưa nằm trong `localOnlyPlayerProfileSettingsKeys`** → bị đồng bộ giữa các thiết bị khác phần cứng, làm TV/Box B kế thừa danh sách từ chối codec & lỗi tunnel của TV/Box A! | `ProfileSettingsSyncService.kt:81-149`, `PlayerSettingsDataStore.kt:848-869,1014-1015` |
| **M3** | 🟡 P2 | Essential Mode & Migration DataStore | (a) `EssentialPlaybackSettingsContent` cho đổi `decoderPriority` nhưng không cảnh báo ảnh hưởng tới `Downmix`, `Tunneling`, `Force Optical`, `Surround`. (b) `setDownmixLfeLevel()` không đồng nhất với `setAudioOutputChannels()`/`setMaintainOriginalAudioOnDownmix()` (2 hàm kia tự bật `downmixEnabled = true`, hàm LFE thì không). | `EssentialPlaybackSettingsContent.kt:134-140`, `PlayerSettingsDataStore.kt:1626-1644` |
| **M4** | 🟡 P2 | Audio Delay × Buffer Flush & MPV TTS Cue Timing | (a) Khi đổi Bluetooth route giữa 2 chế độ cùng PCM stereo, `applyStoredAudioDelayForCurrentRouteIfEnabled()` đổi `audioDelayUs` nhưng không flush buffer đang nằm trong decoder queue của `AudioDelayMediaSource`. (b) Trên MPV, `getSubtitleCueTimingContext()` chưa cộng `audio-delay` khi căn nhịp TTS như `SubtitleOffsetRenderer` làm trên ExoPlayer. | `PlayerRuntimeControllerAudioDelayRoutes.kt:200-225`, `AudioDelayMediaSource.kt:169-175`, `NuvioMpvSurfaceView.kt:424-441` |
| **M5** | 🟢 P3 | Code Thừa & Comment Lệch Thực Tế | `PlayerRuntimeController.kt:723` còn field & import `LoudnessEnhancer` không sử dụng; KDoc `tryAudioTrackPcmFallback` (`PlayerRuntimeControllerErrorRecovery.kt:360-370`) mô tả cơ chế `1.00001x` cũ không khớp code rebuild hiện tại. | `PlayerRuntimeController.kt:9,723`, `PlayerRuntimeControllerErrorRecovery.kt:360-401` |

---

## 3. Sơ Đồ Kiến Trúc & Chuỗi Phụ Thuộc (Dependency Chains)

```mermaid
flowchart TD
    DS["PlayerSettingsDataStore & Sync"] --> UI["PlaybackAudioSettings / Essential / Overlays"]
    DS --> INIT["PlayerRuntimeControllerInitialization"]

    subgraph P0_BROKEN ["Khu vực P0 đang đứt kết nối"]
        SURR["SurroundFormatResolver & SurroundResolve"]
        IEC["IecPassthroughAudioSink & useSystemPassthrough"]
        TUNW["TunnelAvSyncWatchdog & tunnelDeadAudioClasses"]
    end

    INIT -. "Thiếu wiring (C1)" .-> SURR
    INIT -. "Thiếu wiring (C2)" .-> IEC
    INIT -. "Thiếu wiring (C3)" .-> TUNW

    INIT --> TTSPOL["TtsAudioStereoPolicy"]
    INIT --> RF["SubtitleOffsetRenderersFactory"]
    RF --> SINK["PlaybackSpeedAwareAudioSink"]
    RF --> FFM["FfmpegAudioRenderer (Downmix / AC3 / TTS Mix)"]
    SINK --> DSP["AudioProcessors: TtsDownmix -> Gain -> NightMode"]

    TTSPOL -- "H2: Speed / Track switch không sync" --> FFM
    INIT -- "H1: Optical + Tunneling race & video PREFER" --> RF
    DSP -- "H4: Gain hard-clip trước NightMode; bỏ qua khi Passthrough" --> SINK
    DS -- "M1: ttsSurroundAc3Mix tắt ttsAutoStereo trên MPV" --> MPV["NuvioMpvSurfaceView"]
    DS -- "M2: Rò rỉ hardware audio keys sang Cloud" --> SYNC["ProfileSettingsSyncService"]
```

### Chuỗi phụ thuộc thi công bắt buộc
1. **Bước nền (DataStore & Policy Contracts)** → Phải chốt quy tắc ưu tiên (Precedence) giữa: `Bluetooth` > `TTS (5.1 AC-3 Mix / 2.0 Stereo)` > `Force Optical` > `Surround Policy (Auto/Manual)` > `FFmpeg Downmix` > `Tunneling` > `DSP Processors (NightMode/Gain/SkipSilence)`.
2. **Bước nối mạch P0 (Init & Sink Wiring)** → Chỉ sau khi chốt bảng ưu tiên mới nối `resolveSurroundForRoute`, `IecPassthroughAudioSink`, và `TunnelAvSyncWatchdog` vào `PlayerRuntimeControllerInitialization.kt` để tránh đụng độ với `TtsAudioStereoPolicy`.
3. **Bước sửa xung đột P1 (Runtime Transitions & DSP)** → Dựa trên sink/policy đã nối ở bước 2 để đồng bộ `OnSetPlaybackSpeed`, `onTracksChanged`, `AudioProcessors` order, và `AudioSelectionOverlay` availability.
4. **Bước đồng bộ P2 (MPV, Cloud Sync, UI Guardrails, Tests)** → Độc lập theo từng module sau khi hợp đồng chính sách đã ổn định.

---

## 4. Kế Hoạch Triển Khai Theo Từng Phase (Phase-by-Phase Breakdown)

> [!IMPORTANT]
> **Nguyên tắc ưu tiên thống nhất (Single Source of Truth Audio Precedence Ladder):**
> 1. **Safe Audio / Audio Disabled / Forced PCM Recovery** (an toàn khôi phục lỗi luôn cao nhất).
> 2. **Bluetooth A2DP / LE Audio** (luôn ép 2.0 Stereo PCM, tắt Optical, tắt TTS AC-3 Mix, tắt Tunneling nếu cần).
> 3. **TTS Mode**:
>    - Nếu `ttsSurroundAc3MixEnabled` hợp lệ (ExoPlayer, non-BT, speed == 1.0x, track > 2ch, thiết bị & setting cho phép AC-3, native hỗ trợ): Decode FFmpeg → Mix TTS vào Center → Encode AC-3 5.1; **tắt Tunneling**, **tắt Downmix**, **tắt Gain/NightMode/CenterMix trên UI**.
>    - Nếu `ttsAutoStereoDownmix` (hoặc MPV khi TTS đang bật mà `ttsSurroundAc3MixEnabled` đã tắt auto-stereo): Ép Stereo PCM; **tắt Tunneling**, **tắt Optical**.
> 4. **Force Optical Passthrough** (khi `decoderPriority != 0`): Ép FFmpeg transcode AC-3 5.1 cho non-AC-3 surround; **tắt Tunneling** (tương thích với FFmpeg PREFER), chỉ áp dụng `PREFER` cho audio (`preferSoftwareAudioOnly = true`).
> 5. **Surround Format Policy (`AUTO` / `MANUAL`)**: Áp dụng `AudioPassthroughPolicy`, `deniedTranscodeMimes`, và `inferredChannelTarget` vào `PlaybackSpeedAwareAudioSink` & `FfmpegAudioRenderer`.
> 6. **Manual FFmpeg Downmix** (chỉ khả dụng khi `decoderPriority == 2`, không bị Force Optical / TTS AC-3 Mix ghi đè).
> 7. **IEC 61937 HBR Passthrough** (khi `!useSystemPassthrough`, `!bluetooth`, `!ttsForceStereo`, `!ttsAc3Mix`, `!tunneling`, và `AudioPassthroughPolicy` cho phép TrueHD/DTS-HD).

---

### Phase 1: Khôi Phục Các Mạch Âm Thanh Bị Đứt (P0 — C1, C2, C3)

- **Task P1-1 (`C1`): Nối lại `SurroundFormatResolver` vào `PlayerRuntimeControllerInitialization.kt`**
  - Xây dựng `SurroundResolveInputs` trước khi tạo `SubtitleOffsetRenderersFactory`.
  - Gọi `resolveSurroundForRoute(context, playerSettings, inputs)` và lưu `surroundResolveInputs`, `lastAppliedSurroundResolve`, `lastAppliedSurroundHdmi`, `currentAudioPassthroughPolicy`.
  - Truyền `lastSurround` vào `TtsAudioStereoPolicy.resolveEffectiveOutput(...)` ngay từ lúc init (hiện đang bỏ trống `lastSurround = null` ở dòng 264!).
  - Truyền `passthroughPolicy` vào `PlaybackSpeedAwareAudioSink(...)` và `deniedTranscodeMimes` vào `FfmpegAudioRenderer.applyDownmixSettings(...)`.
  - Đảm bảo `forceAc3Support` cũng bật khi `deniedTranscodeMimes.isNotEmpty()` (theo comment dòng 36 của `PlaybackSpeedAwareAudioSink.kt`).

- **Task P1-2 (`C2`): Nối lại `IecPassthroughAudioSink` & `useSystemPassthrough` vào `buildAudioSink()`**
  - Truyền `useSystemPassthrough = playerSettings.useSystemPassthrough` vào `SubtitleOffsetRenderersFactory`.
  - Khi `!playerSettings.useSystemPassthrough && !bluetoothForcePcm`, bọc `audioSinkForPlayback` bằng `IecPassthroughAudioSink(...)` với `onIecBecameReady` gọi `playbackSpeedAwareAudioSink.notifyAudioProcessingRequirementChanged()`.
  - Truyền `platformSink = baseAudioSink` và `pinnedOutputEncodings` vào `PlaybackSpeedAwareAudioSink` để khôi phục `PlaybackAudioSinkMonitor` và `PassthroughOutputReturn`.
  - Gọi `rearmOutputChecksForNewPlayer()` khi khởi tạo ExoPlayer mới.

- **Task P1-3 (`C3`): Khôi phục Tunneling Watchdog & Đồng Bộ Trạng Thái `tunnelingEnabled`**
  - Tính `effectiveTunnelingActive` bằng công thức duy nhất:
    `playerSettings.effectiveTunnelingEnabled && !tunnelingBlockedByUsbAudio && !safeAudioModeEnabled && !disableTunnelingForTts && !isForcePassthroughActive && !tunnelingDisabledStreamUrls.contains(url) && currentAudioClassNotDead`.
  - Gán `isTunnelingActiveForCurrentPlayback = effectiveTunnelingActive`, `tunnelDeadClockSignature`, và cập nhật `_uiState.tunnelingEnabled = effectiveTunnelingActive && engine != MVP_PLAYER` (cả ở `initializePlayer` lẫn `observeSubtitleSettings`).
  - Gọi `maybeScheduleTunnelAvSyncWatchdog()` khi ExoPlayer vào `STATE_READY` (và hủy khi release/disable tunneling).
  - Kiểm tra `AudioRejectionReverifier` khi gặp `ERROR_CODE_AUDIO_TRACK_INIT_FAILED` / `WRITE_FAILED` trên passthrough để ghi nhận `recordAudioRejection` khi mở bitstream thất bại lặp lại.

---

### Phase 2: Xử Lý Toàn Bộ Xung Đột Runtime & DSP (P1 — H1, H2, H3, H4)

- **Task P2-1 (`H1`): Chặn tổ hợp cấm `Force Optical + Tunneling` & Cách ly `preferSoftwareAudioOnly`**
  - Cập nhật `PlayerSettings.isTunnelingCompatible`: `!isPreferAppDecoder && !(forceOpticalPassthrough && decoderPriority != 0)`.
  - Cập nhật UI `PlaybackAudioSettings.kt` hiển thị lý do tắt Tunneling khi đang bật Force Optical (tương tự thông báo `audio_tunneled_sub_prefer_app`).
  - Mở rộng `preferSoftwareAudioOnly` trong `PlayerRuntimeControllerInitialization.kt:1023` bao gồm cả `isForcePassthroughActive || hasTriedAudioPcmFallback` (để `EXTENSION_RENDERER_MODE_PREFER` không bao giờ làm thay đổi video renderer!).

- **Task P2-2 (`H2`): Đồng Bộ `TTS 5.1 AC-3 Mix` Khi Đổi Speed, Đổi Audio Track & Tắt TTS**
  - Trong `PlayerEvent.OnSetPlaybackSpeed` (`PlayerRuntimeControllerPlaybackEvents.kt:1991`): sau khi cập nhật `playbackSpeed` cho ExoPlayer, gọi `applyEffectiveAudioStereoModeInPlace("playback_speed")` (nếu TTS đang bật) để tự động gỡ `ffmpegTtsPcmSink` khi `speed != 1.0f` và gắn lại khi về `1.0f`.
  - Trong `PlayerRuntimeControllerTracks.kt` (sau khi cập nhật `selectedAudioIndex` / `audioFormat` thay đổi): gọi `applyEffectiveAudioStereoModeInPlace("track_changed")` nếu TTS đang bật và trạng thái AC-3 mix cần đổi (ví dụ chuyển giữa track 5.1 và 2.0) để không bao giờ kẹt `ffmpegTtsPcmSink` trên track 2.0!
  - Cải thiện `TtsAudioStereoPolicy.resolveEffectiveOutput` + `applyEffectiveAudioStereoModeInPlace`: khi tắt TTS sau khi đã phải rebuild từ `decoderPriority == 0`, ghi nhận cờ `rebuiltDecoderForTts` và cho phép khôi phục/thông báo rõ ràng, đồng thời đảm bảo `baseTunnelingActiveForCurrentPlayback` được tính đúng.

- **Task P2-3 (`H3`): Sửa Bug UI Kẹt Toggle Downmix & Giảm Chồng Chéo 3 Lớp Downmix**
  - Trong `PlaybackAudioSettings.kt:330-336`:
    - Sửa điều kiện `enabled = enabled && settings.isPreferAppDecoder` (chỉ bật khi `decoderPriority == 2`), và đổi subtitle hướng dẫn rõ *"Yêu cầu ưu tiên bộ giải mã ứng dụng (Prefer App)"* khi `decoderPriority != 2` (hoặc tùy chọn tự chuyển `decoderPriority = 2` khi bật Downmix — xem Câu hỏi quyết định mục 7).
  - Làm rõ quan hệ giữa `SurroundChannelTarget` và `audioOutputChannels`:
    - Nếu người dùng đã bật `effectiveDownmixEnabled`, hiển thị ghi chú ở `SurroundChannelTarget` rằng số kênh đầu ra tối đa sẽ lấy giá trị nhỏ hơn giữa 2 cài đặt.
    - Cập nhật helper text cho `Center Mix` trong `AudioSelectionOverlay.kt` khi `audioOutputChannels` >= số kênh track hiện tại hoặc khi `TTS Auto Stereo` đang đảm nhận downmix.

- **Task P2-4 (`H4`): Sửa Thứ Tự DSP, Availability Khi Passthrough & Live Update `skipSilence`**
  - **Đảo thứ tự `AudioProcessor` trong `DefaultAudioSink`** (`PlayerRuntimeControllerInitialization.kt:2467-2471`):
    - Từ `[ttsStereoDownmixAudioProcessor, gainAudioProcessor, nightModeAudioProcessor]`
    - Thành `[ttsStereoDownmixAudioProcessor, nightModeAudioProcessor, gainAudioProcessor]` (hoặc thêm soft-limiter cuối chuỗi) để `NightModeAudioProcessor` đo peak chuẩn trên tín hiệu gốc trước khi `GainAudioProcessor` cộng thêm dB.
  - **Cập nhật `updateAudioControlAvailability()`**:
    - Xác định `isBitstreamOutput = isDirectPassthroughActive || isTtsAc3MixActive()`.
    - Đặt `isAudioAmplificationAvailable = isUsingMpvEngine() || (_exoPlayer != null && !isBitstreamOutput)` (hoặc theo quyết định người dùng: ép PCM khi tăng Gain/NightMode hay khóa control kèm thông báo *"Không hỗ trợ khi Passthrough / AC-3 Mix"*).
    - Tương tự cho `isNightModeAvailable`.
  - **Live update `skipSilence`**:
    - Trong `observeSubtitleSettings()`, cập nhật `_exoPlayer?.skipSilenceEnabled = settings.skipSilence && !settings.ttsEnabled` (tự động tạm hoãn skipSilence khi TTS đang bật để không cắt ngang nhịp phụ đề, kèm ghi chú UI).

---

### Phase 3: Đồng Bộ MPV, Cloud Sync, UI Guardrails & Dọn Dẹp (P2/P3 — M1..M5)

- **Task P3-1 (`M1`): Tách Độc Lập Hành Vi MPV Khi Bật `ttsSurroundAc3MixEnabled`**
  - Trong `PlayerRuntimeControllerMpv.kt` và `PlayerRuntimeControllerAudioDelayRoutes.kt:464-484`:
    - Khi dùng MPV và `ttsConfig.enabled == true`: nếu `ttsConfig.autoStereoDownmix || ttsConfig.surroundAc3MixEnabled`, MPV nên xử lý `forceStereo = true` (vì MPV không có FFmpeg AC-3 mix, mà `surroundAc3MixEnabled` đã tự tắt `autoStereoDownmix` ở DataStore!).
  - Trong `PlaybackAudioSettings.kt`: khi `internalPlayerEngine == AUTO`, thêm note nhỏ rằng các cài đặt ExoPlayer nâng cao / TTS 5.1 AC-3 Mix không áp dụng khi chế độ Auto chọn MPV.
  - Trên MPV, kiểm tra trạng thái thực tế của `audio-spdif` trước khi áp dụng ducking thay vì hardcode `isPassthrough = false`.

- **Task P3-2 (`M2`): Bổ Sung Toàn Bộ Khóa Âm Thanh Cục Bộ Vào `ProfileSettingsSyncService.kt`**
  - Thêm vào `localOnlyPlayerProfileSettingsKeys`:
    - `use_system_passthrough`, `surround_format_mode`, `surround_channel_target`, `surround_tv_arc_soundbar`
    - `allow_ac3_passthrough`, `allow_eac3_passthrough`, `allow_truehd_passthrough`, `allow_dts_passthrough`, `allow_dtshd_passthrough`, `allow_dts_hd_passthrough`
    - `denied_codec_handling`, `audio_rejections_seen`, `audio_rejections_confirmed`, `audio_refusal_evidence`
    - `tunnel_dead_audio_classes`, `tunnel_dead_audio_signature`, `tunnel_dead_audio_saved_at_ms`, `tunnel_dead_audio_app_version`
    - `skip_silence`, `tts_surround_ac3_mix_enabled`, `tts_auto_stereo_downmix`

- **Task P3-3 (`M3`, `M4`, `M5`): Hoàn Thiện Guardrails, Audio Delay & Clean-up**
  - Đồng bộ `setDownmixLfeLevel()` trong `PlayerSettingsDataStore.kt` nếu cần, và thêm subtitle cảnh báo nhẹ ở `EssentialPlaybackSettingsContent.kt` khi đổi `decoderPriority`.
  - Khi đổi route có `audioDelayMs` khác biệt lớn trên ExoPlayer (kể cả cùng PCM), cân nhắc flush/seek tại chỗ hoặc ghi log chẩn đoán; trên MPV cộng `audio-delay` khi tính `SubtitleTimelineTimingHelper` cho TTS.
  - Xóa field/import chết `LoudnessEnhancer` ở `PlayerRuntimeController.kt:9,723` và cập nhật KDoc của `tryAudioTrackPcmFallback` ở `PlayerRuntimeControllerErrorRecovery.kt:360-370`.

---

## 5. Phân Công Chuyên Gia (Surgical Task Distribution)

| Task ID | Phase | Chuyên gia phụ trách | Phạm vi tệp tác động |
| :--- | :---: | :--- | :--- |
| `AUD-01` | Phase 1 | `player-core-specialist` | `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerSurroundResolve.kt`, `PlaybackSpeedAwareAudioSink.kt` |
| `AUD-02` | Phase 1 | `player-core-specialist` | `PlayerRuntimeControllerInitialization.kt`, `IecPassthroughAudioSink.kt`, `PlaybackAudioSinkMonitor.kt` |
| `AUD-03` | Phase 1 | `player-core-specialist` | `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerObservers.kt`, `PlayerRuntimeControllerErrorRecovery.kt` |
| `AUD-04` | Phase 2 | `audio-policy-specialist` | `PlayerSettingsDataStore.kt`, `PlayerRuntimeControllerInitialization.kt`, `PlaybackAudioSettings.kt` |
| `AUD-05` | Phase 2 | `tts-audio-specialist` | `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerRuntimeControllerTracks.kt`, `PlayerRuntimeControllerAudioDelayRoutes.kt`, `TtsAudioStereoPolicy.kt` |
| `AUD-06` | Phase 2 | `ui-settings-specialist` | `PlaybackAudioSettings.kt`, `AudioSelectionOverlay.kt`, `EssentialPlaybackSettingsContent.kt`, `strings.xml` |
| `AUD-07` | Phase 2 | `dsp-audio-specialist` | `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerPlaybackEvents.kt`, `PlayerRuntimeControllerObservers.kt`, `GainAudioProcessor.kt`, `NightModeAudioProcessor.kt` |
| `AUD-08` | Phase 3 | `mpv-specialist` | `PlayerRuntimeControllerMpv.kt`, `PlayerRuntimeControllerAudioDelayRoutes.kt`, `PlayerRuntimeControllerObservers.kt`, `NuvioMpvSurfaceView.kt` |
| `AUD-09` | Phase 3 | `sync-datastore-specialist` | `ProfileSettingsSyncService.kt`, `PlayerSettingsDataStore.kt`, `PlayerRuntimeController.kt`, `PlayerRuntimeControllerErrorRecovery.kt` |
| `AUD-10` | Phase 4 | `qa-verification-specialist` | `app/src/test/...` (Unit Tests cho toàn bộ ma trận policy & sync) |

---

## 6. Kế Hoạch Kiểm Chứng (Verification Plan)

### 6.1. Kiểm Thử Tự Động (Automated Unit Tests)
Chạy `./gradlew :app:testArm64DebugUnitTest` (hoặc test target tương ứng) với các bộ test mới & hiện có:
1. **`PlayerSettingsAudioConflictsTest`**:
   - Xác minh `isTunnelingCompatible == false` khi `forceOpticalPassthrough == true && decoderPriority != 0`.
   - Xác minh `effectiveDownmixEnabled`, `effectiveTunnelingEnabled` cho toàn bộ tổ hợp `decoderPriority` ∈ `{0, 1, 2}`.
2. **`TtsAudioStereoPolicyTest`**:
   - Xác minh bảng ưu tiên: `Bluetooth` > `TTS AC-3 Mix` > `TTS Stereo` > `Force Optical` > `Surround Policy` > `Manual Downmix`.
   - Xác minh `playbackSpeed != 1.0f` hoặc `activeChannelCount == 2` tự hạ `ttsAc3SurroundMix = false` và gỡ `pcmSink`.
   - Xác minh MPV fallback `forceStereo = true` khi `ttsEnabled && (autoStereoDownmix || surroundAc3MixEnabled)`.
3. **`SurroundFormatResolverTest` & `DeniedTranscodePlannerTest`**:
   - Xác minh `AUTO`, `MANUAL`, `TV ARC Soundbar`, `Learned Rejections`, `TRANSCODE_AC3` tạo ra `AudioPassthroughPolicy` & `deniedTranscodeMimes` chính xác.
4. **`AudioProcessorOrderTest`**:
   - Xác minh `NightModeAudioProcessor` chạy trước `GainAudioProcessor` không gây hard-clip sai ngưỡng nén.
5. **`ProfileSettingsSyncServiceTest`**:
   - Xác minh toàn bộ khóa `surround_*`, `allow_*_passthrough`, `use_system_passthrough`, `audio_rejections_*`, `tunnel_dead_audio_*`, `tts_surround_ac3_mix_enabled` bị loại khỏi payload đồng bộ cloud.

### 6.2. Kiểm Thử Thủ Công Trên Thiết Bị Thực Tế (Manual Verification Matrix)

| Kịch bản kiểm thử | Thiết lập đầu vào | Kết quả mong đợi |
| :--- | :--- | :--- |
| **K1: Force Optical + Tunneling** | `decoderPriority = 1`, `tunneling = ON`, `forceOptical = ON` | UI khóa Tunneling với ghi chú rõ; phim 5.1/DTS phát ngay không treo startup, video vẫn decode phần cứng. |
| **K2: Downmix ở mặc định** | `decoderPriority = 1`, mở mục Audio Settings | Toggle Downmix hiển thị rõ trạng thái bị khóa (hoặc tự chuyển `decoderPriority = 2`), không còn lỗi bấm kẹt OFF. |
| **K3: Surround Manual & Auto** | Chặn DTS/TrueHD trong Manual Mode, chọn PCM hoặc Transcode AC-3 | Log `SURROUND_RESOLVE_INPLACE` hoạt động; DTS/TrueHD bị chặn passthrough và chuyển đúng sang PCM / AC-3 5.1. |
| **K4: IEC 61937 Toggle** | Bật/tắt `Use System Passthrough` trên box hỗ trợ TrueHD/DTS-HD | Log `IecPassthrough` kích hoạt khi tắt `useSystemPassthrough` và chuyển sang hệ thống khi bật. |
| **K5: TTS 5.1 AC-3 Mix + Speed/Track** | Bật TTS 5.1 AC-3 Mix → đổi speed `1.25x` → về `1.0x` → đổi sang track 2.0 → về track 5.1 | Giọng TTS không bao giờ bị câm; khi `1.25x` hoặc track 2.0 tự phát TTS bình thường qua PCM, về `1.0x` + 5.1 tự nối lại AC-3 mix. |
| **K6: Passthrough + Gain / Night Mode** | Đang phát bitstream AC-3/DTS/TrueHD hoặc TTS AC-3 Mix, mở `AudioSelectionOverlay` | Control Gain & Night Mode phản ánh đúng trạng thái khả dụng (không còn chỉnh mà im lặng vô tác dụng). |
| **K7: Engine AUTO (MPV) + TTS AC-3 Mix** | Bật `TTS 5.1 AC-3 Mix`, đặt Engine = `AUTO`, mở phim Anime (chạy MPV) | MPV tự ép Stereo PCM để đọc TTS và duck âm lượng phim trơn tru. |
| **K8: Bluetooth Connect/Disconnect** | Đang phát 5.1 Passthrough hoặc TTS 5.1 AC-3 Mix → kết nối tai nghe BT → ngắt kết nối | Chuyển sang 2.0 Stereo PCM mượt không rebuild video; ngắt BT khôi phục lại 5.1/passthrough. |

---

## 7. Điểm Cần Xác Nhận Từ Người Dùng Trước Khi Thực Thi (Design Decisions)

> [!WARNING]
> Có **3 quyết định sản phẩm** ảnh hưởng trực tiếp tới trải nghiệm người dùng khi thực thi Phase 1 & Phase 2. Bạn vui lòng chọn phương án mong muốn trước khi chạy `/create` hoặc `/orchestrate`:

1. **Cách xử lý `Gain (Amplification)` & `Night Mode` khi đang Passthrough / TTS 5.1 AC-3 Mix (`H4`)**:
   - **Phương án A (Khuyến nghị)**: Khóa (disable) 2 control này trên `AudioSelectionOverlay` kèm ghi chú *"Không khả dụng khi đang Passthrough / TTS AC-3 Mix"* để bảo toàn tín hiệu bitstream nguyên bản cho AVR/Soundbar.
   - **Phương án B**: Khi người dùng tăng `Gain > 0 dB` hoặc bật `Night Mode != OFF`, tự động ép `PlaybackSpeedAwareAudioSink` chuyển từ Passthrough sang giải mã PCM tại chỗ (tương tự cơ chế khi đổi tốc độ phát != 1.0x).
2. **Cách xử lý nút bật `Enable Downmix` khi `decoderPriority == 1 (Prefer Device)` (`H3`)**:
   - **Phương án A (Khuyến nghị)**: Disable toggle khi `decoderPriority != 2` kèm subtitle giải thích *"Chỉ hoạt động khi chọn Ưu tiên bộ giải mã ứng dụng (Prefer App)"* (nhất quán với cách đang làm cho Tunneling).
   - **Phương án B**: Cho phép bật toggle ở mọi chế độ (trừ `Device Only`), và khi bật sẽ tự động chuyển `decoderPriority` sang `2 (Prefer App)` (kèm tắt Tunneling).
3. **Phạm vi khôi phục `IecPassthroughAudioSink` (`C2`)**:
   - **Phương án A (Khuyến nghị)**: Nối lại đầy đủ `IecPassthroughAudioSink` + `useSystemPassthrough` + `SurroundFormatResolver` + `TunnelAvSyncWatchdog` (đưa toàn bộ cài đặt đang có trên UI về hoạt động đúng 100%).
   - **Phương án B**: Nếu bạn cố tình loại bỏ IEC custom sink trên nhánh `tet2`, thay vì nối lại thì **ẩn/gỡ bỏ** các mục UI chết (`Use System Passthrough`, `Reset IEC Probe`, v.v.) để tránh gây hiểu nhầm cho người dùng.
