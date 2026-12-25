package com.ruwano.launcher.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.ruwano.launcher.MainActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.core.ProtectionSummary
import com.ruwano.launcher.core.ProtectionSummary.FilterLine

/**
 * Quick Settings button. It shows whether the website filter is running and opens Ruwano when tapped.
 * It never switches anything off: changes stay behind the PIN inside Ruwano.
 */
class ProtectionTileService : TileService() {
    // Latin digits in every language (see LatinDigits). Only the resources: the base context stays Android's.
    private val latinDigits = com.ruwano.launcher.data.LatinDigitsContext.Cache()
    override fun getResources(): android.content.res.Resources = latinDigits.of(baseContext, super.getResources())

    override fun onStartListening() {
        super.onStartListening()
        RuwanoVpnService.askResolverAgain()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = MainActivity.homeIntent(this)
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
        // The same state as inside Ruwano: "on" only when the filter was seen to work.
        val running = VpnStatus.running.value
        val line = ProtectionSummary.filterLine(
            ProtectionSummary.filterStatus(
                wanted = running, running, VpnStatus.hasApps.value, VpnStatus.lookupsReachFilter.value, VpnStatus.resolverReachable.value,
            ),
        )
        val on = line == FilterLine.On
        val words = when (line) {
            FilterLine.On -> R.string.tile_on
            FilterLine.Unsure -> R.string.ready_item_filter_unsure
            FilterLine.Fault -> R.string.ready_item_filter_fault
            FilterLine.Off -> R.string.tile_off
        }
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = getString(words)
        tile.updateTile()
    }
}
