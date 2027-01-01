package com.webtoapp.ui.widget

import com.webtoapp.ui.screens.ToolIconButton
import com.webtoapp.ui.screens.ToolSecondary
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import com.webtoapp.ui.shared.configureEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.design.*
import com.webtoapp.ui.theme.LocalShowDescriptions
import com.webtoapp.ui.appearance.HostAppearanceTheme
import kotlinx.coroutines.*

class WidgetConfigureActivity : WidgetActivity()

open class WidgetActivity : ComponentActivity() {
    private val model by viewModels<WidgetEditorModel>()

    override fun onResume() {
        super.onResume()
        model.refreshLibrary()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val configuring = this is WidgetConfigureActivity
        if (configuring) {
            setResult(RESULT_CANCELED)
            if (intent.action != AppWidgetManager.ACTION_APPWIDGET_CONFIGURE ||
                AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className != DesktopWidgetProvider::class.java.name) {
                finish()
                return
            }
        }
        configureEdgeToEdge()
        setContent {
            HostAppearanceTheme { _ ->
                LaunchedEffect(Unit) { model.start(id, configuring) }
                val bind: suspend (DesktopCard) -> Unit = { card ->
                    if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                        withContext(Dispatchers.IO) { rebindWidget(id, card.id) }
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                        finish()
                    } else if (Build.VERSION.SDK_INT < 26 || !requestDesktopWidget(this, card)) {
                        model.message = Strings.widgetPickerHelp
                    }
                }
                Surface(Modifier.fillMaxSize().wtaPageChange(model.loaded to (model.draft != null), if (model.draft == null) 0 else 1)) {
                    val draft = model.draft
                    when {
                        !model.loaded -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        draft == null -> WidgetLibrary(model, ::finish) { card -> model.runTask { bind(card) } }
                        else -> WidgetEditor(model, draft, id != AppWidgetManager.INVALID_APPWIDGET_ID, bind)
                    }
                    if (model.busy) {
                        BackHandler {}
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    }
                }
                model.message?.let { message ->
                    WtaAlertDialog(title = Strings.desktopWidget, onDismissRequest = { model.message = null },
                        content = { Text(message) },
                        confirmButton = { TextButton(onClick = { model.message = null }) { Text(Strings.confirm) } })
                }
            }
        }
    }
}

internal data class LayerCapture(val layer: WidgetLayer, val bitmap: Bitmap, val html: String? = null)

internal class WidgetEditorModel(application: Application) : AndroidViewModel(application) {
    private val context = application
    var showTemplates by mutableStateOf(false)
    var cards by mutableStateOf<List<DesktopCard>>(emptyList())
    var draft by mutableStateOf<DesktopCard?>(null)
    var address by mutableStateOf("")
    var browser by mutableStateOf<Pair<WidgetLayer, String?>?>(null)
    var capture by mutableStateOf<LayerCapture?>(null)
    var replacing by mutableStateOf<String?>(null)
    var selected by mutableStateOf<String?>(null)
    var original by mutableStateOf<DesktopCard?>(null)
    var busy by mutableStateOf(false)
    var loaded by mutableStateOf(false)
    var previewRevision by mutableIntStateOf(0)
    var message by mutableStateOf<String?>(null)
    val previews = mutableStateMapOf<String, Bitmap>()
    private val history = mutableStateListOf<DesktopCard>()
    private val future = mutableStateListOf<DesktopCard>()
    val canUndo get() = history.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun runTask(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                task()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.e("WidgetEditor", "Widget operation failed", error)
                message = if (error is java.io.IOException) Strings.readFileFailed else Strings.failed
            } finally {
                busy = false
            }
        }
    }

    fun edit(card: DesktopCard, key: String) {
        if (lastEdit != key) checkpoint()
        lastEdit = key
        draft = card
    }

    private var lastEdit: String? = null

    fun refreshLibrary() {
        if (!loaded || busy) return
        viewModelScope.launch {
            val revision = cards
            val saved = withContext(Dispatchers.IO) { WidgetStore(context).cards() }
            if (busy || revision !== cards) return@launch
            cards = saved
            previewRevision++
            val current = draft ?: return@launch
            val live = saved.find { it.id == current.id } ?: return@launch
            draft = current.retainChecks(live)
            original = original?.retainChecks(live)
        }
    }

    fun start(id: Int, configuring: Boolean) {
        if (loaded) return
        runTask {
            val (saved, bound) = withContext(Dispatchers.IO) {
                val store = WidgetStore(context)
                store.cards() to store.binding(id)
            }
            cards = saved
            loaded = true
            if (!configuring && bound != null) saved.find { it.id == bound }?.let { open(it) }
        }
    }

    suspend fun open(card: DesktopCard) {
        val images = withContext(Dispatchers.IO) {
            val store = WidgetStore(context)
            card.layers.filter { it.template == null }.associate { it.id to store.read(card.id, it.id, 900) }
        }
        previews.clear()
        previews.putAll(images)
        selected = card.layers.lastOrNull()?.id
        original = card
        draft = card
        lastEdit = null
        history.clear()
        future.clear()
    }

    fun checkpoint() {
        lastEdit = null
        val card = draft ?: return
        if (history.lastOrNull() != card) history.add(card)
        if (history.size > 40) history.removeAt(0)
        future.clear()
        val retained = history.flatMap { it.layers }.mapTo(hashSetOf()) { it.id }
        previews.keys.toList().filterNot { it in retained }.forEach { previews.remove(it) }
    }

    fun change(card: DesktopCard) {
        checkpoint()
        draft = card
    }

    fun undo(redo: Boolean = false) {
        lastEdit = null
        val from = if (redo) future else history
        val to = if (redo) history else future
        if (from.isEmpty()) return
        to.add(requireNotNull(draft))
        draft = from.removeAt(from.lastIndex)
        selected = draft?.layers?.lastOrNull()?.id
    }

    fun closeEditor() = runTask {
        val card = draft ?: return@runTask
        withContext(Dispatchers.IO) { WidgetStore(context).prune(card.id) }
        clear()
    }

    private fun clear() {
        draft = null
        original = null
        selected = null
        previews.clear()
        capture = null
        browser = null
        address = ""
        replacing = null
    }

    fun addCapture(result: LayerCapture) = runTask {
        val card = requireNotNull(draft)
        val layer = result.layer
        val existing = card.layers.any { it.id == layer.id }
        if (existing) {
            change(card.change(layer))
        } else {
            val preview = withContext(Dispatchers.IO) {
                val store = WidgetStore(context)
                store.write(card.id, layer.id, result.bitmap, result.html)
                store.read(card.id, layer.id, 900)
            }
            change(if (replacing == null) card.addLayer(layer) else {
                card.copy(layers = card.layers.map { if (it.id == replacing) layer else it })
            })
            previews[layer.id] = preview
        }
        selected = layer.id
        replacing = null
        capture = null
        browser = null
    }

    fun save(after: (suspend (DesktopCard) -> Unit)?) = runTask {
        val current = requireNotNull(draft)
        val updated = current.copy(name = current.name.trim().ifBlank { Strings.desktopWidget },
            lastUpdate = System.currentTimeMillis(), failed = false)
        val saved = withContext(Dispatchers.IO) {
            val store = WidgetStore(context)
            val stored = store.saveEditor(updated)
            store.prune(stored.id)
            context.publishCard(stored)
            context.scheduleWidgets()
            stored
        }
        showTemplates = false
        cards = listOf(saved) + cards.filterNot { it.id == saved.id }
        clear()
        after?.invoke(saved)
    }

    fun remove(card: DesktopCard) = runTask {
        withContext(Dispatchers.IO) { context.removeCard(card) }
        cards = cards - card
    }
}

