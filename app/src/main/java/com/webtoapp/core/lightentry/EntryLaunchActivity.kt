package com.webtoapp.core.lightentry

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.webtoapp.data.repository.WebAppRepository
import org.koin.android.ext.android.inject
import com.webtoapp.core.host.AdvancedAppTypes
import com.webtoapp.core.i18n.Strings
import com.webtoapp.data.dao.EntryProject
import com.webtoapp.ui.appearance.HostAppearanceTheme
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.DataBackupScreen
import com.webtoapp.ui.webview.WebViewActivity
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

class EntryLaunchActivity : ComponentActivity() {
    private val projects: WebAppRepository by inject()
    private val bindings by lazy { getSharedPreferences("entry_bindings", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val caller = callingPackage
        val id = EntryIdentity.projectFor(caller)
        if (caller == null || id == null || intent.action != "com.webtoapp.entry.OPEN_V1") {
            finish()
            return
        }
        lifecycleScope.launch {
            val signer = withContext(Dispatchers.IO) { callerSigner(caller) }
            if (signer == null) return@launch reject()
            val key = "$caller:$signer"
            val bound = bindings.getString(key, null)
            val matches = projects.entryMatches(bound ?: id)
            val app = matches.singleOrNull()
            when {
                matches.size > 1 -> reject()
                app == null -> recover(key, signer)
                bound == null && app.entrySigner != signer -> reject()
                else -> open(app)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun callerSigner(pkg: String): String? {
        val signatures = try {
            if (Build.VERSION.SDK_INT >= 28) {
                packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners
            } else packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        val cert = signatures?.singleOrNull() ?: return null
        return MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun reject() {
        Toast.makeText(this, Strings.entryConflict, Toast.LENGTH_LONG).show()
        finish()
    }

    private suspend fun open(app: EntryProject) {
        if (AdvancedAppTypes.awaitUsable(this, app.appType)) {
            startActivity(WebViewActivity.buildShortcutLaunchIntent(this, app.id))
        } else {
            Toast.makeText(this, Strings.advancedFeaturesOff, Toast.LENGTH_LONG).show()
        }
        finish()
    }

    private fun recover(key: String, signer: String) {
        setContent {
            HostAppearanceTheme {
                var backup by remember { mutableStateOf(false) }
                if (backup) {
                    DataBackupScreen(koinViewModel(), onBack = { finish() })
                } else {
                    val apps by remember(projects) { projects.entryProjects() }.collectAsState(initial = emptyList())
                    var selected by remember { mutableStateOf<EntryProject?>(null) }
                    WtaScreen(title = Strings.entryMode, onBack = { finish() }) { _ ->
                        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            item {
                                Text(Strings.entryMissingProject)
                                WtaButton(onClick = { backup = true }, text = Strings.dataBackupTitle)
                            }
                            item { Text(Strings.entryRebind) }
                            items(apps, key = { it.id }) { app ->
                                WtaSettingCard {
                                    WtaSelectableRow(
                                        title = app.name, subtitle = app.url, selected = selected?.id == app.id,
                                        onClick = { selected = app }
                                    )
                                }
                            }
                        }
                    }
                    selected?.let { choice ->
                        WtaAlertDialog(
                            onDismissRequest = { selected = null },
                            title = Strings.entryRebind,
                            content = { Text("${Strings.entryTrust}\n\n${choice.name}\n${callingPackage}\nSHA-256 $signer") },
                            confirmButton = {
                                WtaButton(onClick = {
                                    selected = null
                                    lifecycleScope.launch {
                                        val current = projects.entryMatches(choice.entryId).singleOrNull()
                                        if (current?.id != choice.id) return@launch reject()
                                        bindings.edit().putString(key, current.entryId).apply()
                                        open(current)
                                    }
                                }, text = Strings.btnConfirm)
                            },
                            dismissButton = {
                                WtaButton(onClick = { selected = null }, text = Strings.btnCancel)
                            }
                        )
                    }
                }
            }
        }
    }
}
