#ifndef RACHEL_HARMONY_SDK_BRIDGE_H
#define RACHEL_HARMONY_SDK_BRIDGE_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

void rachel_harmony_hitrace_begin_chain(const char *name, int flags, void *id);
void rachel_harmony_hitrace_get_id(void *id);
void rachel_harmony_hitrace_create_span(void *id);
void rachel_harmony_delete_metadata(uint8_t *metadata);
int rachel_harmony_hilog_vprint(unsigned int level, unsigned int domain, const char *tag, const char *format,
    const char *message);
int32_t rachel_harmony_set_dma_buffer_name(void *buffer, const char *name);

/* Keep navigable cinterop aliases for the SDK's opaque struct declarations. */
typedef struct AbilityBase_Want HarmonyWantType;
typedef struct AbilityRuntime_StartOptions HarmonyStartOptionsType;
typedef struct ArkUI_AccessibilityProvider HarmonyAccessibilityProviderType;
typedef struct ArkUI_Context HarmonyArkUIContextType;
typedef struct ArkUI_DrawableDescriptor HarmonyDrawableDescriptorType;
typedef struct ArkUI_Node HarmonyArkUINodeType;
typedef struct ArkUI_UIInputEvent HarmonyArkUIInputEventType;
typedef struct Input_TouchEvent HarmonyTouchEventType;
typedef struct InputMethod_CursorInfo HarmonyCursorInfoType;
typedef struct InputMethod_PrivateCommand HarmonyPrivateCommandType;
typedef struct InputMethod_TextAvoidInfo HarmonyTextAvoidInfoType;
typedef struct MediaKeySession HarmonyMediaKeySessionType;
typedef struct MediaKeySystem HarmonyMediaKeySystemType;
typedef struct OH_AVBuffer HarmonyAVBufferType;
typedef struct OH_AVFormat HarmonyAVFormatType;
typedef struct OH_AVMediaSource HarmonyAVMediaSourceType;
typedef struct OH_AVPlaybackStrategy HarmonyAVPlaybackStrategyType;
typedef struct OH_AVPlayerVideoOutput HarmonyAVPlayerVideoOutputType;
typedef struct OH_AVSeiMessageArray HarmonyAVSeiMessageArrayType;
typedef struct OH_NativeXComponent_ExtraMouseEventInfo HarmonyExtraMouseEventInfoType;
typedef struct OH_PixelmapNative HarmonyPixelmapType;
typedef struct OH_UdmfData HarmonyUdmfDataType;
typedef struct OH_UdmfRecord HarmonyUdmfRecordType;
typedef struct OH_UdsPlainText HarmonyUdsPlainTextType;
typedef struct OH_WindowManager_DensityInfo HarmonyDensityInfoType;
typedef struct OH_WindowManager_FrameMetrics HarmonyFrameMetricsType;
typedef struct OHIPCParcel HarmonyIPCParcelType;
typedef struct RawDir HarmonyRawDirType;
typedef struct RawFile HarmonyRawFileType;

typedef struct NativeResourceManager NativeResourceManager;
typedef struct ArkUI_DrawableDescriptor ArkUI_DrawableDescriptor;
typedef struct RawFile RawFile;
typedef struct RachelRawFileDescriptor {
    int fd;
    int64_t start;
    int64_t length;
} RachelRawFileDescriptor;

uint32_t rachel_harmony_get_media(const NativeResourceManager *manager, uint32_t id, uint8_t **value, uint64_t *length, uint32_t density);
uint32_t rachel_harmony_get_media_by_name(const NativeResourceManager *manager, const char *name, uint8_t **value, uint64_t *length, uint32_t density);
uint32_t rachel_harmony_get_media_base64(const NativeResourceManager *manager, uint32_t id, char **value, uint64_t *length, uint32_t density);
uint32_t rachel_harmony_get_media_base64_by_name(const NativeResourceManager *manager, const char *name, char **value, uint64_t *length, uint32_t density);
uint32_t rachel_harmony_get_drawable_descriptor(const NativeResourceManager *manager, uint32_t id, ArkUI_DrawableDescriptor **value, uint32_t density, uint32_t type);
uint32_t rachel_harmony_get_drawable_descriptor_by_name(const NativeResourceManager *manager, const char *name, ArkUI_DrawableDescriptor **value, uint32_t density, uint32_t type);
uint32_t rachel_harmony_get_locales(const NativeResourceManager *manager, char ***value, uint32_t *length, int includeSystem);
void rachel_harmony_dispose_drawable_descriptor(ArkUI_DrawableDescriptor *descriptor);
int rachel_harmony_get_raw_file_descriptor(const RawFile *file, RachelRawFileDescriptor *result);
int rachel_harmony_release_raw_file_descriptor(const RachelRawFileDescriptor *descriptor);

#ifdef __cplusplus
}
#endif

#endif
