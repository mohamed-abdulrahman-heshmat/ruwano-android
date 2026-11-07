package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.ruwano.launcher.core.Clock
import com.ruwano.launcher.core.LockEngine
import com.ruwano.launcher.core.LockState
import com.ruwano.launcher.core.LockStateCodec
import com.ruwano.launcher.core.LockStore

/** Monotonic clock plus a boot identifier. BOOT_COUNT is preferred; the fallback derives a boot time. */
class AndroidClock(private val context: Context) : Clock {
    override fun elapsedMs(): Long = SystemClock.elapsedRealtime()

    override fun bootId(): String {
        val count = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        if (count >= 0) return "bc$count"
        // Fallback: an estimated boot time. If the wall clock is changed this looks like a reboot, which only
        // costs the interval since the last checkpoint (conservative), never extra credit.
        return "bt${(System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 120_000L}"
    }
}

class SharedPrefsLockStore(context: Context) : LockStore {
    private val prefs = context.applicationContext.getSharedPreferences("ruwano_lock", Context.MODE_PRIVATE)

    override fun load(): LockState = LockStateCodec.decode(prefs.getString(KEY, null))

    override fun save(state: LockState) {
        prefs.edit().putString(KEY, LockStateCodec.encode(state)).apply()
    }

    private companion object {
        const val KEY = "state"
    }
}

/** One engine per process, shared by the launcher UI and the background checkpoint worker. */
object LockEngineProvider {
    @Volatile private var instance: LockEngine? = null

    fun get(context: Context): LockEngine {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: LockEngine(
                clock = AndroidClock(context.applicationContext),
                store = SharedPrefsLockStore(context),
            ).also { instance = it }
        }
    }
}
