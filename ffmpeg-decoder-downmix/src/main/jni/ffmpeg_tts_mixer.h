#ifndef FFMPEG_TTS_MIXER_H_
#define FFMPEG_TTS_MIXER_H_

#include <jni.h>
#include <stddef.h>
#include <stdint.h>
#include <atomic>
#include <mutex>
#include <vector>

extern "C" {
#include <libswresample/swresample.h>
}

// Power-of-two capacity (~10.92s at 48 kHz) for lock-free SPSC bitmask indexing.
static const size_t TTS_RING_CAPACITY = (static_cast<size_t>(1) << 19);
static const size_t TTS_RING_MASK = TTS_RING_CAPACITY - 1;
static const size_t TTS_CONSUMER_SCRATCH_SAMPLES = 4096;
static const int TTS_DEFAULT_SAMPLE_RATE = 48000;
static const float TTS_ENVELOPE_ATTACK_SECONDS = 0.025f;
static const float TTS_ENVELOPE_RELEASE_SECONDS = 0.250f;
static const float TTS_CLEAR_FADEOUT_SECONDS = 0.005f;

/**
 * Lock-free SPSC (single-producer, single-consumer) realtime TTS mixer state.
 *
 * - Producer/control methods (`ttsPushPcm`, `ttsClearPcm`, `ttsSetMixConfig`) are serialized by
 *   `producer_lock` and NEVER block the audio render thread.
 * - Consumer (`mixTtsIntoPlanar51`) performs ZERO mutex locks, ZERO heap allocations, and ZERO
 *   `powf()` calls per audio frame.
 * - Audio-thread-only DSP state (`duck_envelope`, `last_tts_sample`, `fade_out_*`) is mutated
 *   exclusively inside `mixTtsIntoPlanar51()` to guarantee zero C++ data races.
 */
struct TtsMixState {
  // Atomic configuration written by control thread, read lock-free by audio thread.
  std::atomic<bool> enabled;
  std::atomic<float> voice_gain;
  std::atomic<float> center_duck_gain;
  std::atomic<float> surround_duck_gain;
  std::atomic<float> effective_center_duck;
  std::atomic<float> effective_surround_duck;
  std::atomic<int> target_sample_rate;

  // Lock-free SPSC ring cursors (monotonic, masked with TTS_RING_MASK).
  std::atomic<uint64_t> write_index;
  std::atomic<uint64_t> read_index;
  std::atomic<uint64_t> clear_target_index;
  std::atomic<bool> reset_envelope_requested;

  // Fixed-size ring buffer allocated once at construction (never resized).
  std::vector<float> ring;

  // Audio-thread-only DSP state (never touched from producer/control threads).
  float duck_envelope;
  float last_tts_sample;
  float fade_out_start_sample;
  int fade_out_remaining;
  int fade_out_total;
  float consumer_scratch[TTS_CONSUMER_SCRATCH_SAMPLES];

  // Producer-thread-only resampling & scratch buffers guarded by producer_lock.
  std::mutex producer_lock;
  SwrContext* tts_swr;
  int tts_swr_in_rate;
  int tts_swr_in_channels;
  bool tts_swr_in_float;
  int tts_swr_out_rate;
  std::vector<uint8_t> producer_raw_scratch;
  std::vector<float> producer_mono_scratch;

  TtsMixState();
  ~TtsMixState();

  void pushSamplesProducerLocked(const float* samples, size_t n);
};

int ac3TargetSampleRate(int inputSampleRate);
void ttsSetMixConfig(TtsMixState* tts, bool enabled, float voiceGain,
                     float centerDuckGain, float surroundDuckGain);
void ttsSnapshotConfig(const TtsMixState* tts, bool* enabled, float* voiceGain,
                       float* centerDuckGain, float* surroundDuckGain);
void ttsClearPcm(TtsMixState* tts);
void ttsResetOnSeek(TtsMixState* tts);
int ttsGetBufferedMs(const TtsMixState* tts);
void ttsPushPcm(TtsMixState* tts, JNIEnv* env, jbyteArray pcmData,
                jint offsetBytes, jint lengthBytes, jint sampleRate,
                jint channelCount, jboolean isFloat);
void ttsUpdateTargetSampleRate(TtsMixState* tts, int targetSampleRate);
bool mixTtsIntoPlanar51(TtsMixState* tts, uint8_t** planarData,
                        int sampleCount, int channelCount, int sampleRate);

#endif  // FFMPEG_TTS_MIXER_H_
