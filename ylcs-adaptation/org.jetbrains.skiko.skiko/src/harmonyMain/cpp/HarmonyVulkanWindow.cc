#define VK_NO_PROTOTYPES
#define VK_USE_PLATFORM_OHOS
#include <vulkan/vulkan.h>
#include <dlfcn.h>

#include "types.h"

extern "C" KNativePointer RachelVulkanWindow_Create(KNativePointer names, KInt count,
    KNativePointer factory, KNativePointer userData, KInt priority, KInt buffers, KLong cacheLimit, KBoolean transparent);

namespace {
    void* createSurface(void* window, void* rawInstance) {
        static void* loader = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
        if (!loader) return nullptr;
        static auto getProc = reinterpret_cast<PFN_vkGetInstanceProcAddr>(dlsym(loader, "vkGetInstanceProcAddr"));
        if (!getProc) return nullptr;
        auto instance = static_cast<VkInstance>(rawInstance);
        auto create = reinterpret_cast<PFN_vkCreateSurfaceOHOS>(getProc(instance, "vkCreateSurfaceOHOS"));
        if (!create) return nullptr;
        VkSurfaceCreateInfoOHOS config = {VK_STRUCTURE_TYPE_SURFACE_CREATE_INFO_OHOS};
        config.window = static_cast<OHNativeWindow*>(window);
        VkSurfaceKHR surface = VK_NULL_HANDLE;
        if (create(instance, &config, nullptr, &surface) != VK_SUCCESS) return nullptr;
        return reinterpret_cast<void*>(surface);
    }
}

extern "C" KNativePointer RachelOhosVulkanWindow_Create(KNativePointer window, KBoolean transparent) {
    const char* extensions[] = {VK_KHR_SURFACE_EXTENSION_NAME, VK_OHOS_SURFACE_EXTENSION_NAME};
    return RachelVulkanWindow_Create(extensions, 2, reinterpret_cast<KNativePointer>(&createSurface), window, 0, 0, -1, transparent);
}
