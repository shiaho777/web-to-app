package com.webtoapp.data.model

data class AppDocumentsConfig(
    val enabled: Boolean = false,
    val title: String = "",
    val writable: Boolean = false,
    val shared: Boolean = true,
    val downloads: Boolean = false,
    val runtimeData: Boolean = false,
    val logs: Boolean = false,
    val grantId: String = if (enabled) java.util.UUID.randomUUID().toString() else ""
) {
    fun withEnabled(value: Boolean): AppDocumentsConfig = when {
        value == enabled -> this
        value -> copy(enabled = true, grantId = java.util.UUID.randomUUID().toString())
        else -> copy(enabled = false, grantId = "")
    }

    fun effective(appType: String): AppDocumentsConfig? {
        if (!enabled) return null
        val data = runtimeData && runtimeProject(appType) != null
        if (!shared && !downloads && !data && !logs) return null
        return copy(
            title = title.trim().filterNot(Char::isISOControl).take(64),
            runtimeData = data,
            writable = writable && (shared || downloads || data)
        )
    }

    companion object {
        fun runtimeProject(appType: String): String? = when (appType) {
            "NODEJS_APP" -> "nodejs_site"
            "PHP_APP" -> "php_app_site"
            "PYTHON_APP" -> "python_app_site"
            "GO_APP" -> "go_app_site"
            else -> null
        }
    }
}

enum class DiagnosticLogMode(val record: Boolean, val readable: Boolean) {
    OFF(false, false), SAVE(true, false), EXISTING(false, true), SAVE_AND_READ(true, true)
}

val ApkExportConfig.diagnosticLogMode: DiagnosticLogMode
    get() = DiagnosticLogMode.entries.first {
        it.record == loggingEnabled && it.readable == (appDocuments.enabled && appDocuments.logs)
    }

fun ApkExportConfig.withDiagnosticLogMode(mode: DiagnosticLogMode): ApkExportConfig = copy(
    loggingEnabled = mode.record,
    appDocuments = if (appDocuments.enabled) appDocuments.copy(logs = mode.readable) else appDocuments
)
