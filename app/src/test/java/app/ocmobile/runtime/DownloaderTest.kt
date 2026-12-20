package app.ocmobile.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

class DownloaderTest {
    @get:Rule val temp = TemporaryFolder()

    private fun serve(body: String, advertisedLength: Int = body.toByteArray().size, action: (String) -> Unit) {
        ServerSocket(0).use { server ->
            val worker = thread(isDaemon = true) {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    while (true) { val line = reader.readLine() ?: break; if (line.isEmpty()) break }
                    val bytes = body.toByteArray()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Length: $advertisedLength\r\nConnection: close\r\n\r\n".toByteArray())
                        write(bytes)
                        flush()
                    }
                }
            }
            try { action("http://127.0.0.1:${server.localPort}/file") }
            finally { worker.join(5000) }
        }
    }

    @Test fun replacesExistingFileOnlyAfterVerifiedDownload() {
        val dest = temp.newFile("file").apply { writeText("old") }
        val expected = temp.newFile("expected").apply { writeText("new") }
        serve("new") { Downloader.fetch(it, dest, Downloader.sha256Of(expected)) { _, _ -> } }
        assertEquals("new", dest.readText())
        assertFalse(File(dest.path + ".part").exists())
    }

    @Test fun checksumFailureKeepsExistingFileAndRemovesPartial() {
        val dest = temp.newFile("file").apply { writeText("old") }
        serve("new") { url ->
            assertThrows(IllegalStateException::class.java) { Downloader.fetch(url, dest, "0".repeat(64)) { _, _ -> } }
        }
        assertEquals("old", dest.readText())
        assertFalse(File(dest.path + ".part").exists())
    }
    @Test fun truncatedDownloadKeepsExistingFile() {
        val dest = temp.newFile("file").apply { writeText("old") }
        serve("short", advertisedLength = 100) { url ->
            assertThrows(Exception::class.java) { Downloader.fetch(url, dest, "0".repeat(64)) { _, _ -> } }
        }
        assertEquals("old", dest.readText())
        assertFalse(File(dest.path + ".part").exists())
    }
}
