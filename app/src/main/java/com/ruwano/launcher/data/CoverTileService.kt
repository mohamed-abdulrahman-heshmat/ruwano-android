package com.ruwano.launcher.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ruwano.launcher.CoverResumeActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.data.screen.ScreenCoverService

/**
 * Quick Settings button for the screen cover: one tap turns it on ([CoverResumeActivity]: Ruwano's notice, then
 * Android's prompt), with the choices already saved. It never turns the cover off, so it needs no PIN in any mode,
 * like the cover's "off" notices (owner, 2026-12-13). "On" only from [ScreenCoverService.running], a real check.
 */
class CoverTileService : TileService() {
    private val latinDigits = LatinDigitsContext.Cache()
    override fun getResources(): android.content.res.Resources = latinDigits.of(baseContext, super.getResources())

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        // Already on: nothing to do, and nothing here can turn it off.
        if (ScreenCoverService.running.value) {
            android.widget.Toast.makeText(this, R.string.cover_tile_already, android.widget.Toast.LENGTH_SHORT).show()
            return refresh()
        }
        // Android's prompt does not show over the lock screen: unlock first.
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = CoverResumeActivity.intent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = ScreenCoverService.running.value
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.cover_tile_label)
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = getString(if (on) R.string.cover_tile_on else R.string.cover_tile_off)
        tile.updateTile()
    }

    companion object {
        /** The cover started or stopped: Android asks the tile again, so it never shows an old state. */
        fun changed(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, CoverTileService::class.java)) }
        }
    }
}
