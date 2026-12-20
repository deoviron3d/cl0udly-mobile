package app.ocmobile

import app.ocmobile.api.OcJson
import app.ocmobile.api.OpenCodeV2ReadApi
import app.ocmobile.api.str
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class OpenCodeV2ReadApiTest {
    private fun json(text: String) = OcJson.parseToJsonElement(text)

    @Test fun readsServerInfoWithoutTouchingV1Routes() = runBlocking {
        val paths = mutableListOf<String>()
        val api = OpenCodeV2ReadApi { path, _ ->
            paths += path
            json("""{"version":"2.0.31","pid":1,"urls":["http://127.0.0.1:4096"],"paths":{"tmp":"/tmp"}}""")
        }
        assertEquals("2.0.31", api.info().version)
        assertEquals(listOf("/api/info"), paths)
    }

    @Test fun sessionsPreserveRecordsAndOpaqueCursors() = runBlocking {
        val requests = mutableListOf<Pair<String, Map<String, String?>>>()
        val api = OpenCodeV2ReadApi { path, query ->
            requests += path to query
            json("""{"data":[{"id":"ses_123","title":"Example","location":{"type":"local"},"extra":42}],"cursor":{"next":"opaque+/token"}}""")
        }
        val first = api.sessions(limit = 100, directory = "/tmp/project")
        assertEquals("ses_123", first.data.single().str("id"))
        assertEquals("42", first.data.single().str("extra"))
        assertEquals("opaque+/token", first.next)
        assertNull(first.previous)
        api.sessions(cursor = first.next)
        assertEquals("/api/session", requests[0].first)
        assertEquals(mapOf("limit" to "100", "directory" to "/tmp/project"), requests[0].second)
        assertEquals(mapOf("cursor" to "opaque+/token"), requests[1].second)
    }

    @Test fun messagesAreRawV2RecordsAndUseCursorsWithoutOrder() = runBlocking {
        val queries = mutableListOf<Map<String, String?>>()
        val api = OpenCodeV2ReadApi { path, query ->
            assertEquals("/api/session/ses_123/message", path)
            queries += query
            json("""{"data":[{"id":"msg_123","type":"user","text":"hello"}],"cursor":{}}""")
        }
        assertEquals("hello", api.messages("ses_123").data.single().str("text"))
        api.messages("ses_123", cursor = "next")
        assertEquals(mapOf("limit" to "50", "order" to "desc"), queries[0])
        assertEquals(mapOf("cursor" to "next"), queries[1])
    }

    @Test fun rejectsMalformedPagesAndUnsafeIds() {
        val api = OpenCodeV2ReadApi { _, _ -> json("""{"data":[],"cursor":{"next":123}}""") }
        assertThrows(IllegalStateException::class.java) { runBlocking { api.sessions() } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { api.messages("ses_../secret") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { api.sessions(limit = 0) } }
    }

    @Test fun rejectsV1ArrayInsteadOfSilentlyDroppingData() {
        val api = OpenCodeV2ReadApi { _, _ -> json("[]") }
        assertThrows(IllegalStateException::class.java) { runBlocking { api.sessions() } }
    }
}
