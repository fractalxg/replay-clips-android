package app.replayclips

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import java.util.concurrent.atomic.AtomicBoolean

internal class PlaybackAudio(
    private val projection: MediaProjection,
    private val formatReady: (MediaFormat) -> Unit,
    private val sampleReady: (ByteArray, Long) -> Unit,
    private val failed: (Exception) -> Unit
) {
    private val running = AtomicBoolean(true)

    fun start() {
        Thread(::capture, "ReplayClips-audio").start()
    }

    fun stop() {
        running.set(false)
    }

    @SuppressLint("MissingPermission")
    private fun capture() {
        var recorder: AudioRecord? = null
        var codec: MediaCodec? = null
        try {
            val mix = AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build()
            val pcm = AudioFormat.Builder().setSampleRate(RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
            val source = AudioRecord.Builder().setAudioPlaybackCaptureConfig(mix).setAudioFormat(pcm)
                .setBufferSizeInBytes(maxOf(8192, AudioRecord.getMinBufferSize(RATE,
                    AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT))).build()
            recorder = source
            val aac = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec = aac
            aac.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            aac.start()
            source.startRecording()
            val info = MediaCodec.BufferInfo()
            val pcmBytes = ByteArray(4096)
            var origin = 0L
            var samples = 0L
            while (running.get()) {
                val input = aac.dequeueInputBuffer(10_000)
                if (input >= 0) {
                    val buffer = checkNotNull(aac.getInputBuffer(input))
                    buffer.clear()
                    val count = source.read(pcmBytes, 0, minOf(buffer.remaining(), pcmBytes.size) / 4 * 4)
                    check(count > 0) { "Falha no áudio interno: $count" }
                    if (origin == 0L) origin = System.nanoTime() / 1000 - count / 4L * 1_000_000 / RATE
                    buffer.put(pcmBytes, 0, count)
                    aac.queueInputBuffer(input, 0, count, origin + samples * 1_000_000 / RATE, 0)
                    samples += count / 4
                }
                while (running.get()) {
                    val output = aac.dequeueOutputBuffer(info, 0)
                    if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        formatReady(aac.outputFormat)
                    } else {
                        if (output < 0) break
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val data = checkNotNull(aac.getOutputBuffer(output))
                            data.position(info.offset)
                            data.limit(info.offset + info.size)
                            sampleReady(ByteArray(info.size).also { data.get(it) }, info.presentationTimeUs)
                        }
                        aac.releaseOutputBuffer(output, false)
                    }
                }
            }
        } catch (failure: Exception) {
            if (running.get()) failed(failure)
        } finally {
            runCatching { recorder?.release() }
            runCatching { codec?.release() }
        }
    }

    private companion object { const val RATE = 48_000 }
}
