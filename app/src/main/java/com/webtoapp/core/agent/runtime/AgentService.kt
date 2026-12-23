package com.webtoapp.core.agent.runtime

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.webtoapp.R
import com.webtoapp.core.agent.llm.DefaultLlmGateway
import com.webtoapp.core.agent.llm.LlmGateway
import com.webtoapp.core.agent.llm.LlmMessage
import com.webtoapp.core.agent.engine.AbortController
import com.webtoapp.core.agent.engine.AgentEngine
import com.webtoapp.core.agent.engine.AgentEvent
import com.webtoapp.core.agent.permission.PermissionChecker
import com.webtoapp.core.agent.permission.PermissionMode
import com.webtoapp.core.agent.permission.PermissionPrompter
import com.webtoapp.core.agent.session.AgentMessage
import com.webtoapp.core.agent.session.RecordedToolCall
import com.webtoapp.core.agent.session.SessionStore
import com.webtoapp.core.agent.session.ThinkingSegmentData
import com.webtoapp.core.agent.tool.FileChange
import com.webtoapp.core.agent.tool.ToolContext
import com.webtoapp.core.agent.tool.ToolRegistry
import com.webtoapp.core.agent.tool.ToolResult
import com.webtoapp.core.i18n.Strings
import com.webtoapp.core.logging.AppLogger
import com.webtoapp.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.update

class AgentService : Service() {

    private val binder = LocalBinder()
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var turnJob: Job? = null
    private var abortController: AbortController? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var inForeground = false

    private val gatewayLazy = lazy { DefaultLlmGateway.create(this) }
    val gateway: LlmGateway get() = gatewayLazy.value

    val previews = com.webtoapp.ui.webview.PreviewSessions()
    val permissionPrompter = PermissionPrompter()
    val permissionChecker = PermissionChecker(permissionPrompter, initialMode = PermissionMode.Default)

    private val _events = MutableSharedFlow<TurnEvent>(
        replay = 0,
        extraBufferCapacity = 16384,
        onBufferOverflow = BufferOverflow.SUSPEND
    )
    val events: SharedFlow<TurnEvent> = _events.asSharedFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _activeTurn = MutableStateFlow<TurnSnapshot?>(null)
    val activeTurn: StateFlow<TurnSnapshot?> = _activeTurn.asStateFlow()

    inner class LocalBinder : Binder() {
        fun service(): AgentService = this@AgentService
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        promoteToForeground(Strings.agentNotifIdle)
        return START_NOT_STICKY
    }

