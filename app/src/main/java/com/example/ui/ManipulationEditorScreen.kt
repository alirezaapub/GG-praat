package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ManipulationObject
import com.example.model.TimeValuePoint
import com.example.ui.theme.LocalAcousticColors
import com.example.ui.theme.PraatMonoStyle
import com.example.viewmodel.ActiveScreen
import com.example.viewmodel.PraatWorkspaceViewModel
import java.util.Locale
import kotlin.math.pow

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManipulationEditorScreen(
    manipulation: ManipulationObject?,
    viewModel: PraatWorkspaceViewModel
) {
    BackHandler {
        viewModel.navigateTo(ActiveScreen.OBJECTS)
    }

    if (manipulation == null) {
        viewModel.navigateTo(ActiveScreen.OBJECTS)
        return
    }

    val ac = LocalAcousticColors.current
    var durationScale by remember(manipulation.id) {
        mutableDoubleStateOf(manipulation.durationPoints.firstOrNull()?.value ?: 1.0)
    }
    var canvasW by remember { mutableDoubleStateOf(1.0) }
    var canvasH by remember { mutableDoubleStateOf(1.0) }

    fun shiftSemitones(st: Double) {
        val ratio = 2.0.pow(st / 12.0)
        val updated = manipulation.copy(
            pitchPoints = manipulation.pitchPoints.map {
                it.copy(value = (it.value * ratio).coerceIn(manipulation.pitchFloor, manipulation.pitchCeiling))
            }
        )
        viewModel.updateManipulation(updated)
    }

    fun flattenPitch() {
        if (manipulation.pitchPoints.isEmpty()) return
        val meanF0 = manipulation.pitchPoints.map { it.value }.average()
        val updated = manipulation.copy(
            pitchPoints = manipulation.pitchPoints.map { it.copy(value = meanF0) }
        )
        viewModel.updateManipulation(updated)
    }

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
                title = {
                    Column {
                        Text("Manipulation: ${manipulation.name}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${manipulation.pitchPoints.size} pitch pts · duration ×${String.format(Locale.US, "%.2f", durationScale)}",
                            style = PraatMonoStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Tap anywhere on the PitchTier canvas to add or adjust a target F0 control point.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
                color = ac.canvasBackground
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged {
                            canvasW = it.width.toDouble().coerceAtLeast(1.0)
                            canvasH = it.height.toDouble().coerceAtLeast(1.0)
                        }
                        .pointerInput(manipulation) {
                            detectTapGestures { off ->
                                val spanT = manipulation.duration.coerceAtLeast(1e-4)
                                val t = manipulation.xmin + (off.x / canvasW) * spanT
                                val fSpan = manipulation.pitchCeiling - manipulation.pitchFloor
                                val f = (manipulation.pitchCeiling - (off.y / canvasH) * fSpan)
                                    .coerceIn(manipulation.pitchFloor, manipulation.pitchCeiling)
                                val nextPts = (manipulation.pitchPoints.filterNot {
                                    kotlin.math.abs(it.time - t) < spanT * 0.025
                                } + TimeValuePoint(t, f)).sortedBy { it.time }
                                viewModel.updateManipulation(manipulation.copy(pitchPoints = nextPts))
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val spanT = manipulation.duration.coerceAtLeast(1e-4)
                    val fSpan = (manipulation.pitchCeiling - manipulation.pitchFloor).coerceAtLeast(10.0)

                    // Grid lines
                    for (g in 1..4) {
                        val y = h * g / 5f
                        drawLine(ac.gridLine, Offset(0f, y), Offset(w, y), 1f)
                    }

                    // Pulses
                    for (pt in manipulation.pulses.points) {
                        val x = ((pt - manipulation.xmin) / spanT).toFloat() * w
                        drawLine(ac.pulse.copy(alpha = 0.25f), Offset(x, 0f), Offset(x, h), 1f)
                    }

                    // PitchTier curve
                    val pts = manipulation.pitchPoints.sortedBy { it.time }
                    var prev: Offset? = null
                    for (p in pts) {
                        val x = ((p.time - manipulation.xmin) / spanT).toFloat() * w
                        val y = h - (((p.value - manipulation.pitchFloor) / fSpan).toFloat().coerceIn(0f, 1f)) * h
                        val cur = Offset(x, y)
                        prev?.let { drawLine(ac.pitch, it, cur, strokeWidth = 3f) }
                        drawCircle(ac.pitch, radius = 6f, center = cur)
                        prev = cur
                    }
                }
            }

            // PitchTier & DurationTier controls
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("PitchTier & DurationTier Controls", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { shiftSemitones(-2.0) }) { Text("-2 st") }
                        OutlinedButton(onClick = { shiftSemitones(-1.0) }) { Text("-1 st") }
                        OutlinedButton(onClick = { shiftSemitones(1.0) }) { Text("+1 st") }
                        OutlinedButton(onClick = { shiftSemitones(2.0) }) { Text("+2 st") }
                        OutlinedButton(onClick = { flattenPitch() }) { Text("Stylize / Flatten") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Duration ×${String.format(Locale.US, "%.2f", durationScale)}", style = PraatMonoStyle, modifier = Modifier.width(120.dp))
                        Slider(
                            value = durationScale.toFloat(),
                            onValueChange = { v ->
                                durationScale = v.toDouble()
                                viewModel.updateManipulation(
                                    manipulation.copy(
                                        durationPoints = listOf(
                                            TimeValuePoint(manipulation.xmin, durationScale),
                                            TimeValuePoint(manipulation.xmax, durationScale)
                                        )
                                    )
                                )
                            },
                            valueRange = 0.5f..2.0f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.playSoundObject(manipulation.sound) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Play Original")
                        }
                        Button(
                            onClick = { viewModel.publishManipulationResynthesis(manipulation) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("publish_resynthesis_btn")
                        ) {
                            Icon(Icons.Default.Publish, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Publish (OLA)")
                        }
                    }
                }
            }
        }
    }
}
