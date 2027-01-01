#ifndef RACHEL_LIVE_PHOTO_PIXELS_H
#define RACHEL_LIVE_PHOTO_PIXELS_H

#include "live_photo.h"

static inline size_t live_photo_pixel_bytes(int32_t width, int32_t height) {
    if (width <= 0 || height <= 0 ||
        (int64_t)width * height > 33554432) return 0;
    return (size_t)width * height * 4;
}

#endif
