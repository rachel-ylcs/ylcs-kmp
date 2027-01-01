package org.w3c.dom

import org.w3c.dom.events.EventTarget

actual abstract external class PermissionStatus : EventTarget {
    actual val state: String
}
