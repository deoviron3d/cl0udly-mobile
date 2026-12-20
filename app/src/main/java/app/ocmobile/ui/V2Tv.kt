package app.ocmobile.ui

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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
    var prompt by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Enter your OpenCode 2.0.31 server address.") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun action(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Request failed" }
            finally { busy = false }
        }
    }
    LaunchedEffect(client, session) {
        val api = client ?: return@LaunchedEffect
        val id = session ?: return@LaunchedEffect
        while (true) {
            try { messages = api.messages(id) } catch (e: CancellationException) { throw e } catch (e: Exception) { status = e.message ?: "Refresh failed" }
            delay(3000)
        }
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF10141E)).padding(horizontal = 40.dp, vertical = 24.dp)) {
        Text("OpenCode 2.x · TV (experimental)", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        Text(status, color = Color(0xFFFFD98E))
        Spacer(Modifier.height(10.dp))
        if (client == null) {
            Text("Requires a running 2.0.31 server. HTTP sends the password unencrypted; use a trusted network or HTTPS.", color = Color.White)
            OutlinedTextField(address, { address = it }, label = { Text("Server URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text("Password or pairing token") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvAction("Connect", !busy) { action {
                    val api = OpenCodeV2Client(address, password)
                    val info = api.info()
                    require(info.version.startsWith("2.")) { "This screen requires an OpenCode 2.x server" }
                    val page = api.sessions()
                    client = api; sessions = page.data; status = "Connected: ${info.version}. Showing the newest 100 sessions."
                } }
                TvAction("Classic app", true, onExit)
            }
        } else if (session == null) {
            val api = client!!
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvAction("New session", !busy) { action { session = api.create(); messages = emptyList(); status = "Session created" } }
                TvAction("Refresh", !busy) { action { sessions = api.sessions().data; status = "Sessions refreshed" } }
                TvAction("Disconnect", !busy) { client = null; password = ""; sessions = emptyList() }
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
                TvAction("Sessions", !busy) { session = null; messages = emptyList() }
                TvAction("Stop generation", !busy) { action { api.interrupt(id); status = "Stop requested" } }
                TvAction("Refresh", !busy) { action { messages = api.messages(id); status = "Messages refreshed" } }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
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
private fun TvAction(text: String, enabled: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.padding(4.dp).onFocusChanged { focused = it.isFocused }
        .border(if (focused) 4.dp else 0.dp, if (focused) Color.Yellow else Color.Transparent)) { Text(text) }
}
// i18n-ignore-end
