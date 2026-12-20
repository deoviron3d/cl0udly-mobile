package app.ocmobile.runtime

import android.content.Intent

/** An explicitly configured Termux installation owns this process and its files, not cl0udly. */
internal object TermuxLocalServer {
    const val PERMISSION = "com.termux.permission.RUN_COMMAND"
    const val URL = "http://127.0.0.1:4096"

    // No user input, tokens or credentials are passed through the intent (Termux may log it).
    // The user configures the password and provider in Termux's own login profile.
    fun startIntent(): Intent = Intent("com.termux.RUN_COMMAND").apply {
        setClassName("com.termux", "com.termux.app.RunCommandService")
        putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
        putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-l", "-c", SCRIPT))
        putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
    }

    // Refuse an unauthenticated server, even though it is bound to loopback: other apps share loopback.
    private const val SCRIPT = """if [ -z "${'$'}OPENCODE_SERVER_PASSWORD" ]; then echo 'Set OPENCODE_SERVER_PASSWORD in ~/.profile first' >&2; exit 1; fi; exec opencode serve --hostname 127.0.0.1 --port 4096"""
}
