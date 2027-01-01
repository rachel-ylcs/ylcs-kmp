package org.w3c.dom

import org.w3c.dom.events.EventTarget

@Suppress("NON_EXTERNAL_TYPE_EXTENDS_EXTERNAL_TYPE")
expect abstract class PermissionStatus : EventTarget {
    val state: String
}
