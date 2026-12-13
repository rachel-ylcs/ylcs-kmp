package love.yinlin.compose

import androidx.compose.ui.unit.IntOffset
import love.yinlin.foundation.PlatformContext
import love.yinlin.platform.harmony.core.HarmonyXComponent
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi
import kotlin.native.concurrent.ThreadLocal

// XComponent invokes native module initialization with its own exports object.
@ThreadLocal
private var installApplicationExports: (HarmonyNapi.(ArkValue) -> Unit)? = null

fun HarmonyNapi.installComposeApplication(
    exports: ArkValue,
    createApplication: (PlatformContext) -> PlatformApplication<*>,
) {
    installApplicationExports?.let { install ->
        install(this, exports)
        return
    }

    val environment = runtime
    var application: PlatformApplication<*>? = null
    val install: HarmonyNapi.(ArkValue) -> Unit = { module ->
        check(runtime.isSameEnvironment(environment)) { "Use the Compose application on its main ArkTS environment" }
        if (has(module, HarmonyXComponent.ExportName)) {
            val instance = checkNotNull(application) { "Attach the UIAbility before registering its XComponent" }
            instance.surface.register(this, module, instance::surfaceFor)
        }
        else runtime.initializeMainDispatcher()

        export(module, "attachAbility", 2) { args ->
            val instance = PlatformApplication.attachApplication(this, args[0], args[1], application, createApplication)
            application = instance
            instance.attachAbility(this, args[0])
            null
        }

        export(module, "detachAbility", 0) {
            application?.detachAbility()
            null
        }

        export(module, "setForeground", 1) { args ->
            val foreground = readBoolean(args[0])
            application?.setForeground(foreground)
            null
        }

        export(module, "setViewport", 3) { args ->
            val id = readInt(args[0])
            require(id >= 0) { "Expected a nonnegative window ID" }
            val offset = IntOffset(readInt(args[1]), readInt(args[2]))
            application?.surface?.setWindowViewport(id, offset)
            null
        }

        export(module, "bindWindowOrientation", 1) { args ->
            application?.bindWindowOrientation(this, nullable(args[0]))
            null
        }

        export(module, "bindWindowHost", 1) { args ->
            application?.bindWindowHost(this, nullable(args[0]))
            null
        }

        export(module, "notifyWindowClosed", 1) { args ->
            val id = readString(args[0])
            application?.closeWindow(id)
            null
        }

        export(module, "dispatchChildBack", 1) { args ->
            val id = readString(args[0])
            boolean(application?.dispatchChildBack(id) == true)
        }

        export(module, "dispatchBack", 0) {
            boolean(application?.surface?.dispatchBack() == true)
        }

        export(module, "notifyMemoryPressure", 0) {
            application?.surface?.notifyMemoryPressure()
            null
        }
    }

    install(this, exports)
    runtime.onClose { installApplicationExports = null }
    installApplicationExports = install
}
