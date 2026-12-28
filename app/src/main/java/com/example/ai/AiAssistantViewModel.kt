package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.app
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
import java.net.UnknownHostException
import java.util.UUID

private const val TAG = "AiAssistantVM"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_HISTORY_MESSAGES = 20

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
- Login screen: Direct login using Phone Number OTP (+91 10-digit mobile number -> 6-digit SMS OTP) OR Gmail / Google ID.
- After login, users choose their panel: Customer (Order & Track), Restaurant Partner (Kitchen, Live Sales & Wallet), or Delivery Rider (Pickups, Live GPS & Wallet).
- Users can switch panels anytime using the Switch icon in the top bar.
- Owner Admin Control Tower: Accessible only via the discreet Lock icon in the top-right corner and strictly restricted to the verified owner Google ID (Tuhinkantik@gmail.com).
- Auto-Allotment: When a customer places an order, it automatically routes to the linked Restaurant Partner AND an online Delivery Rider in the same zone.
- Rider Wallet: Tracks delivered orders, gross earnings, 2% auto commission (added to Admin wallet), net available balance, and UPI bank transfer withdrawal requests with UTR reference.
- Restaurant Partner Wallet: Tracks live active orders pipeline sale, delivered gross sales, 2% overall commission (added to Admin wallet), net received/available balance, and withdrawals via UPI ID OR Bank Account (Account Holder, Account Number, IFSC) settled by Admin with UTR reference.
- Admin Commission Wallet: Automatically aggregates overall 2% commission from both Restaurant food sales and Rider delivery payouts, with Approve/Reject queues for pending withdrawals.
- If Phone OTP does not arrive: check number & signal, wait 60s to resend, or use Gmail/Google ID login. Live SMS OTP requires Phone Auth enabled in Firebase Console, app SHA-1 registered, and a live SMS plan (Blaze) or Firebase test numbers on Spark.
- Active coupons: KHOWAI50 (₹50 off ₹199+) and FIRSTBITE (₹30 off ₹149+).
- Payment methods: UPI (deep-link upi://pay), Credit/Debit Card, and Cash on Delivery (COD).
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
    data class Error(
        val title: String,
        val message: String,
        val technicalDetails: String? = null,
        val failedPrompt: String
    ) : AiStreamState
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
                text = "Hi! I'm the YummyHub AI Assistant. Ask me anything about login, OTP, role switching, Rider/Restaurant wallet withdrawals, coupons, or food orders in Khowai, Kalyanpur & Teliamura!"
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

    private fun formatAiError(e: Exception, prompt: String): AiStreamState.Error {
        val raw = e.message?.trim().orEmpty()
        val lower = raw.lowercase()
        return when {
            e is UnknownHostException || "unable to resolve host" in lower || "network" in lower && "error" in lower ->
                AiStreamState.Error(
                    title = "No Internet Connection",
                    message = "Please check your Wi-Fi or mobile data connection and tap Retry.",
                    technicalDetails = raw.take(240).ifBlank { e::class.java.simpleName },
                    failedPrompt = prompt
                )
            "app check" in lower || "attestation" in lower || Regex("\\b403\\b").containsMatchIn(lower) ->
                AiStreamState.Error(
                    title = "App Check Verification Required (HTTP 403)",
                    message = "Firebase AI blocked this request because this device's App Check token is not registered yet (common on sideloaded Debug APKs). Register this device's App Check debug token in Firebase Console → App Check, or test inside the AI Studio Preview.",
                    technicalDetails = raw.take(280).ifBlank { e::class.java.simpleName },
                    failedPrompt = prompt
                )
            e is QuotaExceededException || Regex("\\b429\\b").containsMatchIn(lower) ->
                AiStreamState.Error(
                    title = "AI Service Busy",
                    message = "Too many requests right now. Please wait a few seconds and tap Retry.",
                    technicalDetails = raw.take(240).ifBlank { e::class.java.simpleName },
                    failedPrompt = prompt
                )
            Regex("\\b50[34]\\b").containsMatchIn(lower) || "overloaded" in lower || "unavailable" in lower ->
                AiStreamState.Error(
                    title = "AI Temporarily Unavailable",
                    message = "The AI server is temporarily busy. Please tap Retry in a moment.",
                    technicalDetails = raw.take(240).ifBlank { e::class.java.simpleName },
                    failedPrompt = prompt
                )
            else ->
                AiStreamState.Error(
                    title = "AI Reply Failed",
                    message = raw.ifBlank { e.localizedMessage ?: "Unable to reach AI Assistant right now." },
                    technicalDetails = e::class.java.simpleName + if (raw.isNotBlank()) ": ${raw.take(240)}" else "",
                    failedPrompt = prompt
                )
        }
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

        // Ensure FirebaseApp is initialized (e.g. APK built without google-services.json)
        val hasFirebaseApp = runCatching { FirebaseApp.getApps(Firebase.app.applicationContext).isNotEmpty() }
            .getOrDefault(false)
        if (!hasFirebaseApp) {
            _streamState.value = AiStreamState.Error(
                title = "Firebase Not Configured",
                message = "This APK is missing app/google-services.json. Add GOOGLE_SERVICES_JSON secret in GitHub and rebuild.",
                technicalDetails = "FirebaseApp not initialized",
                failedPrompt = prompt
            )
            return
        }

        viewModelScope.launch {
            try {
                val replyText = runWithFallback { model ->
                    // Reset to Loading on fallback so partial text from a failed attempt isn't duplicated.
                    _streamState.value = AiStreamState.Loading
                    val trimmedHistory = conversationHistory.takeLast(MAX_HISTORY_MESSAGES)
                    val chat = model.startChat(history = trimmedHistory)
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
                    if (conversationHistory.size > MAX_HISTORY_MESSAGES) {
                        val removeCount = conversationHistory.size - MAX_HISTORY_MESSAGES
                        repeat(removeCount) { conversationHistory.removeAt(0) }
                    }
                    _messages.value = _messages.value + AiChatMessage(isFromUser = false, text = replyText)
                    _streamState.value = AiStreamState.Idle
                } else {
                    _streamState.value = AiStreamState.Error(
                        title = "Empty AI Response",
                        message = "AI returned an empty reply. Please try rephrasing or tap Retry.",
                        failedPrompt = prompt
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out after fallback attempt", e)
                _streamState.value = AiStreamState.Error(
                    title = "Request Timed Out",
                    message = "The AI server took too long to respond. Please check your connection and tap Retry.",
                    technicalDetails = e.message?.take(200),
                    failedPrompt = prompt
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Assistant generation failed", e)
                _streamState.value = formatAiError(e, prompt)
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
