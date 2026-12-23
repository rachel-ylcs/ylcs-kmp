package love.yinlin.cs

import io.ktor.utils.io.core.writeFully
import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.foundation.fs.File
import love.yinlin.platform.native.resources.NativeResources

@OptIn(ExperimentalForeignApi::class)
fun APIStaticRes.copy(other: APIRes): File {
    val relativePath = path.removePrefix("${APIStaticRes.SERVER_STATIC_RESOURCE_ROOT}/")

    require(relativePath.isNotEmpty() && relativePath != path) { "Expected a static resource file: $path" }

    val resourceKey = "public/$relativePath"

    val resource = checkNotNull(NativeResources.read(resourceKey)) { "Missing embedded resource: $resourceKey" }

    val target = File(other.files.first())

    target.writeSync { sink ->
        resource.unsafe { pointer, size ->
            sink.writeFully(pointer, 0L, size.toLong())
        }
    }

    return target
}
