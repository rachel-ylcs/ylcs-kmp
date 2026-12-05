package love.yinlin.gradle

import org.gradle.api.file.Directory

fun interface UpstreamSourceResolver {
    fun directory(name: String): Directory
}
