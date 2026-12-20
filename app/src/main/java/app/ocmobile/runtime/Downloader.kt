package app.ocmobile.runtime

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Download with progress and a sha256 check. Writes to .part and renames when done. */
object Downloader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun fetch(url: String, dest: File, sha256: String?, onProgress: (done: Long, total: Long) -> Unit) {
        dest.parentFile?.mkdirs()
        if (dest.exists() && (sha256 == null || sha256Of(dest) == sha256)) {
            onProgress(dest.length(), dest.length()); return
        }
        val part = File(dest.path + ".part")
        try {
            client.newCall(Request.Builder().url(url).header("User-Agent", "opencode-mobile").build()).execute().use { r ->
                if (!r.isSuccessful) error("Download $url: HTTP ${r.code}")
                val body = r.body
                val total = body.contentLength()
                val md = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var last = 0L
                part.outputStream().buffered(1 shl 16).use { out ->
                    val buf = ByteArray(1 shl 16)
                    val src = body.byteStream()
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (done - last > 128 * 1024) { last = done; onProgress(done, total) }
                    }
                }
                if (total >= 0 && done != total) error("Incomplete download for ${dest.name}: $done of $total bytes") // i18n-ignore
                val got = md.digest().joinToString("") { "%02x".format(it) }
                if (sha256 != null && got != sha256) {
                    part.delete()
                    error("Checksum mismatch for ${dest.name}: $got")
                }
                // Both files are in the same directory. On Android rename replaces atomically;
                // never delete the old destination first, so a failed update keeps working.
                if (!part.renameTo(dest)) error("Could not replace ${dest.name}") // i18n-ignore
                onProgress(done, total.takeIf { it > 0 } ?: done)
            }
        } catch (e: Exception) {
            part.delete()
            throw e
        }
    }

    fun sha256Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered(1 shl 16).use { i ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun getText(url: String): String =
        client.newCall(Request.Builder().url(url).header("User-Agent", "opencode-mobile").build()).execute().use {
            if (!it.isSuccessful) error("GET $url: HTTP ${it.code}")
            it.body.string()
        }
}
