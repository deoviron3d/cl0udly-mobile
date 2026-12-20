package app.ocmobile.data

import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Copy at most the advertised Content-Length, even if the file grows while being served. */
internal fun copyPreview(input: InputStream, output: OutputStream, length: Long) {
    require(length >= 0)
    val buffer = ByteArray(64 * 1024)
    var remaining = length
    while (remaining > 0) {
        val n = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
        if (n < 0) break
        if (n == 0) {
            val byte = input.read()
            if (byte < 0) break
            output.write(byte)
            remaining--
            continue
        }
        output.write(buffer, 0, n)
        remaining -= n
    }
}

/** Both inputs must already be canonical: hidden paths and paths outside rootfs are private. */
internal fun isPreviewPathAllowed(root: File, file: File): Boolean {
    val prefix = root.path.trimEnd(File.separatorChar) + File.separator
    if (!file.path.startsWith(prefix)) return false
    val segments = file.path.removePrefix(prefix).split(File.separatorChar)
    return segments.firstOrNull() in setOf("root", "tmp") && segments.none { it.startsWith(".") }
}
