package love.yinlin.data.douyin

import androidx.compose.runtime.Stable
import io.ktor.http.formUrlEncode
import kotlin.collections.plus

@Stable
inline value class DouyinParameters(private val items: List<Pair<String, String>>) {
    companion {
        val Common = DouyinParameters([
            "device_platform" to "webapp",
            "aid" to "6383",
            "channel" to "channel_pc_web",
            "pc_client_type" to "1",
            "update_version_code" to "170400",
            "version_code" to "170400",
            "version_name" to "17.4.0",
            "cookie_enabled" to "true",
            "screen_width" to "1536",
            "screen_height" to "864",
            "browser_language" to "zh-CN",
            "browser_platform" to "Win32",
            "browser_name" to "Chrome",
            "browser_version" to "120.0.0.0",
            "browser_online" to "true",
            "engine_name" to "Blink",
            "engine_version" to "120.0.0.0",
            "os_name" to "Windows",
            "os_version" to "10",
            "cpu_core_num" to "8",
            "device_memory" to "8",
            "platform" to "PC",
            "support_h265" to "1",
            "support_dash" to "1",
        ])
    }

    operator fun plus(params: DouyinParameters): DouyinParameters = DouyinParameters(items + params.items)

    operator fun plus(item: Pair<String, String>): DouyinParameters = DouyinParameters(items + item)

    fun encode(): String = items.formUrlEncode()

    override fun toString(): String = items.joinToString(separator = "&", prefix = "{", postfix = "}") { [k, v] -> "$k=$v" }
}
