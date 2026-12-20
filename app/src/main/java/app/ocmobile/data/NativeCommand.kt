package app.ocmobile.data

import app.ocmobile.api.NamedItem

/** Only a known slash command at the start of a message is an invocation. */
internal fun nativeCommand(text: String, commands: List<NamedItem>): Pair<String, String>? {
    if (!text.startsWith('/') || text.length == 1) return null
    val end = text.indexOfFirst { it.isWhitespace() }.let { if (it < 0) text.length else it }
    val name = text.substring(1, end)
    val command = commands.firstOrNull { it.name == name } ?: return null
    if (command.source == "skill") return null
    return name to text.substring(end).trim()
}
