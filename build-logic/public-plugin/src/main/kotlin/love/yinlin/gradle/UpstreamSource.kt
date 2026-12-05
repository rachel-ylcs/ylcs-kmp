package love.yinlin.gradle

import org.gradle.api.Project
import org.gradle.api.file.Directory

/** Returns the prepared source directory for a key in the repository's upstream catalog. */
fun Project.upstreamSource(name: String): Directory {
    val resolver = extensions.findByType(UpstreamSourceResolver::class.java)
        ?: error("Upstream sources require the Rachel repository conventions")
    return resolver.directory(name)
}
