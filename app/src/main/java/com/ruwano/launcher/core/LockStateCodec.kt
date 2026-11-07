package com.ruwano.launcher.core

/** Persistence seam for [LockEngine]; the Android implementation lives outside `core`. */
interface LockStore {
    fun load(): LockState
    fun save(state: LockState)
}

/** Plain-text encoding of [LockState] (one `key=value` per line). Unknown keys are ignored. */
object LockStateCodec {
    fun encode(s: LockState): String = buildString {
        s.pinHash?.let { line("pinHash", it) }
        line("fails", s.fails.toString())
        line("lockRemainingMs", s.lockRemainingMs.toString())
        line("lastElapsedMs", s.lastElapsedMs.toString())
        line("bootId", s.bootId)
        s.removal?.let {
            line("removalCredited", it.creditedMs.toString())
            line("removalTotal", it.totalMs.toString())
        }
    }

    private fun StringBuilder.line(k: String, v: String) {
        append(k).append('=').append(v.replace('\n', ' ')).append('\n')
    }

    fun decode(text: String?): LockState {
        if (text.isNullOrBlank()) return LockState()
        val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
        val credited = m["removalCredited"]?.toLongOrNull()
        val total = m["removalTotal"]?.toLongOrNull()
        return LockState(
            pinHash = m["pinHash"]?.takeIf { it.isNotEmpty() },
            fails = m["fails"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            lockRemainingMs = m["lockRemainingMs"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0,
            removal = if (credited != null && total != null && total > 0) RemovalState(credited.coerceIn(0, total), total) else null,
            lastElapsedMs = m["lastElapsedMs"]?.toLongOrNull() ?: 0,
            bootId = m["bootId"] ?: "",
        )
    }
}
