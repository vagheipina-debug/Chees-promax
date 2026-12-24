package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "GeminiCoachVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class CoachChatMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val modelLabel: String? = null
)

sealed interface CoachRequestState {
    data object Idle : CoachRequestState
    data object Loading : CoachRequestState
    data class Streaming(val partialText: String, val modelLabel: String) : CoachRequestState
    data class Error(val message: String) : CoachRequestState
}

data class GeminiCoachUiState(
    val messages: List<CoachChatMessage> = emptyList(),
    val requestState: CoachRequestState = CoachRequestState.Idle,
    val attachBoardContext: Boolean = true,
    val lastModelUsed: String = "gemini-4-hydrogen"
)

class GeminiCoachViewModel : ViewModel() {

    private val coachSystemInstruction = content {
        text(
            """
            You are the Chess Bot Arena AI Coach — an encouraging, razor-sharp chess master helping players understand positions, openings, tactics, endgames, and game reviews.
            Guidelines:
            - Keep explanations crisp, structured, and easy to scan on a mobile screen.
            - Reference concrete ideas (pawn breaks, king safety, piece activity, weak squares, tactical motifs).
            - When a FEN position or evaluation is provided, explain the strategic plan clearly for the side to move.
            - If the user indicates Fair-Play Guard is active or asks for live cheating assistance in a rated online game, decline to give live best moves and instead teach general chess principles or suggest reviewing after the game.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = coachSystemInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val conversationHistory = mutableListOf<Content>()
    private var nextMessageId = 1L
    private var activeJob: Job? = null

    private val _uiState = MutableStateFlow(GeminiCoachUiState())
    val uiState: StateFlow<GeminiCoachUiState> = _uiState.asStateFlow()

    fun toggleAttachBoardContext() {
        _uiState.update { it.copy(attachBoardContext = !it.attachBoardContext) }
    }

    fun clearConversation() {
        activeJob?.cancel()
        activeJob = null
        conversationHistory.clear()
        _uiState.update {
            it.copy(
                messages = emptyList(),
                requestState = CoachRequestState.Idle
            )
        }
    }

    fun dismissError() {
        _uiState.update {
            if (it.requestState is CoachRequestState.Error) it.copy(requestState = CoachRequestState.Idle) else it
        }
    }

    fun sendPrompt(
        userPrompt: String,
        boardFen: String? = null,
        boardEvalLabel: String? = null,
        fairPlayGuardActive: Boolean = false
    ) {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty()) return
        if (_uiState.value.requestState is CoachRequestState.Loading ||
            _uiState.value.requestState is CoachRequestState.Streaming
        ) {
            return
        }

        val includeContext = _uiState.value.attachBoardContext && !boardFen.isNullOrBlank()
        val fullModelPrompt = buildString {
            if (includeContext) {
                appendLine("Board context (FEN): $boardFen")
                if (!boardEvalLabel.isNullOrBlank()) {
                    appendLine("Current engine eval: $boardEvalLabel")
                }
                if (fairPlayGuardActive) {
                    appendLine("Note: Fair-Play Guard is ACTIVE. Teach principles only; do NOT give a live move recommendation.")
                }
                appendLine()
            }
            append(trimmed)
        }

        val userBubble = CoachChatMessage(id = nextMessageId++, isUser = true, text = trimmed)
        _uiState.update {
            it.copy(
                messages = it.messages + userBubble,
                requestState = CoachRequestState.Loading
            )
        }

        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            try {
                val (replyText, modelLabel) = runWithFallback { model, label ->
                    val chat = model.startChat(history = conversationHistory.toList())
                    val accumulated = StringBuilder()
                    chat.sendMessageStream(fullModelPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            accumulated.append(delta)
                            _uiState.update {
                                it.copy(requestState = CoachRequestState.Streaming(accumulated.toString(), label))
                            }
                        }
                    }
                    accumulated.toString() to label
                }

                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(fullModelPrompt) })
                    conversationHistory.add(content("model") { text(replyText) })
                    val assistantBubble = CoachChatMessage(
                        id = nextMessageId++,
                        isUser = false,
                        text = replyText,
                        modelLabel = modelLabel
                    )
                    _uiState.update {
                        it.copy(
                            messages = it.messages + assistantBubble,
                            requestState = CoachRequestState.Idle,
                            lastModelUsed = modelLabel
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(requestState = CoachRequestState.Error("Gemini returned an empty response. Please try again."))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out after fallback attempt", e)
                _uiState.update {
                    it.copy(requestState = CoachRequestState.Error("Request timed out. Check your connection and try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Coach generation failed", e)
                _uiState.update {
                    it.copy(
                        requestState = CoachRequestState.Error(
                            e.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                                ?: "Gemini request failed. Please try again."
                        )
                    )
                }
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                block(primaryModel, "gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to gemini-3.5-flash-lite", e)
        }
        _uiState.update { it.copy(requestState = CoachRequestState.Loading) }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            block(fallbackModel, "gemini-3.5-flash-lite")
        }
    }
}
