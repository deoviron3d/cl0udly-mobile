package app.ocmobile

import app.ocmobile.data.copyMemoryImport
import app.ocmobile.data.memoryImportName
import app.ocmobile.data.unzipMemory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MemoryImportIOTest {
    @get:Rule val temp = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, String>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z -> entries.forEach { (name, data) -> z.putNextEntry(ZipEntry(name)); z.write(data.toByteArray()); z.closeEntry() } }
    }.toByteArray()

    @Test fun archiveCannotEscapeIntoSiblingWithMatchingPrefix() {
        val root = temp.newFolder("root")
        val sibling = temp.newFolder("root-other")
        unzipMemory(ByteArrayInputStream(zip("../root-other/escape.md" to "bad", "memory/good.md" to "ok")), root)
        assertFalse(File(sibling, "escape.md").exists())
        assertEquals("ok", File(root, "memory/good.md").readText())
    }

    @Test fun archiveExpandedSizeAndEntryCountAreLimited() {
        val root = temp.newFolder("root")
        assertThrows(IOException::class.java) { unzipMemory(ByteArrayInputStream(zip("big.md" to "12345")), root, maxBytes = 4) }
        assertFalse(File(root, "big.md").exists())
        assertThrows(IOException::class.java) { unzipMemory(ByteArrayInputStream(zip("one" to "1", "two" to "2")), root, maxEntries = 1) }
    }

    @Test fun singleFileIsBoundedAndNamesCannotEscape() {
        assertThrows(IOException::class.java) { copyMemoryImport(ByteArrayInputStream(ByteArray(5)), ByteArrayOutputStream(), 4) }
        assertEquals("note.md", memoryImportName("../../note.md", "fallback.md"))
        assertEquals("fallback.md", memoryImportName("..", "fallback.md"))
        assertTrue(memoryImportName("C:\\stuff\\note.md", "fallback.md") == "note.md")
    }
}