    @Synchronized
    fun start(request: AgentRequest) {
        val previous = turnJob
        abortController?.abort()
        previous?.cancel()
        promoteToForeground(Strings.agentNotifRunning)
        acquireWakeLock()
        _isRunning.value = true

        val abort = AbortController().also { abortController = it }
        val engine = AgentEngine(gateway, permissionChecker, abort)
        val store = request.sessionStore
        val sessionId = request.sessionId
        val accumulator = TurnAccumulator(sessionId, request.turnId)

        _activeTurn.value = TurnSnapshot(
            turnId = request.turnId,
            sessionId = sessionId,
            isRunning = true,
            draftMessage = null
        )

        turnJob = scope.launch {
            var terminal = false
            try {
                previous?.join()
                val ctx = ToolContext(
                    androidContext = this@AgentService,
                    sessionId = sessionId,
                    fileManager = request.toolContext.fileManager,
                    textModel = request.toolContext.textModel,
                    textApiKey = request.toolContext.textApiKey,
                    textKeyPool = request.toolContext.textKeyPool,
                    imageModel = request.toolContext.imageModel,
                    imageApiKey = request.toolContext.imageApiKey,
                    imageKeyPool = request.toolContext.imageKeyPool,
                    prompter = permissionPrompter,
                    todos = request.toolContext.todos,
                    previews = previews,
                    appRepository = request.toolContext.appRepository,
                    readFiles = request.toolContext.readFiles,
                    activePlanFile = request.toolContext.activePlanFile
                )
                engine.run(
                    AgentEngine.Input(
                        systemPrompt = request.systemPrompt,
                        history = request.history,
                        userMessage = request.userMessage,
                        toolContext = ctx,
                        registry = request.registry,
                        temperature = request.temperature,
                        maxTurns = request.maxTurns,
                        maxTokens = null
                    )
                ).collect { ev ->
                    terminal = ev is AgentEvent.Completed || ev is AgentEvent.Failed ||
                        ev is AgentEvent.Aborted || ev is AgentEvent.PlanReviewRequired
                    if (store != null) {
                        try {
                            if (terminal) withContext(NonCancellable) { persistEvent(store, sessionId, accumulator, ev) }
                            else persistEvent(store, sessionId, accumulator, ev)
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            AppLogger.w(TAG, "persist failed: ${e.message}")
                        }
                    }
                    _events.emit(TurnEvent(sessionId, request.turnId, ev))
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) {
                    if (!terminal && store != null) withContext(NonCancellable) {
                        withTimeoutOrNull(ABORT_PERSIST_GRACE_MS) {
                            runCatching { persistAbortedTurn(store, sessionId, accumulator) }
                                .onFailure { AppLogger.w(TAG, "Abort persistence failed", it) }
                        }
                    }
                    throw t
                }
                val ev = AgentEvent.Failed(t.message ?: "service crashed")
                _events.emit(TurnEvent(sessionId, request.turnId, ev))
                if (store != null) {
                    runCatching { persistEvent(store, sessionId, accumulator, ev) }
                }
            } finally {
                synchronized(this@AgentService) {
                    if (abortController === abort) {
                        _isRunning.value = false
                        _activeTurn.update { value ->
                            if (value?.turnId == request.turnId) value.copy(isRunning = false) else value
                        }
                        releaseWakeLock()
                        abortController = null
                    }
                }
            }
        }
    }

    private fun publishDraft(acc: TurnAccumulator, running: Boolean, message: AgentMessage?) {
        _activeTurn.update { active ->
            when {
                active?.turnId != acc.turnId -> active
                message == null -> null
                else -> active.copy(isRunning = running, draftMessage = message)
            }
        }
    }

    private suspend fun persistEvent(
        store: SessionStore,
        sessionId: String,
        acc: TurnAccumulator,
        ev: AgentEvent
    ) {
        suspend fun flush(force: Boolean = false) {
            val draft = acc.maybeFlushDraft(store, force)
            if (draft != null) {
                publishDraft(acc, true, draft)
            }
        }
        when (ev) {
            is AgentEvent.TextDelta -> {
                acc.applyTextDelta(ev.accumulated)
                flush()
            }
            is AgentEvent.ThinkingDelta -> {
                acc.applyThinkingDelta(ev.segmentId, ev.delta)
                flush()
            }
            AgentEvent.ThinkingTurnEnded -> {
                acc.freezeCurrentThinkingSegment()
                flush()
            }
            is AgentEvent.ToolCallStarted -> {
                acc.startTool(ev.toolCallId, ev.name)
                flush()
            }
            is AgentEvent.ToolCallArgsDelta -> {
                acc.appendToolArgs(ev.toolCallId, ev.delta)
            }
            is AgentEvent.ToolProgress -> {
                acc.updateToolProgress(ev.toolCallId, ev.accumulated)
                flush()
            }
            is AgentEvent.ToolExecuting -> {
                acc.updateToolActivity(ev.toolCallId, ev.activity ?: ev.name)
                flush()
            }
            is AgentEvent.ToolFinished -> {
                acc.finishTool(ev.toolCallId, ev.name, ev.argumentsJson, ev.result, ev.thoughtSignature)
                flush(force = true)
            }
            is AgentEvent.FileChanged -> {
                acc.recordProducedFile(ev.change.path)
            }
            is AgentEvent.Completed -> {
                val msg = acc.buildFinalMessage(
                    summaryFallback = ev.summary.takeUnless { acc.awaitingPlanReview },
                    isError = false
                )
                if (msg != null) {
                    store.finalizeDraft(sessionId, msg)
                    publishDraft(acc, false, msg)
                } else {
                    acc.draftId?.let { store.dropDraft(sessionId, it) }
                    publishDraft(acc, false, null)
                }
            }
            is AgentEvent.Failed -> {
                val msg = acc.buildFinalMessage(
                    summaryFallback = null,
                    isError = true,
                    errorSuffix = ev.message
                )
                if (msg != null) {
                    store.finalizeDraft(sessionId, msg)
                }
                publishDraft(acc, false, null)
            }
            is AgentEvent.PlanReviewRequired -> {
                acc.awaitingPlanReview = true
                val msg = acc.buildFinalMessage(
                    summaryFallback = null,
                    isError = false
                )
                if (msg != null) {
                    store.finalizeDraft(sessionId, msg)
                    publishDraft(acc, false, msg)
                }
            }
            AgentEvent.Aborted -> {
                acc.finishRunningToolsAsAborted()
                val msg = acc.buildFinalMessage(
                    summaryFallback = null,
                    isError = true,
                    errorSuffix = null,
                    aborted = true
                )
                if (msg != null) {
                    store.finalizeDraft(sessionId, msg)
                } else {
                    acc.draftId?.let { store.dropDraft(sessionId, it) }
                }
                publishDraft(acc, false, null)
            }
            is AgentEvent.PermissionDenied, is AgentEvent.Usage, is AgentEvent.Notice,
            is AgentEvent.ApkBuilt, is AgentEvent.AppChanged,
            AgentEvent.Started -> {
            }
        }
    }

