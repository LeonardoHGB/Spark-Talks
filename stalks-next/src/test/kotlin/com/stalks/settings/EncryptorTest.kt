package com.stalks.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Testes do [Encryptor] portado. Crypto é área de "compila mas está errado" — aqui validamos round-trip,
 * determinismo (propriedade exigida para montar nomes de propriedade estáveis), estabilidade entre
 * instâncias que compartilham a mesma `local.key`, e a leitura de valores DESede legados (migração).
 */
class EncryptorTest {

    private fun encryptor(dir: File) = Encryptor(keyFile = File(dir, "security/local.key"))

    @Test
    fun `round-trip decifra o que cifrou`(@TempDir dir: File) {
        val enc = encryptor(dir)
        val secret = "s3nh4-com-acento-çãö!"
        val cipher = enc.encrypt(secret)!!
        assertTrue(cipher.startsWith("v2:"), "deve usar o formato v2 (AES-GCM)")
        assertEquals(secret, enc.decrypt(cipher))
    }

    @Test
    fun `cifra e determinstica (mesmo texto gera o mesmo ciphertext)`(@TempDir dir: File) {
        val enc = encryptor(dir)
        assertEquals(enc.encrypt("user@example.com"), enc.encrypt("user@example.com"))
        assertNotEquals(enc.encrypt("a@x.com"), enc.encrypt("b@x.com"))
    }

    @Test
    fun `instancias diferentes com a mesma chave produzem o mesmo resultado`(@TempDir dir: File) {
        val first = encryptor(dir)
        val cipher = first.encrypt("shared")!! // cria a local.key
        val second = encryptor(dir) // reusa a mesma local.key do disco
        assertEquals("shared", second.decrypt(cipher))
        assertEquals(cipher, second.encrypt("shared"))
    }

    @Test
    fun `chave nova por instalacao (dirs diferentes nao se decifram)`(@TempDir a: File, @TempDir b: File) {
        val cipher = encryptor(a).encrypt("segredo")!!
        // Outra instalação tem outra master key: a decifra falha (retorna null, não vaza o segredo).
        assertNull(encryptor(b).decrypt(cipher))
    }

    @Test
    fun `le valores DESede legados (migracao)`(@TempDir dir: File) {
        // Reproduz o formato legado: DESede com a chave embutida antiga + Base64 puro (sem prefixo v2:).
        val legacyKey = byteArrayOf(
            -70, 7, -23, 87, 87, 76, 11, -104, -14, 38, -38, -80, 84, 7, -45, -92,
            121, 49, -88, -99, 62, 19, 70, -98,
        )
        val cipher = Cipher.getInstance("DESede").apply {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(legacyKey, "DESede"))
        }
        val legacyValue = Base64.getEncoder()
            .encodeToString(cipher.doFinal("legado".toByteArray(StandardCharsets.UTF_8)))

        assertEquals("legado", encryptor(dir).decrypt(legacyValue))
    }
}
