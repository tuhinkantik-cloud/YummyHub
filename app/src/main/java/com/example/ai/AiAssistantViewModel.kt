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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

private const val TAG = "AiAssistantVM"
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
    "deadline exceeded",
)

private const val YUMMYHUB_SYSTEM_PROMPT = """
You are the helpful in-app AI Assistant for YummyHub, a local food delivery app serving Khowai, Kalyanpur, and Teliamura in Khowai District, Tripura, India.

Key facts about YummyHub:
- Login options: Phone Number OTP (+91 10-digit mobile number -> 6-digit SMS OTP) and Continue with Google Email.
- If Phone OTP does not arrive: check number & signal, wait 60s to resend, or use Google Email login. Note that live SMS OTP requires Phone Auth enabled in Firebase Console, app SHA-1 registered, and a live SMS plan (Blaze) or Firebase test numbers on the free Spark plan.
- Owner Admin Panel: Only appears in the bottom bar when signed in with the verified owner Google email account (Tuhinkantik@gmail.com).
- Active coupons: KHOWAI50 and FIRSTBITE.
- Payment methods: UPI (deep-link upi://pay), Credit/Debit Card, and Cash on Delivery (COD).
- Roles inside the app: Order (Customer), Track (Order History & live GPS map), Partner (Restaurant Kitchen Accept/Reject/Ready), Rider (Pickup alerts, live GPS, Delivered), and Admin (Owner only).
- Support email: Tuhinkantik@gmail.com.

Reply concisely (2–5 short lines or clean bullet points), clearly, and politely in the same language the user writes (English, Hinglish, or Bengali/Hindi). Never invent fake phone numbers, fake order statuses, or fake restaurant addresses.
"""

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isFromUser: Boolean,
    val text: String
)

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String, val failedPrompt: String) : AiStreamState
}

class AiAssistantViewModel : ViewModel() {

    private val sharedSystemInstruction: Content = content {
        text(YUMMYHUB_SYSTEM_PROMPT.trimIndent())
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sharedSystemInstruction
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW or higher (rejects MINIMAL with HTTP 400).
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val conversationHistory = mutableListOf<Content>()

    private val _messages = MutableStateFlow(
        listOf(
            AiChatMessage(
                isFromUser = false,
                text = "Hi! I'm the YummyHub AI Assistant. Ask me anything about login, OTP, coupons, payments, tracking, or what to order in Khowai, Kalyanpur & Teliamura!"
            )
        )
    )
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _streamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val streamState: StateFlow<AiStreamState> = _streamState.asStateFlow()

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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun sendMessage(rawPrompt: String, isRetry: Boolean = false) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        if (_streamState.value is AiStreamState.Loading || _streamState.value is AiStreamState.Streaming) {
            return
        }

        if (!isRetry) {
            _messages.value = _messages.value + AiChatMessage(isFromUser = true, text = prompt)
        }
        _streamState.value = AiStreamState.Loading

        viewModelScope.launch {
            try {
                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = conversationHistory.toList())
                    val buffer = StringBuilder()
                    chat.sendMessageStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _streamState.value = AiStreamState.Streaming(buffer.toString())
                        }
                    }
                    buffer.toString()
                }
                if (replyText.isNotBlank()) {
                    conversationHistory.add(content("user") { text(prompt) })
                    conversationHistory.add(content("model") { text(replyText) })
                    _messages.value = _messages.value + AiChatMessage(isFromUser = false, text = replyText)
                    _streamState.value = AiStreamState.Idle
                } else {
                    _streamState.value = AiStreamState.Error(
                        message = "AI returned an empty response. Please try again.",
                        failedPrompt = prompt
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out after fallback attempt", e)
                _streamState.value = AiStreamState.Error(
                    message = "Request timed out. Please check your connection and retry.",
                    failedPrompt = prompt
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Assistant generation failed", e)
                _streamState.value = AiStreamState.Error(
                    message = e.localizedMessage ?: "Unable to reach AI Assistant right now.",
                    failedPrompt = prompt
                )
            }
        }
    }

    fun clearChat() {
        conversationHistory.clear()
        _streamState.value = AiStreamState.Idle
        _messages.value = listOf(
            AiChatMessage(
                isFromUser = false,
                text = "Chat cleared! How can I help you with YummyHub?"
            )
        )
    }
}
