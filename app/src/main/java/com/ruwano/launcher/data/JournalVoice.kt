package com.ruwano.launcher.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.ruwano.launcher.core.JournalVoiceName
import java.io.File
import kotlinx.coroutines.flow.update

/**
 * Voice notes of the journal. A note is recorded into one file in Ruwano's private storage, encrypted with the
 * journal's key as soon as the recording stops, and that plain file is deleted. It is played from memory, never
 * written out in the clear again. Nothing is sent anywhere; like the journal, notes are not in Android backups.
 */
object JournalVoice {
    /** Three minutes: a thought said aloud, not a recording of the room. */
    const val MAX_MS = 180_000

    private const val DIR = "journal_voice"
    private const val PLAIN_DIR = "journal_voice_plain"
    private const val RECORDING = "journal_voice_recording.m4a"

    /**
     * Notes stored in this run whose entry may not be saved yet: never swept as left over. A note leaves this set once
     * a saved journal points to it; a note dropped before its entry was saved is removed at the next start.
     */
    private val pending = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private val _lost = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())

    /** Notes whose storing failed in this run: an editor rebuilt since (the phone turned) takes them off its entry. */
    val lost: kotlinx.coroutines.flow.StateFlow<Set<String>> = _lost

    // Notes taken from a recording and waiting to be encrypted: not missing, only not stored yet.
    private val storing = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * True when an entry's note [name] is not stored and never will be: not on the phone and not waiting to be stored
     * (a note restored after Android closed Ruwano before it was encrypted). A file check: cheap, fine on the main thread.
     */
    fun missing(context: Context, name: String): Boolean = name !in storing && !exists(context, name)

    private fun dir(context: Context) = File(context.applicationContext.filesDir, DIR)

    private fun plainDir(context: Context) = File(context.applicationContext.noBackupFilesDir, PLAIN_DIR)

    private fun file(context: Context, name: String): File {
        require(JournalVoiceName.valid(name))
        return File(dir(context), "$name.bin")
    }

    private fun plain(context: Context, name: String): File {
        require(JournalVoiceName.valid(name))
        return File(plainDir(context), "$name.m4a")
    }

    internal fun recording(context: Context) = File(context.applicationContext.noBackupFilesDir, RECORDING)

    /**
     * Moves the finished recording aside as note [name], on the main thread right after it stopped: a new recording
     * started at once never overwrites the one still waiting to be encrypted. False when there is nothing to move.
     */
    fun take(context: Context, name: String): Boolean {
        val target = plain(context, name)
        target.parentFile?.mkdirs()
        val moved = recording(context).renameTo(target)
        if (moved) storing += name
        return moved
    }

    /** Encrypts note [name] taken from a recording, then deletes its plain file. Runs on the journal's thread. */
    fun store(context: Context, name: String): Boolean {
        val source = plain(context, name)
        return try {
            val target = file(context, name)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "$name.tmp")
            java.io.FileOutputStream(tmp).use { out ->
                out.write(JournalStore.encryptBytes(source.readBytes()))
                out.fd.sync()
            }
            java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            pending += name
            true
        } catch (e: Exception) {
            Log.e(TAG, "Voice note could not be stored", e)
            _lost.update { it + name }
            false
        } finally {
            storing -= name
            source.delete()
        }
    }

    /** True when note [name] is stored on the phone. */
    fun exists(context: Context, name: String): Boolean = JournalVoiceName.valid(name) && file(context, name).isFile

    /** The note's sound, decrypted in memory; null when it cannot be read. Runs on the journal's thread. */
    fun read(context: Context, name: String): ByteArray? = try {
        JournalStore.decryptBytes(file(context, name).readBytes())
    } catch (e: Exception) {
        Log.e(TAG, "Voice note could not be read", e)
        null
    }

    /**
     * Deletes every stored note that neither the saved journal ([keep]) nor an entry still being written points to.
     * Called after the journal was written or read, so a note is never removed while an entry still needs it.
     */
    fun removeAllBut(context: Context, keep: Set<String>) {
        pending.removeAll(keep)
        dir(context).listFiles()?.forEach { f ->
            val name = f.name.removeSuffix(".bin")
            if (name !in keep && name !in pending) f.delete()
        }
    }

    /**
     * Deletes sound a crash or a kill left unencrypted: a recording cut off, or one taken but not yet stored. Called
     * once per run, when the journal is first read, before anything can be recorded.
     */
    fun removeLeftoverRecordings(context: Context) {
        recording(context).delete()
        plainDir(context).listFiles()?.forEach { it.delete() }
    }
}

