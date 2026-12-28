package com.pan115.player.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionComparatorTest {

    @Test
    fun isRemoteNewer_handlesStandardSemVerAndMultiDigitNumbers() {
        assertTrue(AppVersionComparator.isRemoteNewer("0.1.0", "v0.2.0"))
        assertTrue(AppVersionComparator.isRemoteNewer("0.2.0", "v0.10.0"))
        assertTrue(AppVersionComparator.isRemoteNewer("0.9.9", "1.0.0"))
        assertTrue(AppVersionComparator.isRemoteNewer("1.0", "v1.0.1"))

        assertFalse(AppVersionComparator.isRemoteNewer("0.1.0", "v0.1.0"))
        assertFalse(AppVersionComparator.isRemoteNewer("v0.2.0", "0.1.9"))
        assertFalse(AppVersionComparator.isRemoteNewer("1.0.0", "v0.99.99"))
    }

    @Test
    fun isRemoteNewer_handlesPreReleaseVersionsCorrectly() {
        assertTrue(AppVersionComparator.isRemoteNewer("1.0.0-beta.1", "1.0.0"))
        assertTrue(AppVersionComparator.isRemoteNewer("1.0.0-alpha.1", "1.0.0-beta.1"))
        assertTrue(AppVersionComparator.isRemoteNewer("1.0.0-beta.2", "1.0.0-beta.10"))
        assertFalse(AppVersionComparator.isRemoteNewer("1.0.0", "1.0.0-rc.1"))
        assertFalse(AppVersionComparator.isRemoteNewer("1.0.0-beta.2", "1.0.0-beta.2"))
    }

    @Test
    fun extractSha256_parsesGithubDigestAndSha256SumFiles() {
        val hex = "2852a69c3b1fbf03e2ee18450bc9d1a0f8c1234567890abcdef1234567890abc"
        assertEquals(hex, AppVersionComparator.extractSha256("sha256:$hex"))
        assertEquals(hex, AppVersionComparator.extractSha256("${hex.uppercase()}  115s-v0.1.0-android.apk\n"))
        assertNull(AppVersionComparator.extractSha256("not-a-valid-hash"))
        assertNull(AppVersionComparator.extractSha256(null))
    }
}
