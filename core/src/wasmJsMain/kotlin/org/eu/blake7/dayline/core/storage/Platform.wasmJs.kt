package org.eu.blake7.dayline.core.storage

import kotlinx.serialization.json.Json

actual fun createKVStore(): KVStore = LocalStorageKV

/** Same-origin proxy: the Worker serving this page also proxies portal fetches. */
actual fun proxyBaseUrl(): String? = jsOrigin()

// Top-level so Kotlin/Wasm accepts the js() body.
private fun jsOrigin(): String? = js("globalThis.location.origin")

/** Browsers have no keystore: secrets stay in memory for the tab's lifetime only. */
actual fun createSecureStore(): SecureStore = MemorySecureStore()

// js(...) bodies must live in top-level functions on Kotlin/Wasm.
private fun jsGet(key: String): String? = js("globalThis.localStorage.getItem(key)")
private fun jsPut(key: String, value: String): Unit = js("globalThis.localStorage.setItem(key, value)")
private fun jsRemove(key: String): Unit = js("globalThis.localStorage.removeItem(key)")
private fun jsClear(): Unit = js("globalThis.localStorage.clear()")
private fun jsAll(): Map<String, String> {
    // Wasm interop returns primitives only: snapshot as JSON, parse on the Kotlin side.
    val raw = jsAllJson()
    return runCatching { Json.decodeFromString<Map<String, String>>(raw) }.getOrNull() ?: emptyMap()
}

private fun jsAllJson(): String = js(
    """
    (() => {
        const out = {};
        for (let i = 0; i < globalThis.localStorage.length; i++) {
            const k = globalThis.localStorage.key(i);
            out[k] = globalThis.localStorage.getItem(k);
        }
        return JSON.stringify(out);
    })()
    """,
)

private object LocalStorageKV : KVStore {
    override fun get(key: String): String? = jsGet(key)
    override fun put(key: String, value: String) = jsPut(key, value)
    override fun remove(key: String) = jsRemove(key)
    override fun clear() = jsClear()
    override fun all(): Map<String, String> = jsAll()
}
