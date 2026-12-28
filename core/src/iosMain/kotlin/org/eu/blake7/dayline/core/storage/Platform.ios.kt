package org.eu.blake7.dayline.core.storage

import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.Cleaner
import kotlin.native.ref.createCleaner
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSUserDefaults
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword

actual fun createKVStore(): KVStore = UserDefaultsKV()

actual fun proxyBaseUrl(): String? = null

actual fun createSecureStore(): SecureStore = KeychainSecureStore()

/** NSUserDefaults with a dayline. prefix so `all()` only sees app data. */
private class UserDefaultsKV : KVStore {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun get(key: String): String? = defaults.stringForKey(PREFIX + key)

    override fun put(key: String, value: String) = defaults.setObject(value, forKey = PREFIX + key)

    override fun remove(key: String) = defaults.removeObjectForKey(PREFIX + key)

    override fun clear() {
        all().keys.forEach { defaults.removeObjectForKey(PREFIX + it) }
        defaults.synchronize()
    }

    override fun all(): Map<String, String> = buildMap {
        val dict = defaults.dictionaryRepresentation()
        for ((rawKey, rawValue) in dict) {
            val k = rawKey as? String ?: continue
            if (k.startsWith(PREFIX) && rawValue is String) {
                put(k.removePrefix(PREFIX), rawValue)
            }
        }
    }

    private companion object {
        const val PREFIX = "dayline."
    }
}

/**
 * Secrets in the iOS Keychain (kSecClassGenericPassword) via multiplatform-settings'
 * KeychainSettings, accessible after first unlock on this device only.
 */
@OptIn(
    ExperimentalForeignApi::class,
    ExperimentalSettingsApi::class,
    ExperimentalSettingsImplementation::class,
    ExperimentalNativeApi::class,
)
private class KeychainSecureStore : SecureStore {
    private val cfService = CFBridgingRetain("org.eu.blake7.dayline.secrets")
    private val serviceCleaner: Cleaner = createCleaner(cfService) { CFBridgingRelease(it) }
    private val settings = KeychainSettings(
        kSecClass to kSecClassGenericPassword,
        kSecAttrService to cfService,
        kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
    )

    override suspend fun putSecret(key: String, value: String) = settings.putString(key, value)

    override suspend fun getSecret(key: String): String? = settings.getStringOrNull(key)

    override suspend fun removeSecret(key: String) = settings.remove(key)

    override suspend fun clearAll() = settings.clear()
}
