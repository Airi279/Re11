package com.example.system

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encryption utilities:
 * 1. Device-local AES-256-GCM backed by Android Keystore (`loc:v1:...`) for DataStore secrets.
 * 2. Room-passcode AES-256-GCM (`enc:v1:...`) for transient/synced Firebase payloads.
 *
 * Both decoders pass through legacy plaintext values unchanged so existing installations
 * migrate transparently without losing saved accounts or settings.
 */
object CryptoVault {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val LOCAL_KEY_ALIAS = "icecream_local_vault_key_v1"
    private const val LOCAL_PREFIX = "loc:v1:"
    private const val CLOUD_PREFIX = "enc:v1:"
    private const val GCM_TRANSFORM = "AES/GCM/NoPadding"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 20_000

    private val secureRandom = SecureRandom()
    private val roomKeyCache = ConcurrentHashMap<String, SecretKeySpec>()
    private val keyStoreLock = Any()

    @Volatile
    private var cachedLocalKey: SecretKey? = null

    fun isLocalEncrypted(value: String): Boolean = value.startsWith(LOCAL_PREFIX)

    fun isCloudEncrypted(value: String): Boolean = value.startsWith(CLOUD_PREFIX)

    private fun getOrCreateLocalKey(): SecretKey {
        cachedLocalKey?.let { return it }
        synchronized(keyStoreLock) {
            cachedLocalKey?.let { return it }
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = runCatching { ks.getKey(LOCAL_KEY_ALIAS, null) as? SecretKey }.getOrNull()
            if (existing != null) {
                cachedLocalKey = existing
                return existing
            }
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                LOCAL_KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            gen.init(spec)
            val created = gen.generateKey()
            cachedLocalKey = created
            return created
        }
    }

    fun encryptLocal(plain: String): String {
        if (plain.isEmpty()) return ""
        if (isLocalEncrypted(plain)) return plain
        return runCatching {
            val key = getOrCreateLocalKey()
            val cipher = Cipher.getInstance(GCM_TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ct, 0, combined, iv.size, ct.size)
            LOCAL_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse {
            plain
        }
    }

    fun decryptLocalResult(stored: String): Result<String> {
        if (stored.isEmpty()) return Result.success("")
        if (!isLocalEncrypted(stored)) return Result.success(stored)
        return runCatching {
            val b64 = stored.removePrefix(LOCAL_PREFIX)
            val combined = Base64.decode(b64, Base64.NO_WRAP)
            require(combined.size > GCM_IV_BYTES) { "Invalid encrypted blob" }
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val ct = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(GCM_TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateLocalKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }
    }

    fun decryptLocal(stored: String): String =
        decryptLocalResult(stored).getOrDefault("")

    private fun deriveRoomKey(passcode: String): SecretKeySpec {
        val normalized = passcode.trim()
        roomKeyCache[normalized]?.let { return it }
        val salt = "icecream-room-v1:$normalized".toByteArray(Charsets.UTF_8)
        val spec = PBEKeySpec(normalized.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val derived = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val keySpec = SecretKeySpec(derived, "AES")
        if (roomKeyCache.size > 16) roomKeyCache.clear()
        roomKeyCache[normalized] = keySpec
        return keySpec
    }

    fun encryptForRoom(plain: String, passcode: String): String {
        if (plain.isEmpty() || passcode.trim().length < 3) return plain
        if (isCloudEncrypted(plain)) return plain
        return runCatching {
            val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance(GCM_TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, deriveRoomKey(passcode), GCMParameterSpec(GCM_TAG_BITS, iv))
            val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ct.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ct, 0, combined, iv.size, ct.size)
            CLOUD_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse {
            plain
        }
    }

    fun decryptForRoom(stored: String, passcode: String): String {
        if (stored.isEmpty()) return ""
        if (!isCloudEncrypted(stored)) return stored
        if (passcode.trim().length < 3) return ""
        return runCatching {
            val b64 = stored.removePrefix(CLOUD_PREFIX)
            val combined = Base64.decode(b64, Base64.NO_WRAP)
            require(combined.size > GCM_IV_BYTES) { "Invalid room encrypted blob" }
            val iv = combined.copyOfRange(0, GCM_IV_BYTES)
            val ct = combined.copyOfRange(GCM_IV_BYTES, combined.size)
            val cipher = Cipher.getInstance(GCM_TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, deriveRoomKey(passcode), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
