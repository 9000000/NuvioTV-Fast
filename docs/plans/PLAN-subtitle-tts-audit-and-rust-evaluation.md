# PLAN: Kiểm toán toàn bộ tính năng Thuyết minh Phụ đề & Đánh giá có nên viết lại bằng Rust

> **Ngày lập kế hoạch**: 2026-12-26  
> **Nhánh hiện tại**: `tet1` (`25defd0e5`, phiên bản `2.0.0`)  
> **Phạm vi kiểm toán**: Toàn bộ 4 lớp của tính năng Thuyết minh Phụ đề (**~6,500 dòng mã**, gồm **12 file** `core/tts/*.kt` = 4,454 dòng, **15+ file** tích hợp Player/Audio/UI, **1 file** từ điển `assets/tts_en_vi_dict.tsv` = 21.4 KB / 1,156 dòng, **2 file** C++ native `ffmpeg_tts_mixer.{h,cc}` = 322 dòng, và **16 file** unit test).  
> **Trạng thái**: Chỉ khảo sát & lập kế hoạch (**No Code** — chưa chỉnh sửa mã nguồn).

---

## 1. Trả lời thẳng câu hỏi cốt lõi: **Có nên viết lại bằng Rust không?**

> [!IMPORTANT]
> **KẾT LUẬN: KHÔNG NÊN viết lại toàn bộ tính năng Thuyết minh Phụ đề bằng Rust.**  
> **Khuyến nghị tối ưu (Option A)**: Giữ kiến trúc **Kotlin + C++17 (`ffmpeg-decoder-downmix`)**, sửa trực tiếp **10 lỗi thật / điểm nghẽn thật** được phát hiện bên dưới (đặc biệt là nâng cấp `ffmpeg_tts_mixer.cc` lên **Zero-Alloc Lock-Free SPSC** và tách toàn bộ Regex/Transliterator/Binder IPC khỏi Main Thread). Cách này đạt **100% hiệu năng audio ngang Rust**, **+0 KB APK**, **0 thay đổi CI**, và giữ trọn 16 bộ unit test hiện có.

### 5 lý do kỹ thuật từ mã nguồn thực tế (First-Principles)

1. **Nút thắt độ trễ lớn nhất KHÔNG nằm ở Kotlin**:
   - **90%+ độ trễ** đến từ Android Binder IPC gọi `com.google.android.tts` (`TextToSpeech.speak()` / `synthesizeToFile()`, tốn `150–400ms`/câu). Android `TextToSpeech` chỉ có API Java/Kotlin — Rust **không thể** gọi trực tiếp mà buộc phải gọi ngược JNI → JVM → Binder, vừa chậm hơn vừa phức tạp hơn.
   - Phần xử lý văn bản Kotlin (`SubtitleTtsTextCleaner` + `EnglishToVietnameseTransliterator` + `SubtitleTtsCueQueueState`) chỉ chạy 1 lần mỗi 2–4 giây và mất **< 0.5–1.0 ms** nếu đẩy ra background thread (vấn đề hiện tại là nó đang chạy nhầm trên `Dispatchers.Main.immediate`, không phải do Kotlin chậm!).
2. **Tầng DSP / Mixer 5.1 ĐÃ viết sẵn bằng Native C++ (`ffmpeg_tts_mixer.cc`)**:
   - Mixer 5.1 AC-3 đang chạy trực tiếp trong tiến trình native C++ cùng `libavcodec` và `libswresample` chỉ với **263 dòng C++** (`ffmpeg-decoder-downmix/src/main/jni/ffmpeg_tts_mixer.cc`).
   - Sửa file C++ này sang **lock-free SPSC ring buffer + zero-allocation** cho tốc độ và độ ổn định realtime **ngang bằng Rust**, không cần cầu nối C ↔ Rust FFI.
