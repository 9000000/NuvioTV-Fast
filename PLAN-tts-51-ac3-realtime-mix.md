# Kế Hoạch Thiết Kế & Triển Khai: Trộn TTS Thuyết Minh Vào PCM 5.1 → Encode Dolby Digital AC-3 5.1 Realtime (`tts-51-ac3-realtime-mix`)

> **Mã kế hoạch**: `TTS51`
> **Phiên bản kế hoạch**: `v2` *(đã chốt: build trực tiếp trên máy Windows local, thêm thanh trượt riêng cho mức giảm kênh vòm `FL/FR/BL/BR/LFE`, giữ kiến trúc chuẩn sạch chưa cần tối ưu riêng cho máy yếu)*
> **Mục tiêu cốt lõi**: Khi bật thuyết minh phụ đề (Google Offline TTS) trên phim đa kênh (`5.1 / 7.1`: AC-3, E-AC-3, TrueHD, DTS, DTS-HD, AAC 5.1, FLAC 5.1, Opus 5.1...), thay vì phải hạ xuống Stereo 2.0 PCM, hệ thống sẽ **thu luồng PCM của TTS**, **trộn trực tiếp vào kênh Center (`FC`) của luồng PCM 5.1** kèm **2 mức giảm nền độc lập** (kênh thoại gốc `FC` và các kênh vòm `FL/FR/BL/BR/LFE` + Kodi limiter chống vỡ tiếng), rồi **mã hóa realtime thành Dolby Digital AC-3 5.1 (640 kbps)** tương tự đường ống Force AC-3 hiện có → xuất thẳng `ENCODING_AC3` ra TV / Soundbar / AVR qua HDMI eARC / ARC / Optical.

---

## 🏗️ 1. Kiến Trúc Tổng Thể & Luồng Tín Hiệu

```mermaid
flowchart LR
    Sub["Phụ đề (Cue / Sidecar)"] --> Coord["SubtitleTtsCoordinator"]
    Coord --> TtsEng["GoogleOfflineTtsEngine (PCM Capture: synthesizeToFile + onAudioAvailable)"]
    TtsEng -->|"Mono S16LE (16k/22k/24k/48k)"| Bridge["FfmpegTtsPcmSink (Kotlin -> JNI)"]
    Bridge -->|"SwrContext -> Float32 @ outRate"| Ring["Native SPSC RingBuffer (float mono)"]

    Stream["Luồng âm thanh gốc 5.1/7.1 (AC3/EAC3/TrueHD/DTS/AAC/FLAC)"] --> FFDec["FfmpegAudioRenderer -> avcodec_decode"]
    FFDec --> SWR["swr_convert -> FLTP 5.1 (FL, FR, FC, LFE, BL, BR)"]
    SWR --> Mix["TTS 5.1 Center Mixer + Smooth Envelope Ducking"]
    Ring --> Mix
    Ctrl["2 Thanh Trượt Live: Center (ttsMovieVolume) & Vòm (ttsSurroundDuckVolume)"] --> Mix
    Mix --> Lim["limitPlanarFloat (Kodi Limiter chống clipping)"]
    Lim --> Fifo["AVAudioFifo (1536 mẫu/frame = 32ms @ 48kHz)"]
    Fifo --> Ac3Enc["avcodec_send_frame (AC-3 5.1 @ 640kbps)"]
    Ac3Enc --> Sink["PlaybackSpeedAwareAudioSink (ENCODING_AC3 Passthrough)"]
    Sink --> AVR["TV / Soundbar / AVR (Dolby Digital 5.1 + Thuyết minh)"]
```

### Quy ước 3 thanh trượt âm lượng TTS (chỉnh live ngay khi đang xem phim)
1. **Âm lượng giọng đọc (`ttsVoiceVolume`)**: Điều chỉnh `voiceGain` của giọng thuyết minh trộn vào kênh `FC`.
2. **Âm lượng phim / kênh thoại gốc (`ttsMovieVolume`)**: Ở chế độ Stereo 2.0 giữ nguyên vai trò giảm toàn cục; ở chế độ **5.1 AC-3 Mix** điều chỉnh **`centerDuckGain`** (mức giữ lại của kênh thoại gốc `FC` khi TTS đang đọc — ví dụ 20%–35% để lời thoại gốc lùi xuống, giọng thuyết minh nổi rõ).
3. **Âm lượng kênh vòm 5.1 (`ttsSurroundDuckVolume` — MỚI)**: Thanh trượt độc lập (phạm vi `0%..100%`, bước `5%`, mặc định `65%`) điều chỉnh **`surroundDuckGain`** áp dụng cho các kênh **vòm & bass (`FL, FR, BL, BR, LFE`)** khi TTS đang đọc — cho phép người dùng kéo lên `70%–100%` để giữ nguyên nhạc nền, cháy nổ, hiệu ứng vòm sống động trong khi thoại gốc ở Center vẫn lùi xuống.

