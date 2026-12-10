package love.yinlin.platform.harmony.napi

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.SupervisorJob
import platform.harmony.napi.napi_env
import kotlin.native.concurrent.ThreadLocal

@OptIn(ExperimentalForeignApi::class)
@ThreadLocal
private val environments = mutableMapOf<napi_env, ArkEnvironmentLifetime>()

@OptIn(ExperimentalForeignApi::class)
internal class ArkEnvironmentLifetime {
    companion object {
        fun from(raw: RawHarmonyNapi): ArkEnvironmentLifetime = environments.getOrPut(raw.env) {
            val lifetime = ArkEnvironmentLifetime()
            installCleanup(raw) {
                lifetime.open = false
                environments.remove(raw.env)
                lifetime.job.cancel()
            }
            lifetime
        }
    }

    var open = true
    val job = SupervisorJob()
}
