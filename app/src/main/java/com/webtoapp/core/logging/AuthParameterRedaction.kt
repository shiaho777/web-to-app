package com.webtoapp.core.logging

import java.net.URLDecoder

private val authParameters = setOf(
    "code", "state", "session_state", "access_token", "refresh_token", "id_token",
    "token", "code_verifier", "client_secret"
)

private val parameter = Regex("""[?&#]([a-zA-Z0-9_%]{1,48})=[^&#\s]*""")

internal fun redactAuthParameters(text: String): String {
    if ('=' !in text || ('?' !in text && '#' !in text && '&' !in text)) return text
    return parameter.replace(text) { match ->
        val name = match.groups[1]!!.value
        val key = if ('%' !in name) name else try {
            URLDecoder.decode(name, "UTF-8")
        } catch (_: IllegalArgumentException) {
            name
        }
        if (key.lowercase() in authParameters) match.value.substringBefore('=') + "=[redacted]"
        else match.value
    }
}
