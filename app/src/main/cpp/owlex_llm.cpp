// JNI bridge between the app (com.owlex.ai.llm.LlamaNative) and llama.cpp.
//
// One loaded model at a time, with one context. Each request sends the whole chat; the
// tokens already in the context's memory from the previous request are reused (only the
// part after the common prefix is processed), so follow-up messages start quickly.

#include <android/log.h>
#include <jni.h>

#include <algorithm>
#include <ctime>
#include <string>
#include <vector>

#include "common.h"
#include "ggml-backend.h"
#include "llama.h"

#define TAG "OwlexLlm"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

struct Engine {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    std::vector<llama_token> cached;  // tokens currently in the context's memory, in order
    int n_ctx = 0;
};

// Result codes of generate(), mirrored in LlamaNative.kt.
constexpr jint RESULT_DONE = 0;
constexpr jint RESULT_STOPPED = 1;
constexpr jint RESULT_FAILED = -1;
constexpr jint RESULT_TOO_LONG = -2;

// Which CPU backend variant was loaded ("loaded CPU backend from …"), for the speed test.
std::string g_backend_info;

void log_callback(ggml_log_level level, const char *text, void * /*user_data*/) {
    const int priority = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR
                       : level == GGML_LOG_LEVEL_WARN  ? ANDROID_LOG_WARN
                       : ANDROID_LOG_DEBUG;
    __android_log_write(priority, "llama.cpp", text);
    const std::string line(text);
    if (line.find("loaded CPU backend") != std::string::npos) g_backend_info += line;
}

std::string to_string(JNIEnv *env, jstring value) {
    const char *chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

// Formats the chat with the model's own template, falling back to ChatML.
std::string format_chat(const llama_model *model, const std::vector<std::string> &roles,
                        const std::vector<std::string> &contents) {
    std::vector<llama_chat_message> messages;
    size_t total = 0;
    for (size_t i = 0; i < roles.size(); i++) {
        messages.push_back({roles[i].c_str(), contents[i].c_str()});
        total += contents[i].size();
    }
    const char *tmpl = llama_model_chat_template(model, nullptr);
    std::vector<char> buf(total * 2 + 1024);
    for (const char *t : {tmpl, "chatml"}) {
        if (t == nullptr) continue;
        int32_t n = llama_chat_apply_template(t, messages.data(), messages.size(), true, buf.data(), (int32_t) buf.size());
        if (n > (int32_t) buf.size()) {
            buf.resize(n + 1);
            n = llama_chat_apply_template(t, messages.data(), messages.size(), true, buf.data(), (int32_t) buf.size());
        }
        if (n >= 0) return std::string(buf.data(), n);
        LOGW("chat template '%s' not supported, trying the next one", t == tmpl ? "model" : t);
    }
    return {};
}

}  // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_owlex_ai_llm_LlamaNative_init(JNIEnv *env, jobject, jstring native_lib_dir) {
    llama_log_set(log_callback, nullptr);
    // The CPU backends are separate libraries (one per CPU feature level); load them from
    // the app's native library folder.
    const std::string dir = to_string(env, native_lib_dir);
    ggml_backend_load_all_from_path(dir.c_str());
    llama_backend_init();
    LOGI("backends loaded: %zu", ggml_backend_reg_count());
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_owlex_ai_llm_LlamaNative_load(JNIEnv *env, jobject, jstring jpath, jint n_ctx, jint n_threads) {
    const std::string path = to_string(env, jpath);
    llama_model_params mparams = llama_model_default_params();
    llama_model *model = llama_model_load_from_file(path.c_str(), mparams);
    if (model == nullptr) {
        LOGE("could not load %s", path.c_str());
        return 0;
    }

    llama_context_params cparams = llama_context_default_params();
    const int ctx_size = std::min<int>(n_ctx, llama_model_n_ctx_train(model));
    cparams.n_ctx = ctx_size;
    cparams.n_batch = ctx_size;  // the whole prompt fits in one batch
    cparams.n_threads = n_threads;
    cparams.n_threads_batch = n_threads;
    llama_context *ctx = llama_init_from_model(model, cparams);
    if (ctx == nullptr) {
        LOGE("could not create a context for %s", path.c_str());
        llama_model_free(model);
        return 0;
    }

    auto *engine = new Engine();
    engine->model = model;
    engine->ctx = ctx;
    engine->n_ctx = (int) llama_n_ctx(ctx);
    LOGI("loaded %s: n_ctx=%d threads=%d", path.c_str(), engine->n_ctx, n_threads);
    return reinterpret_cast<jlong>(engine);
}

extern "C" JNIEXPORT void JNICALL
Java_com_owlex_ai_llm_LlamaNative_free(JNIEnv *, jobject, jlong handle) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    if (engine == nullptr) return;
    llama_free(engine->ctx);
    llama_model_free(engine->model);
    delete engine;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_owlex_ai_llm_LlamaNative_contextSize(JNIEnv *, jobject, jlong handle) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    return engine == nullptr ? 0 : engine->n_ctx;
}

extern "C" JNIEXPORT void JNICALL
Java_com_owlex_ai_llm_LlamaNative_setThreads(JNIEnv *, jobject, jlong handle, jint n_threads) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    if (engine != nullptr) llama_set_n_threads(engine->ctx, n_threads, n_threads);
}

// The CPU backend variant in use and the CPU features llama.cpp detected.
extern "C" JNIEXPORT jstring JNICALL
Java_com_owlex_ai_llm_LlamaNative_systemInfo(JNIEnv *env, jobject) {
    const std::string info = g_backend_info + llama_print_system_info();
    return env->NewStringUTF(info.c_str());
}

