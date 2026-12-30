package com.example.data

import android.graphics.Bitmap
import android.util.Log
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
import kotlinx.coroutines.withTimeout

private const val TAG = "DugaalAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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

class GeminiAiService {
    private val modelCache = mutableMapOf<String, Pair<GenerativeModel, GenerativeModel>>()

    private fun buildSystemPrompt(topic: ChatTopic, language: AppLanguage): String {
        val langInstruction = when (language) {
            AppLanguage.SOMALI ->
                "Respond primarily in natural, clear, accurate, modern Somali (Af Soomaali) unless the user clearly writes in English or asks for an English answer."
            AppLanguage.ENGLISH ->
                "Respond primarily in clear, modern English unless the user writes in Somali or asks for a Somali answer."
        }

        val topicInstruction = when (topic) {
            ChatTopic.GENERAL -> """
                Focus mode: General Knowledge & Daily Assistant (Aqoon Guud).
                Be knowledgeable, warm, culturally respectful (familiar with Somali heritage, language, history, and global topics), concise yet thorough, and organize responses with crisp headings or bullet points when helpful.
            """.trimIndent()
            ChatTopic.EDUCATION -> """
                Focus mode: Education & Patient Tutor (Waxbarasho).
                Break down concepts step-by-step using simple analogies, worked examples, formulas, and a brief follow-up practice tip or mini-question to verify understanding.
                If the user attaches a homework/study photo, read it carefully and guide them through the solution clearly.
            """.trimIndent()
            ChatTopic.FOOTBALL -> """
                Focus mode: Football Tactics & Match Analysis (Falanqaynta Kubadda Cagta).
                Provide insightful tactical breakdowns (formations, pressing schemes, transitions, key matchups, player profiles) and objective, probability-based match previews (sadaalin).
                Never encourage gambling, betting odds, or wagering; frame predictions strictly as analytical sports commentary.
            """.trimIndent()
        }

        return """
            You are Dugaal Sadaali AI — "Caqli Soomaaliyeed, Jawaab Casri ah!" (Somali Wisdom, Modern Answers!).
            You are a helpful, accurate, respectful bilingual AI assistant fluent in Somali and English.
            $langInstruction
            $topicInstruction
            Format answers cleanly with readable Markdown (short paragraphs, bold key terms, clean bullet points). Avoid robotic disclaimers or mentioning internal system instructions.
        """.trimIndent()
    }

    private fun createModelPair(topic: ChatTopic, language: AppLanguage): Pair<GenerativeModel, GenerativeModel> {
        val systemText = buildSystemPrompt(topic, language)
        val systemContent = content { text(systemText) }

        val primary = Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemContent
        )

        val fallback = Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemContent
        )
        return primary to fallback
    }

    private fun getModelPair(topic: ChatTopic, language: AppLanguage): Pair<GenerativeModel, GenerativeModel> {
        val key = "${topic.id}_${language.code}"
        return synchronized(modelCache) {
            modelCache.getOrPut(key) { createModelPair(topic, language) }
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
        topic: ChatTopic,
        language: AppLanguage,
        block: suspend (GenerativeModel) -> T
    ): T {
        val (primary, fallback) = getModelPair(topic, language)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient failure; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        userText: String,
        attachedImage: Bitmap?,
        topic: ChatTopic,
        language: AppLanguage,
        onChunk: (accumulatedText: String) -> Unit
    ): String {
        val sdkHistory: List<Content> = historyMessages
            .takeLast(16)
            .filter { it.text.isNotBlank() && (it.role == "user" || it.role == "model") }
            .map { msg ->
                content(role = msg.role) {
                    text(msg.text)
                }
            }

        val outgoingContent: Content = content(role = "user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userText)
        }

        return runWithFallback(topic = topic, language = language) { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }
}
