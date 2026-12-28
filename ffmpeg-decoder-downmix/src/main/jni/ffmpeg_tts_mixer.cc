#include "ffmpeg_tts_mixer.h"

#include <android/log.h>
#include <math.h>
#include <string.h>
#include <algorithm>

extern "C" {
#include <libavutil/channel_layout.h>
#include <libavutil/error.h>
}

#define TTS_LOG_TAG "ffmpeg_tts_mixer"
#define TTS_LOGE(...) ((void)__android_log_print(ANDROID_LOG_ERROR, TTS_LOG_TAG, __VA_ARGS__))

namespace {

inline float computePerceptualDuck(float gain) {
  return powf(fmaxf(0.0f, fminf(1.0f, gain)), 1.8f);
}

inline uint64_t advanceCursorWithClear(TtsMixState* tts, uint64_t currentRead,
                                       bool* cleared) {
  const uint64_t clearTarget =
      tts->clear_target_index.load(std::memory_order_acquire);
  if (clearTarget > currentRead) {
    tts->read_index.store(clearTarget, std::memory_order_release);
    if (cleared) *cleared = true;
    return clearTarget;
  }
  if (cleared) *cleared = false;
  return currentRead;
}

}  // namespace

TtsMixState::TtsMixState()
    : enabled(false),
      voice_gain(1.0f),
      center_duck_gain(0.25f),
      surround_duck_gain(0.65f),
      effective_center_duck(computePerceptualDuck(0.25f)),
      effective_surround_duck(computePerceptualDuck(0.65f)),
      target_sample_rate(TTS_DEFAULT_SAMPLE_RATE),
      write_index(0),
      read_index(0),
      clear_target_index(0),
      reset_envelope_requested(false),
      ring(TTS_RING_CAPACITY, 0.0f),
      duck_envelope(0.0f),
      last_tts_sample(0.0f),
      fade_out_start_sample(0.0f),
      fade_out_remaining(0),
      fade_out_total(1),
      tts_swr(nullptr),
      tts_swr_in_rate(0),
      tts_swr_in_channels(0),
      tts_swr_in_float(false),
      tts_swr_out_rate(0) {
  memset(consumer_scratch, 0, sizeof(consumer_scratch));
}

TtsMixState::~TtsMixState() {
  if (tts_swr) {
    swr_free(&tts_swr);
    tts_swr = nullptr;
  }
}

void TtsMixState::pushSamplesProducerLocked(const float* samples, size_t n) {
  if (!samples || n == 0 || ring.empty()) {
    return;
  }
  const uint64_t r = read_index.load(std::memory_order_acquire);
  const uint64_t ct = clear_target_index.load(std::memory_order_relaxed);
  const uint64_t effectiveRead = r > ct ? r : ct;
  const uint64_t w = write_index.load(std::memory_order_relaxed);
  const size_t used = (w >= effectiveRead) ? static_cast<size_t>(w - effectiveRead) : 0;
  if (used >= TTS_RING_CAPACITY) {
    return;
  }
  const size_t avail = TTS_RING_CAPACITY - used;
  const size_t toWrite = std::min(n, avail);
  const size_t writePos = static_cast<size_t>(w & TTS_RING_MASK);
  const size_t first = std::min(toWrite, TTS_RING_CAPACITY - writePos);
  memcpy(ring.data() + writePos, samples, first * sizeof(float));
  if (toWrite > first) {
    memcpy(ring.data(), samples + first, (toWrite - first) * sizeof(float));
  }
  write_index.store(w + toWrite, std::memory_order_release);
}

int ac3TargetSampleRate(int inputSampleRate) {
  if (inputSampleRate == 32000 || inputSampleRate == 44100 || inputSampleRate == 48000) {
    return inputSampleRate;
  }
  return inputSampleRate > 0 && (inputSampleRate % 44100 == 0) ? 44100 : 48000;
}

