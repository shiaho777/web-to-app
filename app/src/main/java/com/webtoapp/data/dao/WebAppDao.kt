package com.webtoapp.data.dao

import com.webtoapp.data.model.unifyBrowserContent
import com.webtoapp.data.model.withProjectBrowser
import com.webtoapp.data.model.SharedBrowserSettings
import com.webtoapp.data.model.supportsNotificationDiscovery
import com.webtoapp.data.model.NotificationAccess
import com.webtoapp.data.model.withNotificationAccess
import com.webtoapp.data.model.withSmartNotifications
import com.webtoapp.data.model.withRuntimePermissionsSyncedFromFeatures
import com.webtoapp.data.model.withoutLegacyNotifications
import androidx.room.*
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.SplashConfig
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.model.WebApp
import kotlinx.coroutines.flow.Flow

data class WebAppSummary(
    val id: Long,
    val name: String,
    val url: String,
    val iconPath: String?,
    val appType: AppType,
    val updatedAt: Long,
    val categoryId: Long?,
    val activationEnabled: Boolean,
    val adBlockEnabled: Boolean,
    val announcementEnabled: Boolean,
    val createdAt: Long,
    val homeSortIndex: Int,
)

data class EntryProject(
    val id: Long,
    val name: String,
    val url: String,
    val appType: AppType,
    val entryId: String,
    val entrySigner: String?
)

data class ProjectScriptSources(
    val webViewConfig: WebViewConfig,
    val multiWebConfig: MultiWebConfig?
)

data class StoredProjectIdentity(
    val entryId: String,
    val entrySigner: String?,
    val packageName: String?,
    val apkExportConfig: ApkExportConfig?
)

class ProjectDeletionConflict : IllegalStateException()

data class WebAppStartupCandidate(
    val id: Long,
    val name: String,
    val url: String,
    val updatedAt: Long,
    val appType: AppType = AppType.WEB,
    val multiWebConfig: MultiWebConfig? = null,
)

internal fun ApkExportConfig.withSharedBuildOptions(options: ApkExportConfig) = copy(
    preserveIconShape = options.preserveIconShape,
    performanceOptimization = options.performanceOptimization,
    performanceConfig = options.performanceConfig,
    runtimePermissions = runtimePermissions.copy(
        camera = options.runtimePermissions.camera,
        microphone = options.runtimePermissions.microphone
    ),
    loggingEnabled = options.loggingEnabled,
    isolationConfig = options.isolationConfig,
    backgroundRunEnabled = options.backgroundRunEnabled,
    backgroundRunConfig = options.backgroundRunConfig,
    notificationEnabled = options.notificationEnabled,
    notificationConfig = options.notificationConfig
)

internal fun ApkExportConfig.withBuildOptions(options: ApkExportConfig) = withSharedBuildOptions(options).copy(
    encryptionConfig = options.encryptionConfig,
    androidTvMode = options.androidTvMode,
    appDocuments = options.appDocuments,
    engineType = options.engineType,
    perAppSigningEnabled = options.perAppSigningEnabled,
    saepEnabled = options.saepEnabled,
    forceFullRebuild = options.forceFullRebuild
)

@Dao
interface WebAppDao {

    @Query("SELECT * FROM web_apps ORDER BY updatedAt DESC")
    fun getAllWebApps(): Flow<List<WebApp>>

    @Query(
        """
        SELECT id, name, url, iconPath, appType, updatedAt, categoryId,
               activationEnabled, adBlockEnabled, announcementEnabled,
               createdAt, homeSortIndex
        FROM web_apps
        ORDER BY updatedAt DESC
        """
    )
    fun getAllWebAppSummaries(): Flow<List<WebAppSummary>>

    @Query(
        """
        SELECT id, name, url, updatedAt, appType, NULL AS multiWebConfig
        FROM web_apps
        WHERE appType = :appType
            AND iconPath IS NULL
            AND url LIKE 'http://%'
        ORDER BY updatedAt DESC
        LIMIT :limit
        """
    )
    suspend fun getStartupCandidatesWithoutIcons(
        appType: AppType,
        limit: Int,
    ): List<WebAppStartupCandidate>

