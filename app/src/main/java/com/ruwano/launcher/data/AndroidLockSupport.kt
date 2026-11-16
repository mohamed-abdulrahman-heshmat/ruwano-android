package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.ruwano.launcher.core.Clock
import com.ruwano.launcher.core.LockEngine
import com.ruwano.launcher.core.LockState
import com.ruwano.launcher.core.LockStateCodec
import com.ruwano.launcher.core.LockStore
import com.ruwano.launcher.core.Mode
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Monotonic clock plus a boot identifier. BOOT_COUNT is preferred; the fallback derives a boot time. */
class AndroidClock(private val context: Context) : Clock {
    override fun elapsedMs(): Long = SystemClock.elapsedRealtime()

    override fun bootId(): String {
        bootCount?.let { return it }
        val count = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        // A process never outlives a restart of the phone, so the count is read once. It is asked every
        // second while the app is open and on every window change, and each read is a call into Android.
        if (count >= 0) return "bc$count".also { bootCount = it }
        // Fallback: an estimated boot time. If the wall clock is changed this looks like a reboot, which only
        // costs the interval since the last checkpoint (conservative), never extra credit.
        return "bt${(System.currentTimeMillis() - SystemClock.elapsedRealtime()) / 120_000L}"
    }

    private companion object {
        @Volatile var bootCount: String? = null
    }
}

class SharedPrefsLockStore(context: Context) : LockStore {
    private val prefs = context.applicationContext.getSharedPreferences("ruwano_lock", Context.MODE_PRIVATE)

    /**
     * If the saved value exists but cannot be read, protection stays on (Guardian). An absent key is first run.
     */
    override fun load(): LockState = try {
        LockStateCodec.decode(prefs.getString(KEY, null))
    } catch (e: RuntimeException) {
        Log.e(TAG, "Protection state unreadable; staying protective", e)
        if (prefs.contains(KEY)) LockState(mode = Mode.Guardian) else LockState()
    }

    override fun save(state: LockState, durable: Boolean): Boolean {
        val edit = prefs.edit().putString(KEY, LockStateCodec.encode(state))
        return if (durable) {
            edit.commit()
        } else {
            edit.apply()
            true
        }
    }

    private companion object {
        const val KEY = "state"
    }
}

/** One engine per process, shared by the launcher UI and the background checkpoint worker. */
object LockEngineProvider {
    @Volatile private var instance: LockEngine? = null
    private val executor: ExecutorService by lazy { Executors.newSingleThreadExecutor() }

    /**
     * Checkpoint off the calling thread: the engine lock can be held during PBKDF2, so the main thread
     * (for example from `onStop`) must not wait for it. Loading the engine also happens on the executor.
     */
    fun checkpointAsync(context: Context) {
        val app = context.applicationContext
        executor.execute { get(app).checkpoint() }
    }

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
