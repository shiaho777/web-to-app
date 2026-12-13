package com.webtoapp.core.backup

import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp

internal data class BackupReview(
    val projects: List<Project>,
    val selective: Boolean,
    val sourceBundle: Boolean,
    val exportedAt: Long?
) {
    data class Project(
        val id: Long,
        val name: String,
        val type: AppType,
        val category: String?,
        val address: String?,
        val duplicate: Boolean
    )

    val available = projects.filterNot { it.duplicate }.mapTo(linkedSetOf()) { it.id }
    val duplicateCount = projects.count { it.duplicate }
}

internal class BackupPrompt(
    val review: suspend (BackupReview) -> Set<Long>,
    val password: suspend (Boolean) -> String
)

internal fun DataBackupManager.buildReview(
    data: DataBackupManager.BackupData,
    existing: List<WebApp>,
    sourceBundle: Boolean
): BackupReview {
    val known = existing.mapTo(hashSetOf(), ::backupDedupKey)
    val categories = data.categories.associate { it.id to it.name }
    val selective = data.selectedFileCount != null
    if (selective) {
        check(!sourceBundle && data.appCount == data.apps.size && data.apps.isNotEmpty() &&
            data.selectedFileCount >= 0 && data.apps.map { it.id }.toSet().size == data.apps.size) {
            Strings.backupInvalidFormat
        }
    }
    return BackupReview(
        projects = data.apps.map { app ->
            BackupReview.Project(
                id = app.id,
                name = app.name,
                type = app.appType,
                category = categories[app.categoryId],
                address = app.url.takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) }
                    ?.substringBefore('?')?.substringBefore('#')?.substringAfterLast('@'),
                duplicate = !known.add(backupDedupKey(app))
            )
        },
        selective = selective,
        sourceBundle = sourceBundle,
        exportedAt = data.exportTime.takeIf { it > 0 }
    )
}

internal class RestoreSelection(
    val ids: Set<Long>,
    val duplicateCount: Int,
    private val directories: Set<Pair<String, String>>
) {
    fun includesResource(path: String): Boolean =
        path.removePrefix("resources/").substringAfter('/').substringBefore('_').toLongOrNull() in ids

    fun includesFile(path: String): Boolean {
        val parts = path.removePrefix("local/files/").split('/', limit = 3)
        check(path.startsWith("local/files/") && parts.size == 3) { Strings.backupInvalidFormat }
        return (parts[0] to parts[1]) in directories
    }
}
