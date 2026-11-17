package com.dextral.recorder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dextral.recorder.AppContainer
import com.dextral.recorder.audio.AudioFiles
import com.dextral.recorder.core.Fmt
import com.dextral.recorder.core.RecordingNames
import com.dextral.recorder.core.TrimMath
import com.dextral.recorder.core.TrimRange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimScreen(c: AppContainer, name: String, onBack: () -> Unit, onDone: () -> Unit) {
    val items by c.repo.items.collectAsState()
    val info = items.firstOrNull { it.name == name }
    val duration = info?.durationMs ?: 0L
    var range by remember(duration) { mutableStateOf(0f..duration.toFloat()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var previewing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val player = remember(name) { openPlayer(c.repo.file(name).path) }
    DisposableEffect(player) { onDispose { runCatching { player?.release() } } }

    val r = TrimMath.normalize(range.start.toLong(), range.endInclusive.toLong(), duration)

    // Preview: play from the start marker, stop at the end marker.
    LaunchedEffect(previewing) {
        val p = player ?: return@LaunchedEffect
        if (!previewing || r == null) return@LaunchedEffect
        try {
            p.seekTo(r.startMs.toInt()); p.start()
            while (previewing && p.isPlaying && p.currentPosition < r.endMs) delay(50)
        } finally {
            runCatching { p.pause() } // also runs when the effect is cancelled (Stop, slider drag, Save)
            previewing = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Trim") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(RecordingNames.baseOf(name), style = MaterialTheme.typography.titleMedium)
            if (r == null) {
                Text("This recording is too short to trim.")
            } else {
                RangeSlider(
                    value = range, onValueChange = { range = it; previewing = false },
                    valueRange = 0f..duration.toFloat(), modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Start ${Fmt.duration(r.startMs)}"); Text("Length ${Fmt.duration(r.lengthMs)}"); Text("End ${Fmt.duration(r.endMs)}")
                }
                Text(
                    "The trimmed part is saved as a new recording; the original stays untouched." +
                        if (name.endsWith(".m4a", true)) " M4A is cut without re-encoding, so the cut lands on the nearest audio frame (about 23 ms)." else "",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { previewing = !previewing }, enabled = player != null && !busy) { Text(if (previewing) "Stop preview" else "Preview") }
                    Button(
                        enabled = !busy && !TrimMath.isWhole(r, duration),
                        onClick = {
                            busy = true; previewing = false
                            scope.launch {
                                val ext = RecordingNames.extOf(name)
                                val outName = RecordingNames.unique(RecordingNames.trimBase(RecordingNames.baseOf(name)), ext) { c.repo.exists(it) }
                                val ok = withContext(Dispatchers.IO) { AudioFiles.trim(c.repo.file(name), c.repo.file(outName), r) }
                                withContext(kotlinx.coroutines.NonCancellable) { c.repo.refresh() }
                                busy = false
                                if (ok) onDone() else message = "Trimming failed."
                            }
                        },
                    ) { Text(if (busy) "Saving…" else "Save as new") }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
