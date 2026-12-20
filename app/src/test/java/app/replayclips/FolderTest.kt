package app.replayclips

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderTest {
    @Test fun moveMixedSelectionAndReturnToLibrary() {
        val media = setOf("video/1", "images/1")
        val folders = mapOf("A" to media + "images/2", "B" to setOf("video/3"))
        val moved = folders.move(media, "B")
        assertEquals(setOf("images/2"), moved["A"])
        assertEquals(media + "video/3", moved["B"])
        assertEquals(setOf("video/3"), moved.move(media, null)["B"])
        assertEquals(media + "images/2", folders["A"])
    }
}
