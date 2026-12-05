#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_AdsClass_ApiClient_baseURL(
        JNIEnv* env,
        jclass /* clazz */) {
    // Library default only — host app should supply production URL via
    // SmartAdsConfig.setFallbackBaseUrl(...) from its own JNI.
    std::string url = "";
    return env->NewStringUTF(url.c_str());
}
