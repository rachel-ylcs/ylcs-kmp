@file:Suppress("NOTHING_TO_INLINE")
package love.yinlin.compose.state

import androidx.compose.runtime.*

inline fun <T> mutableRefStateOf(value: T) = mutableStateOf(value, referentialEqualityPolicy())

@Composable
inline fun <T> rememberState(crossinline init: () -> T) = remember { mutableStateOf(init()) }

@Composable
inline fun <T> rememberState(key1: Any?, crossinline init: () -> T) = remember(key1) { mutableStateOf(init()) }

@Composable
inline fun <T> rememberState(key1: Any?, key2: Any?, crossinline init: () -> T) = remember(key1, key2) { mutableStateOf(init()) }

@Composable
inline fun <T> rememberState(key1: Any?, key2: Any?, key3: Any?, crossinline init: () -> T) = remember(key1, key2, key3) { mutableStateOf(init()) }

@Composable
inline fun <T> rememberState(vararg keys: Any?, crossinline init: () -> T) = remember(*keys) { mutableStateOf(init()) }

@Composable
inline fun <T> rememberRefState(crossinline init: () -> T) = remember { mutableStateOf(init(), referentialEqualityPolicy()) }

@Composable
inline fun <T> rememberRefState(key1: Any?, crossinline init: () -> T) = remember(key1) { mutableStateOf(init(), referentialEqualityPolicy()) }

@Composable
inline fun <T> rememberRefState(key1: Any?, key2: Any?, crossinline init: () -> T) = remember(key1, key2) { mutableStateOf(init(), referentialEqualityPolicy()) }

@Composable
inline fun <T> rememberRefState(key1: Any?, key2: Any?, key3: Any?, crossinline init: () -> T) = remember(key1, key2, key3) { mutableStateOf(init(), referentialEqualityPolicy()) }

@Composable
inline fun <T> rememberRefState(vararg keys: Any?, crossinline init: () -> T) = remember(*keys) { mutableStateOf(init(), referentialEqualityPolicy()) }

@Composable
inline fun rememberFalse(vararg keys: Any?) = remember(*keys) { mutableStateOf(false) }

@Composable
inline fun rememberTrue(vararg keys: Any?) = remember(*keys) { mutableStateOf(true) }

@Composable
inline fun <T> rememberNull(vararg keys: Any?) = remember(*keys) { mutableStateOf<T?>(null) }

@Composable
inline fun <T> rememberRefNull(vararg keys: Any?) = remember(*keys) { mutableStateOf<T?>(null, referentialEqualityPolicy()) }

@Composable
inline fun rememberValueState(value: Int, vararg keys: Any?) = remember(*keys) { mutableIntStateOf(value) }

@Composable
inline fun rememberIntState(vararg keys: Any?, crossinline init: () -> Int) = remember(*keys) { mutableIntStateOf(init()) }

@Composable
inline fun rememberValueState(value: Long, vararg keys: Any?) = remember(*keys) { mutableLongStateOf(value) }

@Composable
inline fun rememberLongState(vararg keys: Any?, crossinline init: () -> Long) = remember(*keys) { mutableLongStateOf(init()) }

@Composable
inline fun rememberValueState(value: Float, vararg keys: Any?) = remember(*keys) { mutableFloatStateOf(value) }

@Composable
inline fun rememberFloatState(vararg keys: Any?, crossinline init: () -> Float) = remember(*keys) { mutableFloatStateOf(init()) }

@Composable
inline fun rememberValueState(value: Double, vararg keys: Any?) = remember(*keys) { mutableDoubleStateOf(value) }

@Composable
inline fun rememberDoubleState(vararg keys: Any?, crossinline init: () -> Double) = remember(*keys) { mutableDoubleStateOf(init()) }

@Composable
fun <T> rememberDerivedState(calculation: () -> T) = remember { derivedStateOf(calculation) }

@Composable
fun <T> rememberDerivedState(key1: Any?, calculation: () -> T) = remember(key1) { derivedStateOf(calculation) }

@Composable
fun <T> rememberDerivedState(key1: Any?, key2: Any?, calculation: () -> T) = remember(key1, key2) { derivedStateOf(calculation) }

@Composable
fun <T> rememberDerivedState(key1: Any?, key2: Any?, key3: Any?, calculation: () -> T) = remember(key1, key2, key3) { derivedStateOf(calculation) }

@Composable
fun <T> rememberDerivedState(vararg keys: Any?, calculation: () -> T) = remember(*keys) { derivedStateOf(calculation) }