---

## 💻 2. Quy Trình Build Native Trực Tiếp Trên Máy Local (Windows)

Đã kiểm tra thực tế môi trường máy hiện tại (`C:\Users\NongTuan\...`):
- **Đã có sẵn**: Android NDK **`29.0.14206865`** (khớp chính xác `ndkVersion` trong `ffmpeg-decoder-downmix/build.gradle.kts`), Android CMake **`3.22.1`**, **Docker Desktop (WSL2)**, Git, MinGW64 (`cmake`, `ninja`).
- **Quy trình build 2 bước hoàn toàn trên máy local**:
  1. **Bước 1 (chạy 1 lần duy nhất)**: Dùng Docker container Linux (`ubuntu:22.04` + Android NDK) chạy `ffmpeg-decoder-downmix/src/main/jni/build_ffmpeg.sh` với nguồn FFmpeg **`n7.0.2`** (15 decoder chuẩn + `--enable-encoder=ac3`, LGPL 2.1, không `--enable-gpl`) để xuất thư viện tĩnh `libavcodec.a`, `libswresample.a`, `libavutil.a` cho 4 ABI (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) vào thư mục cục bộ ngoài repo (ví dụ `F:\ffmpeg-android\src` và `F:\ffmpeg-android\build`).
  2. **Bước 2 (chạy nhanh ~15 giây trên Windows mỗi lần sửa C++/Java)**: Khai báo `FFMPEG_SOURCE_DIR` & `FFMPEG_BUILD_DIR` trong `local.properties` rồi chạy:
     ```powershell
     .\gradlew.bat :ffmpeg-decoder-downmix:assembleRelease -PuseLocalFfmpegDecoder=true
     ```
     Gradle sẽ dùng trực tiếp **Android NDK `29.0.14206865` + CMake `3.22.1` trên Windows** để biên dịch `ffmpeg_jni.cc` thành `libffmpegJNI.so` (16KB ELF alignment) cho cả 4 ABI và đóng gói ra `ffmpeg-decoder-downmix/build/outputs/aar/ffmpeg-decoder-downmix-release.aar`, sau đó chép đè vào `app/libs/lib-decoder-ffmpeg-release.aar`.

> [!IMPORTANT]
> **Lưu ý khi dùng Docker Desktop**: Docker Desktop trên máy hiện đang ở trạng thái `Stopped`. Khi bắt đầu thực thi Phase 1 (hoặc Phase 6), chỉ cần khởi động Docker Desktop 1 lần duy nhất để xuất các file `.a` của FFmpeg n7.0.2 ra ổ cứng; sau bước đó có thể tắt Docker hoàn toàn vì mọi lần rebuild `ffmpeg_jni.cc` về sau đều chạy native trực tiếp trên Windows bằng NDK `29.0.14206865` + Gradle!

---

## ⚠️ 3. Các Nút Thắt Kỹ Thuật & Biện Pháp Xử Lý

