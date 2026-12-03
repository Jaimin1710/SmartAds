#include <jni.h>
#include <string>

extern "C" JNIEXPORT jstring JNICALL
Java_AdsClass_ApiClient_baseURL(
        JNIEnv* env,
        jclass /* clazz */) {
    // Replace with your production remote config base URL (must end with '/')
    std::string url = "https://your-server-domain.com/api/";
    return env->NewStringUTF(url.c_str());
}
