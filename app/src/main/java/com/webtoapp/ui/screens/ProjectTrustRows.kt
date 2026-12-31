package com.webtoapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.model.CleartextMode
import com.webtoapp.data.model.CleartextPolicy
import com.webtoapp.data.model.NetworkTrustConfig
import com.webtoapp.data.model.WebViewConfig
import com.webtoapp.ui.animation.CardCollapseTransition
import com.webtoapp.ui.animation.CardExpandTransition
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.theme.ifDescriptionsShown
import com.webtoapp.util.NetworkTrustStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DesktopTrustSettings(
    projectId: Long,
    config: NetworkTrustConfig,
    busy: Boolean,
    web: WebViewConfig,
    gecko: Boolean,
    proxyTls: Boolean,
    updateWeb: (WebViewConfig) -> Unit,
    change: (NetworkTrustConfig) -> Unit
) {
    val count = Strings.importedCertificatesCount.replace("%d", config.customCaCertificates.size.toString())
    key(projectId) {
        WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
            BuildGroup(Strings.networkTrustTitle, Icons.Outlined.VerifiedUser,
                if (gecko && !proxyTls) config.trafficMode.title else count, !busy) {
                ProjectTrustRows(
                    config = config,
                    desktop = true,
                    busy = busy,
                    gecko = gecko,
                    proxyTls = proxyTls,
                    clientCertificateAuthEnabled = web.clientCertificateAuthEnabled,
                    onClientCertificateAuthEnabledChange = { updateWeb(web.copy(clientCertificateAuthEnabled = it)) },
                    change = change
                )
            }
        }
    }
}