> [!WARNING]
> **4 Ràng Buộc Kỹ Thuật Bắt Buộc Xử Lý Sạch**:
> 1. **Gỡ chặn `AUDIO_AC3` & tránh tự passthrough luồng gốc**:
>    - Trong [FfmpegAudioRenderer.java](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/java/androidx/media3/decoder/ffmpeg/FfmpegAudioRenderer.java), khi `ttsAc3MixEnabled == true` phải cho phép `FfmpegAudioRenderer` nhận và transcode **cả nguồn `MimeTypes.AUDIO_AC3`** (cùng `EAC3`, `TrueHD`, `DTS`, `DTS-HD`, `AAC 5.1`, `FLAC 5.1`, `Opus 5.1`...).
>    - Đồng thời trong [PlaybackSpeedAwareAudioRenderer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioRenderer.kt) (MediaCodec), khi `ttsAc3MixMode == true` phải từ chối passthrough trực tiếp luồng nén gốc để Media3 định tuyến sang `FfmpegAudioRenderer`, còn [PlaybackSpeedAwareAudioSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioSink.kt) vẫn chấp nhận `ENCODING_AC3` đầu ra từ `FfmpegAudioRenderer` đi thẳng ra `AudioTrack`.
> 2. **Xử lý fallback `onAudioAvailable` vs file WAV của Google TTS**:
>    - Ưu tiên bắt trực tiếp chunk PCM trong RAM từ `UtteranceProgressListener.onBeginSynthesis(...)` + `onAudioAvailable(...)` khi gọi `tts.synthesizeToFile(...)` để độ trễ khởi phát thấp nhất.
>    - Nếu thiết bị/OEM không gọi `onAudioAvailable` mà chỉ ghi file tới `onDone()`, tự động đọc fallback bằng `WavPcmExtractor` rồi xóa file tạm ngay.
> 3. **Đồng bộ kết thúc câu (`onCompleted` / `isSpeaking`)**:
>    - Vì `synthesizeToFile` tổng hợp nhanh hơn realtime nhiều lần, `GoogleOfflineTtsEngine` ở chế độ PCM Capture không báo `onCompleted` ngay tại `onDone()` mà theo dõi `pcmSink.getBufferedDurationMs()` đến khi phát hết mẫu trong Ring Buffer (hoặc bị `stop()` / `seek()` ngắt), tránh đè câu phụ đề tiếp theo.
> 4. **Fallback tự động 100% an toàn**:
>    - Khi phim là Stereo 2.0 / Mono (`channelCount <= 2`), đang dùng Bluetooth, tốc độ phát ≠ `1.0x`, TV/AVR không hỗ trợ AC-3 (và không bật Force AC-3), đang dùng MPV, hoặc bấm "Nghe thử giọng" trong Settings → tự động quay về luồng TTS Stereo PCM (`tts.speak()`) hiện có, không bao giờ mất tiếng.

---

## 🗺️ 4. Chuỗi Phụ Thuộc & Lộ Trình Thực Thi Theo Phase

```mermaid
flowchart TD
    P0["Phase 0: Chuẩn Bị FFmpeg n7.0.2 Static Libs 4 ABI Trên Máy Local (Docker 1 lần)"] --> P1["Phase 1: Native C++ Float RingBuffer + 5.1 Center/Surround Mixer + AC-3 Encoder"]
    P1 --> P2["Phase 2: Google TTS PCM Capture Engine (onAudioAvailable + WavPcmExtractor Fallback)"]
    P1 --> P3["Phase 3: Routing Policy & AudioSink/Renderer (5.1 AC-3 Mix <-> Stereo Fallback)"]
    P2 --> P4["Phase 4: Điều Phối Runtime, Live Slider Update & Lifecycle Sync"]
    P3 --> P4
    P4 --> P5["Phase 5: DataStore + UI Toggle 5.1 AC-3 + Thanh Trượt Giảm Kênh Vòm Riêng"]
    P5 --> P6["Phase 6: Build AAR Local Bằng NDK Windows + Unit Test + Build Đa Biến Thể"]
```

### Phase 0: Chuẩn Bị Thư Viện Tĩnh FFmpeg n7.0.2 Trên Máy Local (`TTS51-00`)
- **TTS51-00 — Build 1 lần `libavcodec.a / libswresample.a / libavutil.a` (FFmpeg `n7.0.2`, 4 ABI)**:
  - Tạo script nhỏ (trong thư mục scratch hoặc `scripts/`) chạy container Docker Linux với FFmpeg `n7.0.2` + `build_ffmpeg.sh` (15 decoders + `--enable-encoder=ac3`) xuất ra `F:\ffmpeg-android\src` và `F:\ffmpeg-android\build\{arm64-v8a,armeabi-v7a,x86,x86_64}`.
  - Cấu hình `FFMPEG_SOURCE_DIR` và `FFMPEG_BUILD_DIR` trong `local.properties` và kiểm chứng `.\gradlew.bat :ffmpeg-decoder-downmix:assembleRelease -PuseLocalFfmpegDecoder=true` biên dịch thành công trên Windows bằng NDK `29.0.14206865`.

