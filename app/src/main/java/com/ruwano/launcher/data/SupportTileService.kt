package com.ruwano.launcher.data

import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.TileService
import com.ruwano.launcher.MainActivity

/**
 * SU-02: "Urge support" one swipe away from any screen, in the phone's Quick Settings. Ruwano is the home
 * screen, so it never shows its own icon and app shortcuts on that icon would not be reachable. The tile opens
 * Ruwano's Support page; nothing starts by itself there (a break still asks first).
 */
class SupportTileService : TileService() {
    // Below Android 14 the Intent form is the only one there is; 14 and later take the PendingIntent form.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val open = MainActivity.supportIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, REQUEST_CODE, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(open)
        }
    }

    private companion object {
        /**
         * Android tells pending intents apart by their request code and intent, not by extras: with 0, this one and the
         * Protection tile's (Ruwano's Home, also 0) were the same, and each tap rewrote the other's Support flag.
         */
        const val REQUEST_CODE = 1
    }
}

/** A request from the tile to show the Support page, read once by the launcher. */
object SupportRequest {
    val asked = kotlinx.coroutines.flow.MutableStateFlow(false)
}
