package com.pan115.player.core.crypto

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64

/**
 * Pure JVM implementation of 115's M115 payload encryption/decryption
 * used by proapi.115.com/app/chrome/downurl and proapi.115.com/android/2.0/ufile/download.
 */
object M115Crypto {

    private val RSA_N = BigInteger(
        "8686980c0f5a24c4b9d43020cd2c22703ff3f450756529058b1cf88f09b86021" +
            "36477198a6e2683149659bd122c33592fdb5ad47944ad1ea4d36c6b172aad633" +
            "8c3bb6ac6227502d010993ac967d1aef00f0c8e038de2e4d3bc2ec368af2e9f1" +
            "0a6f1eda4f7262f136420c07c331b871bf139f74f3010e3c4fe57df3afb71683",
        16
    )
    private val RSA_E = BigInteger("10001", 16)
    private val KEY_LENGTH = RSA_N.bitLength() / 8 // 128 bytes

    private val XOR_KEY_SEED = byteArrayOf(
        0xf0.toByte(), 0xe5.toByte(), 0x69.toByte(), 0xae.toByte(), 0xbf.toByte(), 0xdc.toByte(), 0xbf.toByte(), 0x8a.toByte(),
        0x1a.toByte(), 0x45.toByte(), 0xe8.toByte(), 0xbe.toByte(), 0x7d.toByte(), 0xa6.toByte(), 0x73.toByte(), 0xb8.toByte(),
        0xde.toByte(), 0x8f.toByte(), 0xe7.toByte(), 0xc4.toByte(), 0x45.toByte(), 0xda.toByte(), 0x86.toByte(), 0xc4.toByte(),
        0x9b.toByte(), 0x64.toByte(), 0x8b.toByte(), 0x14.toByte(), 0x6a.toByte(), 0xb4.toByte(), 0xf1.toByte(), 0xaa.toByte(),
        0x38.toByte(), 0x01.toByte(), 0x35.toByte(), 0x9e.toByte(), 0x26.toByte(), 0x69.toByte(), 0x2c.toByte(), 0x86.toByte(),
        0x00.toByte(), 0x6b.toByte(), 0x4f.toByte(), 0xa5.toByte(), 0x36.toByte(), 0x34.toByte(), 0x62.toByte(), 0xa6.toByte(),
        0x2a.toByte(), 0x96.toByte(), 0x68.toByte(), 0x18.toByte(), 0xf2.toByte(), 0x4a.toByte(), 0xfd.toByte(), 0xbd.toByte(),
        0x6b.toByte(), 0x97.toByte(), 0x8f.toByte(), 0x4d.toByte(), 0x8f.toByte(), 0x89.toByte(), 0x13.toByte(), 0xb7.toByte(),
        0x6c.toByte(), 0x8e.toByte(), 0x93.toByte(), 0xed.toByte(), 0x0e.toByte(), 0x0d.toByte(), 0x48.toByte(), 0x3e.toByte(),
        0xd7.toByte(), 0x2f.toByte(), 0x88.toByte(), 0xd8.toByte(), 0xfe.toByte(), 0xfe.toByte(), 0x7e.toByte(), 0x86.toByte(),
        0x50.toByte(), 0x95.toByte(), 0x4f.toByte(), 0xd1.toByte(), 0xeb.toByte(), 0x83.toByte(), 0x26.toByte(), 0x34.toByte(),
        0xdb.toByte(), 0x66.toByte(), 0x7b.toByte(), 0x9c.toByte(), 0x7e.toByte(), 0x9d.toByte(), 0x7a.toByte(), 0x81.toByte(),
        0x32.toByte(), 0xea.toByte(), 0xb6.toByte(), 0x33.toByte(), 0xde.toByte(), 0x3a.toByte(), 0xa9.toByte(), 0x59.toByte(),
        0x34.toByte(), 0x66.toByte(), 0x3b.toByte(), 0xaa.toByte(), 0xba.toByte(), 0x81.toByte(), 0x60.toByte(), 0x48.toByte(),
        0xb9.toByte(), 0xd5.toByte(), 0x81.toByte(), 0x9c.toByte(), 0xf8.toByte(), 0x6c.toByte(), 0x84.toByte(), 0x77.toByte(),
        0xff.toByte(), 0x54.toByte(), 0x78.toByte(), 0x26.toByte(), 0x5f.toByte(), 0xbe.toByte(), 0xe8.toByte(), 0x1e.toByte(),
        0x36.toByte(), 0x9f.toByte(), 0x34.toByte(), 0x80.toByte(), 0x5c.toByte(), 0x45.toByte(), 0x2c.toByte(), 0x9b.toByte(),
        0x76.toByte(), 0xd5.toByte(), 0x1b.toByte(), 0x8f.toByte(), 0xcc.toByte(), 0xc3.toByte(), 0xb8.toByte(), 0xf5.toByte()
    )

    private val XOR_CLIENT_KEY = byteArrayOf(
        0x78.toByte(), 0x06.toByte(), 0xad.toByte(), 0x4c.toByte(),
        0x33.toByte(), 0x86.toByte(), 0x5d.toByte(), 0x18.toByte(),
        0x4c.toByte(), 0x01.toByte(), 0x3f.toByte(), 0x46.toByte()
    )

