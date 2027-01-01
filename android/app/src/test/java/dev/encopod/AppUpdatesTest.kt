package dev.encopod

import org.junit.Assert.*
import org.junit.Test

class AppUpdatesTest {
    @Test fun automaticChecksRespectOptOutAndOneDayInterval() {
        assertFalse(updateDue(false,0,100))
        assertTrue(updateDue(true,0,100))
        assertFalse(updateDue(true,100,86_400_099))
        assertTrue(updateDue(true,100,86_400_100))
        assertTrue(updateDue(true,100,80))
    }
    @Test fun onlyANewerBuildUnderTheReleaseHostIsOffered() {
        val file="Enco-Pod-0.1.6-beta-15.apk"
        val row="a".repeat(64)+"  "+file
        assertNull(newerRelease(row,15))
        assertNull(newerRelease(row,16))
        assertEquals("https://lalitkishore2.github.io/enco-pod/$file",newerRelease("$row\n",14)?.url)
        for (invalid in listOf(row.drop(1),"$row\n$row",row.replace(file,"../$file"),
            row.replace(file,"https://example.org/$file"),row+".exe",row.replace("15.apk","-1.apk"))) {
            assertThrows(IllegalArgumentException::class.java) { newerRelease(invalid,14) }
        }
    }
}
