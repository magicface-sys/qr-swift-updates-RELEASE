package com.example.data.website

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.domain.website.HostingProviderType
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class HostingProviderCredentials(
    val provider: HostingProviderType,
    val apiToken: String = "",
    val accountOrOwnerId: String = "",
    val targetRepoOrSiteId: String = ""
) {
    val isConfigured: Boolean
        get() = apiToken.isNotBlank() && when (provider) {
            HostingProviderType.CLOUDFLARE_PAGES -> accountOrOwnerId.isNotBlank()
            HostingProviderType.GITHUB_PAGES -> accountOrOwnerId.isNotBlank()
            HostingProviderType.NETLIFY, HostingProviderType.VERCEL -> true
        }
}

/**
 * Device-local encrypted credential vault for user-supplied hosting provider API tokens.
 * - Uses Android Keystore AES-256-GCM when available on device.
 * - Falls back to ephemeral in-memory storage only (never plaintext SharedPreferences) if Keystore is unavailable.
 * - Never uploads provider tokens to Firestore or logs their values.
 */
class WebsiteCredentialVault(context: Context) {

    companion object {
        private const val PREFS_NAME = "qr_swift_hosting_vault_enc"
        private const val KEY_ALIAS = "qr_swift_hosting_vault_aes_v1"
        private const val GCM_TAG_BITS = 128
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val ephemeralMemoryStore = mutableMapOf<HostingProviderType, HostingProviderCredentials>()

    fun saveCredentials(creds: HostingProviderCredentials) {
        ephemeralMemoryStore[creds.provider] = creds
        val payload = JSONObject().apply {
            put("apiToken", creds.apiToken.trim())
            put("accountOrOwnerId", creds.accountOrOwnerId.trim())
            put("targetRepoOrSiteId", creds.targetRepoOrSiteId.trim())
        }.toString()

        encryptWithAndroidKeystore(payload)?.let { encryptedBlob ->
            prefs.edit().putString("enc_${creds.provider.name}", encryptedBlob).apply()
        }
    }

    fun loadCredentials(provider: HostingProviderType): HostingProviderCredentials {
        ephemeralMemoryStore[provider]?.let { return it }
        val enc = prefs.getString("enc_${provider.name}", null) ?: return HostingProviderCredentials(provider)
        val decrypted = decryptWithAndroidKeystore(enc) ?: return HostingProviderCredentials(provider)
        return runCatching {
            val obj = JSONObject(decrypted)
            HostingProviderCredentials(
                provider = provider,
                apiToken = obj.optString("apiToken", ""),
                accountOrOwnerId = obj.optString("accountOrOwnerId", ""),
                targetRepoOrSiteId = obj.optString("targetRepoOrSiteId", "")
            ).also { ephemeralMemoryStore[provider] = it }
        }.getOrElse { HostingProviderCredentials(provider) }
    }

    fun clearCredentials(provider: HostingProviderType) {
        ephemeralMemoryStore.remove(provider)
        prefs.edit().remove("enc_${provider.name}").apply()
    }

    private fun getOrCreateKeystoreKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore")
        ks.load(null)
        if (ks.containsAlias(KEY_ALIAS)) {
            (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        } else {
            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }
    }.getOrNull()

    private fun encryptWithAndroidKeystore(plaintext: String): String? = runCatching {
        val key = getOrCreateKeystoreKey() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        "$ivB64:$ctB64"
    }.getOrNull()

    private fun decryptWithAndroidKeystore(blob: String): String? = runCatching {
        val parts = blob.split(":")
        if (parts.size != 2) return null
        val key = getOrCreateKeystoreKey() ?: return null
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()
}
