package com.webtoapp.core.lightentry

import java.util.UUID

internal object EntryIdentity {
    private const val PREFIX = "com.w2a.entry.p"
    private val format = Regex("[0-9a-f]{32}")

    fun newId(): String = UUID.randomUUID().toString().replace("-", "")

    fun validId(value: String?): String? = value?.takeIf(format::matches)

    fun packageFor(id: String): String = PREFIX + requireNotNull(validId(id))

    fun projectFor(caller: String?): String? =
        caller?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.let(::validId)
}
