package com.webtoapp.core.agent.permission

import com.webtoapp.core.logging.AppLogger
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class PermissionPrompter {

    private val currentRequest = MutableStateFlow<PermissionRequest?>(null)
    val pendingRequest = currentRequest.asStateFlow()
    val requests = pendingRequest.filterNotNull()

    private val currentChoice = MutableStateFlow<ChoiceRequest?>(null)
    val pendingChoice = currentChoice.asStateFlow()
    val choices = pendingChoice.filterNotNull()

    private val responseChannel = Channel<Pair<String, PermissionResponse>>(Channel.UNLIMITED)
    private val choiceResponseChannel = Channel<Pair<String, ChoiceResponse>>(Channel.UNLIMITED)

    private val singleFlight = Mutex()

    suspend fun request(req: PermissionRequest): PermissionResponse = singleFlight.withLock {
        currentRequest.value = req
        try {
            val resp = withTimeoutOrNull(PROMPT_TIMEOUT_MS) {
                while (true) {
                    val (id, r) = responseChannel.receive()
                    if (id == req.toolCallId) return@withTimeoutOrNull r
                }
                @Suppress("UNREACHABLE_CODE") PermissionResponse.Deny
            }
            resp ?: run {
                AppLogger.w(TAG, "permission request '${req.toolCallId}' timed out after ${PROMPT_TIMEOUT_MS}ms — denying")
                PermissionResponse.Deny
            }
        } finally {
            currentRequest.value = null
        }
    }

    fun respond(toolCallId: String, response: PermissionResponse) {
        responseChannel.trySend(toolCallId to response)
    }

    suspend fun askChoice(req: ChoiceRequest): ChoiceResponse = singleFlight.withLock {
        currentChoice.value = req
        try {
            val resp = withTimeoutOrNull(PROMPT_TIMEOUT_MS) {
                while (true) {
                    val (id, r) = choiceResponseChannel.receive()
                    if (id == req.id) return@withTimeoutOrNull r
                }
                @Suppress("UNREACHABLE_CODE") ChoiceResponse.Cancelled
            }
            resp ?: run {
                AppLogger.w(TAG, "choice request '${req.id}' timed out after ${PROMPT_TIMEOUT_MS}ms — cancelling")
                ChoiceResponse.Cancelled
            }
        } finally {
            currentChoice.value = null
        }
    }

    fun respondChoice(requestId: String, response: ChoiceResponse) {
        choiceResponseChannel.trySend(requestId to response)
    }

    companion object {
        private const val TAG = "PermissionPrompter"
        private const val PROMPT_TIMEOUT_MS = 10L * 60 * 1000
    }
}

data class ChoiceRequest(
    val id: String,
    val questions: List<Question>
) {
    data class Question(
        val text: String,
        val options: List<Option>,
        val multiSelect: Boolean = false,
        val allowOther: Boolean = true
    )

    data class Option(
        val label: String,
        val description: String = ""
    )
}

sealed class ChoiceResponse {

    data class Answered(val answers: List<List<String>>) : ChoiceResponse()
    object Cancelled : ChoiceResponse()
}
