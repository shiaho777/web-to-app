package com.webtoapp.ui.widget

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import com.webtoapp.ui.screens.HostModalSheet
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.webtoapp.core.i18n.Strings
import com.webtoapp.ui.design.*
import com.webtoapp.ui.screens.MediaColorChoices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun WidgetEditor(
    model: WidgetEditorModel, card: DesktopCard, configuring: Boolean, pin: suspend (DesktopCard) -> Unit
) {
    val capture = model.capture
    val browser = model.browser
    if (browser != null) WidgetBrowser(model, browser.first, browser.second)
    if (capture != null) WidgetCrop(model, capture)
    if (browser != null || capture != null) return

    var discard by remember { mutableStateOf(false) }
    val back: () -> Unit = {
        if (model.draft != model.original) discard = true else model.closeEditor()
    }
    BackHandler(onBack = back)
    if (discard) {
        WtaAlertDialog(title = Strings.unsavedChangesTitle, onDismissRequest = { discard = false },
            content = { Text(Strings.unsavedChangesMessage) },
            dismissButton = { TextButton(onClick = { discard = false }) { Text(Strings.keepEditing) } },
            confirmButton = { TextButton(onClick = { model.closeEditor() }) { Text(Strings.discardChanges) } })
    }
    val valid = card.layers.isNotEmpty() && !model.busy
    val selectedLayer = card.layers.find { it.id == model.selected }
    val template = selectedLayer?.template
    var arranging by rememberSaveable(card.id) { mutableStateOf(false) }
    val singleTemplate = template != null && card.layers.size == 1
    val showTools = !singleTemplate || arranging
    Scaffold(topBar = {
        TopAppBar(title = { Text(Strings.desktopWidget, maxLines = 1) },
            navigationIcon = { WtaIconButton(back, Icons.AutoMirrored.Outlined.ArrowBack, Strings.back) },
            actions = {
                WtaIconButton({ model.undo() }, Icons.AutoMirrored.Outlined.Undo, Strings.undo, enabled = model.canUndo)
                WtaIconButton({ model.undo(true) }, Icons.AutoMirrored.Outlined.Redo, Strings.redo, enabled = model.canRedo)
                if (!configuring) TextButton(onClick = { model.save(null) }, enabled = valid) { Text(Strings.save) }
            })
    }, bottomBar = {
        WtaButton({ model.save(pin) }, if (configuring) Strings.confirm else Strings.widgetPin,
            Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
            enabled = valid, leadingIcon = Icons.Outlined.Widgets)
    }) { insets ->
        LazyColumn(Modifier.fillMaxSize().padding(insets).imePadding(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                WtaTextField(card.name, { model.edit(card.copy(name = it.take(80)), "name") },
                    Modifier.fillMaxWidth(), label = Strings.name, placeholder = Strings.desktopWidget, singleLine = true)
            }
            item {
                Box(Modifier.fillMaxWidth().heightIn(max = 290.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.shapes.large).padding(12.dp), contentAlignment = Alignment.Center) {
                    if (card.layers.isNotEmpty()) {
                        WidgetCanvas(model, card, showTools)
                    } else {
                        Column(Modifier.fillMaxWidth().heightIn(min = 136.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                            Icon(Icons.Outlined.Widgets, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                            WidgetHint(Strings.desktopWidgetHint)
                        }
                    }
                }
            }
            if (template != null) item { TemplateControls(model, card, selectedLayer) }
            if (singleTemplate) item {
                WtaSettingCard {
                    WtaChoiceRow(Strings.widgetLayers, template!!.type.title, icon = Icons.Outlined.Layers,
                        isExpanded = arranging, onClick = { arranging = !arranging })
                }
            }
            if (showTools && card.layers.isNotEmpty()) {
                item { WidgetHint(Strings.widgetLayerHint) }
                item { LayerControls(model, card) }
            }
            if (card.layers.size < 8) item { SourceControls(model) }
            item { CardStyle(model, card) }
            if (card.dynamic) item { RefreshControls(model, card) }
        }
    }
}

@Composable
private fun WidgetCanvas(model: WidgetEditorModel, card: DesktopCard, showTools: Boolean) {
    val facts = if (card.layers.any { it.template != null }) {
        rememberWidgetFacts(card.layers.any { it.template?.type == TemplateType.DEVICE })
    } else null
    val border = MaterialTheme.colorScheme.primary
    Canvas(Modifier.aspectRatio(card.ratio).pointerInput(card.id, showTools) {
        if (showTools) detectTapGestures { point ->
            model.draft?.layers?.lastOrNull {
                it.frame.contains(point.x / size.width, point.y / size.height)
            }?.let { model.selected = it.id }
        }
    }.pointerInput(card.id, model.selected, card.ratio, showTools) {
        if (!showTools) return@pointerInput
        var resize = false
        var target: WidgetLayer? = null
        detectDragGestures(onDragStart = { p ->
            val current = model.draft?.layers?.find { it.id == model.selected }
            val box = current?.frame?.bounds(size.width.toFloat(), size.height.toFloat())
            resize = box != null && abs(p.x - box.right) < 32.dp.toPx() && abs(p.y - box.bottom) < 32.dp.toPx()
            target = if (resize || current?.frame?.contains(p.x / size.width, p.y / size.height) == true) current else null
            if (target != null) model.checkpoint()
        }) { event, delta ->
            val layer = target ?: return@detectDragGestures
            event.consume()
            val dx = delta.x / size.width
            val dy = delta.y / size.height
            val frame = if (resize) layer.frame.resized(dx, dy) else layer.frame.moved(dx, dy)
            val changed = layer.copy(frame = frame)
            model.draft = model.draft?.change(changed)
            target = changed
        }
    }) {
        drawContext.canvas.nativeCanvas.paintCard(card, size.width, size.height, facts) { model.previews[it.id] }
        val selected = card.layers.find { it.id == model.selected }
        if (showTools && selected != null) {
            val box = selected.frame.bounds(size.width, size.height)
            drawRect(border, Offset(box.left, box.top), Size(box.width(), box.height()), style = Stroke(2.dp.toPx()))
            drawCircle(Color.White, 9.dp.toPx(), Offset(box.right, box.bottom))
            drawCircle(border, 7.dp.toPx(), Offset(box.right, box.bottom))
        }
    }
}

@Composable
private fun SourceControls(model: WidgetEditorModel) {
    val context = LocalContext.current
    var showAddress by rememberSaveable { mutableStateOf(false) }
    var showGallery by rememberSaveable { mutableStateOf(false) }
    if (showGallery) {
        HostModalSheet(onDismiss = { showGallery = false }) { closeWith ->
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(Strings.widgetTemplates, style = MaterialTheme.typography.titleLarge)
                TemplateGallery { type ->
                    closeWith {
                        showGallery = false
                        val layer = type.options(java.util.GregorianCalendar()).layer()
                        model.draft?.let { model.change(it.addLayer(layer)) }
                        model.selected = layer.id
                    }
                }
            }
        }
    }
    var invalid by remember { mutableStateOf(false) }
    val htmlPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.runTask {
            model.browser = WidgetLayer(kind = SourceKind.HTML) to readWidgetHtml(context, uri)
        }
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.runTask {
            model.capture = LayerCapture(WidgetLayer(kind = SourceKind.IMAGE), readWidgetPhoto(context, uri))
        }
    }
    WtaSettingCard(contentPadding = PaddingValues(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.widgetAddLayer, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = { showGallery = true }) { Text(Strings.widgetTemplates) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = { showAddress = !showAddress }) {
                Icon(Icons.Outlined.Language, null)
                Text(Strings.appTypeWeb)
            }
            TextButton(onClick = { htmlPicker.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain")) }) {
                Icon(Icons.Outlined.Code, null)
                Text("HTML")
            }
            TextButton(onClick = { imagePicker.launch(arrayOf("image/*")) }) {
                Icon(Icons.Outlined.Image, null)
                Text(Strings.image)
            }
        }
        if (showAddress) {
            WtaTextField(model.address, { model.address = it; invalid = false }, Modifier.fillMaxWidth(),
                label = Strings.websiteUrl, placeholder = "https://", singleLine = true, isError = invalid,
                supportingText = if (invalid) Strings.pleaseEnterValidUrl else null)
            WtaButton({
                val address = webAddress(model.address)
                if (address == null) invalid = true
                else model.browser = WidgetLayer(kind = SourceKind.WEB, url = address) to null
            }, Strings.preview, Modifier.fillMaxWidth(), variant = WtaButtonVariant.Tonal)
        }
    }
}