    @Synchronized
    fun cancel() {
        abortController?.abort()
        turnJob?.cancel()
        _isRunning.value = false
        releaseWakeLock()
    }

    private suspend fun persistAbortedTurn(store: SessionStore, sessionId: String, acc: TurnAccumulator) {
        acc.finishRunningToolsAsAborted()
        val msg = acc.buildFinalMessage(
            summaryFallback = null,
            isError = true,
            errorSuffix = null,
            aborted = true
        )
        if (msg != null) {
            store.finalizeDraft(sessionId, msg)
        } else {
            acc.draftId?.let { store.dropDraft(sessionId, it) }
        }
        publishDraft(acc, false, null)
    }

    override fun onDestroy() {
        super.onDestroy()
        turnJob?.cancel()
        previews.close()
        scope.cancel()
        releaseWakeLock()
        _activeTurn.value = null
    }

    private fun ensureChannel() {
        com.webtoapp.util.SafeNotificationChannels.ensure(
            context = this,
            id = CHANNEL_ID,
            name = Strings.agentTitle,
            importance = android.app.NotificationManager.IMPORTANCE_LOW
        )
    }

    private fun promoteToForeground(text: String) {
        if (inForeground) return
        val notification = buildNotification(text)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            inForeground = true
        } catch (e: Exception) {
            com.webtoapp.core.logging.AppLogger.w("AgentService", "startForeground failed: ${e.message}")
        }
    }

    private fun buildNotification(text: String) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(Strings.agentTitle)
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        .build()

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WebToApp:AgentTurn").apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    data class TurnEvent(val sessionId: String, val turnId: String, val event: AgentEvent)

    data class AgentRequest(
        val turnId: String,
        val sessionId: String,
        val systemPrompt: String,
        val history: List<LlmMessage>,
        val userMessage: String,
        val toolContext: ToolContext,
        val registry: ToolRegistry,
        val sessionStore: SessionStore? = null,
        val temperature: Float = 0.7f,
        val maxTurns: Int = 24
    )

    data class TurnSnapshot(
        val turnId: String,
        val sessionId: String,
        val isRunning: Boolean,
        val draftMessage: AgentMessage?
    )

    companion object {
        private const val TAG = "AgentService"
        private const val ABORT_PERSIST_GRACE_MS = 2000L
        private const val CHANNEL_ID = "aicoding_agent_v3"
        private const val NOTIFICATION_ID = 1201
        private const val WAKE_LOCK_TIMEOUT_MS = 20L * 60 * 1000
    }
}

