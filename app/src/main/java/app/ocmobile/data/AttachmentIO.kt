package app.ocmobile.data

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Read no more than the permitted inline payload, including from providers with unknown sizes. */
internal fun readAttachmentBounded(input: InputStream, maxBytes: Int): ByteArray {
    require(maxBytes >= 0)
    val output = ByteArrayOutputStream(minOf(maxBytes, 8192))
    val buffer = ByteArray(8192)
    var remaining = maxBytes.toLong()
    while (true) {
        val n = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining + 1).toInt())
        if (n < 0) return output.toByteArray()
        if (n == 0) {
            val byte = input.read()
            if (byte < 0) return output.toByteArray()
            if (remaining == 0L) throw IOException("Attachment is too large to send inline")
            output.write(byte)
            remaining--
            continue
        }
        if (n > remaining) throw IOException("Attachment is too large to send inline")
        output.write(buffer, 0, n)
        remaining -= n
    }
}

/** Downsample before allocating bitmap pixels; keep enough resolution for the final resize. */
internal fun imageSampleSize(width: Int, height: Int, maxEdge: Int): Int {
    require(width > 0 && height > 0 && maxEdge > 0)
    var sample = 1
    while (maxOf(width, height).toLong() / sample > maxEdge.toLong() * 2 && sample <= Int.MAX_VALUE / 2) sample *= 2
    return sample
}
