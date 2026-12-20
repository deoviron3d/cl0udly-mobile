package app.ocmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.GZIPOutputStream

class TarExtractorTest {
    @get:Rule val temp = TemporaryFolder()

    // Only the fields used by the extractor are needed for these small test archives.
    private fun archive(name: String, type: Char, link: String = ""): File {
        val file = temp.newFile()
        val header = ByteArray(512)
        fun put(offset: Int, value: String) {
            value.toByteArray(Charsets.UTF_8).copyInto(header, offset)
        }
        put(0, name)
        put(100, "0000644")
        put(124, "00000000000")
        header[156] = type.code.toByte()
        put(157, link)
        GZIPOutputStream(file.outputStream()).use { it.write(header); it.write(ByteArray(1024)) }
        return file
    }

    @Test fun parentSymlinkCannotEscapeIntoSiblingWithSamePrefix() {
        val root = temp.newFolder("root")
        val sibling = temp.newFolder("root-other")
        java.nio.file.Files.createSymbolicLink(File(root, "escape").toPath(), sibling.toPath())
        val result = TarExtractor.extract(archive("escape/new/file", '0'), root)
        assertEquals(1, result.skipped)
        assertFalse(File(sibling, "new").exists())
    }

    @Test fun hardLinkCannotCopyOutsideRoot() {
        val root = temp.newFolder("root")
        temp.newFile("secret").writeText("private")
        val result = TarExtractor.extract(archive("copy", '1', "../secret"), root)
        assertEquals(1, result.skipped)
        assertFalse(File(root, "copy").exists())
    }

    @Test fun missingHardLinkIsSkippedRatherThanCrashing() {
        val root = temp.newFolder("root")
        val result = TarExtractor.extract(archive("copy", '1', "missing"), root)
        assertEquals(1, result.skipped)
        assertFalse(File(root, "copy").exists())
    }
}