@Composable
internal fun ProjectTrustRows(
    config: NetworkTrustConfig,
    desktop: Boolean,
    busy: Boolean = false,
    gecko: Boolean = false,
    proxyTls: Boolean = false,
    antiCapture: Boolean = false,
    clientCertificateAuthEnabled: Boolean,
    onClientCertificateAuthEnabledChange: (Boolean) -> Unit,
    change: (NetworkTrustConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    val latestChange by rememberUpdatedState(change)
    val latestConfig by rememberUpdatedState(config)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importing = true
            try {
                val certs = withContext(Dispatchers.IO) { NetworkTrustStorage.importCertificates(context, uri, desktop = desktop) }
                val combined = (latestConfig.customCaCertificates + certs)
                    .associateBy { it.sha256.lowercase() }.values.toList()
                require(combined.size <= 128)
                latestChange(latestConfig.copy(customCaCertificates = combined))
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = when ((e as? NetworkTrustStorage.InvalidCertificateException)?.reason) {
                    NetworkTrustStorage.InvalidReason.PRIVATE_KEY -> Strings.invalidCertificatePrivateKey
                    NetworkTrustStorage.InvalidReason.UNRECOGNIZED -> Strings.invalidCertificateUnrecognized
                    null -> Strings.invalidCertificate
                }
            } finally {
                importing = false
            }
        }
    }
    val enabled = !busy && !importing
    val sources: @Composable () -> Unit = {
        val hint = when {
            gecko -> Strings.proxyCaHint
            desktop -> desktopTrustHint()
            else -> Strings.trustSystemCaHint
        }
        WtaToggleRow(
            title = Strings.trustSystemCa, icon = Icons.Outlined.Security,
            checked = config.trustSystemCa, enabled = enabled, subtitle = hint.ifDescriptionsShown(),
            onCheckedChange = { change(config.copy(trustSystemCa = it)) }
        )
        if (!desktop) {
            WtaToggleRow(
                title = Strings.trustUserCa, icon = Icons.Outlined.AdminPanelSettings,
                checked = !antiCapture && config.trustUserCa, enabled = enabled && !antiCapture,
                subtitle = if (antiCapture) Strings.userCaPaused else Strings.trustUserCaHint.ifDescriptionsShown(),
                onCheckedChange = { change(config.copy(trustUserCa = it)) }
            )
        }
        WtaSettingRow(
            title = Strings.importCustomCa, enabled = enabled, icon = Icons.Outlined.UploadFile,
            subtitle = if (config.customCaCertificates.isEmpty()) Strings.importCustomCaHint.ifDescriptionsShown()
                else Strings.importedCertificatesCount.replace("%d", config.customCaCertificates.size.toString()),
            onClick = { picker.launch(arrayOf("*/*")) }
        ) {
            if (importing) WtaLoadingIndicator(size = 20.dp)
            else Text(Strings.btnImport, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        val missingCa = !config.trustSystemCa && (desktop || antiCapture || !config.trustUserCa) && config.customCaCertificates.isEmpty()
        val notice = when {
            error != null -> error
            missingCa && (desktop || antiCapture) -> Strings.importCustomCaHint
            missingCa -> Strings.preflightNoCaAnchorMessage
            else -> null
        }
        notice?.let { Text(it, Modifier.padding(WtaSpacing.RowHorizontal), color = MaterialTheme.colorScheme.error) }
        WtaPagedItems(config.customCaCertificates, 3, { it.displayName + " " + it.sha256 }) { _, cert ->
            WtaSettingRow(title = cert.displayName, subtitle = cert.sha256, enabled = enabled) {
                TextButton(enabled = enabled, onClick = {
                    change(config.copy(customCaCertificates = config.customCaCertificates - cert))
                }) { Text(Strings.btnDelete) }
            }
        }

    }
    val identity: @Composable () -> Unit = {
        WtaToggleRow(
            title = Strings.clientCertificateAuthTitle, icon = Icons.Outlined.Badge,
            checked = clientCertificateAuthEnabled, enabled = enabled,
            subtitle = (if (desktop) desktopIdentityHint() else Strings.clientCertificateAuthDescription).ifDescriptionsShown(),
            onCheckedChange = onClientCertificateAuthEnabledChange
        )
    }
    if (desktop) {
        if (!gecko || proxyTls) {
            sources()
        }
        if (!gecko) {
            identity()
        }
        CleartextPolicyRow(config, enabled, change)
    } else {
        WtaEditorPanels(
            listOf(Strings.editorTrustRoots, Strings.editorTrustClient, "HTTP"),
            listOf(
                listOf(Strings.trustSystemCa, Strings.trustUserCa, Strings.importCustomCa),
                listOf(Strings.clientCertificateAuthTitle),
                listOf(Strings.cleartextPolicyTitle)
            )
        ) { panel ->
            when (panel) {
                0 -> sources()
                1 -> identity()
                2 -> CleartextPolicyRow(config, enabled, change, inline = true)
            }
        }
    }
}

internal val CleartextMode.title: String
    get() = when (this) {
        CleartextMode.AUTO -> Strings.cleartextAuto
        CleartextMode.BLOCK -> Strings.cleartextNone
        CleartextMode.CUSTOM -> Strings.cleartextCustom
        CleartextMode.ALLOW_ALL -> Strings.cleartextAll
    }

@Composable
internal fun CleartextPolicyRow(config: NetworkTrustConfig, enabled: Boolean, onChange: (NetworkTrustConfig) -> Unit, inline: Boolean = false) {
    val mode = config.trafficMode
    val hosts = config.trafficHosts
    var expanded by rememberWtaSettingExpansion(Strings.cleartextPolicyTitle)
    if (!inline) WtaChoiceRow(
        title = Strings.cleartextPolicyTitle,
        icon = Icons.Outlined.Http,
        value = mode.title,
        enabled = enabled,
        isExpanded = expanded,
        onClick = { expanded = !expanded }
    )
    AnimatedVisibility(inline || expanded, enter = CardExpandTransition, exit = CardCollapseTransition) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap),
            verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)
        ) {
            if (inline) Text(Strings.cleartextPolicyTitle, Modifier.wtaSettingAnchor(Strings.cleartextPolicyTitle),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            WtaOptionGrid(CleartextMode.entries.map { option ->
                WtaOption(option.title, option == mode, enabled = enabled) {
                    onChange(config.copy(cleartextMode = option, cleartextTrafficPermitted = null, cleartextHosts = hosts))
                }
            }, 2, singleChoice = true)
            if (LocalShowDescriptions.current) {
                Text(
                    text = when (mode) {
                        CleartextMode.AUTO -> Strings.cleartextAutoHint
                        CleartextMode.BLOCK -> Strings.cleartextNoneHint
                        CleartextMode.CUSTOM -> Strings.cleartextHostsHint
                        CleartextMode.ALLOW_ALL -> Strings.cleartextRisk
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = WtaSpacing.ContentGap)
                )
            }
            val custom = mode == CleartextMode.CUSTOM
            AnimatedVisibility(custom || wtaSettingRequested(Strings.cleartextHostsLabel),
                enter = CardExpandTransition, exit = CardCollapseTransition) {
                val invalid = custom && CleartextPolicy.parseHosts(hosts) == null
                WtaTextField(
                    modifier = Modifier.fillMaxWidth().wtaSettingAnchor(Strings.cleartextHostsLabel),
                    label = Strings.cleartextHostsLabel,
                    value = hosts,
                    enabled = custom && enabled,
                    isError = invalid,
                    minLines = 2,
                    maxLines = 6,
                    supportingText = when {
                        invalid -> Strings.cleartextInvalid
                        !custom -> Strings.cleartextCustom
                        else -> null
                    },
                    onValueChange = {
                        onChange(config.copy(cleartextMode = CleartextMode.CUSTOM, cleartextTrafficPermitted = null, cleartextHosts = it))
                    }
                )
            }
        }
    }
}