internal class TurnAccumulator(private val sessionId: String, val turnId: String = java.util.UUID.randomUUID().toString()) {
    private val text = StringBuilder()
    private val thinkingSegments = mutableListOf<ThinkingSegment>()
    var awaitingPlanReview = false

    private val tools = LinkedHashMap<String, RecordedToolCall>()
    private val toolArgs = LinkedHashMap<String, StringBuilder>()
    private val producedFiles = mutableListOf<String>()

    internal var draftId: String? = null
        private set

    private var lastFlushAt = 0L
    private val startedAt: Long = System.currentTimeMillis()

    private val inlineMarkerRegex = Regex("\u2063(?:TC|TH):[^\u2063]+\u2063")

    private data class ThinkingSegment(
        val id: String,
        var content: String,
        val startedAt: Long,
        var frozenDurationMs: Long? = null
    )

    fun applyTextDelta(accumulated: String) {
        text.setLength(0)
        text.append(accumulated)
    }

    fun applyThinkingDelta(segmentId: String, delta: String) {
        val now = System.currentTimeMillis()
        val idx = thinkingSegments.indexOfFirst { it.id == segmentId }
        if (idx < 0) {
            thinkingSegments += ThinkingSegment(segmentId, delta, now)
        } else {
            thinkingSegments[idx].content = thinkingSegments[idx].content + delta
        }
    }

    fun freezeCurrentThinkingSegment() {
        val now = System.currentTimeMillis()
        thinkingSegments.forEach { seg ->
            if (seg.frozenDurationMs == null) {
                seg.frozenDurationMs = now - seg.startedAt
            }
        }
    }

    fun startTool(id: String, name: String) {
        tools[id] = RecordedToolCall(
            toolCallId = id,
            name = name,
            argumentsJson = "",
            resultPreview = "",
            ok = true,
            status = RecordedToolCall.Status.Running
        )
        toolArgs.remove(id)
    }

    fun appendToolArgs(id: String, delta: String) {
        toolArgs.getOrPut(id) { StringBuilder() }.append(delta)
        tools[id]?.let { tools[id] = it.copy(argumentsJson = toolArgs[id].toString()) }
    }

    fun updateToolProgress(id: String, accumulated: String) {
        val prev = tools[id] ?: return
        val capped = if (accumulated.length <= PREVIEW_CAP) accumulated
                     else accumulated.takeLast(PREVIEW_CAP)
        tools[id] = prev.copy(resultPreview = capped)
    }

    fun updateToolActivity(id: String, activity: String) {
        val prev = tools[id] ?: return
        tools[id] = prev.copy(activity = activity)
    }

    fun finishTool(
        id: String,
        name: String,
        argumentsJson: String,
        result: ToolResult,
        thoughtSignature: String? = null
    ) {
        val prev = tools[id]
        tools[id] = RecordedToolCall(
            toolCallId = id,
            name = name,
            argumentsJson = argumentsJson,
            resultPreview = result.text.take(2000),
            ok = !result.isError,
            activity = prev?.activity,
            thoughtSignature = thoughtSignature ?: prev?.thoughtSignature,
            status = if (result.isError) RecordedToolCall.Status.Failed else RecordedToolCall.Status.Completed
        )
        toolArgs.remove(id)
    }

    fun recordProducedFile(path: String) {
        if (path !in producedFiles) producedFiles += path
    }

    fun finishRunningToolsAsAborted() {
        val keys = tools.keys.toList()
        keys.forEach { id ->
            val t = tools[id] ?: return@forEach
            if (t.effectiveStatus == RecordedToolCall.Status.Running) {
                tools[id] = t.copy(
                    resultPreview = t.visibleResult,
                    ok = false,
                    status = RecordedToolCall.Status.Stopped
                )
            }
        }
        toolArgs.clear()
    }

