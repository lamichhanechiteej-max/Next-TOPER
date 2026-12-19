package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CurriculumCatalog
import com.example.data.model.AbuseReport
import com.example.data.model.AppConfig
import com.example.data.model.NotificationItem
import com.example.data.model.PaymentRecord
import com.example.data.model.PaymentReport
import com.example.data.model.StudyResource
import com.example.data.model.SubscriptionHistory
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OnlineStatusPill
import com.example.ui.components.StatTile
import com.example.ui.components.StatusBadge
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.Navy900
import com.example.ui.theme.Teal500
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AdminDashboardScreen(
    adminProfile: UserProfile,
    isOnline: Boolean,
    appConfig: AppConfig,
    students: List<UserProfile>,
    paymentReports: List<PaymentReport>,
    verifiedPayments: List<PaymentRecord>,
    subscriptionHistory: List<SubscriptionHistory>,
    resources: List<StudyResource>,
    notifications: List<NotificationItem>,
    abuseReports: List<AbuseReport>,
    onReviewReport: (report: PaymentReport, approve: Boolean, reply: String, note: String, activate: Boolean) -> Unit,
    onGrantOrExtend: (student: UserProfile, planType: String, daysToAdd: Int, grantFree: Boolean, note: String) -> Unit,
    onCancelSubscription: (student: UserProfile, note: String) -> Unit,
    onPublishResource: (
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
    ) -> Unit,
    onDeleteResource: (String) -> Unit,
    onAddPracticeQuestion: (
        classLevel: Int,
        subject: String,
        chapter: String,
        questionType: String,
        difficulty: String,
        prompt: String,
        options: List<String>,
        correctAnswer: String,
        explanation: String,
    ) -> Unit,
    onSendAnnouncement: (title: String, body: String, targetUserId: String?) -> Unit,
    onDeleteNotification: (String) -> Unit,
    onSaveGatewayConfig: (esewa: Boolean, khalti: Boolean, backendUrl: String, studentUploads: Boolean, qrUri: Uri?, clearQr: Boolean) -> Unit,
) {
    // Hard UI guard in addition to Firestore security rules
    if (!adminProfile.superAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            EmptyStateCard(
                title = "Restricted Area",
                message = "Only Administrator: Chiteej can access the admin dashboard.",
                showIllustration = false,
            )
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Overview", "Payment", "Students", "Content", "Notify")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Admin Header Banner
        Surface(
            color = Navy900,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Rounded.AdminPanelSettings,
                        contentDescription = "Super Admin",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                    Column {
                        Text(
                            text = "Administrator: Chiteej",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "NEXT STUDY Super Admin • Permanent Free Access",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                OnlineStatusPill(isOnline = isOnline)
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            tabs.forEachIndexed { index, label ->
                val badge = if (index == 1) {
                    val pending = paymentReports.count { it.status == "pending" }
                    if (pending > 0) " ($pending)" else ""
                } else ""
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = "$label$badge",
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    modifier = Modifier.testTag("admin_tab_${label.lowercase()}"),
                )
            }
        }

        when (selectedTab) {
            0 -> AdminOverviewTab(
                students = students,
                paymentReports = paymentReports,
                verifiedPayments = verifiedPayments,
                resources = resources,
                appConfig = appConfig,
                onSaveGatewayConfig = onSaveGatewayConfig,
            )
            1 -> AdminPaymentTab(
                paymentReports = paymentReports,
                verifiedPayments = verifiedPayments,
                onReviewReport = onReviewReport,
            )
            2 -> AdminStudentsTab(
                students = students,
                history = subscriptionHistory,
                onGrantOrExtend = onGrantOrExtend,
                onCancelSubscription = onCancelSubscription,
            )
            3 -> AdminContentTab(
                resources = resources,
                onPublishResource = onPublishResource,
                onDeleteResource = onDeleteResource,
                onAddPracticeQuestion = onAddPracticeQuestion,
            )
            4 -> AdminNotifyTab(
                students = students,
                notifications = notifications,
                abuseReports = abuseReports,
                onSendAnnouncement = onSendAnnouncement,
                onDeleteNotification = onDeleteNotification,
            )
        }
    }
}

@Composable
private fun AdminOverviewTab(
    students: List<UserProfile>,
    paymentReports: List<PaymentReport>,
    verifiedPayments: List<PaymentRecord>,
    resources: List<StudyResource>,
    appConfig: AppConfig,
    onSaveGatewayConfig: (esewa: Boolean, khalti: Boolean, backendUrl: String, studentUploads: Boolean, qrUri: Uri?, clearQr: Boolean) -> Unit,
) {
    val activeSubs = remember(students) { students.count { !it.superAdmin && it.hasActiveAccess } }
    val pendingReports = remember(paymentReports) { paymentReports.count { it.status == "pending" } }
    val totalAiQueries = remember(students) { students.sumOf { it.aiQuestionsCount } }

    var esewaEnabled by remember(appConfig.esewaConfigured) { mutableStateOf(appConfig.esewaConfigured) }
    var khaltiEnabled by remember(appConfig.khaltiConfigured) { mutableStateOf(appConfig.khaltiConfigured) }
    var backendUrl by remember(appConfig.backendVerificationUrl) { mutableStateOf(appConfig.backendVerificationUrl) }
    var studentUploads by remember(appConfig.studentPdfUploadsEnabled) { mutableStateOf(appConfig.studentPdfUploadsEnabled) }
    var pendingQrUri by remember { mutableStateOf<Uri?>(null) }
    var clearQr by remember { mutableStateOf(false) }

    val qrPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingQrUri = uri
            clearQr = false
        }
    }

    val existingQrBitmap = remember(appConfig.paymentQrData) {
        if (appConfig.paymentQrData.isBlank()) null
        else try {
            val bytes = Base64.decode(appConfig.paymentQrData, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("Students", students.size.toString(), Icons.Rounded.Group, InfoBlue, Modifier.weight(1f))
                StatTile("Active Subs", activeSubs.toString(), Icons.Rounded.Verified, EmeraldSuccess, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("Pending Reports", pendingReports.toString(), Icons.Rounded.Payments, Amber600, Modifier.weight(1f))
                StatTile("Verified Txns", verifiedPayments.size.toString(), Icons.Rounded.CheckCircle, Teal500, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatTile("Resources", resources.size.toString(), Icons.Rounded.Description, Navy900, Modifier.weight(1f))
                StatTile("AI Queries", totalAiQueries.toString(), Icons.Rounded.AutoAwesome, Amber600, Modifier.weight(1f))
            }
        }

        // Gateway Configuration (non-secret status flags only)
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Payment & App Controls (Non-Secret)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Recipient: Krishna Kumari Dahal • 9705649863. Store merchant keys and verification secrets strictly on your HTTPS server, never inside the app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("eSewa Gateway Ready", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = esewaEnabled, onCheckedChange = { esewaEnabled = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Khalti Gateway Ready", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = khaltiEnabled, onCheckedChange = { khaltiEnabled = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Allow Private Student PDFs", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = studentUploads, onCheckedChange = { studentUploads = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Payment QR Code (Increase AI Limits)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Upload your eSewa/Khalti/Fonepay QR image so students can scan & pay NPR 20 (1 Week) or NPR 50 (1 Month). Recipient: Krishna Kumari Dahal • 9705649863.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pendingQrUri != null) {
                        Text(
                            text = "New QR image selected — tap Save Controls below to publish it to all students.",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldSuccess,
                        )
                    } else if (existingQrBitmap != null && !clearQr) {
                        Image(
                            bitmap = existingQrBitmap.asImageBitmap(),
                            contentDescription = "Uploaded Payment QR",
                            modifier = Modifier
                                .size(150.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                qrPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f).testTag("admin_upload_qr_button"),
                        ) {
                            Text(if (existingQrBitmap == null) "Upload QR Image" else "Change QR Image")
                        }
                        if (existingQrBitmap != null || pendingQrUri != null) {
                            TextButton(
                                onClick = {
                                    pendingQrUri = null
                                    clearQr = true
                                },
                            ) { Text("Remove QR", color = CrimsonError) }
                        }
                    }
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("HTTPS Backend Verification URL (optional)") },
                        placeholder = { Text("https://api.yourdomain.com/verify") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_backend_url_input"),
                    )
                    Button(
                        onClick = {
                            onSaveGatewayConfig(esewaEnabled, khaltiEnabled, backendUrl.trim(), studentUploads, pendingQrUri, clearQr)
                            pendingQrUri = null
                            clearQr = false
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_save_config_button"),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Controls & QR")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminPaymentTab(
    paymentReports: List<PaymentReport>,
    verifiedPayments: List<PaymentRecord>,
    onReviewReport: (report: PaymentReport, approve: Boolean, reply: String, note: String, activate: Boolean) -> Unit,
) {
    var filter by remember { mutableStateOf("All") }
    var reviewingReport by remember { mutableStateOf<PaymentReport?>(null) }
    val filters = listOf("All", "Pending", "Verified", "Rejected", "No Activation")
    val dateFmt = remember { SimpleDateFormat("MMM dd, hh:mm a", Locale.US) }

    val filteredReports = remember(paymentReports, filter) {
        when (filter) {
            "Pending" -> paymentReports.filter { it.status == "pending" }
            "Verified" -> paymentReports.filter { it.status == "approved" }
            "Rejected" -> paymentReports.filter { it.status == "rejected" }
            "No Activation" -> paymentReports.filter { !it.subscriptionActivated }
            else -> paymentReports
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filters) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f) },
                    )
                }
            }
        }

        if (filteredReports.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Payment Reports",
                    message = "No student payment screenshot reports match the '$filter' filter.",
                    showIllustration = false,
                )
            }
        } else {
            items(filteredReports, key = { it.id }) { report ->
                val (bg, fg) = when (report.status) {
                    "approved" -> EmeraldContainer to EmeraldSuccess
                    "rejected" -> CrimsonContainer to CrimsonError
                    else -> Amber100 to Amber600
                }
                val screenshotBitmap = remember(report.screenshotData) {
                    if (report.screenshotData.isBlank()) null
                    else try {
                        val bytes = Base64.decode(report.screenshotData, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } catch (_: Exception) {
                        null
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth().testTag("admin_report_${report.id}"),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = report.studentName.ifBlank { "Student" },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = report.studentEmail,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusBadge(report.status.uppercase(), bg, fg)
                        }
                        Text(
                            text = "${report.provider.uppercase()} • ${report.planType.uppercase()} • NPR ${report.claimedAmountNpr} • Ref: ${report.transactionRef.ifBlank { "N/A" }}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (report.message.isNotBlank()) {
                            Text(
                                text = "Student note: ${report.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (screenshotBitmap != null) {
                            Image(
                                bitmap = screenshotBitmap.asImageBitmap(),
                                contentDescription = "Payment screenshot from ${report.studentName}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Fit,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { reviewingReport = report },
                                modifier = Modifier.weight(1f).testTag("admin_review_btn_${report.id}"),
                            ) {
                                Text("Review / Reply")
                            }
                            if (report.status == "pending") {
                                OutlinedButton(
                                    onClick = {
                                        onReviewReport(report, true, "Approved by Administrator: Chiteej.", "Quick approve", true)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Approve & Activate")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Verified Payment Ledger
        item {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Verified Payment Ledger (${verifiedPayments.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (verifiedPayments.isEmpty()) {
            item {
                Text(
                    text = "No verified server or admin-approved transactions yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(verifiedPayments, key = { it.id }) { pay ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${pay.studentName} • ${pay.provider.uppercase()}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Tx: ${pay.transactionId} • ${pay.createdAt?.toDate()?.let { dateFmt.format(it) } ?: ""}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge("NPR ${pay.amountNpr}", EmeraldContainer, EmeraldSuccess)
                    }
                }
            }
        }
    }

    reviewingReport?.let { report ->
        var replyText by remember(report.id) { mutableStateOf(report.adminReply) }
        var noteText by remember(report.id) { mutableStateOf(report.internalNote) }
        AlertDialog(
            onDismissRequest = { reviewingReport = null },
            title = { Text("Review ${report.studentName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${report.provider.uppercase()} • NPR ${report.claimedAmountNpr} (${report.planType})")
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        label = { Text("Private Reply to Student") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Internal Admin Note") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            onReviewReport(report, false, replyText, noteText, false)
                            reviewingReport = null
                        },
                    ) {
                        Text("Reject", color = CrimsonError)
                    }
                    Button(
                        onClick = {
                            onReviewReport(report, true, replyText, noteText, true)
                            reviewingReport = null
                        },
                    ) {
                        Text("Approve & Activate")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewingReport = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun AdminStudentsTab(
    students: List<UserProfile>,
    history: List<SubscriptionHistory>,
    onGrantOrExtend: (student: UserProfile, planType: String, daysToAdd: Int, grantFree: Boolean, note: String) -> Unit,
    onCancelSubscription: (student: UserProfile, note: String) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var managingStudent by remember { mutableStateOf<UserProfile?>(null) }
    val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy", Locale.US) }

    val filtered = remember(students, search) {
        students.filter {
            search.isBlank() ||
                it.displayName.contains(search, ignoreCase = true) ||
                it.email.contains(search, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search student by name or Gmail...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_student_search"),
            )
        }
        items(filtered, key = { it.id }) { student ->
            val badgeText = when {
                student.superAdmin -> "SUPER ADMIN"
                student.freeAccess -> "FREE ACCESS"
                student.hasActiveAccess -> "ACTIVE • ${student.remainingDays}d"
                else -> student.subscriptionStatus.uppercase()
            }
            val (bg, fg) = when {
                student.superAdmin -> InfoContainer to InfoBlue
                student.hasActiveAccess -> EmeraldContainer to EmeraldSuccess
                else -> CrimsonContainer to CrimsonError
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(student.displayName.ifBlank { "Student" }, style = MaterialTheme.typography.titleMedium)
                            Text(student.email, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(badgeText, bg, fg)
                    }
                    Text(
                        text = "Class ${student.selectedClass} • Plan: ${student.planType} • Streak: ${student.currentStreak}d • AI: ${student.aiQuestionsCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!student.superAdmin) {
                        OutlinedButton(
                            onClick = { managingStudent = student },
                            modifier = Modifier.testTag("admin_manage_student_${student.id}"),
                        ) {
                            Text("Manage Access")
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text("Recent Subscription History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(history.take(20), key = { it.id }) { h ->
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("${h.action.uppercase()} (${h.planType}) • ${if (h.daysDelta >= 0) "+" else ""}${h.daysDelta} days", style = MaterialTheme.typography.labelLarge)
                        Text("${h.note.ifBlank { "Admin action" }} • ${h.createdAt?.toDate()?.let { dateFmt.format(it) } ?: ""}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    managingStudent?.let { st ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { managingStudent = null },
            title = { Text("Manage ${st.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(st.email, style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Reason / Note") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            onGrantOrExtend(st, "weekly", 7, false, note.ifBlank { "Extended +7 days (1 Week AI Limit Plan)" })
                            managingStudent = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Extend +7 Days (1 Week • 50 AI/day)") }
                    Button(
                        onClick = {
                            onGrantOrExtend(st, "monthly", 30, false, note.ifBlank { "Extended +30 days (1 Month AI Limit Plan)" })
                            managingStudent = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Extend +30 Days (1 Month • 50 AI/day)") }
                    OutlinedButton(
                        onClick = {
                            onGrantOrExtend(st, "admin_free", 3650, true, note.ifBlank { "Granted free access by Chiteej" })
                            managingStudent = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Grant Free Access") }
                    OutlinedButton(
                        onClick = {
                            onCancelSubscription(st, note.ifBlank { "Cancelled by admin" })
                            managingStudent = null
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Cancel Subscription") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { managingStudent = null }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun AdminContentTab(
    resources: List<StudyResource>,
    onPublishResource: (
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
    ) -> Unit,
    onDeleteResource: (String) -> Unit,
    onAddPracticeQuestion: (
        classLevel: Int,
        subject: String,
        chapter: String,
        questionType: String,
        difficulty: String,
        prompt: String,
        options: List<String>,
        correctAnswer: String,
        explanation: String,
    ) -> Unit,
) {
    var showResourceDialog by remember { mutableStateOf(false) }
    var showQuestionDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { showResourceDialog = true },
                    modifier = Modifier.weight(1f).testTag("admin_publish_resource_btn"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Publish PDF / Note")
                }
                OutlinedButton(
                    onClick = { showQuestionDialog = true },
                    modifier = Modifier.weight(1f).testTag("admin_add_question_btn"),
                ) {
                    Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Quiz Q")
                }
            }
        }

        items(resources, key = { it.id }) { res ->
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(res.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "Class ${res.classLevel} • ${res.subject} • Lesson ${res.lessonNumber} • ${res.contentType}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onDeleteResource(res.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete resource", tint = CrimsonError)
                    }
                }
            }
        }
    }

    if (showResourceDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var classLevel by remember { mutableIntStateOf(10) }
        var subject by remember { mutableStateOf("Mathematics") }
        var chapter by remember { mutableStateOf("Chapter 1") }
        var lesson by remember { mutableStateOf("1") }
        var type by remember { mutableStateOf("PDF") }
        var fileUrl by remember { mutableStateOf("") }
        var bodyText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showResourceDialog = false },
            title = { Text("Publish Educational Resource") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CurriculumCatalog.classes) { cls ->
                            FilterChip(selected = classLevel == cls, onClick = { classLevel = cls }, label = { Text("C$cls") })
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("PDF", "NOTES", "PRACTICE")) { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = chapter, onValueChange = { chapter = it }, label = { Text("Chapter") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = lesson, onValueChange = { lesson = it.filter { c -> c.isDigit() } }, label = { Text("Lesson #") }, singleLine = true, modifier = Modifier.width(90.dp))
                    }
                    OutlinedTextField(value = fileUrl, onValueChange = { fileUrl = it }, label = { Text("HTTPS PDF URL (optional, max 50 MB)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bodyText, onValueChange = { bodyText = it }, label = { Text("Readable Note / Study Text") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank()) {
                            onPublishResource(
                                null, title.trim(), desc.trim(), classLevel, subject.trim(),
                                chapter.trim(), lesson.toIntOrNull() ?: 1, type, fileUrl.trim(), bodyText.trim(), 0L,
                            )
                            showResourceDialog = false
                        }
                    },
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showResourceDialog = false }) { Text("Cancel") } },
        )
    }

    if (showQuestionDialog) {
        var classLevel by remember { mutableIntStateOf(10) }
        var subject by remember { mutableStateOf("Mathematics") }
        var chapter by remember { mutableStateOf("Sets") }
        var prompt by remember { mutableStateOf("") }
        var optA by remember { mutableStateOf("") }
        var optB by remember { mutableStateOf("") }
        var optC by remember { mutableStateOf("") }
        var optD by remember { mutableStateOf("") }
        var correct by remember { mutableStateOf("") }
        var explanation by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showQuestionDialog = false },
            title = { Text("Add Practice MCQ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CurriculumCatalog.classes) { cls ->
                            FilterChip(selected = classLevel == cls, onClick = { classLevel = cls }, label = { Text("C$cls") })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = chapter, onValueChange = { chapter = it }, label = { Text("Chapter") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Question Prompt") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optA, onValueChange = { optA = it }, label = { Text("Option A") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optB, onValueChange = { optB = it }, label = { Text("Option B") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optC, onValueChange = { optC = it }, label = { Text("Option C") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = optD, onValueChange = { optD = it }, label = { Text("Option D") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = correct, onValueChange = { correct = it }, label = { Text("Exact Correct Option") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = explanation, onValueChange = { explanation = it }, label = { Text("Explanation") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val opts = listOf(optA, optB, optC, optD).map { it.trim() }.filter { it.isNotEmpty() }
                        if (prompt.isNotBlank() && opts.size >= 2 && correct.isNotBlank()) {
                            onAddPracticeQuestion(
                                classLevel, subject.trim(), chapter.trim(), "MCQ", "MEDIUM",
                                prompt.trim(), opts, correct.trim(), explanation.trim(),
                            )
                            showQuestionDialog = false
                        }
                    },
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showQuestionDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AdminNotifyTab(
    students: List<UserProfile>,
    notifications: List<NotificationItem>,
    abuseReports: List<AbuseReport>,
    onSendAnnouncement: (title: String, body: String, targetUserId: String?) -> Unit,
    onDeleteNotification: (String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var targetUserId by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Send Announcement", style = MaterialTheme.typography.titleMedium)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = targetUserId == null,
                                onClick = { targetUserId = null },
                                label = { Text("All Students") },
                            )
                        }
                        items(students.filter { !it.superAdmin }.take(15), key = { it.id }) { st ->
                            FilterChip(
                                selected = targetUserId == st.userId,
                                onClick = { targetUserId = st.userId },
                                label = { Text(st.displayName.take(14)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_notify_title"),
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Message") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("admin_notify_body"),
                    )
                    Button(
                        onClick = {
                            if (title.isNotBlank() && body.isNotBlank()) {
                                onSendAnnouncement(title.trim(), body.trim(), targetUserId)
                                title = ""
                                body = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("admin_notify_send_btn"),
                    ) { Text(if (targetUserId == null) "Broadcast to All" else "Send to Selected Student") }
                }
            }
        }

        if (abuseReports.isNotEmpty()) {
            item {
                Text("Chat Moderation Reports (${abuseReports.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(abuseReports, key = { it.id }) { rep ->
                Surface(shape = MaterialTheme.shapes.small, color = CrimsonContainer.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, tint = CrimsonError)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reported UID: ${rep.reportedUserId.take(10)}", style = MaterialTheme.typography.labelLarge)
                            Text(rep.reason, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        item {
            Text("Notification History (${notifications.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        items(notifications, key = { it.id }) { item ->
            Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(item.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onDeleteNotification(item.id) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Delete notification", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
