package com.stalks.chat

import com.stalks.domain.ChatMessage
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.jxmpp.jid.impl.JidCreate
import java.io.File
import java.time.Instant

class TranscriptStoreTest {

    private val me = JidCreate.entityBareFrom("me@server.com")
    private val peer = JidCreate.entityBareFrom("friend@server.com")

    @Test
    fun `round-trip preserva ordem, own e corpo`(@TempDir dir: File) {
        val store = TranscriptStore(dir)
        val t1 = Instant.ofEpochMilli(1_700_000_000_000)
        val t2 = Instant.ofEpochMilli(1_700_000_060_000)
        val original = listOf(
            ChatMessage("1", "Você", "oi & <tudo> bem?", t1, own = true),
            ChatMessage("2", "friend", "olá!", t2, own = false),
        )

        store.save(peer, me, original)
        val loaded = store.load(peer, me)

        assertEquals(2, loaded.size)
        assertTrue(loaded[0].own)
        assertEquals("oi & <tudo> bem?", loaded[0].body) // escapa e desescapa & < >
        assertEquals(t1.toEpochMilli(), loaded[0].timestamp.toEpochMilli())
        assertFalse(loaded[1].own)
        assertEquals("olá!", loaded[1].body)
    }

    @Test
    fun `le transcricao no formato do Spark antigo (import)`(@TempDir dir: File) {
        // Nome de arquivo replica JidUtils.jidAsFileName (asUrlEncodedString sem escapar o @).
        val file = File(dir, peer.asUrlEncodedString().replace("%40", "@") + ".xml")
        file.writeText(
            """
            <transcript>
             <messages>
              <message>
               <to>me@server.com</to>
               <from>friend@server.com</from>
               <body>mensagem importada</body>
               <date>2024-01-02 03:04:05.678 UTC</date>
              </message>
             </messages>
            </transcript>
            """.trimIndent(),
            Charsets.UTF_8,
        )

        val loaded = TranscriptStore(dir).load(peer, me)
        assertEquals(1, loaded.size)
        assertEquals("mensagem importada", loaded[0].body)
        assertFalse(loaded[0].own) // veio de friend@, não de me@
        assertEquals("friend", loaded[0].author)
    }

    @Test
    fun `arquivo inexistente devolve vazio`(@TempDir dir: File) {
        assertTrue(TranscriptStore(dir).load(peer, me).isEmpty())
    }
}
