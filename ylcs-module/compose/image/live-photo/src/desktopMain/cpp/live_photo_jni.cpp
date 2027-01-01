#include <jni.h>
#include <string>

#include "live_photo.h"

extern "C" JNIEXPORT jlong JNICALL
Java_love_yinlin_compose_image_livephoto_DesktopLivePhotoBridge_openNative(
        JNIEnv *env, jobject, jbyteArray path, jlongArray metadata) {
    if (path == nullptr || metadata == nullptr || env->GetArrayLength(metadata) < 3) return 0;
    try {
        std::string utf8(env->GetArrayLength(path), '\0');
        env->GetByteArrayRegion(path, 0, static_cast<jsize>(utf8.size()),
            reinterpret_cast<jbyte *>(utf8.data()));
        if (env->ExceptionCheck()) return 0;
        LivePhotoInfo info{};
        auto reader = live_photo_open(utf8.c_str(), &info);
        if (!reader) return 0;
        const jlong values[] = {info.width, info.height, info.duration_ms};
        env->SetLongArrayRegion(metadata, 0, 3, values);
        if (!env->ExceptionCheck()) return reinterpret_cast<jlong>(reader);
        live_photo_close(reader);
    } catch (...) {
        return 0;
    }
    return 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_love_yinlin_compose_image_livephoto_DesktopLivePhotoBridge_readNative(
        JNIEnv *, jobject, jlong reader, jlong time_ms, jlong pixels, jint capacity) {
    return capacity > 0 && live_photo_read(reinterpret_cast<LivePhotoHandle>(reader), time_ms,
        reinterpret_cast<void *>(pixels), static_cast<size_t>(capacity)) != 0;
}

extern "C" JNIEXPORT void JNICALL
Java_love_yinlin_compose_image_livephoto_DesktopLivePhotoBridge_close(JNIEnv *, jobject, jlong reader) {
    live_photo_close(reinterpret_cast<LivePhotoHandle>(reader));
}
