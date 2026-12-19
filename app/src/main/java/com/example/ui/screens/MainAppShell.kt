package com.example.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.StudyResource
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.AiAssistantViewModel
import com.example.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class NavDest(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

private data class ReaderPayload(
    val resourceId: String,
    val title: String,
    val bodyText: String,
    val localPdfPath: String?,
    val sourceResource: StudyResource?,
)

@Composable
fun MainAppShell(
    userId: String,
    profile: UserProfile,
    viewModel: MainViewModel,
    aiViewModel: AiAssistantViewModel,
    onSignOut: () -> Unit,
) {
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfig.collectAsStateWithLifecycle()
    val resources by viewModel.resources.collectAsStateWithLifecycle()
    val downloadedPdfs by viewModel.downloadedPdfs.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val personalNotes by viewModel.studyNotes.collectAsStateWithLifecycle()
    val practiceQuestions by viewModel.practiceQuestions.collectAsStateWithLifecycle()
    val practiceAttempts by viewModel.practiceAttempts.collectAsStateWithLifecycle()
    val myReports by viewModel.myPaymentReports.collectAsStateWithLifecycle()
    val directory by viewModel.studentDirectory.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val adminStudents by viewModel.adminAllStudents.collectAsStateWithLifecycle()
    val adminReports by viewModel.adminPaymentReports.collectAsStateWithLifecycle()
    val adminPayments by viewModel.adminPayments.collectAsStateWithLifecycle()
    val adminHistory by viewModel.adminSubscriptionHistory.collectAsStateWithLifecycle()
    val adminAbuse by viewModel.adminAbuseReports.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val paymentBanner by viewModel.paymentAlertBanner.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toastMessage!!)
            viewModel.clearToast()
        }
    }

    val destinations = remember(profile.superAdmin) {
        buildList {
            add(NavDest("home", "Home", Icons.Rounded.Home))
            add(NavDest("library", "Library", Icons.AutoMirrored.Rounded.MenuBook))
            add(NavDest("chat", "Chat", Icons.AutoMirrored.Rounded.Chat))
            if (profile.superAdmin) {
                add(NavDest("admin", "Admin", Icons.Rounded.AdminPanelSettings))
            }
            add(NavDest("profile", "Profile", Icons.Rounded.Person))
        }
    }

    var currentTabId by remember { mutableStateOf("home") }
    var libraryTabIndex by remember { mutableIntStateOf(0) }
    var activeReader by remember { mutableStateOf<ReaderPayload?>(null) }
    var showNotifications by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var showAiLimitsScreen by remember { mutableStateOf(false) }

    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val aiUsedToday = profile.aiUsedToday(todayStr)
    val aiDailyLimit = profile.dailyAiLimit
    val aiRemainingToday = profile.aiRemainingToday(todayStr)

    val openResource: (StudyResource) -> Unit = { res ->
        val localMatch = downloadedPdfs.firstOrNull { it.resourceId == res.id }
        activeReader = ReaderPayload(
            resourceId = res.id,
            title = res.title,
            bodyText = res.bodyText.ifBlank { res.description },
            localPdfPath = localMatch?.localFilePath,
            sourceResource = res,
        )
        viewModel.recordStudyActivity(5)
    }

    // Increase AI Limits screen overlay (optional upgrade — NEVER shown to super admin, NEVER blocks free studying!)
    if (showAiLimitsScreen && !profile.superAdmin) {
        SubscriptionScreen(
            profile = profile,
            isOnline = isOnline,
            appConfig = appConfig,
            myReports = myReports,
            paymentAlertBanner = paymentBanner,
            onDismissBanner = viewModel::clearPaymentBanner,
            onSubmitScreenshotReport = viewModel::submitPaymentReport,
            onBack = { showAiLimitsScreen = false },
        )
        return
    }

    // Full-screen PDF reader overlay
    activeReader?.let { payload ->
        val isBookmarked = bookmarks.any { it.resourceId == payload.resourceId }
        PdfReaderScreen(
            userId = userId,
            resourceId = payload.resourceId,
            title = payload.title,
            bodyText = payload.bodyText,
            localPdfPath = payload.localPdfPath,
            isOnline = isOnline,
            isBookmarked = isBookmarked,
            contentRepo = viewModel.contentRepo,
            onToggleBookmark = { page -> viewModel.toggleBookmark(payload.resourceId, payload.title, page) },
            onDownloadOffline = {
                payload.sourceResource?.let { viewModel.downloadForOffline(it) }
                    ?: viewModel.showToast("Already stored locally for offline reading.")
            },
            onAskAi = { contextText ->
                aiViewModel.attachPdfContext(payload.title, contextText)
                showAiSheet = true
            },
            onShowMessage = viewModel::showToast,
            onStudyActivity = { viewModel.recordStudyActivity(5) },
            onBack = { activeReader = null },
        )
        if (showAiSheet) {
            AiAssistantSheet(
                aiViewModel = aiViewModel,
                isOnline = isOnline,
                language = prefs.language,
                maleVoicePreferred = prefs.maleVoicePreferred,
                hasResourceAccess = true,
                publicResources = resources,
                onLanguageChange = viewModel::setLanguage,
                onMaleVoiceChange = viewModel::setMaleVoicePreferred,
                onOpenResource = {
                    showAiSheet = false
                    openResource(it)
                },
                onStudyActivity = {
                    viewModel.recordStudyActivity(3)
                    viewModel.incrementAiUsage()
                },
                onDismiss = { showAiSheet = false },
                isSuperAdmin = profile.superAdmin,
                aiUsedToday = aiUsedToday,
                aiDailyLimit = aiDailyLimit,
                aiRemainingToday = aiRemainingToday,
                onOpenAiLimits = { showAiLimitsScreen = true },
            )
        }
        return
    }

    if (showNotifications) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            NotificationsScreen(
                notifications = notifications,
                superAdmin = profile.superAdmin,
                onDeleteNotification = viewModel::adminDeleteNotification,
                onBack = { showNotifications = false },
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { mod ->
            Crossfade(targetState = currentTabId, modifier = mod, label = "tab_crossfade") { tab ->
                when (tab) {
                    "home" -> HomeDashboardScreen(
                        profile = profile,
                        isOnline = isOnline,
                        resources = resources,
                        downloadedPdfs = downloadedPdfs,
                        bookmarks = bookmarks,
                        notifications = notifications,
                        onSelectClass = viewModel::setSelectedClass,
                        onOpenLibraryTab = { idx ->
                            libraryTabIndex = idx
                            currentTabId = "library"
                        },
                        onOpenResource = openResource,
                        onOpenChat = { currentTabId = "chat" },
                        onOpenNotifications = { showNotifications = true },
                        onOpenAdmin = { if (profile.superAdmin) currentTabId = "admin" },
                        onOpenAiLimits = { if (!profile.superAdmin) showAiLimitsScreen = true },
                    )
                    "library" -> LibraryScreen(
                        selectedTab = libraryTabIndex,
                        onSelectTab = { libraryTabIndex = it },
                        defaultClass = profile.selectedClass.toInt(),
                        isOnline = isOnline,
                        studentUploadsEnabled = appConfig.studentPdfUploadsEnabled,
                        resources = resources,
                        downloadedPdfs = downloadedPdfs,
                        personalNotes = personalNotes,
                        practiceQuestions = practiceQuestions,
                        practiceAttempts = practiceAttempts,
                        onOpenResource = openResource,
                        onOpenDownloadedPdf = { entity ->
                            activeReader = ReaderPayload(
                                resourceId = entity.resourceId,
                                title = entity.title,
                                bodyText = "Offline PDF • Class ${entity.classLevel} • ${entity.subject}",
                                localPdfPath = entity.localFilePath,
                                sourceResource = resources.firstOrNull { it.id == entity.resourceId },
                            )
                        },
                        onDownloadResource = viewModel::downloadForOffline,
                        onRemoveDownload = viewModel::removeOfflineDownload,
                        onImportPrivatePdf = viewModel::importPrivatePdf,
                        onSaveNote = { id, title, content, subject, cls ->
                            viewModel.saveNote(id, title, content, subject, cls)
                        },
                        onDeleteNote = viewModel::deleteNote,
                        onCompleteQuiz = viewModel::recordPracticeAttempt,
                    )
                    "chat" -> StudentChatScreen(
                        myProfile = profile,
                        isOnline = isOnline,
                        directory = directory,
                        conversations = conversations,
                        activeMessages = activeMessages,
                        onOpenConversation = viewModel::openConversationWith,
                        onSendMessage = viewModel::sendChatMessage,
                        onToggleBlock = viewModel::toggleBlockUser,
                        onReportAbuse = viewModel::submitAbuseReport,
                    )
                    "admin" -> AdminDashboardScreen(
                        adminProfile = profile,
                        isOnline = isOnline,
                        appConfig = appConfig,
                        students = adminStudents,
                        paymentReports = adminReports,
                        verifiedPayments = adminPayments,
                        subscriptionHistory = adminHistory,
                        resources = resources,
                        notifications = notifications,
                        abuseReports = adminAbuse,
                        onReviewReport = viewModel::adminReviewReport,
                        onGrantOrExtend = viewModel::adminGrantOrExtend,
                        onCancelSubscription = viewModel::adminCancelSubscription,
                        onPublishResource = viewModel::adminPublishResource,
                        onDeleteResource = viewModel::adminDeleteResource,
                        onAddPracticeQuestion = viewModel::adminAddPracticeQuestion,
                        onSendAnnouncement = viewModel::adminSendAnnouncement,
                        onDeleteNotification = viewModel::adminDeleteNotification,
                        onSaveGatewayConfig = { esewa, khalti, backendUrl, studentUploads, qrUri, clearQr ->
                            viewModel.adminSaveGatewayConfig(
                                esewaConfigured = esewa,
                                khaltiConfigured = khalti,
                                backendUrl = backendUrl,
                                studentPdfUploadsEnabled = studentUploads,
                                paymentQrData = if (clearQr) "" else appConfig.paymentQrData,
                                newQrUri = qrUri,
                            )
                        },
                    )
                    else -> ProfileAndSettingsScreen(
                        profile = profile,
                        isOnline = isOnline,
                        isSyncing = isSyncing,
                        prefs = prefs,
                        downloadedPdfs = downloadedPdfs,
                        onSyncNow = { viewModel.syncNow(silent = false) },
                        onSelectClass = viewModel::setSelectedClass,
                        onSetThemeMode = viewModel::setThemeMode,
                        onSetLanguage = viewModel::setLanguage,
                        onUpdateNotificationSettings = viewModel::updateNotificationSettings,
                        onSendTestReminder = viewModel::sendTestStudyReminder,
                        onOpenDownloadedPdf = { entity ->
                            activeReader = ReaderPayload(
                                resourceId = entity.resourceId,
                                title = entity.title,
                                bodyText = "Offline PDF • Class ${entity.classLevel} • ${entity.subject}",
                                localPdfPath = entity.localFilePath,
                                sourceResource = resources.firstOrNull { it.id == entity.resourceId },
                            )
                        },
                        onRemoveDownload = viewModel::removeOfflineDownload,
                        onSignOut = onSignOut,
                        onOpenAiLimits = { if (!profile.superAdmin) showAiLimitsScreen = true },
                    )
                }
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { showAiSheet = true },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.testTag("open_ai_tutor_fab"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Open NEXT STUDY AI Tutor")
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            NavigationBarItem(
                                selected = currentTabId == dest.id,
                                onClick = { currentTabId = dest.id },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.id}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (useRail) {
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        destinations.forEach { dest ->
                            NavigationRailItem(
                                selected = currentTabId == dest.id,
                                onClick = { currentTabId = dest.id },
                                icon = { Icon(dest.icon, contentDescription = dest.label) },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.id}"),
                            )
                        }
                    }
                    mainContent(Modifier.weight(1f).fillMaxSize())
                }
            } else {
                mainContent(Modifier.fillMaxSize().padding(innerPadding))
            }
        }
    }

    if (showAiSheet) {
        AiAssistantSheet(
            aiViewModel = aiViewModel,
            isOnline = isOnline,
            language = prefs.language,
            maleVoicePreferred = prefs.maleVoicePreferred,
            hasResourceAccess = true,
            publicResources = resources,
            onLanguageChange = viewModel::setLanguage,
            onMaleVoiceChange = viewModel::setMaleVoicePreferred,
            onOpenResource = {
                showAiSheet = false
                openResource(it)
            },
            onStudyActivity = {
                viewModel.recordStudyActivity(3)
                viewModel.incrementAiUsage()
            },
            onDismiss = { showAiSheet = false },
            isSuperAdmin = profile.superAdmin,
            aiUsedToday = aiUsedToday,
            aiDailyLimit = aiDailyLimit,
            aiRemainingToday = aiRemainingToday,
            onOpenAiLimits = { showAiLimitsScreen = true },
        )
    }
}
