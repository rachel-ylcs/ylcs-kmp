package love.yinlin.foundation.picker

import kotlinx.io.RawSource
import love.yinlin.exception.catching
import love.yinlin.exception.cleaning
import love.yinlin.foundation.fs.File

internal class TemporaryPictureSource(private val file: File, private val delegate: RawSource) : RawSource by delegate {
    override fun close() {
        cleaning({ delegate.close() }) {
            catching { file.deleteSync() }
        }
    }
}
