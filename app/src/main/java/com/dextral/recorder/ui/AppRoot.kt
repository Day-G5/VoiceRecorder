package com.dextral.recorder.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.dextral.recorder.AppContainer
import com.dextral.recorder.MainActivity
import com.dextral.recorder.ads.BannerAd
import com.dextral.recorder.service.RecorderState

private sealed interface Overlay {
    data class Player(val name: String) : Overlay
    data class Trim(val name: String) : Overlay
}

@Composable
fun AppRoot(c: AppContainer, activity: MainActivity) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var overlay by remember { androidx.compose.runtime.mutableStateOf<Overlay?>(null) }
    val snack = remember { SnackbarHostState() }
    val adsReady by c.ads.ready.collectAsState()
    val adsRemoved by c.billing.adsRemoved.collectAsState()

    LaunchedEffect(Unit) {
        c.repo.refresh()
        RecorderState.events.collect { e ->
            when (e) {
                is RecorderState.Event.Message -> snack.showSnackbar(e.text)
                is RecorderState.Event.Saved -> { c.repo.refresh(); snack.showSnackbar("Saved ${e.name}") }
            }
        }
    }
    LaunchedEffect(Unit) { c.billing.messages.collect { snack.showSnackbar(activity.getString(it)) } }

    BackHandler(enabled = overlay != null) { overlay = null }

    when (val o = overlay) {
        is Overlay.Player -> PlayerScreen(c, o.name, onBack = { overlay = null }, onTrim = { overlay = Overlay.Trim(o.name) })
        is Overlay.Trim -> TrimScreen(c, o.name, onBack = { overlay = Overlay.Player(o.name) }, onDone = { overlay = null })
        null -> Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                Column {
                    if (tab == 1 && adsReady && !adsRemoved) BannerAd()
                    NavigationBar {
                        NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Filled.Mic, null) }, label = { Text("Record") })
                        NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Filled.LibraryMusic, null) }, label = { Text("Recordings") })
                        NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Filled.Settings, null) }, label = { Text("Settings") })
                    }
                }
            },
        ) { pad ->
            Column(Modifier.padding(pad)) {
                when (tab) {
                    0 -> RecordScreen(c, activity)
                    1 -> LibraryScreen(c, activity, onOpen = { overlay = Overlay.Player(it) }, onTrim = { overlay = Overlay.Trim(it) }, snack = snack)
                    else -> SettingsScreen(c, activity)
                }
            }
        }
    }
}