### Phase 1: Lõi Native C++ Mixer & FFmpeg Renderer (`TTS51-01` → `TTS51-02`)
- **TTS51-01 — Triển khai Mixer 5.1 trong [ffmpeg_jni.cc](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/jni/ffmpeg_jni.cc)**:
  - Thiết kế `TtsMixRingBuffer` lưu `float` mono ở đúng `encoder_context->sample_rate` (dung lượng ~10 giây, lock mutex nhẹ chỉ lúc push/pop khối mẫu, giữ cấu trúc đơn giản sạch sẽ — chưa cần tối ưu `int16` cho máy yếu).
  - Thêm `SwrContext* tts_resample_context` để chuyển đổi đầu vào TTS (`S16LE` hoặc `FLT`, 1 hoặc 2 kênh, mọi sample rate 16k/22.05k/24k/44.1k/48k) về `mono float` đúng tần số của AC-3 encoder (`32k / 44.1k / 48k`).
  - Viết `mixTtsIntoPlanar51(...)` gọi ngay sau `swr_convert` và **trước** `limitPlanarFloat` trong nhánh `transcode_to_ac3`:
    - Envelope follower mượt (`attack = 25ms`, `release = 250ms`) chống tiếng "tách/bụp".
    - Layout 5.1 chuẩn FFmpeg (`0:FL, 1:FR, 2:FC, 3:LFE, 4:BL, 5:BR`):
      - Kênh `FC` (2): nhân `effectiveCenterGain` (từ `ttsMovieVolume`).
      - Kênh `FL, FR, LFE, BL, BR` (0, 1, 3, 4, 5): nhân `effectiveSurroundGain` (từ thanh trượt mới `ttsSurroundDuckVolume`).
      - Cộng `ttsSample * voiceGain` vào kênh `FC` (2).
    - Chạy `limitPlanarFloat(&decoderContext->limiter, ...)` khi có tín hiệu trộn TTS (kể cả khi `downmix_active == false`) để bảo vệ tuyệt đối trước `av_audio_fifo_write` → AC-3 encoder 640 kbps.
  - Bổ sung 4 hàm JNI mới trên `FfmpegAudioDecoder`:
    - `ffmpegSetTtsMixConfig(long ctx, boolean enabled, float voiceGain, float centerDuckGain, float surroundDuckGain)`
    - `ffmpegPushTtsPcm(long ctx, ByteBuffer pcmData, int offsetBytes, int lengthBytes, int sampleRate, int channelCount, boolean isFloat)`
    - `ffmpegClearTtsPcm(long ctx)`
    - `ffmpegGetTtsBufferedSamples(long ctx): int`
- **TTS51-02 — Nâng cấp [FfmpegAudioDecoder.java](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/java/androidx/media3/decoder/ffmpeg/FfmpegAudioDecoder.java) & [FfmpegAudioRenderer.java](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/java/androidx/media3/decoder/ffmpeg/FfmpegAudioRenderer.java)**:
  - Thêm `setTtsAc3MixEnabled(boolean)`, `setTtsMixConfig(boolean, float, float, float)`, `pushTtsPcm(...)`, `clearTtsPcm()`, `getTtsBufferedMs()`, `isTtsAc3MixActive()`.
  - Khi `ttsAc3MixEnabled == true`, cho phép `shouldTranscodeToAc3` & `supportsFormatInternal` nhận và transcode cả `MimeTypes.AUDIO_AC3` (với track `> 2` kênh hoặc surround encoded) miễn sink hỗ trợ `ac3OutputFormat`.

### Phase 2: Google TTS PCM Capture Engine (`TTS51-03` → `TTS51-04`)
- **TTS51-03 — Tạo `TtsPcmSink.kt` & `WavPcmExtractor.kt` (`app/src/main/java/com/nuvio/tv/core/tts/`)**:
  - Interface `TtsPcmSink` với `onStreamStart`, `onPcmChunk`, `onStreamEnd`, `clear`, `getBufferedDurationMs`.
  - `WavPcmExtractor` parse đúng header RIFF/WAVE (chịu được các chunk phụ `LIST`/`JUNK`/`fact` trước `data`) cho nhánh fallback.