@Composable
private fun LayerControls(model: WidgetEditorModel, card: DesktopCard) {
    val index = card.layers.indexOfFirst { it.id == model.selected }.coerceAtLeast(0)
    val layer = card.layers[index]
    val context = LocalContext.current
    val replacement = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.runTask {
            val image = readWidgetPhoto(context, uri)
            model.replacing = layer.id
            model.capture = LayerCapture(layer.copy(id = java.util.UUID.randomUUID().toString(), crop = Region()), image)
        }
    }
    fun move(to: Int) {
        val layers = card.layers.toMutableList()
        layers.add(to, layers.removeAt(index))
        model.change(card.copy(layers = layers))
    }
    WtaSettingCard(contentPadding = PaddingValues(12.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Strings.widgetLayers, style = MaterialTheme.typography.labelLarge)
            card.layers.forEachIndexed { i, item ->
                val label = when (item.kind) {
                    SourceKind.TEMPLATE -> requireNotNull(item.template).type.title
                    SourceKind.IMAGE -> Strings.image
                    SourceKind.HTML -> "HTML"
                    SourceKind.WEB -> Strings.appTypeWeb
                }
                FilterChip(i == index, { model.selected = item.id }, label = { Text("${i + 1} · $label") })
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            if (layer.template == null) WtaIconButton({
                model.runTask {
                    val bitmap = withContext(Dispatchers.IO) { WidgetStore(context).read(card.id, layer.id, 1600) }
                    model.capture = LayerCapture(layer, bitmap)
                }
            }, Icons.Outlined.Crop, Strings.multiWebCrop)
            if (layer.template == null) WtaIconButton({
                if (layer.kind == SourceKind.IMAGE) {
                    replacement.launch(arrayOf("image/*"))
                } else {
                    model.runTask {
                        val html = if (layer.kind == SourceKind.HTML) withContext(Dispatchers.IO) {
                            WidgetStore(context).html(card.id, layer.id)
                        } else null
                        model.replacing = layer.id
                        model.browser = layer.copy(id = java.util.UUID.randomUUID().toString(), crop = Region()) to html
                    }
                }
            }, Icons.Outlined.Edit, if (layer.kind == SourceKind.IMAGE) Strings.codeEditorReplace else Strings.edit)
            WtaIconButton({ move(index + 1) }, Icons.Outlined.KeyboardArrowUp, Strings.moveUp, enabled = index < card.layers.lastIndex)
            WtaIconButton({ move(index - 1) }, Icons.Outlined.KeyboardArrowDown, Strings.moveDown, enabled = index > 0)
            WtaIconButton({ model.change(card.change(layer.copy(frame = Region()))) }, Icons.Outlined.AspectRatio, Strings.btnReset)
            WtaIconButton({ model.change(card.arrange(1)) }, Icons.Outlined.ViewAgenda, Strings.widgetLayers)
            WtaIconButton({ model.change(card.arrange(2)) }, Icons.Outlined.GridView, Strings.galleryGridColumns)
            WtaIconButton({
                val rest = card.layers - layer
                model.change(card.copy(layers = rest))
                model.selected = rest.lastOrNull()?.id
            }, Icons.Outlined.Delete, Strings.delete)
        }
        WtaToggleRow(title = Strings.fillScreen, checked = layer.fill,
            onCheckedChange = { model.change(card.change(layer.copy(fill = it))) })
        WidgetSlider(Strings.floatingWindowOpacity, layer.opacity) {
            model.edit(card.change(layer.copy(opacity = it)), layer.id)
        }
    }
}

