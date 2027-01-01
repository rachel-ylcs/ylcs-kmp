package love.yinlin.compose.image.core

import android.graphics.ImageDecoder as AndroidDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
import androidx.compose.runtime.Stable
import androidx.compose.ui.unit.IntSize
import java.nio.ByteBuffer

@Stable
object AndroidDrawableDecoder {
    fun decode(bytes: ByteArray, size: IntSize, repeatCount: Int): AnimatedImageDrawable {
        val buffer = if (Build.VERSION.SDK_INT >= 30) {
            ByteBuffer.wrap(bytes)
        }
        else ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            (this as java.nio.Buffer).rewind()
        }

        val drawable = AndroidDecoder.decodeDrawable(AndroidDecoder.createSource(buffer)) { decoder, _, _ ->
            decoder.setTargetSize(size.width, size.height)
        }

        check(drawable is AnimatedImageDrawable)

        drawable.repeatCount = repeatCount
        return drawable
    }
}