- **TTS51-04 — Mở rộng [GoogleOfflineTtsEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt)**:
  - Thêm `setPcmSink(sink: TtsPcmSink?)`: khi khác `null` dùng `synthesizeToFile` + `onBeginSynthesis` + `onAudioAvailable` (kèm fallback `WavPcmExtractor` nếu `onAudioAvailable` không bắn), đồng bộ `onCompleted`/`_isSpeaking` theo `getBufferedDurationMs()`, và dọn sạch file tạm + `pcmSink.clear()` khi `stop()`.

### Phase 3: Chính Sách Định Tuyến Âm Thanh & AudioSink (`TTS51-05` → `TTS51-06`)
- **TTS51-05 — Mở rộng [TtsAudioStereoPolicy.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/TtsAudioStereoPolicy.kt)**:
  - Thêm `ttsAc3SurroundMix: Boolean` vào `EffectiveAudioStereoOutputConfig`.
  - Điều kiện bật `ttsAc3SurroundMix`: `ttsEnabled && ttsSurroundAc3MixEnabled && !isBluetooth && playbackSpeed == 1f && supportsAc3Output && activeChannelCount > 2`.
  - Khi thỏa mãn: `forceStereoForTts = false`, `forceStereoPcm = false`, `disableTunneling = true`, `requiresRebuildForSoftwareDecoder = (cachedDecoderPriority == 0)`. Khi không thỏa mãn: tự động rơi về nhánh Stereo PCM hiện có.
- **TTS51-06 — Cập nhật [PlaybackSpeedAwareAudioSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioSink.kt) & [PlaybackSpeedAwareAudioRenderer.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlaybackSpeedAwareAudioRenderer.kt)**:
  - Thêm `setTtsAc3MixMode(enabled: Boolean)`: MediaCodec renderer từ chối passthrough gốc khi đang bật chế độ trộn TTS AC-3, trong khi `PlaybackSpeedAwareAudioSink` cho phép `ENCODING_AC3` đầu ra từ `FfmpegAudioRenderer` đi thẳng passthrough ra `AudioTrack`.

### Phase 4: Điều Phối Runtime & Đồng Bộ Live (`TTS51-07`)
- **TTS51-07 — Kết nối trong `PlayerRuntimeController*` & [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt)**:
  - Tạo `FfmpegTtsPcmSink` bọc `FfmpegAudioRenderer` (có guard kiểm tra khả dụng method để không bao giờ crash nếu chạy với AAR cũ).
  - Trong `PlayerRuntimeControllerInitialization.kt`, `PlayerRuntimeControllerAudioDelayRoutes.kt`, `PlayerRuntimeControllerObservers.kt`:
    - Cập nhật **live** `setTtsMixConfig(enabled, voiceVolume, movieVolume, surroundDuckVolume)` ngay khi người dùng kéo thanh trượt trong `SubtitleTtsOverlay`!
    - Khi `ttsAc3SurroundMix` đang chạy: giữ `player.volume = 1.0f` (nhường ducking từng kênh cho C++ Mixer) và gắn `FfmpegTtsPcmSink` vào `GoogleOfflineTtsEngine`.
    - Khi fallback sang Stereo/BT/Speed ≠ 1x/MPV/Preview: gỡ `pcmSink = null` để quay về `tts.speak()` + `player.volume` ducking.
    - Xóa ring buffer (`clearTtsPcm()`) tức thì khi `onSeek()`, `onSubtitleTrackChanged()`, `stopSpeaking()`.
  - Hiển thị trạng thái **`AC-3 5.1 (TTS Mix)`** trong `PlaybackStatsOverlay.kt` / `StreamInfoOverlay.kt`.

