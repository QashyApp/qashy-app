package com.qashyapp.qashy.lock

import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Argon2 only runs on Android, so a fast stand-in takes its place here. */
class KeyVaultTest {

    private val vaults = KeyVault(
        hasher = { password, salt, _ ->
            MessageDigest.getInstance("SHA-256").run {
                update(salt)
                digest(password)
            }
        },
    )

    private val key = vaults.newDatabaseKey()
    private val vault = vaults.lock(key, "correct horse".toByteArray())

    @Test
    fun `the right password gives the key back`() {
        assertArrayEquals(key, vaults.unlock(vault, "correct horse".toByteArray()))
    }

    @Test
    fun `a wrong password gives nothing`() {
        assertNull(vaults.unlock(vault, "correct horsf".toByteArray()))
    }

    @Test
    fun `the key is not readable in the saved bytes`() {
        val saved = vault.toBytes()
        assertFalse((0..saved.size - key.size).any { saved.copyOfRange(it, it + key.size).contentEquals(key) })
    }

    @Test
    fun `saving and reading a vault keeps it working`() {
        val read = Vault.fromBytes(vault.toBytes())
        assertNotNull(read)
        assertEquals(HashCost(64 * 1024, 3, 4), read!!.cost)
        assertArrayEquals(key, vaults.unlock(read, "correct horse".toByteArray()))
    }

    @Test
    fun `changing the password keeps the database key`() {
        val again = vaults.lock(key, "battery staple".toByteArray())
        assertArrayEquals(key, vaults.unlock(again, "battery staple".toByteArray()))
        assertNull(vaults.unlock(again, "correct horse".toByteArray()))
    }

    @Test
    fun `two vaults never share a salt or a nonce`() {
        val other = vaults.lock(key, "correct horse".toByteArray())
        assertFalse(other.salt.contentEquals(vault.salt))
        assertFalse(other.iv.contentEquals(vault.iv))
    }

    @Test
    fun `a damaged file is refused`() {
        val saved = vault.toBytes()
        assertNull(Vault.fromBytes(saved.copyOf(saved.size - 1)))
        assertNull(Vault.fromBytes(saved + 0))
        assertNull(Vault.fromBytes(byteArrayOf()))
        // Asking for two terabytes of memory to check a password.
        assertNull(Vault.fromBytes(saved.copyOf().also { it[1] = 0x7f }))
    }
}
