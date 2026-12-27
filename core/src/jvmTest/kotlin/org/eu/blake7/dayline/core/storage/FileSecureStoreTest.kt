package org.eu.blake7.dayline.core.storage

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class FileSecureStoreTest {

    private fun tempDir(): File = Files.createTempDirectory("dayline-store-test").toFile()

    @Test
    fun secretsRoundTripAcrossInstancesAndAreEncryptedAtRest() = runBlocking {
        val dir = tempDir()
        val first = FileSecureStore(dir)
        first.putSecret("account:sk", "super-secret-cookie")
        assertEquals("super-secret-cookie", first.getSecret("account:sk"))

        // A fresh instance (next app launch) still reads the secret.
        val second = FileSecureStore(dir)
        assertEquals("super-secret-cookie", second.getSecret("account:sk"))

        // Plaintext must not appear in the file on disk.
        val raw = File(dir, "secrets.properties").readText()
        assertFalse(raw.contains("super-secret-cookie"))

        second.removeSecret("account:sk")
        assertNull(FileSecureStore(dir).getSecret("account:sk"))

        val third = FileSecureStore(dir)
        third.putSecret("a", "1")
        third.putSecret("b", "2")
        third.clearAll()
        assertNull(FileSecureStore(dir).getSecret("a"))
        assertNull(FileSecureStore(dir).getSecret("b"))
    }

    @Test
    fun missingKeyFileIsRegeneratedWithoutCrashing() = runBlocking {
        val dir = tempDir()
        val store = FileSecureStore(dir)
        store.putSecret("x", "value")
        assertTrue(File(dir, "key").exists())
        File(dir, "key").delete()
        // Old ciphertext can't be decrypted with the new key; it degrades to null.
        assertNull(store.getSecret("x"))
        // And the store still works for new values.
        store.putSecret("x", "fresh")
        assertEquals("fresh", FileSecureStore(dir).getSecret("x"))
    }
}
