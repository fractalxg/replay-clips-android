package app.replayclips

import android.media.MediaCodec
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** The capture callbacks own the index. An export pins every file it needs until completion. */
internal class ReplayBuffer(private val directory: File, private val windowUs: Long) {
    data class Sample(val file: File, val offset: Long, val size: Int, val time: Long, val flags: Int, val audio: Boolean) {
        val key get() = flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
    }

    private val video = ArrayDeque<Sample>()
    private val audio = ArrayDeque<Sample>()
    private val references = mutableMapOf<File, Int>()
    private var stream: RandomAccessFile? = null
    private var chunk: File? = null
    private var number = 0
    private var latest = Long.MIN_VALUE
    private var held = emptySet<File>()
    private val transfer = ByteArray(64 * 1024)

    fun add(data: ByteBuffer, size: Int, time: Long, flags: Int, isAudio: Boolean) {
        latest = maxOf(latest, time)
        val cutoff = latest - windowUs
        trim(cutoff)
        if (time < cutoff) return
        if (!isAudio && video.isEmpty() && flags and MediaCodec.BUFFER_FLAG_KEY_FRAME == 0) return
        if (isAudio && (video.isEmpty() || time < video.first().time)) return
        val previous = chunk
        if (stream == null || stream!!.filePointer >= 4L * 1024 * 1024) {
            stream?.close()
            val file = File(directory, "samples-${number++}")
            stream = RandomAccessFile(file, "rw")
            references[file] = 0
            chunk = file
            if (previous != null) purge(previous)
        }
        val out = checkNotNull(stream)
        val file = checkNotNull(chunk)
        val sample = Sample(file, out.filePointer, size, time, flags, isAudio)
        while (data.hasRemaining()) {
            val count = minOf(data.remaining(), transfer.size)
            data.get(transfer, 0, count)
            out.write(transfer, 0, count)
        }
        references[file] = references.getValue(file) + 1
        if (isAudio) audio.addLast(sample) else video.addLast(sample)
    }

    private fun trim(cutoff: Long) {
        while (video.isNotEmpty() && video.first().time < cutoff) {
            drop(video.removeFirst())
            while (video.isNotEmpty() && !video.first().key) drop(video.removeFirst())
        }
        val start = video.firstOrNull()?.time ?: latest
        while (audio.isNotEmpty() && audio.first().time < start) drop(audio.removeFirst())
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
        val released = held
        held = emptySet()
        released.forEach(::purge)
        if (stream == null && references.isEmpty()) directory.delete()
    }

    fun close() {
        try {
            stream?.close()
        } finally {
            stream = null
            chunk = null
            video.clear()
            audio.clear()
            for (file in references.keys.toList()) {
                references[file] = 0
                purge(file)
            }
            if (references.isEmpty()) directory.delete()
        }
    }

    private fun drop(sample: Sample) {
        references[sample.file] = references.getValue(sample.file) - 1
        purge(sample.file)
    }

    private fun purge(file: File) {
        if (file != chunk && references[file] == 0 && file !in held && (file.delete() || !file.exists())) {
            references.remove(file)
        }
    }
}
