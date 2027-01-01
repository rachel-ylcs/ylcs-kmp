@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.foundation.os.system

import kotlinx.coroutines.await
import love.yinlin.exception.catchingNull
import love.yinlin.lang.jsArrayOf
import love.yinlin.web.browser.Browser
import love.yinlin.web.browser.userAgentData
import love.yinlin.web.hasMethod
import love.yinlin.web.member
import love.yinlin.web.stringOrNull
import org.w3c.dom.Navigator

private fun Navigator.systemPlatform(): String? {
    userAgentData?.platform?.takeIf { it.isNotEmpty() }?.let { return it }
    val agent = userAgent
    val legacy = platform

    return when {
        agent.contains("Android", true) -> "Android"
        ["iPhone", "iPad", "iPod"].any { agent.contains(it, true) } -> "iOS"
        agent.contains("CrOS", true) -> "Chrome OS"
        legacy.contains("Win", true) -> "Windows"
        legacy.contains("Mac", true) -> "macOS"
        legacy.contains("Linux", true) -> "Linux"
        else -> null
    }
}

actual object SystemManager {
    private fun formatSystemVersion(platform: String, version: String?, userAgent: String): String? = when (platform) {
        "Windows" -> {
            val major = version?.substringBefore('.')?.toIntOrNull()
            when {
                major != null && major >= 13 -> "Windows 11"
                major != null && major in 1 .. 10 -> "Windows 10"
                else -> {
                    val ntVersion = Regex("Windows NT ([0-9.]+)").find(userAgent)?.groupValues?.get(1)
                    when (ntVersion) {
                        "6.3" -> "Windows 8.1"
                        "6.2" -> "Windows 8"
                        "6.1" -> "Windows 7"
                        "6.0" -> "Windows Vista"
                        "5.2" -> "Windows XP x64 / Server 2003"
                        "5.1" -> "Windows XP"
                        "5.0" -> "Windows 2000"
                        else -> "Windows"
                    }
                }
            }
        }
        "macOS" -> version?.takeIf { it.isNotBlank() }?.let { "macOS $it" } ?: "macOS"
        "Android" -> version?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { "Android $it" } ?: "Android"
        "iOS" -> Regex("(?:iPhone OS|CPU OS) ([0-9_]+)").find(userAgent)?.groupValues?.get(1)?.replace('_', '.')?.let { "iOS $it" } ?: "iOS"
        "Chrome OS" -> Regex("CrOS [^ ]+ ([0-9.]+)").find(userAgent)?.groupValues?.get(1)?.let { "Chrome OS $it" } ?: "Chrome OS"
        "Linux" -> "Linux"
        else -> platform.takeIf { it.isNotBlank() }
    }

    actual suspend fun getSystemVersion(): String? {
        val navigator = Browser.navigator ?: return null
        val platform = navigator.systemPlatform() ?: return null
        val agentData = navigator.userAgentData?.takeIf { it.hasMethod("getHighEntropyValues") } ?: return null
        val request = agentData.getHighEntropyValues(jsArrayOf("platformVersion"))

        val version = catchingNull {
            request.await().member("platformVersion")?.stringOrNull()
        }

        return formatSystemVersion(platform, version, navigator.userAgent)
    }

    actual suspend fun getUserName(): String? = null
}