    @Query(
        """
        SELECT id, name, url, updatedAt, appType,
            CASE WHEN appType = 'MULTI_WEB' THEN multiWebConfig END AS multiWebConfig
        FROM web_apps
        WHERE (appType = :appType AND (url LIKE 'http://%' OR url LIKE 'https://%'))
            OR appType = 'MULTI_WEB'
        ORDER BY updatedAt DESC
        """
    )
    fun getHttpWebApps(
        appType: AppType = AppType.WEB,
    ): Flow<List<WebAppStartupCandidate>>

    @Query("SELECT * FROM web_apps WHERE id = :id")
    suspend fun getWebAppById(id: Long): WebApp?

    @Query("SELECT * FROM web_apps WHERE id = :id")
    fun getWebAppByIdFlow(id: Long): Flow<WebApp?>

    @Query("SELECT id, name, url, appType, entryId, entrySigner FROM web_apps WHERE entryId = :entryId LIMIT 2")
    suspend fun entryMatches(entryId: String): List<EntryProject>

    @Query("SELECT id, name, url, appType, entryId, entrySigner FROM web_apps ORDER BY updatedAt DESC")
    fun entryProjects(): Flow<List<EntryProject>>

    @Query("SELECT entryId, entrySigner, packageName, apkExportConfig FROM web_apps WHERE id = :id")
    suspend fun storedIdentity(id: Long): StoredProjectIdentity?

