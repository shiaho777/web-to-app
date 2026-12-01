package com.webtoapp.core.apkbuilder

import com.google.common.truth.Truth.assertThat
import com.webtoapp.core.shell.BgmShellItem
import com.webtoapp.data.model.GalleryItem
import com.webtoapp.data.model.GalleryItemType
import com.webtoapp.data.model.HtmlFile
import com.webtoapp.data.model.HtmlFileType
import com.webtoapp.data.model.MultiWebSite
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ApkArtifactVerifierTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `web app requires app config entry`() {
        val apk = createApk("assets/other.txt")

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Web",
                        packageName = "com.example.web",
                        targetUrl = "https://example.com",
                        appType = "WEB"
                    )
                ),
                encryptionEnabled = false
            )
        )

        assertThat(result.passed).isFalse()
        assertThat(result.issues.single().key).isEqualTo("config")
    }

    @Test
    fun `image app passes when media content is embedded`() {
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/media_content.png"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Image",
                        packageName = "com.example.image",
                        targetUrl = "",
                        appType = "IMAGE"
                    )
                ),
                encryptionEnabled = false
            )
        )

        assertThat(result.passed).isTrue()
        assertThat(result.checkedEntryCount).isEqualTo(2)
    }

    @Test
    fun `encrypted html app requires encrypted config and encrypted entry file`() {
        val index = temp.newFile("index.html").apply {
            writeText("<html></html>")
        }
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "${ApkTemplate.CONFIG_PATH}.enc",
            "assets/html/index.html.enc"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "HTML",
                        packageName = "com.example.html",
                        targetUrl = "",
                        appType = "HTML"
                    ),
                    html = HtmlBlock(entryFile = "index.html")
                ),
                encryptionEnabled = true,
                htmlFiles = listOf(HtmlFile("index.html", index.absolutePath, HtmlFileType.HTML))
            )
        )

        assertThat(result.passed).isTrue()
        assertThat(result.checkedEntryCount).isEqualTo(3)
    }

    @Test
    fun `encrypted bgm export requires encrypted track and lyric assets`() {
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "${ApkTemplate.CONFIG_PATH}.enc",
            "assets/bgm/bgm_0.mp3.enc",
            "assets/bgm/bgm_0.lrc.enc"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Music",
                        packageName = "com.example.music",
                        targetUrl = "https://example.com",
                        appType = "WEB"
                    ),
                    bgm = BgmBlock(
                        enabled = true,
                        playlist = listOf(
                            BgmShellItem(
                                id = "track-1",
                                name = "Track",
                                assetPath = "bgm/bgm_0.mp3",
                                lrcAssetPath = "bgm/bgm_0.lrc"
                            )
                        )
                    )
                ),
                encryptionEnabled = true
            )
        )

        assertThat(result.passed).isTrue()
        assertThat(result.checkedEntryCount).isEqualTo(4)
    }

    @Test
    fun `gallery app reports missing embedded item`() {
        val media = temp.newFile("photo.png").apply {
            writeText("png")
        }
        val apk = createApk(ApkTemplate.CONFIG_PATH)

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Gallery",
                        packageName = "com.example.gallery",
                        targetUrl = "",
                        appType = "GALLERY"
                    )
                ),
                encryptionEnabled = false,
                galleryItems = listOf(
                    GalleryItem(
                        path = media.absolutePath,
                        type = GalleryItemType.IMAGE,
                        name = "Photo"
                    )
                )
            )
        )

        assertThat(result.passed).isFalse()
        assertThat(result.issues.map { it.key }).contains("galleryItems[0]")
    }

    @Test
    fun `node project verification respects excluded directories`() {
        val projectDir = temp.newFolder("node-project")
        File(projectDir, "server.js").writeText("console.log('ready')")
        File(projectDir, ".cache").mkdir()
        File(projectDir, ".cache/ignored.js").writeText("ignored")
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/nodejs_app/server.js"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Node",
                        packageName = "com.example.node",
                        targetUrl = "",
                        appType = "NODEJS_APP"
                    )
                ),
                encryptionEnabled = false,
                nodejsProjectDir = projectDir
            )
        )

        assertThat(result.passed).isTrue()
        assertThat(result.checkedEntryCount).isEqualTo(2)
    }

    @Test
    fun `frontend app with saved html files passes without project directory`() {
        val index = temp.newFile("index.html").apply {
            writeText("<html></html>")
        }
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/frontend_app/index.html"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Frontend",
                        packageName = "com.example.frontend",
                        targetUrl = "",
                        appType = "FRONTEND"
                    ),
                    html = HtmlBlock(entryFile = "index.html")
                ),
                encryptionEnabled = false,
                htmlFiles = listOf(HtmlFile("index.html", index.absolutePath, HtmlFileType.HTML))
            )
        )

        assertThat(result.passed).isTrue()
        assertThat(result.checkedEntryCount).isEqualTo(2)
    }

    @Test
    fun `encrypted frontend project verifies every encrypted asset`() {
        val project = temp.newFolder("frontend")
        File(project, "index.html").writeText("<html></html>")
        File(project, "js/main.js").apply {
            parentFile?.mkdirs()
            writeText("document.title = 'Hello'")
        }
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "${ApkTemplate.CONFIG_PATH}.enc",
            "assets/frontend_app/index.html.enc",
            "assets/frontend_app/js/main.js.enc"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Frontend",
                        packageName = "com.example.frontend",
                        targetUrl = "",
                        appType = "FRONTEND"
                    ),
                    html = HtmlBlock(entryFile = "index.html")
                ),
                encryptionEnabled = true,
                frontendProjectDir = project
            )
        )

        assertThat(result.passed).isTrue()
        assertThat(result.checkedEntryCount).isEqualTo(4)
    }

    @Test
    fun `frontend fallback under the html prefix is rejected because the shell reads frontend_app`() {
        val index = temp.newFile("index.html").apply {
            writeText("<html></html>")
        }
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/html/index.html"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Frontend",
                        packageName = "com.example.frontend",
                        targetUrl = "",
                        appType = "FRONTEND"
                    ),
                    html = HtmlBlock(entryFile = "index.html")
                ),
                encryptionEnabled = false,
                htmlFiles = listOf(HtmlFile("index.html", index.absolutePath, HtmlFileType.HTML))
            )
        )

        assertThat(result.passed).isFalse()
        assertThat(result.issues.map { it.key }).contains("frontendEntryFile")
    }

    @Test
    fun `wordpress verification allows known empty core placeholder files`() {
        val projectDir = temp.newFolder("wordpress-project")
        File(projectDir, "index.php").writeText("<?php echo 'ok';")
        File(projectDir, "wp-includes/js/swfobject.js").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, "wp-includes/js/swfupload/handlers.js").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, "wp-includes/js/swfupload/license.txt").writeText("")
        File(projectDir, "wp-includes/js/swfupload/swfupload.js").writeText("")
        File(projectDir, "wp-includes/js/swfupload/handlers.min.js").writeText("")

        val apk = createApkWithContent(
            ApkTemplate.CONFIG_PATH to "config".toByteArray(),
            "assets/wordpress/index.php" to "data:index.php".toByteArray(),
            "assets/wordpress/wp-includes/js/swfobject.js" to ByteArray(0),
            "assets/wordpress/wp-includes/js/swfupload/handlers.js" to ByteArray(0),
            "assets/wordpress/wp-includes/js/swfupload/license.txt" to ByteArray(0),
            "assets/wordpress/wp-includes/js/swfupload/swfupload.js" to ByteArray(0),
            "assets/wordpress/wp-includes/js/swfupload/handlers.min.js" to ByteArray(0)
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "WordPress",
                        packageName = "com.example.wordpress",
                        targetUrl = "",
                        appType = "WORDPRESS"
                    )
                ),
                encryptionEnabled = false,
                wordPressProjectDir = projectDir
            )
        )

        assertThat(result.passed).isTrue()
    }

    @Test
    fun `python verification allows known empty package marker files`() {
        val projectDir = temp.newFolder("python-project")
        File(projectDir, "app.py").writeText("print('ok')")
        File(projectDir, ".pypackages/fastapi/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/starlette/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/pydantic/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/anyio/streams/__init__.py").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/flask/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/werkzeug/middleware/__init__.py").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/werkzeug/sansio/__init__.py").apply {
            parentFile?.mkdirs()
            writeText("")
        }

        val apk = createApkWithContent(
            ApkTemplate.CONFIG_PATH to "config".toByteArray(),
            "assets/python_app/app.py" to "print('ok')".toByteArray(),
            "assets/python_app/.pypackages/fastapi/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/starlette/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/pydantic/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/anyio/streams/__init__.py" to ByteArray(0),
            "assets/python_app/.pypackages/flask/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/werkzeug/middleware/__init__.py" to ByteArray(0),
            "assets/python_app/.pypackages/werkzeug/sansio/__init__.py" to ByteArray(0)
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Python",
                        packageName = "com.example.python",
                        targetUrl = "",
                        appType = "PYTHON_APP"
                    )
                ),
                encryptionEnabled = false,
                pythonAppProjectDir = projectDir
            )
        )

        assertThat(result.passed).isTrue()
    }

    @Test
    fun `python verification allows known empty django package marker files`() {
        val projectDir = temp.newFolder("python-django-project")
        File(projectDir, "manage.py").writeText("print('ok')")
        File(projectDir, "mysite/__init__.py").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/Django-5.0.dist-info/REQUESTED").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/gunicorn-21.2.0.dist-info/REQUESTED").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/asgiref/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/packaging/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/sqlparse/py.typed").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/django/contrib/__init__.py").apply {
            parentFile?.mkdirs()
            writeText("")
        }
        File(projectDir, ".pypackages/django/conf/app_template/__init__.py-tpl").apply {
            parentFile?.mkdirs()
            writeText("")
        }

        val apk = createApkWithContent(
            ApkTemplate.CONFIG_PATH to "config".toByteArray(),
            "assets/python_app/manage.py" to "print('ok')".toByteArray(),
            "assets/python_app/mysite/__init__.py" to ByteArray(0),
            "assets/python_app/.pypackages/Django-5.0.dist-info/REQUESTED" to ByteArray(0),
            "assets/python_app/.pypackages/gunicorn-21.2.0.dist-info/REQUESTED" to ByteArray(0),
            "assets/python_app/.pypackages/asgiref/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/packaging/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/sqlparse/py.typed" to ByteArray(0),
            "assets/python_app/.pypackages/django/contrib/__init__.py" to ByteArray(0),
            "assets/python_app/.pypackages/django/conf/app_template/__init__.py-tpl" to ByteArray(0)
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = ApkConfig(
                    meta = MetaBlock(
                        appName = "Python Django",
                        packageName = "com.example.python.django",
                        targetUrl = "",
                        appType = "PYTHON_APP"
                    )
                ),
                encryptionEnabled = false,
                pythonAppProjectDir = projectDir
            )
        )

        assertThat(result.passed).isTrue()
    }

    @Test
    fun `multi web verification requires embedded local site file`() {
        val projectDir = temp.newFolder("multi-web-project")
        File(projectDir, "site-a/index.html").apply {
            parentFile?.mkdirs()
            writeText("<html>ok</html>")
        }
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/html_projects/site-a/index.html"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = multiWebConfig,
                encryptionEnabled = false,
                multiWebSites = listOf(
                    MultiWebSite(
                        id = "site-a",
                        name = "Local",
                        type = "LOCAL",
                        localFilePath = "site-a/index.html"
                    )
                ),
                multiWebProjectDir = projectDir
            )
        )

        assertThat(result.passed).isTrue()
    }

    @Test
    fun `multi web existing site verifies per-site embedded assets`() {
        val sourceDir = temp.newFolder("source-project")
        File(sourceDir, "index.html").writeText("<html>ok</html>")
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/multiweb_sites/site-a/html/index.html"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = multiWebConfig,
                encryptionEnabled = false,
                multiWebSites = listOf(
                    MultiWebSite(
                        id = "site-a",
                        name = "Existing",
                        type = "EXISTING",
                        localFilePath = "site-a/index.html",
                        sourceProjectId = "source-project",
                        appType = "HTML"
                    )
                ),
                multiWebSiteSourceDirs = mapOf("site-a" to sourceDir)
            )
        )

        assertThat(result.passed).isTrue()
    }

    @Test
    fun `multi web verifies encrypted entries for each HTML and frontend site`() {
        val sourceDir = temp.newFolder("source")
        File(sourceDir, "start.html").writeText("start")
        val sites = listOf("HTML", "FRONTEND").map { type ->
            MultiWebSite(id = type, type = "EXISTING", localFilePath = "$type/start.html", appType = type)
        }
        val paths = sites.map { "assets/multiweb_sites/${it.id}/html/start.html" }
        val configs = arrayOf(ApkTemplate.CONFIG_PATH, "${ApkTemplate.CONFIG_PATH}.enc")
        val encryptedPaths = paths.map { "$it.enc" }
        val request = ApkArtifactVerificationRequest(
            apkFile = createApk(*configs, *encryptedPaths.toTypedArray()),
            config = multiWebConfig,
            encryptionEnabled = true,
            multiWebSites = sites,
            multiWebSiteSourceDirs = sites.associate { it.id to sourceDir }
        )
        assertThat(ApkArtifactVerifier.verify(request).issues).isEmpty()

        val wrongFormat = createApk(*configs, paths[0], encryptedPaths[1])
        val issues = ApkArtifactVerifier.verify(request.copy(apkFile = wrongFormat)).issues
        assertThat(issues.single().path).isEqualTo(encryptedPaths[0])
    }

    @Test
    fun `multi web preserves the first directory of an unprefixed nested entry`() {
        val sourceDir = temp.newFolder("nested-source")
        val entry = "pages/start.html"
        File(sourceDir, entry).apply {
            parentFile?.mkdirs()
            writeText("start")
        }
        val request = ApkArtifactVerificationRequest(
            apkFile = createApk(ApkTemplate.CONFIG_PATH, "assets/multiweb_sites/site-a/html/$entry"),
            config = multiWebConfig,
            encryptionEnabled = false,
            multiWebSites = listOf(
                MultiWebSite(id = "site-a", type = "EXISTING", appType = "HTML", localFilePath = entry)
            ),
            multiWebSiteSourceDirs = mapOf("site-a" to sourceDir)
        )
        assertThat(ApkArtifactVerifier.verify(request).issues).isEmpty()
    }

    @Test
    fun `multi web html site falls back to shared project dir embed`() {
        val projectDir = temp.newFolder("multi-web-project")
        File(projectDir, "site-a/index.html").apply {
            parentFile?.mkdirs()
            writeText("<html>ok</html>")
        }
        val apk = createApk(
            ApkTemplate.CONFIG_PATH,
            "assets/multiweb_sites/site-a/html/site-a/index.html"
        )

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = multiWebConfig,
                encryptionEnabled = false,
                multiWebSites = listOf(
                    MultiWebSite(
                        id = "site-a",
                        name = "Inline",
                        type = "INLINE_HTML",
                        localFilePath = "site-a/index.html",
                        appType = "HTML"
                    )
                ),
                multiWebProjectDir = projectDir
            )
        )

        assertThat(result.passed).isTrue()
    }

    @Test
    fun `multi web html site reports missing per-site embedded file`() {
        val sourceDir = temp.newFolder("source-project")
        File(sourceDir, "index.html").writeText("<html>ok</html>")
        val apk = createApk(ApkTemplate.CONFIG_PATH)

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = multiWebConfig,
                encryptionEnabled = false,
                multiWebSites = listOf(
                    MultiWebSite(
                        id = "site-a",
                        name = "Existing",
                        type = "EXISTING",
                        localFilePath = "site-a/index.html",
                        sourceProjectId = "source-project",
                        appType = "HTML"
                    )
                ),
                multiWebSiteSourceDirs = mapOf("site-a" to sourceDir)
            )
        )

        assertThat(result.passed).isFalse()
        assertThat(result.issues.map { it.key }).contains("multiWebSites[0]")
    }

    @Test
    fun `multi web url site needs no local assets`() {
        val apk = createApk(ApkTemplate.CONFIG_PATH)

        val result = ApkArtifactVerifier.verify(
            ApkArtifactVerificationRequest(
                apkFile = apk,
                config = multiWebConfig,
                encryptionEnabled = false,
                multiWebSites = listOf(
                    MultiWebSite(
                        id = "site-url",
                        name = "URL",
                        type = "URL",
                        url = "https://example.com",
                        appType = "WEB"
                    )
                )
            )
        )

        assertThat(result.passed).isTrue()
    }

    private val multiWebConfig = ApkConfig(
        meta = MetaBlock(appName = "Multi Web", packageName = "com.example.multiweb", targetUrl = "", appType = "MULTI_WEB")
    )

    private fun createApk(vararg entries: String): File {
        val apk = temp.newFile("artifact-${System.nanoTime()}.apk")
        ZipOutputStream(apk.outputStream()).use { zipOut ->
            entries.forEach { name ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write("data:$name".toByteArray())
                zipOut.closeEntry()
            }
        }
        return apk
    }

    private fun createApkWithContent(vararg entries: Pair<String, ByteArray>): File {
        val apk = temp.newFile("artifact-${System.nanoTime()}.apk")
        ZipOutputStream(apk.outputStream()).use { zipOut ->
            entries.forEach { (name, content) ->
                zipOut.putNextEntry(ZipEntry(name))
                zipOut.write(content)
                zipOut.closeEntry()
            }
        }
        return apk
    }
}
