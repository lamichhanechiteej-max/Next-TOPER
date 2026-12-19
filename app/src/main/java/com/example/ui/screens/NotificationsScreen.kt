package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.NotificationItem
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun NotificationsScreen(
    notifications: List<NotificationItem>,
    superAdmin: Boolean,
    onDeleteNotification: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val dateFmt = SimpleDateFormat("MMM dd, hh:mm a", Locale.US)

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text("Notifications", style = MaterialTheme.typography.titleLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (notifications.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "All Caught Up",
                        message = if (superAdmin) {
                            "Announcements and admin-only payment report alerts will appear here."
                        } else {
                            "Study reminders, announcements, and private subscription updates will appear here."
                        },
                        showIllustration = false,
                    )
                }
            } else {
                items(notifications, key = { it.id }) { item ->
                    val (bg, fg) = when (item.category) {
                        "payment_alert" -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
                        "subscription" -> EmeraldContainer to EmeraldSuccess
                        "study" -> Amber100 to Amber600
                        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = fg)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusBadge(
                                        label = if (item.audience == "admin") "ADMIN ALERT" else item.category.uppercase(),
                                        containerColor = bg,
                                        contentColor = fg,
                                    )
                                    item.createdAt?.toDate()?.let {
                                        Text(dateFmt.format(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Text(item.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (superAdmin) {
                                IconButton(onClick = { onDeleteNotification(item.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete notification")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
