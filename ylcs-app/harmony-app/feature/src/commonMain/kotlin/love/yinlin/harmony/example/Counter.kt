package love.yinlin.harmony.example

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

expect fun platformLabel(): String

class Counter {
    private val value = MutableStateFlow(0)
    val count: StateFlow<Int> = value.asStateFlow()

    fun increment() {
        value.update { it + 1 }
    }
}
