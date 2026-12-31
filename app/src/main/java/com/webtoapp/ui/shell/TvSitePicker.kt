package com.webtoapp.ui.shell

import com.webtoapp.ui.design.WtaSearchField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.MultiWebSiteShellConfig
import com.webtoapp.ui.design.WtaAlertDialog
import com.webtoapp.ui.design.WtaRadius
import com.webtoapp.ui.design.WtaSelectableRow

@Composable
internal fun TvSitePicker(
    enabled: Boolean,
    sites: List<MultiWebSiteShellConfig>,
    selectedId: String?,
    onSelect: (MultiWebSiteShellConfig) -> Unit
) {
    if (!enabled || sites.size < 2) return
    val activity = LocalContext.current as? ShellActivity ?: return
    var visible by remember { mutableStateOf(false) }
    DisposableEffect(activity) {
        val showPicker: () -> Unit = { visible = true }
        activity.onTvSitePickerRequested = showPicker
        onDispose {
            if (activity.onTvSitePickerRequested === showPicker) activity.onTvSitePickerRequested = null
        }
    }
    if (!visible) return

    var query by rememberSaveable { mutableStateOf("") }
    val matches = remember(sites, query) {
        val term = query.trim()
        sites.filter { it.name.contains(term, true) || it.url.contains(term, true) }
    }
    val activeIndex = sites.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val activeId = sites[activeIndex].id
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeIndex)
    val initialFocus = remember { FocusRequester() }
    var focusRequested by remember { mutableStateOf(false) }
    WtaAlertDialog(
        title = Strings.multiWebSiteList, icon = Icons.Outlined.Language,
        onDismissRequest = { visible = false },
        confirmButton = {
            TextButton(onClick = { visible = false }) { Text(Strings.btnCancel) }
        },
        content = {
            if (sites.size > 7 || query.isNotEmpty()) {
                WtaSearchField(query, { query = it; listState.requestScrollToItem(0) },
                    placeholder = Strings.multiWebSearchSites)
            }
            if (matches.isEmpty()) Text(Strings.multiWebSearchEmpty, Modifier.padding(12.dp))
            LazyColumn(state = listState, modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(matches, key = { it.id }) { site ->
                    var focused by remember { mutableStateOf(false) }
                    val focus = if (site.id == activeId) Modifier.focusRequester(initialFocus) else Modifier
                    if (site.id == activeId && !focusRequested && query.isEmpty()) {
                        LaunchedEffect(initialFocus) {
                            initialFocus.requestFocus()
                            focusRequested = true
                        }
                    }
                    val fill by animateColorAsState(
                        if (focused) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        MaterialTheme.motionScheme.fastEffectsSpec(), label = "tvSiteFocus"
                    )
                    WtaSelectableRow(
                        title = site.name.ifBlank { site.url },
                        selected = site.id == selectedId,
                        onClick = {
                            visible = false
                            onSelect(site)
                        },
                        modifier = focus.onFocusChanged { focused = it.isFocused }
                            .background(fill, MaterialTheme.shapes.large),
                        accent = if (focused) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    )
}
