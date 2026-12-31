package com.webtoapp.ui.widget

import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.webtoapp.R
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.DateFormat
import java.util.Date

private const val PIN = "com.webtoapp.widget.PIN"
private const val CHECK_IN = "com.webtoapp.widget.CHECK_IN"
private const val REFRESH = "com.webtoapp.widget.REFRESH"
private const val PERIODIC = 0x575441
private const val ID = AppWidgetManager.EXTRA_APPWIDGET_ID
private val refreshLock = Mutex()

@RequiresApi(26)
internal suspend fun requestDesktopWidget(context: Context, card: DesktopCard): Boolean {
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val provider = ComponentName(context, DesktopWidgetProvider::class.java)
    val callback = Intent(PIN).setComponent(provider).setData(Uri.parse("widget://pin/${card.id}"))
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or
        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    val result = PendingIntent.getBroadcast(context, 0, callback, flags)
    val preview = withContext(Dispatchers.IO) { WidgetStore(context).render(card, 480) }
    val views = RemoteViews(context.packageName, R.layout.desktop_widget)
    views.setImageViewBitmap(R.id.desktop_card, preview)
    val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, views) }
    return manager.requestPinAppWidget(provider, extras, result)
}

private fun Context.scheduler() = getSystemService(JobScheduler::class.java)

internal fun Context.scheduleWidgets() {
    val store = WidgetStore(this)
    val needed = store.ids().asList().mapNotNull { store.binding(it) }.distinct().any { key ->
        store.get(key)?.let { it.dynamic && it.minutes > 0 } == true
    }
    val scheduler = scheduler()
    if (!needed) scheduler.cancel(PERIODIC)
    else if (scheduler.getPendingJob(PERIODIC) == null) {
        val job = JobInfo.Builder(PERIODIC, ComponentName(this, WidgetRefreshService::class.java))
            .setPeriodic(15 * 60000L).setPersisted(true).build()
        check(scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS)
    }
}

internal suspend fun Context.publishCard(card: DesktopCard, loading: Boolean = false) {
    val store = WidgetStore(this)
    val ids = store.ids().filter { store.binding(it) == card.id }
    if (ids.isEmpty()) return
    val metrics = resources.displayMetrics
    val limit = minOf(1050, kotlin.math.sqrt(metrics.widthPixels.toDouble() * metrics.heightPixels).toInt())
    val bitmap = store.render(card, limit)
    if (store.get(card.id) != card) return
    ids.filter { store.binding(it) == card.id }.forEach { publishWidget(it, card, bitmap, loading) }
}

private fun Context.publishWidget(id: Int, card: DesktopCard?, bitmap: Bitmap?, loading: Boolean = false) {
    val views = RemoteViews(packageName, R.layout.desktop_widget)
    if (bitmap != null) views.setImageViewBitmap(R.id.desktop_card, bitmap)
    val time = card?.let { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it.lastUpdate)) }
    val status = when {
        card == null -> Strings.desktopWidget
        loading -> Strings.loading
        card.failed -> "${Strings.widgetRefreshFailed} · $time"
        else -> null
    }
    views.setTextViewText(R.id.desktop_status, status)
    views.setViewVisibility(R.id.desktop_status, if (status == null) View.GONE else View.VISIBLE)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val action = if (card?.habit != null) {
        val intent = Intent(this, DesktopWidgetProvider::class.java).setAction(CHECK_IN)
            .setData(Uri.parse("widget://habit/${card.id}")).putExtra(ID, id)
        PendingIntent.getBroadcast(this, id, intent, flags)
    } else if (card?.dynamic == true) {
        val intent = Intent(this, DesktopWidgetProvider::class.java).setAction(REFRESH).putExtra(ID, id)
        PendingIntent.getBroadcast(this, id, intent, flags)
    } else {
        val intent = Intent(this, WidgetActivity::class.java).putExtra(ID, id)
        PendingIntent.getActivity(this, id, intent, flags)
    }
    views.setContentDescription(R.id.desktop_card, listOfNotNull(card?.name, time,
        if (card?.habit != null) Strings.widgetHabit else if (card?.dynamic == true) Strings.refresh else Strings.edit).joinToString(" · "))
    views.setOnClickPendingIntent(R.id.desktop_card, action)
    AppWidgetManager.getInstance(this).updateAppWidget(id, views)
}

