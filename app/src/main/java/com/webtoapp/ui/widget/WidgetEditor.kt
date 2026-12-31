package com.webtoapp.ui.widget

import com.webtoapp.ui.screens.ToolIconButton
import com.webtoapp.ui.screens.ToolSecondary
import com.webtoapp.ui.screens.create.CreateAction
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
    WtaScreen(
        title = Strings.desktopWidget, onBack = back,
        actions = {
                ToolIconButton({ model.undo() }, Icons.AutoMirrored.Outlined.Undo, Strings.undo, enabled = model.canUndo)
                ToolIconButton({ model.undo(true) }, Icons.AutoMirrored.Outlined.Redo, Strings.redo, enabled = model.canRedo)
                if (!configuring) TextButton(onClick = { model.save(null) }, enabled = valid) { Text(Strings.save) }
        },
        floatingActionButton = {
            WtaButton(
                onClick = { model.save(pin) },
                text = if (configuring) Strings.confirm else Strings.widgetPin,
                modifier = Modifier.imePadding().shadow(if (valid) 4.dp else 0.dp, androidx.compose.foundation.shape.CircleShape),
                enabled = valid,
                leadingIcon = Icons.Outlined.Widgets,
                size = WtaButtonSize.Large
            )
        }
    ) {
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                WtaTextField(card.name, { model.edit(card.copy(name = it.take(80)), "name") },
                    Modifier.fillMaxWidth(), label = Strings.name, placeholder = Strings.desktopWidget, singleLine = true)
            }
            item("canvas") {
                Box(Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()).heightIn(max = 290.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh,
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
            if (template != null) item("template") { Box(Modifier.animateItem()) { TemplateControls(model, card, selectedLayer) } }
            if (singleTemplate) item {
                WtaSettingCard {
                    WtaChoiceRow(Strings.widgetLayers, template!!.type.title, icon = Icons.Outlined.Layers,
                        isExpanded = arranging, onClick = { arranging = !arranging })
                }
            }
            if (showTools && card.layers.isNotEmpty()) {
                item("layers") {
                    Column(Modifier.animateItem(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WidgetHint(Strings.widgetLayerHint)
                        LayerControls(model, card)
                    }
                }
            }
            if (card.layers.size < 8) item("source") { Box(Modifier.animateItem()) { SourceControls(model) } }
            item("style") { Box(Modifier.animateItem()) { CardStyle(model, card) } }
            if (card.dynamic) item("refresh") { Box(Modifier.animateItem()) { RefreshControls(model, card) } }
        }
    }
}

