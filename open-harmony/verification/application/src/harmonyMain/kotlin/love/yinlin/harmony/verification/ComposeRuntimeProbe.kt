package love.yinlin.harmony.verification

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ComposeNode
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.ManagedRetainedValuesStore
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import platform.harmony.napi.napiIsMainThread

internal fun verifyComposeFoundations() = runBlocking {
    withTimeout(20_000) {
        withContext(Dispatchers.Main) {
            val requestedFrames = Channel<Unit>(Channel.CONFLATED)
            val snapshotChanges = Channel<Unit>(Channel.CONFLATED)
            val snapshotObserver = Snapshot.registerGlobalWriteObserver { snapshotChanges.trySend(Unit) }
            val frameClock = BroadcastFrameClock { requestedFrames.trySend(Unit) }
            val recomposer = Recomposer(coroutineContext + frameClock)
            val frames = launch {
                var time = 0L
                for (request in requestedFrames) {
                    time += 16_000_000L
                    frameClock.sendFrame(time)
                }
            }
            val snapshots = launch {
                for (change in snapshotChanges) Snapshot.sendApplyNotifications()
            }
            val recompose = launch(frameClock, start = CoroutineStart.UNDISPATCHED) { recomposer.runRecomposeAndApplyChanges() }
            try {
                verifyRuntimeState(recomposer)
                verifyComposeAndroidx(recomposer)
            }
            finally {
                snapshotObserver.dispose()
                recomposer.cancel()
                snapshots.cancelAndJoin()
                frames.cancelAndJoin()
                recompose.cancelAndJoin()
            }
        }
    }
}

private data class RuntimeProbeValue(val counter: MutableIntState, val text: String, val retained: Any)

private suspend fun verifyRuntimeState(recomposer: Recomposer) {
    val retainedValues = ManagedRetainedValuesStore()
    try {
        val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { true })
        val retained: Any
        val contents: Map<String, List<Any?>>
        ProbeComposition(recomposer).use { composition ->
            composition.installRuntimeContent(registry, retainedValues)
            val initial = composition.value as RuntimeProbeValue
            check(initial.text == "counter=1") { "Compose Runtime did not apply initial content" }
            retained = initial.retained

            initial.counter.intValue = 7
            composition.awaitValue("Runtime recomposition after the counter changed") { (it as? RuntimeProbeValue)?.text == "counter=7" }
            contents = registry.performSave()
            check(contents.isNotEmpty()) { "Runtime Saveable did not save the remembered counter" }
            retainedValues.enableRetainingExitedValues()
        }

        val restoredRegistry = SaveableStateRegistry(restoredValues = contents, canBeSaved = { true })
        ProbeComposition(recomposer).use { composition ->
            composition.installRuntimeContent(restoredRegistry, retainedValues)
            val value = composition.value as RuntimeProbeValue
            check(value.counter.intValue == 7 && value.text == "counter=7") { "Runtime Saveable did not restore the counter" }
            check(value.retained === retained) { "Runtime Retain did not restore object identity" }
        }
    }
    finally {
        retainedValues.dispose()
    }
}

private fun ProbeComposition.installRuntimeContent(registry: SaveableStateRegistry, retainedValues: ManagedRetainedValuesStore) {
    setContent { RuntimeProbeContent(registry, retainedValues) }
}

@Composable
private fun RuntimeProbeContent(registry: SaveableStateRegistry, retainedValues: ManagedRetainedValuesStore) {
    CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
        LocalRetainedValuesStoreProvider(retainedValues) {
            val counter = rememberSaveable { mutableIntStateOf(1) }
            val retained = retain { Any() }
            EmitProbeValue(RuntimeProbeValue(counter, "counter=${counter.intValue}", retained))
        }
    }
}

internal class ProbeComposition(recomposer: Recomposer) : AutoCloseable {
    private val root = ProbeNode()
    private val composition = Composition(ProbeApplier(root), recomposer)
    val value: Any? get() = root.children.singleOrNull()?.value

    fun setContent(content: @Composable () -> Unit) = composition.setContent(content)

    suspend fun awaitValue(description: String, matches: (Any?) -> Boolean) {
        val completed = withTimeoutOrNull(4000) {
            while (!matches(value)) delay(1)
            true
        }
        check(completed == true) { "Timed out waiting for $description. Last value: $value" }
    }

    override fun close() = composition.dispose()
}

@Composable
@OptIn(ExperimentalForeignApi::class)
internal fun EmitProbeValue(value: Any?) {
    check(napiIsMainThread()) { "Compose code ran away from the application main thread" }
    ComposeNode<ProbeNode, ProbeApplier>(factory = ::ProbeNode, update = { set(value) { this.value = it } })
}

private class ProbeNode {
    val children = ArrayList<ProbeNode>()
    var value: Any? = null
}

private class ProbeApplier(root: ProbeNode) : AbstractApplier<ProbeNode>(root) {
    override fun insertTopDown(index: Int, instance: ProbeNode) = Unit

    override fun insertBottomUp(index: Int, instance: ProbeNode) {
        current.children.add(index, instance)
    }

    override fun remove(index: Int, count: Int) = current.children.remove(index, count)

    override fun move(from: Int, to: Int, count: Int) = current.children.move(from, to, count)

    override fun onClear() = root.children.clear()
}
