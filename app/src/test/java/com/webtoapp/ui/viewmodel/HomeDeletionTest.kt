package com.webtoapp.ui.viewmodel

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.stats.AppUsageStats
import com.webtoapp.data.dao.ProjectDeletionConflict
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.home.HomeSelection
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.HtmlConfig
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.UserScript
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.data.repository.WebAppRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class HomeDeletionTest {
    private val context: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private val dao get() = db.webAppDao()
    private val stats get() = db.appUsageStatsDao()
    private val project get() = File(context.filesDir, "html_projects/remove-test")
    private lateinit var repository: WebAppRepository
    private val failures = mutableListOf<String>()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = WebAppRepository(dao, context)
    }

    @After
    fun close() {
        db.close()
        project.deleteRecursively()
    }

    private suspend fun seed(): Long {
        val id = dao.insert(WebApp(
            name = "Offline", url = "", appType = AppType.HTML,
            htmlConfig = HtmlConfig(projectId = project.name), categoryId = 42, homeSortIndex = 17
        ))
        project.mkdirs()
        File(project, "index.html").writeText("offline")
        stats.insert(AppUsageStats(appId = id, launchCount = 13))
        return id
    }

    private suspend fun HomeDeletion.openReview(ids: Set<Long>): HomeSelection {
        val apps = dao.getAllWebAppSummaries().first()
        val selection = HomeSelection(apps, ids, apps)
        review(selection)
        return selection
    }

    @Test
    fun dismissingReviewPreservesFilesAndUsage(): Unit = runBlocking {
        val id = seed()
        val before = dao.getWebAppById(id)
        val model = HomeDeletion(context, repository, this, failures::add)
        val review = model.openReview(setOf(id))
        model.dismissReview()
        assertThat(model.confirm(review, setOf(id))).isNull()
        assertThat(dao.getWebAppById(id)).isEqualTo(before)
        assertThat(stats.getStatsByAppId(id)?.launchCount).isEqualTo(13)
        assertThat(File(project, "index.html").readText()).isEqualTo("offline")
    }

    @Test
    fun confirmationAppliesOnceAndRejectsUnreviewedIds(): Unit = runBlocking {
        val id = seed()
        val other = dao.insert(WebApp(name = "Other", url = ""))
        val model = HomeDeletion(context, repository, this, failures::add)
        model.review(dao.getAllWebAppSummaries().first().single { it.id == id })
        val review = checkNotNull(model.review.value)
        assertThat(model.confirm(review, setOf(other))).isNull()
        val job = checkNotNull(model.confirm(review, setOf(id)))
        assertThat(model.confirm(review, setOf(id))).isNull()
        job.join()
        assertThat(dao.getWebAppById(id)).isNull()
        assertThat(dao.getWebAppById(other)).isNotNull()
        assertThat(failures).isEmpty()
    }

    @Test
    fun confirmationDeletesOnlyReviewedProjectsAndCleansTheirFiles(): Unit = runBlocking {
        val first = seed()
        val other = dao.insert(WebApp(name = "Other", url = ""))
        val keep = dao.insert(WebApp(name = "Keep", url = ""))
        suspend fun vaultFile(id: Long): File {
            val app = checkNotNull(repository.getWebApp(id))
            val owner = checkNotNull(com.webtoapp.core.engine.LoginOwner.project(id, app.createdAt))
            return File(context.noBackupFilesDir, "gecko-logins/${owner.name}.bin").apply {
                parentFile!!.mkdirs()
                writeText("fixture")
            }
        }
        val removedVault = vaultFile(first)
        val retainedVault = vaultFile(keep)
        val script = File(context.filesDir, "user_scripts/script_${first}_delete.js")
        script.parentFile!!.mkdirs()
        script.writeText("test")
        val model = HomeDeletion(context, repository, this, failures::add)
        val review = model.openReview(setOf(first, other, keep))
        checkNotNull(model.confirm(review, setOf(first, other))).join()
        assertThat(dao.getAllWebApps().first().map { it.id }).containsExactly(keep)
        assertThat(removedVault.exists()).isFalse()
        assertThat(retainedVault.exists()).isTrue()
        assertThat(stats.getStatsByAppId(first)).isNull()
        assertThat(project.exists()).isFalse()
        assertThat(script.exists()).isFalse()
        assertThat(failures).isEmpty()
    }

    @Test
    fun deletionProtectsAssetsReferencedByAnotherApp(): Unit = runBlocking {
        val id = seed()
        val script = File(context.filesDir, "user_scripts/script_${id}_shared.js")
        script.parentFile!!.mkdirs()
        script.writeText("shared")
        val unused = File(script.parentFile, "script_${id}_private.js").apply { writeText("private") }
        val icon = File(context.filesDir.canonicalFile, "app_icons/copy_00000000-0000-0000-0000-000000000000.png")
        icon.parentFile!!.mkdirs()
        icon.writeText("shared icon")
        dao.update(checkNotNull(dao.getWebAppById(id)).copy(iconPath = icon.path))
        val site = MultiWebSite(
            name = "Linked", type = "EXISTING", sourceAppId = id, sourceProjectId = project.name,
            faviconUrl = icon.path,
            webViewConfig = WebViewConfig(injectScripts = listOf(UserScript("test", "FILE_REF:${script.name}")))
        )
        dao.insert(WebApp(name = "Keep", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(sites = listOf(site))))
        val model = HomeDeletion(context, repository, this, failures::add)
        val review = model.openReview(setOf(id))
        checkNotNull(model.confirm(review, setOf(id))).join()
        assertThat(dao.getCount()).isEqualTo(1)
        assertThat(File(project, "index.html").readText()).isEqualTo("offline")
        assertThat(script.readText()).isEqualTo("shared")
        assertThat(unused.exists()).isFalse()
        assertThat(icon.readText()).isEqualTo("shared icon")
        icon.delete()
        script.delete()
    }

    @Test
    fun deletingOwnerAndBorrowerTogetherReleasesSharedDirectory(): Unit = runBlocking {
        val first = seed()
        val link = MultiWebSite(name = "Linked", type = "EXISTING", sourceAppId = first, sourceProjectId = project.name)
        val second = dao.insert(WebApp(name = "Sites", url = "", appType = AppType.MULTI_WEB,
            multiWebConfig = MultiWebConfig(projectId = project.name, sites = listOf(link))))
        val model = HomeDeletion(context, repository, this, failures::add)
        val review = model.openReview(setOf(first, second))
        checkNotNull(model.confirm(review, setOf(first, second))).join()
        assertThat(dao.getCount()).isEqualTo(0)
        assertThat(project.exists()).isFalse()
        assertThat(failures).isEmpty()
    }

    @Test
    fun newerCategoryAssignmentAbortsEntireBatch(): Unit = runBlocking {
        val first = seed()
        val second = dao.insert(WebApp(name = "Other", url = ""))
        val model = HomeDeletion(context, repository, this, failures::add)
        val review = model.openReview(setOf(first, second))
        db.appCategoryDao().changeCategory(second, null, 45L)
        checkNotNull(model.confirm(review, setOf(first, second))).join()
        assertThat(dao.getCount()).isEqualTo(2)
        assertThat(dao.getWebAppById(second)?.categoryId).isEqualTo(45L)
        assertThat(stats.getStatsByAppId(first)?.launchCount).isEqualTo(13)
        assertThat(project.isDirectory).isTrue()
        assertThat(failures).containsExactly(Strings.projectDeletionChanged)
    }

    @Test
    fun conflictAfterFirstSqlBatchRollsBackPreviousRowsAndCascades(): Unit = runBlocking {
        val first = seed()
        dao.insertAll((1..500).map { WebApp(name = "Test $it", url = "") })
        val apps = dao.getAllWebAppSummaries().first().sortedBy { it.id }
        val last = checkNotNull(dao.getWebAppById(apps.last().id))
        dao.update(last.copy(name = "New name"))
        val error = runCatching { repository.deleteReviewedProjects(apps) }.exceptionOrNull()
        assertThat(error).isInstanceOf(ProjectDeletionConflict::class.java)
        assertThat(dao.getCount()).isEqualTo(501)
        assertThat(stats.getStatsByAppId(first)?.launchCount).isEqualTo(13)
        assertThat(dao.getWebAppById(last.id)?.name).isEqualTo("New name")
    }
}
