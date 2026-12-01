package app.replayclips

import android.media.MediaCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.ByteBuffer

class CaptureRegressionTest {
    @get:Rule val files = TemporaryFolder()

    @Test fun keepsSelectedIntervalsInOrderAndMergesOverlaps() {
        val selections = listOf(Cut(6000, 7000), Cut(2000, 4000), Cut(3000, 5000), Cut(9000, 12_000))
        assertEquals(listOf(Cut(2000, 5000), Cut(6000, 7000), Cut(9000, 10_000)),
            selectedPortions(10_000, selections))
        assertTrue(selectedPortions(10_000, emptyList()).isEmpty())
        assertEquals(listOf(Cut(0, 10_000)), selectedPortions(10_000, listOf(Cut(0, 5000), Cut(5000, 10_000))))
    }

    @Test fun startsOnAKeyframeAndPreservesFilesDuringExport() {
        val directory = files.newFolder()
        val buffer = ReplayBuffer(directory, 5_000_000)
        fun video(second: Long, key: Boolean = false, size: Int = 8) {
            buffer.add(ByteBuffer.wrap(ByteArray(size)), size, second * 1_000_000,
                if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0, false)
        }
        video(0, key = true, size = 4 * 1024 * 1024)
        video(1)
        video(2, key = true)
        buffer.add(ByteBuffer.wrap(ByteArray(8)), 8, 2_200_000, 0, true)
        video(3)
        val exporting = buffer.snapshot(true)
        assertTrue(exporting.any { it.audio })
        val oldest = exporting.first().file
        video(6, key = true)
        assertTrue(oldest.exists())
        buffer.releaseSnapshot()
        assertFalse(oldest.exists())
        val next = buffer.snapshot(true)
        assertEquals(2_000_000L, next.first().time)
        assertTrue(next.first().key)
        buffer.close()
        assertTrue(next.first().file.exists())
        buffer.releaseSnapshot()
        assertFalse(directory.exists())
    }

    @Test fun oldVideoExpiresWhenOnlyAudioArrives() {
        val buffer = ReplayBuffer(files.newFolder(), 5_000_000)
        fun add(seconds: Long, audio: Boolean, key: Boolean = false) {
            buffer.add(ByteBuffer.wrap(ByteArray(8)), 8, seconds * 1_000_000,
                if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0, audio)
        }
        add(0, audio = false, key = true)
        add(1, audio = false)
        add(8, audio = true)
        assertTrue(buffer.snapshot(true).isEmpty())
        buffer.close()
    }
}
