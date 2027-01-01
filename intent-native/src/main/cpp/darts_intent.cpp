#include <android/log.h>
#include <jni.h>
#include <llama.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

namespace {
using Clock = std::chrono::steady_clock;
constexpr int context_tokens = 768;
constexpr int max_output_tokens = 24;

struct IntentModel {
    std::atomic<bool> cancelled{false};
    Clock::time_point deadline{};
    std::unique_ptr<llama_model, decltype(&llama_model_free)> model{nullptr, llama_model_free};
    std::unique_ptr<llama_context, decltype(&llama_free)> context{nullptr, llama_free};
    std::vector<llama_token> cached_prompt;
};

IntentModel *model(jlong handle) {
    return reinterpret_cast<IntentModel *>(handle);
}

void log_errors(ggml_log_level level, const char *message, void *) {
    if (level == GGML_LOG_LEVEL_ERROR) {
        __android_log_write(ANDROID_LOG_ERROR, "DartsIntent", message);
    }
}

bool abort_decode(void *data) {
    auto *instance = static_cast<IntentModel *>(data);
    return instance->cancelled.load() || Clock::now() >= instance->deadline;
}

std::string read_string(JNIEnv *env, jstring input) {
    const char *characters = env->GetStringUTFChars(input, nullptr);
    if (!characters) return {};
    std::string value(characters);
    env->ReleaseStringUTFChars(input, characters);
    return value;
}

bool decode(llama_context *context, llama_batch_ext *batch,
            const llama_token *tokens, int length, llama_pos start) {
    llama_batch_ext_clear(batch);
    for (int i = 0; i < length; ++i) {
        int32_t index = llama_batch_ext_add_token(batch, 0, tokens[i]);
        llama_pos position = start + i;
        if (index < 0 || !llama_batch_ext_set_pos(batch, index, &position)) return false;
    }
    llama_batch_ext_set_output_logits(batch, length - 1, true);
    return llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch) == 0;
}

std::string complete(IntentModel &instance, const std::string &prompt, const std::string &grammar) {
    auto *context = instance.context.get();
    auto *vocab = llama_model_get_vocab(instance.model.get());
    std::vector<llama_token> tokens(context_tokens - max_output_tokens);
    int32_t length = llama_tokenize(vocab, prompt.data(), prompt.size(), tokens.data(), tokens.size(),
            false, true);
    if (length <= 0) return {};

    auto *constraint = llama_sampler_init_grammar(vocab, grammar.c_str(), "root");
    if (!constraint) return {};
    std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler{
            llama_sampler_chain_init(llama_sampler_chain_default_params()), llama_sampler_free};
    llama_sampler_chain_add(sampler.get(), constraint);
    llama_sampler_chain_add(sampler.get(), llama_sampler_init_greedy());

    std::unique_ptr<llama_batch_ext, decltype(&llama_batch_ext_free)> batch{
            llama_batch_ext_init(context), llama_batch_ext_free};
    if (!batch) return {};

    // Keep the shared instructions and examples. Re-evaluate at least the last
    // token to obtain fresh logits, even if the same phrase is repeated.
    auto memory = llama_get_memory(context);
    auto &cached = instance.cached_prompt;
    int common = 0;
    while (common < length - 1 && common < static_cast<int>(cached.size())
            && tokens[common] == cached[common]) ++common;
    if (common == 0 || !llama_memory_seq_rm(memory, 0, common, -1)) {
        llama_memory_clear(memory, false);
        common = 0;
    }
    cached.clear();
    if (!decode(context, batch.get(), tokens.data() + common, length - common, common)) return {};
    cached.assign(tokens.begin(), tokens.begin() + length);

    std::string answer;
    for (int i = 0; i < max_output_tokens && !abort_decode(&instance); ++i) {
        llama_token token = llama_sampler_sample(sampler.get(), context, -1);
        if (llama_vocab_is_eog(vocab, token)) return answer;
        char piece[128];
        int32_t size = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (size <= 0) return {};
        answer.append(piece, size);
        if (!decode(context, batch.get(), &token, 1, length + i)) return {};
    }
    return {};
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_io_github_sygix_flechettes_NativeIntent_open(JNIEnv *env, jclass, jstring path, jint threads) {
    static std::once_flag backend;
    std::call_once(backend, [] {
        llama_log_set(log_errors, nullptr);
        llama_backend_init();
    });

    auto instance = std::make_unique<IntentModel>();
    auto model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    model_params.load_mode = LLAMA_LOAD_MODE_MMAP;
    model_params.use_extra_bufts = false;
    auto model_path = read_string(env, path);
    if (model_path.empty()) return 0;
    instance->model.reset(llama_model_load_from_file(model_path.c_str(), model_params));
    if (!instance->model) return 0;

    auto context_params = llama_context_default_params();
    context_params.n_ctx = context_tokens;
    context_params.n_batch = context_tokens;
    context_params.n_ubatch = 192;
    context_params.n_threads = std::clamp(static_cast<int>(threads), 1, 4);
    context_params.n_threads_batch = context_params.n_threads;
    context_params.offload_kqv = false;
    context_params.abort_callback = abort_decode;
    context_params.abort_callback_data = instance.get();
    // Context initialization may run a CPU graph before any request.
    instance->deadline = Clock::time_point::max();
    instance->context.reset(llama_init_from_model(instance->model.get(), context_params));
    return instance->context ? reinterpret_cast<jlong>(instance.release()) : 0;
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_sygix_flechettes_NativeIntent_ready(JNIEnv *, jclass, jlong handle) {
    model(handle)->cancelled.store(false);
}

extern "C" JNIEXPORT jstring JNICALL
Java_io_github_sygix_flechettes_NativeIntent_resolve(
        JNIEnv *env, jclass, jlong handle, jstring prompt, jstring grammar) {
    auto *instance = model(handle);
    instance->deadline = Clock::now() + std::chrono::seconds(8);
    std::string answer = complete(*instance, read_string(env, prompt), read_string(env, grammar));
    return env->NewStringUTF(answer.c_str()); // The grammar only generates ASCII.
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_sygix_flechettes_NativeIntent_cancel(JNIEnv *, jclass, jlong handle) {
    model(handle)->cancelled.store(true);
}

extern "C" JNIEXPORT void JNICALL
Java_io_github_sygix_flechettes_NativeIntent_close(JNIEnv *, jclass, jlong handle) {
    delete model(handle);
}
