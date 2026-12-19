package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatConversation
import com.example.data.model.ChatMessage
import com.example.data.model.StudentDirectoryEntry
import com.example.data.model.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OnlineStatusPill
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun StudentChatScreen(
    myProfile: UserProfile,
    isOnline: Boolean,
    directory: List<StudentDirectoryEntry>,
    conversations: List<ChatConversation>,
    activeMessages: List<ChatMessage>,
    onOpenConversation: (peerUid: String) -> Unit,
    onSendMessage: (peerUid: String, peerName: String, text: String) -> Unit,
    onToggleBlock: (targetUid: String) -> Unit,
    onReportAbuse: (reportedUid: String, reason: String) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var activePeer by remember { mutableStateOf<StudentDirectoryEntry?>(null) }
    var messageText by remember { mutableStateOf("") }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }
    val timeFmt = remember { SimpleDateFormat("hh:mm a", Locale.US) }

    if (activePeer != null) {
        BackHandler { activePeer = null }
        val peer = activePeer!!
        val isBlocked = peer.userId in myProfile.blockedUserIds

        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { activePeer = null }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to chats")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(peer.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (peer.online) "Online • Class ${peer.selectedClass}" else "Offline • Class ${peer.selectedClass}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (peer.online) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { onToggleBlock(peer.userId) }) {
                        Icon(
                            Icons.Rounded.Block,
                            contentDescription = if (isBlocked) "Unblock user" else "Block user",
                            tint = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { showReportDialog = true }) {
                        Icon(Icons.Rounded.Flag, contentDescription = "Report inappropriate message")
                    }
                }
            }

            if (!isOnline) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Offline — Real-time student messaging requires internet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(activeMessages, key = { it.id }) { msg ->
                    val mine = msg.senderId == myProfile.userId
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 14.dp,
                                topEnd = 14.dp,
                                bottomStart = if (mine) 14.dp else 4.dp,
                                bottomEnd = if (mine) 4.dp else 14.dp,
                            ),
                            color = if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.align(if (mine) Alignment.CenterEnd else Alignment.CenterStart),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                                msg.createdAt?.toDate()?.let {
                                    Text(
                                        text = timeFmt.format(it),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 92.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = messageText,
                    onValueChange = { messageText = it },
                    placeholder = { Text(if (isBlocked) "User blocked" else "Type a text message...") },
                    enabled = !isBlocked && isOnline,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).testTag("chat_message_input"),
                )
                IconButton(
                    onClick = {
                        val txt = messageText
                        messageText = ""
                        onSendMessage(peer.userId, peer.displayName, txt)
                    },
                    enabled = !isBlocked && isOnline && messageText.isNotBlank(),
                    modifier = Modifier.background(MaterialTheme.colorScheme.secondary, CircleShape).testTag("chat_send_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White)
                }
            }
        }

        if (showReportDialog) {
            AlertDialog(
                onDismissRequest = { showReportDialog = false },
                title = { Text("Report Abuse") },
                text = {
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        label = { Text("Describe the issue") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            onReportAbuse(peer.userId, reportReason)
                            reportReason = ""
                            showReportDialog = false
                        },
                        enabled = reportReason.trim().length >= 3,
                    ) { Text("Submit Report") }
                },
                dismissButton = {
                    TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
                },
            )
        }
        return
    }

    val filteredPeers = directory.filter {
        it.userId != myProfile.userId &&
            (search.isBlank() || it.displayName.contains(search, ignoreCase = true) || "class ${it.selectedClass}".contains(search, ignoreCase = true))
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Student Chat", style = MaterialTheme.typography.headlineMedium)
                OnlineStatusPill(isOnline = isOnline)
            }
            Text(
                text = "Text-only private conversations between verified students.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search students by name or class...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("chat_search_input"),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!isOnline) {
                item {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "You are offline. Student-to-student real-time messaging requires internet connectivity.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            if (conversations.isNotEmpty()) {
                item { Text("Recent Conversations", style = MaterialTheme.typography.titleMedium) }
                items(conversations, key = { it.id }) { conv ->
                    val peerUid = conv.participantIds.firstOrNull { it != myProfile.userId } ?: return@items
                    val peerName = conv.participantNames[peerUid] ?: "Student"
                    val unread = conv.unreadCounts[myProfile.userId] ?: 0L
                    Surface(
                        onClick = {
                            val match = directory.firstOrNull { it.userId == peerUid }
                                ?: StudentDirectoryEntry(userId = peerUid, displayName = peerName)
                            activePeer = match
                            onOpenConversation(peerUid)
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.size(42.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(peerName.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(conv.lastMessage, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (unread > 0) {
                                Box(
                                    modifier = Modifier.size(24.dp).background(MaterialTheme.colorScheme.secondary, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("$unread", style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item { Text("Discover Students", style = MaterialTheme.typography.titleMedium) }
            if (filteredPeers.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Students Found",
                        message = "Other verified students who sign in to NEXT STUDY will appear here for private text chat.",
                        showIllustration = false,
                    )
                }
            } else {
                items(filteredPeers, key = { it.userId }) { entry ->
                    Surface(
                        onClick = {
                            activePeer = entry
                            onOpenConversation(entry.userId)
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box {
                                Box(
                                    modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(entry.displayName.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                                }
                                if (entry.online) {
                                    Box(
                                        modifier = Modifier.size(11.dp).background(EmeraldSuccess, CircleShape).align(Alignment.BottomEnd),
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.displayName, style = MaterialTheme.typography.titleMedium)
                                Text("Class ${entry.selectedClass} • ${if (entry.online) "Online" else "Offline"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
