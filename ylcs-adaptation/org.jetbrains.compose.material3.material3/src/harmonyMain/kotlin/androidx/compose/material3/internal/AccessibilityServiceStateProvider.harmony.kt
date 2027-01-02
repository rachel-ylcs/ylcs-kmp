package androidx.compose.material3.internal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf

// Match the upstream macOS fallback until Compose exposes Harmony accessibility service state.
private val AccessibilityServiceEnabled = mutableStateOf(false)

@Composable
internal actual fun rememberAccessibilityServiceState(
    listenToTouchExplorationState: Boolean,
    listenToSwitchAccessState: Boolean,
    listenToVoiceAccessState: Boolean,
): State<Boolean> = AccessibilityServiceEnabled
