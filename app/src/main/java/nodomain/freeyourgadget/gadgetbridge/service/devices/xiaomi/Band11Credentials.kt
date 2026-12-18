/* This file is part of MyBand Personal (AGPL-3.0-or-later). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.xiaomi

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores the Band 11 credential outside both the preferences export and Android backup. */
object Band11Credentials {
    private const val ALIAS = "myband.band11.credentials"
    private const val PROVIDER = "AndroidKeyStore"
    private const val IV_BYTES = 12
    private const val TAG_BYTES = 16
    private val addressPattern = Regex("(?i)(?:[0-9a-f]{2}:){5}[0-9a-f]{2}")
    private val keyPattern = Regex("(?i)(?:0x)?([0-9a-f]{32})")

    @JvmStatic
    fun isValid(value: String): Boolean = keyPattern.matches(value.trim())

    @JvmStatic
    @Synchronized
    fun save(context: Context, address: String, value: String) {
        val key = requireNotNull(keyPattern.matchEntire(value.trim())).groupValues[1].lowercase(Locale.ROOT)
        val bytes = key.toByteArray(Charsets.US_ASCII)
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, wrappingKey(create = true))
            check(cipher.iv.size == IV_BYTES)
            cipher.updateAAD(normalizedAddress(address).toByteArray(Charsets.US_ASCII))
            val encrypted = cipher.iv + cipher.doFinal(bytes)
            val file = file(context, address)
            val stream = file.startWrite()
            try {
                stream.write(encrypted)
                file.finishWrite(stream)
            } catch (e: IOException) {
                file.failWrite(stream)
                throw e
            }
        } finally {
            bytes.fill(0)
        }
    }

    @JvmStatic
    @Synchronized
    fun load(context: Context, address: String): String? {
        try {
            val encrypted = file(context, address).readFully()
            if (encrypted.size != IV_BYTES + 32 + TAG_BYTES) return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                wrappingKey(create = false),
                GCMParameterSpec(TAG_BYTES * Byte.SIZE_BITS, encrypted, 0, IV_BYTES)
            )
            cipher.updateAAD(normalizedAddress(address).toByteArray(Charsets.US_ASCII))
            val plaintext = cipher.doFinal(encrypted, IV_BYTES, encrypted.size - IV_BYTES)
            return try {
                plaintext.toString(Charsets.US_ASCII).takeIf(::isValid)
            } finally {
                plaintext.fill(0)
            }
        } catch (_: GeneralSecurityException) {
            return null
        } catch (_: FileNotFoundException) {
            return null
        } catch (_: IOException) {
            return null
        }
    }

    @JvmStatic
    @Synchronized
    fun delete(context: Context, address: String) {
        if (addressPattern.matches(address)) file(context, address).delete()
    }

    private fun file(context: Context, address: String): AtomicFile =
        AtomicFile(File(context.noBackupFilesDir, "band11/" + normalizedAddress(address).replace(":", "")))

    private fun normalizedAddress(address: String): String {
        require(addressPattern.matches(address))
        return address.uppercase(Locale.ROOT)
    }

    private fun wrappingKey(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        val existing = store.getKey(ALIAS, null) as? SecretKey
        if (existing != null) return existing
        if (!create) throw GeneralSecurityException("Credential wrapping key unavailable")
        val parameters = KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(parameters)
            generateKey()
        }
    }
}
