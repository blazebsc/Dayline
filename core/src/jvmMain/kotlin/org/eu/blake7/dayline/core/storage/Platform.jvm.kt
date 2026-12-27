package org.eu.blake7.dayline.core.storage

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import java.util.prefs.Preferences
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

actual fun createKVStore(): KVStore = PreferencesKV

actual fun proxyBaseUrl(): String? = null

actual fun createSecureStore(): SecureStore = FileSecureStore()

private object PreferencesKV : KVStore {
    private val prefs = Preferences.userNodeForPackage(SchoolStore::class.java)

    override fun get(key: String): String? = prefs.get(key, null)
    override fun put(key: String, value: String) = prefs.put(key, value)
    override fun remove(key: String) = prefs.remove(key)
    override fun clear() = prefs.clear()
    override fun all(): Map<String, String> =
        prefs.keys().associateWith { prefs.get(it, null) ?: "" }
}

/**
 * Desktop secret store: AES-256/GCM ciphertext in ~/.dayline/secrets.properties,
 * key in ~/.dayline/key (both owner-only where the filesystem supports POSIX
 * permissions). There is no OS keystore binding here, so this protects secrets at
 * rest from casual inspection/backups, not from code running as the same user.
 * Needed so saved portal logins survive a desktop restart.
 */
internal class FileSecureStore(
    private val dir: File = File(System.getProperty("user.home"), ".dayline"),
) : SecureStore {

    private val keyFile = File(dir, "key")
    private val secretsFile = File(dir, "secrets.properties")
    private val lock = Any()
    private val random = SecureRandom()

    override suspend fun putSecret(key: String, value: String) = synchronized(lock) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, randomIv()))
        val ciphertext = cipher.doFinal(value.encodeToByteArray())
        val combined = cipher.iv + ciphertext
        val props = loadProps()
        props.setProperty(encodeKey(key), Base64.getEncoder().encodeToString(combined))
        saveProps(props)
    }

    override suspend fun getSecret(key: String): String? = synchronized(lock) {
        runCatching {
            val raw = loadProps().getProperty(encodeKey(key)) ?: return null
            val combined = Base64.getDecoder().decode(raw)
            if (combined.size <= IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey(),
                GCMParameterSpec(TAG_BITS, combined.copyOfRange(0, IV_BYTES)),
            )
            cipher.doFinal(combined.copyOfRange(IV_BYTES, combined.size)).decodeToString()
        }.getOrNull()
    }

    override suspend fun removeSecret(key: String) = synchronized(lock) {
        val props = loadProps()
        if (props.remove(encodeKey(key)) != null) saveProps(props)
    }

    override suspend fun clearAll() = synchronized(lock) {
        if (secretsFile.exists()) secretsFile.delete()
    }

    private fun randomIv(): ByteArray = ByteArray(IV_BYTES).also(random::nextBytes)

    private fun secretKey(): SecretKeySpec {
        val key = if (keyFile.exists()) keyFile.readBytes() else ByteArray(0)
        val bytes = if (key.size == 32) key else {
            ByteArray(32).also(random::nextBytes).also { fresh ->
                dir.mkdirs()
                restrict(dir, directory = true)
                keyFile.writeBytes(fresh)
                restrict(keyFile)
            }
        }
        return SecretKeySpec(bytes, "AES")
    }

    private fun loadProps(): Properties = Properties().apply {
        if (secretsFile.exists()) {
            runCatching { secretsFile.inputStream().use { load(it) } }
        }
    }

    private fun saveProps(props: Properties) {
        dir.mkdirs()
        restrict(dir, directory = true)
        secretsFile.outputStream().use { props.store(it, "Dayline secrets") }
        restrict(secretsFile)
    }

    private fun restrict(file: File, directory: Boolean = false) {
        runCatching {
            val view = Files.getFileAttributeView(
                file.toPath(),
                java.nio.file.attribute.PosixFileAttributeView::class.java,
            ) ?: return
            val perms = if (directory) {
                PosixFilePermissions.fromString("rwx------")
            } else {
                PosixFilePermissions.fromString("rw-------")
            }
            view.setPermissions(perms.toSet())
        }
    }

    /** Property keys are arbitrary strings (usually prefixed ids); encode to be safe. */
    private fun encodeKey(key: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(key.encodeToByteArray())

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
