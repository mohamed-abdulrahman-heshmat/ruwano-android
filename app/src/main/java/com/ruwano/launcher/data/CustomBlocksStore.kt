package com.ruwano.launcher.data

import android.content.Context
import com.ruwano.launcher.core.CustomBlocks
import com.ruwano.launcher.core.CustomBlocksCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One shared, saved [CustomBlocks] for the launcher, the website filter and the Settings guard. */
object CustomBlocksStore {
    private const val FILE = "ruwano_blocks"
    private const val KEY = "list"

    @Volatile private var appContext: Context? = null
    private val _blocks = MutableStateFlow(CustomBlocks())
    val blocks: StateFlow<CustomBlocks> = _blocks.asStateFlow()

    fun init(context: Context) {
        if (appContext != null) return
        synchronized(this) {
            if (appContext != null) return
            val app = context.applicationContext
            appContext = app
            _blocks.value = CustomBlocksCodec.decode(app.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
                .prune(WaitClock.now(app))
        }
    }

    /** Removal waits run on the guarded clock: changing the phone's date does not end them. */
    private fun now(): Long = appContext?.let { WaitClock.now(it) } ?: System.currentTimeMillis()

    @Synchronized
    fun update(change: (CustomBlocks) -> CustomBlocks) {
        val next = change(_blocks.value).prune(now())
        if (next == _blocks.value) return
        _blocks.value = next
        appContext?.getSharedPreferences(FILE, Context.MODE_PRIVATE)?.edit()?.putString(KEY, CustomBlocksCodec.encode(next))?.apply()
    }

    fun add(key: String) = update { it.add(key) }

    /** Supervised removes at once (the page is behind the PIN), Test at once, Delay lock waits a day. */
    fun remove(context: Context, key: String) {
        val mode = LockEngineProvider.get(context).mode
        val immediate = com.ruwano.launcher.core.FrictionPolicy.of(com.ruwano.launcher.core.Change.Loosen, mode) !is
            com.ruwano.launcher.core.Friction.Wait
        update { it.remove(key, immediate = immediate, nowMs = WaitClock.now(context)) }
    }

    /** Fast; called for every lookup on the filter's threads. */
    fun closes(context: Context, name: String): Boolean {
        init(context)
        return _blocks.value.closes(name, WaitClock.now(context))
    }

    fun onlineCheck(context: Context): Boolean {
        init(context)
        return _blocks.value.onlineCheck(WaitClock.now(context))
    }

    fun tabsClosed(context: Context): Boolean {
        init(context)
        return _blocks.value.tabsClosed(WaitClock.now(context))
    }
}
