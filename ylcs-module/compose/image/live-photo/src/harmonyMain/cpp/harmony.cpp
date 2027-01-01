#include "live_photo_pixels.h"

#include <fcntl.h>
#include <multimedia/image_framework/image/pixelmap_native.h>
#include <multimedia/player_framework/avimage_generator.h>
#include <multimedia/player_framework/avmetadata_extractor.h>
#include <multimedia/player_framework/avmetadata_extractor_base.h>
#include <multimedia/player_framework/native_avformat.h>
#include <sys/stat.h>
#include <unistd.h>

#include <memory>
#include <new>
#include <utility>

namespace {
struct FileDescriptor {
    int fd = -1;
    ~FileDescriptor() { if (fd >= 0) ::close(fd); }
};

struct PixelmapRelease {
    void operator()(OH_PixelmapNative *frame) const { OH_PixelmapNative_Release(frame); }
};

using Pixelmap = std::unique_ptr<OH_PixelmapNative, PixelmapRelease>;

bool image_info(OH_PixelmapNative *frame, uint32_t &width, uint32_t &height, int32_t &format) {
    OH_Pixelmap_ImageInfo *info = nullptr;
    if (OH_PixelmapImageInfo_Create(&info) != IMAGE_SUCCESS) return false;
    const bool ok = OH_PixelmapNative_GetImageInfo(frame, info) == IMAGE_SUCCESS &&
        OH_PixelmapImageInfo_GetWidth(info, &width) == IMAGE_SUCCESS &&
        OH_PixelmapImageInfo_GetHeight(info, &height) == IMAGE_SUCCESS &&
        OH_PixelmapImageInfo_GetPixelFormat(info, &format) == IMAGE_SUCCESS;
    OH_PixelmapImageInfo_Release(info);
    return ok;
}

int64_t duration_ms(const char *path, off_t file_size) {
    FileDescriptor file{::open(path, O_RDONLY | O_CLOEXEC)};
    if (file.fd < 0) return 0;
    const auto extractor = std::unique_ptr<OH_AVMetadataExtractor, decltype(&OH_AVMetadataExtractor_Release)>(
        OH_AVMetadataExtractor_Create(), OH_AVMetadataExtractor_Release);
    const auto format = std::unique_ptr<OH_AVFormat, decltype(&OH_AVFormat_Destroy)>(
        OH_AVFormat_Create(), OH_AVFormat_Destroy);
    int64_t duration = 0;
    if (!extractor || !format ||
        OH_AVMetadataExtractor_SetFDSource(extractor.get(), file.fd, 0, file_size) != AV_ERR_OK ||
        OH_AVMetadataExtractor_FetchMetadata(extractor.get(), format.get()) != AV_ERR_OK ||
        !OH_AVFormat_GetLongValue(format.get(), OH_AVMETADATA_EXTRACTOR_DURATION, &duration)) return 0;
    return duration;
}
}

struct LivePhotoReader {
    FileDescriptor file;
    OH_AVImageGenerator *generator = nullptr;
    Pixelmap first_frame;
    int32_t width = 0;
    int32_t height = 0;

    ~LivePhotoReader() {
        first_frame.reset();
        if (generator) OH_AVImageGenerator_Release(generator);
    }

    Pixelmap frame_at(int64_t time_ms) const {
        OH_PixelmapNative *frame = nullptr;
        const auto status = OH_AVImageGenerator_FetchFrameByTime(generator, time_ms * 1000,
            OH_AVIMAGE_GENERATOR_QUERY_CLOSEST, &frame);
        Pixelmap result(frame);
        if (status != AV_ERR_OK) return nullptr;
        return result;
    }
};

