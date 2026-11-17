package com.dextral.recorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dextral.recorder.service.RecorderService
import com.dextral.recorder.service.RecorderState
import com.dextral.recorder.ui.AppRoot
import com.dextral.recorder.ui.RecorderTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    /** Set when the user declined the microphone permission; the record screen explains how to fix it. */
    val micDenied = mutableStateOf(false)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.RECORD_AUDIO] == true || hasMic()
        micDenied.value = !granted
        if (granted && !RecorderState.isActive) RecorderService.start(this, container.prefs.preset.value)
    }

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private fun hasMic() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Starts recording, asking for the microphone (and, on Android 13+, notification) permission first if needed. */
    fun startRecording() {
        if (RecorderState.isActive) return
        if (hasMic()) {
            micDenied.value = false
            RecorderService.start(this, container.prefs.preset.value)
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val wanted = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissions.launch(wanted.toTypedArray())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as RecorderApp).container
        container.billing.start()
        container.ads.start(this)

        // Interstitial: only while this screen is visible and idle, after a recording was saved (the policy counts them).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                RecorderState.events.collect { e ->
                    if (e is RecorderState.Event.Saved) container.ads.maybeShowInterstitial(this@MainActivity, RecorderState.isActive)
                }
            }
        }
        handle(intent)
        setContent {
            RecorderTheme { Surface(Modifier_fill) { AppRoot(container, this@MainActivity) } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action == ACTION_START_RECORDING) {
            intent.action = null // do not restart on rotation or re-delivery
            startRecording()
        }
    }

    companion object {
        const val ACTION_START_RECORDING = "com.dextral.recorder.START_RECORDING"
    }
}

private val Modifier_fill = androidx.compose.ui.Modifier.fillMaxSize()
