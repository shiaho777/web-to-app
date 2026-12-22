package com.webtoapp.ui.widget

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*

@Composable
internal fun WidgetBrowser(model: WidgetEditorModel, layer: WidgetLayer, html: String?) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf<Boolean?>(null) }
    val web = remember(layer.id) {
        widgetBrowser(context, layer, html) { ready = it }
    }
    DisposableEffect(web) {
        web.displaySource(layer)
        onDispose {
            web.stopLoading()
            web.destroy()
        }
    }
    val back: () -> Unit = {
        if (web.canGoBack()) web.goBack() else {
            model.browser = null
            model.replacing = null
        }
    }
    BackHandler(onBack = back)
    Scaffold(topBar = {
        TopAppBar(title = { Text(if (html == null) Strings.appTypeWeb else Strings.htmlFile) },
            navigationIcon = { WtaIconButton(back, Icons.AutoMirrored.Outlined.ArrowBack, Strings.back) },
            actions = {
                WtaIconButton({ ready = null; web.reload() }, Icons.Outlined.Refresh, Strings.refresh)
                WtaButton({
                    val url = if (html == null) web.url?.let(::webAddress) else ""
                    if (url == null || web.width <= 0 || web.height <= 0) {
                        model.message = Strings.loadFailed
                    } else {
                        val source = layer.copy(url = url, viewportWidth = web.width, viewportHeight = web.height,
                            scrollX = web.scrollX, scrollY = web.scrollY)
                        model.capture = LayerCapture(source, web.snapshot(), html)
                    }
                }, Strings.multiWebCrop, enabled = ready == true)
            })
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).imePadding()) {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { WidgetHint(Strings.widgetSourceHint) }
            if (ready == false) Text(Strings.loadFailed, color = MaterialTheme.colorScheme.error)
            Box(Modifier.fillMaxWidth().height(4.dp)) {
                if (ready == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            AndroidView(factory = { web }, modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds())
        }
    }
}

@Composable
internal fun WidgetCrop(model: WidgetEditorModel, capture: LayerCapture) {
    val bitmap = capture.bitmap
    var region by remember(capture) { mutableStateOf(capture.layer.crop) }
    val close: () -> Unit = {
        model.capture = null
        if (model.browser == null) model.replacing = null
    }
    BackHandler(onBack = close)
    Scaffold(topBar = {
        TopAppBar(title = { Text(Strings.multiWebCrop) }, navigationIcon = {
            WtaIconButton(close, Icons.AutoMirrored.Outlined.ArrowBack, Strings.back)
        }, actions = {
            TextButton(onClick = { region = Region() }) { Text(Strings.btnReset) }
        })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WidgetHint(Strings.widgetCropHint)
            Box(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height)) {
                    Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    Canvas(Modifier.fillMaxSize().pointerInput(capture) {
                        var start = Offset.Zero
                        detectDragGestures(onDragStart = { start = it }) { change, _ ->
                            change.consume()
                            region = Region.between(start.x / size.width, start.y / size.height,
                                change.position.x / size.width, change.position.y / size.height)
                        }
                    }) {
                        val rect = region.bounds(size.width, size.height)
                        val shade = Color.Black.copy(alpha = .6f)
                        drawRect(shade, size = Size(size.width, rect.top))
                        drawRect(shade, Offset(0f, rect.bottom), Size(size.width, size.height - rect.bottom))
                        drawRect(shade, Offset(0f, rect.top), Size(rect.left, rect.height()))
                        drawRect(shade, Offset(rect.right, rect.top), Size(size.width - rect.right, rect.height()))
                        drawRect(Color.White, Offset(rect.left, rect.top), Size(rect.width(), rect.height()),
                            style = Stroke(2.dp.toPx()))
                    }
                }
            }
            Text("${(bitmap.width * region.width).toInt()} × ${(bitmap.height * region.height).toInt()}",
                Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.labelLarge)
            WtaButton({
                model.addCapture(capture.copy(layer = capture.layer.copy(crop = region)))
            }, Strings.confirmCrop, Modifier.fillMaxWidth(), enabled = !model.busy)
        }
    }
}
