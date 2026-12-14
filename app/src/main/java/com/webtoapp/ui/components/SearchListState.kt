package com.webtoapp.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key

@Composable
internal fun rememberSearchListState(query: String): LazyListState {
    val browsing = rememberLazyListState()
    val term = query.trim()
    return if (term.isEmpty()) browsing else key(term) { rememberLazyListState() }
}
