package love.yinlin.compose.ui.layout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import love.yinlin.compose.extension.rememberDerivedState
import love.yinlin.compose.ui.container.itemKey

@Composable
fun <T> PaginationColumn(
    items: List<T>,
    modifier: Modifier = Modifier,
    key: ((T) -> Any)? = null,
    state: LazyListState = rememberLazyListState(),
    canRefresh: Boolean = true,
    canLoading: Boolean = false,
    onRefresh: (suspend () -> Unit)? = null,
    onLoading: (suspend () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues.Zero,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    header: (@Composable LazyItemScope.() -> Unit)? = null,
    itemDivider: (@Composable () -> Unit)? = null,
    itemContent: @Composable LazyItemScope.(T) -> Unit
) {
    val internalCanRefresh = rememberDerivedState(canRefresh) {
        canRefresh && state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0
    }
    val internalCanLoading = rememberDerivedState(canLoading) {
        canLoading && !state.canScrollForward
    }

    PullLayout(
        canRefresh = internalCanRefresh,
        canLoading = internalCanLoading,
        onRefresh = onRefresh,
        onLoading = onLoading,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = state,
            contentPadding = contentPadding,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
        ) {
            if (header != null) {
                itemKey("Header") {
                    header()
                }
            }

            itemsIndexed(
                items = items,
                key = key?.let { { _, item -> it(item) } }
            ) { index, item ->
                itemContent(item)
                if (itemDivider != null && index != items.lastIndex) itemDivider()
            }
        }
    }
}
