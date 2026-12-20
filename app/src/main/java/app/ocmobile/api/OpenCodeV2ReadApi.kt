package app.ocmobile.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Read-only building blocks for the OpenCode 2.0.31 protocol. This is deliberately isolated from
 * the 1.x client and is not yet wired into the UI: sending prompts, events and permissions need their
 * own adapters before a 2.x server can be presented as usable.
 *
 * Keep server records as JSON until their fields are mapped and tested against real 2.x responses;
 * decoding them as 1.x sessions/messages can silently lose content.
 */
internal class OpenCodeV2ReadApi(
    private val get: suspend (path: String, query: Map<String, String?>) -> JsonElement?,
) {
    data class ServerInfo(val version: String, val urls: List<String>)
    data class Page(val data: List<JsonObject>, val next: String?, val previous: String?)

    suspend fun info(): ServerInfo {
        val data = get("/api/info", emptyMap()) as? JsonObject ?: invalid("server info") // i18n-ignore
        val version = data.str("version")?.takeIf { it.isNotBlank() } ?: invalid("server version") // i18n-ignore
        val urls = data["urls"] as? JsonArray ?: invalid("server URLs") // i18n-ignore
        return ServerInfo(version, urls.map { (it as? JsonPrimitive)?.contentOrNull ?: invalid("server URL") }) // i18n-ignore
    }

    /** Returns one page; cursors are opaque and must be supplied unchanged on the next request. */
    suspend fun sessions(limit: Int = 50, cursor: String? = null, directory: String? = null): Page {
        require(limit in 1..200) { "limit must be between 1 and 200" } // i18n-ignore
        require(cursor == null || cursor.isNotBlank()) { "cursor must not be blank" } // i18n-ignore
        val query = if (cursor != null) mapOf("cursor" to cursor) else buildMap {
            put("limit", limit.toString())
            if (!directory.isNullOrBlank()) put("directory", directory)
        }
        return page(get("/api/session", query), "sessions")
    }

    /** 2.x messages are projected records, not 1.x {info, parts} pairs. */
    suspend fun messages(sessionId: String, limit: Int = 50, cursor: String? = null): Page {
        require(SESSION_ID.matches(sessionId)) { "invalid session ID" } // i18n-ignore
        require(limit in 1..200) { "limit must be between 1 and 200" } // i18n-ignore
        require(cursor == null || cursor.isNotBlank()) { "cursor must not be blank" } // i18n-ignore
        val query = if (cursor != null) mapOf("cursor" to cursor) else mapOf("limit" to limit.toString(), "order" to "desc")
        return page(get("/api/session/$sessionId/message", query), "messages")
    }

    private fun page(value: JsonElement?, label: String): Page {
        val obj = value as? JsonObject ?: invalid(label)
        val values = obj["data"] as? JsonArray ?: invalid("$label data") // i18n-ignore
        val cursor = obj["cursor"] as? JsonObject ?: invalid("$label cursor") // i18n-ignore
        fun token(key: String): String? {
            val value = cursor[key] ?: return null
            return (value as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: invalid("$label $key cursor") // i18n-ignore
        }
        return Page(values.map { it as? JsonObject ?: invalid("$label record") }, token("next"), token("previous")) // i18n-ignore
    }

    private fun invalid(what: String): Nothing = throw IllegalStateException("Invalid OpenCode 2.x $what response") // i18n-ignore

    private companion object {
        val SESSION_ID = Regex("ses_[A-Za-z0-9_-]{1,200}")
    }
}
