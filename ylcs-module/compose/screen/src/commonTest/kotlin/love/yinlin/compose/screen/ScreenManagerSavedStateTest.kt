package love.yinlin.compose.screen

import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.lifecycle.ViewModelStore
import love.yinlin.annotation.CompatibleRachelApi
import love.yinlin.exception.cleaning
import love.yinlin.reflect.metaClassName
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(CompatibleRachelApi::class)
class ScreenManagerSavedStateTest {
    private class HomeScreen : TestScreen()

    private fun obtainManager(store: ViewModelStore, managerId: String): ScreenManager =
        ScreenManager.obtainScreenManager(store, managerId, metaClassName<HomeScreen>()) {
            ScreenRegistry { screen(::HomeScreen) }
        }

    @Test
    fun restoringNavigationIdentityReusesTheManagerOnlyWithinItsViewModelStore() {
        val originalStore = ViewModelStore()
        val newStore = ViewModelStore()
        val managerId = ScreenID().toString()
        val state = SaveableStateRegistry(null) { it is String }
        val entry = state.registerProvider("managerId") { managerId }
        cleaning({
            val manager = obtainManager(originalStore, managerId)
            val screen = manager.requireTopScreen<HomeScreen>()
            val restoredState = SaveableStateRegistry(state.performSave()) { it is String }
            val restoredId = assertIs<String>(restoredState.consumeRestored("managerId"))

            val retained = obtainManager(originalStore, restoredId)
            assertSame(manager, retained)
            assertSame(screen, retained.requireTopScreen<HomeScreen>())
            assertFalse(manager.isClosed)

            val newManager = obtainManager(newStore, restoredId)
            assertNotSame(manager, newManager)
            assertNotSame(screen, newManager.requireTopScreen<HomeScreen>())

            originalStore.clear()
            assertTrue(manager.isClosed)
            assertFalse(newManager.isClosed)
        }) {
            entry.unregister()
            originalStore.clear()
            newStore.clear()
        }
    }
}
