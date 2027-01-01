#ifndef RACHEL_LIVE_PHOTO_H
#define RACHEL_LIVE_PHOTO_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct LivePhotoReader LivePhotoReader;

typedef struct LivePhotoInfo {
    int32_t width;
    int32_t height;
    int64_t duration_ms;
} LivePhotoInfo;

// The caller owns the reader and serializes all calls on it.
LivePhotoReader *live_photo_open(const char *path, LivePhotoInfo *info);
// Writes one tightly packed opaque BGRA frame into caller-owned memory.
int live_photo_read(LivePhotoReader *reader, int64_t time_ms, void *pixels, size_t capacity);
void live_photo_close(LivePhotoReader *reader);

#ifdef __cplusplus
}
#endif
#endif
