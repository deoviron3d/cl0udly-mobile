package app.ocmobile.data

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Copy an incoming share without trusting provider-reported sizes. */
internal fun copySharedFile(input: InputStream, output: OutputStream, maxBytes: Long): Long {
    require(maxBytes >= 0)
    val buffer = ByteArray(64 * 1024)
    var copied = 0L
    while (true) {
        val n = input.read(buffer, 0, (if (maxBytes - copied >= buffer.size) buffer.size else (maxBytes - copied + 1).toInt()))
        if (n < 0) return copied
        if (n == 0) {
            val b = input.read()
            if (b < 0) return copied
            if (copied == maxBytes) throw IOException("Shared file is too large") // i18n-ignore
            output.write(b)
            copied++
        } else {
            if (n.toLong() > maxBytes - copied) throw IOException("Shared file is too large") // i18n-ignore
            output.write(buffer, 0, n)
            copied += n
        }
    }
}

/** A provider's display name is untrusted; keep it short and inside the cache directory. */
internal fun sharedFileName(name: String): String = name
    .replace(Regex("[\\\\/\\p{Cntrl}]"), "_")
    .trim().trim('.')
    .take(120)
    .ifBlank { "file" }
