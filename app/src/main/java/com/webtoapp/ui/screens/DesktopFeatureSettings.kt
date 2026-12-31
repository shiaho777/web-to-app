package com.webtoapp.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.activation.ActivationCode
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.plugin.PluginStore
import com.webtoapp.data.model.ApkExportConfig
import com.webtoapp.data.model.ProjectProxyMode
import com.webtoapp.data.model.RemoteActivationConfig
import com.webtoapp.data.model.RemoteActivationOfflinePolicy
import com.webtoapp.data.model.RemoteActivationTrustMode
import com.webtoapp.data.model.WebApp
import com.webtoapp.data.model.activeHostsMapping
import com.webtoapp.data.model.activeHttp3
import com.webtoapp.data.model.hasProjectProxy
import com.webtoapp.data.model.projectProxyMode
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun DesktopFeatureSettings(
    source: WebApp,
    draft: WebApp,
    busy: Boolean,
    godot: Boolean,
    update: (WebApp) -> Unit
) {
    val web = draft.webViewConfig
    val export = draft.apkExportConfig ?: ApkExportConfig()
    val encryption = export.encryptionConfig
    val needsPassword = (!godot && web.projectProxyMode == ProjectProxyMode.STATIC && web.proxyUsername.isNotBlank()) ||
        (draft.activationEnabled && draft.activationRemoteConfig?.enabled == true)
    val descriptions = LocalShowDescriptions.current
    val context = LocalContext.current
    val flags = listOf(encryption.enabled, draft.activationEnabled)
    val active = flags.count { it }
    WtaSettingCard(contentPadding = PaddingValues(0.dp)) {
        BuildGroup(Strings.desktopAccess, Icons.Outlined.Lock, "$active / ${flags.size}", !busy) {
            WtaToggleRow(title = Strings.resourceEncryption, checked = encryption.enabled,
                subtitle = Strings.desktopPasswordRequired.takeIf {
                    needsPassword && (!encryption.enabled || encryption.customPassword.orEmpty().length < 8 || encryption.customPassword.isNullOrBlank())
                },
                enabled = !busy && source.apkExportConfig?.encryptionConfig?.enabled != true,
                onCheckedChange = { update(draft.copy(apkExportConfig = export.copy(encryptionConfig = encryption.copy(enabled = it)))) })
            AnimatedVisibility(encryption.enabled, enter = WtaExpandIn, exit = WtaShrinkOut) {
                BuildSecretField(value = encryption.customPassword.orEmpty(), enabled = !busy,
                    onValueChange = { update(draft.copy(apkExportConfig = export.copy(encryptionConfig = encryption.copy(customPassword = it)))) },
                    label = Strings.enterEncryptionPassword,
                    supportingText = Strings.desktopSecretHint.takeIf { descriptions },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal))
            }
            WtaToggleRow(title = Strings.activationCode, checked = draft.activationEnabled,
                enabled = !busy && !source.activationEnabled,
                onCheckedChange = { update(draft.copy(activationEnabled = it, activationRequireEveryTime = true)) })
            AnimatedVisibility(draft.activationEnabled, enter = WtaExpandIn, exit = WtaShrinkOut) {
                Column(Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())) {
                    val remote = draft.activationRemoteConfig ?: RemoteActivationConfig(offlinePolicy = RemoteActivationOfflinePolicy.DENY)
                    fun updateRemote(value: RemoteActivationConfig) {
                        update(draft.copy(activationRemoteConfig = value))
                    }
                    WtaToggleRow(title = Strings.activationModeRemote, checked = remote.enabled, enabled = !busy && !source.activationEnabled,
                        subtitle = Strings.desktopOnlineHint.takeIf { descriptions },
                        onCheckedChange = { updateRemote(remote.copy(enabled = it)) })
                    if (remote.enabled) {
                        val pinned = remote.trustMode == RemoteActivationTrustMode.PINNED
                        val editable = !busy && !source.activationEnabled
                        Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal), verticalArrangement = Arrangement.spacedBy(WtaSpacing.ContentGap)) {
                            WtaTextField(remote.verifyUrl, {
                                updateRemote(remote.copy(verifyUrl = it, pinnedCertHost = it.toHttpUrlOrNull()?.host.orEmpty(),
                                    pinnedCertificate = if (remote.verifyUrl.toHttpUrlOrNull()?.host == it.toHttpUrlOrNull()?.host) remote.pinnedCertificate else ""))
                            }, label = Strings.remoteActivationUrlLabel, enabled = editable, singleLine = true, modifier = Modifier.fillMaxWidth())
                            WtaTextField(remote.publicKeyBase64, { updateRemote(remote.copy(publicKeyBase64 = it)) },
                                label = Strings.remoteActivationPublicKeyLabel, enabled = editable, maxLines = 4, modifier = Modifier.fillMaxWidth())
                        }
                        WtaToggleRow(title = Strings.remoteActivationTrustPinned, checked = pinned, enabled = editable,
                            onCheckedChange = {
                                updateRemote(remote.copy(trustMode = if (it) RemoteActivationTrustMode.PINNED else RemoteActivationTrustMode.SYSTEM,
                                    pinnedCertHost = remote.verifyUrl.toHttpUrlOrNull()?.host.orEmpty()))
                            })
                        if (pinned) {
                            WtaTextField(remote.pinnedCertificate, { updateRemote(remote.copy(pinnedCertificate = it)) },
                                enabled = editable, label = Strings.remoteActivationPinnedCertLabel, maxLines = 4,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal))
                        }
                    } else if (source.activationEnabled) {
                        Text(Strings.activationSectionCodesCount(draft.activationCodeList.size),
                            modifier = Modifier.padding(horizontal = WtaSpacing.RowHorizontal), style = MaterialTheme.typography.bodySmall)
                    } else {
                        BuildSecretField(value = draft.activationCodeList.firstOrNull()?.code.orEmpty(), enabled = !busy,
                            onValueChange = { update(draft.copy(activationCodeList = listOf(ActivationCode(it)))) },
                            label = Strings.inputActivationCode,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal))
                    }
                }
            }
        }
        if (godot) return@WtaSettingCard
        val systemBrowser = export.engineType != "GECKOVIEW"
        val networkFlags = buildList {
            add(web.hasProjectProxy)
            add(web.activeHostsMapping)
            if (systemBrowser) add(web.activeHttp3)
            add(draft.adBlockEnabled)
        }
        BuildGroup(Strings.sectionNetworkAccess, Icons.Outlined.Public,
            "${networkFlags.count { it }} / ${networkFlags.size}", !busy) {
            ProjectProxyRows(web, !busy, true) { update(draft.copy(webViewConfig = it)) }
            ProjectHostsRows(web, !busy) { update(draft.copy(webViewConfig = it)) }
            if (systemBrowser) {
                ProjectHttp3Row(web, !busy, desktopQuicHint()) { update(draft.copy(webViewConfig = it)) }
            }
            WtaToggleRow(title = Strings.adBlocking, checked = draft.adBlockEnabled, enabled = !busy,
                onCheckedChange = { update(draft.copy(adBlockEnabled = it)) })
            AnimatedVisibility(draft.adBlockEnabled, enter = WtaExpandIn, exit = WtaShrinkOut) {
                WtaTextField(draft.adBlockRules.joinToString("\n"), {
                    update(draft.copy(adBlockRules = it.lines()))
                }, label = Strings.customBlockRules, enabled = !busy, minLines = 2, maxLines = 6,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WtaSpacing.RowHorizontal, vertical = WtaSpacing.ContentGap))
            }
        }
        val store = remember(context) { PluginStore.getInstance(context) }
        val loading by store.isLoading.collectAsState()
        BuildGroup(Strings.menuExtensionModules, Icons.Outlined.Extension,
            if (draft.pluginsEnabled) draft.pluginIds.size.takeIf { it > 0 }?.toString() ?: Strings.enabled else "0", !busy) {
            if (loading) {
                WtaLoadingIndicator(modifier = Modifier.padding(WtaSpacing.RowHorizontal), size = 22.dp)
                return@BuildGroup
            }
            val modules = remember(store) { store.getAllPlugins() }
            if (modules.isEmpty()) {
                Text(Strings.pluginsEmpty, Modifier.padding(horizontal = WtaSpacing.RowHorizontal),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val selected = store.effectiveIds(draft.pluginsEnabled, draft.pluginIds)
            for (plugin in modules) {
                WtaToggleRow(title = plugin.name, checked = plugin.id in selected, enabled = !busy,
                    onCheckedChange = {
                        val ids = if (it) selected + plugin.id else selected - plugin.id
                        update(draft.copy(pluginsEnabled = ids.isNotEmpty(), pluginIds = ids))
                    })
            }
        }
    }
}

