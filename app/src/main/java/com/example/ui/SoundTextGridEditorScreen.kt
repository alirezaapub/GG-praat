package com.example.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.io.PraatPreferences
import com.example.io.SpectrogramColormap
import com.example.model.IntervalTier
import com.example.model.PointTier
import com.example.model.SpectrogramObject
import com.example.ui.theme.LocalAcousticColors
import com.example.ui.theme.PraatMonoStyle
import com.example.viewmodel.ActiveScreen
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.PraatWorkspaceViewModel
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private val IPA_SYMBOLS = listOf(
    "ə", "ɪ", "ɛ", "æ", "ɑ", "ɔ", "ʊ", "ʌ", "ɜ", "i", "u", "e", "o",
    "ʃ", "ʒ", "θ", "ð", "ŋ", "ɾ", "ʔ", "ʰ", "ː", "ˈ", "ˌ", "tʃ", "dʒ"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundTextGridEditorScreen(
    editorState: EditorUiState,
    preferences: PraatPreferences,
    isPlaying: Boolean,
    playbackTimeSec: Double?,
    viewModel: PraatWorkspaceViewModel
) {
    BackHandler {
        viewModel.stopPlayback()
        viewModel.navigateTo(ActiveScreen.OBJECTS)
    }

    val sound = editorState.sound
    val textGrid = editorState.textGrid
    val ac = LocalAcousticColors.current
    var menuExpanded by remember { mutableStateOf(false) }
    var showAddTierDialog by remember { mutableStateOf(false) }
    var pinchMode by remember { mutableStateOf(false) }

    val spectrogramBitmap = remember(editorState.spectrogram, preferences.colormap) {
        editorState.spectrogram?.let { buildSpectrogramBitmap(it, preferences.colormap) }
    }

    val cursorF0 = remember(editorState.pitch, editorState.cursorTime) {
        editorState.pitch?.valueAtTime(editorState.cursorTime)
    }
    val cursorF1 = remember(editorState.formant, editorState.cursorTime) {
        editorState.formant?.valueAtTime(1, editorState.cursorTime)
    }
    val cursorF2 = remember(editorState.formant, editorState.cursorTime) {
        editorState.formant?.valueAtTime(2, editorState.cursorTime)
    }
    val cursorDb = remember(editorState.intensity, editorState.cursorTime) {
        editorState.intensity?.valueAtTime(editorState.cursorTime)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.stopPlayback()
                            viewModel.navigateTo(ActiveScreen.OBJECTS)
                        },
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Objects")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = buildString {
                                if (sound != null) append("Sound ${sound.name}")
                                if (sound != null && textGrid != null) append(" + ")
                                if (textGrid != null) append("TextGrid ${textGrid.name}")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val selSpan = editorState.selectionEnd - editorState.selectionStart
                        Text(
                            text = if (selSpan > 1e-4) {
                                String.format(Locale.US, "Sel: %.4f – %.4f s (Δ=%.4f s)", editorState.selectionStart, editorState.selectionEnd, selSpan)
                            } else {
                                String.format(Locale.US, "t=%.4f s | F0=%s | F1=%s F2=%s | %s",
                                    editorState.cursorTime,
                                    cursorF0?.let { String.format(Locale.US, "%.1fHz", it) } ?: "--",
                                    cursorF1?.let { String.format(Locale.US, "%.0f", it) } ?: "--",
                                    cursorF2?.let { String.format(Locale.US, "%.0f", it) } ?: "--",
                                    cursorDb?.let { String.format(Locale.US, "%.1fdB", it) } ?: "--"
                                )
                            },
                            style = PraatMonoStyle,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.editorUndo() },
                        enabled = editorState.undoStack.isNotEmpty()
                    ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
                    IconButton(
                        onClick = { viewModel.editorRedo() },
                        enabled = editorState.redoStack.isNotEmpty()
                    ) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }

                    Box {
                        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.testTag("editor_menu_button")) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Editor commands")
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            if (sound != null) {
                                DropdownMenuItem(
                                    text = { Text("Move cursor to nearest zero crossing") },
                                    onClick = { menuExpanded = false; viewModel.moveCursorToNearestZeroCrossing() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Extract selected sound") },
                                    onClick = { menuExpanded = false; viewModel.editorExtractSelection() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Set selection to zero") },
                                    onClick = { menuExpanded = false; viewModel.editorSetSelectionToZero() }
                                )
                                DropdownMenuItem(
                                    text = { Text("Voice report (visible/selection)") },
                                    onClick = {
                                        menuExpanded = false
                                        val s0 = if (editorState.selectionEnd - editorState.selectionStart > 1e-4) editorState.selectionStart else editorState.viewStart
                                        val s1 = if (editorState.selectionEnd - editorState.selectionStart > 1e-4) editorState.selectionEnd else editorState.viewEnd
                                        viewModel.generateVoiceReport(sound, s0, s1)
                                    }
                                )
                                HorizontalDivider()
                            }
                            if (textGrid != null) {
                                DropdownMenuItem(
                                    text = { Text("Add new tier...") },
                                    onClick = { menuExpanded = false; showAddTierDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove active tier") },
                                    onClick = { menuExpanded = false; viewModel.removeCurrentTierFromEditorTextGrid() }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Overlay & Gesture Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = pinchMode,
                    onClick = { pinchMode = !pinchMode },
                    label = { Text(if (pinchMode) "Gesture: Pan/Zoom" else "Gesture: Select") }
                )
                FilterChip(
                    selected = editorState.showSpectrogram,
                    onClick = { viewModel.toggleOverlay(spectrogram = !editorState.showSpectrogram) },
                    label = { Text("Spectrogram") }
                )
                FilterChip(
                    selected = editorState.showPitch,
                    onClick = { viewModel.toggleOverlay(pitch = !editorState.showPitch) },
                    label = { Text("Pitch") }
                )
                FilterChip(
                    selected = editorState.showFormants,
                    onClick = { viewModel.toggleOverlay(formants = !editorState.showFormants) },
                    label = { Text("Formants") }
                )
                FilterChip(
                    selected = editorState.showIntensity,
                    onClick = { viewModel.toggleOverlay(intensity = !editorState.showIntensity) },
                    label = { Text("Intensity") }
                )
                FilterChip(
                    selected = editorState.showPulses,
                    onClick = { viewModel.toggleOverlay(pulses = !editorState.showPulses) },
                    label = { Text("Pulses") }
                )
            }

            if (editorState.isComputingOverlays) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Main Interactive Acoustic Canvas Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                    .background(ac.canvasBackground)
            ) {
                var canvasWidthPx by remember { mutableStateOf(1f) }
                var dragAnchorTime by remember { mutableStateOf(editorState.cursorTime) }

                val span = (editorState.viewEnd - editorState.viewStart).coerceAtLeast(1e-5)

                fun xToTime(x: Float): Double =
                    (editorState.viewStart + (x / canvasWidthPx.coerceAtLeast(1f)) * span)
                        .coerceIn(editorState.viewStart, editorState.viewEnd)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { canvasWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                        .then(
                            if (pinchMode) {
                                Modifier.pointerInput(editorState.viewStart, editorState.viewEnd) {
                                    detectTransformGestures { centroid, pan, zoom, _ ->
                                        val curSpan = (editorState.viewEnd - editorState.viewStart).coerceAtLeast(0.002)
                                        val fullMin = sound?.xmin ?: textGrid?.xmin ?: 0.0
                                        val fullMax = sound?.xmax ?: textGrid?.xmax ?: 1.0
                                        val fullDur = (fullMax - fullMin).coerceAtLeast(0.002)

                                        val newSpan = (curSpan / zoom).coerceIn(0.004, fullDur)
                                        val pivotFrac = (centroid.x / canvasWidthPx).coerceIn(0f, 1f)
                                        val pivotTime = editorState.viewStart + pivotFrac * curSpan
                                        val panShift = -(pan.x / canvasWidthPx) * newSpan
                                        var nextStart = pivotTime - pivotFrac * newSpan + panShift
                                        nextStart = nextStart.coerceIn(fullMin, fullMax - newSpan)
                                        viewModel.panAndZoomEditor(nextStart, nextStart + newSpan)
                                    }
                                }
                            } else {
                                Modifier
                                    .pointerInput(editorState.viewStart, editorState.viewEnd) {
                                        detectTapGestures(
                                            onTap = { off ->
                                                val t = xToTime(off.x)
                                                viewModel.setEditorCursorOrSelection(t, t)
                                            }
                                        )
                                    }
                                    .pointerInput(editorState.viewStart, editorState.viewEnd) {
                                        detectHorizontalDragGestures(
                                            onDragStart = { off ->
                                                dragAnchorTime = xToTime(off.x)
                                                viewModel.setEditorCursorOrSelection(dragAnchorTime, dragAnchorTime)
                                            },
                                            onHorizontalDrag = { change, _ ->
                                                val curT = xToTime(change.position.x)
                                                viewModel.setEditorCursorOrSelection(dragAnchorTime, curT)
                                            }
                                        )
                                    }
                            }
                        )
                ) {
                    // 1. Waveform Pane
                    if (sound != null) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.28f)
                        ) {
                            val w = size.width
                            val h = size.height
                            drawSelectionAndCursor(w, h, editorState, playbackTimeSec, ac)

                            val samples = sound.monoSamples()
                            val i0 = sound.timeToSampleIndex(editorState.viewStart)
                            val i1 = sound.timeToSampleIndex(editorState.viewEnd)
                            val sampleCount = (i1 - i0 + 1).coerceAtLeast(1)
                            val midY = h / 2f
                            drawLine(ac.gridLine, Offset(0f, midY), Offset(w, midY), 1f)

                            if (samples.isNotEmpty()) {
                                val path = Path()
                                val cols = w.toInt().coerceAtLeast(100)
                                val scaleY = h * 0.44f
                                if (sampleCount <= cols * 2) {
                                    for (idx in i0..i1) {
                                        val t = sound.sampleIndexToTime(idx)
                                        val x = ((t - editorState.viewStart) / span).toFloat() * w
                                        val y = midY - samples[idx] * scaleY
                                        if (idx == i0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(path, ac.waveform, style = Stroke(width = 1.6f))
                                } else {
                                    for (px in 0 until cols) {
                                        val sA = i0 + (px.toLong() * sampleCount / cols).toInt()
                                        val sB = i0 + (((px + 1).toLong() * sampleCount) / cols).toInt().coerceAtMost(sampleCount - 1)
                                        var mn = Float.POSITIVE_INFINITY
                                        var mx = Float.NEGATIVE_INFINITY
                                        for (s in sA..sB) {
                                            val v = samples[s]
                                            if (v < mn) mn = v
                                            if (v > mx) mx = v
                                        }
                                        val x = px.toFloat()
                                        drawLine(ac.waveform, Offset(x, midY - mx * scaleY), Offset(x, midY - mn * scaleY), strokeWidth = 1.2f)
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }

                    // 2. Spectrogram + Pitch/Formants/Intensity/Pulses Pane
                    if (sound != null) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(if (textGrid != null) 0.42f else 0.72f)
                        ) {
                            val w = size.width
                            val h = size.height

                            // Spectrogram bitmap cropped to [viewStart, viewEnd]
                            val spec = editorState.spectrogram
                            if (editorState.showSpectrogram && spectrogramBitmap != null && spec != null) {
                                val srcDur = (spec.xmax - spec.xmin).coerceAtLeast(1e-6)
                                val srcL = (((editorState.viewStart - spec.xmin) / srcDur) * spectrogramBitmap.width).toInt().coerceIn(0, spectrogramBitmap.width - 1)
                                val srcR = (((editorState.viewEnd - spec.xmin) / srcDur) * spectrogramBitmap.width).toInt().coerceIn(srcL + 1, spectrogramBitmap.width)
                                drawImage(
                                    image = spectrogramBitmap.asImageBitmap(),
                                    srcOffset = IntOffset(srcL, 0),
                                    srcSize = IntSize(srcR - srcL, spectrogramBitmap.height),
                                    dstOffset = IntOffset.Zero,
                                    dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1))
                                )
                            }

                            val maxSpecFreq = spec?.maxFreqHz ?: preferences.spectrogramMaxFreqHz

                            // Glottal Pulses
                            val pulses = editorState.pulses
                            if (editorState.showPulses && pulses != null) {
                                for (pt in pulses.points) {
                                    if (pt in editorState.viewStart..editorState.viewEnd) {
                                        val x = ((pt - editorState.viewStart) / span).toFloat() * w
                                        drawLine(ac.pulse.copy(alpha = 0.75f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.4f)
                                    }
                                }
                            }

                            // Formant speckles (F1-F4)
                            val fmt = editorState.formant
                            if (editorState.showFormants && fmt != null) {
                                for (fr in fmt.frames) {
                                    if (fr.time in editorState.viewStart..editorState.viewEnd) {
                                        val x = ((fr.time - editorState.viewStart) / span).toFloat() * w
                                        for (entry in fr.formants) {
                                            if (entry.frequencyHz <= maxSpecFreq) {
                                                val y = h - (entry.frequencyHz / maxSpecFreq).toFloat() * h
                                                drawCircle(ac.formant, radius = 3.2f, center = Offset(x, y))
                                            }
                                        }
                                    }
                                }
                            }

                            // Intensity contour (30..100 dB)
                            val intens = editorState.intensity
                            if (editorState.showIntensity && intens != null) {
                                val path = Path()
                                var started = false
                                for (i in intens.valuesDb.indices) {
                                    val t = intens.x1 + i * intens.dx
                                    if (t in editorState.viewStart..editorState.viewEnd) {
                                        val db = intens.valuesDb[i]
                                        if (db.isFinite()) {
                                            val x = ((t - editorState.viewStart) / span).toFloat() * w
                                            val y = h - (((db - 30.0) / 70.0).toFloat().coerceIn(0f, 1f)) * h
                                            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                                        }
                                    }
                                }
                                if (started) drawPath(path, ac.intensity, style = Stroke(width = 3f))
                            }

                            // Pitch contour (F0)
                            val pitch = editorState.pitch
                            if (editorState.showPitch && pitch != null) {
                                val fSpan = (pitch.pitchCeiling - pitch.pitchFloor).coerceAtLeast(10.0)
                                var prev: Offset? = null
                                for (fr in pitch.frames) {
                                    if (fr.time in editorState.viewStart..editorState.viewEnd) {
                                        if (!fr.isVoiced) {
                                            prev = null
                                            continue
                                        }
                                        val x = ((fr.time - editorState.viewStart) / span).toFloat() * w
                                        val y = h - (((fr.frequencyHz - pitch.pitchFloor) / fSpan).toFloat().coerceIn(0f, 1f)) * h
                                        val pt = Offset(x, y)
                                        prev?.let { drawLine(ac.pitch, it, pt, strokeWidth = 3.5f) }
                                        drawCircle(ac.pitch, radius = 2.5f, center = pt)
                                        prev = pt
                                    }
                                }
                            }

                            drawSelectionAndCursor(w, h, editorState, playbackTimeSec, ac)
                        }
                    }

                    // 3. Stacked TextGrid Tiers
                    if (textGrid != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.30f)
                        ) {
                            textGrid.tiers.forEachIndexed { tierIdx, tier ->
                                val isActiveTier = tierIdx == editorState.activeTierIndex
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .background(if (isActiveTier) ac.tierSurface else ac.canvasBackground)
                                        .pointerInput(tierIdx, editorState.viewStart, editorState.viewEnd, textGrid) {
                                            detectTapGestures(
                                                onTap = { off ->
                                                    val t = xToTime(off.x)
                                                    viewModel.selectEditorTier(tierIdx)
                                                    viewModel.startEditingInterval(tierIdx, t)
                                                },
                                                onDoubleTap = { off ->
                                                    val t = xToTime(off.x)
                                                    viewModel.selectEditorTier(tierIdx)
                                                    viewModel.setEditorCursorOrSelection(t, t)
                                                    viewModel.insertBoundaryAtCursor()
                                                }
                                            )
                                        }
                                ) {
                                    Canvas(Modifier.fillMaxSize()) {
                                        val w = size.width
                                        val h = size.height
                                        drawSelectionAndCursor(w, h, editorState, playbackTimeSec, ac)
                                        val textPaint = android.graphics.Paint().apply {
                                            isAntiAlias = true
                                            color = android.graphics.Color.parseColor("#0F172A")
                                            textSize = 28f
                                            textAlign = android.graphics.Paint.Align.CENTER
                                        }
                                        when (tier) {
                                            is IntervalTier -> {
                                                for (iv in tier.intervals) {
                                                    if (iv.xmax < editorState.viewStart || iv.xmin > editorState.viewEnd) continue
                                                    val x0 = ((iv.xmin.coerceAtLeast(editorState.viewStart) - editorState.viewStart) / span).toFloat() * w
                                                    val x1 = ((iv.xmax.coerceAtMost(editorState.viewEnd) - editorState.viewStart) / span).toFloat() * w
                                                    if (iv.xmax in editorState.viewStart..editorState.viewEnd) {
                                                        drawLine(ac.tierAccent, Offset(x1, 0f), Offset(x1, h), strokeWidth = 2.2f)
                                                        drawCircle(ac.tierAccent, radius = 5f, center = Offset(x1, h / 2f))
                                                    }
                                                    if (iv.text.isNotBlank() && (x1 - x0) > 16f) {
                                                        drawContext.canvas.nativeCanvas.drawText(
                                                            iv.text,
                                                            (x0 + x1) / 2f,
                                                            h * 0.62f,
                                                            textPaint
                                                        )
                                                    }
                                                }
                                            }
                                            is PointTier -> {
                                                for (pt in tier.points) {
                                                    if (pt.time in editorState.viewStart..editorState.viewEnd) {
                                                        val x = ((pt.time - editorState.viewStart) / span).toFloat() * w
                                                        drawLine(ac.tierAccent, Offset(x, 0f), Offset(x, h * 0.4f), strokeWidth = 2.2f)
                                                        drawCircle(ac.tierAccent, radius = 6f, center = Offset(x, h * 0.45f))
                                                        if (pt.mark.isNotBlank()) {
                                                            drawContext.canvas.nativeCanvas.drawText(
                                                                pt.mark,
                                                                x,
                                                                h * 0.82f,
                                                                textPaint
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    // Tier name pill
                                    Surface(
                                        color = if (isActiveTier) ac.tierAccent else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(bottomEnd = 6.dp),
                                        modifier = Modifier.align(Alignment.TopStart)
                                    ) {
                                        Text(
                                            text = tier.name,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isActiveTier) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }

            // Inline TextGrid Interval / Point Label Editor with IPA Keyboard Strip
            AnimatedVisibility(visible = editorState.editingInterval != null || editorState.editingPoint != null) {
                val initialText = remember(editorState.editingInterval, editorState.editingPoint, textGrid) {
                    when {
                        editorState.editingInterval != null && textGrid != null -> {
                            val (tIdx, iIdx) = editorState.editingInterval
                            (textGrid.tiers.getOrNull(tIdx) as? IntervalTier)?.intervals?.getOrNull(iIdx)?.text ?: ""
                        }
                        editorState.editingPoint != null && textGrid != null -> {
                            val (tIdx, pIdx) = editorState.editingPoint
                            (textGrid.tiers.getOrNull(tIdx) as? PointTier)?.points?.getOrNull(pIdx)?.mark ?: ""
                        }
                        else -> ""
                    }
                }
                var labelDraft by remember(initialText, editorState.editingInterval, editorState.editingPoint) {
                    mutableStateOf(initialText)
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = labelDraft,
                                onValueChange = { labelDraft = it },
                                label = { Text("Tier Label / IPA") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("interval_label_input")
                            )
                            Button(
                                onClick = { viewModel.updateIntervalOrPointLabel(labelDraft) },
                                modifier = Modifier.testTag("save_interval_label_btn")
                            ) {
                                Text("Apply")
                            }
                            TextButton(onClick = { viewModel.dismissInlineLabelEditor() }) {
                                Text("Cancel")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IPA_SYMBOLS.forEach { sym ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .clickable { labelDraft += sym }
                                        .padding(1.dp)
                                ) {
                                    Text(
                                        text = sym,
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Praat Zoom, Edit & Playback Control Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Row 1: Zoom & Boundary / Audio Edit Actions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmallToolBtn("all", "zoom_all_btn") { viewModel.zoomEditor("all") }
                        SmallToolBtn("in", "zoom_in_btn") { viewModel.zoomEditor("in") }
                        SmallToolBtn("out", "zoom_out_btn") { viewModel.zoomEditor("out") }
                        SmallToolBtn("sel", "zoom_sel_btn") { viewModel.zoomEditor("sel") }
                        SmallToolBtn("bak", "zoom_bak_btn") { viewModel.zoomEditor("bak") }

                        if (textGrid != null) {
                            Spacer(Modifier.width(4.dp))
                            OutlinedButton(
                                onClick = { viewModel.insertBoundaryAtCursor() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("insert_boundary_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Boundary")
                            }
                            OutlinedButton(
                                onClick = { viewModel.removeBoundaryNearCursor() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("remove_boundary_btn")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Remove")
                            }
                        }

                        if (sound != null) {
                            IconButton(onClick = { viewModel.editorCutSelection() }) {
                                Icon(Icons.Default.ContentCut, contentDescription = "Cut selection")
                            }
                            IconButton(onClick = { viewModel.editorCopySelection() }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy selection")
                            }
                            IconButton(
                                onClick = { viewModel.editorPasteAtCursor() },
                                enabled = editorState.clipboardSound != null
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste at cursor")
                            }
                        }
                    }

                    // Row 2: Praat Playback Bars
                    if (sound != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val hasSel = editorState.selectionEnd - editorState.selectionStart > 1e-4
                            Button(
                                onClick = {
                                    if (isPlaying) viewModel.stopPlayback()
                                    else viewModel.playSoundObject(sound, editorState.viewStart, editorState.viewEnd)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("play_visible_btn"),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isPlaying) "Stop" else "Visible", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (hasSel) viewModel.playSoundObject(sound, editorState.selectionStart, editorState.selectionEnd)
                                },
                                enabled = hasSel,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Text("Selection", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { viewModel.playSoundObject(sound, sound.xmin, sound.xmax) },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Text("Total", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTierDialog) {
        var tierName by remember { mutableStateOf("tier") }
        var isPoint by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddTierDialog = false },
            title = { Text("Add TextGrid Tier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tierName,
                        onValueChange = { tierName = it },
                        label = { Text("Tier name") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isPoint, onCheckedChange = { isPoint = it })
                        Text("Point tier (TextTier) instead of Interval tier")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addTierToEditorTextGrid(tierName, isPoint)
                    showAddTierDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddTierDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SmallToolBtn(label: String, tag: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            style = PraatMonoStyle,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSelectionAndCursor(
    w: Float,
    h: Float,
    editorState: EditorUiState,
    playbackTimeSec: Double?,
    ac: com.example.ui.theme.AcousticColors
) {
    val span = (editorState.viewEnd - editorState.viewStart).coerceAtLeast(1e-6)
    val selSpan = editorState.selectionEnd - editorState.selectionStart
    if (selSpan > 1e-5) {
        val x0 = (((editorState.selectionStart - editorState.viewStart) / span).toFloat() * w).coerceIn(0f, w)
        val x1 = (((editorState.selectionEnd - editorState.viewStart) / span).toFloat() * w).coerceIn(0f, w)
        drawRect(ac.selectionFill, topLeft = Offset(x0, 0f), size = Size(x1 - x0, h))
        drawLine(ac.cursor, Offset(x0, 0f), Offset(x0, h), strokeWidth = 2f)
        drawLine(ac.cursor, Offset(x1, 0f), Offset(x1, h), strokeWidth = 2f)
    } else if (editorState.cursorTime in editorState.viewStart..editorState.viewEnd) {
        val x = ((editorState.cursorTime - editorState.viewStart) / span).toFloat() * w
        drawLine(ac.cursor, Offset(x, 0f), Offset(x, h), strokeWidth = 2.2f)
    }
    if (playbackTimeSec != null && playbackTimeSec in editorState.viewStart..editorState.viewEnd) {
        val px = ((playbackTimeSec - editorState.viewStart) / span).toFloat() * w
        drawLine(ac.playhead, Offset(px, 0f), Offset(px, h), strokeWidth = 3f)
    }
}

private fun buildSpectrogramBitmap(spec: SpectrogramObject, colormap: SpectrogramColormap): Bitmap {
    val w = spec.numTimeFrames.coerceAtLeast(1)
    val h = spec.numFreqBins.coerceAtLeast(1)
    val pixels = IntArray(w * h)
    val floorDb = spec.maxPowerDb - spec.dynamicRangeDb.toFloat()
    val range = spec.dynamicRangeDb.toFloat().coerceAtLeast(1f)

    for (x in 0 until w) {
        val row = spec.powerDb[x]
        for (yBin in 0 until h) {
            val yImg = h - 1 - yBin
            val norm = ((row[yBin] - floorDb) / range).coerceIn(0f, 1f)
            val color = when (colormap) {
                SpectrogramColormap.GRAYSCALE -> {
                    val v = ((1f - norm) * 255f).toInt().coerceIn(0, 255)
                    android.graphics.Color.rgb(v, v, v)
                }
                SpectrogramColormap.VIRIDIS -> viridisColor(norm)
                SpectrogramColormap.MAGMA -> magmaColor(norm)
            }
            pixels[yImg * w + x] = color
        }
    }
    return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
}

private fun viridisColor(t: Float): Int {
    val r = (68 + t * (253 - 68) * t).toInt().coerceIn(0, 255)
    val g = (1 + t * 230).toInt().coerceIn(0, 255)
    val b = (84 + (1f - t) * 100 - t * 47).toInt().coerceIn(0, 255)
    return android.graphics.Color.rgb(r, g, b)
}

private fun magmaColor(t: Float): Int {
    val r = (t * 255f).toInt().coerceIn(0, 255)
    val g = (t * t * 235f).toInt().coerceIn(0, 255)
    val b = ((0.45f * (1f - kotlin.math.abs(t - 0.5f) * 2f) + t * 0.5f) * 220f).toInt().coerceIn(0, 255)
    return android.graphics.Color.rgb(r, g, b)
}
