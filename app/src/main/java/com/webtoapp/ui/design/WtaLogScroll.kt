package com.webtoapp.ui.design

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*

@Composable
internal fun FollowLogTail(
    state: LazyListState,
    count: Int,
    last: Any?,
    filter: Any? = null
) {
    var pinned by remember(state, filter) { mutableStateOf(true) }
    LaunchedEffect(state, filter) {
        if (filter != null) {
            state.scrollToItem(0)
            return@LaunchedEffect
        }
        var scrolling = false
        snapshotFlow { state.isScrollInProgress to state.canScrollForward }.collect { (active, more) ->
            if (active || scrolling || !more) pinned = !more
            scrolling = active
        }
    }
    LaunchedEffect(state, filter, count, last) {
        if (count == 0) pinned = true
        if (filter != null || count == 0 || !pinned || state.isScrollInProgress) return@LaunchedEffect
        state.scrollToLogTail(count - 1)
    }
}

internal suspend fun LazyListState.scrollToLogTail(index: Int, animate: Boolean = false) {
    if (index < 0) return
    if (animate) animateScrollToItem(index) else scrollToItem(index)
    val layout = layoutInfo
    val tail = layout.visibleItemsInfo.lastOrNull() ?: return
    val overflow = tail.offset + tail.size + layout.afterContentPadding - layout.viewportEndOffset
    if (tail.index == index && overflow > 0) scrollBy(overflow.toFloat())
}
