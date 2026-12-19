package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.AppPrefs
import com.example.core.CurriculumCatalog
import com.example.core.ThemeMode
import com.example.data.local.DownloadedPdfEntity
import com.example.data.model.UserProfile
import com.example.ui.components.OnlineStatusPill
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.Navy900
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ProfileAndSettingsScreen(
    profile: UserProfile,
    isOnline: Boolean,
    isSyncing: Boolean,
    prefs: AppPrefs,
    downloadedPdfs: List<DownloadedPdfEntity>,
    onSyncNow: () -> Unit,
    onSelectClass: (Int) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (String) -> Unit,
    onUpdateNotificationSettings: (enabled: Boolean, quietStart: Int, quietEnd: Int) -> Unit,
    onSendTestReminder: () -> Unit,
    onOpenDownloadedPdf: (DownloadedPdfEntity) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onSignOut: () -> Unit,
    onOpenAiLimits: () -> Unit = {},
) {
    val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.US) }
    var notifEnabled by remember(prefs.notificationsEnabled) { mutableStateOf(prefs.notificationsEnabled) }
    var quietStart by remember(prefs.quietHoursStart) { mutableFloatStateOf(prefs.quietHoursStart.toFloat()) }
    var quietEnd by remember(prefs.quietHoursEnd) { mutableFloatStateOf(prefs.quietHoursEnd.toFloat()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Profile card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = Navy900,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (profile.photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = profile.photoUrl,
                                contentDescription = profile.displayName,
                                modifier = Modifier.size(56.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = profile.displayName.take(1).uppercase().ifBlank { "S" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (profile.superAdmin) "Administrator: Chiteej" else profile.displayName.ifBlank { "Student" },
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = profile.email,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OnlineStatusPill(isOnline = isOnline)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusBadge(
                            label = when {
                                profile.superAdmin -> "Permanent Free Super Admin"
                                profile.freeAccess -> "Free Access • 50 AI/day"
                                profile.hasActiveAccess -> "${profile.planType.uppercase()} • 50 AI/day (${profile.remainingDays}d)"
                                else -> "Free Study • 10 AI/day"
                            },
                            containerColor = if (profile.superAdmin) InfoContainer else EmeraldContainer,
                            contentColor = if (profile.superAdmin) InfoBlue else EmeraldSuccess,
                        )
                        StatusBadge(
                            label = "${profile.currentStreak}d Streak",
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White,
                        )
                    }
                    if (!profile.superAdmin) {
                        OutlinedButton(
                            onClick = onOpenAiLimits,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("profile_increase_ai_limits_button"),
                        ) {
                            Text("Increase AI Limits (QR Pay • NPR 20 / NPR 50)")
                        }
                    }
                }
            }
        }

        // Class selector
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default Class (Nepal Curriculum)", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CurriculumCatalog.classes.forEach { cls ->
                            FilterChip(
                                selected = profile.selectedClass.toInt() == cls,
                                onClick = { onSelectClass(cls) },
                                label = { Text("$cls") },
                            )
                        }
                    }
                }
            }
        }

        // Sync & Offline Storage
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cloud Sync & Offline Mode", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = if (prefs.lastSyncEpochMs > 0L) {
                                    "Last synced: ${dateFmt.format(prefs.lastSyncEpochMs)}"
                                } else "Offline notes and bookmarks sync automatically when online.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = onSyncNow,
                            enabled = isOnline && !isSyncing,
                            modifier = Modifier.testTag("profile_sync_button"),
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }
                }
            }
        }

        // Downloaded Offline PDFs
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = EmeraldSuccess)
                Text("Downloaded Offline PDFs (${downloadedPdfs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        if (downloadedPdfs.isEmpty()) {
            item {
                Text(
                    text = "Only PDFs you download appear here for offline reading.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(downloadedPdfs, key = { it.resourceId }) { item ->
                Surface(
                    onClick = { onOpenDownloadedPdf(item) },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Class ${item.classLevel} • ${item.subject}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onRemoveDownload(item.resourceId) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove offline PDF", tint = CrimsonError)
                        }
                    }
                }
            }
        }

        // Theme & Language
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(if (prefs.themeMode == ThemeMode.DARK) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, contentDescription = null)
                        Text("Appearance & Language", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = prefs.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                        FilterChip(
                            selected = prefs.language == "en",
                            onClick = { onSetLanguage("en") },
                            label = { Text("English") },
                        )
                        FilterChip(
                            selected = prefs.language == "ne",
                            onClick = { onSetLanguage("ne") },
                            label = { Text("नेपाली") },
                        )
                    }
                }
            }
        }

        // Study Reminders & Quiet Hours
        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text("Study Reminders", style = MaterialTheme.typography.titleMedium)
                        }
                        Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
                    }
                    Text("Quiet Hours Start: ${quietStart.toInt()}:00", style = MaterialTheme.typography.labelMedium)
                    Slider(value = quietStart, onValueChange = { quietStart = it }, valueRange = 0f..23f, steps = 22)
                    Text("Quiet Hours End: ${quietEnd.toInt()}:00", style = MaterialTheme.typography.labelMedium)
                    Slider(value = quietEnd, onValueChange = { quietEnd = it }, valueRange = 0f..23f, steps = 22)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onUpdateNotificationSettings(notifEnabled, quietStart.toInt(), quietEnd.toInt()) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Save") }
                        OutlinedButton(
                            onClick = onSendTestReminder,
                            modifier = Modifier.weight(1f),
                        ) { Text("Test Reminder") }
                    }
                }
            }
        }

        // Security & Privacy summary
        item {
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
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = EmeraldSuccess)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Security & Privacy", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Private PDFs, notes, bookmarks, and offline downloads are scoped strictly to your account. Admin privileges and subscription access are enforced by backend security rules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}
