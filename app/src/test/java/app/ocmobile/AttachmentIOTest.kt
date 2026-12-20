package app.ocmobile

import app.ocmobile.data.imageSampleSize
import app.ocmobile.data.readAttachmentBounded
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException

class AttachmentIOTest {
    @Test fun boundedReadsAcceptExactLimit() {
        val bytes = ByteArray(8192) { (it % 251).toByte() }
        assertArrayEquals(bytes, readAttachmentBounded(ByteArrayInputStream(bytes), bytes.size))
        assertArrayEquals(byteArrayOf(), readAttachmentBounded(ByteArrayInputStream(byteArrayOf()), 0))
    }

    @Test fun boundedReadsRejectUnknownSizeOverLimit() {
        assertThrows(IOException::class.java) { readAttachmentBounded(ByteArrayInputStream(ByteArray(8193)), 8192) }
        assertThrows(IOException::class.java) { readAttachmentBounded(ByteArrayInputStream(byteArrayOf(1)), 0) }
    }

    @Test fun sampleSizeUsesPowersOfTwoAndHandlesExtremeDimensions() {
        assertEquals(1, imageSampleSize(2048, 100, 2048))
        assertEquals(4, imageSampleSize(12000, 8000, 2048))
        assertEquals(524288, imageSampleSize(Int.MAX_VALUE, 1, 2048))
    }
}
