package app.replayclips

import android.media.MediaCodec
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** Accessed by capture callbacks. Export only reads the files pinned by its snapshot. */
internal class ReplayBuffer(private val directory: File, private val windowUs: Long) {
    data class Sample(val file: File, val offset: Long, val size: Int, val time: Long, val flags: Int, val audio: Boolean) {
        val key get() = flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
    }

    private val video = ArrayDeque<Sample>()
    private val audio = ArrayDeque<Sample>()
    private val files = ArrayDeque<File>()
    private var stream: RandomAccessFile? = null
    private var chunk: File? = null
    private var number = 0
    private var held = emptySet<File>()
    private val transfer = ByteArray(64 * 1024)

    fun add(data: ByteBuffer, size: Int, time: Long, flags: Int, isAudio: Boolean) {
        if (!isAudio && video.isEmpty() && flags and MediaCodec.BUFFER_FLAG_KEY_FRAME == 0) return
        if (isAudio && (video.isEmpty() || time < video.first().time)) return
        if (stream == null || stream!!.filePointer >= 4L * 1024 * 1024) {
            stream?.close()
            val file = File(directory, "samples-${number++}")
            stream = RandomAccessFile(file, "rw")
            files.addLast(file)
            chunk = file
        }
        val out = checkNotNull(stream)
        val sample = Sample(checkNotNull(chunk), out.filePointer, size, time, flags, isAudio)
        while (data.hasRemaining()) {
            val count = minOf(data.remaining(), transfer.size)
            data.get(transfer, 0, count)
            out.write(transfer, 0, count)
        }
        if (isAudio) {
            audio.addLast(sample)
            while (audio.isNotEmpty() && time - audio.first().time > windowUs + 1_000_000L) audio.removeFirst()
        } else {
            video.addLast(sample)
            while (video.isNotEmpty() && time - video.first().time > windowUs) {
                video.removeFirst()
                while (video.isNotEmpty() && !video.first().key) video.removeFirst()
            }
            val start = video.firstOrNull()?.time ?: time
            while (audio.isNotEmpty() && audio.first().time < start) audio.removeFirst()
        }
        purge()
    }

    fun snapshot(includeAudio: Boolean): List<Sample> {
        if (video.size < 2) return emptyList()
        val start = video.first().time
        val end = video.last().time
        val result = (video.toList() + if (includeAudio) audio.filter { it.time in start..end } else emptyList())
            .sortedBy { it.time }
        held = result.mapTo(mutableSetOf()) { it.file }
        return result
    }

    fun releaseSnapshot() {
        held = emptySet()
        purge()
    }

    fun close() {
        stream?.close()
        stream = null
        chunk = null
        video.clear()
        audio.clear()
        purge()
    }

    private fun purge() {
        val firstVideo = video.firstOrNull()?.file
        val firstAudio = audio.firstOrNull()?.file
        while (files.isNotEmpty()) {
            val first = files.first()
            if (first == chunk || first == firstVideo || first == firstAudio || first in held) return
            if (!first.delete() && first.exists()) return
            files.removeFirst()
        }
        if (stream == null && files.isEmpty()) directory.delete()
    }
}
