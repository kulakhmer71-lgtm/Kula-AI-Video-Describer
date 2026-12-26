#include <jni.h>
#include <algorithm>
#include <memory>
#include <sstream>
#include <string>
#include <vector>
#include "whisper.h"

extern "C" JNIEXPORT jlong JNICALL
Java_com_kula_dubbing_WhisperNative_initModel(JNIEnv *env, jclass, jstring modelPath) {
    if (modelPath == nullptr) return 0;
    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    if (path == nullptr) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    whisper_context *context = whisper_init_from_file_with_params(path, params);
    env->ReleaseStringUTFChars(modelPath, path);
    return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_kula_dubbing_WhisperNative_transcribe(
        JNIEnv *env, jclass, jlong handle, jfloatArray audio, jstring language, jint threadCount) {
    auto *context = reinterpret_cast<whisper_context *>(handle);
    if (context == nullptr || audio == nullptr || language == nullptr) {
        return env->NewStringUTF("ERROR: INVALID_ASR_ARGUMENT");
    }
    const jsize sampleCount = env->GetArrayLength(audio);
    if (sampleCount <= 0) return env->NewStringUTF("ERROR: EMPTY_AUDIO");
    std::vector<float> samples(static_cast<size_t>(sampleCount));
    env->GetFloatArrayRegion(audio, 0, sampleCount, samples.data());
    if (env->ExceptionCheck()) return nullptr;

    const char *languageCode = env->GetStringUTFChars(language, nullptr);
    if (languageCode == nullptr) return nullptr;

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = std::max(1, std::min(8, static_cast<int>(threadCount)));
    params.language = languageCode;
    params.translate = false;
    params.no_context = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.suppress_nst = true;

    const int result = whisper_full(context, params, samples.data(), sampleCount);
    env->ReleaseStringUTFChars(language, languageCode);
    if (result != 0) return env->NewStringUTF("ERROR: WHISPER_INFERENCE_FAILED");

    std::ostringstream output;
    const char *detectedLanguage = whisper_lang_str(whisper_full_lang_id(context));
    if (detectedLanguage != nullptr && detectedLanguage[0] != '\0') {
        output << "LANG:" << detectedLanguage << "\n";
    }
    const int count = whisper_full_n_segments(context);
    for (int i = 0; i < count; ++i) {
        const int64_t startMs = whisper_full_get_segment_t0(context, i) * 10;
        const int64_t endMs = whisper_full_get_segment_t1(context, i) * 10;
        const char *text = whisper_full_get_segment_text(context, i);
        if (text != nullptr && text[0] != '\0') {
            output << "[" << startMs << "-" << endMs << "] " << text << "\n";
        }
    }
    return env->NewStringUTF(output.str().c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_kula_dubbing_WhisperNative_releaseModel(JNIEnv *, jclass, jlong handle) {
    auto *context = reinterpret_cast<whisper_context *>(handle);
    if (context != nullptr) whisper_free(context);
}