void ttsSetMixConfig(TtsMixState* tts, bool enabled, float voiceGain,
                     float centerDuckGain, float surroundDuckGain) {
  if (!tts) return;
  const float safeVoice = fmaxf(0.0f, fminf(2.0f, voiceGain));
  const float safeCenter = fmaxf(0.0f, fminf(1.0f, centerDuckGain));
  const float safeSurround = fmaxf(0.0f, fminf(1.0f, surroundDuckGain));

  std::lock_guard<std::mutex> guard(tts->producer_lock);
  tts->voice_gain.store(safeVoice, std::memory_order_relaxed);
  tts->center_duck_gain.store(safeCenter, std::memory_order_relaxed);
  tts->surround_duck_gain.store(safeSurround, std::memory_order_relaxed);
  tts->effective_center_duck.store(computePerceptualDuck(safeCenter),
                                   std::memory_order_relaxed);
  tts->effective_surround_duck.store(computePerceptualDuck(safeSurround),
                                     std::memory_order_relaxed);
  tts->enabled.store(enabled, std::memory_order_release);
  if (!enabled) {
    const uint64_t w = tts->write_index.load(std::memory_order_relaxed);
    tts->clear_target_index.store(w, std::memory_order_release);
  }
}

void ttsSnapshotConfig(const TtsMixState* tts, bool* enabled, float* voiceGain,
                       float* centerDuckGain, float* surroundDuckGain) {
  if (!tts) return;
  if (enabled) *enabled = tts->enabled.load(std::memory_order_acquire);
  if (voiceGain) *voiceGain = tts->voice_gain.load(std::memory_order_relaxed);
  if (centerDuckGain) {
    *centerDuckGain = tts->center_duck_gain.load(std::memory_order_relaxed);
  }
  if (surroundDuckGain) {
    *surroundDuckGain = tts->surround_duck_gain.load(std::memory_order_relaxed);
  }
}

void ttsClearPcm(TtsMixState* tts) {
  if (!tts) return;
  std::lock_guard<std::mutex> guard(tts->producer_lock);
  const uint64_t w = tts->write_index.load(std::memory_order_relaxed);
  tts->clear_target_index.store(w, std::memory_order_release);
}

void ttsResetOnSeek(TtsMixState* tts) {
  if (!tts) return;
  const uint64_t w = tts->write_index.load(std::memory_order_acquire);
  tts->clear_target_index.store(w, std::memory_order_release);
  tts->reset_envelope_requested.store(true, std::memory_order_release);
}

int ttsGetBufferedMs(const TtsMixState* tts) {
  if (!tts) return 0;
  const uint64_t w = tts->write_index.load(std::memory_order_acquire);
  const uint64_t r = tts->read_index.load(std::memory_order_acquire);
  const uint64_t ct = tts->clear_target_index.load(std::memory_order_acquire);
  const uint64_t effectiveRead = r > ct ? r : ct;
  const uint64_t bufferedSamples = w > effectiveRead ? (w - effectiveRead) : 0ULL;
  const int rate = tts->target_sample_rate.load(std::memory_order_relaxed);
  const int safeRate = rate > 0 ? rate : TTS_DEFAULT_SAMPLE_RATE;
  return static_cast<int>((bufferedSamples * 1000ULL) / static_cast<uint64_t>(safeRate));
}

void ttsUpdateTargetSampleRate(TtsMixState* tts, int targetSampleRate) {
  if (!tts) return;
  const int safeRate = targetSampleRate > 0 ? targetSampleRate : TTS_DEFAULT_SAMPLE_RATE;
  tts->target_sample_rate.store(safeRate, std::memory_order_relaxed);
}