@Composable
private fun CardStyle(model: WidgetEditorModel, card: DesktopCard) {
    WtaSettingCard {
        Column(Modifier.padding(16.dp)) {
            Text(Strings.size, style = MaterialTheme.typography.labelLarge)
            val ratios = listOf(1f, 2f, 4f, .5f)
            WtaSegmentedRow(listOf("2 × 2", "4 × 2", "4 × 1", "2 × 4"), ratios.indexOf(card.ratio),
                { model.change(card.copy(ratio = ratios[it])) }, Modifier.fillMaxWidth())
            WidgetSlider(Strings.fwCornerRadius, card.radius * 2) { model.edit(card.copy(radius = it / 2), "radius") }
            WidgetSlider(Strings.floatingWindowOpacity, card.alpha) { model.edit(card.copy(alpha = it), "alpha") }
        }
        MediaColorChoices(card.background) { model.change(card.copy(background = it)) }
    }
}

@Composable
private fun RefreshControls(model: WidgetEditorModel, card: DesktopCard) {
    WtaSettingCard(contentPadding = PaddingValues(16.dp)) {
        Text(Strings.autoRefreshIntervalLabel, style = MaterialTheme.typography.labelLarge)
        val intervals = listOf(0, 15, 30, 60)
        WtaSegmentedRow(intervals.map { if (it == 0) Strings.multiWebOff else "$it ${Strings.minutesShort}" },
            intervals.indexOf(card.minutes), { model.change(card.copy(minutes = intervals[it])) }, Modifier.fillMaxWidth())
        if (card.hasBrowser) {
            Text("${Strings.widgetDelay} · ${card.waitSeconds} ${Strings.seconds}", style = MaterialTheme.typography.labelLarge)
            Slider(card.waitSeconds.toFloat(), { model.edit(card.copy(waitSeconds = it.roundToInt()), "wait") },
                valueRange = 1f..10f, steps = 8)
        }
    }
}

@Composable
private fun WidgetSlider(label: String, value: Float, change: (Float) -> Unit) {
    Text("$label · ${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
    Slider(value, change)
}
