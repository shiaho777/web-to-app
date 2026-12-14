package com.webtoapp.ui.theme

import androidx.compose.ui.graphics.Color

internal object GitHubColors {
    val Light = Color(0xFFE6EDF3)
    val Dark = Color(0xFF24292F)
    val Star = Color(0xFFE8A33D)

    fun language(name: String): Color = when (name) {
        "Kotlin" -> Color(0xFFA97BFF)
        "Java" -> Color(0xFFB07219)
        "Python" -> Color(0xFF3572A5)
        "JavaScript" -> Color(0xFFF1E05A)
        "TypeScript" -> Color(0xFF3178C6)
        "Go" -> Color(0xFF00ADD8)
        "C++" -> Color(0xFFF34B7D)
        "C" -> Color(0xFF555555)
        "C#" -> Color(0xFF178600)
        "HTML" -> Color(0xFFE34C26)
        "CSS" -> Color(0xFF563D7C)
        "Shell" -> Color(0xFF89E051)
        "Swift" -> Color(0xFFF05138)
        "Rust" -> Color(0xFFDEA584)
        "Dart" -> Color(0xFF00B4AB)
        "Ruby" -> Color(0xFF701516)
        "PHP" -> Color(0xFF4F5D95)
        "Vue" -> Color(0xFF41B883)
        "Objective-C" -> Color(0xFF438EFF)
        "Scala" -> Color(0xFFC22D40)
        "Lua" -> Color(0xFF000080)
        "R" -> Color(0xFF198CE7)
        "Dockerfile" -> Color(0xFF384D54)
        "Makefile" -> Color(0xFF427819)
        "Jupyter Notebook" -> Color(0xFFDA5B0B)
        else -> Color(0xFF8B949E)
    }
}
