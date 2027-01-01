@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import org.w3c.audio.AudioBuffer
import org.w3c.audio.AudioContext
import kotlin.js.*

fun createAudioContext(): AudioContext = js("new (window.AudioContext || window.webkitAudioContext)()")

fun AudioContext.playBuffer(buffer: AudioBuffer): Promise<JsAny?> = playAudioBuffer(this, buffer)

private fun playAudioBuffer(context: AudioContext, audioBuffer: AudioBuffer): Promise<JsAny?> = js("""
    context.resume().then(function () {
        if (context.state !== 'running') return null;
        const source = context.createBufferSource();
        source.buffer = audioBuffer;
        source.connect(context.destination);
        source.onended = function () { source.disconnect(); };
        source.start();
        return null;
    })
""")
