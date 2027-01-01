#include <android/log.h>
#include <jni.h>
#include <whisper.h>

#include <algorithm>
#include <array>
#include <memory>
#include <string>
#include <vector>

namespace {
constexpr int frame_samples = 1024;
constexpr int max_samples = 16'000 * 17;

struct VoiceModel {
    std::unique_ptr<whisper_context, decltype(&whisper_free)> speech{nullptr, whisper_free};
    std::unique_ptr<whisper_vad_context, decltype(&whisper_vad_free)> vad{nullptr, whisper_vad_free};
};

VoiceModel *model(jlong handle) {
    return reinterpret_cast<VoiceModel *>(handle);
}

void log_errors(ggml_log_level level, const char *message, void *) {
    if (level == GGML_LOG_LEVEL_ERROR) {
        __android_log_write(ANDROID_LOG_ERROR, "DartsVoice", message);
    }
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_sygix_flechettes_NativeWhisper_open(
        JNIEnv *env, jclass, jstring speech_file, jstring vad_file) {
    whisper_log_set(log_errors, nullptr);
    auto instance = std::make_unique<VoiceModel>();

    const char *speech_path = env->GetStringUTFChars(speech_file, nullptr);
    if (!speech_path) return 0;
    auto speech_params = whisper_context_default_params();
    speech_params.use_gpu = false;
    instance->speech.reset(whisper_init_from_file_with_params(speech_path, speech_params));
    env->ReleaseStringUTFChars(speech_file, speech_path);
    if (!instance->speech) return 0;

    const char *vad_path = env->GetStringUTFChars(vad_file, nullptr);
    if (!vad_path) return 0;
    auto vad_params = whisper_vad_default_context_params();
    vad_params.use_gpu = false;
    vad_params.n_threads = 1;
    instance->vad.reset(whisper_vad_init_from_file_with_params(vad_path, vad_params));
    env->ReleaseStringUTFChars(vad_file, vad_path);
    if (!instance->vad) return 0;

    return reinterpret_cast<jlong>(instance.release());
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_sygix_flechettes_NativeWhisper_resetVoiceActivity(JNIEnv *, jclass, jlong handle) {
    whisper_vad_reset_state(model(handle)->vad.get());
}

extern "C" JNIEXPORT jfloat JNICALL
Java_io_github_sygix_flechettes_NativeWhisper_voiceProbability(
        JNIEnv *env, jclass, jlong handle, jshortArray frame) {
    if (env->GetArrayLength(frame) != frame_samples) return -1;
    std::array<jshort, frame_samples> pcm;
    std::array<float, frame_samples> samples;
    env->GetShortArrayRegion(frame, 0, frame_samples, pcm.data());
    if (env->ExceptionCheck()) return -1;
    std::transform(pcm.begin(), pcm.end(), samples.begin(), [](jshort value) {
        return value / 32768.0f;
    });
    auto *vad = model(handle)->vad.get();
    if (!whisper_vad_detect_speech_no_reset(vad, samples.data(), samples.size())) return -1;
    int count = whisper_vad_n_probs(vad);
    if (count < 1) return -1;
    const auto *probabilities = whisper_vad_probs(vad);
    return *std::max_element(probabilities, probabilities + count);
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_io_github_sygix_flechettes_NativeWhisper_transcribe(
        JNIEnv *env, jclass, jlong handle, jshortArray audio, jint threads, jstring hint, jboolean quick) {
    int length = env->GetArrayLength(audio);
    if (length <= 0 || length > max_samples) return nullptr;

    std::vector<float> samples(length);
    jshort *pcm = env->GetShortArrayElements(audio, nullptr);
    if (!pcm) return nullptr;
    std::transform(pcm, pcm + length, samples.begin(), [](jshort value) {
        return value / 32768.0f;
    });
    env->ReleaseShortArrayElements(audio, pcm, JNI_ABORT);

    auto params = whisper_full_default_params(quick ? WHISPER_SAMPLING_GREEDY : WHISPER_SAMPLING_BEAM_SEARCH);
    params.beam_search.beam_size = 3;
    params.language = "fr";
    params.n_threads = std::clamp(static_cast<int>(threads), 1, 4);
    params.no_context = true;
    params.no_timestamps = true;
    params.suppress_nst = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.greedy.best_of = 1;
    params.temperature_inc = 0.0f;
    // Each encoder frame represents 20 ms. Give short turns a quiet tail
    // without encoding the whole 30-second window.
    if (quick) {
        const int tail = length >= 40000 ? 192 : 288;
        params.audio_ctx = std::min(whisper_n_audio_ctx(model(handle)->speech.get()),
                (length + 319) / 320 + tail);
    }
    const char *prompt = env->GetStringUTFChars(hint, nullptr);
    if (!prompt) return nullptr;
    params.initial_prompt = prompt;

    auto *speech = model(handle)->speech.get();
    int result_code = whisper_full(speech, params, samples.data(), length);
    env->ReleaseStringUTFChars(hint, prompt);
    if (result_code != 0) return nullptr;

    std::string text;
    for (int i = 0; i < whisper_full_n_segments(speech); ++i) {
        text += whisper_full_get_segment_text(speech, i);
    }
    const auto size = static_cast<jsize>(text.size());
    jbyteArray result = env->NewByteArray(size);
    if (result && size > 0) {
        env->SetByteArrayRegion(result, 0, size, reinterpret_cast<const jbyte *>(text.data()));
    }
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_sygix_flechettes_NativeWhisper_close(JNIEnv *, jclass, jlong handle) {
    delete model(handle);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_io_github_sygix_flechettes_NativeWhisper_uncertainNumber(JNIEnv *, jclass, jlong handle) {
    auto *speech = model(handle)->speech.get();
    for (int i = 0; i < whisper_full_n_segments(speech); ++i) {
        for (int j = 0; j < whisper_full_n_tokens(speech, i); ++j) {
            if (whisper_full_get_token_p(speech, i, j) >= 0.5f) continue;
            const char *token = whisper_full_get_token_text(speech, i, j);
            if (token && std::string(token).find_first_of("0123456789") != std::string::npos) return JNI_TRUE;
        }
    }
    return JNI_FALSE;
}
