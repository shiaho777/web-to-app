package com.webtoapp.core.apkbuilder

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.repository.WebAppRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [DemoApkExportTest.ArchivePackageManager::class])
class ApkPublicationTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val repository get() = WebAppRepository(AppDatabase.getInstance(context).webAppDao(), context)

    @Before
    @After
    fun reset() {
        AppDatabase.closeDatabase()
    }

    @Test
    fun automaticNamesAreIndependentAndStable(): Unit = runBlocking {
        val names = (1..100).map { "我的应用$it" }
        assertThat(names.map(ApkBuilder::generatePackageName).distinct()).hasSize(names.size)
        val first = repository.insertProject(WebApp(name = names.first(), url = "https://first.example"))
        val second = repository.insertProject(first.copy(id = 0, packageName = null))
        assertThat(first.packageName).isNotNull()
        assertThat(first.packageName).isNotEqualTo(second.packageName)
        repository.updateWebApp(first.copy(name = "Renamed", packageName = null))
        assertThat(repository.getWebApp(first.id)?.packageName).isEqualTo(first.packageName)
        val pinned = repository.insertProject(first.copy(id = 0, packageName = "com.w2a.redy"))
        assertThat(ApkBuilder.resolvePackageName(pinned)).isEqualTo("com.w2a.redy")
        val custom = pinned.copy(apkExportConfig = ApkExportConfig(customPackageName = "org.custom.demo"))
        assertThat(ApkBuilder.resolvePackageName(custom)).isEqualTo("org.custom.demo")
    }

    @Test
    fun batchImportsPersistDistinctAutomaticNames(): Unit = runBlocking {
        val batch = listOf("one", "two").map { WebApp(name = "Demo", url = "https://$it.example") }
        val ids = repository.createWebApps(batch)
        val packages = repository.getWebApps(ids).map { checkNotNull(it.packageName) }
        assertThat(packages.distinct()).hasSize(2)
    }

    @Test
    fun buildReviewWarnsAboutExistingPackageConflictsWithoutChangingThePackage(): Unit = runBlocking {
        val old = repository.insertProject(WebApp(name = "Old", url = "https://one.example", packageName = "com.w2a.redy"))
        val request = repository.insertProject(WebApp(name = "New", url = "https://two.example",
            apkExportConfig = ApkExportConfig(customPackageName = old.packageName)))
        val review = com.webtoapp.ui.screens.inspectBuild(context, request, null)
        val issue = review.report.warnings.single { it.key == "packageConflict" }
        assertThat(issue.message).contains(old.name)
        assertThat(issue.path).isEqualTo(old.packageName)
        val different = request.copy(apkExportConfig = ApkExportConfig(customPackageName = "org.unique.demo"))
        val clean = com.webtoapp.ui.screens.inspectBuild(context, different, null)
        assertThat(clean.report.warnings.none { it.key == "packageConflict" }).isTrue()
    }

    @Test
    fun oldBuildRecordStillPinsTheOriginalAutomaticPackage() {
        val project = WebApp(name = "我的应用1", url = "https://one.example")
        val pkg = ApkBuilder.legacyPackageName(project.name)
        assertThat(pkg).isEqualTo("com.w2a.redy")
        val file = File(resolveOutputDir(context), "我的应用1_v1.0.APK").apply { writeText("old") }
        val config = ApkConfig(MetaBlock(project.name, pkg, project.url))
        checkNotNull(BuildMetadataWriter.write(context, project, config, file, "auto", null, "FULL", "", 1, null))
        assertThat(BuildMetadataWriter.findLegacyAutomaticPackageName(context, project)).isEqualTo(pkg)
    }

    @Test
    @Config(sdk = [24, 27, 28, 34], application = Application::class)
    fun metadataReadsHostVersionOnBothSidesOfApi28() {
        val app = WebApp(name = "Demo", url = "https://example.org")
        val apk = File(context.cacheDir, "sample.apk").apply { writeText("fixture") }
        val config = ApkConfig(MetaBlock(app.name, "org.example.demo", app.url))
        val out = checkNotNull(BuildMetadataWriter.write(context, app, config, apk, "test", null, "FULL", "", 1, null))
        val host = JSONObject(out.readText()).getJSONObject("host")
        @Suppress("DEPRECATION")
        val expected = context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
        assertThat(host.getLong("versionCode")).isEqualTo(expected)
    }

    @Test
    fun failedPublicationRemovesOnlyTheNewPair(): Unit = runBlocking {
        val dir = File(context.cacheDir, "publication").apply { mkdirs() }
        val previous = File(dir, "old.apk").apply { writeText("keep") }
        val failure = runCatching {
            ApkPublication(dir, "Demo", "1/2").use { output ->
                output.stagedApk.writeText("new")
                val meta = File(output.stagedApk.parentFile, output.metadata.name).apply { writeText("metadata") }
                output.publish(meta) { throw IOException("record failure") }
            }
        }
        assertThat(failure.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(dir.listFiles()!!.toList()).containsExactly(previous)
        assertThat(previous.readText()).isEqualTo("keep")
    }

    @Test
    fun signedBuildsRemainIndependentThroughFailedRebuilds(): Unit = runBlocking {
        assumeTrue(context.assets.list("template").orEmpty().contains("webview_shell.apk"))
        val builder = ApkBuilder(context)
        val a = repository.insertProject(WebApp(name = "Repeat", url = "https://first.example"))
        val b = repository.insertProject(WebApp(name = "Repeat", url = "https://second.example"))
        val progress = mutableListOf<Int>()
        val concurrent = async { builder.buildApk(b) }
        val first = builder.buildApk(a) { percent, _ -> progress += percent } as BuildResult.Success
        assertThat(progress.last()).isEqualTo(100)
        assertThat(progress.count { it == 100 }).isEqualTo(1)
        val second = concurrent.await() as BuildResult.Success
        val third = builder.buildApk(b) as BuildResult.Success
        assertThat(builder.buildApk(b.copy(appType = AppType.HTML, url = ""))).isInstanceOf(BuildResult.Error::class.java)
        assertThat(listOf(first.apkFile, second.apkFile, third.apkFile).distinct()).hasSize(3)
        assertThat(first.packageName).isNotEqualTo(second.packageName)
        for (build in listOf(first, second, third)) {
            val info = context.packageManager.getPackageArchiveInfo(build.apkFile.path, 0)
            assertThat(info?.packageName).isEqualTo(build.packageName)
            val metadata = JSONObject(File(checkNotNull(build.metadataPath)).readText())
            assertThat(metadata.getJSONObject("apk").getString("fileName")).isEqualTo(build.apkFile.name)
            assertThat(metadata.getJSONObject("app").getString("packageName")).isEqualTo(build.packageName)
        }
        val history = BuildHistoryReader(context).listFor(checkNotNull(b.packageName), b.name)
        assertThat(history.map { it.apkPath }).containsExactly(second.apkFile.path, third.apkFile.path)
        assertThat(resolveOutputDir(context).list()!!.none { it.startsWith(".pending-") }).isTrue()
    }
}
