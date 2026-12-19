package com.example.data.repository

import com.example.core.CurriculumCatalog
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.StudentDirectoryEntry
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AuthAndUserRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    private fun isVerifiedSuperAdmin(user: FirebaseUser): Boolean =
        user.email.equals(CurriculumCatalog.SUPER_ADMIN_EMAIL, ignoreCase = true) &&
            user.isEmailVerified

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserProfile> {
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            val admin = isVerifiedSuperAdmin(user)
            val profile = if (!snap.exists()) {
                val displayName = if (admin) {
                    CurriculumCatalog.SUPER_ADMIN_DISPLAY_NAME
                } else {
                    user.displayName?.takeIf { it.isNotBlank() } ?: "Student"
                }
                val email = user.email ?: ""
                val payload = mutableMapOf<String, Any>(
                    "userId" to user.uid,
                    "displayName" to displayName.take(120),
                    "email" to email.take(180),
                    "photoUrl" to (user.photoUrl?.toString().orEmpty().take(1000)),
                    "role" to if (admin) "super_admin" else "student",
                    "subscriptionStatus" to if (admin) "active" else "inactive",
                    "planType" to if (admin) "admin_free" else "none",
                    "freeAccess" to admin,
                    "selectedClass" to 10L,
                    "language" to "en",
                    "notificationsEnabled" to true,
                    "quietHoursStart" to 22L,
                    "quietHoursEnd" to 6L,
                    "currentStreak" to 0L,
                    "longestStreak" to 0L,
                    "lastStudyDate" to "",
                    "studyDays" to emptyList<String>(),
                    "weeklyStudyMinutes" to 0L,
                    "online" to true,
                    "blockedUserIds" to emptyList<String>(),
                    "aiQuestionsCount" to 0L,
                    "aiDailyDate" to "",
                    "aiDailyCount" to 0L,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
                docRef.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(
                    id = user.uid,
                    userId = user.uid,
                    displayName = displayName,
                    email = email,
                    role = if (admin) "super_admin" else "student",
                    subscriptionStatus = if (admin) "active" else "inactive",
                    planType = if (admin) "admin_free" else "none",
                    freeAccess = admin,
                )
            } else {
                // Keep online presence fresh
                docRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                snap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(id = user.uid, userId = user.uid)
            }
            upsertDirectoryEntry(profile, online = true)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun upsertDirectoryEntry(profile: UserProfile, online: Boolean) {
        if (profile.userId.isBlank()) return
        val dirPath = "student_directory/${profile.userId}"
        try {
            val payload = mapOf(
                "userId" to profile.userId,
                "displayName" to profile.displayName.ifBlank { "Student" }.take(120),
                "photoUrl" to profile.photoUrl.take(1000),
                "selectedClass" to profile.selectedClass.coerceIn(5L, 10L),
                "visibility" to "students",
                "online" to online,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("student_directory").document(profile.userId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, dirPath)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId) {
                    handleFirestoreError(fsError ?: error, OperationType.GET, "users/$userId")
                }
                throw error
            }

    fun observeAllStudents(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.displayName.lowercase(Locale.getDefault()) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "users")
                throw error
            }

    fun observeStudentDirectory(): Flow<List<StudentDirectoryEntry>> =
        db.collection("student_directory")
            .whereEqualTo("visibility", "students")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    StudentDirectoryEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.online }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "student_directory")
                throw error
            }

    suspend fun updateProfilePreferences(
        userId: String,
        displayName: String? = null,
        selectedClass: Int? = null,
        language: String? = null,
        notificationsEnabled: Boolean? = null,
        quietHoursStart: Int? = null,
        quietHoursEnd: Int? = null,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUid()
            check(uid == userId) { "Session changed; refusing cross-user update." }
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it }
            selectedClass?.coerceIn(5, 10)?.let { updates["selectedClass"] = it.toLong() }
            language?.takeIf { it == "en" || it == "ne" }?.let { updates["language"] = it }
            notificationsEnabled?.let { updates["notificationsEnabled"] = it }
            quietHoursStart?.coerceIn(0, 23)?.let { updates["quietHoursStart"] = it.toLong() }
            quietHoursEnd?.coerceIn(0, 23)?.let { updates["quietHoursEnd"] = it.toLong() }

            db.collection("users").document(userId).update(updates).await()

            // Mirror displayName/selectedClass in student directory if changed
            if (updates.containsKey("displayName") || updates.containsKey("selectedClass")) {
                val dirUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                updates["displayName"]?.let { dirUpdates["displayName"] = it }
                updates["selectedClass"]?.let { dirUpdates["selectedClass"] = it }
                db.collection("student_directory").document(userId).update(dirUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Records meaningful study activity (reading a PDF, completing a quiz, saving notes, or asking AI).
     * Never triggered merely by opening the app.
     */
    suspend fun recordMeaningfulStudyActivity(
        currentProfile: UserProfile,
        minutesSpent: Int = 5,
    ): Result<Unit> {
        val uid = currentProfile.userId.ifBlank { return Result.success(Unit) }
        val path = "users/$uid"
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val today = fmt.format(Date())
            val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            val yesterday = fmt.format(yesterdayCal.time)

            val newCurrentStreak = when (currentProfile.lastStudyDate) {
                today -> currentProfile.currentStreak.coerceAtLeast(1L)
                yesterday -> currentProfile.currentStreak + 1L
                else -> 1L
            }
            val newLongestStreak = maxOf(currentProfile.longestStreak, newCurrentStreak)
            val updatedDays = (currentProfile.studyDays + today).distinct().takeLast(365)
            val updatedMinutes = (currentProfile.weeklyStudyMinutes + minutesSpent.coerceAtLeast(1)).coerceAtMost(10080L)

            db.collection("users").document(uid).update(
                mapOf(
                    "currentStreak" to newCurrentStreak,
                    "longestStreak" to newLongestStreak,
                    "lastStudyDate" to today,
                    "studyDays" to updatedDays,
                    "weeklyStudyMinutes" to updatedMinutes,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun incrementAiQuestionCount(userId: String): Result<Unit> {
        val docRef = db.collection("users").document(userId)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val lastDate = snap.getString("aiDailyDate").orEmpty()
                val lastCount = snap.getLong("aiDailyCount") ?: 0L
                val newDailyCount = if (lastDate == today) lastCount + 1L else 1L
                tx.update(
                    docRef,
                    mapOf(
                        "aiQuestionsCount" to FieldValue.increment(1L),
                        "aiDailyDate" to today,
                        "aiDailyCount" to newDailyCount,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$userId")
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(userId: String, online: Boolean) {
        try {
            db.collection("users").document(userId).update(
                mapOf(
                    "online" to online,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("student_directory").document(userId).update(
                mapOf(
                    "online" to online,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun toggleBlockUser(currentProfile: UserProfile, targetUserId: String): Result<Unit> {
        val uid = currentProfile.userId
        return try {
            val current = currentProfile.blockedUserIds.toMutableList()
            if (current.contains(targetUserId)) {
                current.remove(targetUserId)
            } else if (current.size < 200) {
                current.add(targetUserId)
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "blockedUserIds" to current,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }
}
