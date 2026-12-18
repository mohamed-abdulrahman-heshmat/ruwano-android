package com.ruwano.launcher.data

import android.content.Context
import com.ruwano.launcher.core.PersonalNote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The note on the "Not available" page ([PersonalNote]). Kept in a file of its own: it is free text, and the app
 * choices are saved one setting per line. Stays on the phone and out of Android backups, like every other choice.
 */
object NoteStore {
    private const val FILE = "ruwano_note"
    private const val KEY = "note"

    @Volatile private var loaded = false
    private val _note = MutableStateFlow<PersonalNote?>(null)

    /** Read on first use; the page that shows the note calls [init] first. */
    val note: StateFlow<PersonalNote?> = _note.asStateFlow()

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _note.value = runCatching {
                PersonalNote.decode(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
            }.getOrNull()
            loaded = true
        }
    }

    /**
     * Saves [text] as the note, or removes it when blank. Returns false when it could not be saved. One save at a time:
     * two quick saves could otherwise publish in the other order than they were written, and the page would show a
     * note that is not the one on the phone.
     */
    @Synchronized
    fun save(context: Context, text: String, byGuardian: Boolean): Boolean {
        init(context)
        val clean = PersonalNote.clean(text)
        val next = if (clean.isEmpty()) null else PersonalNote(clean, byGuardian)
        val sp = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val saved = runCatching {
            val encoded = PersonalNote.encode(next)
            (if (encoded == null) sp.edit().remove(KEY) else sp.edit().putString(KEY, encoded)).commit()
        }.getOrDefault(false)
        if (saved) _note.value = next
        return saved
    }
}
