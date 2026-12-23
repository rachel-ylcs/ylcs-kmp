package love.yinlin.foundation

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.dlfcn.RTLD_NOW
import platform.harmony.dlfcn.dlopen

@OptIn(ExperimentalForeignApi::class)
actual object LibLoader {
    actual fun env(name: String) {
        dlopen(name, RTLD_NOW)
    }

    actual fun resource(name: String) {
        env(name)
    }
}
