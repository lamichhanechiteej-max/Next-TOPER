package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppPrefs
import com.example.core.NetworkMonitor
import com.example.core.NotificationHelper
import com.example.core.StudyPreferences
import com.example.core.ThemeMode
import com.example.core.friendlyFirestoreMessage
import com.example.data.local.DownloadedPdfEntity
import com.example.data.model.AbuseReport
import com.example.data.model.AppConfig
import com.example.data.model.BookmarkItem
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.NotificationItem
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentReport
import com.example.data.model.PracticeAttempt
import com.example.data.model.PracticeQuestion
import com.example.data.model.PrivatePdf
import com.example.data.model.StudentDirectoryEntry
import com.example.data.model.StudyNote
import com.example.data.model.StudyResource
import com.example.data.model.SubscriptionHistory
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AuthAndUserRepository
import com.example.data.repository.ChatAndNotificationRepository
import com.example.data.repository.ContentRepository
import com.example.data.repository.PaymentLaunchResult
import com.example.data.repository.PaymentRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser,
    private val networkMonitor: NetworkMonitor,
    private val preferences: StudyPreferences,
    private val userRepo: AuthAndUserRepository,
    val contentRepo: ContentRepository,
    private val paymentRepo: PaymentRepository,
    private val chatRepo: ChatAndNotificationRepository,
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), networkMonitor.isCurrentlyOnline())

    val prefs: StateFlow<AppPrefs> = preferences.prefsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppPrefs())

    private val _profileState = MutableStateFlow<UiState<UserProfile>>(UiState.Loading)
    val profileState: StateFlow<UiState<UserProfile>> = _profileState.asStateFlow()

    private val _appConfig = MutableStateFlow(AppConfig(id = "payment_status"))
    val appConfig: StateFlow<AppConfig> = _appConfig.asStateFlow()

    private val _resources = MutableStateFlow<List<StudyResource>>(emptyList())
    val resources: StateFlow<List<StudyResource>> = _resources.asStateFlow()

    private val _downloadedPdfs = MutableStateFlow<List<DownloadedPdfEntity>>(emptyList())
    val downloadedPdfs: StateFlow<List<DownloadedPdfEntity>> = _downloadedPdfs.asStateFlow()

    private val _privatePdfs = MutableStateFlow<List<PrivatePdf>>(emptyList())
    val privatePdfs: StateFlow<List<PrivatePdf>> = _privatePdfs.asStateFlow()

    private val _practiceQuestions = MutableStateFlow<List<PracticeQuestion>>(emptyList())
    val practiceQuestions: StateFlow<List<PracticeQuestion>> = _practiceQuestions.asStateFlow()

    private val _bookmarks = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val bookmarks: StateFlow<List<BookmarkItem>> = _bookmarks.asStateFlow()

    private val _studyNotes = MutableStateFlow<List<StudyNote>>(emptyList())
    val studyNotes: StateFlow<List<StudyNote>> = _studyNotes.asStateFlow()

    private val _practiceAttempts = MutableStateFlow<List<PracticeAttempt>>(emptyList())
    val practiceAttempts: StateFlow<List<PracticeAttempt>> = _practiceAttempts.asStateFlow()

    private val _myPaymentReports = MutableStateFlow<List<PaymentReport>>(emptyList())
    val myPaymentReports: StateFlow<List<PaymentReport>> = _myPaymentReports.asStateFlow()

    private val _studentDirectory = MutableStateFlow<List<StudentDirectoryEntry>>(emptyList())
    val studentDirectory: StateFlow<List<StudentDirectoryEntry>> = _studentDirectory.asStateFlow()

    private val _conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    val conversations: StateFlow<List<ChatConversation>> = _conversations.asStateFlow()

    private val _activeMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val activeMessages: StateFlow<List<ChatMessage>> = _activeMessages.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
    val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

    // Admin-only streams
    private val _adminAllStudents = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminAllStudents: StateFlow<List<UserProfile>> = _adminAllStudents.asStateFlow()

    private val _adminPaymentReports = MutableStateFlow<List<PaymentReport>>(emptyList())
    val adminPaymentReports: StateFlow<List<PaymentReport>> = _adminPaymentReports.asStateFlow()

    private val _adminPayments = MutableStateFlow<List<PaymentRecord>>(emptyList())
    val adminPayments: StateFlow<List<PaymentRecord>> = _adminPayments.asStateFlow()

    private val _adminSubscriptionHistory = MutableStateFlow<List<SubscriptionHistory>>(emptyList())
    val adminSubscriptionHistory: StateFlow<List<SubscriptionHistory>> = _adminSubscriptionHistory.asStateFlow()

    private val _adminAbuseReports = MutableStateFlow<List<AbuseReport>>(emptyList())
    val adminAbuseReports: StateFlow<List<AbuseReport>> = _adminAbuseReports.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _paymentAlertBanner = MutableStateFlow<String?>(null)
    val paymentAlertBanner: StateFlow<String?> = _paymentAlertBanner.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private var activeMessagesJob: Job? = null
    private var adminStreamsStarted = false
    private var knownPaymentReportIds: Set<String> = emptySet()

    init {
        startOfflineObservers()
        bootstrapProfileAndCloudStreams()
        observeConnectivityAutoSync()
    }

    private fun handleStreamError(tag: String, error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
        Log.w(tag, "Stream error", fsError ?: error)
    }

    private fun startOfflineObservers() {
        viewModelScope.launch {
            contentRepo.observeDownloadedPdfs(currentUserId).collect { _downloadedPdfs.value = it }
        }
        viewModelScope.launch {
            contentRepo.observeBookmarks(currentUserId).collect { _bookmarks.value = it }
        }
        viewModelScope.launch {
            contentRepo.observeStudyNotes(currentUserId).collect { _studyNotes.value = it }
        }
        viewModelScope.launch {
            contentRepo.observeAttempts(currentUserId).collect { _practiceAttempts.value = it }
        }
        viewModelScope.launch {
            contentRepo.observeCachedResourcesOffline().collect { cached ->
                if (_resources.value.isEmpty() && cached.isNotEmpty()) {
                    _resources.value = cached
                }
            }
        }
        viewModelScope.launch {
            contentRepo.observeCachedQuestionsOffline().collect { cached ->
                if (_practiceQuestions.value.isEmpty() && cached.isNotEmpty()) {
                    _practiceQuestions.value = cached
                }
            }
        }
    }

    private fun bootstrapProfileAndCloudStreams() {
        viewModelScope.launch {
            val result = userRepo.ensureUserProfile(firebaseUser)
            result.onSuccess { initial ->
                _profileState.value = UiState.Success(initial)
                if (initial.superAdmin) startAdminStreams()
            }.onFailure { err ->
                _profileState.value = UiState.Error(friendlyFirestoreMessage(err))
            }

            // Live observe profile for real-time subscription/streak/role updates
            userRepo.observeUserProfile(currentUserId)
                .catch { error ->
                    handleStreamError("ProfileVM", error)
                    if (_profileState.value is UiState.Loading) {
                        _profileState.value = UiState.Error(friendlyFirestoreMessage(error))
                    }
                }
                .collect { profile ->
                    if (profile != null) {
                        _profileState.value = UiState.Success(profile)
                        if (profile.superAdmin && !adminStreamsStarted) {
                            startAdminStreams()
                        }
                        if (!profile.superAdmin && profile.hasActiveAccess && profile.remainingDays in 1..3) {
                            NotificationHelper.showStudyReminder(
                                context = appContext,
                                title = "Subscription Expiring Soon",
                                body = "Your NEXT STUDY ${profile.planType} plan expires in ${profile.remainingDays} day(s).",
                                enabled = profile.notificationsEnabled,
                                quietStart = profile.quietHoursStart.toInt(),
                                quietEnd = profile.quietHoursEnd.toInt(),
                                notificationId = 2002,
                            )
                        }
                    }
                }
        }

        viewModelScope.launch {
            paymentRepo.observeAppConfig().collect { _appConfig.value = it }
        }
        viewModelScope.launch {
            contentRepo.observePublicResources()
                .catch { handleStreamError("ResourcesVM", it) }
                .collect { _resources.value = it }
        }
        viewModelScope.launch {
            contentRepo.observePrivatePdfs(currentUserId)
                .catch { handleStreamError("PrivatePdfVM", it) }
                .collect { _privatePdfs.value = it }
        }
        viewModelScope.launch {
            contentRepo.observePracticeQuestions()
                .catch { handleStreamError("QuestionsVM", it) }
                .collect { _practiceQuestions.value = it }
        }
        viewModelScope.launch {
            paymentRepo.observeMyPaymentReports(currentUserId)
                .catch { handleStreamError("MyReportsVM", it) }
                .collect { _myPaymentReports.value = it }
        }
        viewModelScope.launch {
            userRepo.observeStudentDirectory()
                .catch { handleStreamError("DirectoryVM", it) }
                .collect { _studentDirectory.value = it }
        }
        viewModelScope.launch {
            chatRepo.observeConversations(currentUserId)
                .catch { handleStreamError("ConvVM", it) }
                .collect { _conversations.value = it }
        }
        viewModelScope.launch {
            val isAdmin = firebaseUser.email.equals("lamichhanechiteej@gmail.com", ignoreCase = true) && firebaseUser.isEmailVerified
            chatRepo.observeNotifications(currentUserId, isAdmin)
                .catch { handleStreamError("NotifVM", it) }
                .collect { _notifications.value = it }
        }
    }

    private fun startAdminStreams() {
        if (adminStreamsStarted) return
        adminStreamsStarted = true
        viewModelScope.launch {
            userRepo.observeAllStudents()
                .catch { handleStreamError("AdminStudents", it) }
                .collect { _adminAllStudents.value = it }
        }
        viewModelScope.launch {
            paymentRepo.observeAllPaymentReports()
                .catch { handleStreamError("AdminReports", it) }
                .collect { reports ->
                    if (knownPaymentReportIds.isNotEmpty()) {
                        val brandNew = reports.filter { it.id !in knownPaymentReportIds && it.status == "pending" }
                        brandNew.forEach { rep ->
                            NotificationHelper.showAdminAlert(
                                appContext,
                                "New Payment Report",
                                "${rep.studentName} (${rep.provider.uppercase()}) submitted NPR ${rep.claimedAmountNpr} screenshot.",
                            )
                        }
                    }
                    knownPaymentReportIds = reports.map { it.id }.toSet()
                    _adminPaymentReports.value = reports
                }
        }
        viewModelScope.launch {
            paymentRepo.observeAllPayments()
                .catch { handleStreamError("AdminPayments", it) }
                .collect { _adminPayments.value = it }
        }
        viewModelScope.launch {
            paymentRepo.observeSubscriptionHistory(null)
                .catch { handleStreamError("AdminSubHist", it) }
                .collect { _adminSubscriptionHistory.value = it }
        }
        viewModelScope.launch {
            chatRepo.observeAbuseReports()
                .catch { handleStreamError("AdminAbuse", it) }
                .collect { _adminAbuseReports.value = it }
        }
    }

    private fun observeConnectivityAutoSync() {
        viewModelScope.launch {
            isOnline.collect { online ->
                if (online) {
                    syncNow(silent = true)
                    userRepo.setOnlineStatus(currentUserId, true)
                }
            }
        }
    }

    fun syncNow(silent: Boolean = false) {
        if (!isOnline.value) {
            if (!silent) showToast("Offline — saved changes will sync automatically when connected.")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            val res = contentRepo.syncPendingOfflineData(currentUserId)
            preferences.setLastSyncEpochMs(System.currentTimeMillis())
            _isSyncing.value = false
            if (!silent) {
                res.onSuccess { count ->
                    showToast(if (count > 0) "Synced $count pending item(s) to cloud." else "Everything is up to date.")
                }.onFailure { err ->
                    showToast(friendlyFirestoreMessage(err))
                }
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearPaymentBanner() {
        _paymentAlertBanner.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    // --- PREFERENCES ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferences.setThemeMode(mode) }

    fun setLanguage(lang: String) = viewModelScope.launch {
        preferences.setLanguage(lang)
        userRepo.updateProfilePreferences(currentUserId, language = lang)
    }

    fun updateNotificationSettings(enabled: Boolean, quietStart: Int, quietEnd: Int) = viewModelScope.launch {
        preferences.setNotificationsEnabled(enabled)
        preferences.setQuietHours(quietStart, quietEnd)
        userRepo.updateProfilePreferences(
            currentUserId,
            notificationsEnabled = enabled,
            quietHoursStart = quietStart,
            quietHoursEnd = quietEnd,
        )
        showToast("Reminder settings saved.")
    }

    fun setSelectedClass(classLevel: Int) = viewModelScope.launch {
        userRepo.updateProfilePreferences(currentUserId, selectedClass = classLevel)
            .onSuccess { showToast("Selected Class $classLevel.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun setMaleVoicePreferred(male: Boolean) = viewModelScope.launch {
        preferences.setMaleVoicePreferred(male)
    }

    fun recordStudyActivity(minutes: Int = 5) = viewModelScope.launch {
        val profile = (profileState.value as? UiState.Success)?.data ?: return@launch
        userRepo.recordMeaningfulStudyActivity(profile, minutes)
    }

    fun sendTestStudyReminder() {
        val p = prefs.value
        val title = if (p.language == "ne") "पढाइको समय भयो!" else "Keep learning!"
        val body = if (p.language == "ne") {
            "तपाईंको दैनिक अध्ययन स्ट्रीक प्रतीक्षा गरिरहेको छ। आज कम्तिमा १० मिनेट अभ्यास गर्नुहोस्।"
        } else {
            "Your daily study streak is waiting. A little revision today helps you remember more!"
        }
        NotificationHelper.showStudyReminder(
            context = appContext,
            title = title,
            body = body,
            enabled = p.notificationsEnabled,
            quietStart = p.quietHoursStart,
            quietEnd = p.quietHoursEnd,
        )
        showToast("Study reminder triggered (respecting quiet hours).")
    }

    // --- PAYMENTS ---
    fun launchOfficialPayment(provider: String, planType: String) {
        if (!isOnline.value) {
            _paymentAlertBanner.value = "Internet connection is required to initiate official online payment."
            return
        }
        when (val result = paymentRepo.launchOfficialPayment(provider, planType, _appConfig.value, currentUserId)) {
            is PaymentLaunchResult.Launched -> _paymentAlertBanner.value = result.method
            is PaymentLaunchResult.NotConfigured -> _paymentAlertBanner.value = result.message
            is PaymentLaunchResult.Failed -> _paymentAlertBanner.value = result.message
        }
    }

    fun submitPaymentReport(
        planType: String,
        provider: String,
        transactionRef: String,
        message: String,
        screenshotUri: Uri?,
    ) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (!isOnline.value) {
            showToast("Internet connection is required to submit a payment screenshot report.")
            return
        }
        viewModelScope.launch {
            var base64 = ""
            if (screenshotUri != null) {
                paymentRepo.compressScreenshotToBase64(screenshotUri)
                    .onSuccess { base64 = it }
                    .onFailure {
                        showToast("Could not process screenshot image.")
                        return@launch
                    }
            }
            paymentRepo.submitPaymentScreenshotReport(
                profile = profile,
                planType = planType,
                provider = provider,
                transactionRef = transactionRef,
                message = message,
                screenshotBase64 = base64,
            ).onSuccess {
                showToast("Payment report sent for Administrator: Chiteej review.")
            }.onFailure {
                showToast(friendlyFirestoreMessage(it))
            }
        }
    }

    fun handlePaymentCallbackUri(uri: Uri) {
        val status = uri.getQueryParameter("status") ?: "returned"
        _paymentAlertBanner.value = "Returned from payment provider ($status). Subscription activates only after verified server confirmation."
    }

    // --- CONTENT / OFFLINE ---
    fun downloadForOffline(resource: StudyResource) = viewModelScope.launch {
        contentRepo.downloadResourceForOffline(currentUserId, resource)
            .onSuccess { showToast("Saved '${resource.title}' for offline reading.") }
            .onFailure { showToast(it.localizedMessage ?: "Failed to save for offline use.") }
    }

    fun removeOfflineDownload(resourceId: String) = viewModelScope.launch {
        contentRepo.removeOfflineDownload(currentUserId, resourceId)
        showToast("Removed from offline storage.")
    }

    fun importPrivatePdf(uri: Uri, subject: String) = viewModelScope.launch {
        if (!_appConfig.value.studentPdfUploadsEnabled) {
            showToast("Private student PDF uploads are currently disabled by Administrator.")
            return@launch
        }
        contentRepo.importPrivatePdf(currentUserId, uri, subject)
            .onSuccess {
                recordStudyActivity(2)
                showToast("Private PDF '${it.title}' saved (visible only to you).")
            }
            .onFailure { showToast(it.localizedMessage ?: "Failed to import PDF.") }
    }

    fun saveNote(noteId: String?, title: String, content: String, subject: String, classLevel: Int, resourceId: String = "") =
        viewModelScope.launch {
            contentRepo.saveStudyNote(
                userId = currentUserId,
                noteId = noteId,
                title = title,
                content = content,
                subject = subject,
                classLevel = classLevel,
                resourceId = resourceId,
                online = isOnline.value,
            ).onSuccess {
                recordStudyActivity(5)
                showToast(if (isOnline.value) "Note saved & synced." else "Note saved offline (will sync later).")
            }.onFailure {
                showToast("Note saved locally.")
            }
        }

    fun deleteNote(noteId: String) = viewModelScope.launch {
        contentRepo.deleteStudyNote(currentUserId, noteId, isOnline.value)
        showToast("Note deleted.")
    }

    fun toggleBookmark(resourceId: String, title: String, pageNumber: Int) = viewModelScope.launch {
        val existing = _bookmarks.value.firstOrNull { it.resourceId == resourceId && it.pageNumber.toInt() == pageNumber }
        if (existing != null) {
            contentRepo.deleteBookmark(currentUserId, existing.id, isOnline.value)
            showToast("Bookmark removed.")
        } else {
            contentRepo.addBookmark(currentUserId, resourceId, title, pageNumber, isOnline.value)
            showToast("Page $pageNumber bookmarked.")
        }
    }

    fun recordPracticeAttempt(classLevel: Int, subject: String, chapter: String, score: Int, total: Int) =
        viewModelScope.launch {
            contentRepo.recordPracticeAttempt(currentUserId, classLevel, subject, chapter, score, total, isOnline.value)
            recordStudyActivity(8)
        }

    // --- STUDENT CHAT ---
    fun openConversationWith(peerUid: String) {
        val convId = chatRepo.conversationIdFor(currentUserId, peerUid)
        activeMessagesJob?.cancel()
        activeMessagesJob = viewModelScope.launch {
            chatRepo.markConversationRead(convId, currentUserId)
            chatRepo.observeMessages(convId, currentUserId)
                .catch { handleStreamError("MessagesVM", it) }
                .collect { _activeMessages.value = it }
        }
    }

    fun sendChatMessage(peerUid: String, peerName: String, text: String) {
        val profile = (profileState.value as? UiState.Success)?.data ?: return
        if (!isOnline.value) {
            showToast("Internet connection is required for real-time student chat.")
            return
        }
        viewModelScope.launch {
            chatRepo.sendMessage(currentUserId, profile.displayName, peerUid, peerName, text)
                .onFailure { showToast(friendlyFirestoreMessage(it)) }
        }
    }

    fun toggleBlockUser(targetUserId: String) = viewModelScope.launch {
        val profile = (profileState.value as? UiState.Success)?.data ?: return@launch
        userRepo.toggleBlockUser(profile, targetUserId)
            .onSuccess {
                val blocked = targetUserId !in profile.blockedUserIds
                showToast(if (blocked) "User blocked." else "User unblocked.")
            }
    }

    fun submitAbuseReport(reportedUserId: String, reason: String) = viewModelScope.launch {
        val convId = chatRepo.conversationIdFor(currentUserId, reportedUserId)
        chatRepo.submitAbuseReport(reportedUserId, convId, reason)
            .onSuccess { showToast("Moderation report submitted to Administrator.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    // --- ADMIN ACTIONS ---
    fun adminReviewReport(
        report: PaymentReport,
        approve: Boolean,
        adminReply: String,
        internalNote: String,
        activateSubscription: Boolean,
    ) = viewModelScope.launch {
        paymentRepo.reviewPaymentReport(report, approve, adminReply, internalNote, activateSubscription)
            .onSuccess { showToast(if (approve) "Report approved." else "Report rejected.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminGrantOrExtend(student: UserProfile, planType: String, daysToAdd: Int, grantFree: Boolean, note: String) =
        viewModelScope.launch {
            paymentRepo.grantOrExtendSubscription(student, planType, daysToAdd, grantFree, note)
                .onSuccess { showToast("Updated subscription for ${student.displayName}.") }
                .onFailure { showToast(friendlyFirestoreMessage(it)) }
        }

    fun adminCancelSubscription(student: UserProfile, note: String) = viewModelScope.launch {
        paymentRepo.cancelSubscription(student, note)
            .onSuccess { showToast("Cancelled subscription for ${student.displayName}.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminPublishResource(
        resourceId: String?,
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
    ) = viewModelScope.launch {
        contentRepo.publishResource(
            resourceId = resourceId,
            title = title,
            description = description,
            classLevel = classLevel,
            subject = subject,
            chapter = chapter,
            lessonNumber = lessonNumber,
            contentType = contentType,
            fileUrl = fileUrl,
            bodyText = bodyText,
            fileSizeBytes = fileSizeBytes,
        ).onSuccess { showToast("Educational resource published.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminDeleteResource(resourceId: String) = viewModelScope.launch {
        contentRepo.deleteResource(resourceId)
            .onSuccess { showToast("Resource deleted.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminAddPracticeQuestion(
        classLevel: Int,
        subject: String,
        chapter: String,
        questionType: String,
        difficulty: String,
        prompt: String,
        options: List<String>,
        correctAnswer: String,
        explanation: String,
    ) = viewModelScope.launch {
        contentRepo.addPracticeQuestion(classLevel, subject, chapter, questionType, difficulty, prompt, options, correctAnswer, explanation)
            .onSuccess { showToast("Practice question added.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminSendAnnouncement(title: String, body: String, targetUserId: String?) = viewModelScope.launch {
        chatRepo.sendAnnouncement(title, body, targetUserId)
            .onSuccess { showToast("Announcement sent.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminDeleteNotification(id: String) = viewModelScope.launch {
        chatRepo.deleteNotification(id)
            .onSuccess { showToast("Notification deleted.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun adminSaveGatewayConfig(
        esewaConfigured: Boolean,
        khaltiConfigured: Boolean,
        backendUrl: String,
        studentPdfUploadsEnabled: Boolean,
        paymentQrData: String = _appConfig.value.paymentQrData,
        newQrUri: Uri? = null,
    ) = viewModelScope.launch {
        var qrBase64 = paymentQrData
        if (newQrUri != null) {
            paymentRepo.compressScreenshotToBase64(newQrUri)
                .onSuccess { qrBase64 = it }
                .onFailure {
                    showToast("Could not process QR image. Please pick another image.")
                    return@launch
                }
        }
        paymentRepo.updateAppConfig(esewaConfigured, khaltiConfigured, backendUrl, studentPdfUploadsEnabled, qrBase64)
            .onSuccess { showToast("App controls & payment QR updated.") }
            .onFailure { showToast(friendlyFirestoreMessage(it)) }
    }

    fun incrementAiUsage() = viewModelScope.launch {
        userRepo.incrementAiQuestionCount(currentUserId)
    }

    override fun onCleared() {
        super.onCleared()
        activeMessagesJob?.cancel()
    }
}
