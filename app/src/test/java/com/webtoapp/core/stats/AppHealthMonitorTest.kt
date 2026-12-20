package com.webtoapp.core.stats

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.webtoapp.data.database.AppDatabase
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.AppType
import com.webtoapp.data.model.CustomCaCertificate
import com.webtoapp.data.model.MultiWebConfig
import com.webtoapp.data.model.MultiWebSite
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.WebViewConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.internal.platform.Platform
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.IOException
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class AppHealthMonitorTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val originalPlatform = Platform.get()
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(), AppDatabase::class.java
    ).allowMainThreadQueries().build()
    private val device = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
    private val repository = AppStatsRepository(db.appUsageStatsDao())
    private val automatic = MutableStateFlow<Boolean?>(true)
    private val monitor = AppHealthMonitor(repository, db.webAppDao().getHttpWebApps(), automatic.filterNotNull()) { device }
    private val loopback = InetAddress.getByName("127.0.0.1")
    private lateinit var site: ServerSocket
    private val url get() = "https://127.0.0.1:${site.localPort}/"
    private val trustUser = NetworkTrustConfig(trustUserCa = true)

    @Before
    fun start() {
        Platform.resetForTests()
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=Private site")
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            name, BigInteger.ONE, Date(now - 60_000), Date(now + 3_600_000), name, keys.public
        )
        builder.addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.iPAddress, "127.0.0.1")))
        val certificate = JcaX509CertificateConverter().getCertificate(
            builder.build(JcaContentSignerBuilder("SHA256withRSA").build(keys.private))
        )
        val roots = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }.trustManagers.filterIsInstance<X509TrustManager>().single().acceptedIssuers
        device.setCertificateEntry("system:test", roots.first())
        device.setCertificateEntry("user:site", certificate)
        val password = charArrayOf()
        val serverKeys = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("site", keys.private, password, arrayOf(certificate))
        }
        val managers = KeyManagerFactory.getInstance("SunX509", "SunJSSE").apply { init(serverKeys, password) }
        val tls = SSLContext.getInstance("TLS", "SunJSSE").apply { init(managers.keyManagers, null, null) }
        site = tls.serverSocketFactory.createServerSocket(0, 10, loopback)
        serve(site) { if (it.startsWith("HEAD ")) "405 Method Not Allowed" else "200 OK" }
    }

    private fun serve(server: ServerSocket, response: (String) -> String) = thread(isDaemon = true) {
        while (!server.isClosed) {
            try {
                server.accept().use { socket ->
                    socket.soTimeout = 5000
                    val reader = socket.getInputStream().bufferedReader()
                    val request = reader.readLine() ?: return@use
                    while (!reader.readLine().isNullOrEmpty()) Unit
                    val headers = "HTTP/1.1 ${response(request)}\r\nConnection: close\r\nContent-Length: 0\r\n\r\n"
                    socket.getOutputStream().write(headers.toByteArray())
                }
            } catch (failure: IOException) {
                if (!server.isClosed && failure !is SSLException && failure !is SocketException) throw failure
            }
        }
    }

    @After
    fun stop() {
        Platform.resetForTests(originalPlatform)
        site.close()
        monitor.destroy()
        db.close()
    }

    private suspend fun project(
        trust: NetworkTrustConfig = NetworkTrustConfig(),
        antiCapture: Boolean = false,
        address: String = url
    ): WebApp {
        val app = WebApp(
            name = "Private site",
            url = address,
            apkExportConfig = ApkExportConfig(networkTrustConfig = trust),
            webViewConfig = WebViewConfig(antiCapture = antiCapture)
        )
        return app.copy(id = db.webAppDao().insert(app))
    }

    private suspend fun check(app: WebApp) =
        requireNotNull(monitor.checkUrl(HealthKey(app.id), HealthTarget(app.url, app.updatedAt)))

    private suspend fun checkLocal(response: (String) -> String): AppHealthRecord =
        ServerSocket(0, 10, loopback).use { server ->
            serve(server, response)
            check(project(address = "http://127.0.0.1:${server.localPort}/"))
        }

    @Test
    fun disabledColdStartAndHomeWaitForPreferencesAndPreserveManualMultiSiteHistory(): Unit = runBlocking {
        automatic.value = null
        ServerSocket(0, 10, loopback).use { server ->
            val requests = AtomicInteger()
            serve(server) {
                requests.incrementAndGet()
                "200 OK"
            }
            val address = "http://127.0.0.1:${server.localPort}"
            val sites = listOf("a", "b").map { MultiWebSite(id = it, name = it, url = "$address/$it") }
            val id = db.webAppDao().insert(
                WebApp(name = "Multi", url = "", appType = AppType.MULTI_WEB, multiWebConfig = MultiWebConfig(sites = sites))
            )
            val targets = monitor.targets.first()
            assertThat(targets).hasSize(2)
            monitor.startMonitoring()
            val home = async { monitor.checkHomeUrls(targets) }
            val visible = async { monitor.homeSites.first() }
            withTimeout(5_000) { automatic.subscriptionCount.first { it == 3 } }
            assertThat(home.isCompleted).isFalse()
            assertThat(visible.isCompleted).isFalse()
            automatic.value = false
            home.await()
            assertThat(visible.await()).isEmpty()
            monitor.checkHomeUrls(targets)
            assertThat(requests.get()).isEqualTo(0)
            monitor.checkUrls(targets)
            assertThat(monitor.sites.first().projectHealth()).isEqualTo(HealthStatus.ONLINE)
            assertThat(monitor.homeSites.first()).isEmpty()
            automatic.value = true
            assertThat(monitor.homeSites.first().projectHealth()).isEqualTo(HealthStatus.ONLINE)
            monitor.checkHomeUrls(targets)
            automatic.value = false
            assertThat(monitor.homeSites.first()).isEmpty()
            assertThat(requests.get()).isEqualTo(2)
            for (site in sites) {
                assertThat(repository.getHealthHistory(HealthKey(id, site.id), 0).first()).hasSize(1)
            }
        }
    }

    private fun Socket.readRequest(): String {
        soTimeout = 3000
        val input = getInputStream().bufferedReader()
        val line = checkNotNull(input.readLine())
        while (!input.readLine().isNullOrEmpty()) Unit
        return line
    }

    private fun Socket.assertDisconnected() {
        val end = try {
            getInputStream().read()
        } catch (_: SocketException) {
            -1
        }
        assertThat(end).isEqualTo(-1)
    }

    @Test
    fun disablingStopsActiveAndQueuedHomeChecksWithoutSavingOfflineResults(): Unit = runBlocking {
        ServerSocket(0, 10, loopback).use { server ->
            server.soTimeout = 5000
            repeat(6) { project(address = "http://127.0.0.1:${server.localPort}/$it") }
            val targets = monitor.targets.first()
            val home = async(Dispatchers.IO) { monitor.checkHomeUrls(targets) }
            val sockets = List(5) { server.accept() }
            try {
                sockets.forEach { assertThat(it.readRequest()).startsWith("HEAD ") }
                automatic.value = false
                sockets.forEach { it.assertDisconnected() }
                withTimeout(3000) { home.await() }
                assertThat(monitor.sites.first().mapNotNull { it.record }).isEmpty()
                server.soTimeout = 250
                assertThrows(SocketTimeoutException::class.java) {
                    server.accept().close()
                }
            } finally {
                sockets.forEach { it.close() }
            }
        }
    }

    @Test
    fun monitoringCancelsFallbackGetAndResumesAfterReenabling(): Unit = runBlocking {
        ServerSocket(0, 10, loopback).use { server ->
            server.soTimeout = 5000
            val app = project(address = "http://127.0.0.1:${server.localPort}/")
            monitor.startMonitoring()
            server.accept().use { socket ->
                assertThat(socket.readRequest()).startsWith("HEAD ")
                socket.getOutputStream().write("HTTP/1.1 405 Method Not Allowed\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
            }
            server.accept().use { socket ->
                assertThat(socket.readRequest()).startsWith("GET ")
                automatic.value = false
                socket.assertDisconnected()
            }
            assertThat(repository.getRecentHealthRecords(app.id)).isEmpty()
            server.soTimeout = 0
            serve(server) { "200 OK" }
            automatic.value = true
            val result = withTimeout(5000) { repository.getLatestHealthRecord(app.id).filterNotNull().first() }
            assertThat(result.status).isEqualTo(HealthStatus.ONLINE)
            assertThat(repository.getRecentHealthRecords(app.id)).hasSize(1)
        }
    }

    @Test
    fun basicChallengeCountsAsReachableAndKeepsTheOriginalStatus() = runBlocking {
        val record = checkLocal { "401 Unauthorized\r\nWWW-Authenticate: Basic realm=\"Private\"" }
        assertThat(record.status).isEqualTo(HealthStatus.ONLINE)
        assertThat(record.responseTimeMs).isAtLeast(0L)
        assertThat(repository.getUptimePercent(record.appId)).isEqualTo(1f)
        val saved = repository.getHealthHistory(record.key, 0).first().single()
        assertThat(saved.httpStatusCode).isEqualTo(401)
        assertThat(saved.status).isEqualTo(HealthStatus.ONLINE)
    }

    @Test
    fun basicChallengeOnFinalResponseSurvivesRedirectsAndGetFallback() = runBlocking {
        val challenges = "401 Unauthorized\r\nWWW-Authenticate: Bearer realm=\"API\"\r\nWWW-Authenticate: bAsIc realm=\"Private\""
        val redirected = checkLocal {
            if (it.startsWith("HEAD / ")) "302 Found\r\nLocation: /private" else challenges
        }
        assertThat(redirected.httpStatusCode).isEqualTo(401)
        assertThat(redirected.status).isEqualTo(HealthStatus.ONLINE)
        for (unsupported in listOf("405 Method Not Allowed", "501 Not Implemented")) {
            val fallback = checkLocal { if (it.startsWith("GET ")) challenges else unsupported }
            assertThat(fallback.httpStatusCode).isEqualTo(401)
            assertThat(fallback.status).isEqualTo(HealthStatus.ONLINE)
        }
    }

    @Test
    fun unrelatedErrorsRemainOffline() = runBlocking {
        for (response in listOf(
            "401 Unauthorized",
            "401 Unauthorized\r\nWWW-Authenticate: Bearer realm=\"Basic\"",
            "401 Unauthorized\r\nWWW-Authenticate: BasicOther realm=\"Private\"",
            "401 Unauthorized\r\nProxy-Authenticate: Basic realm=\"Proxy\"",
            "403 Forbidden\r\nWWW-Authenticate: Basic realm=\"Private\"",
            "503 Unavailable\r\nWWW-Authenticate: Basic realm=\"Private\""
        )) {
            val record = checkLocal { response }
            assertThat(record.httpStatusCode).isEqualTo(response.take(3).toInt())
            assertThat(record.status).isEqualTo(HealthStatus.OFFLINE)
            assertThat(repository.getUptimePercent(record.appId)).isEqualTo(0f)
        }
    }

    @Test
    fun combinedBasicChallengeUsesTheSameLatencyThresholdAsSuccess() {
        val response = Response.Builder()
            .request(Request.Builder().url(url).build())
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .header("WWW-Authenticate", "Digest realm=\"a,b\", nonce=\"xyz\", Basic realm=\"private\"")
            .build()
        assertThat(AppHealthMonitor.healthStatus(response, 1999)).isEqualTo(HealthStatus.ONLINE)
        assertThat(AppHealthMonitor.healthStatus(response, 2000)).isEqualTo(HealthStatus.SLOW)
    }

    @Test
    fun sameAddressHonorsEachProjectAndStillVerifiesHostname() = runBlocking {
        val enabled = project(trustUser)
        val disabled = project()
        val protected = project(trustUser, antiCapture = true)
        val file = temp.newFile().apply { writeBytes(device.getCertificate("user:site").encoded) }
        val ca = CustomCaCertificate("site", "Site", file.absolutePath, "")
        val imported = project(NetworkTrustConfig(trustSystemCa = false, customCaCertificates = listOf(ca)))
        monitor.checkHomeUrls(monitor.targets.first())
        val records = monitor.sites.first().mapNotNull { it.record }.associateBy { it.appId }
        assertThat(records.getValue(enabled.id).httpStatusCode).isEqualTo(200)
        assertThat(records.getValue(disabled.id).errorMessage).isEqualTo("certificate")
        assertThat(records.getValue(protected.id).errorMessage).isEqualTo("certificate")
        assertThat(records.getValue(imported.id).httpStatusCode).isEqualTo(200)
        assertThat(check(project(trustUser, address = url.replace("127.0.0.1", "localhost"))).errorMessage).isEqualTo("hostname")
        file.delete()
        assertThat(check(imported).errorMessage).isEqualTo("ca_config")
    }

    @Test
    fun multiSiteProbesKeepSeparateTrustHistoryAndDiscardResultsAfterEditing() = runBlocking {
        val first = MultiWebSite(id = "docs", name = "Docs", url = url)
        val other = first.copy(id = "admin", webViewConfig = WebViewConfig(antiCapture = true))
        val config = MultiWebConfig(sites = listOf(first, other), sitesUseOwnConfig = true)
        val app = WebApp(
            name = "Multi",
            url = "",
            appType = AppType.MULTI_WEB,
            multiWebConfig = config,
            apkExportConfig = ApkExportConfig(networkTrustConfig = trustUser)
        )
        val id = db.webAppDao().insert(app)
        val key = HealthKey(id, first.id)
        val sibling = HealthKey(id, other.id)
        val targets = monitor.targets.first()
        assertThat(targets.keys).containsExactly(key, sibling)
        monitor.checkHomeUrls(targets)
        monitor.checkHomeUrls(targets)
        val sites = monitor.sites.first()
        assertThat(sites.projectHealth()).isEqualTo(HealthStatus.PARTIAL)
        assertThat(repository.getHealthHistory(key, 0).first().single().httpStatusCode).isEqualTo(200)
        assertThat(repository.getHealthHistory(sibling, 0).first().single().errorMessage).isEqualTo("certificate")
        val old = requireNotNull(sites.first { it.key == key }.record)
        db.webAppDao().update(app.copy(
            id = id,
            multiWebConfig = config.copy(sites = listOf(other.copy(enabled = false), first.copy(url = url + "new"))),
            updatedAt = old.checkedAt + 1
        ))
        assertThat(repository.saveHealthRecord(old, targets.getValue(key))).isFalse()
        val remaining = monitor.sites.first().single()
        assertThat(remaining.key).isEqualTo(key)
        assertThat(remaining.status).isEqualTo(HealthStatus.UNKNOWN)
        monitor.checkUrls(monitor.targets.first())
        assertThat(monitor.sites.first().single().record?.httpStatusCode).isEqualTo(200)
        assertThat(repository.getHealthHistory(sibling, 0).first()).hasSize(1)

        db.webAppDao().update(app.copy(
            id = id,
            multiWebConfig = config.copy(sites = listOf(first.copy(webViewConfig = WebViewConfig(antiCapture = false)))),
            webViewConfig = WebViewConfig(antiCapture = true),
            updatedAt = old.checkedAt + 2
        ))
        monitor.checkUrls(monitor.targets.first())
        assertThat(monitor.sites.first().single().record?.errorMessage).isEqualTo("certificate")
    }

    @Test
    fun redirectUsesProjectTrustAndOldResultsCannotOverwriteEdits() = runBlocking {
        val redirect = ServerSocket(0, 10, loopback)
        serve(redirect) { "302 Found\r\nLocation: $url" }
        try {
            val app = project(address = "http://127.0.0.1:${redirect.localPort}/")
            val old = check(app)
            assertThat(old.status).isEqualTo(HealthStatus.OFFLINE)
            val changed = app.copy(
                apkExportConfig = ApkExportConfig(networkTrustConfig = trustUser),
                updatedAt = old.checkedAt + 1
            )
            db.webAppDao().update(changed)
            assertThat(check(changed).httpStatusCode).isEqualTo(200)
            val stale = HealthTarget(app.url, app.updatedAt)
            assertThat(monitor.checkUrl(HealthKey(app.id), stale)).isNull()
            assertThat(repository.saveHealthRecord(old, stale)).isFalse()
            assertThat(repository.getHealthHistory(HealthKey(app.id), 0).first()).hasSize(2)
        } finally {
            redirect.close()
        }
    }
}
