package love.yinlin.harmony.verification

import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.impl.use
import org.jetbrains.skia.paragraph.FontCollection
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skiko.GraphicsApi
import org.jetbrains.skiko.HarmonySkiaSurface
import org.jetbrains.skiko.hostId
import platform.harmony.graphics.OHNativeWindow
import platform.harmony.graphics.OH_NativeWindow_CreateNativeWindowFromSurfaceId
import platform.harmony.graphics.OH_NativeWindow_DestroyNativeWindow

private const val BACKGROUND = 0xFF10243C.toInt()
private const val FOREGROUND = 0xFF37DFC8.toInt()

internal fun verifySkiko() {
    check(hostId == "ohos-arm64")
    Surface.makeRasterN32Premul(32, 32).use { surface ->
        drawProbe(surface.canvas, 32, 32)
        Bitmap().use { bitmap ->
            check(bitmap.allocN32Pixels(32, 32))
            check(surface.canvas.readPixels(bitmap, 0, 0))
            check(bitmap.getColor(0, 0) == BACKGROUND && bitmap.getColor(16, 16) == FOREGROUND)
        }
    }
    val fonts = FontMgr.default
    check(fonts.familiesCount > 0) { "Skiko did not find the system fonts" }
    FontCollection().use { collection ->
        collection.setDefaultFontManager(fonts)
        ParagraphStyle().use { style ->
            ParagraphBuilder(style, collection).use { builder ->
                builder.addText("OpenHarmony 鸿蒙")
                builder.build().use { paragraph ->
                    paragraph.layout(240f)
                    check(paragraph.height > 0f && paragraph.longestLine > 0f)
                }
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun drawSkikoFrame(surfaceId: ULong, width: Int, height: Int): Int = memScoped {
    val result = alloc<CPointerVar<OHNativeWindow>>()
    val status = OH_NativeWindow_CreateNativeWindowFromSurfaceId(surfaceId, result.ptr)
    check(status == 0) { "CreateNativeWindowFromSurfaceId failed ($status)" }
    val window = checkNotNull(result.value)
    try {
        HarmonySkiaSurface.attach(window, preference = GraphicsApi.OPENGL).use { surface ->
            surface.render(width, height) { drawProbe(it, width, height) }
            if (surface.renderApi == GraphicsApi.OPENGL) 2 else 1
        }
    }
    finally {
        OH_NativeWindow_DestroyNativeWindow(window)
    }
}

private fun drawProbe(canvas: Canvas, width: Int, height: Int) {
    canvas.clear(BACKGROUND)
    Paint().use { paint ->
        paint.color = FOREGROUND
        canvas.drawRect(Rect.makeLTRB(width * 0.25f, height * 0.25f, width * 0.75f, height * 0.75f), paint)
    }
}