### Phase 5: DataStore, UI Cài Đặt & Thanh Trượt Kênh Vòm Riêng (`TTS51-08`)
- **TTS51-08 — Lưu trữ & Giao diện người dùng**:
  - [PlayerSettingsDataStore.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/data/local/PlayerSettingsDataStore.kt) & [SubtitleTtsModels.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsModels.kt):
    - Thêm `ttsSurroundAc3MixEnabled: Boolean = false` (`tts_surround_ac3_mix_enabled`)
    - Thêm `ttsSurroundDuckVolume: Float = 0.65f` (`tts_surround_duck_volume`, clamp `0f..1f`)
  - [PlaybackAudioSettings.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackAudioSettings.kt) & [PlaybackSettingsViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/settings/PlaybackSettingsViewModel.kt):
    - Thêm công tắc **"Giữ âm thanh 5.1 (Trộn AC-3 5.1)"** trong nhóm Thuyết minh phụ đề.
    - Thêm thanh trượt riêng **"Âm lượng kênh vòm (5.1)"** (`0%–100%`, bước `5%`, mặc định `65%`) ngay dưới thanh `Âm lượng phim` (hiện khi bật chế độ 5.1 AC-3 Mix), kèm phụ chú rõ: *Âm lượng phim chỉnh kênh thoại gốc (Center), thanh này chỉnh riêng các kênh vòm & bass (FL/FR/SL/SR/LFE)*.
  - [SubtitleTtsOverlay.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleTtsOverlay.kt) & [PlayerViewModel.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerViewModel.kt):
    - Thêm công tắc **5.1 AC-3 Mix** và thanh trượt **Âm lượng kênh vòm (5.1)** ngay trong Overlay TTS của Player để chỉnh và nghe khác biệt trực tiếp khi đang xem phim.
  - Cập nhật đầy đủ chuỗi vào [values/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values/strings.xml) và [values-vi/strings.xml](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/res/values-vi/strings.xml).

### Phase 6: Đóng Gói AAR Local & Kiểm Chứng Toàn Diện (`TTS51-09` → `TTS51-10`)
- **TTS51-09 — Build & cập nhật `app/libs/lib-decoder-ffmpeg-release.aar` trên máy local**:
  - Chạy `.\gradlew.bat :ffmpeg-decoder-downmix:assembleRelease -PuseLocalFfmpegDecoder=true` trên Windows (NDK `29.0.14206865` + CMake `3.22.1`).
  - Xác nhận AAR có đủ 4 ABI (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), 16KB ELF alignment, các symbol JNI mới, rồi cập nhật `app/libs/lib-decoder-ffmpeg-release.aar` và ghi SHA-256 vào `app/libs/README.md`.
- **TTS51-10 — Kiểm thử tự động & biên dịch đa biến thể**:
  - Viết & chạy unit test (`:app:testFullDebugUnitTest`):
    - `TtsAudioStereoPolicyTest` (đủ ma trận 5.1 AC-3 Mix ↔ Stereo PCM fallback, Bluetooth, Speed, `decoderPriority == 0`, AC-3 gốc).
    - `WavPcmExtractorTest` (16k/22.05k/24k/48k, mono/stereo, chunk phụ trước `data`, file lỗi/rỗng).
    - `PlaybackSpeedAwareAudioSinkTtsTest` & `SubtitleTtsLifecycleAndPlaybackGateTest` (hồi quy 0 lỗi).
  - Biên dịch đa biến thể: `:app:compileFullDebugKotlin`, `:app:compilePlaystoreDebugKotlin`, `:app:assembleFullDebug`.

---

## 🧪 5. Danh Sách Kiểm Thử Thủ Công Trên Thiết Bị TV / Soundbar / AVR

- [ ] **Đèn tín hiệu 5.1 & định vị âm thanh**: Phát phim E-AC-3 5.1 / TrueHD 7.1 / DTS 5.1 / AC-3 5.1 + bật **TTS 5.1 AC-3** → AVR/Soundbar hiển thị **Dolby Digital 5.1**, giọng thuyết minh rõ từ loa **Center**, hiệu ứng vòm và sub vẫn tách biệt rõ ràng.
- [ ] **Kiểm tra 2 thanh trượt độc lập (live trong Overlay)**: Kéo `Âm lượng phim (Center)` xuống `20%` và kéo `Âm lượng kênh vòm (5.1)` lên `85%` rồi giảm xuống `30%` → xác nhận nghe rõ sự thay đổi riêng biệt giữa thoại gốc ở loa giữa và nhạc/hiệu ứng ở các loa vòm ngay lập tức.
- [ ] **Độ mượt & chống vỡ tiếng**: Cảnh phim cháy nổ lớn trùng lúc TTS đọc → không rè, không "tách/bụp" đầu-cuối câu.
- [ ] **Seek / Pause / Resume / Fallback**: Tua nhanh nhiều lần ngắt câu cũ ngay; kết nối Bluetooth hoặc chỉnh tốc độ `1.25x` tự chuyển sang Stereo PCM không mất tiếng, tắt đi tự khôi phục Dolby Digital 5.1.
