#ifndef FFMPEG_TTS_MIXER_H_
#define FFMPEG_TTS_MIXER_H_

#include <jni.h>
#include <stddef.h>
#include <stdint.h>
#include <mutex>
#include <vector>

extern "C" {
#include <libswresample/swresample.h>
}

static const size_t TTS_RING_SECONDS = 10;
static const int TTS_DEFAULT_SAMPLE_RATE = 48000;
static const float TTS_ENVELOPE_ATTACK_SECONDS = 0.025f;
static const float TTS_ENVELOPE_RELEASE_SECONDS = 0.250f;

struct TtsMixState {
  std::mutex lock;
  bool enabled = false;
  float voice_gain = 1.0f;
  float center_duck_gain = 0.25f;
  float surround_duck_gain = 0.65f;
  float duck_envelope = 0.0f;
  int target_sample_rate = TTS_DEFAULT_SAMPLE_RATE;

  SwrContext* tts_swr = nullptr;
  int tts_swr_in_rate = 0;
  int tts_swr_in_channels = 0;
  bool tts_swr_in_float = false;
  int tts_swr_out_rate = 0;

  std::vector<float> ring;
  size_t read_pos = 0;
  size_t count = 0;

  TtsMixState();
  ~TtsMixState();

  void ensureCapacityLocked(int sampleRate);
  void clearBufferLocked();
  void pushSamplesLocked(const float* samples, size_t n);
  size_t popSamplesLocked(float* dst, size_t maxCount);
};

int ac3TargetSampleRate(int inputSampleRate);
void ttsSetMixConfig(TtsMixState* tts, bool enabled, float voiceGain,
                     float centerDuckGain, float surroundDuckGain);
void ttsClearPcm(TtsMixState* tts);
int ttsGetBufferedMs(TtsMixState* tts);
void ttsPushPcm(TtsMixState* tts, JNIEnv* env, jbyteArray pcmData,
                jint offsetBytes, jint lengthBytes, jint sampleRate,
                jint channelCount, jboolean isFloat);
void ttsUpdateTargetSampleRate(TtsMixState* tts, int targetSampleRate);
bool mixTtsIntoPlanar51(TtsMixState* tts, uint8_t** planarData,
                        int sampleCount, int channelCount, int sampleRate);

#endif  // FFMPEG_TTS_MIXER_H_
