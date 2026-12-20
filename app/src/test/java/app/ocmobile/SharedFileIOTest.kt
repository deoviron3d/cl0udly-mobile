package app.ocmobile

import app.ocmobile.data.copySharedFile
import app.ocmobile.data.sharedFileName
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class SharedFileIOTest {
    @Test fun acceptsExactLimitAndEmptyFile() {
        val bytes = ByteArray(65536) { it.toByte() }
        val out = ByteArrayOutputStream()
        assertEquals(bytes.size.toLong(), copySharedFile(ByteArrayInputStream(bytes), out, bytes.size.toLong()))
        assertArrayEquals(bytes, out.toByteArray())
        assertEquals(0L, copySharedFile(ByteArrayInputStream(byteArrayOf()), ByteArrayOutputStream(), 0))
    }
    @Test fun rejectsEvenWhenProviderDoesNotReportSize() {
        assertThrows(IOException::class.java) { copySharedFile(ByteArrayInputStream(ByteArray(10)), ByteArrayOutputStream(), 9) }
        assertThrows(IOException::class.java) { copySharedFile(ByteArrayInputStream(byteArrayOf(1)), ByteArrayOutputStream(), 0) }
    }
    @Test fun sanitizesProviderNames() {
        assertEquals("_secrets", sharedFileName("../secrets"))
        assertEquals("file", sharedFileName("..."))
        assertEquals(120, sharedFileName("a".repeat(200)).length)
        assertEquals("a_b", sharedFileName("a\nb"))
    }
}
