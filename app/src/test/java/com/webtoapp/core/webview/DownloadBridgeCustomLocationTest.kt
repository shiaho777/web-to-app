package com.webtoapp.core.webview

import android.app.Notification
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Expect
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.DownloadLocationMode
import com.webtoapp.ui.shell.DownloadSaveActivity
import com.webtoapp.util.DownloadNotificationManager
import com.webtoapp.util.DownloadSavePrompter
import com.webtoapp.util.SaveChoice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DownloadBridgeCustomLocationTest {

    @get:Rule
    val expect: Expect = Expect.create()

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager
    private lateinit var downloadJob: Job
    private lateinit var downloadScope: CoroutineScope

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        DownloadNotificationManager.release()
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
        downloadJob = SupervisorJob()
        downloadScope = CoroutineScope(Dispatchers.IO + downloadJob)
        shadowOf(context.applicationContext as android.app.Application)
            .grantPermissions("com.webtoapp.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
    }

    @After
    fun tearDown() {
        try {
            downloadJob.cancel()
            awaitCondition("Download coroutines did not stop") { downloadJob.isCompleted }
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
            DownloadNotificationManager.release()
            notificationManager.cancelAll()
        }
    }

    private fun bridge(
        mode: DownloadLocationMode,
        customDir: File? = null,
        customTree: Uri? = null
    ) = DownloadBridge(
        context = context,
        scope = downloadScope,
        downloadLocationMode = mode,
        customDownloadDirUri = customTree?.toString() ?: customDir?.absolutePath ?: ""
    )

    private fun imagePngBase64(): String {
        val bytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            1, 2, 3, 4, 5, 6, 7, 8
        )
        return Base64.encodeToString(bytes, Base64.DEFAULT)
    }

    private fun awaitFile(dir: File, name: String, timeoutMs: Long = 5000): File? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            dir.listFiles()?.firstOrNull { it.name.startsWith(name.substringBeforeLast('.')) }
                ?.let { return it }
            Thread.sleep(40)
        }
        return null
    }

    @Test
    fun `custom mode routes media blob into the configured directory`() {
        val customDir = File(context.getExternalFilesDir(null), "MyApp").apply { mkdirs() }
        bridge(DownloadLocationMode.CUSTOM, customDir)
            .saveBase64File(imagePngBase64(), "shot.png", "image/png")

        val saved = awaitFile(customDir, "shot.png")
        assertThat(saved).isNotNull()
        assertThat(saved!!.name).isEqualTo("shot.png")
    }

    @Test
    fun `custom mode routes chunked media download into the configured directory`() {
        val customDir = File(context.getExternalFilesDir(null), "MyApp").apply { mkdirs() }
        val b = bridge(DownloadLocationMode.CUSTOM, customDir)
        val id = b.startChunkedDownload("clip.png", "image/png", 16)
        b.appendChunk(id, imagePngBase64(), 0, 1)
        b.finishChunkedDownload(id)

        val saved = awaitFile(customDir, "clip.png")
        assertThat(saved).isNotNull()
        assertThat(saved!!.name).isEqualTo("clip.png")
    }

    @Test
    fun `app private mode keeps media blob inside the app directory`() {
        bridge(DownloadLocationMode.APP_PRIVATE)
            .saveBase64File(imagePngBase64(), "shot.png", "image/png")

        val privateDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: context.filesDir
        val saved = awaitFile(privateDir, "shot.png")
        assertThat(saved).isNotNull()
        assertThat(saved!!.name).isEqualTo("shot.png")
    }

    @Test
    fun `a delayed result from the previous picker cannot cancel a new save`() {
        val current = bridge(DownloadLocationMode.ASK)
        saveStreamedPdf(current, "first".toByteArray())
        val first = awaitSavePrompt()
        DownloadSavePrompter.complete(first, null)
        awaitCondition("First picker stayed active") { downloadJob.children.none() }
        saveStreamedPdf(current, "next".toByteArray())
        val second = awaitSavePrompt()
        DownloadSavePrompter.complete(first, null)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(downloadJob.children.any()).isTrue()
        DownloadSavePrompter.complete(second, null)
        awaitCondition("Second picker stayed active") { downloadJob.children.none() }
        assertThat(context.cacheDir.listFiles()?.none { it.extension == "part" }).isTrue()
    }

    @Test
    fun `an interrupted response removes its staged bytes`() {
        val current = bridge(DownloadLocationMode.ASK)
        val id = current.startResponseDownload("https://example.org/files", "attachment; filename=report.pdf", "application/pdf", 10)
        current.appendChunk(id, "YQ==", 0, 2)
        current.failResponseDownload(id, 0)
        current.finishChunkedDownload(id)
        awaitCondition("Failure not reported") { downloadJob.children.none() }
        assertThat(context.cacheDir.listFiles()?.none { it.extension == "part" }).isTrue()
        assertThat(shadowOf(context.applicationContext as android.app.Application).nextStartedActivity).isNull()
    }

    @Test
    fun `ask mode opens the system save dialog and does not write a file`() {
        bridge(DownloadLocationMode.ASK)
            .saveBase64File(imagePngBase64(), "shot.png", "image/png")

        val started = awaitSavePrompt()
        assertThat(started.getStringExtra(DownloadSaveActivity.EXTRA_TITLE)).isEqualTo("shot.png")

        val privateDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val written = privateDir.listFiles()?.any { it.name.startsWith("shot") } == true
        assertThat(written).isFalse()
    }

    @Test
    @Config(sdk = [29])
    fun `base64 PDF notifications retain each MediaStore name and URI after duplicate downloads`() {
        assertDuplicatePdfNotifications(::saveBase64Pdf)
    }

    @Test
    @Config(sdk = [33])
    fun `streamed PDF notifications retain each MediaStore name and URI after duplicate downloads`() {
        assertDuplicatePdfNotifications(::saveStreamedPdf)
    }

    @Test
    @Config(sdk = [33])
    fun `chunked PDF notifications retain each MediaStore name and URI after duplicate downloads`() {
        assertDuplicatePdfNotifications(::saveChunkedPdf)
        assertThat(context.cacheDir.listFiles()!!.filter { it.name.startsWith("download_") }).isEmpty()
    }

    @Test
    @Config(sdk = [33])
    fun `concurrent PDF downloads preserve distinct artifacts when MediaStore reuses pending names`() {
        val directory = File(context.cacheDir, "media-downloads").apply { mkdirs() }
        val provider = MediaDownloadsProvider(directory, reusePendingRows = true)
        provider.attachInfo(context, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        val payloads = (0..2).map { "%PDF-1.4\nconcurrent download $it\n%%EOF\n".toByteArray() }

        saveBase64Pdf(bridge(DownloadLocationMode.SYSTEM_DOWNLOAD), payloads[0])
        assertWithMessage("First download did not reach its pending write")
            .that(provider.firstWriteStarted.await(5, TimeUnit.SECONDS)).isTrue()
        saveStreamedPdf(bridge(DownloadLocationMode.SYSTEM_DOWNLOAD), payloads[1])
        saveChunkedPdf(bridge(DownloadLocationMode.SYSTEM_DOWNLOAD), payloads[2])
        awaitCondition("Concurrent downloads did not complete") { downloadJob.children.none() }

        val notifications = shadowOf(notificationManager).allNotifications
        assertThat(notifications).hasSize(3)
        val savedUris = mutableListOf<Uri>()
        val openedPayloads = notifications.map { notification ->
            assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
                .isEqualTo(Strings.notifDownloadComplete)
            assertThat(notification.contentIntent).isNotNull()
            val intent = shadowOf(notification.contentIntent).savedIntent
            assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
            assertThat(intent.type).isEqualTo("application/pdf")
            assertThat(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
            val uri = requireNotNull(intent.data)
            assertThat(uri.authority).isEqualTo("media")
            savedUris += uri
            val savedName = requireNotNull(context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME, MediaStore.Downloads.IS_PENDING), null, null, null
            )).use { cursor ->
                assertThat(cursor.moveToFirst()).isTrue()
                assertThat(cursor.getInt(1)).isEqualTo(0)
                cursor.getString(0)
            }
            assertThat(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo(savedName)
            val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }
            assertWithMessage("Saved content for $savedName at $uri")
                .that(File(directory, savedName).readBytes()).isEqualTo(bytes)
            bytes.toList()
        }
        assertThat(savedUris).containsNoDuplicates()
        assertThat(openedPayloads).containsExactlyElementsIn(payloads.map { it.toList() })
        val files = requireNotNull(directory.listFiles()).toList()
        assertThat(files).hasSize(3)
        assertThat(files.map { it.name }).containsExactly("file.pdf", "file (1).pdf", "file (2).pdf")
        assertThat(files.map { it.readBytes().toList() }).containsExactlyElementsIn(payloads.map { it.toList() })
        assertThat(context.cacheDir.listFiles()!!.filter { it.name.startsWith("download_") }).isEmpty()
    }

    @Test
    fun `a replacement tree is remembered across entry points only after the first successful write`() {
        val provider = registerDocumentsProvider { _, id -> "renamed-$id.pdf" }
        val original = DocumentsContract.buildTreeDocumentUri("missing.documents", "old")
        val names = (1..3).map { "renamed-$it.pdf" }
        val uris = (1..3).map { DocumentsContract.buildDocumentUriUsingTree(provider.treeUri, "download:$it") }
        val saves = listOf(::saveBase64Pdf, ::saveStreamedPdf, ::saveChunkedPdf)
        assertPdfNotifications(names, uris) { index, bytes ->
            val current = bridge(DownloadLocationMode.CUSTOM, customTree = original)
            saves[index](current, bytes)
            if (index == 0) {
                val prompt = awaitSavePrompt()
                assertThat(prompt.getStringExtra(DownloadSaveActivity.EXTRA_FOLDER)).isEqualTo(original.toString())
                DownloadSavePrompter.complete(prompt, SaveChoice.Folder(provider.treeUri))
            } else {
                assertThat(current.getDownloadPath()).isEqualTo(provider.treeUri.toString())
            }
        }
    }

    @Test
    fun `a failed tree write removes the partial document and can replay the stream`() {
        val provider = registerDocumentsProvider()
        provider.failWrite = true
        val current = bridge(DownloadLocationMode.CUSTOM, customTree = provider.treeUri)
        val uri = DocumentsContract.buildDocumentUriUsingTree(provider.treeUri, "download:1")
        assertPdfNotifications(listOf("file.pdf"), listOf(uri)) { _, bytes ->
            saveStreamedPdf(current, bytes)
            val prompt = awaitSavePrompt()
            assertThat(prompt.getBooleanExtra(DownloadSaveActivity.EXTRA_RETRY, false)).isTrue()
            assertThat(provider.deleted).isEqualTo(1)
            assertThat(shadowOf(notificationManager).allNotifications.none {
                it.extras.getCharSequence(Notification.EXTRA_TITLE) == Strings.notifDownloadComplete
            }).isTrue()
            provider.failWrite = false
            DownloadSavePrompter.complete(prompt, SaveChoice.Folder(provider.treeUri))
        }
        assertThat(context.cacheDir.listFiles()?.none { it.extension == "part" }).isTrue()
    }

    @Test
    @Config(sdk = [33])
    fun `public once keeps the configured folder and cancel does not redirect to private storage`() {
        val provider = MediaDownloadsProvider(File(context.cacheDir, "media-downloads").apply { mkdirs() })
        provider.attachInfo(context, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        val original = DocumentsContract.buildTreeDocumentUri("missing.documents", "old")
        val current = bridge(DownloadLocationMode.CUSTOM, customTree = original)
        val uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, 1L)
        assertPdfNotifications(listOf("file.pdf"), listOf(uri)) { _, bytes ->
            saveBase64Pdf(current, bytes)
            val prompt = awaitSavePrompt()
            DownloadSavePrompter.complete(prompt, SaveChoice.PublicDownloads)
        }
        assertThat(current.getDownloadPath()).isEqualTo(original.toString())
        saveChunkedPdf(current, "cancel me".toByteArray())
        val prompt = awaitSavePrompt()
        DownloadSavePrompter.complete(prompt, null)
        awaitCondition("Save did not cancel") { downloadJob.children.none() }
        assertThat(shadowOf(notificationManager).allNotifications).hasSize(1)
        val directory = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        assertThat(File(directory, "file.pdf").exists()).isFalse()
        assertThat(context.cacheDir.listFiles()?.none { it.extension == "part" }).isTrue()
    }

    @Test
    fun `incomplete chunks are discarded before creating a document`() {
        val provider = registerDocumentsProvider()
        val current = bridge(DownloadLocationMode.CUSTOM, customTree = provider.treeUri)
        val id = current.startChunkedDownload("file.pdf", "application/pdf", 6L)
        current.appendChunk(id, "YWJj", 0, 2)
        current.finishChunkedDownload(id)
        awaitCondition("Save did not finish") { downloadJob.children.none() }
        assertThat(provider.requestedNames).isEmpty()
        assertThat(context.cacheDir.listFiles()?.none { it.extension == "part" }).isTrue()
        assertThat(shadowOf(notificationManager).allNotifications.single().extras.getCharSequence(Notification.EXTRA_TITLE))
            .isNotEqualTo(Strings.notifDownloadComplete)
    }

    @Test
    fun `repeated custom downloads preserve earlier files even when the provider allows duplicate names`() {
        val provider = registerDocumentsProvider()
        val current = bridge(DownloadLocationMode.CUSTOM, customTree = provider.treeUri)
        val uris = (1..2).map { DocumentsContract.buildDocumentUriUsingTree(provider.treeUri, "download:$it") }
        assertPdfNotifications(listOf("file.pdf", "file_1.pdf"), uris) { _, bytes -> saveBase64Pdf(current, bytes) }
    }

    @Test
    fun `custom tree PDF notifications retain provider renamed documents for every save path`() {
        val provider = registerDocumentsProvider { _, id -> "provider-$id.pdf" }
        val bridge = bridge(DownloadLocationMode.CUSTOM, customTree = provider.treeUri)
        val saves = listOf(::saveBase64Pdf, ::saveStreamedPdf, ::saveChunkedPdf)
        val names = listOf("provider-1.pdf", "provider-2.pdf", "provider-3.pdf")
        val uris = (1..3).map { DocumentsContract.buildDocumentUriUsingTree(provider.treeUri, "download:$it") }

        assertPdfNotifications(names, uris) { index, bytes -> saves[index](bridge, bytes) }

        assertThat(provider.requestedNames).containsExactly("file.pdf", "file.pdf", "file.pdf")
    }

    @Test
    fun `ask PDF notifications retain user chosen names and document URIs for every save path`() {
        val provider = registerDocumentsProvider()
        val bridge = bridge(DownloadLocationMode.ASK)
        val saves = listOf(::saveBase64Pdf, ::saveStreamedPdf, ::saveChunkedPdf)
        val names = listOf("annual report.pdf", "我的报告.pdf", "final (signed).pdf")
        val uris = (1..3).map { DocumentsContract.buildDocumentUri(provider.authority, "download:$it") }
        val parentUri = DocumentsContract.buildDocumentUri(provider.authority, "downloads")

        assertPdfNotifications(names, uris) { index, bytes ->
            saves[index](bridge, bytes)
            val prompt = awaitSavePrompt()
            assertThat(prompt.getStringExtra(DownloadSaveActivity.EXTRA_TITLE)).isEqualTo("file.pdf")
            assertThat(prompt.getStringExtra(DownloadSaveActivity.EXTRA_MIME)).isEqualTo("application/pdf")
            val chosenUri = DocumentsContract.createDocument(
                context.contentResolver, parentUri, "application/pdf", names[index]
            )
            assertThat(chosenUri).isEqualTo(uris[index])
            DownloadSavePrompter.complete(prompt, SaveChoice.Document(requireNotNull(chosenUri)))
        }

        assertThat(provider.requestedNames).containsExactlyElementsIn(names).inOrder()
        assertThat(shadowOf(context.applicationContext as android.app.Application).nextStartedActivity).isNull()
        assertThat(context.cacheDir.listFiles()!!.filter { it.name.startsWith("download_") }).isEmpty()
    }

    private fun saveBase64Pdf(bridge: DownloadBridge, bytes: ByteArray) {
        bridge.saveBase64File(Base64.encodeToString(bytes, Base64.NO_WRAP), "file.pdf", "application/pdf")
    }

    private fun saveStreamedPdf(bridge: DownloadBridge, bytes: ByteArray) {
        bridge.saveExternalDownload(bytes.inputStream(), "file.pdf", "application/pdf")
    }

    private fun saveChunkedPdf(bridge: DownloadBridge, bytes: ByteArray) {
        val id = bridge.startChunkedDownload("file.pdf", "application/pdf", bytes.size.toLong())
        assertThat(id).isNotEmpty()
        val chunks = bytes.toList().chunked(7)
        chunks.forEachIndexed { index, chunk ->
            bridge.appendChunk(id, Base64.encodeToString(chunk.toByteArray(), Base64.NO_WRAP), index, chunks.size)
        }
        bridge.finishChunkedDownload(id)
    }

    private fun awaitSavePrompt(): Intent {
        val app = shadowOf(context.applicationContext as android.app.Application)
        var started: Intent? = null
        awaitCondition("System save dialog did not open") {
            if (started == null) started = app.nextStartedActivity
            started != null
        }
        return requireNotNull(started).also {
            assertThat(it.component?.className).isEqualTo(DownloadSaveActivity::class.java.name)
        }
    }

    private fun registerDocumentsProvider(rename: (String, Int) -> String = { name, _ -> name }): DownloadDocumentsProvider {
        val provider = DownloadDocumentsProvider(File(context.cacheDir, "documents").apply { mkdirs() }, rename)
        provider.attachInfo(context, ProviderInfo().apply {
            authority = provider.authority
            exported = true
            grantUriPermissions = true
        })
        ShadowContentResolver.registerProviderInternal(provider.authority, provider)
        context.grantUriPermission(
            context.packageName,
            provider.treeUri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        )
        return provider
    }

    private fun assertDuplicatePdfNotifications(save: (DownloadBridge, ByteArray) -> Unit) {
        val provider = MediaDownloadsProvider(File(context.cacheDir, "media-downloads").apply { mkdirs() })
        provider.attachInfo(context, ProviderInfo().apply { authority = "media" })
        ShadowContentResolver.registerProviderInternal("media", provider)
        val bridge = bridge(DownloadLocationMode.SYSTEM_DOWNLOAD)
        val names = listOf("file.pdf", "file (1).pdf", "file (2).pdf")
        val uris = (1..3).map { ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, it.toLong()) }
        assertPdfNotifications(names, uris) { _, bytes -> save(bridge, bytes) }
    }

    private fun assertPdfNotifications(names: List<String>, uris: List<Uri>, save: (Int, ByteArray) -> Unit) {
        val notifications = mutableListOf<Notification>()
        val payloads = names.indices.map { "%PDF-1.4\ndownload $it\n%%EOF\n".toByteArray() }

        payloads.forEachIndexed { index, bytes ->
            save(index, bytes)
            awaitCondition("Download ${index + 1} did not complete") { downloadJob.children.none() }

            val posted = shadowOf(notificationManager).allNotifications
            assertThat(posted).hasSize(index + 1)
            assertThat(posted).containsAtLeastElementsIn(notifications)
            val completed = posted.single { it !in notifications }
            assertThat(completed.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
                .isEqualTo(Strings.notifDownloadComplete)
            notifications += completed

            notifications.forEachIndexed { savedIndex, notification ->
                val expectedName = names[savedIndex]
                val expectedUri = uris[savedIndex]
                val checkpoint = "$expectedName after ${index + 1} downloads"
                expect.withMessage("$checkpoint notification name")
                    .that(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
                    .isEqualTo(expectedName)
                val pendingIntent = notification.contentIntent
                expect.withMessage("$checkpoint open action").that(pendingIntent).isNotNull()
                if (pendingIntent != null) {
                    val intent = shadowOf(pendingIntent).savedIntent
                    expect.withMessage("$checkpoint intent action").that(intent.action).isEqualTo(Intent.ACTION_VIEW)
                    expect.withMessage("$checkpoint MIME type").that(intent.type).isEqualTo("application/pdf")
                    expect.withMessage("$checkpoint notification URI").that(intent.data).isEqualTo(expectedUri)
                    expect.withMessage("$checkpoint read permission")
                        .that(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
                    if (intent.data == expectedUri) {
                        val openedBytes = context.contentResolver.openInputStream(intent.data!!)?.use { it.readBytes() }
                        expect.withMessage("$checkpoint opened content").that(openedBytes).isEqualTo(payloads[savedIndex])
                    }
                }
                context.contentResolver.query(expectedUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use {
                    assertThat(it.moveToFirst()).isTrue()
                    assertThat(it.getString(0)).isEqualTo(expectedName)
                }
                val savedBytes = context.contentResolver.openInputStream(expectedUri)?.use { it.readBytes() }
                assertWithMessage("$checkpoint saved content").that(savedBytes).isEqualTo(payloads[savedIndex])
            }
        }
    }

    private fun awaitCondition(message: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        assertWithMessage(message).that(condition()).isTrue()
    }

    private class DownloadDocumentsProvider(
        private val directory: File,
        private val rename: (String, Int) -> String
    ) : ContentProvider() {
        private data class SavedDocument(val file: File, val values: ContentValues)

        val authority = "downloads.test.documents"
        val treeUri: Uri = DocumentsContract.buildTreeDocumentUri(authority, "downloads")
        var failWrite = false
        var deleted = 0
        val requestedNames = mutableListOf<String>()
        private val documents = linkedMapOf<String, SavedDocument>()

        override fun onCreate(): Boolean = true

        override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
            if (method == "android:deleteDocument") {
                val uri = requireNotNull(extras?.getParcelable<Uri>("uri"))
                check(documents.remove(DocumentsContract.getDocumentId(uri))?.file?.delete() == true)
                deleted++
                return Bundle()
            }
            if (method != "android:createDocument") return super.call(method, arg, extras)
            val arguments = requireNotNull(extras)
            val parentUri = requireNotNull(arguments.getParcelable<Uri>("uri"))
            require(parentUri.authority == authority && DocumentsContract.getDocumentId(parentUri) == "downloads")
            val requestedName = requireNotNull(arguments.getString(Document.COLUMN_DISPLAY_NAME))
            requestedNames += requestedName
            val index = documents.size + 1
            val id = "download:$index"
            val file = File(directory, index.toString())
            check(file.createNewFile())
            documents[id] = SavedDocument(file, ContentValues().apply {
                put(Document.COLUMN_DOCUMENT_ID, id)
                put(Document.COLUMN_DISPLAY_NAME, rename(requestedName, index))
                put(Document.COLUMN_MIME_TYPE, requireNotNull(arguments.getString(Document.COLUMN_MIME_TYPE)))
                put(Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_WRITE)
            })
            val uri = if (DocumentsContract.isTreeUri(parentUri)) {
                DocumentsContract.buildDocumentUriUsingTree(parentUri, id)
            } else {
                DocumentsContract.buildDocumentUri(authority, id)
            }
            return Bundle().apply { putParcelable("uri", uri) }
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val columns = projection ?: arrayOf(
                Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
                Document.COLUMN_FLAGS, Document.COLUMN_SIZE
            )
            val id = DocumentsContract.getDocumentId(uri)
            val rows = when {
                uri == DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, "downloads") -> documents.values.toList()
                id == "downloads" -> listOf(SavedDocument(directory, ContentValues().apply {
                    put(Document.COLUMN_DOCUMENT_ID, "downloads")
                    put(Document.COLUMN_DISPLAY_NAME, "Downloads")
                    put(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
                    put(Document.COLUMN_FLAGS, Document.FLAG_DIR_SUPPORTS_CREATE)
                }))
                else -> listOfNotNull(documents[id])
            }
            return MatrixCursor(columns).apply {
                rows.forEach { document ->
                    addRow(columns.map { column ->
                        if (column == Document.COLUMN_SIZE) document.file.length() else document.values[column]
                    }.toTypedArray())
                }
            }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            if (failWrite && "w" in mode) throw SecurityException("Write access lost")
            val file = documents[DocumentsContract.getDocumentId(uri)]?.file ?: throw FileNotFoundException(uri.toString())
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }

        override fun getType(uri: Uri): String? =
            if (DocumentsContract.getDocumentId(uri) == "downloads") Document.MIME_TYPE_DIR
            else documents[DocumentsContract.getDocumentId(uri)]?.values?.getAsString(Document.COLUMN_MIME_TYPE)

        override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private class MediaDownloadsProvider(
        private val directory: File,
        private val reusePendingRows: Boolean = false
    ) : ContentProvider() {
        private data class Download(val file: File, val values: ContentValues, val requestedName: String)

        private val downloads = linkedMapOf<Uri, Download>()
        private var nextId = 1L
        val firstWriteStarted = CountDownLatch(1)

        override fun onCreate(): Boolean = true

        @Synchronized
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            require(uri == MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            val storedValues = ContentValues(requireNotNull(values))
            val requestedName = requireNotNull(storedValues.getAsString(OpenableColumns.DISPLAY_NAME))
            if (reusePendingRows && storedValues.getAsInteger(MediaStore.Downloads.IS_PENDING) == 1) {
                downloads.entries.firstOrNull { (_, download) ->
                    download.requestedName == requestedName &&
                        download.values.getAsInteger(MediaStore.Downloads.IS_PENDING) == 1
                }?.let { return it.key }
            }
            var file = File(directory, requestedName)
            var suffix = 1
            while (file.exists()) {
                file = File(directory, "${requestedName.substringBeforeLast('.')} (${suffix++}).${requestedName.substringAfterLast('.')}")
            }
            check(file.createNewFile())
            storedValues.put(OpenableColumns.DISPLAY_NAME, file.name)
            val insertedUri = ContentUris.withAppendedId(uri, nextId++)
            downloads[insertedUri] = Download(file, storedValues, requestedName)
            return insertedUri
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val (file, delayFirstWrite) = synchronized(this) {
                val file = downloads[uri]?.file ?: throw FileNotFoundException(uri.toString())
                val delayFirstWrite = reusePendingRows && 'w' in mode && firstWriteStarted.count > 0
                if (delayFirstWrite) firstWriteStarted.countDown()
                file to delayFirstWrite
            }
            if (delayFirstWrite) Thread.sleep(500)
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode))
        }

        @Synchronized
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            return MatrixCursor(columns).apply {
                downloads[uri]?.let { download ->
                    addRow(columns.map { column ->
                        when (column) {
                            OpenableColumns.SIZE -> download.file.length()
                            else -> download.values[column]
                        }
                    }.toTypedArray())
                }
            }
        }

        @Synchronized
        override fun getType(uri: Uri): String? = downloads[uri]?.values?.getAsString(MediaStore.MediaColumns.MIME_TYPE)

        @Synchronized
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            val download = downloads[uri] ?: return 0
            download.values.putAll(requireNotNull(values))
            return 1
        }

        @Synchronized
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            val download = downloads.remove(uri) ?: return 0
            download.file.delete()
            return 1
        }
    }
}
