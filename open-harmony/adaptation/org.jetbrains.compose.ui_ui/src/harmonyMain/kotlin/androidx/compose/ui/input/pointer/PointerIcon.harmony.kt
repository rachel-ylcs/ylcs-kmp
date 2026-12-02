package androidx.compose.ui.input.pointer

private enum class HarmonyPointerIcon : PointerIcon { Default, Crosshair, Text, Hand }

internal actual val pointerIconDefault: PointerIcon = HarmonyPointerIcon.Default
internal actual val pointerIconCrosshair: PointerIcon = HarmonyPointerIcon.Crosshair
internal actual val pointerIconText: PointerIcon = HarmonyPointerIcon.Text
internal actual val pointerIconHand: PointerIcon = HarmonyPointerIcon.Hand
