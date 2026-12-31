@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.webtoapp.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.WtaBadge
import com.webtoapp.ui.design.WtaFullEmptyState
import com.webtoapp.ui.design.WtaScreen
import com.webtoapp.ui.shared.GalleryVideoTitle
import com.webtoapp.ui.shared.GalleryWatchHistory
import com.webtoapp.ui.shared.galleryMatchesSearch
import com.webtoapp.ui.shared.mediaClock
import java.text.DateFormat
import java.util.Date

internal data class GalleryEntry(
    val id: String,
    val title: String,
    val createdAt: Long,
    val video: Boolean,
    val duration: Long
)

@Composable
internal fun GalleryCollection(
    entries: List<GalleryEntry>,
    mode: String,
    columns: Int,
    history: GalleryWatchHistory,
    onBack: () -> Unit,
    onItemClick: (Int, Boolean) -> Unit,
    thumbnail: @Composable (Int, String?) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(entries, query) {
        entries.indices.filter { query.isBlank() || galleryMatchesSearch(entries[it].title, query) }
    }
    val watched by history.latestEntry.collectAsState()
    val resumeIndex = remember(entries, watched?.videoId) {
        entries.indexOfFirst { it.video && it.id == watched?.videoId }
    }
    val grid = rememberLazyGridState()
    val list = rememberLazyListState()
    val focus = LocalFocusManager.current
    fun open(index: Int, resume: Boolean = false) {
        focus.clearFocus()
        onItemClick(index, resume)
    }
    val colors = MaterialTheme.colorScheme
    WtaScreen(
        title = Strings.galleryApp,
        onBack = onBack,
        actions = {
            val count = if (query.isBlank()) entries.size.toString() else "${matches.size} / ${entries.size}"
            WtaBadge(count, Modifier.padding(end = 16.dp), containerColor = colors.surfaceContainerHigh)
        }
    ) {
        Column(Modifier.fillMaxSize().imePadding()) {
            if (entries.isNotEmpty()) {
                GallerySearchField(query, {
                    query = it
                    if (mode == "LIST" || mode == "TIMELINE") list.requestScrollToItem(0)
                    else grid.requestScrollToItem(0)
                })
                if (query.isBlank() && resumeIndex >= 0) {
                    watched?.let { GalleryContinueWatching(it) { open(resumeIndex, true) } }
                }
            }
            if (matches.isEmpty()) {
                WtaFullEmptyState(
                    title = if (entries.isEmpty()) Strings.galleryEmpty else Strings.noSearchResults,
                    icon = if (entries.isEmpty()) Icons.Outlined.Image else Icons.Outlined.SearchOff
                )
            } else if (mode == "LIST" || mode == "TIMELINE") {
                val locale = Strings.lang.locale
                val groups = remember(entries, mode, matches, locale) {
                    val date = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
                    matches.groupBy { index ->
                        val stamp = entries[index].createdAt
                        if (mode == "TIMELINE" && stamp > 0) date.format(Date(stamp)) else ""
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = list,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    groups.forEach { (day, indices) ->
                        if (day.isNotEmpty()) {
                            item(key = "day-$day", contentType = "day") {
                                Text(day, Modifier.animateItem().padding(start = 8.dp, top = 12.dp, bottom = 6.dp),
                                    color = colors.primary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        items(indices.size, key = { indices[it] }) { position ->
                            val index = indices[position]
                            val entry = entries[index]
                            ListItem(
                                onClick = { open(index) },
                                modifier = Modifier.animateItem(),
                                shapes = ListItemDefaults.segmentedShapes(position, indices.size),
                                colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
                                leadingContent = {
                                    Box(Modifier.size(60.dp).clip(MaterialTheme.shapes.medium)
                                        .background(colors.surfaceContainerHigh)) {
                                        thumbnail(index, null)
                                        if (entry.video) GalleryPlayMark()
                                    }
                                },
                                trailingContent = if (entry.video && entry.duration > 0) ({
                                    Text(mediaClock(entry.duration),
                                        style = MaterialTheme.typography.labelMedium)
                                }) else null
                            ) {
                                Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns.coerceIn(1, 6)),
                    state = grid,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(matches.size, key = { matches[it] }) { position ->
                        val index = matches[position]
                        val entry = entries[index]
                        Box(Modifier.animateItem().aspectRatio(1f).clip(MaterialTheme.shapes.medium)
                            .background(colors.surfaceContainerHigh).clickable { open(index) }) {
                            thumbnail(index, entry.title.takeUnless { entry.video })
                            if (entry.video) {
                                GalleryPlayMark()
                                GalleryVideoTitle(entry.title)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.GalleryPlayMark() {
    Icon(Icons.Outlined.PlayCircle, null,
        Modifier.align(Alignment.Center).size(26.dp).background(MaterialTheme.colorScheme.inverseSurface, CircleShape),
        tint = MaterialTheme.colorScheme.inverseOnSurface)
}
