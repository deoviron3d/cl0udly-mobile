package app.ocmobile

import app.ocmobile.api.OcJson
import app.ocmobile.api.OpenCodeV2Client
import app.ocmobile.api.v2MessageText
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class OpenCodeV2ClientTest {
    @Test fun transcriptShowsTextNotReasoningOrToolData() {
        fun record(s: String) = OcJson.parseToJsonElement(s) as JsonObject
        assertEquals("user: hello", v2MessageText(record("""{"type":"user","text":"hello"}""")))
        assertEquals("assistant: answer", v2MessageText(record("""{"type":"assistant","content":[{"type":"reasoning","text":"private"},{"type":"tool","name":"bash"},{"type":"text","text":"answer"}]}""")))
        assertNull(v2MessageText(record("""{"type":"assistant","content":[{"type":"tool","name":"bash"}]}""")))
    }

    @Test fun permissionReplyRejectsUnsafeIdsAndInvalidDecisions() {
        val api = OpenCodeV2Client("http://127.0.0.1:1", "")
        assertThrows(IllegalArgumentException::class.java) { runBlocking { api.replyPermission("ses_good", "per_../escape", "once") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { api.replyPermission("ses_good", "per_123", "always") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { api.replyPermission("ses_../bad", "per_123", "once") } }
    }

    @Test fun postsV2CreatePromptAndInterrupt() = runBlocking {
        ServerSocket(0).use { server ->
            server.soTimeout = 5000
            val requests = mutableListOf<Pair<String, String>>()
            val worker = thread {
                repeat(5) { index ->
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val input = socket.getInputStream().bufferedReader()
                        val first = input.readLine()
                        var length = 0
                        while (true) {
                            val line = input.readLine()
                            if (line.isNullOrEmpty()) break
                            if (line.startsWith("Content-Length:", true)) length = line.substringAfter(':').trim().toInt()
                        }
                        val body = CharArray(length)
                        var read = 0
                        while (read < length) { val n = input.read(body, read, length - read); if (n < 0) break; read += n }
                        requests += first to String(body, 0, read)
                        val response = if (index == 0) """{"data":{"id":"ses_abc"}}""" else if (index >= 3) "" else """{"data":{}}"""
                        val status = if (index >= 3) "204 No Content" else "200 OK"
                        socket.getOutputStream().write("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${response.toByteArray().size}\r\nConnection: close\r\n\r\n$response".toByteArray())
                    }
                }
            }
            val api = OpenCodeV2Client("http://127.0.0.1:${server.localPort}", "secret")
            val id = api.create()
            api.prompt(id, "hello")
            api.interrupt(id)
            api.replyPermission(id, "per_abc", "once")
            api.replyForm(id, "frm_abc", OcJson.parseToJsonElement("""{"q0":"yes"}""") as JsonObject)
            worker.join(5000)
            assertFalse(worker.isAlive)
            assertEquals("POST /api/session HTTP/1.1", requests[0].first)
            assertEquals("POST /api/session/ses_abc/prompt HTTP/1.1", requests[1].first)
            assertEquals("hello", (OcJson.parseToJsonElement(requests[1].second) as JsonObject)["text"]?.toString()?.trim('"'))
            assertEquals("POST /api/session/ses_abc/interrupt HTTP/1.1", requests[2].first)
            assertEquals("POST /api/session/ses_abc/permission/per_abc/reply HTTP/1.1", requests[3].first)
            assertEquals("\"once\"", (OcJson.parseToJsonElement(requests[3].second) as JsonObject)["decision"].toString())
            assertEquals("POST /api/session/ses_abc/form/frm_abc/reply HTTP/1.1", requests[4].first)
            assertEquals("\"yes\"", ((OcJson.parseToJsonElement(requests[4].second) as JsonObject)["answer"] as JsonObject)["q0"].toString())
        }
    }
}
