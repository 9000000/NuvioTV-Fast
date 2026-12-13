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

TtsMixState::TtsMixState() : ring(TTS_DEFAULT_SAMPLE_RATE * TTS_RING_SECONDS, 0.0f) {}

TtsMixState::~TtsMixState() {
  if (tts_swr) {
    swr_free(&tts_swr);
    tts_swr = nullptr;
  }
}

void TtsMixState::ensureCapacityLocked(int sampleRate) {
  int safeRate = sampleRate > 0 ? sampleRate : TTS_DEFAULT_SAMPLE_RATE;
  size_t desired = static_cast<size_t>(safeRate) * TTS_RING_SECONDS;
  if (ring.size() < desired) {
    std::vector<float> next(desired, 0.0f);
    size_t cap = ring.size();
    for (size_t i = 0; i < count; ++i) {
      next[i] = ring[(read_pos + i) % cap];
    }
    ring.swap(next);
    read_pos = 0;
  }
}

void TtsMixState::clearBufferLocked() {
  read_pos = 0;
  count = 0;
}

void TtsMixState::pushSamplesLocked(const float* samples, size_t n) {
  if (!samples || n == 0 || ring.empty()) {
    return;
  }
  size_t cap = ring.size();
  if (n >= cap) {
    samples += (n - cap);
    n = cap;
    read_pos = 0;
    count = 0;
  }
  if (count + n > cap) {
    size_t drop = (count + n) - cap;
    read_pos = (read_pos + drop) % cap;
    count -= drop;
  }
  size_t write_pos = (read_pos + count) % cap;
  size_t first = std::min(n, cap - write_pos);
  memcpy(ring.data() + write_pos, samples, first * sizeof(float));
  if (n > first) {
    memcpy(ring.data(), samples + first, (n - first) * sizeof(float));
  }
  count += n;
}

size_t TtsMixState::popSamplesLocked(float* dst, size_t maxCount) {
  if (!dst || maxCount == 0 || count == 0 || ring.empty()) {
    return 0;
  }
  size_t cap = ring.size();
  size_t take = std::min(maxCount, count);
  size_t first = std::min(take, cap - read_pos);
  memcpy(dst, ring.data() + read_pos, first * sizeof(float));
  if (take > first) {
    memcpy(dst + first, ring.data(), (take - first) * sizeof(float));
  }
  read_pos = (read_pos + take) % cap;
  count -= take;
  return take;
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
  std::lock_guard<std::mutex> guard(tts->lock);
  tts->enabled = enabled;
  tts->voice_gain = fmaxf(0.0f, fminf(2.0f, voiceGain));
  tts->center_duck_gain = fmaxf(0.0f, fminf(1.0f, centerDuckGain));
  tts->surround_duck_gain = fmaxf(0.0f, fminf(1.0f, surroundDuckGain));
  if (!tts->enabled) {
    tts->clearBufferLocked();
  }
}

void ttsClearPcm(TtsMixState* tts) {
  if (!tts) return;
  std::lock_guard<std::mutex> guard(tts->lock);
  tts->clearBufferLocked();
}

int ttsGetBufferedMs(TtsMixState* tts) {
  if (!tts) return 0;
  std::lock_guard<std::mutex> guard(tts->lock);
  int rate = tts->target_sample_rate > 0 ? tts->target_sample_rate : TTS_DEFAULT_SAMPLE_RATE;
  return static_cast<int>((tts->count * 1000ULL) / static_cast<size_t>(rate));
}

void ttsUpdateTargetSampleRate(TtsMixState* tts, int targetSampleRate) {
  if (!tts) return;
  std::lock_guard<std::mutex> guard(tts->lock);
  tts->target_sample_rate = targetSampleRate > 0 ? targetSampleRate : TTS_DEFAULT_SAMPLE_RATE;
  tts->ensureCapacityLocked(tts->target_sample_rate);
}

