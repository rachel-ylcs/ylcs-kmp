@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import org.w3c.dom.HTMLVideoElement
import kotlin.js.*

fun HTMLVideoElement.startCamera(constraints: JsAny, isCurrent: () -> Boolean): Promise<JsBoolean> = startCamera(this, constraints, isCurrent)

fun HTMLVideoElement.stopCamera() = stopCameraOnVideo(this)
fun HTMLVideoElement.supportsTorch(): Boolean = supportsTorchOnVideo(this)
fun HTMLVideoElement.setTorch(enabled: Boolean): Promise<JsAny?> = setTorchOnVideo(this, enabled)

private fun startCamera(video: HTMLVideoElement, constraints: JsAny, isCurrent: () -> Boolean): Promise<JsBoolean> = js("""
    Promise.resolve().then(() => navigator.mediaDevices.getUserMedia(constraints)).then(stream => {
        if (!isCurrent()) {
            stream.getTracks().forEach(track => track.stop());
            return false;
        }
        video.srcObject = stream;
        return video.play().then(() => true);
    })
""")

private fun stopCameraOnVideo(video: HTMLVideoElement): Unit = js("""
    {
        const stream = video.srcObject;
        video.srcObject = null;
        if (stream) stream.getTracks().forEach(track => track.stop());
    }
""")

private fun supportsTorchOnVideo(video: HTMLVideoElement): Boolean = js("""
    {
        const track = video.srcObject && video.srcObject.getVideoTracks()[0];
        return Boolean(track && track.getCapabilities && track.getCapabilities().torch);
    }
""")

private fun setTorchOnVideo(video: HTMLVideoElement, enabled: Boolean): Promise<JsAny?> = js("video.srcObject.getVideoTracks()[0].applyConstraints({ advanced: [{ torch: enabled }] })")
