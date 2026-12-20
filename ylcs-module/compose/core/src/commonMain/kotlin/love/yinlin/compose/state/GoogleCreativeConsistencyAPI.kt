package love.yinlin.compose.state

import kotlin.annotation.AnnotationTarget.CLASS
import kotlin.annotation.AnnotationTarget.FUNCTION

/**
 * google的API大概就是这么保持一致的吧 ❤️
 */
@Target(CLASS, FUNCTION)
@MustBeDocumented
@Retention(AnnotationRetention.SOURCE)
annotation class GoogleCreativeConsistencyAPI
