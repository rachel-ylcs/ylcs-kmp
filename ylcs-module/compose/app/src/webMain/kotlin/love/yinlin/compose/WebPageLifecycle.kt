package love.yinlin.compose

import love.yinlin.web.dom.EventSubscription
import love.yinlin.web.dom.on
import org.w3c.dom.PageTransitionEvent
import org.w3c.dom.events.EventTarget

internal class WebPageLifecycle(
    private val target: EventTarget,
    private val onReady: () -> Unit,
    private val onClose: () -> Unit
) {
    private var ready = false
    private var closed = false
    private var loadSubscription: EventSubscription? = null
    private var pageHideSubscription: EventSubscription? = null

    fun bind(alreadyLoaded: Boolean) {
        if (closed) return
        if (pageHideSubscription == null) {
            pageHideSubscription = target.on("pagehide") { event ->
                if (event is PageTransitionEvent && !event.persisted) close()
            }
        }
        if (alreadyLoaded) start()
        else if (!ready && loadSubscription == null) loadSubscription = target.on("load") { start() }
    }

    private fun start() {
        if (ready || closed) return

        ready = true
        loadSubscription?.close()
        loadSubscription = null
        onReady()
    }

    fun close() {
        if (closed) return

        closed = true
        loadSubscription?.close()
        loadSubscription = null
        pageHideSubscription?.close()
        pageHideSubscription = null
        onClose()
    }
}
