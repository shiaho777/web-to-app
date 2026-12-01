package com.webtoapp.ui.webview

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import androidx.annotation.Keep
import androidx.webkit.ProcessGlobalConfig
import androidx.webkit.WebViewFeature
import com.webtoapp.BuildConfig
import com.webtoapp.core.engine.EngineType
import com.webtoapp.core.engine.EngineViewFactory
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.WebApp
import java.security.KeyStore
import java.security.Provider
import java.security.Security
import javax.net.ssl.ManagerFactoryParameters
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.TrustManagerFactorySpi

internal enum class PreviewTrust(
    val processSuffix: String,
    private val sharedActivity: Class<out WebViewActivity>,
    private val documentActivity: Class<out WebViewDocumentActivity>
) {
    HOST("", WebViewActivity::class.java, WebViewDocumentActivity::class.java),
    USER_AND_SYSTEM("previewSystemAndUserCa", UserCaPreviewActivity::class.java, UserCaDocumentActivity::class.java),
    USER_ONLY("previewUserCa", UserOnlyPreviewActivity::class.java, UserOnlyDocumentActivity::class.java),
    SYSTEM_ONLY("previewSystemCa", SystemCaPreviewActivity::class.java, SystemCaDocumentActivity::class.java);

    fun activity(document: Boolean): Class<out WebViewActivity> =
        if (document) documentActivity else sharedActivity

    companion object {
        fun forApp(context: Context, app: WebApp?): PreviewTrust {
            if (app == null) return HOST
            val export = app.apkExportConfig
            val policy = systemWebViewPolicy(export?.networkTrustConfig, app.webViewConfig.antiCapture, BuildConfig.DEBUG)
            if (policy == HOST) return HOST
            val engine = EngineViewFactory.resolveEngineType(export?.engineType, app.webViewConfig, context)
            return if (engine == EngineType.SYSTEM_WEBVIEW) policy else HOST
        }

        fun systemWebViewPolicy(trust: NetworkTrustConfig?, antiCapture: Boolean, debugHost: Boolean): PreviewTrust =
            when {
                trust?.trustUserCa == true && !antiCapture ->
                    if (trust.trustSystemCa) USER_AND_SYSTEM else USER_ONLY
                debugHost -> SYSTEM_ONLY
                else -> HOST
            }

        fun inProcess(context: Context): PreviewTrust {
            val name = if (Build.VERSION.SDK_INT >= 28) Application.getProcessName() else {
                context.getSystemService(ActivityManager::class.java).runningAppProcesses
                    ?.find { it.pid == Process.myPid() }?.processName
            }
            return entries.firstOrNull { it != HOST && name == "${context.packageName}:${it.processSuffix}" } ?: HOST
        }

        fun supportsSeparateData(context: Context): Boolean =
            WebViewFeature.isStartupFeatureSupported(context, WebViewFeature.STARTUP_FEATURE_SET_DATA_DIRECTORY_SUFFIX)
    }

    fun initialize(context: Context) {
        require(this != HOST)
        ProcessGlobalConfig.apply(ProcessGlobalConfig().setDataDirectorySuffix(context, processSuffix))
        com.webtoapp.core.network.NetworkModule.defaultClient
        PreviewTrustFactory.install(this)
    }
}

@Keep
internal class PreviewTrustFactory : TrustManagerFactorySpi() {
    private val delegate = TrustManagerFactory.getInstance(platformAlgorithm, platformProvider)

    override fun engineInit(store: KeyStore?) {
        delegate.init(store ?: previewAnchors())
    }

    override fun engineInit(parameters: ManagerFactoryParameters?) = delegate.init(parameters)

    override fun engineGetTrustManagers() = delegate.trustManagers

    private fun previewAnchors(): KeyStore {
        val androidStore = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        if (policy == PreviewTrust.USER_AND_SYSTEM) return androidStore
        val prefix = if (policy == PreviewTrust.SYSTEM_ONLY) "system:" else "user:"
        val selected = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        for (alias in androidStore.aliases()) {
            if (alias.startsWith(prefix)) selected.setCertificateEntry(alias, androidStore.getCertificate(alias))
        }
        return selected
    }

    companion object {
        private const val ALGORITHM = "WebToAppPreview"
        private lateinit var platformProvider: Provider
        private lateinit var platformAlgorithm: String
        private lateinit var policy: PreviewTrust

        fun install(trust: PreviewTrust) {
            require(trust != PreviewTrust.HOST)
            platformAlgorithm = TrustManagerFactory.getDefaultAlgorithm()
            platformProvider = TrustManagerFactory.getInstance(platformAlgorithm).provider
            policy = trust
            val provider = object : Provider(ALGORITHM, 1.0, "WebToApp preview trust anchors") {
                init {
                    put("TrustManagerFactory.$ALGORITHM", PreviewTrustFactory::class.java.name)
                }
            }
            check(Security.addProvider(provider) > 0)
            Security.setProperty("ssl.TrustManagerFactory.algorithm", ALGORITHM)
        }
    }
}

class UserCaPreviewActivity : WebViewActivity()
class UserCaDocumentActivity : WebViewDocumentActivity()
class UserOnlyPreviewActivity : WebViewActivity()
class UserOnlyDocumentActivity : WebViewDocumentActivity()
class SystemCaPreviewActivity : WebViewActivity()
class SystemCaDocumentActivity : WebViewDocumentActivity()
