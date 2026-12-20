package app.ocmobile.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.io.OutputStream

/** Copies large backup archives without retaining them in memory and checks cancellation each chunk. */
internal suspend fun copyBackup(input: InputStream, output: OutputStream) {
    val buffer = ByteArray(64 * 1024)
    while (true) {
        currentCoroutineContext().ensureActive()
        val n = input.read(buffer)
        if (n < 0) return
        if (n == 0) {
            val byte = input.read()
            if (byte < 0) return
            output.write(byte)
        } else output.write(buffer, 0, n)
    }
}
