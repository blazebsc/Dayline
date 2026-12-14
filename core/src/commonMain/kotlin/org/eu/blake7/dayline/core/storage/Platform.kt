package org.eu.blake7.dayline.core.storage

/**
 * Tiny key-value store interface, which is the whole surface Dayline needs. Owning this
 * interface (instead of pulling in a settings library) keeps every platform impl
 * trivial and the wasm/js side free of external version churn.
 */
interface KVStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
    fun clear()

    /** Every entry, for the export bundle. */
    fun all(): Map<String, String>
}

expect fun createKVStore(): KVStore

/**
 * Base URL of the CORS proxy the web build routes portal fetches through (the
 * Worker serving the app also proxies, see worker/). Null everywhere else:
 * native engines talk to portals directly.
 */
expect fun proxyBaseUrl(): String?

/**
 * Secrets (portal passwords, session keys). Implementations must never write secrets
 * to storage unencrypted; on platforms without a keystore (the web) the store keeps
 * secrets in memory only and the app re-asks for credentials after a restart.
 */
interface SecureStore {
    suspend fun putSecret(key: String, value: String)
    suspend fun getSecret(key: String): String?
    suspend fun removeSecret(key: String)
    suspend fun clearAll()
}

expect fun createSecureStore(): SecureStore

/** Non-persistent store: the web (browsers have no keystore) and tests. */
class MemorySecureStore : SecureStore {
    private val map = mutableMapOf<String, String>()

    override suspend fun putSecret(key: String, value: String) { map[key] = value }
    override suspend fun getSecret(key: String): String? = map[key]
    override suspend fun removeSecret(key: String) { map.remove(key) }
    override suspend fun clearAll() { map.clear() }
}

/** In-memory KV: tests, and the fallback when a platform store is unavailable. */
class MemoryKVStore : KVStore {
    private val map = mutableMapOf<String, String>()

    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
    override fun clear() { map.clear() }
    override fun all(): Map<String, String> = map.toMap()
}
