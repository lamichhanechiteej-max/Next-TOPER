package com.example.data.repository

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.CurriculumCatalog
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.CachedQuestionEntity
import com.example.data.local.CachedResourceEntity
import com.example.data.local.DownloadedPdfEntity
import com.example.data.local.OfflineAnnotationEntity
import com.example.data.local.OfflineAttemptEntity
import com.example.data.local.OfflineBookmarkEntity
import com.example.data.local.OfflineDao
import com.example.data.local.OfflineNoteEntity
import com.example.data.model.BookmarkItem
import com.example.data.model.PdfAnnotation
import com.example.data.model.PracticeAttempt
import com.example.data.model.PracticeQuestion
import com.example.data.model.PrivatePdf
import com.example.data.model.StudyNote
import com.example.data.model.StudyResource
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val OPTIONS_SEPARATOR = "\u001F"

class ContentRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
    private val offlineDao: OfflineDao,
) {
    private val auth = Firebase.auth
    private val httpClient = OkHttpClient()

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    // --- PUBLIC RESOURCES (ADMIN PUBLISHED) ---
    fun observePublicResources(): Flow<List<StudyResource>> =
        db.collection("resources")
            .whereEqualTo("visibility", "public")
            .snapshots()
            .map { snapshot ->
                val list = snapshot.toObjects(
                    StudyResource::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(compareBy({ it.classLevel }, { it.subject }, { it.lessonNumber }))
                // Mirror metadata into Room for offline browsing of previously seen catalog items
                offlineDao.upsertCachedResources(
                    list.map {
                        CachedResourceEntity(
                            resourceId = it.id,
                            title = it.title,
                            description = it.description,
                            classLevel = it.classLevel.toInt(),
                            subject = it.subject,
                            chapter = it.chapter,
                            lessonNumber = it.lessonNumber.toInt(),
                            contentType = it.contentType,
                            fileUrl = it.fileUrl,
                            bodyText = it.bodyText,
                            fileSizeBytes = it.fileSizeBytes,
                            updatedAtMs = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                        )
                    }
                )
                list
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "resources")
                throw error
            }

    fun observeCachedResourcesOffline(): Flow<List<StudyResource>> =
        offlineDao.observeCachedResources().map { entities ->
            entities.map {
                StudyResource(
                    id = it.resourceId,
                    title = it.title,
                    description = it.description,
                    classLevel = it.classLevel.toLong(),
                    subject = it.subject,
                    chapter = it.chapter,
                    lessonNumber = it.lessonNumber.toLong(),
                    contentType = it.contentType,
                    fileUrl = it.fileUrl,
                    bodyText = it.bodyText,
                    fileSizeBytes = it.fileSizeBytes,
                )
            }
        }

    suspend fun publishResource(
        resourceId: String? = null,
        title: String,
        description: String,
        classLevel: Int,
        subject: String,
        chapter: String,
        lessonNumber: Int,
        contentType: String,
        fileUrl: String,
        bodyText: String,
        fileSizeBytes: Long,
    ): Result<Unit> {
        val docRef = if (resourceId.isNullOrBlank()) {
            db.collection("resources").document()
        } else {
            db.collection("resources").document(resourceId)
        }
        return try {
            val uid = requireUid()
            require(title.trim().length >= 2) { "Title must be at least 2 characters." }
            require(fileSizeBytes in 0L..CurriculumCatalog.MAX_PDF_BYTES) {
                "PDF exceeds maximum allowed size of 50 MB."
            }
            if (resourceId.isNullOrBlank()) {
                val payload = mapOf(
                    "ownerId" to uid,
                    "title" to title.trim().take(200),
                    "description" to description.trim().take(2000),
                    "classLevel" to classLevel.coerceIn(5, 10).toLong(),
                    "subject" to subject.trim().take(80),
                    "chapter" to chapter.trim().take(150),
                    "lessonNumber" to lessonNumber.coerceIn(1, 200).toLong(),
                    "contentType" to contentType,
                    "visibility" to "public",
                    "fileUrl" to fileUrl.trim().take(2000),
                    "bodyText" to bodyText.take(50000),
                    "fileSizeBytes" to fileSizeBytes,
                    "mimeType" to if (contentType == "PDF") "application/pdf" else "text/plain",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to title.trim().take(200),
                        "description" to description.trim().take(2000),
                        "classLevel" to classLevel.coerceIn(5, 10).toLong(),
                        "subject" to subject.trim().take(80),
                        "chapter" to chapter.trim().take(150),
                        "lessonNumber" to lessonNumber.coerceIn(1, 200).toLong(),
                        "contentType" to contentType,
                        "fileUrl" to fileUrl.trim().take(2000),
                        "bodyText" to bodyText.take(50000),
                        "fileSizeBytes" to fileSizeBytes,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteResource(resourceId: String): Result<Unit> {
        val path = "resources/$resourceId"
        return try {
            db.collection("resources").document(resourceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- STUDENT PRIVATE PDF UPLOADS (OWNER ONLY, UP TO 50 MB) ---
    fun observeDownloadedPdfs(userId: String): Flow<List<DownloadedPdfEntity>> =
        offlineDao.observeDownloadedPdfs(userId)

    fun observePrivatePdfs(userId: String): Flow<List<PrivatePdf>> =
        db.collection("users").document(userId).collection("private_pdfs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    PrivatePdf::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "users/$userId/private_pdfs")
                throw error
            }

    suspend fun importPrivatePdf(userId: String, uri: Uri, subject: String): Result<DownloadedPdfEntity> =
        withContext(Dispatchers.IO) {
            try {
                val uid = requireUid()
                check(uid == userId) { "Session changed; refusing cross-user upload." }
                val resolver = context.contentResolver
                var displayName = "Private Document.pdf"
                var fileSize = 0L
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) displayName = c.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0) fileSize = c.getLong(sizeIdx)
                    }
                }
                if (fileSize > CurriculumCatalog.MAX_PDF_BYTES) {
                    return@withContext Result.failure(IllegalArgumentException("PDF exceeds 50 MB limit."))
                }
                val userDir = File(context.filesDir, "pdfs/$uid").apply { mkdirs() }
                val id = "priv_${UUID.randomUUID().toString().take(12)}"
                val dest = File(userDir, "$id.pdf")
                var bytesCopied = 0L
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            bytesCopied += read
                            if (bytesCopied > CurriculumCatalog.MAX_PDF_BYTES) {
                                dest.delete()
                                return@withContext Result.failure(IllegalArgumentException("PDF exceeds 50 MB limit."))
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected PDF."))

                val cleanTitle = displayName.removeSuffix(".pdf").take(200).ifBlank { "Private PDF" }
                val entity = DownloadedPdfEntity(
                    resourceId = id,
                    ownerUserId = uid,
                    title = cleanTitle,
                    subject = subject.ifBlank { "Personal" },
                    chapter = "Private Upload",
                    classLevel = 0,
                    contentType = "PDF",
                    localFilePath = dest.absolutePath,
                    fileSizeBytes = bytesCopied,
                    downloadedAtMs = System.currentTimeMillis(),
                    privateUpload = true,
                )
                offlineDao.upsertDownloadedPdf(entity)

                // Sync private metadata to Firestore under strictly owner-isolated path
                db.collection("users").document(uid).collection("private_pdfs").document(id).set(
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "subject" to subject.ifBlank { "Personal" }.take(80),
                        "localUri" to dest.name,
                        "fileSizeBytes" to bytesCopied,
                        "pageCount" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

                Result.success(entity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.CREATE, "users/$userId/private_pdfs")
                Result.failure(e)
            }
        }

    /**
     * Downloads a remote PDF (or generates an offline readable study PDF from text notes/bodyText)
     * into app-private storage strictly scoped to this student UID.
     */
    suspend fun downloadResourceForOffline(
        userId: String,
        resource: StudyResource,
    ): Result<DownloadedPdfEntity> = withContext(Dispatchers.IO) {
        try {
            val uid = requireUid()
            check(uid == userId) { "Session changed." }
            val userDir = File(context.filesDir, "pdfs/$uid").apply { mkdirs() }
            val dest = File(userDir, "${resource.id}.pdf")

            if (resource.fileUrl.startsWith("https://")) {
                val request = Request.Builder().url(resource.fileUrl).build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Download failed (HTTP ${response.code}).")
                        )
                    }
                    val body = response.body ?: return@withContext Result.failure(
                        IllegalStateException("Empty download response.")
                    )
                    var bytesWritten = 0L
                    body.byteStream().use { input ->
                        FileOutputStream(dest).use { output ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                bytesWritten += read
                                if (bytesWritten > CurriculumCatalog.MAX_PDF_BYTES) {
                                    dest.delete()
                                    return@withContext Result.failure(
                                        IllegalArgumentException("Remote file exceeds 50 MB.")
                                    )
                                }
                                output.write(buf, 0, read)
                            }
                        }
                    }
                }
            } else {
                // Generate an actual renderable PDF file from the resource's text body/description
                writeTextAsPdf(dest, resource)
            }

            val entity = DownloadedPdfEntity(
                resourceId = resource.id,
                ownerUserId = uid,
                title = resource.title,
                subject = resource.subject,
                chapter = resource.chapter,
                classLevel = resource.classLevel.toInt(),
                contentType = resource.contentType,
                localFilePath = dest.absolutePath,
                fileSizeBytes = dest.length(),
                downloadedAtMs = System.currentTimeMillis(),
                privateUpload = false,
            )
            offlineDao.upsertDownloadedPdf(entity)
            Result.success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeOfflineDownload(userId: String, resourceId: String) = withContext(Dispatchers.IO) {
        val existing = offlineDao.getDownloadedPdf(userId, resourceId) ?: return@withContext
        val file = File(existing.localFilePath)
        if (file.exists()) file.delete()
        offlineDao.deleteDownloadedPdf(userId, resourceId)
    }

    private fun writeTextAsPdf(dest: File, resource: StudyResource) {
        val pdfDoc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val titlePaint = Paint().apply {
            textSize = 20f
            isFakeBoldText = true
            isAntiAlias = true
        }
        val metaPaint = Paint().apply {
            textSize = 11f
            isAntiAlias = true
            color = android.graphics.Color.DKGRAY
        }
        val bodyPaint = Paint().apply {
            textSize = 13f
            isAntiAlias = true
            color = android.graphics.Color.BLACK
        }
        val fullText = buildString {
            appendLine(resource.description)
            if (resource.bodyText.isNotBlank()) {
                appendLine()
                appendLine(resource.bodyText)
            }
        }.ifBlank { "No text content attached to this resource." }

        val lines = mutableListOf<String>()
        fullText.lines().forEach { paragraph ->
            if (paragraph.isBlank()) {
                lines.add("")
            } else {
                val words = paragraph.split(" ")
                var current = ""
                for (w in words) {
                    val candidate = if (current.isEmpty()) w else "$current $w"
                    if (bodyPaint.measureText(candidate) > pageWidth - 96f) {
                        lines.add(current)
                        current = w
                    } else {
                        current = candidate
                    }
                }
                if (current.isNotEmpty()) lines.add(current)
            }
        }

        val linesPerPage = 32
        val totalPages = ((lines.size + linesPerPage - 1) / linesPerPage).coerceAtLeast(1)
        for (pageIndex in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(android.graphics.Color.WHITE)
            var y = 64f
            if (pageIndex == 0) {
                canvas.drawText(resource.title.take(48), 48f, y, titlePaint)
                y += 24f
                canvas.drawText(
                    "NEXT STUDY • Class ${resource.classLevel} • ${resource.subject} • ${resource.chapter} (Lesson ${resource.lessonNumber})",
                    48f,
                    y,
                    metaPaint,
                )
                y += 28f
            }
            val start = pageIndex * linesPerPage
            val end = (start + linesPerPage).coerceAtMost(lines.size)
            for (i in start until end) {
                canvas.drawText(lines[i], 48f, y, bodyPaint)
                y += 20f
            }
            canvas.drawText("Page ${pageIndex + 1} of $totalPages", pageWidth - 120f, pageHeight - 36f, metaPaint)
            pdfDoc.finishPage(page)
        }
        FileOutputStream(dest).use { pdfDoc.writeTo(it) }
        pdfDoc.close()
    }

    // --- PRACTICE QUESTIONS ---
    fun observePracticeQuestions(): Flow<List<PracticeQuestion>> =
        db.collection("practice_questions")
            .whereEqualTo("visibility", "public")
            .snapshots()
            .map { snapshot ->
                val list = snapshot.toObjects(
                    PracticeQuestion::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                offlineDao.upsertCachedQuestions(
                    list.map {
                        CachedQuestionEntity(
                            questionId = it.id,
                            classLevel = it.classLevel.toInt(),
                            subject = it.subject,
                            chapter = it.chapter,
                            questionType = it.questionType,
                            difficulty = it.difficulty,
                            prompt = it.prompt,
                            optionsJoined = it.options.joinToString(OPTIONS_SEPARATOR),
                            correctAnswer = it.correctAnswer,
                            explanation = it.explanation,
                        )
                    }
                )
                list
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "practice_questions")
                throw error
            }

    fun observeCachedQuestionsOffline(): Flow<List<PracticeQuestion>> =
        offlineDao.observeCachedQuestions().map { list ->
            list.map {
                PracticeQuestion(
                    id = it.questionId,
                    classLevel = it.classLevel.toLong(),
                    subject = it.subject,
                    chapter = it.chapter,
                    questionType = it.questionType,
                    difficulty = it.difficulty,
                    prompt = it.prompt,
                    options = if (it.optionsJoined.isEmpty()) emptyList() else it.optionsJoined.split(OPTIONS_SEPARATOR),
                    correctAnswer = it.correctAnswer,
                    explanation = it.explanation,
                )
            }
        }

    suspend fun addPracticeQuestion(
        classLevel: Int,
        subject: String,
        chapter: String,
        questionType: String,
        difficulty: String,
        prompt: String,
        options: List<String>,
        correctAnswer: String,
        explanation: String,
    ): Result<Unit> {
        val docRef = db.collection("practice_questions").document()
        return try {
            val uid = requireUid()
            docRef.set(
                mapOf(
                    "ownerId" to uid,
                    "classLevel" to classLevel.coerceIn(5, 10).toLong(),
                    "subject" to subject.trim().take(80),
                    "chapter" to chapter.trim().take(150),
                    "questionType" to questionType,
                    "difficulty" to difficulty,
                    "prompt" to prompt.trim().take(2000),
                    "options" to options.take(8),
                    "correctAnswer" to correctAnswer.trim().take(500),
                    "explanation" to explanation.trim().take(2000),
                    "visibility" to "public",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    // --- BOOKMARKS (ROOM OFFLINE + FIRESTORE SYNC) ---
    fun observeBookmarks(userId: String): Flow<List<BookmarkItem>> =
        offlineDao.observeBookmarks(userId).map { list ->
            list.map {
                BookmarkItem(
                    id = it.bookmarkId,
                    userId = it.ownerUserId,
                    resourceId = it.resourceId,
                    title = it.title,
                    pageNumber = it.pageNumber.toLong(),
                )
            }
        }

    suspend fun addBookmark(userId: String, resourceId: String, title: String, pageNumber: Int, online: Boolean): Result<Unit> {
        val id = "bm_${resourceId}_${pageNumber}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val entity = OfflineBookmarkEntity(
            bookmarkId = id,
            ownerUserId = userId,
            resourceId = resourceId,
            title = title.take(200),
            pageNumber = pageNumber.coerceAtLeast(1),
            createdAtMs = System.currentTimeMillis(),
            pendingSync = !online,
        )
        offlineDao.upsertBookmark(entity)
        if (!online) return Result.success(Unit)
        return try {
            db.collection("users").document(userId).collection("bookmarks").document(id).set(
                mapOf(
                    "userId" to userId,
                    "resourceId" to resourceId,
                    "title" to title.take(200),
                    "pageNumber" to pageNumber.coerceAtLeast(1).toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            offlineDao.upsertBookmark(entity.copy(pendingSync = false))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offlineDao.upsertBookmark(entity.copy(pendingSync = true))
            handleFirestoreError(e, OperationType.CREATE, "users/$userId/bookmarks/$id")
            Result.failure(e)
        }
    }

    suspend fun deleteBookmark(userId: String, bookmarkId: String, online: Boolean) {
        offlineDao.deleteBookmark(userId, bookmarkId)
        if (online) {
            try {
                db.collection("users").document(userId).collection("bookmarks").document(bookmarkId).delete().await()
            } catch (_: Exception) {
            }
        }
    }

    // --- PERSONAL STUDY NOTES (ROOM OFFLINE + FIRESTORE SYNC) ---
    fun observeStudyNotes(userId: String): Flow<List<StudyNote>> =
        offlineDao.observeNotes(userId).map { list ->
            list.map {
                StudyNote(
                    id = it.noteId,
                    userId = it.ownerUserId,
                    resourceId = it.resourceId,
                    title = it.title,
                    content = it.content,
                    subject = it.subject,
                    classLevel = it.classLevel.toLong(),
                )
            }
        }

    suspend fun saveStudyNote(
        userId: String,
        noteId: String?,
        title: String,
        content: String,
        subject: String,
        classLevel: Int,
        resourceId: String = "",
        online: Boolean,
    ): Result<Unit> {
        val id = noteId?.takeIf { it.isNotBlank() } ?: "note_${UUID.randomUUID().toString().take(12)}"
        val entity = OfflineNoteEntity(
            noteId = id,
            ownerUserId = userId,
            resourceId = resourceId,
            title = title.trim().take(200),
            content = content.take(20000),
            subject = subject.take(80),
            classLevel = classLevel.coerceIn(5, 10),
            updatedAtMs = System.currentTimeMillis(),
            pendingSync = !online,
        )
        offlineDao.upsertNote(entity)
        if (!online) return Result.success(Unit)
        return try {
            val docRef = db.collection("users").document(userId).collection("study_notes").document(id)
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "title" to entity.title,
                        "content" to entity.content,
                        "subject" to entity.subject,
                        "classLevel" to entity.classLevel.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "resourceId" to resourceId,
                        "title" to entity.title,
                        "content" to entity.content,
                        "subject" to entity.subject,
                        "classLevel" to entity.classLevel.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            offlineDao.upsertNote(entity.copy(pendingSync = false))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offlineDao.upsertNote(entity.copy(pendingSync = true))
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/study_notes/$id")
            Result.failure(e)
        }
    }

    suspend fun deleteStudyNote(userId: String, noteId: String, online: Boolean) {
        offlineDao.deleteNote(userId, noteId)
        if (online) {
            try {
                db.collection("users").document(userId).collection("study_notes").document(noteId).delete().await()
            } catch (_: Exception) {
            }
        }
    }

    // --- PDF ANNOTATIONS (ROOM OFFLINE + FIRESTORE SYNC) ---
    suspend fun loadAnnotation(userId: String, resourceId: String, pageNumber: Int): OfflineAnnotationEntity? =
        offlineDao.getAnnotation(userId, resourceId, pageNumber)

    suspend fun saveAnnotation(
        userId: String,
        resourceId: String,
        pageNumber: Int,
        strokesJson: String,
        noteText: String,
        online: Boolean,
    ): Result<Unit> {
        val key = "${resourceId}_p${pageNumber}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val entity = OfflineAnnotationEntity(
            annotationKey = "${userId}_$key",
            ownerUserId = userId,
            resourceId = resourceId,
            pageNumber = pageNumber,
            strokesJson = strokesJson.take(200000),
            noteText = noteText.take(5000),
            updatedAtMs = System.currentTimeMillis(),
            pendingSync = !online,
        )
        offlineDao.upsertAnnotation(entity)
        if (!online) return Result.success(Unit)
        return try {
            val docRef = db.collection("users").document(userId).collection("annotations").document(key)
            if (docRef.get().await().exists()) {
                docRef.update(
                    mapOf(
                        "strokesJson" to entity.strokesJson,
                        "noteText" to entity.noteText,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "resourceId" to resourceId,
                        "pageNumber" to pageNumber.toLong(),
                        "strokesJson" to entity.strokesJson,
                        "noteText" to entity.noteText,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            offlineDao.upsertAnnotation(entity.copy(pendingSync = false))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offlineDao.upsertAnnotation(entity.copy(pendingSync = true))
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/annotations/$key")
            Result.failure(e)
        }
    }

    // --- PRACTICE ATTEMPTS ---
    fun observeAttempts(userId: String): Flow<List<PracticeAttempt>> =
        offlineDao.observeAttempts(userId).map { list ->
            list.map {
                PracticeAttempt(
                    id = it.attemptId,
                    userId = it.ownerUserId,
                    classLevel = it.classLevel.toLong(),
                    subject = it.subject,
                    chapter = it.chapter,
                    score = it.score.toLong(),
                    totalQuestions = it.totalQuestions.toLong(),
                )
            }
        }

    suspend fun recordPracticeAttempt(
        userId: String,
        classLevel: Int,
        subject: String,
        chapter: String,
        score: Int,
        totalQuestions: Int,
        online: Boolean,
    ): Result<Unit> {
        val id = "att_${UUID.randomUUID().toString().take(12)}"
        val entity = OfflineAttemptEntity(
            attemptId = id,
            ownerUserId = userId,
            classLevel = classLevel,
            subject = subject,
            chapter = chapter,
            score = score.coerceAtLeast(0),
            totalQuestions = totalQuestions.coerceAtLeast(1),
            createdAtMs = System.currentTimeMillis(),
            pendingSync = !online,
        )
        offlineDao.upsertAttempt(entity)
        if (!online) return Result.success(Unit)
        return try {
            db.collection("users").document(userId).collection("practice_attempts").document(id).set(
                mapOf(
                    "userId" to userId,
                    "classLevel" to classLevel.coerceIn(5, 10).toLong(),
                    "subject" to subject.take(80),
                    "chapter" to chapter.take(150),
                    "score" to entity.score.toLong(),
                    "totalQuestions" to entity.totalQuestions.toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            offlineDao.upsertAttempt(entity.copy(pendingSync = false))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            offlineDao.upsertAttempt(entity.copy(pendingSync = true))
            handleFirestoreError(e, OperationType.CREATE, "users/$userId/practice_attempts/$id")
            Result.failure(e)
        }
    }

    /**
     * Automatically synchronizes pending offline writes & pulls cloud copies
     * whenever the student regains internet connectivity.
     */
    suspend fun syncPendingOfflineData(userId: String): Result<Int> {
        var syncedCount = 0
        return try {
            // 1. Push pending notes
            offlineDao.getPendingNotes(userId).forEach { note ->
                val res = saveStudyNote(userId, note.noteId, note.title, note.content, note.subject, note.classLevel, note.resourceId, true)
                if (res.isSuccess) syncedCount++
            }
            // 2. Push pending bookmarks
            offlineDao.getPendingBookmarks(userId).forEach { bm ->
                val res = addBookmark(userId, bm.resourceId, bm.title, bm.pageNumber, true)
                if (res.isSuccess) syncedCount++
            }
            // 3. Push pending annotations
            offlineDao.getPendingAnnotations(userId).forEach { ann ->
                val res = saveAnnotation(userId, ann.resourceId, ann.pageNumber, ann.strokesJson, ann.noteText, true)
                if (res.isSuccess) syncedCount++
            }
            // 4. Push pending attempts
            offlineDao.getPendingAttempts(userId).forEach { att ->
                val res = recordPracticeAttempt(userId, att.classLevel, att.subject, att.chapter, att.score, att.totalQuestions, true)
                if (res.isSuccess) syncedCount++
            }
            // 5. Pull remote notes & bookmarks for cross-device sync
            val remoteNotes = db.collection("users").document(userId).collection("study_notes").get().await()
                .toObjects(StudyNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (remoteNotes.isNotEmpty()) {
                offlineDao.upsertNotes(
                    remoteNotes.map {
                        OfflineNoteEntity(
                            noteId = it.id,
                            ownerUserId = userId,
                            resourceId = it.resourceId,
                            title = it.title,
                            content = it.content,
                            subject = it.subject,
                            classLevel = it.classLevel.toInt(),
                            updatedAtMs = it.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                            pendingSync = false,
                        )
                    }
                )
            }
            val remoteBookmarks = db.collection("users").document(userId).collection("bookmarks").get().await()
                .toObjects(BookmarkItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            remoteBookmarks.forEach {
                offlineDao.upsertBookmark(
                    OfflineBookmarkEntity(
                        bookmarkId = it.id,
                        ownerUserId = userId,
                        resourceId = it.resourceId,
                        title = it.title,
                        pageNumber = it.pageNumber.toInt(),
                        createdAtMs = it.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                        pendingSync = false,
                    )
                )
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$userId/sync")
            Result.failure(e)
        }
    }
}
