package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.google.firebase.firestore.FirebaseFirestoreException

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireMatchingUid(expectedUid: String): String {
        val current = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(current == expectedUid) { "Signed-in account changed; aborting cross-user operation." }
        return current
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$userId")
                }
                throw error
            }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        defaultLanguage: AppLanguage
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireMatchingUid(userId)
            val safeName = displayName.trim().ifBlank { "Dugaal User" }.take(80)
            val docRef = db.collection("users").document(userId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", userId)
                    put("displayName", safeName)
                    if (!email.isNullOrBlank()) {
                        put("email", email.trim().take(160))
                    }
                    put("preferredLanguage", defaultLanguage.code)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(userId: String, language: AppLanguage): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireMatchingUid(userId)
            db.collection("users").document(userId).update(
                mapOf(
                    "preferredLanguage" to language.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeConversations(userId: String): Flow<List<Conversation>> =
        db.collection("users").document(userId)
            .collection("conversations")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    Conversation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(
                        firestoreError ?: error,
                        OperationType.LIST,
                        "users/$userId/conversations"
                    )
                }
                throw error
            }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> =
        db.collection("users").document(userId)
            .collection("conversations").document(conversationId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(
                        firestoreError ?: error,
                        OperationType.LIST,
                        "users/$userId/conversations/$conversationId/messages"
                    )
                }
                throw error
            }

    suspend fun createConversation(
        userId: String,
        title: String,
        topic: ChatTopic,
        language: AppLanguage,
        preview: String
    ): Result<String> {
        var path = "users/$userId/conversations"
        return try {
            requireMatchingUid(userId)
            val docRef = db.collection("users").document(userId)
                .collection("conversations").document()
            path = docRef.path
            val safeTitle = title.trim().ifBlank { AppCopy.newChat(language) }.take(100)
            val safePreview = preview.trim().take(240)
            val payload = mapOf(
                "userId" to userId,
                "title" to safeTitle,
                "topic" to topic.id,
                "language" to language.code,
                "lastMessagePreview" to safePreview,
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateConversationMeta(
        userId: String,
        conversationId: String,
        preview: String,
        messageCount: Long,
        topic: ChatTopic? = null,
        language: AppLanguage? = null,
        title: String? = null
    ): Result<Unit> {
        val path = "users/$userId/conversations/$conversationId"
        return try {
            requireMatchingUid(userId)
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            val safePreview = preview.trim().take(240)
            val safeCount = messageCount.coerceIn(0L, 5000L)
            val updates = buildMap<String, Any> {
                put("lastMessagePreview", safePreview)
                put("messageCount", safeCount)
                put("updatedAt", FieldValue.serverTimestamp())
                if (topic != null) put("topic", topic.id)
                if (language != null) put("language", language.code)
                if (!title.isNullOrBlank()) put("title", title.trim().take(100))
            }
            db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        userId: String,
        conversationId: String,
        role: String,
        text: String,
        topic: ChatTopic,
        hasImage: Boolean = false
    ): Result<String> {
        var path = "users/$userId/conversations/$conversationId/messages"
        return try {
            requireMatchingUid(userId)
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            require(role == "user" || role == "model") { "Role must be user or model" }
            val safeText = text.trim().take(12000)
            require(safeText.isNotEmpty()) { "Message text cannot be empty" }

            val docRef = db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
                .collection("messages").document()
            path = docRef.path

            val payload = buildMap<String, Any> {
                put("userId", userId)
                put("role", role)
                put("text", safeText)
                put("topic", topic.id)
                if (hasImage) {
                    put("hasImage", true)
                }
                put("createdAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(userId: String, conversationId: String): Result<Unit> {
        val convPath = "users/$userId/conversations/$conversationId"
        return try {
            requireMatchingUid(userId)
            require(conversationId.isNotBlank()) { "Conversation ID cannot be blank" }
            val convRef = db.collection("users").document(userId)
                .collection("conversations").document(conversationId)
            val messages = convRef.collection("messages").get().await()
            if (!messages.isEmpty) {
                val chunks = messages.documents.chunked(400)
                for (chunk in chunks) {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, convPath)
            Result.failure(e)
        }
    }
}
