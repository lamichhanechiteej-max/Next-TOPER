package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "downloaded_pdfs")
data class DownloadedPdfEntity(
    @PrimaryKey val resourceId: String,
    val ownerUserId: String,
    val title: String,
    val subject: String,
    val chapter: String,
    val classLevel: Int,
    val contentType: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val downloadedAtMs: Long,
    val privateUpload: Boolean = false,
)

@Entity(tableName = "offline_notes")
data class OfflineNoteEntity(
    @PrimaryKey val noteId: String,
    val ownerUserId: String,
    val resourceId: String,
    val title: String,
    val content: String,
    val subject: String,
    val classLevel: Int,
    val updatedAtMs: Long,
    val pendingSync: Boolean = false,
)

@Entity(tableName = "offline_bookmarks")
data class OfflineBookmarkEntity(
    @PrimaryKey val bookmarkId: String,
    val ownerUserId: String,
    val resourceId: String,
    val title: String,
    val pageNumber: Int,
    val createdAtMs: Long,
    val pendingSync: Boolean = false,
)

@Entity(tableName = "offline_annotations")
data class OfflineAnnotationEntity(
    @PrimaryKey val annotationKey: String, // "${ownerUserId}_${resourceId}_${pageNumber}"
    val ownerUserId: String,
    val resourceId: String,
    val pageNumber: Int,
    val strokesJson: String,
    val noteText: String,
    val updatedAtMs: Long,
    val pendingSync: Boolean = false,
)

@Entity(tableName = "offline_resources_cache")
data class CachedResourceEntity(
    @PrimaryKey val resourceId: String,
    val title: String,
    val description: String,
    val classLevel: Int,
    val subject: String,
    val chapter: String,
    val lessonNumber: Int,
    val contentType: String,
    val fileUrl: String,
    val bodyText: String,
    val fileSizeBytes: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "offline_questions_cache")
data class CachedQuestionEntity(
    @PrimaryKey val questionId: String,
    val classLevel: Int,
    val subject: String,
    val chapter: String,
    val questionType: String,
    val difficulty: String,
    val prompt: String,
    val optionsJoined: String, // separated by "\u001F"
    val correctAnswer: String,
    val explanation: String,
)

@Entity(tableName = "offline_attempts")
data class OfflineAttemptEntity(
    @PrimaryKey val attemptId: String,
    val ownerUserId: String,
    val classLevel: Int,
    val subject: String,
    val chapter: String,
    val score: Int,
    val totalQuestions: Int,
    val createdAtMs: Long,
    val pendingSync: Boolean = false,
)
