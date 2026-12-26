package app.chaiapp

import app.chaiapp.core.secure.KeyVault
import app.chaiapp.core.secure.SecretKeySource
import app.chaiapp.core.secure.cleanApiKey
import app.chaiapp.feature.brew.secondsLeft
import java.io.File
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LogicTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val software = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val secret = "test-key-0123456789-abcdefghij"

    private fun vault(dir: File = folder.root) = KeyVault(dir, SecretKeySource { software })

    @Test
    fun timerRoundsUp() {
        assertEquals(10, secondsLeft(endAt = 10_000, now = 0))
        assertEquals(10, secondsLeft(10_000, 800))
        assertEquals(1, secondsLeft(10_000, 9_999))
        assertEquals(0, secondsLeft(10_000, 12_000))
    }

    @Test
    fun keyComesBackAndIsNotStoredInPlainText() {
        assertTrue(vault().save("gemini", secret))
        assertEquals(secret, vault().load("gemini"))
        val stored = folder.root.listFiles()!!.single().readBytes()
        assertFalse(String(stored, Charsets.ISO_8859_1).contains(secret))
    }

    @Test
    fun damagedOrForeignKeyFileGivesNothing() {
        vault().save("gemini", secret)
        val file = folder.root.listFiles()!!.single()
        file.copyTo(File(folder.root, "key-other.bin"))
        assertNull(vault().load("other"))
        file.writeBytes(file.readBytes().also { it[it.lastIndex] = (it.last() + 1).toByte() })
        assertNull(vault().load("gemini"))
        file.writeBytes(byteArrayOf(-5, 1, 2))
        assertNull(vault().load("gemini"))
        file.writeBytes(ByteArray(0))
        assertNull(vault().load("gemini"))
    }

    @Test
    fun deletedKeyIsGone() {
        vault().save("gemini", secret)
        vault().delete("gemini")
        assertNull(vault().load("gemini"))
    }

    @Test
    fun pastedKeyIsCleaned() {
        assertEquals(secret, cleanApiKey("  $secret\n"))
        assertNull(cleanApiKey("short"))
        assertNull(cleanApiKey("key with spaces 0123456789 abcdef"))
        assertNull(cleanApiKey("ключ-ключ-ключ-ключ-ключ"))
    }
}
