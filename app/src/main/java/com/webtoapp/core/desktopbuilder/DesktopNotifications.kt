package com.webtoapp.core.desktopbuilder

internal data class DesktopInputs(
    val googleId: String = "",
    val googleSecret: String = ""
) {
    override fun toString() = "DesktopInputs"
    fun validGoogle() = googleId.matches(Regex("[a-zA-Z0-9-]+[.]apps[.]googleusercontent[.]com"))
}
