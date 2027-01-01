#include "live_photo_pixels.h"

#include <dlfcn.h>
#include <gst/app/gstappsink.h>
#include <gst/video/video.h>

#include <cstring>
#include <memory>
#include <new>

namespace {
// Bind to the distribution's runtime and its installed video codecs.
#define LIVE_PHOTO_GST_FUNCTIONS(F) \
    F(gst_init_check) F(gst_element_factory_make) F(gst_object_ref_sink) F(gst_object_unref) \
    F(gst_element_set_state) F(gst_element_query_duration) F(gst_element_seek_simple) \
    F(gst_filename_to_uri) F(gst_caps_from_string) F(gst_mini_object_unref) \
    F(gst_app_sink_try_pull_preroll) F(gst_app_sink_try_pull_sample) F(gst_app_sink_is_eos) \
    F(gst_sample_get_caps) F(gst_sample_get_buffer) F(gst_video_info_from_caps) \
    F(gst_video_frame_map) F(gst_video_frame_unmap) F(g_object_set) F(g_free)
struct GStreamer {
    void *core = dlopen("libgstreamer-1.0.so.0", RTLD_NOW | RTLD_LOCAL);
    void *app = dlopen("libgstapp-1.0.so.0", RTLD_NOW | RTLD_LOCAL);
    void *video = dlopen("libgstvideo-1.0.so.0", RTLD_NOW | RTLD_LOCAL);
    bool ready = false;
#define DECLARE(name) decltype(&::name) name = nullptr;
    LIVE_PHOTO_GST_FUNCTIONS(DECLARE)
#undef DECLARE

    GStreamer() {
        if (!core || !app || !video) return;
#define LOAD(name) name = reinterpret_cast<decltype(name)>(load(#name)); if (!name) return;
        LIVE_PHOTO_GST_FUNCTIONS(LOAD)
#undef LOAD
        ready = gst_init_check(nullptr, nullptr, nullptr);
    }

    void *load(const char *name) const {
        if (auto *symbol = dlsym(core, name)) return symbol;
        if (auto *symbol = dlsym(app, name)) return symbol;
        return dlsym(video, name);
    }
};
#undef LIVE_PHOTO_GST_FUNCTIONS

GStreamer &gst() {
    // Keep the codec libraries loaded for the life of the process.
    static GStreamer api;
    return api;
}

constexpr GstClockTime frame_timeout = 2 * GST_SECOND;
}

struct LivePhotoReader {
    GstElement *pipeline = nullptr;
    GstAppSink *sink = nullptr;
    GstSample *sample = nullptr;
    GstVideoInfo info{};
    GstClockTime sample_time = GST_CLOCK_TIME_NONE;
    GstClockTime last_request = GST_CLOCK_TIME_NONE;
    bool playing = false;

    ~LivePhotoReader() {
        auto &api = gst();
        if (pipeline) api.gst_element_set_state(pipeline, GST_STATE_NULL);
        if (sample) api.gst_mini_object_unref(GST_MINI_OBJECT_CAST(sample));
        if (sink) api.gst_object_unref(sink);
        if (pipeline) api.gst_object_unref(pipeline);
    }

    bool update(GstSample *next) {
        GstVideoInfo next_info{};
        auto &api = gst();
        const auto *buffer = api.gst_sample_get_buffer(next);
        if (!buffer || !api.gst_video_info_from_caps(&next_info, api.gst_sample_get_caps(next)) ||
            GST_VIDEO_INFO_FORMAT(&next_info) != GST_VIDEO_FORMAT_BGRA ||
            !live_photo_pixel_bytes(next_info.width, next_info.height) ||
            (sample && (next_info.width != info.width || next_info.height != info.height))) {
            api.gst_mini_object_unref(GST_MINI_OBJECT_CAST(next));
            return false;
        }
        if (sample) api.gst_mini_object_unref(GST_MINI_OBJECT_CAST(sample));
        sample = next;
        sample_time = GST_BUFFER_PTS(buffer);
        info = next_info;
        return true;
    }

    bool copy_frame(uint8_t *output) {
        GstVideoFrame frame{};
        auto &api = gst();
        if (!api.gst_video_frame_map(&frame, &info, api.gst_sample_get_buffer(sample), GST_MAP_READ)) return false;
        const auto row_bytes = static_cast<size_t>(info.width) * 4;
        const auto pitch = GST_VIDEO_FRAME_PLANE_STRIDE(&frame, 0);
        const auto *top = static_cast<const uint8_t *>(GST_VIDEO_FRAME_PLANE_DATA(&frame, 0));
        const bool valid = top && pitch >= static_cast<gint>(row_bytes);
        if (valid) {
            for (int y = 0; y < info.height; ++y) {
                std::memcpy(output + y * row_bytes, top + static_cast<ptrdiff_t>(y) * pitch, row_bytes);
            }
        }
        api.gst_video_frame_unmap(&frame);
        return valid;
    }
};

