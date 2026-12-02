package love.yinlin.harmony.verification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.NavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

internal suspend fun verifyComposeAndroidx(recomposer: Recomposer) {
    val owner = CompositionProbeOwner()
    val flow = MutableStateFlow(10)
    val registry = SaveableStateRegistry(restoredValues = null, canBeSaved = { true })
    val navigationState = owner.use {
        ProbeComposition(recomposer).use { composition ->
            composition.installAndroidxContent(owner, registry, flow)
            val initial = composition.value as AndroidxProbeValue
            check(initial.route.name == "home" && initial.lifecycle == Lifecycle.State.CREATED) { "Initial Navigation3 state was unexpected" }
            check(initial.registryOwner !== owner) { "Navigation3 did not install the entry's SavedStateRegistry owner" }

            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            flow.value = 20
            composition.awaitValue("Lifecycle Compose to start collection") { (it as? AndroidxProbeValue)?.let { value -> value.lifecycle == Lifecycle.State.STARTED && value.flow == 20 } == true }
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            composition.awaitValue("Lifecycle Compose to reach CREATED") { (it as? AndroidxProbeValue)?.lifecycle == Lifecycle.State.CREATED }
            flow.value = 30
            check(withTimeoutOrNull(4000) { recomposer.awaitIdle(); true } == true) { "Recomposer stayed busy after Lifecycle stopped" }
            check((composition.value as AndroidxProbeValue).flow == 20) { "Lifecycle Compose kept collecting while stopped" }
            owner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            composition.awaitValue("Lifecycle Compose to resume collection") { (it as? AndroidxProbeValue)?.flow == 30 }

            initial.counter.intValue = 9
            composition.awaitValue("the home entry counter to update") { (it as? AndroidxProbeValue)?.count == 9 }
            initial.backStack.add(ProbeNavKey("details"))
            composition.awaitValue("Navigation3 to show details") { (it as? AndroidxProbeValue)?.route?.name == "details" }
            val details = composition.value as AndroidxProbeValue
            check(details.viewModel !== initial.viewModel && details.registryOwner !== initial.registryOwner) { "Navigation3 did not isolate entry lifetimes" }
            check(!initial.viewModel.cleared) { "Navigation3 cleared a ViewModel still on the back stack" }

            owner.back.complete()
            composition.awaitValue("the Compose back handler to return to home") { (it as? AndroidxProbeValue)?.route?.name == "home" }
            val returned = composition.value as AndroidxProbeValue
            check(returned.viewModel === initial.viewModel && returned.count == 9) { "Navigation3 lost the previous entry's state" }
            check(details.viewModel.cleared) { "Navigation3 did not release a popped ViewModel" }

            // Capture restoration state after the pop scenario. The holder keeps its saved map live until disposal.
            returned.backStack.add(ProbeNavKey("details"))
            composition.awaitValue("Navigation3 to create a fresh details entry") { (it as? AndroidxProbeValue)?.route?.name == "details" }
            val saving = composition.value as AndroidxProbeValue
            check(saving.viewModel !== details.viewModel && saving.count == 1) { "A popped entry kept its old state" }
            saving.counter.intValue = 4
            composition.awaitValue("the details entry counter to update") { (it as? AndroidxProbeValue)?.count == 4 }
            registry.performSave()
        }
    }

    CompositionProbeOwner().use { recreated ->
        val restored = SaveableStateRegistry(restoredValues = navigationState, canBeSaved = { true })
        ProbeComposition(recomposer).use { composition ->
            composition.installAndroidxContent(recreated, restored, flow)
            val value = composition.value as AndroidxProbeValue
            check(value.route.name == "details" && value.backStack.size == 2 && value.count == 4) {
                "Navigation3 restored ${value.route.name} with ${value.backStack.size} entries and counter ${value.count}"
            }
        }
    }
}

private fun ProbeComposition.installAndroidxContent(owner: CompositionProbeOwner, registry: SaveableStateRegistry, flow: MutableStateFlow<Int>) {
    setContent { AndroidxProbeContent(owner, registry, flow) }
}

@Serializable
private data class ProbeNavKey(val name: String) : NavKey

private val probeNavConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) { subclass(ProbeNavKey::class, ProbeNavKey.serializer()) }
    }
}

private data class AndroidxProbeValue(
    val route: ProbeNavKey,
    val backStack: NavBackStack<NavKey>,
    val counter: MutableIntState,
    val count: Int,
    val viewModel: CompositionProbeViewModel,
    val registryOwner: SavedStateRegistryOwner,
    val lifecycle: Lifecycle.State,
    val flow: Int
)

@Composable
private fun AndroidxProbeContent(owner: CompositionProbeOwner, registry: SaveableStateRegistry, flow: MutableStateFlow<Int>) {
    CompositionLocalProvider(
        LocalLifecycleOwner provides owner,
        LocalSavedStateRegistryOwner provides owner,
        LocalViewModelStoreOwner provides owner,
        LocalNavigationEventDispatcherOwner provides owner,
        LocalSaveableStateRegistry provides registry
    ) {
        val lifecycleOwner = LocalLifecycleOwner.current
        check(lifecycleOwner === owner && LocalSavedStateRegistryOwner.current === owner) { "AndroidX composition locals lost the host owner" }
        val lifecycle = lifecycleOwner.lifecycle.currentStateAsState()
        val observed = flow.collectAsStateWithLifecycle()
        val backStack = rememberNavBackStack(probeNavConfiguration, ProbeNavKey("home"))
        val decorators: List<NavEntryDecorator<NavKey>> = [
            rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator(viewModelStoreOwner = owner)
        ]
        val entries = rememberDecoratedNavEntries(backStack, decorators) { key ->
            NavEntry(key, contentKey = (key as ProbeNavKey).name) { route ->
                val viewModel = viewModel { CompositionProbeViewModel() }
                val counter = rememberSaveable { mutableIntStateOf(1) }
                EmitProbeValue(AndroidxProbeValue(route as ProbeNavKey, backStack, counter, counter.intValue, viewModel,
                    LocalSavedStateRegistryOwner.current, lifecycle.value, observed.value))
            }
        }
        NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = backStack.size > 1) {
            backStack.removeAt(backStack.lastIndex)
        }
        entries.last().Content()
    }
}

private class CompositionProbeViewModel : ViewModel() {
    var cleared = false
        private set

    override fun onCleared() {
        cleared = true
    }
}

private class CompositionProbeOwner : SavedStateRegistryOwner, ViewModelStoreOwner, NavigationEventDispatcherOwner, AutoCloseable {
    val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore = ViewModelStore()
    override val navigationEventDispatcher = NavigationEventDispatcher()
    private val savedState = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = savedState.savedStateRegistry
    val back = CompositionBackInput()

    init {
        savedState.performAttach()
        savedState.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        navigationEventDispatcher.addInput(back)
    }

    override fun close() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        navigationEventDispatcher.dispose()
        viewModelStore.clear()
    }
}

private class CompositionBackInput : NavigationEventInput() {
    fun complete() = dispatchOnBackCompleted()
}
