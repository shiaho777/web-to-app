package com.webtoapp.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.agent.components.MarkdownText
import com.webtoapp.util.isAllowedUrlScheme
import com.webtoapp.util.openUrl
import com.webtoapp.util.toast

@Composable
fun ReleaseNotesMarkdown(text: String) {
    val context = LocalContext.current
    val links = remember(context) {
        object : UriHandler {
            override fun openUri(uri: String) {
                if (isAllowedUrlScheme(uri, setOf("https", "http"))) {
                    context.openUrl(uri)
                } else {
                    context.toast(Strings.cannotOpenLink)
                }
            }
        }
    }
    CompositionLocalProvider(LocalUriHandler provides links) {
        MarkdownText(text = text, color = MaterialTheme.colorScheme.onSurface)
    }
}