private fun desktopTrustHint(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "关闭后，网页和子资源只信任本项目导入的 CA。请至少导入一张 CA 证书。"
    AppLanguage.ENGLISH -> "When off, pages and their resources trust only this project’s CAs. Import at least one CA certificate."
    AppLanguage.ARABIC -> "عند الإيقاف، تثق الصفحات ومواردها فقط بجهات التصديق المستوردة لهذا المشروع. استورد شهادة واحدة على الأقل."
    AppLanguage.PORTUGUESE -> "Se desativado, as páginas e seus recursos só confiam nas CAs do projeto. Importe pelo menos um certificado de CA."
    AppLanguage.SPANISH -> "Al desactivar esta opción, las páginas y sus recursos solo confían en las CA del proyecto. Importa al menos un certificado de CA."
    AppLanguage.FRENCH -> "Si cette option est désactivée, les pages et leurs ressources ne font confiance qu’aux AC du projet. Importez au moins un certificat d’AC."
    AppLanguage.GERMAN -> "Wenn diese Option aus ist, vertrauen Webseiten und ihre Ressourcen nur den CAs des Projekts. Importieren Sie mindestens ein CA-Zertifikat."
    AppLanguage.RUSSIAN -> "При отключении страницы и их ресурсы доверяют только центрам сертификации проекта. Импортируйте хотя бы один сертификат УЦ."
    AppLanguage.JAPANESE -> "オフにすると、ページとそのリソースはこのプロジェクトの CA のみを信頼します。CA 証明書を 1 枚以上インポートしてください。"
    AppLanguage.KOREAN -> "끄면 웹페이지와 하위 리소스는 이 프로젝트에 가져온 CA만 신뢰합니다. CA 인증서를 하나 이상 가져오세요."
}

private fun desktopIdentityHint(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "网站请求认证时，可在电脑上选择系统证书、智能卡、硬件令牌或 .p12、.pfx 文件。私钥不会打包进应用。"
    AppLanguage.ENGLISH -> "When a site requests authentication, choose a system certificate, smart card, hardware token or .p12/.pfx file on the computer. The private key stays out of the app package."
    AppLanguage.ARABIC -> "عندما يطلب الموقع المصادقة، اختر على الكمبيوتر شهادة النظام أو بطاقة ذكية أو رمزًا ماديًا أو ملف ‎.p12 أو ‎.pfx. لا يُضمَّن المفتاح الخاص في التطبيق."
    AppLanguage.PORTUGUESE -> "Quando o site pedir autenticação, escolha um certificado do sistema, cartão inteligente, token físico ou arquivo .p12 ou .pfx no computador. A chave privada fica fora do pacote."
    AppLanguage.SPANISH -> "Cuando el sitio pida autenticación, elige en el equipo un certificado del sistema, tarjeta inteligente, token físico o archivo .p12 o .pfx. La clave privada queda fuera del paquete."
    AppLanguage.FRENCH -> "À la demande du site, choisissez sur l’ordinateur un certificat système, une carte à puce, un jeton physique ou un fichier .p12 ou .pfx. La clé privée reste hors du paquet."
    AppLanguage.GERMAN -> "Wählen Sie bei Aufforderung am Computer ein Systemzertifikat, eine Smartcard, einen Hardware-Token oder eine .p12- oder .pfx-Datei. Der private Schlüssel bleibt außerhalb des App-Pakets."
    AppLanguage.RUSSIAN -> "По запросу сайта выберите на компьютере системный сертификат, смарт-карту, аппаратный токен или файл .p12 или .pfx. Закрытый ключ не включается в приложение."
    AppLanguage.JAPANESE -> "サイトの認証要求に応じて、パソコンでシステム証明書、スマートカード、ハードウェアトークン、または .p12／.pfx ファイルを選びます。秘密鍵はアプリに含まれません。"
    AppLanguage.KOREAN -> "사이트에서 인증을 요청하면 컴퓨터에서 시스템 인증서, 스마트 카드, 하드웨어 토큰 또는 .p12, .pfx 파일을 선택하세요. 개인 키는 앱에 포함되지 않습니다."
}
