package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AbuseReport
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.NotificationItem
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ChatAndNotificationRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    fun conversationIdFor(uidA: String, uidB: String): String =
        listOf(uidA, uidB).sorted().joinToString("_")

    fun observeConversations(userId: String): Flow<List<ChatConversation>> =
        db.collection("conversations")
            .whereArrayContains("participantIds", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ChatConversation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "conversations")
                throw error
            }

    fun observeMessages(conversationId: String, currentUserId: String): Flow<List<ChatMessage>> =
        db.collection("conversations").document(conversationId).collection("messages")
            .whereArrayContains("memberUids", currentUserId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "conversations/$conversationId/messages")
                throw error
            }

    suspend fun sendMessage(
        myUid: String,
        myName: String,
        peerUid: String,
        peerName: String,
        text: String,
    ): Result<String> {
        val convId = conversationIdFor(myUid, peerUid)
        val trimmed = text.trim().take(2000)
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        return try {
            val uid = requireUid()
            check(uid == myUid) { "Session changed." }
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            val participants = listOf(myUid, peerUid).sorted()
            val namesMap = mapOf(myUid to myName.take(80), peerUid to peerName.take(80))
            if (!snap.exists()) {
                convRef.set(
                    mapOf(
                        "participantIds" to participants,
                        "participantNames" to namesMap,
                        "lastMessage" to trimmed.take(1000),
                        "lastSenderId" to uid,
                        "unreadCounts" to mapOf(myUid to 0L, peerUid to 1L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val prevUnread = (snap.get("unreadCounts") as? Map<*, *>)?.let { m ->
                    (m[peerUid] as? Number)?.toLong() ?: 0L
                } ?: 0L
                convRef.update(
                    mapOf(
                        "participantNames" to namesMap,
                        "lastMessage" to trimmed.take(1000),
                        "lastSenderId" to uid,
                        "unreadCounts" to mapOf(myUid to 0L, peerUid to (prevUnread + 1L)),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            convRef.collection("messages").document().set(
                mapOf(
                    "memberUids" to participants,
                    "senderId" to uid,
                    "text" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversationId: String, myUid: String) {
        try {
            val convRef = db.collection("conversations").document(conversationId)
            val snap = convRef.get().await()
            if (!snap.exists()) return
            val existingCounts = (snap.get("unreadCounts") as? Map<*, *>)
                ?.entries
                ?.associate { (k, v) -> k.toString() to ((v as? Number)?.toLong() ?: 0L) }
                ?.toMutableMap() ?: mutableMapOf()
            existingCounts[myUid] = 0L
            convRef.update(
                mapOf(
                    "unreadCounts" to existingCounts,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun submitAbuseReport(
        reportedUserId: String,
        conversationId: String,
        reason: String,
    ): Result<Unit> {
        val docRef = db.collection("abuse_reports").document()
        return try {
            val uid = requireUid()
            require(reason.trim().length >= 3) { "Please describe the issue briefly." }
            docRef.set(
                mapOf(
                    "reporterId" to uid,
                    "reportedUserId" to reportedUserId,
                    "conversationId" to conversationId.take(200),
                    "reason" to reason.trim().take(1000),
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeAbuseReports(): Flow<List<AbuseReport>> =
        db.collection("abuse_reports")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AbuseReport::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "abuse_reports")
                throw error
            }

    // --- NOTIFICATIONS ---
    fun observeNotifications(userId: String, superAdmin: Boolean): Flow<List<NotificationItem>> {
        if (superAdmin) {
            return db.collection("notifications")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NotificationItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    handleFirestoreError(fsError ?: error, OperationType.LIST, "notifications")
                    throw error
                }
        }
        val allAnnouncements = db.collection("notifications")
            .whereEqualTo("audience", "all")
            .snapshots()
            .map { it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val userSpecific = db.collection("notifications")
            .whereEqualTo("audience", "user")
            .whereEqualTo("targetUserId", userId)
            .snapshots()
            .map { it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

        return combine(allAnnouncements, userSpecific) { a, b ->
            (a + b).distinctBy { it.id }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }.catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            handleFirestoreError(fsError ?: error, OperationType.LIST, "notifications")
            throw error
        }
    }

    suspend fun sendAnnouncement(
        title: String,
        body: String,
        targetUserId: String? = null,
    ): Result<Unit> {
        val docRef = db.collection("notifications").document()
        return try {
            val uid = requireUid()
            val payload = mutableMapOf<String, Any>(
                "audience" to if (targetUserId.isNullOrBlank()) "all" else "user",
                "senderId" to uid,
                "title" to title.trim().take(160),
                "body" to body.trim().take(2000),
                "category" to "announcement",
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (!targetUserId.isNullOrBlank()) {
                payload["targetUserId"] = targetUserId
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(notificationId: String): Result<Unit> {
        return try {
            db.collection("notifications").document(notificationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "notifications/$notificationId")
            Result.failure(e)
        }
    }
}
