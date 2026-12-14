package org.eu.blake7.dayline.core.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android needs an app context before any store can be built. Call once from the
 * entry Activity, before creating the app model.
 */
fun initDayline(context: Context) {
    appContext = context.applicationContext
}

private lateinit var appContext: Context

actual fun createKVStore(): KVStore = SharedPreferencesKV("dayline")

actual fun proxyBaseUrl(): String? = null

private class SharedPreferencesKV(name: String) : KVStore {
    private val prefs = appContext.getSharedPreferences(name, Context.MODE_PRIVATE)

    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()
    override fun remove(key: String) = prefs.edit().remove(key).apply()
    override fun clear() = prefs.edit().clear().apply()
    override fun all(): Map<String, String> =
        prefs.all.mapValues { it.value.toString() }
}

actual fun createSecureStore(): SecureStore = KeystoreSecureStore()

/**
 * Secrets encrypted with an AES-256/GCM key held in the Android Keystore (hardware
 * backed where the device supports it); only ciphertext is written to SharedPreferences.
 */
private class KeystoreSecureStore : SecureStore {

    private val prefs = appContext.getSharedPreferences("dayline_secure", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override suspend fun putSecret(key: String, value: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val ciphertext = cipher.doFinal(value.encodeToByteArray())
            prefs.edit()
                .putString(key, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(ivKey(key), Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .apply()
        }
    }

    override suspend fun getSecret(key: String): String? = runCatching {
        val stored = prefs.getString(key, null) ?: return null
        val iv = prefs.getString(ivKey(key), null) ?: return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            key(),
            GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)),
        )
        cipher.doFinal(Base64.decode(stored, Base64.NO_WRAP)).decodeToString()
    }.getOrNull()

    override suspend fun removeSecret(key: String) {
        prefs.edit().remove(key).remove(ivKey(key)).apply()
    }

    override suspend fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun ivKey(key: String) = "$key.iv"

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "dayline-secrets"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
