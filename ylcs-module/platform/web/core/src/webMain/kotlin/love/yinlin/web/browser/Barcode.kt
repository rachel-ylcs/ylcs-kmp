@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import org.w3c.dom.BarcodeDetector
import kotlin.js.*

/** Returns null when the browser does not expose the API or support the requested format. */
fun createBarcodeDetector(format: String): Promise<BarcodeDetector?> = js("""
    Promise.resolve().then(() => {
        const detector = globalThis.BarcodeDetector;
        if (typeof detector !== "function" || typeof detector.getSupportedFormats !== "function") return null;
        return detector.getSupportedFormats().then(formats =>
            formats.includes(format) ? new detector({ formats: [format] }) : null
        );
    })
""")