LivePhotoHandle live_photo_open(const char *path, LivePhotoInfo *info) {
    auto &api = gst();
    if (!api.ready || !path || !info) return nullptr;
    auto result = std::unique_ptr<LivePhotoReader>(new(std::nothrow) LivePhotoReader());
    if (!result) return nullptr;
    result->pipeline = api.gst_element_factory_make("playbin", nullptr);
    if (!result->pipeline) return nullptr;
    auto *sink = api.gst_element_factory_make("appsink", nullptr);
    if (!sink) return nullptr;
    result->sink = GST_APP_SINK_CAST(api.gst_object_ref_sink(sink));

    auto *uri = api.gst_filename_to_uri(path, nullptr);
    auto *caps = api.gst_caps_from_string("video/x-raw,format=BGRA");
    if (uri && caps) {
        api.g_object_set(sink, "caps", caps, "sync", FALSE, "max-buffers", 2u,
            "enable-last-sample", FALSE, "wait-on-eos", FALSE, nullptr);
        // Enable the video stream only.
        api.g_object_set(result->pipeline, "uri", uri, "video-sink", sink, "flags", 1u, nullptr);
        if (auto *flip = api.gst_element_factory_make("videoflip", nullptr)) {
            api.gst_object_ref_sink(flip);
            api.g_object_set(flip, "video-direction", GST_VIDEO_ORIENTATION_AUTO, nullptr);
            api.g_object_set(result->pipeline, "video-filter", flip, nullptr);
            api.gst_object_unref(flip);
        }
    }
    if (uri) api.g_free(uri);
    if (caps) api.gst_mini_object_unref(GST_MINI_OBJECT_CAST(caps));
    if (!uri || !caps || api.gst_element_set_state(result->pipeline, GST_STATE_PAUSED) == GST_STATE_CHANGE_FAILURE) return nullptr;
    auto *first = api.gst_app_sink_try_pull_preroll(result->sink, frame_timeout);
    if (!first || !result->update(first)) return nullptr;
    gint64 duration = 0;
    if (!api.gst_element_query_duration(result->pipeline, GST_FORMAT_TIME, &duration) || duration < GST_MSECOND) return nullptr;
    *info = {result->info.width, result->info.height, duration / GST_MSECOND};
    return result.release();
}

int live_photo_read(LivePhotoHandle handle, int64_t time_ms, void *pixels, size_t capacity) {
    auto *state = static_cast<LivePhotoReader *>(handle);
    if (!state || !pixels || time_ms < 0 || time_ms > INT64_MAX / GST_MSECOND ||
        capacity < live_photo_pixel_bytes(state->info.width, state->info.height)) return 0;
    auto &api = gst();
    const auto target = static_cast<GstClockTime>(time_ms) * GST_MSECOND;
    if ((GST_CLOCK_TIME_IS_VALID(state->last_request) && state->last_request > target) ||
        (GST_CLOCK_TIME_IS_VALID(state->sample_time) && target > state->sample_time + 500 * GST_MSECOND)) {
        if (api.gst_element_set_state(state->pipeline, GST_STATE_PAUSED) == GST_STATE_CHANGE_FAILURE ||
            !api.gst_element_seek_simple(state->pipeline, GST_FORMAT_TIME,
                static_cast<GstSeekFlags>(GST_SEEK_FLAG_FLUSH | GST_SEEK_FLAG_ACCURATE), target)) return 0;
        state->playing = false;
        auto *first = api.gst_app_sink_try_pull_preroll(state->sink, frame_timeout);
        if (!first || !state->update(first)) return 0;
    }
    state->last_request = target;
    while (GST_CLOCK_TIME_IS_VALID(state->sample_time) && state->sample_time < target) {
        if (!state->playing) {
            if (api.gst_element_set_state(state->pipeline, GST_STATE_PLAYING) == GST_STATE_CHANGE_FAILURE) return 0;
            state->playing = true;
        }
        auto *next = api.gst_app_sink_try_pull_sample(state->sink, frame_timeout);
        if (!next) {
            if (!api.gst_app_sink_is_eos(state->sink)) return 0;
            break;
        }
        if (!state->update(next)) return 0;
    }
    return state->copy_frame(static_cast<uint8_t *>(pixels));
}

void live_photo_close(LivePhotoHandle handle) {
    delete static_cast<LivePhotoReader *>(handle);
}