@Composable
internal fun WidgetHint(text: String) {
    if (LocalShowDescriptions.current) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun WidgetLibrary(model: WidgetEditorModel, back: () -> Unit, choose: (DesktopCard) -> Unit) {
    var deleting by remember { mutableStateOf<DesktopCard?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    WtaScreen(title = Strings.desktopWidget, onBack = back) {
        LazyColumn(Modifier.fillMaxSize().wtaPageChange(model.showTemplates, if (model.showTemplates) 1 else 0), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val templates = model.cards.isEmpty() || model.showTemplates
            if (model.cards.isNotEmpty()) item {
                WtaTabRow(listOf(WtaTab(Strings.widgetSaved, model.cards.size), WtaTab(Strings.widgetTemplates)),
                    if (templates) 1 else 0, { model.showTemplates = it == 1 })
            }
            item {
                ToolSecondary({ model.runTask { model.open(DesktopCard()) } }, Strings.widgetBlank,
                    Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Add)
            }
            if (templates) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (model.cards.isEmpty()) Text(Strings.widgetTemplates, style = MaterialTheme.typography.titleMedium)
                        WidgetHint(Strings.widgetFirstHint)
                    }
                }
                item {
                    TemplateGallery { type ->
                        model.runTask { model.open(type.card(java.util.GregorianCalendar())) }
                    }
                }
            }
            if (!templates) items(model.cards, key = { it.id }) { card ->
                val bitmap by produceState<Bitmap?>(null, card, model.previewRevision, MaterialTheme.colorScheme) {
                    value = withContext(Dispatchers.IO) { WidgetStore(context).render(card, 540) }
                }
                WtaSettingCard(modifier = Modifier.animateItem(), contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(card.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        ToolIconButton({ model.runTask { model.open(card) } }, Icons.Outlined.Edit, Strings.edit)
                        ToolIconButton({ deleting = card }, Icons.Outlined.Delete, Strings.delete)
                    }
                    bitmap?.let {
                        Image(it.asImageBitmap(), card.name, Modifier.fillMaxWidth().heightIn(max = 180.dp))
                    }
                    ToolSecondary({ choose(card) }, Strings.widgetPin, Modifier.fillMaxWidth(), leadingIcon = Icons.Outlined.Widgets)
                }
            }
        }
    }
    deleting?.let { card ->
        WtaAlertDialog(title = Strings.deleteConfirmTitle, onDismissRequest = { deleting = null },
            content = { Text(Strings.widgetDelete) },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(Strings.cancel) } },
            confirmButton = { TextButton(onClick = { deleting = null; model.remove(card) }) { Text(Strings.delete) } })
    }
}
