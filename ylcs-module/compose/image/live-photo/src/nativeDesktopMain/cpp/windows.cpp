#include "live_photo_pixels.h"

#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfreadwrite.h>

#include <cstring>
#include <memory>
#include <new>
#include <string>

namespace {
class Apartment {
    HRESULT status = CoInitializeEx(nullptr, COINIT_MULTITHREADED);
public:
    ~Apartment() { if (SUCCEEDED(status)) CoUninitialize(); }
    bool ready() const { return SUCCEEDED(status) || status == RPC_E_CHANGED_MODE; }
};

template<class T> struct Release {
    void operator()(T *value) const { value->Release(); }
};

template<class T> using ComPtr = std::unique_ptr<T, Release<T>>;

// The Media Foundation rotation attribute is absent from some MinGW SDK headers.
constexpr GUID video_rotation = {0xc380465d, 0x2271, 0x428c, {0x9b, 0x83, 0xec, 0xea, 0x3b, 0x4a, 0x85, 0xc1}};
constexpr DWORD video_stream = MF_SOURCE_READER_FIRST_VIDEO_STREAM;
constexpr GUID presentation_time_format{};

auto source_reader_factory() {
    // Kotlin/Native's MinGW SDK lacks the mfreadwrite import library.
    const static auto factory = [] {
        const auto module = LoadLibraryExW(L"mfreadwrite.dll", nullptr, LOAD_LIBRARY_SEARCH_SYSTEM32);
        return module ? reinterpret_cast<decltype(&MFCreateSourceReaderFromURL)>(
            GetProcAddress(module, "MFCreateSourceReaderFromURL")) : nullptr;
    }();
    return factory;
}
}

struct LivePhotoReader {
    bool started = false;
    ComPtr<IMFSourceReader> reader;
    ComPtr<IMFSample> sample;
    int64_t sample_time = -1;
    int64_t last_request = -1;
    int32_t width = 0;
    int32_t height = 0;
    int32_t rotation = 0;
    LONG stride = 0;

    ~LivePhotoReader() {
        sample.reset();
        reader.reset();
        if (started) MFShutdown();
    }

    bool load_type() {
        IMFMediaType *raw = nullptr;
        if (FAILED(reader->GetCurrentMediaType(video_stream, &raw))) return false;
        const ComPtr<IMFMediaType> type(raw);
        UINT32 w = 0, h = 0, pitch = 0;
        if (FAILED(MFGetAttributeSize(type.get(), MF_MT_FRAME_SIZE, &w, &h)) ||
            !live_photo_pixel_bytes(static_cast<int32_t>(w), static_cast<int32_t>(h))) return false;
        width = static_cast<int32_t>(w);
        height = static_cast<int32_t>(h);
        stride = SUCCEEDED(type->GetUINT32(MF_MT_DEFAULT_STRIDE, &pitch)) ?
            static_cast<LONG>(pitch) : -static_cast<LONG>(width * 4);
        return true;
    }

    bool copy_pixels(const BYTE *top, LONG pitch, uint8_t *output) const {
        const auto row_bytes = static_cast<size_t>(width) * 4;
        if (!top || (pitch >= 0 ? static_cast<int64_t>(pitch) : -static_cast<int64_t>(pitch)) <
            static_cast<int64_t>(row_bytes)) return false;
        if (rotation == 0) {
            for (int y = 0; y < height; ++y) {
                auto *row = output + y * row_bytes;
                std::memcpy(row, top + static_cast<ptrdiff_t>(y) * pitch, row_bytes);
                for (size_t alpha = 3; alpha < row_bytes; alpha += 4) row[alpha] = 255;
            }
            return true;
        }
        const int output_width = rotation == 180 ? width : height;
        for (int y = 0; y < height; ++y) {
            const auto row = top + static_cast<ptrdiff_t>(y) * pitch;
            for (int x = 0; x < width; ++x) {
                const int dx = rotation == 90 ? y : rotation == 180 ? width - 1 - x : height - 1 - y;
                const int dy = rotation == 90 ? width - 1 - x : rotation == 180 ? height - 1 - y : x;
                auto *pixel = output + (static_cast<size_t>(dy) * output_width + dx) * 4;
                std::memcpy(pixel, row + x * 4, 4);
                pixel[3] = 255;
            }
        }
        return true;
    }

    bool copy_frame(uint8_t *output) const {
        IMFMediaBuffer *raw = nullptr;
        if (FAILED(sample->GetBufferByIndex(0, &raw))) return false;
        ComPtr<IMFMediaBuffer> buffer(raw);
        IMF2DBuffer *plane = nullptr;
        if (SUCCEEDED(buffer->QueryInterface(IID_IMF2DBuffer, reinterpret_cast<void **>(&plane)))) {
            const ComPtr<IMF2DBuffer> two_dimensional(plane);
            BYTE *top = nullptr;
            LONG pitch = 0;
            if (FAILED(plane->Lock2D(&top, &pitch))) return false;
            const bool copied = copy_pixels(top, pitch, output);
            plane->Unlock2D();
            return copied;
        }
        if (FAILED(sample->ConvertToContiguousBuffer(&raw))) return false;
        buffer.reset(raw);
        BYTE *start = nullptr;
        DWORD length = 0;
        if (FAILED(buffer->Lock(&start, nullptr, &length))) return false;
        const int64_t abs_pitch = stride >= 0 ? stride : -static_cast<int64_t>(stride);
        const int64_t last_row = abs_pitch * (height - 1);
        const bool copied = last_row + width * 4 <= length &&
            copy_pixels(stride < 0 ? start + last_row : start, stride, output);
        buffer->Unlock();
        return copied;
    }
};

