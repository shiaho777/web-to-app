package com.webtoapp.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.flow.collectLatest

internal class WtaSettingReveal(private val path: List<String>) {
    private val anchors = mutableStateMapOf<BringIntoViewRequester, Int>()
    private val ancestors = path.dropLast(1).toSet()

    fun revealsChildren(title: String): Boolean = title in ancestors

    fun contains(title: String): Boolean = title in path

    fun rank(title: String, groupHeader: Boolean): Int =
        if (groupHeader) path.indexOf(title) else path.lastIndexOf(title)

    fun register(requester: BringIntoViewRequester, rank: Int) {
        if (anchors[requester] != rank) anchors[requester] = rank
    }

    fun unregister(requester: BringIntoViewRequester) {
        anchors.remove(requester)
    }

    fun isBestAnchor(requester: BringIntoViewRequester): Boolean = bestAnchor() == requester

    private fun bestAnchor(): BringIntoViewRequester? = anchors.maxByOrNull { it.value }?.key

    suspend fun followAnchors() {
        var reachedRank = -1
        snapshotFlow { bestAnchor()?.let { it to anchors.getValue(it) } }.collectLatest { anchor ->
            if (anchor != null && anchor.second > reachedRank) {
                withFrameNanos { }
                anchor.first.bringIntoView()
                reachedRank = anchor.second
            }
        }
    }
}

internal val LocalWtaSettingReveal = staticCompositionLocalOf<WtaSettingReveal?> { null }

@Composable
internal fun Modifier.wtaSettingAnchor(title: String, groupHeader: Boolean = false): Modifier {
    val reveal = LocalWtaSettingReveal.current ?: return this
    val rank = reveal.rank(title, groupHeader)
    if (rank < 0) return this
    val requester = remember(reveal, title) { BringIntoViewRequester() }
    DisposableEffect(reveal, requester) {
        onDispose { reveal.unregister(requester) }
    }
    val highlight = if (reveal.isBestAnchor(requester)) {
        Modifier.background(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(WtaRadius.Control)
        )
    } else {
        Modifier
    }
    return then(highlight).bringIntoViewRequester(requester).onGloballyPositioned { coordinates ->
        if (coordinates.size.height > 0) reveal.register(requester, rank)
    }
}

@Composable
internal fun rememberWtaSettingExpansion(title: String, initial: Boolean = false): MutableState<Boolean> {
    val reveal = LocalWtaSettingReveal.current
    val requested = reveal?.contains(title) == true
    val expanded = rememberSaveable(title) { mutableStateOf(initial || requested) }
    if (requested) {
        LaunchedEffect(reveal, title) { expanded.value = true }
    }
    return expanded
}

@Composable
internal fun wtaSettingChildrenVisible(title: String, visible: Boolean): Boolean =
    visible || LocalWtaSettingReveal.current?.revealsChildren(title) == true

@Composable
internal fun wtaSettingRequested(title: String): Boolean = LocalWtaSettingReveal.current?.contains(title) == true