@Composable
private fun WidgetCanvas(model: WidgetEditorModel, card: DesktopCard, showTools: Boolean) {
    val facts = if (card.layers.any { it.template != null }) {
        rememberWidgetFacts(card.layers.any { it.template?.type == TemplateType.DEVICE })
    } else null
    val handle = MaterialTheme.colorScheme.onPrimary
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
            val inset = minOf(3.dp.toPx(), box.width() / 6, box.height() / 6)
            val arm = minOf(13.dp.toPx(), box.width() / 4, box.height() / 4)
            fun corner(x: Float, y: Float, dx: Float, dy: Float) {
                val point = Offset(x + inset * dx, y + inset * dy)
                drawLine(border, point, point + Offset(arm * dx, 0f), 3.dp.toPx(), StrokeCap.Round)
                drawLine(border, point, point + Offset(0f, arm * dy), 3.dp.toPx(), StrokeCap.Round)
            }
            corner(box.left, box.top, 1f, 1f)
            corner(box.right, box.top, -1f, 1f)
            corner(box.left, box.bottom, 1f, -1f)
            val radius = minOf(11.dp.toPx(), box.width() / 4, box.height() / 4)
            val grip = Offset(box.right - radius, box.bottom - radius)
            drawCircle(border, radius, grip)
            drawLine(handle, grip + Offset(-radius * .32f, radius * .32f),
                grip + Offset(radius * .32f, -radius * .32f), 2.dp.toPx(), StrokeCap.Round)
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolSecondary({ showAddress = !showAddress }, Strings.appTypeWeb, Modifier.weight(1f),
                leadingIcon = Icons.Outlined.Language, contentPadding = PaddingValues(6.dp))
            ToolSecondary({ htmlPicker.launch(arrayOf("text/html", "application/xhtml+xml", "text/plain")) },
                "HTML", Modifier.weight(1f), leadingIcon = Icons.Outlined.Code, contentPadding = PaddingValues(6.dp))
            ToolSecondary({ imagePicker.launch(arrayOf("image/*")) }, Strings.image, Modifier.weight(1f),
                leadingIcon = Icons.Outlined.Image, contentPadding = PaddingValues(6.dp))
        }
        AnimatedVisibility(showAddress, enter = WtaExpandIn, exit = WtaShrinkOut) {
            fun preview() {
                val address = webAddress(model.address)
                if (address == null) invalid = true
                else model.browser = WidgetLayer(kind = SourceKind.WEB, url = address) to null
            }
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WtaTextField(model.address, { model.address = it; invalid = false }, Modifier.fillMaxWidth(),
                    label = Strings.websiteUrl, placeholder = "https://", singleLine = true, isError = invalid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { preview() }),
                    supportingText = if (invalid) Strings.pleaseEnterValidUrl else null)
                CreateAction(Strings.preview, model.address.isNotBlank(), ::preview, Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Visibility)
            }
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
        val layerStrip = rememberLazyListState()
        LaunchedEffect(layer.id, index, card.layers.size) {
            val layout = layerStrip.layoutInfo
            val entry = layout.visibleItemsInfo.find { it.key == layer.id }
            if (entry == null || entry.offset < layout.viewportStartOffset ||
                entry.offset + entry.size > layout.viewportEndOffset) {
                layerStrip.animateScrollToItem(index)
            }
        }
        Text(Strings.widgetLayers, style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(Modifier.fillMaxWidth(), state = layerStrip, horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            itemsIndexed(card.layers, key = { _, item -> item.id }) { i, item ->
                val label = when (item.kind) {
                    SourceKind.TEMPLATE -> requireNotNull(item.template).type.title
                    SourceKind.IMAGE -> Strings.image
                    SourceKind.HTML -> "HTML"
                    SourceKind.WEB -> Strings.appTypeWeb
                }
                WtaChip(i == index, { model.selected = item.id }, "${i + 1} · $label",
                    modifier = Modifier.animateItem(), showSelectedCheck = false)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            if (layer.template == null) ToolIconButton({
                model.runTask {
                    val bitmap = withContext(Dispatchers.IO) { WidgetStore(context).read(card.id, layer.id, 1600) }
                    model.capture = LayerCapture(layer, bitmap)
                }
            }, Icons.Outlined.Crop, Strings.multiWebCrop)
            if (layer.template == null) ToolIconButton({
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
            ToolIconButton({ move(index + 1) }, Icons.Outlined.KeyboardArrowUp, Strings.moveUp, enabled = index < card.layers.lastIndex)
            ToolIconButton({ move(index - 1) }, Icons.Outlined.KeyboardArrowDown, Strings.moveDown, enabled = index > 0)
            ToolIconButton({ model.change(card.change(layer.copy(frame = Region()))) }, Icons.Outlined.AspectRatio, Strings.btnReset)
            ToolIconButton({ model.change(card.arrange(1)) }, Icons.Outlined.ViewAgenda, Strings.widgetLayers)
            ToolIconButton({ model.change(card.arrange(2)) }, Icons.Outlined.GridView, Strings.galleryGridColumns)
            ToolIconButton({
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
            WtaFineSlider(Strings.widgetDelay, card.waitSeconds, 1..10,
                display = "${card.waitSeconds} ${Strings.seconds}") { model.edit(card.copy(waitSeconds = it), "wait") }
        }
    }
}

@Composable
private fun WidgetSlider(label: String, value: Float, change: (Float) -> Unit) {
    val percent = (value * 100).roundToInt()
    WtaFineSlider(label, percent, 0..100, display = "$percent%") { change(it / 100f) }
}
