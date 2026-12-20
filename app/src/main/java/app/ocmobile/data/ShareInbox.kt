package app.ocmobile.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import app.ocmobile.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * "Share → Ask OpenCode" from any app. Text and files go into the input of a new chat.
 * Files are copied right away: access to someone else's content:// doesn't last long.
 */
object ShareInbox {
    class Shared(val text: String, val uris: List<Uri>, val failed: Boolean = false)

    val pending = MutableStateFlow<Shared?>(null)
    private const val MAX_FILE_BYTES = 256L * 1024 * 1024
    private const val MAX_SHARE_BYTES = 512L * 1024 * 1024

    fun take(ctx: Context, i: Intent) {
        val text = listOfNotNull(i.getStringExtra(Intent.EXTRA_SUBJECT), i.getStringExtra(Intent.EXTRA_TEXT))
            .filter { it.isNotBlank() }.distinct().joinToString("\n")
        @Suppress("DEPRECATION")
        val streams: List<Uri> = when (i.action) {
            Intent.ACTION_SEND_MULTIPLE -> (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM)).orEmpty()
            else -> listOfNotNull(if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM))
        }
        val app = ctx.applicationContext
        Graph.scope.launch(Dispatchers.IO) {
            val dir = File(app.cacheDir, "camera/shared").apply { mkdirs() }
            // another app could "share" file:// paths or our own provider's addresses to make us copy our private
            // files (API keys) into a message: only other apps' content:// files are taken
            var remaining = MAX_SHARE_BYTES
            var failed = false
            val candidates = streams.filter { it.scheme == "content" && it.authority != app.packageName + ".files" }
            if (candidates.size != streams.size || candidates.size > 10) failed = true
            val local = candidates.take(10).mapNotNull { u ->
                var file: File? = null
                try {
                    val name = sharedFileName(Attachments.describe(app, u).name)
                    // A unique directory avoids overwriting a file from another share with the same name.
                    val shareDir = java.nio.file.Files.createTempDirectory(dir.toPath(), "share-").toFile()
                    val f = File(shareDir, name).also { file = it }
                    val input = app.contentResolver.openInputStream(u) ?: throw java.io.IOException("Could not read shared file") // i18n-ignore
                    val size = input.use { inp -> f.outputStream().use { out -> copySharedFile(inp, out, minOf(MAX_FILE_BYTES, remaining)) } }
                    val uri = FileProvider.getUriForFile(app, app.packageName + ".files", f)
                    remaining -= size
                    uri
                } catch (e: Exception) {
                    file?.let { it.delete(); it.parentFile?.delete() }
                    failed = true
                    null
                }
            }
            if (text.isNotBlank() || local.isNotEmpty() || failed) pending.value = Shared(text, local, failed)
        }
    }
}