void ttsPushPcm(TtsMixState* tts, JNIEnv* env, jbyteArray pcmData,
                jint offsetBytes, jint lengthBytes, jint sampleRate,
                jint channelCount, jboolean isFloat) {
  if (!tts || !pcmData || offsetBytes < 0 || lengthBytes <= 0 ||
      sampleRate <= 0 || channelCount <= 0 || channelCount > 2) {
    return;
  }
  jsize arrayLen = env->GetArrayLength(pcmData);
  if (offsetBytes > arrayLen || lengthBytes > arrayLen - offsetBytes) {
    return;
  }
  int bytesPerSample = isFloat ? static_cast<int>(sizeof(float)) : static_cast<int>(sizeof(int16_t));
  int frameBytes = bytesPerSample * channelCount;
  int inFrames = lengthBytes / frameBytes;
  if (inFrames <= 0) return;

  std::vector<uint8_t> raw(static_cast<size_t>(inFrames * frameBytes));
  env->GetByteArrayRegion(pcmData, offsetBytes, inFrames * frameBytes,
                          reinterpret_cast<jbyte*>(raw.data()));

  std::lock_guard<std::mutex> guard(tts->lock);
  int outRate = tts->target_sample_rate > 0 ? tts->target_sample_rate : TTS_DEFAULT_SAMPLE_RATE;
  tts->ensureCapacityLocked(outRate);

  bool needSwrInit = !tts->tts_swr ||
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

  int maxOutSamples = swr_get_out_samples(tts->tts_swr, inFrames) + 32;
  if (maxOutSamples <= 0) return;

  std::vector<float> monoOut(static_cast<size_t>(maxOutSamples));
  uint8_t* outPtrs[1] = {reinterpret_cast<uint8_t*>(monoOut.data())};
  const uint8_t* inPtrs[1] = {raw.data()};
  int converted = swr_convert(tts->tts_swr, outPtrs, maxOutSamples, inPtrs, inFrames);
  if (converted > 0) {
    tts->pushSamplesLocked(monoOut.data(), static_cast<size_t>(converted));
  }
}

bool mixTtsIntoPlanar51(TtsMixState* tts, uint8_t** planarData,
                        int sampleCount, int channelCount, int sampleRate) {
  if (!tts || !planarData || sampleCount <= 0 || channelCount < 3) {
    return false;
  }
  bool enabled = false;
  float voiceGain = 1.0f;
  float centerDuckGain = 0.25f;
  float surroundDuckGain = 0.65f;
  std::vector<float> ttsChunk;
  size_t popped = 0;

  {
    std::lock_guard<std::mutex> guard(tts->lock);
    enabled = tts->enabled;
    voiceGain = tts->voice_gain;
    centerDuckGain = tts->center_duck_gain;
    surroundDuckGain = tts->surround_duck_gain;
    if (!enabled && tts->count == 0 && tts->duck_envelope <= 0.0001f) {
      tts->duck_envelope = 0.0f;
      return false;
    }
    if (enabled && tts->count > 0) {
      ttsChunk.resize(static_cast<size_t>(sampleCount));
      popped = tts->popSamplesLocked(ttsChunk.data(), static_cast<size_t>(sampleCount));
    }
  }

  if (popped == 0 && tts->duck_envelope <= 0.0001f) {
    tts->duck_envelope = 0.0f;
    return false;
  }

  const float safeRate = sampleRate > 0 ? static_cast<float>(sampleRate) : 48000.0f;
  const float attackStep = 1.0f / fmaxf(1.0f, TTS_ENVELOPE_ATTACK_SECONDS * safeRate);
  const float releaseStep = 1.0f / fmaxf(1.0f, TTS_ENVELOPE_RELEASE_SECONDS * safeRate);

  const float effectiveCenterDuck = powf(fmaxf(0.0f, fminf(1.0f, centerDuckGain)), 1.8f);
  const float effectiveSurroundDuck = powf(fmaxf(0.0f, fminf(1.0f, surroundDuckGain)), 1.8f);

  float env = tts->duck_envelope;
  for (int i = 0; i < sampleCount; ++i) {
    const bool hasVoice = enabled && (static_cast<size_t>(i) < popped);
    const float targetEnv = hasVoice ? 1.0f : 0.0f;
    if (env < targetEnv) {
      env = fminf(targetEnv, env + attackStep);
    } else if (env > targetEnv) {
      env = fmaxf(targetEnv, env - releaseStep);
    }

    const float fcGain = 1.0f - env * (1.0f - effectiveCenterDuck);
    const float surGain = 1.0f - env * (1.0f - effectiveSurroundDuck);
    const float ttsSample = hasVoice ? (ttsChunk[static_cast<size_t>(i)] * voiceGain) : 0.0f;

    for (int ch = 0; ch < channelCount; ++ch) {
      float* channelSamples = reinterpret_cast<float*>(planarData[ch]);
      if (ch == 2) {
        channelSamples[i] = channelSamples[i] * fcGain + ttsSample;
      } else {
        channelSamples[i] *= surGain;
      }
    }
  }
  tts->duck_envelope = env;
  return true;
}
