package com.example.overlay

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.MainActivity
import com.example.R

/**
 * Quick Settings Tile letting users capture the screen immediately when the floating service
 * is running, or jump straight into Lente Texto to start scanning.
 */
class OcrTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    refreshTileState()
  }

  override fun onClick() {
    super.onClick()
    if (FloatingOcrService.isRunning.value) {
      // Collapse panel so the screenshot captures the underlying app cleanly
      val collapseIntent =
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val pending =
          PendingIntent.getActivity(
            this,
            901,
            collapseIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
          )
        startActivityAndCollapse(pending)
      } else {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(collapseIntent)
      }
      // Trigger capture shortly after the quick settings shade begins collapsing
      android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
        { FloatingOcrService.triggerCapture(applicationContext) },
        350L,
      )
    } else {
      val launchIntent =
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val pending =
          PendingIntent.getActivity(
            this,
            902,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
          )
        startActivityAndCollapse(pending)
      } else {
        @Suppress("DEPRECATION")
        startActivityAndCollapse(launchIntent)
      }
    }
    refreshTileState()
  }

  private fun refreshTileState() {
    val tile = qsTile ?: return
    val running = FloatingOcrService.isRunning.value
    tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.label = getString(R.string.tile_label)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      tile.subtitle =
        getString(if (running) R.string.status_active else R.string.status_ready)
    }
    tile.updateTile()
  }
}
