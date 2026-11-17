package com.dextral.recorder.ui

import android.media.MediaPlayer
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dextral.recorder.AppContainer
import com.dextral.recorder.core.Fmt
import com.dextral.recorder.core.RecordingNames
import kotlinx.coroutines.delay

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** Opens a prepared MediaPlayer for [path], or null if the file cannot be played. */
fun openPlayer(path: String): MediaPlayer? = runCatching {
    MediaPlayer().apply { setDataSource(path); prepare() }
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(c: AppContainer, name: String, onBack: () -> Unit, onTrim: () -> Unit) {
    val ctx = LocalContext.current
    val file = remember(name) { c.repo.file(name) }
    val player = remember(name) { openPlayer(file.path) }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    var seeking by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    val duration = remember(player) { player?.duration ?: 0 }
    val items by c.repo.items.collectAsState()

    DisposableEffect(player) {
        player?.setOnCompletionListener { playing = false; pos = duration }
        player?.setOnErrorListener { _, _, _ -> playing = false; true }
        onDispose { runCatching { player?.release() } }
    }
    // No service backs playback, so stop when the app leaves the screen.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, player) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP && playing) {
                runCatching { player?.pause() }
                playing = false
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(playing, player) {
        while (playing && player != null) {
            if (!seeking) runCatching { pos = player.currentPosition }
            delay(200)
        }
    }

    fun applySpeed() {
        // Setting playback params on a paused MediaPlayer can start it, so only touch it while playing.
        if (player != null && playing && Build.VERSION.SDK_INT >= 23) {
            runCatching { player.playbackParams = player.playbackParams.setSpeed(speed) }
        }
    }
    fun togglePlay() {
        val p = player ?: return
        if (playing) { p.pause(); playing = false } else {
            if (pos >= duration - 50) { p.seekTo(0); pos = 0 }
            p.start(); playing = true; applySpeed()
        }
    }
    fun skip(ms: Int) {
        val p = player ?: return
        val t = (p.currentPosition + ms).coerceIn(0, duration)
        p.seekTo(t); pos = t
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(RecordingNames.baseOf(name), maxLines = 1) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                IconButton(onClick = onTrim) { Icon(Icons.Filled.ContentCut, "Trim") }
                IconButton(onClick = { items.firstOrNull { it.name == name }?.let { shareRecording(ctx, c, it) } }) { Icon(Icons.Filled.Share, "Share") }
            },
        )
        if (player == null) {
            Text("This file cannot be played.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
            return@Column
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Slider(
                value = pos.toFloat(), onValueChange = { seeking = true; pos = it.toInt() },
                onValueChangeFinished = { player.seekTo(pos); seeking = false },
                valueRange = 0f..duration.toFloat().coerceAtLeast(1f), modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(Fmt.duration(pos.toLong())); Text(Fmt.duration(duration.toLong()))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { skip(-10_000) }, Modifier.size(56.dp)) { Icon(Icons.Filled.Replay10, "Back 10 seconds", Modifier.size(36.dp)) }
                FilledIconButton(onClick = ::togglePlay, Modifier.size(80.dp)) {
                    Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", Modifier.size(44.dp))
                }
                IconButton(onClick = { skip(10_000) }, Modifier.size(56.dp)) { Icon(Icons.Filled.Forward10, "Forward 10 seconds", Modifier.size(36.dp)) }
            }
            Text("Speed", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SPEEDS.forEach { s ->
                    FilterChip(selected = speed == s, onClick = { speed = s; applySpeed() }, label = { Text("${s}x".replace(".0x", "x")) })
                }
            }
        }
    }
}
