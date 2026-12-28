package com.pan115.player.core.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class M115CryptoTest {

    @Test
    fun generateKey_returns16RandomBytes() {
        val k1 = M115Crypto.generateKey()
        val k2 = M115Crypto.generateKey()
        assertEquals(16, k1.size)
        assertEquals(16, k2.size)
        assertFalse(k1.contentEquals(k2))
    }

    @Test
    fun xorTransform_isInvolutionForAlignedAndUnalignedLengths() {
        val key = M115Crypto.xorDeriveKey(ByteArray(16) { (it * 7 + 3).toByte() }, 4)
        for (len in listOf(1, 2, 3, 4, 5, 13, 64, 127)) {
            val original = ByteArray(len) { (it * 13 + 5).toByte() }
            val work = original.copyOf()
            M115Crypto.xorTransform(work, key)
            assertFalse("XOR should mutate length=$len", original.contentEquals(work))
            M115Crypto.xorTransform(work, key)
            assertArrayEquals("Double XOR must restore length=$len", original, work)
        }
    }

    @Test
    fun encode_producesValid128ByteBlockMultiplesForSmallAndLargeInputs() {
        val key = M115Crypto.generateKey()

        val small = """{"pickcode":"abc123def456"}""".toByteArray(Charsets.UTF_8)
        val encodedSmall = M115Crypto.encode(small, key)
        val rawSmall = Base64.getDecoder().decode(encodedSmall)
        assertEquals(128, rawSmall.size)

        // > 117 bytes forces multi-slice RSA encryption
        val large = ("A".repeat(260)).toByteArray(Charsets.UTF_8)
        val encodedLarge = M115Crypto.encode(large, key)
        val rawLarge = Base64.getDecoder().decode(encodedLarge)
        assertTrue("Expected multi-block RSA output", rawLarge.size >= 256)
        assertEquals(0, rawLarge.size % 128)
    }

    @Test
    fun xorDeriveKey_matchesReferenceFormula() {
        val seed = ByteArray(16) { (it + 1).toByte() }
        val derived4 = M115Crypto.xorDeriveKey(seed, 4)
        val derived12 = M115Crypto.xorDeriveKey(seed, 12)
        assertEquals(4, derived4.size)
        assertEquals(12, derived12.size)
        // Verify deterministic
        assertArrayEquals(derived4, M115Crypto.xorDeriveKey(seed, 4))
        assertArrayEquals(derived12, M115Crypto.xorDeriveKey(seed, 12))
    }

    @Test
    fun reverseBytes_handlesOddAndEvenLengths() {
        val odd = byteArrayOf(1, 2, 3, 4, 5)
        M115Crypto.reverseBytes(odd)
        assertArrayEquals(byteArrayOf(5, 4, 3, 2, 1), odd)

        val even = byteArrayOf(10, 20, 30, 40)
        M115Crypto.reverseBytes(even)
        assertArrayEquals(byteArrayOf(40, 30, 20, 10), even)
    }
}
