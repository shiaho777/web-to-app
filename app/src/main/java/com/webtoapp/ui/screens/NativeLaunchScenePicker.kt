package com.webtoapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileOpen
import com.webtoapp.ui.design.WtaSectionDivider
import com.webtoapp.ui.design.WtaSettingRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.webtoapp.core.i18n.AppLanguage
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.shell.NativeLaunchScenes
import com.webtoapp.ui.design.WtaSpacing
import com.webtoapp.ui.design.wtaSettingAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun NativeLaunchScenePicker(document: String?, onChange: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by rememberUpdatedState(onChange)
    var invalid by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use {
                        NativeLaunchScenes.read(it).also(NativeLaunchScenes::parse)
                    }
                }
            }
            invalid = result.isFailure
            result.onSuccess(update)
        }
    }
    WtaSectionDivider()
    WtaSettingRow(
        title = nativeLaunchSceneTitle(), icon = Icons.Outlined.FileOpen,
        modifier = Modifier.wtaSettingAnchor(nativeLaunchSceneTitle()),
        subtitle = if (document.isNullOrBlank()) "JSON" else "JSON · " + document.toByteArray().size + " B",
        onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    ) {
        if (document != null) TextButton(onClick = {
            invalid = false
            update(null)
        }) { Text(Strings.remove) }
        else Text(Strings.btnImport, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
    Column(Modifier.padding(horizontal = WtaSpacing.RowHorizontal)) {
        if (invalid) {
            Text(when (Strings.lang) {
                AppLanguage.CHINESE -> "首屏 JSON 格式无效"
                AppLanguage.ENGLISH -> "Invalid launch content JSON"
                AppLanguage.ARABIC -> "تنسيق JSON لمحتوى البدء غير صالح"
                AppLanguage.PORTUGUESE -> "JSON de conteúdo inicial inválido"
                AppLanguage.SPANISH -> "JSON de contenido de inicio no válido"
                AppLanguage.FRENCH -> "JSON du contenu de lancement invalide"
                AppLanguage.GERMAN -> "Ungültiges JSON für Startinhalte"
                AppLanguage.RUSSIAN -> "Недопустимый JSON содержимого экрана запуска"
                AppLanguage.JAPANESE -> "起動画面の JSON が無効です"
                AppLanguage.KOREAN -> "시작 콘텐츠 JSON 형식이 잘못되었습니다"
            }, color = MaterialTheme.colorScheme.error)
        }
    }
}

internal fun nativeLaunchSceneTitle(): String = when (Strings.lang) {
    AppLanguage.CHINESE -> "导入公开原生首屏"
    AppLanguage.ENGLISH -> "Import public native launch content"
    AppLanguage.ARABIC -> "استيراد محتوى بدء أصلي عام"
    AppLanguage.PORTUGUESE -> "Importar conteúdo público da tela inicial nativa"
    AppLanguage.SPANISH -> "Importar contenido público de inicio nativo"
    AppLanguage.FRENCH -> "Importer le contenu public de lancement natif"
    AppLanguage.GERMAN -> "Öffentliche native Startinhalte importieren"
    AppLanguage.RUSSIAN -> "Импорт открытого содержимого нативного экрана"
    AppLanguage.JAPANESE -> "公開用ネイティブ起動画面を読み込む"
    AppLanguage.KOREAN -> "공개 네이티브 시작 콘텐츠 가져오기"
}
