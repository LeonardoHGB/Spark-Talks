package com.stalks.settings

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import java.util.EnumSet
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.IllegalBlockSizeException
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifra/decifra os segredos curtos (senhas de conta, de sala e de proxy) que o STalks persiste em disco.
 * Porte fiel do `org.jivesoftware.spark.util.Encryptor` — **mesmo formato em disco**, então valores
 * escritos pela stack antiga são lidos aqui e vice-versa (importação de senhas salvas).
 *
 * Usa **AES-256-GCM** com uma chave-mestra aleatória gerada uma vez por instalação, guardada num arquivo
 * só-do-dono (`security/local.key`). A cifra é **determinística**: o nonce GCM é derivado do texto claro
 * com uma subchave MAC (estilo SIV), então o mesmo texto sempre gera o mesmo ciphertext — propriedade
 * exigida porque o chamador usa [encrypt] para montar **nomes** de propriedade estáveis (o JID da conta é
 * cifrado para formar a chave sob a qual a senha é guardada), além de proteger os **valores**.
 *
 * Valores antigos (DESede em Base64 puro, sem prefixo) ainda são lidos para sobreviver ao upgrade.
 */
class Encryptor(
    private val keyFile: File = File(stalksHome(), KEY_FILE),
) {
    @Volatile
    private var masterKey: ByteArray? = null

    fun encrypt(string: String?): String? {
        if (string == null) return null
        return try {
            val key = masterKey()
            val plain = string.toByteArray(StandardCharsets.UTF_8)
            val iv = syntheticIv(key, plain)
            val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plain)
            val out = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, out, 0, iv.size)
            System.arraycopy(ciphertext, 0, out, iv.size, ciphertext.size)
            V2_PREFIX + Base64.getEncoder().encodeToString(out)
        } catch (e: Exception) {
            null
        }
    }

    fun decrypt(string: String?): String? = try {
        decryptOrThrow(string)
    } catch (e: IllegalBlockSizeException) {
        null
    } catch (e: BadPaddingException) {
        null
    }

    @Throws(BadPaddingException::class, IllegalBlockSizeException::class)
    fun decryptOrThrow(string: String?): String? {
        if (string == null || string.isEmpty()) return string
        if (string.startsWith(V2_PREFIX)) {
            try {
                val blob = Base64.getDecoder().decode(string.substring(V2_PREFIX.length))
                val key = masterKey()
                val iv = Arrays.copyOfRange(blob, 0, IV_BYTES)
                val ciphertext = Arrays.copyOfRange(blob, IV_BYTES, blob.size)
                val cipher = Cipher.getInstance(GCM_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                return String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
            } catch (e: BadPaddingException) {
                throw e
            } catch (e: IllegalBlockSizeException) {
                throw e
            } catch (e: Exception) {
                // Chave ausente/estrangeira ou blob corrompido: reporta como falha de autenticação.
                throw BadPaddingException(e.message.toString())
            }
        }
        // Valor DESede legado (escrito antes do upgrade). Somente leitura, para migração.
        return legacyDecrypt(string)
    }

    @Throws(BadPaddingException::class, IllegalBlockSizeException::class)
    private fun legacyDecrypt(string: String): String {
        try {
            val cipher = Cipher.getInstance("DESede")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(LEGACY_KEY, "DESede"))
            val decoded = Base64.getDecoder().decode(string)
            return String(cipher.doFinal(decoded), StandardCharsets.UTF_8)
        } catch (e: BadPaddingException) {
            throw e
        } catch (e: IllegalBlockSizeException) {
            throw e
        } catch (e: Exception) {
            throw BadPaddingException(e.message.toString())
        }
    }

    /** Nonce GCM determinístico de 12 bytes derivado do texto claro com uma subchave MAC (estilo SIV). */
    private fun syntheticIv(key: ByteArray, plain: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(subkey(key, "spark-encryptor-iv"), "HmacSHA256"))
        return Arrays.copyOf(mac.doFinal(plain), IV_BYTES)
    }

    private fun subkey(key: ByteArray, label: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(label.toByteArray(StandardCharsets.UTF_8))
        digest.update(key)
        return digest.digest()
    }

    /** Carrega (ou cria, no primeiro uso) a chave-mestra por instalação. */
    private fun masterKey(): ByteArray {
        masterKey?.let { return it }
        synchronized(this) {
            return masterKey ?: loadOrCreateKey().also { masterKey = it }
        }
    }

    private fun loadOrCreateKey(): ByteArray {
        val keyPath = keyFile.toPath()
        if (keyFile.isFile) {
            val raw = Base64.getDecoder()
                .decode(String(Files.readAllBytes(keyPath), StandardCharsets.US_ASCII).trim())
            if (raw.size == KEY_BYTES) return raw
        }
        val raw = ByteArray(KEY_BYTES)
        RANDOM.nextBytes(raw)
        keyFile.parentFile?.takeIf { !it.isDirectory }?.mkdirs()
        Files.write(keyPath, Base64.getEncoder().encode(raw))
        restrictToOwner(keyFile)
        return raw
    }

    /** Best-effort: torna o arquivo da chave legível apenas pelo usuário atual. */
    private fun restrictToOwner(file: File) {
        try {
            Files.setPosixFilePermissions(
                file.toPath(),
                EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        } catch (e: Exception) {
            // Não-POSIX (Windows): o arquivo já vive dentro do diretório de perfil do usuário.
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
        }
    }

    companion object {
        private const val V2_PREFIX = "v2:"
        private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_BYTES = 12
        private const val KEY_BYTES = 32
        const val KEY_FILE = "security/local.key"

        private val RANDOM = SecureRandom()

        // Chave DESede legada, retida SÓ para decifrar valores escritos por versões antigas (migração).
        // Nunca é usada para cifrar nada novo.
        private val LEGACY_KEY = byteArrayOf(
            -70, 7, -23, 87, 87, 76, 11, -104, -14, 38, -38, -80, 84, 7, -45, -92,
            121, 49, -88, -99, 62, 19, 70, -98,
        )
    }
}
