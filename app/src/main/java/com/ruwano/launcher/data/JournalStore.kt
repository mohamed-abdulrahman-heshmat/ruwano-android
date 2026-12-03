package com.ruwano.launcher.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.ruwano.launcher.core.Journal
import com.ruwano.launcher.core.JournalCodec
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The journal, encrypted on the phone with a key kept in Android's Keystore (AES-GCM). The key never leaves
 * the Keystore, the file is excluded from backups (allowBackup is off), and nothing is sent anywhere.
 */
object JournalStore {
    private const val FILE = "journal.bin"
    private const val KEY_ALIAS = "ruwano_journal"
    private const val IV_BYTES = 12

    private val _journal = MutableStateFlow(Journal())
    val journal: StateFlow<Journal> = _journal.asStateFlow()

    /** False when the saved file could not be read; the page then says so instead of showing an empty list. */
    private val _readable = MutableStateFlow(true)
    val readable: StateFlow<Boolean> = _readable.asStateFlow()

    /** True once the journal was read (or found absent): until then an empty list is not "no entries yet". */
    private val _loaded = MutableStateFlow(false)
    val loadedState: StateFlow<Boolean> = _loaded.asStateFlow()

    /** True when the file itself is damaged or its key is gone: reading again will not help, a new journal can start. */
    private val _damaged = MutableStateFlow(false)
    val damaged: StateFlow<Boolean> = _damaged.asStateFlow()

    /**
     * Changes that could not be written yet (the Keystore not ready, the disk full). They are kept in memory, in order,
     * and written with the next save or open, so going back never quietly loses what was written.
     */
    private val failed = mutableListOf<(Journal) -> Journal>()
    private val _unsaved = MutableStateFlow(false)
    val unsaved: StateFlow<Boolean> = _unsaved.asStateFlow()

    @Volatile private var loaded = false

    // Unencrypted sound left by a crash is removed once per run, before the first read: never later, when a recording
    // could be in progress.
    private var leftoversRemoved = false

    /**
     * Voice notes and the journal share this thread, so a note is stored before the entry that points to it is saved,
     * and a note is read only after it was stored.
     */
    fun runInOrder(task: () -> Unit) = worker.execute(task)

    /**
     * Reads and writes run here, in order, never on the main thread: Android's Keystore can take a while on some
     * phones, and a save that was queued is never dropped when the page closes.
     */
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "ruwano-journal").apply { isDaemon = true } }

    fun loadAsync(context: Context) {
        val app = context.applicationContext
        worker.execute {
            load(app)
            // Opening the page also writes what could not be saved before.
            if (_unsaved.value) update(app) { it }
        }
    }

    /**
     * For a journal that can never be read again (damaged, or its key gone): the old file and its voice notes are
     * moved aside, never deleted, and an empty journal starts.
     */
    fun startNewAsync(context: Context) {
        val app = context.applicationContext
        worker.execute {
            synchronized(this) {
                if (!_damaged.value) return@execute
                val stamp = System.currentTimeMillis()
                val f = File(app.filesDir, FILE)
                if (f.exists()) f.renameTo(File(app.filesDir, "journal-unreadable-$stamp.bin"))
                val voices = File(app.filesDir, "journal_voice")
                if (voices.exists()) voices.renameTo(File(app.filesDir, "journal_voice-unreadable-$stamp"))
                _journal.value = Journal()
                _damaged.value = false
                _readable.value = true
                loaded = true
                _loaded.value = true
            }
        }
    }

    fun updateAsync(context: Context, change: (Journal) -> Journal) {
        val app = context.applicationContext
        worker.execute { update(app, change) }
    }

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            if (!leftoversRemoved) {
                leftoversRemoved = true
                JournalVoice.removeLeftoverRecordings(context)
            }
            val f = File(context.applicationContext.filesDir, FILE)
            if (f.exists()) {
                try {
                    // Read as it is: an entry is never changed or removed by only opening the page. A note that is
                    // gone says so where it is played.
                    _journal.value = JournalCodec.decode(decrypt(f.readBytes()))
                    _readable.value = true
                    // Notes left by an entry deleted while a save failed, or by a crash before one.
                    JournalVoice.removeAllBut(context, _journal.value.voices())
                } catch (e: javax.crypto.AEADBadTagException) {
                    // The file itself is damaged, or its key is gone. Keep it: never overwrite what could not be read.
                    Log.e(TAG, "Journal could not be read", e)
                    _readable.value = false
                    _damaged.value = true
                } catch (e: Exception) {
                    // Often the Keystore not ready yet (right after a start or an update): not final, so the next
                    // open or save tries again instead of refusing every new entry until a restart.
                    // Never log the journal's content.
                    Log.e(TAG, "Journal could not be read yet", e)
                    _readable.value = false
                    return
                }
            }
            loaded = true
            _loaded.value = true
        }
    }

    @Synchronized
    fun update(context: Context, change: (Journal) -> Journal) {
        load(context)
        // Earlier changes that could not be written go first, in the order they were made.
        val changes = failed.toList() + change
        if (!_readable.value) {
            // Never overwrite a journal that could not be read; the change is kept for the next try.
            keepForLater(change)
            return
        }
        // A note that could not be stored is never pointed to (JournalVoiceRules).
        val changed = changes.fold(_journal.value) { j, c -> c(j) }
        val next = com.ruwano.launcher.core.JournalVoiceRules.withoutMissingVoices(changed, _journal.value) {
            JournalVoice.exists(context, it)
        }
        if (next == _journal.value) {
            failed.clear()
            _unsaved.value = false
            return
        }
        val f = File(context.applicationContext.filesDir, FILE)
        try {
            write(f, next)
            _journal.value = next
            failed.clear()
            _unsaved.value = false
            // A deleted entry, or a voice note recorded again, leaves a file nothing points to: removed here, after
            // the journal that no longer needs it is safely written.
            JournalVoice.removeAllBut(context, next.voices())
        } catch (e: Exception) {
            Log.e(TAG, "Journal could not be saved", e)
            keepForLater(change)
        }
    }

    private fun keepForLater(change: (Journal) -> Journal) {
        failed += change
        _unsaved.value = true
    }

    private fun write(f: File, j: Journal) {
        val tmp = File(f.parentFile, "$FILE.tmp")
        // On the disk before the rename: a power cut never leaves an empty or half-written journal.
        java.io.FileOutputStream(tmp).use { out ->
            out.write(encrypt(JournalCodec.encode(j)))
            out.fd.sync()
        }
        // One atomic step: the old journal is never removed before the new one is in place.
        java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        // A key that exists but cannot be had right now (the Keystore not ready) is an error to try again later: making
        // a new key under the same name would replace it and lose the journal and every voice note for good.
        if (ks.containsAlias(KEY_ALIAS)) {
            return ks.getKey(KEY_ALIAS, null) as? SecretKey ?: throw java.security.KeyStoreException("Journal key not ready")
        }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(text: String): ByteArray = encryptBytes(text.toByteArray(Charsets.UTF_8))

    private fun decrypt(bytes: ByteArray): String = String(decryptBytes(bytes), Charsets.UTF_8)

    /** The journal's own key, for its voice notes too: one key, one place to lose it (uninstalling Ruwano). */
    internal fun encryptBytes(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return c.iv + c.doFinal(plain)
    }

    internal fun decryptBytes(bytes: ByteArray): ByteArray {
        require(bytes.size > IV_BYTES)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        return c.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES)
    }
}
