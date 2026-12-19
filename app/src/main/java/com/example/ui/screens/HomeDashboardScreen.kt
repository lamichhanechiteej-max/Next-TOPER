package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.CurriculumCatalog
import com.example.data.local.DownloadedPdfEntity
import com.example.data.model.BookmarkItem
import com.example.data.model.NotificationItem
import com.example.data.model.StudyResource
import com.example.data.model.UserProfile
import com.example.ui.components.BrandHeaderRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatTile
import com.example.ui.components.StatusBadge
import com.example.ui.theme.Amber400
import com.example.ui.theme.Amber600
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.Navy900
import com.example.ui.theme.Teal500
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    profile: UserProfile,
    isOnline: Boolean,
    resources: List<StudyResource>,
    downloadedPdfs: List<DownloadedPdfEntity>,
    bookmarks: List<BookmarkItem>,
    notifications: List<NotificationItem>,
    onSelectClass: (Int) -> Unit,
    onOpenLibraryTab: (Int) -> Unit,
    onOpenResource: (StudyResource) -> Unit,
    onOpenChat: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenAiLimits: () -> Unit = {},
) {
    val selectedClass = profile.selectedClass.toInt().coerceIn(5, 10)
    val unreadCount = notifications.count { !it.read }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    BrandHeaderRow(
                        isOnline = isOnline,
                        subtitle = if (profile.superAdmin) "Administrator: Chiteej" else "Class $selectedClass Student",
                    )
                }
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("home_notifications_button"),
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = "Notifications",
                        )
                        if (unreadCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .background(MaterialTheme.colorScheme.error, CircleShape)
                                    .align(Alignment.TopEnd),
                            )
                        }
                    }
                }
            }
        }

        // Welcome hero card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
                color = Navy900,
            ) {
                Box(modifier = Modifier.fillMaxWidth().height(176.dp)) {
                    Image(
                        painter = painterResource(R.drawable.img_study_banner),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(
                                colors = listOf(Navy900.copy(alpha = 0.92f), Navy900.copy(alpha = 0.45f))
                            )
                        )
                    )
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (profile.superAdmin) {
                                StatusBadge(
                                    label = "Super Admin • Unlimited AI",
                                    containerColor = Amber400,
                                    contentColor = Navy900,
                                )
                            } else if (profile.hasActiveAccess) {
                                StatusBadge(
                                    label = "Free Study • 50 AI/day (${profile.remainingDays}d)",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldSuccess,
                                )
                            } else {
                                StatusBadge(
                                    label = "Free Study • 10 AI/day",
                                    containerColor = EmeraldContainer,
                                    contentColor = EmeraldSuccess,
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Namaste, ${profile.displayName.substringBefore(" ")}!",
                                style = MaterialTheme.typography.headlineLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isOnline) {
                                    "All online, AI Tutor & offline tools are ready."
                                } else {
                                    "Offline mode active — ${downloadedPdfs.size} downloaded PDF(s) available."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                    }
                }
            }
        }

        // Daily Study Streak & KPI tiles
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatTile(
                    label = "Current Streak",
                    value = "${profile.currentStreak}d",
                    icon = Icons.Rounded.LocalFireDepartment,
                    tint = Amber600,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "Best Streak",
                    value = "${profile.longestStreak}d",
                    icon = Icons.Rounded.Verified,
                    tint = Teal500,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    label = "Offline PDFs",
                    value = "${downloadedPdfs.size}",
                    icon = Icons.Rounded.DownloadDone,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 28-day Study Streak Calendar Heatmap
        item {
            StudyStreakCalendarCard(
                studyDays = profile.studyDays.toSet(),
                weeklyMinutes = profile.weeklyStudyMinutes.toInt(),
            )
        }

        // Increase AI Limits banner for students (never shown to Super Admin)
        if (!profile.superAdmin) {
            item {
                val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                val used = profile.aiUsedToday(todayStr)
                val limit = profile.dailyAiLimit
                val left = profile.aiRemainingToday(todayStr)
                Surface(
                    onClick = onOpenAiLimits,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("home_increase_ai_limits_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp).background(Teal500, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Increase AI Limits",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = if (profile.hasActiveAccess) {
                                    "Active: $used / $limit AI uses today ($left left) • ${profile.remainingDays}d remaining"
                                } else {
                                    "Free: $used / $limit AI uses today ($left left). Upgrade to 50/day from NPR 20."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        StatusBadge("QR Pay", Amber400, Navy900)
                    }
                }
            }
        }

        // Super admin quick jump
        if (profile.superAdmin) {
            item {
                Surface(
                    onClick = onOpenAdmin,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth().testTag("home_admin_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp).background(Amber600, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Administrator: Chiteej",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "Review payments, manage students, publish 50 MB PDFs & send announcements.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }

        // Class selector
        item {
            SectionHeader(title = "Your Class")
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CurriculumCatalog.classes) { classLevel ->
                    FilterChip(
                        selected = classLevel == selectedClass,
                        onClick = { onSelectClass(classLevel) },
                        label = { Text("Class $classLevel") },
                        modifier = Modifier.testTag("class_chip_$classLevel"),
                    )
                }
            }
        }

        // Quick action tiles
        item {
            SectionHeader(title = "Study Sections")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionCard(
                    title = "PDF Library",
                    subtitle = "${resources.count { it.contentType == "PDF" }} files",
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    tint = Navy900,
                    onClick = { onOpenLibraryTab(0) },
                    modifier = Modifier.weight(1f).testTag("quick_pdf_library"),
                )
                QuickActionCard(
                    title = "Notes",
                    subtitle = "${resources.count { it.contentType == "NOTES" }} official",
                    icon = Icons.Rounded.EditNote,
                    tint = Teal500,
                    onClick = { onOpenLibraryTab(1) },
                    modifier = Modifier.weight(1f).testTag("quick_notes"),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionCard(
                    title = "Practice Quiz",
                    subtitle = "MCQ & numerical",
                    icon = Icons.Rounded.Quiz,
                    tint = Amber600,
                    onClick = { onOpenLibraryTab(2) },
                    modifier = Modifier.weight(1f).testTag("quick_practice"),
                )
                QuickActionCard(
                    title = "Student Chat",
                    subtitle = if (isOnline) "Text messaging" else "Online only",
                    icon = Icons.AutoMirrored.Rounded.Chat,
                    tint = MaterialTheme.colorScheme.secondary,
                    onClick = onOpenChat,
                    modifier = Modifier.weight(1f).testTag("quick_chat"),
                )
            }
        }

        // Bookmarks preview
        if (bookmarks.isNotEmpty()) {
            item {
                SectionHeader(title = "Recent Bookmarks")
            }
            items(bookmarks.take(3)) { bm ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth().clickable {
                        val match = resources.firstOrNull { it.id == bm.resourceId }
                        if (match != null) onOpenResource(match)
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Bookmark,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Page ${bm.pageNumber}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Latest materials for selected class
        val classResources = resources.filter { it.classLevel.toInt() == selectedClass }.ifEmpty { resources }.take(4)
        if (classResources.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recommended Materials",
                    actionLabel = "See All",
                    onAction = { onOpenLibraryTab(0) },
                )
            }
            items(classResources) { res ->
                Surface(
                    onClick = { onOpenResource(res) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        StatusBadge(
                            label = res.contentType,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(res.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Class ${res.classLevel} • ${res.subject} • Lesson ${res.lessonNumber}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyStreakCalendarCard(
    studyDays: Set<String>,
    weeklyMinutes: Int,
) {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val daysList = (27 downTo 0).map { offset ->
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -offset) }
        fmt.format(cal.time)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("28-Day Study Activity", style = MaterialTheme.typography.titleMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                    Text("$weeklyMinutes min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                daysList.chunked(7).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        week.forEach { day ->
                            val studied = day in studyDays
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1.45f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (studied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                            )
                        }
                    }
                }
            }
            Text(
                text = "Streaks increase only after completing real study activity (reading, notes, practice, or AI tutoring).",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(tint.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
