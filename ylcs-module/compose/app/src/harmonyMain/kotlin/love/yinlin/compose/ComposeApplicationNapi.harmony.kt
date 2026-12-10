package love.yinlin.compose

import androidx.compose.ui.unit.IntOffset
import love.yinlin.platform.harmony.napi.ArkValue
import love.yinlin.platform.harmony.napi.HarmonyNapi

fun ComposeApplicationHost.install(scope: HarmonyNapi, exports: ArkValue) = with(scope) {
    surface.register(this, exports, this@install::surfaceFor)

    export(exports, "attachAbility", 2) { args ->
        attachAbility(this, args[0], args[1])
        null
    }

    export(exports, "detachAbility", 0) {
        detachAbility()
        null
    }

    export(exports, "setForeground", 1) { args ->
        setForeground(readBoolean(args[0]))
        null
    }

    export(exports, "setViewport", 3) { args ->
        val id = readInt(args[0])
        require(id >= 0) { "Expected a nonnegative window ID" }
        surface.setWindowViewport(id, IntOffset(readInt(args[1]), readInt(args[2])))
        null
    }

    export(exports, "bindWindowOrientation", 1) { args ->
        bindWindowOrientation(this, nullable(args[0]))
        null
    }

    export(exports, "bindWindowHost", 1) { args ->
        bindWindowHost(this, nullable(args[0]))
        null
    }

    export(exports, "notifyWindowClosed", 1) { args ->
        closeWindow(readString(args[0]))
        null
    }

    export(exports, "dispatchChildBack", 1) { args ->
        boolean(dispatchChildBack(readString(args[0])))
    }

    export(exports, "dispatchBack", 0) {
        boolean(surface.dispatchBack())
    }

    export(exports, "notifyMemoryPressure", 0) {
        surface.notifyMemoryPressure()
        null
    }
}
