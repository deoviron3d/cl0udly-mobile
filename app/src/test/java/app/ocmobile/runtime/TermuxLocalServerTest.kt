package app.ocmobile.runtime

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TermuxLocalServerTest {
    @Test fun intentUsesFixedLoopbackCommandAndDoesNotContainSecrets() {
        val intent = TermuxLocalServer.startIntent()
        assertEquals("com.termux", intent.component?.packageName)
        assertEquals("com.termux.app.RunCommandService", intent.component?.className)
        assertEquals("/data/data/com.termux/files/usr/bin/bash", intent.getStringExtra("com.termux.RUN_COMMAND_PATH"))
        val args = intent.getStringArrayExtra("com.termux.RUN_COMMAND_ARGUMENTS")!!
        assertEquals(listOf("-l", "-c"), args.take(2))
        assertTrue(args[2].contains("--hostname 127.0.0.1 --port 4096"))
        assertTrue(args[2].contains("OPENCODE_SERVER_PASSWORD"))
        assertFalse(intent.hasExtra("com.termux.RUN_COMMAND_STDIN"))
    }
}