// Measures the loaded model: [prompt tokens/s, generated tokens/s]. Clears the context's
// memory, so the next reply processes its prompt in full.
extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_owlex_ai_llm_LlamaNative_benchmark(JNIEnv *env, jobject, jlong handle, jint n_prompt, jint n_gen) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    jdoubleArray out = env->NewDoubleArray(2);
    if (engine == nullptr) return out;

    llama_memory_t memory = llama_get_memory(engine->ctx);
    llama_memory_clear(memory, true);
    engine->cached.clear();

    const llama_vocab *vocab = llama_model_get_vocab(engine->model);
    const llama_token token = llama_vocab_bos(vocab) >= 0 ? llama_vocab_bos(vocab) : 0;
    common_batch batch(engine->ctx);
    for (int i = 0; i < n_prompt; i++) batch.add(token, i, 0, i == n_prompt - 1);

    const int64_t t0 = ggml_time_us();
    const bool prompt_ok = llama_process(engine->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) == 0;
    const int64_t t1 = ggml_time_us();
    bool gen_ok = prompt_ok;
    for (int i = 0; gen_ok && i < n_gen; i++) {
        batch.clear();
        batch.add(token, n_prompt + i, 0, true);
        gen_ok = llama_process(engine->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) == 0;
    }
    const int64_t t2 = ggml_time_us();
    llama_memory_clear(memory, true);

    const jdouble speeds[2] = {
        prompt_ok ? n_prompt / ((t1 - t0) / 1e6) : 0.0,
        gen_ok ? n_gen / ((t2 - t1) / 1e6) : 0.0
    };
    env->SetDoubleArrayRegion(out, 0, 2, speeds);
    return out;
}

// Generates the assistant's reply to the chat (roles[i], contents[i]). Each piece of text
// is passed to callback.onPiece(byte[]) as raw UTF-8 bytes (a piece may end in the middle
// of a character); returning false stops the reply.
extern "C" JNIEXPORT jint JNICALL
Java_com_owlex_ai_llm_LlamaNative_generate(JNIEnv *env, jobject, jlong handle, jobjectArray jroles,
                                           jobjectArray jcontents, jint max_tokens, jfloat temperature,
                                           jobject callback) {
    auto *engine = reinterpret_cast<Engine *>(handle);
    if (engine == nullptr) return RESULT_FAILED;

    std::vector<std::string> roles, contents;
    const jsize count = env->GetArrayLength(jroles);
    for (jsize i = 0; i < count; i++) {
        auto role = (jstring) env->GetObjectArrayElement(jroles, i);
        auto content = (jstring) env->GetObjectArrayElement(jcontents, i);
        roles.push_back(to_string(env, role));
        contents.push_back(to_string(env, content));
        env->DeleteLocalRef(role);
        env->DeleteLocalRef(content);
    }

    const std::string prompt = format_chat(engine->model, roles, contents);
    if (prompt.empty()) return RESULT_FAILED;

    const llama_vocab *vocab = llama_model_get_vocab(engine->model);
    std::vector<llama_token> tokens = common_tokenize(vocab, prompt, true, true);
    if ((int) tokens.size() + max_tokens > engine->n_ctx) return RESULT_TOO_LONG;

    // Reuse what is already in memory: keep the common prefix, drop the rest.
    size_t keep = 0;
    while (keep < engine->cached.size() && keep < tokens.size() && engine->cached[keep] == tokens[keep]) keep++;
    if (keep == tokens.size()) keep--;  // at least one token must be processed to get logits
    llama_memory_t memory = llama_get_memory(engine->ctx);
    llama_memory_seq_rm(memory, 0, (llama_pos) keep, -1);
    engine->cached.resize(keep);

    common_batch batch(engine->ctx);
    for (size_t i = keep; i < tokens.size(); i++) {
        batch.add(tokens[i], (llama_pos) i, 0, i == tokens.size() - 1);
    }
    if (llama_process(engine->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) {
        LOGE("prompt processing failed");
        llama_memory_clear(memory, true);
        engine->cached.clear();
        return RESULT_FAILED;
    }
    engine->cached = tokens;
    LOGI("prompt: %zu tokens, %zu reused", tokens.size(), keep);

    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_min_p(0.05f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist((uint32_t) time(nullptr)));

    jclass callback_class = env->GetObjectClass(callback);
    jmethodID on_piece = env->GetMethodID(callback_class, "onPiece", "([B)Z");

    jint result = RESULT_DONE;
    llama_pos pos = (llama_pos) tokens.size();
    for (int n = 0; n < max_tokens && pos < engine->n_ctx; n++) {
        const llama_token token = llama_sampler_sample(sampler, engine->ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) break;

        const std::string piece = common_token_to_piece(vocab, token, false);
        jbyteArray bytes = env->NewByteArray((jsize) piece.size());
        env->SetByteArrayRegion(bytes, 0, (jsize) piece.size(), reinterpret_cast<const jbyte *>(piece.data()));
        const jboolean keep_going = env->CallBooleanMethod(callback, on_piece, bytes);
        env->DeleteLocalRef(bytes);
        if (env->ExceptionCheck() || !keep_going) {
            result = RESULT_STOPPED;
            break;
        }

        batch.clear();
        batch.add(token, pos, 0, true);
        if (llama_process(engine->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) {
            LOGE("decoding failed at position %d", pos);
            result = RESULT_FAILED;
            break;
        }
        engine->cached.push_back(token);
        pos++;
    }

    llama_sampler_free(sampler);
    return result;
}