void ttsPushPcm(TtsMixState* tts, JNIEnv* env, jbyteArray pcmData,
                jint offsetBytes, jint lengthBytes, jint sampleRate,
                jint channelCount, jboolean isFloat) {
  if (!tts || !pcmData || offsetBytes < 0 || lengthBytes <= 0 ||
      sampleRate <= 0 || channelCount <= 0 || channelCount > 2) {
    return;
  }
  const jsize arrayLen = env->GetArrayLength(pcmData);
  if (offsetBytes > arrayLen || lengthBytes > arrayLen - offsetBytes) {
    return;
  }
  const int bytesPerSample =
      isFloat ? static_cast<int>(sizeof(float)) : static_cast<int>(sizeof(int16_t));
  const int frameBytes = bytesPerSample * channelCount;
  const int inFrames = lengthBytes / frameBytes;
  if (inFrames <= 0) return;

  // All resampling and producer scratch buffers stay strictly under producer_lock,
  // completely isolated from mixTtsIntoPlanar51() on the realtime audio thread.
  std::lock_guard<std::mutex> guard(tts->producer_lock);
  const size_t rawBytes = static_cast<size_t>(inFrames) * static_cast<size_t>(frameBytes);
  if (tts->producer_raw_scratch.size() < rawBytes) {
    tts->producer_raw_scratch.resize(rawBytes);
  }
  env->GetByteArrayRegion(pcmData, offsetBytes, static_cast<jsize>(rawBytes),
                          reinterpret_cast<jbyte*>(tts->producer_raw_scratch.data()));

  const int rawOutRate = tts->target_sample_rate.load(std::memory_order_relaxed);
  const int outRate = rawOutRate > 0 ? rawOutRate : TTS_DEFAULT_SAMPLE_RATE;

  const bool needSwrInit = !tts->tts_swr ||
                           tts->tts_swr_in_rate != sampleRate ||
                           tts->tts_swr_in_channels != channelCount ||
                           tts->tts_swr_in_float != (isFloat != JNI_FALSE) ||
                           tts->tts_swr_out_rate != outRate;
  if (needSwrInit) {
    if (tts->tts_swr) {
      swr_free(&tts->tts_swr);
      tts->tts_swr = nullptr;
    }
    AVChannelLayout inLayout = {};
    AVChannelLayout outLayout = {};
    av_channel_layout_default(&inLayout, channelCount);
    av_channel_layout_default(&outLayout, 1);
    AVSampleFormat inFmt = isFloat ? AV_SAMPLE_FMT_FLT : AV_SAMPLE_FMT_S16;
    SwrContext* swr = nullptr;
    int res = swr_alloc_set_opts2(&swr, &outLayout, AV_SAMPLE_FMT_FLT, outRate,
                                  &inLayout, inFmt, sampleRate, 0, nullptr);
    av_channel_layout_uninit(&inLayout);
    av_channel_layout_uninit(&outLayout);
    if (res < 0 || !swr) {
      TTS_LOGE("swr_alloc_set_opts2 (tts) failed: %d", res);
      return;
    }
    res = swr_init(swr);
    if (res < 0) {
      TTS_LOGE("swr_init (tts) failed: %d", res);
      swr_free(&swr);
      return;
    }
    tts->tts_swr = swr;
    tts->tts_swr_in_rate = sampleRate;
    tts->tts_swr_in_channels = channelCount;
    tts->tts_swr_in_float = (isFloat != JNI_FALSE);
    tts->tts_swr_out_rate = outRate;
  }

  const int maxOutSamples = swr_get_out_samples(tts->tts_swr, inFrames) + 32;
  if (maxOutSamples <= 0) return;

  if (tts->producer_mono_scratch.size() < static_cast<size_t>(maxOutSamples)) {
    tts->producer_mono_scratch.resize(static_cast<size_t>(maxOutSamples));
  }
  uint8_t* outPtrs[1] = {reinterpret_cast<uint8_t*>(tts->producer_mono_scratch.data())};
  const uint8_t* inPtrs[1] = {tts->producer_raw_scratch.data()};
  const int converted =
      swr_convert(tts->tts_swr, outPtrs, maxOutSamples, inPtrs, inFrames);
  if (converted > 0) {
    tts->pushSamplesProducerLocked(tts->producer_mono_scratch.data(),
                                   static_cast<size_t>(converted));
  }
}

