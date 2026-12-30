package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppCopy
import com.example.data.AppLanguage
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.ChatTopic
import com.example.data.Conversation
import com.example.data.FootballMatchRequest
import com.example.data.GeminiAiService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

private const val TAG = "ChatViewModel"

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface GenerationState {
    data object Idle : GenerationState
    data object Loading : GenerationState
    data class Streaming(val partialText: String) : GenerationState
    data class Error(val message: String, val failedPrompt: String) : GenerationState
}

data class PendingAttachment(
    val bitmap: Bitmap,
    val label: String
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val repository: ChatRepository,
    private val aiService: GeminiAiService,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String?,
    initialLanguage: AppLanguage
) : ViewModel() {

    private val _selectedLanguage = MutableStateFlow(initialLanguage)
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    private val _selectedTopic = MutableStateFlow(ChatTopic.GENERAL)
    val selectedTopic: StateFlow<ChatTopic> = _selectedTopic.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private var activeGenerationJob: Job? = null

    val conversationsState: StateFlow<DataUiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, DataUiState<List<Conversation>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", root)
                emit(DataUiState.Error(root.message ?: "Failed to load conversations."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Loading
            )

    val messagesState: StateFlow<DataUiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf<DataUiState<List<ChatMessage>>>(DataUiState.Success(emptyList()))
                } else {
                    repository.observeMessages(currentUserId, convId)
                        .map<List<ChatMessage>, DataUiState<List<ChatMessage>>> { DataUiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val root = firestoreError ?: error
                            Log.w(TAG, "Error observing messages", root)
                            emit(DataUiState.Error(root.message ?: "Failed to load messages."))
                        }
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Success(emptyList())
            )

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                userId = currentUserId,
                displayName = userDisplayName,
                email = userEmail,
                defaultLanguage = initialLanguage
            )
            repository.observeUserProfile(currentUserId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing user profile", firestoreError ?: error)
                }
                .collect { profile ->
                    if (profile != null) {
                        _selectedLanguage.value = AppLanguage.fromCode(profile.preferredLanguage)
                    }
                }
        }
    }

    fun firstName(): String = userDisplayName.trim().substringBefore(' ').ifBlank { "" }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissBanner() {
        _statusBannerMessage.value = null
    }

    fun clearGenerationError() {
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun setLanguage(language: AppLanguage) {
        _selectedLanguage.value = language
        viewModelScope.launch {
            val result = repository.updatePreferredLanguage(currentUserId, language)
            if (result.isFailure) {
                repository.ensureUserProfile(
                    userId = currentUserId,
                    displayName = userDisplayName,
                    email = userEmail,
                    defaultLanguage = language
                )
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_selectedLanguage.value == AppLanguage.SOMALI) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.SOMALI
        }
        setLanguage(next)
    }

    fun selectTopic(topic: ChatTopic) {
        _selectedTopic.value = topic
    }

    fun startNewChat(topic: ChatTopic = _selectedTopic.value) {
        stopGeneration()
        _activeConversationId.value = null
        _selectedTopic.value = topic
        _generationState.value = GenerationState.Idle
        _pendingAttachment.value = null
    }

    fun openConversation(conversation: Conversation) {
        stopGeneration()
        _activeConversationId.value = conversation.id
        _selectedTopic.value = ChatTopic.fromId(conversation.topic)
        _generationState.value = GenerationState.Idle
        _pendingAttachment.value = null
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            val wasActive = _activeConversationId.value == conversationId
            if (wasActive) {
                stopGeneration()
            }
            val result = repository.deleteConversation(currentUserId, conversationId)
            result.onSuccess {
                if (wasActive) {
                    _activeConversationId.value = null
                    _generationState.value = GenerationState.Idle
                }
            }.onFailure { err ->
                _statusBannerMessage.value = err.localizedMessage ?: "Failed to delete conversation."
            }
        }
    }

    fun attachImageFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val decoded = withContext(Dispatchers.IO) {
                decodeScaledBitmap(context.applicationContext, uri, maxDim = 1024)
            }
            if (decoded != null) {
                _pendingAttachment.value = PendingAttachment(
                    bitmap = decoded,
                    label = AppCopy.imageAttached(_selectedLanguage.value)
                )
            } else {
                _statusBannerMessage.value = if (_selectedLanguage.value == AppLanguage.SOMALI) {
                    "Sawirka lama furi karin. Fadlan dooro mid kale."
                } else {
                    "Could not open image. Please choose another photo."
                }
            }
        }
    }

    fun clearAttachment() {
        _pendingAttachment.value = null
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        if (_generationState.value is GenerationState.Loading || _generationState.value is GenerationState.Streaming) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun launchMatchAnalysis(request: FootballMatchRequest) {
        _selectedTopic.value = ChatTopic.FOOTBALL
        val prompt = AppCopy.formatMatchPrompt(request, _selectedLanguage.value)
        sendMessage(prompt)
    }

    fun sendMessage(rawText: String, retryFromError: Boolean = false) {
        val text = rawText.trim()
        val attachment = _pendingAttachment.value
        if (text.isEmpty() && attachment == null) return
        if (_generationState.value is GenerationState.Loading || _generationState.value is GenerationState.Streaming) {
            return
        }

        val currentLang = _selectedLanguage.value
        val currentTopic = _selectedTopic.value
        val promptText = if (text.isNotEmpty()) {
            text
        } else if (currentLang == AppLanguage.SOMALI) {
            "Fadlan falanqee oo ii sharax sawirkan."
        } else {
            "Please analyze and explain this image."
        }

        val priorMessages = (messagesState.value as? DataUiState.Success)?.data ?: emptyList()
        _pendingAttachment.value = null
        _generationState.value = GenerationState.Loading

        activeGenerationJob = viewModelScope.launch {
            try {
                // Ensure conversation exists in Firestore
                var convId = _activeConversationId.value
                var currentCount = priorMessages.size.toLong()
                if (convId.isNullOrBlank()) {
                    val titleCandidate = promptText.replace("\n", " ").take(48).trim()
                    val createResult = repository.createConversation(
                        userId = currentUserId,
                        title = titleCandidate,
                        topic = currentTopic,
                        language = currentLang,
                        preview = promptText.replace("\n", " ").take(120)
                    )
                    convId = createResult.getOrElse { err ->
                        _generationState.value = GenerationState.Error(
                            message = err.localizedMessage ?: "Failed to create conversation.",
                            failedPrompt = promptText
                        )
                        return@launch
                    }
                    _activeConversationId.value = convId
                    currentCount = 0L
                }

                // Persist user message unless retrying a failed AI turn for an already-saved prompt
                if (!retryFromError) {
                    val userMsgResult = repository.addMessage(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "user",
                        text = promptText,
                        topic = currentTopic,
                        hasImage = attachment != null
                    )
                    if (userMsgResult.isFailure) {
                        _statusBannerMessage.value = userMsgResult.exceptionOrNull()?.localizedMessage
                    } else {
                        currentCount += 1L
                        repository.updateConversationMeta(
                            userId = currentUserId,
                            conversationId = convId,
                            preview = promptText.replace("\n", " ").take(120),
                            messageCount = currentCount,
                            topic = currentTopic,
                            language = currentLang
                        )
                    }
                }

                // Stream reply from Gemini via Firebase AI Logic (with split-timeout fallback)
                val fullReply = aiService.streamReply(
                    historyMessages = priorMessages,
                    userText = promptText,
                    attachedImage = attachment?.bitmap,
                    topic = currentTopic,
                    language = currentLang,
                    onChunk = { accumulated ->
                        _generationState.value = GenerationState.Streaming(accumulated)
                    }
                )

                if (fullReply.isBlank()) {
                    _generationState.value = GenerationState.Error(
                        message = if (currentLang == AppLanguage.SOMALI) {
                            "Jawaab madhan ayaa soo noqotay. Fadlan isku day mar kale."
                        } else {
                            "The model returned an empty response. Please try again."
                        },
                        failedPrompt = promptText
                    )
                    return@launch
                }

                val modelMsgResult = repository.addMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = "model",
                    text = fullReply,
                    topic = currentTopic,
                    hasImage = false
                )
                if (modelMsgResult.isSuccess) {
                    currentCount += 1L
                    repository.updateConversationMeta(
                        userId = currentUserId,
                        conversationId = convId,
                        preview = fullReply.replace("\n", " ").replace("**", "").take(120),
                        messageCount = currentCount,
                        topic = currentTopic,
                        language = currentLang
                    )
                } else {
                    _statusBannerMessage.value = modelMsgResult.exceptionOrNull()?.localizedMessage
                }

                _generationState.value = GenerationState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini generation timed out after fallback", e)
                _generationState.value = GenerationState.Error(
                    message = if (currentLang == AppLanguage.SOMALI) {
                        "Waqtigii jawaabta wuu dhammaaday. Fadlan isku day mar kale."
                    } else {
                        "Generation timed out. Please try again."
                    },
                    failedPrompt = promptText
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini generation failed", e)
                _generationState.value = GenerationState.Error(
                    message = e.localizedMessage ?: if (currentLang == AppLanguage.SOMALI) {
                        "Khalad ayaa dhacay xilliga jawaabta. Isku day mar kale."
                    } else {
                        "Something went wrong generating a response. Please try again."
                    },
                    failedPrompt = promptText
                )
            } finally {
                activeGenerationJob = null
            }
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }

            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null

            val ratio = maxDim.toFloat() / max(decoded.width, decoded.height).toFloat()
            if (ratio < 1f) {
                val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode bitmap from uri", e)
            null
        }
    }
}
