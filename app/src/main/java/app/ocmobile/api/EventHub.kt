package app.ocmobile.api

import app.ocmobile.Graph
import app.ocmobile.runtime.RuntimeController
import app.ocmobile.runtime.RuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.JsonObject

/** One global SSE connection to `/global/event`: events of all projects and sessions. */
class EventHub(private val api: OpenCodeApi, private val runtime: RuntimeController) {
    data class Event(val directory: String?, val type: String, val props: JsonObject)

    val events = MutableSharedFlow<Event>(extraBufferCapacity = 1024)
    val connected = MutableStateFlow(false)
    /** Grows on every (re)connect: subscribers must reload their state. */
    val generation = MutableStateFlow(0)

    fun start(scope: CoroutineScope) {
        scope.launch {
            // Connect to the local server when it runs, or to the selected remote device.
            combine(runtime.state, Graph.devices.activeId) { s, d -> if (d.isNotEmpty()) "remote:$d" else if (s is RuntimeState.Running) "local" else "" }
                .distinctUntilChanged()
                .collectLatest { target ->
                    try {
                        if (target.isNotEmpty()) connectLoop(local = target == "local")
                    } finally {
                        connected.value = false
                    }
                }
        }
    }

    private suspend fun connectLoop(local: Boolean) {
        var backoff = 500L
        // since when the stream hasn't opened; the server on this phone answering its health check but never letting
        // the stream open (seen right after a first install) is restarted once a minute at most, and each failure
        // goes to the server log, so Settings → OpenCode → Log shows why
        var failingSince = 0L
        var restarted = 0L
        while (currentCoroutineContext().isActive) {
            try {
                stream { backoff = 500L; failingSince = 0L }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                runtime.logLine("event stream: ${e.javaClass.simpleName} ${e.message ?: ""}") // i18n-ignore
            }
            connected.value = false
            val now = System.currentTimeMillis()
            if (failingSince == 0L) failingSince = now
            // a slow phone's server can take long to open it after a start (#32): restarting it at 20 s cut its start off
            // again and again, so it waits 45 s (two minutes while health still answers), three minutes between restarts
            if (local && now - failingSince > 45_000 && now - restarted > 180_000 && runtime.state.value is RuntimeState.Running &&
                (now - failingSince > 120_000 || runCatching { api.healthVersionOrThrow(patient = true) }.isFailure)) {
                restarted = now; failingSince = 0L
                runtime.logLine("event stream never opened: restarting the server") // i18n-ignore
                runtime.stopServer(); delay(1500); runtime.startServer()
            }
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(8000)
        }
    }

    private suspend fun stream(onOpen: () -> Unit): Unit = suspendCancellableCoroutine { continuation ->
        val call = api.streamHttp.newCall(api.request("/global/event").header("Accept", "text/event-stream").build()) // i18n-ignore
        // A completion handler on the coroutine Job runs too late: the blocking read must be
        // cancelled *while* the job is cancelling, or switching devices can hang forever.
        val stateLock = Any()
        continuation.invokeOnCancellation { synchronized(stateLock) { call.cancel() } }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use { r ->
                        if (!r.isSuccessful) {
                            runtime.logLine("event stream: HTTP ${r.code}") // i18n-ignore
                        } else {
                            synchronized(stateLock) {
                                if (continuation.isActive) {
                                    onOpen()
                                    connected.value = true
                                    generation.value++
                                }
                            }
                            val src = r.body.source()
                            val data = StringBuilder()
                            while (continuation.isActive) {
                                val line = src.readUtf8Line() ?: break
                                if (line.isEmpty()) {
                                    if (data.isNotEmpty()) {
                                        data.setLength(data.length - 1) // discard the final SSE line feed
                                        dispatch(data.toString()); data.setLength(0)
                                    }
                                } else if (line == "data" || line.startsWith("data:")) {
                                    data.append(line.removePrefix("data").removePrefix(":").removePrefix(" "))
                                    data.append('\n')
                                }
                            }
                        }
                    }
                    if (continuation.isActive) continuation.resume(Unit)
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
            }
        })
    }

    private fun dispatch(json: String) {
        val o = runCatching { OcJson.parseToJsonElement(json) as? JsonObject }.getOrNull() ?: return
        val payload = o.obj("payload") ?: o
        val type = payload.str("type") ?: return
        events.tryEmit(Event(o.str("directory"), type, payload.obj("properties") ?: JsonObject(emptyMap())))
    }
}