bool mixTtsIntoPlanar51(TtsMixState* tts, uint8_t** planarData,
                        int sampleCount, int channelCount, int sampleRate) {
  if (!tts || !planarData || sampleCount <= 0 || channelCount < 3) {
    return false;
  }

  // Handle seek reset strictly on the audio thread (zero data race on DSP state).
  if (tts->reset_envelope_requested.exchange(false, std::memory_order_acquire)) {
    const uint64_t r = tts->read_index.load(std::memory_order_relaxed);
    advanceCursorWithClear(tts, r, nullptr);
    tts->duck_envelope = 0.0f;
    tts->last_tts_sample = 0.0f;
    tts->fade_out_remaining = 0;
  }

  const bool enabled = tts->enabled.load(std::memory_order_acquire);
  const float safeRate = sampleRate > 0 ? static_cast<float>(sampleRate) : 48000.0f;

  uint64_t r = tts->read_index.load(std::memory_order_relaxed);
  bool clearedNow = false;
  r = advanceCursorWithClear(tts, r, &clearedNow);
  if (clearedNow && fabsf(tts->last_tts_sample) > 0.0005f) {
    // Arm a 5ms linear micro fade-out from the interrupted sample amplitude to avoid Center pops.
    const int fadeSamples = static_cast<int>(fmaxf(1.0f, TTS_CLEAR_FADEOUT_SECONDS * safeRate));
    tts->fade_out_start_sample = tts->last_tts_sample;
    tts->fade_out_total = fadeSamples;
    tts->fade_out_remaining = fadeSamples;
    tts->last_tts_sample = 0.0f;
  }

  const uint64_t w = tts->write_index.load(std::memory_order_acquire);
  const uint64_t availableTotal = (enabled && w > r) ? (w - r) : 0ULL;

  if (availableTotal == 0ULL && tts->duck_envelope <= 0.0001f && tts->fade_out_remaining <= 0) {
    tts->duck_envelope = 0.0f;
    tts->last_tts_sample = 0.0f;
    return false;
  }

  const float voiceGain = tts->voice_gain.load(std::memory_order_relaxed);
  const float effectiveCenterDuck = tts->effective_center_duck.load(std::memory_order_relaxed);
  const float effectiveSurroundDuck = tts->effective_surround_duck.load(std::memory_order_relaxed);
  const float attackStep = 1.0f / fmaxf(1.0f, TTS_ENVELOPE_ATTACK_SECONDS * safeRate);
  const float releaseStep = 1.0f / fmaxf(1.0f, TTS_ENVELOPE_RELEASE_SECONDS * safeRate);

  float env = tts->duck_envelope;
  float lastSample = tts->last_tts_sample;
  int fadeRemaining = tts->fade_out_remaining;
  const float fadeStart = tts->fade_out_start_sample;
  const float invFadeTotal = 1.0f / static_cast<float>(tts->fade_out_total > 0 ? tts->fade_out_total : 1);

  int offset = 0;
  while (offset < sampleCount) {
    const int chunkLen = std::min(sampleCount - offset,
                                  static_cast<int>(TTS_CONSUMER_SCRATCH_SAMPLES));
    size_t popped = 0;
    if (enabled) {
      const uint64_t wNow = tts->write_index.load(std::memory_order_acquire);
      if (wNow > r) {
        const size_t avail = static_cast<size_t>(
            std::min<uint64_t>(wNow - r, static_cast<uint64_t>(chunkLen)));
        const size_t readPos = static_cast<size_t>(r & TTS_RING_MASK);
        const size_t first = std::min(avail, TTS_RING_CAPACITY - readPos);
        memcpy(tts->consumer_scratch, tts->ring.data() + readPos, first * sizeof(float));
        if (avail > first) {
          memcpy(tts->consumer_scratch + first, tts->ring.data(), (avail - first) * sizeof(float));
        }
        r += avail;
        tts->read_index.store(r, std::memory_order_release);
        popped = avail;
      }
    }

    for (int i = 0; i < chunkLen; ++i) {
      const bool hasVoice = enabled && (static_cast<size_t>(i) < popped);
      const float targetEnv = hasVoice ? 1.0f : 0.0f;
      if (env < targetEnv) {
        env = fminf(targetEnv, env + attackStep);
      } else if (env > targetEnv) {
        env = fmaxf(targetEnv, env - releaseStep);
      }

      const float fcGain = 1.0f - env * (1.0f - effectiveCenterDuck);
      const float surGain = 1.0f - env * (1.0f - effectiveSurroundDuck);
      float ttsSample = hasVoice ? (tts->consumer_scratch[i] * voiceGain) : 0.0f;
      if (fadeRemaining > 0) {
        ttsSample += fadeStart * (static_cast<float>(fadeRemaining) * invFadeTotal);
        --fadeRemaining;
      }
      lastSample = ttsSample;

      const int dstIdx = offset + i;
      for (int ch = 0; ch < channelCount; ++ch) {
        float* channelSamples = reinterpret_cast<float*>(planarData[ch]);
        if (ch == 2) {
          channelSamples[dstIdx] = channelSamples[dstIdx] * fcGain + ttsSample;
        } else {
          channelSamples[dstIdx] *= surGain;
        }
      }
    }
    offset += chunkLen;
  }

  tts->duck_envelope = env;
  tts->last_tts_sample = lastSample;
  tts->fade_out_remaining = fadeRemaining;
  return true;
}
