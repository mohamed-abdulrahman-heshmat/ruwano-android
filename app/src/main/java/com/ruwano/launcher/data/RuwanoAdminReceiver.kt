package com.ruwano.launcher.data

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.ruwano.launcher.R

/** Being an active device admin makes Android disable "Uninstall" for this app until the admin is turned off. */
class RuwanoAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.guard_disable_warning)

    /** Uninstall protection was switched off: say so at once, since Home shows no notices (owner's choice). */
    override fun onDisabled(context: Context, intent: Intent) {
        showGuardOffNotice(context)
    }

    override fun onEnabled(context: Context, intent: Intent) {
        clearGuardOffNotice(context)
    }
}
