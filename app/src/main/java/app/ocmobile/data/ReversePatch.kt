package app.ocmobile.data

/** Reverse only complete, unambiguous unified-diff hunks. Never guess where a change belongs. */
internal fun reversePatch(after: String, patch: String): String {
    val header = Regex("^@@ -(\\d+)(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@.*$")
    data class Hunk(val before: MutableList<String> = mutableListOf(), val after: MutableList<String> = mutableListOf(), val beforeCount: Int, val afterCount: Int)
    val hunks = mutableListOf<Hunk>()
    var hunk: Hunk? = null
    val patchLines = patch.split('\n').let { if (it.lastOrNull() == "") it.dropLast(1) else it }
    for (line in patchLines) {
        if (line.startsWith("@@")) {
            val m = header.matchEntire(line) ?: error("Invalid change data; can't undo safely")
            val oldCount = m.groupValues[2].ifEmpty { "1" }.toIntOrNull() ?: error("Invalid change data; can't undo safely")
            val newCount = m.groupValues[4].ifEmpty { "1" }.toIntOrNull() ?: error("Invalid change data; can't undo safely")
            hunk = Hunk(beforeCount = oldCount, afterCount = newCount).also { hunks.add(it) }
        } else if (hunk != null) {
            when {
                line.startsWith("\\ No newline") -> error("Can't safely undo a change without a final newline") // i18n-ignore
                line.startsWith(" ") -> { hunk.before.add(line.substring(1)); hunk.after.add(line.substring(1)) }
                line.startsWith("+") -> hunk.after.add(line.substring(1))
                line.startsWith("-") -> hunk.before.add(line.substring(1))
                else -> error("Invalid change data; can't undo safely")
            }
        }
    }
    check(hunks.isNotEmpty()) { "No change data to undo" }
    check(hunks.all { it.before.size == it.beforeCount && it.after.size == it.afterCount }) { "Incomplete change data; can't undo safely" }
    var lines = after.split('\n').toMutableList()
    for (change in hunks.asReversed()) {
        val block = change.after
        check(block.isNotEmpty()) { "Can't safely locate this change" }
        val candidates = (0..(lines.size - block.size)).filter { lines.subList(it, it + block.size) == block }
        check(candidates.size == 1) { "The file changed or the change is ambiguous; can't undo safely" }
        val at = candidates.single()
        lines = (lines.subList(0, at) + change.before + lines.subList(at + block.size, lines.size)).toMutableList()
    }
    return lines.joinToString("\n")
}
