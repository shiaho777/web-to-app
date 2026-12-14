package com.webtoapp.data.home

import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.WebApp
import java.util.Locale

enum class AppListSort {
    UPDATED_DESC,
    CREATED_DESC,
    NAME_ASC,
    CUSTOM,
    ;

    companion object {
        fun fromStored(raw: String?): AppListSort =
            entries.firstOrNull { it.name == raw } ?: UPDATED_DESC
    }
}

@JvmName("sortedSummariesForHome")
fun List<WebAppSummary>.sortedForHome(sort: AppListSort): List<WebAppSummary> =
    sortedForHome(
        sort = sort,
        id = { it.id },
        name = { it.name },
        createdAt = { it.createdAt },
        updatedAt = { it.updatedAt },
        homeSortIndex = { it.homeSortIndex },
    )

@JvmName("sortedWebAppsForHome")
fun List<WebApp>.sortedForHome(sort: AppListSort): List<WebApp> =
    sortedForHome(
        sort = sort,
        id = { it.id },
        name = { it.name },
        createdAt = { it.createdAt },
        updatedAt = { it.updatedAt },
        homeSortIndex = { it.homeSortIndex },
    )

fun mergeVisibleOrder(fullOrder: List<Long>, visibleOrder: List<Long>): List<Long> {
    if (visibleOrder.isEmpty() || fullOrder.isEmpty()) return fullOrder
    val inFull = fullOrder.toSet()
    val queue = ArrayDeque(visibleOrder.filter { it in inFull })
    if (queue.isEmpty()) return fullOrder
    val visible = queue.toSet()
    return fullOrder.map { id ->
        if (id in visible && queue.isNotEmpty()) queue.removeFirst() else id
    }
}

internal data class HomeDragSlot(val index: Int, val top: Int, val height: Int)

internal data class HomeDragStep<T>(val order: List<T>, val dragDy: Float)

internal fun <T> stepCustomDrag(
    order: List<T>,
    dragged: HomeDragSlot,
    neighbor: HomeDragSlot,
    dragDy: Float
): HomeDragStep<T>? {
    if (dragDy == 0f || dragged.height <= 0 || neighbor.height <= 0) return null
    val from = dragged.index
    val to = neighbor.index
    if (from !in order.indices || to !in order.indices) return null
    val downward = dragDy > 0f
    if (to - from != (if (downward) 1 else -1)) return null
    val center = dragged.top + dragged.height / 2f + dragDy
    val mid = neighbor.top + neighbor.height / 2f
    val crossed = if (downward) center > mid else center < mid
    if (!crossed) return null
    val delta = if (downward) {
        neighbor.top + neighbor.height - dragged.top - dragged.height
    } else {
        neighbor.top - dragged.top
    }
    val moved = order.toMutableList()
    moved[from] = order[to]
    moved[to] = order[from]
    return HomeDragStep(moved, dragDy - delta)
}

private fun <T> List<T>.sortedForHome(
    sort: AppListSort,
    id: (T) -> Long,
    name: (T) -> String,
    createdAt: (T) -> Long,
    updatedAt: (T) -> Long,
    homeSortIndex: (T) -> Int,
): List<T> {
    val comparator = when (sort) {
        AppListSort.UPDATED_DESC ->
            compareByDescending<T> { updatedAt(it) }.thenByDescending(id)
        AppListSort.CREATED_DESC ->
            compareByDescending<T> { createdAt(it) }.thenByDescending(id)
        AppListSort.NAME_ASC ->
            compareBy<T> { name(it).lowercase(Locale.ROOT) }.thenBy(id)
        AppListSort.CUSTOM ->
            compareBy<T> { homeSortIndex(it) }.thenByDescending(id)
    }
    return sortedWith(comparator)
}
