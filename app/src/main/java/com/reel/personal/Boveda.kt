package com.reel.personal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Bóveda de las cookies de Instagram.
 *
 * Las cookies se cifran con AES-256-GCM. La llave vive en el Android Keystore
 * (el chip seguro del celular): la app puede usarla pero nunca leerla ni copiarla,
 * y no sale del dispositivo. El archivo cifrado está en una carpeta privada de la app
 * que queda excluida de copias de seguridad.
 */
object Boveda {
    private const val ALIAS = "reel_cookies_instagram"
    private const val ALMACEN = "AndroidKeyStore"
    private const val MODO = "AES/GCM/NoPadding"

    private fun archivo(c: Context) = File(c.noBackupFilesDir, "sesion_instagram.bin")

    private fun almacen(): KeyStore = KeyStore.getInstance(ALMACEN).apply { load(null) }

    private fun llave(permitirChipDedicado: Boolean = true): SecretKey {
        (almacen().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        fun generar(chipDedicado: Boolean): SecretKey {
            val spec = KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setIsStrongBoxBacked(chipDedicado)
                .build()
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ALMACEN).run {
                init(spec)
                generateKey()
            }
        }
        // Primero se intenta el chip de seguridad dedicado (StrongBox, el S22 Ultra lo tiene).
        if (permitirChipDedicado) {
            try {
                return generar(true)
            } catch (_: Exception) {
            }
        }
        return generar(false)
    }

    fun existe(c: Context): Boolean = archivo(c).exists()

    /** Fecha (ms) en que se guardó la sesión, o 0. */
    fun fecha(c: Context): Long = archivo(c).lastModified()

    /**
     * Cifra y guarda. Después se autocomprueba: vuelve a descifrar y compara.
     * Si el chip dedicado fallara, reintenta con el almacén seguro normal.
     */
    fun guardar(c: Context, texto: String) {
        fun intento(chipDedicado: Boolean): Boolean = try {
            val cifrador = Cipher.getInstance(MODO).apply { init(Cipher.ENCRYPT_MODE, llave(chipDedicado)) }
            val iv = cifrador.iv
            val cifrado = cifrador.doFinal(texto.toByteArray())
            archivo(c).writeBytes(byteArrayOf(iv.size.toByte()) + iv + cifrado)
            leer(c) == texto
        } catch (e: Exception) {
            false
        }
        if (intento(true)) return
        borrar(c)
        if (intento(false)) return
        borrar(c)
        error("el almacén seguro del celular no respondió")
    }

    fun leer(c: Context): String? {
        val f = archivo(c)
        if (!f.exists()) return null
        return try {
            val datos = f.readBytes()
            val n = datos[0].toInt()
            val iv = datos.copyOfRange(1, 1 + n)
            val cifrador = Cipher.getInstance(MODO).apply {
                init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, iv))
            }
            String(cifrador.doFinal(datos, 1 + n, datos.size - 1 - n))
        } catch (e: Exception) {
            null
        }
    }

    /** Cerrar sesión: borra el archivo cifrado Y destruye la llave. */
    fun borrar(c: Context) {
        val f = archivo(c)
        try {
            if (f.exists()) f.writeBytes(ByteArray(f.length().toInt()))
        } catch (_: Exception) {
        }
        f.delete()
        try {
            almacen().deleteEntry(ALIAS)
        } catch (_: Exception) {
        }
    }
}
