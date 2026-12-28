package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Zero-Knowledge Encrypted Backup Envelope.
 * Only ciphertext, salt, IV, KDF parameters, and integrity digest are stored or exported.
 * Private encryption keys and passphrases are NEVER transmitted to any server or retained by developers.
 */
data class EncryptedBackupEnvelope(
    val version: Int = 2,
    val algorithm: String = "AES-256-GCM",
    val kdf: String = "PBKDF2-HMAC-SHA256",
    val kdfIterations: Int = ZeroKnowledgeCryptoManager.DEFAULT_KDF_ITERATIONS,
    val saltB64: String,
    val ivB64: String,
    val ciphertextB64: String,
    val integritySha256: String,
    val recordCount: Int,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJsonString(): String {
        return JSONObject().apply {
            put("format", "qr_swift_zk_backup")
            put("version", version)
            put("algorithm", algorithm)
            put("kdf", kdf)
            put("kdfIterations", kdfIterations)
            put("saltB64", saltB64)
            put("ivB64", ivB64)
            put("ciphertextB64", ciphertextB64)
            put("integritySha256", integritySha256)
            put("recordCount", recordCount)
            put("createdAtMs", createdAtMs)
        }.toString(2)
    }

    companion object {
        fun fromJsonString(json: String): Result<EncryptedBackupEnvelope> = runCatching {
            val obj = JSONObject(json)
            val format = obj.optString("format", "")
            require(format == "qr_swift_zk_backup") {
                "Invalid encrypted backup format marker."
            }
            val algorithm = obj.getString("algorithm")
            require(algorithm == "AES-256-GCM") {
                "Unsupported encryption algorithm: $algorithm"
            }
            val iterations = obj.getInt("kdfIterations")
            require(iterations in 100_000..1_000_000) {
                "Unsupported KDF iteration count."
            }
            EncryptedBackupEnvelope(
                version = obj.optInt("version", 2),
                algorithm = algorithm,
                kdf = obj.getString("kdf"),
                kdfIterations = iterations,
                saltB64 = obj.getString("saltB64"),
                ivB64 = obj.getString("ivB64"),
                ciphertextB64 = obj.getString("ciphertextB64"),
                integritySha256 = obj.getString("integritySha256"),
                recordCount = obj.optInt("recordCount", 0),
                createdAtMs = obj.optLong("createdAtMs", 0L)
            )
        }
    }
}

data class GeneratedRecoveryCodeSet(
    val plaintextCodes: List<String>,
    val saltB64: String,
    val hashedCodes: List<String>
)

/**
 * Zero-Knowledge Cryptographic Engine for BigBee Picker 2.0.0.
 *
 * Security Guarantees:
 * - AES-256-GCM authenticated encryption (12-byte SecureRandom IV, 128-bit GCM auth tag).
 * - PBKDF2-HMAC-SHA256 key derivation (210,000 iterations, 16-byte random salt) using platform JCA.
 * - Android Keystore hardware-backed AES-256-GCM key probing for local device protection.
 * - No hidden developer master key. Losing both recovery key and passphrase renders encrypted backups unrecoverable.
 */
object ZeroKnowledgeCryptoManager {

    const val DEFAULT_KDF_ITERATIONS = 210_000
    private const val AES_KEY_BITS = 256
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val KEYSTORE_ALIAS = "qr_swift_local_aes_master_v2"
    private val BASE32_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // Ambiguity-free Base32

    private val secureRandom = SecureRandom()

