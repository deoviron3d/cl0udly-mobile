package app.ocmobile.data

/** A sync pass only transfers changed sessions that are idle on both devices. */
internal fun syncCandidates(snapshot: Map<String, Long>, busy: Set<String>, lastSynced: (String) -> Long?): Map<String, Long> =
    snapshot.filter { (id, timestamp) -> id !in busy && lastSynced(id) != timestamp }

/** Only the original idle snapshot can be recorded after a successful pass. */
internal fun recordableSyncVersions(snapshot: Map<String, Long>, busy: Set<String>): Map<String, Long> =
    snapshot.filterKeys { it !in busy }
