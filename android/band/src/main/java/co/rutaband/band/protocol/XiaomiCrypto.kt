package co.rutaband.band.protocol

import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Session keys derived from the band's auth key and the two nonces. */
class SessionKeys(
    val decryptionKey: ByteArray,
    val encryptionKey: ByteArray,
    val decryptionNonce: ByteArray,
    val encryptionNonce: ByteArray,
)

object XiaomiCrypto {

    fun hmacSha256(key: ByteArray, vararg parts: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        parts.forEach { mac.update(it) }
        return mac.doFinal()
    }

    /**
     * 64 bytes of key material:
     * K1 = HMAC(phoneNonce || watchNonce, secretKey), then Ti = HMAC(K1, T(i-1) || "miwear-auth" || i).
     */
    fun deriveKeyMaterial(secretKey: ByteArray, phoneNonce: ByteArray, watchNonce: ByteArray): ByteArray {
        val k1 = hmacSha256(phoneNonce + watchNonce, secretKey)
        val label = "miwear-auth".toByteArray(Charsets.US_ASCII)
        val out = ByteArray(64)
        var previous = ByteArray(0)
        var filled = 0
        var counter = 1
        while (filled < out.size) {
            previous = hmacSha256(k1, previous, label, byteArrayOf(counter.toByte()))
            val n = minOf(previous.size, out.size - filled)
            System.arraycopy(previous, 0, out, filled, n)
            filled += n
            counter++
        }
        return out
    }

    fun deriveSessionKeys(secretKey: ByteArray, phoneNonce: ByteArray, watchNonce: ByteArray): SessionKeys {
        val m = deriveKeyMaterial(secretKey, phoneNonce, watchNonce)
        return SessionKeys(
            decryptionKey = m.copyOfRange(0, 16),
            encryptionKey = m.copyOfRange(16, 32),
            decryptionNonce = m.copyOfRange(32, 36),
            encryptionNonce = m.copyOfRange(36, 40),
        )
    }

    /** V2 framing: AES-CTR where the IV is the key itself. */
    fun ctr(key: ByteArray, data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(key))
        return cipher.doFinal(data)
    }

    /** 12-byte CCM nonce: 4-byte session nonce || int32 LE 0 || int32 LE counter. */
    fun ccmNonce(sessionNonce: ByteArray, counter: Int): ByteArray {
        val n = ByteArray(12)
        System.arraycopy(sessionNonce, 0, n, 0, 4)
        for (i in 0 until 4) n[8 + i] = (counter ushr (8 * i)).toByte()
        return n
    }
}

/**
 * AES-CCM (NIST SP 800-38C / RFC 3610), written out because the Android JCE has no CCM mode.
 * Supports any nonce length 7..13 and tag lengths 4..16, with optional associated data.
 */
object AesCcm {

    private fun ecb(key: ByteArray): Cipher =
        Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES")) }

    private fun counterBlock(nonce: ByteArray, i: Long): ByteArray {
        val l = 15 - nonce.size
        val block = ByteArray(16)
        block[0] = (l - 1).toByte()
        System.arraycopy(nonce, 0, block, 1, nonce.size)
        for (j in 0 until l) block[15 - j] = (i ushr (8 * j)).toByte()
        return block
    }

    private fun cbcMac(aes: Cipher, nonce: ByteArray, aad: ByteArray, payload: ByteArray, tagLen: Int): ByteArray {
        val l = 15 - nonce.size
        val b0 = ByteArray(16)
        b0[0] = (((if (aad.isNotEmpty()) 1 else 0) shl 6) or (((tagLen - 2) / 2) shl 3) or (l - 1)).toByte()
        System.arraycopy(nonce, 0, b0, 1, nonce.size)
        var len = payload.size.toLong()
        for (j in 0 until l) { b0[15 - j] = (len and 0xFF).toByte(); len = len ushr 8 }

        val stream = java.io.ByteArrayOutputStream()
        stream.write(b0)
        if (aad.isNotEmpty()) {
            require(aad.size < 0xFF00) { "large AAD not supported" }
            stream.write(aad.size ushr 8); stream.write(aad.size and 0xFF)
            stream.write(aad)
            val pad = (16 - (aad.size + 2) % 16) % 16
            stream.write(ByteArray(pad))
        }
        stream.write(payload)
        stream.write(ByteArray((16 - payload.size % 16) % 16))
        val blocks = stream.toByteArray()

        var x = ByteArray(16)
        var off = 0
        while (off < blocks.size) {
            val y = ByteArray(16) { (x[it].toInt() xor blocks[off + it].toInt()).toByte() }
            x = aes.doFinal(y)
            off += 16
        }
        return x.copyOf(tagLen)
    }

    private fun ctrXor(aes: Cipher, nonce: ByteArray, data: ByteArray): ByteArray {
        val out = ByteArray(data.size)
        var i = 0
        var counter = 1L
        while (i < data.size) {
            val ks = aes.doFinal(counterBlock(nonce, counter++))
            val n = minOf(16, data.size - i)
            for (j in 0 until n) out[i + j] = (data[i + j].toInt() xor ks[j].toInt()).toByte()
            i += n
        }
        return out
    }

    fun encrypt(key: ByteArray, nonce: ByteArray, plaintext: ByteArray, tagLen: Int = 4, aad: ByteArray = ByteArray(0)): ByteArray {
        val aes = ecb(key)
        val tag = cbcMac(aes, nonce, aad, plaintext, tagLen)
        val s0 = aes.doFinal(counterBlock(nonce, 0))
        val encTag = ByteArray(tagLen) { (tag[it].toInt() xor s0[it].toInt()).toByte() }
        return ctrXor(aes, nonce, plaintext) + encTag
    }

    /** Returns null when the tag does not match. */
    fun decrypt(key: ByteArray, nonce: ByteArray, ciphertext: ByteArray, tagLen: Int = 4, aad: ByteArray = ByteArray(0)): ByteArray? {
        if (ciphertext.size < tagLen) return null
        val aes = ecb(key)
        val body = ciphertext.copyOfRange(0, ciphertext.size - tagLen)
        val plain = ctrXor(aes, nonce, body)
        val s0 = aes.doFinal(counterBlock(nonce, 0))
        val expected = cbcMac(aes, nonce, aad, plain, tagLen)
        val given = ByteArray(tagLen) { (ciphertext[body.size + it].toInt() xor s0[it].toInt()).toByte() }
        return if (expected.contentEquals(given)) plain else null
    }
}
