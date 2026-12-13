#include "rachel_harmony_sdk_bridge.h"

#include <dlfcn.h>
#include <stdarg.h>
#include <native_buffer/graphic_error_code.h>
#include <native_buffer/native_buffer.h>
#include <hilog/log.h>
#include <hitrace/trace.h>
#include <arkui/drawable_descriptor.h>
#include <rawfile/raw_file.h>
#include <resourcemanager/ohresmgr.h>

int32_t rachel_harmony_set_dma_buffer_name(void *buffer, const char *name) {
    // SDK 26.0.1 added this entry point. Public SDKs can omit the declaration.
    using SetName = int32_t (*)(OH_NativeBuffer *, const char *);
    static const auto setName = reinterpret_cast<SetName>(dlsym(RTLD_DEFAULT, "OH_NativeBuffer_SetDmaBufferName"));
    if (setName == nullptr) return NATIVE_ERROR_UNSUPPORTED;
    return setName(static_cast<OH_NativeBuffer *>(buffer), name);
}

static int vprint(LogLevel level, unsigned int domain, const char *tag, const char *format, ...) {
    va_list args;
    va_start(args, format);
    const int result = OH_LOG_VPrint(LOG_APP, level, domain, tag, format, args);
    va_end(args);
    return result;
}

void rachel_harmony_hitrace_begin_chain(const char *name, int flags, void *id) {
    *static_cast<HiTraceId *>(id) = OH_HiTrace_BeginChain(name, flags);
}

void rachel_harmony_hitrace_get_id(void *id) {
    *static_cast<HiTraceId *>(id) = OH_HiTrace_GetId();
}

void rachel_harmony_hitrace_create_span(void *id) {
    *static_cast<HiTraceId *>(id) = OH_HiTrace_CreateSpan();
}

void rachel_harmony_delete_metadata(uint8_t *metadata) {
    delete[] metadata;
}

int rachel_harmony_hilog_vprint(unsigned int level, unsigned int domain, const char *tag, const char *format,
    const char *message) {
    return vprint(static_cast<LogLevel>(level), domain, tag, format, message);
}

uint32_t rachel_harmony_get_media(const NativeResourceManager *manager, uint32_t id, uint8_t **value, uint64_t *length, uint32_t density) {
    return OH_ResourceManager_GetMedia(manager, id, value, length, density);
}

uint32_t rachel_harmony_get_media_by_name(const NativeResourceManager *manager, const char *name, uint8_t **value, uint64_t *length, uint32_t density) {
    return OH_ResourceManager_GetMediaByName(manager, name, value, length, density);
}

uint32_t rachel_harmony_get_media_base64(const NativeResourceManager *manager, uint32_t id, char **value, uint64_t *length, uint32_t density) {
    return OH_ResourceManager_GetMediaBase64(manager, id, value, length, density);
}

uint32_t rachel_harmony_get_media_base64_by_name(const NativeResourceManager *manager, const char *name, char **value, uint64_t *length, uint32_t density) {
    return OH_ResourceManager_GetMediaBase64ByName(manager, name, value, length, density);
}

uint32_t rachel_harmony_get_drawable_descriptor(const NativeResourceManager *manager, uint32_t id, ArkUI_DrawableDescriptor **value, uint32_t density, uint32_t type) {
    return OH_ResourceManager_GetDrawableDescriptor(manager, id, value, density, type);
}

uint32_t rachel_harmony_get_drawable_descriptor_by_name(const NativeResourceManager *manager, const char *name, ArkUI_DrawableDescriptor **value, uint32_t density, uint32_t type) {
    return OH_ResourceManager_GetDrawableDescriptorByName(manager, name, value, density, type);
}

uint32_t rachel_harmony_get_locales(const NativeResourceManager *manager, char ***value, uint32_t *length, int includeSystem) {
    return OH_ResourceManager_GetLocales(manager, value, length, includeSystem != 0);
}

void rachel_harmony_dispose_drawable_descriptor(ArkUI_DrawableDescriptor *descriptor) {
    OH_ArkUI_DrawableDescriptor_Dispose(descriptor);
}

int rachel_harmony_get_raw_file_descriptor(const RawFile *file, RachelRawFileDescriptor *result) {
    RawFileDescriptor descriptor{};
    if (!OH_ResourceManager_GetRawFileDescriptor(file, descriptor)) return 0;
    *result = {descriptor.fd, descriptor.start, descriptor.length};
    return 1;
}

int rachel_harmony_release_raw_file_descriptor(const RachelRawFileDescriptor *descriptor) {
    const RawFileDescriptor native{descriptor->fd, descriptor->start, descriptor->length};
    return OH_ResourceManager_ReleaseRawFileDescriptor(native);
}