    @Query("SELECT name FROM web_apps WHERE :exceptId IS NULL OR id != :exceptId")
    suspend fun projectNames(exceptId: Long?): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM web_apps WHERE iconPath = :path)")
    suspend fun usesIcon(path: String): Boolean

    @Query("SELECT splashConfig FROM web_apps WHERE splashConfig IS NOT NULL AND splashConfig != 'null'")
    suspend fun splashConfigs(): List<SplashConfig?>

    @Query(
        """
        SELECT webViewConfig, multiWebConfig FROM web_apps
        WHERE instr(webViewConfig, :prefix) OR instr(multiWebConfig, :prefix)
            OR instr(webViewConfig, char(92) || 'u') OR instr(multiWebConfig, char(92) || 'u')
        """
    )
    suspend fun scriptSources(prefix: String): List<ProjectScriptSources>

    @Query("UPDATE web_apps SET entrySigner = :signer WHERE id = :id AND entryId = :entryId AND (entrySigner IS NULL OR entrySigner = :signer)")
    suspend fun pinEntrySigner(id: Long, entryId: String, signer: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(webApp: WebApp): Long

    @Query(
        """
        UPDATE web_apps SET name = :name, packageName = COALESCE(packageName, :automaticPackage), updatedAt = :now
        WHERE id = :id AND name = :originalName
            AND NOT EXISTS (SELECT 1 FROM web_apps WHERE name = :name AND id != :id)
        """
    )
    suspend fun renameProject(id: Long, originalName: String, name: String, automaticPackage: String?, now: Long): Int

    @Transaction
    suspend fun insertProjectCopy(original: WebApp, draft: WebApp, prepare: (WebApp) -> WebApp): Long? {
        val current = getWebAppById(original.id) ?: return null
        if (current.updatedAt != original.updatedAt || current.name != original.name ||
            current.categoryId != original.categoryId || countByName(draft.name, 0) != 0
        ) return null
        if (draft.webViewConfig.injectScripts.isEmpty()) return insert(draft)
        return insertEditorApp(draft, prepare).id
    }

    @Transaction
    suspend fun insertEditorApp(draft: WebApp, prepare: (WebApp) -> WebApp): WebApp {
        val initial = draft.copy(webViewConfig = draft.webViewConfig.copy(injectScripts = emptyList()))
        val id = insert(initial)
        val saved = prepare(draft.copy(id = id))
        update(saved)
        return saved
    }

    @Update
    suspend fun update(webApp: WebApp)

    @Transaction
    suspend fun updatePreservingPublishedIdentity(webApp: WebApp, formerAutoPackageName: String?): Boolean {
        val current = storedIdentity(webApp.id) ?: return false
        val published = current.apkExportConfig?.publishedPerAppSigning
        val exportConfig = if (published != null) {
            (webApp.apkExportConfig ?: ApkExportConfig()).copy(publishedPerAppSigning = published)
        } else webApp.apkExportConfig
        update(webApp.copy(
            entryId = current.entryId,
            entrySigner = current.entrySigner,
            packageName = current.packageName ?: webApp.packageName ?: formerAutoPackageName,
            apkExportConfig = exportConfig
        ))
        return true
    }

    @Transaction
    suspend fun updateBuildOptions(
        id: Long,
        options: ApkExportConfig?,
        access: NotificationAccess? = null,
        browserSettings: SharedBrowserSettings? = null
    ) {
        val current = getWebAppById(id) ?: return
        val original = current.unifyBrowserContent()
        val updated = browserSettings?.applyTo(original) ?: original
        val web = updated.webViewConfig.withoutLegacyNotifications().withNotificationAccess(access)
        val saved = (current.apkExportConfig ?: ApkExportConfig()).withSmartNotifications(current.webViewConfig)
        val merged = (if (options == null) saved else saved.withBuildOptions(options))
            .withRuntimePermissionsSyncedFromFeatures(
                web, updated.autoStartConfig, updated.bgmEnabled,
                notificationDiscovery = supportsNotificationDiscovery(current.appType, current.url)
            )
        val project = updated.withProjectBrowser(web)
        if (merged != current.apkExportConfig || project != current) {
            update(project.copy(apkExportConfig = merged, updatedAt = System.currentTimeMillis()))
        }
    }

    @Transaction
    suspend fun deleteReviewedProjects(reviewed: List<WebAppSummary>): List<WebApp> {
        val expected = reviewed.associateBy { it.id }
        require(expected.isNotEmpty() && expected.size == reviewed.size)
        val removed = ArrayList<WebApp>(expected.size)
        for (ids in expected.keys.chunked(500)) {
            val current = getWebAppsByIds(ids)
            if (current.size != ids.size) throw ProjectDeletionConflict()
            for (app in current) {
                val prior = expected.getValue(app.id)
                if (app.updatedAt != prior.updatedAt || app.createdAt != prior.createdAt ||
                    app.categoryId != prior.categoryId || app.name != prior.name ||
                    app.url != prior.url || app.appType != prior.appType
                ) throw ProjectDeletionConflict()
            }
            deleteByIds(ids)
            removed.addAll(current)
        }
        return removed
    }

    @Delete
    suspend fun delete(webApp: WebApp)

    @Query("DELETE FROM web_apps WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE web_apps SET isActivated = :activated WHERE id = :id")
    suspend fun updateActivationStatus(id: Long, activated: Boolean)

    @Query(
        """
        UPDATE web_apps
        SET url = 'https://' || substr(url, 8),
            updatedAt = :updatedAt
        WHERE appType = :appType
            AND url LIKE 'http://%'
        """
    )
    suspend fun upgradeRemoteHttpUrls(
        appType: AppType,
        updatedAt: Long,
    ): Int

    @Query("SELECT COUNT(*) FROM web_apps")
    suspend fun getCount(): Int

    @Query("SELECT * FROM web_apps WHERE name LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%'")
    fun searchWebApps(query: String): Flow<List<WebApp>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(webApps: List<WebApp>): List<Long>

    @Update
    suspend fun updateAll(webApps: List<WebApp>)

    @Delete
    suspend fun deleteAll(webApps: List<WebApp>)

    @Query("DELETE FROM web_apps WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE web_apps SET isActivated = :activated WHERE id IN (:ids)")
    suspend fun updateActivationStatusBatch(ids: List<Long>, activated: Boolean)

    @Query("SELECT * FROM web_apps WHERE id IN (:ids)")
    suspend fun getWebAppsByIds(ids: List<Long>): List<WebApp>

    @Query("SELECT * FROM web_apps WHERE isActivated = 1 ORDER BY updatedAt DESC")
    fun getActivatedWebApps(): Flow<List<WebApp>>

    @Query("SELECT * FROM web_apps ORDER BY updatedAt DESC LIMIT :limit")
    fun getRecentWebApps(limit: Int): Flow<List<WebApp>>

    @Query("SELECT COUNT(*) FROM web_apps WHERE name = :name AND id != :excludeId")
    suspend fun countByName(name: String, excludeId: Long): Int

    @Query("UPDATE web_apps SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategoryId(categoryId: Long)

    @Query("SELECT url FROM web_apps")
    suspend fun getAllUrls(): List<String>

    @Query("UPDATE web_apps SET homeSortIndex = :index WHERE id = :id")
    suspend fun updateHomeSortIndex(id: Long, index: Int)

    @Transaction
    suspend fun setHomeSortOrder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { index, id ->
            updateHomeSortIndex(id, index)
        }
    }
}
