package ai.nima.realestate

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SpeechPlayer(private val context: Context) {
    private var player: MediaPlayer? = null
    private var file: File? = null
    fun play(audio: SpeechAudio, done: () -> Unit, failed: () -> Unit) {
        stop()
        val bytes = if (audio.bytes.size >= 12 && String(audio.bytes, 0, 4, Charsets.US_ASCII) == "RIFF") audio.bytes else {
            require(audio.mime.contains("L16", true) || audio.mime.contains("pcm", true)) { "فرمت صدا پشتیبانی نمی‌شود." }
            val rate = Regex("rate=(\\d+)").find(audio.mime)?.groupValues?.get(1)?.toInt() ?: 24000
            wav(audio.bytes, rate)
        }
        val output = File.createTempFile("nima_voice_", ".wav", context.cacheDir)
        output.writeBytes(bytes); file = output
        val media = MediaPlayer(); player = media
        media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        media.setDataSource(output.absolutePath)
        media.setOnPreparedListener { if (player === it) it.start() }
        media.setOnCompletionListener { if (player === it) { stop(); done() } }
        media.setOnErrorListener { _, _, _ -> stop(); failed(); true }
        media.prepareAsync()
    }
    fun stop() { player?.let { runCatching { it.stop() }; it.release() }; player = null; file?.delete(); file = null }
    companion object {
        fun wav(pcm: ByteArray, rate: Int): ByteArray {
            val buffer = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
            buffer.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size).put(pcm)
            return buffer.array()
        }
    }
}