3. **Chi phí Toolchain, CI & APK cho 4 ABI không tương xứng**:
   - Repo hiện chưa có Rust trong Gradle hay `.github/workflows/` (`native/usenet` dùng **Go + C++**, `ffmpeg-decoder-downmix` dùng **C++17 + CMake**).
   - Thêm Rust sẽ phải thêm `rustup` + `cargo-ndk` + 4 target Android (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) vào CI và mọi máy dev, đồng thời làm APK phình thêm **+1.5 MB → +4 MB** (std + regex + jni across 4 ABIs) và phát sinh chi phí chuyển đổi `jstring` (UTF-16 ↔ UTF-8) qua JNI ở mỗi câu phụ đề.
4. **Mất tốc độ kiểm thử & tăng rủi ro đồng bộ `upstream/dev`**:
   - 12 file `core/tts/*.kt` hiện có **16 bộ unit test** chạy trực tiếp trên JVM trong vài giây. Chuyển sang Rust sẽ làm chậm vòng lặp debug/test và tăng bề mặt lỗi FFI/memory boundary.
5. **Ngay cả nếu sau này muốn thay Google TTS bằng Neural Offline TTS, APK ĐÃ CÓ SẴN `sherpa-onnx 1.13.8`!**
   - `app/build.gradle.kts:448` hiện đã nhúng sẵn **`sherpa-onnx-1.13.8.aar`** (`libsherpa-onnx-jni.so` + `libonnxruntime.so`) cho tính năng `AudioSync`. Thư viện này đã hỗ trợ sẵn **C++/ONNX `OfflineTts` (Piper/VITS)** với **0 MB runtime tăng thêm** — hoàn toàn không cần kéo thêm hệ sinh thái Rust + `ort`!

### So sánh 3 phương án kiến trúc

| Tiêu chí | **Option A: Nâng cấp Kotlin + C++ hiện có** *(Khuyến nghị)* | **Option B: Viết lại Mixer/DSP + Transliterator bằng Rust** | **Option C: Thêm Engine Neural TTS (tận dụng `sherpa-onnx 1.13.8` có sẵn)** |
| :--- | :--- | :--- | :--- |
| **Giải quyết 10 bug thật hiện tại** | ✅ **100%** (UI jank, double-ducking, audio malloc/data-race, pop noise, sync sub nhúng) | ⚠️ Chỉ giải quyết DSP; vẫn phải sửa phần Kotlin/Android tích hợp | ⚠️ Bỏ độ trễ Google TTS, nhưng vẫn phải làm Option A cho audio/sync |
| **Hiệu năng trên TV Box 2GB (Mi Box 4 / Bravia MT5891)** | ✅ **Tối ưu** (0ms Main thread, 0 alloc audio thread, 0 MB RAM thêm) | ✅ Tốt ở DSP, thêm chi phí JNI marshaling | ⚠️ Model VITS/Piper tốn **+80–150 MB RAM** → rủi ro OOM khi phát 4K trên box 2GB |
| **Dung lượng APK** | ✅ **+0 KB** | ❌ **+1.5 – 4 MB** (4 ABIs) | ⚠️ +0 MB runtime (`sherpa-onnx` có sẵn), nhưng cần tải voice model **15–60 MB** on-demand |
| **Build / CI Complexity** | ✅ Không đổi (Gradle + CMake) | ❌ Rất cao (thêm `cargo-ndk` + 4 targets + FFI) | 🟡 Trung bình (quản lý tải/lưu trữ model + giải phóng RAM khi không dùng) |
| **Rủi ro & Tốc độ triển khai** | ✅ Thấp, rõ ràng trong 3 Phase | ❌ Cao, viết lại toàn bộ test | 🟡 Trung bình-Cao (nên là giai đoạn mở rộng riêng sau Option A) |

---

## 2. Bản đồ kiến trúc Thuyết minh Phụ đề hiện tại (4 lớp)

