#ifndef RACHEL_HARMONY_MEDIA_H
#define RACHEL_HARMONY_MEDIA_H

#include <multimedia/player_framework/avplayer.h>
#include <multimedia/drm_framework/native_mediakeysystem.h>
#include <multimedia/drm_framework/native_mediakeysession.h>
#include <native_buffer/native_buffer.h>
#include <native_image/graphic_error_code.h>
#include <native_image/native_image.h>
#include <native_window/external_window.h>
#include <poll.h>
#include <string.h>
#include <unistd.h>

typedef OH_AVPlayer *HarmonyAVPlayerHandle;
typedef OH_NativeImage *HarmonyNativeImageHandle;

typedef struct {
    OHNativeWindowBuffer *windowBuffer;
    OH_NativeBuffer *buffer;
    const uint8_t *pixels;
    OH_NativeBuffer_Planes planes;
    size_t size;
    int32_t width;
    int32_t height;
    int32_t stride;
    int32_t format;
} RachelHarmonyVideoFrame;

static inline OH_NativeImage *rachel_harmony_video_create(OH_AVPlayer *player, OH_OnFrameAvailable available, void *context) {
    OH_NativeImage *image = OH_ConsumerSurface_Create();
    if (image == NULL) return NULL;

    int32_t usage = OH_ConsumerSurface_SetDefaultUsage(image, NATIVEBUFFER_USAGE_CPU_READ | NATIVEBUFFER_USAGE_CPU_READ_OFTEN);
    OHNativeWindow *window = OH_NativeImage_AcquireNativeWindow(image);
    OH_OnFrameAvailableListener listener = { .context = context, .onFrameAvailable = available };
    if (usage != 0 || window == NULL || OH_NativeImage_SetOnFrameAvailableListener(image, listener) != 0 ||
        OH_AVPlayer_SetVideoSurface(player, window) != AV_ERR_OK) {
        OH_NativeImage_Destroy(&image);
    }
    return image;
}

static inline void rachel_harmony_video_destroy(OH_NativeImage *image) {
    OH_NativeImage_UnsetOnFrameAvailableListener(image);
    OH_NativeImage_Destroy(&image);
}

static inline void rachel_harmony_video_release(OH_NativeImage *image, RachelHarmonyVideoFrame *frame) {
    if (frame->pixels != NULL) OH_NativeBuffer_Unmap(frame->buffer);
    OH_NativeImage_ReleaseNativeWindowBuffer(image, frame->windowBuffer, -1);
}

static inline int32_t rachel_harmony_video_acquire(OH_NativeImage *image, RachelHarmonyVideoFrame *frame) {
    memset(frame, 0, sizeof(*frame));
    int fence = -1;
    int32_t result = OH_NativeImage_AcquireLatestNativeWindowBuffer(image, &frame->windowBuffer, &fence);
    if (result == NATIVE_ERROR_NO_BUFFER) return 0;
    if (result != 0) return -1;

    if (fence >= 0) {
        struct pollfd signal = { .fd = fence, .events = POLLIN, .revents = 0 };
        int ready = poll(&signal, 1, 24);
        if (ready <= 0 || (signal.revents & POLLIN) == 0) {
            OH_NativeImage_ReleaseNativeWindowBuffer(image, frame->windowBuffer, fence);
            return 0;
        }
        close(fence);
    }

    BufferHandle *handle = OH_NativeWindow_GetBufferHandleFromNative(frame->windowBuffer);
    if (handle == NULL || handle->size <= 0 ||
        OH_NativeBuffer_FromNativeWindowBuffer(frame->windowBuffer, &frame->buffer) != 0 || frame->buffer == NULL) {
        rachel_harmony_video_release(image, frame);
        return -1;
    }

    OH_NativeBuffer_Config config = {0};
    OH_NativeBuffer_GetConfig(frame->buffer, &config);
    frame->size = (size_t)handle->size;
    frame->width = config.width;
    frame->height = config.height;
    frame->stride = config.stride;
    frame->format = config.format;
    if (frame->width <= 0 || frame->height <= 0 || (uint64_t)frame->width * frame->height > 16777216ULL) {
        rachel_harmony_video_release(image, frame);
        return -1;
    }

    void *address = NULL;
    bool packed = frame->format == NATIVEBUFFER_PIXEL_FMT_RGBA_8888 || frame->format == NATIVEBUFFER_PIXEL_FMT_BGRA_8888;
    int32_t mapped = packed ? OH_NativeBuffer_Map(frame->buffer, &address) :
        OH_NativeBuffer_MapPlanes(frame->buffer, &address, &frame->planes);
    if (mapped != 0 || address == NULL) {
        if (mapped == 0) OH_NativeBuffer_Unmap(frame->buffer);
        rachel_harmony_video_release(image, frame);
        return -1;
    }
    frame->pixels = address;
    return 1;
}

static inline bool rachel_harmony_video_plane_fits(size_t size, OH_NativeBuffer_Plane plane,
    uint32_t width, uint32_t height, uint32_t sampleBytes) {
    if (plane.columnStride < sampleBytes) return false;
    uint64_t rowBytes = (uint64_t)(width - 1) * plane.columnStride + sampleBytes;
    if (rowBytes > plane.rowStride || plane.offset > size) return false;
    return (uint64_t)(height - 1) * plane.rowStride + rowBytes <= size - plane.offset;
}

