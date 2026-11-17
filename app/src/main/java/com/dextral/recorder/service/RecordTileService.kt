package com.dextral.recorder.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dextral.recorder.MainActivity

/**
 * Quick-settings tile. Starting the microphone needs the app in the foreground on Android 12+, so an idle tap opens the
 * app with a "start recording" action (which also handles the permission prompt); a tap while recording stops it.
 */
class RecordTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply {
            state = if (RecorderState.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (RecorderState.isActive) "Stop recording" else "Record"
            updateTile()
        }
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        if (RecorderState.isActive) {
            RecorderService.send(this, RecorderService.ACTION_STOP)
            return
        }
        val intent = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_START_RECORDING)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
