package app.ocmobile

import app.ocmobile.data.copyBackup
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream

class BackupIOTest {
    @Test fun copiesMultipleChunks() = runBlocking {
        val bytes = ByteArray(150_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        copyBackup(ByteArrayInputStream(bytes), out)
        assertArrayEquals(bytes, out.toByteArray())
    }

    @Test fun cancellationStopsBeforeNextChunk() = runBlocking {
        var written = 0
        val job = launch(start = CoroutineStart.LAZY) {
            val owner = this
            val out = object : OutputStream() {
                override fun write(b: Int) { written++; owner.cancel() }
                override fun write(b: ByteArray, off: Int, len: Int) { written += len; owner.cancel() }
            }
            copyBackup(ByteArrayInputStream(ByteArray(200_000)), out)
        }
        job.start()
        job.join()
        assertTrue(job.isCancelled)
        assertTrue(written in 1..65536)
    }
}
