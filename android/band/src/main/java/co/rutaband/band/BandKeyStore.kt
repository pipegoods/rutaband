package co.rutaband.band

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Guarda la clave de la pulsera cifrada con Android Keystore. Nunca sale del teléfono. */
class BandKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("band-key", Context.MODE_PRIVATE)

    val saved get() = prefs.contains(ENTRY)

    fun save(hex: String) {
        val key = parse(hex) ?: throw IllegalArgumentException("La clave debe tener 32 caracteres hexadecimales")
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        val blob = cipher.iv + cipher.doFinal(key)
        prefs.edit().putString(ENTRY, Base64.encodeToString(blob, Base64.NO_WRAP)).apply()
    }

    fun load(): ByteArray? {
        val blob = prefs.getString(ENTRY, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return runCatching {
            Cipher.getInstance(TRANSFORMATION).run {
                init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, blob, 0, IV_SIZE))
                doFinal(blob, IV_SIZE, blob.size - IV_SIZE)
            }
        }.getOrNull()
    }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build())
            generateKey()
        }
    }

    companion object {
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val ALIAS = "band_key"
        private const val ENTRY = "key"
        private const val IV_SIZE = 12

        internal fun parse(hex: String): ByteArray? = hex.trim().takeIf { Regex("[0-9a-fA-F]{32}").matches(it) }
            ?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray()
    }
}
