package com.webtoapp.core.sample

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.webtoapp.ui.appearance.AppearanceStore
import com.webtoapp.ui.appearance.appearanceColors
import com.webtoapp.ui.appearance.hex
import com.webtoapp.util.sha256
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class SampleColors(scheme: ColorScheme, dark: Boolean) {
    val variables = with(scheme) {
        fun tone(weight: Float): Color = lerp(surface, primary, weight)
        val properties = mapOf(
            "paper" to background,
            "card" to surface,
            "inset" to surfaceVariant,
            "line" to outlineVariant,
            "outline" to outline,
            "ink" to onSurface,
            "muted" to onSurfaceVariant,
            "primary" to primary,
            "on-primary" to onPrimary,
            "container" to primaryContainer,
            "on-container" to onPrimaryContainer,
            "secondary-container" to secondaryContainer,
            "error" to errorContainer,
            "on-error" to onErrorContainer,
            "inverse" to inverseSurface,
            "on-inverse" to inverseOnSurface,
            "scrim" to scrim,
            "wash" to tone(.11f),
            "track" to tone(.25f),
            "mid" to tone(.48f),
            "strong" to tone(.76f)
        )
        buildString {
            append(":root{color-scheme:")
            append(if (dark) "dark;" else "light;")
            properties.forEach { (name, color) -> append("--$name:${color.hex()};") }
            append("--action-edge:${onPrimaryContainer.hex()}29;}")
        }
    }
    val head = """<meta name="theme-color" content="${scheme.background.hex()}"><style id="webtoapp-sample-colors">$variables</style>"""

    private fun update(context: Context, file: File) {
        val html = file.readText()
        val block = colorBlock.find(html)
        val updated = when {
            block == null -> SamplePage.upgradeV7(context, html, this) ?: return
            else -> {
                val refreshed = html.replaceRange(block.range, head)
                if (block.value.contains("--action-edge:")) refreshed else upgradeButtonStyles(context, refreshed)
            }
        }
        replace(file, html, updated)
    }

    private fun replace(file: File, html: String, updated: String) {
        if (updated == html) return
        val temp = File.createTempFile("sample-colors", ".tmp", file.parentFile)
        try {
            temp.writeText(updated)
            if (file.readText() != html) return
            if (!temp.renameTo(file)) throw IOException("Cannot update sample colors in $file")
        } finally {
            temp.delete()
        }
    }

    companion object {
        private const val V8_STYLESHEET = "c96d76240d35c999708071b85fff5d67aba78219d91ea156a02f1abb58ba7df6"

        private fun upgradeButtonStyles(context: Context, html: String): String {
            val css = html.substringAfter("<style>", "").substringBefore("</style>")
            if (css.sha256() != V8_STYLESHEET) return html
            return html.replaceFirst(css, context.readSampleUi("sample.css"))
        }

        private val colorBlock = Regex(
            """<meta name="theme-color" content="#[a-fA-F0-9]{6}"><style id="webtoapp-sample-colors">[^<]+</style>"""
        )
        private val paths = listOf(
            "index.html", "dist/index.html", "archives/index.html", "sample.html",
            "wp-content/themes/flavor-blog/page.html",
            "wp-content/themes/flavor-shop/page.html",
            "wp-content/themes/flavor-portfolio/page.html"
        )

        private fun pages(directory: File) = paths.asSequence().map { File(directory, it) }.filter { file ->
            file.isFile && file.canRead() && file.canonicalFile.startsWith(directory.canonicalFile) &&
                file.bufferedReader().use { reader ->
                    val prefix = CharArray(2048)
                    val size = reader.read(prefix)
                    if (size <= 0) return@use false
                    val header = String(prefix, 0, size)
                    colorBlock.containsMatchIn(header) ||
                        (header.contains("""<meta name="theme-color" content="#ecede7">""") &&
                            header.contains("<style>:root {") && file.length() < 128 * 1024)
                }
        }

        suspend fun current(context: Context): SampleColors {
            val appearance = AppearanceStore(context).settings.first()
            val colors = context.appearanceColors(appearance.key, appearance.tint)
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val dark = appearance.darkMode.isDark(mode == Configuration.UI_MODE_NIGHT_YES)
            return SampleColors(if (dark) colors.dark else colors.light, dark)
        }

        suspend fun refresh(context: Context, directory: File) = withContext(Dispatchers.IO) {
            if (!directory.isDirectory || !directory.canonicalFile.startsWith(context.filesDir.canonicalFile)) return@withContext
            val root = directory.canonicalFile
            val files = pages(root).toList()
            val legacy = LegacySamplePage.find(context, root, files)
            if (files.isNotEmpty() || legacy.isNotEmpty()) {
                val colors = current(context)
                files.forEach { colors.update(context, it) }
                if (legacy.isNotEmpty()) {
                    val css = context.readSampleUi("sample-v6.css")
                    legacy.forEach { colors.replace(it.file, it.source, it.render(colors, css)) }
                }
            }
        }
    }
}
