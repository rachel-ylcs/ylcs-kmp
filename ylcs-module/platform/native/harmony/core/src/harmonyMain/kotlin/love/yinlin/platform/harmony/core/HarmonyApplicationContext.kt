@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import love.yinlin.platform.harmony.interop.HarmonyWantType
import love.yinlin.platform.harmony.interop.HarmonyStartOptionsType
import kotlinx.cinterop.*
import platform.harmony.ability.*

object HarmonyApplicationContext {
    enum class AreaMode { El1, El2, El3, El4, El5 }

    data class StartResult(val code: AbilityRuntime_ErrorCode, val pid: Int)

    fun bundleName(): String? = HarmonyDirectories.readContextText("bundle name", ::OH_AbilityRuntime_ApplicationContextGetBundleName)

    fun versionCode(): Long? = memScoped {
        val code = alloc<LongVar>()
        if (OH_AbilityRuntime_ApplicationContextGetVersionCode(code.ptr) != ABILITY_RUNTIME_ERROR_CODE_NO_ERROR) null else code.value
    }

    fun areaMode(): AreaMode? = memScoped {
        val mode = alloc<AbilityRuntime_AreaModeVar>()
        if (OH_AbilityRuntime_ApplicationContextGetAreaMode(mode.ptr) != ABILITY_RUNTIME_ERROR_CODE_NO_ERROR) return@memScoped null
        AreaMode.entries.getOrNull(mode.value.toInt())
    }

    fun latestParameter(): String? = HarmonyDirectories.readContextText("latest parameter", ::OH_AbilityRuntime_ApplicationContextGetLatestParameter)

    fun launchParameter(): String? = HarmonyDirectories.readContextText("launch parameter", ::OH_AbilityRuntime_ApplicationContextGetLaunchParameter)

    fun notifyPageChanged(pageName: String, windowId: Int): AbilityRuntime_ErrorCode = OH_AbilityRuntime_ApplicationContextNotifyPageChanged(pageName, pageName.encodeToByteArray().size, windowId)

    fun startSelfUIAbility(want: CPointer<HarmonyWantType>): AbilityRuntime_ErrorCode = OH_AbilityRuntime_StartSelfUIAbility(want)

    fun startSelfUIAbilityWithStartOptions(want: CPointer<HarmonyWantType>, options: CPointer<HarmonyStartOptionsType>): AbilityRuntime_ErrorCode =
        OH_AbilityRuntime_StartSelfUIAbilityWithStartOptions(want, options)

    fun startSelfUIAbilityWithPidResult(want: CPointer<HarmonyWantType>, options: CPointer<HarmonyStartOptionsType>): StartResult = memScoped {
        val pid = alloc<IntVar> { value = 0 }
        val code = OH_AbilityRuntime_StartSelfUIAbilityWithPidResult(want, options, pid.ptr)
        StartResult(code, pid.value)
    }
}
