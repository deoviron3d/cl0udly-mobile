package app.ocmobile.ui

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import app.ocmobile.api.ApiException
import app.ocmobile.runtime.TermuxLocalServer
import java.io.IOException
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.ocmobile.api.OpenCodeV2Client
import app.ocmobile.api.v2MessageText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull

// Experimental, separate from the 1.x UI. The server remains responsible for provider setup.
// i18n-ignore-start
@Composable
internal fun V2Tv(onExit: () -> Unit) {
    var address by remember { mutableStateOf("http://") }
    var password by remember { mutableStateOf("") }
    var client by remember { mutableStateOf<OpenCodeV2Client?>(null) }
    var session by remember { mutableStateOf<String?>(null) }
    var sessions by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var messages by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var permissions by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var forms by remember { mutableStateOf<List<JsonObject>>(emptyList()) }
    var prompt by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Enter your OpenCode 2.0.31 server address.") }
    var busy by remember { mutableStateOf(false) }
    var confirmLocalStart by remember { mutableStateOf(false) }
    var isLocal by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun action(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Request failed" }
            finally { busy = false }
        }
    }
    fun connectLocal() = action {
        require(password.isNotBlank()) { "Enter the password configured in Termux first" }
        val api = OpenCodeV2Client(TermuxLocalServer.URL, password)
        val existing = try { api.info() } catch (e: ApiException) { throw e } catch (_: IOException) { null }
        if (existing == null) {
            ContextCompat.startForegroundService(context, TermuxLocalServer.startIntent())
            status = "Starting the local Termux server…"
        }
        var info = existing
        repeat(20) {
            if (info == null) {
                delay(1500)
                info = try { api.info() } catch (e: ApiException) { throw e } catch (_: IOException) { null }
            }
        }
        val ready = info ?: error("Local server did not start. Check Termux installation, external-app access, password and logs.")
        require(ready.version.startsWith("2.")) { "The local server is not OpenCode 2.x" }
        val page = api.sessions()
        address = TermuxLocalServer.URL
        client = api; isLocal = true; sessions = page.data; status = "Connected to local server: ${ready.version}"
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) connectLocal() else status = "Termux command permission was denied."
    }
    if (confirmLocalStart) AlertDialog(
        onDismissRequest = { confirmLocalStart = false },
        title = { Text("Start on this TV with Termux?") },
        text = { Text("Requires Termux and a compatible OpenCode 2.x server installed and configured separately. Termux must allow external apps. That setting permits other authorized apps to run commands in Termux too. The launch requires a password in Termux and binds to this TV only. Existing servers are not controlled by this app.") },
        confirmButton = { TextButton(onClick = {
            confirmLocalStart = false
            if (ContextCompat.checkSelfPermission(context, TermuxLocalServer.PERMISSION) == PackageManager.PERMISSION_GRANTED) connectLocal()
            else permissionLauncher.launch(TermuxLocalServer.PERMISSION)
        }) { Text("Start local server") } },
        dismissButton = { TextButton(onClick = { confirmLocalStart = false }) { Text("Cancel") } },
    )
    // Re-check when returning from Termux. Do not automatically start another server:
    // Termux/Android may have stopped it, or a previous start may still be in progress.
    DisposableEffect(context, client, isLocal) {
        val owner = context as? LifecycleOwner
        val api = client
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isLocal && api != null) scope.launch {
                try {
                    val info = api.info()
                    status = "Local server connected: ${info.version}"
                } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    status = "Local server unavailable. Check Termux, then disconnect and start it again."
                }
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(client, session) {
        val api = client ?: return@LaunchedEffect
        val id = session ?: return@LaunchedEffect
        while (true) {
            try { messages = api.messages(id); permissions = api.permissions(id); forms = api.forms(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Refresh failed" }
            delay(3000)
        }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF10141E)).padding(horizontal = 40.dp, vertical = 24.dp)) {
        Text("OpenCode 2.x · TV (experimental)", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text(status, color = Color(0xFFFFD98E))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvAction("Open Termux", !busy) {
                val intent = context.packageManager.getLaunchIntentForPackage("com.termux")
                if (intent == null) status = "Termux is not installed or cannot be opened."
                else try {
                    context.startActivity(intent)
                } catch (_: Exception) { status = "Could not open Termux on this TV." }
            }
            Text("Use Home or Recents to return. Termux runs the server in the background.", color = Color.White, modifier = Modifier.padding(top = 16.dp))
        }
        Spacer(Modifier.height(6.dp))
        if (client == null) {
            Text("Start locally with a separately configured Termux installation, or connect to a running 2.0.31 server. HTTP sends the password unencrypted; use a trusted network or HTTPS.", color = Color.White)
            OutlinedTextField(address, { address = it }, label = { Text("Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Password or pairing token") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvAction("Start on this TV", !busy && password.isNotBlank()) { confirmLocalStart = true }
                TvAction("Connect", !busy) { action {
                    val api = OpenCodeV2Client(address, password)
                    val info = api.info()
                    require(info.version.startsWith("2.")) { "This screen requires an OpenCode 2.x server" }
                    val page = api.sessions()
                    client = api; isLocal = false; sessions = page.data; status = "Connected: ${info.version}. Showing the newest 100 sessions."
                } }
                TvAction("Classic app", true, onExit)
            }
        } else if (session == null) {
            val api = client!!
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvAction("New session", !busy) { action { session = api.create(); messages = emptyList(); status = "Session created" } }
                TvAction("Refresh", !busy) { action { sessions = api.sessions().data; status = "Sessions refreshed" } }
                TvAction("Disconnect", !busy) { client = null; isLocal = false; password = ""; sessions = emptyList() }
                TvAction("Classic app", true, onExit)
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                items(sessions) { item ->
                    val id = (item["id"] as? JsonPrimitive)?.contentOrNull
                    val title = (item["title"] as? JsonPrimitive)?.contentOrNull ?: id ?: "Untitled"
                    if (id != null) TvAction(title, !busy) { session = id; messages = emptyList(); status = title }
                }
            }
        } else {
            val api = client!!
            val id = session!!
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvAction("Sessions", !busy) { session = null; messages = emptyList(); permissions = emptyList(); forms = emptyList() }
                TvAction("Stop generation", !busy) { action { api.interrupt(id); status = "Stop requested" } }
                TvAction("Refresh", !busy) { action { messages = api.messages(id); status = "Messages refreshed" } }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                permissions.forEach { request ->
                    val requestId = (request["id"] as? JsonPrimitive)?.contentOrNull
                    val actionName = (request["action"] as? JsonPrimitive)?.contentOrNull ?: "Unknown action"
                    val resources = (request["resources"] as? JsonArray)?.joinToString("\n") { (it as? JsonPrimitive)?.contentOrNull ?: it.toString() }.orEmpty()
                    val message = (request["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    Text("Permission requested: $actionName\n$resources\n$message", color = Color.Yellow)
                    if (requestId != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvAction("Allow once", !busy) { action { api.replyPermission(id, requestId, "once"); permissions = api.permissions(id); status = "Permission allowed once" } }
                        TvAction("Reject", !busy) { action { api.replyPermission(id, requestId, "reject"); permissions = api.permissions(id); status = "Permission rejected" } }
                    }
                }
                forms.forEach { form ->
                    val formId = (form["id"] as? JsonPrimitive)?.contentOrNull
                    if (formId != null) key(formId) {
                        TvQuestion(form, !busy) { answer -> action {
                            api.replyForm(id, formId, answer); forms = api.forms(id); status = "Answer sent"
                        } }
                    }
                }
                messages.mapNotNull(::v2MessageText).forEach { Text(it, color = Color.White, modifier = Modifier.padding(vertical = 6.dp)) }
            }
            OutlinedTextField(prompt, { prompt = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            TvAction("Send", !busy && prompt.isNotBlank()) { action {
                val text = prompt
                // Do not retry on errors: the server may already have accepted the message.
                try { api.prompt(id, text) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    status = "Send result unknown. Check messages before retrying: ${e.message}"
                    return@action
                }
                prompt = ""; status = "Sent"; messages = api.messages(id)
            } }
        }
    }
}

@Composable
private fun TvQuestion(form: JsonObject, enabled: Boolean, submit: (JsonObject) -> Unit) {
    val title = (form["title"] as? JsonPrimitive)?.contentOrNull ?: "Question"
    val fields = (form["fields"] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    val supported = fields.isNotEmpty() && fields.size == (form["fields"] as? JsonArray)?.size && fields.all {
        val type = (it["type"] as? JsonPrimitive)?.contentOrNull
        (type == "string" || type == "multiselect") && it["key"] is JsonPrimitive && it["when"] == null && it["hidden"] == null
    }
    val answers = remember { mutableStateMapOf<String, List<String>>() }
    Text("Question: $title", color = Color.Yellow)
    if (!supported) {
        Text("This question type needs another 2.x client: ${form["fields"] ?: ""}", color = Color.Yellow)
        return
    }
    fields.forEach { field ->
        val fieldKey = (field["key"] as JsonPrimitive).content
        val multiple = (field["type"] as JsonPrimitive).content == "multiselect"
        val fieldTitle = (field["title"] as? JsonPrimitive)?.contentOrNull ?: fieldKey
        val description = (field["description"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val selected = answers[fieldKey].orEmpty()
        Text("$fieldTitle\n$description", color = Color.White)
        (field["options"] as? JsonArray)?.forEach { raw ->
            val option = raw as? JsonObject
            val value = (option?.get("value") as? JsonPrimitive)?.contentOrNull
            val label = (option?.get("label") as? JsonPrimitive)?.contentOrNull
            if (value != null) TvAction("${if (value in selected) "✓ " else ""}${label ?: value}", enabled) {
                answers[fieldKey] = if (multiple) {
                    if (value in selected) selected - value else selected + value
                } else listOf(value)
            }
        }
        if ((field["custom"] as? JsonPrimitive)?.contentOrNull == "true" || field["options"] == null) {
            var custom by remember(fieldKey) { mutableStateOf("") }
            OutlinedTextField(custom, { custom = it }, label = { Text("Custom answer") }, modifier = Modifier.fillMaxWidth(), enabled = enabled)
            TvAction("Use custom answer", enabled && custom.isNotBlank()) {
                answers[fieldKey] = if (multiple) (selected + custom).distinct() else listOf(custom)
            }
        }
        if (selected.isNotEmpty()) Text("Selected: ${selected.joinToString(", ")}", color = Color.White)
    }
    TvAction("Submit answer", enabled) {
        val result = buildJsonObject {
            fields.forEach { field ->
                val fieldKey = (field["key"] as JsonPrimitive).content
                val selected = answers[fieldKey].orEmpty()
                if (selected.isNotEmpty()) {
                    if ((field["type"] as JsonPrimitive).content == "multiselect") put(fieldKey, JsonArray(selected.map { JsonPrimitive(it) }))
                    else put(fieldKey, selected.first())
                }
            }
        }
        submit(result)
    }
}

@Composable
private fun TvAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.padding(4.dp).onFocusChanged { focused = it.isFocused }
        .border(if (focused) 4.dp else 0.dp, if (focused) Color.Yellow else Color.Transparent)) { Text(text) }
}
// i18n-ignore-end