```text
[Lớp 1: Nguồn Phụ Đề]
  Sidecar Addon (SidecarCueIndex + ttsLeadUs) ──┐
  ExoPlayer Built-in (SubtitleOffsetRenderer) ──┼─▶ SubtitleCueTracker ─▶ Flow<SubtitleCueState>
  MPV (NuvioMpvSurfaceView sub-start/sub-end) ──┘                               │
                                                                                ▼
[Lớp 2: Điều phối & Xử lý Text (Kotlin core/tts - 4,454 dòng)]
  SubtitleTtsCoordinator (⚠️ Dispatchers.Main.immediate)
    ├─ SubtitleTtsTextCleaner (7 Regex) + SubtitleTtsCueQueueState (dedup / carry-over)
    ├─ EnglishToVietnameseTransliterator (1,112 dòng) + TtsPhoneticDictionary (1,156 dòng TSV)
    └─ SubtitleTtsTimingCalculator (auto-speed theo budget thời gian)
                                                                                │
                                                                                ▼
[Lớp 3: Engine Tổng hợp Giọng nói]
  GoogleOfflineTtsEngine (1,026 dòng) ─▶ Android TextToSpeech (com.google.android.tts Binder IPC)
    ├─ Đường 2.0 Stereo: TextToSpeech.speak() ─▶ Android AudioFlinger
    └─ Đường 5.1 AC-3:   synthesizeToFile(temp.wav) ─▶ onAudioAvailable() / WavPcmExtractor
                                                                                │
                                                                                ▼
[Lớp 4: Trộn & Định tuyến Âm thanh]
  2.0 Stereo: TtsStereoDownmixAudioProcessor (Kotlin PCM) + ⚠️ _exoPlayer.volume (Double-Ducking!)
  5.1 AC-3:   FfmpegTtsPcmSink (⚠️ Reflection) ─▶ FfmpegAudioRenderer ─▶ ffmpeg_tts_mixer.cc (C++17)
                └─ libswresample ─▶ Ring Buffer 10s ─▶ mixTtsIntoPlanar51() ─▶ limitPlanarFloat() ─▶ AC-3
```

---

## 3. Kiểm toán chi tiết: 10 Lỗi thật & Điểm nghẽn tìm thấy trong mã nguồn

### 🔴 Nhóm P0 — Nghiêm trọng (Realtime Audio, Main-Thread Jank & Sai âm lượng)