static inline uint8_t rachel_harmony_video_color(int value) {
    value >>= 8;
    return (uint8_t)(value < 0 ? 0 : (value > 255 ? 255 : value));
}

static inline bool rachel_harmony_video_copy(const RachelHarmonyVideoFrame *frame, uint8_t *output) {
    uint32_t width = (uint32_t)frame->width;
    uint32_t height = (uint32_t)frame->height;
    size_t outputStride = (size_t)width * 4;

    if (frame->format == NATIVEBUFFER_PIXEL_FMT_RGBA_8888 || frame->format == NATIVEBUFFER_PIXEL_FMT_BGRA_8888) {
        if (frame->stride <= 0 || (size_t)frame->stride < outputStride ||
            (uint64_t)(height - 1) * frame->stride + outputStride > frame->size) return false;
        for (uint32_t y = 0; y < height; ++y) {
            const uint8_t *source = frame->pixels + (size_t)y * frame->stride;
            uint8_t *row = output + (size_t)y * outputStride;
            if (frame->format == NATIVEBUFFER_PIXEL_FMT_RGBA_8888) memcpy(row, source, outputStride);
            else {
                for (size_t p = 0; p < outputStride; p += 4) {
                    row[p] = source[p + 2];
                    row[p + 1] = source[p + 1];
                    row[p + 2] = source[p];
                    row[p + 3] = 255;
                }
            }
        }
        return true;
    }

    bool interleaved = frame->format == NATIVEBUFFER_PIXEL_FMT_YCBCR_420_SP || frame->format == NATIVEBUFFER_PIXEL_FMT_YCRCB_420_SP;
    bool planar = frame->format == NATIVEBUFFER_PIXEL_FMT_YCBCR_420_P || frame->format == NATIVEBUFFER_PIXEL_FMT_YCRCB_420_P;
    if ((!interleaved && !planar) || frame->planes.planeCount < (interleaved ? 2 : 3)) return false;
    bool reverse = frame->format == NATIVEBUFFER_PIXEL_FMT_YCRCB_420_SP || frame->format == NATIVEBUFFER_PIXEL_FMT_YCRCB_420_P;
    OH_NativeBuffer_Plane luma = frame->planes.planes[0];
    OH_NativeBuffer_Plane chroma1 = frame->planes.planes[1];
    OH_NativeBuffer_Plane chroma2 = frame->planes.planes[2];
    if (interleaved && chroma1.columnStride == 1) chroma1.columnStride = 2;
    uint32_t chromaWidth = (width + 1) / 2;
    uint32_t chromaHeight = (height + 1) / 2;
    if (!rachel_harmony_video_plane_fits(frame->size, luma, width, height, 1) ||
        !rachel_harmony_video_plane_fits(frame->size, chroma1, chromaWidth, chromaHeight, interleaved ? 2 : 1) ||
        (planar && !rachel_harmony_video_plane_fits(frame->size, chroma2, chromaWidth, chromaHeight, 1))) return false;

    OH_NativeBuffer_ColorSpace space = OH_COLORSPACE_NONE;
    OH_NativeBuffer_GetColorSpace(frame->buffer, &space);
    bool hd = space == OH_COLORSPACE_BT709_LIMIT || space == OH_COLORSPACE_BT709_FULL ||
        (space == OH_COLORSPACE_NONE && width >= 1280);
    bool full = space == OH_COLORSPACE_BT709_FULL || space == OH_COLORSPACE_BT601_EBU_FULL ||
        space == OH_COLORSPACE_BT601_SMPTE_C_FULL;
    int red = full ? (hd ? 403 : 359) : (hd ? 459 : 409);
    int greenU = full ? (hd ? 48 : 88) : (hd ? 55 : 100);
    int greenV = full ? (hd ? 120 : 183) : (hd ? 136 : 208);
    int blue = full ? (hd ? 475 : 454) : (hd ? 541 : 516);

    for (uint32_t y = 0; y < height; ++y) {
        const uint8_t *lumaRow = frame->pixels + luma.offset + (size_t)y * luma.rowStride;
        const uint8_t *chromaRow1 = frame->pixels + chroma1.offset + (size_t)(y / 2) * chroma1.rowStride;
        const uint8_t *chromaRow2 = planar ? frame->pixels + chroma2.offset + (size_t)(y / 2) * chroma2.rowStride : NULL;
        uint8_t *row = output + (size_t)y * outputStride;
        for (uint32_t x = 0; x < width; ++x) {
            uint32_t cx = x / 2;
            size_t chromaIndex = (size_t)cx * chroma1.columnStride;
            int first = chromaRow1[chromaIndex] - 128;
            int second = (interleaved ? chromaRow1[chromaIndex + 1] : chromaRow2[(size_t)cx * chroma2.columnStride]) - 128;
            int u = reverse ? second : first;
            int v = reverse ? first : second;
            int yValue = lumaRow[(size_t)x * luma.columnStride];
            int scaledY = full ? 256 * yValue : 298 * (yValue - 16);
            row[4 * x] = rachel_harmony_video_color(scaledY + red * v + 128);
            row[4 * x + 1] = rachel_harmony_video_color(scaledY - greenU * u - greenV * v + 128);
            row[4 * x + 2] = rachel_harmony_video_color(scaledY + blue * u + 128);
            row[4 * x + 3] = 255;
        }
    }
    return true;
}

#endif
