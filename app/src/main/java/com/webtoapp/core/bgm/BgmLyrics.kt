package com.webtoapp.core.bgm

import com.webtoapp.data.model.LrcData
import java.util.Locale

internal fun LrcData.toLrcText(): String = buildString {
    title?.let { appendLine("[ti:$it]") }
    artist?.let { appendLine("[ar:$it]") }
    album?.let { appendLine("[al:$it]") }
    appendLine()
    for (line in lines) {
        val time = line.startTime
        val stamp = "[%02d:%02d.%03d]".format(Locale.ROOT, time / 60000, time / 1000 % 60, time % 1000)
        appendLine(stamp + line.text)
        line.translation?.let { appendLine(stamp + it) }
    }
}