LivePhotoHandle live_photo_open(const char *path, LivePhotoInfo *info) try {
    Apartment apartment;
    if (!apartment.ready() || !path || !info) return nullptr;
    const int length = MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, path, -1, nullptr, 0);
    if (length <= 1) return nullptr;
    std::wstring wide(length, L'\0');
    if (!MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, path, -1, wide.data(), length)) return nullptr;

    auto result = std::make_unique<LivePhotoReader>();
    if (FAILED(MFStartup(MF_VERSION, MFSTARTUP_LITE))) return nullptr;
    result->started = true;
    IMFAttributes *raw_attributes = nullptr;
    if (FAILED(MFCreateAttributes(&raw_attributes, 1))) return nullptr;
    const ComPtr<IMFAttributes> attributes(raw_attributes);
    if (FAILED(attributes->SetUINT32(MF_SOURCE_READER_ENABLE_VIDEO_PROCESSING, TRUE))) return nullptr;
    IMFSourceReader *raw_reader = nullptr;
    const auto create_reader = source_reader_factory();
    if (!create_reader || FAILED(create_reader(wide.c_str(), attributes.get(), &raw_reader))) return nullptr;
    result->reader.reset(raw_reader);
    if (FAILED(raw_reader->SetStreamSelection(MF_SOURCE_READER_ALL_STREAMS, FALSE)) ||
        FAILED(raw_reader->SetStreamSelection(video_stream, TRUE))) return nullptr;

    IMFMediaType *raw_type = nullptr;
    if (FAILED(raw_reader->GetNativeMediaType(video_stream, 0, &raw_type))) return nullptr;
    {
        const ComPtr<IMFMediaType> input(raw_type);
        UINT32 rotation = 0;
        if (SUCCEEDED(input->GetUINT32(video_rotation, &rotation)) &&
            (rotation == 90 || rotation == 180 || rotation == 270)) result->rotation = rotation;
    }
    if (FAILED(MFCreateMediaType(&raw_type))) return nullptr;
    const ComPtr<IMFMediaType> output(raw_type);
    if (FAILED(output->SetGUID(MF_MT_MAJOR_TYPE, MFMediaType_Video)) ||
        FAILED(output->SetGUID(MF_MT_SUBTYPE, MFVideoFormat_RGB32)) ||
        FAILED(raw_reader->SetCurrentMediaType(video_stream, nullptr, output.get())) ||
        !result->load_type()) return nullptr;

    PROPVARIANT duration{};
    const HRESULT hr = raw_reader->GetPresentationAttribute(MF_SOURCE_READER_MEDIASOURCE, MF_PD_DURATION, &duration);
    const int64_t millis = SUCCEEDED(hr) && duration.vt == VT_UI8 ?
        static_cast<int64_t>(duration.uhVal.QuadPart / 10000) : 0;
    PropVariantClear(&duration);
    if (millis <= 0) return nullptr;
    const bool swapped = result->rotation == 90 || result->rotation == 270;
    *info = {swapped ? result->height : result->width, swapped ? result->width : result->height, millis};
    return result.release();
} catch (...) {
    return nullptr;
}

int live_photo_read(LivePhotoHandle handle, int64_t time_ms, void *pixels, size_t capacity) {
    auto *state = static_cast<LivePhotoReader *>(handle);
    Apartment apartment;
    if (!apartment.ready() || !state || !pixels || time_ms < 0 || time_ms > INT64_MAX / 10000 ||
        capacity < live_photo_pixel_bytes(state->width, state->height)) return 0;
    const int64_t target = time_ms * 10000;
    if (state->last_request > target || (time_ms > 500 && target - state->sample_time > 5000000)) {
        PROPVARIANT position{};
        position.vt = VT_I8;
        position.hVal.QuadPart = target;
        if (FAILED(state->reader->SetCurrentPosition(presentation_time_format, position))) return 0;
        state->sample.reset();
        state->sample_time = -1;
    }
    state->last_request = target;
    for (int reads = 0; state->sample_time < target && reads < 512; ++reads) {
        DWORD flags = 0;
        LONGLONG timestamp = 0;
        IMFSample *raw = nullptr;
        const HRESULT hr = state->reader->ReadSample(video_stream, 0, nullptr, &flags, &timestamp, &raw);
        ComPtr<IMFSample> sample(raw);
        if (FAILED(hr) || (flags & MF_SOURCE_READERF_ERROR)) return 0;
        if (flags & MF_SOURCE_READERF_CURRENTMEDIATYPECHANGED) {
            const auto w = state->width;
            const auto h = state->height;
            if (!state->load_type() || state->width != w || state->height != h) return 0;
        }
        if (sample) {
            state->sample = std::move(sample);
            state->sample_time = timestamp;
        }
        if (flags & MF_SOURCE_READERF_ENDOFSTREAM) break;
    }
    return state->sample && state->copy_frame(static_cast<uint8_t *>(pixels));
}

void live_photo_close(LivePhotoHandle handle) {
    Apartment apartment;
    delete static_cast<LivePhotoReader *>(handle);
}
