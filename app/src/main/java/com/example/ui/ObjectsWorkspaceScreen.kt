package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.RecorderTelemetry
import com.example.io.PraatPreferences
import com.example.model.FormantObject
import com.example.model.HarmonicityObject
import com.example.model.IntensityObject
import com.example.model.LtasObject
import com.example.model.ManipulationObject
import com.example.model.PitchObject
import com.example.model.PointProcessObject
import com.example.model.PraatObject
import com.example.model.SoundObject
import com.example.model.SpectrogramObject
import com.example.model.SpectrumObject
import com.example.model.TableObject
import com.example.model.TextGridObject
import com.example.ui.theme.LocalAcousticColors
import com.example.ui.theme.PraatMonoStyle
import com.example.viewmodel.ActiveScreen
import com.example.viewmodel.PraatDialogSpec
import com.example.viewmodel.PraatWorkspaceViewModel
import com.example.viewmodel.WorkspaceUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectsWorkspaceScreen(
    uiState: WorkspaceUiState,
    preferences: PraatPreferences,
    recorderTelemetry: RecorderTelemetry,
    isPlaying: Boolean,
    viewModel: PraatWorkspaceViewModel,
    onRequestMicAndOpenRecorder: () -> Unit,
    onOpenFilePicker: () -> Unit,
    onSaveWav: () -> Unit,
    onSaveTextGrid: () -> Unit,
    onSaveTable: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    var newMenuExpanded by remember { mutableStateOf(false) }
    var saveMenuExpanded by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }

    val selectedObjs = remember(uiState.objects, uiState.selectedIds) {
        uiState.objects.filter { it.id in uiState.selectedIds }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Praat Objects",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "${uiState.objects.size} object(s) in workspace",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                actions = {
                    Box {
                        TextButton(
                            onClick = { newMenuExpanded = true },
                            modifier = Modifier.testTag("new_menu_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                        DropdownMenu(expanded = newMenuExpanded, onDismissRequest = { newMenuExpanded = false }) {
                            DropdownMenuItem(
                                text = { Text("Record mono Sound...") },
                                leadingIcon = { Icon(Icons.Default.Mic, contentDescription = null) },
                                onClick = {
                                    newMenuExpanded = false
                                    onRequestMicAndOpenRecorder()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Create Sound from formula...") },
                                leadingIcon = { Icon(Icons.Default.Waves, contentDescription = null) },
                                onClick = {
                                    newMenuExpanded = false
                                    viewModel.openDialog(PraatDialogSpec.CreateFormulaSound)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Create Sound as tone complex...") },
                                leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null) },
                                onClick = {
                                    newMenuExpanded = false
                                    viewModel.openDialog(PraatDialogSpec.CreateToneComplex)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Create Vowel (Formant synth)...") },
                                leadingIcon = { Icon(Icons.Default.Science, contentDescription = null) },
                                onClick = {
                                    newMenuExpanded = false
                                    viewModel.openDialog(PraatDialogSpec.CreateVowel)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Create TextGrid...") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = null) },
                                onClick = {
                                    newMenuExpanded = false
                                    val snd = selectedObjs.filterIsInstance<SoundObject>().firstOrNull()
                                    viewModel.openDialog(
                                        PraatDialogSpec.CreateTextGrid(
                                            targetSoundId = snd?.id,
                                            xmin = snd?.xmin ?: 0.0,
                                            xmax = snd?.xmax ?: 1.0,
                                            defaultName = snd?.name ?: "grid"
                                        )
                                    )
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Load Sample /ɑ i u/ + TextGrid") },
                                onClick = {
                                    newMenuExpanded = false
                                    viewModel.loadSampleUtterance()
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenFilePicker,
                        modifier = Modifier.testTag("open_file_button")
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Open from file")
                    }

                    Box {
                        IconButton(
                            onClick = { saveMenuExpanded = true },
                            enabled = selectedObjs.isNotEmpty(),
                            modifier = Modifier.testTag("save_menu_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = "Save selected")
                        }
                        DropdownMenu(expanded = saveMenuExpanded, onDismissRequest = { saveMenuExpanded = false }) {
                            val hasSound = selectedObjs.any { it is SoundObject }
                            val hasTg = selectedObjs.any { it is TextGridObject }
                            val hasTable = selectedObjs.any { it is TableObject }
                            DropdownMenuItem(
                                text = { Text("Save as WAV file...") },
                                enabled = hasSound,
                                onClick = {
                                    saveMenuExpanded = false
                                    onSaveWav()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save TextGrid as text file...") },
                                enabled = hasTg,
                                onClick = {
                                    saveMenuExpanded = false
                                    onSaveTextGrid()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save Table as TSV...") },
                                enabled = hasTable,
                                onClick = {
                                    saveMenuExpanded = false
                                    onSaveTable()
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.navigateTo(ActiveScreen.SETTINGS) },
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Praat preferences")
                    }
                }
            )
        },
        bottomBar = {
            PraatBottomNavigation(
                current = ActiveScreen.OBJECTS,
                onNavigate = { viewModel.navigateTo(it) }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onRequestMicAndOpenRecorder,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("record_fab")
            ) {
                Icon(Icons.Default.Mic, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Record")
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val isWide = maxWidth >= 720.dp

            Column(Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = uiState.isBusy) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = uiState.busyMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ObjectsListPane(
                            objects = uiState.objects,
                            selectedIds = uiState.selectedIds,
                            multiSelectMode = multiSelectMode,
                            onToggleMultiSelect = { multiSelectMode = !multiSelectMode },
                            onSelectObject = { id -> viewModel.selectObject(id, multiSelectMode) },
                            onLoadSample = { viewModel.loadSampleUtterance() },
                            onRecord = onRequestMicAndOpenRecorder,
                            onOpenFile = onOpenFilePicker,
                            onRemove = { viewModel.removeSelectedObjects() },
                            onCopy = { viewModel.copySelectedObject() },
                            onRename = { obj -> viewModel.openDialog(PraatDialogSpec.RenameObject(obj)) },
                            modifier = Modifier
                                .weight(0.48f)
                                .fillMaxHeight()
                        )
                        ContextualActionPanel(
                            selectedObjects = selectedObjs,
                            isPlaying = isPlaying,
                            viewModel = viewModel,
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ObjectsListPane(
                            objects = uiState.objects,
                            selectedIds = uiState.selectedIds,
                            multiSelectMode = multiSelectMode,
                            onToggleMultiSelect = { multiSelectMode = !multiSelectMode },
                            onSelectObject = { id -> viewModel.selectObject(id, multiSelectMode) },
                            onLoadSample = { viewModel.loadSampleUtterance() },
                            onRecord = onRequestMicAndOpenRecorder,
                            onOpenFile = onOpenFilePicker,
                            onRemove = { viewModel.removeSelectedObjects() },
                            onCopy = { viewModel.copySelectedObject() },
                            onRename = { obj -> viewModel.openDialog(PraatDialogSpec.RenameObject(obj)) },
                            modifier = Modifier
                                .weight(if (selectedObjs.isEmpty()) 1f else 0.44f)
                                .fillMaxWidth()
                        )
                        if (selectedObjs.isNotEmpty()) {
                            ContextualActionPanel(
                                selectedObjects = selectedObjs,
                                isPlaying = isPlaying,
                                viewModel = viewModel,
                                modifier = Modifier
                                    .weight(0.56f)
                                    .fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showRecorderSheet) {
        SoundRecorderSheet(
            telemetry = recorderTelemetry,
            onStart = { sr, stereo -> viewModel.startMicRecording(sr, stereo) },
            onSave = { name, close -> viewModel.saveRecordingToList(name, close) },
            onDismiss = { viewModel.closeRecorderSheet(cancelIfRecording = true) }
        )
    }

    uiState.activeDialog?.let { spec ->
        PraatCommandParameterDialog(
            spec = spec,
            preferences = preferences,
            onDismiss = { viewModel.dismissDialog() },
            viewModel = viewModel
        )
    }
}

@Composable
private fun ObjectsListPane(
    objects: List<PraatObject>,
    selectedIds: Set<String>,
    multiSelectMode: Boolean,
    onToggleMultiSelect: () -> Unit,
    onSelectObject: (String) -> Unit,
    onLoadSample: () -> Unit,
    onRecord: () -> Unit,
    onOpenFile: () -> Unit,
    onRemove: () -> Unit,
    onCopy: () -> Unit,
    onRename: (PraatObject) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Objects", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AssistChip(
                        onClick = onToggleMultiSelect,
                        label = { Text(if (multiSelectMode) "Multi: ON" else "Multi") },
                        modifier = Modifier.testTag("multi_select_chip")
                    )
                    if (selectedIds.size == 1) {
                        val obj = objects.firstOrNull { it.id in selectedIds }
                        if (obj != null) {
                            IconButton(onClick = { onRename(obj) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename")
                            }
                            IconButton(onClick = onCopy) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy")
                            }
                        }
                    }
                    if (selectedIds.isNotEmpty()) {
                        IconButton(onClick = onRemove, modifier = Modifier.testTag("remove_object_button")) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove")
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            if (objects.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Acoustic Phonetics Lab Ready",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Record live speech with your microphone, open a WAV or TextGrid file, or synthesize a test vowel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))
                    FlowRowHorizontalActions(
                        onRecord = onRecord,
                        onOpenFile = onOpenFile,
                        onLoadSample = onLoadSample
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(objects, key = { _, o -> o.id }) { index, obj ->
                        val isSelected = obj.id in selectedIds
                        ObjectListRow(
                            index = index + 1,
                            obj = obj,
                            isSelected = isSelected,
                            onClick = { onSelectObject(obj.id) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowHorizontalActions(
    onRecord: () -> Unit,
    onOpenFile: () -> Unit,
    onLoadSample: () -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(onClick = onRecord, modifier = Modifier.testTag("empty_record_button")) {
            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Record Mic")
        }
        OutlinedButton(onClick = onOpenFile, modifier = Modifier.testTag("empty_open_button")) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Open WAV / TextGrid")
        }
        FilledTonalButton(onClick = onLoadSample, modifier = Modifier.testTag("load_sample_button")) {
            Icon(Icons.Default.Science, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Load /ɑ i u/ Sample")
        }
    }
}

@Composable
private fun ObjectListRow(
    index: Int,
    obj: PraatObject,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val ac = LocalAcousticColors.current
    val badgeColor = when (obj) {
        is SoundObject -> ac.waveform
        is PitchObject -> ac.pitch
        is FormantObject -> ac.formant
        is IntensityObject -> ac.intensity
        is TextGridObject -> ac.tierAccent
        is PointProcessObject -> ac.pulse
        else -> MaterialTheme.colorScheme.primary
    }

    val subtitle = when (obj) {
        is SoundObject -> "${obj.sampleRate} Hz · ${if (obj.numChannels == 1) "Mono" else "Stereo"} · ${String.format(Locale.US, "%.2f s", obj.duration)}"
        is PitchObject -> "${obj.countVoicedFrames()}/${obj.frames.size} voiced · ${obj.pitchFloor.toInt()}–${obj.pitchCeiling.toInt()} Hz"
        is FormantObject -> "${obj.frames.size} frames · ${obj.maxFormants} formants"
        is IntensityObject -> "${obj.valuesDb.size} frames · mean ${String.format(Locale.US, "%.1f dB", obj.mean())}"
        is SpectrogramObject -> "${obj.numTimeFrames}×${obj.numFreqBins} · 0–${obj.maxFreqHz.toInt()} Hz"
        is SpectrumObject -> "${obj.numBins} bins · CoG ${String.format(Locale.US, "%.0f Hz", obj.centerOfGravity())}"
        is LtasObject -> "${obj.energiesDb.size} bands"
        is HarmonicityObject -> "mean HNR ${String.format(Locale.US, "%.1f dB", obj.mean())}"
        is PointProcessObject -> "${obj.points.size} glottal pulses"
        is TextGridObject -> "${obj.tiers.size} tier(s) · ${String.format(Locale.US, "%.2f s", obj.duration)}"
        is ManipulationObject -> "Source: ${obj.sound.name}"
        is TableObject -> "${obj.rows.size} rows × ${obj.columns.size} cols"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("object_row_$index"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$index.",
                style = PraatMonoStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = obj.typeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = obj.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContextualActionPanel(
    selectedObjects: List<PraatObject>,
    isPlaying: Boolean,
    viewModel: PraatWorkspaceViewModel,
    modifier: Modifier = Modifier
) {
    val first = selectedObjects.firstOrNull() ?: return
    val allSounds = selectedObjects.all { it is SoundObject } && selectedObjects.size >= 2

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (selectedObjects.size == 1) "${first.typeLabel}: ${first.name}" else "${selectedObjects.size} objects selected",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Praat Dynamic Menu",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (first is SoundObject || first is TextGridObject || first is ManipulationObject) {
                    Button(
                        onClick = { viewModel.viewAndEditSelected() },
                        modifier = Modifier.testTag("view_and_edit_button")
                    ) {
                        Icon(Icons.Default.Waves, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View & Edit")
                    }
                }
            }

            if (allSounds) {
                ActionGroupHeader("Combine")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { viewModel.concatenateSelectedSounds() }) { Text("Concatenate") }
                    if (selectedObjects.size == 2) {
                        FilledTonalButton(onClick = { viewModel.combineToStereo() }) { Text("Combine to stereo") }
                    }
                }
            }

            when (first) {
                is SoundObject -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.playSelectedSound() },
                            modifier = Modifier.testTag("play_sound_button")
                        ) {
                            Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPlaying) "Stop" else "Play")
                        }
                        OutlinedButton(
                            onClick = {
                                viewModel.queryObjectSummary(first)
                                viewModel.navigateTo(ActiveScreen.INFO)
                            }
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Info")
                        }
                        OutlinedButton(
                            onClick = { viewModel.generateVoiceReport(first) },
                            modifier = Modifier.testTag("voice_report_button")
                        ) {
                            Text("Voice report")
                        }
                    }

                    ActionGroupHeader("Analyse — Periodicity & Formants")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("To Pitch (ac)...", "to_pitch_ac_btn") {
                            viewModel.openDialog(PraatDialogSpec.ToPitch(first, isCrossCorrelation = false))
                        }
                        ActionChipBtn("To Pitch (cc)...", "to_pitch_cc_btn") {
                            viewModel.openDialog(PraatDialogSpec.ToPitch(first, isCrossCorrelation = true))
                        }
                        ActionChipBtn("To Formant (burg)...", "to_formant_btn") {
                            viewModel.openDialog(PraatDialogSpec.ToFormant(first))
                        }
                        ActionChipBtn("To Harmonicity (cc)", "to_hnr_btn") {
                            viewModel.runToHarmonicity(first)
                        }
                        ActionChipBtn("To PointProcess", "to_pp_btn") {
                            viewModel.runToPointProcess(first)
                        }
                    }

                    ActionGroupHeader("Analyse — Spectrum & Intensity")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("To Intensity...", "to_intensity_btn") {
                            viewModel.openDialog(PraatDialogSpec.ToIntensity(first))
                        }
                        ActionChipBtn("To Spectrogram...", "to_spectrogram_btn") {
                            viewModel.openDialog(PraatDialogSpec.ToSpectrogram(first))
                        }
                        ActionChipBtn("To Spectrum", "to_spectrum_btn") {
                            viewModel.runToSpectrum(first)
                        }
                        ActionChipBtn("To Ltas", "to_ltas_btn") {
                            viewModel.runToLtas(first)
                        }
                        ActionChipBtn("To MFCC", "to_mfcc_btn") {
                            viewModel.runToMfccTable(first)
                        }
                    }

                    ActionGroupHeader("Annotate & Manipulate")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("To TextGrid...", "to_textgrid_btn") {
                            viewModel.openDialog(
                                PraatDialogSpec.CreateTextGrid(first.id, first.xmin, first.xmax, first.name)
                            )
                        }
                        ActionChipBtn("To Manipulation...", "to_manip_btn") {
                            viewModel.runToManipulation(first)
                        }
                    }

                    ActionGroupHeader("Modify & Draw")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Scale peak...", "scale_peak_btn") {
                            viewModel.openDialog(PraatDialogSpec.ScalePeak(first))
                        }
                        ActionChipBtn("Formula...", "apply_formula_btn") {
                            viewModel.openDialog(PraatDialogSpec.ApplyFormula(first))
                        }
                        ActionChipBtn("Reverse", "reverse_btn") { viewModel.modifyReverse(first) }
                        ActionChipBtn("Pre-emphasis", "preemph_btn") { viewModel.modifyPreEmphasis(first) }
                        ActionChipBtn("De-emphasis", "deemph_btn") { viewModel.modifyDeEmphasis(first) }
                        ActionChipBtn("Resample...", "resample_btn") {
                            viewModel.openDialog(PraatDialogSpec.Resample(first))
                        }
                        if (first.numChannels > 1) {
                            ActionChipBtn("Convert to mono", "to_mono_btn") { viewModel.modifyConvertToMono(first) }
                        }
                        ActionChipBtn("Draw to Picture", "draw_picture_btn") {
                            viewModel.drawObjectToPicture(first)
                        }
                    }
                }

                is PitchObject -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Query Pitch Summary", "query_pitch_btn") {
                            viewModel.queryObjectSummary(first)
                            viewModel.navigateTo(ActiveScreen.INFO)
                        }
                        ActionChipBtn("Draw...", "draw_pitch_btn") { viewModel.drawObjectToPicture(first, speckle = false) }
                        ActionChipBtn("Speckle...", "speckle_pitch_btn") { viewModel.drawObjectToPicture(first, speckle = true) }
                    }
                }

                is FormantObject -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Query Formants (F1–F4)", "query_formant_btn") {
                            viewModel.queryObjectSummary(first)
                            viewModel.navigateTo(ActiveScreen.INFO)
                        }
                        ActionChipBtn("Speckle to Picture", "speckle_formant_btn") { viewModel.drawObjectToPicture(first, speckle = true) }
                    }
                }

                is IntensityObject -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Query Intensity", "query_int_btn") {
                            viewModel.queryObjectSummary(first)
                            viewModel.navigateTo(ActiveScreen.INFO)
                        }
                        ActionChipBtn("Draw to Picture", "draw_int_btn") { viewModel.drawObjectToPicture(first) }
                    }
                }

                is SpectrumObject -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Inspect Spectrum & Stats", "inspect_spec_btn") {
                            viewModel.queryObjectSummary(first)
                            viewModel.navigateTo(ActiveScreen.INFO)
                        }
                        ActionChipBtn("Draw to Picture", "draw_spec_btn") { viewModel.drawObjectToPicture(first) }
                    }
                }

                is TextGridObject -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Query TextGrid", "query_tg_btn") {
                            viewModel.queryObjectSummary(first)
                            viewModel.navigateTo(ActiveScreen.INFO)
                        }
                        ActionChipBtn("Draw to Picture", "draw_tg_btn") { viewModel.drawObjectToPicture(first) }
                    }
                }

                is ManipulationObject -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionChipBtn("Get resynthesis (overlap-add)", "resynth_btn") {
                            viewModel.publishManipulationResynthesis(first)
                        }
                        ActionChipBtn("Info", "manip_info_btn") {
                            viewModel.queryObjectSummary(first)
                            viewModel.navigateTo(ActiveScreen.INFO)
                        }
                    }
                }

                is TableObject -> {
                    ActionChipBtn("View Table in Info", "view_table_btn") {
                        viewModel.queryObjectSummary(first)
                        viewModel.navigateTo(ActiveScreen.INFO)
                    }
                }

                else -> {
                    ActionChipBtn("Info", "generic_info_btn") {
                        viewModel.queryObjectSummary(first)
                        viewModel.navigateTo(ActiveScreen.INFO)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun ActionChipBtn(label: String, tag: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.testTag(tag)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundRecorderSheet(
    telemetry: RecorderTelemetry,
    onStart: (sampleRate: Int, stereo: Boolean) -> Unit,
    onSave: (name: String, close: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedRate by remember { mutableIntStateOf(44100) }
    var isStereo by remember { mutableStateOf(false) }
    var soundName by remember { mutableStateOf("mic_recording") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("SoundRecorder", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Live Android Microphone Capture",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (telemetry.isClipping) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "CLIPPING",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (telemetry.errorMessage != null) {
                Text(
                    text = telemetry.errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // Live Oscilloscope + VU Meter
            val ac = LocalAcousticColors.current
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.2f s", telemetry.recordedDurationSec),
                            style = PraatMonoStyle,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f dBFS", telemetry.rmsDb),
                            style = PraatMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ac.canvasBackground)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    ) {
                        val midY = size.height / 2f
                        drawLine(ac.gridLine, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1f)
                        val pts = telemetry.liveScopeSamples
                        if (pts.isNotEmpty()) {
                            val path = Path()
                            val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
                            for (i in pts.indices) {
                                val x = i * stepX
                                val y = midY - pts[i] * (size.height * 0.45f)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, ac.waveform, style = Stroke(width = 2.5f))
                        }
                    }

                    // VU Peak bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.outline)
                    ) {
                        val barColor = when {
                            telemetry.isClipping -> MaterialTheme.colorScheme.error
                            telemetry.peakLevel > 0.7f -> ac.intensity
                            else -> ac.playhead
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(telemetry.peakLevel.coerceIn(0f, 1f))
                                .background(barColor)
                        )
                    }
                }
            }

            // Channel & Sample Rate configuration (when idle)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val rates = listOf(16000, 44100, 48000)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    rates.forEachIndexed { idx, r ->
                        SegmentedButton(
                            selected = selectedRate == r,
                            onClick = { if (!telemetry.isRecording) selectedRate = r },
                            enabled = !telemetry.isRecording,
                            shape = SegmentedButtonDefaults.itemShape(idx, rates.size)
                        ) {
                            Text("${r / 1000}k", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !isStereo,
                        onClick = { if (!telemetry.isRecording) isStereo = false },
                        enabled = !telemetry.isRecording,
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Mono", style = MaterialTheme.typography.labelMedium) }
                    SegmentedButton(
                        selected = isStereo,
                        onClick = { if (!telemetry.isRecording) isStereo = true },
                        enabled = !telemetry.isRecording,
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Stereo", style = MaterialTheme.typography.labelMedium) }
                }
            }

            OutlinedTextField(
                value = soundName,
                onValueChange = { soundName = it },
                label = { Text("Sound Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!telemetry.isRecording) {
                    Button(
                        onClick = { onStart(selectedRate, isStereo) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_recording_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Record")
                    }
                } else {
                    Button(
                        onClick = { onSave(soundName, true) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stop_save_recording_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Stop & Save")
                    }
                }
                OutlinedButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun PraatBottomNavigation(
    current: ActiveScreen,
    onNavigate: (ActiveScreen) -> Unit
) {
    NavigationBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        NavigationBarItem(
            selected = current == ActiveScreen.OBJECTS,
            onClick = { onNavigate(ActiveScreen.OBJECTS) },
            icon = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Objects") },
            label = { Text("Objects") }
        )
        NavigationBarItem(
            selected = current == ActiveScreen.PICTURE,
            onClick = { onNavigate(ActiveScreen.PICTURE) },
            icon = { Icon(Icons.Default.Brush, contentDescription = "Picture") },
            label = { Text("Picture") }
        )
        NavigationBarItem(
            selected = current == ActiveScreen.SCRIPT,
            onClick = { onNavigate(ActiveScreen.SCRIPT) },
            icon = { Icon(Icons.Default.Code, contentDescription = "Script") },
            label = { Text("Script") }
        )
        NavigationBarItem(
            selected = current == ActiveScreen.INFO,
            onClick = { onNavigate(ActiveScreen.INFO) },
            icon = { Icon(Icons.Default.Info, contentDescription = "Info") },
            label = { Text("Info") }
        )
    }
}
