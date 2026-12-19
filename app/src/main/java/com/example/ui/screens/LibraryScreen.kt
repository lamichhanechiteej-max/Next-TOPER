package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CurriculumCatalog
import com.example.data.local.DownloadedPdfEntity
import com.example.data.model.PracticeAttempt
import com.example.data.model.PracticeQuestion
import com.example.data.model.StudyNote
import com.example.data.model.StudyResource
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OnlineStatusPill
import com.example.ui.components.StatusBadge
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess

@Composable
fun LibraryScreen(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    defaultClass: Int,
    isOnline: Boolean,
    studentUploadsEnabled: Boolean,
    resources: List<StudyResource>,
    downloadedPdfs: List<DownloadedPdfEntity>,
    personalNotes: List<StudyNote>,
    practiceQuestions: List<PracticeQuestion>,
    practiceAttempts: List<PracticeAttempt>,
    onOpenResource: (StudyResource) -> Unit,
    onOpenDownloadedPdf: (DownloadedPdfEntity) -> Unit,
    onDownloadResource: (StudyResource) -> Unit,
    onRemoveDownload: (String) -> Unit,
    onImportPrivatePdf: (Uri, String) -> Unit,
    onSaveNote: (noteId: String?, title: String, content: String, subject: String, classLevel: Int) -> Unit,
    onDeleteNote: (String) -> Unit,
    onCompleteQuiz: (classLevel: Int, subject: String, chapter: String, score: Int, total: Int) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var classFilter by remember(defaultClass) { mutableIntStateOf(defaultClass.coerceIn(5, 10)) }
    var subjectFilter by remember { mutableStateOf("All") }
    var showNoteEditor by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<StudyNote?>(null) }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportPrivatePdf(uri, if (subjectFilter == "All") "Personal" else subjectFilter)
        }
    }

    val downloadedIds = remember(downloadedPdfs) { downloadedPdfs.map { it.resourceId }.toSet() }
    val subjects = remember(classFilter) { listOf("All") + CurriculumCatalog.subjectsForClass(classFilter) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header + Search
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Study Library", style = MaterialTheme.typography.headlineMedium)
                OnlineStatusPill(isOnline = isOnline)
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search PDFs, notes, chapters, questions...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("global_search_input"),
            )
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { onSelectTab(0) },
                    text = { Text("PDF Library", maxLines = 1) },
                    modifier = Modifier.testTag("library_tab_pdfs"),
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { onSelectTab(1) },
                    text = { Text("Notes", maxLines = 1) },
                    modifier = Modifier.testTag("library_tab_notes"),
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { onSelectTab(2) },
                    text = { Text("Practice", maxLines = 1) },
                    modifier = Modifier.testTag("library_tab_practice"),
                )
            }
        }

        // Class & Subject drill-down chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(CurriculumCatalog.classes) { cls ->
                FilterChip(
                    selected = classFilter == cls,
                    onClick = {
                        classFilter = cls
                        subjectFilter = "All"
                    },
                    label = { Text("Class $cls") },
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(subjects) { subj ->
                FilterChip(
                    selected = subjectFilter == subj,
                    onClick = { subjectFilter = subj },
                    label = { Text(subj) },
                )
            }
        }

        when (selectedTab) {
            0 -> {
                val filteredResources = resources.filter { res ->
                    res.contentType == "PDF" &&
                        res.classLevel.toInt() == classFilter &&
                        (subjectFilter == "All" || res.subject.equals(subjectFilter, ignoreCase = true)) &&
                        (searchQuery.isBlank() ||
                            "${res.title} ${res.subject} ${res.chapter} ${res.description}".contains(searchQuery, ignoreCase = true)) &&
                        (isOnline || res.id in downloadedIds)
                }
                val privateList = downloadedPdfs.filter {
                    it.privateUpload && (searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true))
                }
                val offlineOfficial = downloadedPdfs.filter {
                    !it.privateUpload && (searchQuery.isBlank() || it.title.contains(searchQuery, ignoreCase = true))
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (studentUploadsEnabled) {
                        item {
                            OutlinedButton(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("upload_private_pdf_button"),
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Upload My Private PDF (Max 50 MB)")
                            }
                        }
                    }

                    if (privateList.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                Text("My Private PDFs (Only visible to you)", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        items(privateList, key = { it.resourceId }) { item ->
                            DownloadedPdfCard(
                                item = item,
                                onOpen = { onOpenDownloadedPdf(item) },
                                onDelete = { onRemoveDownload(item.resourceId) },
                            )
                        }
                    }

                    if (!isOnline && offlineOfficial.isNotEmpty()) {
                        item {
                            Text("Your Downloaded Offline PDFs", style = MaterialTheme.typography.titleMedium)
                        }
                        items(offlineOfficial, key = { "off_${it.resourceId}" }) { item ->
                            DownloadedPdfCard(
                                item = item,
                                onOpen = { onOpenDownloadedPdf(item) },
                                onDelete = { onRemoveDownload(item.resourceId) },
                            )
                        }
                    }

                    if (filteredResources.isEmpty() && privateList.isEmpty() && (isOnline || offlineOfficial.isEmpty())) {
                        item {
                            EmptyStateCard(
                                title = if (isOnline) "No PDFs Found" else "No Downloaded PDFs Offline",
                                message = if (isOnline) {
                                    "Administrator: Chiteej can upload official Class $classFilter PDFs from the Admin Dashboard."
                                } else {
                                    "Only PDFs you previously downloaded are available offline. Connect to download new chapters."
                                },
                            )
                        }
                    } else {
                        items(filteredResources, key = { it.id }) { res ->
                            val isSaved = res.id in downloadedIds
                            ResourceRowCard(
                                resource = res,
                                savedOffline = isSaved,
                                onOpen = { onOpenResource(res) },
                                onToggleDownload = {
                                    if (isSaved) onRemoveDownload(res.id) else onDownloadResource(res)
                                },
                            )
                        }
                    }
                }
            }

            1 -> {
                val officialNotes = resources.filter { res ->
                    res.contentType == "NOTES" &&
                        res.classLevel.toInt() == classFilter &&
                        (subjectFilter == "All" || res.subject.equals(subjectFilter, ignoreCase = true)) &&
                        (searchQuery.isBlank() || "${res.title} ${res.chapter} ${res.bodyText}".contains(searchQuery, ignoreCase = true))
                }
                val myNotesFiltered = personalNotes.filter { note ->
                    searchQuery.isBlank() || "${note.title} ${note.content} ${note.subject}".contains(searchQuery, ignoreCase = true)
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Button(
                            onClick = {
                                editingNote = null
                                showNoteEditor = true
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_note_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Create Personal Study Note")
                        }
                    }

                    if (myNotesFiltered.isNotEmpty()) {
                        item { Text("My Synced Notes (Offline Ready)", style = MaterialTheme.typography.titleMedium) }
                        items(myNotesFiltered, key = { it.id }) { note ->
                            Surface(
                                onClick = {
                                    editingNote = note
                                    showNoteEditor = true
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
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            note.content,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "Class ${note.classLevel} • ${note.subject}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note")
                                    }
                                }
                            }
                        }
                    }

                    if (officialNotes.isNotEmpty()) {
                        item { Text("Official Class $classFilter Notes", style = MaterialTheme.typography.titleMedium) }
                        items(officialNotes, key = { it.id }) { res ->
                            val isSaved = res.id in downloadedIds
                            ResourceRowCard(
                                resource = res,
                                savedOffline = isSaved,
                                onOpen = { onOpenResource(res) },
                                onToggleDownload = {
                                    if (isSaved) onRemoveDownload(res.id) else onDownloadResource(res)
                                },
                            )
                        }
                    } else if (myNotesFiltered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Notes Yet",
                                message = "Create personal notes that sync automatically, or read official chapter notes published by Administrator: Chiteej.",
                            )
                        }
                    }
                }
            }

            2 -> {
                val filteredQuestions = practiceQuestions.filter { q ->
                    q.classLevel.toInt() == classFilter &&
                        (subjectFilter == "All" || q.subject.equals(subjectFilter, ignoreCase = true)) &&
                        (searchQuery.isBlank() || "${q.prompt} ${q.chapter} ${q.subject}".contains(searchQuery, ignoreCase = true))
                }
                PracticeSection(
                    classLevel = classFilter,
                    subjectFilter = subjectFilter,
                    questions = filteredQuestions,
                    attempts = practiceAttempts,
                    onCompleteQuiz = onCompleteQuiz,
                )
            }
        }
    }

    if (showNoteEditor) {
        NoteEditorDialog(
            initial = editingNote,
            defaultClass = classFilter,
            defaultSubject = if (subjectFilter == "All") "Mathematics" else subjectFilter,
            onDismiss = { showNoteEditor = false },
            onSave = { title, content, subj, cls ->
                onSaveNote(editingNote?.id, title, content, subj, cls)
                showNoteEditor = false
            },
        )
    }
}

