package com.ruwano.launcher.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ruwano.launcher.CoverOffActivity
import com.ruwano.launcher.CoverResumeActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.data.screen.ScreenCoverService

/**
 * Quick Settings button for the screen cover, a switch: a tap turns it on ([CoverResumeActivity]: Ruwano's notice, then
 * Android's prompt), with the choices already saved, and needs no PIN (owner, 2026-12-13). A tap while it runs turns
 * it off at the switch's price ([CoverOffActivity]: the PIN in Guardian mode, at once in the trial; owner, 2026-12-13,
 * "close it from where I opened it"). "On" only from [ScreenCoverService.running], a real check.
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
        val intent = if (ScreenCoverService.running.value) CoverOffActivity.intent(this) else CoverResumeActivity.intent(this)
        // Android's prompt does not show over the lock screen, and turning off is not done from it either: unlock first.
        if (isLocked) unlockAndRun { open(intent) } else open(intent)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(intent: android.content.Intent) {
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
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = getString(if (on) R.string.cover_tile_on_hint else R.string.cover_tile_off)
        tile.updateTile()
    }

    companion object {
        /** The cover started or stopped: Android asks the tile again, so it never shows an old state. */
        fun changed(context: Context) {
            runCatching { requestListeningState(context, ComponentName(context, CoverTileService::class.java)) }
        }
    }
}