    private val secureRandom = SecureRandom()

    fun generateKey(): ByteArray {
        val key = ByteArray(16)
        secureRandom.nextBytes(key)
        return key
    }

    fun encode(input: ByteArray, key: ByteArray): String {
        require(key.size == 16) { "M115 key must be 16 bytes" }
        val payload = input.copyOf()
        xorTransform(payload, xorDeriveKey(key, 4))
        reverseBytes(payload)
        xorTransform(payload, XOR_CLIENT_KEY)

        val buf = ByteArray(16 + payload.size)
        System.arraycopy(key, 0, buf, 0, 16)
        System.arraycopy(payload, 0, buf, 16, payload.size)

        return Base64.getEncoder().encodeToString(rsaEncrypt(buf))
    }

    fun decode(input: String, key: ByteArray): ByteArray {
        require(key.size == 16) { "M115 key must be 16 bytes" }
        val raw = Base64.getDecoder().decode(input.trim())
        val decrypted = rsaDecrypt(raw)
        require(decrypted.size >= 16) { "Decrypted M115 payload too short: ${decrypted.size}" }

        val serverKey = decrypted.copyOfRange(0, 16)
        val output = decrypted.copyOfRange(16, decrypted.size)
        xorTransform(output, xorDeriveKey(serverKey, 12))
        reverseBytes(output)
        xorTransform(output, xorDeriveKey(key, 4))
        return output
    }

    internal fun xorDeriveKey(seed: ByteArray, size: Int): ByteArray {
        val key = ByteArray(size)
        for (i in 0 until size) {
            val sum = ((seed[i].toInt() and 0xff) + (XOR_KEY_SEED[size * i].toInt() and 0xff)) and 0xff
            val xored = sum xor (XOR_KEY_SEED[size * (size - i - 1)].toInt() and 0xff)
            key[i] = xored.toByte()
        }
        return key
    }

    internal fun xorTransform(data: ByteArray, key: ByteArray) {
        val dataSize = data.size
        val keySize = key.size
        val mod = dataSize % 4
        if (mod > 0) {
            for (i in 0 until mod) {
                data[i] = (data[i].toInt() xor key[i % keySize].toInt()).toByte()
            }
        }
        for (i in mod until dataSize) {
            data[i] = (data[i].toInt() xor key[(i - mod) % keySize].toInt()).toByte()
        }
    }

    internal fun reverseBytes(data: ByteArray) {
        var i = 0
        var j = data.size - 1
        while (i < j) {
            val tmp = data[i]
            data[i] = data[j]
            data[j] = tmp
            i++
            j--
        }
    }

    internal fun rsaEncrypt(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var offset = 0
        val maxSlice = KEY_LENGTH - 11
        while (offset < input.size) {
            val sliceSize = minOf(maxSlice, input.size - offset)
            val slice = input.copyOfRange(offset, offset + sliceSize)
            rsaEncryptSlice(slice, out)
            offset += sliceSize
        }
        return out.toByteArray()
    }

    private fun rsaEncryptSlice(input: ByteArray, out: ByteArrayOutputStream) {
        val padSize = KEY_LENGTH - input.size - 3
        val padData = ByteArray(padSize)
        secureRandom.nextBytes(padData)

        val buf = ByteArray(KEY_LENGTH)
        buf[0] = 0
        buf[1] = 2
        for (i in 0 until padSize) {
            val unsigned = padData[i].toInt() and 0xff
            buf[2 + i] = ((unsigned % 0xff) + 0x01).toByte()
        }
        buf[padSize + 2] = 0
        System.arraycopy(input, 0, buf, padSize + 3, input.size)

        val msg = BigInteger(1, buf)
        val encrypted = msg.modPow(RSA_E, RSA_N).toUnsignedBytes()
        if (encrypted.size < KEY_LENGTH) {
            out.write(ByteArray(KEY_LENGTH - encrypted.size))
        }
        out.write(encrypted)
    }

    internal fun rsaDecrypt(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var offset = 0
        while (offset < input.size) {
            val sliceSize = minOf(KEY_LENGTH, input.size - offset)
            val slice = input.copyOfRange(offset, offset + sliceSize)
            rsaDecryptSlice(slice, out)
            offset += sliceSize
        }
        return out.toByteArray()
    }

    private fun rsaDecryptSlice(input: ByteArray, out: ByteArrayOutputStream) {
        val msg = BigInteger(1, input)
        val ret = msg.modPow(RSA_E, RSA_N).toUnsignedBytes()
        for (i in 1 until ret.size) {
            if (ret[i] == 0.toByte()) {
                out.write(ret, i + 1, ret.size - i - 1)
                break
            }
        }
    }

    private fun BigInteger.toUnsignedBytes(): ByteArray {
        val signed = toByteArray()
        return if (signed.size > 1 && signed[0] == 0.toByte()) {
            signed.copyOfRange(1, signed.size)
        } else {
            signed
        }
    }
}