@Composable
private fun ResourceRowCard(
    resource: StudyResource,
    savedOffline: Boolean,
    onOpen: () -> Unit,
    onToggleDownload: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("resource_card_${resource.id}"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = resource.contentType,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(resource.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "Class ${resource.classLevel} • ${resource.subject} • ${resource.chapter} (L${resource.lessonNumber})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        label = resource.contentType,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.primary,
                    )
                    if (savedOffline) {
                        StatusBadge(
                            label = "Offline Ready",
                            containerColor = EmeraldContainer,
                            contentColor = EmeraldSuccess,
                        )
                    }
                }
            }
            IconButton(
                onClick = onToggleDownload,
                modifier = Modifier.testTag("download_toggle_${resource.id}"),
            ) {
                Icon(
                    imageVector = if (savedOffline) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                    contentDescription = if (savedOffline) "Remove offline copy" else "Save for offline",
                    tint = if (savedOffline) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DownloadedPdfCard(
    item: DownloadedPdfEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val sizeKb = (item.fileSizeBytes / 1024L).coerceAtLeast(1L)
    Surface(
        onClick = onOpen,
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
            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${item.subject} • ${sizeKb} KB • ${if (item.privateUpload) "Private" else "Offline PDF"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove PDF")
            }
        }
    }
}

@Composable
private fun PracticeSection(
    classLevel: Int,
    subjectFilter: String,
    questions: List<PracticeQuestion>,
    attempts: List<PracticeAttempt>,
    onCompleteQuiz: (classLevel: Int, subject: String, chapter: String, score: Int, total: Int) -> Unit,
) {
    var activeQuiz by remember { mutableStateOf(false) }
    var currentIdx by remember { mutableIntStateOf(0) }
    var answerText by remember { mutableStateOf("") }
    var selectedOption by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (questions.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Practice Questions Here",
                    message = "Select another subject or ask Administrator: Chiteej to publish Class $classLevel practice questions.",
                )
            }
        } else if (!activeQuiz) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Class $classLevel Practice Set", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            "${questions.size} question(s) • MCQ, Short, Numerical & True/False",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Button(
                            onClick = {
                                activeQuiz = true
                                currentIdx = 0
                                score = 0
                                checked = false
                                finished = false
                                answerText = ""
                                selectedOption = null
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_practice_button"),
                        ) {
                            Text("Start Practice Session", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else if (finished) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = EmeraldContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(44.dp))
                        Text("Practice Complete!", style = MaterialTheme.typography.headlineMedium, color = EmeraldSuccess)
                        Text("Score: $score / ${questions.size}", style = MaterialTheme.typography.titleLarge, color = EmeraldSuccess)
                        Text("Your study streak has been updated.", style = MaterialTheme.typography.bodyMedium, color = EmeraldSuccess)
                        Button(onClick = { activeQuiz = false }) {
                            Text("Back to Practice")
                        }
                    }
                }
            }
        } else {
            val q = questions[currentIdx.coerceIn(0, questions.lastIndex)]
            val isCorrect = (selectedOption ?: answerText).trim().equals(q.correctAnswer.trim(), ignoreCase = true)
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Question ${currentIdx + 1} / ${questions.size}", style = MaterialTheme.typography.labelLarge)
                            StatusBadge(q.difficulty, Amber100, Amber600)
                        }
                        Text("${q.subject} • ${q.chapter} (${q.questionType})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                        Text(q.prompt, style = MaterialTheme.typography.titleMedium)

                        if (q.questionType == "MCQ" || q.questionType == "TRUE_FALSE") {
                            val opts = if (q.questionType == "TRUE_FALSE" && q.options.isEmpty()) listOf("True", "False") else q.options
                            opts.forEach { opt ->
                                val chosen = selectedOption == opt
                                Surface(
                                    onClick = { if (!checked) selectedOption = opt },
                                    shape = MaterialTheme.shapes.small,
                                    color = if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    border = if (chosen) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(opt, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = answerText,
                                onValueChange = { if (!checked) answerText = it },
                                label = { Text(if (q.questionType == "NUMERICAL") "Enter numerical answer" else "Enter short answer") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        if (checked) {
                            Surface(
                                color = if (isCorrect) EmeraldContainer else MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (isCorrect) "Correct!" else "Correct answer: ${q.correctAnswer}",
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCorrect) EmeraldSuccess else MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = q.explanation,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    if (currentIdx + 1 < questions.size) {
                                        currentIdx++
                                        checked = false
                                        answerText = ""
                                        selectedOption = null
                                    } else {
                                        finished = true
                                        onCompleteQuiz(classLevel, subjectFilter.ifBlank { q.subject }, q.chapter, score, questions.size)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Text(if (currentIdx + 1 < questions.size) "Next Question" else "Finish & Save Score")
                            }
                        } else {
                            Button(
                                onClick = {
                                    checked = true
                                    if (isCorrect) score++
                                },
                                enabled = !(selectedOption.isNullOrBlank() && answerText.isBlank()),
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                            ) {
                                Text("Check Answer")
                            }
                        }
                    }
                }
            }
        }

        if (attempts.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Attempt History", style = MaterialTheme.typography.titleMedium)
            }
            items(attempts.take(8)) { att ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Class ${att.classLevel} • ${att.subject}", style = MaterialTheme.typography.titleMedium)
                            Text(att.chapter, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge("${att.score} / ${att.totalQuestions}", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    initial: StudyNote?,
    defaultClass: Int,
    defaultSubject: String,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, subject: String, classLevel: Int) -> Unit,
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var subject by remember { mutableStateOf(initial?.subject ?: defaultSubject) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Study Note" else "Edit Study Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Notes content") }, minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, content, subject, initial?.classLevel?.toInt() ?: defaultClass) },
                enabled = title.trim().isNotEmpty(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
