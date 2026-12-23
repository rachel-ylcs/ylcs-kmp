package love.yinlin.cs

import io.ktor.http.*
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.routing.*
import io.ktor.util.AttributeKey
import io.ktor.utils.io.charsets.Charsets
import io.ktor.utils.io.writeBuffer
import io.ktor.utils.io.writeFully
import kotlinx.cinterop.ExperimentalForeignApi
import love.yinlin.foundation.fs.File
import love.yinlin.foundation.fs.PlatformFileSystem
import love.yinlin.platform.native.resources.NativeResources
import kotlin.collections.firstOrNull

private object TailcardSelector : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int): RouteSelectorEvaluation = RouteSelectorEvaluation.Success(quality = RouteSelectorEvaluation.qualityTailcard)

    override fun toString(): String = "(static-content)"
}

private const val PATH_PARAMETER_NAME = "static-content-path-parameter"
private const val PUBLIC_RESOURCE_DIRECTORY = "public"
private const val RESOURCE_WRITE_CHUNK_SIZE = 64 * 1024
private val StaticFileLocation = AttributeKey<String>("StaticFileLocation")

private fun ContentType.withCharsetUTF8IfNeeded(): ContentType = if (charset() != null) this else withCharset(Charsets.UTF_8)

private fun ContentType.matchApplicationTypeWithCharset(): Boolean = match(ContentType.Application.Any) && when {
    match(ContentType.Application.Atom) ||
            match(ContentType.Application.JavaScript) ||
            match(ContentType.Application.Rss) ||
            match(ContentType.Application.Xml) ||
            match(ContentType.Application.Xml_Dtd) -> true
    else -> false
}

private fun staticContentType(extension: String): ContentType {
    val type = ContentType.fromFileExtension(extension).firstOrNull() ?: ContentType.Application.OctetStream
    return when {
        type.match(ContentType.Text.Any) -> type.withCharsetUTF8IfNeeded()
        type.match(ContentType.Image.SVG) -> type.withCharsetUTF8IfNeeded()
        type.matchApplicationTypeWithCharset() -> type.withCharsetUTF8IfNeeded()
        else -> type
    }
}

// fork Ktor Source, keep...
internal fun Route.staticFiles(remotePath: String, dir: File): Route = createChild(TailcardSelector).route(remotePath) {
    route("{${PATH_PARAMETER_NAME}...}") {
        get {
            val relativePath = call.parameters.getAll(PATH_PARAMETER_NAME)?.joinToString(PlatformFileSystem.PathSeparator.toString())
            if (relativePath != null) {
                val file = File(dir, relativePath)
                val requestedFile = if (file.isDirectory()) File(file, "index.html") else file
                if (requestedFile.exists()) {
                    val contentLength = requestedFile.fileSize()

                    if (contentLength != 0L) {
                        call.attributes.put(StaticFileLocation, requestedFile.path)
                        requestedFile.bufferedSource().use { source ->
                            call.respondBytesWriter(
                                contentType = staticContentType(requestedFile.extension),
                                contentLength = contentLength
                            ) {
                                writeBuffer(source)
                            }
                        }
                        return@get
                    }
                }
            }
            call.respond(HttpStatusCode.NotFound)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun Route.staticResources(): Route = createChild(TailcardSelector).route(APIStaticRes.SERVER_STATIC_RESOURCE_ROOT) {
    route("{${PATH_PARAMETER_NAME}...}") {
        get {
            val segments = call.parameters.getAll(PATH_PARAMETER_NAME).orEmpty().filter(String::isNotEmpty)
            if (segments.any { it == "." || it == ".." || '/' in it || '\\' in it || '\u0000' in it }) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }

            val relativePath = segments.joinToString("/")
            val resource = NativeResources.read("$PUBLIC_RESOURCE_DIRECTORY/$relativePath")
            val requestedPath = if (resource != null) relativePath else (segments + "index.html").joinToString("/")
            val requestedResource = resource ?: NativeResources.read("$PUBLIC_RESOURCE_DIRECTORY/$requestedPath")
            if (requestedResource == null || requestedResource.size == 0) {
                call.respond(HttpStatusCode.NotFound)
                return@get
            }

            val extension = requestedPath.substringAfterLast('/').substringAfterLast('.')
            call.attributes.put(StaticFileLocation, "${APIStaticRes.SERVER_STATIC_RESOURCE_ROOT}/$requestedPath")
            call.respondBytesWriter(
                contentType = staticContentType(extension),
                contentLength = requestedResource.size.toLong()
            ) {
                requestedResource.unsafe { pointer, size ->
                    var offset = 0

                    while (offset < size) {
                        val length = minOf(size - offset, RESOURCE_WRITE_CHUNK_SIZE)
                        writeFully(pointer, offset, length)
                        offset += length
                    }
                }
            }
        }
    }
}
