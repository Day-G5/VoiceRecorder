package com.dextral.recorder.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dextral.recorder.AppContainer
import com.dextral.recorder.MainActivity
import com.dextral.recorder.core.Fmt
import com.dextral.recorder.core.QualityPreset
import com.dextral.recorder.service.RecorderService
import com.dextral.recorder.service.RecorderState
import com.dextral.recorder.service.Status

@Composable
fun RecordScreen(c: AppContainer, activity: MainActivity) {
    val st by RecorderState.state.collectAsState()
    val levels by RecorderState.levels.collectAsState()
    val preset by c.prefs.preset.collectAsState()
    val micDenied by activity.micDenied
    val idle = st.status == Status.IDLE
    val saving = st.status == Status.SAVING

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            Fmt.duration(st.elapsedMs), fontSize = 64.sp, fontFamily = FontFamily.Monospace,
            color = if (st.status == Status.RECORDING) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            when {
                saving -> "Saving…"
                st.status == Status.RECORDING -> "Recording"
                st.status == Status.PAUSED && st.interrupted -> "Paused: interrupted by a call or another app"
                st.status == Status.PAUSED -> "Paused"
                else -> "Ready"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Waveform(levels, active = st.status == Status.RECORDING)

        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (idle) {
                FilledIconButton(onClick = { activity.startRecording() }, modifier = Modifier.size(96.dp)) {
                    Icon(Icons.Filled.FiberManualRecord, "Start recording", Modifier.size(48.dp))
                }
            } else {
                val paused = st.status == Status.PAUSED
                FilledTonalIconButton(
                    onClick = { RecorderService.send(activity, if (paused) RecorderService.ACTION_RESUME else RecorderService.ACTION_PAUSE) },
                    enabled = !saving, modifier = Modifier.size(72.dp),
                ) { Icon(if (paused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (paused) "Resume" else "Pause", Modifier.size(36.dp)) }
                FilledIconButton(
                    onClick = { RecorderService.send(activity, RecorderService.ACTION_STOP) },
                    enabled = !saving, modifier = Modifier.size(96.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) { Icon(Icons.Filled.Stop, "Stop and save", Modifier.size(48.dp)) }
            }
        }

        if (micDenied) {
            Text(
                "Microphone permission is off. Allow it in Android Settings > Apps > Voice Recorder > Permissions to record.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            )
        }

        Text("Quality", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            QualityPreset.entries.forEach { p ->
                FilterChip(
                    selected = (if (idle) preset else st.preset) == p, onClick = { c.prefs.setPreset(p) }, enabled = idle,
                    label = { Text(p.label.replace("M4A ", "").replace(" (lossless)", ""), maxLines = 1) },
                )
            }
        }
        Text(
            when (preset) {
                QualityPreset.WAV -> "WAV: lossless, about 5 MB per minute."
                QualityPreset.AAC_64 -> "M4A 64 kbps: smallest files, fine for speech."
                QualityPreset.AAC_128 -> "M4A 128 kbps: good balance."
                QualityPreset.AAC_256 -> "M4A 256 kbps: best AAC quality."
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Waveform(levels: List<Float>, active: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.surfaceVariant
    Canvas(Modifier.fillMaxWidth().height(96.dp)) {
        val n = RecorderState.MAX_LEVELS
        val slot = size.width / n
        val bar = slot * 0.6f
        val mid = size.height / 2
        val offset = n - levels.size
        for (i in 0 until n) {
            val v = if (i >= offset) levels[i - offset] else 0f
            val h = (v * size.height).coerceAtLeast(4f)
            drawRoundRect(
                color = if (i >= offset && active) color else if (i >= offset) color.copy(alpha = 0.5f) else dim,
                topLeft = Offset(i * slot + (slot - bar) / 2, mid - h / 2), size = Size(bar, h), cornerRadius = CornerRadius(bar / 2),
            )
        }
    }
}
