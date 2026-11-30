package com.webtoapp.ui.shell

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.webtoapp.core.shell.NativeLaunchScene
import com.webtoapp.core.shell.NativeLaunchScenes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun readNativeLaunchScene(context: Context, siteId: String, url: String?): NativeLaunchScene? {
    val entry = NativeLaunchScenes.keyUrl(url) ?: return null
    return runCatching {
        context.assets.open(NativeLaunchScenes.assetPath(siteId, entry)).use {
            NativeLaunchScenes.decode(NativeLaunchScenes.read(it))
                .takeIf { scene -> scene.siteId == siteId && scene.entry == entry }
        }
    }.getOrNull()
}

@Composable
internal fun NativeLaunchSceneContent(scene: NativeLaunchScene, onNavigate: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp)
    ) {
        items(scene.blocks) { block ->
            when (block.type) {
                "heading" -> Text(block.text, style = MaterialTheme.typography.headlineMedium)
                "text" -> Text(block.text, style = MaterialTheme.typography.bodyLarge)
                "link" -> TextButton(onClick = { onNavigate(block.value) }) {
                    Text(block.text)
                }
                "image" -> {
                    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, block.value) {
                        value = withContext(Dispatchers.IO) {
                            val bytes = Base64.decode(block.value, Base64.DEFAULT)
                            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                            var sample = 1
                            val dimension = maxOf(options.outWidth, options.outHeight)
                            while (dimension / sample > 1200) sample *= 2
                            options.inJustDecodeBounds = false
                            options.inSampleSize = sample
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
                        }
                    }
                    bitmap?.let {
                        Image(
                            it, contentDescription = block.text,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)
                        )
                    }
                }
            }
        }
    }
}
