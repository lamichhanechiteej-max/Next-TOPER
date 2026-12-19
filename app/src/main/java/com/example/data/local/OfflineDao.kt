package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineDao {
    // Downloaded PDFs (strictly filtered by student UID!)
    @Query("SELECT * FROM downloaded_pdfs WHERE ownerUserId = :uid ORDER BY downloadedAtMs DESC")
    fun observeDownloadedPdfs(uid: String): Flow<List<DownloadedPdfEntity>>

    @Query("SELECT * FROM downloaded_pdfs WHERE ownerUserId = :uid AND resourceId = :resourceId LIMIT 1")
    suspend fun getDownloadedPdf(uid: String, resourceId: String): DownloadedPdfEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownloadedPdf(entity: DownloadedPdfEntity)

    @Query("DELETE FROM downloaded_pdfs WHERE ownerUserId = :uid AND resourceId = :resourceId")
    suspend fun deleteDownloadedPdf(uid: String, resourceId: String)

    // Notes
    @Query("SELECT * FROM offline_notes WHERE ownerUserId = :uid ORDER BY updatedAtMs DESC")
    fun observeNotes(uid: String): Flow<List<OfflineNoteEntity>>

    @Query("SELECT * FROM offline_notes WHERE ownerUserId = :uid AND pendingSync = 1")
    suspend fun getPendingNotes(uid: String): List<OfflineNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: OfflineNoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<OfflineNoteEntity>)

    @Query("DELETE FROM offline_notes WHERE ownerUserId = :uid AND noteId = :noteId")
    suspend fun deleteNote(uid: String, noteId: String)

    // Bookmarks
    @Query("SELECT * FROM offline_bookmarks WHERE ownerUserId = :uid ORDER BY createdAtMs DESC")
    fun observeBookmarks(uid: String): Flow<List<OfflineBookmarkEntity>>

    @Query("SELECT * FROM offline_bookmarks WHERE ownerUserId = :uid AND pendingSync = 1")
    suspend fun getPendingBookmarks(uid: String): List<OfflineBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(item: OfflineBookmarkEntity)

    @Query("DELETE FROM offline_bookmarks WHERE ownerUserId = :uid AND bookmarkId = :bookmarkId")
    suspend fun deleteBookmark(uid: String, bookmarkId: String)

    // Annotations
    @Query("SELECT * FROM offline_annotations WHERE ownerUserId = :uid AND resourceId = :resourceId AND pageNumber = :pageNumber LIMIT 1")
    suspend fun getAnnotation(uid: String, resourceId: String, pageNumber: Int): OfflineAnnotationEntity?

    @Query("SELECT * FROM offline_annotations WHERE ownerUserId = :uid AND pendingSync = 1")
    suspend fun getPendingAnnotations(uid: String): List<OfflineAnnotationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotation(item: OfflineAnnotationEntity)

    // Resource cache (only used for offline browsing of previously fetched metadata/notes)
    @Query("SELECT * FROM offline_resources_cache ORDER BY classLevel ASC, subject ASC, lessonNumber ASC")
    fun observeCachedResources(): Flow<List<CachedResourceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedResources(items: List<CachedResourceEntity>)

    // Practice questions cache
    @Query("SELECT * FROM offline_questions_cache")
    fun observeCachedQuestions(): Flow<List<CachedQuestionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedQuestions(items: List<CachedQuestionEntity>)

    // Practice attempts
    @Query("SELECT * FROM offline_attempts WHERE ownerUserId = :uid ORDER BY createdAtMs DESC")
    fun observeAttempts(uid: String): Flow<List<OfflineAttemptEntity>>

    @Query("SELECT * FROM offline_attempts WHERE ownerUserId = :uid AND pendingSync = 1")
    suspend fun getPendingAttempts(uid: String): List<OfflineAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttempt(item: OfflineAttemptEntity)
}
