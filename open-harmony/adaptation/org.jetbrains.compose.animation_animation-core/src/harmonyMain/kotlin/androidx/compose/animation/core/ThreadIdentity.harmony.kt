package androidx.compose.animation.core

import kotlin.native.concurrent.ThreadLocal

// Transition compares thread identity by reference, so each thread keeps a stable object.
@ThreadLocal
private val animationThreadIdentity = Any()

internal actual fun getCurrentThread(): Any = animationThreadIdentity