    suspend fun maybeFlushDraft(store: SessionStore, force: Boolean = false): AgentMessage? {
        val now = System.currentTimeMillis()
        if (!force && now - lastFlushAt < FLUSH_INTERVAL_MS) return null
        lastFlushAt = now
        val draft = buildDraftMessage() ?: return null
        store.upsertAssistantDraft(sessionId, draft)
        return draft
    }

    private fun buildDraftMessage(): AgentMessage? {
        val raw = text.toString().trim()
        val joined = joinedThinking()
        val segs = buildThinkingSegmentData()
        val hasSubstance = stripAllMarkers(raw).isNotBlank() || !joined.isNullOrBlank() || tools.isNotEmpty()
        if (!hasSubstance) return null
        val id = draftId ?: java.util.UUID.randomUUID().toString().also { draftId = it }
        return AgentMessage(
            id = id,
            role = AgentMessage.Role.ASSISTANT,
            content = raw,
            thinking = joined,
            thinkingSegments = segs,
            thinkingDurationMs = totalThinkingDurationMs(),
            toolCalls = tools.values.toList(),
            producedFiles = producedFiles.toList()
        )
    }

    fun buildFinalMessage(
        summaryFallback: String?,
        isError: Boolean,
        errorSuffix: String? = null,
        aborted: Boolean = false
    ): AgentMessage? {
        val raw = text.toString().trim()
        val joined = joinedThinking()
        val segs = buildThinkingSegmentData()
        val fallbackText = stripAllMarkers(summaryFallback.orEmpty()).trim()
        val hasSubstance = stripAllMarkers(raw).isNotBlank() || !joined.isNullOrBlank() ||
            tools.isNotEmpty() || fallbackText.isNotBlank()
        if (!hasSubstance && errorSuffix == null) return null

        val content = buildString {
            append(raw)
            if (stripAllMarkers(raw).isBlank() && fallbackText.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append(fallbackText)
            }
            if (aborted) {
                if (isNotEmpty()) append("\n\n")
                append(Strings.agentAbortedHint)
            }
            if (errorSuffix != null) {
                if (isNotEmpty()) append("\n\n")
                append(Strings.agentErrorPrefix.format(errorSuffix))
            }
        }

        val id = draftId ?: java.util.UUID.randomUUID().toString().also { draftId = it }
        return AgentMessage(
            id = id,
            role = AgentMessage.Role.ASSISTANT,
            content = content,
            thinking = joined,
            thinkingSegments = segs,
            thinkingDurationMs = totalThinkingDurationMs(),
            toolCalls = tools.values.toList(),
            producedFiles = producedFiles.toList(),
            isError = isError || aborted
        )
    }

    private fun buildThinkingSegmentData(): List<ThinkingSegmentData> {
        if (thinkingSegments.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        return thinkingSegments.map { seg ->
            ThinkingSegmentData(
                id = seg.id,
                content = seg.content.trim(),
                durationMs = seg.frozenDurationMs ?: (now - seg.startedAt).coerceAtLeast(0L)
            )
        }
    }

    private fun stripAllMarkers(s: String): String =
        if (s.isEmpty() || '\u2063' !in s) s else inlineMarkerRegex.replace(s, "")

    private fun joinedThinking(): String? {
        val joined = thinkingSegments.joinToString("\n\n") { it.content.trim() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        return joined.takeIf { it.isNotBlank() }
    }

    private fun totalThinkingDurationMs(): Long? {
        if (thinkingSegments.isEmpty()) return null
        val now = System.currentTimeMillis()
        val total = thinkingSegments.sumOf { seg ->
            seg.frozenDurationMs ?: (now - seg.startedAt).coerceAtLeast(0L)
        }
        return total.takeIf { it > 0 }
    }

    companion object {
        private const val FLUSH_INTERVAL_MS = 500L
        private const val PREVIEW_CAP = 2000
    }
}