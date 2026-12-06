package dev.sevenmod.higurashi.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import dev.sevenmod.higurashi.io.GameVfs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AudioEngine(
    private val context: Context,
    private val vfs: GameVfs,
    private val scope: CoroutineScope
) {
    private val bgm = HashMap<Int, MediaPlayer>()
    private val se = HashMap<Int, MediaPlayer>()
    private val voice = HashMap<Int, MediaPlayer>()

    var masterVolume: Float = 1f
    var bgmVolume: Float = 0.65f
    var seVolume: Float = 0.8f
    var voiceVolume: Float = 1f

    private fun bank(kind: String) = when (kind) {
        "bgm" -> bgm
        "se" -> se
        else -> voice
    }

    private fun gain(kind: String) = masterVolume * when (kind) {
        "bgm" -> bgmVolume
        "se" -> seVolume
        else -> voiceVolume
    }

    fun play(kind: String, channel: Int, name: String, volume: Int, loop: Boolean) {
        val key = vfs.findAudio(kind, name) ?: return
        val uri = vfs.uriOf(key) ?: return
        stop(kind, channel)
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val path = vfs.pathOf(key)
            if (path != null) mp.setDataSource(path) else mp.setDataSource(context, uri)
            mp.isLooping = loop
            val v = (volume.coerceIn(0, 256) / 256f) * gain(kind)
            mp.setVolume(v, v)
            mp.setOnCompletionListener { player ->
                if (!loop) {
                    try { player.release() } catch (t: Throwable) {}
                    bank(kind).remove(channel)
                }
            }
            mp.setOnErrorListener { _, _, _ -> true }
            mp.prepare()
            mp.start()
            bank(kind)[channel] = mp
        } catch (t: Throwable) {
            // missing or unreadable audio, keep the story running
        }
    }

    fun isPlaying(kind: String, channel: Int): Boolean =
        try { bank(kind)[channel]?.isPlaying == true } catch (t: Throwable) { false }

    fun stop(kind: String, channel: Int) {
        val mp = bank(kind).remove(channel) ?: return
        try { mp.stop() } catch (t: Throwable) {}
        try { mp.release() } catch (t: Throwable) {}
    }

    fun fadeOut(kind: String, channel: Int, ms: Int) {
        val mp = bank(kind)[channel] ?: return
        if (ms <= 0) { stop(kind, channel); return }
        scope.launch {
            val steps = (ms / 40).coerceIn(1, 200)
            val start = gain(kind)
            for (s in steps downTo 0) {
                val v = start * (s.toFloat() / steps)
                try { mp.setVolume(v, v) } catch (t: Throwable) { return@launch }
                delay(40)
            }
            stop(kind, channel)
        }
    }

    fun applyVolumes() {
        for ((kind, map) in listOf("bgm" to bgm, "se" to se, "voice" to voice)) {
            val v = gain(kind)
            for (mp in map.values) {
                try { mp.setVolume(v, v) } catch (t: Throwable) {}
            }
        }
    }

    fun pauseAll() {
        for (map in listOf(bgm, se, voice)) for (mp in map.values) {
            try { if (mp.isPlaying) mp.pause() } catch (t: Throwable) {}
        }
    }

    fun resumeAll() {
        for (mp in bgm.values) { try { mp.start() } catch (t: Throwable) {} }
    }

    fun releaseAll() {
        for (map in listOf(bgm, se, voice)) {
            for (mp in map.values) {
                try { mp.stop() } catch (t: Throwable) {}
                try { mp.release() } catch (t: Throwable) {}
            }
            map.clear()
        }
    }
}
