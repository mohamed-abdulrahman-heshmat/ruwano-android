package com.ruwano.launcher.data

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.ruwano.launcher.core.JournalVoiceName
import java.io.File

/**
 * Voice notes of the journal. A note is recorded into one file in Ruwano's private storage, encrypted with the
 * journal's key as soon as the recording stops, and that plain file is deleted. It is played from memory, never
 * written out in the clear again. Nothing is sent anywhere; like the journal, notes are not in Android backups.
 */
object JournalVoice {
    /** Three minutes: a thought said aloud, not a recording of the room. */
    const val MAX_MS = 180_000

    private const val DIR = "journal_voice"
    private const val RECORDING = "journal_voice_recording.m4a"

    private fun dir(context: Context) = File(context.applicationContext.filesDir, DIR)

    private fun file(context: Context, name: String): File {
        require(JournalVoiceName.valid(name))
        return File(dir(context), "$name.bin")
    }

    internal fun recording(context: Context) = File(context.applicationContext.noBackupFilesDir, RECORDING)

    /** Encrypts the finished recording as note [name], then deletes the plain recording. Runs on the journal's thread. */
    fun store(context: Context, name: String): Boolean {
        val plain = recording(context)
        return try {
            val target = file(context, name)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "$name.tmp")
            java.io.FileOutputStream(tmp).use { out ->
                out.write(JournalStore.encryptBytes(plain.readBytes()))
                out.fd.sync()
            }
            java.nio.file.Files.move(tmp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Voice note could not be stored", e)
            false
        } finally {
            plain.delete()
        }
    }

    /** The note's sound, decrypted in memory; null when it cannot be read. Runs on the journal's thread. */
    fun read(context: Context, name: String): ByteArray? = try {
        JournalStore.decryptBytes(file(context, name).readBytes())
    } catch (e: Exception) {
        Log.e(TAG, "Voice note could not be read", e)
        null
    }

    /**
     * Deletes every note the journal no longer points to, and a plain recording left by a crash. Called after the
     * journal was written or read, so a note is never removed while an entry still needs it.
     */
    fun removeAllBut(context: Context, keep: Set<String>) {
        dir(context).listFiles()?.forEach { f ->
            if (f.name.removeSuffix(".bin") !in keep) f.delete()
        }
    }

    fun removeLeftoverRecording(context: Context) {
        recording(context).delete()
    }
}

/** Records one voice note into [JournalVoice.recording]. Main thread; one at a time. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null

    /** Starts recording; false when the microphone could not be opened (busy, or no permission). [onLimit] fires at three minutes. */
    fun start(onLimit: () -> Unit): Boolean {
        release()
        val out = JournalVoice.recording(context)
        out.delete()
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
            r.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) onLimit() }
            r.prepare()
            r.start()
            recorder = r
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
        val ok = try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            // Android throws when nothing was recorded yet (a very short tap).
            Log.w(TAG, "Recording too short to keep", e)
            false
        }
        r.release()
        if (!ok) JournalVoice.recording(context).delete()
        return ok
    }

    fun release() {
        recorder?.let {
            runCatching { it.stop() }
            it.release()
        }
        recorder = null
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

/** A player for one note; [onEnd] runs when it finishes. Null when the sound cannot be played. */
fun voicePlayer(bytes: ByteArray, onEnd: () -> Unit): MediaPlayer? {
    val p = MediaPlayer()
    return try {
        p.setDataSource(BytesSource(bytes))
        p.setOnCompletionListener { onEnd() }
        p.prepare()
        p
    } catch (e: Exception) {
        Log.e(TAG, "Voice note could not be played", e)
        p.release()
        null
    }
}