/** Records one voice note into [JournalVoice.recording]. Main thread; one at a time. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null

    // Set when Android ended the recording itself at three minutes: the file is complete even if stop() then throws.
    private var limitReached = false

    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)

    // Held while recording: music in another app pauses instead of playing into the note, and a call ringing takes it.
    private var focus: AudioFocusRequest? = null

    /**
     * Starts recording; false when the microphone could not be opened (busy, or no permission). [onLimit] fires at three
     * minutes. [onInterrupt] fires when a call or another app takes the sound, or the recorder fails: the caller stops,
     * and what was said so far is kept when the file is usable.
     */
    fun start(onLimit: () -> Unit, onInterrupt: () -> Unit): Boolean {
        release()
        val out = JournalVoice.recording(context)
        out.delete()
        limitReached = false
        val r = newRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(SAMPLE_RATE)
            r.setAudioEncodingBitRate(BIT_RATE)
            r.setMaxDuration(JournalVoice.MAX_MS)
            r.setOutputFile(out.absolutePath)
            r.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    limitReached = true
                    onLimit()
                }
            }
            r.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Recording failed: $what/$extra")
                if (recorder === r) onInterrupt()
            }
            r.prepare()
            r.start()
            recorder = r
            takeFocus(r, onInterrupt)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Recording could not start", e)
            r.release()
            out.delete()
            false
        }
    }

    /** Stops; true when a usable recording is in the file. A tap too short to record anything gives false. */
    fun stop(): Boolean {
        val r = recorder ?: return false
        recorder = null
        giveFocus()
        val ok = try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            // Android throws when nothing was recorded yet (a very short tap), and on some phones after it ended the
            // recording itself at the limit: that full note is kept.
            Log.w(TAG, "Recording stopped with an error", e)
            limitReached
        }
        r.release()
        if (!ok) JournalVoice.recording(context).delete()
        return ok
    }

    /** Ends a recording without keeping it: the entry was deleted, or the page closed before it was stopped. */
    fun release() {
        recorder?.let {
            runCatching { it.stop() }
            it.release()
            JournalVoice.recording(context).delete()
        }
        recorder = null
        giveFocus()
    }

    // A refusal (Android gives none during a call) does not stop the recording, as before. Only a loss that lasts or a
    // call ends it; a short sound over it (a notification) does not.
    private fun takeFocus(r: MediaRecorder, onInterrupt: () -> Unit) {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(voiceSound)
            .setOnAudioFocusChangeListener(
                { change ->
                    val lost = change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                    // Only about the recording that asked: a late call never stops a newer one.
                    if (lost && recorder === r) onInterrupt()
                },
                Handler(Looper.getMainLooper()),
            )
            .build()
        focus = request
        audio?.requestAudioFocus(request)
    }

    private fun giveFocus() {
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
    }

    @Suppress("DEPRECATION")
    private fun newRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()

    private companion object {
        const val SAMPLE_RATE = 44_100
        const val BIT_RATE = 64_000
    }
}

/** Plays a decrypted note straight from memory, so the sound is never written to storage in the clear. */
class BytesSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= bytes.size) return -1
        val n = minOf(size.toLong(), bytes.size - position).toInt()
        System.arraycopy(bytes, position.toInt(), buffer, offset, n)
        return n
    }

    override fun getSize(): Long = bytes.size.toLong()

    override fun close() = Unit
}

/** A note is speech played as media: what Android asks of other sound for it ([VoiceFocus]). */
private val voiceSound: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()

/**
 * The sound while a note plays: music or a video playing in another app pauses for it and goes on after, and the
 * note pauses ([onLoss]) when a call or another player takes the sound, instead of both playing at once. Main thread.
 */
class VoiceFocus(context: Context, onLoss: () -> Unit) {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)

    private val listener = AudioManager.OnAudioFocusChangeListener { change ->
        // A short sound over it (a notification) only lowers the note for a moment: Android does that by itself.
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            give()
            onLoss()
        }
    }

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(voiceSound)
        .setOnAudioFocusChangeListener(listener, Handler(Looper.getMainLooper()))
        .build()

    /** Before the note plays. A refusal (Android gives none during a call) does not stop it, as before. */
    fun take() {
        audio?.requestAudioFocus(request)
    }

    /** When it pauses, ends or the player goes: the other app may go on. Fine when not taken. */
    fun give() {
        audio?.abandonAudioFocusRequest(request)
    }
}

/**
 * A player for one note; [onEnd] runs when it finishes, [onError] when it fails while playing (the player is then
 * unusable: the caller releases it and says so). Null when the sound cannot be played.
 */
fun voicePlayer(bytes: ByteArray, onEnd: () -> Unit, onError: () -> Unit): MediaPlayer? {
    val p = MediaPlayer()
    return try {
        p.setAudioAttributes(voiceSound)
        p.setDataSource(BytesSource(bytes))
        p.setOnCompletionListener { onEnd() }
        // Handled here, so Android does not also report it as the note ending.
        p.setOnErrorListener { _, what, extra ->
            Log.e(TAG, "Voice note stopped with an error: $what/$extra")
            onError()
            true
        }
        p.prepare()
        p
    } catch (e: Exception) {
        Log.e(TAG, "Voice note could not be played", e)
        p.release()
        null
    }
}