internal suspend fun Context.rebindWidget(id: Int, key: String) {
    val store = WidgetStore(this)
    val card = requireNotNull(store.get(key))
    require(id in store.ids())
    store.bind(id, key)
    publishCard(card)
    scheduleWidgets()
}

internal fun Context.removeCard(card: DesktopCard) {
    val store = WidgetStore(this)
    val ids = store.ids().filter { store.binding(it) == card.id }
    store.remove(card)
    store.unbind(ids.toIntArray())
    ids.forEach { publishWidget(it, null, null) }
    scheduleWidgets()
}

class DesktopWidgetProvider : AppWidgetProvider() {
    private fun dispatch(action: suspend () -> Unit) {
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                action()
            } catch (error: Exception) {
                AppLogger.e("DesktopWidget", "Widget update failed", error)
            } finally {
                result.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        when (intent.action) {
            PIN -> dispatch {
                intent.data?.lastPathSegment?.let { context.rebindWidget(id, it) }
            }
            CHECK_IN -> dispatch {
                val key = intent.data?.lastPathSegment ?: return@dispatch
                val store = WidgetStore(context)
                if (id !in store.ids()) return@dispatch
                store.toggleHabit(id, key, java.util.GregorianCalendar().dateKey())?.let { context.publishCard(it) }
            }
            REFRESH -> dispatch {
                val store = WidgetStore(context)
                if (id !in store.ids()) return@dispatch
                val card = store.binding(id)?.let(store::get) ?: return@dispatch
                if (!card.hasBrowser) {
                    store.finishRefresh(card, false)
                    store.get(card.id)?.let { context.publishCard(it) }
                    return@dispatch
                }
                val jobId = Int.MAX_VALUE - id
                val job = JobInfo.Builder(jobId, ComponentName(context, WidgetRefreshService::class.java))
                    .setExtras(PersistableBundle().apply { putInt(ID, id) })
                    .setOverrideDeadline(0).build()
                if (context.scheduler().getPendingJob(jobId) == null) {
                    check(context.scheduler().schedule(job) == JobScheduler.RESULT_SUCCESS)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = dispatch {
        val store = WidgetStore(context)
        ids.asList().mapNotNull { store.binding(it) }.distinct().forEach { key ->
            store.get(key)?.let { context.publishCard(it) }
        }
        ids.forEach { if (store.binding(it) == null) context.publishWidget(it, null, null) }
        context.scheduleWidgets()
    }

    override fun onDeleted(context: Context, ids: IntArray) = dispatch {
        WidgetStore(context).unbind(ids)
        context.scheduleWidgets()
    }
}

class WidgetRefreshService : JobService() {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val jobs = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        jobs[params.jobId] = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    refreshLock.withLock {
                        val store = WidgetStore(applicationContext)
                        val manual = params.jobId != PERIODIC
                        val ids = store.ids().filter { !manual || it == params.extras.getInt(ID) }
                        ids.mapNotNull { store.binding(it) }.distinct().forEach { key ->
                            val card = store.get(key) ?: return@forEach
                            if (manual || card.due(System.currentTimeMillis())) refresh(store, card, manual)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.e("DesktopWidget", "Refresh failed", e)
            } finally {
                if (isActive) {
                    jobs.remove(params.jobId)
                    jobFinished(params, false)
                }
            }
        }
        return true
    }

    private suspend fun refresh(store: WidgetStore, card: DesktopCard, manual: Boolean) {
        if (manual) publishCard(card, true)
        var failed = false
        try {
            for (layer in card.layers.filter { it.browserSource }) {
                try {
                    val html = if (layer.kind == SourceKind.HTML) store.html(card.id, layer.id) else null
                    val image = recapture(this, layer, html, card.waitSeconds)
                    if (image == null) failed = true
                    else if (!store.refreshImage(card, layer, image)) return
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e("DesktopWidget", "Layer refresh failed", e)
                    failed = true
                }
            }
            store.finishRefresh(card, failed)
        } finally {
            store.get(card.id)?.let { publishCard(it) }
        }
    }

    override fun onStopJob(params: JobParameters): Boolean {
        jobs.remove(params.jobId)?.cancel()
        return params.jobId != PERIODIC
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
