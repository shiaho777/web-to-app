package com.webtoapp.core.agent

import com.webtoapp.data.dao.EntryProject
import com.webtoapp.data.dao.ProjectScriptSources
import com.webtoapp.data.dao.StoredProjectIdentity
import com.webtoapp.data.dao.WebAppDao
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

internal interface AgentTestWebAppDao : WebAppDao {
    override fun entryProjects() = getAllWebApps().map { apps ->
        apps.map { EntryProject(it.id, it.name, it.url, it.appType, it.entryId, it.entrySigner) }
    }

    override suspend fun entryMatches(entryId: String) =
        entryProjects().first().filter { it.entryId == entryId }.take(2)

    override suspend fun storedIdentity(id: Long) = getWebAppById(id)?.let {
        StoredProjectIdentity(it.entryId, it.entrySigner, it.packageName, it.apkExportConfig)
    }

    override suspend fun projectNames(exceptId: Long?) =
        getAllWebApps().first().filterNot { it.id == exceptId }.map { it.name }

    override suspend fun scriptSources(prefix: String) =
        getAllWebApps().first().map { ProjectScriptSources(it.webViewConfig, it.multiWebConfig) }

    override suspend fun usesIcon(path: String) = getAllWebApps().first().any { it.iconPath == path }

    override suspend fun splashConfigs() = getAllWebApps().first().mapNotNull { it.splashConfig }

    override suspend fun renameProject(id: Long, originalName: String, name: String, automaticPackage: String?, now: Long): Int {
        val app = getWebAppById(id) ?: return 0
        if (app.name != originalName || countByName(name, id) != 0) return 0
        update(app.copy(name = name, packageName = app.packageName ?: automaticPackage, updatedAt = now))
        return 1
    }

    override suspend fun pinEntrySigner(id: Long, entryId: String, signer: String): Int {
        val app = getAllWebApps().first().singleOrNull { it.entryId == entryId } ?: return 0
        if (app.id != id || (app.entrySigner != null && app.entrySigner != signer)) return 0
        update(app.copy(entrySigner = signer))
        return 1
    }
}
