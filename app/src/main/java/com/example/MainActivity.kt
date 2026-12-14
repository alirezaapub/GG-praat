package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.SoundObject
import com.example.model.TableObject
import com.example.model.TextGridObject
import com.example.ui.InfoScreen
import com.example.ui.ManipulationEditorScreen
import com.example.ui.ObjectsWorkspaceScreen
import com.example.ui.PictureScreen
import com.example.ui.ScriptScreen
import com.example.ui.SettingsScreen
import com.example.ui.SoundTextGridEditorScreen
import com.example.ui.theme.PraatStudioTheme
import com.example.viewmodel.ActiveScreen
import com.example.viewmodel.PraatWorkspaceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: PraatWorkspaceViewModel = viewModel()
            val workspaceState by viewModel.workspace.collectAsStateWithLifecycle()
            val editorState by viewModel.editor.collectAsStateWithLifecycle()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val recorderTelemetry by viewModel.recorderTelemetry.collectAsStateWithLifecycle()
            val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
            val playbackTime by viewModel.playbackTimeSec.collectAsStateWithLifecycle()
            val context = LocalContext.current

            val micPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.openRecorderSheet()
                } else {
                    viewModel.showMessage("Microphone permission denied. Enable RECORD_AUDIO in Settings to record.")
                }
            }

            val openFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri?.let { viewModel.importFileFromUri(context, it) }
            }

            val saveWavLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("audio/wav")
            ) { uri ->
                uri?.let { viewModel.exportSelectedWav(context, it) }
            }

            val saveTextGridLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/plain")
            ) { uri ->
                uri?.let { viewModel.exportSelectedTextGrid(context, it) }
            }

            val saveInfoLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/plain")
            ) { uri ->
                uri?.let { viewModel.exportInfoText(context, it) }
            }

            val savePngLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("image/png")
            ) { uri ->
                uri?.let { viewModel.exportPicturePng(context, it) }
            }

            val savePdfLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/pdf")
            ) { uri ->
                uri?.let { viewModel.exportPicturePdf(context, it) }
            }

            fun requestMicAndOpenRecorder() {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPerm) {
                    viewModel.openRecorderSheet()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            PraatStudioTheme(darkTheme = preferences.darkTheme) {
                when (workspaceState.activeScreen) {
                    ActiveScreen.OBJECTS -> {
                        ObjectsWorkspaceScreen(
                            uiState = workspaceState,
                            preferences = preferences,
                            recorderTelemetry = recorderTelemetry,
                            isPlaying = isPlaying,
                            viewModel = viewModel,
                            onRequestMicAndOpenRecorder = ::requestMicAndOpenRecorder,
                            onOpenFilePicker = { openFileLauncher.launch(arrayOf("*/*")) },
                            onSaveWav = {
                                val snd = viewModel.selectedObjects().filterIsInstance<SoundObject>().firstOrNull()
                                saveWavLauncher.launch("${snd?.name ?: "sound"}.wav")
                            },
                            onSaveTextGrid = {
                                val tg = viewModel.selectedObjects().filterIsInstance<TextGridObject>().firstOrNull()
                                saveTextGridLauncher.launch("${tg?.name ?: "grid"}.TextGrid")
                            },
                            onSaveTable = {
                                val tbl = viewModel.selectedObjects().filterIsInstance<TableObject>().firstOrNull()
                                saveInfoLauncher.launch("${tbl?.name ?: "table"}.tsv")
                            }
                        )
                    }
                    ActiveScreen.EDITOR -> {
                        SoundTextGridEditorScreen(
                            editorState = editorState,
                            preferences = preferences,
                            isPlaying = isPlaying,
                            playbackTimeSec = playbackTime,
                            viewModel = viewModel
                        )
                    }
                    ActiveScreen.MANIPULATION_EDITOR -> {
                        ManipulationEditorScreen(
                            manipulation = viewModel.activeManipulation(),
                            viewModel = viewModel
                        )
                    }
                    ActiveScreen.PICTURE -> {
                        PictureScreen(
                            uiState = workspaceState,
                            viewModel = viewModel,
                            onExportPng = { savePngLauncher.launch("praat_figure.png") },
                            onExportPdf = { savePdfLauncher.launch("praat_figure.pdf") }
                        )
                    }
                    ActiveScreen.SCRIPT -> {
                        ScriptScreen(
                            uiState = workspaceState,
                            viewModel = viewModel
                        )
                    }
                    ActiveScreen.INFO -> {
                        InfoScreen(
                            uiState = workspaceState,
                            viewModel = viewModel,
                            onSaveInfo = { saveInfoLauncher.launch("praat_info.txt") }
                        )
                    }
                    ActiveScreen.SETTINGS -> {
                        SettingsScreen(
                            preferences = preferences,
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }
}
