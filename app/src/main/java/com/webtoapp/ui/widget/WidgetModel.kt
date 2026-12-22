package com.webtoapp.ui.widget

import androidx.annotation.Keep
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

@Keep
internal data class Region(
    val x: Float = 0f,
    val y: Float = 0f,
    val width: Float = 1f,
    val height: Float = 1f
) {
    val right get() = x + width
    val bottom get() = y + height

    fun contains(u: Float, v: Float) = u in x..right && v in y..bottom

    fun moved(dx: Float, dy: Float) = copy(
        x = (x + dx).coerceIn(0f, 1f - width),
        y = (y + dy).coerceIn(0f, 1f - height)
    )

    fun resized(dx: Float, dy: Float) = copy(
        width = (width + dx).coerceIn(min(.06f, 1f - x), 1f - x),
        height = (height + dy).coerceIn(min(.06f, 1f - y), 1f - y)
    )

    companion object {
        fun between(x1: Float, y1: Float, x2: Float, y2: Float): Region {
            val left = min(x1, x2).coerceIn(0f, .98f)
            val top = min(y1, y2).coerceIn(0f, .98f)
            return Region(left, top, max(x1, x2).coerceIn(left + .02f, 1f) - left,
                max(y1, y2).coerceIn(top + .02f, 1f) - top)
        }
    }
}

@Keep
internal enum class SourceKind { WEB, HTML, IMAGE, TEMPLATE }

@Keep
internal data class WidgetLayer(
    val id: String = UUID.randomUUID().toString(),
    val kind: SourceKind,
    val url: String = "",
    val viewportWidth: Int = 0,
    val viewportHeight: Int = 0,
    val scrollX: Int = 0,
    val scrollY: Int = 0,
    val crop: Region = Region(),
    val frame: Region = Region(),
    val opacity: Float = 1f,
    val fill: Boolean = false,
    val template: TemplateOptions? = null
) {
    val browserSource get() = kind == SourceKind.WEB || kind == SourceKind.HTML
    val dynamic get() = browserSource || (template != null && template.type != TemplateType.NOTE)
}

@Keep
internal data class DesktopCard(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val layers: List<WidgetLayer> = emptyList(),
    val ratio: Float = 2f,
    val background: String = "#121212",
    val alpha: Float = 1f,
    val radius: Float = .1f,
    val minutes: Int = 30,
    val waitSeconds: Int = 2,
    val lastUpdate: Long = 0,
    val failed: Boolean = false
) {
    val dynamic get() = layers.any { it.dynamic }
    val hasBrowser get() = layers.any { it.browserSource }
    val habit get() = layers.singleOrNull()?.takeIf { it.template?.type == TemplateType.HABIT }

    fun addLayer(layer: WidgetLayer): DesktopCard {
        val combined = copy(layers = layers + layer)
        return when {
            layers.isEmpty() -> combined
            layers.size == 1 && layers.first().template != null && layers.first().frame == Region() && ratio == 2f ->
                combined.copy(ratio = 1f).arrange(1)
            arrange(if (layers.size > 2) 2 else 1) == this -> combined.arrange(if (combined.layers.size > 2) 2 else 1)
            else -> combined.change(layer.copy(frame = Region(.25f, .25f, .5f, .5f)))
        }
    }

    fun due(now: Long) = dynamic && minutes > 0 &&
        (now < lastUpdate || now - lastUpdate >= minutes * 60000L)

    fun change(layer: WidgetLayer) = copy(layers = layers.map { if (it.id == layer.id) layer else it })

    fun arrange(columns: Int): DesktopCard {
        require(columns > 0)
        if (layers.isEmpty()) return this
        val rows = (layers.size + columns - 1) / columns
        return copy(layers = layers.mapIndexed { index, layer ->
            val count = min(columns, layers.size - index / columns * columns)
            layer.copy(frame = Region((index % columns).toFloat() / count, (index / columns).toFloat() / rows,
                1f / count, 1f / rows))
        })
    }
}
