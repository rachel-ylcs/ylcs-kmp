package love.yinlin.cs

import io.ktor.http.*
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.routing.*
import io.ktor.util.AttributeKey
import io.ktor.utils.io.charsets.Charsets
import io.ktor.utils.io.writeBuffer
import love.yinlin.fs.File
import love.yinlin.fs.PlatformFileSystem
import kotlin.collections.firstOrNull

private object TailcardSelector : RouteSelector() {
    override suspend fun evaluate(context: RoutingResolveContext, segmentIndex: Int): RouteSelectorEvaluation =
        RouteSelectorEvaluation.Success(quality = RouteSelectorEvaluation.qualityTailcard)

    override fun toString(): String = "(static-content)"
}

private const val PATH_PARAMETER_NAME = "static-content-path-parameter"

private fun ContentType.withCharsetUTF8IfNeeded(): ContentType = if (charset() != null) this else withCharset(Charsets.UTF_8)

private fun ContentType.matchApplicationTypeWithCharset(): Boolean = match(ContentType.Application.Any) && when {
    match(ContentType.Application.Atom) ||
            match(ContentType.Application.JavaScript) ||
            match(ContentType.Application.Rss) ||
            match(ContentType.Application.Xml) ||
            match(ContentType.Application.Xml_Dtd) -> true
    else -> false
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
                    val contentTypeList = ContentType.fromFileExtension(requestedFile.extension)
                    val type = contentTypeList.firstOrNull() ?: ContentType.Application.OctetStream
                    val contentType = when {
                        type.match(ContentType.Text.Any) -> type.withCharsetUTF8IfNeeded()
                        type.match(ContentType.Image.SVG) -> type.withCharsetUTF8IfNeeded()
                        type.matchApplicationTypeWithCharset() -> type.withCharsetUTF8IfNeeded()
                        else -> type
                    }
                    val contentLength = requestedFile.fileSize()

                    if (contentLength != 0L) {
                        call.attributes.put(AttributeKey("StaticFileLocation"), requestedFile.path)
                        requestedFile.bufferedSource().use { source ->
                            call.respondBytesWriter(contentType = contentType, contentLength = contentLength) {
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