private fun desktopQuicHint(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "直连时从首次请求就尝试 QUIC。连接失败时自动协商 HTTP/2 或 HTTP/1.1。"
    AppLanguage.ENGLISH -> "Try QUIC on the first direct request. If the connection fails, negotiate HTTP/2 or HTTP/1.1."
    AppLanguage.ARABIC -> "جرّب QUIC عند أول اتصال مباشر. عند فشل الاتصال يتم التفاوض على HTTP/2 أو HTTP/1.1."
    AppLanguage.PORTUGUESE -> "Tenta QUIC na primeira conexão direta. Se falhar, negocia HTTP/2 ou HTTP/1.1."
    AppLanguage.SPANISH -> "Prueba QUIC en la primera conexión directa. Si falla, negocia HTTP/2 o HTTP/1.1."
    AppLanguage.FRENCH -> "Essaie QUIC dès la première connexion directe. En cas d’échec, négocie HTTP/2 ou HTTP/1.1."
    AppLanguage.GERMAN -> "Versucht QUIC bei der ersten direkten Verbindung. Schlägt sie fehl, wird HTTP/2 oder HTTP/1.1 ausgehandelt."
    AppLanguage.RUSSIAN -> "При первом прямом подключении используется QUIC. При неудаче выбирается HTTP/2 или HTTP/1.1."
    AppLanguage.JAPANESE -> "直接接続では初回から QUIC を試し、接続できない場合は HTTP/2 または HTTP/1.1 を使います。"
    AppLanguage.KOREAN -> "직접 연결 시 첫 요청부터 QUIC을 시도합니다. 연결에 실패하면 HTTP/2 또는 HTTP/1.1을 사용합니다."
}
