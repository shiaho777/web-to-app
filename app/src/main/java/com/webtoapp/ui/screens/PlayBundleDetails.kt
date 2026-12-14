package com.webtoapp.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.android.aapt.Resources
import com.webtoapp.core.apkbuilder.ApkBuildCache
import com.webtoapp.core.host.files.DocumentSource
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.ZipFile

private data class BundleDetails(
    val packageName: String,
    val version: String,
    val code: String,
    val target: String,
    val checksum: String
)

private fun Resources.XmlElement.attribute(name: String): String =
    attributeList.firstOrNull { it.name == name }?.value.orEmpty()

private fun readManifest(source: DocumentSource): Resources.XmlElement = ZipFile(source.file).use { zip ->
    val manifest = requireNotNull(zip.getEntry("base/manifest/AndroidManifest.xml"))
    require(manifest.size in 1L..4L * 1024 * 1024)
    val root = zip.getInputStream(manifest).use { Resources.XmlNode.parseFrom(it) }.element
    require(root.name == "manifest" && root.attribute("package").isNotBlank())
    root
}

@Composable
internal fun PlayBundleDetails(source: DocumentSource, dismiss: () -> Unit) {
    val context = LocalContext.current
    var details by remember(source) { mutableStateOf<BundleDetails?>(null) }
    var error by remember(source) { mutableStateOf<String?>(null) }
    LaunchedEffect(source) {
        try {
            details = withContext(Dispatchers.IO) {
                check(source.matchesFile())
                val manifest = readManifest(source)
                val sdk = manifest.childList.firstOrNull { it.element.name == "uses-sdk" }?.element
                val hash = ApkBuildCache(context.applicationContext).fileSha256(source.file)
                check(source.matchesFile())
                BundleDetails(manifest.attribute("package"), manifest.attribute("versionName"),
                    manifest.attribute("versionCode"), sdk?.attribute("targetSdkVersion").orEmpty(), hash)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = if (withContext(Dispatchers.IO) { source.matchesFile() }) Strings.playInvalid else Strings.fileSourceChanged
        }
    }
    WtaAlertDialog(
        onDismissRequest = dismiss,
        icon = Icons.Outlined.Inventory2,
        title = source.file.name,
        content = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                val info = details
                when {
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    info == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    else -> SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(WtaSpacing.Small)) {
                            for ((label, value) in listOf(
                                Strings.webViewPackage to info.packageName,
                                Strings.versionName to info.version,
                                Strings.versionCode to info.code,
                                Strings.playTarget to info.target,
                                Strings.buildSummaryLocation to source.file.path,
                                Strings.sha256Prefix to info.checksum
                            )) {
                                if (value.isBlank()) continue
                                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(dismiss) { Text(Strings.close) } },
        dismissButton = {
            details?.let { info ->
                TextButton({
                    context.getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText(Strings.sha256Prefix, info.checksum))
                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, Strings.copiedToClipboard, Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(WtaSize.IconSmall))
                    Spacer(Modifier.width(WtaSpacing.Small))
                    Text(Strings.sha256Prefix)
                }
            }
        }
    )
}
