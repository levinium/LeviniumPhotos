package com.levinium.photos.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverwriteTest {
    private fun original(mime: String = "image/jpeg", writable: Boolean = true) = OriginalInfo(mime, 100, 80, writable)

    @Test
    fun `an edited JPEG or PNG can be overwritten`() {
        assertNull(overwriteBlock(original("image/jpeg"), edited = true))
        assertNull(overwriteBlock(original("image/png"), edited = true))
    }

    @Test
    fun `other formats cannot, since the file would no longer match its name`() {
        listOf("image/heic", "image/heif", "image/webp", "image/gif").forEach {
            assertEquals(OverwriteBlock.FORMAT, overwriteBlock(original(it), edited = true))
        }
    }

    @Test
    fun `a read-only photo cannot`() {
        assertEquals(OverwriteBlock.READ_ONLY, overwriteBlock(original(writable = false), edited = true))
    }

    @Test
    fun `an untouched photo is not written again`() {
        assertEquals(OverwriteBlock.NO_EDITS, overwriteBlock(original(), edited = false))
    }
}