LivePhotoHandle live_photo_open(const char *path, LivePhotoInfo *info) {
    if (!path || !info) return nullptr;
    auto result = std::unique_ptr<LivePhotoReader>(new(std::nothrow) LivePhotoReader());
    if (!result) return nullptr;
    result->file.fd = ::open(path, O_RDONLY | O_CLOEXEC);
    struct stat file_stat{};
    if (result->file.fd < 0 || fstat(result->file.fd, &file_stat) != 0 || file_stat.st_size <= 0) return nullptr;
    const int64_t duration = duration_ms(path, file_stat.st_size);
    if (duration <= 0) return nullptr;
    result->generator = OH_AVImageGenerator_Create();
    if (!result->generator ||
        OH_AVImageGenerator_SetFDSource(result->generator, result->file.fd, 0, file_stat.st_size) != AV_ERR_OK) return nullptr;
    result->first_frame = result->frame_at(0);
    uint32_t width = 0, height = 0;
    int32_t format = 0;
    if (!result->first_frame || !image_info(result->first_frame.get(), width, height, format) ||
        !live_photo_pixel_bytes(static_cast<int32_t>(width), static_cast<int32_t>(height))) return nullptr;
    result->width = static_cast<int32_t>(width);
    result->height = static_cast<int32_t>(height);
    *info = {result->width, result->height, duration};
    return result.release();
}

int live_photo_read(LivePhotoHandle handle, int64_t time_ms, void *pixels, size_t capacity) {
    auto *state = static_cast<LivePhotoReader *>(handle);
    if (!state || !pixels || time_ms < 0 || time_ms > INT64_MAX / 1000) return 0;
    const size_t bytes = live_photo_pixel_bytes(state->width, state->height);
    if (capacity < bytes) return 0;
    Pixelmap frame = time_ms == 0 && state->first_frame ? std::move(state->first_frame) : state->frame_at(time_ms);
    if (!frame) return 0;
    state->first_frame.reset();
    uint32_t width = 0, height = 0;
    int32_t format = 0;
    if (!image_info(frame.get(), width, height, format) ||
        width != static_cast<uint32_t>(state->width) || height != static_cast<uint32_t>(state->height)) return 0;
    if (format != PIXEL_FORMAT_BGRA_8888 && format != PIXEL_FORMAT_RGBA_8888 &&
        format != PIXEL_FORMAT_RGB_888 && format != PIXEL_FORMAT_RGB_565) return 0;
    auto *output = static_cast<uint8_t *>(pixels);
    size_t buffer_size = bytes;
    if (OH_PixelmapNative_ReadPixels(frame.get(), output, &buffer_size) != IMAGE_SUCCESS) return 0;
    const size_t count = bytes / 4;
    if (format == PIXEL_FORMAT_RGB_888 && buffer_size == count * 3) {
        for (size_t i = count; i-- > 0;) {
            const uint8_t red = output[3 * i];
            const uint8_t green = output[3 * i + 1];
            const uint8_t blue = output[3 * i + 2];
            output[4 * i] = blue;
            output[4 * i + 1] = green;
            output[4 * i + 2] = red;
            output[4 * i + 3] = 255;
        }
    } else if (format == PIXEL_FORMAT_RGB_565 && buffer_size == count * 2) {
        for (size_t i = count; i-- > 0;) {
            const unsigned value = output[2 * i] | (output[2 * i + 1] << 8);
            output[4 * i] = (value & 31) * 255 / 31;
            output[4 * i + 1] = ((value >> 5) & 63) * 255 / 63;
            output[4 * i + 2] = (value >> 11) * 255 / 31;
            output[4 * i + 3] = 255;
        }
    } else if (format == PIXEL_FORMAT_RGBA_8888 && buffer_size == bytes) {
        for (size_t i = 0; i < bytes; i += 4) {
            std::swap(output[i], output[i + 2]);
            output[i + 3] = 255;
        }
    } else if (format == PIXEL_FORMAT_BGRA_8888 && buffer_size == bytes) {
        for (size_t i = 3; i < bytes; i += 4) output[i] = 255;
    } else return 0;
    return 1;
}

void live_photo_close(LivePhotoHandle handle) {
    delete static_cast<LivePhotoReader *>(handle);
}
