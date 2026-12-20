package love.yinlin.compose.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.movableContentWithReceiverOf
import androidx.compose.runtime.remember
import kotlin.jvm.JvmName

@Composable
@JvmName("rememberMovableContent0")
fun rememberMovableContent(content: @Composable () -> Unit) = remember(content) { movableContentOf(content) }

@Composable
@JvmName("rememberMovableContent1")
fun <T1> rememberMovableContent(content: @Composable (T1) -> Unit) = remember(content) { movableContentOf(content) }

@Composable
@JvmName("rememberMovableContent2")
fun <T1, T2> rememberMovableContent(content: @Composable (T1, T2) -> Unit) = remember(content) { movableContentOf(content) }

@Composable
@JvmName("rememberMovableContent3")
fun <T1, T2, T3> rememberMovableContent(content: @Composable (T1, T2, T3) -> Unit) = remember(content) { movableContentOf(content) }

@Composable
@JvmName("rememberMovableContent4")
fun <T1, T2, T3, T4> rememberMovableContent(content: @Composable (T1, T2, T3, T4) -> Unit) = remember(content) { movableContentOf(content) }

@Suppress("UnusedReceiverParameter")
@JvmName("movableComposable0")
fun <R> R.movableComposable(content: @Composable R.() -> Unit) = movableContentWithReceiverOf(content)

@Suppress("UnusedReceiverParameter")
@JvmName("movableComposable1")
fun <R, T1> R.movableComposable(content: @Composable R.(T1) -> Unit) = movableContentWithReceiverOf(content)

@Suppress("UnusedReceiverParameter")
@JvmName("movableComposable2")
fun <R, T1, T2> R.movableComposable(content: @Composable R.(T1, T2) -> Unit) = movableContentWithReceiverOf(content)

@Suppress("UnusedReceiverParameter")
@JvmName("movableComposable3")
fun <R, T1, T2, T3> R.movableComposable(content: @Composable R.(T1, T2, T3) -> Unit) = movableContentWithReceiverOf(content)