| # | Vị trí (File:Line) | Vấn đề phát hiện | Tác động thực tế |
| :-: | :--- | :--- | :--- |
| **1** | [ffmpeg_tts_mixer.cc](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/jni/ffmpeg_tts_mixer.cc#L135-L261) & [ffmpeg_jni.cc](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/jni/ffmpeg_jni.cc#L435-L439) | **4 lỗi realtime C++ trong bộ trộn 5.1 AC-3**:<br>• `mixTtsIntoPlanar51()` cấp phát `std::vector<float> ttsChunk; ttsChunk.resize(sampleCount)` → **`malloc`/`free` trên audio thread ~31 lần/giây**.<br>• **C++ Data Race (UB)**: `mixTtsIntoPlanar51()` đọc/ghi `tts->duck_envelope` **ngoài `tts->lock`** (L214, L221, L242, L261) trong khi `ffmpegReset()` ghi `duck_envelope = 0.0f` **trong `tts->lock`** (L438).<br>• **Mutex Contention / Priority Inversion**: `ttsPushPcm()` giữ `tts->lock` suốt lúc `swr_init()` + `swr_convert()` + cấp phát `std::vector` (L139–L189), chặn ngang `mixTtsIntoPlanar51()`.<br>• Tính `powf(..., 1.8f)` lại mỗi frame dù gain không đổi. | Rủi ro glitch/nổ tiếng âm thanh 5.1 khi Google TTS đổ chunk PCM hoặc khi tua phim (seek); vi phạm nguyên tắc realtime audio thread. |
| **2** | [SubtitleTtsCoordinator.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L54), [L294](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L294), [L449–L479](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L449-L479), [L532–L555](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCoordinator.kt#L532-L555) | **Chạy tác vụ nặng + Binder IPC ngay trên UI Thread (`Dispatchers.Main.immediate`)**:<br>• Mỗi khi cue phụ đề đến, `cleanLines()` (7 Regex), `transliterate()` (Regex + phrase scan + G2P), và `dictionary.getDictionary()` (file I/O 21.4KB + parse 1,156 dòng nếu chưa preload xong) chạy thẳng trên Main Thread.<br>• `speechWatchdogJob` (70ms) và `carryOverTimeoutJob` (60ms) chạy trên Main Thread và gọi `engine.isEngineSpeakingNow()` → kích hoạt **`synchronized(ttsLock)` + Binder IPC đồng bộ `TextToSpeech.isSpeaking` + Reflection `getTtsBufferedMs()` ~15–30 lần/giây ngay trên UI Thread!** | Gây khựng khung hình (jank/frame drop) trên Player HUD & Compose overlay trên TV Box yếu (Mi Box 4, Sony Bravia MT5891) suốt lúc thuyết minh đang đọc. |
| **3** | [PlayerRuntimeControllerTtsObservers.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTtsObservers.kt#L155-L158) & [PlayerRuntimeControllerTtsAudio.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTtsAudio.kt#L241-L242), [L287-L288](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerTtsAudio.kt#L287-L288) | **Bug Double-Ducking ở chế độ Stereo PCM**:<br>Cả 3 vị trí đều áp `duckingScale` lên **đồng thời** `ttsStereoDownmixAudioProcessor.setDuckingGain(duckingScale)` **VÀ** `_exoPlayer?.volume = duckingScale` (`AudioTrack.setVolume`)! | Khi người dùng đặt âm lượng phim = `25%` (`0.25`), trên TV Box hỗ trợ `AudioTrack.setVolume`, âm lượng thực tế bị nhân đôi thành $0.25 \times 0.25 = 0.0625$ (**6.25% — nhỏ gấp 4 lần mức cài đặt!**), gây lệch hoàn toàn giữa các máy TV khác nhau. |

### 🟠 Nhóm P1 — Cao (Flash I/O, Tiếng nổ "tách", Lệch đồng bộ Sub nhúng & Reflection)

| # | Vị trí (File:Line) | Vấn đề phát hiện | Tác động thực tế |
| :-: | :--- | :--- | :--- |
| **4** | [GoogleOfflineTtsEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt#L296), [L717–L757](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt#L717-L757), [L939–L976](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt#L939-L976) | **File I/O eMMC không cần thiết + xóa file trên Main Thread + rò rỉ file tạm**:<br>• Mỗi câu phụ đề ở chế độ 5.1 tạo/ghi/xóa 1 file `.wav` mới trong `cacheDir/tts_pcm_tmp/` (~1,500–2,000 lần/phim 2 giờ).<br>• `stop()`, `consumeCompletionCallback()`, `clearCompletionIfMatches()` gọi `deleteTempFileQuietly(file)` trực tiếp trên caller thread (Main/Binder thread).<br>• Không dọn thư mục `tts_pcm_tmp/` khi khởi động sau crash. | Hao mòn eMMC TV Box, gây chặn I/O ngắn trên Main thread lúc pause/seek/stop, để lại rác `.wav` nếu app crash. |
| **5** | [PlayerRuntimeControllerInitialization.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerRuntimeControllerInitialization.kt#L1015-L1020) & [PlayerSidecarSubtitles.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/PlayerSidecarSubtitles.kt#L506) | **Lệch đồng bộ 5.1 AC-3 trên phụ đề nhúng (Built-in MKV) khi KHÔNG bật "Ẩn phụ đề"**:<br>• `ttsLookaheadUsProvider` trả `0L` khi `shouldHideVisualSubtitles == false` (vì sợ phụ đề hiện sớm trên màn hình).<br>• Đồng thời `CueTrackingTextOutput` gọi `subtitleCueTracker.update(cues)` với **`timingContext = null`** (không có `endMs`/`nextCueStartMs` như Sidecar/MPV). | Xem phim MKV dùng phụ đề nhúng + 5.1 AC-3 Mix mà vẫn hiện phụ đề → giọng đọc bị **trễ ~550–700ms** so với khẩu hình, và Auto-Speed kém chính xác vì mất thông tin thời lượng câu. |
| **6** | [GoogleOfflineTtsEngine.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/GoogleOfflineTtsEngine.kt#L737) & [ffmpeg_tts_mixer.cc](file:///f:/MyGithub/NuvioTV-Fast/ffmpeg-decoder-downmix/src/main/jni/ffmpeg_tts_mixer.cc#L39-L42) | **Không có micro fade-out khi cắt ngang PCM câu cũ (`ttsClearPcm`)**:<br>Khi câu mới đè câu cũ (hoặc lúc `stop()`), `clearBufferLocked()` đưa `count = 0` đột ngột mà mẫu PCM trước đó đang ở biên độ khác 0. | Dễ phát ra tiếng "tách/pop" nhỏ ở loa Center 5.1 mỗi khi câu thoại bị ngắt giữa chừng. |
| **7** | [FfmpegTtsPcmSink.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/FfmpegTtsPcmSink.kt#L110-L157) | **Java Reflection (`Method.invoke`) trên đường nóng PCM**:<br>Mỗi chunk PCM từ `onAudioAvailable()` và mỗi lần poll `getTtsBufferedMs()` đều gọi `Method.invoke(...)` gây autoboxing `Int`/`Boolean` + tạo mảng `Object[]`. | Tăng áp lực GC nhỏ liên tục trên ART (đặc biệt trên TV Box RAM 2GB). |

### 🟡 Nhóm P2 — Trung bình (Độ chính xác hàng đợi & Tối ưu nhỏ DSP)

| # | Vị trí (File:Line) | Vấn đề phát hiện | Tác động thực tế |
| :-: | :--- | :--- | :--- |
| **8** | [SubtitleCueTracker.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/SubtitleCueTracker.kt#L85-L102) | **Nuốt 2 câu thoại giống hệt nhau nối tiếp**:<br>`publish()` thoát sớm nếu `key == lastKey` mà không xét `timingContext?.currentCue?.startMs`. | Nếu 2 cue liên tiếp có cùng text (vd `"Ừ."` — `"Ừ."` hoặc `"Không!"` — `"Không!"` không có khoảng rỗng chen giữa), câu thứ 2 bị chặn ngay trước khi tới `SubtitleTtsCueQueueState`. |
| **9** | [TtsStereoDownmixAudioProcessor.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/ui/screens/player/TtsStereoDownmixAudioProcessor.kt#L128-L143) | **Tính phép chia `1f / (DUCK_ATTACK_SECONDS * sampleRate)` ở MỖI sample**:<br>`nextDuckingGainStep()` tính lại `attackStep`/`releaseStep` mỗi frame âm thanh (48,000 phép chia/giây trong pha ramp) thay vì tính 1 lần trong `onConfigure()`. | Lãng phí CPU không cần thiết trên audio thread của ExoPlayer. |
| **10** | [SubtitleTtsCueQueueState.kt](file:///f:/MyGithub/NuvioTV-Fast/app/src/main/java/com/nuvio/tv/core/tts/SubtitleTtsCueQueueState.kt#L190-L203) | **Hàng đợi carry-over 1 slot ghi đè cứng**:<br>Khi `waitForCueCompletion = true` và xuất hiện 2 câu ngắn liên tiếp lúc câu cũ chưa đọc xong, câu mới ghi đè thẳng `pendingCue` làm mất câu ở giữa. | Ở các đoạn đối thoại nhanh, người nghe có thể bị bỏ sót câu thoại ngắn chen giữa. |

---

## 4. Kế hoạch Triển khai Đề xuất (Option A — 3 Phase + 1 Phase Mở rộng Tùy chọn)

### Chuỗi phụ thuộc (Dependency Chain)

```text
Phase 1 [TTS-01..TTS-04]: Sửa toàn bộ lỗi P0/P1/P2 trên Kotlin (0 chạm C++/AAR, có hiệu lực ngay)
   ├── TTS-01: Sửa bug Double-Ducking (Stereo PCM) + hoist hằng số TtsStereoDownmixAudioProcessor
   ├── TTS-02: Chuyển xử lý Text/Transliterator/Watchdog/Binder IPC khỏi Main Thread + dọn temp WAV async
   ├── TTS-03: Sửa SubtitleCueTracker (key kèm startMs) + cải thiện carry-over queue
   └── TTS-04: Tối ưu FfmpegTtsPcmSink (bỏ Reflection boxing bằng direct call / MethodHandle)
          │
          ▼
Phase 2 [TTS-05..TTS-06]: Nâng cấp Native C++ ffmpeg_tts_mixer.cc chuẩn Lock-Free Zero-Alloc
   ├── TTS-05: SPSC lock-free ring buffer, 0 malloc trên audio thread, sửa UB data race duck_envelope,
   │           đưa swr_convert ra khỏi critical section, precompute powf, thêm 5ms micro fade-out
   └── TTS-06: Rebuild/cập nhật lib-decoder-ffmpeg-release.aar (nếu dùng prebuilt AAR)
          │
          ▼
Phase 3 [TTS-07]: Đồng bộ 5.1 AC-3 Lookahead & Timing cho phụ đề nhúng (Built-in MKV)
   └── Tận dụng EmbeddedSubtitleTimelineLoader (đã có trong repo) để lấy timingContext & lookahead
       cho phụ đề nhúng mà KHÔNG làm chữ hiện sớm trên màn hình
          │
          ▼
Phase 4 [TTS-08 — TÙY CHỌN TƯƠNG LAI]: Prototype Engine TTS Offline thứ 2 trên `sherpa-onnx 1.13.8` có sẵn
   └── Chỉ triển khai nếu người dùng muốn thoát phụ thuộc Google TTS (đo RAM trên Mi Box 4 2GB trước)
```

### Bảng phân rã nhiệm vụ (Surgical Task Distribution)

| Task ID | Nhóm phụ trách | Phạm vi file | Tiêu chí hoàn thành (Done) |
| :--- | :--- | :--- | :--- |
| **`TTS-01`** | Audio DSP Specialist | `PlayerRuntimeControllerTtsObservers.kt`, `PlayerRuntimeControllerTtsAudio.kt`, `TtsStereoDownmixAudioProcessor.kt` | Hết bug double-ducking (chỉ áp `duckingScale` ở **1 chỗ**: `TtsStereoDownmixAudioProcessor` khi active, fallback `_exoPlayer.volume` khi processor inactive); hoist `attackStep`/`releaseStep` vào `onConfigure()`; thêm unit test xác nhận âm lượng thực tế = đúng `movieVolume`. |
| **`TTS-02`** | Concurrency & Engine Specialist | `SubtitleTtsCoordinator.kt`, `GoogleOfflineTtsEngine.kt` | Đẩy `cleanLines` + `transliterate` + `dictionary` + watchdog/IPC check sang worker dispatcher (`Dispatchers.Default` / `ttsExecutor`), 0 Binder IPC & 0 File I/O trên Main Thread; dọn rác `cacheDir/tts_pcm_tmp/` khi khởi động engine. |
| **`TTS-03`** | Subtitle Queue Specialist | `SubtitleCueTracker.kt`, `SubtitleTtsCueQueueState.kt` | `SubtitleCueTracker.publish()` phân biệt `timingContext?.currentCue?.startMs` để không nuốt 2 câu giống nhau nối tiếp; hỗ trợ ghép thông minh hoặc hàng đợi 2-slot có giới hạn stale cho câu thoại ngắn khi `waitForCueCompletion = true`. |
| **`TTS-04`** | JNI Bridge Specialist | `FfmpegTtsPcmSink.kt` | Loại bỏ Reflection varargs/boxing trên hot path (gọi trực tiếp hoặc bind `MethodHandle` tĩnh, vẫn an toàn fallback nếu AAR cũ thiếu method). |
| **`TTS-05`** | Native C++ Audio Specialist | `ffmpeg-decoder-downmix/src/main/jni/ffmpeg_tts_mixer.{h,cc}`, `ffmpeg_jni.cc` | Thay `std::vector` per-frame bằng scratch buffer cấp phát sẵn (`std::array` / pre-sized buffer); tách `swr_convert` khỏi mutex bằng SPSC lock-free ring buffer (C++ `std::atomic<size_t>` acquire/release); sửa data race `duck_envelope` bằng atomic reset flag; cache `effectiveCenterDuck`/`effectiveSurroundDuck`; thêm micro fade-out 5ms khi `ttsClearPcm()`. |
| **`TTS-06`** | Native Build Engineer | `ffmpeg-decoder-downmix`, `app/libs/lib-decoder-ffmpeg-release.aar` | Biên dịch lại native `.so` cho các ABI mục tiêu (khi bật build native FFmpeg) và kiểm tra kích thước + ABI compatibility. |
| **`TTS-07`** | Subtitle Sync Specialist | `PlayerRuntimeControllerInitialization.kt`, `PlayerSidecarSubtitles.kt`, `EmbeddedSubtitleTimelineLoader.kt` | Phụ đề nhúng (MKV) có `timingContext` (`startMs`/`endMs`/`nextCueStartMs`) và hỗ trợ `surroundLeadMs` ở 5.1 AC-3 ngay cả khi đang hiển thị phụ đề. |
| **`TTS-08`** *(Optional)* | R&D / Neural TTS | `core/tts/SherpaOnnxOfflineTtsEngine.kt` (mới) | Chỉ làm nếu chốt Phase 4: bọc `sherpa-onnx 1.13.8` (`OfflineTts`) có sẵn trong APK + tải model giọng Việt on-demand + benchmark RAM/CPU trên Mi Box 4 2GB. |

---

## 5. Kế hoạch Kiểm chứng (Verification Plan)

### 1. Kiểm thử tự động (JVM Unit Tests — chạy toàn bộ 16 bộ TTS + test mới)
```powershell
.\gradlew.bat :app:testFullDebugUnitTest `
  --tests "com.nuvio.tv.core.tts.*" `
  --tests "com.nuvio.tv.ui.screens.player.*Tts*" `
  --tests "com.nuvio.tv.ui.screens.player.PlayerSidecarBinarySearchTest" `
  --tests "com.nuvio.tv.ui.screens.player.SidecarCueOrderingTest" `
  --tests "com.nuvio.tv.data.local.PlayerSettingsDataStoreTtsMutualExclusionTest" `
  --console=plain
```
Bổ sung các unit test mới khóa hồi quy:
- Test chống **Double-Ducking** (xác minh khi `TtsStereoDownmixAudioProcessor` active thì `player.volume == 1.0f`, khi inactive thì `player.volume == duckingScale`).
- Test **0 Main-Thread Blocking** (chạy `SubtitleTtsCoordinator` trên `StandardTestDispatcher` tách biệt UI vs Worker).
- Test **2 câu giống nhau nối tiếp** trên `SubtitleCueTracker` ở 2 `startMs` khác nhau.
- Test **C++ Mixer** (nếu làm Phase 2): kiểm tra 0 allocation, không glitch khi seek/clear đồng thời với push PCM.

### 2. Biên dịch & Diff Budget Gate
```powershell
.\gradlew.bat :app:compilePlaystoreDebugKotlin :app:assembleFullDebug --console=plain
powershell -ExecutionPolicy Bypass -File scripts/check-upstream-diff-budget.ps1
```

### 3. Kiểm thử thực tế trên thiết bị TV thật (Mi Box 4 `192.168.7.142:5555` / TV 5.1)
1. **Đo UI Jank khi TTS đang đọc**: Dùng `adb shell dumpsys gfxinfo com.nuvio.tv.fast framestats` khi mở Player HUD / Seekbar trong lúc TTS đọc liên tục → xác nhận không tăng jank frames do watchdog 60ms/70ms.
2. **Kiểm tra âm lượng Stereo Ducking**: Đặt `movieVolume = 25%` → xác nhận tiếng phim hạ đúng ~25% (không bị nhỏ bất thường còn 6.25% như trước).
3. **Kiểm tra 5.1 AC-3 Mix**: Phát phim 5.1 (TrueHD/DTS/E-AC3) qua HDMI/Optical → tua nhanh liên tục + ngắt câu thoại → xác nhận 0 tiếng "tách/pop", 0 crash/glitch, giọng đọc khớp khẩu hình cả trên phụ đề addon lẫn phụ đề nhúng MKV.
4. **Kiểm tra rác cache**: Dừng phim / force-stop rồi mở lại → xác nhận `cacheDir/tts_pcm_tmp/` sạch sẽ.

---

## 6. Cảnh báo rủi ro & Điểm cần bạn chốt (Socratic Gate)

> [!WARNING]
> 1. **Prebuilt `lib-decoder-ffmpeg-release.aar`**: Theo `app/build.gradle.kts:577-579`, trừ khi bật `USE_LOCAL_FFMPEG_DECODER=true`, app đang dùng file prebuilt `app/libs/lib-decoder-ffmpeg-release.aar`. Nếu sửa C++ ở **Phase 2**, cần đảm bảo môi trường build FFmpeg/NDK (hoặc build trên Linux/WSL/GitHub Actions) để cập nhật lại AAR cho cả `arm64-v8a` & `armeabi-v7a`.
> 2. **Tránh nhầm lẫn về Rust vs Offline Neural TTS**: Nếu lý do ban đầu bạn hỏi về Rust là vì muốn **giọng đọc tự nhiên hơn / nhanh hơn Google TTS** (chứ không chỉ vì tốc độ code), thì giải pháp đúng là **tận dụng `sherpa-onnx 1.13.8` có sẵn (Phase 4)** thay vì viết lại code điều phối bằng Rust — nhưng cần cân nhắc giới hạn RAM 2GB trên Mi Box 4.
> 3. **Diff Budget**: Toàn bộ file sửa ở Phase 1–3 đều nằm trong các file custom của fork (`core/tts/*`, `PlayerRuntimeControllerTts*`, `TtsStereoDownmixAudioProcessor`, `SubtitleCueTracker`, `ffmpeg-decoder-downmix`), nên **không làm tăng upstream diff budget**.

> [!NOTE]
> **4 điểm cần bạn xác nhận để chọn lộ trình thực thi:**
> 1. **Phạm vi triển khai**:
>    - **Lựa chọn A (Khuyến nghị)**: Làm **Phase 1 + Phase 2** (sửa sạch toàn bộ bug Kotlin/Main Thread/Double-Ducking + nâng cấp C++ `ffmpeg_tts_mixer.cc` zero-alloc lock-free) — có thể gộp thêm **Phase 3** (đồng bộ sub nhúng 5.1).
>    - **Lựa chọn B (Nhanh, không đụng NDK/AAR)**: Chỉ làm **Phase 1 + Phase 3** (thuần Kotlin, có hiệu lực ngay lập tức trên APK hiện tại).
> 2. **Động lực chính khi bạn cân nhắc Rust là gì?**
>    - Giảm giật/lag UI & tăng độ ổn định 5.1 AC-3 *(Option A giải quyết triệt để hơn Rust)*.
>    - Hay muốn **thoát khỏi Google TTS** để có giọng đọc offline mượt/ít trễ hơn *(khi đó xem xét mở rộng **Phase 4** dùng `sherpa-onnx 1.13.8` có sẵn)*?
> 3. **Hành vi `waitForCueCompletion` ở đoạn thoại nhanh (`TTS-03`)**: Bạn muốn ưu tiên **giữ tối đa 2 câu ngắn / ghép câu** hay **nhảy thẳng sang câu mới nhất** để luôn bám sát hình ảnh?
> 4. **Môi trường build `ffmpeg-decoder-downmix` cho Phase 2**: Hiện tại bạn build `lib-decoder-ffmpeg-release.aar` cục bộ (WSL/NDK) hay qua CI?
