package com.webtoapp.data.repository

import com.webtoapp.data.model.SharedBrowserSettings
import com.webtoapp.data.model.NotificationAccess
import android.content.Context
import com.webtoapp.core.apkbuilder.BuildMetadataWriter
import com.webtoapp.core.host.files.EditorScriptFiles
import com.webtoapp.core.script.UserScriptStorage
import com.webtoapp.core.host.html.HtmlHistory
import com.webtoapp.core.host.files.ProjectCopyFiles
import com.webtoapp.data.home.ProjectNames
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.WebAppDao
import com.webtoapp.data.dao.WebAppStartupCandidate
import com.webtoapp.data.dao.WebAppSummary
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class WebAppRepository(
    private val webAppDao: WebAppDao,
    private val context: Context? = null
) {

    val allWebApps: Flow<List<WebApp>> = webAppDao.getAllWebApps()

    val httpWebApps: Flow<List<WebAppStartupCandidate>> = webAppDao.getHttpWebApps()

    val allWebAppSummaries: Flow<List<WebAppSummary>> = webAppDao.getAllWebAppSummaries()

    suspend fun getStartupCandidatesWithoutIcons(
        appType: AppType = AppType.WEB,
        limit: Int = 5,
    ): List<WebAppStartupCandidate> = webAppDao.getStartupCandidatesWithoutIcons(appType, limit)

    fun getWebAppById(id: Long): Flow<WebApp?> = webAppDao.getWebAppByIdFlow(id)

    suspend fun getWebApp(id: Long): WebApp? = webAppDao.getWebAppById(id)

    private fun newPackageName() = "com.w2a.p" + UUID.randomUUID().toString().replace("-", "")

    private fun WebApp.withProjectIdentity(): WebApp {
        val identity = com.webtoapp.core.lightentry.EntryIdentity.validId(entryId)
        val published = apkExportConfig?.publishedPerAppSigning?.packageName
            ?.takeIf { apkExportConfig.customPackageName.isNullOrBlank() }
        return copy(
            packageName = packageName ?: published ?: newPackageName(),
            entryId = identity ?: com.webtoapp.core.lightentry.EntryIdentity.newId(),
            entrySigner = entrySigner.takeIf { identity != null }
        )
    }

    internal suspend fun insertProject(webApp: WebApp): WebApp {
        val candidate = webApp.withProjectIdentity()
        val project = if (webAppDao.entryMatches(candidate.entryId).isEmpty()) candidate
            else candidate.copy(entryId = com.webtoapp.core.lightentry.EntryIdentity.newId(), entrySigner = null)
        return project.copy(id = webAppDao.insert(project))
    }

    fun entryProjects() = webAppDao.entryProjects()

    internal suspend fun scriptSources() = webAppDao.scriptSources(UserScriptStorage.FILE_REF_PREFIX)

    internal suspend fun usesIcon(path: String) = webAppDao.usesIcon(path)

    internal suspend fun usesSplash(path: String) = webAppDao.splashConfigs().any { it?.mediaPath == path }

    suspend fun entryMatches(entryId: String) = webAppDao.entryMatches(entryId)

    suspend fun pinEntrySigner(app: WebApp, signer: String) =
        webAppDao.pinEntrySigner(app.id, app.entryId, signer) == 1

    suspend fun createWebApp(webApp: WebApp): Long = insertProject(webApp).id

    internal suspend fun insertEditorApp(draft: WebApp, prepare: (WebApp) -> WebApp): WebApp =
        webAppDao.insertEditorApp(draft.withProjectIdentity(), prepare)

    suspend fun updateBuildOptions(
        id: Long,
        options: ApkExportConfig?,
        access: NotificationAccess? = null,
        browserSettings: SharedBrowserSettings? = null
    ) {
        webAppDao.updateBuildOptions(id, options, access, browserSettings)
    }

    suspend fun updateWebApp(webApp: WebApp) {
        updateWebAppIfPresent(webApp)
    }

    suspend fun updateWebAppIfPresent(webApp: WebApp): Boolean {
        val current = if (context != null && webApp.packageName == null) {
            webAppDao.getWebAppById(webApp.id)
        } else null
        val formerAutoPackageName = if (context != null && current != null && current.name != webApp.name) {
            withContext(Dispatchers.IO) { BuildMetadataWriter.findLegacyAutomaticPackageName(context, current) }
        } else null
        return webAppDao.updatePreservingPublishedIdentity(
            webApp.copy(updatedAt = System.currentTimeMillis()),
            formerAutoPackageName
        )
    }

    internal suspend fun deleteReviewedProjects(reviewed: List<WebAppSummary>): List<WebApp> =
        webAppDao.deleteReviewedProjects(reviewed).also { removeProjectData(it) }

    private suspend fun removeProjectData(apps: List<WebApp>) {
        val storage = context ?: return
        withContext(NonCancellable + Dispatchers.IO) {
            for (app in apps) {
                if (app.appType == AppType.HTML) {
                    HtmlHistory.lock.withLock { HtmlHistory(storage, app).clear() }
                }
                val owner = com.webtoapp.core.engine.LoginOwner.project(app.id, app.createdAt) ?: continue
                com.webtoapp.core.engine.GeckoLoginVault(storage, owner).clear()
            }
        }
    }

    suspend fun deleteWebApp(webApp: WebApp) {
        webAppDao.delete(webApp)
        removeProjectData(listOf(webApp))
    }

    suspend fun deleteWebAppById(id: Long) {
        val removed = if (context != null) getWebApp(id) else null
        webAppDao.deleteById(id)
        removed?.let { removeProjectData(listOf(it)) }
    }

    suspend fun activateWebApp(id: Long) {
        webAppDao.updateActivationStatus(id, true)
    }

    suspend fun deactivateWebApp(id: Long) {
        webAppDao.updateActivationStatus(id, false)
    }

    fun searchWebApps(query: String): Flow<List<WebApp>> = webAppDao.searchWebApps(query)

    suspend fun getWebAppCount(): Int = webAppDao.getCount()

    suspend fun getAllUrls(): List<String> = webAppDao.getAllUrls()

    suspend fun upgradeLegacyRemoteHttpWebUrls(updatedAt: Long = System.currentTimeMillis()): Int {
        return webAppDao.upgradeRemoteHttpUrls(
            appType = AppType.WEB,
            updatedAt = updatedAt,
        )
    }

    suspend fun createWebApps(webApps: List<WebApp>): List<Long> {
        if (webApps.isEmpty()) return emptyList()
        return webAppDao.insertAll(webApps.map { it.copy(entryId = "", entrySigner = null).withProjectIdentity() })
    }

    suspend fun updateWebApps(webApps: List<WebApp>) {
        if (webApps.isEmpty()) return
        val now = System.currentTimeMillis()
        val updatedApps = webApps.map { it.copy(updatedAt = now) }
        webAppDao.updateAll(updatedApps)
    }

    suspend fun deleteWebApps(webApps: List<WebApp>) {
        if (webApps.isEmpty()) return
        webAppDao.deleteAll(webApps)
        removeProjectData(webApps)
    }

    suspend fun deleteWebAppsByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        val removed = if (context != null) getWebApps(ids) else emptyList()
        webAppDao.deleteByIds(ids)
        removeProjectData(removed)
    }

    suspend fun activateWebApps(ids: List<Long>) {
        if (ids.isEmpty()) return
        webAppDao.updateActivationStatusBatch(ids, true)
    }

    suspend fun deactivateWebApps(ids: List<Long>) {
        if (ids.isEmpty()) return
        webAppDao.updateActivationStatusBatch(ids, false)
    }

    suspend fun getWebApps(ids: List<Long>): List<WebApp> {
        if (ids.isEmpty()) return emptyList()
        return webAppDao.getWebAppsByIds(ids)
    }

    private val projectNamesLock = Mutex()

    private suspend fun availableNames(except: Long? = null): ProjectNames =
        ProjectNames(webAppDao.projectNames(except))

    suspend fun renameWebApp(id: Long, newName: String): Boolean = withContext(Dispatchers.IO) {
        projectNamesLock.withLock {
            val app = webAppDao.getWebAppById(id) ?: return@withLock false
            val name = newName.trim()
            if (name == app.name) return@withLock true
            require(name.isNotEmpty()) { Strings.pleaseEnterAppName }
            require(!availableNames(id).conflicts(name)) { Strings.projectNameConflict }
            val packageName = context?.let { BuildMetadataWriter.findLegacyAutomaticPackageName(it, app) }
            if (webAppDao.renameProject(id, app.name, name, packageName, System.currentTimeMillis()) != 1) {
                throw IOException(Strings.projectCopySourceUnavailable)
            }
            true
        }
    }

    suspend fun duplicateWebApp(
        id: Long,
        newName: String? = null,
        onProgress: (Long) -> Unit = {}
    ): Long? = withContext(Dispatchers.IO) {
        val original = webAppDao.getWebAppById(id) ?: return@withContext null
        val files = ProjectCopyFiles(context, onProgress)
        val scripts = context?.let { EditorScriptFiles(it, null) }
        var committed = false
        try {
            val requested = newName?.trim()
            if (requested != null) {
                require(requested.isNotEmpty()) { Strings.pleaseEnterAppName }
                require(!availableNames().conflicts(requested)) { Strings.projectNameConflict }
            }
            val snapshot = files.prepare(original)
            projectNamesLock.withLock {
                val names = availableNames()
                val name = requested ?: names.suggestion(original.name, Strings.copySuffix)
                require(!names.conflicts(name)) { Strings.projectNameConflict }
                val now = System.currentTimeMillis()
                val copy = snapshot.copy(
                    id = 0,
                    name = name,
                    createdAt = now,
                    updatedAt = now,
                    isActivated = false,
                    entryId = com.webtoapp.core.lightentry.EntryIdentity.newId(),
                    entrySigner = null,
                    packageName = newPackageName(),
                    apkExportConfig = original.apkExportConfig?.copy(
                        customPackageName = null,
                        publishedPerAppSigning = null
                    ),
                    homeSortIndex = 0
                )
                currentCoroutineContext().ensureActive()
                withContext(NonCancellable) {
                    val inserted = webAppDao.insertProjectCopy(original, copy) { scripts?.prepare(it) ?: it }
                        ?: throw IOException(Strings.projectCopySourceUnavailable)
                    committed = true
                    inserted
                }
            }
        } finally {
            if (!committed) {
                scripts?.discard()
                files.discard()
            }
        }
    }

    fun getActivatedWebApps(): Flow<List<WebApp>> = webAppDao.getActivatedWebApps()

    fun getRecentWebApps(limit: Int = 10): Flow<List<WebApp>> = webAppDao.getRecentWebApps(limit)

    suspend fun isNameExists(name: String, excludeId: Long? = null): Boolean {
        return webAppDao.countByName(name, excludeId ?: -1) > 0
    }

    suspend fun clearCategoryId(categoryId: Long) {
        webAppDao.clearCategoryId(categoryId)
    }

    suspend fun setHomeSortOrder(idsInOrder: List<Long>) {
        if (idsInOrder.isEmpty()) return
        webAppDao.setHomeSortOrder(idsInOrder)
    }
}
