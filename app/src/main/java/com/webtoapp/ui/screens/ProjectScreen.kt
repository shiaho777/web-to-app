package com.webtoapp.ui.screens

import com.webtoapp.ui.design.WtaCategoryTabs
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.webtoapp.ui.design.LocalProjectControls
import com.webtoapp.ui.design.WtaScreen

@Composable
internal fun ProjectScreen(
    title: String,
    subtitle: String? = null,
    snackbarHostState: SnackbarHostState? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    titleContent: (@Composable () -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable BoxScope.(PaddingValues) -> Unit
) {
    CompositionLocalProvider(LocalProjectControls provides true) {
        WtaScreen(
            title = title,
            subtitle = subtitle,
            snackbarHostState = snackbarHostState,
            onBack = onBack,
            actions = actions,
            titleContent = titleContent,
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
            content = content
        )
    }
}

@Composable
internal fun ProjectTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    if (labels.isEmpty()) return
    WtaCategoryTabs(labels, selected.coerceIn(labels.indices), onSelect = onSelect)
}
