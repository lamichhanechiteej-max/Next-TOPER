package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AiMessage
import com.example.data.model.StudyResource
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

private const val TAG = "AiTutorRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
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

class AiTutorRepository(
    private val db: FirebaseFirestore,
) {
    private val systemPrompt = content {
        text(
            "You are the NEXT STUDY AI Educational Tutor for Nepali Class 5–10 students. " +
                "Respond clearly, accurately, and warmly in the student's preferred language (English or simple Nepali). " +
                "Break down Mathematics, Science, Computer, Accountancy, Social Studies, Nepali, and English step-by-step with examples. " +
                "When the student asks for notes, a PDF, or practice questions, reference ONLY the verified library resources provided in the prompt context. " +
                "Never invent or fabricate PDF links or pretend a missing resource exists. If a requested resource is not in the provided list, politely state that it has not been uploaded yet."
        )
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamReply(
        promptText: String,
        language: String,
        historyMessages: List<AiMessage>,
        attachedImage: Bitmap?,
        pdfContext: String?,
        accessibleResources: List<StudyResource>,
        onChunk: (String) -> Unit,
    ): String {
        val resourceSummary = if (accessibleResources.isEmpty()) {
            "No matching official NEXT STUDY library resources were found for this query."
        } else {
            accessibleResources.take(6).joinToString("\n") {
                "- [${it.contentType}] Class ${it.classLevel} ${it.subject} • Lesson ${it.lessonNumber}: ${it.title} (${it.chapter})"
            }
        }
        val langInstruction = if (language == "ne") {
            "Respond in clear, simple Nepali (Devanagari script). Keep math formulas standard."
        } else {
            "Respond in clear, simple English."
        }
        val composedPrompt = buildString {
            appendLine(langInstruction)
            if (!pdfContext.isNullOrBlank()) {
                appendLine("Attached study document context:")
                appendLine(pdfContext.take(6000))
            }
            appendLine("Available official NEXT STUDY library resources:")
            appendLine(resourceSummary)
            appendLine("Student question:")
            append(promptText)
        }

        val chatHistory: List<Content> = historyMessages.takeLast(8).map { msg ->
            content(role = if (msg.role == "model") "model" else "user") {
                text(msg.text.take(2000))
            }
        }

        return runWithFallback { model ->
            val accumulated = StringBuilder()
            if (attachedImage != null) {
                val multi = content {
                    image(attachedImage)
                    text(composedPrompt)
                }
                model.generateContentStream(multi).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
            } else {
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(composedPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
            }
            accumulated.toString()
        }
    }

    /**
     * Searches ONLY official public resources (never private student PDFs)
     * so the AI assistant can return accurate matching cards.
     */
    fun findMatchingResources(query: String, publicResources: List<StudyResource>): List<StudyResource> {
        val lower = query.lowercase()
        val resourceIntent = listOf("pdf", "note", "notes", "chapter", "lesson", "practice", "question", "send", "give")
            .any { it in lower }
        val tokens = lower.split(Regex("[^a-z0-9]+")).filter { it.length >= 3 && it !in setOf("give", "send", "the", "for", "this", "pdf", "notes", "note", "please", "want", "show", "about", "with") }
        val scored = publicResources.mapNotNull { res ->
            val hay = "${res.title} ${res.subject} ${res.chapter} class ${res.classLevel} ${res.contentType} ${res.description}".lowercase()
            val hits = tokens.count { it in hay }
            if (hits > 0) res to hits else null
        }.sortedByDescending { it.second }.map { it.first }
        return if (scored.isNotEmpty()) scored.take(4) else if (resourceIntent) publicResources.take(3) else emptyList()
    }

    fun observeAiHistory(userId: String): Flow<List<AiMessage>> =
        db.collection("users").document(userId).collection("ai_messages")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AiMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "users/$userId/ai_messages")
                throw error
            }

    suspend fun saveMessage(userId: String, role: String, text: String, language: String) {
        try {
            db.collection("users").document(userId).collection("ai_messages").document().set(
                mapOf(
                    "userId" to userId,
                    "role" to role,
                    "text" to text.take(12000),
                    "language" to if (language == "ne") "ne" else "en",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$userId/ai_messages")
        }
    }

    suspend fun clearHistory(userId: String) {
        try {
            val docs = db.collection("users").document(userId).collection("ai_messages").get().await()
            docs.documents.forEach { it.reference.delete().await() }
        } catch (_: Exception) {
        }
    }
}
