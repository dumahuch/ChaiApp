package app.chaiapp.core.secure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Откуда берётся ключ шифрования. На телефоне это Android Keystore, в тестах замена. */
fun interface SecretKeySource {
    fun key(): SecretKey
}

class AndroidKeystoreKey(private val alias: String = "chaiapp.api-keys") : SecretKeySource {
    override fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(alias, null) as SecretKey?)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
    }
}

/**
 * Сейф для ключей ИИ. Файл лежит в noBackupFilesDir: Android не берёт эту папку
 * ни в облачную копию, ни при переносе на новый телефон.
 */
class KeyVault(private val directory: File, private val source: SecretKeySource) {

    constructor(context: Context) : this(context.noBackupFilesDir, AndroidKeystoreKey())

    private fun file(service: String) = AtomicFile(File(directory, "key-$service.bin"))

    /** @return false, если сохранить не получилось. */
    fun save(service: String, secret: String): Boolean = try {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, source.key()) }
        cipher.updateAAD(service.toByteArray())
        val sealed = cipher.doFinal(secret.toByteArray())
        val target = file(service)
        val out = target.startWrite()
        try {
            out.write(cipher.iv.size)
            out.write(cipher.iv)
            out.write(sealed)
            target.finishWrite(out)
        } catch (e: IOException) {
            target.failWrite(out)
            throw e
        }
        true
    } catch (e: GeneralSecurityException) {
        false
    } catch (e: ProviderException) {
        false
    } catch (e: IOException) {
        false
    }

    /** @return ключ или null, если его нет или прочитать уже нельзя (тогда вводят заново). */
    fun load(service: String): String? = try {
        val bytes = file(service).readFully()
        val ivLength = bytes[0].toInt()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, source.key(), GCMParameterSpec(TAG_BITS, bytes, 1, ivLength))
        cipher.updateAAD(service.toByteArray())
        String(cipher.doFinal(bytes, 1 + ivLength, bytes.size - 1 - ivLength))
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IOException) {
        null
    } catch (e: ProviderException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }

    fun delete(service: String) = file(service).delete()

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
    }
}

/** Ключ без пробелов и переносов, из печатных знаков разумной длины. Иначе null. */
fun cleanApiKey(input: String): String? =
    input.trim().takeIf { key -> key.length in 20..400 && key.all { it.code in 33..126 } }
