package app.ocmobile

import app.ocmobile.data.reversePatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReversePatchTest {
    @Test fun reversesCompleteHunkAndPreservesFinalNewline() {
        val patch = "--- a/file\n+++ b/file\n@@ -1,3 +1,3 @@\n first\n-old\n+new\n last\n"
        assertEquals("first\nold\nlast\n", reversePatch("first\nnew\nlast\n", patch))
    }

    @Test fun reversesMultipleHunks() {
        val patch = "@@ -1 +1 @@\n-one\n+ONE\n@@ -4 +4 @@\n-four\n+FOUR\n"
        assertEquals("one\ntwo\nthree\nfour\n", reversePatch("ONE\ntwo\nthree\nFOUR\n", patch))
    }

    @Test fun rejectsAmbiguousOrChangedContent() {
        val patch = "@@ -1 +1 @@\n-old\n+new\n"
        assertThrows(IllegalStateException::class.java) { reversePatch("new\nnew\n", patch) }
        assertThrows(IllegalStateException::class.java) { reversePatch("different\n", patch) }
    }

    @Test fun rejectsIncompleteOrUnlocatableHunks() {
        assertThrows(IllegalStateException::class.java) { reversePatch("new\n", "@@ -1,2 +1,2 @@\n-old\n+new\n") }
        assertThrows(IllegalStateException::class.java) { reversePatch("remaining\n", "@@ -1 +0,0 @@\n-deleted\n") }
        assertThrows(IllegalStateException::class.java) { reversePatch("new", "@@ -1 +1 @@\n-old\n+new\n\\ No newline at end of file\n") }
        assertThrows(IllegalStateException::class.java) { reversePatch("new\n", "not a patch") }
    }
}
