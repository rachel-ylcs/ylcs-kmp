#include "live_photo_pixels.h"

#import <AVFoundation/AVFoundation.h>
#import <CoreVideo/CoreVideo.h>

#include <cmath>
#include <cstring>
#include <memory>

struct LivePhotoReader {
    AVURLAsset *asset = nil;
    AVAssetTrack *track = nil;
    AVAssetReader *reader = nil;
    AVAssetReaderTrackOutput *output = nil;
    CMSampleBufferRef sample = nullptr;
    CMTime sample_time = kCMTimeInvalid;
    int64_t last_request = -1;
    int32_t width = 0;
    int32_t height = 0;
    CGAffineTransform transform = CGAffineTransformIdentity;

    ~LivePhotoReader() {
        if (sample) CFRelease(sample);
        [reader cancelReading];
    }

    bool start(CMTime begin) {
        [reader cancelReading];
        if (sample) CFRelease(sample);
        sample = nullptr;
        sample_time = kCMTimeInvalid;
        reader = [[AVAssetReader alloc] initWithAsset:asset error:nullptr];
        output = [[AVAssetReaderTrackOutput alloc] initWithTrack:track outputSettings:@{
            (id)kCVPixelBufferPixelFormatTypeKey: @(kCVPixelFormatType_32BGRA)
        }];
        output.alwaysCopiesSampleData = NO;
        if (!reader || ![reader canAddOutput:output]) return false;
        [reader addOutput:output];
        reader.timeRange = CMTimeRangeMake(begin, kCMTimePositiveInfinity);
        return [reader startReading];
    }

    bool copy_frame(uint8_t *result) const {
        CVPixelBufferRef buffer = CMSampleBufferGetImageBuffer(sample);
        if (!buffer || CVPixelBufferGetPixelFormatType(buffer) != kCVPixelFormatType_32BGRA ||
            CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly) != kCVReturnSuccess) return false;
        const auto w = CVPixelBufferGetWidth(buffer);
        const auto h = CVPixelBufferGetHeight(buffer);
        const auto pitch = CVPixelBufferGetBytesPerRow(buffer);
        const auto *pixels = static_cast<const uint8_t *>(CVPixelBufferGetBaseAddress(buffer));
        const bool swapped = transform.a == 0;
        const bool valid = pixels && pitch >= w * 4 &&
            (swapped ? h : w) == static_cast<size_t>(width) &&
            (swapped ? w : h) == static_cast<size_t>(height);
        if (valid && transform.a == 1 && transform.d == 1) {
            for (size_t y = 0; y < h; ++y) std::memcpy(result + y * w * 4, pixels + y * pitch, w * 4);
        } else if (valid) {
            const size_t out_width = static_cast<size_t>(width);
            for (size_t y = 0; y < h; ++y) {
                const auto *row = pixels + y * pitch;
                for (size_t x = 0; x < w; ++x) {
                    const size_t dx = swapped ? (transform.c > 0 ? y : h - 1 - y)
                        : (transform.a > 0 ? x : w - 1 - x);
                    const size_t dy = swapped ? (transform.b > 0 ? x : w - 1 - x)
                        : (transform.d > 0 ? y : h - 1 - y);
                    std::memcpy(result + (dy * out_width + dx) * 4, row + x * 4, 4);
                }
            }
        }
        CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly);
        return valid;
    }
};

LivePhotoHandle live_photo_open(const char *path, LivePhotoInfo *info) {
    @autoreleasepool {
        if (!path || !info) return nullptr;
        NSString *name = [NSString stringWithUTF8String:path];
        if (!name) return nullptr;
        auto result = std::unique_ptr<LivePhotoReader>(new(std::nothrow) LivePhotoReader());
        if (!result) return nullptr;
        result->asset = [AVURLAsset URLAssetWithURL:[NSURL fileURLWithPath:name] options:nil];
        result->track = [[result->asset tracksWithMediaType:AVMediaTypeVideo] firstObject];
        if (!result->track) return nullptr;
        const CGSize size = result->track.naturalSize;
        if (size.width <= 0 || size.width > INT32_MAX || size.height <= 0 || size.height > INT32_MAX) return nullptr;
        const auto w = static_cast<int32_t>(size.width);
        const auto h = static_cast<int32_t>(size.height);
        const auto t = result->track.preferredTransform;
        if ((t.a == 0 && t.d == 0 && std::abs(t.b) == 1 && std::abs(t.c) == 1) ||
            (t.b == 0 && t.c == 0 && std::abs(t.a) == 1 && std::abs(t.d) == 1)) result->transform = t;
        const bool swapped = result->transform.a == 0;
        result->width = swapped ? h : w;
        result->height = swapped ? w : h;
        const CMTime duration = CMTimeConvertScale(result->asset.duration, 1000, kCMTimeRoundingMethod_Default);
        if (!CMTIME_IS_NUMERIC(duration) || duration.value <= 0 ||
            !live_photo_pixel_bytes(result->width, result->height) || !result->start(kCMTimeZero)) return nullptr;
        *info = {result->width, result->height, duration.value};
        return result.release();
    }
}

int live_photo_read(LivePhotoHandle handle, int64_t time_ms, void *pixels, size_t capacity) {
    auto *state = static_cast<LivePhotoReader *>(handle);
    @autoreleasepool {
        if (!state || !pixels || time_ms < 0 || capacity < live_photo_pixel_bytes(state->width, state->height)) return 0;
        const CMTime target = CMTimeMake(time_ms, 1000);
        if (state->last_request > time_ms && !state->start(target)) return 0;
        state->last_request = time_ms;
        while (!state->sample || CMTimeCompare(state->sample_time, target) < 0) {
            CMSampleBufferRef next = [state->output copyNextSampleBuffer];
            if (!next) {
                if (state->reader.status != AVAssetReaderStatusCompleted) return 0;
                break;
            }
            const CMTime timestamp = CMSampleBufferGetPresentationTimeStamp(next);
            if (!CMTIME_IS_NUMERIC(timestamp)) {
                CFRelease(next);
                return 0;
            }
            if (state->sample) CFRelease(state->sample);
            state->sample = next;
            state->sample_time = timestamp;
        }
        return state->sample && state->copy_frame(static_cast<uint8_t *>(pixels));
    }
}

void live_photo_close(LivePhotoHandle handle) {
    @autoreleasepool { delete static_cast<LivePhotoReader *>(handle); }
}
