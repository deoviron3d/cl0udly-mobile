package app.ocmobile

import app.ocmobile.api.NamedItem
import app.ocmobile.data.nativeCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NativeCommandTest {
    private val commands = listOf(NamedItem("review", source = "command"), NamedItem("docs:search", source = "mcp"), NamedItem("website", source = "skill"))

    @Test fun parsesArgumentsWithoutExpandingThem() {
        assertEquals("review" to "\"one two\" three", nativeCommand("/review \"one two\" three", commands))
        assertEquals("docs:search" to "hello\nworld", nativeCommand("/docs:search\nhello\nworld", commands))
        assertEquals("review" to "", nativeCommand("/review", commands))
    }

    @Test fun leavesSkillsUnknownCommandsAndOrdinaryTextAlone() {
        assertNull(nativeCommand("/website hello", commands))
        assertNull(nativeCommand("/unknown", commands))
        assertNull(nativeCommand("please /review", commands))
        assertNull(nativeCommand("/", commands))
    }
}
