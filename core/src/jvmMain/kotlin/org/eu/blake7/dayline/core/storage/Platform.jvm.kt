package org.eu.blake7.dayline.core.storage

import java.util.prefs.Preferences

actual fun createKVStore(): KVStore = PreferencesKV

actual fun proxyBaseUrl(): String? = null

actual fun createSecureStore(): SecureStore = MemorySecureStore()

private object PreferencesKV : KVStore {
    private val prefs = Preferences.userNodeForPackage(SchoolStore::class.java)

    override fun get(key: String): String? = prefs.get(key, null)
    override fun put(key: String, value: String) = prefs.put(key, value)
    override fun remove(key: String) = prefs.remove(key)
    override fun clear() = prefs.clear()
    override fun all(): Map<String, String> =
        prefs.keys().associateWith { prefs.get(it, null) ?: "" }
}
