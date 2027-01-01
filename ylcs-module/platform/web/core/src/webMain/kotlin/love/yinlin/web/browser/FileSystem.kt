@file:OptIn(ExperimentalWasmJsInterop::class)
package love.yinlin.web.browser

import org.w3c.filesystem.FileSystemDirectoryHandle
import org.w3c.filesystem.FileSystemFileHandle
import kotlin.js.*

fun FileSystemFileHandle.tryMoveTo(
    parent: FileSystemDirectoryHandle,
    name: String
): Promise<JsBoolean> = moveFile(this, parent, name)

private fun moveFile(file: FileSystemFileHandle, parent: FileSystemDirectoryHandle, name: String): Promise<JsBoolean> = js("""
    (function() {
        if (typeof file.move !== 'function') return Promise.resolve(false);
        return file.move(parent, name).then(
            function() { return true; },
            function(error) {
                if (error.name === 'NotSupportedError') return false;
                throw error;
            }
        );
    })()
""")
