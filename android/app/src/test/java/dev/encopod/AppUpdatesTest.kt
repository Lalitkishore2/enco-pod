package dev.encopod

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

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
        assertEquals("a".repeat(64),newerRelease("$row\r\n",14)?.sha256)
        for (invalid in listOf(row.drop(1),"$row\n$row",row.replace(file,"../$file"),
            row.replace(file,"https://example.org/$file"),row+".exe",row.replace("15.apk","-1.apk"))) {
            assertThrows(IllegalArgumentException::class.java) { newerRelease(invalid,14) }
        }
    }

    @Test fun downloadMustMatchThePublishedHashAndSizeLimit() {
        val hash="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val next=newerRelease(hash.uppercase()+"  Enco-Pod-0.1.6-beta-22.apk",21)!!
        val output=ByteArrayOutputStream()
        copyVerified("abc".byteInputStream(),output,next,3)
        assertEquals("abc",output.toString())
        for (input in listOf("", "ab", "abd", "abcd")) {
            assertThrows(IllegalArgumentException::class.java) {
                copyVerified(input.byteInputStream(),ByteArrayOutputStream(),next,3)
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            copyVerified("abc".byteInputStream(),ByteArrayOutputStream(),next,2)
        }
    }

    @Test fun packageVersionAndSigningIdentityMustAllMatch() {
        val own=UpdateIdentity("dev.encopod",21,setOf("release"))
        val next=own.copy(build=22)
        assertTrue(own.accepts(next,22))
        assertFalse(own.accepts(next.copy(id="com.other"),22))
        assertFalse(own.accepts(next.copy(signers=setOf("release","second")),22))
        assertFalse(own.accepts(next.copy(signers=setOf("other")),22))
        assertFalse(own.copy(signers=emptySet()).accepts(next.copy(signers=emptySet()),22))
        assertFalse(own.accepts(next,23))
        assertFalse(own.accepts(own,21))
        assertFalse(own.accepts(own.copy(build=20),20))
    }

    @Test fun idleUpdatesNeedConsentAndNeverRetryADeclinedBuild() {
        assertTrue(shouldInstallIdle(true,true,true,22,0))
        assertFalse(shouldInstallIdle(false,true,true,22,0))
        assertFalse(shouldInstallIdle(true,false,true,22,0))
        assertFalse(shouldInstallIdle(true,true,false,22,0))
        assertFalse(shouldInstallIdle(true,true,true,22,22))
        assertTrue(shouldInstallIdle(true,true,true,23,22))
    }
}
