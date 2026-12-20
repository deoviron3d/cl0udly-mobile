package app.ocmobile.data

import app.ocmobile.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Reviewing the agent's edits per file: "Keep" just marks the file as reviewed,
 * "Undo" returns the file to how it was before the edits. If the server gave the old content (before), write it,
 * otherwise revert the patch: each @@ block is found in the file and changed back. Only for the server on the phone.
 */
object Review {
    /** A file in Ubuntu by its path from the diff: absolute or relative to the session folder. */
    private fun target(directory: String?, file: String): File =
        Graph.paths.host(if (file.startsWith("/")) file else (directory ?: "/root").trimEnd('/') + "/" + file)

    suspend fun undo(directory: String?, file: String, before: String?, patch: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val f = target(directory, file)
            when {
                before != null -> if (before.isEmpty() && patchCreates(patch)) f.delete() else f.writeText(before)
                patch != null -> {
                    if (patchCreates(patch)) { f.delete(); return@runCatching }
                    f.writeText(reverse(f.readText(), patch))
                }
                else -> error("No change data for $file")
            }
        }
    }

    private fun patchCreates(patch: String?) = patch != null && patch.lineSequence().any { it.startsWith("--- /dev/null") } // i18n-ignore

    /** Reverts complete hunks only when their current content has one unambiguous match. */
    fun reverse(after: String, patch: String): String = reversePatch(after, patch)
}
