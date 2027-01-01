@file:OptIn(ExperimentalWasmJsInterop::class, CompatibleRachelApi::class)
package love.yinlin.foundation.exception

import kotlinx.browser.window
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.compatible.ThrowableCompatible
import love.yinlin.exception.catchingDefault
import love.yinlin.exception.catchingNull
import love.yinlin.web.call
import love.yinlin.web.dom.on
import love.yinlin.web.jsGlobal
import love.yinlin.web.member
import love.yinlin.web.stringOrNull
import org.w3c.dom.ErrorEvent
import org.w3c.dom.PromiseRejectionEvent
import org.w3c.dom.events.EventTarget

private fun reasonToString(reason: JsAny?): String = catchingDefault("Unknown rejection reason") {
    jsGlobal.call("String") { add(reason) }?.stringOrNull() ?: "Unknown rejection reason"
}

private fun reasonStack(reason: JsAny?): String? = catchingNull { reason?.member("stack")?.stringOrNull() }

internal actual fun setupPlatformExceptionHandler(crashKey: String, handler: ExceptionHandler): AutoCloseable = window.observeBrowserExceptions(crashKey, handler)

internal fun EventTarget.observeBrowserExceptions(crashKey: String, handler: ExceptionHandler): AutoCloseable {
    val errorSubscription = on("error") { event ->
        if (event is ErrorEvent) {
            val cause = event.error
            val error = ThrowableCompatible(cause).build() ?: Throwable(event.message)
            val stack = reasonStack(cause) ?: error.stackTraceToString()
            handler.handle(crashKey, error, "${event.filename} - ${event.lineno} - ${event.colno}\n${event.message}\n$stack")
        }
    }

    val rejectionSubscription = on("unhandledrejection") { event ->
        if (event is PromiseRejectionEvent) {
            val reason = event.reason
            val message = "Unhandled promise rejection: ${reasonToString(reason)}"
            val error = ThrowableCompatible(reason).build() ?: Throwable(message)
            val stack = reasonStack(reason) ?: error.stackTraceToString()
            handler.handle(crashKey, error, "$message\n$stack")
        }
    }

    return AutoCloseable {
        errorSubscription.close()
        rejectionSubscription.close()
    }
}
