package org.jetbrains.skiko

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.harmony.napi.napi_env
import platform.harmony.napi.napi_value
import platform.harmony.resources.COLOR_MODE_DARK
import platform.harmony.resources.COLOR_MODE_LIGHT
import platform.harmony.resources.OH_ResourceManager_GetResourceConfiguration
import platform.harmony.resources.OH_ResourceManager_InitNativeResourceManager
import platform.harmony.resources.OH_ResourceManager_ReleaseConfiguration
import platform.harmony.resources.OH_ResourceManager_ReleaseNativeResourceManager
import platform.harmony.resources.ResourceManager_Configuration
import platform.harmony.resources.SUCCESS

private val systemTheme = MutableStateFlow(SystemTheme.UNKNOWN)

actual val currentSystemTheme: SystemTheme get() = systemTheme.value

@InternalSkikoApi
val harmonySystemTheme: StateFlow<SystemTheme> = systemTheme.asStateFlow()

/** Reads the Ability's effective color mode. Call on the Ability thread while the Node-API value is valid. */
@InternalSkikoApi
fun refreshHarmonySystemTheme(env: napi_env, resources: napi_value): Boolean {
    val manager = OH_ResourceManager_InitNativeResourceManager(env, resources) ?: return false
    val mode = try {
        memScoped {
            val configuration = alloc<ResourceManager_Configuration>()
            if (OH_ResourceManager_GetResourceConfiguration(manager, configuration.ptr) != SUCCESS) return false
            try {
                configuration.colorMode
            }
            finally {
                OH_ResourceManager_ReleaseConfiguration(configuration.ptr)
            }
        }
    }
    finally {
        OH_ResourceManager_ReleaseNativeResourceManager(manager)
    }
    systemTheme.value = when (mode) {
        COLOR_MODE_DARK -> SystemTheme.DARK
        COLOR_MODE_LIGHT -> SystemTheme.LIGHT
        else -> SystemTheme.UNKNOWN
    }
    return true
}
