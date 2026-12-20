package app.ocmobile

import app.ocmobile.data.syncCandidates
import app.ocmobile.data.recordableSyncVersions
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncPlanTest {
    @Test fun skipsBusyAndUnchangedSessions() {
        val snapshot = mapOf("changed" to 3L, "same" to 2L, "busy" to 4L, "new" to 1L)
        val ledger = mapOf("changed" to 1L, "same" to 2L, "busy" to 0L)
        assertEquals(mapOf("changed" to 3L, "new" to 1L), syncCandidates(snapshot, setOf("busy")) { ledger[it] })
    }

    @Test fun busySessionIsEligibleAfterItFinishes() {
        val snapshot = mapOf("task" to 42L)
        assertEquals(emptyMap<String, Long>(), syncCandidates(snapshot, setOf("task")) { null })
        assertEquals(snapshot, syncCandidates(snapshot, emptySet()) { null })
    }
    @Test fun recordsOnlyObservedIdleVersions() {
        val before = mapOf("idle" to 1L, "busy" to 2L)
        // A newer version or new chat seen after the pass must not replace the original snapshot.
        val recorded = recordableSyncVersions(before, setOf("busy"))
        assertEquals(mapOf("idle" to 1L), recorded)
        assertEquals(mapOf("idle" to 3L, "new" to 1L), syncCandidates(mapOf("idle" to 3L, "new" to 1L), emptySet()) { recorded[it] })
    }
}
