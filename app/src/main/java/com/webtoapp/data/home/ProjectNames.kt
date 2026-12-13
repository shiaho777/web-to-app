package com.webtoapp.data.home

import com.webtoapp.util.AppConstants
import java.util.Locale

internal class ProjectNames(names: Iterable<String>) {
    private val occupied = names.mapTo(hashSetOf(), ::outputKey)

    private fun outputKey(name: String) = AppConstants.sanitizeFileName(name.trim()).lowercase(Locale.ROOT)

    fun conflicts(name: String): Boolean = outputKey(name) in occupied

    fun suggestion(source: String, suffix: String): String {
        var index = 1
        while (true) {
            val end = if (index == 1) suffix else "$suffix $index"
            val prefix = source.trim().take((50 - end.length).coerceAtLeast(0)).trimEnd()
                .dropLastWhile { it.isHighSurrogate() }
            val candidate = prefix + end
            if (!conflicts(candidate)) return candidate
            index++
        }
    }
}
