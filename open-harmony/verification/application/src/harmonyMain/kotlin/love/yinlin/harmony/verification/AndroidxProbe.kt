package love.yinlin.harmony.verification

import androidx.annotation.MainThread
import androidx.collection.LruCache
import androidx.collection.MutableScatterMap
import androidx.compose.runtime.Stable
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventInput
import androidx.savedstate.read
import androidx.savedstate.savedState
import androidx.window.core.layout.WindowSizeClass
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import platform.harmony.napi.napiIsMainThread

@Stable
private class ProbeLifecycleOwner : LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this)
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun verifyNativeFoundations() {
    runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            var resumed = false
            launch(Dispatchers.Main) {
                delay(250)
                resumed = true
            }
            advanceUntilIdle()
            check(resumed && currentTime == 250L) { "Coroutine test dispatcher did not advance virtual time" }
        }
        finally {
            Dispatchers.resetMain()
        }
    }
    runBlocking {
        withTimeout(10_000) { withContext(Dispatchers.Main) { verifyAndroidxLibraries() } }
    }
}

@MainThread
@OptIn(ExperimentalForeignApi::class)
private suspend fun verifyAndroidxLibraries() {
    val scatter = MutableScatterMap<String, Int>()
    scatter["harmony"] = 1
    assertEquals(1, scatter["harmony"], "AndroidX ScatterMap lookup failed")
    val cache = LruCache<String, Int>(1)
    cache.put("first", 1)
    cache.put("second", 2)
    check(cache.get("first") == null && cache.get("second") == 2) { "AndroidX LruCache eviction failed" }

    val square = RoundedPolygon(4)
    check(square.features.size == 8) { "AndroidX rounded polygon construction failed" }
    check(WindowSizeClass(720, 480).isWidthAtLeastBreakpoint(600)) { "AndroidX window breakpoint check failed" }

    val owner = ProbeLifecycleOwner()
    var event = Lifecycle.Event.ON_ANY
    owner.lifecycle.addObserver(LifecycleEventObserver { _, value -> event = value })
    owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    check(event == Lifecycle.Event.ON_CREATE && owner.lifecycle.currentState == Lifecycle.State.CREATED) { "AndroidX Lifecycle transition failed" }
    withContext(Dispatchers.Default) {
        assertFailsWith<IllegalStateException> { owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_START) }
    }
    owner.lifecycle.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)

    val state = savedState { putString("screen", "harmony") }
    check(state.read { getString("screen") } == "harmony") { "AndroidX SavedState round trip failed" }
    val handle = SavedStateHandle()
    val screen = handle.getStateFlow("screen", "")
    handle["screen"] = "harmony"
    check(screen.value == "harmony") { "AndroidX SavedStateHandle did not update its flow" }

    var cleared = false
    val model = object : ViewModel() {
        override fun onCleared() {
            cleared = true
        }
    }
    val store = ViewModelStore()
    store.put("harmony", model)
    check(store["harmony"] === model) { "AndroidX ViewModelStore lookup failed" }
    val entered = CompletableDeferred<Boolean>()
    val cancelled = CompletableDeferred<Boolean>()
    val viewModelJob = withContext(Dispatchers.Default) {
        model.viewModelScope.launch {
            entered.complete(napiIsMainThread())
            try {
                awaitCancellation()
            }
            finally {
                cancelled.complete(napiIsMainThread())
            }
        }
    }
    check(entered.await()) { "viewModelScope did not start on Main" }
    store.clear()
    viewModelJob.join()
    check(cleared && cancelled.await()) { "ViewModelStore did not cancel the scope on Main" }

    var navigated = false
    val dispatcher = NavigationEventDispatcher(onBackCompletedFallback = { navigated = true })
    val input = object : NavigationEventInput() {
        fun completeBack() = dispatchOnBackCompleted()
    }
    dispatcher.addInput(input)
    input.completeBack()
    check(navigated) { "AndroidX NavigationEvent back fallback was not called" }
    dispatcher.dispose()
}
