package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class FailureNoteTest {
    @Test fun includesTheCauseAndLocationWithoutMessagesOrFilePaths() {
        val cause = SecurityException("Sesh ANC at 01:23:45:67:89:AB")
        cause.stackTrace = arrayOf(
            StackTraceElement("android.os.Parcel", "readException", "Personal info", 42),
            StackTraceElement("dev.encopod.BudsService", "checkProfile", "/secret/path", 173))
        val text = failureNote(RuntimeException("user data", cause))
        assertTrue(text.contains("SecurityException"))
        assertTrue(text.contains("BudsService.checkProfile:173"))
        for (secret in listOf("Sesh", "01:23", "user data", "secret", "Personal")) {
            assertFalse(text.contains(secret))
        }
    }

    @Test fun arbitraryNamesAndLongTracesAreBounded() {
        val ex = IllegalStateException()
        ex.stackTrace = Array(500) { StackTraceElement("device label", "personal data", "file", 8) }
        assertEquals("IllegalStateException", failureNote(ex))
    }
}
