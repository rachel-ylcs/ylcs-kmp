@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.compose.ui.widget

import love.yinlin.web.browser.startCamera
import love.yinlin.web.jsDictionary
import org.w3c.dom.HTMLVideoElement
import kotlin.js.Promise

internal fun openQrCamera(video: HTMLVideoElement, isCurrent: () -> Boolean): Promise<JsBoolean> = video.startCamera(
    jsDictionary {
        dictionary("video") {
            dictionary("facingMode") { this["ideal"] = "environment" }
        }
    },
    isCurrent,
)
