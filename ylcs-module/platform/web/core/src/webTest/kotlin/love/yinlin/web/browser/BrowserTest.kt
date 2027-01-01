@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import kotlinx.browser.document
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import love.yinlin.lang.asByteArray
import love.yinlin.web.binary.binaryBlob
import love.yinlin.web.binary.readArrayBuffer
import love.yinlin.web.dom.on
import org.khronos.webgl.toInt8Array
import org.w3c.dom.AbortController
import org.w3c.dom.events.Event
import org.w3c.dom.url.URL
import kotlin.js.*
import kotlin.test.*

class BrowserTest {
    @Test
    fun removesCaptureListenerAndSupportsAbortSignal() {
        val element = document.createElement("div")
        val child = document.createElement("span")
        element.appendChild(child)
        var calls = 0
        val capture = element.on("ping", capture = true) { calls++ }
        child.dispatchEvent(Event("ping"))
        assertEquals(1, calls)
        capture.close()
        capture.close()
        child.dispatchEvent(Event("ping"))
        assertEquals(1, calls)

        val controller = AbortController()
        val subscription = element.on("ping", signal = controller.signal) { calls++ }
        element.dispatchEvent(Event("ping"))
        assertEquals(2, calls)
        controller.abort()
        element.dispatchEvent(Event("ping"))
        assertEquals(2, calls)
        subscription.close()
    }

    @Test
    fun buildsStandardRequestsAndFetchesLocally() = runTest {
        val built = Browser.request("data:text/plain,demo") {
            method = "GET"
            headers { set("X-Rachel-Test", "present") }
        }
        assertEquals("present", built.headers.get("x-rachel-test"))
        val response = Browser.fetch(built).await()
        assertTrue(response.ok)
        assertEquals("demo", response.text().await().toString())
        assertTrue(response.bodyUsed)
        val second = Browser.fetch("data:text/plain,second")
        assertEquals("second", second.text().await().toString())
    }

    @Test
    fun unavailableBarcodeFormatReturnsNull() = runTest {
        assertNull(createBarcodeDetector("rachel-unsupported-format").await())
    }

    @Test
    fun createsAndReadsBinaryBlob() = runTest {
        val bytes: ByteArray = [0, 1, -1]
        val blob = binaryBlob(bytes.toInt8Array(), "application/octet-stream")

        assertEquals("application/octet-stream", blob.type)
        assertContentEquals(bytes, blob.readArrayBuffer().await().asByteArray)
    }

    @Test
    fun urlParametersUseBrowserEncodingAndPreserveDuplicates() {
        val url = URL("relative?tag=a&tag=b", "https://example.invalid/root/")
        assertEquals("https://example.invalid/root/relative", url.origin + url.pathname)
        assertEquals(2, url.searchParams.getAll("tag").length)
        url.searchParams.set("q", "a b&c")
        assertTrue(url.href.endsWith("&q=a+b%26c"))
    }
}
