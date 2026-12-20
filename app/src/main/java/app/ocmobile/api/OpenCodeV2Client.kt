package app.ocmobile.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Independent 2.0.31 transport. Never retries mutating requests: a timeout can mean the server accepted them. */
internal class OpenCodeV2Client(base: String, private val password: String) {
    private val baseUrl = base.trim().trimEnd('/').toHttpUrl().also {
        require(it.scheme == "http" || it.scheme == "https")
        require(it.username.isEmpty() && it.password.isEmpty() && it.query == null && it.fragment == null)
    }
    private val http = OkHttpClient.Builder().connectTimeout(5, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).build()
    private val reader = OpenCodeV2ReadApi { path, query -> call("GET", path, query) }

    private suspend fun call(method: String, path: String, query: Map<String, String?> = emptyMap(), body: JsonObject? = null): JsonElement = withContext(Dispatchers.IO) {
        val url = (baseUrl.toString().trimEnd('/') + path).toHttpUrl().newBuilder().apply {
            query.forEach { (key, value) -> if (value != null) addQueryParameter(key, value) }
        }.build()
        val request = Request.Builder().url(url).header("Authorization", Credentials.basic("opencode", password))
            .method(method, body?.toString()?.toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).execute().use { response ->
            val text = response.body.string()
            if (!response.isSuccessful) throw ApiException(response.code, "HTTP ${response.code}: ${text.take(300)}") // i18n-ignore
            OcJson.parseToJsonElement(text)
        }
    }

    suspend fun info() = reader.info()
    suspend fun sessions(cursor: String? = null) = reader.sessions(limit = 100, cursor = cursor)
    suspend fun messages(id: String) = reader.messages(id, limit = 100).data.reversed()
    suspend fun create(): String {
        val result = call("POST", "/api/session", body = buildJsonObject { }) as? JsonObject
        return ((result?.get("data") as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull
            ?.takeIf { SESSION_ID.matches(it) } ?: error("Invalid session creation response") // i18n-ignore
    }
    suspend fun prompt(id: String, text: String) {
        require(SESSION_ID.matches(id) && text.isNotBlank())
        call("POST", "/api/session/$id/prompt", body = buildJsonObject { put("text", text) })
    }
    suspend fun interrupt(id: String) {
        require(SESSION_ID.matches(id))
        call("POST", "/api/session/$id/interrupt", body = buildJsonObject { })
    }
    companion object { private val SESSION_ID = Regex("ses_[A-Za-z0-9_-]{1,200}") }
}

/** Show only actual transcript text, not hidden reasoning or tool arguments. */
internal fun v2MessageText(record: JsonObject): String? {
    val type = (record["type"] as? JsonPrimitive)?.contentOrNull ?: return null
    val text = when (type) {
        "user", "system", "synthetic" -> (record["text"] as? JsonPrimitive)?.contentOrNull
        "assistant" -> (record["content"] as? JsonArray)?.mapNotNull { part ->
            val obj = part as? JsonObject
            if ((obj?.get("type") as? JsonPrimitive)?.contentOrNull == "text") (obj?.get("text") as? JsonPrimitive)?.contentOrNull else null
        }?.joinToString("\n")
        else -> null
    }
    return text?.takeIf { it.isNotBlank() }?.let { "$type: $it" }
}
