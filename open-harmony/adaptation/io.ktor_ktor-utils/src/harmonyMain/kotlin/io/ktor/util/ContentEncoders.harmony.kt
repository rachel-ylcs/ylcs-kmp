package io.ktor.util

public actual object GZipEncoder : ContentEncoder, Encoder by ZlibEncoder(gzip = true) {
    actual override val name: String = "gzip"
}

public actual object DeflateEncoder : ContentEncoder, Encoder by ZlibEncoder(gzip = false) {
    actual override val name: String = "deflate"
}