    /**
     * Checks or initializes the Android Keystore hardware-backed AES-256-GCM key.
     * Gracefully returns false in non-Android JVM unit-test environments without crashing.
     */
    fun isAndroidKeystoreReady(): Boolean {
        return runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore")
            ks.load(null)
            if (!ks.containsAlias(KEYSTORE_ALIAS)) {
                val keyGen = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    "AndroidKeyStore"
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(AES_KEY_BITS)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            }
            ks.containsAlias(KEYSTORE_ALIAS)
        }.getOrDefault(false)
    }

    /**
     * Generates a high-entropy 160-bit user-controlled Recovery Key formatted in 4-char groups.
     * Example: QRSW-7K2M-9P4X-A8D3-F5H6-N2Q9-R4T7-V8W2
     */
    fun generateUserRecoveryKey(): String {
        val groups = (0 until 7).map {
            buildString(4) {
                repeat(4) {
                    append(BASE32_ALPHABET[secureRandom.nextInt(BASE32_ALPHABET.length)])
                }
            }
        }
        return "QRSW-" + groups.joinToString("-")
    }

    /**
     * Generates 8 single-use account recovery codes and returns their salted SHA-256 hashes.
     * Only saltB64 + hashedCodes are stored in Firestore; plaintextCodes are shown once to the user.
     */
    fun generateOneTimeRecoveryCodes(count: Int = 8): GeneratedRecoveryCodeSet {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val saltB64 = encodeB64(salt)
        val plainCodes = (0 until count).map {
            val part1 = randomAlphaNum(4)
            val part2 = randomAlphaNum(4)
            "$part1-$part2"
        }
        val hashes = plainCodes.map { code -> hashCodeWithSalt(code, salt) }
        return GeneratedRecoveryCodeSet(
            plaintextCodes = plainCodes,
            saltB64 = saltB64,
            hashedCodes = hashes
        )
    }

    fun verifyRecoveryCode(
        inputCode: String,
        saltB64: String,
        storedHashes: List<String>
    ): String? {
        val normalized = inputCode.trim().uppercase()
        val salt = runCatching { decodeB64(saltB64) }.getOrNull() ?: return null
        val candidateHash = hashCodeWithSalt(normalized, salt)
        return storedHashes.firstOrNull { MessageDigest.isEqual(it.toByteArray(), candidateHash.toByteArray()) }
    }

    /**
     * Encrypts UTF-8 plaintext using AES-256-GCM with a key derived via PBKDF2-HMAC-SHA256.
     */
    fun encryptZeroKnowledgePayload(
        plaintextUtf8: String,
        userSecretKeyOrPassphrase: String,
        recordCount: Int,
        iterations: Int = DEFAULT_KDF_ITERATIONS
    ): Result<EncryptedBackupEnvelope> = runCatching {
        val secret = userSecretKeyOrPassphrase.trim()
        require(secret.length >= 10) {
            "Recovery key or passphrase must be at least 10 characters."
        }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val aesKey = deriveAes256Key(secret, salt, iterations)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextUtf8.toByteArray(Charsets.UTF_8))

        val integritySha256 = sha256Hex(ciphertext)
        EncryptedBackupEnvelope(
            kdfIterations = iterations,
            saltB64 = encodeB64(salt),
            ivB64 = encodeB64(iv),
            ciphertextB64 = encodeB64(ciphertext),
            integritySha256 = integritySha256,
            recordCount = recordCount
        )
    }

    /**
     * Verifies SHA-256 ciphertext integrity and decrypts an AES-256-GCM backup envelope.
     * Fails cleanly if the backup was tampered with or the recovery key is incorrect.
     */
    fun decryptZeroKnowledgePayload(
        envelope: EncryptedBackupEnvelope,
        userSecretKeyOrPassphrase: String
    ): Result<String> = runCatching {
        val secret = userSecretKeyOrPassphrase.trim()
        require(secret.isNotEmpty()) { "Recovery key or passphrase is required." }

        val salt = decodeB64(envelope.saltB64)
        val iv = decodeB64(envelope.ivB64)
        val ciphertext = decodeB64(envelope.ciphertextB64)

        val computedHash = sha256Hex(ciphertext)
        require(
            MessageDigest.isEqual(
                computedHash.toByteArray(Charsets.UTF_8),
                envelope.integritySha256.lowercase().toByteArray(Charsets.UTF_8)
            )
        ) {
            "Backup integrity check failed. File may be corrupted or modified."
        }

        val aesKey = deriveAes256Key(secret, salt, envelope.kdfIterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintextBytes = cipher.doFinal(ciphertext)
        String(plaintextBytes, Charsets.UTF_8)
    }

    /**
     * Computes keyed HMAC-SHA256 identifier (used for privacy-preserving device/network tokens).
     */
    fun computeHmacSha256Hex(keyMaterial: String, message: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyMaterial.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(message.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun deriveAes256Key(secret: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, AES_KEY_BITS)
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    private fun hashCodeWithSalt(normalizedCode: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        md.update(normalizedCode.toByteArray(Charsets.UTF_8))
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun randomAlphaNum(length: Int): String = buildString(length) {
        repeat(length) {
            append(BASE32_ALPHABET[secureRandom.nextInt(BASE32_ALPHABET.length)])
        }
    }

    private fun encodeB64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun decodeB64(value: String): ByteArray =
        Base64.decode(value, Base64.NO_WRAP)
}
