package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.core.CurriculumCatalog
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AppConfig
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentReport
import com.example.data.model.SubscriptionHistory
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.UUID

sealed interface PaymentLaunchResult {
    data class Launched(val method: String) : PaymentLaunchResult
    data class NotConfigured(val message: String) : PaymentLaunchResult
    data class Failed(val message: String) : PaymentLaunchResult
}

class PaymentRepository(
    private val context: Context,
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    fun observeAppConfig(): Flow<AppConfig> =
        db.collection("app_config").document("payment_status")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    AppConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: AppConfig(id = "payment_status")
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                emit(AppConfig(id = "payment_status"))
            }

    suspend fun updateAppConfig(
        esewaConfigured: Boolean,
        khaltiConfigured: Boolean,
        backendVerificationUrl: String,
        studentPdfUploadsEnabled: Boolean,
        paymentQrData: String = "",
    ): Result<Unit> {
        val path = "app_config/payment_status"
        return try {
            db.collection("app_config").document("payment_status").set(
                mapOf(
                    "esewaConfigured" to esewaConfigured,
                    "khaltiConfigured" to khaltiConfigured,
                    "backendVerificationUrl" to backendVerificationUrl.trim().take(500),
                    "studentPdfUploadsEnabled" to studentPdfUploadsEnabled,
                    "recipientName" to CurriculumCatalog.PAYMENT_RECIPIENT_NAME,
                    "recipientPhone" to CurriculumCatalog.PAYMENT_RECIPIENT_PHONE,
                    "paymentQrData" to paymentQrData.take(580000),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Initiates real official eSewa or Khalti app/checkout flow ONLY when the administrator has
     * configured the production merchant backend verification URL.
     * Never fakes payment success or asks students for merchant secrets/PINs.
     */
    fun launchOfficialPayment(
        provider: String, // "esewa" or "khalti"
        planType: String, // "weekly" or "monthly"
        config: AppConfig,
        userId: String,
    ): PaymentLaunchResult {
        val isConfigured = if (provider == "esewa") config.esewaConfigured else config.khaltiConfigured
        val backendUrl = config.backendVerificationUrl.trim()
        if (!isConfigured || !backendUrl.startsWith("https://")) {
            val providerName = if (provider == "esewa") "eSewa" else "Khalti"
            return PaymentLaunchResult.NotConfigured(
                "$providerName merchant verification backend is not yet configured by Administrator: Chiteej. " +
                    "Please pay via the QR code above and upload your screenshot with a message for approval."
            )
        }
        val amount = if (planType == "monthly") CurriculumCatalog.MONTHLY_PRICE_NPR else CurriculumCatalog.WEEKLY_PRICE_NPR
        val checkoutUrl = Uri.parse(backendUrl).buildUpon()
            .appendPath("initiate")
            .appendQueryParameter("provider", provider)
            .appendQueryParameter("plan", planType)
            .appendQueryParameter("amountNpr", amount.toString())
            .appendQueryParameter("uid", userId)
            .appendQueryParameter("callback", "nextstudy://payment/callback")
            .build()

        val targetPackage = if (provider == "esewa") "com.f1soft.esewa" else "com.khalti"
        return try {
            val appLaunchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
            val webCheckoutIntent = Intent(Intent.ACTION_VIEW, checkoutUrl).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // Prefer official checkout URL (which supports eSewa/Khalti app links and secure fallback checkout)
            if (webCheckoutIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(webCheckoutIntent)
                PaymentLaunchResult.Launched(if (appLaunchIntent != null) "Official ${provider.uppercase()} checkout / app link opened" else "Official secure web checkout opened")
            } else if (appLaunchIntent != null) {
                appLaunchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(appLaunchIntent)
                PaymentLaunchResult.Launched("Official ${provider.uppercase()} app opened")
            } else {
                PaymentLaunchResult.Failed("No browser or official payment app available on this device.")
            }
        } catch (e: Exception) {
            PaymentLaunchResult.Failed(e.localizedMessage ?: "Failed to launch official payment flow.")
        }
    }

    // --- PAYMENT REPORTS (SCREENSHOT SUBMISSION) ---
    fun observeMyPaymentReports(userId: String): Flow<List<PaymentReport>> =
        db.collection("payment_reports")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    PaymentReport::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "payment_reports")
                throw error
            }

    fun observeAllPaymentReports(): Flow<List<PaymentReport>> =
        db.collection("payment_reports")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    PaymentReport::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "payment_reports")
                throw error
            }

    fun observeAllPayments(): Flow<List<PaymentRecord>> =
        db.collection("payments")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    PaymentRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "payments")
                throw error
            }

    fun observeSubscriptionHistory(userId: String? = null): Flow<List<SubscriptionHistory>> {
        val query = if (userId != null) {
            db.collection("subscription_history").whereEqualTo("userId", userId)
        } else {
            db.collection("subscription_history")
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SubscriptionHistory::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                handleFirestoreError(fsError ?: error, OperationType.LIST, "subscription_history")
                throw error
            }
    }

    suspend fun compressScreenshotToBase64(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Could not open screenshot image."))
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return@withContext Result.failure(IllegalArgumentException("Unsupported image format."))
            val maxDim = 960
            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height, 1f)
            val resized = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true,
            )
            var quality = 75
            var outputBytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
                outputBytes = out.toByteArray()
                quality -= 15
            } while (outputBytes.size > 380_000 && quality >= 30)
            Result.success(Base64.encodeToString(outputBytes, Base64.NO_WRAP))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitPaymentScreenshotReport(
        profile: UserProfile,
        planType: String,
        provider: String,
        transactionRef: String,
        message: String,
        screenshotBase64: String,
    ): Result<Unit> {
        val docRef = db.collection("payment_reports").document()
        return try {
            val uid = requireUid()
            val email = auth.currentUser?.email ?: profile.email
            val amount = if (planType == "monthly") {
                CurriculumCatalog.MONTHLY_PRICE_NPR.toLong()
            } else {
                CurriculumCatalog.WEEKLY_PRICE_NPR.toLong()
            }
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "studentName" to profile.displayName.ifBlank { "Student" }.take(120),
                    "studentEmail" to email.take(180),
                    "planType" to planType,
                    "claimedAmountNpr" to amount,
                    "provider" to provider,
                    "transactionRef" to transactionRef.trim().take(120),
                    "message" to message.trim().take(1500),
                    "screenshotData" to screenshotBase64.take(580000),
                    "status" to "pending",
                    "adminReply" to "",
                    "internalNote" to "",
                    "subscriptionActivated" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // Create admin-only payment alert notification (never visible to students!)
            db.collection("notifications").document().set(
                mapOf(
                    "audience" to "admin",
                    "senderId" to uid,
                    "title" to "New Payment Report (${provider.uppercase()})",
                    "body" to "${profile.displayName} submitted NPR $amount screenshot (${planType}) — Ref: ${transactionRef.ifBlank { "none" }}",
                    "category" to "payment_alert",
                    "read" to false,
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

    /**
     * Super-admin action: review a submitted payment screenshot report, add a private reply +
     * internal note, and optionally approve & activate subscription after verifying actual payment.
     */
    suspend fun reviewPaymentReport(
        report: PaymentReport,
        approve: Boolean,
        adminReply: String,
        internalNote: String,
        activateSubscription: Boolean,
    ): Result<Unit> {
        val adminUid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val newStatus = if (approve) "approved" else "rejected"
            db.collection("payment_reports").document(report.id).update(
                mapOf(
                    "status" to newStatus,
                    "adminReply" to adminReply.trim().take(1500),
                    "internalNote" to internalNote.trim().take(1500),
                    "subscriptionActivated" to (approve && activateSubscription),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            if (approve && activateSubscription) {
                val days = if (report.planType == "monthly") {
                    CurriculumCatalog.MONTHLY_DURATION_DAYS
                } else {
                    CurriculumCatalog.WEEKLY_DURATION_DAYS
                }
                val expiryCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
                val expiryTs = Timestamp(expiryCal.time)

                // Activate user subscription
                db.collection("users").document(report.userId).update(
                    mapOf(
                        "subscriptionStatus" to "active",
                        "planType" to report.planType,
                        "freeAccess" to false,
                        "subscriptionStartAt" to FieldValue.serverTimestamp(),
                        "subscriptionExpiryAt" to expiryTs,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

                // Write verified payment ledger record
                val txId = report.transactionRef.ifBlank { "ADM_${UUID.randomUUID().toString().take(8).uppercase()}" }
                db.collection("payments").document().set(
                    mapOf(
                        "userId" to report.userId,
                        "studentName" to report.studentName,
                        "studentEmail" to report.studentEmail,
                        "provider" to report.provider,
                        "transactionId" to txId.take(120),
                        "amountNpr" to report.claimedAmountNpr,
                        "currency" to "NPR",
                        "planType" to report.planType,
                        "status" to "verified",
                        "subscriptionActivated" to true,
                        "expiryAt" to expiryTs,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

                // Subscription history log
                db.collection("subscription_history").document().set(
                    mapOf(
                        "userId" to report.userId,
                        "actorUid" to adminUid,
                        "action" to "approved_activation",
                        "planType" to report.planType,
                        "daysDelta" to days.toLong(),
                        "note" to "Approved payment report ($txId)",
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // Private notification to the student
            db.collection("notifications").document().set(
                mapOf(
                    "audience" to "user",
                    "targetUserId" to report.userId,
                    "senderId" to adminUid,
                    "title" to if (approve) "AI Limit Plan Approved!" else "Payment Report Update",
                    "body" to adminReply.ifBlank {
                        if (approve) "Your ${if (report.planType == "monthly") "1 Month" else "1 Week"} plan is now active (50 AI uses/day)." else "Your payment report could not be verified. Please contact Administrator: Chiteej."
                    }.take(2000),
                    "category" to "subscription",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "payment_reports/${report.id}")
            Result.failure(e)
        }
    }

    // --- ADMIN SUBSCRIPTION MANAGEMENT ---
    suspend fun grantOrExtendSubscription(
        student: UserProfile,
        planType: String,
        daysToAdd: Int,
        grantFreeAccess: Boolean,
        note: String,
    ): Result<Unit> {
        val adminUid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val baseTime = student.subscriptionExpiryAt?.toDate()?.time?.takeIf { it > System.currentTimeMillis() }
                ?: System.currentTimeMillis()
            val expiryCal = Calendar.getInstance().apply {
                timeInMillis = baseTime
                add(Calendar.DAY_OF_YEAR, daysToAdd)
            }
            val expiryTs = Timestamp(expiryCal.time)
            db.collection("users").document(student.userId).update(
                mapOf(
                    "subscriptionStatus" to "active",
                    "planType" to planType,
                    "freeAccess" to grantFreeAccess,
                    "subscriptionStartAt" to FieldValue.serverTimestamp(),
                    "subscriptionExpiryAt" to expiryTs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            db.collection("subscription_history").document().set(
                mapOf(
                    "userId" to student.userId,
                    "actorUid" to adminUid,
                    "action" to if (grantFreeAccess) "grant_free" else "extend",
                    "planType" to planType,
                    "daysDelta" to daysToAdd.toLong(),
                    "note" to note.take(1000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${student.userId}")
            Result.failure(e)
        }
    }

    suspend fun cancelSubscription(student: UserProfile, note: String): Result<Unit> {
        val adminUid = try {
            requireUid()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (student.superAdmin) {
            return Result.failure(IllegalArgumentException("Cannot cancel or modify super admin access."))
        }
        return try {
            db.collection("users").document(student.userId).update(
                mapOf(
                    "subscriptionStatus" to "cancelled",
                    "freeAccess" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("subscription_history").document().set(
                mapOf(
                    "userId" to student.userId,
                    "actorUid" to adminUid,
                    "action" to "cancel",
                    "planType" to student.planType,
                    "daysDelta" to 0L,
                    "note" to note.take(1000),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${student.userId}")
            Result.failure(e)
        }
    }
}
