package app.ocmobile.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

private const val MEMORY_IMPORT_LIMIT = 64L * 1024 * 1024
private const val MEMORY_ENTRY_LIMIT = 2000

/** A content provider's display name is not a trusted filesystem path. */
internal fun memoryImportName(name: String, fallback: String): String =
    name.substringAfterLast('/').substringAfterLast('\\').takeUnless { it.isBlank() || it == "." || it == ".." } ?: fallback

internal fun copyMemoryImport(input: InputStream, output: OutputStream, maxBytes: Long = MEMORY_IMPORT_LIMIT): Long {
    require(maxBytes >= 0)
    val buf = ByteArray(32 * 1024)
    var total = 0L
    while (true) {
        val n = input.read(buf, 0, minOf(buf.size.toLong(), maxBytes - total + 1).toInt())
        if (n < 0) return total
        if (n == 0) {
            val byte = input.read()
            if (byte < 0) return total
            if (total == maxBytes) throw IOException("Memory import is too large")
            output.write(byte); total++
        } else {
            if (n > maxBytes - total) throw IOException("Memory import is too large")
            output.write(buf, 0, n); total += n
        }
    }
}

/** Extracts into a temporary folder, with a total expanded-size and entry-count limit. */
internal fun unzipMemory(input: InputStream, to: File, maxBytes: Long = MEMORY_IMPORT_LIMIT, maxEntries: Int = MEMORY_ENTRY_LIMIT) {
    require(maxBytes >= 0 && maxEntries > 0)
    val root = to.canonicalFile
    val prefix = root.path.trimEnd(File.separatorChar) + File.separator
    var total = 0L
    var count = 0
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (++count > maxEntries) throw IOException("Memory archive has too many files")
            val file = File(root, entry.name).canonicalFile
            if (!entry.isDirectory && file.path.startsWith(prefix)) {
                file.parentFile?.mkdirs()
                try { file.outputStream().use { total += copyMemoryImport(zip, it, maxBytes - total) } }
                catch (e: Exception) { file.delete(); throw e }
            }
            zip.closeEntry()
        }
    }
}
