package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.dsp.SynthesisAndManipulation
import com.example.io.PraatPreferences
import com.example.io.SpectrogramColormap
import com.example.model.PictureRenderer
import com.example.script.PraatScriptEngine
import com.example.ui.theme.LocalAcousticColors
import com.example.ui.theme.PraatMonoStyle
import com.example.viewmodel.ActiveScreen
import com.example.viewmodel.PraatDialogSpec
import com.example.viewmodel.PraatWorkspaceViewModel
import com.example.viewmodel.WorkspaceUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureScreen(
    uiState: WorkspaceUiState,
    viewModel: PraatWorkspaceViewModel,
    onExportPng: () -> Unit,
    onExportPdf: () -> Unit
) {
    BackHandler { viewModel.navigateTo(ActiveScreen.OBJECTS) }
    var showTitleDialog by remember { mutableStateOf(false) }

    val previewBitmap = remember(uiState.pictureCommands) {
        if (uiState.pictureCommands.isEmpty()) null
        else PictureRenderer.renderToBitmap(uiState.pictureCommands, 1280, 800)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                title = { Text("Praat Picture") },
                actions = {
                    TextButton(onClick = { showTitleDialog = true }, enabled = uiState.pictureCommands.isNotEmpty()) {
                        Text("Title")
                    }
                    IconButton(onClick = { viewModel.erasePicture() }, enabled = uiState.pictureCommands.isNotEmpty()) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Erase all")
                    }
                    IconButton(onClick = onExportPng, enabled = uiState.pictureCommands.isNotEmpty()) {
                        Icon(Icons.Default.Save, contentDescription = "Export PNG")
                    }
                    IconButton(onClick = onExportPdf, enabled = uiState.pictureCommands.isNotEmpty()) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF")
                    }
                }
            )
        },
        bottomBar = {
            PraatBottomNavigation(current = ActiveScreen.PICTURE, onNavigate = { viewModel.navigateTo(it) })
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            if (previewBitmap == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Praat Picture Canvas is Empty", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Select a Sound, Pitch, Formant, Intensity, Spectrum, or TextGrid in Objects and tap Draw to Picture, or run a Picture script.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Praat Picture Figure",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showTitleDialog) {
        var title by remember { mutableStateOf("Acoustic Figure") }
        AlertDialog(
            onDismissRequest = { showTitleDialog = false },
            title = { Text("Text top...") },
            text = {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Figure title") }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = { viewModel.addPictureTitle(title); showTitleDialog = false }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showTitleDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptScreen(
    uiState: WorkspaceUiState,
    viewModel: PraatWorkspaceViewModel
) {
    BackHandler { viewModel.navigateTo(ActiveScreen.OBJECTS) }
    var templatesExpanded by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                title = { Text("Praat Script Editor") },
                actions = {
                    Box {
                        TextButton(onClick = { templatesExpanded = true }) { Text("Templates") }
                        DropdownMenu(expanded = templatesExpanded, onDismissRequest = { templatesExpanded = false }) {
                            PraatScriptEngine.TEMPLATES.forEach { tpl ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(tpl.title, style = MaterialTheme.typography.titleSmall)
                                            Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    },
                                    onClick = {
                                        templatesExpanded = false
                                        viewModel.updateScriptCode(tpl.code)
                                    }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { viewModel.runCurrentScript() },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("run_script_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run")
                    }
                }
            )
        },
        bottomBar = {
            PraatBottomNavigation(current = ActiveScreen.SCRIPT, onNavigate = { viewModel.navigateTo(it) })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = uiState.scriptCode,
                onValueChange = { viewModel.updateScriptCode(it) },
                textStyle = PraatMonoStyle,
                label = { Text("Praat Script (.praat)") },
                modifier = Modifier
                    .weight(0.62f)
                    .fillMaxWidth()
                    .testTag("script_code_input")
            )
            Surface(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.padding(10.dp)) {
                    Text("Praat Info Output", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = uiState.infoText,
                        style = PraatMonoStyle,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoScreen(
    uiState: WorkspaceUiState,
    viewModel: PraatWorkspaceViewModel,
    onSaveInfo: () -> Unit
) {
    BackHandler { viewModel.navigateTo(ActiveScreen.OBJECTS) }
    val clipboard = LocalClipboardManager.current
    val ac = LocalAcousticColors.current

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                title = { Text("Praat Info & Inspector") },
                actions = {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(uiState.infoText))
                        viewModel.showMessage("Copied Info to clipboard")
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                    }
                    IconButton(onClick = onSaveInfo) {
                        Icon(Icons.Default.Save, contentDescription = "Save")
                    }
                    TextButton(onClick = { viewModel.clearInfo() }) { Text("Clear") }
                }
            )
        },
        bottomBar = {
            PraatBottomNavigation(current = ActiveScreen.INFO, onNavigate = { viewModel.navigateTo(it) })
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            uiState.inspectSpectrum?.let { spec ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Spectrum Slice: ${spec.name}", style = MaterialTheme.typography.titleSmall)
                        Text(
                            String.format(Locale.US, "CoG=%.1f Hz · SD=%.1f Hz · Skew=%.2f", spec.centerOfGravity(), spec.stdDev(), spec.skewness()),
                            style = PraatMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(ac.canvasBackground)
                        ) {
                            val maxF = minOf(spec.xmax, 8000.0).coerceAtLeast(500.0)
                            val path = Path()
                            var started = false
                            for (i in 0 until spec.numBins) {
                                val f = i * spec.df
                                if (f > maxF) break
                                val db = spec.binDb(i).coerceIn(-100.0, 20.0)
                                val x = (f / maxF).toFloat() * size.width
                                val y = size.height - (((db + 100.0) / 120.0).toFloat()) * size.height
                                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                            }
                            drawPath(path, ac.waveform, style = Stroke(width = 2f))
                        }
                    }
                }
            }

            uiState.inspectTable?.let { tbl ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        Modifier
                            .padding(12.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Table: ${tbl.name} (${tbl.rows.size} rows)", style = MaterialTheme.typography.titleSmall)
                        Text(tbl.columns.joinToString(" | "), style = PraatMonoStyle, color = MaterialTheme.colorScheme.primary)
                        HorizontalDivider()
                        tbl.rows.take(40).forEach { r ->
                            Text(r.joinToString(" | "), style = PraatMonoStyle)
                        }
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = uiState.infoText.ifBlank { "(Info window is empty)" },
                    style = PraatMonoStyle,
                    modifier = Modifier
                        .padding(14.dp)
                        .testTag("praat_info_text")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: PraatPreferences,
    viewModel: PraatWorkspaceViewModel
) {
    BackHandler { viewModel.navigateTo(ActiveScreen.OBJECTS) }

    var pitchFloor by remember(preferences.pitchFloorHz) { mutableStateOf(preferences.pitchFloorHz.toString()) }
    var pitchCeiling by remember(preferences.pitchCeilingHz) { mutableStateOf(preferences.pitchCeilingHz.toString()) }
    var maxFormants by remember(preferences.maxFormants) { mutableStateOf(preferences.maxFormants.toString()) }
    var maxFormantHz by remember(preferences.maxFormantHz) { mutableStateOf(preferences.maxFormantHz.toString()) }
    var specMaxFreq by remember(preferences.spectrogramMaxFreqHz) { mutableStateOf(preferences.spectrogramMaxFreqHz.toString()) }
    var specDynRange by remember(preferences.spectrogramDynamicRangeDb) { mutableStateOf(preferences.spectrogramDynamicRangeDb.toString()) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateTo(ActiveScreen.OBJECTS) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Praat Analysis Preferences") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Dark Studio Mode", style = MaterialTheme.typography.titleSmall)
                        Text("Switch between Light Scientific and Dark Studio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = preferences.darkTheme,
                        onCheckedChange = { dark -> viewModel.updatePreferences { it.copy(darkTheme = dark) } }
                    )
                }
            }

            Text("Spectrogram Colormap", style = MaterialTheme.typography.titleSmall)
            val maps = SpectrogramColormap.entries
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                maps.forEachIndexed { idx, cmap ->
                    SegmentedButton(
                        selected = preferences.colormap == cmap,
                        onClick = { viewModel.updatePreferences { it.copy(colormap = cmap) } },
                        shape = SegmentedButtonDefaults.itemShape(idx, maps.size)
                    ) { Text(cmap.name.lowercase().replaceFirstChar { it.uppercase() }) }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = pitchFloor, onValueChange = { pitchFloor = it }, label = { Text("Pitch floor (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = pitchCeiling, onValueChange = { pitchCeiling = it }, label = { Text("Pitch ceiling (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = maxFormants, onValueChange = { maxFormants = it }, label = { Text("Max formants") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = maxFormantHz, onValueChange = { maxFormantHz = it }, label = { Text("Formant ceiling (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = specMaxFreq, onValueChange = { specMaxFreq = it }, label = { Text("Spectrogram max Hz") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = specDynRange, onValueChange = { specDynRange = it }, label = { Text("Dynamic range (dB)") }, modifier = Modifier.weight(1f), singleLine = true)
            }

            Button(
                onClick = {
                    viewModel.updatePreferences { cur ->
                        cur.copy(
                            pitchFloorHz = pitchFloor.toDoubleOrNull() ?: cur.pitchFloorHz,
                            pitchCeilingHz = pitchCeiling.toDoubleOrNull() ?: cur.pitchCeilingHz,
                            maxFormants = maxFormants.toIntOrNull() ?: cur.maxFormants,
                            maxFormantHz = maxFormantHz.toDoubleOrNull() ?: cur.maxFormantHz,
                            spectrogramMaxFreqHz = specMaxFreq.toDoubleOrNull() ?: cur.spectrogramMaxFreqHz,
                            spectrogramDynamicRangeDb = specDynRange.toDoubleOrNull() ?: cur.spectrogramDynamicRangeDb
                        )
                    }
                    viewModel.showMessage("Preferences saved")
                    viewModel.navigateTo(ActiveScreen.OBJECTS)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Defaults")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PraatCommandParameterDialog(
    spec: PraatDialogSpec,
    preferences: PraatPreferences,
    onDismiss: () -> Unit,
    viewModel: PraatWorkspaceViewModel
) {
    when (spec) {
        is PraatDialogSpec.CreateFormulaSound -> {
            var name by remember { mutableStateOf("sine_440") }
            var endTime by remember { mutableStateOf("1.0") }
            var sr by remember { mutableStateOf("44100") }
            var formula by remember { mutableStateOf("0.5 * sin(2 * pi * 440 * x)") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Create Sound from formula...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = endTime, onValueChange = { endTime = it }, label = { Text("End time (s)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = sr, onValueChange = { sr = it }, label = { Text("Sampling freq (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        OutlinedTextField(value = formula, onValueChange = { formula = it }, label = { Text("Formula") })
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.createSoundFromFormula(name, 1, 0.0, endTime.toDoubleOrNull() ?: 1.0, sr.toIntOrNull() ?: 44100, formula)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.CreateToneComplex -> {
            var name by remember { mutableStateOf("toneComplex") }
            var f0 by remember { mutableStateOf("100") }
            var step by remember { mutableStateOf("100") }
            var maxF by remember { mutableStateOf("4000") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Create Sound as tone complex...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = f0, onValueChange = { f0 = it }, label = { Text("First freq (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = step, onValueChange = { step = it }, label = { Text("Step (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        OutlinedTextField(value = maxF, onValueChange = { maxF = it }, label = { Text("Max freq (Hz)") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.createToneComplex(name, 0.0, 1.0, 44100, f0.toDoubleOrNull() ?: 100.0, step.toDoubleOrNull() ?: 100.0, maxF.toDoubleOrNull() ?: 4000.0)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.CreateVowel -> {
            var preset by remember { mutableStateOf(SynthesisAndManipulation.STANDARD_VOWELS.first()) }
            var f0Start by remember { mutableStateOf("135") }
            var f0End by remember { mutableStateOf("110") }
            var dur by remember { mutableStateOf("0.6") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Create Vowel (Formant Synth)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SynthesisAndManipulation.STANDARD_VOWELS.forEach { v ->
                                OutlinedButton(
                                    onClick = { preset = v },
                                    border = if (preset == v) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                                ) { Text(v.ipa) }
                            }
                        }
                        Text("Selected: /${preset.ipa}/ (F1=${preset.f1.toInt()}, F2=${preset.f2.toInt()}, F3=${preset.f3.toInt()} Hz)", style = PraatMonoStyle)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = f0Start, onValueChange = { f0Start = it }, label = { Text("F0 start") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = f0End, onValueChange = { f0End = it }, label = { Text("F0 end") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = dur, onValueChange = { dur = it }, label = { Text("Dur (s)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.createVowel("vowel_${preset.ipa}", f0Start.toDoubleOrNull() ?: 135.0, f0End.toDoubleOrNull() ?: 110.0, preset.f1, preset.f2, preset.f3, dur.toDoubleOrNull() ?: 0.6)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.CreateTextGrid -> {
            var name by remember { mutableStateOf(spec.defaultName) }
            var tiers by remember { mutableStateOf("Mary John bell") }
            var pointTiers by remember { mutableStateOf("bell") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("To TextGrid...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                        OutlinedTextField(value = tiers, onValueChange = { tiers = it }, label = { Text("All tier names (space-separated)") })
                        OutlinedTextField(value = pointTiers, onValueChange = { pointTiers = it }, label = { Text("Which of these are point tiers?") })
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val tList = tiers.split(" ").filter { it.isNotBlank() }
                        val pSet = pointTiers.split(" ").filter { it.isNotBlank() }.toSet()
                        viewModel.createTextGrid(name, spec.xmin, spec.xmax, tList, pSet)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.ToPitch -> {
            var timeStep by remember { mutableStateOf("0.0") }
            var floor by remember { mutableStateOf(preferences.pitchFloorHz.toString()) }
            var ceiling by remember { mutableStateOf(preferences.pitchCeilingHz.toString()) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(if (spec.isCrossCorrelation) "To Pitch (cc)..." else "To Pitch (ac)...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = timeStep, onValueChange = { timeStep = it }, label = { Text("Time step (s) (0.0 = auto)") }, singleLine = true)
                        OutlinedTextField(value = floor, onValueChange = { floor = it }, label = { Text("Pitch floor (Hz)") }, singleLine = true)
                        OutlinedTextField(value = ceiling, onValueChange = { ceiling = it }, label = { Text("Pitch ceiling (Hz)") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.runToPitch(spec.sound, timeStep.toDoubleOrNull() ?: 0.0, floor.toDoubleOrNull() ?: 75.0, ceiling.toDoubleOrNull() ?: 600.0, spec.isCrossCorrelation)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.ToFormant -> {
            var timeStep by remember { mutableStateOf("0.0") }
            var maxF by remember { mutableStateOf(preferences.maxFormants.toString()) }
            var maxHz by remember { mutableStateOf(preferences.maxFormantHz.toString()) }
            var winLen by remember { mutableStateOf("0.025") }
            var preEmph by remember { mutableStateOf("50.0") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("To Formant (burg)...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = timeStep, onValueChange = { timeStep = it }, label = { Text("Time step (s) (0.0 = auto)") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = maxF, onValueChange = { maxF = it }, label = { Text("Max formants") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = maxHz, onValueChange = { maxHz = it }, label = { Text("Ceiling (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = winLen, onValueChange = { winLen = it }, label = { Text("Window len (s)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = preEmph, onValueChange = { preEmph = it }, label = { Text("Pre-emphasis (Hz)") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.runToFormant(spec.sound, timeStep.toDoubleOrNull() ?: 0.0, maxF.toIntOrNull() ?: 5, maxHz.toDoubleOrNull() ?: 5500.0, winLen.toDoubleOrNull() ?: 0.025, preEmph.toDoubleOrNull() ?: 50.0)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.ToIntensity -> {
            var minPitch by remember { mutableStateOf("100.0") }
            var timeStep by remember { mutableStateOf("0.0") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("To Intensity...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = minPitch, onValueChange = { minPitch = it }, label = { Text("Minimum pitch (Hz)") }, singleLine = true)
                        OutlinedTextField(value = timeStep, onValueChange = { timeStep = it }, label = { Text("Time step (s) (0.0 = auto)") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.runToIntensity(spec.sound, minPitch.toDoubleOrNull() ?: 100.0, timeStep.toDoubleOrNull() ?: 0.0) }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.ToSpectrogram -> {
            var winLen by remember { mutableStateOf(preferences.spectrogramWindowLengthSec.toString()) }
            var maxFreq by remember { mutableStateOf(preferences.spectrogramMaxFreqHz.toString()) }
            var timeStep by remember { mutableStateOf("0.002") }
            var dynRange by remember { mutableStateOf(preferences.spectrogramDynamicRangeDb.toString()) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("To Spectrogram...") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = winLen, onValueChange = { winLen = it }, label = { Text("Window length (s)") }, singleLine = true)
                        OutlinedTextField(value = maxFreq, onValueChange = { maxFreq = it }, label = { Text("Maximum frequency (Hz)") }, singleLine = true)
                        OutlinedTextField(value = timeStep, onValueChange = { timeStep = it }, label = { Text("Time step (s)") }, singleLine = true)
                        OutlinedTextField(value = dynRange, onValueChange = { dynRange = it }, label = { Text("Dynamic range (dB)") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        viewModel.runToSpectrogram(spec.sound, winLen.toDoubleOrNull() ?: 0.005, maxFreq.toDoubleOrNull() ?: 5000.0, timeStep.toDoubleOrNull() ?: 0.002, dynRange.toDoubleOrNull() ?: 70.0)
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.ScalePeak -> {
            var peak by remember { mutableStateOf("0.99") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Scale peak...") },
                text = { OutlinedTextField(value = peak, onValueChange = { peak = it }, label = { Text("New maximum amplitude") }, singleLine = true) },
                confirmButton = { Button(onClick = { viewModel.applyScalePeak(spec.sound, peak.toFloatOrNull() ?: 0.99f) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.ApplyFormula -> {
            var formula by remember { mutableStateOf("self * 0.5") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Sound: Formula...") },
                text = { OutlinedTextField(value = formula, onValueChange = { formula = it }, label = { Text("Formula (use self, x, pi)") }) },
                confirmButton = { Button(onClick = { viewModel.applyFormulaToSound(spec.sound, formula) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.Resample -> {
            var rate by remember { mutableStateOf("16000") }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Resample...") },
                text = { OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("New sampling frequency (Hz)") }, singleLine = true) },
                confirmButton = { Button(onClick = { viewModel.applyResample(spec.sound, rate.toIntOrNull() ?: 16000) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }

        is PraatDialogSpec.RenameObject -> {
            var newName by remember { mutableStateOf(spec.obj.name) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Rename ${spec.obj.typeLabel}") },
                text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("New name") }, singleLine = true) },
                confirmButton = { Button(onClick = { viewModel.renameObject(spec.obj, newName) }) { Text("OK") } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
            )
        }
    }
}
