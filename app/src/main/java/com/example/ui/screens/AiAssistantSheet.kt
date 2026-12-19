package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.StudyResource
import com.example.ui.components.OnlineStatusPill
import com.example.ui.components.StatusBadge
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.viewmodel.AiAssistantViewModel
import com.example.ui.viewmodel.AiTurnState
import com.example.ui.viewmodel.VoiceState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantSheet(
    aiViewModel: AiAssistantViewModel,
    isOnline: Boolean,
    language: String,
    maleVoicePreferred: Boolean,
    hasResourceAccess: Boolean,
    publicResources: List<StudyResource>,
    onLanguageChange: (String) -> Unit,
    onMaleVoiceChange: (Boolean) -> Unit,
    onOpenResource: (StudyResource) -> Unit,
    onStudyActivity: () -> Unit,
    onDismiss: () -> Unit,
    isSuperAdmin: Boolean = false,
    aiUsedToday: Int = 0,
    aiDailyLimit: Int = 10,
    aiRemainingToday: Int = 10,
    onOpenAiLimits: () -> Unit = {},
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val history by aiViewModel.history.collectAsStateWithLifecycle()
    val turnState by aiViewModel.turnState.collectAsStateWithLifecycle()
    val matchedResources by aiViewModel.matchedResources.collectAsStateWithLifecycle()
    val voiceState by aiViewModel.voiceState.collectAsStateWithLifecycle()
    val voiceTranscript by aiViewModel.voiceTranscript.collectAsStateWithLifecycle()
    val voiceStatus by aiViewModel.voiceStatusNote.collectAsStateWithLifecycle()
    val continuousMode by aiViewModel.continuousMode.collectAsStateWithLifecycle()
    val hasImage by aiViewModel.hasAttachedImage.collectAsStateWithLifecycle()
    val attachedPdfTitle by aiViewModel.attachedPdfTitle.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var showVoicePanel by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) aiViewModel.attachImageUri(uri) }

    val micPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showVoicePanel = true
            aiViewModel.startVoiceConversation(
                language = language,
                maleVoicePreferred = maleVoicePreferred,
                hasResourceAccess = hasResourceAccess,
                publicResources = publicResources,
                onStudyActivity = onStudyActivity,
            )
        }
    }

    LaunchedEffect(history.size, turnState) {
        if (history.isNotEmpty()) {
            listState.animateScrollToItem((history.size).coerceAtMost(history.lastIndex))
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            aiViewModel.stopVoice()
            onDismiss()
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        painter = painterResource(R.drawable.img_ai_tutor_avatar),
                        contentDescription = "AI Tutor",
                        modifier = Modifier.size(38.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                    Column {
                        Text("NEXT STUDY AI Tutor", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (isOnline) "Online • English & नेपाली" else "Offline — Internet required",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnlineStatusPill(isOnline = isOnline)
                    IconButton(onClick = { aiViewModel.clearHistory() }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear history")
                    }
                    IconButton(onClick = {
                        aiViewModel.stopVoice()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close AI Tutor")
                    }
                }
            }

            // Language & Voice toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = language == "en",
                    onClick = { onLanguageChange("en") },
                    label = { Text("English") },
                )
                FilterChip(
                    selected = language == "ne",
                    onClick = { onLanguageChange("ne") },
                    label = { Text("नेपाली") },
                )
                FilterChip(
                    selected = maleVoicePreferred,
                    onClick = { onMaleVoiceChange(!maleVoicePreferred) },
                    label = { Text(if (maleVoicePreferred) "Male Voice" else "Default Voice") },
                )
            }

            // Daily AI limit pill + Increase AI Limits option (hidden for super admin)
            if (!isSuperAdmin) {
                val limitReached = aiRemainingToday <= 0
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (limitReached) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (limitReached) {
                                "Daily AI limit reached ($aiUsedToday/$aiDailyLimit). Upgrade for 50/day."
                            } else {
                                "AI Uses Today: $aiUsedToday / $aiDailyLimit ($aiRemainingToday left)"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (limitReached) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        AssistChip(
                            onClick = {
                                aiViewModel.stopVoice()
                                onDismiss()
                                onOpenAiLimits()
                            },
                            label = { Text("Increase AI Limits") },
                            modifier = Modifier.testTag("ai_sheet_increase_limits_button"),
                        )
                    }
                }
            }

            if (!isOnline) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "You are offline. The AI Assistant and Voice Tutor require an active internet connection. Your downloaded PDFs and notes remain available offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Voice conversation panel (turn-based voice honestly labeled)
            if (showVoicePanel) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "Voice Tutor (${voiceState.name}) • Turn-based",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            FilterChip(
                                selected = continuousMode,
                                onClick = { aiViewModel.setContinuousMode(!continuousMode) },
                                label = { Text("Continuous") },
                            )
                        }
                        if (voiceStatus.isNotBlank()) {
                            Text(voiceStatus, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        if (voiceTranscript.isNotBlank()) {
                            Text("Heard: \"$voiceTranscript\"", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    aiViewModel.startVoiceConversation(
                                        language = language,
                                        maleVoicePreferred = maleVoicePreferred,
                                        hasResourceAccess = hasResourceAccess,
                                        publicResources = publicResources,
                                        onStudyActivity = onStudyActivity,
                                    )
                                },
                                enabled = isOnline && (isSuperAdmin || aiRemainingToday > 0),
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (voiceState == VoiceState.SPEAKING) "Interrupt" else "Speak")
                            }
                            Button(
                                onClick = {
                                    aiViewModel.stopVoice()
                                    showVoicePanel = false
                                },
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop")
                            }
                        }
                    }
                }
            }

            // Attached image / PDF context chips
            if (hasImage || !attachedPdfTitle.isNullOrBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasImage) {
                        AssistChip(
                            onClick = { aiViewModel.clearAttachedImage() },
                            label = { Text("Image attached ×") },
                        )
                    }
                    if (!attachedPdfTitle.isNullOrBlank()) {
                        AssistChip(
                            onClick = { aiViewModel.clearPdfContext() },
                            label = { Text("PDF: ${attachedPdfTitle!!.take(18)} ×") },
                        )
                    }
                }
            }

            // Chat message stream
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (history.isEmpty() && turnState is AiTurnState.Idle) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (language == "ne") "नमस्ते! आज के सिक्न चाहनुहुन्छ?" else "Ask any Class 5–10 question!",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "Try: \"Explain Pythagoras theorem\", \"Solve 2x + 5 = 15\", or \"Give me the PDF notes for Sets\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                items(history, key = { it.id.ifBlank { it.text.hashCode().toString() } }) { msg ->
                    val isUser = msg.role == "user"
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isUser) 16.dp else 4.dp,
                                bottomEnd = if (isUser) 4.dp else 16.dp,
                            ),
                            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .align(if (isUser) Alignment.CenterEnd else Alignment.CenterStart)
                                .fillMaxWidth(0.86f),
                        ) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                // Matched library resources returned by AI
                if (matchedResources.isNotEmpty() && hasResourceAccess) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Matching NEXT STUDY Library Resources", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            matchedResources.forEach { res ->
                                Surface(
                                    onClick = { onOpenResource(res) },
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(res.title, style = MaterialTheme.typography.titleMedium)
                                            Text("Class ${res.classLevel} • ${res.subject} • Lesson ${res.lessonNumber}", style = MaterialTheme.typography.labelMedium)
                                        }
                                        StatusBadge(res.contentType, Amber100, Amber600)
                                    }
                                }
                            }
                        }
                    }
                }

                when (val ts = turnState) {
                    is AiTurnState.Loading -> item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Thinking...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    is AiTurnState.Streaming -> item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(0.9f),
                        ) {
                            Text(ts.partialText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                        }
                    }
                    is AiTurnState.Error -> item {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(ts.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
                        }
                    }
                    AiTurnState.Idle -> {}
                }
            }

            // Input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.testTag("ai_attach_image_button"),
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Upload question image")
                }
                IconButton(
                    onClick = {
                        if (!isSuperAdmin && aiRemainingToday <= 0) {
                            onDismiss()
                            onOpenAiLimits()
                            return@IconButton
                        }
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            showVoicePanel = !showVoicePanel
                            if (showVoicePanel && isOnline) {
                                aiViewModel.startVoiceConversation(language, maleVoicePreferred, hasResourceAccess, publicResources, onStudyActivity)
                            }
                        } else {
                            micPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.testTag("ai_voice_button"),
                ) {
                    Icon(
                        if (voiceState == VoiceState.LISTENING) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = "Start voice conversation",
                        tint = if (voiceState == VoiceState.LISTENING) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(if (language == "ne") "प्रश्न लेख्नुहोस्..." else "Ask AI Tutor...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
                )
                IconButton(
                    onClick = {
                        val q = input
                        input = ""
                        aiViewModel.askQuestion(
                            question = q,
                            language = language,
                            isOnline = isOnline,
                            hasResourceAccess = hasResourceAccess,
                            publicResources = publicResources,
                            speakResponse = false,
                            maleVoicePreferred = maleVoicePreferred,
                            onStudyActivity = onStudyActivity,
                        )
                    },
                    enabled = isOnline && (isSuperAdmin || aiRemainingToday > 0) && (input.isNotBlank() || hasImage),
                    modifier = Modifier
                        .background(
                            if (isOnline && (isSuperAdmin || aiRemainingToday > 0) && (input.isNotBlank() || hasImage)) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape,
                        )
                        .testTag("ai_send_button"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send question",
                        tint = Color.White,
                    )
                }
            }
        }
    }
}
