package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.concurrent.TimeUnit

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val role: String = "student", // "student" | "super_admin"
    val subscriptionStatus: String = "inactive", // "active" | "inactive" | "expired" | "cancelled"
    val planType: String = "none", // "none" | "monthly" | "yearly" | "admin_free"
    val freeAccess: Boolean = false,
    val subscriptionStartAt: Timestamp? = null,
    val subscriptionExpiryAt: Timestamp? = null,
    val selectedClass: Long = 10L,
    val language: String = "en",
    val notificationsEnabled: Boolean = true,
    val quietHoursStart: Long = 22L,
    val quietHoursEnd: Long = 6L,
    val currentStreak: Long = 0L,
    val longestStreak: Long = 0L,
    val lastStudyDate: String = "",
    val studyDays: List<String> = emptyList(),
    val weeklyStudyMinutes: Long = 0L,
    val online: Boolean = true,
    val blockedUserIds: List<String> = emptyList(),
    val aiQuestionsCount: Long = 0L,
    val aiDailyDate: String = "",
    val aiDailyCount: Long = 0L,
    val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val superAdmin: Boolean
        get() = role == "super_admin" || email.equals("lamichhanechiteej@gmail.com", ignoreCase = true)

    /** True when the student has an active paid AI Limit Boost plan (50/day), free access grant, or super admin. */
    val hasActiveAccess: Boolean
        get() {
            if (superAdmin || freeAccess) return true
            if (subscriptionStatus != "active") return false
            val expiry = subscriptionExpiryAt ?: return false
            return expiry.toDate().time > System.currentTimeMillis()
        }

    val dailyAiLimit: Int
        get() = when {
            superAdmin -> Int.MAX_VALUE
            hasActiveAccess -> com.example.core.CurriculumCatalog.PAID_DAILY_AI_LIMIT
            else -> com.example.core.CurriculumCatalog.FREE_DAILY_AI_LIMIT
        }

    fun aiUsedToday(today: String): Int =
        if (aiDailyDate == today) aiDailyCount.toInt().coerceAtLeast(0) else 0

    fun aiRemainingToday(today: String): Int =
        if (superAdmin) Int.MAX_VALUE else (dailyAiLimit - aiUsedToday(today)).coerceAtLeast(0)

    val remainingDays: Int
        get() {
            if (superAdmin || freeAccess) return Int.MAX_VALUE
            val expiry = subscriptionExpiryAt ?: return 0
            val diffMs = expiry.toDate().time - System.currentTimeMillis()
            return if (diffMs <= 0L) 0 else TimeUnit.MILLISECONDS.toDays(diffMs).toInt() + 1
        }
}

@Keep
@IgnoreExtraProperties
data class StudentDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val selectedClass: Long = 10L,
    val visibility: String = "students",
    val online: Boolean = false,
    val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyResource(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val title: String = "",
    val description: String = "",
    val classLevel: Long = 10L,
    val subject: String = "Mathematics",
    val chapter: String = "Chapter 1",
    val lessonNumber: Long = 1L,
    val contentType: String = "PDF", // "PDF" | "NOTES" | "PRACTICE"
    val visibility: String = "public",
    val fileUrl: String = "",
    val storagePath: String = "",
    val bodyText: String = "",
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "application/pdf",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivatePdf(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "Personal",
    val localUri: String = "",
    val fileSizeBytes: Long = 0L,
    val pageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PracticeQuestion(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val classLevel: Long = 10L,
    val subject: String = "Mathematics",
    val chapter: String = "Sets",
    val questionType: String = "MCQ", // "MCQ" | "SHORT" | "NUMERICAL" | "TRUE_FALSE"
    val difficulty: String = "MEDIUM", // "EASY" | "MEDIUM" | "HARD"
    val prompt: String = "",
    val options: List<String> = emptyList(),
    val correctAnswer: String = "",
    val explanation: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val planType: String = "weekly", // "weekly" | "monthly"
    val claimedAmountNpr: Long = 20L,
    val provider: String = "qr", // "qr" | "esewa" | "khalti"
    val transactionRef: String = "",
    val message: String = "",
    val screenshotData: String = "",
    val status: String = "pending", // "pending" | "approved" | "rejected"
    val adminReply: String = "",
    val internalNote: String = "",
    val subscriptionActivated: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "",
    val studentEmail: String = "",
    val provider: String = "qr",
    val transactionId: String = "",
    val amountNpr: Long = 20L,
    val currency: String = "NPR",
    val planType: String = "weekly",
    val status: String = "verified",
    val subscriptionActivated: Boolean = false,
    val expiryAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SubscriptionHistory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorUid: String = "",
    val action: String = "",
    val planType: String = "",
    val daysDelta: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatConversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    val unreadCounts: Map<String, Long> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val senderId: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val audience: String = "all", // "all" | "user" | "admin"
    val targetUserId: String = "",
    val senderId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "announcement", // "announcement" | "study" | "payment_alert" | "subscription"
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BookmarkItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val resourceId: String = "",
    val title: String = "",
    val pageNumber: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StudyNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val resourceId: String = "",
    val title: String = "",
    val content: String = "",
    val subject: String = "General",
    val classLevel: Long = 10L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PdfAnnotation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val resourceId: String = "",
    val pageNumber: Long = 1L,
    val strokesJson: String = "[]",
    val noteText: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PracticeAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val classLevel: Long = 10L,
    val subject: String = "",
    val chapter: String = "",
    val score: Long = 0L,
    val totalQuestions: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AiMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user", // "user" | "model"
    val text: String = "",
    val language: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AbuseReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val conversationId: String = "",
    val reason: String = "",
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val esewaConfigured: Boolean = false,
    val khaltiConfigured: Boolean = false,
    val backendVerificationUrl: String = "",
    val studentPdfUploadsEnabled: Boolean = true,
    val recipientName: String = "Krishna Kumari Dahal",
    val recipientPhone: String = "9705649863",
    val paymentQrData: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)
