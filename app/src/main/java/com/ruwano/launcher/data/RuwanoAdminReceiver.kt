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
        AdminOff.record(context, System.currentTimeMillis())
        ActivityStore.record(context, com.ruwano.launcher.core.ActivityKind.GuardOff)
        showGuardOffNotice(context)
    }

    override fun onEnabled(context: Context, intent: Intent) {
        // Back on after it was turned off: the log says so. Turned on for the first time at setup, nothing to say.
        if (AdminOff.at(context) != null) ActivityStore.record(context, com.ruwano.launcher.core.ActivityKind.GuardOn)
        AdminOff.record(context, null)
        clearGuardOffNotice(context)
    }
}

/**
 * When uninstall protection was last turned off in Android settings (audit G8). The notice can be swiped away;
 * this record stays until protection is on again, so Protection can say what happened and when.
 */
object AdminOff {
    private const val FILE = "ruwano_events"
    private const val KEY = "adminOffAt"

    fun record(context: Context, atMs: Long?) {
        runCatching {
            val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            if (atMs == null) p.remove(KEY) else p.putLong(KEY, atMs)
            p.commit()
        }
    }

    fun at(context: Context): Long? = runCatching {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY, 0L).takeIf { it > 0L }
    }.getOrNull()
}
