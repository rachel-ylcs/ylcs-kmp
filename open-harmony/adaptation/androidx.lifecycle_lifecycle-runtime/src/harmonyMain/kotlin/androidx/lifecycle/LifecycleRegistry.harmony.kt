package androidx.lifecycle

import kotlinx.cinterop.ExperimentalForeignApi
import platform.harmony.napi.napiIsMainThread

@OptIn(ExperimentalForeignApi::class)
internal actual fun isMainThread(): Boolean = napiIsMainThread()
