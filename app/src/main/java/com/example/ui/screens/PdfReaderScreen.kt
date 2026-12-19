package com.example.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.repository.ContentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

private enum class AnnotationTool { NONE, PEN, HIGHLIGHT, ERASER }

private data class DrawStroke(
    val colorArgb: Int,
    val widthPx: Float,
    val highlight: Boolean,
    val points: List<Pair<Float, Float>>, // normalized 0..1 coordinates
)

@Composable
fun PdfReaderScreen(
    userId: String,
    resourceId: String,
    title: String,
    bodyText: String,
    localPdfPath: String?,
    isOnline: Boolean,
    isBookmarked: Boolean,
    contentRepo: ContentRepository,
    onToggleBookmark: (Int) -> Unit,
    onDownloadOffline: () -> Unit,
    onAskAi: (contextText: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onStudyActivity: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPage by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(1) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var activeTool by remember { mutableStateOf(AnnotationTool.NONE) }
    var selectedColor by remember { mutableStateOf(Color(0xFFDC2626)) }
    var strokeThickness by remember { mutableFloatStateOf(6f) }
    var noteText by remember { mutableStateOf("") }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchTerm by remember { mutableStateOf("") }

    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val redoStack = remember { mutableStateListOf<DrawStroke>() }
    var activeStrokePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pdfRenderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var fileDescriptor by remember { mutableStateOf<ParcelFileDescriptor?>(null) }

    val palette = listOf(
        Color(0xFFDC2626),
        Color(0xFF0D9488),
        Color(0xFF2563EB),
        Color(0xFFFBBF24),
        Color(0xFF0F172A),
    )

    // Record meaningful study activity once per reader session
    LaunchedEffect(resourceId) {
        onStudyActivity()
    }

    // Open local PDF via Android PdfRenderer if available
    DisposableEffect(localPdfPath) {
        val file = localPdfPath?.let { File(it) }
        if (file != null && file.exists()) {
            try {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                fileDescriptor = pfd
                pdfRenderer = renderer
                totalPages = renderer.pageCount.coerceAtLeast(1)
            } catch (_: Exception) {
                totalPages = 1
            }
        }
        onDispose {
            try {
                pdfRenderer?.close()
                fileDescriptor?.close()
            } catch (_: Exception) {
            }
            pdfRenderer = null
            fileDescriptor = null
        }
    }

    // Render current PDF page
    LaunchedEffect(pdfRenderer, currentPage) {
        val renderer = pdfRenderer ?: return@LaunchedEffect
        val bmp = withContext(Dispatchers.IO) {
            try {
                val page = renderer.openPage(currentPage.coerceIn(0, renderer.pageCount - 1))
                val targetW = 1080
                val targetH = (targetW.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                page.close()
                bitmap
            } catch (_: Exception) {
                null
            }
        }
        renderedBitmap = bmp
    }

    // Load saved annotations for this page
    LaunchedEffect(userId, resourceId, currentPage) {
        val ann = contentRepo.loadAnnotation(userId, resourceId, currentPage + 1)
        strokes.clear()
        redoStack.clear()
        noteText = ann?.noteText.orEmpty()
        if (!ann?.strokesJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(ann!!.strokesJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val ptsArr = obj.getJSONArray("points")
                    val pts = mutableListOf<Pair<Float, Float>>()
                    for (j in 0 until ptsArr.length()) {
                        val p = ptsArr.getJSONArray(j)
                        pts.add(p.getDouble(0).toFloat() to p.getDouble(1).toFloat())
                    }
                    strokes.add(
                        DrawStroke(
                            colorArgb = obj.getInt("color"),
                            widthPx = obj.getDouble("width").toFloat(),
                            highlight = obj.optBoolean("highlight", false),
                            points = pts,
                        )
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    fun serializeStrokes(): String {
        val arr = JSONArray()
        strokes.forEach { s ->
            val ptsArr = JSONArray()
            s.points.forEach { (x, y) ->
                ptsArr.put(JSONArray().put(x.toDouble()).put(y.toDouble()))
            }
            arr.put(
                JSONObject()
                    .put("color", s.colorArgb)
                    .put("width", s.widthPx.toDouble())
                    .put("highlight", s.highlight)
                    .put("points", ptsArr)
            )
        }
        return arr.toString()
    }

    fun saveCurrentAnnotations() {
        scope.launch {
            contentRepo.saveAnnotation(
                userId = userId,
                resourceId = resourceId,
                pageNumber = currentPage + 1,
                strokesJson = serializeStrokes(),
                noteText = noteText,
                online = isOnline,
            ).onSuccess {
                onShowMessage(if (isOnline) "Annotations saved & synced." else "Annotations saved offline.")
            }.onFailure {
                onShowMessage("Saved locally.")
            }
        }
    }

    fun exportAnnotatedPdf() {
        scope.launch(Dispatchers.IO) {
            try {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(exportDir, "${title.replace(Regex("[^a-zA-Z0-9]+"), "_")}_p${currentPage + 1}_annotated.pdf")
                val doc = PdfDocument()
                val baseW = renderedBitmap?.width ?: 595
                val baseH = renderedBitmap?.height ?: 842
                val pageInfo = PdfDocument.PageInfo.Builder(baseW, baseH, 1).create()
                val page = doc.startPage(pageInfo)
                val canvas: AndroidCanvas = page.canvas
                canvas.drawColor(android.graphics.Color.WHITE)
                renderedBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) } ?: run {
                    val p = Paint().apply { textSize = 16f; isAntiAlias = true }
                    var y = 60f
                    bodyText.lines().take(35).forEach { line ->
                        canvas.drawText(line.take(70), 36f, y, p)
                        y += 22f
                    }
                }
                strokes.forEach { s ->
                    if (s.points.size >= 2) {
                        val p = Paint().apply {
                            color = s.colorArgb
                            alpha = if (s.highlight) 90 else 255
                            strokeWidth = s.widthPx * 1.5f
                            style = Paint.Style.STROKE
                            strokeCap = Paint.Cap.ROUND
                            strokeJoin = Paint.Join.ROUND
                            isAntiAlias = true
                        }
                        for (i in 0 until s.points.lastIndex) {
                            val a = s.points[i]
                            val b = s.points[i + 1]
                            canvas.drawLine(a.first * baseW, a.second * baseH, b.first * baseW, b.second * baseH, p)
                        }
                    }
                }
                if (noteText.isNotBlank()) {
                    val np = Paint().apply { textSize = 18f; color = android.graphics.Color.DKGRAY; isAntiAlias = true }
                    canvas.drawText("Note: $noteText", 24f, baseH - 28f, np)
                }
                doc.finishPage(page)
                FileOutputStream(outFile).use { doc.writeTo(it) }
                doc.close()

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Export Annotated PDF"))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onShowMessage("Export failed: ${e.localizedMessage}")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Top reader bar
        Surface(tonalElevation = 2.dp, color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("pdf_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Page ${currentPage + 1} of $totalPages", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showSearchDialog = true }, modifier = Modifier.testTag("pdf_search_button")) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search inside PDF")
                }
                IconButton(onClick = { onToggleBookmark(currentPage + 1) }, modifier = Modifier.testTag("pdf_bookmark_button")) {
                    Icon(
                        if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = "Bookmark page",
                        tint = if (isBookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(onClick = { onAskAi("$title\n${bodyText.take(2000)}\n$noteText") }, modifier = Modifier.testTag("pdf_ask_ai_button")) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Ask AI about this PDF", tint = MaterialTheme.colorScheme.secondary)
                }
            }
        }

        // Canvas viewer area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = Color.White,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth(zoomScale.coerceIn(0.7f, 1f))
                    .fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (renderedBitmap != null) {
                        Image(
                            bitmap = renderedBitmap!!.asImageBitmap(),
                            contentDescription = "PDF page ${currentPage + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(title, style = MaterialTheme.typography.headlineMedium, color = Color(0xFF0F172A))
                            Text(
                                text = bodyText.ifBlank {
                                    "Tap the download button below to generate and save an offline PDF copy for rendering and annotation."
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color(0xFF1E293B),
                            )
                        }
                    }

                    // Annotation drawing overlay
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(activeTool, selectedColor, strokeThickness) {
                                if (activeTool == AnnotationTool.NONE) return@pointerInput
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                        val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                        if (activeTool == AnnotationTool.ERASER) {
                                            strokes.removeAll { s ->
                                                s.points.any { (px, py) ->
                                                    kotlin.math.hypot((px - nx).toDouble(), (py - ny).toDouble()) < 0.05
                                                }
                                            }
                                        } else {
                                            activeStrokePoints = listOf(nx to ny)
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                        val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                        if (activeTool == AnnotationTool.ERASER) {
                                            strokes.removeAll { s ->
                                                s.points.any { (px, py) ->
                                                    kotlin.math.hypot((px - nx).toDouble(), (py - ny).toDouble()) < 0.05
                                                }
                                            }
                                        } else {
                                            activeStrokePoints = activeStrokePoints + (nx to ny)
                                        }
                                    },
                                    onDragEnd = {
                                        if (activeStrokePoints.size >= 2 && activeTool != AnnotationTool.ERASER) {
                                            strokes.add(
                                                DrawStroke(
                                                    colorArgb = selectedColor.toArgb(),
                                                    widthPx = if (activeTool == AnnotationTool.HIGHLIGHT) strokeThickness * 3f else strokeThickness,
                                                    highlight = activeTool == AnnotationTool.HIGHLIGHT,
                                                    points = activeStrokePoints,
                                                )
                                            )
                                            redoStack.clear()
                                        }
                                        activeStrokePoints = emptyList()
                                    },
                                )
                            }
                    ) {
                        fun drawList(s: DrawStroke) {
                            if (s.points.size < 2) return
                            val path = Path().apply {
                                moveTo(s.points.first().first * size.width, s.points.first().second * size.height)
                                for (i in 1 until s.points.size) {
                                    lineTo(s.points[i].first * size.width, s.points[i].second * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(s.colorArgb).copy(alpha = if (s.highlight) 0.35f else 1f),
                                style = Stroke(width = s.widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                        }
                        strokes.forEach { drawList(it) }
                        if (activeStrokePoints.size >= 2) {
                            drawList(
                                DrawStroke(
                                    colorArgb = selectedColor.toArgb(),
                                    widthPx = if (activeTool == AnnotationTool.HIGHLIGHT) strokeThickness * 3f else strokeThickness,
                                    highlight = activeTool == AnnotationTool.HIGHLIGHT,
                                    points = activeStrokePoints,
                                )
                            )
                        }
                    }

                    if (noteText.isNotBlank()) {
                        Surface(
                            color = Color(0xFFFEF3C7),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .clickable { showNoteDialog = true },
                        ) {
                            Text(
                                text = "Note: $noteText",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF451A03),
                                modifier = Modifier.padding(8.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // Annotation colors & thickness bar (shown only when pen or highlighter active)
        if (activeTool == AnnotationTool.PEN || activeTool == AnnotationTool.HIGHLIGHT) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    palette.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (selectedColor == c) 2.5.dp else 0.dp,
                                    color = if (selectedColor == c) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = c },
                        )
                    }
                    Slider(
                        value = strokeThickness,
                        onValueChange = { strokeThickness = it },
                        valueRange = 3f..16f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Bottom controls bar
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp, modifier = Modifier.navigationBarsPadding()) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { activeTool = if (activeTool == AnnotationTool.PEN) AnnotationTool.NONE else AnnotationTool.PEN }) {
                        Icon(Icons.Rounded.Brush, contentDescription = "Pen tool", tint = if (activeTool == AnnotationTool.PEN) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { activeTool = if (activeTool == AnnotationTool.HIGHLIGHT) AnnotationTool.NONE else AnnotationTool.HIGHLIGHT }) {
                        Icon(Icons.Rounded.Highlight, contentDescription = "Highlight tool", tint = if (activeTool == AnnotationTool.HIGHLIGHT) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { activeTool = if (activeTool == AnnotationTool.ERASER) AnnotationTool.NONE else AnnotationTool.ERASER }) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = "Eraser tool", tint = if (activeTool == AnnotationTool.ERASER) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = {
                        if (strokes.isNotEmpty()) {
                            redoStack.add(strokes.removeAt(strokes.lastIndex))
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = {
                        if (redoStack.isNotEmpty()) {
                            strokes.add(redoStack.removeAt(redoStack.lastIndex))
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { showNoteDialog = true }) {
                        Icon(Icons.Rounded.EditNote, contentDescription = "Add text note")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { if (currentPage > 0) currentPage-- }) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous page")
                    }
                    IconButton(onClick = { zoomScale = (zoomScale - 0.1f).coerceAtLeast(0.7f) }) {
                        Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out")
                    }
                    IconButton(onClick = { zoomScale = (zoomScale + 0.1f).coerceAtMost(1f) }) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in")
                    }
                    IconButton(onClick = { if (currentPage + 1 < totalPages) currentPage++ }) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next page")
                    }
                    IconButton(onClick = { saveCurrentAnnotations() }) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save annotations", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDownloadOffline) {
                        Icon(Icons.Rounded.Download, contentDescription = "Download PDF for offline use")
                    }
                    IconButton(onClick = { exportAnnotatedPdf() }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Export annotated PDF")
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Page ${currentPage + 1} Text Note") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Write a note for this page") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    showNoteDialog = false
                    saveCurrentAnnotations()
                }) { Text("Save Note") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) { Text("Close") }
            },
        )
    }

    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Search Inside Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchTerm,
                        onValueChange = { searchTerm = it },
                        label = { Text("Keyword") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (searchTerm.isNotBlank()) {
                        val found = bodyText.contains(searchTerm, ignoreCase = true) || noteText.contains(searchTerm, ignoreCase = true)
                        Text(
                            text = if (found) "Found '$searchTerm' inside this document." else "No text match found in local buffer (image-only PDF pages require OCR).",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchDialog = false }) { Text("Done") }
            },
        )
    }
}
